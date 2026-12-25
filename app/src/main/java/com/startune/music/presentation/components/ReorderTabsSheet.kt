package com.startune.music.presentation.components

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.startune.music.R
import com.startune.music.presentation.library.LibraryTabId
import kotlinx.collections.immutable.ImmutableList

/**
 * The stored order *is* the list of visible tabs, so every known tab missing from it is hidden.
 */
internal fun hiddenLibraryTabs(visibleTabs: List<String>): List<LibraryTabId> =
    LibraryTabId.entries.filter { it.stableKey !in visibleTabs }

/** See [moveByKey]. */
internal fun moveTabByKey(tabs: List<String>, fromKey: Any?, toKey: Any?): List<String>? =
    moveByKey(tabs, fromKey, toKey)

@Composable
fun ReorderTabsSheet(
    tabs: ImmutableList<String>,
    onReorder: (List<String>) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    ReorderVisibilitySheet(
        visibleKeys = tabs,
        entries = LibraryTabId.entries.map { tabId ->
            ReorderEntry(
                key = tabId.stableKey,
                label = stringResource(tabId.labelRes),
                icon = painterResource(id = tabId.iconRes())
            )
        },
        labels = ReorderVisibilityLabels(
            title = stringResource(R.string.reorder_tabs_sheet_title),
            visibleTitle = stringResource(R.string.reorder_tabs_visible_title),
            hiddenTitle = stringResource(R.string.reorder_tabs_hidden_title),
            showAction = stringResource(R.string.reorder_tabs_show_action),
            hideAction = stringResource(R.string.reorder_tabs_hide_action),
            resetTitle = stringResource(R.string.reorder_tabs_reset_dialog_title),
            resetBody = stringResource(R.string.reorder_tabs_reset_dialog_body),
            saving = stringResource(R.string.reorder_tabs_reordering)
        ),
        onSave = onReorder,
        onReset = onReset,
        onDismiss = onDismiss
    )
}

@DrawableRes
private fun LibraryTabId.iconRes(): Int = when (this) {
    LibraryTabId.Songs -> R.drawable.rounded_music_note_24
    LibraryTabId.Albums -> R.drawable.rounded_album_24
    LibraryTabId.Artists -> R.drawable.rounded_artist_24
    LibraryTabId.AlbumArtists -> R.drawable.rounded_artist_24
    LibraryTabId.Playlists -> R.drawable.rounded_playlist_play_24
    LibraryTabId.Mixes -> R.drawable.rounded_instant_mix_24
    LibraryTabId.Folders -> R.drawable.rounded_folder_24
    LibraryTabId.Liked -> R.drawable.round_favorite_24
    LibraryTabId.Genres -> R.drawable.round_library_music_24
}
