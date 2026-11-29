package io.github.barreltong.iris

import io.github.barreltong.iris.data.FavoriteTagFilter
import io.github.barreltong.iris.data.Gallery
import org.junit.Assert.*
import org.junit.Test

class FavoriteTagFilterTest {
    private val gallery = Gallery(1, artists = listOf("Some Artist"), groups = listOf("the_circle"),
        parodys = listOf("a_series"), characters = listOf("hero"), language = "korean",
        tags = listOf("female:solo", "female:full color", "tag:monochrome"))

    @Test fun genderNamespacesAreExact() {
        assertTrue(FavoriteTagFilter.matches(gallery, listOf("female:solo")))
        assertFalse(FavoriteTagFilter.matches(gallery, listOf("male:solo")))
        assertFalse(FavoriteTagFilter.matches(gallery, listOf("tag:solo")))
    }
    @Test fun generalTagsAndSpacedValuesMatchWithoutSubstringFalsePositives() {
        assertTrue(FavoriteTagFilter.matches(gallery, listOf("monochrome", "full_color")))
        assertTrue(FavoriteTagFilter.matches(gallery, listOf("female:full color")))
        assertFalse(FavoriteTagFilter.matches(gallery, listOf("color")))
        assertFalse(FavoriteTagFilter.matches(gallery, listOf("chrome")))
    }
    @Test fun multipleTagsUseAndAndNegativeTagsExclude() {
        assertTrue(FavoriteTagFilter.matches(gallery, listOf("female:solo", "-male:solo", "monochrome")))
        assertFalse(FavoriteTagFilter.matches(gallery, listOf("female:solo", "male:solo")))
        assertFalse(FavoriteTagFilter.matches(gallery, listOf("-female:solo")))
        assertTrue(FavoriteTagFilter.matches(gallery, emptyList()))
    }
    @Test fun metadataNamespacesAndAliasesAreSearchable() {
        assertTrue(FavoriteTagFilter.matches(gallery, listOf("artist:some_artist", "group:the circle", "parody:a_series", "character:hero", "language:korean")))
        assertFalse(FavoriteTagFilter.matches(gallery, listOf("language:japanese")))
    }
    @Test fun filteringNeverIntroducesGalleriesOutsideSavedIds() {
        val saved = listOf(gallery, Gallery(2, tags = listOf("male:solo")))
        assertEquals(listOf(2L), saved.filter { FavoriteTagFilter.matches(it, listOf("male:solo")) }.map { it.id })
    }
}
