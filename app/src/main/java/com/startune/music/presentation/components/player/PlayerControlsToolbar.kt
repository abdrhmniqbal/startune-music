package com.startune.music.presentation.components.player

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.startune.music.R
import com.startune.music.data.preferences.PlayerToolbarButton
import com.startune.music.presentation.components.LocalMaterialTheme
import com.startune.music.presentation.components.ToggleSegmentButton
import kotlinx.collections.immutable.ImmutableList
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

@get:StringRes
internal val PlayerToolbarButton.labelRes: Int
    get() = when (this) {
        PlayerToolbarButton.SHUFFLE -> R.string.shortcut_shuffle_short
        PlayerToolbarButton.REPEAT -> R.string.cd_repeat
        PlayerToolbarButton.FAVORITE -> R.string.cd_favorite
        PlayerToolbarButton.LYRICS -> R.string.lyrics
        PlayerToolbarButton.QUEUE -> R.string.presentation_batch_g_player_cd_queue
        PlayerToolbarButton.SLEEP_TIMER -> R.string.sleep_timer_ui_title
        PlayerToolbarButton.EQUALIZER -> R.string.backup_section_equalizer_label
        PlayerToolbarButton.SPEED -> R.string.player_speed_and_pitch
    }

/** The button's icon while it is off, or null for buttons that use a vector icon. */
@get:DrawableRes
internal val PlayerToolbarButton.iconRes: Int?
    get() = when (this) {
        PlayerToolbarButton.SHUFFLE -> R.drawable.rounded_shuffle_24
        PlayerToolbarButton.REPEAT -> R.drawable.rounded_repeat_24
        PlayerToolbarButton.FAVORITE -> R.drawable.rounded_favorite_24
        PlayerToolbarButton.LYRICS -> R.drawable.rounded_lyrics_24
        PlayerToolbarButton.QUEUE -> R.drawable.rounded_queue_music_24
        PlayerToolbarButton.SLEEP_TIMER -> R.drawable.rounded_timer_24
        PlayerToolbarButton.EQUALIZER -> null
        PlayerToolbarButton.SPEED -> null
    }

internal val PlayerToolbarButton.iconVector: ImageVector?
    get() = when (this) {
        PlayerToolbarButton.EQUALIZER -> Icons.Rounded.GraphicEq
        PlayerToolbarButton.SPEED -> Icons.Rounded.Speed
        else -> null
    }

/** One secondary player control: a toggle when it has an on state, else an action. */
@Immutable
internal class PlayerToolbarAction(
    val button: PlayerToolbarButton,
    val active: Boolean,
    val enabled: Boolean = true,
    @DrawableRes val iconResOverride: Int? = null,
    val onClick: () -> Unit
)

/**
 * How many of [buttonCount] buttons show in the row. When they do not all fit at
 * [minItemWidthPx] each, or [hasMenuItems], the last place goes to the menu button.
 */
internal fun visibleToolbarButtonCount(
    availableWidthPx: Int,
    buttonCount: Int,
    hasMenuItems: Boolean,
    gapPx: Int,
    minItemWidthPx: Int
): Int {
    val placesThatFit = ((availableWidthPx + gapPx) / (minItemWidthPx + gapPx)).coerceAtLeast(1)
    val hasMenuButton = hasMenuItems || buttonCount > placesThatFit
    return if (hasMenuButton) {
        buttonCount.coerceAtMost(placesThatFit - 1).coerceAtLeast(0)
    } else {
        buttonCount
    }
}

/**
 * The player's secondary controls in the order the user picked, in Startune's pill of toggle
 * segments. [menuActions], and any of [actions] that do not fit, are in the menu of the last
 * segment, which lights up while something in it is on.
 */
@Composable
internal fun PlayerControlsToolbar(
    actions: ImmutableList<PlayerToolbarAction>,
    menuActions: ImmutableList<PlayerToolbarAction>,
    modifier: Modifier = Modifier,
    onCustomizeButtons: (() -> Unit)? = null
) {
    if (actions.isEmpty() && menuActions.isEmpty()) return
    val rowCorners = 60.dp
    val rowShape = AbsoluteSmoothCornerShape(
        cornerRadiusBL = rowCorners,
        smoothnessAsPercentTR = 60,
        cornerRadiusBR = rowCorners,
        smoothnessAsPercentBL = 60,
        cornerRadiusTL = rowCorners,
        smoothnessAsPercentBR = 60,
        cornerRadiusTR = rowCorners,
        smoothnessAsPercentTL = 60
    )

    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val visibleCount = remember(constraints.maxWidth, actions.size, menuActions.isEmpty(), density) {
            with(density) {
                visibleToolbarButtonCount(
                    // The pill's own padding comes off the width the segments share.
                    // Check capacity against the minimum touch target so extra buttons use
                    // the remaining row width before overflowing into the menu.
                    availableWidthPx = (constraints.maxWidth - 12.dp.roundToPx()).coerceAtLeast(0),
                    buttonCount = actions.size,
                    hasMenuItems = menuActions.isNotEmpty(),
                    gapPx = ToolbarGap.roundToPx(),
                    minItemWidthPx = ToolbarMinSegmentWidth.roundToPx()
                )
            }
        }
        val inMenu = actions.drop(visibleCount) + menuActions
        val segmentCount = visibleCount + if (inMenu.isNotEmpty()) 1 else 0
        // Use the preferred segment width while there is room, then scale evenly down
        // toward ToolbarMinSegmentWidth as more buttons are added before overflowing.
        val segmentWidth = with(density) {
            val available = (constraints.maxWidth.toDp() - 12.dp).coerceAtLeast(0.dp)
            if (segmentCount == 0) {
                ToolbarSegmentWidth
            } else {
                minOf(
                    ToolbarSegmentWidth,
                    (available - ToolbarGap * (segmentCount - 1)) / segmentCount
                ).coerceAtLeast(0.dp)
            }
        }
        val pillWidth = segmentWidth * segmentCount +
            ToolbarGap * (segmentCount - 1).coerceAtLeast(0) + 12.dp

        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .width(pillWidth)
                .fillMaxHeight()
                .background(
                    color = LocalMaterialTheme.current.surfaceContainerLowest.copy(alpha = 0.7f),
                    shape = rowShape
                )
                .padding(6.dp)
                .clip(rowShape),
            horizontalArrangement = Arrangement.spacedBy(ToolbarGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (index in 0 until visibleCount) {
                ToolbarSegment(
                    action = actions[index],
                    modifier = Modifier.width(segmentWidth).fillMaxHeight()
                )
            }
            if (inMenu.isNotEmpty()) {
                ToolbarMenuSegment(
                    actions = inMenu,
                    onCustomizeButtons = onCustomizeButtons,
                    modifier = Modifier.width(segmentWidth).fillMaxHeight()
                )
            }
        }
    }
}

@Composable
private fun ToolbarSegment(
    action: PlayerToolbarAction,
    modifier: Modifier = Modifier
) {
    // Inactive is a muted version of the shared Fixed color. Fixed roles are light with a
    // dark on-color in both light and dark schemes, so a Fixed color at 50% alpha stays
    // visible on the dark bar and its on-color stays readable. All segments share one hue,
    // the secondary Fixed color: only alpha marks active vs inactive, so the row reads as
    // one control, not several colors.
    val scheme = LocalMaterialTheme.current
    val label = stringResource(action.button.labelRes)
    val iconRes = action.iconResOverride ?: action.button.iconRes
    val iconVector = action.button.iconVector
    when {
        iconRes != null -> ToggleSegmentButton(
            modifier = modifier,
            active = action.active,
            enabled = action.enabled,
            activeColor = scheme.secondaryFixed,
            activeCornerRadius = 60.dp,
            activeContentColor = scheme.onSecondaryFixed,
            inactiveColor = scheme.secondaryFixed.copy(alpha = 0.5f),
            inactiveContentColor = scheme.onSecondaryFixed,
            onClick = action.onClick,
            iconId = iconRes,
            contentDesc = label
        )
        iconVector != null -> ToggleSegmentButton(
            modifier = modifier,
            active = action.active,
            enabled = action.enabled,
            activeColor = scheme.secondaryFixed,
            activeCornerRadius = 60.dp,
            activeContentColor = scheme.onSecondaryFixed,
            inactiveColor = scheme.secondaryFixed.copy(alpha = 0.5f),
            inactiveContentColor = scheme.onSecondaryFixed,
            onClick = action.onClick,
            imageVector = iconVector,
            contentDesc = label
        )
    }
}

/** Opens the menu of [actions]. It lights up while one of them is on. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToolbarMenuSegment(
    actions: List<PlayerToolbarAction>,
    modifier: Modifier = Modifier,
    onCustomizeButtons: (() -> Unit)? = null
) {
    var isMenuOpen by remember { mutableStateOf(false) }
    val scheme = LocalMaterialTheme.current
    // The menu is anchored to this box, so it opens at its own segment.
    Box(modifier = modifier) {
        ToggleSegmentButton(
            modifier = Modifier.fillMaxSize(),
            active = actions.any { it.active },
            activeColor = scheme.secondaryFixed,
            activeCornerRadius = 60.dp,
            activeContentColor = scheme.onSecondaryFixed,
            inactiveColor = scheme.secondaryFixed.copy(alpha = 0.5f),
            inactiveContentColor = scheme.onSecondaryFixed,
            onClick = { isMenuOpen = true },
            imageVector = Icons.Rounded.MoreHoriz,
            contentDesc = stringResource(R.string.presentation_batch_b_more_options)
        )
        // The player's album colours, not the app theme's.
        MaterialTheme(colorScheme = scheme) {
            DropdownMenuPopup(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
                DropdownMenuGroup(shapes = MenuDefaults.groupShape(index = 0, count = 1)) {
                    actions.forEachIndexed { index, action ->
                        val iconRes = action.iconResOverride ?: action.button.iconRes
                        val iconVector = action.button.iconVector
                        DropdownMenuItem(
                            onClick = {
                                isMenuOpen = false
                                action.onClick()
                            },
                            text = { Text(stringResource(action.button.labelRes)) },
                            shape = MenuDefaults.itemShape(
                                index = index,
                                count = actions.size + if (onCustomizeButtons != null) 1 else 0
                            ).shape,
                            leadingIcon = {
                                when {
                                    iconRes != null -> Icon(
                                        painter = painterResource(iconRes),
                                        contentDescription = null
                                    )
                                    iconVector != null -> Icon(
                                        imageVector = iconVector,
                                        contentDescription = null
                                    )
                                }
                            },
                            trailingContent = if (action.active) {
                                { Icon(Icons.Rounded.Check, contentDescription = null) }
                            } else {
                                null
                            },
                            enabled = action.enabled
                        )
                    }
                    if (onCustomizeButtons != null) {
                        DropdownMenuItem(
                            onClick = {
                                isMenuOpen = false
                                onCustomizeButtons()
                            },
                            text = { Text(stringResource(R.string.setting_player_buttons_title)) },
                            shape = MenuDefaults.itemShape(
                                index = actions.size,
                                count = actions.size + 1
                            ).shape,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.UnfoldMore,
                                    contentDescription = null
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

private val ToolbarGap = 6.dp
/** Preferred segment width when the row has room; pill stays centered instead of over-stretching. */
private val ToolbarSegmentWidth = 76.dp
/** Minimum touch-target width a segment may scale down to before extra buttons overflow into the menu. */
private val ToolbarMinSegmentWidth = 48.dp
