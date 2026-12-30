@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.startune.music.presentation.screens

import androidx.compose.material.icons.rounded.Storage
import com.startune.music.presentation.navigation.navigateSafely
import com.startune.music.presentation.settings.icons.AppIconSelectorItem
import com.startune.music.presentation.components.BackupModuleSelectionDialog
import com.startune.music.presentation.components.PlaybackPitchControls
import com.startune.music.presentation.components.PlaybackSpeedControls
import com.startune.music.utils.AppFolders
import com.startune.music.utils.folderArtworkPermissions
import com.startune.music.utils.BatteryOptimization
import com.startune.music.utils.CrashHandler
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.Date
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.rotate

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.text.format.Formatter
import android.content.Intent
import android.widget.Toast
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.PermissionStatus
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavController
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import com.startune.music.R
import com.startune.music.data.backup.model.BackupHistoryEntry
import com.startune.music.data.backup.model.BackupOperationType
import com.startune.music.data.backup.model.BackupSection
import com.startune.music.data.backup.model.BackupTransferProgressUpdate
import com.startune.music.data.backup.model.ModuleRestoreDetail
import com.startune.music.data.backup.model.RestorePlan
import com.startune.music.data.model.AudioOutputMode
import com.startune.music.data.preferences.AppLanguage
import com.startune.music.data.preferences.AppThemeMode
import com.startune.music.data.preferences.ColorSchemeIds
import com.startune.music.data.preferences.CollagePattern
import com.startune.music.data.preferences.CarouselStyle
import com.startune.music.data.preferences.PreviousButtonBehavior
import com.startune.music.data.preferences.SwipeToQueueAction
import com.startune.music.data.preferences.LaunchTab
import com.startune.music.data.preferences.LibraryNavigationMode
import com.startune.music.data.preferences.NavBarStyle
import com.startune.music.data.preferences.PlayerToolbarButton
import com.startune.music.data.preferences.SeekbarStyle
import com.startune.music.presentation.components.player.seekbar.SeekbarStyleViewModel
import com.startune.music.presentation.components.ReorderEntry
import com.startune.music.presentation.components.ReorderVisibilityLabels
import com.startune.music.presentation.components.ReorderVisibilitySheet
import com.startune.music.presentation.components.player.iconRes
import com.startune.music.presentation.components.player.labelRes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import com.startune.music.data.preferences.ThemePreference
import com.startune.music.data.model.Song
import com.startune.music.data.model.LyricsSourcePreference
import com.startune.music.data.preferences.LyricsWordHighlightStyle
import com.startune.music.data.preferences.MAX_LYRICS_FONT_SIZE_SP
import com.startune.music.data.preferences.MIN_LYRICS_FONT_SIZE_SP
import com.startune.music.presentation.components.CollapsibleCommonTopBar
import com.startune.music.presentation.components.ExpressiveScrollBar
import com.startune.music.presentation.components.ExpressiveTopBarContent
import com.startune.music.presentation.components.MiniPlayerHeight
import com.startune.music.presentation.model.SettingsCategory
import com.startune.music.presentation.navigation.Screen
import com.startune.music.presentation.settings.search.settingHighlight
import com.startune.music.presentation.viewmodel.LyricsRefreshProgress
import com.startune.music.presentation.viewmodel.M3uSyncViewModel
import com.startune.music.presentation.viewmodel.PlayerViewModel
import com.startune.music.presentation.viewmodel.DeviceCapabilitiesViewModel
import com.startune.music.presentation.viewmodel.SettingsViewModel
import com.startune.music.ui.theme.BuiltInColorSchemes
import com.startune.music.ui.theme.RoundedSans
import com.startune.music.presentation.components.rememberModalSheetState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalPermissionsApi::class)
@Composable
fun SettingsCategoryScreen(
    categoryId: String,
    highlightKey: String? = null,
    navController: NavController,
    playerViewModel: PlayerViewModel,
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    deviceCapabilitiesViewModel: DeviceCapabilitiesViewModel = hiltViewModel(),
    colorSchemeViewModel: com.startune.music.presentation.viewmodel.ColorSchemeViewModel = hiltViewModel(),
    m3uSyncViewModel: M3uSyncViewModel = hiltViewModel(),
    statsViewModel: com.startune.music.presentation.viewmodel.StatsViewModel = hiltViewModel(),
    seekbarStyleViewModel: SeekbarStyleViewModel = hiltViewModel(),
    onBackClick: () -> Unit
) {
    val category = SettingsCategory.fromId(categoryId) ?: return
    val context = LocalContext.current
    
    val uiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val playbackSpeed by settingsViewModel.playbackSpeed.collectAsStateWithLifecycle()
    val playbackPitch by settingsViewModel.playbackPitch.collectAsStateWithLifecycle()
    val isSyncing by settingsViewModel.isSyncing.collectAsStateWithLifecycle()
    val syncProgress by settingsViewModel.syncProgress.collectAsStateWithLifecycle()
    val dataTransferProgress by settingsViewModel.dataTransferProgress.collectAsStateWithLifecycle()
    val m3uSyncState by m3uSyncViewModel.state.collectAsStateWithLifecycle()
    val paletteRegenerateTargets by playerViewModel.paletteRegenerationTargets.collectAsStateWithLifecycle()
    val seekbarStyle by seekbarStyleViewModel.seekbarStyle.collectAsStateWithLifecycle()

    var refreshRequested by remember { mutableStateOf(false) }
    var syncRequestObservedRunning by remember { mutableStateOf(false) }
    var syncIndicatorLabel by remember { mutableStateOf<String?>(null) }
    var showClearLyricsDialog by remember { mutableStateOf(false) }
    var showRebuildDatabaseWarning by remember { mutableStateOf(false) }
    var showRegenerateStatsDialog by remember { mutableStateOf(false) }
    var showClearListeningHistoryDialog by remember { mutableStateOf(false) }
    var showClearSearchHistoryDialog by remember { mutableStateOf(false) }
    var showRegenerateAllPalettesDialog by remember { mutableStateOf(false) }
    var showExportDataDialog by remember { mutableStateOf(false) }
    var showImportFlow by remember { mutableStateOf(false) }
    var exportSections by remember { mutableStateOf(BackupSection.defaultSelection) }
    var importFileUri by remember { mutableStateOf<Uri?>(null) }
    var showExportEncryptionDialog by remember { mutableStateOf(false) }
    var exportPassphrase by remember { mutableStateOf<String?>(null) }
    var lyricsFontSizeDraft by remember(uiState.lyricsFontSizeSp) {
        mutableStateOf(uiState.lyricsFontSizeSp)
    }

    var minSongDurationDraft by remember(uiState.minSongDuration) {
        mutableStateOf(uiState.minSongDuration.toFloat())
    }
    var minTracksPerAlbumDraft by remember(uiState.minTracksPerAlbum) {
        mutableStateOf(uiState.minTracksPerAlbum.toFloat())
    }
    var minTracksPerArtistDraft by remember(uiState.minTracksPerArtist) {
        mutableStateOf(uiState.minTracksPerArtist.toFloat())
    }
    var albumArtCacheLimitDraft by remember(uiState.albumArtCacheLimitMb) {
        mutableStateOf(uiState.albumArtCacheLimitMb.toFloat())
    }

    // Reading a cover image next to an audio file needs READ_MEDIA_IMAGES on API 33+;
    // READ_MEDIA_AUDIO covers audio files only. Older Android versions use the storage
    // permission also requested during setup; it may have been revoked since then.
    //
    // Request selected-photo access alongside full access on Android 14+. Without it Android's
    // compatibility mode reports a temporary full grant even when only selected photos are
    // readable. Folder discovery needs full access, so a partial grant leaves the setting off.
    val folderArtRefreshingMessage = stringResource(R.string.setcat_folder_album_art_refreshing)
    val folderArtPermissionMessage =
        stringResource(R.string.setcat_folder_album_art_permission_required)
    val enableFolderAlbumArt: () -> Unit = {
        settingsViewModel.setUseFolderAlbumArt(true)
        Toast.makeText(context, folderArtRefreshingMessage, Toast.LENGTH_SHORT).show()
    }
    val folderArtPermissions = remember {
        folderArtworkPermissions(Build.VERSION.SDK_INT)
    }
    val imagesPermissionState = rememberMultiplePermissionsState(folderArtPermissions) { grants ->
        if (grants[folderArtPermissions.first()] == true) {
            enableFolderAlbumArt()
        } else {
            Toast.makeText(context, folderArtPermissionMessage, Toast.LENGTH_LONG).show()
        }
    }
    // Shown as off when the permission is gone even though the preference is still true: the
    // feature genuinely is not working in that state, and tapping it re-requests access.
    val hasImagesPermission = imagesPermissionState.permissions.any {
        it.permission == folderArtPermissions.first() && it.status is PermissionStatus.Granted
    }
    val onFolderAlbumArtToggled: (Boolean) -> Unit = { enabled ->
        when {
            !enabled -> settingsViewModel.setUseFolderAlbumArt(false)
            hasImagesPermission -> enableFolderAlbumArt()
            else -> imagesPermissionState.launchMultiplePermissionRequest()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            settingsViewModel.exportAppData(uri, exportSections, exportPassphrase)
        }
        exportPassphrase = null
    }

    val importFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            importFileUri = uri
            settingsViewModel.inspectBackupFile(uri)
        }
    }

    val m3uFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) m3uSyncViewModel.selectFolder(uri)
    }

    val dataStorageFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            settingsViewModel.setDataStorageFolder(uri)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(settingsViewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            settingsViewModel.dataTransferEvents.collectLatest { message ->
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(m3uSyncViewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            m3uSyncViewModel.messages.collectLatest { message ->
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    LaunchedEffect(isSyncing, refreshRequested) {
        if (!refreshRequested) return@LaunchedEffect

        if (isSyncing) {
            syncRequestObservedRunning = true
        } else if (syncRequestObservedRunning) {
            Toast.makeText(context, context.getString(R.string.toast_library_sync_finished), Toast.LENGTH_SHORT).show()
            refreshRequested = false
            syncRequestObservedRunning = false
            syncIndicatorLabel = null
        }
    }

    var showPaletteRegenerateSheet by remember { mutableStateOf(false) }
    var isPaletteRegenerateRunning by remember { mutableStateOf(false) }
    var isPaletteBulkRegenerateRunning by remember { mutableStateOf(false) }
    var paletteBulkCompletedCount by remember { mutableStateOf(0) }
    var paletteBulkTotalCount by remember { mutableStateOf(0) }
    var paletteSongSearchQuery by remember { mutableStateOf("") }
    val paletteRegenerateSheetState = rememberModalSheetState(skipPartiallyExpanded = true)
    val isAnyPaletteRegenerateRunning = isPaletteRegenerateRunning || isPaletteBulkRegenerateRunning
    val filteredPaletteSongs = remember(paletteRegenerateTargets, paletteSongSearchQuery) {
        val query = paletteSongSearchQuery.trim()
        if (query.isBlank()) {
            paletteRegenerateTargets
        } else {
            paletteRegenerateTargets.filter { song ->
                song.title.contains(query, ignoreCase = true) ||
                    song.displayArtist.contains(query, ignoreCase = true) ||
                    song.album.contains(query, ignoreCase = true)
            }
        }.toImmutableList()
    }

    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val lazyListState = rememberLazyListState()
    
    val categoryTitle = stringResource(category.titleRes)
    val isLongTitle = categoryTitle.length > 13
    
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val minTopBarHeight = 64.dp + statusBarHeight
    val maxTopBarHeight = if (isLongTitle) 200.dp else 180.dp

    val minTopBarHeightPx = with(density) { minTopBarHeight.toPx() }
    val maxTopBarHeightPx = with(density) { maxTopBarHeight.toPx() }
    
    val titleMaxLines = if (isLongTitle) 2 else 1

    val topBarHeight = remember(maxTopBarHeightPx) { Animatable(maxTopBarHeightPx) }
    var collapseFraction by remember { mutableStateOf(0f) }

    LaunchedEffect(topBarHeight.value, maxTopBarHeightPx) {
        collapseFraction =
                1f -
                        ((topBarHeight.value - minTopBarHeightPx) /
                                        (maxTopBarHeightPx - minTopBarHeightPx))
                                .coerceIn(0f, 1f)
    }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                val isScrollingDown = delta < 0

                if (!isScrollingDown &&
                                (lazyListState.firstVisibleItemIndex > 0 ||
                                        lazyListState.firstVisibleItemScrollOffset > 0)
                ) {
                    return Offset.Zero
                }

                val previousHeight = topBarHeight.value
                val newHeight =
                        (previousHeight + delta).coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
                val consumed = newHeight - previousHeight

                if (consumed.roundToInt() != 0) {
                    coroutineScope.launch { topBarHeight.snapTo(newHeight) }
                }

                val canConsumeScroll = !(isScrollingDown && newHeight == minTopBarHeightPx)
                return if (canConsumeScroll) Offset(0f, consumed) else Offset.Zero
            }
        }
    }

    LaunchedEffect(lazyListState.isScrollInProgress) {
        if (!lazyListState.isScrollInProgress) {
            val shouldExpand = topBarHeight.value > (minTopBarHeightPx + maxTopBarHeightPx) / 2
            val canExpand =
                    lazyListState.firstVisibleItemIndex == 0 &&
                            lazyListState.firstVisibleItemScrollOffset == 0

            val targetValue =
                    if (shouldExpand && canExpand) maxTopBarHeightPx else minTopBarHeightPx

            if (topBarHeight.value != targetValue) {
                coroutineScope.launch {
                    topBarHeight.animateTo(targetValue, spring(stiffness = Spring.StiffnessMedium))
                }
            }
        }
    }

    Box(
        modifier =
            Modifier.nestedScroll(nestedScrollConnection).fillMaxSize()
    ) {
        val currentTopBarHeightDp = with(density) { topBarHeight.value.toDp() }
        
        LazyColumn(
            state = lazyListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = currentTopBarHeightDp + 8.dp,
                start = 16.dp,
                end = 16.dp,
                bottom = MiniPlayerHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp
            )
        ) {
            item {
               Column(
                    modifier = Modifier.background(Color.Transparent)
               ) {
                    when (category) {
                        SettingsCategory.LIBRARY -> {
                            SettingsSubsection(title = stringResource(R.string.setcat_library_structure)) {
                                SettingsItem(
                                    title = stringResource(R.string.setup_excluded_folders_title),
                                    subtitle = stringResource(R.string.setcat_excluded_directories_subtitle),
                                    leadingIcon = { Icon(Icons.Outlined.Folder, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { Icon(Icons.Rounded.ChevronRight, stringResource(R.string.cd_open), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    modifier = Modifier.settingHighlight("item_library_excluded_directories", highlightKey),
                                    onClick = {
                                        navController.navigateSafely(Screen.ManageFolders.route)
                                    }
                                )
                                SettingsItem(
                                    title = stringResource(R.string.setcat_artists_title),
                                    subtitle = stringResource(R.string.setcat_artists_subtitle),
                                    leadingIcon = { Icon(Icons.Outlined.Person, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { Icon(Icons.Rounded.ChevronRight, stringResource(R.string.cd_open), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    modifier = Modifier.settingHighlight("item_library_artists", highlightKey),
                                    onClick = { navController.navigateSafely(Screen.ArtistSettings.createRoute()) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_group_local_albums_by_title),
                                    subtitle = stringResource(R.string.setcat_group_local_albums_by_title_subtitle),
                                    checked = uiState.groupLocalAlbumsByTitle,
                                    onCheckedChange = settingsViewModel::setGroupLocalAlbumsByTitle,
                                    leadingIcon = { Icon(Icons.Outlined.Album, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_library_group_local_albums_by_title", highlightKey)
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_filtering)) {
                                SliderSettingsItem(
                                    label = stringResource(R.string.setcat_min_song_duration),
                                    value = minSongDurationDraft,
                                    valueRange = 0f..120000f,
                                    steps = 23,
                                    onValueChange = { minSongDurationDraft = it },
                                    onValueChangeFinished = {
                                        val selectedDuration = minSongDurationDraft.toInt()
                                        if (selectedDuration != uiState.minSongDuration) {
                                            settingsViewModel.setMinSongDuration(selectedDuration)
                                        }
                                    },
                                    valueText = { value -> "${(value / 1000).toInt()}s" },
                                    modifier = Modifier.settingHighlight("item_library_min_duration", highlightKey)
                                )
                                SliderSettingsItem(
                                    label = stringResource(R.string.setcat_min_tracks_per_album),
                                    value = minTracksPerAlbumDraft,
                                    valueRange = 1f..5f,
                                    steps = 3,
                                    onValueChange = { minTracksPerAlbumDraft = it },
                                    onValueChangeFinished = {
                                        val selectedTracks = minTracksPerAlbumDraft.toInt()
                                        if (selectedTracks != uiState.minTracksPerAlbum) {
                                            settingsViewModel.setMinTracksPerAlbum(selectedTracks)
                                        }
                                    },
                                    valueText = { value -> "${value.toInt()}" },
                                    modifier = Modifier.settingHighlight("item_library_min_tracks", highlightKey)
                                )
                                SliderSettingsItem(
                                    label = stringResource(R.string.setcat_min_tracks_per_artist),
                                    value = minTracksPerArtistDraft,
                                    valueRange = 1f..5f,
                                    steps = 3,
                                    onValueChange = { minTracksPerArtistDraft = it },
                                    onValueChangeFinished = {
                                        val selectedTracks = minTracksPerArtistDraft.roundToInt()
                                        if (selectedTracks != uiState.minTracksPerArtist) {
                                            settingsViewModel.setMinTracksPerArtist(selectedTracks)
                                        }
                                    },
                                    valueText = { value -> "${value.roundToInt()}" },
                                    modifier = Modifier.settingHighlight("item_library_min_artist_tracks", highlightKey)
                                )
                                SliderSettingsItem(
                                    label = stringResource(R.string.setcat_album_art_cache_limit),
                                    value = albumArtCacheLimitDraft,
                                    valueRange = 50f..1500f,
                                    steps = 28,
                                    onValueChange = { albumArtCacheLimitDraft = it },
                                    onValueChangeFinished = {
                                        val selectedLimit = albumArtCacheLimitDraft.toInt()
                                        if (selectedLimit != uiState.albumArtCacheLimitMb) {
                                            settingsViewModel.setAlbumArtCacheLimitMb(selectedLimit)
                                        }
                                    },
                                    valueText = { value -> "${value.toInt()} MB" },
                                    modifier = Modifier.settingHighlight("item_library_album_art_cache", highlightKey)
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_sync_scanning)) {
                                Box(modifier = Modifier.settingHighlight("item_library_refresh", highlightKey)) {
                                RefreshLibraryItem(
                                    isSyncing = isSyncing,
                                    syncProgress = syncProgress,
                                    activeOperationLabel = if (isSyncing) syncIndicatorLabel else null,
                                    onFullSync = {
                                        if (isSyncing) return@RefreshLibraryItem
                                        refreshRequested = true
                                        syncRequestObservedRunning = false
                                        syncIndicatorLabel = context.getString(R.string.setcat_sync_full_rescan_label)
                                        Toast.makeText(context, context.getString(R.string.toast_full_rescan_started), Toast.LENGTH_SHORT).show()
                                        settingsViewModel.fullSyncLibrary()
                                    },
                                    onRebuild = {
                                        if (isSyncing) return@RefreshLibraryItem
                                        showRebuildDatabaseWarning = true
                                    }
                                )
                                }
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_auto_scan_lrc_title),
                                    subtitle = stringResource(R.string.setcat_auto_scan_lrc_subtitle),
                                    checked = uiState.autoScanLrcFiles,
                                    onCheckedChange = { settingsViewModel.setAutoScanLrcFiles(it) },
                                    leadingIcon = { Icon(Icons.Outlined.Folder, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_library_auto_scan_lrc", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_auto_scan_on_launch_title),
                                    subtitle = stringResource(R.string.setcat_auto_scan_on_launch_subtitle),
                                    checked = uiState.autoScanOnLaunch,
                                    onCheckedChange = { settingsViewModel.setAutoScanOnLaunch(it) },
                                    leadingIcon = { Icon(Icons.Outlined.Folder, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_library_auto_scan_on_launch", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_folder_album_art_title),
                                    subtitle = stringResource(R.string.setcat_folder_album_art_subtitle),
                                    checked = uiState.useFolderAlbumArt && hasImagesPermission,
                                    onCheckedChange = onFolderAlbumArtToggled,
                                    leadingIcon = { Icon(Icons.Outlined.Image, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_library_folder_album_art", highlightKey)
                                )
                                SettingsItem(
                                    title = stringResource(R.string.setcat_find_duplicates_title),
                                    subtitle = stringResource(R.string.setcat_find_duplicates_subtitle),
                                    leadingIcon = { Icon(Icons.Outlined.Folder, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { Icon(Icons.Rounded.ChevronRight, stringResource(R.string.cd_open), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    modifier = Modifier.settingHighlight("item_library_find_duplicates", highlightKey),
                                    onClick = { navController.navigateSafely(Screen.Duplicates.createRoute()) }
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_m3u_sync_section)) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_m3u_sync_title),
                                    subtitle = if (m3uSyncState.enabled) {
                                        val folder = remember(m3uSyncState.treeUri) {
                                            m3uSyncState.treeUri
                                                ?.let(Uri::parse)
                                                ?.lastPathSegment
                                                ?.substringAfterLast(':')
                                                .orEmpty()
                                        }
                                        stringResource(
                                            R.string.setcat_m3u_sync_enabled_subtitle,
                                            folder.ifBlank { stringResource(R.string.setcat_m3u_sync_selected_folder) },
                                        )
                                    } else {
                                        stringResource(R.string.setcat_m3u_sync_disabled_subtitle)
                                    },
                                    checked = m3uSyncState.enabled,
                                    onCheckedChange = { enabled ->
                                        if (enabled) m3uFolderPicker.launch(null) else m3uSyncViewModel.disable()
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Outlined.Folder,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                        )
                                    },
                                    modifier = Modifier.settingHighlight("item_library_m3u_sync", highlightKey),
                                )
                                if (m3uSyncState.enabled) {
                                    SettingsItem(
                                        title = stringResource(R.string.setcat_m3u_sync_now_title),
                                        subtitle = when {
                                            m3uSyncState.error != null -> m3uSyncState.error.orEmpty()
                                            m3uSyncState.lastReport != null -> {
                                                val report = m3uSyncState.lastReport!!
                                                stringResource(
                                                    R.string.setcat_m3u_sync_result,
                                                    report.changed,
                                                    report.conflicts.size,
                                                    report.unresolvedEntries,
                                                )
                                            }
                                            else -> stringResource(R.string.setcat_m3u_sync_now_subtitle)
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Restore,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                            )
                                        },
                                        trailingIcon = {
                                            if (m3uSyncState.isSyncing) {
                                                LoadingIndicator(modifier = Modifier.size(20.dp))
                                            }
                                        },
                                        modifier = Modifier.settingHighlight(
                                            "item_library_m3u_sync_now",
                                            highlightKey,
                                        ),
                                        onClick = {
                                            if (!m3uSyncState.isSyncing) m3uSyncViewModel.syncNow()
                                        },
                                    )
                                }
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_online_services)) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_external_lyrics_title),
                                    subtitle = stringResource(R.string.setcat_external_lyrics_subtitle),
                                    checked = uiState.externalLyricsEnabled,
                                    onCheckedChange = { settingsViewModel.setExternalLyricsEnabled(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_lyrics_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_library_external_lyrics", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_external_artist_images_title),
                                    subtitle = stringResource(R.string.setcat_external_artist_images_subtitle),
                                    checked = uiState.externalArtistImagesEnabled,
                                    onCheckedChange = { settingsViewModel.setExternalArtistImagesEnabled(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_artist_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_library_external_artist_images", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_external_artist_bios_title),
                                    subtitle = stringResource(R.string.setcat_external_artist_bios_subtitle),
                                    checked = uiState.externalArtistBiosEnabled,
                                    onCheckedChange = { settingsViewModel.setExternalArtistBiosEnabled(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_person_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_library_external_artist_bios", highlightKey)
                                )
                            }

                            SettingsSubsection(
                                title = stringResource(R.string.setcat_lyrics_management),
                                addBottomSpace = false
                            ) {
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_lyrics_source_priority_label),
                                    description = stringResource(R.string.setcat_lyrics_source_priority_desc),
                                    options = mapOf(
                                        LyricsSourcePreference.EMBEDDED_FIRST.name to stringResource(R.string.setcat_lyrics_embedded_first),
                                        LyricsSourcePreference.API_FIRST.name to stringResource(R.string.setcat_lyrics_online_first),
                                        LyricsSourcePreference.LOCAL_FIRST.name to stringResource(R.string.setcat_lyrics_local_first)
                                    ),
                                    selectedKey = uiState.lyricsSourcePreference.name,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setLyricsSourcePreference(
                                            LyricsSourcePreference.fromName(key)
                                        )
                                    },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_lyrics_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_library_lyrics_source_priority", highlightKey)
                                )
                                ThemeSelectorItem(
                                    label = stringResource(R.string.lyrics_highlight_style_title),
                                    description = stringResource(R.string.lyrics_highlight_style_subtitle),
                                    options = mapOf(
                                        LyricsWordHighlightStyle.WIPE.storageValue to
                                            stringResource(R.string.lyrics_highlight_style_wipe),
                                        LyricsWordHighlightStyle.FADE.storageValue to
                                            stringResource(R.string.lyrics_highlight_style_fade),
                                        LyricsWordHighlightStyle.CLASSIC.storageValue to
                                            stringResource(R.string.lyrics_highlight_style_classic)
                                    ),
                                    optionDescriptions = mapOf(
                                        LyricsWordHighlightStyle.WIPE.storageValue to
                                            stringResource(R.string.lyrics_highlight_style_wipe_desc),
                                        LyricsWordHighlightStyle.FADE.storageValue to
                                            stringResource(R.string.lyrics_highlight_style_fade_desc),
                                        LyricsWordHighlightStyle.CLASSIC.storageValue to
                                            stringResource(R.string.lyrics_highlight_style_classic_desc)
                                    ),
                                    selectedKey = uiState.lyricsWordHighlightStyle.storageValue,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setLyricsWordHighlightStyle(LyricsWordHighlightStyle.fromStorage(key))
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Gradient, null, tint = MaterialTheme.colorScheme.secondary)
                                    },
                                    modifier = Modifier.settingHighlight("item_lyrics_word_highlight", highlightKey)
                                )

                                SwitchSettingItem(
                                    title = stringResource(R.string.lyrics_duet_layout_title),
                                    subtitle = stringResource(R.string.lyrics_duet_layout_subtitle),
                                    checked = uiState.lyricsDuetLayoutEnabled,
                                    onCheckedChange = settingsViewModel::setLyricsDuetLayoutEnabled,
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Groups, null, tint = MaterialTheme.colorScheme.secondary)
                                    },
                                    modifier = Modifier.settingHighlight("item_lyrics_duet_layout", highlightKey)
                                )

                                SwitchSettingItem(
                                    title = stringResource(R.string.lyrics_background_vocals_title),
                                    subtitle = stringResource(R.string.lyrics_background_vocals_subtitle),
                                    checked = uiState.showLyricsBackgroundVocals,
                                    onCheckedChange = settingsViewModel::setShowLyricsBackgroundVocals,
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Mic, null, tint = MaterialTheme.colorScheme.secondary)
                                    },
                                    modifier = Modifier.settingHighlight("item_lyrics_background_vocals", highlightKey)
                                )

                                SettingsItem(
                                    title = stringResource(R.string.setcat_reset_imported_lyrics_title),
                                    subtitle = stringResource(R.string.setcat_reset_imported_lyrics_subtitle),
                                    leadingIcon = { Icon(Icons.Outlined.ClearAll, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_library_reset_imported_lyrics", highlightKey),
                                    onClick = { showClearLyricsDialog = true }
                                )
                            }

                        }
                        SettingsCategory.APPEARANCE -> {
                            val useSmoothCorners by settingsViewModel.useSmoothCorners.collectAsStateWithLifecycle()
                            val selectedColorSchemeId by colorSchemeViewModel.selectedSchemeId.collectAsStateWithLifecycle()
                            val customColorSchemes by colorSchemeViewModel.customSchemes.collectAsStateWithLifecycle()
                            val colorSchemeName = when (selectedColorSchemeId) {
                                ColorSchemeIds.DYNAMIC -> stringResource(R.string.color_scheme_dynamic_name)
                                else -> BuiltInColorSchemes.find(selectedColorSchemeId)?.name
                                    ?: customColorSchemes.firstOrNull { it.id == selectedColorSchemeId }?.name
                                    ?: stringResource(R.string.color_scheme_dynamic_name)
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_global_theme)) {
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_app_language_label),
                                    description = stringResource(R.string.setcat_app_language_desc),
                                    options = AppLanguage.getLanguageOptions(context),
                                    selectedKey = uiState.appLanguageTag,
                                    onSelectionChanged = {
                                        settingsViewModel.setAppLanguage(it)
                                        (context as? Activity)?.recreate()
                                    },
                                    leadingIcon = { Icon(Icons.Outlined.Language, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_app_language", highlightKey)
                                )
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_app_theme_label),
                                    description = stringResource(R.string.setcat_app_theme_desc),
                                    options = mapOf(
                                        AppThemeMode.LIGHT to stringResource(R.string.setcat_theme_light),
                                        AppThemeMode.DARK to stringResource(R.string.setcat_theme_dark),
                                        AppThemeMode.FOLLOW_SYSTEM to stringResource(R.string.setcat_theme_follow_system)
                                    ),
                                    selectedKey = uiState.appThemeMode,
                                    onSelectionChanged = { settingsViewModel.setAppThemeMode(it) },
                                    leadingIcon = { Icon(Icons.Outlined.LightMode, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_app_theme", highlightKey)
                                )
                                SettingsItem(
                                    title = stringResource(R.string.setcat_color_scheme_title),
                                    subtitle = stringResource(R.string.setcat_color_scheme_current_subtitle, colorSchemeName),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Palette,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = stringResource(R.string.cd_open),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    modifier = Modifier.settingHighlight("item_appearance_color_scheme", highlightKey),
                                    onClick = { navController.navigateSafely(Screen.ColorScheme.route) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_pitch_black_title),
                                    subtitle = stringResource(R.string.setcat_pitch_black_subtitle),
                                    checked = uiState.pitchBlackEnabled,
                                    onCheckedChange = settingsViewModel::setPitchBlackEnabled,
                                    leadingIcon = { Icon(Icons.Outlined.DarkMode, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_pitch_black", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_show_scrollbar_title),
                                    subtitle = stringResource(R.string.setcat_show_scrollbar_subtitle),
                                    checked = uiState.showScrollbar,
                                    onCheckedChange = settingsViewModel::setShowScrollbar,
                                    leadingIcon = { Icon(Icons.Rounded.UnfoldMore, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_show_scrollbar", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_global_now_playing_theme_title),
                                    subtitle = stringResource(R.string.setcat_global_now_playing_theme_subtitle),
                                    checked = uiState.globalNowPlayingThemeEnabled,
                                    onCheckedChange = settingsViewModel::setGlobalNowPlayingThemeEnabled,
                                    leadingIcon = { Icon(Icons.Outlined.PlayCircle, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_global_now_playing_theme", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_player_cover_background_title),
                                    subtitle = stringResource(R.string.setcat_player_cover_background_subtitle),
                                    checked = uiState.playerCoverBackground,
                                    onCheckedChange = settingsViewModel::setPlayerCoverBackground,
                                    leadingIcon = { Icon(Icons.Outlined.Image, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_player_cover_background", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_smooth_corners_title),
                                    subtitle = stringResource(R.string.setcat_smooth_corners_subtitle),
                                    checked = useSmoothCorners,
                                    onCheckedChange = settingsViewModel::setUseSmoothCorners,
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_rounded_corner_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_smooth_corners", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_artwork_color_details_title),
                                    subtitle = stringResource(R.string.setcat_artwork_color_details_subtitle),
                                    checked = uiState.useArtworkColorForDetails,
                                    onCheckedChange = settingsViewModel::setUseArtworkColorForDetails,
                                    leadingIcon = { Icon(Icons.Outlined.Image, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_artwork_color_details", highlightKey)
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.app_icon_section)) {
                                AppIconSelectorItem(
                                    modifier = Modifier.settingHighlight("item_appearance_app_icon", highlightKey)
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_now_playing)) {
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_player_theme_label),
                                    description = stringResource(R.string.setcat_player_theme_desc),
                                    options = mapOf(
                                        ThemePreference.ALBUM_ART to stringResource(R.string.setcat_player_theme_album_art),
                                        ThemePreference.DYNAMIC to stringResource(R.string.setcat_color_scheme_title)
                                    ),
                                    selectedKey = uiState.playerThemePreference,
                                    onSelectionChanged = { settingsViewModel.setPlayerThemePreference(it) },
                                    leadingIcon = { Icon(Icons.Outlined.PlayCircle, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_player_theme", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_show_player_file_info_title),
                                    subtitle = stringResource(R.string.setcat_show_player_file_info_subtitle),
                                    checked = uiState.showPlayerFileInfo,
                                    onCheckedChange = { settingsViewModel.setShowPlayerFileInfo(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_attach_file_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_show_player_file_info", highlightKey)
                                )
                                SettingsItem(
                                    title = stringResource(R.string.setcat_album_art_palette_title),
                                    subtitle = stringResource(R.string.setcat_album_art_palette_subtitle, stringResource(uiState.albumArtPaletteStyle.labelRes)),
                                    leadingIcon = { Icon(Icons.Outlined.Style, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = { navController.navigateSafely(Screen.PaletteStyle.createRoute()) }
                                )
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_carousel_style_label),
                                    description = stringResource(R.string.setcat_carousel_style_desc),
                                    options = mapOf(
                                        CarouselStyle.NO_PEEK to stringResource(R.string.setcat_carousel_no_peek),
                                        CarouselStyle.ONE_PEEK to stringResource(R.string.setcat_carousel_one_peek)
                                    ),
                                    selectedKey = uiState.carouselStyle,
                                    onSelectionChanged = { settingsViewModel.setCarouselStyle(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_view_carousel_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_carousel_style", highlightKey)
                                )
                                var showPlayerButtonsSheet by remember { mutableStateOf(false) }
                                SettingsItem(
                                    title = stringResource(R.string.setting_player_buttons_title),
                                    subtitle = stringResource(R.string.setting_player_buttons_desc),
                                    leadingIcon = { Icon(Icons.Rounded.UnfoldMore, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    modifier = Modifier.settingHighlight("item_appearance_player_buttons", highlightKey),
                                    onClick = { showPlayerButtonsSheet = true }
                                )
                                if (showPlayerButtonsSheet) {
                                    val playerToolbarButtons by settingsViewModel.playerToolbarButtons.collectAsStateWithLifecycle()
                                    val equalizerIcon = rememberVectorPainter(Icons.Rounded.GraphicEq)
                                    val speedIcon = rememberVectorPainter(Icons.Rounded.Speed)
                                    ReorderVisibilitySheet(
                                        visibleKeys = playerToolbarButtons
                                            .map { it.storageKey }
                                            .toImmutableList(),
                                        entries = PlayerToolbarButton.entries.map { button ->
                                            ReorderEntry(
                                                key = button.storageKey,
                                                label = stringResource(button.labelRes),
                                                icon = button.iconRes?.let { painterResource(it) }
                                                    ?: if (button == PlayerToolbarButton.SPEED) speedIcon else equalizerIcon
                                            )
                                        },
                                        labels = ReorderVisibilityLabels(
                                            title = stringResource(R.string.setting_player_buttons_title),
                                            visibleTitle = stringResource(R.string.player_buttons_visible_title),
                                            hiddenTitle = stringResource(R.string.player_buttons_hidden_title),
                                            showAction = stringResource(R.string.player_buttons_show_action),
                                            hideAction = stringResource(R.string.player_buttons_hide_action),
                                            resetTitle = stringResource(R.string.player_buttons_reset_dialog_title),
                                            resetBody = stringResource(R.string.player_buttons_reset_dialog_body),
                                            saving = stringResource(R.string.player_buttons_saving)
                                        ),
                                        onSave = { keys ->
                                            settingsViewModel.setPlayerToolbarButtons(
                                                PlayerToolbarButton.fromStorageKeys(keys)
                                            )
                                        },
                                        onReset = { settingsViewModel.resetPlayerToolbarButtons() },
                                        onDismiss = { showPlayerButtonsSheet = false }
                                    )
                                }
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_home_collage)) {
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_collage_pattern_label),
                                    description = stringResource(R.string.setcat_collage_pattern_desc),
                                    options = CollagePattern.entries.associate { it.storageKey to stringResource(it.labelRes) },
                                    selectedKey = uiState.collagePattern.storageKey,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setCollagePattern(CollagePattern.fromStorageKey(key))
                                    },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_view_column_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_collage_pattern", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_auto_rotate_patterns_title),
                                    subtitle = stringResource(R.string.setcat_auto_rotate_patterns_subtitle),
                                    checked = uiState.collageAutoRotate,
                                    onCheckedChange = { settingsViewModel.setCollageAutoRotate(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_shuffle_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_collage_auto_rotate", highlightKey)
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_navigation_bar)) {
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_navbar_style_label),
                                    description = stringResource(R.string.setcat_navbar_style_desc),
                                    options = mapOf(
                                        NavBarStyle.DEFAULT to stringResource(R.string.setcat_navbar_style_default),
                                        NavBarStyle.FULL_WIDTH to stringResource(R.string.setcat_navbar_style_full_width)
                                    ),
                                    selectedKey = uiState.navBarStyle,
                                    onSelectionChanged = { settingsViewModel.setNavBarStyle(it) },
                                    leadingIcon = { Icon(Icons.Outlined.Style, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_navbar_style", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_compact_mode_title),
                                    subtitle = stringResource(R.string.setcat_compact_mode_subtitle),
                                    checked = uiState.navBarCompactMode,
                                    onCheckedChange = { settingsViewModel.setNavBarCompactMode(it) },
                                    leadingIcon = {
                                        Icon(
                                            painterResource(R.drawable.rounded_view_week_24),
                                            null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    modifier = Modifier.settingHighlight("item_appearance_navbar_compact", highlightKey)
                                )
                                SettingsItem(
                                    title = stringResource(R.string.setcat_navbar_corner_title),
                                    subtitle = stringResource(R.string.setcat_navbar_corner_subtitle),
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_rounded_corner_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = { navController.navigateSafely(Screen.NavBarCrRad.createRoute()) }
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_lyrics_screen)) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_immersive_lyrics_title),
                                    subtitle = stringResource(R.string.setcat_immersive_lyrics_subtitle),
                                    checked = uiState.immersiveLyricsEnabled,
                                    onCheckedChange = { settingsViewModel.setImmersiveLyricsEnabled(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_lyrics_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_immersive_lyrics", highlightKey)
                                )

                                SliderSettingsItem(
                                    label = stringResource(R.string.setcat_lyrics_font_size_title),
                                    value = lyricsFontSizeDraft,
                                    valueRange = MIN_LYRICS_FONT_SIZE_SP..MAX_LYRICS_FONT_SIZE_SP,
                                    steps = 25,
                                    onValueChange = { lyricsFontSizeDraft = it },
                                    onValueChangeFinished = {
                                        if (lyricsFontSizeDraft != uiState.lyricsFontSizeSp) {
                                            settingsViewModel.setLyricsFontSize(lyricsFontSizeDraft)
                                        }
                                    },
                                    valueText = { value -> "${value.toInt()} sp" },
                                    modifier = Modifier.settingHighlight("item_appearance_lyrics_font_size", highlightKey)
                                )

                                if (uiState.immersiveLyricsEnabled) {
                                    ThemeSelectorItem(
                                        label = stringResource(R.string.setcat_auto_hide_delay_label),
                                        description = stringResource(R.string.setcat_auto_hide_delay_desc),
                                        options = mapOf(
                                            "3000" to stringResource(R.string.setcat_lyrics_delay_3s),
                                            "4000" to stringResource(R.string.setcat_lyrics_delay_4s),
                                            "5000" to stringResource(R.string.setcat_lyrics_delay_5s),
                                            "6000" to stringResource(R.string.setcat_lyrics_delay_6s)
                                        ),
                                        selectedKey = uiState.immersiveLyricsTimeout.toString(),
                                        onSelectionChanged = { settingsViewModel.setImmersiveLyricsTimeout(it.toLong()) },
                                        leadingIcon = { Icon(Icons.Rounded.Timer, null, tint = MaterialTheme.colorScheme.secondary) },
                                        modifier = Modifier.settingHighlight("item_appearance_lyrics_auto_hide_delay", highlightKey)
                                    )
                                }
                            }

                            SettingsSubsection(
                                title = stringResource(R.string.setcat_app_navigation_section),
                                addBottomSpace = false
                            ) {
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_default_tab_label),
                                    description = stringResource(R.string.setcat_default_tab_desc),
                                    options = mapOf(
                                        LaunchTab.HOME to stringResource(R.string.tab_home),
                                        LaunchTab.SEARCH to stringResource(R.string.search),
                                        LaunchTab.LIBRARY to stringResource(R.string.tab_library),
                                        LaunchTab.LAST_OPENED to stringResource(R.string.setcat_default_tab_last_opened),
                                    ),
                                    selectedKey = uiState.launchTab,
                                    onSelectionChanged = { settingsViewModel.setLaunchTab(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.tab_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_default_tab", highlightKey)
                                )
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_library_navigation_label),
                                    description = stringResource(R.string.setcat_library_navigation_desc),
                                    options = mapOf(
                                        LibraryNavigationMode.TAB_ROW to stringResource(R.string.setcat_library_nav_tab_row),
                                        LibraryNavigationMode.COMPACT_PILL to stringResource(R.string.setcat_library_nav_compact_pill)
                                    ),
                                    selectedKey = uiState.libraryNavigationMode,
                                    onSelectionChanged = { settingsViewModel.setLibraryNavigationMode(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_library_music_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_appearance_library_navigation", highlightKey)
                                )
                            }
                        }
                        SettingsCategory.PLAYBACK -> {
                            SettingsSubsection(title = stringResource(R.string.setcat_listening_history)) {
                                SliderSettingsItem(
                                    label = stringResource(R.string.setcat_played_threshold),
                                    value = uiState.playedThresholdPercent.toFloat(),
                                    valueRange = 5f..100f,
                                    steps = 18,
                                    onValueChange = { settingsViewModel.setPlayedThresholdPercent(it.toInt()) },
                                    valueText = { value -> "${value.toInt()}%" },
                                    modifier = Modifier.settingHighlight("item_playback_played_threshold", highlightKey)
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_background_playback)) {
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_keep_playing_label),
                                    description = stringResource(R.string.setcat_keep_playing_desc),
                                    options = mapOf("true" to stringResource(R.string.a11y_toggle_on), "false" to stringResource(R.string.a11y_toggle_off)),
                                    selectedKey = if (uiState.keepPlayingInBackground) "true" else "false",
                                    onSelectionChanged = { settingsViewModel.setKeepPlayingInBackground(it.toBoolean()) },
                                    leadingIcon = { Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_playback_keep_playing", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_keep_screen_awake_title),
                                    subtitle = stringResource(R.string.setcat_keep_screen_awake_subtitle),
                                    checked = uiState.keepScreenAwakeWhilePlaying,
                                    onCheckedChange = {
                                        settingsViewModel.setKeepScreenAwakeWhilePlaying(it)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Outlined.LightMode,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                        )
                                    },
                                    modifier = Modifier.settingHighlight(
                                        "item_playback_keep_screen_awake",
                                        highlightKey,
                                    ),
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_restore_last_position_title),
                                    subtitle = stringResource(R.string.setcat_restore_last_position_subtitle),
                                    checked = uiState.restoreLastPosition,
                                    onCheckedChange = {
                                        settingsViewModel.setRestoreLastPosition(it)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Restore,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                        )
                                    },
                                    modifier = Modifier.settingHighlight(
                                        "item_playback_restore_last_position",
                                        highlightKey,
                                    ),
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.automation_allow_title),
                                    subtitle = stringResource(R.string.automation_allow_subtitle),
                                    checked = uiState.allowAutomationApps,
                                    onCheckedChange = {
                                        settingsViewModel.setAllowAutomationApps(it)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.SettingsRemote,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                        )
                                    },
                                    modifier = Modifier.settingHighlight(
                                        "item_playback_allow_automation",
                                        highlightKey,
                                    ),
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_full_player)) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_audio_visualizer_title),
                                    subtitle = stringResource(R.string.setcat_audio_visualizer_subtitle),
                                    checked = uiState.audioVisualizerEnabled,
                                    onCheckedChange = {
                                        settingsViewModel.setAudioVisualizerEnabled(it)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.GraphicEq,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                        )
                                    },
                                    modifier = Modifier.settingHighlight(
                                        "item_playback_audio_visualizer",
                                        highlightKey,
                                    ),
                                )
                                ThemeSelectorItem(
                                    label = stringResource(R.string.seekbar_style_label),
                                    description = stringResource(R.string.seekbar_style_desc),
                                    options = mapOf(
                                        SeekbarStyle.WAVY.storageValue to stringResource(R.string.seekbar_style_wavy),
                                        SeekbarStyle.WAVEFORM.storageValue to stringResource(R.string.seekbar_style_waveform),
                                        SeekbarStyle.FLAT.storageValue to stringResource(R.string.seekbar_style_flat)
                                    ),
                                    optionDescriptions = mapOf(
                                        SeekbarStyle.WAVY.storageValue to stringResource(R.string.seekbar_style_wavy_desc),
                                        SeekbarStyle.WAVEFORM.storageValue to stringResource(R.string.seekbar_style_waveform_desc),
                                        SeekbarStyle.FLAT.storageValue to stringResource(R.string.seekbar_style_flat_desc)
                                    ),
                                    selectedKey = (seekbarStyle ?: SeekbarStyle.DEFAULT).storageValue,
                                    onSelectionChanged = { seekbarStyleViewModel.setSeekbarStyle(SeekbarStyle.fromStorage(it)) },
                                    leadingIcon = { Icon(Icons.Rounded.GraphicEq, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_playback_seekbar_style", highlightKey)
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_audio_focus)) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_pause_in_call_title),
                                    subtitle = stringResource(R.string.setcat_pause_in_call_subtitle),
                                    checked = uiState.pauseInCall,
                                    onCheckedChange = {
                                        settingsViewModel.setPauseInCall(it)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Outlined.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                        )
                                    },
                                    modifier = Modifier.settingHighlight(
                                        "item_playback_pause_in_call",
                                        highlightKey,
                                    ),
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_resume_after_call_title),
                                    subtitle = stringResource(R.string.setcat_resume_after_call_subtitle),
                                    checked = uiState.resumeAfterCall,
                                    onCheckedChange = {
                                        settingsViewModel.setResumeAfterCall(it)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Restore,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                        )
                                    },
                                    modifier = Modifier.settingHighlight(
                                        "item_playback_resume_after_call",
                                        highlightKey,
                                    ),
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_resume_on_focus_gain_title),
                                    subtitle = stringResource(R.string.setcat_resume_on_focus_gain_subtitle),
                                    checked = uiState.resumeOnFocusGain,
                                    onCheckedChange = {
                                        settingsViewModel.setResumeOnFocusGain(it)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Restore,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                        )
                                    },
                                    modifier = Modifier.settingHighlight(
                                        "item_playback_resume_on_focus_gain",
                                        highlightKey,
                                    ),
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_duck_volume_title),
                                    subtitle = stringResource(R.string.setcat_duck_volume_subtitle),
                                    checked = uiState.duckVolume,
                                    onCheckedChange = {
                                        settingsViewModel.setDuckVolume(it)
                                    },
                                    leadingIcon = {
                                        Icon(painterResource(R.drawable.rounded_volume_down_24), null, tint = MaterialTheme.colorScheme.secondary)
                                    },
                                    modifier = Modifier.settingHighlight(
                                        "item_playback_duck_volume",
                                        highlightKey,
                                    ),
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_respect_permanent_focus_loss_title),
                                    subtitle = stringResource(R.string.setcat_respect_permanent_focus_loss_subtitle),
                                    checked = uiState.respectPermanentFocusLoss,
                                    onCheckedChange = {
                                        settingsViewModel.setRespectPermanentFocusLoss(it)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Outlined.Warning,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                        )
                                    },
                                    modifier = Modifier.settingHighlight(
                                        "item_playback_respect_permanent_focus_loss",
                                        highlightKey,
                                    ),
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_ignore_short_focus_loss_title),
                                    subtitle = stringResource(R.string.setcat_ignore_short_focus_loss_subtitle),
                                    checked = uiState.ignoreShortFocusLoss,
                                    onCheckedChange = {
                                        settingsViewModel.setIgnoreShortFocusLoss(it)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Timer,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                        )
                                    },
                                    modifier = Modifier.settingHighlight(
                                        "item_playback_ignore_short_focus_loss",
                                        highlightKey,
                                    ),
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_resume_behavior)) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_resume_on_start_title),
                                    subtitle = stringResource(R.string.setcat_resume_on_start_subtitle),
                                    checked = uiState.resumeOnStart,
                                    onCheckedChange = {
                                        settingsViewModel.setResumeOnStart(it)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Outlined.PlayCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                        )
                                    },
                                    modifier = Modifier.settingHighlight(
                                        "item_playback_resume_on_start",
                                        highlightKey,
                                    ),
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_resume_on_reopen_title),
                                    subtitle = stringResource(R.string.setcat_resume_on_reopen_subtitle),
                                    checked = uiState.resumeOnReopen,
                                    onCheckedChange = {
                                        settingsViewModel.setResumeOnReopen(it)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Restore,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                        )
                                    },
                                    modifier = Modifier.settingHighlight(
                                        "item_playback_resume_on_reopen",
                                        highlightKey,
                                    ),
                                )
                            }


                            SettingsSubsection(title = stringResource(R.string.setcat_replaygain_section)) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_replaygain_enable_title),
                                    subtitle = stringResource(R.string.setcat_replaygain_enable_subtitle),
                                    checked = uiState.replayGainEnabled,
                                    onCheckedChange = { settingsViewModel.setReplayGainEnabled(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_volume_down_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_playback_replaygain", highlightKey)
                                )
                                AnimatedVisibility(
                                    visible = uiState.replayGainEnabled,
                                    enter = expandVertically(animationSpec = spring(dampingRatio = 0.8f, stiffness = 400f)) + fadeIn(animationSpec = spring(stiffness = 400f)),
                                    exit = shrinkVertically(animationSpec = spring(stiffness = 500f)) + fadeOut(animationSpec = spring(stiffness = 500f))
                                ) {
                                    ThemeSelectorItem(
                                        label = stringResource(R.string.setcat_gain_mode_label),
                                        description = stringResource(R.string.setcat_gain_mode_desc),
                                        options = mapOf("track" to stringResource(R.string.player_default_track_title), "album" to stringResource(R.string.cd_album_icon)),
                                        selectedKey = if (uiState.replayGainUseAlbumGain) "album" else "track",
                                        onSelectionChanged = { settingsViewModel.setReplayGainUseAlbumGain(it == "album") },
                                        leadingIcon = { Icon(painterResource(R.drawable.rounded_volume_down_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                        modifier = Modifier.settingHighlight("item_playback_gain_mode", highlightKey)
                                    )
                                }
                                LoudnessAnalysisSettingItems(uiState, settingsViewModel, highlightKey)
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_headphones)) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_headphones_resume_title),
                                    subtitle = stringResource(R.string.setcat_headphones_resume_subtitle),
                                    checked = uiState.resumeOnHeadsetReconnect,
                                    onCheckedChange = { settingsViewModel.setResumeOnHeadsetReconnect(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_headphones_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_playback_headset_resume", highlightKey)
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_queue_transitions)) {
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_crossfade_label),
                                    description = stringResource(R.string.setcat_crossfade_desc),
                                    options = mapOf("true" to stringResource(R.string.label_enabled), "false" to stringResource(R.string.label_disabled)),
                                    selectedKey = if (uiState.isCrossfadeEnabled) "true" else "false",
                                    onSelectionChanged = { settingsViewModel.setCrossfadeEnabled(it.toBoolean()) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_align_justify_space_even_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_playback_crossfade", highlightKey)
                                )
                                if (uiState.isCrossfadeEnabled) {
                                    SliderSettingsItem(
                                        label = stringResource(R.string.setcat_crossfade_duration),
                                        value = uiState.crossfadeDuration.toFloat(),
                                        valueRange = 1000f..12000f,
                                        steps= 10,
                                        onValueChange = { settingsViewModel.setCrossfadeDuration(it.toInt()) },
                                        valueText = { value -> "${(value / 1000).toInt()}s" },
                                        modifier = Modifier.settingHighlight("item_playback_crossfade_duration", highlightKey)
                                    )
                                    SwitchSettingItem(
                                        title = stringResource(R.string.setcat_smart_crossfade_title),
                                        subtitle = stringResource(R.string.setcat_smart_crossfade_subtitle),
                                        checked = uiState.smartCrossfadeEnabled,
                                        onCheckedChange = { settingsViewModel.setSmartCrossfadeEnabled(it) },
                                        leadingIcon = { Icon(painterResource(R.drawable.rounded_align_justify_space_even_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                        modifier = Modifier.settingHighlight("item_playback_smart_crossfade", highlightKey)
                                    )
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .settingHighlight("item_playback_speed", highlightKey)
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        PlaybackSpeedControls(
                                            speed = playbackSpeed,
                                            onSpeedChange = settingsViewModel::setPlaybackSpeed
                                        )
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                .copy(alpha = 0.2f)
                                        )
                                        PlaybackPitchControls(
                                            pitch = playbackPitch,
                                            onPitchChange = settingsViewModel::setPlaybackPitch
                                        )
                                    }
                                }
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_audio_output_mode_title),
                                    description = stringResource(R.string.setcat_audio_output_mode_description),
                                    options = linkedMapOf(
                                        AudioOutputMode.SYSTEM_DEFAULT.storageKey to
                                            stringResource(R.string.setcat_language_system),
                                        AudioOutputMode.DIRECT.storageKey to
                                            stringResource(R.string.setcat_audio_output_mode_direct),
                                        AudioOutputMode.PCM_FLOAT.storageKey to
                                            stringResource(R.string.setcat_audio_output_mode_pcm_float),
                                        AudioOutputMode.BIT_PERFECT_USB.storageKey to
                                            stringResource(R.string.setcat_audio_output_mode_bit_perfect_usb)
                                    ),
                                    optionDescriptions = mapOf(
                                        AudioOutputMode.SYSTEM_DEFAULT.storageKey to
                                            stringResource(R.string.setcat_audio_output_mode_system_default_description),
                                        AudioOutputMode.DIRECT.storageKey to
                                            stringResource(R.string.setcat_audio_output_mode_direct_description),
                                        AudioOutputMode.PCM_FLOAT.storageKey to if (uiState.pcmFloatOutputSupported) {
                                            stringResource(R.string.setcat_audio_output_mode_pcm_float_description)
                                        } else {
                                            stringResource(R.string.setcat_audio_output_mode_pcm_float_unsupported)
                                        },
                                        AudioOutputMode.BIT_PERFECT_USB.storageKey to if (uiState.bitPerfectUsbOutputSupported) {
                                            stringResource(R.string.setcat_audio_output_mode_bit_perfect_usb_description)
                                        } else {
                                            stringResource(R.string.setcat_audio_output_mode_bit_perfect_usb_unsupported)
                                        }
                                    ),
                                    disabledOptionKeys = buildSet {
                                        if (!uiState.pcmFloatOutputSupported) add(AudioOutputMode.PCM_FLOAT.storageKey)
                                        if (!uiState.bitPerfectUsbOutputSupported) {
                                            add(AudioOutputMode.BIT_PERFECT_USB.storageKey)
                                        }
                                    },
                                    selectedKey = uiState.audioOutputMode.storageKey,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setAudioOutputMode(
                                            AudioOutputMode.fromStorageKey(key)
                                        )
                                    },
                                    leadingIcon = { Icon(painterResource(R.drawable.outline_high_quality_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_playback_audio_output_mode", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_disable_effects_on_dac_title),
                                    subtitle = stringResource(R.string.setcat_disable_effects_on_dac_subtitle),
                                    checked = uiState.disableEffectsOnDac,
                                    onCheckedChange = { settingsViewModel.setDisableEffectsOnDac(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.outline_high_quality_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_playback_disable_effects_on_dac", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_persistent_shuffle_title),
                                    subtitle = stringResource(R.string.setcat_persistent_shuffle_subtitle),
                                    checked = uiState.persistentShuffleEnabled,
                                    onCheckedChange = { settingsViewModel.setPersistentShuffleEnabled(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_shuffle_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_playback_persistent_shuffle", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_show_queue_history_title),
                                    subtitle = stringResource(R.string.setcat_show_queue_history_subtitle),
                                    checked = uiState.showQueueHistory,
                                    onCheckedChange = { settingsViewModel.setShowQueueHistory(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_queue_music_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_playback_show_queue_history", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_queue_aware_next_title),
                                    subtitle = stringResource(R.string.setcat_queue_aware_next_subtitle),
                                    checked = uiState.queueAwareNext,
                                    onCheckedChange = { settingsViewModel.setQueueAwareNext(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_queue_music_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_playback_queue_aware_next", highlightKey)
                                )
                            }

                        }
                        SettingsCategory.NOTIFICATIONS -> {
                            SettingsSubsection(
                                title = stringResource(R.string.setup_permission_notifications_title)
                            ) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_app_update_notifications_title),
                                    subtitle = if (uiState.appUpdateNotificationsEnabled) stringResource(R.string.setcat_app_update_notifications_enabled) else stringResource(R.string.setcat_app_update_notifications_disabled),
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_notifications_active_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    checked = uiState.appUpdateNotificationsEnabled,
                                    onCheckedChange = { settingsViewModel.setAppUpdateNotificationsEnabled(it) },
                                    modifier = Modifier.settingHighlight("item_notifications_app_update", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_indexer_notifications_title),
                                    subtitle = if (uiState.indexerNotificationsEnabled) stringResource(R.string.setcat_indexer_notifications_enabled) else stringResource(R.string.setcat_indexer_notifications_disabled),
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_circle_notifications_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    checked = uiState.indexerNotificationsEnabled,
                                    onCheckedChange = { settingsViewModel.setIndexerNotificationsEnabled(it) },
                                    modifier = Modifier.settingHighlight("item_notifications_indexer", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.auto_backup_notifications_title),
                                    subtitle = stringResource(R.string.auto_backup_notifications_subtitle),
                                    checked = uiState.autoBackupNotificationsEnabled,
                                    onCheckedChange = { settingsViewModel.setAutoBackupNotificationsEnabled(it) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Notifications,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    modifier = Modifier.settingHighlight("item_backup_auto_notifications", highlightKey)
                                )
                            }
                        }
                        SettingsCategory.BEHAVIOR -> {
                            SettingsSubsection(
                                title = stringResource(R.string.manage_folders_title)
                            ) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_folder_back_gesture_title),
                                    subtitle = stringResource(R.string.setcat_folder_back_gesture_subtitle),
                                    checked = uiState.folderBackGestureNavigation,
                                    onCheckedChange = { settingsViewModel.setFolderBackGestureNavigation(it) },
                                    leadingIcon = {
                                        Icon(
                                            painterResource(R.drawable.rounded_touch_app_24),
                                            null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    modifier = Modifier.settingHighlight("item_behavior_folder_back_gesture", highlightKey)
                                )
                            }
                            SettingsSubsection(
                                title = stringResource(R.string.setcat_player_gestures)
                            ) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_tap_bg_closes_title),
                                    subtitle = stringResource(R.string.setcat_tap_bg_closes_subtitle),
                                    checked = uiState.tapBackgroundClosesPlayer,
                                    onCheckedChange = { settingsViewModel.setTapBackgroundClosesPlayer(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_touch_app_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_behavior_tap_bg_closes", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_mini_player_swipe_to_skip_title),
                                    subtitle = stringResource(R.string.setcat_mini_player_swipe_to_skip_subtitle),
                                    checked = uiState.miniPlayerSwipeToSkip,
                                    onCheckedChange = { settingsViewModel.setMiniPlayerSwipeToSkip(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_skip_next_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_behavior_mini_swipe_skip", highlightKey)
                                )
                            }
                            SettingsSubsection(
                                title = stringResource(R.string.setcat_song_lists)
                            ) {
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_swipe_to_queue_title),
                                    description = stringResource(R.string.setcat_swipe_to_queue_description),
                                    options = linkedMapOf(
                                        SwipeToQueueAction.ADD_TO_QUEUE.storageKey to
                                            stringResource(R.string.action_add_to_queue),
                                        SwipeToQueueAction.PLAY_NEXT.storageKey to
                                            stringResource(R.string.detail_hero_play_next),
                                        SwipeToQueueAction.OFF.storageKey to
                                            stringResource(R.string.a11y_toggle_off)
                                    ),
                                    optionDescriptions = mapOf(
                                        SwipeToQueueAction.ADD_TO_QUEUE.storageKey to
                                            stringResource(R.string.setcat_swipe_to_queue_add_description),
                                        SwipeToQueueAction.PLAY_NEXT.storageKey to
                                            stringResource(R.string.setcat_swipe_to_queue_next_description),
                                        SwipeToQueueAction.OFF.storageKey to
                                            stringResource(R.string.setcat_swipe_to_queue_off_description)
                                    ),
                                    selectedKey = uiState.swipeToQueueAction.storageKey,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setSwipeToQueueAction(
                                            SwipeToQueueAction.fromStorageKey(key)
                                        )
                                    },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_queue_music_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_behavior_swipe_to_queue", highlightKey)
                                )
                            }
                            SettingsSubsection(
                                title = stringResource(R.string.setcat_playback_behavior)
                            ) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_autoplay_on_skip_title),
                                    subtitle = stringResource(R.string.setcat_autoplay_on_skip_subtitle),
                                    checked = uiState.autoplayOnSkip,
                                    onCheckedChange = { settingsViewModel.setAutoplayOnSkip(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_play_arrow_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_behavior_autoplay_skip", highlightKey)
                                )
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_previous_button_title),
                                    description = stringResource(R.string.setcat_previous_button_description),
                                    options = linkedMapOf(
                                        PreviousButtonBehavior.RESTART_TRACK.storageKey to
                                            stringResource(R.string.setcat_previous_button_restart_track),
                                        PreviousButtonBehavior.PREVIOUS_TRACK.storageKey to
                                            stringResource(R.string.previous_track)
                                    ),
                                    optionDescriptions = mapOf(
                                        PreviousButtonBehavior.RESTART_TRACK.storageKey to
                                            stringResource(R.string.setcat_previous_button_restart_track_description),
                                        PreviousButtonBehavior.PREVIOUS_TRACK.storageKey to
                                            stringResource(R.string.setcat_previous_button_previous_track_description)
                                    ),
                                    selectedKey = uiState.previousButtonBehavior.storageKey,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setPreviousButtonBehavior(
                                            PreviousButtonBehavior.fromStorageKey(key)
                                        )
                                    },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_skip_previous_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_behavior_previous_button", highlightKey)
                                )
                            }
                            SettingsSubsection(
                                title = stringResource(R.string.setcat_haptics),
                                addBottomSpace = false
                            ) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_haptic_feedback_title),
                                    subtitle = stringResource(R.string.setcat_haptic_feedback_subtitle),
                                    checked = uiState.hapticsEnabled,
                                    onCheckedChange = { settingsViewModel.setHapticsEnabled(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_touch_app_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_behavior_haptics", highlightKey)
                                )
                            }
                        }
                        SettingsCategory.DATA_STORAGE -> {
                            val deviceCapabilitiesState by deviceCapabilitiesViewModel.state.collectAsStateWithLifecycle()
                            val dataStorageLabel = remember(
                                uiState.dataStorageRoot,
                                uiState.dataStorageTreeUri
                            ) {
                                AppFolders.displayLocation(
                                    context = context,
                                    dataRoot = uiState.dataStorageRoot,
                                    treeUriString = uiState.dataStorageTreeUri
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.data_storage_section_location)) {
                                ActionSettingsItem(
                                    title = stringResource(R.string.data_storage_location_title),
                                    subtitle = dataStorageLabel,
                                    icon = {
                                        Icon(
                                            painter = painterResource(R.drawable.rounded_folder_24),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    primaryActionLabel = stringResource(R.string.cloud_download_export_choose_folder),
                                    onPrimaryAction = { dataStorageFolderPicker.launch(null) },
                                    modifier = Modifier.settingHighlight("item_data_storage_root", highlightKey)
                                )
                            }

                            deviceCapabilitiesState.storageSummary?.let { storage ->
                                LocalMusicStorageCard(storageSummary = storage)
                            }

                            LaunchedEffect(deviceCapabilitiesViewModel, lifecycleOwner) {
                                lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                                    deviceCapabilitiesViewModel.cleanupFeedback.collectLatest { message ->
                                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }

                            deviceCapabilitiesState.cacheSummary?.let { cache ->
                                Spacer(modifier = Modifier.height(10.dp))
                                ReclaimableCard(
                                    cacheSummary = cache,
                                    onCleanReclaimable = { deviceCapabilitiesViewModel.clearReclaimable() }
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                AppCacheStorageCard(
                                    cacheSummary = cache,
                                    onClearStream = { deviceCapabilitiesViewModel.clearStreamPlaybackCache() },
                                    onClearArtwork = { deviceCapabilitiesViewModel.clearArtworkCache() },
                                    onClearTemp = { deviceCapabilitiesViewModel.clearTempFiles() },
                                    onClearUpdateApks = { deviceCapabilitiesViewModel.clearUpdateApks() },
                                    onClearOldBackups = { deviceCapabilitiesViewModel.clearOldAutoBackups() },
                                    onCleanAll = { deviceCapabilitiesViewModel.clearAllCaches() }
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }

                            ThemeSelectorItem(
                                label = stringResource(R.string.cache_limit_title),
                                description = stringResource(R.string.cache_limit_description),
                                options = mapOf(
                                    "0" to stringResource(R.string.a11y_toggle_off),
                                    "100" to stringResource(R.string.cache_limit_mb, 100),
                                    "250" to stringResource(R.string.cache_limit_mb, 250),
                                    "500" to stringResource(R.string.cache_limit_mb, 500),
                                    "1024" to stringResource(R.string.cache_limit_gb, 1),
                                    "2048" to stringResource(R.string.cache_limit_gb, 2)
                                ),
                                selectedKey = uiState.streamCacheLimitMb.toString(),
                                onSelectionChanged = {
                                    settingsViewModel.setStreamCacheLimitMb(it.toInt())
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Storage,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                },
                                modifier = Modifier.settingHighlight("item_data_storage_cache_limit", highlightKey)
                            )
                            Spacer(modifier = Modifier.height(10.dp))

                            SettingsSubsection(title = stringResource(R.string.setcat_create_backup)) {
                                ActionSettingsItem(
                                    title = stringResource(R.string.setcat_export_backup_title),
                                    subtitle = stringResource(
                                        R.string.setcat_export_backup_subtitle,
                                        buildBackupSelectionSummary(context, exportSections)
                                    ),
                                    icon = {
                                        Icon(
                                            painter = painterResource(R.drawable.outline_save_24),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    primaryActionLabel = stringResource(R.string.setcat_select_export),
                                    onPrimaryAction = { showExportDataDialog = true },
                                    enabled = !uiState.isDataTransferInProgress,
                                    modifier = Modifier.settingHighlight("item_backup_export", highlightKey)
                                )
                            }

                            SettingsSubsection(
                                title = stringResource(R.string.setup_restore_backup_title),
                            ) {
                                ActionSettingsItem(
                                    title = stringResource(R.string.setcat_import_backup_title),
                                    subtitle = stringResource(R.string.setcat_import_backup_subtitle),
                                    icon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Restore,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    primaryActionLabel = stringResource(R.string.setcat_select_restore),
                                    onPrimaryAction = { showImportFlow = true },
                                    enabled = !uiState.isDataTransferInProgress,
                                    modifier = Modifier.settingHighlight("item_backup_import", highlightKey)
                                )
                            }


                            SettingsSubsection(
                                title = stringResource(R.string.auto_backup_section)
                            ) {
                                ThemeSelectorItem(
                                    label = stringResource(R.string.auto_backup_title),
                                    description = stringResource(R.string.auto_backup_hint),
                                    options = mapOf(
                                        "0" to stringResource(R.string.a11y_toggle_off),
                                        "12" to stringResource(R.string.auto_backup_every_12_hours),
                                        "24" to stringResource(R.string.auto_backup_every_24_hours),
                                        "72" to stringResource(R.string.auto_backup_every_3_days),
                                        "168" to stringResource(R.string.auto_backup_every_week)
                                    ),
                                    selectedKey = if (uiState.autoBackupEnabled) uiState.autoBackupIntervalHours.toString() else "0",
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setAutoBackupInterval(key.toIntOrNull() ?: 0)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(R.drawable.rounded_upload_file_24),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    modifier = Modifier.settingHighlight("item_backup_auto_interval", highlightKey)
                                )
                                ActionSettingsItem(
                                    title = stringResource(R.string.auto_backup_last_backup),
                                    subtitle = if (uiState.autoBackupLastRunMs > 0) {
                                        formatAutoBackupDate(uiState.autoBackupLastRunMs)
                                    } else {
                                        stringResource(R.string.auto_backup_never_backed_up)
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = Icons.Rounded.History,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    primaryActionLabel = stringResource(
                                        if (uiState.isAutoBackupRunning) R.string.auto_backup_running
                                        else R.string.auto_backup_run_now
                                    ),
                                    onPrimaryAction = { settingsViewModel.runAutoBackupNow() },
                                    enabled = !uiState.isAutoBackupRunning && !uiState.isDataTransferInProgress,
                                    modifier = Modifier.settingHighlight("item_backup_auto_last", highlightKey)
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.cloud_downloads_title)) {
                                SettingsItem(
                                    title = stringResource(R.string.data_storage_manage_downloads_title),
                                    subtitle = stringResource(R.string.cloud_downloads_settings_subtitle),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.CloudDownload,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = stringResource(R.string.cd_open),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    modifier = Modifier.settingHighlight("item_cloud_downloads", highlightKey),
                                    onClick = { navController.navigateSafely(Screen.CloudDownloads.route) }
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.dictionaries_title)) {
                                SettingsItem(
                                    title = stringResource(R.string.dictionaries_title),
                                    subtitle = stringResource(R.string.dictionaries_subtitle),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Translate,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = stringResource(R.string.cd_open),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    modifier = Modifier.settingHighlight("item_dictionaries", highlightKey),
                                    onClick = { navController.navigateSafely(Screen.Dictionaries.route) }
                                )
                            }

                        }
                        SettingsCategory.DEVELOPER -> {
                            SettingsSubsection(title = stringResource(R.string.setcat_experiments)) {
                                SettingsItem(
                                    title = stringResource(R.string.setcat_experimental_title),
                                    subtitle = stringResource(R.string.setcat_experimental_subtitle),
                                    leadingIcon = { Icon(Icons.Rounded.Science, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { Icon(Icons.Rounded.ChevronRight, stringResource(R.string.cd_open), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = { navController.navigateSafely(Screen.Experimental.createRoute()) }
                                )
                                SettingsItem(
                                    title = stringResource(R.string.setcat_test_setup_title),
                                    subtitle = stringResource(R.string.setcat_test_setup_subtitle),
                                    leadingIcon = { Icon(Icons.Rounded.Science, null, tint = MaterialTheme.colorScheme.tertiary) },
                                    modifier = Modifier.settingHighlight("item_developer_test_setup", highlightKey),
                                    onClick = {
                                        settingsViewModel.resetSetupFlow()
                                    }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_include_prereleases_title),
                                    subtitle = if (uiState.includePrereleases) stringResource(R.string.setcat_include_prereleases_enabled) else stringResource(R.string.setcat_include_prereleases_disabled),
                                    leadingIcon = { Icon(Icons.Rounded.Science, null, tint = MaterialTheme.colorScheme.secondary) },
                                    checked = uiState.includePrereleases,
                                    onCheckedChange = { settingsViewModel.setIncludePrereleases(it) },
                                    modifier = Modifier.settingHighlight("item_notifications_include_prereleases", highlightKey)
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_allow_insecure_connections_title),
                                    subtitle = if (uiState.allowInsecureConnections) stringResource(R.string.setcat_allow_insecure_connections_enabled) else stringResource(R.string.setcat_allow_insecure_connections_disabled),
                                    leadingIcon = { Icon(Icons.Rounded.Security, null, tint = MaterialTheme.colorScheme.secondary) },
                                    checked = uiState.allowInsecureConnections,
                                    onCheckedChange = { settingsViewModel.setAllowInsecureConnections(it) },
                                    modifier = Modifier.settingHighlight("item_developer_allow_insecure_connections", highlightKey)
                                )

                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_maintenance)) {
                                ActionSettingsItem(
                                    title = stringResource(R.string.setcat_force_stats_title),
                                    subtitle = stringResource(R.string.setcat_force_stats_subtitle),
                                    icon = { Icon(painterResource(R.drawable.rounded_monitoring_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    primaryActionLabel = stringResource(R.string.setcat_regenerate_stats_action),
                                    onPrimaryAction = { showRegenerateStatsDialog = true },
                                    modifier = Modifier.settingHighlight("item_developer_stats_regen", highlightKey)
                                )
                                ActionSettingsItem(
                                    title = stringResource(R.string.setcat_force_palette_title),
                                    subtitle = if (paletteRegenerateTargets.isEmpty()) {
                                        stringResource(R.string.setcat_force_palette_empty)
                                    } else {
                                        stringResource(R.string.setcat_force_palette_subtitle)
                                    },
                                    icon = { Icon(Icons.Outlined.Style, null, tint = MaterialTheme.colorScheme.secondary) },
                                    primaryActionLabel = if (isPaletteBulkRegenerateRunning) stringResource(R.string.setcat_regenerating) else stringResource(R.string.setcat_regenerate_all),
                                    onPrimaryAction = { showRegenerateAllPalettesDialog = true },
                                    secondaryActionLabel = stringResource(R.string.setcat_choose_song),
                                    onSecondaryAction = { showPaletteRegenerateSheet = true },
                                    enabled = paletteRegenerateTargets.isNotEmpty() && !isAnyPaletteRegenerateRunning,
                                    modifier = Modifier.settingHighlight("item_developer_palette_regen", highlightKey)
                                )
                                ActionSettingsItem(
                                    title = stringResource(R.string.setcat_clear_listening_history_title),
                                    subtitle = stringResource(R.string.setcat_clear_listening_history_subtitle),
                                    icon = { Icon(Icons.Rounded.History, null, tint = MaterialTheme.colorScheme.error) },
                                    primaryActionLabel = stringResource(R.string.clear_all),
                                    onPrimaryAction = { showClearListeningHistoryDialog = true },
                                    modifier = Modifier.settingHighlight("item_developer_clear_listening_history", highlightKey)
                                )
                                ActionSettingsItem(
                                    title = stringResource(R.string.setcat_clear_search_history_title),
                                    subtitle = stringResource(R.string.setcat_clear_search_history_subtitle),
                                    icon = { Icon(Icons.Rounded.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
                                    primaryActionLabel = stringResource(R.string.clear_all),
                                    onPrimaryAction = { showClearSearchHistoryDialog = true },
                                    modifier = Modifier.settingHighlight("item_developer_clear_search_history", highlightKey)
                                )
                                SettingsItem(
                                    title = stringResource(R.string.setup_battery_optimization_title),
                                    subtitle = stringResource(R.string.setcat_battery_optimization_subtitle),
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.BatteryFull,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                        )
                                    },
                                    trailingIcon = { Icon(Icons.Rounded.ChevronRight, stringResource(R.string.cd_open), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    modifier = Modifier.settingHighlight("item_playback_battery_optimization", highlightKey),
                                    onClick = {
                                        if (BatteryOptimization.isIgnoringBatteryOptimizations(context)) {
                                            Toast.makeText(context, R.string.toast_battery_already_disabled, Toast.LENGTH_SHORT).show()
                                        } else {
                                            BatteryOptimization.requestIgnoreBatteryOptimizations(context)
                                        }
                                    }
                                )
                            }

                            SettingsSubsection(
                                title = stringResource(R.string.setcat_diagnostics),
                                addBottomSpace = false
                            ) {
                                SettingsItem(
                                    title = stringResource(R.string.setcat_trigger_crash_title),
                                    subtitle = stringResource(R.string.setcat_trigger_crash_subtitle),
                                    leadingIcon = { Icon(Icons.Outlined.Warning, null, tint = MaterialTheme.colorScheme.error) },
                                    modifier = Modifier.settingHighlight("item_developer_test_crash", highlightKey),
                                    onClick = { settingsViewModel.triggerTestCrash() }
                                )
                                SettingsItem(
                                    title = stringResource(R.string.setcat_share_crash_logs_title),
                                    subtitle = stringResource(R.string.setcat_share_crash_logs_subtitle),
                                    leadingIcon = { Icon(Icons.Rounded.Share, null, tint = MaterialTheme.colorScheme.secondary) },
                                    modifier = Modifier.settingHighlight("item_developer_share_crash_logs", highlightKey),
                                    onClick = {
                                        val crashLog = CrashHandler.getCrashLog()
                                        if (crashLog == null) {
                                            Toast.makeText(context, R.string.toast_no_crash_logs, Toast.LENGTH_SHORT).show()
                                        } else {
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.crash_report_share_subject))
                                                putExtra(Intent.EXTRA_TEXT, crashLog.getFullLog())
                                            }
                                            context.startActivity(
                                                Intent.createChooser(shareIntent, context.getString(R.string.crash_report_share_chooser)),
                                            )
                                        }
                                    }
                                )
                            }
                        }
                        SettingsCategory.ABOUT -> {
                            SettingsSubsection(
                                title = stringResource(R.string.setcat_application),
                                addBottomSpace = false
                            ) {
                                SettingsItem(
                                    title = stringResource(R.string.setcat_about_startune_title),
                                    subtitle = stringResource(R.string.setcat_about_startune_subtitle),
                                    leadingIcon = { Icon(Icons.Outlined.Info, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    modifier = Modifier.settingHighlight("item_about_app", highlightKey),
                                    onClick = { navController.navigateSafely("about") }
                                )
                                SettingsItem(
                                    title = stringResource(R.string.updates_title),
                                    subtitle = stringResource(R.string.updates_settings_subtitle),
                                    leadingIcon = { Icon(Icons.Rounded.SystemUpdate, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    modifier = Modifier.settingHighlight("item_updates", highlightKey),
                                    onClick = { navController.navigateSafely("updates") }
                                )
                            }
                        }
                        SettingsCategory.EQUALIZER -> {
                        }

                    }
               }
            }

            item {
                Spacer(Modifier.height(1.dp))
            }
        }

        if (collapseFraction > 0.95f) {
            ExpressiveScrollBar(
                listState = lazyListState,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(
                        top = minTopBarHeight + 12.dp,
                        bottom = MiniPlayerHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp,
                        end = 14.dp
                    )
            )
        }

        CollapsibleCommonTopBar(
            collapseFraction = collapseFraction,
            headerHeight = currentTopBarHeightDp,
            onBackClick = onBackClick,
            title = categoryTitle,
            maxLines = titleMaxLines
        )

        var isTransitioning by remember { mutableStateOf(true) }
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(com.startune.music.presentation.navigation.TRANSITION_DURATION.toLong())
            isTransitioning = false
        }
        
        if (isTransitioning) {
            Box(modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                   awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent()
                        }
                    }
                }
            )
        }
    }

    BackupTransferProgressDialogHost(progress = dataTransferProgress)

    if (showPaletteRegenerateSheet) {
        ModalBottomSheet(
            onDismissRequest = {
                if (!isAnyPaletteRegenerateRunning) {
                    showPaletteRegenerateSheet = false
                    paletteSongSearchQuery = ""
                }
            },
            sheetState = paletteRegenerateSheetState
        ) {
            PaletteRegenerateSongSheetContent(
                songs = filteredPaletteSongs,
                isRunning = isPaletteRegenerateRunning,
                searchQuery = paletteSongSearchQuery,
                onSearchQueryChange = { paletteSongSearchQuery = it },
                onClearSearch = { paletteSongSearchQuery = "" },
                onSongClick = { song ->
                    if (isAnyPaletteRegenerateRunning) return@PaletteRegenerateSongSheetContent
                    isPaletteRegenerateRunning = true
                    coroutineScope.launch {
                        val success = playerViewModel.forceRegenerateAlbumPaletteForSong(song)
                        isPaletteRegenerateRunning = false
                        if (success) {
                            showPaletteRegenerateSheet = false
                            paletteSongSearchQuery = ""
                            Toast.makeText(
                                context,
                                context.getString(R.string.dialog_palette_regenerated, song.title),
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            Toast.makeText(
                                context,
                                context.getString(R.string.dialog_palette_regenerate_failed, song.title),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            )
        }
    }

    if (showRegenerateAllPalettesDialog) {
        AlertDialog(
            icon = {
                Icon(
                    Icons.Outlined.Style,
                    null,
                    tint = if (isPaletteBulkRegenerateRunning) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondary
                    }
                )
            },
            title = {
                Text(
                    if (isPaletteBulkRegenerateRunning) {
                        stringResource(R.string.dialog_regenerating_palettes_title)
                    } else {
                        stringResource(R.string.dialog_regenerate_palettes_title)
                    }
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (isPaletteBulkRegenerateRunning) {
                            stringResource(R.string.dialog_regenerate_palettes_progress_body, paletteBulkTotalCount)
                        } else {
                            stringResource(R.string.dialog_regenerate_palettes_confirm_body, paletteRegenerateTargets.size)
                        }
                    )

                    if (isPaletteBulkRegenerateRunning) {
                        val progress = if (paletteBulkTotalCount > 0) {
                            paletteBulkCompletedCount.toFloat() / paletteBulkTotalCount.toFloat()
                        } else {
                            0f
                        }

                        LinearWavyProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )

                        Text(
                            text = stringResource(R.string.dialog_palette_progress_format, paletteBulkCompletedCount, paletteBulkTotalCount),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            onDismissRequest = {
                if (!isPaletteBulkRegenerateRunning) {
                    showRegenerateAllPalettesDialog = false
                }
            },
            confirmButton = {
                if (isPaletteBulkRegenerateRunning) {
                    TextButton(
                        onClick = {},
                        enabled = false
                    ) {
                        Text(stringResource(R.string.working_ellipsis), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    TextButton(
                        onClick = {
                            isPaletteBulkRegenerateRunning = true
                            paletteBulkCompletedCount = 0
                            paletteBulkTotalCount = paletteRegenerateTargets.size

                            coroutineScope.launch {
                                var successCount = 0
                                paletteRegenerateTargets.forEachIndexed { index, song ->
                                    if (playerViewModel.forceRegenerateAlbumPaletteForSong(song)) {
                                        successCount++
                                    }
                                    paletteBulkCompletedCount = index + 1
                                }

                                isPaletteBulkRegenerateRunning = false
                                showRegenerateAllPalettesDialog = false

                                val totalCount = paletteRegenerateTargets.size
                                Toast.makeText(
                                    context,
                                    if (successCount == totalCount) {
                                        context.getString(R.string.toast_regenerated_palettes_all, successCount)
                                    } else {
                                        context.getString(R.string.toast_regenerated_palettes_partial, successCount, totalCount)
                                    },
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    ) {
                        Text(stringResource(R.string.dialog_regenerate))
                    }
                }
            },
            dismissButton = {
                if (!isPaletteBulkRegenerateRunning) {
                    TextButton(
                        onClick = { showRegenerateAllPalettesDialog = false }
                    ) {
                        Text(stringResource(R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        )
    }
    
    if (showClearLyricsDialog) {
        AlertDialog(
            icon = { Icon(Icons.Outlined.Warning, null) },
            title = { Text(stringResource(R.string.dialog_reset_lyrics_title)) },
            text = { Text(stringResource(R.string.dialog_cannot_undo)) },
            onDismissRequest = { showClearLyricsDialog = false },
            confirmButton = { TextButton(onClick = { showClearLyricsDialog = false; playerViewModel.resetAllLyrics() }) { Text(stringResource(R.string.confirm), maxLines = 1, overflow = TextOverflow.Ellipsis) } },
            dismissButton = { TextButton(onClick = { showClearLyricsDialog = false }) { Text(stringResource(R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis) } }
        )
    }

    
    if (showRebuildDatabaseWarning) {
        AlertDialog(
            icon = { Icon(Icons.Outlined.Warning, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.dialog_rebuild_database_title)) },
            text = { Text(stringResource(R.string.dialog_rebuild_database_message)) },
            onDismissRequest = { showRebuildDatabaseWarning = false },
            confirmButton = { 
                TextButton(
                    onClick = { 
                        showRebuildDatabaseWarning = false
                        refreshRequested = true
                        syncRequestObservedRunning = false
                        syncIndicatorLabel = context.getString(R.string.sync_indicator_rebuilding)
                        Toast.makeText(context, context.getString(R.string.toast_rebuilding_database), Toast.LENGTH_SHORT).show()
                        settingsViewModel.rebuildDatabase() 
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { 
                    Text(stringResource(R.string.rebuild)) 
                } 
            },
            dismissButton = { TextButton(onClick = { showRebuildDatabaseWarning = false }) { Text(stringResource(R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis) } }
        )
    }

    if (showRegenerateStatsDialog) {
        AlertDialog(
            icon = { Icon(painterResource(R.drawable.rounded_monitoring_24), null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.dialog_regenerate_stats_title)) },
            text = { Text(stringResource(R.string.dialog_regenerate_stats_body)) },
            onDismissRequest = { showRegenerateStatsDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRegenerateStatsDialog = false
                        statsViewModel.forceRegenerateStats()
                        Toast.makeText(context, context.getString(R.string.toast_stats_regeneration_started), Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(stringResource(R.string.dialog_regenerate), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            dismissButton = { TextButton(onClick = { showRegenerateStatsDialog = false }) { Text(stringResource(R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis) } }
        )
    }

    if (showClearListeningHistoryDialog) {
        AlertDialog(
            icon = { Icon(Icons.Rounded.History, null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.dialog_clear_listening_history_title)) },
            text = { Text(stringResource(R.string.dialog_clear_listening_history_body)) },
            onDismissRequest = { showClearListeningHistoryDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearListeningHistoryDialog = false
                        settingsViewModel.clearListeningHistory()
                        Toast.makeText(context, context.getString(R.string.toast_listening_history_cleared), Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(stringResource(R.string.clear_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            dismissButton = { TextButton(onClick = { showClearListeningHistoryDialog = false }) { Text(stringResource(R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis) } }
        )
    }

    if (showClearSearchHistoryDialog) {
        AlertDialog(
            icon = { Icon(Icons.Rounded.DeleteForever, null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.dialog_clear_search_history_title)) },
            text = { Text(stringResource(R.string.dialog_clear_search_history_body)) },
            onDismissRequest = { showClearSearchHistoryDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearSearchHistoryDialog = false
                        settingsViewModel.clearSearchHistory()
                        Toast.makeText(context, context.getString(R.string.toast_search_history_cleared), Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(stringResource(R.string.clear_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            dismissButton = { TextButton(onClick = { showClearSearchHistoryDialog = false }) { Text(stringResource(R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis) } }
        )
    }

    if (showExportDataDialog) {
        BackupSectionSelectionDialog(
            operation = BackupOperationType.EXPORT,
            title = stringResource(R.string.setcat_export_backup_title),
            supportingText = stringResource(R.string.backup_dialog_supporting_export),
            selectedSections = exportSections,
            confirmLabel = stringResource(R.string.backup_confirm_export_pxpl),
            inProgress = uiState.isDataTransferInProgress,
            onDismiss = { showExportDataDialog = false },
            onSelectionChanged = { exportSections = it },
            onConfirm = {
                showExportDataDialog = false
                showExportEncryptionDialog = true
            }
        )
    }

    if (showExportEncryptionDialog) {
        BackupEncryptionDialog(
            onDismiss = { showExportEncryptionDialog = false },
            onConfirm = { passphrase ->
                showExportEncryptionDialog = false
                exportPassphrase = passphrase
                val fileName = context.getString(R.string.backup_file_name_format, System.currentTimeMillis())
                exportLauncher.launch(fileName)
            }
        )
    }

    val pendingEncryptedUri = uiState.pendingEncryptedBackupUri
    if (pendingEncryptedUri != null) {
        BackupPasswordPromptDialog(
            wrongPassword = uiState.wrongBackupPassword,
            isInspecting = uiState.isInspectingBackup,
            onDismiss = { settingsViewModel.dismissEncryptedBackupPrompt() },
            onConfirm = { password ->
                settingsViewModel.inspectBackupFile(Uri.parse(pendingEncryptedUri), password)
            }
        )
    }

    if (showImportFlow) {
        val restorePlan = uiState.restorePlan
        if (restorePlan != null && importFileUri != null) {
            ImportModuleSelectionDialog(
                plan = restorePlan,
                inProgress = uiState.isDataTransferInProgress,
                onDismiss = {
                    showImportFlow = false
                    importFileUri = null
                    settingsViewModel.clearRestorePlan()
                },
                onBack = {
                    importFileUri = null
                    settingsViewModel.clearRestorePlan()
                },
                onSelectionChanged = { settingsViewModel.updateRestorePlanSelection(it) },
                onConfirm = {
                    settingsViewModel.restoreFromPlan(importFileUri!!)
                    showImportFlow = false
                    importFileUri = null
                }
            )
        } else {
            ImportFileSelectionDialog(
                backupHistory = uiState.backupHistory,
                isInspecting = uiState.isInspectingBackup,
                onDismiss = {
                    showImportFlow = false
                    importFileUri = null
                    settingsViewModel.clearRestorePlan()
                },
                onBrowseFile = { importFilePicker.launch("*/*") },
                onHistoryItemSelected = { entry ->
                    val uri = entry.uri.toUri()
                    importFileUri = uri
                    settingsViewModel.inspectBackupFile(uri)
                },
                onRemoveHistoryEntry = { settingsViewModel.removeBackupHistoryEntry(it) }
            )
        }
    }
}

private fun formatAutoBackupDate(timestampMs: Long): String {
    return try {
        java.time.Instant.ofEpochMilli(timestampMs)
            .atZone(java.time.ZoneId.systemDefault())
            .toLocalDateTime()
            .format(
                java.time.format.DateTimeFormatter.ofPattern(
                    "d MMM yyyy, HH:mm",
                    java.util.Locale.getDefault()
                )
            )
    } catch (_: Exception) {
        ""
    }
}

private fun buildBackupSelectionSummary(context: Context, selected: Set<BackupSection>): String {
    if (selected.isEmpty()) return context.getString(R.string.backup_summary_none)
    val total = BackupSection.entries.size
    return if (selected.size == total) {
        context.getString(R.string.backup_summary_all)
    } else {
        context.getString(R.string.backup_summary_partial, selected.size, total)
    }
}

private fun backupSectionIconRes(section: BackupSection): Int {
    return section.iconRes
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BackupSectionSelectionDialog(
    operation: BackupOperationType,
    title: String,
    supportingText: String,
    selectedSections: Set<BackupSection>,
    confirmLabel: String,
    inProgress: Boolean,
    onDismiss: () -> Unit,
    onSelectionChanged: (Set<BackupSection>) -> Unit,
    onConfirm: () -> Unit
) {
    val listState = rememberLazyListState()
    val selectedCount = selectedSections.size
    val totalCount = BackupSection.entries.size
    val transitionState = remember { MutableTransitionState(false) }
    var shouldShowDialog by remember { mutableStateOf(true) }
    var onDialogHiddenAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    transitionState.targetState = shouldShowDialog

    fun closeDialog(afterClose: () -> Unit) {
        if (!shouldShowDialog) return
        onDialogHiddenAction = afterClose
        shouldShowDialog = false
    }

    LaunchedEffect(transitionState.currentState, transitionState.targetState) {
        if (!transitionState.currentState && !transitionState.targetState) {
            onDialogHiddenAction?.let { action ->
                onDialogHiddenAction = null
                action()
            }
        }
    }

    if (transitionState.currentState || transitionState.targetState) {
        Dialog(
            onDismissRequest = { closeDialog(onDismiss) },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            AnimatedVisibility(
                visibleState = transitionState,
                enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(animationSpec = tween(220)),
                exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(animationSpec = tween(200)),
                label = "backup_section_dialog"
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest
                ) {
                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        contentWindowInsets = WindowInsets.systemBars,
                        topBar = {
                            CenterAlignedTopAppBar(
                                title = {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 24.sp,
                                            textGeometricTransform = TextGeometricTransform(scaleX = 1.2f),
                                        ),
                                        fontFamily = RoundedSans,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                navigationIcon = {
                                    FilledIconButton(
                                        modifier = Modifier.padding(start = 6.dp),
                                        onClick = { closeDialog(onDismiss) },
                                        colors = IconButtonDefaults.filledIconButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                            contentColor = MaterialTheme.colorScheme.onSurface
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.cd_close)
                                        )
                                    }
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                                )
                            )
                        },
                        bottomBar = {
                            BottomAppBar(
                                windowInsets = WindowInsets.navigationBars,
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Absolute.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        FilledIconButton(
                                            onClick = { onSelectionChanged(BackupSection.entries.toSet()) },
                                            enabled = !inProgress,
                                            colors = IconButtonDefaults.filledIconButtonColors(
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.round_select_all_24),
                                                contentDescription = stringResource(R.string.cd_select_all)
                                            )
                                        }
                                        FilledIconButton(
                                            onClick = { onSelectionChanged(emptySet()) },
                                            enabled = !inProgress,
                                            colors = IconButtonDefaults.filledIconButtonColors(
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                contentColor = MaterialTheme.colorScheme.onSurface
                                            )
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.baseline_deselect_24),
                                                contentDescription = stringResource(R.string.cd_clear_selection)
                                            )
                                        }
                                    }

                                    ExtendedFloatingActionButton(
                                        onClick = { closeDialog(onConfirm) },
                                        modifier = Modifier
                                            .padding(end = 6.dp)
                                            .height(48.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        containerColor = if (operation == BackupOperationType.EXPORT) {
                                            MaterialTheme.colorScheme.tertiaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.primaryContainer
                                        },
                                        contentColor = if (operation == BackupOperationType.EXPORT) {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        }
                                    ) {
                                        if (inProgress) {
                                            LoadingIndicator(modifier = Modifier.height(20.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = if (operation == BackupOperationType.EXPORT) stringResource(R.string.backup_exporting) else stringResource(R.string.backup_importing),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        } else {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    painter = painterResource(
                                                        if (operation == BackupOperationType.EXPORT) {
                                                            R.drawable.outline_save_24
                                                        } else {
                                                            R.drawable.rounded_upload_file_24
                                                        }
                                                    ),
                                                    contentDescription = confirmLabel
                                                )

                                                Text(
                                                    text = if (operation == BackupOperationType.EXPORT) {
                                                        stringResource(R.string.setcat_export_backup_title)
                                                    } else {
                                                        stringResource(R.string.setcat_import_backup_title)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Column(
                            modifier = Modifier
                                .padding(innerPadding)
                                .fillMaxSize()
                                .padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.62f),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = supportingText,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = stringResource(R.string.backup_sections_selected_format, selectedCount, totalCount),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (inProgress) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            LoadingIndicator(modifier = Modifier.height(24.dp))
                                            Text(
                                                text = stringResource(R.string.backup_transfer_in_progress),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(BackupSection.entries, key = { it.key }) { section ->
                                    val isSelected = section in selectedSections
                                    BackupSectionSelectableCard(
                                        section = section,
                                        selected = isSelected,
                                        enabled = !inProgress,
                                        onToggle = {
                                            onSelectionChanged(
                                                if (isSelected) selectedSections - section else selectedSections + section
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
@Composable
private fun BackupSectionSelectableCard(
    section: BackupSection,
    selected: Boolean,
    enabled: Boolean,
    detail: ModuleRestoreDetail? = null,
    onToggle: () -> Unit
) {
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
        } else {
            Color.Transparent
        },
        label = "backup_section_border"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (selected) 2.5.dp else 1.dp,
        label = "backup_section_border_width"
    )
    val iconContainerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        label = "backup_section_icon_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "backup_section_icon_tint"
    )

    Surface(
        onClick = onToggle,
        enabled = enabled,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(width = borderWidth, color = borderColor),
        tonalElevation = if (selected) 2.dp else 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = iconContainerColor,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(backupSectionIconRes(section)),
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(section.labelRes),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = RoundedSans
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(section.descriptionRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                    if (detail != null && detail.entryCount > 0) {
                        Text(
                            text = stringResource(R.string.backup_entries_will_replace, detail.entryCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }

                Switch(
                    checked = selected,
                    onCheckedChange = { onToggle() },
                    enabled = enabled,
                    thumbContent = {
                        AnimatedContent(
                            targetState = selected,
                            transitionSpec = { fadeIn(tween(100)) togetherWith fadeOut(tween(100)) },
                            label = "switch_thumb_icon"
                        ) { isSelected ->
                            Icon(
                                imageVector = if (isSelected) Icons.Rounded.Check else Icons.Rounded.Close,
                                contentDescription = null,
                                modifier = Modifier.size(SwitchDefaults.IconSize)
                            )
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                        checkedIconColor = MaterialTheme.colorScheme.primary,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        uncheckedIconColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                )
            }
        }
    }
}

private const val BackupTransferDialogMinimumVisibilityMs = 1500L

@Composable
private fun BackupTransferProgressDialogHost(progress: BackupTransferProgressUpdate?) {
    var visibleProgress by remember { mutableStateOf<BackupTransferProgressUpdate?>(null) }
    var visibleSinceMs by remember { mutableStateOf(0L) }
    var isHoldingForMinimumTime by remember { mutableStateOf(false) }

    LaunchedEffect(progress) {
        if (progress != null) {
            if (visibleProgress == null || isHoldingForMinimumTime) {
                visibleSinceMs = SystemClock.elapsedRealtime()
            }
            isHoldingForMinimumTime = false
            visibleProgress = progress
            return@LaunchedEffect
        }

        val currentVisibleProgress = visibleProgress ?: return@LaunchedEffect
        isHoldingForMinimumTime = true
        val elapsed = SystemClock.elapsedRealtime() - visibleSinceMs
        val remaining = BackupTransferDialogMinimumVisibilityMs - elapsed
        if (remaining > 0) {
            delay(remaining)
        }
        if (visibleProgress == currentVisibleProgress) {
            visibleProgress = null
            visibleSinceMs = 0L
        }
        isHoldingForMinimumTime = false
    }

    visibleProgress?.let { currentProgress ->
        BackupTransferProgressDialog(progress = currentProgress)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BackupTransferProgressDialog(progress: BackupTransferProgressUpdate) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 300),
        label = "BackupTransferProgress"
    )
    val progressPercent = (animatedProgress * 100f).roundToInt().coerceIn(0, 100)
    val statusText = when (progress.operation) {
        BackupOperationType.EXPORT -> stringResource(R.string.backup_exporting)
        else -> stringResource(R.string.backup_importing)
    }
    val stepText = stringResource(
        R.string.setup_step_format,
        progress.step.coerceAtLeast(1),
        progress.totalSteps
    )

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (progress.operation == BackupOperationType.EXPORT) {
                        stringResource(R.string.backup_dialog_creating)
                    } else {
                        stringResource(R.string.backup_dialog_restoring)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold
                )

                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .padding(vertical = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LoadingIndicator(
                        modifier = Modifier
                            .fillMaxSize()
                            .scale(1.84f),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.ui_format_percent_d, progressPercent),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = MaterialTheme.typography.labelLarge.fontSize * 1.4f
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }

                LinearWavyProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )

                Text(
                    text = progress.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = stringResource(R.string.presentation_batch_f_status_bullet_step, statusText, stepText),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                AnimatedContent(
                    targetState = progress.detail,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "BackupStepDetail"
                ) { animatedDetail ->
                    Text(
                        text = animatedDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                progress.section?.let { section ->
                    Text(
                        text = stringResource(section.labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ImportFileSelectionDialog(
    backupHistory: ImmutableList<BackupHistoryEntry>,
    isInspecting: Boolean,
    onDismiss: () -> Unit,
    onBrowseFile: () -> Unit,
    onHistoryItemSelected: (BackupHistoryEntry) -> Unit,
    onRemoveHistoryEntry: (BackupHistoryEntry) -> Unit
) {
    val context = LocalContext.current
    val transitionState = remember { MutableTransitionState(false) }
    var shouldShowDialog by remember { mutableStateOf(true) }
    var onDialogHiddenAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    transitionState.targetState = shouldShowDialog

    fun closeDialog(afterClose: () -> Unit) {
        if (!shouldShowDialog) return
        onDialogHiddenAction = afterClose
        shouldShowDialog = false
    }

    LaunchedEffect(transitionState.currentState, transitionState.targetState) {
        if (!transitionState.currentState && !transitionState.targetState) {
            onDialogHiddenAction?.let { action ->
                onDialogHiddenAction = null
                action()
            }
        }
    }

    if (transitionState.currentState || transitionState.targetState) {
        Dialog(
            onDismissRequest = { closeDialog(onDismiss) },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            AnimatedVisibility(
                visibleState = transitionState,
                enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(animationSpec = tween(220)),
                exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(animationSpec = tween(200)),
                label = "import_file_selection_dialog"
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest
                ) {
                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        contentWindowInsets = WindowInsets.systemBars,
                        topBar = {
                            CenterAlignedTopAppBar(
                                title = {
                                    Text(
                                        text = stringResource(R.string.setcat_import_backup_title),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 24.sp,
                                            textGeometricTransform = TextGeometricTransform(scaleX = 1.2f),
                                        ),
                                        fontFamily = RoundedSans,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                navigationIcon = {
                                    FilledIconButton(
                                        modifier = Modifier.padding(start = 6.dp),
                                        onClick = { closeDialog(onDismiss) },
                                        colors = IconButtonDefaults.filledIconButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                            contentColor = MaterialTheme.colorScheme.onSurface
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.cd_close)
                                        )
                                    }
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                                )
                            )
                        },
                        bottomBar = {
                            BottomAppBar(
                                windowInsets = WindowInsets.navigationBars,
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ExtendedFloatingActionButton(
                                        onClick = onBrowseFile,
                                        modifier = Modifier.height(48.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ) {
                                        if (isInspecting) {
                                            LoadingIndicator(modifier = Modifier.height(20.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(R.string.import_inspecting),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        } else {
                                            Icon(
                                                painter = painterResource(R.drawable.rounded_upload_file_24),
                                                contentDescription = null
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(R.string.import_browse_file),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Column(
                            modifier = Modifier
                                .padding(innerPadding)
                                .fillMaxSize()
                                .padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.62f),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.import_backup_hint),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (backupHistory.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.import_recent_backups),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                                )
                            }

                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (backupHistory.isEmpty()) {
                                    item {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                                            shape = RoundedCornerShape(18.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(24.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Restore,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(36.dp),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                                )
                                                Text(
                                                    text = stringResource(R.string.import_no_recent_title),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = stringResource(R.string.import_no_recent_subtitle),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    items(backupHistory, key = { it.uri }) { entry ->
                                        BackupHistoryCard(
                                            entry = entry,
                                            context = context,
                                            onSelect = { onHistoryItemSelected(entry) },
                                            onRemove = { onRemoveHistoryEntry(entry) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupHistoryCard(
    entry: BackupHistoryEntry,
    context: Context,
    onSelect: () -> Unit,
    onRemove: () -> Unit
) {
    val unknownShort = stringResource(R.string.presentation_batch_f_unknown_short)
    val dateText = remember(entry.createdAt) {
        val sdf = java.text.SimpleDateFormat("MMM d, yyyy 'at' h:mm a", java.util.Locale.getDefault())
        sdf.format(java.util.Date(entry.createdAt))
    }
    val sizeText = remember(entry.sizeBytes) {
        if (entry.sizeBytes > 0) Formatter.formatShortFileSize(context, entry.sizeBytes) else ""
    }
    val moduleCount = entry.modules.size

    Surface(
        onClick = onSelect,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.rounded_upload_file_24),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = entry.displayName,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = RoundedSans
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = dateText +
                            if (sizeText.isNotEmpty()) {
                                stringResource(R.string.presentation_batch_f_dot_space_suffix, sizeText)
                            } else {
                                ""
                            },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.cd_remove_from_history),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(
                        R.string.backup_history_modules_line,
                        moduleCount,
                        entry.appVersion.ifEmpty { unknownShort },
                        entry.schemaVersion
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ImportModuleSelectionDialog(
    plan: RestorePlan,
    inProgress: Boolean,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onSelectionChanged: (Set<BackupSection>) -> Unit,
    onConfirm: () -> Unit
) {
    BackupModuleSelectionDialog(
        plan = plan,
        inProgress = inProgress,
        onDismiss = onDismiss,
        onBack = onBack,
        onSelectionChanged = onSelectionChanged,
        onConfirm = onConfirm
    )
}
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PaletteRegenerateSongSheetContent(
    songs: ImmutableList<Song>,
    isRunning: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSongClick: (Song) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.palette_force_regenerate_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(R.string.palette_force_regenerate_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
        )
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !isRunning,
            placeholder = { Text(stringResource(R.string.search_songs_by_title_artist_album)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(
                        onClick = onClearSearch,
                        enabled = !isRunning
                    ) {
                        Icon(Icons.Outlined.ClearAll, contentDescription = stringResource(R.string.cd_clear_search_query))
                    }
                }
            },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer
            )
        )

        if (isRunning) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LoadingIndicator(
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.palette_regenerating_progress),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp, max = 460.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (songs.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.search_no_songs_match),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(songs, key = { it.id }) { song ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !isRunning) { onSongClick(song) }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = song.displayArtist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (song.album.isNotBlank()) {
                                Text(
                                    text = song.album,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Optional-encryption step shown between section selection and the actual
 * export. Confirms with `null` for a plain backup or the passphrase when the
 * user enables encryption.
 */
@Composable
private fun BackupEncryptionDialog(
    onDismiss: () -> Unit,
    onConfirm: (String?) -> Unit
) {
    var encryptEnabled by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    val passwordTooShort = encryptEnabled && password.isNotEmpty() && password.length < 4
    val passwordsMismatch = encryptEnabled && confirmPassword.isNotEmpty() && password != confirmPassword
    val canConfirm = !encryptEnabled || (password.length >= 4 && password == confirmPassword)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_encrypt_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.backup_encrypt_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = encryptEnabled,
                        onCheckedChange = { encryptEnabled = it }
                    )
                }
                if (encryptEnabled) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.backup_password_hint)) },
                        singleLine = true,
                        isError = passwordTooShort,
                        supportingText = if (passwordTooShort) {
                            { Text(stringResource(R.string.backup_password_too_short)) }
                        } else null,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text(stringResource(R.string.backup_password_confirm_hint)) },
                        singleLine = true,
                        isError = passwordsMismatch,
                        supportingText = if (passwordsMismatch) {
                            { Text(stringResource(R.string.backup_password_mismatch)) }
                        } else null,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canConfirm,
                onClick = { onConfirm(if (encryptEnabled) password else null) }
            ) { Text(stringResource(R.string.backup_confirm_export_pxpl), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    )
}

/** Password prompt for opening an encrypted backup. */
@Composable
private fun BackupPasswordPromptDialog(
    wrongPassword: Boolean,
    isInspecting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!isInspecting) onDismiss() },
        title = { Text(stringResource(R.string.backup_encrypted_prompt_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.backup_encrypted_prompt_body),
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.backup_password_hint)) },
                    singleLine = true,
                    enabled = !isInspecting,
                    isError = wrongPassword,
                    supportingText = if (wrongPassword) {
                        { Text(stringResource(R.string.backup_wrong_password)) }
                    } else null,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                if (isInspecting) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        LoadingIndicator(modifier = Modifier.size(24.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = password.isNotEmpty() && !isInspecting,
                onClick = { onConfirm(password) }
            ) { Text(stringResource(R.string.backup_unlock), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        },
        dismissButton = {
            TextButton(enabled = !isInspecting, onClick = onDismiss) {
                Text(stringResource(R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    )
}

@Composable
private fun SettingsSubsectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 4.dp)
    )
}

@Composable
private fun SettingsSubsection(
    title: String,
    addBottomSpace: Boolean = true,
    content: @Composable () -> Unit
) {
    SettingsSubsectionHeader(title)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color.Transparent),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        content()
    }
    if (addBottomSpace) {
        Spacer(modifier = Modifier.height(10.dp))
    }
}
