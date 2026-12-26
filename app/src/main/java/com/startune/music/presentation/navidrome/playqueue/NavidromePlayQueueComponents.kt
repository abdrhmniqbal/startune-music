package com.startune.music.presentation.navidrome.playqueue

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.startune.music.R
import com.startune.music.data.navidrome.NavidromePlayQueueSync
import com.startune.music.data.navidrome.NavidromeServerPlayQueue
import com.startune.music.presentation.components.QueueToolbarMenuButton
import com.startune.music.presentation.viewmodel.PlayerViewModel
import com.startune.music.presentation.viewmodel.sharedPlayerViewModel
import com.startune.music.ui.theme.RoundedSans
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** "Continue from server" and the queue saving switch for Navidrome and Subsonic. */
@HiltViewModel
class NavidromePlayQueueViewModel @Inject constructor(
    private val playQueueSync: NavidromePlayQueueSync,
    @ApplicationContext private val context: Context
) : ViewModel() {

    /** Whether a server is connected, so its queue can be loaded. */
    val isAvailable: StateFlow<Boolean> = playQueueSync.isAvailable

    val isSaveEnabled: StateFlow<Boolean> = playQueueSync.isSaveEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    fun setSaveEnabled(enabled: Boolean) {
        viewModelScope.launch { playQueueSync.setSaveEnabled(enabled) }
    }

    /** Loads the server queue and hands it to [play]; says so when there is none. */
    fun continueFromServer(play: (NavidromeServerPlayQueue) -> Unit) {
        if (_isLoading.value) return
        _isLoading.value = true
        viewModelScope.launch {
            playQueueSync.loadServerQueue()
                .onSuccess { queue ->
                    if (queue != null) {
                        play(queue)
                    } else {
                        toast(R.string.navidrome_play_queue_empty)
                    }
                }
                .onFailure { toast(R.string.navidrome_play_queue_load_failed) }
            _isLoading.value = false
        }
    }

    private fun toast(message: Int) {
        Toast.makeText(context, context.getString(message), Toast.LENGTH_SHORT).show()
    }
}

private fun PlayerViewModel.playServerQueue(queue: NavidromeServerPlayQueue, queueName: String) =
    playServerQueue(queue.songs, queue.startIndex, queue.positionMs, queueName)

/**
 * Queue menu entry: replaces the queue with the one saved on the server. Hidden when
 * no server is connected.
 */
@Composable
fun ContinueFromServerMenuButton(
    onClick: () -> Unit,
    playerViewModel: PlayerViewModel = sharedPlayerViewModel(),
    viewModel: NavidromePlayQueueViewModel = hiltViewModel()
) {
    val isAvailable by viewModel.isAvailable.collectAsStateWithLifecycle()
    if (!isAvailable) return
    val queueName = stringResource(R.string.navidrome_play_queue_source)
    QueueToolbarMenuButton(
        text = stringResource(R.string.navidrome_play_queue_continue),
        icon = Icons.Rounded.CloudDownload,
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        onClick = {
            onClick()
            viewModel.continueFromServer { queue ->
                playerViewModel.playServerQueue(queue, queueName)
            }
        }
    )
}

/** Dashboard card: the queue saving switch and "Continue from server". */
@Composable
fun NavidromePlayQueueCard(
    shape: Shape,
    modifier: Modifier = Modifier,
    playerViewModel: PlayerViewModel = sharedPlayerViewModel(),
    viewModel: NavidromePlayQueueViewModel = hiltViewModel()
) {
    val isSaveEnabled by viewModel.isSaveEnabled.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.navidrome_play_queue_sync_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = RoundedSans,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.navidrome_play_queue_sync_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = RoundedSans,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(checked = isSaveEnabled, onCheckedChange = viewModel::setSaveEnabled)
            }
            Spacer(modifier = Modifier.height(12.dp))
            FilledTonalButton(
                onClick = {
                    viewModel.continueFromServer { queue ->
                        playerViewModel.playServerQueue(
                            queue,
                            resources.getString(R.string.navidrome_play_queue_source)
                        )
                    }
                },
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            ) {
                Icon(
                    Icons.Rounded.CloudDownload,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    stringResource(R.string.navidrome_play_queue_continue),
                    fontFamily = RoundedSans
                )
            }
        }
    }
}
