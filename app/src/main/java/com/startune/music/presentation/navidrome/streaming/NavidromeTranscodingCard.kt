package com.startune.music.presentation.navidrome.streaming

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.startune.music.R
import com.startune.music.data.navidrome.NavidromeStreamFormat
import com.startune.music.data.navidrome.NavidromeTranscodeProfile
import com.startune.music.ui.theme.RoundedSans

/**
 * Streaming transcoding for the selected Navidrome account: format and max
 * bitrate, original by default. Downloads are not affected and always keep
 * the original file, which the subtitle says out loud.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NavidromeTranscodingCard(
    profile: NavidromeTranscodeProfile,
    onProfileChange: (NavidromeTranscodeProfile) -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier
) {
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
            Text(
                text = stringResource(R.string.navidrome_transcoding_title),
                style = MaterialTheme.typography.titleMedium,
                fontFamily = RoundedSans,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.navidrome_transcoding_subtitle),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = RoundedSans,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NavidromeStreamFormat.entries.forEach { format ->
                    FilterChip(
                        selected = profile.format == format,
                        onClick = { onProfileChange(profile.copy(format = format)) },
                        label = {
                            Text(
                                text = stringResource(format.labelRes()),
                                fontFamily = RoundedSans
                            )
                        }
                    )
                }
            }
            if (!profile.isOriginal) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.navidrome_transcoding_bitrate),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = RoundedSans,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NavidromeTranscodeProfile.BITRATE_OPTIONS_KBPS.forEach { bitRate ->
                        FilterChip(
                            selected = profile.bitRateKbps == bitRate,
                            onClick = {
                                onProfileChange(profile.copy(bitRateKbps = bitRate))
                            },
                            label = {
                                Text(
                                    text = stringResource(
                                        R.string.navidrome_transcoding_bitrate_value,
                                        bitRate
                                    ),
                                    fontFamily = RoundedSans
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun NavidromeStreamFormat.labelRes(): Int = when (this) {
    NavidromeStreamFormat.ORIGINAL -> R.string.navidrome_transcoding_original
    NavidromeStreamFormat.OPUS -> R.string.navidrome_transcoding_opus
    NavidromeStreamFormat.MP3 -> R.string.navidrome_transcoding_mp3
    NavidromeStreamFormat.AAC -> R.string.navidrome_transcoding_aac
}
