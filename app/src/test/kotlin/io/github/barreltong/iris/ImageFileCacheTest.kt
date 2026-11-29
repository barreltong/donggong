package io.github.barreltong.iris

import io.github.barreltong.iris.core.ImageFileCache
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ImageFileCacheTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun sameImageIsSharedAcrossConcurrentRequestsAndRotatingUrls() = runBlocking {
        val calls = AtomicInteger()
        val directory = temporary.newFolder()
        val cache = ImageFileCache(directory, { 1024 }, reserve = 0, download = {
            calls.incrementAndGet(); delay(20); byteArrayOf(1, 2, 3, 4)
        })
        val first = async { cache.fetch("first-cdn", "same-image") }
        val second = async { cache.fetch("second-cdn", "same-image") }
        assertArrayEquals(first.await(), second.await())
        assertEquals(1, calls.get())
        assertEquals(1, directory.listFiles()!!.size)
        cache.invalidate("same-image")
        cache.fetch("third-cdn", "same-image")
        assertEquals(2, calls.get())
    }

    @Test fun activeGalleryIsProtectedAndVisiblePagesRenderOverBudget() = runBlocking {
        val directory = temporary.newFolder()
        var budget = 8L
        val cache = ImageFileCache(directory, { budget }, reserve = 0, download = { byteArrayOf(1, 2, 3, 4) })
        val session = cache.begin(listOf("one", "two", "three"))
        cache.fetch("one", "one", session); cache.fetch("two", "two", session)
        try { cache.fetch("three", "three", session); fail("Background download must stop at capacity") }
        catch (_: ImageFileCache.CacheFull) { }
        assertEquals(4, cache.fetch("three", "three").size)
        assertEquals(8L, directory.listFiles()!!.sumOf { it.length() })
        budget = 4
        cache.trim()
        assertEquals(8L, directory.listFiles()!!.sumOf { it.length() })
        cache.end(session)
        assertTrue(directory.listFiles()!!.sumOf { it.length() } <= budget)
    }

    @Test fun lowSpaceStopsBackgroundWithoutPreventingVisiblePage() = runBlocking {
        val directory = temporary.newFolder()
        val calls = AtomicInteger()
        val cache = ImageFileCache(directory, { 1024 }, freeSpace = { 0 }, download = {
            calls.incrementAndGet(); byteArrayOf(1, 2, 3)
        })
        val session = cache.begin(listOf("one"))
        try { cache.fetch("one", "one", session); fail("Must stop before network I/O") }
        catch (_: ImageFileCache.CacheFull) { }
        assertEquals(0, calls.get())
        assertEquals(3, cache.fetch("one", "one").size)
        assertEquals(1, calls.get())
        assertTrue(directory.listFiles()!!.isEmpty())
    }

    @Test fun clearingDuringDownloadDoesNotRestoreOldBytesOrOldSession() = runBlocking {
        val directory = temporary.newFolder()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val cache = ImageFileCache(directory, { 1024 }, reserve = 0, download = {
            started.complete(Unit); release.await(); byteArrayOf(1)
        })
        val session = cache.begin(listOf("one"))
        val download = async { cache.fetch("one", "one", session) }
        started.await(); cache.clear(); release.complete(Unit)
        try { download.await(); fail("Stale result must be discarded") }
        catch (_: CancellationException) { }
        assertTrue(directory.listFiles()!!.isEmpty())
        try { cache.fetch("two", "two", session); fail("Old session must stay invalid") }
        catch (_: CancellationException) { }
        cache.fetch("one", "one")
        assertEquals(1, directory.listFiles()!!.size)
    }

    @Test fun endingSessionPreventsAnInflightBackgroundWrite() = runBlocking {
        val directory = temporary.newFolder()
        val started = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        val cache = ImageFileCache(directory, { 1024 }, reserve = 0, download = {
            started.complete(Unit); release.await(); byteArrayOf(1)
        })
        val session = cache.begin(listOf("one"))
        val download = async { cache.fetch("one", "one", session) }
        started.await(); cache.end(session); release.complete(Unit)
        try { download.await(); fail("Closed reader must not write") }
        catch (_: CancellationException) { }
        assertTrue(directory.listFiles()!!.isEmpty())
    }
}
