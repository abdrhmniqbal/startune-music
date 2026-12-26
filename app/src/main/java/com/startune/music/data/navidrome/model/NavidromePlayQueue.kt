package com.startune.music.data.navidrome.model

/**
 * A play queue saved on a Subsonic server.
 *
 * @property songs The queued songs in order.
 * @property currentId Server id of the current song, when the server reports one.
 * @property currentIndex Index of the current song, when the server reports one.
 * @property positionMs Position inside the current song in milliseconds.
 * @property changed When the queue was saved, in epoch milliseconds, 0 when unknown.
 */
data class NavidromePlayQueue(
    val songs: List<NavidromeSong>,
    val currentId: String? = null,
    val currentIndex: Int? = null,
    val positionMs: Long = 0L,
    val changed: Long = 0L
) {
    /** Index of the current song: the reported index, else the first match of its id. */
    val resolvedCurrentIndex: Int?
        get() = currentIndex?.takeIf { it in songs.indices }
            ?: currentId?.let { id -> songs.indexOfFirst { it.id == id }.takeIf { it >= 0 } }
}
