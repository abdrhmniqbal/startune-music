package com.startune.music.presentation.components.player

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.startune.music.R
import com.startune.music.data.preferences.PlayerToolbarButton
import com.startune.music.presentation.components.ReorderEntry
import com.startune.music.presentation.components.ReorderVisibilityLabels
import com.startune.music.presentation.components.ReorderVisibilitySheet
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/**
 * Chooses which player buttons sit in the bottom bar and their order; the rest live in
 * its More menu. Shared by Settings and the More menu itself.
 */
@Composable
internal fun PlayerButtonsSheet(
    visibleButtons: ImmutableList<PlayerToolbarButton>,
    onSave: (List<PlayerToolbarButton>) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val equalizerIcon = rememberVectorPainter(Icons.Rounded.GraphicEq)
    val speedIcon = rememberVectorPainter(Icons.Rounded.Speed)
    ReorderVisibilitySheet(
        visibleKeys = visibleButtons.map { it.storageKey }.toImmutableList(),
        entries = PlayerToolbarButton.entries.map { button ->
            ReorderEntry(
                key = button.storageKey,
                label = stringResource(button.labelRes),
                icon = button.iconRes?.let { painterResource(it) }
                    ?: if (button == PlayerToolbarButton.SPEED) speedIcon else equalizerIcon
            )
        },
        labels = ReorderVisibilityLabels(
            title = stringResource(R.string.setting_player_buttons_title),
            visibleTitle = stringResource(R.string.player_buttons_visible_title),
            hiddenTitle = stringResource(R.string.player_buttons_hidden_title),
            showAction = stringResource(R.string.player_buttons_show_action),
            hideAction = stringResource(R.string.player_buttons_hide_action),
            resetTitle = stringResource(R.string.player_buttons_reset_dialog_title),
            resetBody = stringResource(R.string.player_buttons_reset_dialog_body),
            saving = stringResource(R.string.player_buttons_saving)
        ),
        onSave = { keys -> onSave(PlayerToolbarButton.fromStorageKeys(keys)) },
        onReset = onReset,
        onDismiss = onDismiss
    )
}
