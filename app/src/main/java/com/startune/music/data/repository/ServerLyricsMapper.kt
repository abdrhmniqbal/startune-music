package com.startune.music.data.repository

import com.startune.music.data.model.BackgroundVocals
import com.startune.music.data.model.Lyrics
import com.startune.music.data.model.SyncedLine
import com.startune.music.data.model.SyncedWord
import com.startune.music.data.network.navidrome.SubsonicLyricCueLine
import com.startune.music.data.network.navidrome.SubsonicStructuredLyrics
import com.startune.music.utils.LyricsUtils

/*
 * Lyrics a Navidrome or Subsonic server sends, in the app's form. Synced
 * lines are written as enhanced LRC and read back through
 * LyricsUtils.parseLyrics, and unsynced text is parsed directly, so server
 * lyrics get the same romanization, translation pairing and backing-vocal
 * handling as an embedded tag holding the same text. Adapted from upstream
 * PixelPlayer's server lyrics mapper, Navidrome side only; Jellyfin lyrics
 * keep their existing path.
 */

private const val AGENT_ROLE_BACKGROUND = "bg"

/**
 * One OpenSubsonic `structuredLyrics` entry as app lyrics, or null when it
 * shows nothing. [SubsonicStructuredLyrics.offsetMs] is applied to every
 * line and word; songLyrics v2 cue lines give word timing, `bg` agents
 * become backing vocals and several singers get voice numbers.
 */
internal fun SubsonicStructuredLyrics.toAppLyrics(): Lyrics? {
    if (!synced || lines.all { it.startMs == null }) return plainServerLyrics(text)

    val backgroundAgents = agents.filter { it.role == AGENT_ROLE_BACKGROUND }
        .mapTo(HashSet()) { it.id }
    fun SubsonicLyricCueLine.isBackground(): Boolean =
        agentId?.let(backgroundAgents::contains) == true
    // A voice number only means something when the lines are split between singers.
    val singers = agents.filter { it.role != AGENT_ROLE_BACKGROUND }
    val voices = if (singers.size > 1) {
        singers.withIndex().associate { (index, agent) -> agent.id to index + 1 }
    } else {
        emptyMap()
    }
    val cueLinesByIndex = cueLines.groupBy { it.index }

    var lastStartMs = 0L
    val syncedLines = lines.mapIndexed { index, line ->
        lastStartMs = line.startMs ?: lastStartMs
        val cued = cueLinesByIndex[index].orEmpty()
        val sung = cued.firstOrNull { !it.isBackground() }
        val backing = cued.firstOrNull { it.isBackground() }
        SyncedLine(
            time = shiftedMs(lastStartMs, offsetMs),
            // A line cued only for a background agent is sung only in the background.
            line = if (sung == null && backing != null) "" else line.value,
            words = sung?.let { cueWords(it) },
            voice = sung?.agentId?.let(voices::get),
            background = backing?.let {
                BackgroundVocals(text = it.value.trim(), words = cueWords(it))
            }
        )
    }
    return syncedServerLyrics(syncedLines)
}

/**
 * Word timing from a songLyrics v2 cue line. Cues may be syllables of one
 * word, whole words with trailing spaces, or separate whitespace cues; a
 * cue starts a new word when whitespace comes before it in the line
 * (located by its UTF-8 byte offset) or in the cues around it.
 */
private fun SubsonicStructuredLyrics.cueWords(
    cueLine: SubsonicLyricCueLine
): List<SyncedWord>? {
    val bytes = cueLine.value.encodeToByteArray()
    val words = ArrayList<SyncedWord>(cueLine.cues.size)
    var boundaryPending = false
    for (cue in cueLine.cues) {
        val word = cue.value.trim()
        if (word.isEmpty()) {
            boundaryPending = true
            continue
        }
        val spaceBefore = cue.byteStart
            ?.takeIf { it in 1..bytes.size }
            ?.let { bytes[it - 1].toInt() }
            ?.let { it >= 0 && it.toChar().isWhitespace() } == true
        val startMs = shiftedMs(cue.startMs, offsetMs)
        words += SyncedWord(
            time = startMs,
            word = word,
            startsNewWord = words.isEmpty() || boundaryPending || spaceBefore ||
                cue.value.first().isWhitespace(),
            endTime = cue.endMs?.let { shiftedMs(it, offsetMs) }?.takeIf { it > startMs }
        )
        boundaryPending = cue.value.last().isWhitespace()
    }
    return words.takeIf { it.isNotEmpty() }
}

/** [rawMs] after the lyrics offset; a positive offset shows lyrics sooner. */
private fun shiftedMs(rawMs: Long, offsetMs: Long): Int =
    (rawMs - offsetMs).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

private fun syncedServerLyrics(lines: List<SyncedLine>): Lyrics? =
    LyricsUtils.parseLyrics(LyricsUtils.toEnhancedLrc(lines))
        .copy(areFromRemote = true)
        .takeIf { it.showsText() }

/** Unsynced server text, read like a tag: it may still hold LRC. */
private fun plainServerLyrics(text: String): Lyrics? {
    if (text.isBlank()) return null
    return LyricsUtils.parseLyrics(text)
        .copy(areFromRemote = true)
        .takeIf { it.showsText() }
}

private fun Lyrics.showsText(): Boolean =
    !synced.isNullOrEmpty() || plain.orEmpty().any { it.isNotBlank() }
