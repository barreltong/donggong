package io.github.barreltong.iris.core

/** All pages once, current/upcoming pages first. No full scan for each download. */
class GalleryImageQueue(private val count: Int, page: Int) {
    private val pending = BooleanArray(count.coerceAtLeast(0)) { true }
    private var focus = page.coerceIn(0, (count - 1).coerceAtLeast(0))
    private var forward = focus
    private var backward = focus - 1
    private var stopped = false

    @Synchronized fun focus(page: Int) {
        val next = page.coerceIn(0, (count - 1).coerceAtLeast(0))
        if (next == focus) return
        focus = next; forward = next; backward = next - 1
    }

    @Synchronized fun take(): Int? {
        if (stopped) return null
        while (forward < pending.size) {
            val index = forward++
            if (pending[index]) { pending[index] = false; return index }
        }
        while (backward >= 0) {
            val index = backward--
            if (pending[index]) { pending[index] = false; return index }
        }
        return null
    }

    @Synchronized fun stop() { stopped = true }
}
