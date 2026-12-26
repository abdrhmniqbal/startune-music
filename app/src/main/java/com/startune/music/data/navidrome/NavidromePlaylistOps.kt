package com.startune.music.data.navidrome

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * One playlist change waiting to reach a Subsonic server. Adapted from upstream.
 *
 * Song ids are server song ids, never app ids, so a queued change stays valid if the
 * app song ids change. Removals and reorders are stored by song id and turned into
 * server positions only when they run, against the playlist as the server has it then.
 */
internal sealed interface NavidromePlaylistOp {
    /** Server playlist id the op changes; null for [Create], which has none yet. */
    val playlistId: String?

    /**
     * Creates the app playlist [pendingAppPlaylistId] on the server. Its name and songs
     * are read when the op runs, so edits made while it waits need no ops of their own.
     */
    data class Create(val pendingAppPlaylistId: String) : NavidromePlaylistOp {
        override val playlistId: String? get() = null
    }

    data class Rename(override val playlistId: String, val name: String) : NavidromePlaylistOp

    data class AddSongs(
        override val playlistId: String,
        val songIds: List<String>
    ) : NavidromePlaylistOp

    /** Removes every occurrence of [songIds]. */
    data class RemoveSongs(
        override val playlistId: String,
        val songIds: List<String>
    ) : NavidromePlaylistOp

    /** Puts the playlist in the order of [songIds]; see [mergeServerPlaylistOrder]. */
    data class Reorder(
        override val playlistId: String,
        val songIds: List<String>
    ) : NavidromePlaylistOp

    data class Delete(override val playlistId: String) : NavidromePlaylistOp
}

/** Appends [op], dropping the queued ops it makes pointless. */
internal fun List<NavidromePlaylistOp>.plusCoalesced(
    op: NavidromePlaylistOp
): List<NavidromePlaylistOp> {
    val kept = when (op) {
        is NavidromePlaylistOp.Delete -> filterNot { it.playlistId == op.playlistId }
        is NavidromePlaylistOp.Rename ->
            filterNot { it is NavidromePlaylistOp.Rename && it.playlistId == op.playlistId }
        is NavidromePlaylistOp.Reorder ->
            filterNot { it is NavidromePlaylistOp.Reorder && it.playlistId == op.playlistId }
        is NavidromePlaylistOp.Create ->
            filterNot {
                it is NavidromePlaylistOp.Create &&
                    it.pendingAppPlaylistId == op.pendingAppPlaylistId
            }
        else -> this
    }
    return kept + op
}

/**
 * The server ops that turn a playlist named [beforeName] with songs [before] into
 * [afterName] and [after]. All lists hold server song ids.
 */
internal fun navidromePlaylistEditOps(
    playlistId: String,
    beforeName: String,
    before: List<String>,
    afterName: String,
    after: List<String>
): List<NavidromePlaylistOp> = buildList {
    if (afterName.isNotBlank() && afterName != beforeName) {
        add(NavidromePlaylistOp.Rename(playlistId, afterName))
    }
    val afterSet = after.toHashSet()
    val beforeSet = before.toHashSet()
    val removed = before.filter { it !in afterSet }.distinct()
    val added = after.filter { it !in beforeSet }
    if (removed.isNotEmpty()) add(NavidromePlaylistOp.RemoveSongs(playlistId, removed))
    if (added.isNotEmpty()) add(NavidromePlaylistOp.AddSongs(playlistId, added))
    // Adds append on the server, so only a different order needs a full rewrite.
    if (before.filter { it in afterSet } + added != after) {
        add(NavidromePlaylistOp.Reorder(playlistId, after))
    }
}

/** 0-based positions in [serverSongIds] that hold one of [songIdsToRemove]. */
internal fun navidromeRemovalIndexes(
    serverSongIds: List<String>,
    songIdsToRemove: Collection<String>
): List<Int> {
    val remove = songIdsToRemove.toHashSet()
    return serverSongIds.indices.filter { serverSongIds[it] in remove }
}

/**
 * The server playlist [serverSongIds] in the order of [desiredOrder].
 *
 * The app keeps each song once, so the server duplicates follow their first copy, and
 * songs the app does not know, added elsewhere meanwhile, keep their place at the end.
 */
internal fun mergeServerPlaylistOrder(
    serverSongIds: List<String>,
    desiredOrder: List<String>
): List<String> {
    val occurrences = serverSongIds.groupingBy { it }.eachCount()
    val placed = HashSet<String>()
    val merged = ArrayList<String>(serverSongIds.size)
    desiredOrder.forEach { id ->
        val count = occurrences[id] ?: return@forEach
        if (placed.add(id)) repeat(count) { merged += id }
    }
    serverSongIds.forEach { id -> if (id !in placed) merged += id }
    return merged
}

internal object NavidromePlaylistOpCodec {
    private const val TYPE = "type"
    private const val PLAYLIST = "playlist"
    private const val PENDING = "pending"
    private const val NAME = "name"
    private const val SONGS = "songs"

    fun encode(ops: List<NavidromePlaylistOp>): JSONArray = JSONArray().apply {
        ops.forEach { op -> put(encode(op)) }
    }

    /** Decodes [array]; entries it cannot read are skipped. */
    fun decode(array: JSONArray?): List<NavidromePlaylistOp> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let(::decode)
        }
    }

    private fun encode(op: NavidromePlaylistOp): JSONObject = JSONObject().apply {
        when (op) {
            is NavidromePlaylistOp.Create ->
                put(TYPE, "create").put(PENDING, op.pendingAppPlaylistId)
            is NavidromePlaylistOp.Rename ->
                put(TYPE, "rename").put(PLAYLIST, op.playlistId).put(NAME, op.name)
            is NavidromePlaylistOp.AddSongs ->
                put(TYPE, "add").put(PLAYLIST, op.playlistId).put(SONGS, JSONArray(op.songIds))
            is NavidromePlaylistOp.RemoveSongs ->
                put(TYPE, "remove").put(PLAYLIST, op.playlistId).put(SONGS, JSONArray(op.songIds))
            is NavidromePlaylistOp.Reorder ->
                put(TYPE, "reorder").put(PLAYLIST, op.playlistId).put(SONGS, JSONArray(op.songIds))
            is NavidromePlaylistOp.Delete ->
                put(TYPE, "delete").put(PLAYLIST, op.playlistId)
        }
    }

    private fun decode(json: JSONObject): NavidromePlaylistOp? {
        val playlist = json.optString(PLAYLIST)
        val songs = json.optJSONArray(SONGS)
            ?.let { array -> (0 until array.length()).map(array::optString) }
            .orEmpty()
            .filter { it.isNotBlank() }
        return when (json.optString(TYPE)) {
            "create" -> json.optString(PENDING)
                .takeIf { it.isNotEmpty() }
                ?.let(NavidromePlaylistOp::Create)
            "rename" -> NavidromePlaylistOp.Rename(playlist, json.optString(NAME))
            "add" -> NavidromePlaylistOp.AddSongs(playlist, songs)
            "remove" -> NavidromePlaylistOp.RemoveSongs(playlist, songs)
            "reorder" -> NavidromePlaylistOp.Reorder(playlist, songs)
            "delete" -> NavidromePlaylistOp.Delete(playlist)
            else -> null
        }?.takeIf { it is NavidromePlaylistOp.Create || playlist.isNotEmpty() }
    }
}

/**
 * Pending playlist ops and read-only playlist ids of one account, in one JSON file in
 * the no-backup directory. The entries hold playlist ids, names and song ids, no
 * credentials, and the file name carries only the hashed account id.
 */
internal class NavidromePlaylistWriteBackStore(private val directory: File) {

    data class State(
        val ops: List<NavidromePlaylistOp> = emptyList(),
        val readOnlyPlaylistIds: Set<String> = emptySet()
    )

    fun load(accountId: String): State {
        val file = fileFor(accountId) ?: return State()
        val raw = runCatching { file.readText() }.getOrNull() ?: return State()
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return State()
        val readOnly = json.optJSONArray(KEY_READ_ONLY)?.let { array ->
            (0 until array.length()).mapNotNull {
                array.optString(it).takeIf(String::isNotBlank)
            }.toSet()
        }.orEmpty()
        return State(
            ops = NavidromePlaylistOpCodec.decode(json.optJSONArray(KEY_OPS)),
            readOnlyPlaylistIds = readOnly
        )
    }

    fun save(accountId: String, state: State) {
        val file = fileFor(accountId) ?: return
        if (state.ops.isEmpty() && state.readOnlyPlaylistIds.isEmpty()) {
            file.delete()
            return
        }
        val json = JSONObject()
            .put(KEY_OPS, NavidromePlaylistOpCodec.encode(state.ops))
            .put(KEY_READ_ONLY, JSONArray(state.readOnlyPlaylistIds.sorted()))
        writeAtomically(file, json.toString())
    }

    fun clear(accountId: String) {
        fileFor(accountId)?.delete()
    }

    private fun fileFor(accountId: String): File? =
        accountId.takeIf { NavidromeAccountKey.isAccountId(it) }
            ?.let { File(directory, "$it-playlists.json") }

    private companion object {
        const val KEY_OPS = "ops"
        const val KEY_READ_ONLY = "read_only"
    }
}
