package com.startune.music.data.network.navidrome

import com.startune.music.data.navidrome.model.NavidromeAlbum
import com.startune.music.data.navidrome.model.NavidromeArtist
import com.startune.music.data.navidrome.model.NavidromeMusicFolder
import com.startune.music.data.navidrome.model.NavidromePlaylist
import com.startune.music.data.navidrome.model.NavidromeSong
import com.startune.music.utils.GenreParser
import org.json.JSONObject
import timber.log.Timber

/**
 * Parser for Subsonic API JSON responses.
 * Converts JSON objects to Navidrome data models.
 */
object NavidromeResponseParser {

    private const val TAG = "NavidromeParser"

    /**
     * Parse a music folder from JSON.
     */
    fun parseMusicFolder(json: JSONObject): NavidromeMusicFolder {
        return NavidromeMusicFolder(
            id = json.optString("id", ""),
            name = json.optString("name", "Unknown Folder")
        )
    }

    fun parseMusicFolders(jsonArray: List<JSONObject>): List<NavidromeMusicFolder> {
        return jsonArray.map { parseMusicFolder(it) }
    }

    /**
     * Parse an artist from JSON (ArtistID3 format).
     */
    fun parseArtist(json: JSONObject): NavidromeArtist {
        return NavidromeArtist(
            id = json.optString("id", ""),
            name = json.optString("name", "Unknown Artist"),
            coverArt = json.optString("coverArt").takeIf { it.isNotEmpty() },
            albumCount = json.optInt("albumCount", 0),
            artistImageUrl = json.optString("artistImageUrl").takeIf { it.isNotEmpty() }
        )
    }

    /**
     * Parse a list of artists from JSON array.
     */
    fun parseArtists(jsonArray: List<JSONObject>): List<NavidromeArtist> {
        return jsonArray.map { parseArtist(it) }
    }

    /**
     * Parse an album from JSON (AlbumID3 format).
     */
    fun parseAlbum(json: JSONObject): NavidromeAlbum {
        return NavidromeAlbum(
            id = json.optString("id", ""),
            name = json.optString("name", "Unknown Album"),
            artist = json.optString("artist", "Unknown Artist"),
            artistId = json.optString("artistId").takeIf { it.isNotEmpty() },
            coverArt = json.optString("coverArt").takeIf { it.isNotEmpty() },
            songCount = json.optInt("songCount", 0),
            duration = json.optLong("duration", 0L) * 1000L,
            playCount = json.optInt("playCount", 0),
            year = json.optInt("year", 0),
            genre = parseGenre(json)
        )
    }

    /**
     * The item's genres. OpenSubsonic servers list every genre in `genres` ([{"name": ...}]),
     * while the legacy `genre` field only holds one of them.
     */
    private fun parseGenre(json: JSONObject): String? {
        val genreNames = json.optJSONArray("genres")?.let { array ->
            (0 until array.length()).map { index ->
                array.optJSONObject(index)?.optString("name") ?: array.optString(index)
            }
        }.orEmpty()
        return GenreParser.joinValues(genreNames)
            ?: json.optString("genre").takeIf { it.isNotEmpty() }
    }

    /**
     * Parse a list of albums from JSON array.
     */
    fun parseAlbums(jsonArray: List<JSONObject>): List<NavidromeAlbum> {
        return jsonArray.map { parseAlbum(it) }
    }

    /**
     * Parse a song from JSON (Child format from Subsonic API).
     */
    fun parseSong(json: JSONObject): NavidromeSong {
        return NavidromeSong(
            id = json.optString("id", ""),
            title = json.optString("title", json.optString("name", "Unknown Title")),
            artist = json.optString("artist", "Unknown Artist"),
            artistId = json.optString("artistId").takeIf { it.isNotEmpty() },
            albumArtist = json.optString("albumArtist").takeIf { it.isNotEmpty() },
            album = json.optString("album", "Unknown Album"),
            albumId = json.optString("albumId").takeIf { it.isNotEmpty() },
            coverArt = json.optString("coverArt").takeIf { it.isNotEmpty() },
            duration = json.optLong("duration", 0L) * 1000L,
            trackNumber = json.optInt("track", 0),
            discNumber = json.optInt("discNumber", 0),
            year = json.optInt("year", 0),
            genre = parseGenre(json),
            bitRate = json.optInt("bitRate", 0).takeIf { it > 0 },
            contentType = json.optString("contentType").takeIf { it.isNotEmpty() },
            suffix = json.optString("suffix").takeIf { it.isNotEmpty() },
            path = json.optString("path", ""),
            size = json.optLong("size", 0).takeIf { it > 0 },
            playCount = json.optInt("playCount", 0),
            created = parseTimestamp(json.optString("created"))
        )
    }

    /**
     * Parse a list of songs from JSON array.
     */
    fun parseSongs(jsonArray: List<JSONObject>): List<NavidromeSong> {
        return jsonArray.map { parseSong(it) }
    }

    /**
     * Parse songs from an album response.
     */
    fun parseSongsFromAlbumResponse(response: JSONObject): List<NavidromeSong> {
        val album = response.optJSONObject("album") ?: return emptyList()
        val songs = album.optJSONArray("song") ?: return emptyList()

        return (0 until songs.length()).mapNotNull { index ->
            try {
                parseSong(songs.getJSONObject(index))
            } catch (e: Exception) {
                Timber.w(e, "$TAG: Failed to parse song at index $index")
                null
            }
        }
    }

    /**
     * Parse a playlist from JSON.
     */
    fun parsePlaylist(json: JSONObject): NavidromePlaylist {
        return NavidromePlaylist(
            id = json.optString("id", ""),
            name = json.optString("name", json.optString("title", "Unknown Playlist")),
            comment = json.optString("comment").takeIf { it.isNotEmpty() },
            owner = json.optString("owner").takeIf { it.isNotEmpty() },
            songCount = json.optInt("songCount", json.optInt("entryCount", 0)),
            duration = json.optLong("duration", 0L) * 1000L,
            coverArt = json.optString("coverArt").takeIf { it.isNotEmpty() },
            public = json.optBoolean("public", false),
            created = parseTimestamp(json.optString("created")),
            changed = parseTimestamp(json.optString("changed")),
            readOnly = json.optBoolean("readonly", false) ||
                json.optBoolean("readOnly", false) ||
                json.optString("validUntil").isNotEmpty()
        )
    }

    /**
     * Parse a list of playlists from JSON array.
     */
    fun parsePlaylists(jsonArray: List<JSONObject>): List<NavidromePlaylist> {
        return jsonArray.map { parsePlaylist(it) }
    }

    /**
     * Parse songs from a playlist response.
     */
    fun parseSongsFromPlaylistResponse(response: JSONObject): Pair<NavidromePlaylist?, List<NavidromeSong>> {
        val playlistJson = response.optJSONObject("playlist")
        val playlist = playlistJson?.let { parsePlaylist(it) }

        val entries = playlistJson?.optJSONArray("entry") ?: return Pair(playlist, emptyList())
        val songs = (0 until entries.length()).mapNotNull { index ->
            try {
                parseSong(entries.getJSONObject(index))
            } catch (e: Exception) {
                Timber.w(e, "$TAG: Failed to parse playlist entry at index $index")
                null
            }
        }

        return Pair(playlist, songs)
    }

    /**
     * Parse search results from search3 response.
     */
    fun parseSearchResults(response: JSONObject): SearchResults {
        val searchResult = response.optJSONObject("searchResult3") ?: return SearchResults()

        val artists = searchResult.optJSONArray("artist")?.let { array ->
            (0 until array.length()).mapNotNull { index ->
                try {
                    parseArtist(array.getJSONObject(index))
                } catch (e: Exception) {
                    Timber.w(e, "$TAG: Failed to parse search artist at index $index")
                    null
                }
            }
        } ?: emptyList()

        val albums = searchResult.optJSONArray("album")?.let { array ->
            (0 until array.length()).mapNotNull { index ->
                try {
                    parseAlbum(array.getJSONObject(index))
                } catch (e: Exception) {
                    Timber.w(e, "$TAG: Failed to parse search album at index $index")
                    null
                }
            }
        } ?: emptyList()

        val songs = searchResult.optJSONArray("song")?.let { array ->
            (0 until array.length()).mapNotNull { index ->
                try {
                    parseSong(array.getJSONObject(index))
                } catch (e: Exception) {
                    Timber.w(e, "$TAG: Failed to parse search song at index $index")
                    null
                }
            }
        } ?: emptyList()

        return SearchResults(artists, albums, songs)
    }

    /**
     * Songs of a container response such as `similarSongs2`, `similarSongs`,
     * `topSongs` or `randomSongs`, each holding a `song` array.
     */
    fun parseSongContainer(response: JSONObject, container: String): List<NavidromeSong> {
        val songs = response.optJSONObject(container)?.optJSONArray("song")
            ?: return emptyList()
        return (0 until songs.length())
            .mapNotNull { songs.optJSONObject(it) }
            .map(::parseSong)
            .filter { it.id.isNotBlank() }
    }

    /** Similar artists of a `getArtistInfo2` response, in server order. */
    fun parseSimilarArtists(response: JSONObject): List<NavidromeArtist> {
        val artists = response.optJSONObject("artistInfo2")
            ?.optJSONArray("similarArtist") ?: return emptyList()
        return (0 until artists.length())
            .mapNotNull { artists.optJSONObject(it) }
            .map(::parseArtist)
            .filter { it.name.isNotBlank() }
    }

    /** Every `structuredLyrics` entry of a `getLyricsBySongId` response. */
    fun parseLyricsList(response: JSONObject): List<SubsonicStructuredLyrics> {
        val entries = response.optJSONObject("lyricsList")
            ?.optJSONArray("structuredLyrics") ?: return emptyList()
        return (0 until entries.length())
            .mapNotNull { entries.optJSONObject(it) }
            .map(::parseStructuredLyrics)
    }

    fun parseStructuredLyrics(json: JSONObject): SubsonicStructuredLyrics {
        val lines = json.optJSONArray("line")
        val agents = json.optJSONArray("agents")
        val cueLines = json.optJSONArray("cueLine")
        return SubsonicStructuredLyrics(
            lang = json.optString("lang").ifEmpty { null },
            synced = json.optBoolean("synced", false),
            lines = (0 until (lines?.length() ?: 0))
                .mapNotNull { lines?.optJSONObject(it) }
                .map { line ->
                    SubsonicLyricLine(
                        value = line.optString("value", ""),
                        startMs = line.optLongOrNull("start"),
                        endMs = line.optLongOrNull("end")
                    )
                },
            offsetMs = json.optLong("offset", 0L),
            kind = json.optString("kind").ifEmpty { null },
            displayArtist = json.optString("displayArtist").ifEmpty { null },
            displayTitle = json.optString("displayTitle").ifEmpty { null },
            agents = (0 until (agents?.length() ?: 0))
                .mapNotNull { agents?.optJSONObject(it) }
                .mapNotNull { agent ->
                    val id = agent.optString("id")
                    if (id.isEmpty()) {
                        null
                    } else {
                        SubsonicLyricAgent(
                            id = id,
                            role = agent.optString("role").ifEmpty { null },
                            name = agent.optString("name").ifEmpty { null }
                        )
                    }
                },
            cueLines = (0 until (cueLines?.length() ?: 0))
                .mapNotNull { cueLines?.optJSONObject(it) }
                .map { cueLine ->
                    val cues = cueLine.optJSONArray("cue")
                    SubsonicLyricCueLine(
                        index = cueLine.optInt("index", 0),
                        value = cueLine.optString("value", ""),
                        startMs = cueLine.optLongOrNull("start"),
                        endMs = cueLine.optLongOrNull("end"),
                        agentId = cueLine.optString("agentId").ifEmpty { null },
                        cues = (0 until (cues?.length() ?: 0))
                            .mapNotNull { cues?.optJSONObject(it) }
                            .map { cue ->
                                SubsonicLyricCue(
                                    value = cue.optString("value", ""),
                                    startMs = cue.optLong("start", 0L),
                                    endMs = cue.optLongOrNull("end"),
                                    byteStart = cue.optIntOrNull("byteStart"),
                                    byteEnd = cue.optIntOrNull("byteEnd")
                                )
                            }
                    )
                }
        )
    }

    /**
     * Parse ISO 8601 timestamp string to epoch milliseconds.
     */
    private fun parseTimestamp(timestamp: String?): Long {
        if (timestamp.isNullOrBlank()) return 0L
        return try {
            java.time.OffsetDateTime.parse(timestamp).toInstant().toEpochMilli()
        } catch (e: Exception) {
            try {
                java.time.LocalDateTime.parse(timestamp)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
            } catch (e2: Exception) {
                Timber.w(e2, "$TAG: Failed to parse timestamp: $timestamp")
                0L
            }
        }
    }

    private fun JSONObject.optLongOrNull(name: String): Long? =
        if (has(name) && !isNull(name)) optLong(name) else null

    private fun JSONObject.optIntOrNull(name: String): Int? =
        if (has(name) && !isNull(name)) optInt(name) else null
}

/**
 * Container for search results.
 */
data class SearchResults(
    val artists: List<NavidromeArtist> = emptyList(),
    val albums: List<NavidromeAlbum> = emptyList(),
    val songs: List<NavidromeSong> = emptyList()
)
