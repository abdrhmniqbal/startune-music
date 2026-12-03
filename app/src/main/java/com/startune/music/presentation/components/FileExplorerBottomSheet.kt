@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.startune.music.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.startune.music.R
import com.startune.music.presentation.viewmodel.DirectoryEntry
import com.startune.music.ui.theme.RoundedSans
import com.startune.music.utils.StorageInfo
import java.io.File
import kotlinx.collections.immutable.ImmutableList

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FileExplorerDialog(
    visible: Boolean,
    currentPath: File,
    directoryChildren: ImmutableList<DirectoryEntry>,
    availableStorages: ImmutableList<StorageInfo>,
    selectedStorageIndex: Int,
    isLoading: Boolean,
    isPriming: Boolean = false,
    isReady: Boolean = true,
    isCurrentDirectoryResolved: Boolean = true,
    isAtRoot: Boolean,
    rootDirectory: File,
    onNavigateTo: (File) -> Unit,
    onNavigateUp: () -> Unit,
    onNavigateHome: () -> Unit,
    onFolderPicked: (File) -> Unit,
    onRefresh: () -> Unit,
    onStorageSelected: (Int) -> Unit,
    onDone: () -> Unit,
    onDismiss: () -> Unit,
    title: String,
    isWhitelist: Boolean = false,
    selectedFolders: Set<String> = emptySet(),
    onToggleFolder: ((File) -> Unit)? = null,
    onClearSelection: (() -> Unit)? = null
) {
    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = visible

    if (transitionState.currentState || transitionState.targetState) {
        Dialog(
            onDismissRequest = {
                if (!isAtRoot) {
                    onNavigateUp()
                } else {
                    onDismiss()
                }
            },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            AnimatedVisibility(
                visibleState = transitionState,
                enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(animationSpec = tween(220)),
                exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(animationSpec = tween(200)),
                label = "file_explorer_dialog"
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    FileExplorerContent(
                        currentPath = currentPath,
                        directoryChildren = directoryChildren,
                        availableStorages = availableStorages,
                        selectedStorageIndex = selectedStorageIndex,
                        isLoading = isLoading,
                        isPriming = isPriming,
                        isReady = isReady,
                        isCurrentDirectoryResolved = isCurrentDirectoryResolved,
                        isAtRoot = isAtRoot,
                        rootDirectory = rootDirectory,
                        onNavigateTo = onNavigateTo,
                        onNavigateUp = onNavigateUp,
                        onNavigateHome = onNavigateHome,
                        onFolderPicked = onFolderPicked,
                        onRefresh = onRefresh,
                        onStorageSelected = onStorageSelected,
                        onDone = onDone,
                        onDismiss = onDismiss,
                        title = title,
                        isWhitelist = isWhitelist,
                        selectedFolders = selectedFolders,
                        onToggleFolder = onToggleFolder,
                        onClearSelection = onClearSelection,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun FileExplorerContent(
    currentPath: File,
    directoryChildren: ImmutableList<DirectoryEntry>,
    availableStorages: ImmutableList<StorageInfo>,
    selectedStorageIndex: Int,
    isLoading: Boolean,
    isPriming: Boolean,
    isReady: Boolean,
    isCurrentDirectoryResolved: Boolean,
    isAtRoot: Boolean,
    rootDirectory: File,
    onNavigateTo: (File) -> Unit,
    onNavigateUp: () -> Unit,
    onNavigateHome: () -> Unit,
    onFolderPicked: (File) -> Unit,
    onRefresh: () -> Unit,
    onStorageSelected: (Int) -> Unit,
    onDone: () -> Unit,
    onDismiss: () -> Unit,
    title: String,
    isWhitelist: Boolean = false,
    selectedFolders: Set<String> = emptySet(),
    onToggleFolder: ((File) -> Unit)? = null,
    onClearSelection: (() -> Unit)? = null,
    leadingContent: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    var searchQuery by remember { mutableStateOf("") }
    var audioOnly by remember { mutableStateOf(true) }

    val toggleAction: (File) -> Unit = onToggleFolder ?: onFolderPicked

    val accentColor = if (isWhitelist) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.error
    }
    val onAccentColor = if (isWhitelist) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onError
    }
    val accentContainer = if (isWhitelist) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val onAccentContainer = if (isWhitelist) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }

    val safeSelectedStorageIndex = remember(availableStorages, selectedStorageIndex) {
        if (availableStorages.isEmpty()) 0
        else selectedStorageIndex.coerceIn(0, availableStorages.lastIndex)
    }

    val showLoadingState = remember(
        directoryChildren,
        isLoading,
        isPriming,
        isReady,
        isCurrentDirectoryResolved
    ) {
        directoryChildren.isEmpty() && (
            isLoading || isPriming || !isReady || !isCurrentDirectoryResolved
        )
    }

    val normalizedSelected = remember(selectedFolders) {
        selectedFolders.map { it.trimEnd('/') }.toSet()
    }

    val filteredChildren = remember(directoryChildren, searchQuery, audioOnly, normalizedSelected) {
        val query = searchQuery.trim().lowercase()
        directoryChildren.filter { entry ->
            val name = (entry.displayName ?: entry.file.name).lowercase()
            val matchesQuery = query.isEmpty() || name.contains(query)
            val isExplicitlySelected = entry.file.absolutePath.trimEnd('/') in normalizedSelected
            val matchesAudio = !audioOnly || entry.totalAudioCount != 0 || isExplicitlySelected
            matchesQuery && matchesAudio
        }
    }

    val currentNormalized = remember(currentPath) { currentPath.absolutePath.trimEnd('/') }
    val isCurrentSelected = currentNormalized in normalizedSelected

    val headerTitle = if (title.isNotBlank()) {
        title
    } else {
        stringResource(
            if (isWhitelist) R.string.folder_picker_title_include
            else R.string.folder_picker_title_exclude
        )
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentWindowInsets = WindowInsets.systemBars,
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                title = {
                    Text(
                        text = headerTitle,
                        fontFamily = RoundedSans,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    FilledIconButton(
                        modifier = Modifier.padding(start = 8.dp),
                        onClick = onDismiss,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_close)
                        )
                    }
                },
                actions = {
                    FilledIconButton(
                        modifier = Modifier.padding(end = 8.dp),
                        onClick = onRefresh,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.home_empty_placeholder_refresh)
                        )
                    }
                }
            )
        },
        bottomBar = {
            SelectionDockedBar(
                selectedCount = normalizedSelected.size,
                isWhitelist = isWhitelist,
                accentColor = accentColor,
                onAccentColor = onAccentColor,
                onClear = onClearSelection,
                onDone = onDone
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (leadingContent != null) {
                leadingContent()
            }

            if (availableStorages.size > 1) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        availableStorages.forEachIndexed { index, storage ->
                            ToggleSegmentButton(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp),
                                active = index == safeSelectedStorageIndex,
                                activeColor = MaterialTheme.colorScheme.secondaryContainer,
                                inactiveColor = Color.Transparent,
                                activeContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                activeCornerRadius = 50.dp,
                                onClick = { onStorageSelected(index) },
                                text = storage.displayName
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.folder_picker_search_placeholder),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(accentColor),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.cd_close),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                FilterChip(
                    selected = audioOnly,
                    onClick = { audioOnly = !audioOnly },
                    shape = CircleShape,
                    label = {
                        Text(
                            text = stringResource(R.string.folder_picker_audio_only),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                    },
                    leadingIcon = if (audioOnly) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else null,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accentContainer,
                        selectedLabelColor = onAccentContainer,
                        selectedLeadingIconColor = onAccentContainer
                    )
                )
            }

            FileExplorerHeader(
                modifier = Modifier.padding(horizontal = 16.dp),
                currentPath = currentPath,
                rootDirectory = rootDirectory,
                isAtRoot = isAtRoot,
                onNavigateUp = onNavigateUp,
                onNavigateHome = onNavigateHome,
                onNavigateTo = onNavigateTo,
                navigationEnabled = true
            )

            if (!isAtRoot) {
                CurrentFolderBanner(
                    folderName = currentPath.name.ifEmpty { currentPath.path },
                    isSelected = isCurrentSelected,
                    accentColor = accentColor,
                    onAccentColor = onAccentColor,
                    accentContainer = accentContainer,
                    onAccentContainer = onAccentContainer,
                    onToggle = { toggleAction(currentPath) },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp)
            ) {
                AnimatedContent(
                    targetState = Triple(
                        currentPath,
                        filteredChildren,
                        listOf(isLoading, isPriming, isReady, isCurrentDirectoryResolved)
                    ),
                    label = "directory_content",
                    transitionSpec = {
                        fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(160))
                    }
                ) { (_, children, _) ->
                    when {
                        showLoadingState -> ExplorerLoadingState(
                            message = stringResource(
                                if (isPriming || !isReady) R.string.folder_picker_preparing
                                else R.string.folder_picker_loading
                            ),
                            supportingText = if (isPriming || !isReady) {
                                stringResource(R.string.folder_picker_preparing_hint)
                            } else null
                        )

                        children.isEmpty() -> ExplorerEmptyState(
                            text = when {
                                searchQuery.isNotBlank() -> stringResource(R.string.folder_picker_empty_search)
                                audioOnly && directoryChildren.isNotEmpty() ->
                                    stringResource(R.string.folder_picker_empty_audio_filter)
                                else -> stringResource(R.string.presentation_batch_g_file_explorer_empty_folders)
                            }
                        )

                        else -> {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)),
                                contentPadding = PaddingValues(
                                    bottom = 16.dp,
                                    end = if (listState.canScrollForward || listState.canScrollBackward) 18.dp else 0.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                state = listState
                            ) {
                                items(children, key = { it.file.absolutePath }) { directoryEntry ->
                                    val entryNormalized = directoryEntry.file.absolutePath.trimEnd('/')
                                    val isDirectlySelected = entryNormalized in normalizedSelected
                                    val isInherited = !isDirectlySelected && normalizedSelected.any { parent ->
                                        entryNormalized.startsWith("$parent/")
                                    }

                                    FileExplorerItem(
                                        file = directoryEntry.file,
                                        audioCount = directoryEntry.totalAudioCount,
                                        displayName = directoryEntry.displayName,
                                        isWhitelist = isWhitelist,
                                        isSelected = isDirectlySelected,
                                        isInherited = isInherited,
                                        accentColor = accentColor,
                                        onAccentColor = onAccentColor,
                                        accentContainer = accentContainer,
                                        onAccentContainer = onAccentContainer,
                                        onNavigate = { onNavigateTo(directoryEntry.file) },
                                        onToggle = { toggleAction(directoryEntry.file) }
                                    )
                                }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(20.dp)
                        .background(
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                )
                            )
                        )
                )

                ExpressiveScrollBar(
                    listState = listState,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(top = 6.dp, bottom = 16.dp)
                )
            }
        }
    }
}

@Composable
private fun CurrentFolderBanner(
    folderName: String,
    isSelected: Boolean,
    accentColor: Color,
    onAccentColor: Color,
    accentContainer: Color,
    onAccentContainer: Color,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) accentContainer.copy(alpha = 0.55f)
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "current_folder_bg"
    )
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = bgColor,
        onClick = onToggle
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isSelected) Icons.Rounded.Check else Icons.Rounded.Folder,
                contentDescription = null,
                tint = if (isSelected) onAccentContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.folder_picker_select_current),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) onAccentContainer.copy(alpha = 0.8f)
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = folderName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isSelected) onAccentContainer else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = CircleShape,
                color = if (isSelected) accentColor else MaterialTheme.colorScheme.surfaceContainerHighest
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (isSelected) Icons.Rounded.Check else Icons.Rounded.Add,
                        contentDescription = null,
                        tint = if (isSelected) onAccentColor else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(
                            if (isSelected) R.string.folder_picker_selected_badge
                            else R.string.manage_folders_add
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) onAccentColor else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectionDockedBar(
    selectedCount: Int,
    isWhitelist: Boolean,
    accentColor: Color,
    onAccentColor: Color,
    onClear: (() -> Unit)?,
    onDone: () -> Unit
) {
    val summaryText = when {
        selectedCount <= 0 -> stringResource(R.string.folder_picker_footer_empty)
        isWhitelist && selectedCount == 1 -> stringResource(R.string.folder_picker_footer_included_one)
        isWhitelist -> stringResource(R.string.folder_picker_footer_included_many, selectedCount)
        selectedCount == 1 -> stringResource(R.string.folder_picker_footer_excluded_one)
        else -> stringResource(R.string.folder_picker_footer_excluded_many, selectedCount)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = summaryText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selectedCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selectedCount > 0) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (selectedCount > 0 && onClear != null) {
                TextButton(
                    onClick = onClear,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                ) {
                    Text(text = stringResource(R.string.folder_picker_clear_selection))
                }
            }
            Button(
                onClick = onDone,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selectedCount > 0) accentColor else MaterialTheme.colorScheme.primary,
                    contentColor = if (selectedCount > 0) onAccentColor else MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Done,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.action_done),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun ExplorerEmptyState(
    text: String
) {
    ExpressiveEmptyState(
        icon = Icons.Rounded.FolderOff,
        title = text,
        subtitle = null,
        modifier = Modifier.padding(vertical = 36.dp)
    )
}

@Composable
private fun ExplorerLoadingState(
    message: String,
    supportingText: String? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ContainedLoadingIndicator()
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (supportingText != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = supportingText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun FileExplorerItem(
    file: File,
    audioCount: Int,
    displayName: String?,
    isWhitelist: Boolean,
    isSelected: Boolean,
    isInherited: Boolean,
    accentColor: Color,
    onAccentColor: Color,
    accentContainer: Color,
    onAccentContainer: Color,
    onNavigate: () -> Unit,
    onToggle: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    val highlighted = isSelected || isInherited

    val containerColor by animateColorAsState(
        targetValue = when {
            isSelected -> accentContainer.copy(alpha = 0.42f)
            isInherited -> accentContainer.copy(alpha = 0.2f)
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        label = "folder_card_bg"
    )
    val iconBadgeColor by animateColorAsState(
        targetValue = when {
            isSelected -> accentColor
            isInherited -> accentContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHighest
        },
        label = "folder_icon_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            isSelected -> onAccentColor
            isInherited -> onAccentContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "folder_icon_tint"
    )

    val countLabel = when {
        audioCount < 0 -> stringResource(R.string.folder_picker_scanning)
        audioCount == 0 -> stringResource(R.string.folder_picker_no_audio)
        audioCount == 1 -> stringResource(R.string.folder_picker_one_song)
        audioCount > 99 -> stringResource(R.string.folder_picker_overflow_songs)
        else -> stringResource(R.string.folder_picker_many_songs, audioCount)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = containerColor,
        border = if (isSelected) BorderStroke(1.5.dp, accentColor.copy(alpha = 0.65f)) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onNavigate)
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(iconBadgeColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (!isWhitelist && highlighted) {
                        Icons.Rounded.FolderOff
                    } else {
                        Icons.Rounded.Folder
                    },
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = displayName ?: file.name.ifEmpty { file.path },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = countLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isSelected || isInherited) {
                        Surface(
                            shape = CircleShape,
                            color = accentContainer
                        ) {
                            Text(
                                text = stringResource(
                                    when {
                                        isInherited -> R.string.folder_picker_inherited_badge
                                        isWhitelist -> R.string.folder_state_included
                                        else -> R.string.folder_state_excluded
                                    }
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = onAccentContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )

            FilledIconButton(
                onClick = onToggle,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = if (isSelected) accentColor
                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = if (isSelected) onAccentColor
                    else MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = if (isSelected) Icons.Rounded.Check else Icons.Rounded.Add,
                    contentDescription = stringResource(
                        if (isSelected) R.string.folder_picker_selected_badge
                        else R.string.manage_folders_add
                    ),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileExplorerHeader(
    modifier: Modifier,
    currentPath: File,
    rootDirectory: File,
    isAtRoot: Boolean,
    onNavigateUp: () -> Unit,
    onNavigateHome: () -> Unit,
    onNavigateTo: (File) -> Unit,
    navigationEnabled: Boolean
) {
    val listState = rememberLazyListState()

    val breadcrumbs by remember(currentPath, rootDirectory) {
        mutableStateOf(buildList {
            var cursor: File? = currentPath
            val rootPath = rootDirectory.path
            while (cursor != null) {
                add(cursor)
                if (cursor.path == rootPath) break
                cursor = cursor.parentFile
            }
            reverse()
        })
    }

    val defaultRootLabel = stringResource(R.string.manage_folders_internal_storage)
    val rootLabel = remember(rootDirectory, defaultRootLabel) {
        when (rootDirectory.name) {
            "0", "" -> defaultRootLabel
            else -> rootDirectory.name
        }
    }

    val showStartFade by remember { derivedStateOf { listState.canScrollBackward } }
    val showEndFade by remember { derivedStateOf { listState.canScrollForward } }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!isAtRoot && navigationEnabled) {
            IconButton(
                onClick = onNavigateUp,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                ),
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.presentation_batch_g_file_explorer_cd_navigate_up),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        LaunchedEffect(breadcrumbs.size) {
            if (breadcrumbs.isNotEmpty()) {
                listState.animateScrollToItem(breadcrumbs.lastIndex)
            }
        }

        LazyRow(
            state = listState,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val gradientWidth = 24.dp.toPx()

                    if (showStartFade) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, Color.Black),
                                endX = gradientWidth
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }

                    if (showEndFade) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Black, Color.Transparent),
                                startX = size.width - gradientWidth
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
                }
        ) {
            items(breadcrumbs.size, key = { breadcrumbs[it].path }) { index ->
                val file = breadcrumbs[index]
                val isRoot = file.path == rootDirectory.path
                val isLast = index == breadcrumbs.lastIndex
                val label = if (isRoot) rootLabel else file.name.ifEmpty { file.path }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(enabled = !isLast && navigationEnabled) {
                                if (isRoot) onNavigateHome() else onNavigateTo(file)
                            }
                            .background(
                                color = if (isLast) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                shape = CircleShape
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        if (isRoot) {
                            Icon(
                                imageVector = Icons.Rounded.Home,
                                contentDescription = stringResource(R.string.presentation_batch_g_file_explorer_cd_go_root),
                                tint = if (isLast) MaterialTheme.colorScheme.onSecondaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .size(15.dp)
                            )
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (isLast) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (!isLast) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.width(8.dp)) }
        }
    }
}
