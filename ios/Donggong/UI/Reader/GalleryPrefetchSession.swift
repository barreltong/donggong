import Foundation

/// Warms a bounded set of upcoming pages without decoding them into memory.
@MainActor
final class GalleryPrefetchSession {
    private let id = UUID()
    private let pipeline: ImagePipeline
    private var task: Task<Void, Never>?

    init(images: [GalleryImage], pipeline: ImagePipeline = .shared) {
        self.pipeline = pipeline
        pipeline.beginPrefetch(id, images: images)
        let id = id
        task = Task {
            do { try await Task.sleep(for: .milliseconds(100)) }
            catch { return }
            for image in images {
                guard !Task.isCancelled else { return }
                let result = await pipeline.prefetch(image, session: id)
                if result == .full || result == .cancelled { return }
            }
        }
    }

    func stop() {
        task?.cancel()
        task = nil
        pipeline.endPrefetch(id)
    }
}
