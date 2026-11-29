package io.github.barreltong.iris

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.barreltong.iris.data.Favorites
import io.github.barreltong.iris.data.SearchInput
import io.github.barreltong.iris.data.TagSuggestion
import io.github.barreltong.iris.ui.components.IrisSearchBar
import io.github.barreltong.iris.ui.screens.FavoritesScreen
import io.github.barreltong.iris.ui.theme.IrisTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ArtistAutocompleteTest {
    @get:Rule val compose = createComposeRule()

    @Test fun namespaceOnlyAndSingleCharacterAndSpacedNameReachTheArtistProvider() {
        val input = mutableStateOf(SearchInput(listOf("group:saved_circle")))
        val requests = mutableListOf<String>()
        compose.setContent {
            IrisTheme(themeMode = "dark") {
                IrisSearchBar(input.value, { input.value = it }, {}, Favorites(), emptyList(), {}, suggestionProvider = {
                    requests += it
                    if (it.startsWith("artist:")) listOf(TagSuggestion("alpha_artist", 42, "artist")) else emptyList()
                })
            }
        }
        compose.onNodeWithTag("tag-draft").performTextInput("artist:")
        compose.waitUntil(5000) { requests.contains("artist:") }
        compose.onNodeWithText("artist:alpha artist").assertExists()
        compose.onNodeWithTag("tag-draft").performTextReplacement("artist:a")
        compose.waitUntil(5000) { requests.contains("artist:a") }
        compose.onNodeWithTag("tag-draft").performTextReplacement("artist:alpha ar")
        compose.waitUntil(5000) { requests.contains("artist:alpha_ar") }
        compose.onNodeWithText("artist:alpha artist").performClick()
        compose.runOnIdle {
            assertEquals(listOf("group:saved_circle", "artist:alpha_artist"), input.value.tags)
            assertEquals("", input.value.draft)
        }
    }

    @Test fun artistCompletionAfterAnotherDraftRetainsPreviousAndNegativeTags() {
        val input = mutableStateOf(SearchInput(listOf("language:korean")))
        val requests = mutableListOf<String>()
        compose.setContent {
            IrisTheme(themeMode = "dark") {
                IrisSearchBar(input.value, { input.value = it }, {}, Favorites(), emptyList(), {}, suggestionProvider = {
                    requests += it
                    if (it == "artist:alpha_ar") listOf(TagSuggestion("alpha_artist", 42, "artist")) else emptyList()
                })
            }
        }
        compose.onNodeWithTag("tag-draft").performTextInput("female:full color -artist:alpha ar")
        compose.waitUntil(5000) { requests.contains("artist:alpha_ar") }
        compose.onNodeWithText("artist:alpha artist").performClick()
        compose.runOnIdle { assertEquals(listOf("language:korean", "female:full_color", "-artist:alpha_artist"), input.value.tags) }
    }

    @Test fun savedGallerySearchUsesTheSameArtistAutocomplete() {
        val requests = mutableListOf<String>()
        compose.setContent {
            IrisTheme(themeMode = "dark") {
                FavoritesScreen(Favorites(), { _, _, _ -> }, { _, _ -> }, {},
                    cachedGalleries = { emptyMap() }, galleryDetail = { error("검사 중 작품 정보 요청이 발생했습니다") }, tagSuggestions = {
                        requests += it
                        if (it == "artist:alpha_ar") listOf(TagSuggestion("alpha_artist", 42, "artist")) else emptyList()
                    })
            }
        }
        compose.onNodeWithTag("tag-draft").performTextInput("artist:alpha ar")
        compose.waitUntil(5000) { requests.contains("artist:alpha_ar") }
        compose.onNodeWithText("artist:alpha artist").performClick()
        compose.onNodeWithTag("tag-chip:artist:alpha_artist").assertExists()
    }

    @Test fun suggestionPriorityFollowsTheProviderRatherThanCountOrName() {
        val input = mutableStateOf(SearchInput())
        compose.setContent {
            IrisTheme(themeMode = "dark") {
                IrisSearchBar(input.value, { input.value = it }, {}, Favorites(), emptyList(), {}, suggestionProvider = {
                    listOf(TagSuggestion("zeta", 4, "artist"), TagSuggestion("unrelated", 9000, "tag"),
                        TagSuggestion("alpha", 999, "artist"), TagSuggestion("zeta", 4, "artist"), TagSuggestion("beta", 17, "artist"))
                })
            }
        }
        compose.onNodeWithTag("tag-draft").performTextInput("artist:a")
        compose.waitUntil(5000) { compose.onAllNodesWithText("artist:beta").fetchSemanticsNodes().isNotEmpty() }
        val zeta = compose.onNodeWithText("artist:zeta").fetchSemanticsNode().positionInRoot.y
        val alpha = compose.onNodeWithText("artist:alpha").fetchSemanticsNode().positionInRoot.y
        val beta = compose.onNodeWithText("artist:beta").fetchSemanticsNode().positionInRoot.y
        assertTrue(zeta < alpha && alpha < beta)
        compose.onNodeWithText("tag:unrelated").assertDoesNotExist()
    }
}
