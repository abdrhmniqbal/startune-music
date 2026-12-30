package com.startune.music.presentation.settings.search

import com.startune.music.R
import com.startune.music.presentation.model.SettingsCategory
import com.startune.music.presentation.navigation.Screen
import com.startune.music.presentation.navigation.navigateSafely

object SettingsRegistry {

    val allSettings: List<SettingSpec> by lazy {
        listOf(
            // --- LIBRARY CATEGORY ---
            SettingSpec(
                id = "library_excluded_directories",
                itemKey = "item_library_excluded_directories",
                titleRes = R.string.setup_excluded_folders_title,
                subtitleRes = R.string.setcat_excluded_directories_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("folder", "manage folders", "whitelist", "blacklist", "allow", "ignore", "exclude", "directories", "hidden")
            ),
            SettingSpec(
                id = "library_artists",
                itemKey = "item_library_artists",
                titleRes = R.string.setcat_artists_title,
                subtitleRes = R.string.setcat_artists_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.ArtistSettings.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("artist", "genre", "delimiters", "split", "multi artist", "parsing", "separator")
            ),
            SettingSpec(
                id = "library_group_local_albums_by_title",
                itemKey = "item_library_group_local_albums_by_title",
                titleRes = R.string.setcat_group_local_albums_by_title,
                subtitleRes = R.string.setcat_group_local_albums_by_title_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("album artist", "album title", "merge albums", "split albums", "compilation"),
                getValue = { it.groupLocalAlbumsByTitle },
                onToggle = { viewModel, checked -> viewModel.setGroupLocalAlbumsByTitle(checked) }
            ),
            // Rows of the artist settings page. createRoute(), not .route: the raw route
            // already ends in "?highlightKey={highlightKey}".
            SettingSpec(
                id = "artist_char_delimiters",
                itemKey = "item_artist_char_delimiters",
                titleRes = R.string.presentation_batch_g_artist_item_char_delimiters,
                subtitleRes = R.string.setcat_artists_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.ArtistSettings.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "delimiter", "separator", "split artists", "multiple artists", "slash", "semicolon", "comma"
                )
            ),
            SettingSpec(
                id = "artist_word_delimiters",
                itemKey = "item_artist_word_delimiters",
                titleRes = R.string.word_delimiters_screen_title,
                subtitleRes = R.string.setcat_artists_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.ArtistSettings.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("word delimiter", "feat", "featuring", "ft", "split artists")
            ),
            // Navigable rather than SWITCH: these toggles live in ArtistSettingsViewModel,
            // not in SettingsUiState.
            SettingSpec(
                id = "artist_extract_from_title",
                itemKey = "item_artist_extract_from_title",
                titleRes = R.string.presentation_batch_g_artist_extract_from_title,
                subtitleRes = R.string.presentation_batch_g_artist_extract_from_title_sub,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.ArtistSettings.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("feat in title", "featured artists", "extract artists", "song title")
            ),
            // An action because the stats route declares no highlightKey argument to append.
            SettingSpec(
                id = "listening_stats",
                itemKey = "item_listening_stats",
                titleRes = R.string.presentation_batch_g_stats_title,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Stats.route,
                type = SettingType.ACTION,
                keywordsStatic = listOf(
                    "stats", "statistics", "listening", "history", "habits", "top songs", "most played", "heavy rotation"
                ),
                onAction = { it.navigateSafely(Screen.Stats.route) }
            ),
            SettingSpec(
                id = "library_min_duration",
                itemKey = "item_library_min_duration",
                titleRes = R.string.setcat_min_song_duration,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("duration", "short songs", "filter", "seconds", "length")
            ),
            SettingSpec(
                id = "library_min_tracks",
                itemKey = "item_library_min_tracks",
                titleRes = R.string.setcat_min_tracks_per_album,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("tracks", "album", "filter", "singles")
            ),
            SettingSpec(
                id = "library_min_artist_tracks",
                itemKey = "item_library_min_artist_tracks",
                titleRes = R.string.setcat_min_tracks_per_artist,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("tracks", "artist", "filter", "songs")
            ),
            SettingSpec(
                id = "library_album_art_cache",
                itemKey = "item_library_album_art_cache",
                titleRes = R.string.setcat_album_art_cache_limit,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("cache", "storage", "album art", "artwork", "size", "space")
            ),
            SettingSpec(
                id = "library_refresh",
                itemKey = "item_library_refresh",
                titleRes = R.string.presentation_batch_f_refresh_library_title,
                subtitleRes = R.string.presentation_batch_f_refresh_library_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.ACTION,
                keywordsStatic = listOf("scan", "rescan", "sync", "refresh", "rebuild", "database")
            ),
            SettingSpec(
                id = "library_m3u_sync",
                itemKey = "item_library_m3u_sync",
                titleRes = R.string.setcat_m3u_sync_title,
                subtitleRes = R.string.setcat_m3u_sync_disabled_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("m3u", "m3u8", "playlist", "sync", "folder", "import", "export")
            ),
            SettingSpec(
                id = "library_m3u_sync_now",
                itemKey = "item_library_m3u_sync_now",
                titleRes = R.string.setcat_m3u_sync_now_title,
                subtitleRes = R.string.setcat_m3u_sync_now_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.ACTION,
                keywordsStatic = listOf("m3u", "playlist", "sync now", "reconcile")
            ),
            SettingSpec(
                id = "library_auto_scan_lrc",
                itemKey = "item_library_auto_scan_lrc",
                titleRes = R.string.setcat_auto_scan_lrc_title,
                subtitleRes = R.string.setcat_auto_scan_lrc_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("lrc", "lyrics", "file", "scan"),
                getValue = { it.autoScanLrcFiles },
                onToggle = { viewModel, checked -> viewModel.setAutoScanLrcFiles(checked) }
            ),
            SettingSpec(
                id = "library_auto_scan_on_launch",
                itemKey = "item_library_auto_scan_on_launch",
                titleRes = R.string.setcat_auto_scan_on_launch_title,
                subtitleRes = R.string.setcat_auto_scan_on_launch_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("scan", "library", "launch", "startup", "open", "automatic"),
                getValue = { it.autoScanOnLaunch },
                onToggle = { viewModel, checked -> viewModel.setAutoScanOnLaunch(checked) }
            ),
            SettingSpec(
                id = "library_folder_album_art",
                itemKey = "item_library_folder_album_art",
                titleRes = R.string.setcat_folder_album_art_title,
                subtitleRes = R.string.setcat_folder_album_art_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf(
                    "cover", "cover.jpg", "folder.jpg", "album art", "artwork", "image", "folder",
                    "artist", "artist.jpg", "artist.png", "band.jpg", "band.png", "artist photo"
                ),
                getValue = { it.useFolderAlbumArt },
                onToggle = { viewModel, checked -> viewModel.setUseFolderAlbumArt(checked) }
            ),
            SettingSpec(
                id = "library_find_duplicates",
                itemKey = "item_library_find_duplicates",
                titleRes = R.string.setcat_find_duplicates_title,
                subtitleRes = R.string.setcat_find_duplicates_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Duplicates.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("duplicate", "cleanup", "copies", "same song")
            ),
            SettingSpec(
                id = "library_external_lyrics",
                itemKey = "item_library_external_lyrics",
                titleRes = R.string.setcat_external_lyrics_title,
                subtitleRes = R.string.setcat_external_lyrics_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("lrclib", "online lyrics", "fetch", "internet", "download lyrics"),
                getValue = { it.externalLyricsEnabled },
                onToggle = { viewModel, checked -> viewModel.setExternalLyricsEnabled(checked) }
            ),
            SettingSpec(
                id = "library_external_artist_images",
                itemKey = "item_library_external_artist_images",
                titleRes = R.string.setcat_external_artist_images_title,
                subtitleRes = R.string.setcat_external_artist_images_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("deezer", "artist image", "artwork", "photos", "pictures"),
                getValue = { it.externalArtistImagesEnabled },
                onToggle = { viewModel, checked -> viewModel.setExternalArtistImagesEnabled(checked) }
            ),
            SettingSpec(
                id = "library_external_artist_bios",
                itemKey = "item_library_external_artist_bios",
                titleRes = R.string.setcat_external_artist_bios_title,
                subtitleRes = R.string.setcat_external_artist_bios_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("lastfm", "last.fm", "artist bio", "biography", "about artist"),
                getValue = { it.externalArtistBiosEnabled },
                onToggle = { viewModel, checked -> viewModel.setExternalArtistBiosEnabled(checked) }
            ),
            SettingSpec(
                id = "library_lyrics_source_priority",
                itemKey = "item_library_lyrics_source_priority",
                titleRes = R.string.setcat_lyrics_source_priority_label,
                subtitleRes = R.string.setcat_lyrics_source_priority_desc,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("lyrics source", "embedded", "online", "priority", "lrc")
            ),
            SettingSpec(
                id = "lyrics_word_highlight",
                itemKey = "item_lyrics_word_highlight",
                titleRes = R.string.lyrics_highlight_style_title,
                subtitleRes = R.string.lyrics_highlight_style_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("karaoke", "word highlight", "gradient", "sweep", "fade", "word by word")
            ),
            SettingSpec(
                id = "lyrics_duet_layout",
                itemKey = "item_lyrics_duet_layout",
                titleRes = R.string.lyrics_duet_layout_title,
                subtitleRes = R.string.lyrics_duet_layout_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("duet", "singer", "voices", "v1", "v2", "alignment"),
                getValue = { it.lyricsDuetLayoutEnabled },
                onToggle = { viewModel, checked -> viewModel.setLyricsDuetLayoutEnabled(checked) }
            ),
            SettingSpec(
                id = "lyrics_background_vocals",
                itemKey = "item_lyrics_background_vocals",
                titleRes = R.string.lyrics_background_vocals_title,
                subtitleRes = R.string.lyrics_background_vocals_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("background vocals", "backing vocals", "bg", "adlib", "harmony"),
                getValue = { it.showLyricsBackgroundVocals },
                onToggle = { viewModel, checked -> viewModel.setShowLyricsBackgroundVocals(checked) }
            ),
            SettingSpec(
                id = "library_reset_imported_lyrics",
                itemKey = "item_library_reset_imported_lyrics",
                titleRes = R.string.setcat_reset_imported_lyrics_title,
                subtitleRes = R.string.setcat_reset_imported_lyrics_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("reset lyrics", "clear", "remove", "delete lyrics")
            ),

            // --- ACCOUNTS (grouped under Library) ---
            SettingSpec(
                id = "accounts_hub",
                itemKey = "item_accounts_hub",
                titleRes = R.string.settings_accounts_row_title,
                subtitleRes = R.string.settings_accounts_row_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Accounts.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "accounts", "navidrome", "jellyfin", "subsonic", "streaming",
                    "server", "login", "favorites", "favourites", "sync"
                )
            ),
            SettingSpec(
                id = "cloud_downloads",
                itemKey = "item_cloud_downloads",
                titleRes = R.string.cloud_downloads_title,
                subtitleRes = R.string.cloud_downloads_settings_subtitle,
                category = SettingsCategory.DATA_STORAGE,
                subscreenRoute = Screen.CloudDownloads.route,
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("downloads", "offline", "cloud", "storage", "jellyfin")
            ),
            SettingSpec(
                id = "accounts_listenbrainz",
                itemKey = "item_accounts_listenbrainz",
                titleRes = R.string.accounts_listenbrainz_title,
                subtitleRes = R.string.accounts_listenbrainz_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Accounts.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("scrobble", "scrobbling", "listens", "maloja", "last.fm", "history")
            ),
            SettingSpec(
                id = "accounts_lastfm",
                itemKey = "item_accounts_lastfm",
                titleRes = R.string.lastfm_integration,
                subtitleRes = R.string.accounts_lastfm_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Accounts.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("scrobble", "scrobbling", "last.fm", "lastfm", "history")
            ),

            // --- APPEARANCE CATEGORY ---
            SettingSpec(
                id = "appearance_app_language",
                itemKey = "item_appearance_app_language",
                titleRes = R.string.setcat_app_language_label,
                subtitleRes = R.string.setcat_app_language_desc,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("language", "locale", "translation", "english", "region")
            ),
            SettingSpec(
                id = "appearance_app_theme",
                itemKey = "item_appearance_app_theme",
                titleRes = R.string.setcat_app_theme_label,
                subtitleRes = R.string.setcat_app_theme_desc,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("dark mode", "light mode", "theme", "system", "night")
            ),
            SettingSpec(
                id = "appearance_color_scheme",
                itemKey = "item_appearance_color_scheme",
                titleRes = R.string.setcat_color_scheme_title,
                subtitleRes = R.string.setcat_color_scheme_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.ColorScheme.route,
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("color", "scheme", "theme", "nord", "dracula", "catppuccin", "gruvbox", "tokyo", "solarized", "everforest", "ayu", "dynamic", "custom")
            ),
            SettingSpec(
                id = "appearance_artwork_color_details",
                itemKey = "item_appearance_artwork_color_details",
                titleRes = R.string.setcat_artwork_color_details_title,
                subtitleRes = R.string.setcat_artwork_color_details_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("artwork", "color", "detail", "album", "artist", "genre")
            ),
            SettingSpec(
                id = "appearance_pitch_black",
                itemKey = "item_appearance_pitch_black",
                titleRes = R.string.setcat_pitch_black_title,
                subtitleRes = R.string.setcat_pitch_black_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf(
                    "pitch black", "amoled", "oled", "black", "battery", "dark", "pure black"
                ),
                getValue = { it.pitchBlackEnabled },
                onToggle = { viewModel, checked ->
                    viewModel.setPitchBlackEnabled(checked)
                }
            ),
            SettingSpec(
                id = "appearance_app_icon",
                itemKey = "item_appearance_app_icon",
                titleRes = R.string.app_icon_title,
                subtitleRes = R.string.app_icon_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "icon", "launcher", "home screen", "app icon", "logo", "monochrome", "amoled", "retro", "vinyl"
                )
            ),
            SettingSpec(
                id = "appearance_global_now_playing_theme",
                itemKey = "item_appearance_global_now_playing_theme",
                titleRes = R.string.setcat_global_now_playing_theme_title,
                subtitleRes = R.string.setcat_global_now_playing_theme_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf(
                    "now playing", "album art", "dynamic colors", "app theme", "palette"
                ),
                getValue = { it.globalNowPlayingThemeEnabled },
                onToggle = { viewModel, checked ->
                    viewModel.setGlobalNowPlayingThemeEnabled(checked)
                }
            ),
            SettingSpec(
                id = "appearance_smooth_corners",
                itemKey = "item_appearance_smooth_corners",
                titleRes = R.string.setcat_smooth_corners_title,
                subtitleRes = R.string.setcat_smooth_corners_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("corners", "shape", "rounded", "squircle", "performance")
            ),
            SettingSpec(
                id = "appearance_player_theme",
                itemKey = "item_appearance_player_theme",
                titleRes = R.string.setcat_player_theme_label,
                subtitleRes = R.string.setcat_player_theme_desc,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("player theme", "album art", "dynamic colors", "now playing")
            ),
            SettingSpec(
                id = "appearance_show_player_file_info",
                itemKey = "item_appearance_show_player_file_info",
                titleRes = R.string.setcat_show_player_file_info_title,
                subtitleRes = R.string.setcat_show_player_file_info_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("codec", "bitrate", "sample rate", "file info", "format"),
                getValue = { it.showPlayerFileInfo },
                onToggle = { viewModel, checked -> viewModel.setShowPlayerFileInfo(checked) }
            ),
            SettingSpec(
                id = "appearance_palette_style",
                itemKey = "item_appearance_palette_style",
                titleRes = R.string.setcat_album_art_palette_title,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.PaletteStyle.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("palette", "color", "monet", "material you", "accent", "album colors")
            ),
            SettingSpec(
                id = "appearance_player_buttons",
                itemKey = "item_appearance_player_buttons",
                titleRes = R.string.setting_player_buttons_title,
                subtitleRes = R.string.setting_player_buttons_desc,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "player buttons", "toolbar", "shuffle", "repeat", "favorite",
                    "lyrics", "queue", "sleep timer", "equalizer", "now playing"
                )
            ),
            SettingSpec(
                id = "appearance_carousel_style",
                itemKey = "item_appearance_carousel_style",
                titleRes = R.string.setcat_carousel_style_label,
                subtitleRes = R.string.setcat_carousel_style_desc,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("carousel", "peek", "album covers", "swipe")
            ),
            SettingSpec(
                id = "appearance_collage_pattern",
                itemKey = "item_appearance_collage_pattern",
                titleRes = R.string.setcat_collage_pattern_label,
                subtitleRes = R.string.setcat_collage_pattern_desc,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("collage", "home", "your mix", "pattern", "grid")
            ),
            SettingSpec(
                id = "appearance_collage_auto_rotate",
                itemKey = "item_appearance_collage_auto_rotate",
                titleRes = R.string.setcat_auto_rotate_patterns_title,
                subtitleRes = R.string.setcat_auto_rotate_patterns_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("rotate", "collage", "cycle", "shuffle patterns"),
                getValue = { it.collageAutoRotate },
                onToggle = { viewModel, checked -> viewModel.setCollageAutoRotate(checked) }
            ),
            SettingSpec(
                id = "appearance_navbar_style",
                itemKey = "item_appearance_navbar_style",
                titleRes = R.string.setcat_navbar_style_label,
                subtitleRes = R.string.setcat_navbar_style_desc,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("navbar", "navigation bar", "full width", "bottom bar")
            ),
            SettingSpec(
                id = "appearance_navbar_compact",
                itemKey = "item_appearance_navbar_compact",
                titleRes = R.string.setcat_compact_mode_title,
                subtitleRes = R.string.setcat_compact_mode_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("compact", "navbar", "icons", "height", "small"),
                getValue = { it.navBarCompactMode },
                onToggle = { viewModel, checked -> viewModel.setNavBarCompactMode(checked) }
            ),
            SettingSpec(
                id = "appearance_navbar_corner",
                itemKey = "item_appearance_navbar_corner",
                titleRes = R.string.setcat_navbar_corner_title,
                subtitleRes = R.string.setcat_navbar_corner_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.NavBarCrRad.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("corner radius", "rounded", "navbar", "roundness")
            ),
            SettingSpec(
                id = "appearance_immersive_lyrics",
                itemKey = "item_appearance_immersive_lyrics",
                titleRes = R.string.setcat_immersive_lyrics_title,
                subtitleRes = R.string.setcat_immersive_lyrics_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("immersive", "lyrics", "fullscreen", "auto hide", "controls"),
                getValue = { it.immersiveLyricsEnabled },
                onToggle = { viewModel, checked -> viewModel.setImmersiveLyricsEnabled(checked) }
            ),
            // Shown only while immersive lyrics is on.
            SettingSpec(
                id = "appearance_lyrics_auto_hide_delay",
                itemKey = "item_appearance_lyrics_auto_hide_delay",
                titleRes = R.string.setcat_auto_hide_delay_label,
                subtitleRes = R.string.setcat_auto_hide_delay_desc,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("auto hide", "delay", "timeout", "lyrics", "controls")
            ),
            SettingSpec(
                id = "appearance_show_scrollbar",
                itemKey = "item_appearance_show_scrollbar",
                titleRes = R.string.setcat_show_scrollbar_title,
                subtitleRes = R.string.setcat_show_scrollbar_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("scrollbar", "scroll", "fast scroll", "indicator"),
                getValue = { it.showScrollbar },
                onToggle = { viewModel, checked -> viewModel.setShowScrollbar(checked) }
            ),
            SettingSpec(
                id = "appearance_default_tab",
                itemKey = "item_appearance_default_tab",
                titleRes = R.string.setcat_default_tab_label,
                subtitleRes = R.string.setcat_default_tab_desc,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("launch", "start screen", "default tab", "startup")
            ),
            SettingSpec(
                id = "appearance_library_navigation",
                itemKey = "item_appearance_library_navigation",
                titleRes = R.string.setcat_library_navigation_label,
                subtitleRes = R.string.setcat_library_navigation_desc,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("library tabs", "pill", "navigation mode", "tab row")
            ),

            // --- PLAYBACK CATEGORY ---
            SettingSpec(
                id = "playback_keep_playing",
                itemKey = "item_playback_keep_playing",
                titleRes = R.string.setcat_keep_playing_label,
                subtitleRes = R.string.setcat_keep_playing_desc,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("background", "close app", "swipe away", "recents", "keep playing"),
                getValue = { it.keepPlayingInBackground },
                onToggle = { viewModel, checked -> viewModel.setKeepPlayingInBackground(checked) }
            ),
            SettingSpec(
                id = "playback_allow_automation",
                itemKey = "item_playback_allow_automation",
                titleRes = R.string.automation_allow_title,
                subtitleRes = R.string.automation_allow_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("automation", "tasker", "automate", "macrodroid", "intent", "broadcast", "routine"),
                getValue = { it.allowAutomationApps },
                onToggle = { viewModel, checked -> viewModel.setAllowAutomationApps(checked) }
            ),
            SettingSpec(
                id = "playback_audio_visualizer",
                itemKey = "item_playback_audio_visualizer",
                titleRes = R.string.setcat_audio_visualizer_title,
                subtitleRes = R.string.setcat_audio_visualizer_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("visualizer", "audio bars", "bars", "waveform", "spectrum", "full player"),
                getValue = { it.audioVisualizerEnabled },
                onToggle = { viewModel, checked -> viewModel.setAudioVisualizerEnabled(checked) }
            ),
            SettingSpec(
                id = "playback_seekbar_style",
                itemKey = "item_playback_seekbar_style",
                titleRes = R.string.seekbar_style_label,
                subtitleRes = R.string.seekbar_style_desc,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("seekbar", "seek bar", "progress bar", "waveform", "wavy", "flat", "slider")
            ),
            SettingSpec(
                id = "playback_restore_last_position",
                itemKey = "item_playback_restore_last_position",
                titleRes = R.string.setcat_restore_last_position_title,
                subtitleRes = R.string.setcat_restore_last_position_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("restore", "last position", "resume", "reopen", "continue where you left off"),
                getValue = { it.restoreLastPosition },
                onToggle = { viewModel, checked -> viewModel.setRestoreLastPosition(checked) }
            ),
            SettingSpec(
                id = "playback_resume_after_call",
                itemKey = "item_playback_resume_after_call",
                titleRes = R.string.setcat_resume_after_call_title,
                subtitleRes = R.string.setcat_resume_after_call_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("call", "phone", "resume"),
                getValue = { it.resumeAfterCall },
                onToggle = { viewModel, checked -> viewModel.setResumeAfterCall(checked) }
            ),
            SettingSpec(
                id = "playback_resume_on_start",
                itemKey = "item_playback_resume_on_start",
                titleRes = R.string.setcat_resume_on_start_title,
                subtitleRes = R.string.setcat_resume_on_start_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("resume", "start", "launch", "reopen"),
                getValue = { it.resumeOnStart },
                onToggle = { viewModel, checked -> viewModel.setResumeOnStart(checked) }
            ),
            SettingSpec(
                id = "playback_resume_on_reopen",
                itemKey = "item_playback_resume_on_reopen",
                titleRes = R.string.setcat_resume_on_reopen_title,
                subtitleRes = R.string.setcat_resume_on_reopen_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("resume", "reopen", "return", "foreground"),
                getValue = { it.resumeOnReopen },
                onToggle = { viewModel, checked -> viewModel.setResumeOnReopen(checked) }
            ),
            SettingSpec(
                id = "playback_ignore_short_focus_loss",
                itemKey = "item_playback_ignore_short_focus_loss",
                titleRes = R.string.setcat_ignore_short_focus_loss_title,
                subtitleRes = R.string.setcat_ignore_short_focus_loss_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("focus", "short", "notification", "interruption", "ignore"),
                getValue = { it.ignoreShortFocusLoss },
                onToggle = { viewModel, checked -> viewModel.setIgnoreShortFocusLoss(checked) }
            ),
            SettingSpec(
                id = "playback_pause_in_call",
                itemKey = "item_playback_pause_in_call",
                titleRes = R.string.setcat_pause_in_call_title,
                subtitleRes = R.string.setcat_pause_in_call_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("call", "phone", "pause"),
                getValue = { it.pauseInCall },
                onToggle = { viewModel, checked -> viewModel.setPauseInCall(checked) }
            ),
            SettingSpec(
                id = "playback_resume_on_focus_gain",
                itemKey = "item_playback_resume_on_focus_gain",
                titleRes = R.string.setcat_resume_on_focus_gain_title,
                subtitleRes = R.string.setcat_resume_on_focus_gain_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("focus", "resume", "gain"),
                getValue = { it.resumeOnFocusGain },
                onToggle = { viewModel, checked -> viewModel.setResumeOnFocusGain(checked) }
            ),
            SettingSpec(
                id = "playback_duck_volume",
                itemKey = "item_playback_duck_volume",
                titleRes = R.string.setcat_duck_volume_title,
                subtitleRes = R.string.setcat_duck_volume_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("duck", "volume", "lower", "focus"),
                getValue = { it.duckVolume },
                onToggle = { viewModel, checked -> viewModel.setDuckVolume(checked) }
            ),
            SettingSpec(
                id = "playback_respect_permanent_focus_loss",
                itemKey = "item_playback_respect_permanent_focus_loss",
                titleRes = R.string.setcat_respect_permanent_focus_loss_title,
                subtitleRes = R.string.setcat_respect_permanent_focus_loss_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("focus", "permanent", "loss", "pause"),
                getValue = { it.respectPermanentFocusLoss },
                onToggle = { viewModel, checked -> viewModel.setRespectPermanentFocusLoss(checked) }
            ),
            SettingSpec(
                id = "playback_queue_aware_next",
                itemKey = "item_playback_queue_aware_next",
                titleRes = R.string.setcat_queue_aware_next_title,
                subtitleRes = R.string.setcat_queue_aware_next_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("queue", "play next", "order", "up next"),
                getValue = { it.queueAwareNext },
                onToggle = { viewModel, checked -> viewModel.setQueueAwareNext(checked) }
            ),
            SettingSpec(
                id = "playback_battery_optimization",
                itemKey = "item_playback_battery_optimization",
                titleRes = R.string.setup_battery_optimization_title,
                subtitleRes = R.string.setcat_battery_optimization_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.SettingsCategory.createRoute("developer"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("battery", "optimization", "background", "playback", "interruptions")
            ),
            SettingSpec(
                id = "playback_keep_screen_awake",
                itemKey = "item_playback_keep_screen_awake",
                titleRes = R.string.setcat_keep_screen_awake_title,
                subtitleRes = R.string.setcat_keep_screen_awake_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf(
                    "screen", "awake", "display", "driving", "sleep", "lock"
                ),
                getValue = { it.keepScreenAwakeWhilePlaying },
                onToggle = { viewModel, checked ->
                    viewModel.setKeepScreenAwakeWhilePlaying(checked)
                }
            ),
            SettingSpec(
                id = "playback_replaygain",
                itemKey = "item_playback_replaygain",
                titleRes = R.string.setcat_replaygain_enable_title,
                subtitleRes = R.string.setcat_replaygain_enable_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("replaygain", "volume", "normalization", "gain", "loudness"),
                getValue = { it.replayGainEnabled },
                onToggle = { viewModel, checked -> viewModel.setReplayGainEnabled(checked) }
            ),
            // Shown only while ReplayGain is on.
            SettingSpec(
                id = "playback_gain_mode",
                itemKey = "item_playback_gain_mode",
                titleRes = R.string.setcat_gain_mode_label,
                subtitleRes = R.string.setcat_gain_mode_desc,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("gain mode", "replaygain", "album gain", "track gain", "normalization")
            ),
            // Navigable rather than SWITCH: the toggle is nested under ReplayGain and
            // disabled while it is off, so search jumps to the row instead of flipping
            // it behind ReplayGain's back.
            SettingSpec(
                id = "playback_loudness_analysis",
                itemKey = "item_playback_loudness_analysis",
                titleRes = R.string.setcat_loudness_analysis_title,
                subtitleRes = R.string.setcat_loudness_analysis_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("loudness", "ebu r128", "lufs", "scan", "analyze", "replaygain", "normalization", "untagged")
            ),
            // Shown only while ReplayGain and loudness analysis are on.
            SettingSpec(
                id = "playback_loudness_scan_now",
                itemKey = "item_playback_loudness_scan_now",
                titleRes = R.string.setcat_loudness_scan_now_title,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("loudness scan", "analyze now", "measure loudness", "lufs")
            ),
            SettingSpec(
                id = "playback_headset_resume",
                itemKey = "item_playback_headset_resume",
                titleRes = R.string.setcat_headphones_resume_title,
                subtitleRes = R.string.setcat_headphones_resume_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("headphones", "bluetooth", "resume", "reconnect", "earbuds"),
                getValue = { it.resumeOnHeadsetReconnect },
                onToggle = { viewModel, checked -> viewModel.setResumeOnHeadsetReconnect(checked) }
            ),
            SettingSpec(
                id = "playback_crossfade",
                itemKey = "item_playback_crossfade",
                titleRes = R.string.setcat_crossfade_label,
                subtitleRes = R.string.setcat_crossfade_desc,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("crossfade", "fade", "transition", "smooth", "blend"),
                getValue = { it.isCrossfadeEnabled },
                onToggle = { viewModel, checked -> viewModel.setCrossfadeEnabled(checked) }
            ),
            // Shown only while crossfade is on.
            SettingSpec(
                id = "playback_crossfade_duration",
                itemKey = "item_playback_crossfade_duration",
                titleRes = R.string.setcat_crossfade_duration,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("crossfade", "duration", "seconds", "fade length", "transition time")
            ),
            SettingSpec(
                id = "playback_smart_crossfade",
                itemKey = "item_playback_smart_crossfade",
                titleRes = R.string.setcat_smart_crossfade_title,
                subtitleRes = R.string.setcat_smart_crossfade_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("smart", "crossfade", "bpm", "tempo", "beat", "dj", "blend"),
                getValue = { it.smartCrossfadeEnabled },
                onToggle = { viewModel, checked -> viewModel.setSmartCrossfadeEnabled(checked) }
            ),
            SettingSpec(
                id = "playback_speed",
                itemKey = "item_playback_speed",
                titleRes = R.string.setcat_playback_speed_pitch,
                subtitleRes = R.string.playback_pitch_description,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "speed", "tempo", "rate", "faster", "slower",
                    "pitch", "key", "transpose", "semitone", "octave",
                    "podcast", "audiobook", "custom", "exact"
                )
            ),
            SettingSpec(
                id = "playback_audio_output_mode",
                itemKey = "item_playback_audio_output_mode",
                titleRes = R.string.setcat_audio_output_mode_title,
                subtitleRes = R.string.setcat_audio_output_mode_description,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "audio", "output", "direct", "hifi", "high fidelity",
                    "pcm", "float", "quality", "lossless", "bit-perfect",
                    "bitperfect", "usb", "dac"
                )
            ),
            SettingSpec(
                id = "playback_disable_effects_on_dac",
                itemKey = "item_playback_disable_effects_on_dac",
                titleRes = R.string.setcat_disable_effects_on_dac_title,
                subtitleRes = R.string.setcat_disable_effects_on_dac_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf(
                    "dac", "usb", "bit-perfect", "bitperfect", "equalizer", "effect", "bypass"
                ),
                getValue = { it.disableEffectsOnDac },
                onToggle = { viewModel, checked -> viewModel.setDisableEffectsOnDac(checked) }
            ),
            SettingSpec(
                id = "playback_persistent_shuffle",
                itemKey = "item_playback_persistent_shuffle",
                titleRes = R.string.setcat_persistent_shuffle_title,
                subtitleRes = R.string.setcat_persistent_shuffle_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("shuffle", "remember", "persist", "random"),
                getValue = { it.persistentShuffleEnabled },
                onToggle = { viewModel, checked -> viewModel.setPersistentShuffleEnabled(checked) }
            ),
            SettingSpec(
                id = "playback_show_queue_history",
                itemKey = "item_playback_show_queue_history",
                titleRes = R.string.setcat_show_queue_history_title,
                subtitleRes = R.string.setcat_show_queue_history_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("queue", "history", "previous songs", "played"),
                getValue = { it.showQueueHistory },
                onToggle = { viewModel, checked -> viewModel.setShowQueueHistory(checked) }
            ),

            SettingSpec(
                id = "notifications_app_update",
                itemKey = "item_notifications_app_update",
                titleRes = R.string.setcat_app_update_notifications_title,
                subtitleRes = R.string.setcat_app_update_notifications_enabled,
                category = SettingsCategory.NOTIFICATIONS,
                subscreenRoute = Screen.SettingsCategory.createRoute("notifications"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("update", "notification", "new version"),
                getValue = { it.appUpdateNotificationsEnabled },
                onToggle = { viewModel, checked -> viewModel.setAppUpdateNotificationsEnabled(checked) }
            ),
            SettingSpec(
                id = "developer_allow_insecure_connections",
                itemKey = "item_developer_allow_insecure_connections",
                titleRes = R.string.setcat_allow_insecure_connections_title,
                subtitleRes = R.string.setcat_allow_insecure_connections_disabled,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.SettingsCategory.createRoute("developer"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("insecure", "ssl", "tls", "certificate", "self-signed", "https"),
                getValue = { it.allowInsecureConnections },
                onToggle = { viewModel, checked -> viewModel.setAllowInsecureConnections(checked) }
            ),
            SettingSpec(
                id = "notifications_include_prereleases",
                itemKey = "item_notifications_include_prereleases",
                titleRes = R.string.setcat_include_prereleases_title,
                subtitleRes = R.string.setcat_include_prereleases_enabled,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.SettingsCategory.createRoute("developer"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("prerelease", "preview", "beta", "rc"),
                getValue = { it.includePrereleases },
                onToggle = { viewModel, checked -> viewModel.setIncludePrereleases(checked) }
            ),
            SettingSpec(
                id = "notifications_indexer",
                itemKey = "item_notifications_indexer",
                titleRes = R.string.setcat_indexer_notifications_title,
                subtitleRes = R.string.setcat_indexer_notifications_enabled,
                category = SettingsCategory.NOTIFICATIONS,
                subscreenRoute = Screen.SettingsCategory.createRoute("notifications"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("scan", "indexing", "notification", "progress"),
                getValue = { it.indexerNotificationsEnabled },
                onToggle = { viewModel, checked -> viewModel.setIndexerNotificationsEnabled(checked) }
            ),
            // --- BEHAVIOR CATEGORY ---
            SettingSpec(
                id = "behavior_folder_back_gesture",
                itemKey = "item_behavior_folder_back_gesture",
                titleRes = R.string.setcat_folder_back_gesture_title,
                subtitleRes = R.string.setcat_folder_back_gesture_subtitle,
                category = SettingsCategory.BEHAVIOR,
                subscreenRoute = Screen.SettingsCategory.createRoute("behavior"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("back gesture", "folders", "navigation", "system back"),
                getValue = { it.folderBackGestureNavigation },
                onToggle = { viewModel, checked -> viewModel.setFolderBackGestureNavigation(checked) }
            ),
            SettingSpec(
                id = "behavior_tap_bg_closes",
                itemKey = "item_behavior_tap_bg_closes",
                titleRes = R.string.setcat_tap_bg_closes_title,
                subtitleRes = R.string.setcat_tap_bg_closes_subtitle,
                category = SettingsCategory.BEHAVIOR,
                subscreenRoute = Screen.SettingsCategory.createRoute("behavior"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("tap", "background", "close player", "gesture", "dismiss"),
                getValue = { it.tapBackgroundClosesPlayer },
                onToggle = { viewModel, checked -> viewModel.setTapBackgroundClosesPlayer(checked) }
            ),
            SettingSpec(
                id = "behavior_mini_swipe_skip",
                itemKey = "item_behavior_mini_swipe_skip",
                titleRes = R.string.setcat_mini_player_swipe_to_skip_title,
                subtitleRes = R.string.setcat_mini_player_swipe_to_skip_subtitle,
                category = SettingsCategory.BEHAVIOR,
                subscreenRoute = Screen.SettingsCategory.createRoute("behavior"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf(
                    "mini player", "miniplayer", "swipe", "skip", "next song", "previous song",
                    "swipe down", "dismiss", "gesture"
                ),
                getValue = { it.miniPlayerSwipeToSkip },
                onToggle = { viewModel, checked -> viewModel.setMiniPlayerSwipeToSkip(checked) }
            ),
            SettingSpec(
                id = "behavior_previous_button",
                itemKey = "item_behavior_previous_button",
                titleRes = R.string.setcat_previous_button_title,
                subtitleRes = R.string.setcat_previous_button_description,
                category = SettingsCategory.BEHAVIOR,
                subscreenRoute = Screen.SettingsCategory.createRoute("behavior"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "previous", "previous song", "previous track", "rewind", "back", "skip back",
                    "restart", "replay", "button"
                )
            ),
            SettingSpec(
                id = "behavior_autoplay_skip",
                itemKey = "item_behavior_autoplay_skip",
                titleRes = R.string.setcat_autoplay_on_skip_title,
                subtitleRes = R.string.setcat_autoplay_on_skip_subtitle,
                category = SettingsCategory.BEHAVIOR,
                subscreenRoute = Screen.SettingsCategory.createRoute("behavior"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf(
                    "autoplay", "auto play", "skip", "next song", "previous song", "paused", "resume"
                ),
                getValue = { it.autoplayOnSkip },
                onToggle = { viewModel, checked -> viewModel.setAutoplayOnSkip(checked) }
            ),
            SettingSpec(
                id = "behavior_swipe_to_queue",
                itemKey = "item_behavior_swipe_to_queue",
                titleRes = R.string.setcat_swipe_to_queue_title,
                subtitleRes = R.string.setcat_swipe_to_queue_description,
                category = SettingsCategory.BEHAVIOR,
                subscreenRoute = Screen.SettingsCategory.createRoute("behavior"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "swipe", "gesture", "queue", "add to queue", "play next", "song list", "playlist"
                )
            ),
            SettingSpec(
                id = "behavior_haptics",
                itemKey = "item_behavior_haptics",
                titleRes = R.string.setcat_haptic_feedback_title,
                subtitleRes = R.string.setcat_haptic_feedback_subtitle,
                category = SettingsCategory.BEHAVIOR,
                subscreenRoute = Screen.SettingsCategory.createRoute("behavior"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("vibration", "haptic", "feedback", "buzz"),
                getValue = { it.hapticsEnabled },
                onToggle = { viewModel, checked -> viewModel.setHapticsEnabled(checked) }
            ),

            SettingSpec(
                id = "backup_export",
                itemKey = "item_backup_export",
                titleRes = R.string.setcat_export_backup_title,
                category = SettingsCategory.DATA_STORAGE,
                subscreenRoute = Screen.SettingsCategory.createRoute("data_storage"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("backup", "export", "save", "pxpl", "starbk", "transfer")
            ),
            SettingSpec(
                id = "backup_auto_interval",
                itemKey = "item_backup_auto_interval",
                titleRes = R.string.auto_backup_title,
                subtitleRes = R.string.auto_backup_hint,
                category = SettingsCategory.DATA_STORAGE,
                subscreenRoute = Screen.SettingsCategory.createRoute("data_storage"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("backup", "automatic", "auto", "schedule", "interval")
            ),
            SettingSpec(
                id = "backup_auto_notifications",
                itemKey = "item_backup_auto_notifications",
                titleRes = R.string.auto_backup_notifications_title,
                subtitleRes = R.string.auto_backup_notifications_subtitle,
                category = SettingsCategory.NOTIFICATIONS,
                subscreenRoute = Screen.SettingsCategory.createRoute("notifications"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("backup", "automatic", "auto", "notification", "notify")
            ),
            SettingSpec(
                id = "data_storage_location",
                itemKey = "item_data_storage_root",
                titleRes = R.string.data_storage_location_title,
                category = SettingsCategory.DATA_STORAGE,
                subscreenRoute = Screen.SettingsCategory.createRoute("data_storage"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("storage", "data", "folder", "location", "backup", "downloads")
            ),
            SettingSpec(
                id = "dictionaries",
                itemKey = "item_dictionaries",
                titleRes = R.string.dictionaries_title,
                subtitleRes = R.string.dictionaries_subtitle,
                category = SettingsCategory.DATA_STORAGE,
                subscreenRoute = Screen.Dictionaries.route,
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("dictionary", "dictionaries", "romanization", "japanese", "kuromoji", "download")
            ),
            SettingSpec(
                id = "backup_import",
                itemKey = "item_backup_import",
                titleRes = R.string.setcat_import_backup_title,
                subtitleRes = R.string.setcat_import_backup_subtitle,
                category = SettingsCategory.DATA_STORAGE,
                subscreenRoute = Screen.SettingsCategory.createRoute("data_storage"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("restore", "import", "backup", "recover")
            ),

            // --- DEVELOPER CATEGORY ---
            SettingSpec(
                id = "developer_experimental",
                itemKey = "item_developer_experimental",
                titleRes = R.string.setcat_experimental_title,
                subtitleRes = R.string.setcat_experimental_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.Experimental.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("experimental", "labs", "tweaks", "beta")
            ),
            SettingSpec(
                id = "developer_stats_regen",
                itemKey = "item_developer_stats_regen",
                titleRes = R.string.setcat_force_stats_title,
                subtitleRes = R.string.setcat_force_stats_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.SettingsCategory.createRoute("developer"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("statistics", "stats", "recalculate", "listening")
            ),
            SettingSpec(
                id = "developer_palette_regen",
                itemKey = "item_developer_palette_regen",
                titleRes = R.string.setcat_force_palette_title,
                subtitleRes = R.string.setcat_force_palette_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.SettingsCategory.createRoute("developer"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("palette", "regenerate", "colors", "album art")
            ),
            SettingSpec(
                id = "developer_test_setup",
                itemKey = "item_developer_test_setup",
                titleRes = R.string.setcat_test_setup_title,
                subtitleRes = R.string.setcat_test_setup_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.SettingsCategory.createRoute("developer"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("onboarding", "setup", "first run", "welcome")
            ),
            SettingSpec(
                id = "developer_test_crash",
                itemKey = "item_developer_test_crash",
                titleRes = R.string.setcat_trigger_crash_title,
                subtitleRes = R.string.setcat_trigger_crash_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.SettingsCategory.createRoute("developer"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("crash", "test", "diagnostics", "debug")
            ),
            SettingSpec(
                id = "developer_share_crash_logs",
                itemKey = "item_developer_share_crash_logs",
                titleRes = R.string.setcat_share_crash_logs_title,
                subtitleRes = R.string.setcat_share_crash_logs_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.SettingsCategory.createRoute("developer"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("crash", "log", "logs", "share", "bug report")
            ),
            SettingSpec(
                id = "developer_clear_listening_history",
                itemKey = "item_developer_clear_listening_history",
                titleRes = R.string.setcat_clear_listening_history_title,
                subtitleRes = R.string.setcat_clear_listening_history_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.SettingsCategory.createRoute("developer"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("listening", "history", "clear", "reset", "plays")
            ),
            SettingSpec(
                id = "developer_clear_search_history",
                itemKey = "item_developer_clear_search_history",
                titleRes = R.string.setcat_clear_search_history_title,
                subtitleRes = R.string.setcat_clear_search_history_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.SettingsCategory.createRoute("developer"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("search", "history", "clear", "reset", "recent")
            ),

            // --- EQUALIZER & DEVICE ---
            SettingSpec(
                id = "equalizer_main",
                itemKey = "item_equalizer_main",
                titleRes = R.string.backup_section_equalizer_label,
                subtitleRes = R.string.settings_category_equalizer_subtitle,
                category = SettingsCategory.EQUALIZER,
                subscreenRoute = Screen.Equalizer.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("equalizer", "eq", "bass", "treble", "bands", "frequencies")
            ),
            SettingSpec(
                id = "advanced_audio_parametric_eq",
                itemKey = "item_advanced_audio_parametric_eq",
                titleRes = R.string.parametric_eq_title,
                subtitleRes = R.string.parametric_eq_subtitle,
                category = SettingsCategory.EQUALIZER,
                subscreenRoute = Screen.AdvancedAudio.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("parametric", "peq", "filters", "advanced audio", "preamp")
            ),
            SettingSpec(
                id = "advanced_audio_headphone_correction",
                itemKey = "item_advanced_audio_headphone_correction",
                titleRes = R.string.headphone_correction_title,
                subtitleRes = R.string.headphone_correction_subtitle,
                category = SettingsCategory.EQUALIZER,
                subscreenRoute = Screen.AdvancedAudio.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("headphone correction", "autoeq", "headphones", "oratory1990", "advanced audio")
            ),
            SettingSpec(
                id = "advanced_audio_crossfeed",
                itemKey = "item_advanced_audio_crossfeed",
                titleRes = R.string.crossfeed_title,
                subtitleRes = R.string.crossfeed_subtitle,
                category = SettingsCategory.EQUALIZER,
                subscreenRoute = Screen.AdvancedAudio.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("crossfeed", "bs2b", "headphones", "stereo", "advanced audio")
            ),
            SettingSpec(
                id = "device_capabilities",
                itemKey = "item_device_capabilities",
                titleRes = R.string.settings_category_device_capabilities_title,
                subtitleRes = R.string.settings_category_device_capabilities_subtitle,
                category = SettingsCategory.ABOUT,
                subscreenRoute = Screen.DeviceCapabilities.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("device", "audio output", "capabilities", "formats", "hardware")
            ),

            // --- ABOUT ---
            SettingSpec(
                id = "about_app",
                itemKey = "item_about_app",
                titleRes = R.string.setcat_about_startune_title,
                subtitleRes = R.string.setcat_about_startune_subtitle,
                category = SettingsCategory.ABOUT,
                subscreenRoute = Screen.SettingsCategory.createRoute("about"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("version", "credits", "about", "info", "app")
            ),
            SettingSpec(
                id = "updates",
                itemKey = "item_updates",
                titleRes = R.string.updates_title,
                subtitleRes = R.string.updates_settings_subtitle,
                category = SettingsCategory.ABOUT,
                subscreenRoute = Screen.Updates.route,
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("update", "upgrade", "version", "download", "install", "release")
            )
        )
    }
}
