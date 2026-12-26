package com.startune.music.data.loudness

import com.startune.music.data.database.LoudnessAlbumMeasurementEntity
import com.startune.music.data.database.LoudnessDao
import com.startune.music.data.database.LoudnessMeasurementEntity
import com.startune.music.data.database.LoudnessStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** One measured song. [sizeBytes] and [lastModified] tell a rewritten file from the measured one. */
data class LoudnessEntry(
    val songId: Long,
    val path: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val albumId: Long,
    val integratedLufs: Double,
    val gatedBlocks: Int,
    val analyzerVersion: Int = LoudnessStore.CURRENT_ANALYZER_VERSION,
) {
    fun matches(file: File): Boolean = file.length() == sizeBytes && file.lastModified() == lastModified

    val measurement: LoudnessMeasurement get() = LoudnessMeasurement(integratedLufs, gatedBlocks)
}

/**
 * A song the scan does not need to decode again while the file stays the same: it carries its
 * own ReplayGain track gain tag ([LoudnessStatus.SKIPPED_TAGGED]), or the analyzer definitively
 * could not measure it ([LoudnessStatus.SKIPPED_UNSUPPORTED]).
 */
data class SkippedSong(
    val songId: Long,
    val path: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val albumId: Long,
    val status: Int,
    val analyzerVersion: Int = LoudnessStore.CURRENT_ANALYZER_VERSION,
) {
    fun matches(file: File): Boolean = file.length() == sizeBytes && file.lastModified() == lastModified
}

/** ReplayGain values derived from measured loudness. */
data class MeasuredGain(val trackGainDb: Float, val albumGainDb: Float?)

/**
 * Measured loudness of songs without ReplayGain tags, stored in Room and mirrored in memory.
 * Reads come from memory, so playback and crossfade never touch the database; [load] must have
 * run off the main thread before they return anything. Writes update memory at once and reach
 * Room in batches through [flush], which the scan calls every few songs, so a run stopped by
 * the system loses at most the last batch.
 */
@Singleton
class LoudnessStore @Inject constructor(private val dao: LoudnessDao) {

    private val byId = ConcurrentHashMap<Long, LoudnessEntry>()
    private val byPath = ConcurrentHashMap<String, LoudnessEntry>()
    private val albumLufs = ConcurrentHashMap<Long, Double>()
    private val skipped = ConcurrentHashMap<Long, SkippedSong>()
    private val lock = Any()

    // Rows changed since the last flush, guarded by lock.
    private val dirtyRows = HashMap<Long, LoudnessMeasurementEntity>()
    private val deletedIds = HashSet<Long>()
    private var pendingAlbums: Map<Long, Double>? = null

    @Volatile
    private var loaded = false

    private val _measuredCount = MutableStateFlow(0)
    val measuredCount: StateFlow<Int> = _measuredCount.asStateFlow()

    fun load() {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            runCatching {
                dao.getAllMeasurements().forEach { row ->
                    val lufs = row.integratedLufs
                    val blocks = row.gatedBlocks
                    if (row.status == LoudnessStatus.MEASURED && lufs != null && blocks != null) {
                        val entry = LoudnessEntry(
                            songId = row.songId,
                            path = row.filePath,
                            sizeBytes = row.sizeBytes,
                            lastModified = row.lastModified,
                            albumId = row.albumId,
                            integratedLufs = lufs,
                            gatedBlocks = blocks,
                            analyzerVersion = row.analyzerVersion,
                        )
                        byId[entry.songId] = entry
                        byPath[entry.path] = entry
                    } else {
                        skipped[row.songId] = SkippedSong(
                            songId = row.songId,
                            path = row.filePath,
                            sizeBytes = row.sizeBytes,
                            lastModified = row.lastModified,
                            albumId = row.albumId,
                            status = row.status,
                            analyzerVersion = row.analyzerVersion,
                        )
                    }
                }
                dao.getAllAlbumMeasurements().forEach { albumLufs[it.albumId] = it.integratedLufs }
            }.onFailure { Timber.tag(TAG).w(it, "Could not load loudness measurements") }
            loaded = true
            _measuredCount.value = byId.size
        }
    }

    fun entryForSong(songId: Long): LoudnessEntry? = byId[songId]

    fun skippedSong(songId: Long): SkippedSong? = skipped[songId]

    fun markSkipped(song: SkippedSong) {
        synchronized(lock) {
            byId.remove(song.songId)?.let { byPath.remove(it.path) }
            skipped[song.songId] = song
            dirtyRows[song.songId] = song.toEntity()
            deletedIds.remove(song.songId)
            _measuredCount.value = byId.size
        }
    }

    /** Gain from the measured loudness of the file at [path], or null when it was not measured. */
    fun gainFor(path: String): MeasuredGain? {
        val entry = byPath[path] ?: return null
        val album = albumLufs[entry.albumId]
        return MeasuredGain(
            trackGainDb = entry.measurement.replayGainDb,
            albumGainDb = album?.let { LoudnessMeasurement(it, 0).replayGainDb },
        )
    }

    fun put(entry: LoudnessEntry) {
        synchronized(lock) {
            byId.put(entry.songId, entry)?.let { previous ->
                if (previous.path != entry.path) byPath.remove(previous.path)
            }
            byPath[entry.path] = entry
            skipped.remove(entry.songId)
            dirtyRows[entry.songId] = entry.toEntity()
            deletedIds.remove(entry.songId)
            _measuredCount.value = byId.size
        }
    }

    /** Drops songs that left the library. */
    fun retainSongs(songIds: Set<Long>) {
        synchronized(lock) {
            val removed = (byId.keys + skipped.keys).filter { it !in songIds }
            removed.forEach { id ->
                byId.remove(id)?.let { byPath.remove(it.path) }
                skipped.remove(id)
                dirtyRows.remove(id)
                deletedIds.add(id)
            }
            _measuredCount.value = byId.size
        }
    }

    fun replaceAlbumLoudness(albums: Map<Long, Double>) {
        synchronized(lock) {
            albumLufs.clear()
            albumLufs.putAll(albums)
            pendingAlbums = HashMap(albums)
        }
    }

    fun entries(): Collection<LoudnessEntry> = byId.values

    /**
     * Writes pending changes to Room. Call off the main thread. A failure keeps the pending
     * rows so the next flush retries them instead of losing measured songs.
     */
    fun flush() {
        synchronized(lock) {
            if (dirtyRows.isEmpty() && deletedIds.isEmpty() && pendingAlbums == null) return
            runCatching {
                if (dirtyRows.isNotEmpty()) dao.upsertMeasurements(dirtyRows.values.toList())
                if (deletedIds.isNotEmpty()) dao.deleteMeasurements(deletedIds.toList())
                pendingAlbums?.let { albums ->
                    val now = System.currentTimeMillis()
                    dao.replaceAlbumMeasurements(
                        albums.map { (albumId, lufs) ->
                            LoudnessAlbumMeasurementEntity(
                                albumId = albumId,
                                integratedLufs = lufs,
                                trackCount = byId.values.count { it.albumId == albumId },
                                computedAt = now,
                            )
                        }
                    )
                }
            }.onSuccess {
                dirtyRows.clear()
                deletedIds.clear()
                pendingAlbums = null
            }.onFailure { Timber.tag(TAG).w(it, "Failed to save loudness measurements") }
        }
    }

    private fun LoudnessEntry.toEntity() = LoudnessMeasurementEntity(
        songId = songId,
        filePath = path,
        sizeBytes = sizeBytes,
        lastModified = lastModified,
        albumId = albumId,
        status = LoudnessStatus.MEASURED,
        integratedLufs = integratedLufs,
        gatedBlocks = gatedBlocks,
        analyzerVersion = analyzerVersion,
        measuredAt = System.currentTimeMillis(),
    )

    private fun SkippedSong.toEntity() = LoudnessMeasurementEntity(
        songId = songId,
        filePath = path,
        sizeBytes = sizeBytes,
        lastModified = lastModified,
        albumId = albumId,
        status = status,
        integratedLufs = null,
        gatedBlocks = null,
        analyzerVersion = analyzerVersion,
        measuredAt = System.currentTimeMillis(),
    )

    companion object {
        private const val TAG = "LoudnessStore"

        /**
         * Bump when the meter or analyzer changes enough that old measurements should be
         * redone. Rows from an older version become pending again on the next scan, except
         * songs skipped for carrying their own tags, which stay skipped.
         */
        const val CURRENT_ANALYZER_VERSION = 1
    }
}
