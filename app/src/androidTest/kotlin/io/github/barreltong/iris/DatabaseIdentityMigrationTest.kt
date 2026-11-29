package io.github.barreltong.iris

import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.barreltong.iris.data.DatabaseHelper
import java.io.File
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseIdentityMigrationTest {
    @Test fun legacyDatabaseIsRenamedAndUpgradedWithoutLosingAnyStoredCategory() = isolated { directory, context ->
        val legacy = File(directory, "donggong.db")
        SQLiteDatabase.openOrCreateDatabase(legacy, null).use { seed(it, version = 3, artist = "saved_artist") }
        DatabaseHelper(context).use { helper ->
            val db = helper.writableDatabase
            assertEquals(File(directory, "iris.db").path, db.path)
            assertEquals(4, db.version)
            assertFalse(legacy.exists())
            assertEquals("saved_artist", scalar(db, "SELECT value FROM favorites WHERE type='artist'"))
            assertEquals("saved_circle", scalar(db, "SELECT value FROM favorites WHERE type='group'"))
            assertEquals("8123456", scalar(db, "SELECT value FROM favorites WHERE type='gallery'"))
            assertEquals("webtoon", scalar(db, "SELECT value FROM settings WHERE key='readerMode'"))
            assertEquals("8123456", scalar(db, "SELECT id FROM recent_viewed"))
            assertEquals("{\"id\":8123456}", scalar(db, "SELECT json FROM gallery_cache"))
            assertEquals("female:full_color", scalar(db, "SELECT query FROM recent_searches"))
            db.rawQuery("SELECT tokens_json FROM recent_searches", null).use { assertTrue(it.moveToFirst()); assertTrue(it.isNull(0)) }
            db.execSQL("UPDATE settings SET value='horizontal' WHERE key='readerMode'")
        }
        DatabaseHelper(context).use { helper ->
            assertEquals("horizontal", scalar(helper.writableDatabase, "SELECT value FROM settings WHERE key='readerMode'"))
        }
    }

    @Test fun committedWalPagesAreRecoveredBeforeTheDatabaseIsRenamed() = isolated { directory, context ->
        val source = File(directory, "source.db")
        val legacy = File(directory, "donggong.db")
        SQLiteDatabase.openOrCreateDatabase(source, null).use { db ->
            assertTrue(db.enableWriteAheadLogging())
            db.rawQuery("PRAGMA wal_autocheckpoint=0", null).use { assertTrue(it.moveToFirst()) }
            seed(db, version = 4, artist = "artist_in_wal")
            val wal = File(source.path + "-wal")
            assertTrue(wal.length() > 0)
            // Snapshot a committed WAL database before a clean connection close/checkpoint.
            source.copyTo(legacy)
            wal.copyTo(File(legacy.path + "-wal"))
        }
        DatabaseHelper(context).use { helper ->
            val db = helper.writableDatabase
            assertEquals("artist_in_wal", scalar(db, "SELECT value FROM favorites WHERE type='artist'"))
            assertEquals("[\"female:full_color\"]", scalar(db, "SELECT tokens_json FROM recent_searches"))
            assertEquals("ok", scalar(db, "PRAGMA quick_check"))
        }
        assertFalse(legacy.exists())
        assertFalse(File(legacy.path + "-wal").exists())
    }

    @Test fun existingIrisDatabaseIsNeverOverwrittenByALegacyDatabase() = isolated { directory, context ->
        SQLiteDatabase.openOrCreateDatabase(File(directory, "donggong.db"), null).use { seed(it, 4, "legacy_artist") }
        SQLiteDatabase.openOrCreateDatabase(File(directory, "iris.db"), null).use { seed(it, 4, "current_artist") }
        DatabaseHelper(context).use { helper ->
            assertEquals("current_artist", scalar(helper.writableDatabase, "SELECT value FROM favorites WHERE type='artist'"))
        }
        assertTrue(File(directory, "donggong.db").exists())
    }

    private fun seed(db: SQLiteDatabase, version: Int, artist: String) {
        db.execSQL("CREATE TABLE favorites(type TEXT, value TEXT, PRIMARY KEY(type,value))")
        db.execSQL("CREATE TABLE settings(key TEXT PRIMARY KEY, value TEXT)")
        db.execSQL("CREATE TABLE recent_viewed(id INTEGER PRIMARY KEY, timestamp INTEGER)")
        db.execSQL("CREATE TABLE gallery_cache(id INTEGER PRIMARY KEY, json TEXT, timestamp INTEGER)")
        db.execSQL("CREATE TABLE recent_searches(query TEXT PRIMARY KEY, timestamp INTEGER${if (version >= 4) ", tokens_json TEXT" else ""})")
        db.execSQL("INSERT INTO favorites VALUES('artist',?)", arrayOf(artist))
        db.execSQL("INSERT INTO favorites VALUES('group','saved_circle'),('gallery','8123456')")
        db.execSQL("INSERT INTO settings VALUES('readerMode','webtoon')")
        db.execSQL("INSERT INTO recent_viewed VALUES(8123456,1234)")
        db.execSQL("INSERT INTO gallery_cache VALUES(8123456,'{\"id\":8123456}',1234)")
        if (version >= 4) db.execSQL("INSERT INTO recent_searches VALUES('female:full_color',1234,'[\"female:full_color\"]')")
        else db.execSQL("INSERT INTO recent_searches VALUES('female:full_color',1234)")
        db.version = version
    }

    private fun scalar(db: SQLiteDatabase, sql: String): String = db.rawQuery(sql, null).use {
        assertTrue(it.moveToFirst()); it.getString(0)
    }

    private fun isolated(block: (File, Context) -> Unit) {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(app.cacheDir, "database-identity-${UUID.randomUUID()}").apply { mkdirs() }
        val context = object : ContextWrapper(app) {
            override fun getDatabasePath(name: String): File = File(directory, name)
        }
        try { block(directory, context) } finally { directory.deleteRecursively() }
    }
}
