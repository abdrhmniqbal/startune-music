@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.startune.music.presentation.recap

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.startune.music.R
import java.text.NumberFormat
import kotlin.random.Random
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

/** Closing slide: a shareable card of the year's highlights, plus what to do next. */
@Composable
internal fun RecapSummarySlide(
    slide: RecapSlide.Summary,
    palette: RecapPalette,
    reveal: () -> Float,
    contentPadding: PaddingValues,
    scrollState: ScrollState,
    actions: RecapSummaryActions
) {
    val cardLayer = rememberGraphicsLayer()
    RecapSlideColumn(contentPadding = contentPadding, scrollState = scrollState, horizontalAlignment = Alignment.CenterHorizontally) {
        RecapKicker(
            text = stringResource(recapSummaryKickerRes(slide.range)),
            color = palette.content,
            textAlign = TextAlign.Center,
            modifier = Modifier.recapReveal(reveal, order = 0)
        )
        Spacer(Modifier.height(4.dp))
        // The captured area includes a margin of page colour, so the shared image has no
        // transparent corners for messengers to turn black.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .recapReveal(reveal, order = 1)
                .drawWithContent {
                    cardLayer.record { this@drawWithContent.drawContent() }
                    drawLayer(cardLayer)
                }
                .background(palette.background)
                .padding(12.dp)
        ) {
            RecapSummaryCard(slide = slide, palette = palette)
        }
        Spacer(Modifier.height(12.dp))
        // Stacked rather than side by side: translated labels do not fit half a phone's width.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .recapReveal(reveal, order = 3),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { actions.onShare(cardLayer, palette) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.content,
                    contentColor = palette.background
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(8.dp))
                Text(
                    text = stringResource(R.string.share_sheet_title),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (slide.canPlayTopSongs) {
                FilledTonalButton(
                    onClick = actions.onPlayTopSongs,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = palette.content.copy(alpha = 0.14f),
                        contentColor = palette.content
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.recap_play_top_songs),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        TextButton(
            onClick = actions.onReplay,
            colors = ButtonDefaults.textButtonColors(contentColor = palette.content),
            modifier = Modifier.recapReveal(reveal, order = 4)
        ) {
            Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(6.dp))
            Text(stringResource(R.string.recap_replay))
        }
    }
}

private val RecapCardShape = AbsoluteSmoothCornerShape(
    cornerRadiusTR = 32.dp, smoothnessAsPercentBR = 60,
    cornerRadiusBR = 32.dp, smoothnessAsPercentTL = 60,
    cornerRadiusTL = 32.dp, smoothnessAsPercentBL = 60,
    cornerRadiusBL = 32.dp, smoothnessAsPercentTR = 60
)

private val RecapBentoTileShape = AbsoluteSmoothCornerShape(
    cornerRadiusTR = 22.dp, smoothnessAsPercentBR = 60,
    cornerRadiusBR = 22.dp, smoothnessAsPercentTL = 60,
    cornerRadiusTL = 22.dp, smoothnessAsPercentBL = 60,
    cornerRadiusBL = 22.dp, smoothnessAsPercentTR = 60
)

private val RecapRankPanelShape = AbsoluteSmoothCornerShape(
    cornerRadiusTR = 24.dp, smoothnessAsPercentBR = 60,
    cornerRadiusBR = 24.dp, smoothnessAsPercentTL = 60,
    cornerRadiusTL = 24.dp, smoothnessAsPercentBL = 60,
    cornerRadiusBL = 24.dp, smoothnessAsPercentTR = 60
)

@Composable
internal fun RecapSummaryCard(slide: RecapSlide.Summary, palette: RecapPalette) {
    val locale = LocalConfiguration.current.locales[0]
    val minutes = remember(slide.totalMs, locale) {
        NumberFormat.getIntegerInstance(locale).format(recapListenedMinutes(slide.totalMs))
    }
    val ink = palette.onAccent
    val topArtist = slide.topArtists.firstOrNull()
    val heroPalette = remember(palette) { palette.copy(accent = palette.onAccent, onAccent = palette.accent) }
    val cookieHeroShape = MaterialShapes.Cookie9Sided.toShape()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RecapCardShape)
            .background(palette.accent)
            .border(1.dp, ink.copy(alpha = 0.14f), RecapCardShape)
    ) {
        RecapSummaryBackdrop(slide = slide, ink = ink)
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero: top artist Cookie9Sided art with subtle halo beside kicker pill + flex title
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (topArtist != null) {
                    Box(
                        modifier = Modifier.size(110.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(cookieHeroShape)
                                .background(ink.copy(alpha = 0.14f))
                        )
                        RecapArtwork(
                            model = topArtist.imageUri,
                            shape = cookieHeroShape,
                            palette = heroPalette,
                            monogram = rememberMonogram(topArtist.name),
                            targetSizePx = 256,
                            modifier = Modifier.size(100.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(ink.copy(alpha = 0.14f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.recap_intro_kicker),
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = rememberRecapFlexFont(weight = 740, width = 110f),
                            color = ink.copy(alpha = 0.92f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    RecapHeadline(
                        text = recapSummaryTitle(slide.range, slide.year, slide.endDate, slide.isSoFar),
                        color = ink,
                        maxFontSize = 26.sp,
                        minFontSize = 16.sp,
                        maxLines = 3,
                        weight = 900
                    )
                }
            }

            // Expressive bento stat tiles: Minutes listened + Top genre (always uniform height)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RecapBentoTileShape)
                        .background(ink.copy(alpha = 0.11f))
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.recap_summary_minutes),
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = rememberRecapFlexFont(weight = 680, width = 96f),
                        color = ink.copy(alpha = 0.78f),
                        maxLines = 2
                    )
                    Spacer(Modifier.height(4.dp))
                    RecapHeadline(
                        text = minutes,
                        color = ink,
                        maxFontSize = 38.sp,
                        minFontSize = 22.sp,
                        maxLines = 1,
                        weight = 950
                    )
                }
                slide.topGenre?.let { genre ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RecapBentoTileShape)
                            .background(ink.copy(alpha = 0.11f))
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.recap_summary_top_genre),
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = rememberRecapFlexFont(weight = 680, width = 96f),
                            color = ink.copy(alpha = 0.78f),
                            maxLines = 2
                        )
                        Spacer(Modifier.height(4.dp))
                        RecapHeadline(
                            text = genre,
                            color = ink,
                            maxFontSize = 22.sp,
                            minFontSize = 14.sp,
                            maxLines = 2,
                            weight = 840
                        )
                    }
                }
            }

            // Ranked lists inside a unified expressive tonal bento container
            if (slide.topArtists.isNotEmpty() || slide.topSongs.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RecapRankPanelShape)
                        .background(ink.copy(alpha = 0.09f))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (slide.topArtists.isNotEmpty()) {
                        SummaryRankColumn(
                            heading = stringResource(R.string.recap_summary_top_artists),
                            names = slide.topArtists.map { it.name },
                            ink = ink,
                            badgeOnInk = palette.accent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (slide.topSongs.isNotEmpty()) {
                        SummaryRankColumn(
                            heading = stringResource(R.string.recap_summary_top_songs),
                            names = slide.topSongs.map { it.title },
                            ink = ink,
                            badgeOnInk = palette.accent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Unified Startune Music brand pill
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(ink.copy(alpha = 0.14f))
                        .border(1.dp, ink.copy(alpha = 0.10f), CircleShape)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.mipmap.ic_launcher_monochrome),
                        contentDescription = null,
                        tint = ink.copy(alpha = 0.9f),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.recap_summary_footer),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = rememberRecapFlexFont(weight = 780, width = 112f),
                        letterSpacing = 0.8.sp,
                        color = ink.copy(alpha = 0.9f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Decorative MaterialShapes behind the poster content so the card reads as
 * expressive rather than a flat panel.
 */
@Composable
private fun RecapSummaryBackdrop(slide: RecapSlide.Summary, ink: Color) {
    val expressiveShapes = listOf(
        MaterialShapes.SoftBurst.toShape(),
        MaterialShapes.Cookie9Sided.toShape(),
        MaterialShapes.Cookie6Sided.toShape(),
        MaterialShapes.Clover4Leaf.toShape()
    )
    val shapes = remember(slide.range, slide.year, slide.endDate, ink) {
        val random = Random(slide.year * 31L + slide.range.ordinal * 7L + slide.endDate.dayOfYear + ink.hashCode())
        listOf(
            BackdropShape(
                shape = expressiveShapes[random.nextInt(expressiveShapes.size)],
                size = (176 + random.nextInt(44)).dp,
                alignment = Alignment.TopEnd,
                offsetX = (48 + random.nextInt(20)).dp,
                offsetY = (-52 + random.nextInt(16)).dp,
                rotation = random.nextFloat() * 360f,
                alpha = 0.08f + random.nextFloat() * 0.04f
            ),
            BackdropShape(
                shape = expressiveShapes[random.nextInt(expressiveShapes.size)],
                size = (148 + random.nextInt(44)).dp,
                alignment = Alignment.BottomStart,
                offsetX = (-58 + random.nextInt(20)).dp,
                offsetY = (40 + random.nextInt(20)).dp,
                rotation = random.nextFloat() * 360f,
                alpha = 0.08f + random.nextFloat() * 0.04f
            ),
            BackdropShape(
                shape = expressiveShapes[random.nextInt(expressiveShapes.size)],
                size = (96 + random.nextInt(36)).dp,
                alignment = Alignment.CenterEnd,
                offsetX = (52 + random.nextInt(20)).dp,
                offsetY = (10 + random.nextInt(20)).dp,
                rotation = random.nextFloat() * 360f,
                alpha = 0.06f + random.nextFloat() * 0.04f
            )
        )
    }
    Box(modifier = Modifier.fillMaxSize()) {
        shapes.forEach { shape ->
            Box(
                modifier = Modifier
                    .align(shape.alignment)
                    .offset(shape.offsetX, shape.offsetY)
                    .size(shape.size)
                    .rotate(shape.rotation)
                    .clip(shape.shape)
                    .background(ink.copy(alpha = shape.alpha))
            )
        }
    }
}

private data class BackdropShape(
    val shape: Shape,
    val size: Dp,
    val alignment: Alignment,
    val offsetX: Dp,
    val offsetY: Dp,
    val rotation: Float,
    val alpha: Float
)

/** One ranked list on the summary poster: a heading plus circular rank badges and one-line names. */
@Composable
private fun SummaryRankColumn(
    heading: String,
    names: List<String>,
    ink: Color,
    badgeOnInk: Color,
    modifier: Modifier = Modifier
) {
    val locale = LocalConfiguration.current.locales[0]
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(
            text = heading,
            style = MaterialTheme.typography.labelMedium,
            fontFamily = rememberRecapFlexFont(weight = 740, width = 106f),
            color = ink.copy(alpha = 0.78f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        names.forEachIndexed { index, name ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(if (index == 0) ink else ink.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = NumberFormat.getIntegerInstance(locale).format(index + 1),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = rememberRecapFlexFont(weight = 850, width = 106f),
                        color = if (index == 0) badgeOnInk else ink.copy(alpha = 0.9f),
                        textAlign = TextAlign.Center
                    )
                }
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = rememberRecapFlexFont(weight = if (index == 0) 780 else 660, width = 102f),
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/** Whether a graphics layer has anything to capture; a never-drawn layer has no size. */
internal val GraphicsLayer.hasContent: Boolean
    get() = size.width > 0 && size.height > 0
