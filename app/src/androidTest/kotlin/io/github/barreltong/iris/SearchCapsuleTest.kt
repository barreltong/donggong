package io.github.barreltong.iris

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.barreltong.iris.data.Favorites
import io.github.barreltong.iris.data.RecentSearch
import io.github.barreltong.iris.data.SearchInput
import io.github.barreltong.iris.data.TagSuggestion
import androidx.compose.ui.input.key.Key
import io.github.barreltong.iris.ui.components.IrisSearchBar
import io.github.barreltong.iris.ui.theme.IrisTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SearchCapsuleTest {
    @get:Rule val compose = createComposeRule()

    @Test fun confirmRemoveEditAndSearchKeepIndependentTags() {
        val input = mutableStateOf(SearchInput())
        var submitted: SearchInput? = null
        compose.setContent {
            IrisTheme(themeMode = "dark") {
                IrisSearchBar(input.value, { input.value = it }, { submitted = it }, Favorites(), emptyList(), {}, suggestionProvider = { emptyList() })
            }
        }
        compose.onNodeWithTag("tag-draft").performTextInput("female:full color")
        compose.onNodeWithTag("confirm-tag").performClick()
        compose.onNodeWithTag("tag-chip:female:full_color").assertExists()
        compose.onNodeWithTag("tag-draft").performTextInput("male:solo")
        compose.onNodeWithTag("confirm-tag").performClick()
        compose.onNodeWithTag("remove-tag:male:solo", useUnmergedTree = true).performClick()
        compose.runOnIdle { assertEquals(listOf("female:full_color"), input.value.tags) }
        compose.onNodeWithTag("tag-chip:female:full_color").performClick()
        compose.onNodeWithTag("tag-draft").assertTextEquals("female:full color")
        compose.onNodeWithTag("confirm-tag").performClick()
        compose.onNodeWithTag("submit-search").performClick()
        compose.runOnIdle { assertEquals("female:full_color", submitted?.query) }
    }

    @Test fun historyRestoresTwoBareTagsWithoutMergingThem() {
        val input = mutableStateOf(SearchInput())
        var submitted: SearchInput? = null
        compose.setContent {
            IrisTheme(themeMode = "dark") {
                IrisSearchBar(input.value, { input.value = it }, { submitted = it }, Favorites(),
                    listOf(RecentSearch("red blue", listOf("red", "blue"))), {}, suggestionProvider = { emptyList() })
            }
        }
        compose.onNodeWithTag("tag-draft").performClick()
        compose.onNodeWithText("red · blue").performClick()
        compose.runOnIdle { assertEquals(listOf("red", "blue"), submitted?.tags) }
        compose.onNodeWithTag("tag-chip:red").assertExists()
        compose.onNodeWithTag("tag-chip:blue").assertExists()
    }
    @Test fun autocompleteConfirmsOnlyTheDraftAndKeepsNamespace() {
        val input = mutableStateOf(SearchInput(listOf("artist:someone")))
        compose.setContent {
            IrisTheme(themeMode = "dark") {
                IrisSearchBar(input.value, { input.value = it }, {}, Favorites(), emptyList(), {},
                    suggestionProvider = { listOf(TagSuggestion("full_color", 10, "female"), TagSuggestion("solo", 20, "male")) })
            }
        }
        compose.onNodeWithTag("tag-draft").performTextInput("female:full c")
        compose.waitUntil(5000) { compose.onAllNodesWithText("female:full color").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("male:solo").assertDoesNotExist()
        compose.onNodeWithText("female:full color").performClick()
        compose.runOnIdle {
            assertEquals(listOf("artist:someone", "female:full_color"), input.value.tags)
            assertEquals("", input.value.draft)
        }
    }

    @Test fun favoriteAddsAChipWithoutErasingUnfinishedTyping() {
        val input = mutableStateOf(SearchInput(listOf("male:solo"), "artist:"))
        compose.setContent {
            IrisTheme(themeMode = "dark") {
                IrisSearchBar(input.value, { input.value = it }, {}, Favorites(tags = setOf("female:full_color")), emptyList(), {}, suggestionProvider = { emptyList() })
            }
        }
        compose.onNodeWithText("full color").performClick()
        compose.runOnIdle {
            assertEquals(listOf("male:solo", "female:full_color"), input.value.tags)
            assertEquals("artist:", input.value.draft)
        }
    }

    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @Test fun backspaceOnEmptyDraftEditsTheLastChip() {
        val input = mutableStateOf(SearchInput(listOf("artist:someone", "female:full_color")))
        compose.setContent {
            IrisTheme(themeMode = "dark") {
                IrisSearchBar(input.value, { input.value = it }, {}, Favorites(), emptyList(), {}, suggestionProvider = { emptyList() })
            }
        }
        compose.onNodeWithTag("tag-draft").performClick().performKeyInput { pressKey(Key.Backspace) }
        compose.runOnIdle {
            assertEquals(listOf("artist:someone"), input.value.tags)
            assertEquals("female:full color", input.value.draft)
        }
    }

    @Test fun clearAllAlsoResetsTheSubmittedSearch() {
        val input = mutableStateOf(SearchInput(listOf("artist:someone")))
        var submitted: SearchInput? = null
        compose.setContent {
            IrisTheme(themeMode = "dark") {
                IrisSearchBar(input.value, { input.value = it }, { submitted = it }, Favorites(), emptyList(), {}, suggestionProvider = { emptyList() })
            }
        }
        compose.onNodeWithTag("clear-tags").performClick()
        compose.runOnIdle { assertTrue(input.value.isEmpty); assertTrue(submitted!!.isEmpty) }
    }

}
