package com.startune.music.data.loudness

import com.startune.music.data.database.LoudnessAlbumMeasurementEntity
import com.startune.music.data.database.LoudnessDao
import com.startune.music.data.database.LoudnessMeasurementEntity
import java.util.concurrent.ConcurrentHashMap

/** In-memory stand-in for the Room DAO, keyed the way the tables are. */
class FakeLoudnessDao : LoudnessDao() {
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
