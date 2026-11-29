package io.github.barreltong.iris

import io.github.barreltong.iris.data.SearchInput
import io.github.barreltong.iris.data.RecentSearch
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Test

class SearchInputTest {
    @Test fun confirmedSingleWordTagsNeverMergeWhenSearchingOrRestoringHistory() {
        val input = SearchInput(draft = "red").confirm().copy(draft = "blue").confirm()
        assertEquals(listOf("red", "blue"), input.tags)
        assertEquals("red blue", input.query)
        val saved = Json.encodeToString(input.tags)
        val tags = Json.decodeFromString<List<String>>(saved)
        val restored = RecentSearch(input.query, tags).input()
        assertEquals(input, restored)
        assertEquals(input, restored.confirm())
    }
    @Test fun spacesAreKeptWhileTypingAndOnlyConvertedWhenConfirmed() {
        val input = SearchInput(draft = "female:full color")
        assertEquals("female:full color", input.draft)
        assertTrue(input.tags.isEmpty())
        assertEquals(listOf("female:full_color"), input.confirm().tags)
        assertEquals(listOf("female:full_color_extra_words"), SearchInput(draft = "female:full_color extra words").confirm().tags)
        assertEquals(listOf("artist:some_artist", "female:full_color"), SearchInput(draft = "artist:some artist female:full color").confirm().tags)
    }
    @Test fun autocompleteReplacesOnlyDraftAndSupportsNegatedTags() {
        val input = SearchInput(listOf("artist:someone"), "-female:full col").addTag("-female:full color")
        assertEquals(listOf("artist:someone", "-female:full_color"), input.tags)
        assertEquals("", input.draft)
    }
    @Test fun addingFavoritesDoesNotDiscardPartialInputOrDuplicateTags() {
        val input = SearchInput(listOf("female:full_color"), "artist:")
        assertEquals(input, input.addTag("female:full color", replaceDraft = false))
        assertEquals("artist:", input.addTag("group:circle", replaceDraft = false).draft)
        assertEquals(2, input.addTag("group:circle", replaceDraft = false).tags.size)
    }
    @Test fun editingRestoresSpacesAndPreservesOtherPendingTag() {
        val input = SearchInput(listOf("female:full_color", "male:solo"), "language:korean").edit(0)
        assertEquals(listOf("male:solo", "language:korean"), input.tags)
        assertEquals("female:full color", input.draft)
        assertEquals(listOf("male:solo", "language:korean", "female:full_color"), input.confirm().tags)
    }
    @Test fun incompleteNamespaceCannotBeConfirmedOrLostWhenEditingAnotherChip() {
        val input = SearchInput(listOf("female:full_color"), "artist:")
        assertFalse(input.canConfirm)
        assertEquals(input, input.confirm())
        assertEquals(input, input.edit(0))
    }
    @Test fun deletionKeepsPendingInputAndOtherChips() {
        val input = SearchInput(listOf("red", "blue"), "green").remove(0)
        assertEquals(listOf("blue"), input.tags)
        assertEquals("green", input.draft)
        val last = SearchInput(listOf("female:full_color")).edit(0)
        assertTrue(last.tags.isEmpty())
        assertEquals("female:full color", last.draft)
    }
    @Test fun legacyHistoryAndNumericIdsRestoreWithoutRequiringAnUnderscore() {
        assertEquals(listOf("artist:some_artist", "language:korean"), SearchInput.restore("artist:some_artist language:korean").tags)
        assertEquals("4231303", SearchInput.restore("4231303").query)
    }
}
