package com.startune.music.presentation.viewmodel

import com.startune.music.data.model.Song
import com.startune.music.utils.QueueUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** The order shuffle off goes back to, with the playlist of each entry when known. */
internal class RestoredQueueOrder(val songs: List<Song>, val playlistIds: List<String?>?)

/**
 * [original], the order from before shuffle was turned on, brought up to date with what is
 * [queued] now, as (media id, playlist id) in player order. Songs removed since stay removed, and
 * songs added since follow at the end. A song queued more than once is matched copy by copy, by
 * its playlist first. [songAt] is the song of a queued entry, or null when it is unknown.
 */
internal fun restoredQueueOrder(
    original: List<Song>,
    originalPlaylistIds: List<String?>?,
    queued: List<Pair<String, String?>>,
    songAt: (Int) -> Song?,
): RestoredQueueOrder {
    val unclaimed = HashMap<String, MutableList<Int>>(queued.size)
    queued.forEachIndexed { index, (mediaId, _) -> unclaimed.getOrPut(mediaId) { ArrayList(1) }.add(index) }
    val kept = BooleanArray(original.size)
    val claimed = BooleanArray(queued.size)

    fun claim(originalIndex: Int, matches: (Int) -> Boolean) {
        val copies = unclaimed[original[originalIndex].id] ?: return
        val position = copies.indexOfFirst(matches)
        if (position < 0) return
        claimed[copies.removeAt(position)] = true
        kept[originalIndex] = true
    }

    if (originalPlaylistIds != null) {
        for (index in original.indices) {
            claim(index) { queuedIndex -> queued[queuedIndex].second == originalPlaylistIds[index] }
        }
    }
    for (index in original.indices) if (!kept[index]) claim(index) { true }
    if (kept.all { it } && claimed.all { it }) return RestoredQueueOrder(original, originalPlaylistIds)

    val songs = ArrayList<Song>(queued.size)
    val playlistIds = originalPlaylistIds?.let { ArrayList<String?>(queued.size) }
    for (index in original.indices) {
        if (!kept[index]) continue
        songs += original[index]
        playlistIds?.add(originalPlaylistIds[index])
    }
    for (index in queued.indices) {
        if (claimed[index]) continue
        val song = songAt(index) ?: continue
        songs += song
        playlistIds?.add(queued[index].second)
    }
    return RestoredQueueOrder(songs, playlistIds)
}

/**
 * Manages queue shuffle state.
 * Extracted from PlayerViewModel to improve modularity.
 *
 * This class handles the original queue order for shuffle/unshuffle operations.
 */
@Singleton
class QueueStateHolder @Inject constructor() {

    private var _originalQueueOrder: List<Song> = emptyList()
    val originalQueueOrder: List<Song> get() = _originalQueueOrder

    private var _originalQueuePlaylistIds: List<String?>? = null

    /**
     * The playlist each entry of [originalQueueOrder] was queued from, by position, with null for
     * an entry that has none. Null when that is not known. Kept by position because the order can
     * hold a song twice, once from a playlist and once added by hand, and only the place of each
     * copy tells them apart.
     */
    val originalQueuePlaylistIds: List<String?>? get() = _originalQueuePlaylistIds

    /**
     * Set original queue order (for updates during playback), with the playlist of each entry
     * when known. [playlistIds] that do not line up with [queue] are dropped.
     */
    fun setOriginalQueueOrder(queue: List<Song>, playlistIds: List<String?>? = null) {
        _originalQueueOrder = queue.toList()
        _originalQueuePlaylistIds = playlistIds?.takeIf { it.size == queue.size }?.toList()
    }

    /**
     * Check if original queue is empty.
     */
    fun hasOriginalQueue(): Boolean = _originalQueueOrder.isNotEmpty()

    /**
     * Prepares a list for shuffled playback.
     * 1. Saves original queue, with every entry queued from [playlistId].
     * 2. Picks a random start song.
     * 3. Creates a shuffled list starting with that song.
     * Runs the heavy shuffle computation on Default dispatcher to avoid UI stalls.
     */
    suspend fun prepareShuffledQueueSuspending(
        songs: List<Song>,
        startAtZero: Boolean = false,
        playlistId: String? = null
    ): Pair<List<Song>, Song>? {
        if (songs.isEmpty()) return null

        val startSong = songs.random()
        setOriginalQueueOrder(songs, List(songs.size) { playlistId })

        val startIndex = songs.indexOfFirst { it.id == startSong.id }.coerceAtLeast(0)
        val shuffledQueue = withContext(Dispatchers.Default) {
            QueueUtils.buildAnchoredShuffleQueueSuspending(songs, startIndex, startAtZero)
        }
        return Pair(shuffledQueue, startSong)
    }
}
