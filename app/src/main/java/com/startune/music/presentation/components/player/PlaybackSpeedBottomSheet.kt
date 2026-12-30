package com.startune.music.presentation.components.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.startune.music.R
import com.startune.music.presentation.components.PlaybackPitchControls
import com.startune.music.presentation.components.PlaybackSpeedControls
import com.startune.music.presentation.components.rememberModalSheetState
import com.startune.music.ui.theme.RoundedSans
import kotlinx.coroutines.launch

/**
 * The playback speed and pitch picker, reachable from the player. Speed and pitch are
 * separate parameters, edited through the same persisted preferences as Settings, so both
 * survive player swaps, crossfades and restarts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackSpeedBottomSheet(
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    pitch: Float,
    onPitchChange: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
            )
        },
        containerColor = colorScheme.surfaceContainerHigh,
        tonalElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val titleStyle = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = RoundedSans,
                fontWeight = FontWeight.Bold
            )
            PlaybackSpeedControls(
                speed = speed,
                onSpeedChange = onSpeedChange,
                titleStyle = titleStyle
            )

            HorizontalDivider(color = colorScheme.onSurfaceVariant.copy(alpha = 0.2f))

            PlaybackPitchControls(
                pitch = pitch,
                onPitchChange = onPitchChange,
                titleStyle = titleStyle
            )

            Button(
                onClick = {
                    scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.action_done))
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
