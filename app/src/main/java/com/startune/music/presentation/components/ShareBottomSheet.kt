package com.startune.music.presentation.components

import androidx.compose.material3.ContainedLoadingIndicator
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toShape
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.startune.music.R
import com.startune.music.data.model.Song
import com.startune.music.data.repository.MusicRepository
import com.startune.music.presentation.recap.letterboxToStory
import com.startune.music.presentation.viewmodel.ThemeStateHolder
import com.startune.music.ui.theme.RoundedSans
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

private const val INSTAGRAM_PACKAGE = "com.instagram.android"
private const val STARTUNE_REPO_URL = "https://github.com/abdrhmniqbal/startune-music"
private const val SHARE_CARD_CACHE_DIR = "share_cards"
private const val MAX_SELECTED_LYRICS = 5

/** The 28dp smooth-corner shape every share card uses. */
internal val ShareCardShape = AbsoluteSmoothCornerShape(
    cornerRadiusTR = 28.dp, smoothnessAsPercentBR = 60,
    cornerRadiusBR = 28.dp, smoothnessAsPercentTL = 60,
    cornerRadiusTL = 28.dp, smoothnessAsPercentBL = 60,
    cornerRadiusBL = 28.dp, smoothnessAsPercentTR = 60
)

private val SharePanelShape = AbsoluteSmoothCornerShape(
    cornerRadiusTR = 24.dp, smoothnessAsPercentBR = 60,
    cornerRadiusBR = 24.dp, smoothnessAsPercentTL = 60,
    cornerRadiusTL = 24.dp, smoothnessAsPercentBL = 60,
    cornerRadiusBL = 24.dp, smoothnessAsPercentTR = 60
)

private val ShareArtShape = AbsoluteSmoothCornerShape(
    cornerRadiusTR = 26.dp, smoothnessAsPercentBR = 60,
    cornerRadiusBR = 26.dp, smoothnessAsPercentTL = 60,
    cornerRadiusTL = 26.dp, smoothnessAsPercentBL = 60,
    cornerRadiusBL = 26.dp, smoothnessAsPercentTR = 60
)

private val ShareThumbShape = AbsoluteSmoothCornerShape(
    cornerRadiusTR = 14.dp, smoothnessAsPercentBR = 60,
    cornerRadiusBR = 14.dp, smoothnessAsPercentTL = 60,
    cornerRadiusTL = 14.dp, smoothnessAsPercentBL = 60,
    cornerRadiusBL = 14.dp, smoothnessAsPercentTR = 60
)

@OptIn(ExperimentalTextApi::class)
@Composable
private fun rememberShareFlexFont(weight: Int, width: Float = 104f, rond: Float = 100f): FontFamily =
    remember(weight, width, rond) {
        FontFamily(
            Font(
                resId = R.font.gflex_variable,
                weight = FontWeight(weight),
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(weight),
                    FontVariation.width(width.coerceIn(25f, 151f)),
                    FontVariation.Setting("ROND", rond)
                )
            )
        )
    }

/**
 * Strips every timestamp and tag the app's own lyric parser knows, leaving
 * plain lyric lines. A song with no usable lines simply has no Lyrics Card
 * tab. One line is one entry: a line sung at several timestamps (or a
 * word-synced line whose words each carry their own time) comes out as
 * one unbroken line, not one fragment per timestamp.
 */
object LyricCleaner {
    // Line stamps: [mm:ss.xx], [mm:ss:xx], [mm:ss], [m:ss.xx], Kugou [startMs,durationMs]
    private val lineTimestampRegex =
        Regex("\\[\\d{1,2}:\\d{2}(?:[.:]\\d{1,3})?]|\\[\\d+,\\d+]")
    // Word stamps: <mm:ss.xx>, <mm:ss:xx>, Kugou <startMs,durationMs,?>
    private val wordTimestampRegex =
        Regex("<\\d{2}:\\d{2}[.:]\\d{2,3}>|<\\d+,\\d+(?:,\\d+)?>")
    // Any [key: value] tag: metadata ([ti:], [ar:], [offset:]), background
    // vocals ([bg:]), and translations ([tr:]), inline or whole-line.
    private val tagRegex = Regex("\\[[a-zA-Z]+:[^\\]]*]")
    // Duet voice prefix, e.g. "v1: Hi".
    private val voicePrefixRegex =
        Regex("^\\s*v\\d{1,4}\\s*:\\s*", RegexOption.IGNORE_CASE)

    fun clean(rawLyrics: String?): List<String> {
        if (rawLyrics.isNullOrBlank()) return emptyList()
        val lines = mutableListOf<String>()
        for (rawLine in rawLyrics.lines()) {
            var line = tagRegex.replace(rawLine.trim(), "")
            line = lineTimestampRegex.replace(line, "")
            line = wordTimestampRegex.replace(line, "")
            line = voicePrefixRegex.replace(line, "")
            // A word stamp that sat between spaces leaves two; collapse them.
            line = line.trim().replace(Regex("\\s+"), " ")
            if (line.isEmpty()) continue
            // Section labels and parenthetical noise, not lyric text.
            if (line.startsWith("[") || line.startsWith("(")) continue
            if (!lines.contains(line)) lines.add(line)
        }
        return lines
    }
}

/**
 * One share-card look for the whole app: the song's album color scheme,
 * fixed dark, solid colors, Material Expressive shapes. There is no theme
 * picker and no light/dark toggle; the card always looks like this.
 */
private val ShareSheetStageShape = AbsoluteSmoothCornerShape(
    cornerRadiusTR = 32.dp, smoothnessAsPercentBR = 60,
    cornerRadiusBR = 32.dp, smoothnessAsPercentTL = 60,
    cornerRadiusTL = 32.dp, smoothnessAsPercentBL = 60,
    cornerRadiusBL = 32.dp, smoothnessAsPercentTR = 60
)

private val ShareSheetActionTileShape = AbsoluteSmoothCornerShape(
    cornerRadiusTR = 22.dp, smoothnessAsPercentBR = 60,
    cornerRadiusBR = 22.dp, smoothnessAsPercentTL = 60,
    cornerRadiusTL = 22.dp, smoothnessAsPercentBL = 60,
    cornerRadiusBL = 22.dp, smoothnessAsPercentTR = 60
)

private val ShareSheetTrackShape = AbsoluteSmoothCornerShape(
    cornerRadiusTR = 24.dp, smoothnessAsPercentBR = 60,
    cornerRadiusBR = 24.dp, smoothnessAsPercentTL = 60,
    cornerRadiusTL = 24.dp, smoothnessAsPercentBL = 60,
    cornerRadiusBL = 24.dp, smoothnessAsPercentTR = 60
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ShareBottomSheet(
    song: Song,
    onDismiss: () -> Unit,
    onShareAudioFile: (() -> Unit)? = null,
    initialCardMode: Int = 0,
    initialSelectedLyrics: List<String> = emptyList(),
    lyricsOverride: List<String>? = null,
    lyricsRomanization: Map<String, String> = emptyMap()
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val entryPoint = remember(appContext) {
        EntryPointAccessors.fromApplication(appContext, ShareBottomSheetEntryPoint::class.java)
    }
    val themeStateHolder = entryPoint.themeStateHolder()
    val albumColorSchemeState by themeStateHolder
        .getAlbumColorSchemeFlow(song.albumArtUriString.orEmpty())
        .collectAsState()
    val cardScheme = albumColorSchemeState?.dark ?: MaterialTheme.colorScheme
    val cardBackground = cardScheme.primaryContainer

    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalSheetState(skipPartiallyExpanded = true)

    var selectedCardMode by remember { mutableStateOf(initialCardMode) }

    val musicRepository = entryPoint.musicRepository()
    var storedLyrics by remember(song.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(song.id) {
        if (song.lyrics.isNullOrBlank()) {
            storedLyrics = withContext(Dispatchers.IO) {
                musicRepository.getStoredLyrics(song)?.second
            }
        }
    }
    val effectiveRawLyrics = lyricsOverride?.joinToString("\n")?.takeIf { it.isNotBlank() }
        ?: song.lyrics?.takeIf { it.isNotBlank() } ?: storedLyrics
    val cleanedLyrics = remember(effectiveRawLyrics) { LyricCleaner.clean(effectiveRawLyrics) }
    val hasLyrics = remember(cleanedLyrics) { cleanedLyrics.isNotEmpty() }
    val selectedLyrics = remember { mutableStateListOf<String>() }

    LaunchedEffect(cleanedLyrics) {
        if (selectedLyrics.isEmpty() && cleanedLyrics.isNotEmpty()) {
            // A caller can preselect lines (e.g. the line being sung); keep only ones
            // that survived cleaning, otherwise fall back to the first lines.
            val preselected = initialSelectedLyrics.filter { it in cleanedLyrics }
            selectedLyrics.addAll(preselected.ifEmpty { cleanedLyrics.take(3) })
        }
    }

    var isCapturing by remember { mutableStateOf(false) }
    val cardLayer = rememberGraphicsLayer()
    val instagramInstalled = remember { isPackageInstalled(context, INSTAGRAM_PACKAGE) }
    val maxLinesMessage = stringResource(R.string.share_card_max_lines)
    val shareText = stringResource(
        R.string.share_text_format,
        song.title,
        song.displayArtist,
        STARTUNE_REPO_URL
    )

    fun captureAndShare(action: suspend (Bitmap) -> Unit) {
        isCapturing = true
        scope.launch {
            try {
                val bitmap = captureStoryBitmap(cardLayer, cardBackground)
                action(bitmap)
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    context.getString(R.string.share_card_capture_failed),
                    Toast.LENGTH_SHORT
                ).show()
            } finally {
                isCapturing = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = AbsoluteSmoothCornerShape(
            cornerRadiusTL = 32.dp, smoothnessAsPercentTL = 60,
            cornerRadiusTR = 32.dp, smoothnessAsPercentTR = 60,
            cornerRadiusBL = 0.dp, smoothnessAsPercentBL = 0,
            cornerRadiusBR = 0.dp, smoothnessAsPercentBR = 0
        ),
        dragHandle = null
    ) {
        ShareBottomSheetContent(
            song = song,
            cardScheme = cardScheme,
            cardBackground = cardBackground,
            cardLayer = cardLayer,
            hasLyrics = hasLyrics,
            cleanedLyrics = cleanedLyrics,
            lyricsRomanization = lyricsRomanization,
            selectedCardMode = selectedCardMode,
            onSelectCardMode = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                selectedCardMode = it
            },
            selectedLyrics = selectedLyrics,
            onToggleLyricLine = { line ->
                if (selectedLyrics.contains(line)) {
                    selectedLyrics.remove(line)
                } else if (selectedLyrics.size < MAX_SELECTED_LYRICS) {
                    selectedLyrics.add(line)
                } else {
                    Toast.makeText(context, maxLinesMessage, Toast.LENGTH_SHORT).show()
                }
            },
            instagramInstalled = instagramInstalled,
            isCapturing = isCapturing,
            onInstagramClick = {
                captureAndShare { bitmap ->
                    val file = saveBitmapToCache(context, bitmap)
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.provider",
                        file
                    )
                    shareToInstagramStory(
                        context = context,
                        imageUri = uri,
                        topColorHex = cardScheme.primaryContainer.toInstagramHex(),
                        bottomColorHex = cardBackground.toInstagramHex()
                    )
                }
            },
            onSaveCardClick = {
                captureAndShare { bitmap ->
                    val saved = saveCardToPictures(context, bitmap, "Startune_${song.title.take(20)}")
                    Toast.makeText(
                        context,
                        context.getString(
                            if (saved) R.string.share_card_saved
                            else R.string.share_card_capture_failed
                        ),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onShareMoreClick = {
                captureAndShare { bitmap ->
                    val file = saveBitmapToCache(context, bitmap)
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.provider",
                        file
                    )
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_TEXT, shareText)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(
                        Intent.createChooser(
                            shareIntent,
                            context.getString(R.string.share_sheet_chooser_title)
                        )
                    )
                }
            },
            onShareAudioFileClick = onShareAudioFile?.let { shareAudio ->
                {
                    onDismiss()
                    shareAudio()
                }
            },
            haptic = haptic
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ShareBottomSheetContent(
    song: Song,
    cardScheme: ColorScheme,
    cardBackground: Color,
    cardLayer: GraphicsLayer,
    hasLyrics: Boolean,
    cleanedLyrics: List<String>,
    lyricsRomanization: Map<String, String> = emptyMap(),
    selectedCardMode: Int,
    onSelectCardMode: (Int) -> Unit,
    selectedLyrics: List<String>,
    onToggleLyricLine: (String) -> Unit,
    instagramInstalled: Boolean,
    isCapturing: Boolean,
    onInstagramClick: () -> Unit,
    onSaveCardClick: () -> Unit,
    onShareMoreClick: () -> Unit,
    onShareAudioFileClick: (() -> Unit)?,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary

    Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp)
        ) {
            ShareSheetHeader(subtitle = song.title)

            Spacer(Modifier.height(14.dp))

            // ── Expressive Mode Switcher (Song Card / Lyrics Card) ──────
            if (hasLyrics) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .fillMaxWidth()
                        .clip(ShareSheetTrackShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val modes = listOf(
                        stringResource(R.string.share_card_tab_song) to Icons.Rounded.MusicNote,
                        stringResource(R.string.share_card_tab_lyrics) to Icons.Rounded.FormatQuote
                    )
                    modes.forEachIndexed { index, (label, icon) ->
                        val isSelected = selectedCardMode == index
                        val bgColor by animateColorAsState(
                            targetValue = if (isSelected) primaryColor else Color.Transparent,
                            animationSpec = tween(220),
                            label = "tabBg$index"
                        )
                        val contentColor by animateColorAsState(
                            targetValue = if (isSelected) onPrimaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = tween(220),
                            label = "tabContent$index"
                        )
                        val cornerRadius by animateDpAsState(
                            targetValue = if (isSelected) 20.dp else 14.dp,
                            animationSpec = tween(220),
                            label = "tabCorner$index"
                        )
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(cornerRadius))
                                .background(bgColor)
                                .clickable { onSelectCardMode(index) }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = label,
                                fontFamily = rememberShareFlexFont(
                                    weight = if (isSelected) 800 else 640,
                                    width = 96f
                                ),
                                color = contentColor,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            // ── Framed 9:16 Card Preview Stage ──────────────────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(ShareSheetStageShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(vertical = 16.dp, horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = Pair(selectedCardMode, selectedLyrics.toList()),
                    transitionSpec = {
                        fadeIn(tween(200)) togetherWith fadeOut(tween(150))
                    },
                    label = "cardPreview"
                ) { (mode, lyricsList) ->
                    ShareableCard(
                        modifier = Modifier
                            .fillMaxWidth(0.72f)
                            .drawWithContent {
                                cardLayer.record { this@drawWithContent.drawContent() }
                                drawLayer(cardLayer)
                            },
                        song = song,
                        isLyricsMode = mode == 1,
                        selectedLyrics = lyricsList,
                        cardScheme = cardScheme,
                        cardBackground = cardBackground,
                        cardShape = ShareCardShape
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // ── Lyric Selector (only in Lyrics Card mode) ───────────────
            if (selectedCardMode == 1 && cleanedLyrics.isNotEmpty()) {
                LyricLineSelector(
                    lines = cleanedLyrics,
                    romanization = lyricsRomanization,
                    selectedLines = selectedLyrics,
                    onToggleLine = onToggleLyricLine,
                    haptic = haptic
                )
                Spacer(Modifier.height(16.dp))
            }

            // ── Expressive Share Action Tiles ───────────────────────────
            ShareSheetActionRow(
                instagramInstalled = instagramInstalled,
                onInstagramClick = onInstagramClick,
                onSaveCardClick = onSaveCardClick,
                onShareMoreClick = onShareMoreClick
            )

            if (onShareAudioFileClick != null) {
            Spacer(Modifier.height(10.dp))

            // ── Share Audio File Expressive Row ─────────────────────────
            val audioBadgeShape = MaterialShapes.Cookie6Sided.toShape()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(ShareSheetActionTileShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClick = onShareAudioFileClick)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(audioBadgeShape)
                        .background(MaterialTheme.colorScheme.tertiaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AudioFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.share_card_share_audio_file),
                    fontFamily = rememberShareFlexFont(weight = 720, width = 104f),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    painter = painterResource(R.drawable.rounded_arrow_forward_24),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            }

            Spacer(modifier = Modifier.navigationBarsPadding())
        }

        if (isCapturing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.3f)),
                contentAlignment = Alignment.Center
            ) {
                ContainedLoadingIndicator()
            }
        }
    }
}

@Composable
private fun ShareSheetHeader(subtitle: String) {
    // Expressive drag handle
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(42.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.34f))
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = stringResource(R.string.share_sheet_title),
            fontFamily = rememberShareFlexFont(weight = 860, width = 108f),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            fontFamily = RoundedSans,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ShareSheetActionRow(
    instagramInstalled: Boolean,
    onInstagramClick: () -> Unit,
    onSaveCardClick: () -> Unit,
    onShareMoreClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (instagramInstalled) {
            ShareExpressiveActionTile(
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_instagram),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = Color.Unspecified
                    )
                },
                label = stringResource(R.string.share_action_instagram),
                containerColor = Color(0xFFE1306C).copy(alpha = 0.14f),
                contentColor = Color(0xFFE1306C),
                onClick = onInstagramClick,
                modifier = Modifier.weight(1f)
            )
        }
        ShareExpressiveActionTile(
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
            },
            label = stringResource(R.string.share_action_download_card),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            onClick = onSaveCardClick,
            modifier = Modifier.weight(1f)
        )
        ShareExpressiveActionTile(
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
            },
            label = stringResource(R.string.share_action_more_apps),
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            onClick = onShareMoreClick,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ShareExpressiveActionTile(
    icon: @Composable () -> Unit,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .height(78.dp)
            .clip(ShareSheetActionTileShape)
            .background(containerColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            icon()
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            fontFamily = rememberShareFlexFont(weight = 740, width = 96f),
            style = MaterialTheme.typography.labelMedium,
            lineHeight = 14.sp,
            color = contentColor,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * The same Material 3 Expressive share sheet for a recap poster: framed 9:16
 * bitmap preview and expressive action tiles, without lyrics tabs or audio row.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RecapShareBottomSheet(
    bitmap: Bitmap,
    title: String,
    shareText: String,
    fileStem: String,
    topColor: Color,
    bottomColor: Color,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalSheetState(skipPartiallyExpanded = true)
    val instagramInstalled = remember { isPackageInstalled(context, INSTAGRAM_PACKAGE) }
    var isWorking by remember { mutableStateOf(false) }

    fun runAction(action: suspend () -> Unit) {
        if (isWorking) return
        isWorking = true
        scope.launch {
            try {
                action()
            } finally {
                isWorking = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = AbsoluteSmoothCornerShape(
            cornerRadiusTL = 32.dp, smoothnessAsPercentTL = 60,
            cornerRadiusTR = 32.dp, smoothnessAsPercentTR = 60,
            cornerRadiusBL = 0.dp, smoothnessAsPercentBL = 0,
            cornerRadiusBR = 0.dp, smoothnessAsPercentBR = 0
        ),
        dragHandle = null
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 16.dp)
            ) {
                ShareSheetHeader(subtitle = title)

                Spacer(Modifier.height(14.dp))

                // ── Framed 9:16 Poster Preview Stage ────────────────────
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .clip(ShareSheetStageShape)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(vertical = 16.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth(0.72f)
                            .aspectRatio(9f / 16f)
                            .shadow(14.dp, ShareCardShape, clip = true)
                            .clip(ShareCardShape)
                    )
                }

                Spacer(Modifier.height(16.dp))

                // ── Expressive Share Action Tiles ───────────────────────
                ShareSheetActionRow(
                    instagramInstalled = instagramInstalled,
                    onInstagramClick = {
                        runAction {
                            val file = saveBitmapToCache(context, bitmap)
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.provider",
                                file
                            )
                            shareToInstagramStory(
                                context = context,
                                imageUri = uri,
                                topColorHex = topColor.toInstagramHex(),
                                bottomColorHex = bottomColor.toInstagramHex()
                            )
                        }
                    },
                    onSaveCardClick = {
                        runAction {
                            val saved = saveCardToPictures(context, bitmap, fileStem)
                            Toast.makeText(
                                context,
                                context.getString(
                                    if (saved) R.string.share_card_saved
                                    else R.string.share_card_capture_failed
                                ),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onShareMoreClick = {
                        runAction {
                            val file = saveBitmapToCache(context, bitmap)
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.provider",
                                file
                            )
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "image/png"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                putExtra(Intent.EXTRA_TEXT, shareText)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(
                                Intent.createChooser(
                                    shareIntent,
                                    context.getString(R.string.recap_share_chooser_title)
                                )
                            )
                        }
                    }
                )

                Spacer(Modifier.height(8.dp))
                Spacer(modifier = Modifier.navigationBarsPadding())
            }

            if (isWorking) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.3f)),
                    contentAlignment = Alignment.Center
                ) {
                    ContainedLoadingIndicator()
                }
            }
        }
    }
}

// ────────────────────────────────────────────────────────────────────────────
// Shareable Card (9:16) — Material 3 Expressive poster with geometric
// MaterialShapes backdrop, flex display typography, tonal bento surfaces,
// and unified brand pill.
// ────────────────────────────────────────────────────────────────────────────
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ShareableCard(
    modifier: Modifier = Modifier,
    song: Song,
    isLyricsMode: Boolean,
    selectedLyrics: List<String>,
    cardScheme: ColorScheme,
    cardBackground: Color,
    cardShape: Shape = ShareCardShape
) {
    val cardRatio = 9f / 16f
    val panelColor = lerp(cardScheme.primaryContainer, cardScheme.surface, 0.42f)
    val ink = cardScheme.onPrimaryContainer

    Box(
        modifier = modifier
            .aspectRatio(cardRatio)
            .shadow(elevation = 16.dp, shape = cardShape, clip = true)
            .clip(cardShape)
            .background(cardBackground)
    ) {
        ShareCardExpressiveBackdrop(
            isLyricsMode = isLyricsMode,
            ink = ink,
            accent = cardScheme.primary
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!isLyricsMode) {
                SongSharePosterContent(
                    song = song,
                    cardScheme = cardScheme,
                    panelColor = panelColor
                )
            } else {
                LyricsSharePosterContent(
                    song = song,
                    selectedLyrics = selectedLyrics,
                    cardScheme = cardScheme,
                    panelColor = panelColor
                )
            }

            Spacer(Modifier.height(16.dp))

            ShareBrandWatermarkPill(ink = ink)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ShareCardExpressiveBackdrop(
    isLyricsMode: Boolean,
    ink: Color,
    accent: Color
) {
    val topShape = if (isLyricsMode) {
        MaterialShapes.Clover4Leaf.toShape()
    } else {
        MaterialShapes.SoftBurst.toShape()
    }
    val bottomShape = if (isLyricsMode) {
        MaterialShapes.Cookie6Sided.toShape()
    } else {
        MaterialShapes.Cookie9Sided.toShape()
    }
    val midShape = if (isLyricsMode) {
        MaterialShapes.SoftBurst.toShape()
    } else {
        MaterialShapes.Clover4Leaf.toShape()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .align(if (isLyricsMode) Alignment.TopStart else Alignment.TopEnd)
                .offset(
                    x = if (isLyricsMode) (-52).dp else 54.dp,
                    y = (-48).dp
                )
                .size(182.dp)
                .rotate(if (isLyricsMode) -16f else 18f)
                .clip(topShape)
                .background(ink.copy(alpha = 0.08f))
        )
        Box(
            modifier = Modifier
                .align(if (isLyricsMode) Alignment.BottomEnd else Alignment.BottomStart)
                .offset(
                    x = if (isLyricsMode) 52.dp else (-54).dp,
                    y = 52.dp
                )
                .size(168.dp)
                .rotate(if (isLyricsMode) 22f else -14f)
                .clip(bottomShape)
                .background(ink.copy(alpha = 0.08f))
        )
        Box(
            modifier = Modifier
                .align(if (isLyricsMode) Alignment.CenterStart else Alignment.CenterEnd)
                .offset(
                    x = if (isLyricsMode) (-40).dp else 40.dp,
                    y = 20.dp
                )
                .size(92.dp)
                .rotate(24f)
                .clip(midShape)
                .background(accent.copy(alpha = 0.14f))
        )
    }
}

@Composable
private fun ShareBrandWatermarkPill(ink: Color) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(ink.copy(alpha = 0.14f))
            .border(1.dp, ink.copy(alpha = 0.12f), CircleShape)
            .padding(horizontal = 13.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.mipmap.ic_launcher_monochrome),
            contentDescription = null,
            tint = ink.copy(alpha = 0.92f),
            modifier = Modifier.size(13.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.recap_summary_footer),
            fontFamily = rememberShareFlexFont(weight = 780, width = 112f),
            fontSize = 9.5.sp,
            letterSpacing = 0.8.sp,
            color = ink.copy(alpha = 0.92f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ────────────────────────────────────────────────────────────────────────────
// Song Share Poster — hero smooth-corner artwork with expressive Cookie9Sided
// emblem badge + tonal info bento slab with flex title and wavy progress bar.
// ────────────────────────────────────────────────────────────────────────────
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SongSharePosterContent(
    song: Song,
    cardScheme: ColorScheme,
    panelColor: Color
) {
    val formattedDuration = remember(song.duration) {
        val totalSecs = song.duration / 1000
        val mins = totalSecs / 60
        val secs = totalSecs % 60
        String.format("%02d:%02d", mins, secs)
    }
    val formattedProgress = remember(song.duration) {
        val progressSecs = (song.duration * 0.4f / 1000).toLong()
        val mins = progressSecs / 60
        val secs = progressSecs % 60
        String.format("%02d:%02d", mins, secs)
    }

    val density = LocalDensity.current
    val stroke = remember(density) {
        Stroke(width = with(density) { 2.8.dp.toPx() }, cap = StrokeCap.Round)
    }
    val ink = cardScheme.onPrimaryContainer

    Column(
        modifier = Modifier.fillMaxWidth(0.90f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hero artwork framed with smooth expressive corners
        SmartImage(
            model = song.albumArtUriString,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .aspectRatio(1f)
                .shadow(14.dp, ShareArtShape, clip = true)
                .clip(ShareArtShape)
                .border(1.5.dp, ink.copy(alpha = 0.18f), ShareArtShape)
        )

        // Expressive info bento slab
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SharePanelShape)
                .background(panelColor)
                .border(1.dp, ink.copy(alpha = 0.12f), SharePanelShape)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = song.title,
                fontFamily = rememberShareFlexFont(weight = 860, width = 104f),
                fontSize = 16.sp,
                lineHeight = 20.sp,
                color = ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = song.displayArtist,
                fontFamily = RoundedSans,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                color = cardScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = formattedProgress,
                    fontFamily = RoundedSans,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.5.sp,
                    color = ink.copy(alpha = 0.72f)
                )
                LinearWavyProgressIndicator(
                    progress = { 0.4f },
                    modifier = Modifier
                        .weight(1f)
                        .height(14.dp),
                    color = cardScheme.primary,
                    trackColor = cardScheme.primary.copy(alpha = 0.24f),
                    stroke = stroke,
                    trackStroke = stroke,
                    wavelength = 12.dp,
                    amplitude = { 0.6f },
                    waveSpeed = 4.dp
                )
                Text(
                    text = formattedDuration,
                    fontFamily = RoundedSans,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.5.sp,
                    color = ink.copy(alpha = 0.72f)
                )
            }
        }
    }
}

// ────────────────────────────────────────────────────────────────────────────
// Lyrics Share Poster — expressive quote badge, flex display lyric lines,
// accent divider pill, and squircle track attribution footer.
// ────────────────────────────────────────────────────────────────────────────
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LyricsSharePosterContent(
    song: Song,
    selectedLyrics: List<String>,
    cardScheme: ColorScheme,
    panelColor: Color
) {
    val ink = cardScheme.onPrimaryContainer
    val quoteBadgeShape = MaterialShapes.Cookie6Sided.toShape()

    Column(
        modifier = Modifier
            .fillMaxWidth(0.94f)
            .clip(ShareCardShape)
            .background(panelColor)
            .border(1.dp, ink.copy(alpha = 0.12f), ShareCardShape)
            .padding(horizontal = 18.dp, vertical = 18.dp)
    ) {
        // Expressive quote emblem
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(quoteBadgeShape)
                .background(cardScheme.primary.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.FormatQuote,
                contentDescription = null,
                tint = cardScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }

        Spacer(Modifier.height(12.dp))

        // Dynamic-scale flex display lyric lines
        if (selectedLyrics.isEmpty()) {
            Text(
                text = stringResource(R.string.share_card_select_lyrics_hint),
                fontFamily = RoundedSans,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                color = ink.copy(alpha = 0.45f),
                textAlign = TextAlign.Start,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 22.dp)
            )
        } else {
            val fontSize = when (selectedLyrics.size) {
                1    -> 21.sp
                2    -> 17.5.sp
                3    -> 15.sp
                4    -> 13.sp
                else -> 11.5.sp
            }
            val lineHeight = when (selectedLyrics.size) {
                1    -> 27.sp
                2    -> 23.sp
                3    -> 20.sp
                4    -> 17.5.sp
                else -> 15.5.sp
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                selectedLyrics.forEach { line ->
                    Text(
                        text = line,
                        fontFamily = rememberShareFlexFont(weight = 820, width = 102f),
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        color = ink,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Expressive accent pill divider
        Box(
            modifier = Modifier
                .width(30.dp)
                .height(3.5.dp)
                .clip(CircleShape)
                .background(cardScheme.primary)
        )

        Spacer(Modifier.height(12.dp))

        // Track attribution footer inside the quote poster
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            SmartImage(
                model = song.albumArtUriString,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(44.dp)
                    .shadow(4.dp, ShareThumbShape, clip = true)
                    .clip(ShareThumbShape)
                    .border(1.dp, ink.copy(alpha = 0.16f), ShareThumbShape)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = song.title,
                    fontFamily = rememberShareFlexFont(weight = 780, width = 100f),
                    fontSize = 12.sp,
                    lineHeight = 14.5.sp,
                    color = ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = song.displayArtist,
                    fontFamily = RoundedSans,
                    fontWeight = FontWeight.Medium,
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                    color = cardScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ────────────────────────────────────────────────────────────────────────────
// Scrollable Lyric Multi-Selector — Material 3 Expressive pill/squircle list
// with live count badge and animated selection morphing.
// ────────────────────────────────────────────────────────────────────────────
@Composable
private fun LyricLineSelector(
    lines: List<String>,
    romanization: Map<String, String> = emptyMap(),
    selectedLines: List<String>,
    onToggleLine: (String) -> Unit,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.share_card_select_lyrics_title),
                fontFamily = rememberShareFlexFont(weight = 760, width = 96f),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 2
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (selectedLines.isNotEmpty()) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "${selectedLines.size}/$MAX_SELECTED_LYRICS",
                    fontFamily = rememberShareFlexFont(weight = 800, width = 106f),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selectedLines.isNotEmpty()) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(228.dp)
                .clip(ShareSheetTrackShape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(lines) { line ->
                    val isSelected = selectedLines.contains(line)
                    val bgColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        animationSpec = tween(180),
                        label = "lyricBg"
                    )
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        animationSpec = tween(180),
                        label = "lyricText"
                    )
                    val rowRadius by animateDpAsState(
                        targetValue = if (isSelected) 22.dp else 14.dp,
                        animationSpec = tween(180),
                        label = "lyricRadius"
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(rowRadius))
                            .background(bgColor)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggleLine(line)
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .border(
                                        width = 1.5.dp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                        shape = CircleShape
                                    )
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = line,
                                fontFamily = RoundedSans,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                                color = textColor
                            )
                            // Romanization is only a reading aid for picking the right
                            // line, like in the lyrics view; it never goes on the card.
                            romanization[line]?.takeIf { it.isNotBlank() }?.let { romaji ->
                                Text(
                                    text = romaji,
                                    fontFamily = RoundedSans,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    color = textColor.copy(alpha = 0.55f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ────────────────────────────────────────────────────────────────────────────
// Capture and file helpers
// ────────────────────────────────────────────────────────────────────────────

/** Records what [layer] last drew and centres it on a 9:16 story canvas. */
private suspend fun captureStoryBitmap(layer: GraphicsLayer, background: Color): Bitmap {
    val captured = layer.toImageBitmap().asAndroidBitmap()
    // Recorded layers come back as hardware bitmaps, which cannot be encoded directly.
    val bitmap = if (captured.config == Bitmap.Config.HARDWARE) {
        captured.copy(Bitmap.Config.ARGB_8888, false)
    } else {
        captured
    }
    return letterboxToStory(bitmap, background)
}

/** Saves a captured card PNG in the cache and returns the file. */
private suspend fun saveBitmapToCache(context: Context, bitmap: Bitmap): File =
    withContext(Dispatchers.IO) {
        val cacheDir = File(context.cacheDir, SHARE_CARD_CACHE_DIR).also { it.mkdirs() }
        val file = File(cacheDir, "startune_share_${System.currentTimeMillis()}.png")
        file.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        file
    }

/** Saves a captured card PNG to Pictures/Startune via MediaStore. */
private suspend fun saveCardToPictures(
    context: Context,
    bitmap: Bitmap,
    fileNamePrefix: String
): Boolean = withContext(Dispatchers.IO) {
    try {
        val values = ContentValues().apply {
            put(
                MediaStore.MediaColumns.DISPLAY_NAME,
                "${fileNamePrefix}_${System.currentTimeMillis()}.png"
            )
            put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                Environment.DIRECTORY_PICTURES + "/Startune"
            )
        }
        val uri = context.contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values
        ) ?: return@withContext false
        context.contentResolver.openOutputStream(uri)?.use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) return@withContext false
        } ?: return@withContext false
        true
    } catch (e: Exception) {
        false
    }
}

private fun isPackageInstalled(context: Context, packageName: String): Boolean {
    return try {
        context.packageManager.getPackageInfo(packageName, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }
}

private fun Color.toInstagramHex(): String {
    return String.format("#%06X", 0xFFFFFF and this.toArgb())
}

private fun shareToInstagramStory(
    context: Context,
    imageUri: Uri,
    topColorHex: String? = null,
    bottomColorHex: String? = null
) {
    val intent = Intent("com.instagram.share.ADD_TO_STORY").apply {
        // The card is the story background (a full 9:16 image), so it goes in
        // the intent data. interactive_asset_uri is only the sticker overlay;
        // passing the card there with no background data makes Instagram open
        // and immediately return.
        setDataAndType(imageUri, "image/png")
        putExtra("content_url", STARTUNE_REPO_URL)
        if (topColorHex != null) {
            putExtra("top_background_color", topColorHex)
        }
        if (bottomColorHex != null) {
            putExtra("bottom_background_color", bottomColorHex)
        }
        `package` = INSTAGRAM_PACKAGE
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        val fallback = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, imageUri)
            `package` = INSTAGRAM_PACKAGE
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(fallback)
        } catch (ex: Exception) {
            Toast.makeText(
                context,
                context.getString(R.string.share_card_instagram_unavailable),
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ShareBottomSheetEntryPoint {
    fun themeStateHolder(): ThemeStateHolder
    fun musicRepository(): MusicRepository
}
