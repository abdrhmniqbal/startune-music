package com.startune.music.data.preferences

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/** A secondary control of the full player: in its toolbar, or else in the toolbar's menu. */
enum class PlayerToolbarButton(val storageKey: String) {
    SHUFFLE("shuffle"),
    REPEAT("repeat"),
    FAVORITE("favorite"),
    LYRICS("lyrics"),
    QUEUE("queue"),
    SLEEP_TIMER("sleep_timer"),
    EQUALIZER("equalizer"),
    SPEED("speed");

    companion object {
        /**
         * The buttons in the toolbar until the user picks others: the three the player
         * always showed before the toolbar became customizable. The rest start in the menu.
         */
        val DEFAULT: ImmutableList<PlayerToolbarButton> =
            persistentListOf(SHUFFLE, REPEAT, FAVORITE)

        /** The stored buttons in order, without the unknown ones a newer version may have saved. */
        fun fromStorageKeys(keys: List<String>): ImmutableList<PlayerToolbarButton> =
            keys.mapNotNull { key -> entries.firstOrNull { it.storageKey == key } }
                .distinct()
                .ifEmpty { DEFAULT }
                .toImmutableList()
    }
}
