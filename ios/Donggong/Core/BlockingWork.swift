import Foundation

/// Runs blocking work on a dedicated GCD queue so it never parks a Swift
/// concurrency cooperative thread. Every Go call blocks until its network I/O ends.
enum BlockingWork {
    private static let queue = DispatchQueue(
        label: "io.github.devgaki.donggong.blocking",
        qos: .userInitiated,
        attributes: .concurrent
    )

    static func run<T: Sendable>(_ work: @escaping @Sendable () throws -> T) async throws -> T {
        try Task.checkCancellation()
        let result: T = try await withCheckedThrowingContinuation { continuation in
            queue.async {
                continuation.resume(with: Result(catching: work))
            }
        }
        try Task.checkCancellation()
        return result
    }
}
