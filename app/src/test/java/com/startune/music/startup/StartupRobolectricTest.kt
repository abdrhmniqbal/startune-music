package com.startune.music.startup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.startune.music.MainActivity
import com.startune.music.data.database.MIGRATION_15_16
import com.startune.music.data.database.MIGRATION_16_17
import com.startune.music.data.database.StartuneDatabase
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Startup regression tests. The 2.0.2 test build after Tier 3 force closed immediately on
 * open on a real device while compile, unit tests and release assemble were all green, so
 * these run the real Application, MainActivity and the v15 to v17 database upgrade.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StartupRobolectricTest {

    @Test
    fun `main activity creates on a fresh install`() {
        // create() only: setup() also makes the activity visible, which binds the media
        // controller service and trips a Robolectric shadow NPE unrelated to the app.
        val controller = Robolectric.buildActivity(MainActivity::class.java).create()
        controller.pause().stop().destroy()
    }

    @Test
    fun `monochrome mark is not an adaptive icon`() {
        // painterResource and notification small icons load R.mipmap.ic_launcher_monochrome;
        // an adaptive-icon XML under that name crashed startup with "Only VectorDrawables
        // and rasterized asset types are supported".
        val context = ApplicationProvider.getApplicationContext<Context>()
        val drawable = context.getDrawable(com.startune.music.R.mipmap.ic_launcher_monochrome)
        check(drawable !is android.graphics.drawable.AdaptiveIconDrawable) {
            "ic_launcher_monochrome must stay a raster or vector drawable"
        }
    }

    @Test
    fun `database upgrades from v15 to v17 with navidrome rows`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = context.getDatabasePath("startune_database_migration_test")
        dbFile.parentFile?.mkdirs()
        listOf("", "-wal", "-shm", "-journal").forEach { suffix ->
            File(dbFile.path + suffix).delete()
        }

        createV15Database(dbFile)

        val database = Room.databaseBuilder(
            context,
            StartuneDatabase::class.java,
            "startune_database_migration_test"
        )
            .addCallback(StartuneDatabase.createRuntimeArtifactsCallback())
            .addMigrations(MIGRATION_15_16, MIGRATION_16_17)
            .allowMainThreadQueries()
            .build()
        // Opening runs the migrations and Room's schema verification.
        database.openHelper.writableDatabase
        database.close()
    }

    private fun createV15Database(dbFile: File) {
        val schemaText = javaClass.classLoader
            ?.getResourceAsStream("schema15.json")
            ?.bufferedReader()
            ?.readText()
            ?: error("schema15.json test resource missing")
        val database = JSONObject(schemaText).getJSONObject("database")
        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqlite.use { db ->
            val entities = database.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices")
                if (indices != null) {
                    for (j in 0 until indices.length()) {
                        db.execSQL(
                            indices.getJSONObject(j).getString("createSql")
                                .replace("\${TABLE_NAME}", table)
                        )
                    }
                }
            }
            val views = database.optJSONArray("views")
            if (views != null) {
                for (i in 0 until views.length()) {
                    val view = views.getJSONObject(i)
                    db.execSQL(
                        view.getString("createSql")
                            .replace("\${VIEW_NAME}", view.getString("viewName"))
                    )
                }
            }
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS room_master_table " +
                    "(id INTEGER PRIMARY KEY, identity_hash TEXT)"
            )
            db.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, ?)",
                arrayOf(database.getString("identityHash"))
            )
            db.execSQL(
                "INSERT INTO navidrome_songs (id, navidrome_id, playlist_id, title, artist, " +
                    "album, duration, track_number, disc_number, year, path, date_added) " +
                    "VALUES ('__library___42', '42', '__library__', 'Song', 'Artist', " +
                    "'Album', 180000, 1, 1, 2024, '/music/song.flac', 1700000000000)"
            )
            db.execSQL(
                "INSERT INTO navidrome_playlists (id, name, song_count, duration, public, " +
                    "last_sync_time) VALUES ('pl-1', 'Mix', 3, 540000, 0, 1700000000000)"
            )
            db.version = 15
        }
    }
}
