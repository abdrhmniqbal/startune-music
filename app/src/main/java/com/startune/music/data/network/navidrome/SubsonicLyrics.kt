package com.startune.music.data.network.navidrome

/**
 * One `structuredLyrics` entry from `getLyricsBySongId` (OpenSubsonic
 * `songLyrics`). Adapted from upstream PixelPlayer.
 *
 * Timestamps are raw server values; apply [offsetMs] with [displayTimeMs].
 *
 * @property lang Language as sent; `xxx` and `und` mean unknown.
 * @property kind `main`, `translation` or `pronunciation` (songLyrics v2
 *   with `enhanced=true`); null means `main`.
 * @property offsetMs Positive means lyrics appear sooner.
 * @property cueLines Word and syllable timing (songLyrics v2, synced entries only).
 */
data class SubsonicStructuredLyrics(
    val lang: String?,
    val synced: Boolean,
    val lines: List<SubsonicLyricLine>,
    val offsetMs: Long = 0L,
    val kind: String? = null,
    val displayArtist: String? = null,
    val displayTitle: String? = null,
    val agents: List<SubsonicLyricAgent> = emptyList(),
    val cueLines: List<SubsonicLyricCueLine> = emptyList()
) {
    val isMain: Boolean
        get() = kind == null || kind == KIND_MAIN

    /** The entry's lines as plain text, one per line. */
    val text: String
        get() = lines.joinToString("\n") { it.value }

    /** When a raw server timestamp should be shown, after applying [offsetMs]. */
    fun displayTimeMs(rawMs: Long): Long = rawMs - offsetMs

    companion object {
        const val KIND_MAIN = "main"
        const val KIND_TRANSLATION = "translation"
        const val KIND_PRONUNCIATION = "pronunciation"
    }
}

/** A lyric line. [startMs] is null for unsynced lyrics. */
data class SubsonicLyricLine(
    val value: String,
    val startMs: Long? = null,
    val endMs: Long? = null
)

/** songLyrics v2 `cueLine`: word timing for the line at [index]. */
data class SubsonicLyricCueLine(
    val index: Int,
    val value: String,
    val startMs: Long? = null,
    val endMs: Long? = null,
    val agentId: String? = null,
    val cues: List<SubsonicLyricCue> = emptyList()
)

/** One timed word or syllable. [byteStart] indexes into the UTF-8 bytes of the cue line. */
data class SubsonicLyricCue(
    val value: String,
    val startMs: Long,
    val endMs: Long? = null,
    val byteStart: Int? = null,
    val byteEnd: Int? = null
)

/** songLyrics v2 vocal agent (`role`: main, voice, bg, group). */
data class SubsonicLyricAgent(
    val id: String,
    val role: String? = null,
    val name: String? = null
)

/**
 * The entry to show by default: a `main` layer, synced before unsynced,
 * ignoring empty entries.
 */
fun List<SubsonicStructuredLyrics>.preferredLyrics(): SubsonicStructuredLyrics? {
    val main = filter { it.isMain && it.lines.isNotEmpty() }
    return main.firstOrNull { it.synced } ?: main.firstOrNull()
}
