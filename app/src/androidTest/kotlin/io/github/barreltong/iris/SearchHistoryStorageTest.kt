package io.github.barreltong.iris

import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.barreltong.iris.data.DatabaseHelper
import io.github.barreltong.iris.data.DbManager
import io.github.barreltong.iris.data.SearchInput
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SearchHistoryStorageTest {
    @Test fun structuredHistorySurvivesDiskStorageAndIdsAreExcluded() = runBlocking {
        val marker = "capsule_${UUID.randomUUID()}"
        val input = SearchInput(listOf(marker, "plain", "female:full_color"))
        try {
            DbManager.addRecentSearch(input)
            val entry = DbManager.getRecentSearches().first { it.query == input.query }
            assertEquals(input.tags, entry.input().tags)
            val before = DbManager.getRecentSearches()
            DbManager.addRecentSearch(SearchInput(listOf("8123456789")))
            assertEquals(before, DbManager.getRecentSearches())
        } finally { DbManager.removeRecentSearch(input.query) }
    }

    @Test fun versionThreeDatabaseUpgradesWithoutLosingFavoritesOrLegacyHistory() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(app.cacheDir, "schema-test-${UUID.randomUUID()}").apply { mkdirs() }
        val file = File(directory, "iris.db")
        val context = object : ContextWrapper(app) {
            override fun getDatabasePath(name: String): File = File(directory, name)
        }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE favorites(type TEXT, value TEXT, PRIMARY KEY(type,value))")
            db.execSQL("INSERT INTO favorites VALUES('artist','saved_artist')")
            db.execSQL("CREATE TABLE recent_searches(query TEXT PRIMARY KEY, timestamp INTEGER)")
            db.execSQL("INSERT INTO recent_searches VALUES('female:full_color',1)")
            db.version = 3
        }
        val helper = DatabaseHelper(context)
        try {
            val db = helper.writableDatabase
            assertEquals(4, db.version)
            db.rawQuery("SELECT value FROM favorites", null).use { assertTrue(it.moveToFirst()); assertEquals("saved_artist", it.getString(0)) }
            db.rawQuery("SELECT query,tokens_json FROM recent_searches", null).use {
                assertTrue(it.moveToFirst()); assertEquals("female:full_color", it.getString(0)); assertTrue(it.isNull(1))
            }
        } finally { helper.close(); directory.deleteRecursively() }
    }
}
