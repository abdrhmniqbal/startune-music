package com.startune.music.data.loudness

import com.google.common.truth.Truth.assertThat
import com.startune.music.data.database.LoudnessAlbumMeasurementEntity
import com.startune.music.data.database.LoudnessDao
import com.startune.music.data.database.LoudnessMeasurementEntity
import com.startune.music.data.database.LoudnessStatus
import org.junit.jupiter.api.Test
import java.util.concurrent.ConcurrentHashMap

class LoudnessStoreTest {

    /** In-memory stand-in for the Room DAO, keyed the way the tables are. */
    private class FakeLoudnessDao : LoudnessDao() {
        val measurements = ConcurrentHashMap<Long, LoudnessMeasurementEntity>()
        val albums = ConcurrentHashMap<Long, LoudnessAlbumMeasurementEntity>()

        override fun getAllMeasurements(): List<LoudnessMeasurementEntity> = measurements.values.toList()
        override fun getAllAlbumMeasurements(): List<LoudnessAlbumMeasurementEntity> = albums.values.toList()
        override fun upsertMeasurements(rows: List<LoudnessMeasurementEntity>) {
            rows.forEach { measurements[it.songId] = it }
        }
        override fun deleteMeasurements(songIds: List<Long>) {
            songIds.forEach { measurements.remove(it) }
        }
        override fun upsertAlbumMeasurements(rows: List<LoudnessAlbumMeasurementEntity>) {
            rows.forEach { albums[it.albumId] = it }
        }
        override fun deleteAllAlbumMeasurements() {
            albums.clear()
        }
    }

    private fun entry(id: Long, albumId: Long, lufs: Double, blocks: Int = 100) = LoudnessEntry(
        songId = id,
        path = "/music/$id.flac",
        sizeBytes = 1_000L + id,
        lastModified = 42L,
        albumId = albumId,
        integratedLufs = lufs,
        gatedBlocks = blocks,
    )

    private fun skipped(id: Long, status: Int) = SkippedSong(
        songId = id,
        path = "/music/$id.flac",
        sizeBytes = 5L,
        lastModified = 6L,
        albumId = 7L,
        status = status,
    )

    @Test
    fun `measurements survive a flush and reload`() {
        val dao = FakeLoudnessDao()
        val store = LoudnessStore(dao)
        store.load()
        store.put(entry(1, albumId = 7, lufs = -12.0))
        store.put(entry(2, albumId = 7, lufs = -16.0))
        store.markSkipped(skipped(3, LoudnessStatus.SKIPPED_TAGGED))
        store.replaceAlbumLoudness(mapOf(7L to -13.5))
        store.flush()

        val reloaded = LoudnessStore(dao)
        reloaded.load()

        assertThat(reloaded.measuredCount.value).isEqualTo(2)
        assertThat(reloaded.entryForSong(1)).isEqualTo(entry(1, albumId = 7, lufs = -12.0))
        assertThat(reloaded.skippedSong(3)?.status).isEqualTo(LoudnessStatus.SKIPPED_TAGGED)
        val gain = reloaded.gainFor("/music/2.flac")!!
        assertThat(gain.trackGainDb).isWithin(1e-6f).of(-2f)
        assertThat(gain.albumGainDb!!).isWithin(1e-6f).of(-4.5f)
        assertThat(reloaded.gainFor("/music/unknown.flac")).isNull()
    }

    @Test
    fun `unflushed changes stay in memory only`() {
        val dao = FakeLoudnessDao()
        val store = LoudnessStore(dao)
        store.load()
        store.put(entry(1, albumId = 1, lufs = -10.0))

        assertThat(store.measuredCount.value).isEqualTo(1)
        assertThat(dao.measurements).isEmpty()
    }

    @Test
    fun `songs that left the library are dropped and deleted on flush`() {
        val dao = FakeLoudnessDao()
        val store = LoudnessStore(dao)
        store.load()
        store.put(entry(1, albumId = 1, lufs = -10.0))
        store.put(entry(2, albumId = 1, lufs = -10.0))
        store.markSkipped(skipped(3, LoudnessStatus.SKIPPED_UNSUPPORTED))
        store.flush()

        store.retainSongs(setOf(2L))
        store.flush()

        assertThat(store.entryForSong(1)).isNull()
        assertThat(store.skippedSong(3)).isNull()
        assertThat(store.gainFor("/music/1.flac")).isNull()
        assertThat(store.measuredCount.value).isEqualTo(1)
        assertThat(dao.measurements.keys).containsExactly(2L)
    }

    @Test
    fun `measured and skipped states replace each other`() {
        val store = LoudnessStore(FakeLoudnessDao())
        store.load()
        store.put(entry(1, albumId = 1, lufs = -10.0))
        store.markSkipped(skipped(1, LoudnessStatus.SKIPPED_TAGGED))
        assertThat(store.entryForSong(1)).isNull()
        assertThat(store.gainFor("/music/1.flac")).isNull()
        assertThat(store.measuredCount.value).isEqualTo(0)

        store.put(entry(1, albumId = 1, lufs = -10.0))
        assertThat(store.skippedSong(1)).isNull()
        assertThat(store.measuredCount.value).isEqualTo(1)
    }

    @Test
    fun `concurrent puts and flushes keep every measurement`() {
        val dao = FakeLoudnessDao()
        val store = LoudnessStore(dao)
        store.load()

        val threads = (1..6).map { worker ->
            Thread {
                repeat(15) { i ->
                    store.put(entry(worker * 100L + i, albumId = worker.toLong(), lufs = -14.0))
                    store.flush()
                }
            }.apply { start() }
        }
        threads.forEach { it.join() }
        store.flush()

        val reloaded = LoudnessStore(dao)
        reloaded.load()
        assertThat(reloaded.entries()).hasSize(90)
    }

    @Test
    fun `LoudnessAnalyzer accepts only 16-bit and float PCM encodings`() {
        assertThat(LoudnessAnalyzer.isSupportedPcmEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)).isTrue()
        assertThat(LoudnessAnalyzer.isSupportedPcmEncoding(android.media.AudioFormat.ENCODING_PCM_FLOAT)).isTrue()
        assertThat(LoudnessAnalyzer.isSupportedPcmEncoding(android.media.AudioFormat.ENCODING_PCM_8BIT)).isFalse()
        assertThat(LoudnessAnalyzer.isSupportedPcmEncoding(android.media.AudioFormat.ENCODING_PCM_24BIT_PACKED)).isFalse()
        assertThat(LoudnessAnalyzer.isSupportedPcmEncoding(android.media.AudioFormat.ENCODING_PCM_32BIT)).isFalse()
    }
}
