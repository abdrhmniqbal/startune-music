@file:kotlin.OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.startune.music.presentation.screens

import android.text.format.Formatter
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.FolderDelete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavController
import com.startune.music.R
import com.startune.music.presentation.components.CollapsibleCommonTopBar
import com.startune.music.presentation.components.ExpressiveScrollBar
import com.startune.music.presentation.components.MiniPlayerHeight
import com.startune.music.presentation.viewmodel.AudioCapabilities
import com.startune.music.presentation.viewmodel.AudioOutputCategory
import com.startune.music.presentation.viewmodel.CacheStorageSummary
import com.startune.music.presentation.viewmodel.DeviceCapabilitiesState
import com.startune.music.presentation.viewmodel.DeviceCapabilitiesViewModel
import com.startune.music.presentation.viewmodel.ExoPlayerInfo
import com.startune.music.presentation.viewmodel.FormatSupportInfo
import com.startune.music.presentation.viewmodel.LocalMusicStorageSummary
import com.startune.music.presentation.viewmodel.VolumeStorageSummary
import com.startune.music.presentation.viewmodel.MemorySummary
import com.startune.music.presentation.viewmodel.PlaybackCompatibilitySummary
import com.startune.music.presentation.viewmodel.PlayerViewModel
import java.util.Locale
import kotlinx.coroutines.launch
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import kotlin.math.roundToInt
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DeviceCapabilitiesScreen(
    navController: NavController,
    viewModel: DeviceCapabilitiesViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val lazyListState = rememberLazyListState()

    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val minTopBarHeight = 64.dp + statusBarHeight
    val maxTopBarHeight = 188.dp
    val minTopBarHeightPx = with(density) { minTopBarHeight.toPx() }
    val maxTopBarHeightPx = with(density) { maxTopBarHeight.toPx() }

    val topBarHeight = remember { Animatable(maxTopBarHeightPx) }
    var collapseFraction by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(topBarHeight.value) {
        collapseFraction = 1f - ((topBarHeight.value - minTopBarHeightPx) / (maxTopBarHeightPx - minTopBarHeightPx))
            .coerceIn(0f, 1f)
    }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                val isScrollingDown = delta < 0

                if (!isScrollingDown && (lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 0)) {
                    return Offset.Zero
                }

                val previousHeight = topBarHeight.value
                val newHeight = (previousHeight + delta).coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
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
            val canExpand = lazyListState.firstVisibleItemIndex == 0 && lazyListState.firstVisibleItemScrollOffset == 0
            val targetValue = if (shouldExpand && canExpand) maxTopBarHeightPx else minTopBarHeightPx
            if (topBarHeight.value != targetValue) {
                coroutineScope.launch { topBarHeight.animateTo(targetValue, spring(stiffness = Spring.StiffnessMedium)) }
            }
        }
    }

    Box(
        modifier = Modifier
            .nestedScroll(nestedScrollConnection)
            .fillMaxSize()
    ) {
        val currentTopBarHeightDp = with(density) { topBarHeight.value.toDp() }

        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = currentTopBarHeightDp),
                contentAlignment = Alignment.Center
            ) {
                ContainedLoadingIndicator()
            }
        } else {
            DeviceCapabilitiesContent(
                state = state,
                lazyListState = lazyListState,
                topPadding = currentTopBarHeightDp,
                modifier = Modifier.fillMaxSize()
            )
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
            title = stringResource(R.string.settings_category_device_capabilities_title),
            collapseFraction = collapseFraction,
            headerHeight = currentTopBarHeightDp,
            onBackClick = { navController.popBackStack() },
            expandedTitleStartPadding = 20.dp,
            collapsedTitleStartPadding = 68.dp,
            maxLines = 2
        )
    }
}

@Composable
private fun DeviceCapabilitiesContent(
    state: DeviceCapabilitiesState,
    lazyListState: LazyListState,
    topPadding: Dp,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        state = lazyListState,
        contentPadding = PaddingValues(
            top = topPadding + 8.dp,
            start = 16.dp,
            end = 16.dp,
            bottom = MiniPlayerHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + ListExtraBottomGap
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
    ) {
        item {
            PlaybackReadinessCard(
                deviceInfo = state.deviceInfo,
                audioCapabilities = state.audioCapabilities,
                playbackCompatibility = state.playbackCompatibility
            )
        }

        state.audioCapabilities?.let { audio ->
            item {
                PlaybackPathCard(
                    audioCapabilities = audio,
                    memorySummary = state.memorySummary,
                    exoPlayerInfo = state.exoPlayerInfo
                )
            }
        }

        if (state.formatSupport.isNotEmpty()) {
            item {
                FormatCompatibilityCard(
                    formats = state.formatSupport,
                    playbackCompatibility = state.playbackCompatibility
                )
            }
        }

        state.playbackCompatibility?.let { compatibility ->
            item {
                PlaybackFindingsCard(compatibility = compatibility)
            }
        }

        item {
            DeviceInfoPanel(deviceInfo = state.deviceInfo)
        }

    }
}

@Composable
private fun PlaybackReadinessCard(
    deviceInfo: Map<String, String>,
    audioCapabilities: AudioCapabilities?,
    playbackCompatibility: PlaybackCompatibilitySummary?,
    modifier: Modifier = Modifier
) {
    val needsReview = playbackCompatibility?.let {
        it.unsupportedLibrarySongCount > 0 || it.resampledLocalSongCount > 0
    } ?: false
    val containerColor = if (needsReview) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val contentColor = if (needsReview) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = AbsoluteSmoothCornerShape(32.dp, 60),
        color = containerColor
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusIcon(
                    icon = if (needsReview) Icons.Rounded.Warning else Icons.Rounded.CheckCircle,
                    containerColor = contentColor.copy(alpha = 0.12f),
                    contentColor = contentColor
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (needsReview) {
                            stringResource(R.string.device_capabilities_review_title)
                        } else {
                            stringResource(R.string.device_capabilities_ready_title)
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor,
                        modifier = Modifier.semantics { heading() }
                    )
                }
            }

            Row(
                modifier = Modifier.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeroMetricTile(
                    label = stringResource(R.string.device_capabilities_metric_formats),
                    value = audioCapabilities?.supportedCodecs
                        ?.flatMap { it.supportedTypes }
                        ?.distinct()
                        ?.size
                        ?.toString()
                        ?: stringResource(R.string.device_capabilities_unknown_short),
                    modifier = Modifier.weight(1f),
                    containerColor = contentColor.copy(alpha = 0.10f),
                    contentColor = contentColor
                )
                HeroMetricTile(
                    label = stringResource(R.string.device_capabilities_metric_hw_decoders),
                    value = audioCapabilities?.supportedCodecs
                        ?.count { it.isHardwareAccelerated }
                        ?.toString()
                        ?: stringResource(R.string.device_capabilities_unknown_short),
                    modifier = Modifier.weight(1f),
                    containerColor = contentColor.copy(alpha = 0.10f),
                    contentColor = contentColor
                )
            }
        }
    }
}

@Composable
fun LocalMusicStorageCard(
    storageSummary: LocalMusicStorageSummary,
    modifier: Modifier = Modifier
) {
    val showVolumeHeaders = storageSummary.volumes.size > 1
    val context = LocalContext.current
    val appDataSize = remember(storageSummary.appDataBytes) {
        Formatter.formatShortFileSize(context, storageSummary.appDataBytes)
    }

    CapabilityCard(
        title = stringResource(R.string.device_capabilities_storage_title),
        icon = Icons.Rounded.Storage,
        modifier = modifier
    ) {
        storageSummary.volumes.forEach { volume ->
            VolumeStorageSection(
                volume = volume,
                showHeader = showVolumeHeaders
            )
        }

        if (storageSummary.appDataBytes > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.device_capabilities_storage_app_data),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = appDataSize,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        if (storageSummary.cloudSongCount > 0 || storageSummary.unavailableLocalFileCount > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (storageSummary.cloudSongCount > 0) {
                    TonalChip(
                        text = stringResource(
                            R.string.device_capabilities_storage_cloud_count,
                            storageSummary.cloudSongCount
                        )
                    )
                }
                if (storageSummary.unavailableLocalFileCount > 0) {
                    TonalChip(
                        text = stringResource(
                            R.string.device_capabilities_storage_unavailable_count,
                            storageSummary.unavailableLocalFileCount
                        ),
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun VolumeStorageSection(
    volume: VolumeStorageSummary,
    showHeader: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val musicSize = remember(volume.musicBytes) {
        Formatter.formatShortFileSize(context, volume.musicBytes)
    }
    val availableSize = remember(volume.availableBytes) {
        Formatter.formatShortFileSize(context, volume.availableBytes)
    }
    val totalSize = remember(volume.totalBytes) {
        Formatter.formatShortFileSize(context, volume.totalBytes)
    }
    val musicPercent = storagePercentLabel(volume.musicFraction)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (showHeader) {
            Text(
                text = volume.label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = musicSize,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(
                        R.string.device_capabilities_storage_music_count,
                        volume.songCount
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = stringResource(
                    R.string.device_capabilities_storage_available_of_total,
                    availableSize,
                    totalSize
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        ProgressReadout(
            label = stringResource(R.string.device_capabilities_storage_music_footprint),
            value = musicPercent,
            progress = volume.musicFraction
        )
    }
}

@Composable
fun ReclaimableCard(
    cacheSummary: CacheStorageSummary,
    onCleanReclaimable: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reclaimableSize = remember(cacheSummary.reclaimableBytes) {
        Formatter.formatShortFileSize(context, cacheSummary.reclaimableBytes)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = AbsoluteSmoothCornerShape(28.dp, 60),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(56.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.CleaningServices,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.cache_reclaimable_title),
                        style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 2.sp),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = reclaimableSize,
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (onCleanReclaimable != null) {
                    FilledTonalButton(
                        onClick = onCleanReclaimable,
                        enabled = cacheSummary.reclaimableBytes > 0L,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
                    ) {
                        Text(text = stringResource(R.string.cache_clean))
                    }
                }
            }
            Text(
                text = if (cacheSummary.reclaimableBytes > 0L) {
                    stringResource(
                        R.string.cache_reclaimable_summary,
                        cacheSummary.expiredTrackCount
                    )
                } else {
                    stringResource(R.string.cache_reclaimable_clean)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun AppCacheStorageCard(
    cacheSummary: CacheStorageSummary,
    onClearStream: () -> Unit,
    onClearArtwork: () -> Unit,
    onClearTemp: () -> Unit,
    onClearUpdateApks: () -> Unit,
    onClearOldBackups: () -> Unit,
    onCleanAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val streamSize = remember(cacheSummary.streamBytes) {
        Formatter.formatShortFileSize(context, cacheSummary.streamBytes)
    }
    val streamExpiredSize = remember(cacheSummary.streamExpiredBytes) {
        Formatter.formatShortFileSize(context, cacheSummary.streamExpiredBytes)
    }
    val artworkSize = remember(cacheSummary.artworkBytes) {
        Formatter.formatShortFileSize(context, cacheSummary.artworkBytes)
    }
    val tempSize = remember(cacheSummary.tempBytes) {
        Formatter.formatShortFileSize(context, cacheSummary.tempBytes)
    }
    val updateApkSize = remember(cacheSummary.updateApkBytes) {
        Formatter.formatShortFileSize(context, cacheSummary.updateApkBytes)
    }
    val oldBackupsSize = remember(cacheSummary.oldBackupsBytes) {
        Formatter.formatShortFileSize(context, cacheSummary.oldBackupsBytes)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = AbsoluteSmoothCornerShape(28.dp, 60),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusIcon(
                    icon = Icons.Rounded.Storage,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = stringResource(R.string.cache_storage_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = onCleanAll,
                    enabled = cacheSummary.totalCacheBytes > 0L,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
                ) {
                    Text(text = stringResource(R.string.cache_clean_all))
                }
            }

            CacheRow(
                icon = Icons.Rounded.MusicNote,
                title = stringResource(R.string.cache_stream_title),
                subtitle = stringResource(R.string.cache_stream_expired, streamExpiredSize),
                size = streamSize,
                canClear = cacheSummary.streamBytes > 0L,
                onClear = onClearStream
            )
            CacheRow(
                icon = Icons.Rounded.Image,
                title = stringResource(R.string.cache_artwork_title),
                subtitle = stringResource(R.string.cache_artwork_subtitle),
                size = artworkSize,
                canClear = cacheSummary.artworkBytes > 0L,
                onClear = onClearArtwork
            )
            CacheRow(
                icon = Icons.Rounded.FolderDelete,
                title = stringResource(R.string.cache_temp_title),
                subtitle = stringResource(R.string.cache_temp_subtitle),
                size = tempSize,
                canClear = cacheSummary.tempBytes > 0L,
                onClear = onClearTemp
            )
            CacheRow(
                icon = Icons.Rounded.SystemUpdate,
                title = stringResource(R.string.cache_update_apks_title),
                subtitle = if (cacheSummary.updateApkCount > 0) {
                    stringResource(R.string.cache_update_apks_subtitle, cacheSummary.updateApkCount)
                } else {
                    stringResource(R.string.cache_update_apks_empty)
                },
                size = updateApkSize,
                canClear = cacheSummary.updateApkBytes > 0L,
                onClear = onClearUpdateApks
            )
            CacheRow(
                icon = Icons.Rounded.History,
                title = stringResource(R.string.cache_old_backups_title),
                subtitle = if (cacheSummary.oldBackupsCount > 0) {
                    stringResource(R.string.cache_old_backups_subtitle, cacheSummary.oldBackupsCount)
                } else {
                    stringResource(R.string.cache_old_backups_empty)
                },
                size = oldBackupsSize,
                canClear = cacheSummary.oldBackupsCount > 0,
                actionLabel = stringResource(R.string.cache_trim),
                onClear = onClearOldBackups
            )
        }
    }
}

@Composable
private fun CacheRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    size: String,
    canClear: Boolean,
    onClear: () -> Unit,
    actionLabel: String = stringResource(R.string.cache_clear),
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(48.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = size,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        OutlinedButton(
            onClick = onClear,
            enabled = canClear,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
        ) {
            Text(text = actionLabel)
        }
    }
}

@Composable
private fun PlaybackPathCard(
    audioCapabilities: AudioCapabilities,
    memorySummary: MemorySummary?,
    exoPlayerInfo: ExoPlayerInfo?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val availableRam = memorySummary?.availableRamBytes?.let {
        Formatter.formatShortFileSize(context, it)
    } ?: stringResource(R.string.device_capabilities_unknown_short)
    val totalRam = memorySummary?.totalRamBytes?.let {
        Formatter.formatShortFileSize(context, it)
    } ?: stringResource(R.string.device_capabilities_unknown_short)

    CapabilityCard(
        title = stringResource(R.string.device_capabilities_playback_path_title),
        icon = Icons.Rounded.Speaker,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            InfoTile(
                label = stringResource(R.string.presentation_batch_g_device_label_sample_rate),
                value = stringResource(R.string.presentation_batch_g_device_value_hz, audioCapabilities.outputSampleRate),
                supporting = stringResource(
                    R.string.device_capabilities_buffer_frames,
                    audioCapabilities.outputFramesPerBuffer
                ),
                modifier = Modifier.weight(1f)
            )
            InfoTile(
                label = stringResource(R.string.device_capabilities_hifi_pcm_float),
                value = yesNo(audioCapabilities.isPcmFloatSupported),
                supporting = stringResource(R.string.device_capabilities_hifi_pcm_float_supporting),
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            InfoTile(
                label = stringResource(R.string.presentation_batch_g_device_label_low_latency),
                value = yesNo(audioCapabilities.isLowLatencySupported),
                supporting = stringResource(R.string.presentation_batch_g_device_label_pro_audio) +
                    ": " + yesNo(audioCapabilities.isProAudioSupported),
                modifier = Modifier.weight(1f)
            )
            InfoTile(
                label = stringResource(R.string.device_capabilities_memory_title),
                value = availableRam,
                supporting = stringResource(R.string.device_capabilities_memory_available_of, totalRam),
                modifier = Modifier.weight(1f)
            )
        }

        SectionLabel(text = stringResource(R.string.device_capabilities_offload_title))
        ChipRow(
            emptyText = stringResource(R.string.device_capabilities_offload_empty),
            chips = remember(audioCapabilities) { audioCapabilities.offloadSupportedFormats.toImmutableList() }
        )

        SectionLabel(text = stringResource(R.string.device_capabilities_outputs_title))
        if (audioCapabilities.outputRoutes.isEmpty()) {
            Text(
                text = stringResource(R.string.device_capabilities_outputs_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                audioCapabilities.outputRoutes.take(5).forEach { route ->
                    OutputRouteRow(
                        name = route.name,
                        category = route.category
                    )
                }
            }
        }

        exoPlayerInfo?.let { exo ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Row(
                modifier = Modifier.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InfoTile(
                    label = stringResource(R.string.presentation_batch_g_device_section_exoplayer),
                    value = exo.version,
                    supporting = stringResource(R.string.device_capabilities_renderers_count, exo.renderers),
                    icon = Icons.Rounded.Memory,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun FormatCompatibilityCard(
    formats: ImmutableList<FormatSupportInfo>,
    playbackCompatibility: PlaybackCompatibilitySummary?,
    modifier: Modifier = Modifier
) {
    CapabilityCard(
        title = stringResource(R.string.device_capabilities_formats_title),
        icon = Icons.Rounded.GraphicEq,
        verticalSpacing = 0.dp,
        modifier = modifier
    ) {
        val rows = formats.chunked(2)
        Spacer(
            modifier = Modifier.height(12.dp)
        )
        rows.forEachIndexed { index, rowFormats ->
            Row(
                modifier = Modifier.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowFormats.forEach { format ->
                    FormatSupportTile(
                        format = format,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowFormats.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
            if (index != rows.lastIndex) {
                Spacer(Modifier.height(8.dp))
            }
        }

        Spacer(
            modifier = Modifier.height(12.dp)
        )

        playbackCompatibility?.let { compatibility ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TonalChip(
                    text = stringResource(
                        R.string.device_capabilities_formats_supported_count,
                        compatibility.supportedLibrarySongCount
                    ),
                    leadingIcon = Icons.Rounded.CheckCircle
                )
                if (compatibility.unknownFormatSongCount > 0) {
                    TonalChip(
                        text = stringResource(
                            R.string.device_capabilities_formats_unknown_count,
                            compatibility.unknownFormatSongCount
                        ),
                        leadingIcon = Icons.Rounded.Info
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaybackFindingsCard(
    compatibility: PlaybackCompatibilitySummary,
    modifier: Modifier = Modifier
) {
    val hasFindings = compatibility.unsupportedLibrarySongCount > 0 ||
        compatibility.unknownFormatSongCount > 0 ||
        compatibility.resampledLocalSongCount > 0

    CapabilityCard(
        title = stringResource(R.string.device_capabilities_findings_title),
        icon = if (hasFindings) Icons.Rounded.Warning else Icons.Rounded.CheckCircle,
        modifier = modifier
    ) {
        if (!hasFindings) {
            FindingRow(
                icon = Icons.Rounded.CheckCircle,
                title = stringResource(R.string.device_capabilities_finding_clear_title),
                body = stringResource(R.string.device_capabilities_finding_clear_body),
                tone = FindingTone.Success
            )
            return@CapabilityCard
        }

        if (compatibility.unsupportedLibrarySongCount > 0) {
            FindingRow(
                icon = Icons.Rounded.ErrorOutline,
                title = stringResource(
                    R.string.device_capabilities_finding_unsupported_title,
                    compatibility.unsupportedLibrarySongCount
                ),
                body = stringResource(
                    R.string.device_capabilities_finding_unsupported_body,
                    compatibility.unsupportedFormats.take(4).joinToString(", ")
                ),
                tone = FindingTone.Error
            )
        }

        if (compatibility.resampledLocalSongCount > 0) {
            Spacer(Modifier.height(8.dp))
            FindingRow(
                icon = Icons.Rounded.Warning,
                title = stringResource(
                    R.string.device_capabilities_finding_resample_title,
                    compatibility.resampledLocalSongCount
                ),
                body = stringResource(
                    R.string.device_capabilities_finding_resample_body,
                    compatibility.maxLocalSampleRate ?: 0
                ),
                tone = FindingTone.Warning
            )
        }

        if (compatibility.unknownFormatSongCount > 0) {
            Spacer(Modifier.height(8.dp))
            FindingRow(
                icon = Icons.Rounded.Info,
                title = stringResource(
                    R.string.device_capabilities_finding_unknown_title,
                    compatibility.unknownFormatSongCount
                ),
                body = stringResource(R.string.device_capabilities_finding_unknown_body),
                tone = FindingTone.Info
            )
        }
    }
}

@Composable
private fun DeviceInfoPanel(
    deviceInfo: Map<String, String>,
    modifier: Modifier = Modifier
) {
    val orderedEntries = remember(deviceInfo) { orderedDeviceInfoEntries(deviceInfo) }
    val localized = localizedDeviceInfoEntries(orderedEntries)

    CapabilityCard(
        title = stringResource(R.string.presentation_batch_g_device_info_title),
        icon = Icons.Rounded.Info,
        verticalSpacing = 0.dp,
        enableTopSpacer = true,
        modifier = modifier
    ) {
        val rows = localized.chunked(2)
        rows.forEachIndexed { index, entries ->
            Row(
                modifier = Modifier.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                entries.forEach { (label, value) ->
                    InfoTile(
                        label = label,
                        value = value,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (entries.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
            if (index != rows.lastIndex) {
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
fun CapabilityCard(
    modifier: Modifier = Modifier,
    title: String,
    icon: ImageVector,
    enableTopSpacer: Boolean = false,
    verticalSpacing: Dp = 10.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = AbsoluteSmoothCornerShape(28.dp, 60),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(verticalSpacing)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusIcon(
                    icon = icon,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() }
                )
            }

            if (enableTopSpacer) {
                Spacer(
                    modifier = Modifier.height(12.dp)
                )
            }

            content()
        }
    }
}

@Composable
private fun StatusIcon(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.size(44.dp),
        shape = CircleShape,
        color = containerColor
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun HeroMetricTile(
    label: String,
    value: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxHeight()
            .defaultMinSize(minHeight = 82.dp),
        shape = AbsoluteSmoothCornerShape(18.dp, 60),
        color = containerColor
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.76f),
                maxLines = 2,
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun InfoTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    icon: ImageVector? = null
) {
    Surface(
        modifier = modifier
            .fillMaxHeight()
            .defaultMinSize(minHeight = 86.dp),
        shape = AbsoluteSmoothCornerShape(18.dp, 60),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                icon?.let {
                    Icon(
                        imageVector = it,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            supporting?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FormatSupportTile(
    format: FormatSupportInfo,
    modifier: Modifier = Modifier
) {
    val statusColor = when {
        !format.isDecoderAvailable -> MaterialTheme.colorScheme.errorContainer
        format.isHardwareAccelerated -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val statusContentColor = when {
        !format.isDecoderAvailable -> MaterialTheme.colorScheme.onErrorContainer
        format.isHardwareAccelerated -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onTertiaryContainer
    }

    Surface(
        modifier = modifier
            .fillMaxHeight()
            .defaultMinSize(minHeight = 112.dp),
        shape = AbsoluteSmoothCornerShape(18.dp, 60),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = format.label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = CircleShape,
                    color = statusColor
                ) {
                    Icon(
                        imageVector = if (format.isDecoderAvailable) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = statusContentColor,
                        modifier = Modifier
                            .padding(4.dp)
                            .size(16.dp)
                    )
                }
            }
            Text(
                text = when {
                    !format.isDecoderAvailable -> stringResource(R.string.device_capabilities_format_unsupported)
                    format.isHardwareAccelerated -> stringResource(R.string.device_capabilities_format_hardware)
                    else -> stringResource(R.string.device_capabilities_format_software)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (format.isOffloadSupported) {
                    TonalChip(
                        text = stringResource(R.string.device_capabilities_format_offload),
                        compact = true
                    )
                }
                if (format.librarySongCount > 0) {
                    TonalChip(
                        text = stringResource(R.string.device_capabilities_format_library_count, format.librarySongCount),
                        compact = true
                    )
                }
            }
        }
    }
}

@Composable
fun ProgressReadout(
    label: String,
    value: String,
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { progress.visibleProgress() },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
        )
    }
}

@Composable
fun storagePercentLabel(fraction: Float): String {
    val percent = fraction * 100f
    return when {
        fraction <= 0f -> stringResource(R.string.ui_format_percent_d, 0)
        percent < 1f -> stringResource(R.string.device_capabilities_storage_less_than_one_percent)
        else -> stringResource(R.string.ui_format_percent_d, percent.roundToInt())
    }
}

fun Float.visibleProgress(): Float {
    val clamped = coerceIn(0f, 1f)
    return if (clamped > 0f && clamped < 0.01f) 0.01f else clamped
}

@Composable
private fun OutputRouteRow(
    name: String,
    category: AudioOutputCategory,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = AbsoluteSmoothCornerShape(16.dp, 60),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (category == AudioOutputCategory.BuiltIn) Icons.Rounded.Speaker else Icons.Rounded.Headphones,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = audioOutputCategoryLabel(category),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private enum class FindingTone {
    Success,
    Warning,
    Error,
    Info
}

@Composable
private fun FindingRow(
    icon: ImageVector,
    title: String,
    body: String,
    tone: FindingTone,
    modifier: Modifier = Modifier
) {
    val containerColor = when (tone) {
        FindingTone.Success -> MaterialTheme.colorScheme.primaryContainer
        FindingTone.Warning -> MaterialTheme.colorScheme.tertiaryContainer
        FindingTone.Error -> MaterialTheme.colorScheme.errorContainer
        FindingTone.Info -> MaterialTheme.colorScheme.secondaryContainer
    }
    val contentColor = when (tone) {
        FindingTone.Success -> MaterialTheme.colorScheme.onPrimaryContainer
        FindingTone.Warning -> MaterialTheme.colorScheme.onTertiaryContainer
        FindingTone.Error -> MaterialTheme.colorScheme.onErrorContainer
        FindingTone.Info -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = AbsoluteSmoothCornerShape(18.dp, 60),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.78f)
                )
            }
        }
    }
}

@Composable
fun TonalChip(
    text: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    compact: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 8.dp else 10.dp,
                vertical = if (compact) 5.dp else 7.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            leadingIcon?.let {
                Icon(
                    imageVector = it,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(if (compact) 14.dp else 16.dp)
                )
            }
            Text(
                text = text,
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ChipRow(
    chips: ImmutableList<String>,
    emptyText: String,
    modifier: Modifier = Modifier
) {
    if (chips.isEmpty()) {
        Text(
            text = emptyText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier
        )
        return
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        chips.take(3).forEach {
            TonalChip(text = it)
        }
        if (chips.size > 3) {
            TonalChip(text = stringResource(R.string.dash_libraries_more_count, chips.size - 3))
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.semantics { heading() }
    )
}

@Composable
private fun yesNo(value: Boolean): String {
    return if (value) {
        stringResource(R.string.presentation_batch_g_yes)
    } else {
        stringResource(R.string.presentation_batch_g_no)
    }
}

@Composable
private fun audioOutputCategoryLabel(category: AudioOutputCategory): String {
    return when (category) {
        AudioOutputCategory.BuiltIn -> stringResource(R.string.device_capabilities_output_builtin)
        AudioOutputCategory.Bluetooth -> stringResource(R.string.device_capabilities_output_bluetooth)
        AudioOutputCategory.Usb -> stringResource(R.string.device_capabilities_output_usb)
        AudioOutputCategory.Wired -> stringResource(R.string.device_capabilities_output_wired)
        AudioOutputCategory.Digital -> stringResource(R.string.device_capabilities_output_digital)
        AudioOutputCategory.Other -> stringResource(R.string.device_capabilities_output_other)
    }
}

@Composable
private fun localizedDeviceInfoEntries(entries: List<Pair<String, String>>): List<Pair<String, String>> {
    val lManufacturer = stringResource(R.string.presentation_batch_g_device_key_manufacturer)
    val lModel = stringResource(R.string.presentation_batch_g_device_key_model)
    val lBrand = stringResource(R.string.presentation_batch_g_device_key_brand)
    val lDevice = stringResource(R.string.presentation_batch_g_backup_device)
    val lAndroid = stringResource(R.string.presentation_batch_g_device_key_android_version)
    val lSdk = stringResource(R.string.presentation_batch_g_device_key_sdk_version)
    val lHardware = stringResource(R.string.presentation_batch_g_device_key_hardware)

    return entries.map { (key, value) ->
        val label = when (key) {
            "Manufacturer" -> lManufacturer
            "Model" -> lModel
            "Brand" -> lBrand
            "Device" -> lDevice
            "Android Version" -> lAndroid
            "SDK Version" -> lSdk
            "Hardware" -> lHardware
            else -> key
        }
        label to value
    }
}

private fun orderedDeviceInfoEntries(deviceInfo: Map<String, String>): List<Pair<String, String>> {
    val preferredOrder = listOf(
        "Manufacturer",
        "Model",
        "Brand",
        "Device",
        "Android Version",
        "SDK Version",
        "Hardware"
    )
    val orderedEntries = mutableListOf<Pair<String, String>>()
    val seenKeys = mutableSetOf<String>()

    preferredOrder.forEach { key ->
        deviceInfo[key]?.let { value ->
            orderedEntries += key to value
            seenKeys += key
        }
    }

    deviceInfo.forEach { (key, value) ->
        if (key !in seenKeys) {
            orderedEntries += key to value
        }
    }
    return orderedEntries
}
