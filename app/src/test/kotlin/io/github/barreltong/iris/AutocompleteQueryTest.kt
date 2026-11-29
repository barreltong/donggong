package io.github.barreltong.iris

import io.github.barreltong.iris.data.AutocompleteQuery
import io.github.barreltong.iris.data.SearchInput
import io.github.barreltong.iris.data.TagSuggestion
import org.junit.Assert.*
import org.junit.Test

class AutocompleteQueryTest {
    @Test fun artistRequestsKeepNamespaceForEmptyShortAndSpacedNames() {
        assertEquals("artist:", AutocompleteQuery.from("artist:")?.request)
        assertEquals("artist:a", AutocompleteQuery.from("artist:a")?.request)
        assertEquals("artist:some_name", AutocompleteQuery.from(" -ARTIST: some name ")?.request)
        assertEquals("artist:some_name", AutocompleteQuery.from("artist:some_name")?.request)
        assertEquals("artist:a.b/名字", AutocompleteQuery.from("artist:a.b/名字")?.request)
    }

    @Test fun namespaceAliasesAndFilteringStayConsistent() {
        val artist = AutocompleteQuery.from("artist:ab")!!
        assertTrue(artist.accepts(TagSuggestion("ab", 1, "artist")))
        assertFalse(artist.accepts(TagSuggestion("ab", 1, "tag")))
        val series = AutocompleteQuery.from("series:ab")!!
        assertEquals("parody:ab", series.request)
        assertTrue(series.accepts(TagSuggestion("ab", 1, "parody")))
        assertTrue(series.accepts(TagSuggestion("ab", 1, "series")))
        assertNull(AutocompleteQuery.from("unknown:ab"))
        assertNull(AutocompleteQuery.from(""))
        assertNull(AutocompleteQuery.from("a"))
        assertEquals("full_color", AutocompleteQuery.from("full color")?.request)
    }

    @Test fun completingTheLastDraftPreservesEarlierTagsAndExclusion() {
        val input = SearchInput(listOf("group:saved_circle"), "female:full color -artist:some na")
        assertEquals("-artist:some na", input.completionDraft)
        val completed = input.completeSuggestion("artist:some_name")
        assertEquals(listOf("group:saved_circle", "female:full_color", "-artist:some_name"), completed.tags)
        assertEquals("", completed.draft)
    }

    @Test fun completingADifferentCategoryDoesNotEraseAnUnfinishedPrefix() {
        val completed = SearchInput(draft = "artist: group:some ci").completeSuggestion("group:some_circle")
        assertEquals(listOf("group:some_circle"), completed.tags)
        assertEquals("artist:", completed.draft)
    }
}
