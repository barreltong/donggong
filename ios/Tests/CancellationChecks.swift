import Foundation
func waitForSignal(_ signal: DispatchSemaphore) { signal.wait() }

@main
struct CancellationChecks {
    static func main() async throws {
        let normal = try await BlockingWork.run { 42 }
        precondition(normal == 42)
        let entered = DispatchSemaphore(value: 0)
        let finish = DispatchSemaphore(value: 0)
        let task = Task.detached {
            try await BlockingWork.run {
                entered.signal()
                finish.wait()
                return 7
            }
        }
        waitForSignal(entered)
        task.cancel()
        finish.signal()
        do {
            _ = try await task.value
            print("FAIL: cancelled work returned a result")
            exit(1)
        } catch is CancellationError {
            print("PASS: cancellation during blocking work discards its result")
        }
        let start = DispatchSemaphore(value: 0)
        let cancelled = Task.detached {
            waitForSignal(start)
            return try await BlockingWork.run { 99 }
        }
        cancelled.cancel()
        start.signal()
        do {
            _ = try await cancelled.value
            print("FAIL: already cancelled work returned a result")
            exit(1)
        } catch is CancellationError {
            print("PASS: already cancelled work is rejected")
        }
        print("PASS: normal work returns its result")
    }
}
