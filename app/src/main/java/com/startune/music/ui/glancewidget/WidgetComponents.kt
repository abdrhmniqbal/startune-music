package com.startune.music.ui.glancewidget

import java.util.Locale
import androidx.glance.text.TextStyle
import androidx.glance.text.Text
import androidx.glance.layout.width
import androidx.glance.layout.height
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.Spacer
import androidx.glance.layout.Row
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.compose.ui.unit.sp
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.LocalContext
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.size
import androidx.glance.unit.ColorProvider
import com.startune.music.R
import timber.log.Timber

@Composable
fun AlbumArtImage(
    modifier: GlanceModifier = GlanceModifier,
    bitmapData: ByteArray?,
    albumArtUri: String? = null,
    size: Dp,
    context: Context,
    cornerRadius: Dp
) {
    val imageProvider = bitmapData?.let { data ->
        val cacheKey = AlbumArtBitmapCache.getKey(data)
        var bitmap = AlbumArtBitmapCache.getBitmap(cacheKey)

        if (bitmap == null) {
            try {
                val options = BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                BitmapFactory.decodeByteArray(data, 0, data.size, options)

                var inSampleSize = 1
                val targetSizePx = (size.value * context.resources.displayMetrics.density).toInt()

                if (options.outHeight > targetSizePx || options.outWidth > targetSizePx) {
                    val halfHeight = options.outHeight / 2
                    val halfWidth = options.outWidth / 2
                    while (halfHeight / inSampleSize >= targetSizePx &&
                        halfWidth / inSampleSize >= targetSizePx
                    ) {
                        inSampleSize *= 2
                    }
                }

                options.inSampleSize = inSampleSize
                options.inJustDecodeBounds = false
                bitmap = BitmapFactory.decodeByteArray(data, 0, data.size, options)

                bitmap?.let { AlbumArtBitmapCache.putBitmap(cacheKey, it) }
            } catch (e: Exception) {
                Timber.tag("WidgetImage").e(e, "Error decoding bitmap")
                bitmap = null
            }
        }
        bitmap?.let { ImageProvider(it) }
    } ?: albumArtUri?.let { rawUri ->
        val cacheKey = "uri:$rawUri"
        var bitmap = AlbumArtBitmapCache.getBitmap(cacheKey)
        if (bitmap == null) {
            bitmap = decodeAlbumArtFromUri(
                context = context,
                rawUri = rawUri,
                requestedSize = size
            )
            bitmap?.let { AlbumArtBitmapCache.putBitmap(cacheKey, it) }
        }
        bitmap?.let { ImageProvider(it) }
    }

    val cdAlbumArt = context.getString(R.string.widget_album_art)
    val cdPlaceholder = context.getString(R.string.widget_album_art_placeholder)
    Box(
        modifier = modifier
    ) {
        if (imageProvider != null) {
            Image(
                provider = imageProvider,
                contentDescription = cdAlbumArt,
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(cornerRadius),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(cornerRadius)
                    .background(GlanceTheme.colors.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_music_placeholder),
                    contentDescription = cdPlaceholder,
                    modifier = GlanceModifier.size(size * 0.6f),
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant)
                )
            }
        }
    }
}

private fun decodeAlbumArtFromUri(
    context: Context,
    rawUri: String,
    requestedSize: Dp,
): Bitmap? {
    val targetPx = (requestedSize.value * context.resources.displayMetrics.density)
        .toInt()
        .coerceAtLeast(64)
    return decodeWidgetAlbumArtBitmap(
        context = context,
        rawUri = rawUri,
        targetWidthPx = targetPx,
        targetHeightPx = targetPx,
    )
}

@Composable
fun WidgetIconButton(
    modifier: GlanceModifier,
    action: Action,
    backgroundColor: ColorProvider,
    iconColor: ColorProvider,
    imageProvider: ImageProvider,
    contentDescription: String,
    iconSize: Dp = 20.dp,
    cornerRadius: Dp
) {
    Box(
        modifier = modifier
            .background(backgroundColor)
            .cornerRadius(cornerRadius)
            .clickable(action),
        contentAlignment = Alignment.Center
    ) {
        Image(
            provider = imageProvider,
            contentDescription = contentDescription,
            modifier = GlanceModifier.size(iconSize),
            colorFilter = ColorFilter.tint(iconColor)
        )
    }
}

@Composable
fun PreviousButton(
    modifier: GlanceModifier,
    backgroundColor: ColorProvider,
    iconColor: ColorProvider,
    cornerRadius: Dp,
    iconSize: Dp = 20.dp
) {
    val context = LocalContext.current
    val params = actionParametersOf(PlayerActions.key to PlayerActions.PREVIOUS)
    WidgetIconButton(
        modifier = modifier,
        action = actionRunCallback<PlayerControlActionCallback>(params),
        backgroundColor = backgroundColor,
        iconColor = iconColor,
        imageProvider = ImageProvider(R.drawable.rounded_skip_previous_filled_24),
        contentDescription = context.getString(R.string.previous_track),
        iconSize = iconSize,
        cornerRadius = cornerRadius
    )
}

@Composable
fun NextButton(
    modifier: GlanceModifier,
    backgroundColor: ColorProvider,
    iconColor: ColorProvider,
    cornerRadius: Dp,
    iconSize: Dp = 20.dp
) {
    val context = LocalContext.current
    val params = actionParametersOf(PlayerActions.key to PlayerActions.NEXT)
    WidgetIconButton(
        modifier = modifier,
        action = actionRunCallback<PlayerControlActionCallback>(params),
        backgroundColor = backgroundColor,
        iconColor = iconColor,
        imageProvider = ImageProvider(R.drawable.rounded_skip_next_filled_24),
        contentDescription = context.getString(R.string.next_track),
        iconSize = iconSize,
        cornerRadius = cornerRadius
    )
}

@Composable
fun PlayPauseButton(
    modifier: GlanceModifier,
    isPlaying: Boolean,
    backgroundColor: ColorProvider,
    iconColor: ColorProvider,
    cornerRadius: Dp,
    iconSize: Dp = 22.dp
) {
    val context = LocalContext.current
    val params = actionParametersOf(PlayerActions.key to PlayerActions.PLAY_PAUSE)
    WidgetIconButton(
        modifier = modifier,
        action = actionRunCallback<PlayerControlActionCallback>(params),
        backgroundColor = backgroundColor,
        iconColor = iconColor,
        imageProvider = ImageProvider(
            if (isPlaying) R.drawable.rounded_pause_filled_24
            else R.drawable.rounded_play_arrow_filled_24
        ),
        contentDescription = context.getString(
            if (isPlaying) R.string.cd_pause else R.string.play_playback
        ),
        iconSize = iconSize,
        cornerRadius = cornerRadius
    )
}

@Composable
fun ShuffleButton(
    modifier: GlanceModifier,
    backgroundColor: ColorProvider,
    iconColor: ColorProvider,
    cornerRadius: Dp
) {
    val context = LocalContext.current
    val params = actionParametersOf(PlayerActions.key to PlayerActions.SHUFFLE)
    WidgetIconButton(
        modifier = modifier,
        action = actionRunCallback<PlayerControlActionCallback>(params),
        backgroundColor = backgroundColor,
        iconColor = iconColor,
        imageProvider = ImageProvider(R.drawable.rounded_shuffle_24),
        contentDescription = context.getString(R.string.shortcut_shuffle_short),
        cornerRadius = cornerRadius
    )
}

@Composable
fun RepeatButton(
    modifier: GlanceModifier,
    backgroundColor: ColorProvider,
    iconRes: Int,
    iconColor: ColorProvider,
    cornerRadius: Dp
) {
    val context = LocalContext.current
    val params = actionParametersOf(PlayerActions.key to PlayerActions.REPEAT)
    WidgetIconButton(
        modifier = modifier,
        action = actionRunCallback<PlayerControlActionCallback>(params),
        backgroundColor = backgroundColor,
        iconColor = iconColor,
        imageProvider = ImageProvider(iconRes),
        contentDescription = context.getString(R.string.cd_repeat),
        cornerRadius = cornerRadius
    )
}

@Composable
fun FavoriteButton(
    modifier: GlanceModifier,
    isFavorite: Boolean,
    backgroundColor: ColorProvider,
    iconColor: ColorProvider,
    cornerRadius: Dp = 20.dp,
    iconSize: Dp = 20.dp
) {
    val context = LocalContext.current
    val params = actionParametersOf(PlayerActions.key to PlayerActions.FAVORITE)
    WidgetIconButton(
        modifier = modifier,
        action = actionRunCallback<PlayerControlActionCallback>(params),
        backgroundColor = backgroundColor,
        iconColor = iconColor,
        imageProvider = ImageProvider(
            if (isFavorite) R.drawable.round_favorite_24
            else R.drawable.round_favorite_border_24
        ),
        contentDescription = context.getString(
            if (isFavorite) R.string.cd_remove_from_favorites else R.string.cd_add_to_favorites
        ),
        iconSize = iconSize,
        cornerRadius = cornerRadius
    )
}

@Composable
fun WidgetProgressBar(
    currentPositionMs: Long,
    totalDurationMs: Long,
    activeColor: ColorProvider,
    trackColor: ColorProvider,
    textColor: ColorProvider,
    modifier: GlanceModifier = GlanceModifier
) {
    if (totalDurationMs <= 0L) return
    val progress = (currentPositionMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = formatWidgetDuration(currentPositionMs),
            style = TextStyle(fontSize = 10.sp, color = textColor),
            maxLines = 1
        )
        Spacer(GlanceModifier.width(8.dp))
        LinearProgressIndicator(
            progress = progress,
            modifier = GlanceModifier
                .defaultWeight()
                .height(5.dp)
                .cornerRadius(4.dp),
            color = activeColor,
            backgroundColor = trackColor
        )
        Spacer(GlanceModifier.width(8.dp))
        Text(
            text = formatWidgetDuration(totalDurationMs),
            style = TextStyle(fontSize = 10.sp, color = textColor),
            maxLines = 1
        )
    }
}

internal fun formatWidgetDuration(millis: Long): String {
    val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
}
