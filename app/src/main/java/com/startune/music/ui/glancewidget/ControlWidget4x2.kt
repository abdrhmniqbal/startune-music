package com.startune.music.ui.glancewidget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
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
    private fun ControlWidget4x2Content(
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

        val playButtonCornerRadius = if (isPlaying) 16.dp else 22.dp

        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(colors.surface)
                .cornerRadius(30.dp)
                .padding(14.dp)
                .clickable(actionStartActivity<MainActivity>())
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
                        modifier = GlanceModifier.size(60.dp),
                        bitmapData = playerInfo.albumArtBitmapData,
                        albumArtUri = playerInfo.albumArtUri,
                        size = 60.dp,
                        context = context,
                        cornerRadius = 18.dp
                    )

                    Spacer(GlanceModifier.width(12.dp))

                    Column(
                        modifier = GlanceModifier.defaultWeight(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title,
                            style = TextStyle(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.onSurface
                            ),
                            maxLines = 1
                        )
                        Spacer(GlanceModifier.height(2.dp))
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
                        modifier = GlanceModifier.size(40.dp),
                        isFavorite = isFavorite,
                        backgroundColor = if (isFavorite) colors.prevNextBackground else colors.surfaceHigh,
                        iconColor = if (isFavorite) colors.prevNextIcon else colors.artist,
                        cornerRadius = 20.dp
                    )
                }

                Spacer(GlanceModifier.defaultWeight())

                if (playerInfo.totalDurationMs > 0L) {
                    WidgetProgressBar(
                        currentPositionMs = playerInfo.currentPositionMs,
                        totalDurationMs = playerInfo.totalDurationMs,
                        activeColor = colors.playPauseBackground,
                        trackColor = colors.surfaceHighest,
                        textColor = colors.artist
                    )
                    Spacer(GlanceModifier.height(10.dp))
                }

                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ShuffleButton(
                        modifier = GlanceModifier.size(44.dp),
                        backgroundColor = if (isShuffleEnabled) colors.prevNextBackground else colors.surfaceHigh,
                        iconColor = if (isShuffleEnabled) colors.prevNextIcon else colors.artist,
                        cornerRadius = 22.dp
                    )

                    Spacer(GlanceModifier.width(6.dp))

                    PreviousButton(
                        modifier = GlanceModifier.defaultWeight().height(44.dp),
                        backgroundColor = colors.surfaceHigh,
                        iconColor = colors.onSurface,
                        cornerRadius = 22.dp
                    )

                    Spacer(GlanceModifier.width(6.dp))

                    PlayPauseButton(
                        modifier = GlanceModifier.width(72.dp).height(44.dp),
                        isPlaying = isPlaying,
                        backgroundColor = colors.playPauseBackground,
                        iconColor = colors.playPauseIcon,
                        cornerRadius = playButtonCornerRadius,
                        iconSize = 24.dp
                    )

                    Spacer(GlanceModifier.width(6.dp))

                    NextButton(
                        modifier = GlanceModifier.defaultWeight().height(44.dp),
                        backgroundColor = colors.surfaceHigh,
                        iconColor = colors.onSurface,
                        cornerRadius = 22.dp
                    )

                    Spacer(GlanceModifier.width(6.dp))

                    val isRepeatActive = repeatMode != Player.REPEAT_MODE_OFF
                    val repeatIcon = if (repeatMode == Player.REPEAT_MODE_ONE) {
                        R.drawable.rounded_repeat_one_24
                    } else {
                        R.drawable.rounded_repeat_24
                    }
                    RepeatButton(
                        modifier = GlanceModifier.size(44.dp),
                        iconRes = repeatIcon,
                        backgroundColor = if (isRepeatActive) colors.prevNextBackground else colors.surfaceHigh,
                        iconColor = if (isRepeatActive) colors.prevNextIcon else colors.artist,
                        cornerRadius = 22.dp
                    )
                }
            }
        }
    }
}
