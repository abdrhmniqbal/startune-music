package com.startune.music.data.loudness

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.startune.music.data.database.LoudnessStatus
import com.startune.music.data.media.ReplayGainManager
import com.startune.music.data.model.Song
import com.startune.music.data.preferences.UserPreferencesRepository
import com.startune.music.data.repository.MusicRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

/**
 * Measures the loudness of local songs that have no ReplayGain track gain tag. Progress is
 * flushed to Room every few songs, so a run stopped by the system picks up where it left off
 * next time. Songs whose analysis fails transiently, for example when playback holds the
 * decoder, stay pending instead of being skipped until their file changes.
 */
@HiltWorker
class LoudnessScanWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val musicRepository: MusicRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val replayGainManager: ReplayGainManager,
    private val analyzer: LoudnessAnalyzer,
    private val store: LoudnessStore,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            val shouldRun = shouldRunLoudnessScan(
                replayGainEnabled = userPreferencesRepository.replayGainEnabledFlow.first(),
                loudnessAnalysisEnabled = userPreferencesRepository.loudnessAnalysisEnabledFlow.first(),
            )
            if (!shouldRun) return@withLock Result.success()
            store.load()

            val songs = musicRepository.getAllSongsOnce().filter(::isLocalFile)
            store.retainSongs(songs.mapNotNullTo(HashSet()) { it.id.toLongOrNull() })

            val pending = songs.filter { song ->
                val songId = song.id.toLongOrNull() ?: return@filter false
                val file = File(song.path)
                if (!file.isFile) return@filter false
                val measured = store.entryForSong(songId)
                if (measured != null &&
                    measured.path == song.path &&
                    measured.matches(file) &&
                    measured.analyzerVersion >= LoudnessStore.CURRENT_ANALYZER_VERSION
                ) {
                    return@filter false
                }
                val skipped = store.skippedSong(songId)
                if (skipped != null && skipped.matches(file)) {
                    // Tagged songs stay skipped across analyzer versions; unsupported songs
                    // are retried once the analyzer improves.
                    if (skipped.status == LoudnessStatus.SKIPPED_TAGGED ||
                        skipped.analyzerVersion >= LoudnessStore.CURRENT_ANALYZER_VERSION
                    ) {
                        return@filter false
                    }
                }
                true
            }
            Timber.tag(TAG).d("Loudness scan: %d of %d local songs to check", pending.size, songs.size)

            var done = 0
            setProgress(progressData(done, pending.size))
            try {
                for (song in pending) {
                    ensureActive()
                    measure(song)
                    done++
                    if (done % SAVE_EVERY == 0) {
                        store.flush()
                        setProgress(progressData(done, pending.size))
                    }
                }
            } finally {
                store.replaceAlbumLoudness(computeAlbumLoudness(songs, store::entryForSong))
                store.flush()
            }
            Result.success()
        }
    }

    private suspend fun measure(song: Song) {
        val songId = song.id.toLongOrNull() ?: return
        val file = File(song.path)
        val size = file.length()
        val modified = file.lastModified()
        if (replayGainManager.readTagReplayGainUncached(file)?.trackGainDb != null) {
            store.markSkipped(
                SkippedSong(songId, song.path, size, modified, song.albumId, LoudnessStatus.SKIPPED_TAGGED)
            )
            return
        }
        when (val result = analyzer.analyze(song.path)) {
            is LoudnessAnalysisResult.Measured -> store.put(
                LoudnessEntry(
                    songId = songId,
                    path = song.path,
                    sizeBytes = size,
                    lastModified = modified,
                    albumId = song.albumId,
                    integratedLufs = result.measurement.integratedLufs,
                    gatedBlocks = result.measurement.gatedBlockCount,
                )
            )
            LoudnessAnalysisResult.Unsupported -> store.markSkipped(
                SkippedSong(songId, song.path, size, modified, song.albumId, LoudnessStatus.SKIPPED_UNSUPPORTED)
            )
            // Transient failure: leave the song pending for the next scan.
            LoudnessAnalysisResult.Failed -> Unit
        }
    }

    private fun isLocalFile(song: Song): Boolean =
        song.path.startsWith("/") &&
            song.navidromeId == null &&
            song.jellyfinId == null &&
            (song.id.toLongOrNull() ?: 0L) > 0L

    companion object {
        private const val TAG = "LoudnessScanWorker"
        private const val SAVE_EVERY = 10
        private val scanMutex = Mutex()
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"

        private fun progressData(done: Int, total: Int) = workDataOf(KEY_DONE to done, KEY_TOTAL to total)
    }
}

/**
 * Album loudness for every album whose songs were all measured; an album with a tagged or
 * unreadable song gets none, so album mode never mixes measured and tagged gains.
 */
internal fun computeAlbumLoudness(
    songs: List<Song>,
    entryFor: (Long) -> LoudnessEntry?,
): Map<Long, Double> {
    val result = HashMap<Long, Double>()
    songs.groupBy { it.albumId }.forEach { (albumId, albumSongs) ->
        if (albumId <= 0L) return@forEach
        val measurements = albumSongs.map { song ->
            val songId = song.id.toLongOrNull() ?: return@forEach
            entryFor(songId)?.takeIf { it.path == song.path }?.measurement ?: return@forEach
        }
        LoudnessMeter.combine(measurements)?.let { result[albumId] = it.integratedLufs }
    }
    return result
}
