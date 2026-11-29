package io.github.barreltong.iris

import io.github.barreltong.iris.core.GalleryImageQueue
import io.github.barreltong.iris.data.QueryText
import io.github.barreltong.iris.data.TagInfo
import org.junit.Assert.*
import org.junit.Test

class ReaderAndSearchTest {
    @Test fun searchHandlesSpacesAndNamespaces() {
        assertEquals("female:full_color artist:some_artist language:korean", TagInfo.normalizeQuery("female:full color artist:some artist language:korean"))
        assertEquals("full_color other_tag", QueryText.normalize("full_color other_tag"))
        assertEquals("4231303", QueryText.normalize(" 4231303 "))
        assertEquals("female:full color", QueryText.token("artist:some_artist female:full color"))
        assertEquals("full_color", QueryText.term("female:full color"))
        assertEquals("artist:some_artist female:full_color ", QueryText.apply("artist:some_artist female:full col", "female:full color"))
        assertEquals("artist:some_artist female:full_color ", QueryText.apply("artist:some_artist ", "female:full_color"))
    }
    @Test fun pageJumpReordersOnlyRemainingPages() {
        val queue = GalleryImageQueue(6, 2)
        assertEquals(2, queue.take()); assertEquals(3, queue.take())
        queue.focus(5)
        val rest = generateSequence { queue.take() }.toList()
        assertEquals(listOf(5, 4, 1, 0), rest)
        queue.focus(0)
        assertNull(queue.take())
    }
    @Test fun largeGalleryAndCancellation() {
        val queue = GalleryImageQueue(100_000, 50_000)
        val pages = generateSequence { queue.take() }.toList()
        assertEquals(100_000, pages.size)
        assertEquals(100_000, pages.toSet().size)
        val stopped = GalleryImageQueue(100, 1)
        stopped.stop(); stopped.focus(50)
        assertNull(stopped.take())
        assertNull(GalleryImageQueue(0, 20).take())
    }
}
