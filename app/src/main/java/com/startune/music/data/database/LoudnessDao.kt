package com.startune.music.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

/**
 * Blocking queries on purpose: the only callers are the loudness scan worker and the store
 * load on IO threads, and playback reads the store from memory so the crossfade path stays
 * free of IO. Never call these on the main thread.
 */
@Dao
abstract class LoudnessDao {

    @Query("SELECT * FROM loudness_measurements")
    abstract fun getAllMeasurements(): List<LoudnessMeasurementEntity>

    @Query("SELECT * FROM loudness_album_measurements")
    abstract fun getAllAlbumMeasurements(): List<LoudnessAlbumMeasurementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun upsertMeasurements(rows: List<LoudnessMeasurementEntity>)

    @Query("DELETE FROM loudness_measurements WHERE song_id IN (:songIds)")
    abstract fun deleteMeasurements(songIds: List<Long>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun upsertAlbumMeasurements(rows: List<LoudnessAlbumMeasurementEntity>)

    @Query("DELETE FROM loudness_album_measurements")
    abstract fun deleteAllAlbumMeasurements()

    @Transaction
    open fun replaceAlbumMeasurements(rows: List<LoudnessAlbumMeasurementEntity>) {
        deleteAllAlbumMeasurements()
        if (rows.isNotEmpty()) upsertAlbumMeasurements(rows)
    }
}
