package com.startune.music.presentation.screens

import com.startune.music.presentation.navigation.navigateSafely
import com.startune.music.presentation.navigation.navigateSafelyReplacing

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DockedSearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.startune.music.data.model.Album
import com.startune.music.data.model.Artist
import com.startune.music.data.model.ItemOptionsTarget
import com.startune.music.data.model.PlaybackSource
import com.startune.music.data.model.Playlist
import com.startune.music.data.model.SearchFilterType
import com.startune.music.data.model.SearchHistoryItem
import com.startune.music.data.model.SearchResultItem
import com.startune.music.data.model.Song
import com.startune.music.presentation.components.ExpressiveScrollBar
import com.startune.music.presentation.components.SmartImage
import com.startune.music.presentation.components.ExpressiveEmptyState
import com.startune.music.presentation.components.SmartImageListTargetSize
import com.startune.music.presentation.components.FavoritesToRevisitSection
import com.startune.music.presentation.components.FreshFindsSection
import com.startune.music.presentation.components.RecentlyPlayedSection
import com.startune.music.presentation.components.CollectionOptionsBottomSheet
import com.startune.music.presentation.components.ItemMoreOptionsButton
import com.startune.music.presentation.components.SongInfoBottomSheet
import com.startune.music.presentation.components.PlaylistMultiSelectionBottomSheet
import com.startune.music.presentation.components.SongMultiSelectionHost
import com.startune.music.presentation.model.RecentlyPlayedSongUiModel
import com.startune.music.presentation.selection.dragToSelect
import com.startune.music.presentation.selection.rememberDragToSelectState
import com.startune.music.presentation.components.subcomps.SelectionActionRow
import com.startune.music.presentation.components.subcomps.SelectionCountPill
import androidx.compose.ui.zIndex
import com.startune.music.presentation.viewmodel.PlayerViewModel
import com.startune.music.ui.theme.LocalStartuneDarkTheme
import com.startune.music.presentation.components.AutoScrollingText
import com.startune.music.presentation.components.albumTitleMarquee
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusModifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavHostController
import com.startune.music.R
import com.startune.music.data.repository.MusicRepository
import com.startune.music.presentation.components.MiniPlayerHeight
import com.startune.music.presentation.components.PlaylistBottomSheet
import com.startune.music.presentation.components.PlaylistCover
import com.startune.music.presentation.components.resolveMainScreenBottomGradientHeight
import com.startune.music.presentation.components.resolveNavBarOccupiedHeight
import com.startune.music.presentation.navigation.Screen
import com.startune.music.presentation.viewmodel.PlaylistViewModel
import com.startune.music.utils.formatSongCount
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import timber.log.Timber
import com.startune.music.presentation.components.subcomps.EnhancedSongListItem
import androidx.compose.ui.res.stringResource

private data class SearchUiSlice(
    val selectedSearchFilter: SearchFilterType = SearchFilterType.ALL,
    val searchResults: ImmutableList<SearchResultItem> = persistentListOf(),
    val searchHistory: ImmutableList<SearchHistoryItem> = persistentListOf()
)

private const val SearchRecentlyAddedPreviewLimit = 8
private const val SearchFavoritesToRevisitPoolLimit = 20
private const val SearchFreshFindsPoolLimit = 20

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SearchScreen(
    paddingValues: PaddingValues,
    playerViewModel: PlayerViewModel = hiltViewModel(),
    playlistViewModel: PlaylistViewModel = hiltViewModel(),
    navController: NavHostController,
    onSearchBarActiveChange: (Boolean) -> Unit = {}
) {
    var searchQuery by rememberSaveable { mutableStateOf(playerViewModel.searchQuery) }
    val statusBarTopInset = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    val systemNavBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
    val bottomBarHeightDp = resolveNavBarOccupiedHeight(systemNavBarInset, navBarCompactMode)
    val bottomGradientHeight = resolveMainScreenBottomGradientHeight(navBarCompactMode)
    var showPlaylistBottomSheet by remember { mutableStateOf(false) }
    var playlistSheetSongs by remember { mutableStateOf<ImmutableList<Song>?>(null) }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val searchUiState by remember(playerViewModel) {
        playerViewModel.playerUiState
            .map { uiState ->
                SearchUiSlice(
                    selectedSearchFilter = uiState.selectedSearchFilter,
                    searchResults = uiState.searchResults,
                    searchHistory = uiState.searchHistory
                )
            }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = SearchUiSlice())
    val currentFilter = searchUiState.selectedSearchFilter
    val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    // Bottom clearance for the browse page and the search history: the
    // Scaffold nav bar, plus the floating miniplayer when a song is
    // playing, plus breathing room. The miniplayer is an overlay, so the
    // Scaffold padding alone does not clear it. Same formula as HomeScreen.
    val searchBottomPadding = paddingValues.calculateBottomPadding() + 38.dp +
        if (stablePlayerState.currentSong != null) MiniPlayerHeight else 0.dp
    val allSongs by playerViewModel.allSongsFlow.collectAsStateWithLifecycle()
    val queueRecentlyAdded = stringResource(R.string.recently_added_title)
    val recentlyAddedSongs = remember(allSongs) {
        allSongs.sortedByDescending { it.dateAdded }.take(SearchRecentlyAddedPreviewLimit).toImmutableList()
    }
    val recentlyAddedUiModels = remember(recentlyAddedSongs) {
        recentlyAddedSongs.map { RecentlyPlayedSongUiModel(it, it.dateAdded) }.toImmutableList()
    }
    val favoriteSongIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()
    val playbackHistory by playerViewModel.playbackHistory.collectAsStateWithLifecycle()
    val queueFavoritesToRevisit = stringResource(R.string.mix_rule_forgotten_favorites_title)
    // Not favorites-only: the rule Iqbal gave was songs with a high play
    // count that have not been played in a long time, and he never said it
    // had to be the liked ones. The favorites-only filter was Babu's
    // addition, so it is gone: every song in the library qualifies.
    val favoritesToRevisitSongs = remember(allSongs, playbackHistory) {
        val playCounts = playbackHistory.groupingBy { it.songId }.eachCount()
        val lastPlayed = playbackHistory.groupBy { it.songId }
            .mapValues { (_, entries) -> entries.maxOf { it.timestamp } }
        allSongs.map { song -> song to (playCounts[song.id] ?: 0) }
            .filter { (_, playCount) -> playCount > 0 }
            .sortedByDescending { (_, playCount) -> playCount }
            .take(SearchFavoritesToRevisitPoolLimit)
            .sortedBy { (song, _) -> lastPlayed[song.id] ?: 0L }
            .map { (song, _) -> RecentlyPlayedSongUiModel(song, lastPlayed[song.id] ?: 0L) }
            .toImmutableList()
    }
    val favoritesToRevisitQueue = remember(favoritesToRevisitSongs) {
        favoritesToRevisitSongs.map { it.song }.toImmutableList()
    }
    val queueFreshFinds = stringResource(R.string.fresh_finds_title)
    val freshFindsSongs = remember(allSongs, playbackHistory) {
        val playCounts = playbackHistory.groupingBy { it.songId }.eachCount()
        val lastPlayed = playbackHistory.groupBy { it.songId }
            .mapValues { (_, entries) -> entries.maxOf { it.timestamp } }
        allSongs.map { song -> song to (playCounts[song.id] ?: 0) }
            .sortedBy { (_, playCount) -> playCount }
            .take(SearchFreshFindsPoolLimit)
            .sortedBy { (song, _) -> lastPlayed[song.id] ?: 0L }
            .map { (song, _) -> RecentlyPlayedSongUiModel(song, lastPlayed[song.id] ?: 0L) }
            .toImmutableList()
    }
    val freshFindsQueue = remember(freshFindsSongs) {
        freshFindsSongs.map { it.song }.toImmutableList()
    }
    val selectedSongForInfo by playerViewModel.selectedSongForInfo.collectAsStateWithLifecycle()
    var showSongInfoBottomSheet by remember { mutableStateOf(false) }
    var itemOptionsTarget by remember { mutableStateOf<ItemOptionsTarget?>(null) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val searchInputFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        onSearchBarActiveChange(false)
    }

    LaunchedEffect(playerViewModel, keyboardController) {
        playerViewModel.searchNavDoubleTapEvents.collect {
            delay(40L)
            searchInputFocusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    // A filter change re-runs the query inside the search holder, so only the query restarts it.
    LaunchedEffect(searchQuery) {
        playerViewModel.performSearch(searchQuery)
    }
    val searchResults = searchUiState.searchResults
    val handleSongMoreOptionsClick: (Song) -> Unit = { song ->
        playerViewModel.selectSongForInfo(song)
        showSongInfoBottomSheet = true
    }

    val searchbarCornerRadius = 28.dp

    val dm = LocalStartuneDarkTheme.current

    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val onPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer
    val gradientColorsDark = remember(primaryContainer) {
        listOf(primaryContainer.copy(alpha = 0.5f), Color.Transparent).toImmutableList()
    }
    val gradientColorsLight = remember(onPrimaryContainer) {
        listOf(onPrimaryContainer.copy(alpha = 0.2f), Color.Transparent).toImmutableList()
    }

    val gradientColors = if (dm) gradientColorsDark else gradientColorsLight

    val gradientBrush = remember(gradientColors) {
        Brush.verticalGradient(colors = gradientColors)
    }
    val colorScheme = MaterialTheme.colorScheme
    val bottomGradientBrush = remember(colorScheme.surfaceContainerLowest) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color.Transparent,
                0.2f to Color.Transparent,
                0.8f to colorScheme.surfaceContainerLowest,
                1.0f to colorScheme.surfaceContainerLowest
            )
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            onSearchBarActiveChange(false)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {

        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, top = statusBarTopInset + 12.dp, end = 16.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val searchBarInputFieldColors = SearchBarDefaults.inputFieldColors(
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    cursorColor = MaterialTheme.colorScheme.primary
                )

                Box(
                    Modifier
                        .weight(1f)
                        .background(color = Color.Transparent)
                ) {
                    DockedSearchBar(
                        inputField = {
                            SearchBarDefaults.InputField(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(searchInputFocusRequester),
                                query = searchQuery,
                                onQueryChange = {
                                    searchQuery = it
                                    playerViewModel.updateSearchQuery(it)
                                },
                                onSearch = { query ->
                                    if (query.isNotBlank()) {
                                        playerViewModel.onSearchQuerySubmitted(query)
                                    }
                                    keyboardController?.hide()
                                },
                                expanded = false,
                                onExpandedChange = {},
                                placeholder = {
                                    Text(
                                        stringResource(R.string.search_placeholder),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = stringResource(R.string.search),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                trailingIcon = {
                                    if (searchQuery.isNotBlank()) {
                                        IconButton(
                                            onClick = {
                                                searchQuery = ""
                                                playerViewModel.updateSearchQuery("")
                                            },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
                                                )
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = stringResource(R.string.cd_clear_search_query),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                },
                                colors = searchBarInputFieldColors
                            )
                        },
                        expanded = false,
                        onExpandedChange = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(searchbarCornerRadius)),
                        colors = SearchBarDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                            dividerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                            inputFieldColors = searchBarInputFieldColors
                        ),
                        content = {}
                    )
                }

                FilledIconButton(
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    onClick = { navController.navigateSafely(Screen.Settings.route) }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.rounded_settings_24),
                        contentDescription = stringResource(R.string.settings_top_bar_title)
                    )
                }
            }

            val showBrowseMode by remember(searchQuery) { derivedStateOf { searchQuery.isBlank() } }
            AnimatedContent(
                targetState = showBrowseMode,
                transitionSpec = {
                    val switchingToBrowse = targetState
                    val enter = fadeIn(animationSpec = tween(durationMillis = 320, delayMillis = 70)) +
                        slideInVertically(animationSpec = tween(durationMillis = 320)) { fullHeight ->
                            if (switchingToBrowse) -fullHeight / 10 else fullHeight / 10
                        }
                    val exit = fadeOut(animationSpec = tween(durationMillis = 220)) +
                        slideOutVertically(animationSpec = tween(durationMillis = 220)) { fullHeight ->
                            if (switchingToBrowse) fullHeight / 12 else -fullHeight / 12
                        }
                    (enter togetherWith exit).using(SizeTransform(clip = false))
                },
                label = "search_mode_transition"
            ) { isBrowseMode ->
                if (isBrowseMode) {
                    Column(
                        modifier = Modifier.fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(top = 4.dp, bottom = searchBottomPadding),
                        verticalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        if (recentlyAddedSongs.isNotEmpty()) {
                            RecentlyPlayedSection(
                                songs = recentlyAddedUiModels,
                                onSongClick = { song ->
                                    playerViewModel.playSongs(
                                        songsToPlay = recentlyAddedSongs,
                                        startSong = song,
                                        queueName = queueRecentlyAdded
                                    )
                                },
                                onSongLongClick = handleSongMoreOptionsClick,
                                onOpenAllClick = { navController.navigateSafely(Screen.RecentlyAdded.route) },
                                currentSongId = stablePlayerState.currentSong?.id,
                                isPlaying = stablePlayerState.isPlaying,
                                title = stringResource(R.string.recently_added_title)
                            )
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                ExpressiveEmptyState(
                                    iconRes = R.drawable.rounded_music_off_24,
                                    titleRes = R.string.recently_added_empty_title,
                                    subtitleRes = R.string.recently_added_empty_subtitle
                                )
                            }
                        }
                        if (favoritesToRevisitSongs.isNotEmpty()) {
                            FavoritesToRevisitSection(
                                songs = favoritesToRevisitSongs,
                                onSongClick = { song ->
                                    if (favoritesToRevisitQueue.isNotEmpty()) {
                                        playerViewModel.playSongs(
                                            songsToPlay = favoritesToRevisitQueue,
                                            startSong = song,
                                            queueName = queueFavoritesToRevisit,
                                            playbackSource = PlaybackSource.ForgottenFavorites(queueFavoritesToRevisit)
                                        )
                                    }
                                },
                                onSongLongClick = handleSongMoreOptionsClick,
                                onPlayAllClick = {
                                    if (favoritesToRevisitQueue.isNotEmpty()) {
                                        playerViewModel.playSongs(
                                            songsToPlay = favoritesToRevisitQueue,
                                            startSong = favoritesToRevisitQueue.first(),
                                            queueName = queueFavoritesToRevisit,
                                            playbackSource = PlaybackSource.ForgottenFavorites(queueFavoritesToRevisit)
                                        )
                                    }
                                },
                                currentSongId = stablePlayerState.currentSong?.id,
                                isPlaying = stablePlayerState.isPlaying
                            )
                        }
                        if (freshFindsSongs.isNotEmpty()) {
                            FreshFindsSection(
                                songs = freshFindsSongs,
                                onSongClick = { song ->
                                    if (freshFindsQueue.isNotEmpty()) {
                                        playerViewModel.playSongs(
                                            songsToPlay = freshFindsQueue,
                                            startSong = song,
                                            queueName = queueFreshFinds,
                                            playbackSource = PlaybackSource.FreshFinds(queueFreshFinds)
                                        )
                                    }
                                },
                                onSongLongClick = handleSongMoreOptionsClick,
                                onPlayAllClick = {
                                    if (freshFindsQueue.isNotEmpty()) {
                                        playerViewModel.playSongs(
                                            songsToPlay = freshFindsQueue,
                                            startSong = freshFindsQueue.first(),
                                            queueName = queueFreshFinds,
                                            playbackSource = PlaybackSource.FreshFinds(queueFreshFinds)
                                        )
                                    }
                                },
                                currentSongId = stablePlayerState.currentSong?.id,
                                isPlaying = stablePlayerState.isPlaying
                            )
                        }
                    }
                } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp)
            ) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    SearchFilterChip(SearchFilterType.ALL, currentFilter, playerViewModel)
                    SearchFilterChip(SearchFilterType.SONGS, currentFilter, playerViewModel)
                    SearchFilterChip(SearchFilterType.ALBUMS, currentFilter, playerViewModel)
                    SearchFilterChip(SearchFilterType.ARTISTS, currentFilter, playerViewModel)
                    SearchFilterChip(SearchFilterType.PLAYLISTS, currentFilter, playerViewModel)
                    SearchFilterChip(SearchFilterType.LYRICS, currentFilter, playerViewModel)
                }
                Crossfade(
                    targetState = searchResults.isEmpty(),
                    animationSpec = tween(durationMillis = 190),
                    label = "search_results_fade"
                ) { isEmpty ->
                    if (isEmpty && searchQuery.isBlank() && searchUiState.searchHistory.isNotEmpty()) {
                        SearchHistoryList(
                            historyItems = searchUiState.searchHistory,
                            onHistoryClick = { query ->
                                searchQuery = query
                                playerViewModel.updateSearchQuery(query)
                                playerViewModel.onSearchQuerySubmitted(query)
                            },
                            onHistoryDelete = { playerViewModel.deleteSearchHistoryItem(it) },
                            onClearAllHistory = { playerViewModel.clearSearchHistory() },
                            bottomPadding = searchBottomPadding
                        )
                    } else if (isEmpty) {
                        EmptySearchResults(
                            searchQuery = searchQuery,
                            colorScheme = colorScheme
                        )
                    } else {
                        SearchResultsList(
                            selectedFilter = currentFilter,
                            results = searchResults,
                            searchQuery = searchQuery,
                            playerViewModel = playerViewModel,
                            playlistViewModel = playlistViewModel,
                            onItemSelected = {
                                if (searchQuery.isNotBlank()) {
                                    playerViewModel.onSearchQuerySubmitted(searchQuery)
                                }
                            },
                            currentPlayingSongId = stablePlayerState.currentSong?.id,
                            isPlaying = stablePlayerState.isPlaying,
                            onSongMoreOptionsClick = handleSongMoreOptionsClick,
                            onItemMoreOptionsClick = { itemOptionsTarget = it },
                            navController = navController
                        )
                    }
                }
            }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .height(bottomGradientHeight)
                .background(brush = bottomGradientBrush)
        )
    }

    if (showSongInfoBottomSheet && selectedSongForInfo != null) {
        val currentSong = selectedSongForInfo
        val isFavorite = remember(currentSong?.id, favoriteSongIds) {
            derivedStateOf {
                currentSong?.let { favoriteSongIds.contains(it.id) }
            }
        }.value ?: false
        val removeFromListTrigger = remember(currentSong) {
            {
                searchQuery = "$searchQuery "
            }
        }

        if (currentSong != null) {
            SongInfoBottomSheet(
                song = currentSong,
                isFavorite = isFavorite,
                removeFromListTrigger = removeFromListTrigger,
                onToggleFavorite = {
                    playerViewModel.toggleFavoriteSpecificSong(currentSong)
                },
                onDismiss = { showSongInfoBottomSheet = false },
                onPlaySong = {
                    playerViewModel.showAndPlaySong(currentSong)
                    showSongInfoBottomSheet = false
                },
                onAddToQueue = {
                    playerViewModel.addSongToQueue(currentSong)
                    showSongInfoBottomSheet = false
                },
                onAddNextToQueue = {
                    playerViewModel.addSongNextToQueue(currentSong)
                    showSongInfoBottomSheet = false
                },
                onAddToPlayList = {
                    showPlaylistBottomSheet = true;
                },
                onDeleteFromDevice = playerViewModel::deleteFromDevice,
                onNavigateToAlbum = {
                    navController.navigateSafelyReplacing(
                        route = Screen.AlbumDetail.createRoute(currentSong.albumId),
                        patternToPop = Screen.AlbumDetail.route
                    )
                    showSongInfoBottomSheet = false
                },
                onNavigateToArtist = {
                    navController.navigateSafelyReplacing(
                        route = Screen.ArtistDetail.createRoute(currentSong.artistId),
                        patternToPop = Screen.ArtistDetail.route
                    )
                    showSongInfoBottomSheet = false
                },
                onNavigateToArtistById = { artistId ->
                    navController.navigateSafelyReplacing(
                        route = Screen.ArtistDetail.createRoute(artistId),
                        patternToPop = Screen.ArtistDetail.route
                    )
                    showSongInfoBottomSheet = false
                },
                onNavigateToGenre = {
                    currentSong.genre?.let {
                        navController.navigateSafely(Screen.GenreDetail.createRoute(java.net.URLEncoder.encode(it, "UTF-8")))
                    }
                    showSongInfoBottomSheet = false
                },
                onEditSong = { newTitle, newArtist, newAlbum, newAlbumArtist, newComposer, newGenre, newLyrics, newTrackNumber, newDiscNumber, replayGainTrackGainDb, replayGainAlbumGainDb, coverArtUpdate, customMetadataChanges ->
                    playerViewModel.editSongMetadata(
                        currentSong,
                        newTitle,
                        newArtist,
                        newAlbum,
                        newAlbumArtist,
                        newComposer,
                        newGenre,
                        newLyrics,
                        newTrackNumber,
                        newDiscNumber,
                        replayGainTrackGainDb,
                        replayGainAlbumGainDb,
                        coverArtUpdate,
                        customMetadataChanges
                    )
                },
            )
            if (showPlaylistBottomSheet) {
                val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()

                PlaylistBottomSheet(
                    playlistUiState = playlistUiState,
                    songs = playlistSheetSongs ?: persistentListOf(currentSong),
                    onDismiss = { showPlaylistBottomSheet = false; playlistSheetSongs = null },
                    bottomBarHeight = bottomBarHeightDp,
                    playerViewModel = playerViewModel,
                )
            }

        }
    }

    itemOptionsTarget?.let { target ->
        CollectionOptionsBottomSheet(
            target = target,
            playerViewModel = playerViewModel,
            onDismiss = { itemOptionsTarget = null }
        )
    }
}

@Composable
fun SearchResultSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp, horizontal = 4.dp)
    )
}

@Composable
fun SearchHistoryList(
    historyItems: ImmutableList<SearchHistoryItem>,
    onHistoryClick: (String) -> Unit,
    onHistoryDelete: (String) -> Unit,
    onClearAllHistory: () -> Unit,
    bottomPadding: Dp = 0.dp
) {
    val localDensity = LocalDensity.current
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp, horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.recent_searches),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (historyItems.isNotEmpty()) {
                TextButton(onClick = onClearAllHistory) {
                    Text(stringResource(R.string.clear_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = bottomPadding,
            )
        ) {
            items(historyItems, key = { "history_${it.id ?: it.query}" }, contentType = { "search_history" }) { item ->
                SearchHistoryListItem(
                    item = item,
                    onHistoryClick = onHistoryClick,
                    onHistoryDelete = onHistoryDelete
                )
            }
        }
    }
}

@Composable
fun SearchHistoryListItem(
    item: SearchHistoryItem,
    onHistoryClick: (String) -> Unit,
    onHistoryDelete: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) { detectTapGestures(onTap = { onHistoryClick(item.query) }) }
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
                imageVector = Icons.Rounded.History,
                contentDescription = stringResource(R.string.cd_search_history_icon),
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(12.dp))
            AutoScrollingText(
                text = item.query,
                style = MaterialTheme.typography.bodyLarge,
                gradientEdgeColor = MaterialTheme.colorScheme.surface,
            )
        }
        IconButton(onClick = { onHistoryDelete(item.query) }) {
            Icon(
                imageVector = Icons.Rounded.DeleteForever,
                contentDescription = stringResource(R.string.cd_delete_search_history_item),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
    }
}


@Composable
fun EmptySearchResults(searchQuery: String, colorScheme: ColorScheme) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = stringResource(R.string.cd_no_search_results),
            modifier = Modifier
                .size(80.dp)
                .padding(bottom = 16.dp),
            tint = colorScheme.primary.copy(alpha = 0.6f)
        )

        Text(
            text = if (searchQuery.isNotBlank()) {
                stringResource(R.string.search_no_results_for_query, searchQuery)
            } else {
                stringResource(R.string.search_nothing_found)
            },
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.search_try_different_or_filters),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )
    }
}


@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun SearchResultsList(
    selectedFilter: SearchFilterType,
    results: ImmutableList<SearchResultItem>,
    searchQuery: String,
    playerViewModel: PlayerViewModel,
    playlistViewModel: PlaylistViewModel = hiltViewModel(),
    onItemSelected: () -> Unit,
    currentPlayingSongId: String?,
    isPlaying: Boolean,
    onSongMoreOptionsClick: (Song) -> Unit,
    onItemMoreOptionsClick: (ItemOptionsTarget) -> Unit,
    navController: NavHostController
) {
    val localDensity = LocalDensity.current
    val playerStableState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()

    if (results.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(stringResource(R.string.search_no_results_found), style = MaterialTheme.typography.bodyLarge)
        }
        return
    }

    val groupedResults = remember(results) {
        results.groupBy { item ->
            when (item) {
                is SearchResultItem.SongItem -> SearchFilterType.SONGS
                is SearchResultItem.AlbumItem -> SearchFilterType.ALBUMS
                is SearchResultItem.ArtistItem -> SearchFilterType.ARTISTS
                is SearchResultItem.PlaylistItem -> SearchFilterType.PLAYLISTS
            }
        }
    }
    // Another filter, or results with another set of sections, get a fresh scroll state and open
    // at the top. The old state would keep the previous first visible item in place: going from
    // Albums back to All opened at the Albums header, songs hidden above it. The filter is keyed
    // on its own because both filters can return the same sections, such as Songs and All for a
    // query that only matches song titles. The sections stay keyed too: the filter changes before
    // the query re-run with it delivers its results, and those can add sections above the old ones.
    val sectionTypes = remember(groupedResults) { groupedResults.keys }
    val listState = rememberSaveable(selectedFilter, sectionTypes, saver = LazyListState.Saver) {
        LazyListState()
    }

    val songResultsQueue = remember(groupedResults) {
        buildList {
            groupedResults[SearchFilterType.SONGS]
                ?.forEach { item ->
                    val song = (item as? SearchResultItem.SongItem)?.song ?: return@forEach
                    add(song)
                }
        }
    }
    val searchQueueName = remember(searchQuery) {
        searchQuery.trim()
            .takeIf { it.isNotEmpty() }
            ?.let { "Search: $it" }
            ?: "Search Results"
    }
    val onSongResultClick = remember(playerViewModel, onItemSelected, songResultsQueue, searchQueueName) {
        { song: Song ->
            val playbackQueue = if (songResultsQueue.any { it.id == song.id }) {
                songResultsQueue
            } else {
                listOf(song)
            }
            playerViewModel.showAndPlaySong(song, playbackQueue, searchQueueName, playbackSource = PlaybackSource.Search(searchQuery))
            onItemSelected()
        }
    }

    val multiSelectionState = playerViewModel.multiSelectionStateHolder
    val selectedSongs by multiSelectionState.selectedSongs.collectAsStateWithLifecycle()
    val isSongSelectionMode by multiSelectionState.isSelectionMode.collectAsStateWithLifecycle()
    val selectedSongIds by multiSelectionState.selectedSongIds.collectAsStateWithLifecycle()
    val playlistSelectionState = playerViewModel.playlistSelectionStateHolder
    val selectedPlaylists by playlistSelectionState.selectedPlaylists.collectAsStateWithLifecycle()
    val isPlaylistSelectionMode by playlistSelectionState.isSelectionMode.collectAsStateWithLifecycle()
    val selectedPlaylistIds by playlistSelectionState.selectedPlaylistIds.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var showMultiSelectionSheet by remember { mutableStateOf(false) }
    var showPlaylistMultiSelectionSheet by remember { mutableStateOf(false) }
    var showMergePlaylistDialog by remember { mutableStateOf(false) }
    var pendingMergePlaylistIds by remember { mutableStateOf(emptyList<String>()) }
    var selectedAlbums by remember { mutableStateOf<ImmutableList<Album>>(persistentListOf()) }
    val selectedAlbumIds = remember(selectedAlbums) { selectedAlbums.map { it.id }.toSet() }
    val isAlbumSelectionMode = selectedAlbums.isNotEmpty()
    var selectedArtists by remember { mutableStateOf<ImmutableList<Artist>>(persistentListOf()) }
    val selectedArtistIds = remember(selectedArtists) { selectedArtists.map { it.id }.toSet() }
    val isArtistSelectionMode = selectedArtists.isNotEmpty()

    val albumItems = remember(groupedResults) {
        groupedResults[SearchFilterType.ALBUMS].orEmpty().mapNotNull { (it as? SearchResultItem.AlbumItem)?.album }
    }
    val artistItems = remember(groupedResults) {
        groupedResults[SearchFilterType.ARTISTS].orEmpty().mapNotNull { (it as? SearchResultItem.ArtistItem)?.artist }
    }
    val playlistItems = remember(groupedResults) {
        groupedResults[SearchFilterType.PLAYLISTS].orEmpty().mapNotNull { (it as? SearchResultItem.PlaylistItem)?.playlist }
    }
    val singleType = remember(groupedResults) { groupedResults.keys.singleOrNull() }
    val hasAnySelection = isSongSelectionMode || isAlbumSelectionMode || isArtistSelectionMode || isPlaylistSelectionMode

    val toggleAlbumSelection: (Album) -> Unit = { album ->
        multiSelectionState.clearSelection()
        selectedAlbums = if (selectedAlbumIds.contains(album.id)) {
            selectedAlbums.filterNot { it.id == album.id }.toImmutableList()
        } else {
            (selectedAlbums + album).toImmutableList()
        }
    }
    val toggleArtistSelection: (Artist) -> Unit = { artist ->
        multiSelectionState.clearSelection()
        selectedArtists = if (selectedArtistIds.contains(artist.id)) {
            selectedArtists.filterNot { it.id == artist.id }.toImmutableList()
        } else {
            (selectedArtists + artist).toImmutableList()
        }
    }

    BackHandler(enabled = hasAnySelection) {
        multiSelectionState.clearSelection()
        playlistSelectionState.clearSelection()
        selectedAlbums = persistentListOf()
        selectedArtists = persistentListOf()
    }
    LaunchedEffect(singleType, searchQuery) {
        multiSelectionState.clearSelection()
        playlistSelectionState.clearSelection()
        selectedAlbums = persistentListOf()
        selectedArtists = persistentListOf()
    }
    DisposableEffect(Unit) {
        onDispose {
            multiSelectionState.clearSelection()
            playlistSelectionState.clearSelection()
        }
    }

    val sectionOrder = listOf(
        SearchFilterType.SONGS,
        SearchFilterType.ALBUMS,
        SearchFilterType.ARTISTS,
        SearchFilterType.PLAYLISTS
    )

    val imePadding = WindowInsets.ime.getBottom(localDensity).dp
    val systemBarPaddingBottom = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding() + 94.dp

    val dragSelectState = rememberDragToSelectState<Song>()
    // The selection row (when present) and section headers share the list with the songs but
    // are not selectable, so each list index maps to its song, if any.
    val dragSelectRows = remember(groupedResults, singleType) {
        buildList<Song?> {
            if (singleType != null) add(null)
            sectionOrder.forEach { filterType ->
                val itemsForSection = groupedResults[filterType].orEmpty()
                if (itemsForSection.isNotEmpty()) {
                    add(null)
                    itemsForSection.forEach { add((it as? SearchResultItem.SongItem)?.song) }
                }
            }
        }
    }
    val dragSelectSongAt: (Int) -> Song? = remember(dragSelectRows) {
        { index -> dragSelectRows.getOrNull(index) }
    }
    // The keyboard, when open, covers the navigation bar and the mini player.
    val dragSelectBottomInset = if (imePadding <= 8.dp) MiniPlayerHeight + systemBarPaddingBottom else imePadding

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .clip(
                    RoundedCornerShape(
                        topStart = 28.dp,
                        topEnd = 28.dp
                    )
                )
                .dragToSelect(
                    state = dragSelectState,
                    listState = listState,
                    itemAt = dragSelectSongAt,
                    itemKey = Song::id,
                    selectedKeys = multiSelectionState.selectedSongIds::value,
                    onSelectionChange = multiSelectionState::applyDragSelection,
                    bottomInset = dragSelectBottomInset
                ),
        contentPadding = PaddingValues(
            top = 8.dp,
            bottom = if (imePadding <= 8.dp) (MiniPlayerHeight + systemBarPaddingBottom) else imePadding
        )
    ) {
        if (singleType != null) {
            item(key = "search_selection_row") {
                AnimatedVisibility(
                    visible = hasAnySelection,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                when (singleType) {
                    SearchFilterType.SONGS -> SelectionActionRow(
                        selectedCount = selectedSongs.size,
                        onSelectAll = { multiSelectionState.selectAll(songResultsQueue) },
                        onDeselect = { multiSelectionState.clearSelection() },
                        onOptionsClick = { showMultiSelectionSheet = true }
                    )
                    SearchFilterType.ALBUMS -> SelectionActionRow(
                        selectedCount = selectedAlbums.size,
                        onSelectAll = {
                            multiSelectionState.clearSelection()
                            selectedAlbums = (selectedAlbums + albumItems.filterNot { selectedAlbumIds.contains(it.id) }).toImmutableList()
                        },
                        onDeselect = {
                            selectedAlbums = persistentListOf()
                            multiSelectionState.clearSelection()
                        },
                        onOptionsClick = {
                            scope.launch {
                                val songs = playerViewModel.resolveAlbumSongsForBatchActions(selectedAlbums)
                                if (songs.isNotEmpty()) {
                                    multiSelectionState.replaceSelection(songs)
                                    showMultiSelectionSheet = true
                                }
                            }
                        }
                    )
                    SearchFilterType.ARTISTS -> SelectionActionRow(
                        selectedCount = selectedArtists.size,
                        onSelectAll = {
                            multiSelectionState.clearSelection()
                            selectedArtists = (selectedArtists + artistItems.filterNot { selectedArtistIds.contains(it.id) }).toImmutableList()
                        },
                        onDeselect = {
                            selectedArtists = persistentListOf()
                            multiSelectionState.clearSelection()
                        },
                        onOptionsClick = {
                            val snapshot = selectedArtists.toList()
                            val snapshotIds = snapshot.map { it.id }
                            scope.launch {
                                val songs = playerViewModel.resolveArtistSongsForBatchActions(snapshot)
                                if (songs.isNotEmpty() && selectedArtists.map { it.id } == snapshotIds) {
                                    multiSelectionState.replaceSelection(songs)
                                    showMultiSelectionSheet = true
                                }
                            }
                        }
                    )
                    SearchFilterType.PLAYLISTS -> SelectionActionRow(
                        selectedCount = selectedPlaylists.size,
                        onSelectAll = { playlistSelectionState.selectAll(playlistItems) },
                        onDeselect = { playlistSelectionState.clearSelection() },
                        onOptionsClick = { showPlaylistMultiSelectionSheet = true }
                    )
                    else -> Unit
                }
                }
            }
        }

        sectionOrder.forEach { filterType ->
            val itemsForSection = groupedResults[filterType] ?: emptyList()

            if (itemsForSection.isNotEmpty()) {
                item(key = "header_${filterType.name}") {
                    SearchResultSectionHeader(
                        title = stringResource(searchFilterLabelRes(filterType))
                    )
                }

                items(
                    count = itemsForSection.size,
                    key = { index ->
                        val item = itemsForSection[index]
                        when (item) {
                            is SearchResultItem.SongItem -> "song_${item.song.id}"
                            is SearchResultItem.AlbumItem -> "album_${item.album.id}"
                            is SearchResultItem.ArtistItem -> "artist_${item.artist.id}"
                            is SearchResultItem.PlaylistItem -> "playlist_${item.playlist.id}_${index}"
                        }
                    },
                    contentType = { index ->
                        when (itemsForSection[index]) {
                            is SearchResultItem.SongItem -> "search_song"
                            is SearchResultItem.AlbumItem -> "search_album"
                            is SearchResultItem.ArtistItem -> "search_artist"
                            is SearchResultItem.PlaylistItem -> "search_playlist"
                        }
                    }
                ) { index ->
                    val item = itemsForSection[index]
                    Box(modifier = Modifier.padding(bottom = 12.dp)) {
                        when (item) {
                            is SearchResultItem.SongItem -> {
                                EnhancedSongListItem(
                                    song = item.song,
                                    isPlaying = isPlaying,
                                    isCurrentSong = currentPlayingSongId == item.song.id,
                                    isSelected = selectedSongIds.contains(item.song.id),
                                    selectionIndex = if (isSongSelectionMode) multiSelectionState.getSelectionIndex(item.song.id) else null,
                                    isSelectionMode = isSongSelectionMode,
                                    onLongPress = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        multiSelectionState.toggleSelection(item.song)
                                        dragSelectState.onItemLongPressed(item.song)
                                    },
                                    onMoreOptionsClick = onSongMoreOptionsClick,
                                    onClick = {
                                        if (isSongSelectionMode) {
                                            multiSelectionState.toggleSelection(item.song)
                                        } else {
                                            onSongResultClick(item.song)
                                        }
                                    }
                                )
                            }

                            is SearchResultItem.AlbumItem -> {
                                val onPlayClick = remember(item.album, playerViewModel, onItemSelected) {
                                    {
                                        Timber.tag("SearchScreen")
                                            .d("Album clicked: ${item.album.title}")
                                        playerViewModel.playAlbum(item.album)
                                        onItemSelected()
                                    }
                                }
                                val onOpenClick = remember(
                                    item.album,
                                    playerViewModel, onItemSelected
                                ) {
                                    {
                                        navController.navigateSafelyReplacing(
                                            route = Screen.AlbumDetail.createRoute(item.album.id),
                                            patternToPop = Screen.AlbumDetail.route
                                        )
                                        onItemSelected()
                                    }
                                }
                                SearchResultAlbumItem(
                                    album = item.album,
                                    onPlayClick = onPlayClick,
                                    onOpenClick = onOpenClick,
                                    isSelected = selectedAlbumIds.contains(item.album.id),
                                    selectionIndex = if (isAlbumSelectionMode) {
                                        selectedAlbums.indexOfFirst { it.id == item.album.id }.takeIf { it >= 0 }?.plus(1)
                                    } else null,
                                    isSelectionMode = isAlbumSelectionMode,
                                    onLongPress = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        toggleAlbumSelection(item.album)
                                    },
                                    onSelectionToggle = { toggleAlbumSelection(item.album) },
                                    onMoreOptionsClick = { onItemMoreOptionsClick(ItemOptionsTarget.Album(item.album)) }
                                )
                            }

                            is SearchResultItem.ArtistItem -> {
                                val onPlayClick = remember(item.artist, playerViewModel, onItemSelected) {
                                    {
                                        Timber.tag("SearchScreen")
                                            .d("Artist clicked: ${item.artist.name}")
                                        playerViewModel.playArtist(item.artist)
                                        onItemSelected()
                                    }
                                }
                                val onOpenClick = remember(
                                    item.artist,
                                    playerViewModel, onItemSelected
                                ) {
                                    {
                                        navController.navigateSafelyReplacing(
                                            route = Screen.ArtistDetail.createRoute(item.artist.id),
                                            patternToPop = Screen.ArtistDetail.route
                                        )
                                        onItemSelected()
                                    }
                                }
                                SearchResultArtistItem(
                                    artist = item.artist,
                                    onPlayClick = onPlayClick,
                                    onOpenClick = onOpenClick,
                                    isSelected = selectedArtistIds.contains(item.artist.id),
                                    selectionIndex = if (isArtistSelectionMode) {
                                        selectedArtists.indexOfFirst { it.id == item.artist.id }.takeIf { it >= 0 }?.plus(1)
                                    } else null,
                                    isSelectionMode = isArtistSelectionMode,
                                    onLongPress = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        toggleArtistSelection(item.artist)
                                    },
                                    onSelectionToggle = { toggleArtistSelection(item.artist) },
                                    onMoreOptionsClick = { onItemMoreOptionsClick(ItemOptionsTarget.Artist(item.artist)) }
                                )
                            }

                            is SearchResultItem.PlaylistItem -> {
                                val playlistSongs by remember(item.playlist.songIds, playerViewModel) {
                                    playerViewModel.observeSongs(item.playlist.songIds)
                                        .map { it.toImmutableList() }
                                }.collectAsStateWithLifecycle(initialValue = persistentListOf())
                                val coroutineScope = rememberCoroutineScope()
                                val onPlayClick: () -> Unit = {
                                    coroutineScope.launch {
                                        val songs = playerViewModel.getSongs(item.playlist.songIds)
                                        if (songs.isNotEmpty()) {
                                            playerViewModel.playSongs(
                                                songs,
                                                songs.first(),
                                                item.playlist.name
                                            )
                                            if (playerStableState.isShuffleEnabled) playerViewModel.toggleShuffle()
                                        } else {
                                            playerViewModel.sendToast("Empty playlist")
                                        }
                                        onItemSelected()
                                    }
                                }
                                val onOpenClick = remember(
                                    item.playlist,
                                    playerViewModel, onItemSelected
                                ) {
                                    {
                                        navController.navigateSafely(Screen.PlaylistDetail.createRoute(item.playlist.id))
                                        onItemSelected()
                                    }
                                }
                                SearchResultPlaylistItem(
                                    playlist = item.playlist,
                                    playlistSongs = playlistSongs,
                                    onPlayClick = onPlayClick,
                                    onOpenClick = onOpenClick,
                                    isSelected = selectedPlaylistIds.contains(item.playlist.id),
                                    selectionIndex = if (isPlaylistSelectionMode) {
                                        playlistSelectionState.getSelectionIndex(item.playlist.id)
                                    } else null,
                                    isSelectionMode = isPlaylistSelectionMode,
                                    onLongPress = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        playlistSelectionState.toggleSelection(item.playlist)
                                    },
                                    onSelectionToggle = { playlistSelectionState.toggleSelection(item.playlist) },
                                    onMoreOptionsClick = { onItemMoreOptionsClick(ItemOptionsTarget.Playlist(item.playlist)) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
        ExpressiveScrollBar(
            listState = listState,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(
                    top = 12.dp,
                    bottom = if (imePadding <= 8.dp) (MiniPlayerHeight + systemBarPaddingBottom) else imePadding,
                    end = 14.dp
                )
        )

        SelectionCountPill(
            selectedCount = when (singleType) {
                SearchFilterType.SONGS -> selectedSongs.size
                SearchFilterType.ALBUMS -> selectedAlbums.size
                SearchFilterType.ARTISTS -> selectedArtists.size
                SearchFilterType.PLAYLISTS -> selectedPlaylists.size
                else -> 0
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(1f)
        )
    }

    SongMultiSelectionHost(
        playerViewModel = playerViewModel,
        multiSelectionState = multiSelectionState,
        showSheet = showMultiSelectionSheet,
        onDismiss = { showMultiSelectionSheet = false },
        onActionTaken = {
            selectedAlbums = persistentListOf()
            selectedArtists = persistentListOf()
        }
    )

    if (showPlaylistMultiSelectionSheet && selectedPlaylists.isNotEmpty()) {
        val activity = LocalActivity.current
        PlaylistMultiSelectionBottomSheet(
            selectedPlaylists = selectedPlaylists,
            playerViewModel = playerViewModel,
            onDismiss = { showPlaylistMultiSelectionSheet = false },
            onDeleteAll = {
                playlistViewModel.deletePlaylistsInBatch(selectedPlaylistIds.toList())
                showPlaylistMultiSelectionSheet = false
                playlistSelectionState.clearSelection()
            },
            onExportAll = {
                playlistViewModel.exportPlaylistsAsM3u(selectedPlaylistIds.toList())
                showPlaylistMultiSelectionSheet = false
                playlistSelectionState.clearSelection()
            },
            onMergeAll = {
                pendingMergePlaylistIds = selectedPlaylistIds.toList()
                showMergePlaylistDialog = true
                showPlaylistMultiSelectionSheet = false
            },
            onShareAll = {
                activity?.let { playlistViewModel.shareSelectedPlaylistsAsZip(selectedPlaylistIds.toList(), it) }
                showPlaylistMultiSelectionSheet = false
                playlistSelectionState.clearSelection()
            }
        )
    }

    if (showMergePlaylistDialog && pendingMergePlaylistIds.isNotEmpty()) {
        var mergePlaylistName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = {
                showMergePlaylistDialog = false
                pendingMergePlaylistIds = emptyList()
                mergePlaylistName = ""
            },
            title = { Text(stringResource(R.string.presentation_batch_d_merge_playlists_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.presentation_batch_d_merge_playlists_prompt))
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = mergePlaylistName,
                        onValueChange = { mergePlaylistName = it },
                        placeholder = { Text(stringResource(R.string.presentation_batch_d_merge_playlists_placeholder)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(
                            R.string.presentation_batch_d_merge_playlists_body,
                            pendingMergePlaylistIds.size
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (mergePlaylistName.isNotEmpty()) {
                            playlistViewModel.mergePlaylistsIntoOne(
                                pendingMergePlaylistIds,
                                mergePlaylistName
                            )
                            playlistSelectionState.clearSelection()
                            showMergePlaylistDialog = false
                            pendingMergePlaylistIds = emptyList()
                            mergePlaylistName = ""
                        }
                    }
                ) {
                    Text(stringResource(R.string.action_merge))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showMergePlaylistDialog = false
                    pendingMergePlaylistIds = emptyList()
                    mergePlaylistName = ""
                }) {
                    Text(stringResource(R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        )
    }
}

@Composable
private fun SearchSelectionBadge(
    isSelected: Boolean,
    selectionIndex: Int?,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .background(
                if (isSelected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isSelected && selectionIndex != null) {
            Text(
                text = selectionIndex.toString(),
                color = MaterialTheme.colorScheme.onPrimary,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
        } else if (isSelected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(size * 0.6f)
            )
        }
    }

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchResultAlbumItem(
    album: Album,
    onOpenClick: () -> Unit,
    onPlayClick: () -> Unit,
    isSelected: Boolean = false,
    selectionIndex: Int? = null,
    isSelectionMode: Boolean = false,
    onLongPress: () -> Unit = {},
    onSelectionToggle: () -> Unit = {},
    onMoreOptionsClick: (() -> Unit)? = null
) {
    val itemShape = remember {
        AbsoluteSmoothCornerShape(
            cornerRadiusTL = 26.dp,
            smoothnessAsPercentTR = 60,
            cornerRadiusTR = 26.dp,
            smoothnessAsPercentBR = 60,
            cornerRadiusBR = 26.dp,
            smoothnessAsPercentBL = 60,
            cornerRadiusBL = 26.dp,
            smoothnessAsPercentTL = 60
        )
    }

    Card(
        shape = itemShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth().combinedClickable(
            onClick = { if (isSelectionMode) onSelectionToggle() else onOpenClick() },
            onLongClick = onLongPress
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                SmartImage(
                    model = album.albumArtUriString,
                    contentDescription = stringResource(R.string.cd_album_art_of, album.title),
                    targetSize = SmartImageListTargetSize,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(itemShape)
                )
                if (isSelectionMode) {
                    SearchSelectionBadge(
                        isSelected = isSelected,
                        selectionIndex = selectionIndex,
                        size = 24.dp,
                        modifier = Modifier.align(Alignment.TopStart).padding(2.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = album.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.albumTitleMarquee(),
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = album.artist,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.albumTitleMarquee(),
                    maxLines = 1,
                    softWrap = false,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!isSelectionMode) {
                FilledIconButton(
                    onClick = onPlayClick,
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.8f),
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    )
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.cd_play_album), modifier = Modifier.size(24.dp))
                }
                if (onMoreOptionsClick != null) {
                    Spacer(Modifier.width(8.dp))
                    ItemMoreOptionsButton(
                        title = album.title,
                        onClick = { onMoreOptionsClick?.invoke() }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchResultArtistItem(
    artist: Artist,
    onOpenClick: () -> Unit,
    onPlayClick: () -> Unit,
    isSelected: Boolean = false,
    selectionIndex: Int? = null,
    isSelectionMode: Boolean = false,
    onLongPress: () -> Unit = {},
    onSelectionToggle: () -> Unit = {},
    onMoreOptionsClick: (() -> Unit)? = null
) {
    val itemShape = remember {
        AbsoluteSmoothCornerShape(
            cornerRadiusTL = 26.dp,
            smoothnessAsPercentTR = 60,
            cornerRadiusTR = 26.dp,
            smoothnessAsPercentBR = 60,
            cornerRadiusBR = 26.dp,
            smoothnessAsPercentBL = 60,
            cornerRadiusBL = 26.dp,
            smoothnessAsPercentTL = 60
        )
    }

    Card(
        shape = itemShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth().combinedClickable(
            onClick = { if (isSelectionMode) onSelectionToggle() else onOpenClick() },
            onLongClick = onLongPress
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                if (!artist.effectiveImageUrl.isNullOrBlank()) {
                    SmartImage(
                        model = artist.effectiveImageUrl,
                        contentDescription = stringResource(R.string.cd_artist_format, artist.name),
                        targetSize = SmartImageListTargetSize,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                    )
                } else {
                    Icon(
                        painter = painterResource(id = R.drawable.rounded_artist_24),
                        contentDescription = stringResource(R.string.cd_artist_icon),
                        modifier = Modifier
                            .size(56.dp)
                            .background(MaterialTheme.colorScheme.tertiaryContainer, CircleShape)
                            .padding(12.dp),
                        tint = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
                if (isSelectionMode) {
                    SearchSelectionBadge(
                        isSelected = isSelected,
                        selectionIndex = selectionIndex,
                        size = 24.dp,
                        modifier = Modifier.align(Alignment.TopStart).padding(2.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                AutoScrollingText(
                    text = artist.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    gradientEdgeColor = MaterialTheme.colorScheme.surface,
                )
                Text(
                    text = formatSongCount(artist.songCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!isSelectionMode) {
                FilledIconButton(
                    onClick = onPlayClick,
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.8f),
                        contentColor = MaterialTheme.colorScheme.onTertiary
                    )
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.cd_play_artist), modifier = Modifier.size(24.dp))
                }
                if (onMoreOptionsClick != null) {
                    Spacer(Modifier.width(8.dp))
                    ItemMoreOptionsButton(
                        title = artist.name,
                        onClick = { onMoreOptionsClick?.invoke() }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchResultPlaylistItem(
    playlist: Playlist,
    playlistSongs: ImmutableList<Song>,
    onOpenClick: () -> Unit,
    onPlayClick: () -> Unit,
    isSelected: Boolean = false,
    selectionIndex: Int? = null,
    isSelectionMode: Boolean = false,
    onLongPress: () -> Unit = {},
    onSelectionToggle: () -> Unit = {},
    onMoreOptionsClick: (() -> Unit)? = null
) {
    val itemShape = remember {
        AbsoluteSmoothCornerShape(
            cornerRadiusTL = 26.dp,
            smoothnessAsPercentTR = 60,
            cornerRadiusTR = 26.dp,
            smoothnessAsPercentBR = 60,
            cornerRadiusBR = 26.dp,
            smoothnessAsPercentBL = 60,
            cornerRadiusBL = 26.dp,
            smoothnessAsPercentTL = 60
        )
    }

    Card(
        shape = itemShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth().combinedClickable(
            onClick = { if (isSelectionMode) onSelectionToggle() else onOpenClick() },
            onLongClick = onLongPress
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                PlaylistCover(
                    playlist = playlist,
                    playlistSongs = playlistSongs,
                    size = 56.dp
                )
                if (isSelectionMode) {
                    SearchSelectionBadge(
                        isSelected = isSelected,
                        selectionIndex = selectionIndex,
                        size = 24.dp,
                        modifier = Modifier.align(Alignment.TopStart).padding(2.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                AutoScrollingText(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    gradientEdgeColor = MaterialTheme.colorScheme.surface,
                )
                Text(
                    text = formatSongCount(playlist.songIds.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!isSelectionMode) {
                FilledIconButton(
                    onClick = onPlayClick,
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.cd_play_playlist), modifier = Modifier.size(24.dp))
                }
                if (onMoreOptionsClick != null) {
                    Spacer(Modifier.width(8.dp))
                    ItemMoreOptionsButton(
                        title = playlist.name,
                        onClick = { onMoreOptionsClick?.invoke() }
                    )
                }
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SearchFilterChip(
    filterType: SearchFilterType,
    currentFilter: SearchFilterType,
    playerViewModel: PlayerViewModel,
    modifier: Modifier = Modifier
) {
    val selected = filterType == currentFilter

    ToggleButton(
        checked = selected,
        onCheckedChange = { playerViewModel.updateSearchFilter(filterType) },
        modifier = modifier,
        colors = ToggleButtonDefaults.colors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            checkedContainerColor = MaterialTheme.colorScheme.primary,
            checkedContentColor = MaterialTheme.colorScheme.onPrimary
        )
    ) {
        if (selected) {
            Icon(
                painter = painterResource(R.drawable.rounded_check_circle_24),
                contentDescription = stringResource(R.string.color_scheme_selected),
                modifier = Modifier.size(FilterChipDefaults.IconSize)
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(stringResource(searchFilterLabelRes(filterType)))
    }
}

private fun searchFilterLabelRes(filterType: SearchFilterType): Int = when (filterType) {
    SearchFilterType.ALL -> R.string.licenses_tab_all
    SearchFilterType.SONGS -> R.string.artist_songs_title
    SearchFilterType.ALBUMS -> R.string.library_tab_albums
    SearchFilterType.ARTISTS -> R.string.mix_artists_label
    SearchFilterType.PLAYLISTS -> R.string.backup_section_playlists_label
    SearchFilterType.LYRICS -> R.string.lyrics
}
