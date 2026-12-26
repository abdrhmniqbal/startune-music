package com.startune.music.data.navidrome

import com.startune.music.data.navidrome.model.NavidromeArtist
import com.startune.music.data.navidrome.model.NavidromeSong

/**
 * A similar artist on one account's server, resolved to the unified artist
 * already in the library so tapping it opens that artist. Only artists with
 * songs from the same account are ever listed, so excluded folders and
 * other accounts never surface here.
 */
data class NavidromeSimilarArtist(
    val name: String,
    /** Unified library artist id, shared by artist name across accounts. */
    val artistId: Long,
    /** Account-scoped cover URI, when the server sent cover art. */
    val coverUri: String?
)

/**
 * Keeps the radio candidates the library may actually show and queue: songs
 * of this account that are in the unified library, in server order, without
 * the seed or duplicates. Songs hidden by the excluded-folder rules are not
 * in the visible set the caller passes, and songs from another account have
 * different server ids in that set, so neither can list or queue.
 */
internal fun filterRadioServerSongs(
    candidates: List<NavidromeSong>,
    seedSongId: String,
    visibleServerSongIds: Set<String>,
    alreadyPicked: Set<String> = emptySet(),
    limit: Int
): List<NavidromeSong> {
    if (limit <= 0) return emptyList()
    val picked = ArrayList<NavidromeSong>()
    val seen = HashSet(alreadyPicked)
    seen.add(seedSongId)
    for (song in candidates) {
        if (picked.size >= limit) break
        if (song.id.isBlank() || song.id in seen) continue
        if (song.id !in visibleServerSongIds) continue
        seen.add(song.id)
        picked.add(song)
    }
    return picked
}

/**
 * Similar artists the library may show: only names with songs from this
 * account, in server order, without the seed artist or duplicates. Names
 * compare case-insensitively, matching how unified artists are keyed.
 */
internal fun filterSimilarArtists(
    candidates: List<NavidromeArtist>,
    seedArtistName: String,
    accountArtistNames: Set<String>,
    limit: Int
): List<NavidromeArtist> {
    if (limit <= 0) return emptyList()
    val accountNames = accountArtistNames.mapTo(HashSet()) { it.trim().lowercase() }
    val seed = seedArtistName.trim().lowercase()
    val seen = HashSet<String>()
    val picked = ArrayList<NavidromeArtist>()
    for (artist in candidates) {
        if (picked.size >= limit) break
        val key = artist.name.trim().lowercase()
        if (key.isEmpty() || key == seed || key in seen) continue
        if (key !in accountNames) continue
        seen.add(key)
        picked.add(artist)
    }
    return picked
}
