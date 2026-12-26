package com.startune.music.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Row states for [LoudnessMeasurementEntity.status]. Measured rows carry loudness values;
 * the two skipped states keep the scan from decoding a song again while its file is unchanged,
 * split so a future analyzer can retry unsupported songs without rechecking tagged ones.
 */
object LoudnessStatus {
    const val MEASURED = 0
    const val SKIPPED_TAGGED = 1
    const val SKIPPED_UNSUPPORTED = 2
}

/**
 * One row per local song the loudness scan has checked, keyed by the MediaStore song id.
 * Deliberately no foreign key to `songs`: sync can delete and reinsert song rows, and a
 * cascade would throw away measurements that cost a full decode each. The scan prunes rows
 * for songs that left the library. [filePath] is indexed because playback looks gains up by
 * path, and [sizeBytes] plus [lastModified] tell a rewritten file from the measured one.
 */
@Entity(
    tableName = "loudness_measurements",
    indices = [
        Index(value = ["file_path"]),
        Index(value = ["album_id"])
    ]
)
data class LoudnessMeasurementEntity(
    @PrimaryKey
    @ColumnInfo(name = "song_id")
    val songId: Long,
    @ColumnInfo(name = "file_path")
    val filePath: String,
    @ColumnInfo(name = "size_bytes")
    val sizeBytes: Long,
    @ColumnInfo(name = "last_modified")
    val lastModified: Long,
    @ColumnInfo(name = "album_id")
    val albumId: Long,
    @ColumnInfo(name = "status")
    val status: Int,
    @ColumnInfo(name = "integrated_lufs")
    val integratedLufs: Double?,
    @ColumnInfo(name = "gated_blocks")
    val gatedBlocks: Int?,
    @ColumnInfo(name = "analyzer_version")
    val analyzerVersion: Int,
    @ColumnInfo(name = "measured_at")
    val measuredAt: Long
)

/**
 * Album loudness for albums where every song was measured. Recomputed wholesale by each
 * scan run, so rows for albums that no longer qualify disappear. No foreign key, for the
 * same reason as [LoudnessMeasurementEntity].
 */
@Entity(tableName = "loudness_album_measurements")
data class LoudnessAlbumMeasurementEntity(
    @PrimaryKey
    @ColumnInfo(name = "album_id")
    val albumId: Long,
    @ColumnInfo(name = "integrated_lufs")
    val integratedLufs: Double,
    @ColumnInfo(name = "track_count")
    val trackCount: Int,
    @ColumnInfo(name = "computed_at")
    val computedAt: Long
)
