package com.startune.music.presentation.navigation

import android.net.Uri
import androidx.compose.runtime.Immutable
import com.startune.music.data.stats.StatsTimeRange


@Immutable
sealed class Screen(val route: String) {
    object Home : Screen("home")
    object Search : Screen("search")
    object Library : Screen("library")
    object Settings : Screen("settings")
    object Accounts : Screen("settings_accounts?highlightKey={highlightKey}") {
        fun createRoute(highlightKey: String? = null) =
            if (highlightKey != null) "settings_accounts?highlightKey=$highlightKey" else "settings_accounts"
    }
    object SettingsCategory : Screen("settings_category/{categoryId}?highlightKey={highlightKey}") {
        fun createRoute(categoryId: String, highlightKey: String? = null) =
            if (highlightKey != null) "settings_category/$categoryId?highlightKey=$highlightKey" else "settings_category/$categoryId"
    }
    object PaletteStyle : Screen("palette_style_settings?highlightKey={highlightKey}") {
        fun createRoute(highlightKey: String? = null) =
            if (highlightKey != null) "palette_style_settings?highlightKey=$highlightKey" else "palette_style_settings"
    }
    object Experimental : Screen("experimental_settings?highlightKey={highlightKey}") {
        fun createRoute(highlightKey: String? = null) =
            if (highlightKey != null) "experimental_settings?highlightKey=$highlightKey" else "experimental_settings"
    }
    object NavBarCrRad : Screen("nav_bar_corner_radius?highlightKey={highlightKey}") {
        fun createRoute(highlightKey: String? = null) =
            if (highlightKey != null) "nav_bar_corner_radius?highlightKey=$highlightKey" else "nav_bar_corner_radius"
    }
    object PlaylistDetail : Screen("playlist_detail/{playlistId}") {
        fun createRoute(playlistId: String) = "playlist_detail/$playlistId"
    }

    object MixDetail : Screen("mix_detail/{mixId}") {
        fun createRoute(mixId: String) = "mix_detail/$mixId"
    }
    object RecentlyPlayed : Screen("recently_played")
    object RecentlyAdded : Screen("recently_added")
    object TopTracks : Screen("top_tracks")
    object Stats : Screen("stats")
    object Recap : Screen("recap/{range}/{year}") {
        fun createRoute(range: StatsTimeRange, year: Int) = "recap/${range.name}/$year"
    }
    object Duplicates : Screen("duplicates?highlightKey={highlightKey}") {
        fun createRoute(highlightKey: String? = null) =
            if (highlightKey != null) "duplicates?highlightKey=$highlightKey" else "duplicates"
    }
    object GenreDetail : Screen("genre_detail/{genreId}") {
        fun createRoute(genreId: String) = "genre_detail/$genreId"
    }
    object GenreDetailList : Screen("genre_detail_list/{genreId}/{view}") {
        fun createRoute(genreId: String, view: String) = "genre_detail_list/$genreId/$view"
    }
    object DJSpace : Screen("dj_space")
    object AlbumDetail : Screen("album_detail/{albumId}") {
        fun createRoute(albumId: Long) = "album_detail/$albumId"
    }

    object ArtistDetail : Screen("artist_detail/{artistId}") {
        fun createRoute(artistId: Long) = "artist_detail/$artistId"
    }

    object ArtistDetailList : Screen("artist_detail_list/{artistId}/{view}") {
        fun createRoute(artistId: Long, view: String) = "artist_detail_list/$artistId/$view"
    }

    object EditTransition : Screen("edit_transition?playlistId={playlistId}") {
        fun createRoute(playlistId: String?) =
            if (playlistId != null) "edit_transition?playlistId=$playlistId" else "edit_transition"
    }

    object About : Screen("about")
    object EasterEgg : Screen("easter_egg")

    object ArtistSettings : Screen("artist_settings?highlightKey={highlightKey}") {
        fun createRoute(highlightKey: String? = null) =
            if (highlightKey != null) "artist_settings?highlightKey=$highlightKey" else "artist_settings"
    }
    object DelimiterConfig : Screen("delimiter_config")
    object WordDelimiterConfig : Screen("word_delimiter_config")
    object GenreDelimiterConfig : Screen("genre_delimiter_config")
    object UnsplitArtistsConfig : Screen("unsplit_artists_config")
    object UnsplitGenresConfig : Screen("unsplit_genres_config")
    object ManageFolders : Screen("manage_folders")
    object Equalizer : Screen("equalizer?highlightKey={highlightKey}") {
        fun createRoute(highlightKey: String? = null) =
            if (highlightKey != null) "equalizer?highlightKey=$highlightKey" else "equalizer"
    }
    object AdvancedAudio : Screen("advanced_audio?highlightKey={highlightKey}") {
        fun createRoute(highlightKey: String? = null) =
            if (highlightKey != null) "advanced_audio?highlightKey=$highlightKey" else "advanced_audio"
    }
    object HeadphoneCorrection : Screen("headphone_correction?highlightKey={highlightKey}") {
        fun createRoute(highlightKey: String? = null) =
            if (highlightKey != null) "headphone_correction?highlightKey=$highlightKey" else "headphone_correction"
    }
    object DeviceCapabilities : Screen("device_capabilities?highlightKey={highlightKey}") {
        fun createRoute(highlightKey: String? = null) =
            if (highlightKey != null) "device_capabilities?highlightKey=$highlightKey" else "device_capabilities"
    }
    object JellyfinDashboard : Screen("jellyfin_dashboard")
    object Licenses : Screen("licenses")
    object Updates : Screen("updates")
    object NavidromeDashboard : Screen("navidrome_dashboard")
    object CloudDownloads : Screen("cloud_downloads")
    object Dictionaries : Screen("dictionaries")
    object ColorScheme : Screen("color_scheme_settings")
    object ColorSchemeEditor : Screen("color_scheme_editor/{themeId}") {
        fun createRoute(themeId: String) = "color_scheme_editor/$themeId"
    }

    object AudioBookmarks : Screen("audio_bookmarks")
    object AudioBookmarkFolder : Screen("audio_bookmarks/{songId}") {
        fun createRoute(songId: String) = "audio_bookmarks/${Uri.encode(songId)}"
    }

}
