package com.startune.music.data.worker

import com.startune.music.data.database.SongEntity

/** Raw data extracted from a MediaStore cursor row, lightweight for fast iteration. */
internal data class RawSongData(
    val volumeName: String,
    val id: Long,
    val albumId: Long,
    val artistId: Long,
    val filePath: String,
    val mimeType: String?,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String?,
    val duration: Long,
    val trackNumber: Int,
    val discNumber: Int?,
    val year: Int,
    val dateAdded: Long,
    val dateModified: Long,
    val genre: String?
)

/**
 * Whether [stored] was indexed from the file as MediaStore describes it now, so its tags do not
 * have to be read again.
 *
 * Compares only values that are stored exactly as MediaStore reports them. Titles, artists,
 * albums, track numbers and years come from the embedded tags or the user, and artist and album
 * ids are the app's own, so all of those differ from [raw] for files that never changed. A row
 * without stored MediaStore dates does not match and is processed once, which fills them in.
 */
internal fun isSongUnchanged(
    raw: RawSongData,
    stored: SongEntity?,
    metadataCharsetRepairPending: Boolean
): Boolean = stored != null &&
    stored.filePath == raw.filePath &&
    stored.duration == raw.duration &&
    stored.mediaStoreDateAdded == raw.dateAdded &&
    stored.mediaStoreDateModified == raw.dateModified &&
    !(metadataCharsetRepairPending && mayHaveDamagedText(raw, stored))

/**
 * The one-time charset repair looks for text an older version damaged in files that did not
 * change. Text that merely comes from the embedded tags matches too, which costs one extra read.
 * Album artist and genre are only checked for the replacement character the damage leaves behind.
 */
private fun mayHaveDamagedText(raw: RawSongData, stored: SongEntity): Boolean =
    (!stored.titleUserEdited && stored.title != raw.title) ||
        (!stored.artistUserEdited && stored.artistName != raw.artist) ||
        (!stored.albumUserEdited && stored.albumName != raw.album) ||
        stored.albumArtist?.contains('\uFFFD') == true ||
        (!stored.genreUserEdited && stored.genre?.contains('\uFFFD') == true)
