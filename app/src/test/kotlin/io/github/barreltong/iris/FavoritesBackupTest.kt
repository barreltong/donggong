package io.github.barreltong.iris

import io.github.barreltong.iris.data.Favorites
import io.github.barreltong.iris.data.FavoritesBackup
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class FavoritesBackupTest {
    @Test fun irisBackupRoundTripRetainsEveryFavoriteCategoryAndTheCompatibleSchema() {
        val favorites = Favorites(galleries = linkedSetOf(8123456, 9234567), artists = setOf("some_artist"),
            groups = setOf("saved_circle"), characters = setOf("캐릭터"), parodys = setOf("sample_series"),
            languages = setOf("korean"), tags = setOf("female:full_color", "male:glasses", "tag:comedy"))
        val encoded = FavoritesBackup.encode(favorites)
        assertEquals(favorites, FavoritesBackup.decode(encoded))
        assertEquals(setOf("favoriteId", "favoriteArtist", "favoriteGroup", "favoriteCharacter", "favoriteParody", "favoriteLanguage", "favoriteTag"),
            Json.parseToJsonElement(encoded).jsonObject.keys)
    }

    @Test fun earlierBackupCanBeImportedAndExportedAgainWithoutLosingItsData() {
        val legacy = """{"favoriteId":[8123456],"favoriteArtist":["saved_artist"],"favoriteTag":["female:full_color"],"favoriteLanguage":["korean"],"favoriteGroup":["saved_circle"],"favoriteParody":["sample_series"],"favoriteCharacter":["sample_character"]}"""
        val favorites = FavoritesBackup.decode(legacy)
        assertNotNull(favorites)
        assertEquals(setOf("saved_artist"), favorites!!.artists)
        assertEquals(setOf("saved_circle"), favorites.groups)
        assertEquals(favorites, FavoritesBackup.decode(FavoritesBackup.encode(favorites)))
    }

    @Test fun pupilImportKeepsGalleryAndCreatorAndGenderTagCategories() {
        val pupil = """{"favorites":[8123456],"favorite_tags":[{"area":"artist","tag":"some artist"},{"area":"group","tag":"saved circle"},{"area":"female","tag":"full color"},{"area":"male","tag":"glasses"}]}"""
        val favorites = FavoritesBackup.decode(pupil)!!
        assertEquals(setOf(8123456L), favorites.galleries)
        assertEquals(setOf("some_artist"), favorites.artists)
        assertEquals(setOf("saved_circle"), favorites.groups)
        assertEquals(setOf("female:full_color", "male:glasses"), favorites.tags)
        assertEquals(favorites, FavoritesBackup.decode(FavoritesBackup.encode(favorites)))
    }
}
