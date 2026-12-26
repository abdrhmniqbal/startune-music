package com.startune.music.data.navidrome

import com.google.common.truth.Truth.assertThat
import com.startune.music.data.database.FavoritesDao
import com.startune.music.data.database.FavoritesEntity
import com.startune.music.data.network.navidrome.SubsonicApiException
import com.startune.music.data.network.navidrome.parseStarredSongs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException

class NavidromeFavoriteSyncTest {

    @TempDir
    lateinit var tempDir: File

    private class FakeRemote(
        var starred: Map<String, Long?> = emptyMap(),
        var failPushes: Boolean = false,
        var refusePushes: Boolean = false
    ) : NavidromeFavoriteRemote {
        val pushes = mutableListOf<Pair<List<String>, Boolean>>()

        override suspend fun setFavorite(
            ids: List<String>,
            favorite: Boolean,
            isCurrent: () -> Boolean
        ): NavidromeFavoritePushOutcome {
            pushes += ids to favorite
            return when {
                failPushes -> NavidromeFavoritePushOutcome(
                    retry = ids.toSet(),
                    lastError = IOException("offline")
                )
                refusePushes -> NavidromeFavoritePushOutcome(
                    refused = ids.toSet(),
                    lastError = SubsonicApiException(70, "not found")
                )
                else -> {
                    starred = if (favorite) {
                        starred + ids.associateWith { null }
                    } else {
                        starred - ids.toSet()
                    }
                    NavidromeFavoritePushOutcome(applied = ids.toSet())
                }
            }
        }

        override suspend fun fetchFavorites(
            isCurrent: () -> Boolean
        ): Result<Map<String, Long?>> = Result.success(starred)
    }

    private fun sync(
        remote: FakeRemote,
        favoritesDao: FavoritesDao,
        mappings: Map<String, Long> = mapOf("a" to -1L, "b" to -2L, "c" to -3L),
        accountId: String = "0123456789abcdef"
    ) = NavidromeFavoriteSync(
        accountId = accountId,
        remote = remote,
        store = NavidromeFavoriteSyncStore(tempDir),
        favoritesDao = favoritesDao,
        loadMappings = { mappings },
        isCurrentAccount = { true }
    )

    @Test
    fun `first link merges local likes and server stars without removing either`() {
        val diff = computeNavidromeFavoriteSyncDiff(
            knownIds = setOf("a", "b", "c", "d"),
            localFavorites = setOf("a", "b"),
            remoteFavorites = setOf("b", "c", "outside-library"),
            baseline = null
        )

        assertThat(diff.addLocally).containsExactly("c")
        assertThat(diff.removeLocally).isEmpty()
        assertThat(diff.addRemotely).containsExactly("a")
        assertThat(diff.removeRemotely).isEmpty()
        assertThat(diff.resultingFavorites).containsExactly("a", "b", "c")
    }

    @Test
    fun `later syncs propagate additions and removals both ways`() {
        val diff = computeNavidromeFavoriteSyncDiff(
            knownIds = setOf("keep", "rem-add", "rem-del", "loc-add", "loc-del"),
            localFavorites = setOf("keep", "rem-del", "loc-add"),
            remoteFavorites = setOf("keep", "rem-add", "loc-del"),
            baseline = setOf("keep", "rem-del", "loc-del")
        )

        assertThat(diff.addLocally).containsExactly("rem-add")
        assertThat(diff.removeLocally).containsExactly("rem-del")
        assertThat(diff.addRemotely).containsExactly("loc-add")
        assertThat(diff.removeRemotely).containsExactly("loc-del")
        assertThat(diff.resultingFavorites).containsExactly("keep", "rem-add", "loc-add")
    }

    @Test
    fun `protected pending ids keep their local state`() {
        val diff = computeNavidromeFavoriteSyncDiff(
            knownIds = setOf("offline-add", "normal-del"),
            localFavorites = setOf("offline-add", "normal-del"),
            remoteFavorites = emptySet(),
            baseline = setOf("offline-add", "normal-del"),
            protectedPendingIds = setOf("offline-add")
        )

        assertThat(diff.removeLocally).containsExactly("normal-del")
        assertThat(diff.resultingFavorites).containsExactly("offline-add")
    }

    @Test
    fun `sync pulls stars, pushes likes, and stores the baseline per account`() = runTest {
        val favoritesDao = mockk<FavoritesDao>()
        coEvery { favoritesDao.getFavoriteSongIdsOnce() } returns listOf(-1L)
        coEvery { favoritesDao.applyFavoriteChanges(any(), any()) } returns Unit
        val remote = FakeRemote(starred = mapOf("b" to 123L))

        val result = sync(remote, favoritesDao).sync()

        assertThat(result.isSuccess).isTrue()
        coVerify {
            favoritesDao.applyFavoriteChanges(
                match { adds -> adds.map { it.songId } == listOf(-2L) && adds.first().timestamp == 123L },
                emptyList()
            )
        }
        assertThat(remote.pushes).containsExactly(listOf("a") to true)
        val state = NavidromeFavoriteSyncStore(tempDir).load("0123456789abcdef")
        assertThat(state.baseline).containsExactly("a", "b")
        // Another account has its own empty state.
        assertThat(NavidromeFavoriteSyncStore(tempDir).load("fedcba9876543210").baseline).isNull()
    }

    @Test
    fun `failed push queues the toggle and the next sync flushes it`() = runTest {
        val favoritesDao = mockk<FavoritesDao>()
        coEvery { favoritesDao.getFavoriteSongIdsOnce() } returns listOf(-1L)
        coEvery { favoritesDao.applyFavoriteChanges(any(), any()) } returns Unit
        val remote = FakeRemote(failPushes = true)
        val engine = sync(remote, favoritesDao)

        engine.pushChange("a", isFavorite = true)

        var state = NavidromeFavoriteSyncStore(tempDir).load("0123456789abcdef")
        assertThat(state.pendingAdds).containsExactly("a")

        remote.failPushes = false
        val result = engine.sync()

        assertThat(result.isSuccess).isTrue()
        state = NavidromeFavoriteSyncStore(tempDir).load("0123456789abcdef")
        assertThat(state.pendingAdds).isEmpty()
        assertThat(state.baseline).containsExactly("a")
    }

    @Test
    fun `refused push is dropped instead of queued`() = runTest {
        val favoritesDao = mockk<FavoritesDao>()
        val remote = FakeRemote(refusePushes = true)

        sync(remote, favoritesDao).pushChange("a", isFavorite = true)

        val state = NavidromeFavoriteSyncStore(tempDir).load("0123456789abcdef")
        assertThat(state.pendingAdds).isEmpty()
    }

    @Test
    fun `sync with no mapped songs sets no baseline`() = runTest {
        val favoritesDao = mockk<FavoritesDao>()
        val remote = FakeRemote(starred = mapOf("b" to null))

        val result = sync(remote, favoritesDao, mappings = emptyMap()).sync()

        assertThat(result.isSuccess).isTrue()
        assertThat(NavidromeFavoriteSyncStore(tempDir).load("0123456789abcdef").baseline).isNull()
        coVerify(exactly = 0) { favoritesDao.applyFavoriteChanges(any(), any()) }
    }

    @Test
    fun `store round trips and clears only its account`() {
        val store = NavidromeFavoriteSyncStore(tempDir)
        store.save(
            "0123456789abcdef",
            NavidromeFavoriteSyncState(
                baseline = setOf("a"),
                pendingAdds = setOf("b"),
                pendingRemoves = setOf("c")
            )
        )
        store.save("fedcba9876543210", NavidromeFavoriteSyncState(baseline = setOf("x")))

        assertThat(store.load("0123456789abcdef").pendingRemoves).containsExactly("c")
        store.clear("0123456789abcdef")
        assertThat(store.load("0123456789abcdef").baseline).isNull()
        assertThat(store.load("fedcba9876543210").baseline).containsExactly("x")
    }

    @Test
    fun `starred songs parse ids and starred times and ignore albums`() {
        val response = JSONObject(
            """
            {"starred2": {
              "song": [
                {"id": "s1", "starred": "2026-12-27T04:00:00.000Z"},
                {"id": "s2"},
                {"id": ""}
              ],
              "album": [{"id": "al1"}],
              "artist": [{"id": "ar1"}]
            }}
            """.trimIndent()
        )

        val starred = parseStarredSongs(response)

        assertThat(starred.keys).containsExactly("s1", "s2")
        assertThat(starred["s1"]).isGreaterThan(0L)
        assertThat(starred["s2"]).isNull()
    }

    @Test
    fun `only request errors are final, auth and network failures retry`() {
        assertThat(isRetryableFavoriteFailure(IOException("offline"))).isTrue()
        assertThat(isRetryableFavoriteFailure(SubsonicApiException(40, "wrong credentials"))).isTrue()
        assertThat(isRetryableFavoriteFailure(SubsonicApiException(70, "not found"))).isFalse()
    }

    @Test
    fun `favourite entity timestamps come from the server star`() = runTest {
        val favoritesDao = mockk<FavoritesDao>()
        coEvery { favoritesDao.getFavoriteSongIdsOnce() } returns emptyList()
        var applied: List<FavoritesEntity> = emptyList()
        coEvery { favoritesDao.applyFavoriteChanges(any(), any()) } answers {
            applied = firstArg()
        }
        val remote = FakeRemote(starred = mapOf("c" to 999L))

        sync(remote, favoritesDao).sync()

        assertThat(applied.map { it.songId to it.timestamp }).containsExactly(-3L to 999L)
    }
}
