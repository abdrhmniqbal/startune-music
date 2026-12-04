package com.startune.music.ui.glancewidget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.startune.music.MainActivity
import com.startune.music.R
import com.startune.music.data.model.PlayerInfo

class GridWidget2x2 : GlanceAppWidget() {

    override val sizeMode = SizeMode.Exact
    override val stateDefinition = PlayerInfoStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val playerInfo = currentState<PlayerInfo>()
            GlanceTheme {
                GridWidget2x2Content(playerInfo = playerInfo, context = context)
            }
        }
    }

    @Composable
    private fun GridWidget2x2Content(
        playerInfo: PlayerInfo,
        context: Context
    ) {
        val title = playerInfo.songTitle.ifEmpty { context.getString(R.string.app_name) }
        val artist = playerInfo.artistName.ifEmpty { context.getString(R.string.widget_tap_to_open) }
        val isPlaying = playerInfo.isPlaying
        val colors = playerInfo.getWidgetColors()

        val size = LocalSize.current
        val minSide = min(size.width, size.height).coerceAtLeast(130.dp)
        val artSize = (minSide.value * 0.40f).dp.coerceIn(54.dp, 80.dp)
        val playSize = (minSide.value * 0.29f).dp.coerceIn(44.dp, 56.dp)
        val playCorner = if (isPlaying) 16.dp else (playSize / 2)

        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .clickable(actionStartActivity<MainActivity>()),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = GlanceModifier
                    .size(minSide)
                    .background(colors.surface)
                    .cornerRadius(30.dp)
                    .padding(12.dp)
            ) {
                Column(
                    modifier = GlanceModifier.fillMaxSize()
                ) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        AlbumArtImage(
                            modifier = GlanceModifier.size(artSize),
                            bitmapData = playerInfo.albumArtBitmapData,
                            albumArtUri = playerInfo.albumArtUri,
                            size = artSize,
                            context = context,
                            cornerRadius = 18.dp
                        )

                        Spacer(GlanceModifier.defaultWeight())

                        PlayPauseButton(
                            modifier = GlanceModifier.size(playSize),
                            isPlaying = isPlaying,
                            backgroundColor = colors.playPauseBackground,
                            iconColor = colors.playPauseIcon,
                            cornerRadius = playCorner,
                            iconSize = 24.dp
                        )
                    }

                    Spacer(GlanceModifier.defaultWeight())

                    Text(
                        text = title,
                        style = TextStyle(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface
                        ),
                        maxLines = 1
                    )
                    Spacer(GlanceModifier.height(1.dp))
                    Text(
                        text = artist,
                        style = TextStyle(
                            fontSize = 11.sp,
                            color = colors.artist
                        ),
                        maxLines = 1
                    )

                    Spacer(GlanceModifier.height(8.dp))

                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PreviousButton(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .height(34.dp),
                            backgroundColor = colors.surfaceHigh,
                            iconColor = colors.onSurface,
                            cornerRadius = 17.dp,
                            iconSize = 18.dp
                        )

                        Spacer(GlanceModifier.width(6.dp))

                        NextButton(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .height(34.dp),
                            backgroundColor = colors.surfaceHigh,
                            iconColor = colors.onSurface,
                            cornerRadius = 17.dp,
                            iconSize = 18.dp
                        )
                    }
                }
            }
        }
    }
}
