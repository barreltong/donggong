import CryptoKit
import ImageIO
import OSLog
import UIKit

/// Carries a decoded image across concurrency domains. UIImage is immutable once created.
struct DecodedImage: @unchecked Sendable {
    let image: UIImage
}

enum ImagePipelineError: Error {
    case undecodable
    case cacheFull
}

/// Loads images through the Go core, which applies the DPI bypass, and keeps a
/// memory cache of decoded images plus a disk cache of the original bytes.
final class ImagePipeline: @unchecked Sendable {
    static let shared = ImagePipeline()

    private static let logger = Logger(subsystem: "io.github.devgaki.donggong", category: "ImagePipeline")

    private let memory = NSCache<NSString, UIImage>()
    private let lock = NSLock()
    private struct Flight {
        let id: UUID
        let task: Task<Data, any Error>
        var foreground: Bool
        var sessions: Set<UUID>
    }
    private var inflight: [String: Flight] = [:]
    private var protectedKeys: [UUID: Set<String>] = [:]
    private var diskBytes: Int?
    private let diskLimit: @Sendable () -> Int
    private let freeSpace: @Sendable (URL) -> Int64
    private var cacheGeneration = 0
    private let directory: URL

    init(
        directory: URL = URL.cachesDirectory.appending(path: "images", directoryHint: .isDirectory),
        diskLimit: @escaping @Sendable () -> Int = { ImageCacheLimit.stored.bytes },
        freeSpace: @escaping @Sendable (URL) -> Int64 = { directory in
            let attributes = try? FileManager.default.attributesOfFileSystem(forPath: directory.path)
            return (attributes?[.systemFreeSize] as? NSNumber)?.int64Value ?? 0
        }
    ) {
        memory.totalCostLimit = 192 * 1024 * 1024
        self.directory = directory
        self.diskLimit = diskLimit
        self.freeSpace = freeSpace
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
    }

    func cachedImage(url: String, hash: String? = nil, maxPixelWidth: CGFloat) -> DecodedImage? {
        memory.object(forKey: memoryKey(resourceKey(url: url, hash: hash), maxPixelWidth)).map(DecodedImage.init)
    }

    func image(url: String, hash: String? = nil, maxPixelWidth: CGFloat) async throws -> DecodedImage {
        try Task.checkCancellation()
        let generation = lock.withLock { cacheGeneration }
        let key = memoryKey(resourceKey(url: url, hash: hash), maxPixelWidth)
        if let hit = memory.object(forKey: key) { return DecodedImage(image: hit) }

        let data = try await data(for: url, hash: hash)
        let decoded: DecodedImage
        do {
            decoded = try await BlockingWork.run { try Self.decode(data, maxPixelWidth: maxPixelWidth) }
        } catch is CancellationError {
            throw CancellationError()
        } catch {
            // A corrupt cached file would fail forever; drop it so the retry refetches.
            lock.withLock {
                if generation == cacheGeneration {
                    try? FileManager.default.removeItem(at: fileURL(for: resourceKey(url: url, hash: hash)))
                    diskBytes = nil
                }
            }
            throw error
        }
        let image = decoded.image
        let cost = image.cgImage.map { $0.bytesPerRow * $0.height } ?? 0
        lock.withLock {
            if generation == cacheGeneration { memory.setObject(image, forKey: key, cost: cost) }
        }
        return decoded
    }

    enum PrefetchResult { case cached, failed, full, cancelled }

    func beginPrefetch(_ id: UUID, images: [GalleryImage]) {
        lock.withLock {
            protectedKeys[id] = Set(images.map { fileURL(for: resourceKey(url: $0.url, hash: $0.imageHash)).lastPathComponent })
        }
    }

    func endPrefetch(_ id: UUID) {
        lock.withLock {
            protectedKeys[id] = nil
            for key in Array(inflight.keys) {
                guard var flight = inflight[key] else { continue }
                flight.sessions.remove(id)
                if !flight.foreground && flight.sessions.isEmpty {
                    flight.task.cancel()
                    inflight[key] = nil
                } else {
                    inflight[key] = flight
                }
            }
        }
        Task.detached(priority: .utility) { self.trimDiskCache() }
    }

    /// Used for foreground-independent cache warming and regression checks.
    func prefetch(_ url: String) async { _ = try? await data(for: url) }

    func prefetch(_ image: GalleryImage, session: UUID) async -> PrefetchResult {
        guard !image.url.isEmpty, !Task.isCancelled else { return .cancelled }
        do {
            _ = try await data(for: image.url, hash: image.imageHash, session: session)
            return .cached
        } catch is CancellationError {
            return .cancelled
        } catch ImagePipelineError.cacheFull {
            return .full
        } catch {
            guard !Task.isCancelled else { return .cancelled }
            // CDN addresses can expire; retry once with a fresh address and the same key.
            if !image.imageHash.isEmpty,
               let url = await CoreBridge.resolveImageURL(hash: image.imageHash, forceRefresh: true) {
                do {
                    _ = try await data(for: url, hash: image.imageHash, session: session)
                    return .cached
                } catch is CancellationError { return .cancelled }
                  catch ImagePipelineError.cacheFull { return .full }
                  catch { return .failed }
            }
            return .failed
        }
    }

    func clear() async throws {
        try await BlockingWork.run {
            try self.lock.withLock {
                self.cacheGeneration += 1
                self.inflight.values.forEach { $0.task.cancel() }
                self.inflight.removeAll()
                self.protectedKeys.removeAll()
                self.diskBytes = 0
                self.memory.removeAllObjects()
                let fileManager = FileManager.default
                if fileManager.fileExists(atPath: self.directory.path(percentEncoded: false)) {
                    try fileManager.removeItem(at: self.directory)
                }
                try fileManager.createDirectory(at: self.directory, withIntermediateDirectories: true)
            }
        }
    }

    /// Deletes the least recently used files until the cache fits its budget.
    func trimDiskCache() {
        lock.withLock { trimDiskCacheLocked() }
    }

    private func diskEntries() -> [(key: String, url: URL, date: Date, size: Int)] {
        let keys: Set<URLResourceKey> = [.contentModificationDateKey, .fileSizeKey, .isRegularFileKey]
        return ((try? FileManager.default.contentsOfDirectory(at: directory, includingPropertiesForKeys: Array(keys))) ?? [])
            .compactMap { file in
                guard let values = try? file.resourceValues(forKeys: keys), values.isRegularFile == true else { return nil }
                return (file.lastPathComponent, file, values.contentModificationDate ?? .distantPast, values.fileSize ?? 0)
            }
    }

    private func trimDiskCacheLocked(reserving: Int = 0, preserving: String? = nil) {
        var entries = diskEntries()
        var total = entries.reduce(0) { $0 + $1.size }
        let limit = max(1, diskLimit())
        let target = total + reserving > limit ? max(0, limit * 4 / 5 - reserving) : total
        let protectedNames = Set(protectedKeys.values.flatMap { $0 })
        entries.sort { $0.date < $1.date }
        for entry in entries where total > target {
            guard !protectedNames.contains(entry.key), entry.key != preserving else { continue }
            do {
                try FileManager.default.removeItem(at: entry.url)
                total -= entry.size
            } catch {
                Self.logger.error("Could not trim cached image: \(error.localizedDescription)")
            }
        }
        diskBytes = total
    }

    private func data(for url: String, hash: String? = nil, session: UUID? = nil) async throws -> Data {
        try Task.checkCancellation()
        let key = resourceKey(url: url, hash: hash)
        let task = try lock.withLock { () throws -> Task<Data, any Error> in
            if let session, protectedKeys[session] == nil { throw CancellationError() }
            if var existing = inflight[key] {
                if let session { existing.sessions.insert(session) } else { existing.foreground = true }
                inflight[key] = existing
                return existing.task
            }
            let file = fileURL(for: key)
            let generation = cacheGeneration
            let flightID = UUID()
            let task = Task<Data, any Error>.detached(priority: session == nil ? .userInitiated : .utility) {
                defer {
                    self.lock.withLock {
                        if self.inflight[key]?.id == flightID { self.inflight[key] = nil }
                    }
                }
                let cached = self.lock.withLock { () -> Data? in
                    guard generation == self.cacheGeneration,
                          let data = try? Data(contentsOf: file), !data.isEmpty else { return nil }
                    try? FileManager.default.setAttributes([.modificationDate: Date.now], ofItemAtPath: file.path)
                    return data
                }
                try Task.checkCancellation()
                if let cached { return cached }
                try self.lock.withLock {
                    if self.inflight[key]?.foreground != true && self.freeSpace(self.directory) < 100 * 1024 * 1024 {
                        throw ImagePipelineError.cacheFull
                    }
                }
                let fetched = try await CoreBridge.fetchBytes(url: url)
                try Task.checkCancellation()
                do {
                    try self.lock.withLock {
                        guard generation == self.cacheGeneration, self.inflight[key]?.id == flightID else {
                            throw CancellationError()
                        }
                        if self.diskBytes == nil { self.trimDiskCacheLocked() }
                        if (self.diskBytes ?? 0) + fetched.count > self.diskLimit() {
                            self.trimDiskCacheLocked(reserving: fetched.count, preserving: file.lastPathComponent)
                        }
                        if (self.diskBytes ?? 0) + fetched.count > self.diskLimit() ||
                            self.freeSpace(self.directory) < Int64(fetched.count) + 100 * 1024 * 1024 {
                            // A displayed page must still render even when its bytes cannot be kept.
                            if self.inflight[key]?.foreground == true { return }
                            throw ImagePipelineError.cacheFull
                        }
                        try fetched.write(to: file, options: .atomic)
                        self.diskBytes = (self.diskBytes ?? 0) + fetched.count
                    }
                } catch is CancellationError { throw CancellationError() }
                  catch ImagePipelineError.cacheFull { throw ImagePipelineError.cacheFull }
                  catch {
                    if self.lock.withLock({ self.inflight[key]?.foreground != true }) {
                        throw ImagePipelineError.cacheFull
                    }
                    Self.logger.error("Could not cache image: \(error.localizedDescription)")
                }
                return fetched
            }
            inflight[key] = Flight(id: flightID, task: task, foreground: session == nil, sessions: session.map { Set([$0]) } ?? [])
            return task
        }
        let result = try await task.value
        try Task.checkCancellation()
        return result
    }

    private func resourceKey(url: String, hash: String?) -> String {
        if let hash, !hash.isEmpty { return "image:" + hash }
        return url
    }

    private func memoryKey(_ url: String, _ maxPixelWidth: CGFloat) -> NSString {
        "\(Int(maxPixelWidth))|\(url)" as NSString
    }

    private func fileURL(for url: String) -> URL {
        let digest = SHA256.hash(data: Data(url.utf8))
        let name = digest.map { String(format: "%02x", $0) }.joined()
        return directory.appending(path: name, directoryHint: .notDirectory)
    }

    /// Decodes at most `maxPixelWidth` pixels wide. Tall webtoon strips keep their full
    /// height because the limit applies to width, not to the longest side.
    private static func decode(_ data: Data, maxPixelWidth: CGFloat) throws -> DecodedImage {
        let sourceOptions = [kCGImageSourceShouldCache: false] as CFDictionary
        guard let source = CGImageSourceCreateWithData(data as CFData, sourceOptions),
              let properties = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [CFString: Any]
        else { throw ImagePipelineError.undecodable }

        let width = (properties[kCGImagePropertyPixelWidth] as? NSNumber)?.doubleValue ?? 0
        let height = (properties[kCGImagePropertyPixelHeight] as? NSNumber)?.doubleValue ?? 0
        guard width > 0, height > 0 else { throw ImagePipelineError.undecodable }

        let scale = min(1, Double(maxPixelWidth) / width)
        let longestSide = (max(width, height) * scale).rounded(.up)
        let thumbnailOptions: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceShouldCacheImmediately: true,
            kCGImageSourceThumbnailMaxPixelSize: longestSide,
        ]
        guard let image = CGImageSourceCreateThumbnailAtIndex(source, 0, thumbnailOptions as CFDictionary) else {
            throw ImagePipelineError.undecodable
        }
        return DecodedImage(image: UIImage(cgImage: image))
    }
}
