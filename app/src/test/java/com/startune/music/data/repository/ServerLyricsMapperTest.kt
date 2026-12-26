package com.startune.music.data.repository

import com.google.common.truth.Truth.assertThat
import com.startune.music.data.network.navidrome.NavidromeResponseParser
import com.startune.music.data.network.navidrome.SubsonicLyricLine
import com.startune.music.data.network.navidrome.SubsonicStructuredLyrics
import com.startune.music.data.network.navidrome.legacyLyricsEntry
import com.startune.music.data.network.navidrome.preferredLyrics
import org.json.JSONObject
import org.junit.jupiter.api.Test

class ServerLyricsMapperTest {

    @Test
    fun `structured synced lyrics map to synced lines with the offset applied`() {
        val entry = SubsonicStructuredLyrics(
            lang = "en",
            synced = true,
            offsetMs = 500L,
            lines = listOf(
                SubsonicLyricLine("First line", startMs = 1_500L),
                SubsonicLyricLine("Second line", startMs = 4_000L)
            )
        )
        val lyrics = entry.toAppLyrics()
        assertThat(lyrics).isNotNull()
        assertThat(lyrics!!.areFromRemote).isTrue()
        assertThat(lyrics.synced!!.map { it.time }).containsExactly(1_000, 3_500).inOrder()
        assertThat(lyrics.synced!!.map { it.line })
            .containsExactly("First line", "Second line").inOrder()
    }

    @Test
    fun `unsynced structured lyrics map to plain lines`() {
        val entry = SubsonicStructuredLyrics(
            lang = null,
            synced = false,
            lines = listOf(
                SubsonicLyricLine("Hello"),
                SubsonicLyricLine("World")
            )
        )
        val lyrics = entry.toAppLyrics()
        assertThat(lyrics).isNotNull()
        assertThat(lyrics!!.plain).containsExactly("Hello", "World").inOrder()
    }

    @Test
    fun `empty structured lyrics show nothing`() {
        val entry = SubsonicStructuredLyrics(lang = null, synced = false, lines = emptyList())
        assertThat(entry.toAppLyrics()).isNull()
        assertThat(legacyLyricsEntry("  ")).isNull()
        assertThat(legacyLyricsEntry("one\ntwo")!!.lines.map { it.value })
            .containsExactly("one", "two").inOrder()
    }

    @Test
    fun `preferred entry is the synced main layer`() {
        val translation = SubsonicStructuredLyrics(
            lang = "id",
            synced = true,
            kind = SubsonicStructuredLyrics.KIND_TRANSLATION,
            lines = listOf(SubsonicLyricLine("Terjemahan", startMs = 0L))
        )
        val plainMain = SubsonicStructuredLyrics(
            lang = "en",
            synced = false,
            lines = listOf(SubsonicLyricLine("Hello"))
        )
        val syncedMain = SubsonicStructuredLyrics(
            lang = "en",
            synced = true,
            lines = listOf(SubsonicLyricLine("Hello", startMs = 0L))
        )
        assertThat(listOf(translation, plainMain, syncedMain).preferredLyrics())
            .isEqualTo(syncedMain)
        assertThat(listOf(translation, plainMain).preferredLyrics()).isEqualTo(plainMain)
        assertThat(emptyList<SubsonicStructuredLyrics>().preferredLyrics()).isNull()
    }

    @Test
    fun `parser reads structured lyrics with cue lines and agents`() {
        val response = JSONObject(
            """
            {
              "lyricsList": {
                "structuredLyrics": [
                  {
                    "lang": "en",
                    "synced": true,
                    "offset": 100,
                    "kind": "main",
                    "line": [
                      {"value": "Hello world", "start": 1100, "end": 2100},
                      {"value": "Again", "start": 3100}
                    ],
                    "agents": [{"id": "a1", "role": "main", "name": "Singer"}],
                    "cueLine": [
                      {
                        "index": 0,
                        "value": "Hello world",
                        "start": 1100,
                        "agentId": "a1",
                        "cue": [
                          {"value": "Hello ", "start": 1100, "end": 1600, "byteStart": 0},
                          {"value": "world", "start": 1600, "end": 2100, "byteStart": 6}
                        ]
                      }
                    ]
                  }
                ]
              }
            }
            """.trimIndent()
        )
        val entries = NavidromeResponseParser.parseLyricsList(response)
        assertThat(entries).hasSize(1)
        val entry = entries.single()
        assertThat(entry.synced).isTrue()
        assertThat(entry.offsetMs).isEqualTo(100L)
        assertThat(entry.lines.map { it.startMs }).containsExactly(1100L, 3100L).inOrder()
        assertThat(entry.agents.single().name).isEqualTo("Singer")
        assertThat(entry.cueLines.single().cues.map { it.value })
            .containsExactly("Hello ", "world").inOrder()

        val lyrics = entry.toAppLyrics()
        assertThat(lyrics).isNotNull()
        val first = lyrics!!.synced!!.first()
        assertThat(first.time).isEqualTo(1_000)
        assertThat(first.words!!.map { it.word }).containsExactly("Hello", "world").inOrder()
        assertThat(first.words!!.map { it.time }).containsExactly(1_000, 1_500).inOrder()
    }

    @Test
    fun `parser tolerates a response without lyrics`() {
        assertThat(NavidromeResponseParser.parseLyricsList(JSONObject("{}"))).isEmpty()
        assertThat(
            NavidromeResponseParser.parseLyricsList(
                JSONObject("""{"lyricsList": {}}""")
            )
        ).isEmpty()
    }
}
