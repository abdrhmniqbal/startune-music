package com.startune.music.presentation.components

import com.startune.music.data.model.Album
import com.startune.music.data.model.Artist
import com.startune.music.data.model.MusicFolder
import com.startune.music.data.model.Playlist
import com.startune.music.data.model.Song
import com.startune.music.data.model.SortOption
import com.startune.music.presentation.viewmodel.AlbumData
import com.startune.music.presentation.viewmodel.ArtistAlbumSection

internal fun songFastScrollLabel(song: Song?, sortOption: SortOption): String? =
    when (sortOption) {
        SortOption.SongTitleAZ,
        SortOption.SongTitleZA,
        SortOption.LikedSongTitleAZ,
        SortOption.LikedSongTitleZA,
        SortOption.FolderSongTitleAZ,
        SortOption.FolderSongTitleZA -> extractFastScrollGlyph(song?.title)

        SortOption.FolderSongFilenameAZ,
        SortOption.FolderSongFilenameZA -> {
            val filename = song?.path?.substringAfterLast('/')?.ifBlank { song.title } ?: song?.title
            extractFastScrollGlyph(filename)
        }

        SortOption.SongArtist,
        SortOption.SongArtistDesc,
        SortOption.LikedSongArtist,
        SortOption.LikedSongArtistDesc,
        SortOption.FolderSongArtist,
        SortOption.FolderSongArtistDesc -> extractFastScrollGlyph(song?.artist)

        SortOption.FolderSongAlbumArtist,
        SortOption.FolderSongAlbumArtistDesc -> {
            val albumArtist = song?.albumArtist?.ifBlank { song.artist } ?: song?.artist
            extractFastScrollGlyph(albumArtist)
        }

        SortOption.SongAlbum,
        SortOption.SongAlbumDesc,
        SortOption.LikedSongAlbum,
        SortOption.LikedSongAlbumDesc,
        SortOption.FolderSongAlbum,
        SortOption.FolderSongAlbumDesc -> extractFastScrollGlyph(song?.album)

        else -> null
    }

internal fun albumFastScrollLabel(album: Album?, sortOption: SortOption): String? =
    when (sortOption) {
        SortOption.AlbumTitleAZ,
        SortOption.AlbumTitleZA -> extractFastScrollGlyph(album?.title)

        SortOption.AlbumArtist,
        SortOption.AlbumArtistDesc -> extractFastScrollGlyph(album?.artist)

        else -> null
    }

internal fun artistAlbumSectionFastScrollLabel(
    section: ArtistAlbumSection?,
    sortOption: SortOption
): String? =
    when (sortOption) {
        SortOption.AlbumTitleAZ,
        SortOption.AlbumTitleZA -> extractFastScrollGlyph(section?.title)

        SortOption.AlbumArtist,
        SortOption.AlbumArtistDesc -> extractFastScrollGlyph(section?.songs?.firstOrNull()?.artist)

        else -> null
    }

internal fun artistFastScrollLabel(artist: Artist?, sortOption: SortOption): String? =
    when (sortOption) {
        SortOption.ArtistNameAZ,
        SortOption.ArtistNameZA -> extractFastScrollGlyph(artist?.name)
        else -> null
    }

internal fun playlistFastScrollLabel(playlist: Playlist?, sortOption: SortOption?): String? =
    when (sortOption) {
        SortOption.PlaylistNameAZ,
        SortOption.PlaylistNameZA -> extractFastScrollGlyph(playlist?.name)
        else -> null
    }

internal fun folderFastScrollLabel(folder: MusicFolder?, sortOption: SortOption): String? =
    when (sortOption) {
        SortOption.FolderNameAZ,
        SortOption.FolderNameZA -> extractFastScrollGlyph(folder?.name)
        else -> null
    }

internal fun genreAlbumFastScrollLabel(
    album: AlbumData?,
    sortOption: SortOption
): String? =
    when (sortOption) {
        SortOption.AlbumTitleAZ,
        SortOption.AlbumTitleZA -> extractFastScrollGlyph(album?.name)

        SortOption.AlbumArtist,
        SortOption.AlbumArtistDesc -> extractFastScrollGlyph(album?.songs?.firstOrNull()?.artist)

        else -> null
    }
