@file:kotlin.OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.startune.music.presentation.screens

import android.widget.Toast
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.startune.music.R
import com.startune.music.presentation.settings.search.settingHighlight
import com.startune.music.presentation.viewmodel.LoudnessScanViewModel
import com.startune.music.presentation.viewmodel.SettingsUiState
import com.startune.music.presentation.viewmodel.SettingsViewModel

/**
 * ReplayGain section rows: loudness analysis for untagged songs, and its scan-now
 * action. Nested under ReplayGain: measured loudness only feeds ReplayGain, so while
 * ReplayGain is off the toggle is disabled with an explanation and the scan-now row
 * stays hidden. The stored choice is kept, and analysis resumes on its own when
 * ReplayGain comes back on.
 */
@Composable
internal fun LoudnessAnalysisSettingItems(
    uiState: SettingsUiState,
    settingsViewModel: SettingsViewModel,
    highlightKey: String?,
) {
    SwitchSettingItem(
        title = stringResource(R.string.setcat_loudness_analysis_title),
        subtitle = stringResource(
            if (uiState.replayGainEnabled) {
                R.string.setcat_loudness_analysis_subtitle
            } else {
                R.string.setcat_loudness_analysis_needs_replaygain_subtitle
            }
        ),
        checked = uiState.loudnessAnalysisEnabled,
        onCheckedChange = settingsViewModel::setLoudnessAnalysisEnabled,
        leadingIcon = { Icon(Icons.Rounded.GraphicEq, null, tint = MaterialTheme.colorScheme.secondary) },
        enabled = uiState.replayGainEnabled,
        modifier = Modifier.settingHighlight("item_playback_loudness_analysis", highlightKey)
    )
    if (uiState.replayGainEnabled && uiState.loudnessAnalysisEnabled) {
        LoudnessScanNowItem(highlightKey)
    }
}

@Composable
private fun LoudnessScanNowItem(highlightKey: String?) {
    val viewModel: LoudnessScanViewModel = hiltViewModel()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val measuredCount by viewModel.measuredCount.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val modifier = Modifier.settingHighlight("item_playback_loudness_scan_now", highlightKey)

    val running = progress
    if (running != null) {
        SettingsItem(
            title = stringResource(R.string.setcat_loudness_scan_running_title),
            subtitle = pluralStringResource(
                R.plurals.setcat_loudness_scan_running_subtitle,
                running.total,
                running.done,
                running.total
            ),
            leadingIcon = { Icon(Icons.Rounded.Analytics, null, tint = MaterialTheme.colorScheme.secondary) },
            trailingIcon = {
                CircularWavyProgressIndicator(
                    progress = { running.fraction },
                    modifier = Modifier.size(24.dp)
                )
            },
            modifier = modifier,
            onClick = {}
        )
    } else {
        SettingsItem(
            title = stringResource(R.string.setcat_loudness_scan_now_title),
            subtitle = pluralStringResource(
                R.plurals.setcat_loudness_scan_now_subtitle,
                measuredCount,
                measuredCount
            ),
            leadingIcon = { Icon(Icons.Rounded.Analytics, null, tint = MaterialTheme.colorScheme.secondary) },
            modifier = modifier,
            onClick = {
                viewModel.scanNow()
                Toast.makeText(
                    context,
                    context.getString(R.string.setcat_loudness_scan_started),
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }
}
