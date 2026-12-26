package com.startune.music.data.repository

import com.startune.music.data.model.Lyrics
import com.startune.music.data.model.Song
import com.startune.music.data.navidrome.NavidromeAccounts
import com.startune.music.data.navidrome.NavidromeSongRef
import com.startune.music.data.navidrome.NavidromeSongUri
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Server lyrics for a Navidrome or Subsonic song: the structured lyrics its
 * own account's server reads from the file's tags and sidecar files, when
 * the server advertises OpenSubsonic `songLyrics`, with the legacy
 * `getLyrics` endpoint behind it. Adapted from upstream PixelPlayer's cloud
 * lyrics source, Navidrome side only; Jellyfin keeps its existing path and
 * local songs never reach here.
 *
 * Resolved through a provider by the lyrics repository, so constructing it
 * never opens the encrypted account store at startup.
 */
@Singleton
class NavidromeServerLyricsSource @Inject constructor(
    private val accounts: NavidromeAccounts
) {
    /**
     * The server's lyrics for [song], or null when the song is not a
     * Navidrome song, its account is switched off or unknown, the server
     * has no lyrics for it, or the request failed. Callers fall back to
     * embedded, local and remote lyrics, in their usual order.
     */
    suspend fun serverLyrics(song: Song): Lyrics? {
        val serverSongId = song.navidromeId ?: return null
        val ref = NavidromeSongUri.parse(song.contentUriString)
            ?: NavidromeSongRef(null, serverSongId)
        val repository = accounts.forSong(ref) ?: return null
        return repository.getServerLyrics(serverSongId, song.artist, song.title)
            .onFailure { error ->
                Timber.tag(TAG).w("Server lyrics unavailable: ${error.message}")
            }
            .getOrNull()
    }

    private companion object {
        const val TAG = "NavidromeLyrics"
    }
}
