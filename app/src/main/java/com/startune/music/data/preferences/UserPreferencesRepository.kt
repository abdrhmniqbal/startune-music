package com.startune.music.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.media3.common.Player
import com.startune.music.data.media.StreamPlaybackCache
import com.startune.music.data.model.PlaybackQueueSnapshot
import com.startune.music.data.model.Playlist
import com.startune.music.data.model.SortOption
import com.startune.music.data.model.FolderSource
import com.startune.music.data.model.LyricsSourcePreference
import com.startune.music.data.model.AudioOutputMode
import com.startune.music.data.model.TransitionSettings
import com.startune.music.data.equalizer.EqualizerPreset
import com.startune.music.utils.PlaybackPitchUtils
import com.startune.music.utils.PlaybackSpeedUtils
import com.startune.music.data.model.StorageFilter
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.text.get
import kotlin.text.set
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

object ThemePreference {
    const val DEFAULT = "default"
    const val DYNAMIC = "dynamic"
    const val ALBUM_ART = "album_art"
    const val GLOBAL = "global"
}

object AppThemeMode {
    const val FOLLOW_SYSTEM = "follow_system"
    const val LIGHT = "light"
    const val DARK = "dark"
}

const val MIN_NAV_BAR_CORNER_RADIUS = 0
const val MAX_NAV_BAR_CORNER_RADIUS = 60

internal fun sanitizeNavBarCornerRadius(radius: Int): Int =
        radius.coerceIn(MIN_NAV_BAR_CORNER_RADIUS, MAX_NAV_BAR_CORNER_RADIUS)

const val MIN_PLAYED_THRESHOLD_PERCENT = 5
const val MAX_PLAYED_THRESHOLD_PERCENT = 100
const val DEFAULT_PLAYED_THRESHOLD_PERCENT = 50

internal fun sanitizePlayedThresholdPercent(percent: Int): Int =
        percent.coerceIn(MIN_PLAYED_THRESHOLD_PERCENT, MAX_PLAYED_THRESHOLD_PERCENT)

/**
 * Album art quality settings for developer options.
 * Controls maximum resolution for album artwork in player view.
 * Thumbnails in lists always use low resolution for performance.
 *
 * @property maxSize Maximum size in pixels (0 = original size)
 * @property label Human-readable label for UI
 */
enum class AlbumArtQuality(val maxSize: Int, val label: String) {
    LOW(256, "Low (256px) - Better performance"),
    MEDIUM(512, "Medium (512px) - Balanced"),
    HIGH(800, "High (800px) - Best quality"),
    ORIGINAL(0, "Original - Maximum quality")
}

data class AdvancedPerformanceDiagnosticsSettings(
    val enabled: Boolean,
    val sessionStartedEpochMs: Long?,
    val expiresAtEpochMs: Long?
) {
    fun isActive(nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        enabled && expiresAtEpochMs?.let { nowEpochMs < it } == true
}

internal data class LocalAlbumGroupingSettings(
    val byTitle: Boolean = false,
    val indexVersion: String = "false:0",
    val requiresReindex: Boolean = false
)

@Singleton
class UserPreferencesRepository
@Inject
constructor(
        private val dataStore: DataStore<Preferences>,
        private val json: Json
) {

    private val backupExcludedKeyNames = setOf(
        // Describes which text repair this install's library database went through, not a user
        // choice — restoring another device's value could skip or repeat the repair here.
        PreferencesKeys.METADATA_CHARSET_REPAIR_VERSION.name,
        PreferencesKeys.EMBEDDED_TAG_SCAN_VERSION.name,
        PreferencesKeys.LOCAL_ALBUM_GROUPING_REVISION.name,
        PreferencesKeys.APPLIED_LOCAL_ALBUM_GROUPING_VERSION.name,
        "cloud_download_export_tree_uri",
        "cloud_download_export_tree_name",
        PreferencesKeys.DATA_STORAGE_TREE_URI.name,
        PreferencesKeys.INITIAL_SETUP_DONE.name,
        "listenbrainz_token",
        "lastfm_session_key"
    )

    private object PreferencesKeys {
        val ALLOWED_DIRECTORIES = stringSetPreferencesKey("allowed_directories")
        val BLOCKED_DIRECTORIES = stringSetPreferencesKey("blocked_directories")
        val INITIAL_SETUP_DONE = booleanPreferencesKey("initial_setup_done")
        val PLAYER_THEME_PREFERENCE = stringPreferencesKey("player_theme_preference_v2")
        val ALBUM_ART_PALETTE_STYLE = stringPreferencesKey("album_art_palette_style_v1")
        val APP_THEME_MODE = stringPreferencesKey("app_theme_mode")
        val FAVORITE_SONG_IDS = stringSetPreferencesKey("favorite_song_ids")
        val USER_PLAYLISTS = stringPreferencesKey("user_playlists_json_v1")
        val PLAYLIST_SONG_ORDER_MODES = stringPreferencesKey("playlist_song_order_modes")
        val MIX_REMOVED_SONG_IDS = stringPreferencesKey("mix_removed_song_ids")

        val SONGS_SORT_OPTION = stringPreferencesKey("songs_sort_option")
        val SONGS_SECONDARY_SORT_OPTION = stringPreferencesKey("songs_secondary_sort_option")
        val SONGS_SORT_OPTION_MIGRATED = booleanPreferencesKey("songs_sort_option_migrated_v2")
        val ALBUMS_SORT_OPTION = stringPreferencesKey("albums_sort_option")
        val ARTISTS_SORT_OPTION = stringPreferencesKey("artists_sort_option")
        val PLAYLISTS_SORT_OPTION = stringPreferencesKey("playlists_sort_option")
        val FOLDERS_SORT_OPTION = stringPreferencesKey("folders_sort_option")
        val FOLDER_SONGS_SORT_OPTION = stringPreferencesKey("folder_songs_sort_option")
        val LIKED_SONGS_SORT_OPTION = stringPreferencesKey("liked_songs_sort_option")

        val LAST_LIBRARY_TAB_INDEX =
                intPreferencesKey("last_library_tab_index")
        val LAST_STORAGE_FILTER = stringPreferencesKey("last_storage_filter")
        val MOCK_GENRES_ENABLED = booleanPreferencesKey("mock_genres_enabled")
        val LAST_DAILY_MIX_UPDATE = longPreferencesKey("last_daily_mix_update")
        val DAILY_MIX_REPLACED_AT = longPreferencesKey("daily_mix_replaced_at")
        val DAILY_MIX_SONG_IDS = stringPreferencesKey("daily_mix_song_ids")
        val YOUR_MIX_SONG_IDS = stringPreferencesKey("your_mix_song_ids")
        val FOR_YOU_MIX_SONG_COUNT = intPreferencesKey("for_you_mix_song_count")
        val NAV_BAR_CORNER_RADIUS = intPreferencesKey("nav_bar_corner_radius")
        val STREAM_CACHE_LIMIT_MB = intPreferencesKey("stream_cache_limit_mb")
        val NAV_BAR_STYLE = stringPreferencesKey("nav_bar_style")
        val NAV_BAR_COMPACT_MODE = booleanPreferencesKey("nav_bar_compact_mode")
        val CAROUSEL_STYLE = stringPreferencesKey("carousel_style")
        val LIBRARY_NAVIGATION_MODE = stringPreferencesKey("library_navigation_mode")
        val LAUNCH_TAB = stringPreferencesKey("launch_tab")
        val LAST_OPENED_TAB = stringPreferencesKey("last_opened_tab")

        val GLOBAL_TRANSITION_SETTINGS = stringPreferencesKey("global_transition_settings_json")
        val LIBRARY_TABS_ORDER = stringPreferencesKey("library_tabs_order")
        val LIBRARY_TABS_FOLDERS_MIGRATED = booleanPreferencesKey("library_tabs_folders_migrated")
        val LIBRARY_TABS_HIDDEN = stringPreferencesKey("library_tabs_hidden")
        val FOLDER_FILTER_MODE = stringPreferencesKey("folder_filter_mode")
        val IS_FOLDER_FILTER_ACTIVE = booleanPreferencesKey("is_folder_filter_active")
        val IS_FOLDERS_PLAYLIST_VIEW = booleanPreferencesKey("is_folders_playlist_view")
        val HIDE_LOCAL_MEDIA = booleanPreferencesKey("hide_local_media")
        val FOLDERS_SOURCE = stringPreferencesKey("folders_source")
        val NAVIDROME_SELECTED_MUSIC_FOLDER_IDS =
                stringSetPreferencesKey("navidrome_selected_music_folder_ids")
        val JELLYFIN_SELECTED_LIBRARY_IDS =
                stringSetPreferencesKey("jellyfin_selected_library_ids")
        val JELLYFIN_SYNC_FAVORITES = booleanPreferencesKey("jellyfin_sync_favorites")
        val NAVIDROME_SYNC_PLAY_QUEUE = booleanPreferencesKey("navidrome_sync_play_queue")
        val FOLDER_BACK_GESTURE_NAVIGATION = booleanPreferencesKey("folder_back_gesture_navigation")
        val USE_SMOOTH_CORNERS = booleanPreferencesKey("use_smooth_corners")
        val KEEP_PLAYING_IN_BACKGROUND = booleanPreferencesKey("keep_playing_in_background")
        val RESTORE_LAST_POSITION = booleanPreferencesKey("restore_last_position")
        val APP_UPDATE_NOTIFICATIONS_ENABLED = booleanPreferencesKey("app_update_notifications_enabled")
        val CHECK_UPDATES_ON_STARTUP = booleanPreferencesKey("check_updates_on_startup")
        val LAST_SEEN_APP_VERSION = stringPreferencesKey("last_seen_app_version")
        val INCLUDE_PRERELEASES = booleanPreferencesKey("include_prereleases")
        val ALLOW_INSECURE_CONNECTIONS = booleanPreferencesKey("allow_insecure_connections")
        val ALLOW_AUTOMATION_APPS = booleanPreferencesKey("allow_automation_apps")
        val INDEXER_NOTIFICATIONS_ENABLED = booleanPreferencesKey("indexer_notifications_enabled")
        val LAST_NOTIFIED_UPDATE_VERSION = stringPreferencesKey("last_notified_update_version")
        val DISMISSED_UPDATE_VERSION = stringPreferencesKey("dismissed_update_version")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val AUTO_BACKUP_INTERVAL_HOURS = intPreferencesKey("auto_backup_interval_hours")
        val AUTO_BACKUP_LAST_RUN_MS = longPreferencesKey("auto_backup_last_run_ms")
        val AUTO_BACKUP_NOTIFICATIONS_ENABLED = booleanPreferencesKey("auto_backup_notifications_enabled")
        val DATA_STORAGE_ROOT = stringPreferencesKey("data_storage_root")
        val DATA_STORAGE_TREE_URI = stringPreferencesKey("data_storage_tree_uri")
        val INSTALLED_DICTIONARIES_JSON = stringPreferencesKey("installed_dictionaries_json")
        val RESUME_AFTER_CALL = booleanPreferencesKey("resume_after_call")
        val RESUME_ON_START = booleanPreferencesKey("resume_on_start")
        val RESUME_ON_REOPEN = booleanPreferencesKey("resume_on_reopen")
        val IGNORE_SHORT_FOCUS_LOSS = booleanPreferencesKey("ignore_short_focus_loss")
        val PAUSE_IN_CALL = booleanPreferencesKey("pause_in_call")
        val RESUME_ON_FOCUS_GAIN = booleanPreferencesKey("resume_on_focus_gain")
        val DUCK_VOLUME = booleanPreferencesKey("duck_volume")
        val RESPECT_PERMANENT_FOCUS_LOSS = booleanPreferencesKey("respect_permanent_focus_loss")
        val QUEUE_AWARE_NEXT = booleanPreferencesKey("queue_aware_next")
        val KEEP_SCREEN_AWAKE_WHILE_PLAYING =
                booleanPreferencesKey("keep_screen_awake_while_playing")
        val IS_CROSSFADE_ENABLED = booleanPreferencesKey("is_crossfade_enabled")
        val AUDIO_VISUALIZER_ENABLED = booleanPreferencesKey("audio_visualizer_enabled")
        val SEEKBAR_STYLE = stringPreferencesKey("seekbar_style")
        val AUDIO_OUTPUT_MODE = stringPreferencesKey("audio_output_mode_v1")
        val DISABLE_EFFECTS_ON_DAC = booleanPreferencesKey("disable_effects_on_dac")
        val SMART_CROSSFADE_ENABLED = booleanPreferencesKey("smart_crossfade_enabled")
        val HI_FI_MODE_ENABLED = booleanPreferencesKey("hi_fi_mode_enabled")
        val CROSSFADE_DURATION = intPreferencesKey("crossfade_duration")
        val RECAP_HOME_CARD_DISMISSED_YEAR = intPreferencesKey("recap_home_card_dismissed_year")
        val RECAP_PALETTE_ROTATION = intPreferencesKey("recap_palette_rotation")
        val PLAYED_THRESHOLD_PERCENT = intPreferencesKey("played_threshold_percent")
        val PLAYBACK_SPEED = androidx.datastore.preferences.core.floatPreferencesKey("playback_speed")
        val PLAYBACK_PITCH = androidx.datastore.preferences.core.floatPreferencesKey("playback_pitch")
        val SHOW_SCROLLBAR = booleanPreferencesKey("show_scrollbar")
        val USE_ARTWORK_COLOR_FOR_DETAILS =
                booleanPreferencesKey("use_artwork_color_for_details")
        /** Comma-separated [PlayerToolbarButton.storageKey]s in display order. */
        val PLAYER_TOOLBAR_BUTTONS = stringPreferencesKey("player_toolbar_buttons")
        val AUTOPLAY_ON_SKIP = booleanPreferencesKey("autoplay_on_skip")
        val CUSTOM_GENRES = androidx.datastore.preferences.core.stringSetPreferencesKey("custom_genres")
        val CUSTOM_GENRE_ICONS = stringPreferencesKey("custom_genre_icons")
        val REPEAT_MODE = intPreferencesKey("repeat_mode")
        val IS_SHUFFLE_ON = booleanPreferencesKey("is_shuffle_on")
        val PERSISTENT_SHUFFLE_ENABLED = booleanPreferencesKey("persistent_shuffle_enabled")
        val RESUME_ON_HEADSET_RECONNECT = booleanPreferencesKey("resume_on_headset_reconnect")
        val SHOW_QUEUE_HISTORY = booleanPreferencesKey("show_queue_history")
        val PLAYBACK_QUEUE_SNAPSHOT = stringPreferencesKey("playback_queue_snapshot_v1")
        val FULL_PLAYER_SHOW_FILE_INFO = booleanPreferencesKey("full_player_show_file_info")
        val FULL_PLAYER_DELAY_ALL = booleanPreferencesKey("full_player_delay_all")
        val FULL_PLAYER_DELAY_ALBUM = booleanPreferencesKey("full_player_delay_album")
        val FULL_PLAYER_DELAY_METADATA = booleanPreferencesKey("full_player_delay_metadata")
        val FULL_PLAYER_DELAY_PROGRESS = booleanPreferencesKey("full_player_delay_progress")
        val FULL_PLAYER_DELAY_CONTROLS = booleanPreferencesKey("full_player_delay_controls")
        val FULL_PLAYER_PLACEHOLDERS = booleanPreferencesKey("full_player_placeholders")
        val FULL_PLAYER_PLACEHOLDER_TRANSPARENT = booleanPreferencesKey("full_player_placeholder_transparent")
        val FULL_PLAYER_PLACEHOLDERS_ON_CLOSE = booleanPreferencesKey("full_player_placeholders_on_close")
        val FULL_PLAYER_SWITCH_ON_DRAG_RELEASE = booleanPreferencesKey("full_player_switch_on_drag_release")
        val FULL_PLAYER_DELAY_THRESHOLD = intPreferencesKey("full_player_delay_threshold_percent")
        val FULL_PLAYER_CLOSE_THRESHOLD = intPreferencesKey("full_player_close_threshold_percent")
        val USE_PLAYER_SHEET_V2 = booleanPreferencesKey("use_player_sheet_v2")

        val ARTIST_DELIMITERS = stringPreferencesKey("artist_delimiters")
        val ARTIST_WORD_DELIMITERS = stringPreferencesKey("artist_word_delimiters")
        val GENRE_DELIMITERS = stringPreferencesKey("genre_delimiters")
        val UNSPLIT_ARTISTS = stringPreferencesKey("unsplit_artists")
        val UNSPLIT_GENRES = stringPreferencesKey("unsplit_genres")
        val EXTRACT_ARTISTS_FROM_TITLE = booleanPreferencesKey("extract_artists_from_title")
        val CASE_SENSITIVE_ARTISTS = booleanPreferencesKey("case_sensitive_artists")
        val GROUP_LOCAL_ALBUMS_BY_TITLE = booleanPreferencesKey("group_local_albums_by_title")
        val LOCAL_ALBUM_GROUPING_REVISION = longPreferencesKey("local_album_grouping_revision")
        val APPLIED_LOCAL_ALBUM_GROUPING_VERSION =
            stringPreferencesKey("applied_local_album_grouping_version")
        val ARTIST_ALBUMS_COLLAPSED_BY_DEFAULT =
            booleanPreferencesKey("artist_albums_collapsed_by_default")
        val ARTIST_SETTINGS_RESCAN_REQUIRED =
                booleanPreferencesKey("artist_settings_rescan_required")
        val FOLDER_FILTER_RESCAN_REQUIRED =
                booleanPreferencesKey("folder_filter_rescan_required")
        val ALBUM_ARTIST_SPLIT_FIX_APPLIED =
                booleanPreferencesKey("album_artist_split_fix_applied")
        val PLAY_COUNT_BACKFILL_APPLIED =
                booleanPreferencesKey("play_count_backfill_applied")

        val EQUALIZER_ENABLED = booleanPreferencesKey("equalizer_enabled")
        val EQUALIZER_PRESET = stringPreferencesKey("equalizer_preset")
        val EQUALIZER_CUSTOM_BANDS = stringPreferencesKey("equalizer_custom_bands")
        val BASS_BOOST_STRENGTH = intPreferencesKey("bass_boost_strength")
        val VIRTUALIZER_STRENGTH = intPreferencesKey("virtualizer_strength")
        val BASS_BOOST_ENABLED = booleanPreferencesKey("bass_boost_enabled")
        val VIRTUALIZER_ENABLED = booleanPreferencesKey("virtualizer_enabled")
        val LOUDNESS_ENHANCER_ENABLED = booleanPreferencesKey("loudness_enhancer_enabled")
        val LOUDNESS_ENHANCER_STRENGTH = intPreferencesKey("loudness_enhancer_strength")

        val BASS_BOOST_DISMISSED = booleanPreferencesKey("bass_boost_dismissed")
        val VIRTUALIZER_DISMISSED = booleanPreferencesKey("virtualizer_dismissed")
        val LOUDNESS_DISMISSED = booleanPreferencesKey("loudness_dismissed")

        val VIEW_MODE = stringPreferencesKey("equalizer_view_mode")

        val CUSTOM_PRESETS = stringPreferencesKey("custom_presets_json")
        val PINNED_PRESETS = stringPreferencesKey("pinned_presets_json")

        val LAST_SYNC_TIMESTAMP = longPreferencesKey("last_sync_timestamp")
        val DIRECTORY_RULES_VERSION = intPreferencesKey("directory_rules_version")
        val LAST_APPLIED_DIRECTORY_RULES_VERSION =
            intPreferencesKey("last_applied_directory_rules_version")
        val METADATA_CHARSET_REPAIR_VERSION = intPreferencesKey("metadata_charset_repair_version")
        val EMBEDDED_TAG_SCAN_VERSION = intPreferencesKey("embedded_tag_scan_version")

        val LYRICS_SYNC_OFFSETS = stringPreferencesKey("lyrics_sync_offsets_json")

        val LYRICS_SOURCE_PREFERENCE = stringPreferencesKey("lyrics_source_preference")
        val AUTO_SCAN_LRC_FILES = booleanPreferencesKey("auto_scan_lrc_files")
        val AUTO_SCAN_ON_LAUNCH = booleanPreferencesKey("auto_scan_on_launch")
        val EXTERNAL_LYRICS_ENABLED = booleanPreferencesKey("external_lyrics_enabled")
        val EXTERNAL_ARTIST_IMAGES_ENABLED = booleanPreferencesKey("external_artist_images_enabled")
        val EXTERNAL_ARTIST_BIOS_ENABLED = booleanPreferencesKey("external_artist_bios_enabled")
        val USE_FOLDER_ALBUM_ART = booleanPreferencesKey("use_folder_album_art")
        val FOLDER_ALBUM_ART_CACHE_STATE = booleanPreferencesKey("folder_album_art_cache_state")

        val ALBUM_ART_QUALITY = stringPreferencesKey("album_art_quality")
        val ALBUM_ART_CACHE_LIMIT_MB = intPreferencesKey("album_art_cache_limit_mb")
        val TAP_BACKGROUND_CLOSES_PLAYER = booleanPreferencesKey("tap_background_closes_player")
        val MINI_PLAYER_SWIPE_TO_SKIP = booleanPreferencesKey("mini_player_swipe_to_skip")
        val PREVIOUS_BUTTON_BEHAVIOR = stringPreferencesKey("previous_button_behavior")
        val SWIPE_TO_QUEUE_ACTION = stringPreferencesKey("swipe_to_queue_action")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val IMMERSIVE_LYRICS_ENABLED = booleanPreferencesKey("immersive_lyrics_enabled")
        val IMMERSIVE_LYRICS_TIMEOUT = longPreferencesKey("immersive_lyrics_timeout")
        val USE_ANIMATED_LYRICS = booleanPreferencesKey("use_animated_lyrics")
        val ANIMATED_LYRICS_BLUR_ENABLED = booleanPreferencesKey("animated_lyrics_blur_enabled")
        val ANIMATED_LYRICS_BLUR_STRENGTH = androidx.datastore.preferences.core.floatPreferencesKey("animated_lyrics_blur_strength")

        val IS_GENRE_GRID_VIEW = booleanPreferencesKey("is_genre_grid_view")

        val IS_ALBUMS_LIST_VIEW = booleanPreferencesKey("is_albums_list_view")
        val IS_ARTISTS_LIST_VIEW = booleanPreferencesKey("is_artists_list_view")
        val IS_PLAYLISTS_LIST_VIEW = booleanPreferencesKey("is_playlists_list_view")

        val COLLAGE_PATTERN = stringPreferencesKey("collage_pattern")
        val COLLAGE_AUTO_ROTATE = booleanPreferencesKey("collage_auto_rotate")

        val LAST_PLAYLIST_ID = stringPreferencesKey("last_playlist_id")
        val LAST_PLAYLIST_NAME = stringPreferencesKey("last_playlist_name")

        val MIN_SONG_DURATION = intPreferencesKey("min_song_duration_ms")

        val MIN_TRACKS_PER_ALBUM = intPreferencesKey("min_tracks_per_album")
        val MIN_TRACKS_PER_ARTIST = intPreferencesKey("min_tracks_per_artist")

        val REPLAYGAIN_ENABLED = booleanPreferencesKey("replaygain_enabled")
        val REPLAYGAIN_USE_ALBUM_GAIN = booleanPreferencesKey("replaygain_use_album_gain")
        val LOUDNESS_ANALYSIS_ENABLED = booleanPreferencesKey("loudness_analysis_enabled")
    }

    /** The year whose seasonal Home recap card the user dismissed, or 0 when none was. */
    val recapHomeCardDismissedYearFlow: Flow<Int> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.RECAP_HOME_CARD_DISMISSED_YEAR] ?: 0
            }.distinctUntilChanged()

    suspend fun setRecapHomeCardDismissedYear(year: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.RECAP_HOME_CARD_DISMISSED_YEAR] = year
        }
    }

    /**
     * The palette rotation for the next recap build, then advances it by one, so each recap
     * starts on a different colour of the theme. Returns the rotation to use for this build.
     */
    suspend fun nextRecapPaletteRotation(): Int {
        var rotation = 0
        dataStore.edit { preferences ->
            rotation = preferences[PreferencesKeys.RECAP_PALETTE_ROTATION] ?: 0
            preferences[PreferencesKeys.RECAP_PALETTE_ROTATION] = rotation + 1
        }
        return rotation
    }

    val isCrossfadeEnabledFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.IS_CROSSFADE_ENABLED] ?: false
            }

    suspend fun setCrossfadeEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_CROSSFADE_ENABLED] = enabled
        }
    }

    val smartCrossfadeEnabledFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.SMART_CROSSFADE_ENABLED] ?: false
            }

    suspend fun setSmartCrossfadeEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SMART_CROSSFADE_ENABLED] = enabled
        }
    }

    val audioOutputModeFlow: Flow<AudioOutputMode> =
        dataStore.data.map { preferences ->
            AudioOutputMode.fromStorageKey(
                value = preferences[PreferencesKeys.AUDIO_OUTPUT_MODE],
                legacyHiFiEnabled = preferences[PreferencesKeys.HI_FI_MODE_ENABLED] ?: false
            )
        }.distinctUntilChanged()

    suspend fun setAudioOutputMode(mode: AudioOutputMode) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUDIO_OUTPUT_MODE] = mode.storageKey
            preferences.remove(PreferencesKeys.HI_FI_MODE_ENABLED)
        }
    }

    val disableEffectsOnDacFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.DISABLE_EFFECTS_ON_DAC] ?: false
        }.distinctUntilChanged()

    suspend fun setDisableEffectsOnDac(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DISABLE_EFFECTS_ON_DAC] = enabled
        }
    }

    enum class EqualizerViewMode {
        SLIDERS, GRAPH, HYBRID
    }

    val crossfadeDurationFlow: Flow<Int> =
            dataStore.data.map { preferences ->
                (preferences[PreferencesKeys.CROSSFADE_DURATION] ?: 2000).coerceIn(1000, 12000)
            }

    suspend fun setCrossfadeDuration(duration: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.CROSSFADE_DURATION] = duration.coerceIn(1000, 12000)
        }
    }

    val playedThresholdPercentFlow: Flow<Int> =
            dataStore.data.map { preferences ->
                sanitizePlayedThresholdPercent(
                    preferences[PreferencesKeys.PLAYED_THRESHOLD_PERCENT]
                        ?: DEFAULT_PLAYED_THRESHOLD_PERCENT
                )
            }

    suspend fun setPlayedThresholdPercent(percent: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PLAYED_THRESHOLD_PERCENT] =
                sanitizePlayedThresholdPercent(percent)
        }
    }

    /**
     * Normalized to hundredths on read and write, so legacy noisy values such as 0.74999994f,
     * NaN or backup imports outside the range come back as a clean, supported speed.
     */
    val playbackSpeedFlow: Flow<Float> =
            dataStore.data.map { preferences ->
                PlaybackSpeedUtils.normalize(
                    preferences[PreferencesKeys.PLAYBACK_SPEED] ?: PlaybackSpeedUtils.DEFAULT_SPEED
                )
            }.distinctUntilChanged()

    suspend fun setPlaybackSpeed(speed: Float) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PLAYBACK_SPEED] = PlaybackSpeedUtils.normalize(speed)
        }
    }

    /**
     * Pitch multiplier, independent of [playbackSpeedFlow]: 1 keeps the original key, 2 is an
     * octave up, 0.5 an octave down. Normalized to hundredths on read and write, like speed.
     */
    val playbackPitchFlow: Flow<Float> =
            dataStore.data.map { preferences ->
                PlaybackPitchUtils.normalize(
                    preferences[PreferencesKeys.PLAYBACK_PITCH] ?: PlaybackPitchUtils.DEFAULT_PITCH
                )
            }.distinctUntilChanged()

    suspend fun setPlaybackPitch(pitch: Float) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PLAYBACK_PITCH] = PlaybackPitchUtils.normalize(pitch)
        }
    }

    /**
     * Whether skipping to another song from the app's own controls while paused starts
     * playback. On by default.
     */
    val autoplayOnSkipFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.AUTOPLAY_ON_SKIP] ?: true
        }.distinctUntilChanged()

    suspend fun setAutoplayOnSkip(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTOPLAY_ON_SKIP] = enabled
        }
    }

    val playerToolbarButtonsFlow: Flow<ImmutableList<PlayerToolbarButton>> =
        dataStore.data.map { preferences ->
            PlayerToolbarButton.fromStorageKeys(
                preferences[PreferencesKeys.PLAYER_TOOLBAR_BUTTONS].orEmpty().split(',')
            )
        }.distinctUntilChanged()

    suspend fun setPlayerToolbarButtons(buttons: List<PlayerToolbarButton>) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PLAYER_TOOLBAR_BUTTONS] =
                buttons.joinToString(",") { it.storageKey }
        }
    }

    suspend fun resetPlayerToolbarButtons() {
        dataStore.edit { preferences -> preferences.remove(PreferencesKeys.PLAYER_TOOLBAR_BUTTONS) }
    }

    val showScrollbarFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.SHOW_SCROLLBAR] ?: true
        }.distinctUntilChanged()

    suspend fun setShowScrollbar(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SHOW_SCROLLBAR] = enabled
        }
    }

    val useArtworkColorForDetailsFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.USE_ARTWORK_COLOR_FOR_DETAILS] ?: true
        }.distinctUntilChanged()

    suspend fun setUseArtworkColorForDetails(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.USE_ARTWORK_COLOR_FOR_DETAILS] = enabled
        }
    }


    val customGenresFlow: Flow<Set<String>> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.CUSTOM_GENRES] ?: emptySet()
        }

    val customGenreIconsFlow: Flow<Map<String, Int>> =
        dataStore.data.map { preferences ->
            val jsonString = preferences[PreferencesKeys.CUSTOM_GENRE_ICONS]
            if (jsonString != null) {
                try {
                    json.decodeFromString<Map<String, Int>>(jsonString)
                } catch (e: Exception) {
                    emptyMap()
                }
            } else {
                emptyMap()
            }
        }

    suspend fun addCustomGenre(genre: String, iconResId: Int? = null) {
        dataStore.edit { preferences ->
            val currentGenres = preferences[PreferencesKeys.CUSTOM_GENRES] ?: emptySet()
            preferences[PreferencesKeys.CUSTOM_GENRES] = currentGenres + genre

            if (iconResId != null) {
                val currentIconsJson = preferences[PreferencesKeys.CUSTOM_GENRE_ICONS]
                val currentIcons = if (currentIconsJson != null) {
                    try {
                        json.decodeFromString<Map<String, Int>>(currentIconsJson)
                    } catch (e: Exception) {
                        emptyMap()
                    }
                } else {
                    emptyMap()
                }

                val newIcons = currentIcons.toMutableMap()
                newIcons[genre] = iconResId
                preferences[PreferencesKeys.CUSTOM_GENRE_ICONS] = json.encodeToString(newIcons)
            }
        }
    }
    val repeatModeFlow: Flow<Int> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.REPEAT_MODE] ?: Player.REPEAT_MODE_OFF
            }

    suspend fun setRepeatMode(@Player.RepeatMode mode: Int) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.REPEAT_MODE] = mode }
    }

    val isShuffleOnFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.IS_SHUFFLE_ON] ?: false
            }

    suspend fun setShuffleOn(on: Boolean) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.IS_SHUFFLE_ON] = on }
    }

    val persistentShuffleEnabledFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.PERSISTENT_SHUFFLE_ENABLED] ?: false
            }

    suspend fun setPersistentShuffleEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.PERSISTENT_SHUFFLE_ENABLED] = enabled }
    }

    val playbackQueueSnapshotFlow: Flow<PlaybackQueueSnapshot?> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.PLAYBACK_QUEUE_SNAPSHOT]?.let { raw ->
                    runCatching { json.decodeFromString<PlaybackQueueSnapshot>(raw) }.getOrNull()
                }
            }

    suspend fun getPlaybackQueueSnapshotOnce(): PlaybackQueueSnapshot? {
        return playbackQueueSnapshotFlow.first()
    }

    suspend fun setPlaybackQueueSnapshot(snapshot: PlaybackQueueSnapshot?) {
        dataStore.edit { preferences ->
            if (snapshot == null || snapshot.items.isEmpty()) {
                preferences.remove(PreferencesKeys.PLAYBACK_QUEUE_SNAPSHOT)
            } else {
                preferences[PreferencesKeys.PLAYBACK_QUEUE_SNAPSHOT] = json.encodeToString(snapshot)
            }
        }
    }

    val artistDelimitersFlow: Flow<List<String>> =
            dataStore.data.map { preferences ->
                val stored = preferences[PreferencesKeys.ARTIST_DELIMITERS]
                if (stored != null) {
                    try {
                        json.decodeFromString<List<String>>(stored)
                    } catch (e: Exception) {
                        DEFAULT_ARTIST_DELIMITERS
                    }
                } else {
                    DEFAULT_ARTIST_DELIMITERS
                }
            }

    suspend fun setArtistDelimiters(delimiters: List<String>) {
        if (delimiters.isEmpty()) {
            return
        }

        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ARTIST_DELIMITERS] = json.encodeToString(delimiters)
            preferences[PreferencesKeys.ARTIST_SETTINGS_RESCAN_REQUIRED] = true
        }
    }

    suspend fun resetArtistDelimitersToDefault() {
        setArtistDelimiters(DEFAULT_ARTIST_DELIMITERS)
    }

    val artistWordDelimitersFlow: Flow<List<String>> =
        dataStore.data.map { preferences ->
            val stored = preferences[PreferencesKeys.ARTIST_WORD_DELIMITERS]
            if (stored != null) {
                try {
                    json.decodeFromString<List<String>>(stored)
                } catch (e: Exception) {
                    DEFAULT_ARTIST_WORD_DELIMITERS
                }
            } else {
                DEFAULT_ARTIST_WORD_DELIMITERS
            }
        }

    suspend fun setArtistWordDelimiters(delimiters: List<String>) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ARTIST_WORD_DELIMITERS] = json.encodeToString(delimiters)
            preferences[PreferencesKeys.ARTIST_SETTINGS_RESCAN_REQUIRED] = true
        }
    }

    suspend fun resetArtistWordDelimitersToDefault() {
        setArtistWordDelimiters(DEFAULT_ARTIST_WORD_DELIMITERS)
    }

    val genreDelimitersFlow: Flow<List<String>> =
        dataStore.data.map { preferences ->
            val stored = preferences[PreferencesKeys.GENRE_DELIMITERS]
            if (stored != null) {
                try {
                    json.decodeFromString<List<String>>(stored)
                } catch (e: Exception) {
                    DEFAULT_GENRE_DELIMITERS
                }
            } else {
                DEFAULT_GENRE_DELIMITERS
            }
        }

    suspend fun setGenreDelimiters(delimiters: List<String>) {
        if (delimiters.isEmpty()) {
            return
        }

        dataStore.edit { preferences ->
            preferences[PreferencesKeys.GENRE_DELIMITERS] = json.encodeToString(delimiters)
        }
    }

    suspend fun resetGenreDelimitersToDefault() {
        setGenreDelimiters(DEFAULT_GENRE_DELIMITERS)
    }

    val unsplitArtistsFlow: Flow<List<String>> =
        dataStore.data.map { preferences ->
            val stored = preferences[PreferencesKeys.UNSPLIT_ARTISTS]
            if (stored != null) {
                try {
                    json.decodeFromString<List<String>>(stored)
                } catch (e: Exception) {
                    emptyList()
                }
            } else {
                emptyList()
            }
        }

    suspend fun setUnsplitArtists(names: List<String>) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.UNSPLIT_ARTISTS] = json.encodeToString(names)
            preferences[PreferencesKeys.ARTIST_SETTINGS_RESCAN_REQUIRED] = true
        }
    }

    val unsplitGenresFlow: Flow<List<String>> =
        dataStore.data.map { preferences ->
            val stored = preferences[PreferencesKeys.UNSPLIT_GENRES]
            if (stored != null) {
                try {
                    json.decodeFromString<List<String>>(stored)
                } catch (e: Exception) {
                    emptyList()
                }
            } else {
                emptyList()
            }
        }

    suspend fun setUnsplitGenres(names: List<String>) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.UNSPLIT_GENRES] = json.encodeToString(names)
        }
    }

    val extractArtistsFromTitleFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.EXTRACT_ARTISTS_FROM_TITLE] ?: true
        }

    suspend fun setExtractArtistsFromTitle(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXTRACT_ARTISTS_FROM_TITLE] = enabled
            preferences[PreferencesKeys.ARTIST_SETTINGS_RESCAN_REQUIRED] = true
        }
    }

    val caseSensitiveArtistsFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.CASE_SENSITIVE_ARTISTS] ?: false
        }

    suspend fun setCaseSensitiveArtists(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.CASE_SENSITIVE_ARTISTS] = enabled
            preferences[PreferencesKeys.ARTIST_SETTINGS_RESCAN_REQUIRED] = true
        }
    }

    val artistSettingsRescanRequiredFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.ARTIST_SETTINGS_RESCAN_REQUIRED] ?: false
            }

    suspend fun clearArtistSettingsRescanRequired() {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ARTIST_SETTINGS_RESCAN_REQUIRED] = false
        }
    }

    suspend fun setFolderFilterRescanRequired(required: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FOLDER_FILTER_RESCAN_REQUIRED] = required
        }
    }

    val folderFilterRescanRequiredFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.FOLDER_FILTER_RESCAN_REQUIRED] ?: false
            }

    suspend fun clearFolderFilterRescanRequired() {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FOLDER_FILTER_RESCAN_REQUIRED] = false
        }
    }

    val albumArtistSplitFixAppliedFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.ALBUM_ARTIST_SPLIT_FIX_APPLIED] ?: false
            }

    suspend fun markAlbumArtistSplitFixApplied() {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ALBUM_ARTIST_SPLIT_FIX_APPLIED] = true
        }
    }

    val playCountBackfillAppliedFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.PLAY_COUNT_BACKFILL_APPLIED] ?: false
            }

    suspend fun markPlayCountBackfillApplied() {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PLAY_COUNT_BACKFILL_APPLIED] = true
        }
    }

    val lastSyncTimestampFlow: Flow<Long> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.LAST_SYNC_TIMESTAMP] ?: 0L
            }

    val directoryRulesVersionFlow: Flow<Int> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.DIRECTORY_RULES_VERSION] ?: 0
            }

    val lastAppliedDirectoryRulesVersionFlow: Flow<Int> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.LAST_APPLIED_DIRECTORY_RULES_VERSION] ?: 0
            }

    suspend fun getLastSyncTimestamp(): Long {
        return lastSyncTimestampFlow.first()
    }

    suspend fun getDirectoryRulesVersion(): Int {
        return directoryRulesVersionFlow.first()
    }

    suspend fun getLastAppliedDirectoryRulesVersion(): Int {
        return lastAppliedDirectoryRulesVersionFlow.first()
    }

    /**
     * Version of the metadata text repair the stored library was synced with. Bumping
     * `SyncWorker.CURRENT_METADATA_CHARSET_REPAIR_VERSION` makes the next sync re-check every
     * song once.
     */
    suspend fun getMetadataCharsetRepairVersion(): Int =
        dataStore.data.first()[PreferencesKeys.METADATA_CHARSET_REPAIR_VERSION] ?: 0

    suspend fun setMetadataCharsetRepairVersion(version: Int) {
        dataStore.edit { it[PreferencesKeys.METADATA_CHARSET_REPAIR_VERSION] = version }
    }

    suspend fun getEmbeddedTagScanVersion(): Int =
        dataStore.data.first()[PreferencesKeys.EMBEDDED_TAG_SCAN_VERSION] ?: 0

    suspend fun setEmbeddedTagScanVersion(version: Int) {
        dataStore.edit { it[PreferencesKeys.EMBEDDED_TAG_SCAN_VERSION] = version }
    }

    suspend fun setLastSyncTimestamp(timestamp: Long) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_SYNC_TIMESTAMP] = timestamp
        }
    }

    suspend fun markDirectoryRulesVersionApplied(version: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_APPLIED_DIRECTORY_RULES_VERSION] = version
        }
    }

    /**
     * Lyrics sync offset per song in milliseconds.
     * Stored as a JSON map: { "songId": offsetMs, ... }
     * Positive values = lyrics appear later (use when lyrics are ahead of audio)
     * Negative values = lyrics appear earlier (use when lyrics are behind audio)
     */
    private val lyricsSyncOffsetsFlow: Flow<Map<String, Int>> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.LYRICS_SYNC_OFFSETS]?.let { jsonString ->
                    try {
                        json.decodeFromString<Map<String, Int>>(jsonString)
                    } catch (e: Exception) {
                        emptyMap()
                    }
                } ?: emptyMap()
            }

    fun getLyricsSyncOffsetFlow(songId: String): Flow<Int> {
        return lyricsSyncOffsetsFlow.map { offsets -> offsets[songId] ?: 0 }
    }

    suspend fun getLyricsSyncOffset(songId: String): Int {
        return getLyricsSyncOffsetFlow(songId).first()
    }

    suspend fun setLyricsSyncOffset(songId: String, offsetMs: Int) {
        dataStore.edit { preferences ->
            val currentOffsets = preferences[PreferencesKeys.LYRICS_SYNC_OFFSETS]?.let { jsonString ->
                try {
                    json.decodeFromString<Map<String, Int>>(jsonString).toMutableMap()
                } catch (e: Exception) {
                    mutableMapOf()
                }
            } ?: mutableMapOf()

            if (offsetMs == 0) {
                currentOffsets.remove(songId)
            } else {
                currentOffsets[songId] = offsetMs
            }

            preferences[PreferencesKeys.LYRICS_SYNC_OFFSETS] = json.encodeToString(currentOffsets)
        }
    }

    val lyricsSourcePreferenceFlow: Flow<LyricsSourcePreference> =
            dataStore.data.map { preferences ->
                LyricsSourcePreference.fromName(preferences[PreferencesKeys.LYRICS_SOURCE_PREFERENCE])
            }

    suspend fun setLyricsSourcePreference(preference: LyricsSourcePreference) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LYRICS_SOURCE_PREFERENCE] = preference.name
        }
    }

    val externalLyricsEnabledFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.EXTERNAL_LYRICS_ENABLED] ?: false
            }.distinctUntilChanged()

    suspend fun setExternalLyricsEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXTERNAL_LYRICS_ENABLED] = enabled
            if (!enabled && preferences[PreferencesKeys.LYRICS_SOURCE_PREFERENCE] == LyricsSourcePreference.API_FIRST.name) {
                preferences[PreferencesKeys.LYRICS_SOURCE_PREFERENCE] = LyricsSourcePreference.EMBEDDED_FIRST.name
            }
        }
    }

    val lyricsWordHighlightStyleFlow: Flow<LyricsWordHighlightStyle> = dataStore.data
        .map { preferences ->
            LyricsWordHighlightStyle.fromStorage(preferences[LYRICS_WORD_HIGHLIGHT_STYLE_KEY])
        }
        .distinctUntilChanged()

    suspend fun setLyricsWordHighlightStyle(style: LyricsWordHighlightStyle) {
        dataStore.edit { preferences ->
            preferences[LYRICS_WORD_HIGHLIGHT_STYLE_KEY] = style.storageValue
        }
    }

    val lyricsDuetLayoutEnabledFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[LYRICS_DUET_LAYOUT_KEY] ?: DEFAULT_LYRICS_DUET_LAYOUT_ENABLED
        }
        .distinctUntilChanged()

    suspend fun setLyricsDuetLayoutEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[LYRICS_DUET_LAYOUT_KEY] = enabled
        }
    }

    val showLyricsBackgroundVocalsFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[SHOW_LYRICS_BACKGROUND_VOCALS_KEY] ?: DEFAULT_SHOW_LYRICS_BACKGROUND_VOCALS
        }
        .distinctUntilChanged()

    suspend fun setShowLyricsBackgroundVocals(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[SHOW_LYRICS_BACKGROUND_VOCALS_KEY] = enabled
        }
    }

    val externalArtistImagesEnabledFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.EXTERNAL_ARTIST_IMAGES_ENABLED] ?: false
            }.distinctUntilChanged()

    suspend fun setExternalArtistImagesEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXTERNAL_ARTIST_IMAGES_ENABLED] = enabled
        }
    }

    val externalArtistBiosEnabledFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.EXTERNAL_ARTIST_BIOS_ENABLED] ?: false
            }.distinctUntilChanged()

    suspend fun setExternalArtistBiosEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXTERNAL_ARTIST_BIOS_ENABLED] = enabled
        }
    }

    /**
     * Whether folder cover images (cover.jpg/folder.jpg beside a song) and artist
     * portraits (artist.jpg/band.jpg beside an album) may be used. Default is false:
     * folder images can be unrelated personal files, so the user opts in explicitly.
     */
    val useFolderAlbumArtFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.USE_FOLDER_ALBUM_ART] ?: false
            }.distinctUntilChanged()

    suspend fun setUseFolderAlbumArt(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.USE_FOLDER_ALBUM_ART] = enabled
        }
    }

    /**
     * Effective folder-art state the caches were last built with. A mismatch (or a
     * missing marker after a restore) means the caches are stale and must be rebuilt;
     * permission silently changes what gets cached just as much as switching the
     * setting off.
     */
    val folderAlbumArtCacheStateFlow: Flow<Boolean?> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.FOLDER_ALBUM_ART_CACHE_STATE]
        }

    suspend fun setFolderAlbumArtCacheState(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FOLDER_ALBUM_ART_CACHE_STATE] = enabled
        }
    }

    val autoScanLrcFilesFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.AUTO_SCAN_LRC_FILES] ?: false
            }

    suspend fun setAutoScanLrcFiles(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTO_SCAN_LRC_FILES] = enabled
        }
    }

    val autoScanOnLaunchFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.AUTO_SCAN_ON_LAUNCH] ?: true
            }

    suspend fun setAutoScanOnLaunch(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTO_SCAN_ON_LAUNCH] = enabled
        }
    }

    val immersiveLyricsEnabledFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.IMMERSIVE_LYRICS_ENABLED] ?: false
            }

    val immersiveLyricsTimeoutFlow: Flow<Long> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.IMMERSIVE_LYRICS_TIMEOUT] ?: 4000L
            }

    suspend fun setImmersiveLyricsEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IMMERSIVE_LYRICS_ENABLED] = enabled
        }
    }

    suspend fun setImmersiveLyricsTimeout(timeout: Long) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IMMERSIVE_LYRICS_TIMEOUT] = timeout
        }
    }

    val lyricsFontSizeFlow: Flow<Float> = dataStore.data
        .map { preferences ->
            sanitizeLyricsFontSize(preferences[LYRICS_FONT_SIZE_SP_KEY] ?: DEFAULT_LYRICS_FONT_SIZE_SP)
        }
        .distinctUntilChanged()

    suspend fun setLyricsFontSize(fontSizeSp: Float) {
        dataStore.edit { preferences ->
            preferences[LYRICS_FONT_SIZE_SP_KEY] = sanitizeLyricsFontSize(fontSizeSp)
        }
    }

    val globalTransitionSettingsFlow: Flow<TransitionSettings> =
            dataStore.data.map { preferences ->
                val duration = (preferences[PreferencesKeys.CROSSFADE_DURATION] ?: 2000).coerceIn(1000, 12000)
                val settings =
                        preferences[PreferencesKeys.GLOBAL_TRANSITION_SETTINGS]?.let { jsonString ->
                            try {
                                json.decodeFromString<TransitionSettings>(jsonString)
                            } catch (e: Exception) {
                                TransitionSettings()
                            }
                        }
                                ?: TransitionSettings()

                settings.copy(durationMs = duration)
            }

    suspend fun saveGlobalTransitionSettings(settings: TransitionSettings) {
        dataStore.edit { preferences ->
            val jsonString = json.encodeToString(settings)
            preferences[PreferencesKeys.GLOBAL_TRANSITION_SETTINGS] = jsonString
        }
    }

    val dailyMixSongIdsFlow: Flow<List<String>> =
            dataStore.data.map { preferences ->
                val jsonString = preferences[PreferencesKeys.DAILY_MIX_SONG_IDS]
                if (jsonString != null) {
                    try {
                        json.decodeFromString<List<String>>(jsonString)
                    } catch (e: Exception) {
                        emptyList()
                    }
                } else {
                    emptyList()
                }
            }

    suspend fun saveDailyMixSongIds(songIds: List<String>) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DAILY_MIX_SONG_IDS] = json.encodeToString(songIds)
        }
    }

    val yourMixSongIdsFlow: Flow<List<String>> =
            dataStore.data.map { preferences ->
                val jsonString = preferences[PreferencesKeys.YOUR_MIX_SONG_IDS]
                if (jsonString != null) {
                    try {
                        json.decodeFromString<List<String>>(jsonString)
                    } catch (e: Exception) {
                        emptyList()
                    }
                } else {
                    emptyList()
                }
            }

    suspend fun saveYourMixSongIds(songIds: List<String>) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.YOUR_MIX_SONG_IDS] = json.encodeToString(songIds)
        }
    }

    val forYouMixSongCountFlow: Flow<Int> =
            dataStore.data.map { preferences ->
                (preferences[PreferencesKeys.FOR_YOU_MIX_SONG_COUNT] ?: 60).coerceIn(10, 100)
            }

    suspend fun setForYouMixSongCount(count: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FOR_YOU_MIX_SONG_COUNT] = count.coerceIn(10, 100)
        }
    }

    val isGenreGridViewFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.IS_GENRE_GRID_VIEW] ?: true
        }

    suspend fun setGenreGridView(isGrid: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_GENRE_GRID_VIEW] = isGrid
        }
    }

    val isAlbumsListViewFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.IS_ALBUMS_LIST_VIEW] ?: false
        }

    suspend fun setAlbumsListView(isList: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_ALBUMS_LIST_VIEW] = isList
        }
    }

    val isArtistsListViewFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.IS_ARTISTS_LIST_VIEW] ?: true
        }

    suspend fun setArtistsListView(isList: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_ARTISTS_LIST_VIEW] = isList
        }
    }

    val isPlaylistsListViewFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.IS_PLAYLISTS_LIST_VIEW] ?: true
        }

    suspend fun setPlaylistsListView(isList: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_PLAYLISTS_LIST_VIEW] = isList
        }
    }

    val lastDailyMixUpdateFlow: Flow<Long> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.LAST_DAILY_MIX_UPDATE] ?: 0L
            }

    suspend fun saveLastDailyMixUpdateTimestamp(timestamp: Long) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_DAILY_MIX_UPDATE] = timestamp
        }
    }

    /** When the user last replaced the Daily Mix (e.g. with a Smart Mix), or 0 if never. */
    val dailyMixReplacedAtFlow: Flow<Long> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.DAILY_MIX_REPLACED_AT] ?: 0L
            }

    suspend fun saveDailyMixReplacedAt(timestamp: Long) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DAILY_MIX_REPLACED_AT] = timestamp
        }
    }

    /** Minimum song duration in milliseconds. Default 10000ms (10 seconds). */
    val minSongDurationFlow: Flow<Int> =
        dataStore.data.map { preferences ->
            (preferences[PreferencesKeys.MIN_SONG_DURATION] ?: 10000).coerceIn(0, 120000)
        }

    suspend fun setMinSongDuration(durationMs: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.MIN_SONG_DURATION] = durationMs.coerceIn(0, 120000)
        }
    }

    suspend fun getMinSongDuration(): Int {
        return minSongDurationFlow.first()
    }

    val minTracksPerAlbumFlow: Flow<Int> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.MIN_TRACKS_PER_ALBUM] ?: 1
        }.distinctUntilChanged()

    suspend fun setMinTracksPerAlbum(minTracks: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.MIN_TRACKS_PER_ALBUM] = minTracks
        }
    }

    val groupLocalAlbumsByTitleFlow: Flow<Boolean> = dataStore.data.map {
        it[PreferencesKeys.GROUP_LOCAL_ALBUMS_BY_TITLE] ?: false
    }.distinctUntilChanged()

    suspend fun setGroupLocalAlbumsByTitle(enabled: Boolean) {
        dataStore.edit { preferences ->
            if (enabled == (preferences[PreferencesKeys.GROUP_LOCAL_ALBUMS_BY_TITLE] ?: false)) {
                return@edit
            }
            preferences[PreferencesKeys.GROUP_LOCAL_ALBUMS_BY_TITLE] = enabled
            preferences[PreferencesKeys.LOCAL_ALBUM_GROUPING_REVISION] =
                (preferences[PreferencesKeys.LOCAL_ALBUM_GROUPING_REVISION] ?: 0L) + 1L
        }
    }

    internal suspend fun getLocalAlbumGroupingSettings(): LocalAlbumGroupingSettings =
        dataStore.data.first().let { preferences ->
            val byTitle = preferences[PreferencesKeys.GROUP_LOCAL_ALBUMS_BY_TITLE] ?: false
            val revision = preferences[PreferencesKeys.LOCAL_ALBUM_GROUPING_REVISION] ?: 0L
            val indexVersion = "$byTitle:$revision"
            LocalAlbumGroupingSettings(
                byTitle = byTitle,
                indexVersion = indexVersion,
                requiresReindex = indexVersion !=
                    (preferences[PreferencesKeys.APPLIED_LOCAL_ALBUM_GROUPING_VERSION] ?: "false:0")
            )
        }

    internal suspend fun markLocalAlbumGroupingApplied(indexVersion: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.APPLIED_LOCAL_ALBUM_GROUPING_VERSION] = indexVersion
        }
    }

    val minTracksPerArtistFlow: Flow<Int> =
        dataStore.data.map { preferences ->
            (preferences[PreferencesKeys.MIN_TRACKS_PER_ARTIST] ?: 1).coerceIn(1, 5)
        }.distinctUntilChanged()

    suspend fun setMinTracksPerArtist(minTracks: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.MIN_TRACKS_PER_ARTIST] = minTracks.coerceIn(1, 5)
        }
    }

    val replayGainEnabledFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.REPLAYGAIN_ENABLED] ?: false
        }

    val replayGainUseAlbumGainFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.REPLAYGAIN_USE_ALBUM_GAIN] ?: false
        }

    suspend fun setReplayGainEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.REPLAYGAIN_ENABLED] = enabled
        }
    }

    suspend fun setReplayGainUseAlbumGain(useAlbumGain: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.REPLAYGAIN_USE_ALBUM_GAIN] = useAlbumGain
        }
    }

    /** Measure the loudness of songs without ReplayGain tags in the background and use it as their gain. */
    val loudnessAnalysisEnabledFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.LOUDNESS_ANALYSIS_ENABLED] ?: false
        }

    suspend fun setLoudnessAnalysisEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LOUDNESS_ANALYSIS_ENABLED] = enabled
        }
    }

    val allowedDirectoriesFlow: Flow<Set<String>> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.ALLOWED_DIRECTORIES] ?: emptySet()
            }.distinctUntilChanged()

    val blockedDirectoriesFlow: Flow<Set<String>> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.BLOCKED_DIRECTORIES] ?: emptySet()
            }.distinctUntilChanged()

    val initialSetupDoneFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.INITIAL_SETUP_DONE] ?: false
            }

    val keepPlayingInBackgroundFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.KEEP_PLAYING_IN_BACKGROUND] ?: true
            }

    /** Opt in for playback commands from automation apps; off until the user turns it on. */
    val allowAutomationAppsFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.ALLOW_AUTOMATION_APPS] ?: false
            }

    val restoreLastPositionFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.RESTORE_LAST_POSITION] ?: true
            }

    val appUpdateNotificationsEnabledFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.APP_UPDATE_NOTIFICATIONS_ENABLED] ?: true
            }

    val checkUpdatesOnStartupFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.CHECK_UPDATES_ON_STARTUP] ?: true
            }

    val lastSeenAppVersionFlow: Flow<String> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.LAST_SEEN_APP_VERSION] ?: ""
            }

    val includePrereleasesFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.INCLUDE_PRERELEASES] ?: false
            }

    val allowInsecureConnectionsFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.ALLOW_INSECURE_CONNECTIONS] ?: false
            }

    val indexerNotificationsEnabledFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.INDEXER_NOTIFICATIONS_ENABLED] ?: true
            }

    val lastNotifiedUpdateVersionFlow: Flow<String> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.LAST_NOTIFIED_UPDATE_VERSION] ?: ""
            }

    val dismissedUpdateVersionFlow: Flow<String> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.DISMISSED_UPDATE_VERSION] ?: ""
            }

    val autoBackupEnabledFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.AUTO_BACKUP_ENABLED] ?: false
            }

    val autoBackupIntervalHoursFlow: Flow<Int> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.AUTO_BACKUP_INTERVAL_HOURS] ?: 24
            }

    val autoBackupLastRunMsFlow: Flow<Long> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.AUTO_BACKUP_LAST_RUN_MS] ?: 0L
            }

    val autoBackupNotificationsEnabledFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.AUTO_BACKUP_NOTIFICATIONS_ENABLED] ?: true
            }

    val dataStorageRootFlow: Flow<String> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.DATA_STORAGE_ROOT] ?: ""
            }

    val dataStorageTreeUriFlow: Flow<String> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.DATA_STORAGE_TREE_URI] ?: ""
            }

    val resumeAfterCallFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.RESUME_AFTER_CALL] ?: true
            }

    val resumeOnStartFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.RESUME_ON_START] ?: false
            }

    val resumeOnReopenFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.RESUME_ON_REOPEN] ?: false
            }

    val ignoreShortFocusLossFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.IGNORE_SHORT_FOCUS_LOSS] ?: false
            }

    val pauseInCallFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.PAUSE_IN_CALL] ?: true
            }

    val resumeOnFocusGainFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.RESUME_ON_FOCUS_GAIN] ?: true
            }

    val duckVolumeFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.DUCK_VOLUME] ?: true
            }

    val respectPermanentFocusLossFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.RESPECT_PERMANENT_FOCUS_LOSS] ?: true
            }

    val queueAwareNextFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.QUEUE_AWARE_NEXT] ?: false
            }

    val audioVisualizerEnabledFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.AUDIO_VISUALIZER_ENABLED] ?: false
            }

    val seekbarStyleFlow: Flow<SeekbarStyle> =
            dataStore.data.map { preferences ->
                SeekbarStyle.fromStorage(preferences[PreferencesKeys.SEEKBAR_STYLE])
            }.distinctUntilChanged()

    val keepScreenAwakeWhilePlayingFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.KEEP_SCREEN_AWAKE_WHILE_PLAYING] ?: false
            }.distinctUntilChanged()

    val resumeOnHeadsetReconnectFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.RESUME_ON_HEADSET_RECONNECT] ?: false
            }

    val showQueueHistoryFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.SHOW_QUEUE_HISTORY] ?: false
            }

    suspend fun setShowQueueHistory(show: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SHOW_QUEUE_HISTORY] = show
        }
    }

    val showPlayerFileInfoFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.FULL_PLAYER_SHOW_FILE_INFO] ?: true
            }

    suspend fun setShowPlayerFileInfo(show: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_SHOW_FILE_INFO] = show
        }
    }

    val fullPlayerLoadingTweaksFlow: Flow<FullPlayerLoadingTweaks> = dataStore.data
        .map { preferences ->
            val delayAlbum = preferences[PreferencesKeys.FULL_PLAYER_DELAY_ALBUM] ?: true
            val delayMetadata = preferences[PreferencesKeys.FULL_PLAYER_DELAY_METADATA] ?: true
            val delayProgress = preferences[PreferencesKeys.FULL_PLAYER_DELAY_PROGRESS] ?: true
            val delayControls = preferences[PreferencesKeys.FULL_PLAYER_DELAY_CONTROLS] ?: true

            val delayAll = delayAlbum && delayMetadata && delayProgress && delayControls

            FullPlayerLoadingTweaks(
                delayAll = delayAll,
                delayAlbumCarousel = delayAlbum,
                delaySongMetadata = delayMetadata,
                delayProgressBar = delayProgress,
                delayControls = delayControls,
                showPlaceholders = preferences[PreferencesKeys.FULL_PLAYER_PLACEHOLDERS] ?: true,
                transparentPlaceholders = preferences[PreferencesKeys.FULL_PLAYER_PLACEHOLDER_TRANSPARENT] ?: false,
                applyPlaceholdersOnClose = preferences[PreferencesKeys.FULL_PLAYER_PLACEHOLDERS_ON_CLOSE] ?: false,
                switchOnDragRelease = preferences[PreferencesKeys.FULL_PLAYER_SWITCH_ON_DRAG_RELEASE] ?: true,
                contentAppearThresholdPercent = preferences[PreferencesKeys.FULL_PLAYER_DELAY_THRESHOLD] ?: 98,
                contentCloseThresholdPercent = preferences[PreferencesKeys.FULL_PLAYER_CLOSE_THRESHOLD] ?: 0
            )
        }

    val favoriteSongIdsFlow: Flow<Set<String>> =
            dataStore.data
                    .map { preferences ->
                preferences[PreferencesKeys.FAVORITE_SONG_IDS] ?: emptySet()
            }

    val playlistSongOrderModesFlow: Flow<Map<String, String>> =
            dataStore.data.map { preferences ->
                val serializedModes = preferences[PreferencesKeys.PLAYLIST_SONG_ORDER_MODES]
                if (serializedModes.isNullOrBlank()) {
                    emptyMap()
                } else {
                    runCatching { json.decodeFromString<Map<String, String>>(serializedModes) }
                            .getOrDefault(emptyMap())
                }
            }

    val legacyUserPlaylistsFlow: Flow<List<Playlist>> =
            dataStore.data.map { preferences ->
                val jsonString = preferences[PreferencesKeys.USER_PLAYLISTS]
                if (jsonString != null) {
                    runCatching { json.decodeFromString<List<Playlist>>(jsonString) }
                        .getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            }

    suspend fun getLegacyUserPlaylistsOnce(): List<Playlist> = legacyUserPlaylistsFlow.first()

    suspend fun clearLegacyUserPlaylists() {
        dataStore.edit { preferences ->
            preferences.remove(PreferencesKeys.USER_PLAYLISTS)
        }
    }

    suspend fun setPlaylistSongOrderMode(playlistId: String, modeValue: String) {
        dataStore.edit { preferences ->
            val existingModes =
                    preferences[PreferencesKeys.PLAYLIST_SONG_ORDER_MODES]?.let { raw ->
                        runCatching { json.decodeFromString<Map<String, String>>(raw) }
                                .getOrDefault(emptyMap())
                    }
                            ?: emptyMap()

            val updated = existingModes.toMutableMap()
            updated[playlistId] = modeValue

            preferences[PreferencesKeys.PLAYLIST_SONG_ORDER_MODES] = json.encodeToString(updated)
        }
    }

    suspend fun setPlaylistSongOrderModes(modes: Map<String, String>) {
        dataStore.edit { preferences ->
            if (modes.isEmpty()) {
                preferences.remove(PreferencesKeys.PLAYLIST_SONG_ORDER_MODES)
            } else {
                preferences[PreferencesKeys.PLAYLIST_SONG_ORDER_MODES] = json.encodeToString(modes)
            }
        }
    }

    suspend fun clearPlaylistSongOrderMode(playlistId: String) {
        dataStore.edit { preferences ->
            val existingModes =
                    preferences[PreferencesKeys.PLAYLIST_SONG_ORDER_MODES]?.let { raw ->
                        runCatching { json.decodeFromString<Map<String, String>>(raw) }
                                .getOrDefault(emptyMap())
                    }
                            ?: emptyMap()

            if (!existingModes.containsKey(playlistId)) return@edit

            val updated = existingModes.toMutableMap()
            updated.remove(playlistId)

            preferences[PreferencesKeys.PLAYLIST_SONG_ORDER_MODES] = json.encodeToString(updated)
        }
    }

    /**
     * Song ids the user removed from a mix, keyed by mix id. A mix is rebuilt
     * from its rule on every open, so removals must be remembered here or the
     * removed songs come back.
     */
    val mixRemovedSongIdsFlow: Flow<Map<String, List<String>>> =
            dataStore.data.map { preferences ->
                val serialized = preferences[PreferencesKeys.MIX_REMOVED_SONG_IDS]
                if (serialized.isNullOrBlank()) {
                    emptyMap()
                } else {
                    runCatching { json.decodeFromString<Map<String, List<String>>>(serialized) }
                            .getOrDefault(emptyMap())
                }
            }

    suspend fun getMixRemovedSongIds(playlistId: String): Set<String> {
        val serialized = dataStore.data.first()[PreferencesKeys.MIX_REMOVED_SONG_IDS]
            ?: return emptySet()
        return runCatching { json.decodeFromString<Map<String, List<String>>>(serialized)[playlistId] }
                .getOrNull()?.toSet() ?: emptySet()
    }

    suspend fun addMixRemovedSongIds(playlistId: String, songIds: Collection<String>) {
        if (songIds.isEmpty()) return
        dataStore.edit { preferences ->
            val existing = preferences[PreferencesKeys.MIX_REMOVED_SONG_IDS]?.let { raw ->
                runCatching { json.decodeFromString<Map<String, List<String>>>(raw) }
                        .getOrDefault(emptyMap())
            } ?: emptyMap()
            val updated = existing.toMutableMap()
            updated[playlistId] = ((existing[playlistId] ?: emptyList()) + songIds).distinct()
            preferences[PreferencesKeys.MIX_REMOVED_SONG_IDS] = json.encodeToString(updated)
        }
    }

    suspend fun clearMixRemovedSongIds(playlistId: String) {
        dataStore.edit { preferences ->
            val existing = preferences[PreferencesKeys.MIX_REMOVED_SONG_IDS]?.let { raw ->
                runCatching { json.decodeFromString<Map<String, List<String>>>(raw) }
                        .getOrDefault(emptyMap())
            } ?: return@edit
            if (!existing.containsKey(playlistId)) return@edit
            val updated = existing.toMutableMap()
            updated.remove(playlistId)
            preferences[PreferencesKeys.MIX_REMOVED_SONG_IDS] = json.encodeToString(updated)
        }
    }

    suspend fun updateAllowedDirectories(allowedPaths: Set<String>) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ALLOWED_DIRECTORIES] = allowedPaths
            preferences[PreferencesKeys.LAST_SYNC_TIMESTAMP] = 0L
            val currentVersion = preferences[PreferencesKeys.DIRECTORY_RULES_VERSION] ?: 0
            preferences[PreferencesKeys.DIRECTORY_RULES_VERSION] =
                if (currentVersion == Int.MAX_VALUE) 0 else currentVersion + 1
        }
    }

    val folderFilterModeFlow: Flow<Boolean?> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.FOLDER_FILTER_MODE]?.let { it == "whitelist" }
        }

    suspend fun setFolderFilterMode(whitelist: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FOLDER_FILTER_MODE] = if (whitelist) "whitelist" else "blacklist"
        }
    }

    suspend fun updateDirectorySelections(allowedPaths: Set<String>, blockedPaths: Set<String>) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ALLOWED_DIRECTORIES] = allowedPaths
            preferences[PreferencesKeys.BLOCKED_DIRECTORIES] = blockedPaths
            preferences[PreferencesKeys.LAST_SYNC_TIMESTAMP] = 0L
            val currentVersion = preferences[PreferencesKeys.DIRECTORY_RULES_VERSION] ?: 0
            preferences[PreferencesKeys.DIRECTORY_RULES_VERSION] =
                if (currentVersion == Int.MAX_VALUE) 0 else currentVersion + 1
        }
    }

    suspend fun toggleFavoriteSong(
            songId: String,
            removing: Boolean = false
    ) {
        dataStore.edit { preferences ->
            val currentFavorites = preferences[PreferencesKeys.FAVORITE_SONG_IDS] ?: emptySet()
            val contains = currentFavorites.contains(songId)

            if (contains) preferences[PreferencesKeys.FAVORITE_SONG_IDS] = currentFavorites - songId
            else {
                if (removing)
                        preferences[PreferencesKeys.FAVORITE_SONG_IDS] = currentFavorites - songId
                else preferences[PreferencesKeys.FAVORITE_SONG_IDS] = currentFavorites + songId
            }
        }
    }

    suspend fun setFavoriteSong(songId: String, isFavorite: Boolean) {
        dataStore.edit { preferences ->
            val currentFavorites = preferences[PreferencesKeys.FAVORITE_SONG_IDS] ?: emptySet()
            preferences[PreferencesKeys.FAVORITE_SONG_IDS] = if (isFavorite) {
                currentFavorites + songId
            } else {
                currentFavorites - songId
            }
        }
    }

    suspend fun clearFavoriteSongIds() {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FAVORITE_SONG_IDS] = emptySet()
        }
    }

    suspend fun setInitialSetupDone(isDone: Boolean) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.INITIAL_SETUP_DONE] = isDone }
    }

    val songsSortOptionFlow: Flow<String> =
            dataStore.data.map { preferences ->
                SortOption.fromStorageKey(
                                preferences[PreferencesKeys.SONGS_SORT_OPTION],
                                SortOption.SONGS,
                                SortOption.SongTitleAZ
                        )
                        .storageKey
            }

    val songsSecondarySortOptionFlow: Flow<SortOption?> =
        dataStore.data.map { preferences ->
            val key = preferences[PreferencesKeys.SONGS_SECONDARY_SORT_OPTION]
            SortOption.SONG_SECONDARY.firstOrNull { it.storageKey == key }
        }.distinctUntilChanged()

    suspend fun setSongsSecondarySortOption(option: SortOption?) {
        dataStore.edit { preferences ->
            if (option == null) {
                preferences.remove(PreferencesKeys.SONGS_SECONDARY_SORT_OPTION)
            } else {
                preferences[PreferencesKeys.SONGS_SECONDARY_SORT_OPTION] = option.storageKey
            }
        }
    }

    val albumsSortOptionFlow: Flow<String> =
            dataStore.data.map { preferences ->
                SortOption.fromStorageKey(
                                preferences[PreferencesKeys.ALBUMS_SORT_OPTION],
                                SortOption.ALBUMS,
                                SortOption.AlbumTitleAZ
                        )
                        .storageKey
            }

    val artistsSortOptionFlow: Flow<String> =
            dataStore.data.map { preferences ->
                SortOption.fromStorageKey(
                                preferences[PreferencesKeys.ARTISTS_SORT_OPTION],
                                SortOption.ARTISTS,
                                SortOption.ArtistNameAZ
                        )
                        .storageKey
            }

    val playlistsSortOptionFlow: Flow<String> =
            dataStore.data.map { preferences ->
                SortOption.fromStorageKey(
                                preferences[PreferencesKeys.PLAYLISTS_SORT_OPTION],
                                SortOption.PLAYLISTS,
                                SortOption.PlaylistNameAZ
                        )
                        .storageKey
            }

    val foldersSortOptionFlow: Flow<String> =
            dataStore.data.map { preferences ->
                SortOption.fromStorageKey(
                                preferences[PreferencesKeys.FOLDERS_SORT_OPTION],
                                SortOption.FOLDERS,
                                SortOption.FolderNameAZ
                        )
                        .storageKey
            }

    val folderSongsSortOptionFlow: Flow<String> =
            dataStore.data.map { preferences ->
                resolveFolderSongsSortOption(preferences).storageKey
            }

    /**
     * Folder songs used to follow the folder sort: Name (Z-A) listed them Z-A too. Until a folder
     * songs sort is stored, that order is derived from the folder sort so updating keeps it.
     */
    private fun resolveFolderSongsSortOption(preferences: Preferences): SortOption {
        val stored = preferences[PreferencesKeys.FOLDER_SONGS_SORT_OPTION]
        if (stored != null) {
            return SortOption.fromStorageKey(
                    stored,
                    SortOption.FOLDER_SONGS,
                    SortOption.FolderSongTitleAZ
            )
        }
        val folderSort = SortOption.fromStorageKey(
                preferences[PreferencesKeys.FOLDERS_SORT_OPTION],
                SortOption.FOLDERS,
                SortOption.FolderNameAZ
        )
        return if (folderSort == SortOption.FolderNameZA) {
            SortOption.FolderSongTitleZA
        } else {
            SortOption.FolderSongTitleAZ
        }
    }

    val likedSongsSortOptionFlow: Flow<String> =
            dataStore.data.map { preferences ->
                SortOption.fromStorageKey(
                                preferences[PreferencesKeys.LIKED_SONGS_SORT_OPTION],
                                SortOption.LIKED,
                                SortOption.LikedSongDateLiked
                        )
                        .storageKey
            }

    suspend fun setSongsSortOption(optionKey: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SONGS_SORT_OPTION] = optionKey
            preferences[PreferencesKeys.SONGS_SORT_OPTION_MIGRATED] = true
        }
    }

    suspend fun setAlbumsSortOption(optionKey: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ALBUMS_SORT_OPTION] = optionKey
        }
    }

    suspend fun setArtistsSortOption(optionKey: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ARTISTS_SORT_OPTION] = optionKey
        }
    }

    suspend fun setPlaylistsSortOption(optionKey: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PLAYLISTS_SORT_OPTION] = optionKey
        }
    }

    suspend fun setFoldersSortOption(optionKey: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FOLDERS_SORT_OPTION] = optionKey
        }
    }

    suspend fun setFolderSongsSortOption(optionKey: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FOLDER_SONGS_SORT_OPTION] = optionKey
        }
    }

    suspend fun setLikedSongsSortOption(optionKey: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LIKED_SONGS_SORT_OPTION] = optionKey
        }
    }

    suspend fun ensureLibrarySortDefaults() {
        dataStore.edit { preferences ->
            val songsMigrated = preferences[PreferencesKeys.SONGS_SORT_OPTION_MIGRATED] ?: false
            val rawSongSort = preferences[PreferencesKeys.SONGS_SORT_OPTION]
            val resolvedSongSort =
                    SortOption.fromStorageKey(rawSongSort, SortOption.SONGS, SortOption.SongTitleAZ)
            val shouldForceSongDefault =
                    !songsMigrated &&
                            (rawSongSort.isNullOrBlank() ||
                                    rawSongSort == SortOption.SongTitleZA.storageKey ||
                                    rawSongSort == SortOption.SongTitleZA.displayName)

            preferences[PreferencesKeys.SONGS_SORT_OPTION] =
                    if (shouldForceSongDefault) {
                        SortOption.SongTitleAZ.storageKey
                    } else {
                        resolvedSongSort.storageKey
                    }
            if (!songsMigrated) {
                preferences[PreferencesKeys.SONGS_SORT_OPTION_MIGRATED] = true
            }

            migrateSortPreference(
                    preferences,
                    PreferencesKeys.SONGS_SORT_OPTION,
                    SortOption.SONGS,
                    SortOption.SongTitleAZ
            )
            migrateSortPreference(
                    preferences,
                    PreferencesKeys.ALBUMS_SORT_OPTION,
                    SortOption.ALBUMS,
                    SortOption.AlbumTitleAZ
            )
            migrateSortPreference(
                    preferences,
                    PreferencesKeys.ARTISTS_SORT_OPTION,
                    SortOption.ARTISTS,
                    SortOption.ArtistNameAZ
            )
            migrateSortPreference(
                    preferences,
                    PreferencesKeys.PLAYLISTS_SORT_OPTION,
                    SortOption.PLAYLISTS,
                    SortOption.PlaylistNameAZ
            )
            migrateSortPreference(
                    preferences,
                    PreferencesKeys.FOLDERS_SORT_OPTION,
                    SortOption.FOLDERS,
                    SortOption.FolderNameAZ
            )
            // Stored once, so the folder songs sort stops following a later folder sort change.
            val folderSongsSort = resolveFolderSongsSortOption(preferences).storageKey
            if (preferences[PreferencesKeys.FOLDER_SONGS_SORT_OPTION] != folderSongsSort) {
                preferences[PreferencesKeys.FOLDER_SONGS_SORT_OPTION] = folderSongsSort
            }
            migrateSortPreference(
                    preferences,
                    PreferencesKeys.LIKED_SONGS_SORT_OPTION,
                    SortOption.LIKED,
                    SortOption.LikedSongDateLiked
            )
        }
    }

    private fun migrateSortPreference(
            preferences: MutablePreferences,
            key: Preferences.Key<String>,
            allowed: Collection<SortOption>,
            fallback: SortOption
    ) {
        val resolved = SortOption.fromStorageKey(preferences[key], allowed, fallback)
        if (preferences[key] != resolved.storageKey) {
            preferences[key] = resolved.storageKey
        }
    }

    val lastLibraryTabIndexFlow: Flow<Int> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.LAST_LIBRARY_TAB_INDEX] ?: 0
            }

    suspend fun saveLastLibraryTabIndex(tabIndex: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_LIBRARY_TAB_INDEX] = tabIndex
        }
    }

    val lastStorageFilterFlow: Flow<StorageFilter> =
        dataStore.data.map { preferences ->
            when (preferences[PreferencesKeys.LAST_STORAGE_FILTER]) {
                "ONLINE"  -> StorageFilter.ONLINE
                "OFFLINE" -> StorageFilter.OFFLINE
                else      -> StorageFilter.ALL
            }
        }

    suspend fun saveLastStorageFilter(filter: StorageFilter) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_STORAGE_FILTER] = filter.name
        }
    }

    val mockGenresEnabledFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.MOCK_GENRES_ENABLED] ?: false
            }

    suspend fun setMockGenresEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.MOCK_GENRES_ENABLED] = enabled }
    }

    companion object {
        /** Default character delimiters for splitting multi-artist tags */
        val DEFAULT_ARTIST_DELIMITERS = listOf("/", ";", ",", "+", "&")
        /** Default word-based delimiters (matched case-insensitively with whitespace boundaries) */
        val DEFAULT_ARTIST_WORD_DELIMITERS = listOf("featuring", "feat.", "feat", "ft.", "ft", "vs.", "vs", "versus", "with", "prod.", "prod")
        /** Default delimiters for splitting multi-genre tags */
        val DEFAULT_GENRE_DELIMITERS = listOf(";", "/", ",")
        const val DEFAULT_ALBUM_ART_CACHE_LIMIT_MB = 200

        fun readUseFolderAlbumArtBlocking(context: Context): Boolean = runBlocking {
            runCatching {
                context.applicationContext.dataStore.data.first()[PreferencesKeys.USE_FOLDER_ALBUM_ART]
            }.getOrNull() ?: false
        }

        /** Data storage root + allowed folders, for the folder-art roots fallback. */
        fun readFolderArtStorageBlocking(context: Context): Pair<String, Set<String>> = runBlocking {
            runCatching {
                val preferences = context.applicationContext.dataStore.data.first()
                (preferences[PreferencesKeys.DATA_STORAGE_ROOT] ?: "") to
                    (preferences[PreferencesKeys.ALLOWED_DIRECTORIES] ?: emptySet())
            }.getOrNull() ?: ("" to emptySet())
        }
    }

    val navBarCornerRadiusFlow: Flow<Int> =
            dataStore.data.map { preferences ->
                sanitizeNavBarCornerRadius(preferences[PreferencesKeys.NAV_BAR_CORNER_RADIUS] ?: 32)
            }

    suspend fun setNavBarCornerRadius(radius: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.NAV_BAR_CORNER_RADIUS] = sanitizeNavBarCornerRadius(radius)
        }
    }

    val streamCacheLimitMbFlow: Flow<Int> =
        dataStore.data.map { preferences ->
            StreamPlaybackCache.sanitizeLimitMb(preferences[PreferencesKeys.STREAM_CACHE_LIMIT_MB])
        }

    suspend fun setStreamCacheLimitMb(limitMb: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.STREAM_CACHE_LIMIT_MB] =
                StreamPlaybackCache.sanitizeLimitMb(limitMb)
        }
    }

    val navBarStyleFlow: Flow<String> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.NAV_BAR_STYLE] ?: NavBarStyle.DEFAULT
            }

    suspend fun setNavBarStyle(style: String) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.NAV_BAR_STYLE] = style }
    }

    val navBarCompactModeFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.NAV_BAR_COMPACT_MODE] ?: false
            }

    suspend fun setNavBarCompactMode(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.NAV_BAR_COMPACT_MODE] = enabled
        }
    }

    val libraryNavigationModeFlow: Flow<String> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.LIBRARY_NAVIGATION_MODE]
                        ?: LibraryNavigationMode.TAB_ROW
            }

    suspend fun setLibraryNavigationMode(mode: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LIBRARY_NAVIGATION_MODE] = mode
        }
    }

    val carouselStyleFlow: Flow<String> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.CAROUSEL_STYLE] ?: CarouselStyle.NO_PEEK
            }

    suspend fun setCarouselStyle(style: String) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.CAROUSEL_STYLE] = style }
    }

    val launchTabFlow: Flow<String> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.LAUNCH_TAB] ?: LaunchTab.HOME
            }

    suspend fun setLaunchTab(tab: String) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.LAUNCH_TAB] = tab }
    }

    /** The main tab (Home/Search/Library) that was last open. Never holds LAST_OPENED. */
    val lastOpenedTabFlow: Flow<String> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.LAST_OPENED_TAB] ?: LaunchTab.HOME
            }

    suspend fun setLastOpenedTab(tab: String) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.LAST_OPENED_TAB] = tab }
    }

    suspend fun setKeepPlayingInBackground(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.KEEP_PLAYING_IN_BACKGROUND] = enabled
        }
    }

    suspend fun setAllowAutomationApps(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ALLOW_AUTOMATION_APPS] = enabled
        }
    }

    suspend fun setRestoreLastPosition(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.RESTORE_LAST_POSITION] = enabled
        }
    }

    suspend fun setAppUpdateNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.APP_UPDATE_NOTIFICATIONS_ENABLED] = enabled
        }
    }

    suspend fun setCheckUpdatesOnStartup(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.CHECK_UPDATES_ON_STARTUP] = enabled
        }
    }

    suspend fun setLastSeenAppVersion(version: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_SEEN_APP_VERSION] = version
        }
    }

    suspend fun setIncludePrereleases(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.INCLUDE_PRERELEASES] = enabled
        }
    }

    suspend fun setAllowInsecureConnections(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ALLOW_INSECURE_CONNECTIONS] = enabled
        }
    }

    suspend fun setIndexerNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.INDEXER_NOTIFICATIONS_ENABLED] = enabled
        }
    }

    suspend fun setLastNotifiedUpdateVersion(version: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_NOTIFIED_UPDATE_VERSION] = version
        }
    }

    suspend fun setDismissedUpdateVersion(version: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DISMISSED_UPDATE_VERSION] = version
        }
    }

    suspend fun setAutoBackupEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTO_BACKUP_ENABLED] = enabled
        }
    }

    suspend fun setAutoBackupIntervalHours(hours: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTO_BACKUP_INTERVAL_HOURS] = hours
        }
    }

    suspend fun setAutoBackupLastRunMs(timestampMs: Long) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTO_BACKUP_LAST_RUN_MS] = timestampMs
        }
    }

    suspend fun setAutoBackupNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTO_BACKUP_NOTIFICATIONS_ENABLED] = enabled
        }
    }

    suspend fun setDataStorageRoot(path: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DATA_STORAGE_ROOT] = path
        }
    }

    suspend fun setDataStorageTreeUri(treeUri: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DATA_STORAGE_TREE_URI] = treeUri
        }
    }

    val installedDictionariesFlow: Flow<Map<String, Int>> =
        dataStore.data.map { preferences ->
            val raw = preferences[PreferencesKeys.INSTALLED_DICTIONARIES_JSON]
                ?: return@map emptyMap()
            runCatching { json.decodeFromString<Map<String, Int>>(raw) }
                .getOrDefault(emptyMap())
        }.distinctUntilChanged()

    suspend fun setInstalledDictionaryVersion(packId: String, version: Int) {
        dataStore.edit { preferences ->
            val current = readInstalledDictionaries(preferences)
            preferences[PreferencesKeys.INSTALLED_DICTIONARIES_JSON] =
                json.encodeToString(current + (packId to version))
        }
    }

    suspend fun removeInstalledDictionaryVersion(packId: String) {
        dataStore.edit { preferences ->
            val current = readInstalledDictionaries(preferences)
            preferences[PreferencesKeys.INSTALLED_DICTIONARIES_JSON] =
                json.encodeToString(current - packId)
        }
    }

    private fun readInstalledDictionaries(
        preferences: Preferences
    ): Map<String, Int> {
        val raw = preferences[PreferencesKeys.INSTALLED_DICTIONARIES_JSON] ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, Int>>(raw) }
            .getOrDefault(emptyMap())
    }

    suspend fun setResumeAfterCall(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.RESUME_AFTER_CALL] = enabled
        }
    }

    suspend fun setResumeOnStart(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.RESUME_ON_START] = enabled
        }
    }

    suspend fun setResumeOnReopen(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.RESUME_ON_REOPEN] = enabled
        }
    }

    suspend fun setIgnoreShortFocusLoss(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IGNORE_SHORT_FOCUS_LOSS] = enabled
        }
    }

    suspend fun setPauseInCall(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PAUSE_IN_CALL] = enabled
        }
    }

    suspend fun setResumeOnFocusGain(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.RESUME_ON_FOCUS_GAIN] = enabled
        }
    }

    suspend fun setDuckVolume(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DUCK_VOLUME] = enabled
        }
    }

    suspend fun setRespectPermanentFocusLoss(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.RESPECT_PERMANENT_FOCUS_LOSS] = enabled
        }
    }

    suspend fun setQueueAwareNext(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.QUEUE_AWARE_NEXT] = enabled
        }
    }

    suspend fun setAudioVisualizerEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUDIO_VISUALIZER_ENABLED] = enabled
        }
    }

    suspend fun setSeekbarStyle(style: SeekbarStyle) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SEEKBAR_STYLE] = style.storageValue
        }
    }

    suspend fun setKeepScreenAwakeWhilePlaying(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.KEEP_SCREEN_AWAKE_WHILE_PLAYING] = enabled
        }
    }

    suspend fun setResumeOnHeadsetReconnect(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.RESUME_ON_HEADSET_RECONNECT] = enabled
        }
    }

    suspend fun setDelayAllFullPlayerContent(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_DELAY_ALL] = enabled

            preferences[PreferencesKeys.FULL_PLAYER_DELAY_ALBUM] = enabled
            preferences[PreferencesKeys.FULL_PLAYER_DELAY_METADATA] = enabled
            preferences[PreferencesKeys.FULL_PLAYER_DELAY_PROGRESS] = enabled
            preferences[PreferencesKeys.FULL_PLAYER_DELAY_CONTROLS] = enabled
        }
    }

    suspend fun setDelayAlbumCarousel(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_DELAY_ALBUM] = enabled
        }
    }

    suspend fun setDelaySongMetadata(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_DELAY_METADATA] = enabled
        }
    }

    suspend fun setDelayProgressBar(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_DELAY_PROGRESS] = enabled
        }
    }

    suspend fun setDelayControls(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_DELAY_CONTROLS] = enabled
        }
    }

    suspend fun setFullPlayerPlaceholders(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_PLACEHOLDERS] = enabled
            if (!enabled) {
                preferences[PreferencesKeys.FULL_PLAYER_PLACEHOLDER_TRANSPARENT] = false
            }
        }
    }

    suspend fun setTransparentPlaceholders(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_PLACEHOLDER_TRANSPARENT] = enabled
        }
    }

    suspend fun setFullPlayerPlaceholdersOnClose(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_PLACEHOLDERS_ON_CLOSE] = enabled
        }
    }

    suspend fun setFullPlayerSwitchOnDragRelease(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_SWITCH_ON_DRAG_RELEASE] = enabled
        }
    }

    suspend fun setFullPlayerAppearThreshold(thresholdPercent: Int) {
        val coercedValue = thresholdPercent.coerceIn(0, 100)
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_DELAY_THRESHOLD] = coercedValue
        }
    }

    suspend fun setFullPlayerCloseThreshold(thresholdPercent: Int) {
        val coercedValue = thresholdPercent.coerceIn(0, 100)
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_CLOSE_THRESHOLD] = coercedValue
        }
    }

    suspend fun clearDeprecatedPlayerSheetPreference() {
        dataStore.edit { preferences ->
            preferences.remove(PreferencesKeys.USE_PLAYER_SHEET_V2)
        }
    }

    val useAnimatedLyricsFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.USE_ANIMATED_LYRICS] ?: false
        }

    suspend fun setUseAnimatedLyrics(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.USE_ANIMATED_LYRICS] = enabled
        }
    }

    val animatedLyricsBlurEnabledFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.ANIMATED_LYRICS_BLUR_ENABLED] ?: true
        }

    suspend fun setAnimatedLyricsBlurEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ANIMATED_LYRICS_BLUR_ENABLED] = enabled
        }
    }

    val animatedLyricsBlurStrengthFlow: Flow<Float> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.ANIMATED_LYRICS_BLUR_STRENGTH] ?: 2.5f
        }

    suspend fun setAnimatedLyricsBlurStrength(strength: Float) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ANIMATED_LYRICS_BLUR_STRENGTH] = strength
        }
    }

    val libraryTabsOrderFlow: Flow<String?> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.LIBRARY_TABS_ORDER]
        }

    suspend fun saveLibraryTabsOrder(order: String) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.LIBRARY_TABS_ORDER] = order }
    }

    suspend fun resetLibraryTabsOrder() {
        dataStore.edit { preferences ->
            preferences.remove(PreferencesKeys.LIBRARY_TABS_ORDER)
            preferences.remove(PreferencesKeys.LIBRARY_TABS_HIDDEN)
        }
    }

    /**
     * One-shot backfill for orders saved before FOLDERS / GENRES existed, plus the
     * one-time move from the old hidden-set model: the stored order is now the
     * list of *visible* tabs, so keys the user had hidden are dropped from it.
     *
     * Must never run more than once: re-adding FOLDERS on every launch would
     * undo a user who deliberately hid that tab.
     */
    suspend fun migrateTabOrder() {
        dataStore.edit { preferences ->
            if (preferences[PreferencesKeys.LIBRARY_TABS_FOLDERS_MIGRATED] == true) return@edit
            preferences[PreferencesKeys.LIBRARY_TABS_FOLDERS_MIGRATED] = true

            val hiddenJson = preferences[PreferencesKeys.LIBRARY_TABS_HIDDEN]
            val hiddenKeys = hiddenJson?.let {
                runCatching { json.decodeFromString<Set<String>>(it) }.getOrNull()
            } ?: emptySet()
            if (hiddenKeys.isNotEmpty()) {
                preferences.remove(PreferencesKeys.LIBRARY_TABS_HIDDEN)
            }

            val orderJson = preferences[PreferencesKeys.LIBRARY_TABS_ORDER] ?: return@edit
            val order = runCatching {
                json.decodeFromString<MutableList<String>>(orderJson)
            }.getOrNull() ?: return@edit // Abort on malformed data; don't overwrite user data.

            order.removeAll(hiddenKeys)
            if (!order.contains("FOLDERS")) {
                val likedIndex = order.indexOf("LIKED")
                if (likedIndex != -1) {
                    order.add(likedIndex + 1, "FOLDERS")
                } else {
                    order.add("FOLDERS")
                }
            }
            val genresIndex = order.indexOf("GENRES")
            val likedIndex = order.indexOf("LIKED")
            if (genresIndex == -1) {
                if (likedIndex != -1) {
                    order.add(likedIndex, "GENRES")
                } else {
                    order.add("GENRES")
                }
            } else if (likedIndex != -1 && genresIndex > likedIndex) {
                order.removeAt(genresIndex)
                order.add(order.indexOf("LIKED"), "GENRES")
            }
            preferences[PreferencesKeys.LIBRARY_TABS_ORDER] = json.encodeToString(order)
        }
    }

    val isFolderFilterActiveFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.IS_FOLDER_FILTER_ACTIVE] ?: false
            }

    suspend fun setFolderFilterActive(isActive: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_FOLDER_FILTER_ACTIVE] = isActive
        }
    }

    val isFoldersPlaylistViewFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.IS_FOLDERS_PLAYLIST_VIEW] ?: false
        }

    val hideLocalMediaFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.HIDE_LOCAL_MEDIA] ?: false
        }.distinctUntilChanged()

    val foldersSourceFlow: Flow<FolderSource> = dataStore.data
        .map { preferences ->
            FolderSource.fromStorageKey(preferences[PreferencesKeys.FOLDERS_SOURCE])
        }

    val navidromeSelectedMusicFolderIdsFlow: Flow<Set<String>> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.NAVIDROME_SELECTED_MUSIC_FOLDER_IDS].orEmpty()
        }
        .distinctUntilChanged()

    val jellyfinSelectedLibraryIdsFlow: Flow<Set<String>> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.JELLYFIN_SELECTED_LIBRARY_IDS].orEmpty()
        }
        .distinctUntilChanged()

    val jellyfinSyncFavoritesFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.JELLYFIN_SYNC_FAVORITES] ?: false
        }
        .distinctUntilChanged()

    /** Saving the play queue to the Navidrome server is off until the user turns it on. */
    val navidromeSyncPlayQueueFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.NAVIDROME_SYNC_PLAY_QUEUE] ?: false
        }
        .distinctUntilChanged()

    val folderBackGestureNavigationFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.FOLDER_BACK_GESTURE_NAVIGATION] ?: true
        }

    val useSmoothCornersFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.USE_SMOOTH_CORNERS] ?: false
        }

    suspend fun setUseSmoothCorners(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.USE_SMOOTH_CORNERS] = enabled
        }
    }

    suspend fun setFoldersPlaylistView(isPlaylistView: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_FOLDERS_PLAYLIST_VIEW] = isPlaylistView
        }
    }

    suspend fun setHideLocalMedia(hide: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.HIDE_LOCAL_MEDIA] = hide
        }
    }

    suspend fun setFoldersSource(source: FolderSource) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FOLDERS_SOURCE] = source.storageKey
        }
    }

    suspend fun setNavidromeSelectedMusicFolderIds(folderIds: Set<String>) {
        dataStore.edit { preferences ->
            if (folderIds.isEmpty()) {
                preferences.remove(PreferencesKeys.NAVIDROME_SELECTED_MUSIC_FOLDER_IDS)
            } else {
                preferences[PreferencesKeys.NAVIDROME_SELECTED_MUSIC_FOLDER_IDS] = folderIds
            }
        }
    }

    suspend fun clearNavidromeSelectedMusicFolderIds() {
        dataStore.edit { preferences ->
            preferences.remove(PreferencesKeys.NAVIDROME_SELECTED_MUSIC_FOLDER_IDS)
        }
    }

    suspend fun setJellyfinSelectedLibraryIds(libraryIds: Set<String>) {
        dataStore.edit { preferences ->
            if (libraryIds.isEmpty()) {
                preferences.remove(PreferencesKeys.JELLYFIN_SELECTED_LIBRARY_IDS)
            } else {
                preferences[PreferencesKeys.JELLYFIN_SELECTED_LIBRARY_IDS] = libraryIds
            }
        }
    }

    suspend fun clearJellyfinSelectedLibraryIds() {
        dataStore.edit { preferences ->
            preferences.remove(PreferencesKeys.JELLYFIN_SELECTED_LIBRARY_IDS)
        }
    }

    suspend fun setJellyfinSyncFavorites(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.JELLYFIN_SYNC_FAVORITES] = enabled
        }
    }

    suspend fun setNavidromeSyncPlayQueue(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.NAVIDROME_SYNC_PLAY_QUEUE] = enabled
        }
    }

    suspend fun clearJellyfinSyncFavorites() {
        dataStore.edit { preferences ->
            preferences.remove(PreferencesKeys.JELLYFIN_SYNC_FAVORITES)
        }
    }

    suspend fun setFolderBackGestureNavigation(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FOLDER_BACK_GESTURE_NAVIGATION] = enabled
        }
    }

    /**
     * Album art quality for player view.
     * Controls the maximum resolution for album artwork displayed in the full player.
     * Thumbnails in lists always use low resolution (256px) for optimal performance.
     */
    val albumArtQualityFlow: Flow<AlbumArtQuality> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.ALBUM_ART_QUALITY]
                ?.let {
                    try { AlbumArtQuality.valueOf(it) }
                    catch (e: Exception) { AlbumArtQuality.HIGH }
                }
                ?: AlbumArtQuality.HIGH
        }

    suspend fun setAlbumArtQuality(quality: AlbumArtQuality) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ALBUM_ART_QUALITY] = quality.name
        }
    }

    val albumArtCacheLimitMbFlow: Flow<Int> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.ALBUM_ART_CACHE_LIMIT_MB] ?: DEFAULT_ALBUM_ART_CACHE_LIMIT_MB
        }

    suspend fun setAlbumArtCacheLimitMb(limitMb: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ALBUM_ART_CACHE_LIMIT_MB] = limitMb.coerceIn(50, 1500)
        }
    }

    /**
     * Whether tapping the background area of the player sheet closes it.
     * Default is false to avoid accidental dismissals while interacting with the full player.
     */
    val tapBackgroundClosesPlayerFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.TAP_BACKGROUND_CLOSES_PLAYER] ?: false
        }

    suspend fun setTapBackgroundClosesPlayer(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.TAP_BACKGROUND_CLOSES_PLAYER] = enabled
        }
    }

    val miniPlayerSwipeToSkipFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.MINI_PLAYER_SWIPE_TO_SKIP] ?: false
        }

    suspend fun setMiniPlayerSwipeToSkip(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.MINI_PLAYER_SWIPE_TO_SKIP] = enabled
        }
    }

    /**
     * What previous does partway through a song. Applies to the app's own controls and to the
     * session (notification, lock screen, headset keys, Android Auto, widget). Restarts by default.
     */
    val previousButtonBehaviorFlow: Flow<PreviousButtonBehavior> =
        dataStore.data.map { preferences ->
            PreviousButtonBehavior.fromStorageKey(preferences[PreferencesKeys.PREVIOUS_BUTTON_BEHAVIOR])
        }.distinctUntilChanged()

    suspend fun setPreviousButtonBehavior(behavior: PreviousButtonBehavior) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PREVIOUS_BUTTON_BEHAVIOR] = behavior.storageKey
        }
    }

    val swipeToQueueActionFlow: Flow<SwipeToQueueAction> =
        dataStore.data.map { preferences ->
            SwipeToQueueAction.fromStorageKey(preferences[PreferencesKeys.SWIPE_TO_QUEUE_ACTION])
        }.distinctUntilChanged()

    suspend fun setSwipeToQueueAction(action: SwipeToQueueAction) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SWIPE_TO_QUEUE_ACTION] = action.storageKey
        }
    }

    val hapticsEnabledFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.HAPTICS_ENABLED] ?: true
        }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.HAPTICS_ENABLED] = enabled
        }
    }

    suspend fun clearPreferencesByKeys(keyNames: Set<String>) {
        if (keyNames.isEmpty()) return
        dataStore.edit { preferences ->
            preferences.asMap().keys
                .filter { key -> key.name in keyNames && key.name !in backupExcludedKeyNames }
                .forEach { key ->
                    @Suppress("UNCHECKED_CAST")
                    preferences.remove(key as Preferences.Key<Any>)
                }
        }
    }

    suspend fun clearPreferencesExceptKeys(excludedKeyNames: Set<String>) {
        val protectedKeyNames = excludedKeyNames + backupExcludedKeyNames
        dataStore.edit { preferences ->
            preferences.asMap().keys
                .filterNot { key -> key.name in protectedKeyNames }
                .forEach { key ->
                    @Suppress("UNCHECKED_CAST")
                    preferences.remove(key as Preferences.Key<Any>)
                }
        }
    }

    suspend fun exportPreferencesForBackup(): List<PreferenceBackupEntry> {
        val snapshot = dataStore.data.first().asMap()
        return snapshot.mapNotNull { (key, value) ->
            val keyName = key.name
            if (keyName in backupExcludedKeyNames) {
                return@mapNotNull null
            }
            when (value) {
                is String -> PreferenceBackupEntry(
                    key = keyName,
                    type = "string",
                    stringValue = value
                )
                is Int -> PreferenceBackupEntry(
                    key = keyName,
                    type = "int",
                    intValue = value
                )
                is Long -> PreferenceBackupEntry(
                    key = keyName,
                    type = "long",
                    longValue = value
                )
                is Boolean -> PreferenceBackupEntry(
                    key = keyName,
                    type = "boolean",
                    booleanValue = value
                )
                is Float -> PreferenceBackupEntry(
                    key = keyName,
                    type = "float",
                    floatValue = value
                )
                is Double -> PreferenceBackupEntry(
                    key = keyName,
                    type = "double",
                    doubleValue = value
                )
                is Set<*> -> {
                    val stringSet = value.filterIsInstance<String>().toSet()
                    PreferenceBackupEntry(
                        key = keyName,
                        type = "string_set",
                        stringSetValue = stringSet
                    )
                }
                else -> null
            }
        }
    }

    suspend fun importPreferencesFromBackup(
        entries: List<PreferenceBackupEntry>,
        clearExisting: Boolean = true
    ) {
        dataStore.edit { preferences ->
            if (clearExisting) {
                preferences.asMap().keys
                    .filterNot { key -> key.name in backupExcludedKeyNames }
                    .forEach { key ->
                        @Suppress("UNCHECKED_CAST")
                        preferences.remove(key as Preferences.Key<Any>)
                    }
            }

            var folderRulesRestored = false
            entries.forEach { entry ->
                if (entry.key in backupExcludedKeyNames) {
                    return@forEach
                }
                if (entry.key == PreferencesKeys.ALLOWED_DIRECTORIES.name ||
                    entry.key == PreferencesKeys.BLOCKED_DIRECTORIES.name ||
                    entry.key == PreferencesKeys.FOLDER_FILTER_MODE.name
                ) {
                    folderRulesRestored = true
                }
                when (entry.type) {
                    "string" -> {
                        val value = entry.stringValue ?: return@forEach
                        preferences[stringPreferencesKey(entry.key)] = value
                    }
                    "int" -> {
                        val value = entry.intValue
                            ?: entry.doubleValue?.toInt()
                            ?: entry.longValue?.toInt()
                            ?: return@forEach
                        preferences[intPreferencesKey(entry.key)] = value
                    }
                    "long" -> {
                        val value = entry.longValue
                            ?: entry.doubleValue?.toLong()
                            ?: entry.intValue?.toLong()
                            ?: return@forEach
                        preferences[longPreferencesKey(entry.key)] = value
                    }
                    "boolean" -> {
                        val value = entry.booleanValue ?: return@forEach
                        preferences[booleanPreferencesKey(entry.key)] = value
                    }
                    "float" -> {
                        val value = entry.floatValue
                            ?: entry.doubleValue?.toFloat()
                            ?: return@forEach
                        preferences[androidx.datastore.preferences.core.floatPreferencesKey(entry.key)] = value
                    }
                    "double" -> {
                        val value = entry.doubleValue
                            ?: entry.floatValue?.toDouble()
                            ?: return@forEach
                        preferences[androidx.datastore.preferences.core.doublePreferencesKey(entry.key)] = value
                    }
                    "string_set" -> {
                        val value = entry.stringSetValue ?: return@forEach
                        preferences[stringSetPreferencesKey(entry.key)] = value
                    }
                }
            }
            if (folderRulesRestored) {
                preferences[PreferencesKeys.LAST_SYNC_TIMESTAMP] = 0L
                val currentVersion = preferences[PreferencesKeys.DIRECTORY_RULES_VERSION] ?: 0
                preferences[PreferencesKeys.DIRECTORY_RULES_VERSION] = currentVersion + 1
            }
        }
    }

    val collagePatternFlow: Flow<CollagePattern> =
        dataStore.data.map { preferences ->
            CollagePattern.fromStorageKey(preferences[PreferencesKeys.COLLAGE_PATTERN])
        }

    suspend fun setCollagePattern(pattern: CollagePattern) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.COLLAGE_PATTERN] = pattern.storageKey
        }
    }

    val collageAutoRotateFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.COLLAGE_AUTO_ROTATE] ?: false
        }

    suspend fun setCollageAutoRotate(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.COLLAGE_AUTO_ROTATE] = enabled
        }
    }

    val lastPlaylistIdFlow: Flow<String?> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.LAST_PLAYLIST_ID]?.takeIf { it.isNotBlank() }
        }

    val lastPlaylistNameFlow: Flow<String?> =
        dataStore.data.map { it[PreferencesKeys.LAST_PLAYLIST_NAME] }

    suspend fun setLastPlaylist(playlistId: String, playlistName: String) {
        dataStore.edit {
            it[PreferencesKeys.LAST_PLAYLIST_ID] = playlistId
            it[PreferencesKeys.LAST_PLAYLIST_NAME] = playlistName
        }
    }

    suspend fun clearLastPlaylist() {
        dataStore.edit {
            it.remove(PreferencesKeys.LAST_PLAYLIST_ID)
            it.remove(PreferencesKeys.LAST_PLAYLIST_NAME)
        }
    }
}
