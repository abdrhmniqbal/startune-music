package com.startune.music.data.worker

import com.startune.music.data.database.AlbumEntity
import com.startune.music.data.database.SongEntity
import com.startune.music.utils.LocalArtworkUri
import com.startune.music.utils.normalizeMetadataText
import com.startune.music.utils.normalizeMetadataTextOrEmpty
import com.startune.music.utils.splitArtistsByDelimiters
import com.startune.music.data.database.LocalAlbumGroupingSource

internal data class AlbumGroupingKey(
    val normalizedTitle: String,
    val identity: String
)

internal class LocalAlbumIndex(
    existingAlbums: List<AlbumEntity>,
    private val groupByTitle: Boolean,
    existingSources: List<LocalAlbumGroupingSource> = emptyList(),
) {
    private val albumIds = mutableMapOf<AlbumGroupingKey, Long>()
    private val usedIds = if (groupByTitle) existingAlbums.mapTo(hashSetOf()) { it.id } else null
    private var nextAvailableId = Long.MAX_VALUE

    init {
        if (!groupByTitle && existingSources.isNotEmpty()) {
            // The keys of an album's stored tracks are exact, so they win over the keys built from
            // the album below. Those only know its display artist, which can differ from the album
            // artist tag, and cannot match tracks without that tag, which are grouped by directory.
            val existingTitles = existingAlbums.associate { it.id to normalizedAlbumTitle(it.title) }
            existingSources.sortedBy { it.albumId }.forEach { source ->
                // A track the user moved to another album title stays under its old album until it
                // is rescanned, and must not pull its new title into that album.
                if (normalizedAlbumTitle(source.albumName) == existingTitles[source.albumId]) {
                    albumIds.putIfAbsent(source.groupingKey(), source.albumId)
                }
            }
        }
        existingAlbums.sortedBy { it.id }.forEach { album ->
            val keys = if (groupByTitle) listOfNotNull(buildTitleOnlyAlbumKey(album.title))
            else buildAlbumGroupingKeys(album)
            keys.forEach { key ->
                albumIds.putIfAbsent(key, album.id)
            }
        }
        if (groupByTitle) {
            existingSources.groupBy { it.albumId }.toSortedMap().forEach { (albumId, sources) ->
                val key = sources.mapNotNull { source ->
                    if (buildTitleOnlyAlbumKey(source.albumName) != null) return@mapNotNull null
                    source.groupingKey()
                }.distinct().singleOrNull()
                if (key != null) albumIds.putIfAbsent(key, albumId)
            }
        }
    }

    fun idFor(song: SongEntity): Long =
        albumIds.getOrPut(buildAlbumGroupingKey(song, groupByTitle)) {
            if (usedIds == null || usedIds.add(song.albumId)) {
                song.albumId
            } else {
                while (!usedIds.add(nextAvailableId)) nextAvailableId--
                nextAvailableId--
            }
        }
}

internal fun normalizedAlbumTitle(title: String): String =
    title.normalizeMetadataTextOrEmpty().ifBlank { "Unknown Album" }.lowercase()

/** The key [buildAlbumGroupingKey] gives the stored local track this row describes. */
private fun LocalAlbumGroupingSource.groupingKey(): AlbumGroupingKey = buildAlbumGroupingKey(
    albumName = albumName,
    albumArtist = albumArtist,
    albumArtUriString = null,
    parentDirectoryPath = parentDirectoryPath,
    fallbackAlbumId = albumId,
    preferStableLocalIdentity = true
)

/**
 * An incremental update must choose album metadata from the whole release, not only from its
 * changed tracks. Changed tracks come first and replace their [stored] rows. Tracks that were not
 * stored yet come last, so adding one does not change the album's title, year, date or cover.
 */
internal fun mergeAlbumTracks(updated: List<SongEntity>, stored: List<SongEntity>): List<SongEntity> {
    if (stored.isEmpty()) return updated
    val storedIds = stored.mapTo(HashSet(stored.size)) { it.id }
    val (changed, added) = updated.partition { it.id in storedIds }
    val changedIds = changed.mapTo(HashSet(changed.size)) { it.id }
    return changed + stored.filterNot { it.id in changedIds }.sortedBy(SongEntity::id) + added
}

internal fun resolveAlbumArtist(
    rawAlbumArtist: String?,
    metadataAlbumArtist: String?
): String? {
    return sequenceOf(metadataAlbumArtist, rawAlbumArtist)
        .mapNotNull { candidate ->
            candidate.normalizeMetadataText()
                ?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
        }
        .firstOrNull()
}

internal fun buildAlbumGroupingKey(song: SongEntity, groupByTitle: Boolean = false): AlbumGroupingKey {
    val localMedia = LocalArtworkUri.isLikelyLocalMedia(song.contentUriString)
    if (groupByTitle && localMedia) {
        buildTitleOnlyAlbumKey(song.albumName)?.let { return it }
    }
    return buildAlbumGroupingKey(
        albumName = song.albumName,
        albumArtist = song.albumArtist,
        albumArtUriString = song.albumArtUriString,
        parentDirectoryPath = song.parentDirectoryPath,
        fallbackAlbumId = song.albumId,
        preferStableLocalIdentity = localMedia
    )
}

internal fun buildAlbumGroupingKeys(album: AlbumEntity): List<AlbumGroupingKey> {
    val albumKeys = mutableListOf<AlbumGroupingKey>()

    albumKeys += buildAlbumGroupingKey(
        albumName = album.title,
        albumArtist = album.artistName,
        albumArtUriString = album.albumArtUriString,
        parentDirectoryPath = null,
        fallbackAlbumId = album.id
    )

    albumKeys += AlbumGroupingKey(
        normalizedTitle = normalizedAlbumTitle(album.title),
        identity = "media:${album.id}"
    )

    if (!album.albumArtUriString.isNullOrBlank()) {
        albumKeys += AlbumGroupingKey(
            normalizedTitle = album.title.normalizeMetadataTextOrEmpty()
                .ifBlank { "Unknown Album" }
                .lowercase(),
            identity = "art:${album.albumArtUriString.trim()}"
        )
    }

    return albumKeys.distinct()
}

internal fun buildTitleOnlyAlbumKey(albumName: String): AlbumGroupingKey? {
    val title = albumName.normalizeMetadataTextOrEmpty().lowercase()
    return when (title) {
        "", "<unknown>", "unknown", "unknown album" -> null
        else -> AlbumGroupingKey(title, "title")
    }
}

internal fun chooseAlbumDisplayArtist(
    songs: List<SongEntity>,
    preferAlbumArtist: Boolean
): String {
    if (songs.isEmpty()) return "Unknown Artist"

    val albumArtist = mostCommonValue(
        songs.mapNotNull { song ->
            song.albumArtist.normalizeMetadataText()?.takeIf { it.isNotBlank() }
        }
    )
    val trackArtist = mostCommonValue(
        songs.map { song ->
            song.artistName.normalizeMetadataTextOrEmpty()
        }
    )

    return when {
        preferAlbumArtist && albumArtist != null -> albumArtist
        trackArtist != null -> trackArtist
        albumArtist != null -> albumArtist
        else -> "Unknown Artist"
    }
}

internal fun resolveAlbumDisplayArtistId(
    displayArtist: String,
    songs: List<SongEntity>,
    artistNameToId: Map<String, Long>,
    artistDelimiters: List<String>,
    wordDelimiters: List<String> = emptyList(),
    unsplitArtists: List<String> = emptyList()
): Long {
    artistNameToId[displayArtist.trim()]?.let { return it }

    val primaryArtistName = displayArtist
        .splitArtistsByDelimiters(artistDelimiters, wordDelimiters, unsplitArtists)
        .firstOrNull()
        ?.trim()
    if (!primaryArtistName.isNullOrEmpty()) {
        artistNameToId[primaryArtistName]?.let { return it }
    }

    return songs.firstOrNull()?.artistId ?: 0L
}

private fun mostCommonValue(values: List<String>): String? {
    return values
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .groupingBy { it }
        .eachCount()
        .maxWithOrNull(compareBy<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key.length })
        ?.key
}

private fun buildAlbumGroupingKey(
    albumName: String,
    albumArtist: String?,
    albumArtUriString: String?,
    parentDirectoryPath: String?,
    fallbackAlbumId: Long,
    preferStableLocalIdentity: Boolean = false
): AlbumGroupingKey {
    val normalizedTitle = normalizedAlbumTitle(albumName)
    val stableLocalIdentity = when {
        !parentDirectoryPath.isNullOrBlank() -> {
            "dir:${parentDirectoryPath.trim().lowercase()}"
        }
        else -> {
            "media:$fallbackAlbumId"
        }
    }
    val identity = when {
        !albumArtist.isNullOrBlank() -> {
            "artist:${albumArtist.normalizeMetadataTextOrEmpty().lowercase()}"
        }
        preferStableLocalIdentity -> {
            stableLocalIdentity
        }
        !albumArtUriString.isNullOrBlank() -> {
            "art:${albumArtUriString.trim()}"
        }
        !parentDirectoryPath.isNullOrBlank() -> {
            "dir:${parentDirectoryPath.trim().lowercase()}"
        }
        else -> {
            "media:$fallbackAlbumId"
        }
    }

    return AlbumGroupingKey(
        normalizedTitle = normalizedTitle,
        identity = identity
    )
}
