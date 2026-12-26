package com.startune.music.data.automation

import androidx.media3.common.Player
import com.startune.music.data.model.Song
import com.startune.music.data.playlist.NlpPlaylistGenerator
import com.startune.music.data.preferences.PlaylistPreferencesRepository
import com.startune.music.data.preferences.UserPreferencesRepository
import com.startune.music.data.repository.MusicRepository
import kotlinx.coroutines.flow.first
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/** What [AutomationCommandRunner] needs from the playback service. */
interface AutomationPlaybackHost {
    val player: Player

    /** Plays the queue in the player, or the saved one; false when there is none. */
    suspend fun playCurrentOrSavedQueue(): Boolean

    /** Replaces the queue with [songs] and plays from the first. */
    suspend fun playSongs(songs: List<Song>, playlistId: String?)

    fun setSleepTimer(minutes: Int)

    fun cancelSleepTimer()
}

/**
 * Runs [AutomationCommand]s in the playback service, only while "Allow automation apps" is on:
 * the service is exported for media browsers, so a command can reach it without the receiver.
 *
 * Album and artist lookup is the small part of upstream's Android Auto voice queue that
 * automation needs, built on the repository search Startune already has. Shuffling is a plain
 * shuffle: upstream's shuffle rules are a separate feature and are not ported here.
 */
@Singleton
class AutomationCommandRunner @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val playlistPreferencesRepository: PlaylistPreferencesRepository,
    private val musicRepository: MusicRepository,
    private val nlpPlaylistGenerator: NlpPlaylistGenerator,
) {
    suspend fun run(command: AutomationCommand, host: AutomationPlaybackHost) {
        if (!userPreferencesRepository.allowAutomationAppsFlow.first()) {
            Timber.tag(TAG).i("Ignored %s: automation apps are not allowed", command.action)
            return
        }
        val player = host.player
        when (command) {
            AutomationCommand.Play -> play(host)
            AutomationCommand.Pause -> player.pause()
            AutomationCommand.TogglePlayback -> if (player.isPlaying || player.playWhenReady) player.pause() else play(host)
            AutomationCommand.Next -> if (player.mediaItemCount > 0) player.seekToNext()
            AutomationCommand.Previous -> if (player.mediaItemCount > 0) player.seekToPrevious()
            AutomationCommand.ShuffleAll -> {
                val songs = musicRepository.getRandomSongs(SHUFFLE_ALL_LIMIT)
                playOrLog(host, command, songs.shuffled(), playlistId = null)
            }
            is AutomationCommand.PlayPlaylist -> {
                val playlists = playlistPreferencesRepository.getPlaylistsOnce()
                val playlist = command.id?.let { id -> playlists.firstOrNull { it.id == id } }
                    ?: command.name?.let { name -> AutomationNameMatcher.bestNameMatch(playlists, name) { it.name } }
                val songs = playlist?.let { found ->
                    val byId = musicRepository.getSongsByIdsOnce(found.songIds).associateBy { it.id }
                    found.songIds.mapNotNull(byId::get)
                }.orEmpty()
                playOrLog(host, command, maybeShuffled(songs, command.shuffle), playlist?.id)
            }
            is AutomationCommand.PlayAlbum -> {
                val songs = albumSongs(command.album, command.artist)
                playOrLog(host, command, maybeShuffled(songs, command.shuffle), playlistId = null)
            }
            is AutomationCommand.PlayArtist -> {
                val songs = artistSongs(command.artist)
                playOrLog(host, command, maybeShuffled(songs, command.shuffle), playlistId = null)
            }
            is AutomationCommand.SmartMix -> {
                // Startune's generator returns the songs directly and records the mix in
                // Smart Mix freshness history, like a mix made in the app.
                val songs = nlpPlaylistGenerator.generate(command.prompt, command.length, command.length)
                playOrLog(host, command, songs, playlistId = null)
            }
            is AutomationCommand.SleepTimer ->
                if (command.minutes == 0) host.cancelSleepTimer() else host.setSleepTimer(command.minutes)
        }
    }

    private suspend fun play(host: AutomationPlaybackHost) {
        if (host.playCurrentOrSavedQueue()) return
        // Nothing to resume (a fresh install): start the library instead of doing nothing.
        val songs = musicRepository.getRandomSongs(SHUFFLE_ALL_LIMIT)
        playOrLog(host, AutomationCommand.Play, songs.shuffled(), playlistId = null)
    }

    /**
     * Songs of the album named [album]. When [artist] is given it narrows the candidates, so
     * two albums with the same title by different artists do not play the wrong one; upstream
     * ignores the artist extra here. No album by that artist means nothing plays.
     */
    private suspend fun albumSongs(album: String, artist: String?): List<Song> {
        val candidates = musicRepository.searchAlbums(album.trim()).first()
        val narrowed = if (artist.isNullOrBlank()) {
            candidates
        } else {
            val artistKey = AutomationNameMatcher.normalize(artist)
            candidates.filter { candidate ->
                listOf(candidate.artist, candidate.albumArtist.orEmpty()).any { credit ->
                    val creditKey = AutomationNameMatcher.normalize(credit)
                    creditKey.isNotEmpty() && (creditKey == artistKey || artistKey in creditKey || creditKey in artistKey)
                }
            }
        }
        val found = pickByName(narrowed, album) { it.title } ?: return emptyList()
        return musicRepository.getSongsForAlbum(found.id).first()
    }

    /** Songs of the artist named [artist]: an exact name match, else the first search result. */
    private suspend fun artistSongs(artist: String): List<Song> {
        val found = pickByName(musicRepository.searchArtists(artist.trim()).first(), artist) { it.name }
            ?: return emptyList()
        return musicRepository.getSongsForArtist(found.id).first()
    }

    private fun <T> pickByName(candidates: List<T>, name: String, nameOf: (T) -> String): T? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        return candidates.firstOrNull { nameOf(it).equals(trimmed, ignoreCase = true) }
            ?: candidates.firstOrNull()
    }

    private suspend fun playOrLog(
        host: AutomationPlaybackHost,
        command: AutomationCommand,
        songs: List<Song>,
        playlistId: String?,
    ) {
        if (songs.isEmpty()) {
            // What already plays keeps playing rather than stopping for a name that matched nothing.
            Timber.tag(TAG).i("%s matched nothing to play", command.action)
            return
        }
        Timber.tag(TAG).d("%s plays %d songs", command.action, songs.size)
        host.playSongs(songs, playlistId)
    }

    private fun maybeShuffled(songs: List<Song>, shuffle: Boolean): List<Song> =
        if (shuffle) songs.shuffled() else songs

    private companion object {
        const val TAG = "Automation"
        const val SHUFFLE_ALL_LIMIT = 500
    }
}
