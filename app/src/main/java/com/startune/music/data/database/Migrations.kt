package com.startune.music.data.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Returns true if [table] already has a column named [column].
 *
 * Platform Auto Backup can restore a database that reports the right schema version but whose
 * columns have drifted, so migrations guard each `ALTER` with this check instead of assuming a
 * bare `ADD COLUMN` is safe (see the migration notes in CLAUDE.md / CONTRIBUTING).
 */
private fun SupportSQLiteDatabase.hasColumn(table: String, column: String): Boolean {
    query("PRAGMA table_info(`$table`)").use { cursor ->
        val nameIndex = cursor.getColumnIndex("name")
        if (nameIndex < 0) return false
        while (cursor.moveToNext()) {
            if (cursor.getString(nameIndex) == column) return true
        }
    }
    return false
}

private fun SupportSQLiteDatabase.hasTable(table: String): Boolean {
    query(
        "SELECT name FROM sqlite_master WHERE type = 'table' AND name = ?",
        arrayOf(table)
    ).use { cursor -> return cursor.moveToFirst() }
}

private fun SupportSQLiteDatabase.addColumnIfMissing(table: String, column: String, ddl: String) {
    if (!hasColumn(table, column)) {
        execSQL("ALTER TABLE `$table` ADD COLUMN $ddl")
    }
}

/**
 * v1 -> v2: album-artist support for the unified library (issue #8).
 *
 * - `songs.album_artist_id`: id of the *effective* album artist (the song's `album_artist` when
 *   present, otherwise its primary track artist). Source-independent, so the "Group by Album
 *   Artist" Artists tab can collapse on it at runtime without forcing a re-sync.
 * - `navidrome_songs.album_artist` / `jellyfin_songs.album_artist`: carry the server's
 *   album-artist tag through the cloud cache so the unified projection can populate the above.
 *
 * Additive and idempotent — each column is added only when missing. `album_artist_id` is then
 * backfilled to the existing primary artist so the collapsed Artists tab is populated before the
 * next library sync recomputes precise values (e.g. collapsing compilations under one artist).
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumnIfMissing("songs", "album_artist_id", "`album_artist_id` INTEGER NOT NULL DEFAULT 0")
        db.addColumnIfMissing("navidrome_songs", "album_artist", "`album_artist` TEXT")
        db.addColumnIfMissing("jellyfin_songs", "album_artist", "`album_artist` TEXT")

        db.execSQL("UPDATE songs SET album_artist_id = artist_id WHERE album_artist_id = 0")

        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_album_artist_id` ON `songs` (`album_artist_id`)")
    }
}

/**
 * v2 -> v3: opt-in ListenBrainz scrobbling + MusicBrainz identifier storage.
 *
 * - `listenbrainz_pending_listens`: offline scrobble queue. Rows snapshot track metadata at
 *   enqueue time and are deleted on successful submission or permanent rejection.
 * - `songs.mb_recording_id` / `mb_release_id` / `mb_artist_id`: MusicBrainz identifiers, read
 *   from embedded file tags or applied via tag lookup. Scrobbles carry the recording MBID when
 *   known for better server-side matching.
 *
 * Additive and idempotent, per the Auto Backup drift guard above.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
                CREATE TABLE IF NOT EXISTS `listenbrainz_pending_listens` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `listened_at_ms` INTEGER NOT NULL,
                    `track_name` TEXT NOT NULL,
                    `artist_name` TEXT NOT NULL,
                    `release_name` TEXT,
                    `duration_ms` INTEGER,
                    `recording_mbid` TEXT,
                    `source` TEXT NOT NULL,
                    `attempts` INTEGER NOT NULL DEFAULT 0,
                    `created_at_ms` INTEGER NOT NULL
                )
            """.trimIndent()
        )

        db.addColumnIfMissing("songs", "mb_recording_id", "`mb_recording_id` TEXT")
        db.addColumnIfMissing("songs", "mb_release_id", "`mb_release_id` TEXT")
        db.addColumnIfMissing("songs", "mb_artist_id", "`mb_artist_id` TEXT")
    }
}

/**
 * v3 -> v4: audio bookmarks — named position markers inside a track (audiobooks, DJ sets,
 * podcasts), grouped per song on the Bookmarks screen.
 *
 * `audio_bookmarks` snapshots song metadata at save time so a bookmark stays presentable even
 * if the underlying song leaves the library. Additive and idempotent, per the Auto Backup
 * drift guard above.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
                CREATE TABLE IF NOT EXISTS `audio_bookmarks` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `song_id` TEXT NOT NULL,
                    `song_title` TEXT NOT NULL,
                    `artist_name` TEXT NOT NULL,
                    `album_art_uri` TEXT,
                    `title` TEXT NOT NULL,
                    `timestamp_ms` INTEGER NOT NULL,
                    `created_time` INTEGER NOT NULL
                )
            """.trimIndent()
        )
    }
}

/** v4 -> v5: app-private offline copies of Navidrome and Jellyfin tracks. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
                CREATE TABLE IF NOT EXISTS `offline_tracks` (
                    `download_id` TEXT NOT NULL,
                    `attempt_id` TEXT NOT NULL,
                    `song_id` TEXT NOT NULL,
                    `source_uri` TEXT NOT NULL,
                    `provider` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `mime_type` TEXT,
                    `local_path` TEXT,
                    `state` TEXT NOT NULL,
                    `bytes_downloaded` INTEGER NOT NULL,
                    `total_bytes` INTEGER,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `error_message` TEXT,
                    PRIMARY KEY(`download_id`)
                )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_offline_tracks_source_uri` " +
                "ON `offline_tracks` (`source_uri`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_offline_tracks_song_id` " +
                "ON `offline_tracks` (`song_id`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_offline_tracks_state` " +
                "ON `offline_tracks` (`state`)"
        )
    }
}

/**
 * v5 -> v6: playlist positions are unique, while song ids may repeat.
 *
 * M3U playlists can intentionally contain the same track more than once. The previous
 * `(playlist_id, song_id)` primary key silently collapsed those entries during persistence.
 * Existing rows are copied in their current order and assigned dense positions so even legacy
 * databases with duplicate sort values migrate without dropping a song.
 */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP TABLE IF EXISTS `playlist_songs_v6`")
        db.execSQL(
            """
                CREATE TABLE `playlist_songs_v6` (
                    `playlist_id` TEXT NOT NULL,
                    `song_id` TEXT NOT NULL,
                    `sort_order` INTEGER NOT NULL,
                    PRIMARY KEY(`playlist_id`, `sort_order`)
                )
            """.trimIndent()
        )
        db.execSQL(
            """
                INSERT INTO `playlist_songs_v6` (`playlist_id`, `song_id`, `sort_order`)
                SELECT
                    `playlist_id`,
                    `song_id`,
                    ROW_NUMBER() OVER (
                        PARTITION BY `playlist_id`
                        ORDER BY `sort_order`, `rowid`
                    ) - 1
                FROM `playlist_songs`
            """.trimIndent()
        )
        db.execSQL("DROP TABLE `playlist_songs`")
        db.execSQL("ALTER TABLE `playlist_songs_v6` RENAME TO `playlist_songs`")
        db.execSQL(
            "CREATE INDEX `index_playlist_songs_playlist_id_sort_order` " +
                "ON `playlist_songs` (`playlist_id`, `sort_order`)"
        )
        db.execSQL(
            "CREATE INDEX `index_playlist_songs_song_id` ON `playlist_songs` (`song_id`)"
        )
    }
}

/**
 * v6 -> v7: Navidrome removal (Startune v2.0.0).
 *
 * Drops the Navidrome cloud cache tables and deletes unified-library rows that came
 * from Navidrome (`source_type = 5`), plus their cross-refs, favorites and lyrics.
 * Jellyfin (`source_type = 6`) is untouched.
 */
/**
 * v7 -> v8: Last.fm (Startune v2.0.0).
 *
 * Creates the pending-scrobble queue and adds the cached artist bio columns.
 * Bio is fetched once through the proxy and stored here, so repeated artist
 * views cost no proxy usage.
 */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `lastfm_pending_scrobbles` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`listened_at_ms` INTEGER NOT NULL, " +
                "`track_name` TEXT NOT NULL, " +
                "`artist_name` TEXT NOT NULL, " +
                "`release_name` TEXT, " +
                "`duration_ms` INTEGER, " +
                "`attempts` INTEGER NOT NULL DEFAULT 0, " +
                "`created_at_ms` INTEGER NOT NULL)"
        )
        db.execSQL("ALTER TABLE `artists` ADD COLUMN `bio` TEXT")
        db.execSQL("ALTER TABLE `artists` ADD COLUMN `bio_updated_at_ms` INTEGER")
    }
}

/**
 * v8 -> v9: Play-count sort (Startune v2.0.0).
 *
 * Adds the all-time play-count column on songs. It is seeded once from
 * playback_history.json by ListeningStatsTracker and incremented on every
 * counted play, so the library and playlist lists can sort by play count
 * through the DAO instead of loading the whole history into memory.
 */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `songs` ADD COLUMN `play_count` INTEGER NOT NULL DEFAULT 0")
    }
}

/**
 * v9 -> v10: Mixes (Startune v2.0.0).
 *
 * Smart Playlists become Mixes: the playlists table gains the per-mix song
 * count, and existing smart-playlist rows are rewritten from the SMART:
 * source prefix to MIX:, keeping their previous 100-song limit. A bare
 * "SMART" source (no rule key) is left untouched; it stays recognized as a
 * mix but has no rule to refresh from.
 */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `playlists` ADD COLUMN `mix_song_count` INTEGER")
        db.execSQL("UPDATE `playlists` SET `source` = REPLACE(`source`, 'SMART:', 'MIX:') WHERE `source` LIKE 'SMART:%'")
        db.execSQL("UPDATE `playlists` SET `mix_song_count` = 100 WHERE `source` LIKE 'MIX:%'")
    }
}

val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `playlists` ADD COLUMN `mix_artist_ids` TEXT")
    }
}

/**
 * v11 -> v12: restore the Navidrome/Subsonic cloud cache tables.
 * MIGRATION_6_7 (Startune v2.0.0) dropped them when the integration was
 * removed; the v2.0.0 alignment with upstream brings it
 * back. CREATE TABLE is verbatim from upstream's Room schema v6.
 */
val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `navidrome_songs` (`id` TEXT NOT NULL, `navidrome_id` TEXT NOT NULL, `playlist_id` TEXT NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `artist_id` TEXT, `album_artist` TEXT, `album` TEXT NOT NULL, `album_id` TEXT, `cover_art_id` TEXT, `duration` INTEGER NOT NULL, `track_number` INTEGER NOT NULL, `disc_number` INTEGER NOT NULL, `year` INTEGER NOT NULL, `genre` TEXT, `bitRate` INTEGER, `mime_type` TEXT, `suffix` TEXT, `path` TEXT NOT NULL, `date_added` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_navidrome_songs_navidrome_id` ON `navidrome_songs` (`navidrome_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_navidrome_songs_playlist_id` ON `navidrome_songs` (`playlist_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_navidrome_songs_playlist_id_date_added` ON `navidrome_songs` (`playlist_id`, `date_added`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `navidrome_playlists` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `comment` TEXT, `owner` TEXT, `cover_art_id` TEXT, `song_count` INTEGER NOT NULL, `duration` INTEGER NOT NULL, `public` INTEGER NOT NULL, `last_sync_time` INTEGER NOT NULL, PRIMARY KEY(`id`))")
    }
}

/**
 * v12 -> v13: store the picked genres of a By Genres mix, mirroring
 * `mix_artist_ids` so a genre mix can refresh from its rule.
 */
val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `playlists` ADD COLUMN `mix_genres` TEXT")
    }
}

/**
 * v13 -> v14: pin the Last.fm artist identity once resolved, so a bio fetch
 * for a shared name (BIBI) can ask Last.fm by MusicBrainz ID instead of by
 * name. Null until resolved: from the songs' MusicBrainz artist tags, or
 * from the user's pick when the name is ambiguous.
 */
val MIGRATION_13_14 = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `artists` ADD COLUMN `lastfm_mbid` TEXT")
    }
}

val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `played_entities` (" +
                "`entity_type` TEXT NOT NULL, " +
                "`entity_id` TEXT NOT NULL, " +
                "`entity_name` TEXT NOT NULL, " +
                "`played_at` INTEGER NOT NULL, " +
                "PRIMARY KEY(`entity_type`, `entity_id`))"
        )
    }
}

/**
 * v15 -> v16: measured loudness for songs without ReplayGain tags. Two new tables only,
 * no existing table is touched. No foreign key to `songs`, so library sync deleting and
 * reinserting song rows cannot cascade away measurements; the scan prunes orphaned rows.
 * Status 0 is measured, 1 is skipped because the song carries its own track gain tag, and
 * 2 is skipped because the analyzer definitively could not measure it.
 */
val MIGRATION_15_16 = object : Migration(15, 16) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `loudness_measurements` (" +
                "`song_id` INTEGER NOT NULL, " +
                "`file_path` TEXT NOT NULL, " +
                "`size_bytes` INTEGER NOT NULL, " +
                "`last_modified` INTEGER NOT NULL, " +
                "`album_id` INTEGER NOT NULL, " +
                "`status` INTEGER NOT NULL, " +
                "`integrated_lufs` REAL, " +
                "`gated_blocks` INTEGER, " +
                "`analyzer_version` INTEGER NOT NULL, " +
                "`measured_at` INTEGER NOT NULL, " +
                "PRIMARY KEY(`song_id`))"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_loudness_measurements_file_path` " +
                "ON `loudness_measurements` (`file_path`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_loudness_measurements_album_id` " +
                "ON `loudness_measurements` (`album_id`)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `loudness_album_measurements` (" +
                "`album_id` INTEGER NOT NULL, " +
                "`integrated_lufs` REAL NOT NULL, " +
                "`track_count` INTEGER NOT NULL, " +
                "`computed_at` INTEGER NOT NULL, " +
                "PRIMARY KEY(`album_id`))"
        )
    }
}


/**
 * v16 -> v17: multi-server Navidrome. The two cloud cache tables gain `account_id` and
 * composite primary keys `(account_id, id)`, so two servers holding the same song or
 * playlist id keep separate rows. SQLite cannot change a primary key in place, so both
 * tables are rebuilt; every existing row and value is carried over.
 *
 * The real account id is derived from the server URL and username in encrypted prefs,
 * which a migration cannot read. Existing rows are copied with the sentinel account id
 * `''` (no real account can have it; real ids are 16 hex characters) and the first-launch
 * reconcile claims them for the migrated account before any sync can observe them.
 *
 * Drift guards, per the Auto Backup note above: a missing table is created in final
 * shape, a table that already has `account_id` copies it through, and a missing column
 * is filled with its default instead of failing the copy.
 */
val MIGRATION_16_17 = object : Migration(16, 17) {
    override fun migrate(db: SupportSQLiteDatabase) {
        rebuildNavidromeSongs(db)
        rebuildNavidromePlaylists(db)
    }

    private fun rebuildNavidromeSongs(db: SupportSQLiteDatabase) {
        val createSql =
            "CREATE TABLE IF NOT EXISTS `navidrome_songs` (" +
                "`account_id` TEXT NOT NULL, `id` TEXT NOT NULL, " +
                "`navidrome_id` TEXT NOT NULL, `playlist_id` TEXT NOT NULL, " +
                "`title` TEXT NOT NULL, `artist` TEXT NOT NULL, `artist_id` TEXT, " +
                "`album_artist` TEXT, `album` TEXT NOT NULL, `album_id` TEXT, " +
                "`cover_art_id` TEXT, `duration` INTEGER NOT NULL, " +
                "`track_number` INTEGER NOT NULL, `disc_number` INTEGER NOT NULL, " +
                "`year` INTEGER NOT NULL, `genre` TEXT, `bitRate` INTEGER, " +
                "`mime_type` TEXT, `suffix` TEXT, `path` TEXT NOT NULL, " +
                "`date_added` INTEGER NOT NULL, PRIMARY KEY(`account_id`, `id`))"
        if (!db.hasTable("navidrome_songs")) {
            db.execSQL(createSql)
        } else {
            // Column name to the SQL used when a drifted table is missing that column.
            val columns = listOf(
                "account_id" to "''",
                "id" to "''",
                "navidrome_id" to "''",
                "playlist_id" to "'__library__'",
                "title" to "''",
                "artist" to "''",
                "artist_id" to "NULL",
                "album_artist" to "NULL",
                "album" to "''",
                "album_id" to "NULL",
                "cover_art_id" to "NULL",
                "duration" to "0",
                "track_number" to "0",
                "disc_number" to "0",
                "year" to "0",
                "genre" to "NULL",
                "bitRate" to "NULL",
                "mime_type" to "NULL",
                "suffix" to "NULL",
                "path" to "''",
                "date_added" to "0"
            )
            val selectList = columns.joinToString(", ") { (column, default) ->
                if (db.hasColumn("navidrome_songs", column)) "`$column`" else default
            }
            val columnList = columns.joinToString(", ") { (column, _) -> "`$column`" }
            db.execSQL("DROP TABLE IF EXISTS `navidrome_songs_new`")
            db.execSQL(createSql.replace("`navidrome_songs`", "`navidrome_songs_new`")
                .replace("IF NOT EXISTS ", ""))
            db.execSQL(
                "INSERT OR REPLACE INTO `navidrome_songs_new` ($columnList) " +
                    "SELECT $selectList FROM `navidrome_songs`"
            )
            db.execSQL("DROP TABLE `navidrome_songs`")
            db.execSQL("ALTER TABLE `navidrome_songs_new` RENAME TO `navidrome_songs`")
        }
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_navidrome_songs_account_id_navidrome_id` " +
                "ON `navidrome_songs` (`account_id`, `navidrome_id`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS " +
                "`index_navidrome_songs_account_id_playlist_id_date_added` " +
                "ON `navidrome_songs` (`account_id`, `playlist_id`, `date_added`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_navidrome_songs_date_added` " +
                "ON `navidrome_songs` (`date_added`)"
        )
    }

    private fun rebuildNavidromePlaylists(db: SupportSQLiteDatabase) {
        val createSql =
            "CREATE TABLE IF NOT EXISTS `navidrome_playlists` (" +
                "`account_id` TEXT NOT NULL, `id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                "`comment` TEXT, `owner` TEXT, `cover_art_id` TEXT, " +
                "`song_count` INTEGER NOT NULL, `duration` INTEGER NOT NULL, " +
                "`public` INTEGER NOT NULL, `last_sync_time` INTEGER NOT NULL, " +
                "PRIMARY KEY(`account_id`, `id`))"
        if (!db.hasTable("navidrome_playlists")) {
            db.execSQL(createSql)
            return
        }
        val columns = listOf(
            "account_id" to "''",
            "id" to "''",
            "name" to "''",
            "comment" to "NULL",
            "owner" to "NULL",
            "cover_art_id" to "NULL",
            "song_count" to "0",
            "duration" to "0",
            "public" to "0",
            "last_sync_time" to "0"
        )
        val selectList = columns.joinToString(", ") { (column, default) ->
            if (db.hasColumn("navidrome_playlists", column)) "`$column`" else default
        }
        val columnList = columns.joinToString(", ") { (column, _) -> "`$column`" }
        db.execSQL("DROP TABLE IF EXISTS `navidrome_playlists_new`")
        db.execSQL(createSql.replace("`navidrome_playlists`", "`navidrome_playlists_new`")
            .replace("IF NOT EXISTS ", ""))
        db.execSQL(
            "INSERT OR REPLACE INTO `navidrome_playlists_new` ($columnList) " +
                "SELECT $selectList FROM `navidrome_playlists`"
        )
        db.execSQL("DROP TABLE `navidrome_playlists`")
        db.execSQL("ALTER TABLE `navidrome_playlists_new` RENAME TO `navidrome_playlists`")
    }
}

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DELETE FROM song_artist_cross_ref WHERE song_id IN (SELECT id FROM songs WHERE source_type = 5)")
        db.execSQL("DELETE FROM favorites WHERE songId IN (SELECT id FROM songs WHERE source_type = 5)")
        db.execSQL("DELETE FROM lyrics WHERE songId IN (SELECT id FROM songs WHERE source_type = 5)")
        db.execSQL("DELETE FROM songs WHERE source_type = 5")
        db.execSQL("DROP TABLE IF EXISTS `navidrome_songs`")
        db.execSQL("DROP TABLE IF EXISTS `navidrome_playlists`")
    }
}
