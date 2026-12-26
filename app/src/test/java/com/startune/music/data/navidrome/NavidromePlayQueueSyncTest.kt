package com.startune.music.data.navidrome

import com.google.common.truth.Truth.assertThat
import com.startune.music.data.model.PlaybackQueueItemSnapshot
import com.startune.music.data.model.PlaybackQueueSnapshot
import com.startune.music.data.model.Song
import com.startune.music.data.navidrome.model.NavidromePlayQueue
import com.startune.music.data.navidrome.model.NavidromeSong
import com.startune.music.data.network.navidrome.parsePlayQueue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NavidromePlayQueueSyncTest {

    private fun snapshot(
        uris: List<String>,
        currentIndex: Int = 0,
        positionMs: Long = 0L
    ) = PlaybackQueueSnapshot(
        items = uris.mapIndexed { index, uri ->
            PlaybackQueueItemSnapshot(mediaId = "m$index", uri = uri)
        },
        currentIndex = currentIndex,
        currentPositionMs = positionMs
    )

    @Test
    fun `queue of one account saves with its current entry and position`() {
        val result = navidromePlayQueueSnapshot(
            snapshot(
                listOf(
                    "navidrome://0123456789abcdef/a",
                    "navidrome://0123456789abcdef/b"
                ),
                currentIndex = 1,
                positionMs = 42_000L
            ),
            legacyAccountId = null
        )

        assertThat(result?.accountId).isEqualTo("0123456789abcdef")
        assertThat(result?.songIds).containsExactly("a", "b").inOrder()
        assertThat(result?.currentIndex).isEqualTo(1)
        assertThat(result?.positionMs).isEqualTo(42_000L)
    }

    @Test
    fun `mixed queue with a local song is never saved`() {
        val result = navidromePlayQueueSnapshot(
            snapshot(
                listOf(
                    "navidrome://0123456789abcdef/a",
                    "content://media/external/audio/media/7"
                )
            ),
            legacyAccountId = null
        )

        assertThat(result).isNull()
    }

    @Test
    fun `queue spanning two accounts is never saved`() {
        val result = navidromePlayQueueSnapshot(
            snapshot(
                listOf(
                    "navidrome://0123456789abcdef/a",
                    "navidrome://fedcba9876543210/b"
                )
            ),
            legacyAccountId = null
        )

        assertThat(result).isNull()
    }

    @Test
    fun `legacy queue belongs to the migrated account`() {
        val result = navidromePlayQueueSnapshot(
            snapshot(listOf("navidrome://a", "navidrome://b")),
            legacyAccountId = "0123456789abcdef"
        )

        assertThat(result?.accountId).isEqualTo("0123456789abcdef")
        assertThat(result?.songIds).containsExactly("a", "b").inOrder()
    }

    @Test
    fun `long queue is windowed around the current entry`() {
        val uris = (0 until 20).map { "navidrome://0123456789abcdef/s$it" }
        val result = navidromePlayQueueSnapshot(
            snapshot(uris, currentIndex = 15),
            legacyAccountId = null,
            maxItems = 10
        )

        assertThat(result?.songIds).hasSize(10)
        assertThat(result?.songIds?.get(result.currentIndex)).isEqualTo("s15")
    }

    @Test
    fun `server queue maps library copies first and keeps the position`() {
        val queue = NavidromePlayQueue(
            songs = listOf(
                NavidromeSong(id = "a", title = "A", artist = "X", album = "Al", duration = 1L),
                NavidromeSong(id = "b", title = "B", artist = "X", album = "Al", duration = 1L)
            ),
            currentId = "b",
            positionMs = 5_000L
        )
        val libraryCopy = Song(
            id = "-9",
            title = "B library",
            artist = "X",
            artistId = -1L,
            album = "Al",
            albumId = -1L,
            path = "",
            contentUriString = "navidrome://0123456789abcdef/b",
            albumArtUriString = null,
            duration = 1L,
            genre = null,
            mimeType = null,
            bitrate = null,
            sampleRate = null,
            year = 0,
            trackNumber = 0,
            discNumber = 0,
            dateAdded = 0L,
            isFavorite = false
        )

        val mapped = mapServerPlayQueue(queue, mapOf("b" to libraryCopy), "0123456789abcdef")

        assertThat(mapped?.songs?.map { it.title }).containsExactly("A", "B library").inOrder()
        assertThat(mapped?.startIndex).isEqualTo(1)
        assertThat(mapped?.positionMs).isEqualTo(5_000L)
        assertThat(mapped?.songs?.first()?.contentUriString)
            .isEqualTo("navidrome://0123456789abcdef/a")
    }

    @Test
    fun `play queue response parses entries current and position`() {
        val response = JSONObject(
            """
            {"playQueue": {
              "current": "b",
              "currentIndex": 1,
              "position": 12345,
              "changed": "2026-12-27T04:00:00.000Z",
              "entry": [
                {"id": "a", "title": "A", "artist": "X", "album": "Al", "duration": 10},
                {"id": "b", "title": "B", "artist": "X", "album": "Al", "duration": 20},
                {"id": "", "title": "No id"}
              ]
            }}
            """.trimIndent()
        )

        val queue = parsePlayQueue(response)

        assertThat(queue?.songs?.map { it.id }).containsExactly("a", "b").inOrder()
        assertThat(queue?.resolvedCurrentIndex).isEqualTo(1)
        assertThat(queue?.positionMs).isEqualTo(12_345L)
        assertThat(queue?.changed).isGreaterThan(0L)
        assertThat(parsePlayQueue(JSONObject("{}"))).isNull()
    }

    @Test
    fun `nothing saves before playback starts and repeats are deduped`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        val saved = mutableListOf<NavidromePlayQueueSnapshot>()
        val local = snapshot(
            listOf("navidrome://0123456789abcdef/a"),
            positionMs = 1_000L
        )
        val scheduler = PlayQueueSaveScheduler(
            scope = scope,
            saveScope = scope,
            debounceMs = 100L,
            periodMs = 1_000L,
            capture = { local },
            resolve = { navidromePlayQueueSnapshot(it, legacyAccountId = null) },
            save = { saved += it; true }
        )

        scheduler.requestSave()
        advanceTimeBy(500L)
        runCurrent()
        assertThat(saved).isEmpty()

        scheduler.onPlayingChanged(true)
        advanceTimeBy(500L)
        runCurrent()
        assertThat(saved).hasSize(1)

        // Same queue and a close position: not sent again.
        scheduler.requestSave()
        advanceTimeBy(500L)
        runCurrent()
        assertThat(saved).hasSize(1)
        scheduler.cancel()
    }
}
