package com.startune.music.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for Navidrome/Subsonic cached data. Every query is scoped to one
 * account, so two servers holding the same song or playlist id never see each other's rows.
 * Rows with an empty account id are unclaimed legacy rows from the single-server version;
 * they stay invisible until the first-launch reconcile claims or deletes them.
 */
@Dao
interface NavidromeDao {

    @Query(
        "SELECT * FROM navidrome_songs WHERE account_id = :accountId " +
            "ORDER BY date_added DESC"
    )
    fun getAllNavidromeSongs(accountId: String): Flow<List<NavidromeSongEntity>>

    @Query(
        "SELECT * FROM navidrome_songs WHERE account_id = :accountId " +
            "ORDER BY date_added DESC"
    )
    suspend fun getAllNavidromeSongsList(accountId: String): List<NavidromeSongEntity>

    /**
     * Every cached row of [accountId] with library copies first, so the unified rebuild can
     * keep the first row per server song and prefer the library copy over a playlist copy.
     */
    @Query(
        "SELECT * FROM navidrome_songs WHERE account_id = :accountId " +
            "ORDER BY CASE WHEN playlist_id = '__library__' THEN 0 ELSE 1 END, date_added DESC"
    )
    suspend fun getNavidromeSongsLibraryFirst(accountId: String): List<NavidromeSongEntity>

    @Query(
        "SELECT * FROM navidrome_songs WHERE account_id = :accountId " +
            "AND playlist_id = :playlistId ORDER BY date_added DESC"
    )
    fun getSongsByPlaylist(accountId: String, playlistId: String): Flow<List<NavidromeSongEntity>>

    @Query(
        "SELECT COUNT(*) FROM navidrome_songs WHERE account_id = :accountId " +
            "AND playlist_id = '__library__'"
    )
    fun getLibrarySongCount(accountId: String): Flow<Int>

    @Query(
        "SELECT COUNT(*) FROM navidrome_songs WHERE account_id = :accountId " +
            "AND playlist_id = '__library__'"
    )
    suspend fun getLibrarySongCountOnce(accountId: String): Int

    @Query(
        "SELECT * FROM navidrome_songs WHERE account_id = :accountId AND " +
            "(title LIKE '%' || :query || '%' OR artist LIKE '%' || :query || '%')"
    )
    fun searchSongs(accountId: String, query: String): Flow<List<NavidromeSongEntity>>

    @Query(
        "SELECT * FROM navidrome_songs WHERE account_id = :accountId " +
            "AND navidrome_id = :navidromeId " +
            "ORDER BY CASE WHEN playlist_id = '__library__' THEN 0 ELSE 1 END LIMIT 1"
    )
    suspend fun getSongByNavidromeId(accountId: String, navidromeId: String): NavidromeSongEntity?

    /** Distinct artist names among this account's cached songs. */
    @Query(
        "SELECT DISTINCT artist FROM navidrome_songs WHERE account_id = :accountId"
    )
    suspend fun getArtistNames(accountId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSongs(songs: List<NavidromeSongEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSong(song: NavidromeSongEntity)

    @Query("DELETE FROM navidrome_songs WHERE account_id = :accountId AND id = :songId")
    suspend fun deleteSong(accountId: String, songId: String)

    @Query(
        "DELETE FROM navidrome_songs WHERE account_id = :accountId " +
            "AND playlist_id = :playlistId"
    )
    suspend fun deleteSongsByPlaylist(accountId: String, playlistId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: NavidromePlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylists(playlists: List<NavidromePlaylistEntity>)

    @Query(
        "SELECT * FROM navidrome_playlists WHERE account_id = :accountId ORDER BY name ASC"
    )
    fun getAllPlaylists(accountId: String): Flow<List<NavidromePlaylistEntity>>

    @Query("SELECT * FROM navidrome_playlists WHERE account_id = :accountId")
    suspend fun getAllPlaylistsList(accountId: String): List<NavidromePlaylistEntity>

    @Query(
        "SELECT * FROM navidrome_playlists WHERE account_id = :accountId AND id = :playlistId LIMIT 1"
    )
    suspend fun getPlaylistById(accountId: String, playlistId: String): NavidromePlaylistEntity?

    @Query("DELETE FROM navidrome_playlists WHERE account_id = :accountId AND id = :playlistId")
    suspend fun deletePlaylist(accountId: String, playlistId: String)

    @Query("SELECT COUNT(*) FROM navidrome_playlists WHERE account_id = :accountId")
    suspend fun getPlaylistCount(accountId: String): Int

    @Query(
        "DELETE FROM navidrome_songs WHERE account_id = :accountId " +
            "AND playlist_id = '__library__'"
    )
    suspend fun clearLibrarySongs(accountId: String)

    /**
     * Atomically replaces the cached library songs of one account. Clear and insert as two
     * separate calls would leave the cache empty if the process died in between.
     */
    @Transaction
    suspend fun replaceLibrarySongs(accountId: String, songs: List<NavidromeSongEntity>) {
        clearLibrarySongs(accountId)
        insertSongs(songs)
    }

    /** Replaces one playlist's cached songs of one account in a single transaction. */
    @Transaction
    suspend fun replacePlaylistSongs(
        accountId: String,
        playlistId: String,
        songs: List<NavidromeSongEntity>
    ) {
        deleteSongsByPlaylist(accountId, playlistId)
        insertSongs(songs)
    }

    @Query("DELETE FROM navidrome_songs WHERE account_id = :accountId")
    suspend fun clearAccountSongs(accountId: String)

    @Query("DELETE FROM navidrome_playlists WHERE account_id = :accountId")
    suspend fun clearAccountPlaylists(accountId: String)

    /** Deletes every cached row of one account, and only that account. */
    @Transaction
    suspend fun clearAccount(accountId: String) {
        clearAccountSongs(accountId)
        clearAccountPlaylists(accountId)
    }

    /** Claims unclaimed legacy rows for the migrated account. Returns rows claimed. */
    @Query("UPDATE navidrome_songs SET account_id = :accountId WHERE account_id = ''")
    suspend fun claimLegacySongs(accountId: String): Int

    @Query("UPDATE navidrome_playlists SET account_id = :accountId WHERE account_id = ''")
    suspend fun claimLegacyPlaylists(accountId: String): Int

    @Transaction
    suspend fun claimLegacyRows(accountId: String): Int =
        claimLegacySongs(accountId) + claimLegacyPlaylists(accountId)

    @Query(
        "SELECT (SELECT COUNT(*) FROM navidrome_songs WHERE account_id = '') + " +
            "(SELECT COUNT(*) FROM navidrome_playlists WHERE account_id = '')"
    )
    suspend fun countUnclaimedLegacyRows(): Int

    /** Deletes unclaimed legacy rows whose server is unknown. */
    @Transaction
    suspend fun clearUnclaimedLegacyRows() {
        clearAccountSongs("")
        clearAccountPlaylists("")
    }
}
