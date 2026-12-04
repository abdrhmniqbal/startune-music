package com.startune.music.presentation.screens

import com.startune.music.presentation.components.CollapsibleTopBarScaffold
import androidx.compose.foundation.layout.PaddingValues
import com.startune.music.presentation.components.MiniPlayerHeight
import com.startune.music.ui.theme.RoundedSans
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.startune.music.R
import com.startune.music.presentation.components.ExpressiveEmptyState
import com.startune.music.presentation.components.ExpressiveScrollBar
import com.startune.music.data.library.DuplicateFinder
import com.startune.music.data.model.Song
import com.startune.music.presentation.viewmodel.DuplicateSongsViewModel
import com.startune.music.presentation.viewmodel.PlayerViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DuplicateSongsScreen(
    navController: NavController,
    playerViewModel: PlayerViewModel,
    viewModel: DuplicateSongsViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val duplicatesQueueName = stringResource(R.string.duplicates_title)
    val lazyListState = rememberLazyListState()

    CollapsibleTopBarScaffold(
        title = stringResource(R.string.duplicates_title),
        lazyListState = lazyListState,
        onBackClick = { navController.navigateUp() }
    ) { topPadding ->
        when {
            uiState.isLoading -> {
                Box(Modifier.fillMaxSize().padding(top = topPadding), contentAlignment = Alignment.Center) {
                    ContainedLoadingIndicator()
                }
            }

            uiState.groups.isEmpty() -> {
                Box(Modifier.fillMaxSize().padding(top = topPadding), contentAlignment = Alignment.Center) {
                    ExpressiveEmptyState(
                        iconRes = R.drawable.rounded_music_off_24,
                        titleRes = R.string.duplicates_none,
                        subtitleRes = R.string.duplicates_none_subtitle
                    )
                }
            }

            else -> {
                LazyColumn(
                    state = lazyListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = topPadding,
                        bottom = MiniPlayerHeight + ListExtraBottomGap
                    ),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    item {
                        Text(
                            text = stringResource(
                                R.string.duplicates_summary,
                                uiState.groups.size,
                                uiState.totalDuplicates
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    items(uiState.groups, key = { it.title + "|" + it.artist + "|" + it.songs.first().id }) { group ->
                        DuplicateGroupCard(
                            group = group,
                            onSongClick = { song ->
                                playerViewModel.playSongs(group.songs, song, queueName = duplicatesQueueName)
                            }
                        )
                    }
                }
                ExpressiveScrollBar(
                    listState = lazyListState,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(
                            top = topPadding + 12.dp,
                            bottom = MiniPlayerHeight + 16.dp,
                            end = 14.dp
                        )
                )
            }
        }
    }
}

@Composable
private fun DuplicateGroupCard(
    group: DuplicateFinder.DuplicateGroup,
    onSongClick: (Song) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(
            text = stringResource(R.string.duplicates_group_title_format, group.title, group.artist),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = stringResource(R.string.duplicates_group_count, group.songs.size),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        group.songs.forEach { song ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSongClick(song) }
                    .padding(vertical = 6.dp)
            ) {
                Text(
                    text = song.album.ifBlank { song.title },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = song.path,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
