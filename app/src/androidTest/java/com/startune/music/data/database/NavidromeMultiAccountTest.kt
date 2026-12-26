package com.startune.music.data.database

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/**
 * Multi-server Navidrome storage: the v16 to v17 migration keeps the single-server rows
 * under the sentinel account, and two accounts can hold the same song and playlist ids
 * without seeing each other's rows.
 */
@RunWith(AndroidJUnit4::class)
class NavidromeMultiAccountTest {

    private lateinit var db: StartuneDatabase
    private lateinit var dao: NavidromeDao

    @Before
    fun createDb() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, StartuneDatabase::class.java)
            .addCallback(StartuneDatabase.createRuntimeArtifactsCallback())
            .allowMainThreadQueries()
            .build()
        dao = db.navidromeDao()
    }

    @After
    @Throws(IOException::class)
    fun closeDb() {
        db.close()
    }

    private fun song(accountId: String, playlistId: String, title: String) =
        NavidromeSongEntity(
            accountId = accountId,
            id = "${playlistId}_42",
            navidromeId = "42",
            playlistId = playlistId,
            title = title,
            artist = "Artist",
            artistId = "a1",
            albumArtist = null,
            album = "Album",
            albumId = "al1",
            coverArtId = "cov1",
            duration = 180_000L,
            trackNumber = 1,
            discNumber = 1,
            year = 2024,
            genre = null,
            bitRate = 320,
            mimeType = "audio/mpeg",
            suffix = "mp3",
            path = "/music/song.mp3",
            dateAdded = 111L
        )

    private fun playlist(accountId: String, name: String) = NavidromePlaylistEntity(
        accountId = accountId,
        id = "pl1",
        name = name,
        comment = null,
        owner = "iqbal",
        coverArtId = null,
        songCount = 1,
        duration = 180_000L,
        public = false,
        lastSyncTime = 222L
    )

    @Test
    fun twoAccountsHoldTheSameIdsWithoutColliding() = runTest {
        val accountA = "aaaaaaaaaaaaaaaa"
        val accountB = "bbbbbbbbbbbbbbbb"
        dao.insertSongs(
            listOf(
                song(accountA, "__library__", "Song from A"),
                song(accountB, "__library__", "Song from B"),
                song(accountA, "pl1", "Song from A"),
                song(accountB, "pl1", "Song from B")
            )
        )
        dao.insertPlaylists(listOf(playlist(accountA, "Favs A"), playlist(accountB, "Favs B")))

        assertThat(dao.getAllNavidromeSongsList(accountA).map { it.title }.toSet())
            .containsExactly("Song from A")
        assertThat(dao.getAllNavidromeSongsList(accountB).map { it.title }.toSet())
            .containsExactly("Song from B")
        assertThat(dao.getAllPlaylists(accountA).first().single().name).isEqualTo("Favs A")
        assertThat(dao.getSongByNavidromeId(accountB, "42")?.title).isEqualTo("Song from B")

        // Replacing one account's library and clearing the other leaves the first intact.
        dao.replaceLibrarySongs(accountA, listOf(song(accountA, "__library__", "New A")))
        assertThat(dao.getLibrarySongCountOnce(accountB)).isEqualTo(1)
        dao.clearAccount(accountB)
        assertThat(dao.getAllNavidromeSongsList(accountB)).isEmpty()
        assertThat(dao.getAllPlaylistsList(accountB)).isEmpty()
        assertThat(dao.getAllNavidromeSongsList(accountA)).isNotEmpty()
        assertThat(dao.getAllPlaylistsList(accountA)).hasSize(1)
    }

    @Test
    fun sentinelRowsAreClaimedForTheMigratedAccountOnly() = runTest {
        dao.insertSongs(listOf(song("", "__library__", "Legacy song")))
        dao.insertPlaylists(listOf(playlist("", "Legacy playlist")))
        assertThat(dao.countUnclaimedLegacyRows()).isEqualTo(2)

        val claimed = dao.claimLegacyRows("aaaaaaaaaaaaaaaa")
        assertThat(claimed).isEqualTo(2)
        assertThat(dao.countUnclaimedLegacyRows()).isEqualTo(0)
        assertThat(dao.getAllNavidromeSongsList("aaaaaaaaaaaaaaaa")).hasSize(1)
        assertThat(dao.getAllNavidromeSongsList("bbbbbbbbbbbbbbbb")).isEmpty()
    }

    @Test
    fun migrationFrom16To17PreservesRowsUnderTheSentinelAccount() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(16) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        // The v16 shape, as created by MIGRATION_11_12.
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `navidrome_songs` (`id` TEXT NOT NULL, " +
                                "`navidrome_id` TEXT NOT NULL, `playlist_id` TEXT NOT NULL, " +
                                "`title` TEXT NOT NULL, `artist` TEXT NOT NULL, " +
                                "`artist_id` TEXT, `album_artist` TEXT, `album` TEXT NOT NULL, " +
                                "`album_id` TEXT, `cover_art_id` TEXT, " +
                                "`duration` INTEGER NOT NULL, `track_number` INTEGER NOT NULL, " +
                                "`disc_number` INTEGER NOT NULL, `year` INTEGER NOT NULL, " +
                                "`genre` TEXT, `bitRate` INTEGER, `mime_type` TEXT, " +
                                "`suffix` TEXT, `path` TEXT NOT NULL, " +
                                "`date_added` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `navidrome_playlists` " +
                                "(`id` TEXT NOT NULL, `name` TEXT NOT NULL, `comment` TEXT, " +
                                "`owner` TEXT, `cover_art_id` TEXT, " +
                                "`song_count` INTEGER NOT NULL, `duration` INTEGER NOT NULL, " +
                                "`public` INTEGER NOT NULL, `last_sync_time` INTEGER NOT NULL, " +
                                "PRIMARY KEY(`id`))"
                        )
                    }

                    override fun onUpgrade(
                        db: SupportSQLiteDatabase,
                        oldVersion: Int,
                        newVersion: Int
                    ) = Unit
                })
                .build()
        )
        val database = helper.writableDatabase
        database.execSQL(
            "INSERT INTO navidrome_songs VALUES ('__library___42', '42', '__library__', " +
                "'Song', 'Artist', 'a1', 'Album Artist', 'Album', 'al1', 'cov1', 180000, " +
                "1, 1, 2024, 'Rock', 320, 'audio/mpeg', 'mp3', '/music/song.mp3', 111)"
        )
        database.execSQL(
            "INSERT INTO navidrome_playlists VALUES ('pl1', 'Favs', NULL, 'iqbal', NULL, " +
                "1, 180000, 0, 222)"
        )

        MIGRATION_16_17.migrate(database)

        database.query(
            "SELECT account_id, id, navidrome_id, title, album_artist, bitRate " +
                "FROM navidrome_songs"
        ).use { cursor ->
            assertThat(cursor.moveToFirst()).isTrue()
            assertThat(cursor.getString(0)).isEqualTo("")
            assertThat(cursor.getString(1)).isEqualTo("__library___42")
            assertThat(cursor.getString(2)).isEqualTo("42")
            assertThat(cursor.getString(3)).isEqualTo("Song")
            assertThat(cursor.getString(4)).isEqualTo("Album Artist")
            assertThat(cursor.getInt(5)).isEqualTo(320)
            assertThat(cursor.moveToNext()).isFalse()
        }
        database.query("SELECT account_id, id, name FROM navidrome_playlists").use { cursor ->
            assertThat(cursor.moveToFirst()).isTrue()
            assertThat(cursor.getString(0)).isEqualTo("")
            assertThat(cursor.getString(1)).isEqualTo("pl1")
            assertThat(cursor.getString(2)).isEqualTo("Favs")
        }
        // The composite key now lets a second account hold the same row id.
        database.execSQL(
            "INSERT INTO navidrome_songs SELECT 'bbbbbbbbbbbbbbbb', id, navidrome_id, " +
                "playlist_id, title, artist, artist_id, album_artist, album, album_id, " +
                "cover_art_id, duration, track_number, disc_number, year, genre, bitRate, " +
                "mime_type, suffix, path, date_added FROM navidrome_songs"
        )
        database.query("SELECT COUNT(*) FROM navidrome_songs").use { cursor ->
            assertThat(cursor.moveToFirst()).isTrue()
            assertThat(cursor.getInt(0)).isEqualTo(2)
        }
        // Running the migration again against the new shape keeps the rows.
        MIGRATION_16_17.migrate(database)
        database.query("SELECT COUNT(*) FROM navidrome_songs").use { cursor ->
            assertThat(cursor.moveToFirst()).isTrue()
            assertThat(cursor.getInt(0)).isEqualTo(2)
        }
        helper.close()
    }
}
