import CoreGraphics
import Foundation
import ImageIO

// Only the UIKit wrapper is substituted for this macOS cache/concurrency check.
final class UIImage {
    let cgImage: CGImage?
    init(cgImage: CGImage) { self.cgImage = cgImage }
}

private actor FetchGate {
    private(set) var calls = 0
    private var pending: [Int: CheckedContinuation<Data, Never>] = [:]
    private var notices: [(Int, CheckedContinuation<Void, Never>)] = []
    private var releasedData: Data?

    func fetch() async -> Data {
        calls += 1
        let call = calls
        notices.removeAll { count, continuation in
            guard calls >= count else { return false }
            continuation.resume()
            return true
        }
        if let releasedData { return releasedData }
        return await withCheckedContinuation { pending[call] = $0 }
    }

    func waitForCalls(_ count: Int) async {
        if calls >= count { return }
        await withCheckedContinuation { notices.append((count, $0)) }
    }

    func release(_ call: Int, data: Data, releaseFuture: Bool = false) {
        if releaseFuture { releasedData = data }
        pending.removeValue(forKey: call)?.resume(returning: data)
    }
}

private let fetchGate = FetchGate()
enum CoreBridge {
    static func fetchBytes(url: String) async throws -> Data { await fetchGate.fetch() }
    static func resolveImageURL(hash: String, forceRefresh: Bool) async -> String? { nil }
}

@main struct ImageCacheChecks {
    static func main() async throws {
        let directory = URL(fileURLWithPath: CommandLine.arguments[1]).deletingLastPathComponent().appending(path: "images")
        let pipeline = ImagePipeline(directory: directory)
        let url = "https://example.invalid/cache-check.png"
        let colorSpace = CGColorSpaceCreateDeviceRGB()
        let context = CGContext(data: nil, width: 1, height: 1, bitsPerComponent: 8,
                                bytesPerRow: 4, space: colorSpace,
                                bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
        let png = NSMutableData()
        let destination = CGImageDestinationCreateWithData(png, "public.png" as CFString, 1, nil)!
        CGImageDestinationAddImage(destination, context.makeImage()!, nil)
        precondition(CGImageDestinationFinalize(destination))
        let bytes = png as Data

        let old = Task { await pipeline.prefetch(url) }
        await fetchGate.waitForCalls(1)
        try await pipeline.clear()
        let fresh = Task { await pipeline.prefetch(url) }
        await fetchGate.waitForCalls(2)
        await fetchGate.release(1, data: bytes)
        await old.value
        let afterOldDownload = try FileManager.default.contentsOfDirectory(atPath: directory.path)
        precondition(afterOldDownload.isEmpty,
                     "A download from before clear must not restore the disk cache")
        let shared = Task { await pipeline.prefetch(url) }
        await fetchGate.release(2, data: bytes, releaseFuture: true)
        await fresh.value
        await shared.value
        let calls = await fetchGate.calls
        precondition(calls == 2, "Old cleanup must not remove the new in-flight download")
        _ = try await pipeline.image(url: url, maxPixelWidth: 100)
        precondition(pipeline.cachedImage(url: url, maxPixelWidth: 100) != nil)
        try await pipeline.clear()
        precondition(pipeline.cachedImage(url: url, maxPixelWidth: 100) == nil)
        let afterClear = try FileManager.default.contentsOfDirectory(atPath: directory.path)
        precondition(afterClear.isEmpty)
        let beforeHashReuse = await fetchGate.calls
        _ = try await pipeline.image(url: "https://one.invalid/page", hash: "shared-image", maxPixelWidth: 100)
        _ = try await pipeline.image(url: "https://two.invalid/page", hash: "shared-image", maxPixelWidth: 200)
        let afterHashReuse = await fetchGate.calls
        precondition(afterHashReuse == beforeHashReuse + 1, "Changing CDN URL must reuse the same image bytes")

        let limitedDirectory = directory.appending(path: "limited")
        let limited = ImagePipeline(directory: limitedDirectory, diskLimit: { bytes.count * 2 }, freeSpace: { _ in Int64.max })
        let pages = (0..<3).map { GalleryImage(imageHash: "page-\($0)", url: "https://example.invalid/\($0)", width: 1, height: 1) }
        let session = UUID()
        limited.beginPrefetch(session, images: pages)
        let first = await limited.prefetch(pages[0], session: session)
        let second = await limited.prefetch(pages[1], session: session)
        let third = await limited.prefetch(pages[2], session: session)
        precondition(first == .cached && second == .cached && third == .full)
        _ = try await limited.image(url: pages[2].url, hash: pages[2].imageHash, maxPixelWidth: 100)
        let limitedFiles = try FileManager.default.contentsOfDirectory(atPath: limitedDirectory.path)
        precondition(limitedFiles.count == 2, "Visible pages must render without exceeding the disk budget")
        limited.endPrefetch(session)

        let emptyDirectory = directory.appending(path: "low-space")
        let lowSpace = ImagePipeline(directory: emptyDirectory, freeSpace: { _ in 0 })
        let lowSession = UUID()
        lowSpace.beginPrefetch(lowSession, images: pages)
        let beforeLowSpace = await fetchGate.calls
        let lowResult = await lowSpace.prefetch(pages[0], session: lowSession)
        let afterLowSpace = await fetchGate.calls
        precondition(lowResult == .full && beforeLowSpace == afterLowSpace)
        _ = try await lowSpace.image(url: pages[0].url, hash: pages[0].imageHash, maxPixelWidth: 100)
        let lowFiles = try FileManager.default.contentsOfDirectory(atPath: emptyDirectory.path)
        precondition(lowFiles.isEmpty, "Low space must not prevent display or create cache files")
        lowSpace.endPrefetch(lowSession)
        let endedResult = await lowSpace.prefetch(pages[1], session: lowSession)
        precondition(endedResult == .cancelled, "Leaving a reader must invalidate its queue")
        let clearSession = UUID()
        pipeline.beginPrefetch(clearSession, images: pages)
        try await pipeline.clear()
        let beforeClearedSession = await fetchGate.calls
        let clearedResult = await pipeline.prefetch(pages[0], session: clearSession)
        let afterClearedSession = await fetchGate.calls
        precondition(clearedResult == .cancelled && beforeClearedSession == afterClearedSession,
                     "Clearing cache must prevent an old session from refilling it")

        print("PASS: stable image keys, active-image protection, capacity and low-space handling")
        print("PASS: cache clear during download, fresh request sharing, disk and memory clearing")
    }
}
