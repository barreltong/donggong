package io.github.barreltong.iris

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.barreltong.iris.data.Favorites
import io.github.barreltong.iris.data.Gallery
import io.github.barreltong.iris.ui.components.GalleryCard
import io.github.barreltong.iris.ui.screens.FavoritesScreen
import io.github.barreltong.iris.ui.theme.IrisTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FavoriteGallerySearchTest {
    @get:Rule val compose = createComposeRule()

    @Test fun searchIncludesSavedGalleriesBeyondTheInitialPageAndStaysInFavorites() {
        val ids = (1L..26L).toList()
        val galleries = ids.associateWith { id -> Gallery(id, title = "Saved $id", tags = listOf(if (id == 26L) "male:solo" else "female:solo")) }
        val requested = mutableListOf<List<Long>>()
        var escapedToHome = false
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            IrisTheme(themeMode = "dark") {
                FavoritesScreen(Favorites(galleries = ids.toSet()), { _, _, _ -> }, { _, _ -> }, { escapedToHome = true },
                    cachedGalleries = { requested.add(it); it.associateWith { id -> galleries.getValue(id) } },
                    galleryDetail = { error("All fixtures are cached") }, tagSuggestions = { emptyList() })
            }
        }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Saved 1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("tag-draft").performTextInput("male:solo")
        compose.onNodeWithTag("tag-draft").performImeAction()
        compose.onNodeWithTag("favorite-match-count").assertTextEquals("검색 결과 1개")
        compose.onNodeWithText("Saved 26").assertExists()
        compose.runOnIdle { assertTrue(requested.any { 26L in it }); assertFalse(escapedToHome) }
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag("favorite-match-count").assertTextEquals("검색 결과 1개")
        compose.onNodeWithText("Saved 26").assertExists()
        compose.onNodeWithTag("clear-tags").performClick()
        compose.onNodeWithTag("favorite-match-count").assertDoesNotExist()
        compose.onNodeWithText("Saved 1").assertExists()
    }

    @Test fun paginationCountsOnlyMatchingSavedGalleries() {
        val ids = (1L..60L).toList()
        val galleries = ids.associateWith { Gallery(it, title = "Saved $it", tags = listOf(if (it % 2L == 0L) "male:solo" else "female:solo")) }
        compose.setContent {
            IrisTheme(themeMode = "dark") {
                FavoritesScreen(Favorites(galleries = ids.toSet()), { _, _, _ -> }, { _, _ -> }, {}, listingMode = "pagination", cardViewMode = "grid",
                    cachedGalleries = { it.associateWith { id -> galleries.getValue(id) } }, galleryDetail = { error("Cached") }, tagSuggestions = { emptyList() })
            }
        }
        compose.onNodeWithTag("tag-draft").performTextInput("male:solo")
        compose.onNodeWithTag("tag-draft").performImeAction()
        compose.onNodeWithTag("favorite-match-count").assertTextEquals("검색 결과 30개")
        compose.onNodeWithText("1 / 2").assertExists()
        compose.onNodeWithContentDescription("Next Page").performClick()
        compose.onNodeWithText("2 / 2").assertExists()
        compose.onNodeWithText("Saved 52").assertExists()
        compose.onNodeWithText("Saved 51").assertDoesNotExist()
    }

    @Test fun missingMetadataIsReportedAndRetryCanCompleteTheSearch() {
        var ready = false
        val first = Gallery(1, title = "Saved 1", tags = listOf("female:solo"))
        val second = Gallery(2, title = "Saved 2", tags = listOf("female:solo"))
        compose.setContent {
            IrisTheme(themeMode = "dark") {
                FavoritesScreen(Favorites(galleries = setOf(1, 2)), { _, _, _ -> }, { _, _ -> }, {},
                    cachedGalleries = { mapOf(1L to first) }, galleryDetail = { if (ready) second else Gallery(it, isError = true) }, tagSuggestions = { emptyList() })
            }
        }
        compose.onNodeWithTag("tag-draft").performTextInput("female:solo")
        compose.onNodeWithTag("tag-draft").performImeAction()
        compose.onNodeWithText("작품 1개를 확인하지 못했습니다").assertExists()
        compose.runOnIdle { ready = true }
        compose.onNodeWithText("다시 시도").performClick()
        compose.onNodeWithTag("favorite-match-count").assertTextEquals("검색 결과 2개")
    }

    @Test fun thumbnailTapsOpenReaderInEveryCardLayout() {
        val mode = mutableStateOf("compact")
        var reads = 0
        var details = 0
        compose.setContent {
            IrisTheme(themeMode = "dark") {
                GalleryCard(Gallery(7, title = "Sample"), false, {}, { reads++ }, {}, onLongClick = { details++ }, viewMode = mode.value)
            }
        }
        for (layout in listOf("compact", "detailed", "grid")) {
            compose.runOnIdle { mode.value = layout }
            compose.onNodeWithTag("gallery-cover:7", useUnmergedTree = true).performClick()
        }
        compose.runOnIdle { assertEquals(3, reads); assertEquals(0, details) }
    }
}
