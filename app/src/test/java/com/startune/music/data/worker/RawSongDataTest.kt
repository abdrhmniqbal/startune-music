package com.startune.music.data.worker

import com.google.common.truth.Truth.assertThat
import com.startune.music.data.database.SongEntity
import org.junit.jupiter.api.Test

class RawSongDataTest {

    private fun raw(
        title: String = "MediaStore Title",
        dateModified: Long = 1_700_000_000L
    ) = RawSongData(
        volumeName = "external_primary",
        id = 42L,
        albumId = 7L,
        artistId = 9L,
        filePath = "/music/song.mp3",
        mimeType = "audio/mpeg",
        title = title,
        artist = "MediaStore Artist",
        album = "MediaStore Album",
        albumArtist = null,
        duration = 180_000L,
        trackNumber = 1,
        discNumber = null,
        year = 2024,
        dateAdded = 1_690_000_000L,
        dateModified = dateModified,
        genre = null
    )

    private fun stored(
        title: String = "Tag Title",
        artistId: Long = 123L,
        albumId: Long = 456L,
        mediaStoreDateModified: Long = 1_700_000_000L
    ) = SongEntity(
        id = 42L,
        title = title,
        artistName = "Tag Artist",
        artistId = artistId,
        albumName = "Tag Album",
        albumId = albumId,
        contentUriString = "content://media/42",
        albumArtUriString = null,
        duration = 180_000L,
        genre = null,
        filePath = "/music/song.mp3",
        parentDirectoryPath = "/music",
        mediaStoreDateAdded = 1_690_000_000L,
        mediaStoreDateModified = mediaStoreDateModified
    )

    @Test
    fun unchanged_ignoresTagFieldsAndAppIds() {
        // Stored title, artist and album come from embedded tags and the ids are the app's own,
        // so none of them match MediaStore for a file that never changed.
        assertThat(isSongUnchanged(raw(), stored(), metadataCharsetRepairPending = false)).isTrue()
    }

    @Test
    fun unchanged_falseWhenFileChanged() {
        assertThat(
            isSongUnchanged(raw(dateModified = 1_700_100_000L), stored(), false)
        ).isFalse()
        assertThat(
            isSongUnchanged(raw(), stored(mediaStoreDateModified = 0L), false)
        ).isFalse()
        assertThat(isSongUnchanged(raw(), null, false)).isFalse()
    }

    @Test
    fun unchanged_charsetRepairRechecksDamagedText() {
        assertThat(isSongUnchanged(raw(), stored(), metadataCharsetRepairPending = true)).isFalse()
        assertThat(
            isSongUnchanged(
                raw(),
                stored(title = "MediaStore Title").copy(
                    artistName = "MediaStore Artist",
                    albumName = "MediaStore Album"
                ),
                metadataCharsetRepairPending = true
            )
        ).isTrue()
    }

    @Test
    fun mergeAlbumTracks_addedSongsComeLast() {
        val storedSongs = listOf(stored().copy(id = 2L), stored().copy(id = 1L))
        val changed = stored().copy(id = 1L, title = "Changed")
        val added = stored().copy(id = 3L, title = "Added")

        val merged = mergeAlbumTracks(listOf(added, changed), storedSongs)

        assertThat(merged.map { it.id }).containsExactly(1L, 2L, 3L).inOrder()
        assertThat(merged[0].title).isEqualTo("Changed")
    }
}
