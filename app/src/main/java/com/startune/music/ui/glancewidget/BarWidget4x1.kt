package com.startune.music.ui.glancewidget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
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
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.startune.music.R
import com.startune.music.data.model.PlayerInfo

class BarWidget4x1 : GlanceAppWidget() {

    override val sizeMode = SizeMode.Exact
    override val stateDefinition = PlayerInfoStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val playerInfo = currentState<PlayerInfo>()
            GlanceTheme {
                BarWidget4x1Content(playerInfo = playerInfo, context = context)
            }
        }
    }

    @Composable
    internal fun BarWidget4x1Content(
        playerInfo: PlayerInfo,
        context: Context
    ) {
        val title = playerInfo.songTitle.ifEmpty { context.getString(R.string.app_name) }
        val artist = playerInfo.artistName.ifEmpty { context.getString(R.string.widget_tap_to_open) }
        val isPlaying = playerInfo.isPlaying
        val colors = playerInfo.getWidgetColors()
        val size = LocalSize.current

        // Designed as a single 4x1 row, but launchers can place it much taller. Past
        // roughly two rows it switches to the same two-row shape as the Control widget
        // (header, progress, pill controls) instead of centering one small row in a
        // sea of empty space, so both widgets look consistent at tall sizes.
        if (size.height >= 132.dp) {
            BarWidgetTallContent(
                playerInfo = playerInfo,
                title = title,
                artist = artist,
                colors = colors,
                context = context
            )
            return
        }

        val artSize = (size.height - 20.dp).coerceIn(44.dp, 64.dp)
        val buttonSize = (size.height * 0.52f).coerceIn(36.dp, 48.dp)
        val playHeight = (size.height * 0.58f).coerceIn(40.dp, 52.dp)
        val playWidth = (playHeight * 1.15f).coerceIn(46.dp, 60.dp)
        val playButtonCornerRadius = if (isPlaying) 15.dp else playHeight / 2

        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(colors.surface)
                .cornerRadius(36.dp)
                .padding(horizontal = 11.dp, vertical = 10.dp)
                .clickable(openPlayerActivityAction())
        ) {
            Row(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.Horizontal.Start
            ) {
                AlbumArtImage(
                    modifier = GlanceModifier.size(artSize),
                    bitmapData = playerInfo.albumArtBitmapData,
                    albumArtUri = playerInfo.albumArtUri,
                    size = artSize,
                    context = context,
                    cornerRadius = artSize / 2
                )

                Spacer(GlanceModifier.width(10.dp))

                Column(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .fillMaxHeight(),
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = TextStyle(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface
                        ),
                        maxLines = 1
                    )
                    Spacer(GlanceModifier.height(1.dp))
                    Text(
                        text = artist,
                        style = TextStyle(
                            fontSize = 12.sp,
                            color = colors.artist
                        ),
                        maxLines = 1
                    )
                }

                Spacer(GlanceModifier.width(8.dp))

                PreviousButton(
                    modifier = GlanceModifier.size(buttonSize),
                    backgroundColor = colors.surfaceHigh,
                    iconColor = colors.onSurface,
                    cornerRadius = buttonSize / 2,
                    iconSize = 19.dp
                )

                Spacer(GlanceModifier.width(6.dp))

                PlayPauseButton(
                    modifier = GlanceModifier.width(playWidth).height(playHeight),
                    isPlaying = isPlaying,
                    backgroundColor = colors.playPauseBackground,
                    iconColor = colors.playPauseIcon,
                    cornerRadius = playButtonCornerRadius,
                    iconSize = 22.dp
                )

                Spacer(GlanceModifier.width(6.dp))

                NextButton(
                    modifier = GlanceModifier.size(buttonSize),
                    backgroundColor = colors.surfaceHigh,
                    iconColor = colors.onSurface,
                    cornerRadius = buttonSize / 2,
                    iconSize = 19.dp
                )
            }
        }
    }

    @Composable
    private fun BarWidgetTallContent(
        playerInfo: PlayerInfo,
        title: String,
        artist: String,
        colors: WidgetColors,
        context: Context
    ) {
        val size = LocalSize.current
        val isPlaying = playerInfo.isPlaying
        val artSize = (size.height * 0.34f).coerceIn(64.dp, 92.dp)
        val controlsHeight = (size.height * 0.25f).coerceIn(48.dp, 62.dp)
        val playWidth = (controlsHeight * 1.55f).coerceIn(74.dp, 96.dp)
        val playButtonCornerRadius = if (isPlaying) 18.dp else controlsHeight / 2

        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(colors.surface)
                .cornerRadius(30.dp)
                .padding(14.dp)
                .clickable(openPlayerActivityAction())
        ) {
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AlbumArtImage(
                        modifier = GlanceModifier.size(artSize),
                        bitmapData = playerInfo.albumArtBitmapData,
                        albumArtUri = playerInfo.albumArtUri,
                        size = artSize,
                        context = context,
                        cornerRadius = 20.dp
                    )

                    Spacer(GlanceModifier.width(12.dp))

                    Column(
                        modifier = GlanceModifier.defaultWeight(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title,
                            style = TextStyle(
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.onSurface
                            ),
                            maxLines = 2
                        )
                        Spacer(GlanceModifier.height(3.dp))
                        Text(
                            text = artist,
                            style = TextStyle(
                                fontSize = 13.sp,
                                color = colors.artist
                            ),
                            maxLines = 1
                        )
                    }
                }

                Spacer(GlanceModifier.defaultWeight())

                if (size.height >= 175.dp) {
                    WidgetProgressBar(
                        currentPositionMs = playerInfo.currentPositionMs,
                        totalDurationMs = playerInfo.totalDurationMs,
                        trackWidth = size.width - 28.dp,
                        colors = colors
                    )
                    Spacer(GlanceModifier.height(12.dp))
                }

                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PreviousButton(
                        modifier = GlanceModifier.defaultWeight().height(controlsHeight),
                        backgroundColor = colors.surfaceHigh,
                        iconColor = colors.onSurface,
                        cornerRadius = controlsHeight / 2,
                        iconSize = 22.dp
                    )

                    Spacer(GlanceModifier.width(6.dp))

                    PlayPauseButton(
                        modifier = GlanceModifier.width(playWidth).height(controlsHeight),
                        isPlaying = isPlaying,
                        backgroundColor = colors.playPauseBackground,
                        iconColor = colors.playPauseIcon,
                        cornerRadius = playButtonCornerRadius,
                        iconSize = 26.dp
                    )

                    Spacer(GlanceModifier.width(6.dp))

                    NextButton(
                        modifier = GlanceModifier.defaultWeight().height(controlsHeight),
                        backgroundColor = colors.surfaceHigh,
                        iconColor = colors.onSurface,
                        cornerRadius = controlsHeight / 2,
                        iconSize = 22.dp
                    )
                }
            }
        }
    }
}
