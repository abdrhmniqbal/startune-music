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
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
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
    private fun BarWidget4x1Content(
        playerInfo: PlayerInfo,
        context: Context
    ) {
        val title = playerInfo.songTitle.ifEmpty { context.getString(R.string.app_name) }
        val artist = playerInfo.artistName.ifEmpty { context.getString(R.string.widget_tap_to_open) }
        val isPlaying = playerInfo.isPlaying
        val colors = playerInfo.getWidgetColors()

        val widgetCornerRadius = 36.dp
        val playButtonCornerRadius = if (isPlaying) 15.dp else 21.dp

        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(colors.surface)
                .cornerRadius(widgetCornerRadius)
                .padding(horizontal = 11.dp, vertical = 10.dp)
                .clickable(actionStartActivity<MainActivity>())
        ) {
            Row(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.Horizontal.Start
            ) {
                AlbumArtImage(
                    modifier = GlanceModifier.size(50.dp),
                    bitmapData = playerInfo.albumArtBitmapData,
                    albumArtUri = playerInfo.albumArtUri,
                    size = 50.dp,
                    context = context,
                    cornerRadius = 25.dp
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
                    modifier = GlanceModifier.size(38.dp),
                    backgroundColor = colors.surfaceHigh,
                    iconColor = colors.onSurface,
                    cornerRadius = 19.dp,
                    iconSize = 19.dp
                )

                Spacer(GlanceModifier.width(6.dp))

                PlayPauseButton(
                    modifier = GlanceModifier.width(48.dp).height(42.dp),
                    isPlaying = isPlaying,
                    backgroundColor = colors.playPauseBackground,
                    iconColor = colors.playPauseIcon,
                    cornerRadius = playButtonCornerRadius,
                    iconSize = 22.dp
                )

                Spacer(GlanceModifier.width(6.dp))

                NextButton(
                    modifier = GlanceModifier.size(38.dp),
                    backgroundColor = colors.surfaceHigh,
                    iconColor = colors.onSurface,
                    cornerRadius = 19.dp,
                    iconSize = 19.dp
                )
            }
        }
    }
}
