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
import androidx.media3.common.Player
import com.startune.music.MainActivity
import com.startune.music.R
import com.startune.music.data.model.PlayerInfo

class ControlWidget4x2 : GlanceAppWidget() {

    override val sizeMode = SizeMode.Exact
    override val stateDefinition = PlayerInfoStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val playerInfo = currentState<PlayerInfo>()
            GlanceTheme {
                ControlWidget4x2Content(playerInfo = playerInfo, context = context)
            }
        }
    }

    @Composable
    internal fun ControlWidget4x2Content(
        playerInfo: PlayerInfo,
        context: Context
    ) {
        val title = playerInfo.songTitle.ifEmpty { context.getString(R.string.app_name) }
        val artist = playerInfo.artistName.ifEmpty { context.getString(R.string.widget_tap_to_open) }
        val isPlaying = playerInfo.isPlaying
        val isFavorite = playerInfo.isFavorite
        val isShuffleEnabled = playerInfo.isShuffleEnabled
        val repeatMode = playerInfo.repeatMode
        val colors = playerInfo.getWidgetColors()

        // Launchers can place this taller than its 4x2 target; scale the artwork and
        // controls with the actual height and add progress, instead of leaving a void
        // between the header and the controls.
        val size = LocalSize.current
        val artSize = (size.height * 0.36f).coerceIn(56.dp, 96.dp)
        val controlsHeight = (size.height * 0.27f).coerceIn(46.dp, 64.dp)
        val toggleSize = controlsHeight - 2.dp
        val playWidth = (controlsHeight * 1.55f).coerceIn(72.dp, 100.dp)
        val showProgress = size.height >= 165.dp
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
                                fontSize = if (size.height >= 190.dp) 19.sp else 17.sp,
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

                    Spacer(GlanceModifier.width(8.dp))

                    FavoriteButton(
                        modifier = GlanceModifier.size(42.dp),
                        isFavorite = isFavorite,
                        backgroundColor = if (isFavorite) colors.prevNextBackground else colors.surfaceHigh,
                        iconColor = if (isFavorite) colors.prevNextIcon else colors.artist,
                        cornerRadius = 21.dp,
                        iconSize = 21.dp
                    )
                }

                Spacer(GlanceModifier.defaultWeight())

                if (showProgress) {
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ShuffleButton(
                        modifier = GlanceModifier.size(toggleSize),
                        backgroundColor = if (isShuffleEnabled) colors.prevNextBackground else colors.surfaceHigh,
                        iconColor = if (isShuffleEnabled) colors.prevNextIcon else colors.artist,
                        cornerRadius = toggleSize / 2
                    )

                    Spacer(GlanceModifier.width(6.dp))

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

                    Spacer(GlanceModifier.width(6.dp))

                    val isRepeatActive = repeatMode != Player.REPEAT_MODE_OFF
                    val repeatIcon = if (repeatMode == Player.REPEAT_MODE_ONE) {
                        R.drawable.rounded_repeat_one_24
                    } else {
                        R.drawable.rounded_repeat_24
                    }
                    RepeatButton(
                        modifier = GlanceModifier.size(toggleSize),
                        iconRes = repeatIcon,
                        backgroundColor = if (isRepeatActive) colors.prevNextBackground else colors.surfaceHigh,
                        iconColor = if (isRepeatActive) colors.prevNextIcon else colors.artist,
                        cornerRadius = toggleSize / 2
                    )
                }
            }
        }
    }
}
