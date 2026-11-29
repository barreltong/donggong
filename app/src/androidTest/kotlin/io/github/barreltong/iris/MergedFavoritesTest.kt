package io.github.barreltong.iris

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.barreltong.iris.data.Favorites
import io.github.barreltong.iris.ui.screens.FavoritesScreen
import io.github.barreltong.iris.ui.theme.IrisTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MergedFavoritesTest {
    @get:Rule val compose = createComposeRule()

    @Test fun savedArtistsAndCirclesAreAvailableInsideFavoritesAndKeepTheirActions() {
        val favorites = mutableStateOf(Favorites(artists = setOf("sample_artist"), groups = setOf("sample_circle")))
        var searched = ""
        compose.setContent {
            IrisTheme(themeMode = "dark") {
                FavoritesScreen(favorites.value, { type, value, _ -> favorites.value = favorites.value.toggle(type, value) }, { _, _ -> }, { searched = it },
                    cachedGalleries = { emptyMap() }, galleryDetail = { error("No gallery metadata needed") }, tagSuggestions = { emptyList() })
            }
        }
        compose.onNodeWithTag("favorite-tab-artists").performClick()
        compose.onNodeWithTag("creator-item:artist:sample_artist").performClick()
        compose.runOnIdle { assertEquals("artist:sample_artist", searched) }
        compose.onNodeWithTag("favorite-tab-circles").performClick()
        compose.onNodeWithTag("creator-item:artist:sample_artist").assertDoesNotExist()
        compose.onNodeWithTag("creator-item:group:sample_circle").performClick()
        compose.runOnIdle { assertEquals("group:sample_circle", searched) }
        compose.onNodeWithTag("remove-creator:group:sample_circle", useUnmergedTree = true).performClick()
        compose.runOnIdle { assertTrue(favorites.value.groups.isEmpty()); assertEquals(setOf("sample_artist"), favorites.value.artists) }
        compose.onNodeWithTag("creator-item:group:sample_circle").assertDoesNotExist()
        compose.onNodeWithTag("favorite-tab-artists").performClick()
        compose.onNodeWithTag("creator-item:artist:sample_artist").assertExists()
    }

    @Test fun selectedCreatorCategorySurvivesRestoration() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            IrisTheme(themeMode = "dark") {
                FavoritesScreen(Favorites(artists = setOf("sample_artist"), groups = setOf("sample_circle")), { _, _, _ -> }, { _, _ -> }, {},
                    cachedGalleries = { emptyMap() }, galleryDetail = { error("No gallery metadata needed") }, tagSuggestions = { emptyList() })
            }
        }
        compose.onNodeWithTag("favorite-tab-circles").performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag("creator-item:group:sample_circle").assertExists()
        compose.onNodeWithTag("creator-item:artist:sample_artist").assertDoesNotExist()
        compose.onNodeWithTag("favorite-tab-galleries").performClick()
        compose.onNodeWithTag("tag-draft").assertExists()
    }
}
