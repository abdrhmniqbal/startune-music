package com.startune.music.data.media

import android.os.ParcelFileDescriptor
import com.kyant.taglib.TagLib
import com.startune.music.data.loudness.LoudnessStore
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.pow

/**
 * Reads ReplayGain metadata from audio files and computes volume multipliers.
 *
 * Supports standard tags:
 * - REPLAYGAIN_TRACK_GAIN (e.g. "-6.54 dB")
 * - REPLAYGAIN_ALBUM_GAIN (e.g. "-8.20 dB")
 * - R128_TRACK_GAIN / R128_ALBUM_GAIN (EBU R128, Q7.8 fixed point)
 *
 * Every gain this class returns targets the ReplayGain reference of -18 LUFS, so tag
 * gains and measured gains can be mixed song by song. EBU R128 tags target -23 LUFS
 * instead, so their parsed value gets a +5 dB offset on the way in (see
 * [R128_REFERENCE_OFFSET_DB]). The offset lives only here, at the playback layer: the
 * song info and metadata editor keep showing the value as tagged.
 *
 * The gain is converted to a linear volume multiplier: 10^(gainDb / 20)
 * and clamped to [0.0, 1.0] to avoid clipping.
 *
 * Songs without a track gain tag fall back to the loudness measured by the background scan
 * ([LoudnessStore]) while [useMeasuredLoudness] is on. Tag gains always win.
 */
@Singleton
class ReplayGainManager @Inject constructor(
    private val loudnessStore: LoudnessStore,
) {

    /** Mirrors "Analyze loudness of untagged songs". */
    @Volatile
    var useMeasuredLoudness: Boolean = false

    private val cache = object : LinkedHashMap<String, ReplayGainValues?>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, ReplayGainValues?>) = size > 200
    }

    companion object {
        private const val TAG = "ReplayGainManager"

        private val TRACK_GAIN_KEYS = listOf(
            "REPLAYGAIN_TRACK_GAIN",
            "REPLAYGAIN_TRACK_GAIN_DB",
            "R128_TRACK_GAIN"
        )

        private val ALBUM_GAIN_KEYS = listOf(
            "REPLAYGAIN_ALBUM_GAIN",
            "REPLAYGAIN_ALBUM_GAIN_DB",
            "R128_ALBUM_GAIN"
        )

        const val DEFAULT_PRE_AMP_DB = 0.0f

        /**
         * Offset that retargets an EBU R128 tag gain from its -23 LUFS reference to the
         * -18 LUFS reference ReplayGain tags and measured loudness use:
         * -18 - (-23) = +5 dB. Without it, R128-tagged songs would play 5 dB quieter
         * than ReplayGain-tagged or measured songs of the same loudness.
         */
        internal const val R128_REFERENCE_OFFSET_DB = 5.0f
    }

    data class ReplayGainValues(
        val trackGainDb: Float? = null,
        val albumGainDb: Float? = null
    )

    /**
     * Reads ReplayGain tags from the audio file at the given path.
     * Returns null if the file can't be read or no RG tags are found.
     */
    /**
     * Returns the cached ReplayGain values for the given path without triggering an IO read.
     * Returns null if the file has not been read yet.
     */
    fun getCachedReplayGain(filePath: String): ReplayGainValues? {
        if (filePath.isBlank()) return null
        return withMeasuredFallback(filePath, synchronized(cache) { cache[filePath] })
    }

    fun readReplayGain(filePath: String): ReplayGainValues? {
        if (filePath.isBlank()) return null
        if (useMeasuredLoudness) loudnessStore.load()
        return withMeasuredFallback(filePath, readTagReplayGain(filePath))
    }

    /**
     * Measured loudness fills the gaps tags leave: a track gain tag is returned untouched,
     * otherwise the measured track gain applies, with a tagged album gain still winning over
     * the measured album gain.
     */
    internal fun withMeasuredFallback(filePath: String, tagged: ReplayGainValues?): ReplayGainValues? {
        if (!useMeasuredLoudness || tagged?.trackGainDb != null) return tagged
        val measured = loudnessStore.gainFor(filePath) ?: return tagged
        return ReplayGainValues(
            trackGainDb = measured.trackGainDb,
            albumGainDb = tagged?.albumGainDb ?: measured.albumGainDb,
        )
    }

    private fun readTagReplayGain(filePath: String): ReplayGainValues? {
        synchronized(cache) {
            if (cache.containsKey(filePath)) {
                Timber.tag(TAG).d("Cache hit for ${File(filePath).name}")
                return cache[filePath]
            }
        }

        val file = File(filePath)
        if (!file.exists() || !file.canRead()) return null

        return try {
            readTags(file).also { values ->
                values?.let {
                    Timber.tag(TAG).d("ReplayGain for ${file.name}: track=${it.trackGainDb}dB, album=${it.albumGainDb}dB")
                }
                synchronized(cache) { cache[filePath] = values }
            }
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Failed to read ReplayGain from: $filePath")
            null
        }
    }

    /**
     * Tags only, bypassing the playback cache: how the loudness scan tells untagged songs
     * apart without evicting what playback needs.
     */
    fun readTagReplayGainUncached(file: File): ReplayGainValues? = try {
        readTags(file)
    } catch (e: Exception) {
        Timber.tag(TAG).w(e, "Failed to read ReplayGain from: ${file.path}")
        null
    }

    private fun readTags(file: File): ReplayGainValues? =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            val propertyMap = TagLib.getMetadata(fd.detachFd(), readPictures = false)?.propertyMap
                ?: return null
            val trackGain = extractGainValue(propertyMap, TRACK_GAIN_KEYS)
            val albumGain = extractGainValue(propertyMap, ALBUM_GAIN_KEYS)
            if (trackGain == null && albumGain == null) null
            else ReplayGainValues(trackGainDb = trackGain, albumGainDb = albumGain)
        }

    /**
     * Converts a dB gain value to a linear volume multiplier, clamped to [0, 1].
     * Negative gain values reduce volume (which is the common case for loud tracks).
     * Positive gain values would increase volume but we cap at 1.0 to prevent clipping.
     */
    fun gainDbToVolume(gainDb: Float, preAmpDb: Float = DEFAULT_PRE_AMP_DB): Float {
        val totalGainDb = gainDb + preAmpDb
        val linear = 10f.pow(totalGainDb / 20f)
        return linear.coerceIn(0f, 2f)
    }

    /**
     * Returns the volume multiplier for a track given its ReplayGain values and the selected mode.
     * Falls back to: track -> album -> 1.0 (no adjustment)
     */
    fun getVolumeMultiplier(
        values: ReplayGainValues?,
        useAlbumGain: Boolean = false,
        preAmpDb: Float = DEFAULT_PRE_AMP_DB
    ): Float {
        if (values == null) return 1f

        val gainDb = if (useAlbumGain) {
            values.albumGainDb ?: values.trackGainDb
        } else {
            values.trackGainDb ?: values.albumGainDb
        }

        return if (gainDb != null) {
            gainDbToVolume(gainDb, preAmpDb)
        } else {
            1f
        }
    }

    /**
     * The effective playback gain for the first of [keys] present in [propertyMap], or
     * null when none is. Parsing stays truthful to the tag; an R128 value then gets
     * [R128_REFERENCE_OFFSET_DB] so it targets -18 LUFS like every other gain source.
     * The key decides the reference, the value format only decides the parsing, so an
     * R128 tag written with an explicit "dB" unit is offset too.
     */
    internal fun extractGainValue(propertyMap: Map<String, Array<String>>, keys: List<String>): Float? {
        for (key in keys) {
            val rawValue = propertyMap[key]?.firstOrNull() ?: continue
            val parsed = parseGainString(rawValue, isR128Q78Key = key.startsWith("R128_"))
                ?: return null
            return if (key.startsWith("R128_")) parsed + R128_REFERENCE_OFFSET_DB else parsed
        }
        return null
    }

    /**
     * Parses a ReplayGain string like "-6.54 dB" or "+3.21 dB" into a Float dB value.
     * For EBU R128 tags (`R128_TRACK_GAIN`, `R128_ALBUM_GAIN`), values without an explicit
     * "dB" unit follow the Q7.8 fixed-point specification (1/256 dB).
     */
    internal fun parseGainString(raw: String, isR128Q78Key: Boolean = false): Float? {
        val trimmed = raw.trim()
        val hasExplicitDb = trimmed.contains(Regex("[dD][bB]"))
        val cleaned = trimmed
            .replace(Regex("[dD][bB]"), "")
            .trim()
        val value = cleaned.toFloatOrNull() ?: return null
        return if (isR128Q78Key && !hasExplicitDb) value / 256f else value
    }
}
