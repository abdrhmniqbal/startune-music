package com.startune.music.presentation.components

import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.draw.drawWithCache
import androidx.annotation.OptIn
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.random.Random
import androidx.media3.common.util.UnstableApi
import com.startune.music.data.model.Genre
import com.startune.music.presentation.components.ExpressiveScrollBar
import com.startune.music.presentation.components.MiniPlayerHeight
import com.startune.music.presentation.components.SmartImage
import com.startune.music.presentation.components.getNavigationBarHeight
import com.startune.music.presentation.components.resolveNavBarOccupiedHeight
import com.startune.music.presentation.utils.GenreIconProvider
import com.startune.music.presentation.screens.search.components.GenreTypography
import com.startune.music.presentation.viewmodel.PlayerViewModel
import com.startune.music.ui.theme.LocalStartuneDarkTheme
import androidx.compose.ui.res.stringResource
import com.startune.music.R
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@OptIn(UnstableApi::class)
@Composable
fun GenreCategoriesGrid(
    genres: ImmutableList<Genre>,
    onGenreClick: (Genre) -> Unit,
    playerViewModel: PlayerViewModel,
    modifier: Modifier = Modifier,
    selectedGenres: ImmutableList<Genre> = persistentListOf(),
    isSelectionMode: Boolean = false,
    onLongPress: (Genre) -> Unit = {},
    onSelectionToggle: (Genre) -> Unit = {},
    onGenreMoreOptionsClick: ((Genre) -> Unit)? = null
) {
    // Empty is handled by the caller (LibraryScreen GENRES branch, shared
    // LibraryEmptyState). Do NOT put a custom empty state here.
    val systemNavBarHeight = getNavigationBarHeight()
    val customGenreIcons = playerViewModel.customGenreIcons.collectAsStateWithLifecycle(
        initialValue = emptyMap(),
        context = kotlin.coroutines.EmptyCoroutineContext
    ).value

    val isGridView by playerViewModel.isGenreGridView.collectAsStateWithLifecycle()
    val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()

    val gridState = rememberLazyGridState()

    Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = if (isGridView) GridCells.Fixed(2) else GridCells.Fixed(1),
            state = gridState,
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = 18.dp,
                    end = if (gridState.canScrollForward || gridState.canScrollBackward) 24.dp else 18.dp
                )
                .clip(AbsoluteSmoothCornerShape(
                    cornerRadiusTR = 24.dp,
                    smoothnessAsPercentTR = 70,
                    cornerRadiusTL = 24.dp,
                    smoothnessAsPercentTL = 70,
                    cornerRadiusBR = 0.dp,
                    smoothnessAsPercentBR = 70,
                    cornerRadiusBL = 0.dp,
                    smoothnessAsPercentBL = 70
                )),
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = 30.dp + resolveNavBarOccupiedHeight(systemNavBarHeight, navBarCompactMode) + MiniPlayerHeight
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(genres, key = { it.id }) { genre ->
                val genreSelectionIndex = selectedGenres.indexOfFirst { it.id == genre.id }
                GenreCard(
                    genre = genre,
                    customIcons = customGenreIcons,
                    onClick = { onGenreClick(genre) },
                    isGridView = isGridView,
                    isSelected = genreSelectionIndex >= 0,
                    selectionIndex = genreSelectionIndex.takeIf { it >= 0 }?.plus(1),
                    isSelectionMode = isSelectionMode,
                    onLongPress = { onLongPress(genre) },
                    onSelectionToggle = { onSelectionToggle(genre) },
                    onMoreOptionsClick = onGenreMoreOptionsClick?.let { callback -> { callback(genre) } }
                )
            }
        }

        ExpressiveScrollBar(
            gridState = gridState,
            autoHide = false,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(
                    end = 4.dp,
                    top = 16.dp,
                    bottom = 30.dp + resolveNavBarOccupiedHeight(systemNavBarHeight, navBarCompactMode) + MiniPlayerHeight
                )
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GenreCard(
    genre: Genre,
    customIcons: Map<String, Int>,
    onClick: () -> Unit,
    isGridView: Boolean,
    isSelected: Boolean = false,
    selectionIndex: Int? = null,
    isSelectionMode: Boolean = false,
    onLongPress: () -> Unit = {},
    onSelectionToggle: () -> Unit = {},
    onMoreOptionsClick: (() -> Unit)? = null
) {
    val colorScheme = MaterialTheme.colorScheme
    val rainbowPalette = com.startune.music.ui.theme.LocalRainbowPalette.current
    val themeColor = remember(genre, colorScheme, rainbowPalette) {
        com.startune.music.ui.theme.GenreThemeUtils.getGenreThemeColor(
            genre = genre,
            scheme = colorScheme,
            fallbackGenreId = genre.id,
            storedPalette = rainbowPalette
        )
    }
    val backgroundColor = themeColor.container
    val onBackgroundColor = themeColor.onContainer

    val shape = remember(genre.id) { randomizedGenreCardShape(genre.id) }

    val cardModifier = if (isGridView) {
        Modifier.aspectRatio(1.6f)
    } else {
        Modifier.fillMaxWidth().height(100.dp)
    }

    Box(
        modifier = cardModifier
            .clipShapePath(shape)
            .background(backgroundColor)
            .combinedClickable(
                onClick = { if (isSelectionMode) onSelectionToggle() else onClick() },
                onLongClick = onLongPress
            )
    ) {
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            val showMoreOptions = onMoreOptionsClick != null && !isSelectionMode
            val titleStartPadding = 14.dp
            val titleEndPadding = if (isGridView) (if (showMoreOptions) 52.dp else 14.dp) else 96.dp
            val titlePresentation = remember(
                genre.id,
                genre.name,
                isGridView,
            ) {
                GenreTypography.resolveTitlePresentationFast(
                    genreId = genre.id,
                    genreName = genre.name,
                    isGridView = isGridView,
                )
            }

            Box(
                modifier = Modifier
                    .size(90.dp) 
                    .align(Alignment.BottomEnd)
                    .offset(x = 16.dp, y = 16.dp) 
            ) {
                SmartImage(
                    model = GenreIconProvider.getGenreImageResource(genre.name, customIcons),
                    contentDescription = stringResource(R.string.cd_genre_illustration),
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0.55f),
                    colorFilter = ColorFilter.tint(onBackgroundColor),
                    contentScale = ContentScale.Crop
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(start = titleStartPadding, top = 14.dp, end = titleEndPadding),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                AutoScrollingText(
                    text = titlePresentation.firstLine,
                    style = titlePresentation.style.copy(color = onBackgroundColor),
                    gradientEdgeColor = backgroundColor,
                    gradientWidth = 16.dp,
                    useOffscreenMask = false,
                    modifier = Modifier.fillMaxWidth()
                )

                titlePresentation.secondLine?.let { secondLine ->
                    AutoScrollingText(
                        text = secondLine,
                        style = titlePresentation.style.copy(color = onBackgroundColor),
                        gradientEdgeColor = backgroundColor,
                        gradientWidth = 16.dp,
                        useOffscreenMask = false,
                        modifier = Modifier.fillMaxWidth(titlePresentation.secondLineWidthFraction)
                    )
                }
            }

            if (isSelectionMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .size(28.dp)
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected && selectionIndex != null) {
                        Text(
                            text = selectionIndex.toString(),
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    } else if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            if (showMoreOptions) {
                IconButton(
                    onClick = { onMoreOptionsClick?.invoke() },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.presentation_batch_e_more_options_for_song, genre.name),
                        tint = onBackgroundColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

private val GENRE_CARD_FULL_ROUNDED = 32.dp
private val GENRE_CARD_LESS_ROUNDED = 10.dp

/**
 * Randomly assigns each corner one of two presets — full rounded (32.dp) or
 * less rounded (10.dp) — excluding the uniform all-small (0b0000) and
 * all-large (0b1111) combinations so every card keeps a distinct asymmetric
 * silhouette. Seeded from [genreId] for stability across recompositions.
 */
internal fun randomizedGenreCardShape(genreId: String): RoundedCornerShape {
    val mask = Random(genreId.hashCode()).nextInt(1, 15)
    fun corner(bit: Int): Dp =
        if ((mask and (1 shl bit)) != 0) GENRE_CARD_FULL_ROUNDED else GENRE_CARD_LESS_ROUNDED
    return RoundedCornerShape(
        topStart = corner(0),
        topEnd = corner(1),
        bottomEnd = corner(2),
        bottomStart = corner(3)
    )
}

/**
 * Clips the composable using Skia [clipPath] instead of Android's hardware
 * RenderNode outline clip (`Modifier.clip`). Non-uniform [RoundedCornerShape]
 * outlines (where corners have different radii) fall back to `Outline.setPath`
 * in HWUI, which is dropped at rest on some Android devices when a descendant
 * animates or subcomposes; canvas `clipPath` stays crisp both at rest and
 * during scroll.
 */
private fun Modifier.clipShapePath(shape: Shape): Modifier = drawWithCache {
    val path = Path().apply {
        addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache))
    }
    onDrawWithContent {
        clipPath(path) {
            this@onDrawWithContent.drawContent()
        }
    }
}
