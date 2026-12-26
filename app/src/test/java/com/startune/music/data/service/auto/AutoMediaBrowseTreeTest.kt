package com.startune.music.data.service.auto

import android.content.Context
import com.google.common.truth.Truth.assertThat
import com.startune.music.R
import com.startune.music.data.database.EngagementDao
import com.startune.music.data.database.SongEngagementEntity
import com.startune.music.data.model.Album
import com.startune.music.data.model.Artist
import com.startune.music.data.model.Playlist
import com.startune.music.data.model.SortOption
import com.startune.music.data.model.Song
import com.startune.music.data.model.StorageFilter
import com.startune.music.data.preferences.PlaylistPreferencesRepository
import com.startune.music.data.preferences.UserPreferencesRepository
import com.startune.music.data.repository.MusicRepository
import com.startune.music.presentation.viewmodel.DailyMixStateHolder
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class AutoMediaBrowseTreeTest {

    private val localizedLabels = mapOf(
        R.string.app_name to "Startune Music",
        R.string.presentation_batch_g_recently_played_title to "Escuchado recientemente",
        R.string.queue_name_liked_songs to "Canciones que te gustan",
        R.string.presentation_batch_b_daily_mix_title to "Mezcla diaria",
        R.string.library_tab_playlists to "Listas",
        R.string.library_tab_albums to "Álbumes",
        R.string.library_tab_artists to "Artistas",
        R.string.library_tab_songs to "Canciones",
        R.string.tab_library to "Biblioteca",
    )
    private val context = mockk<Context> {
        every { getString(any()) } answers { localizedLabels.getValue(firstArg()) }
    }
    private val musicRepository = mockk<MusicRepository>()
    private val playlistRepository = mockk<PlaylistPreferencesRepository>()
    private val engagementDao = mockk<EngagementDao>()
    private val dailyMixStateHolder = mockk<DailyMixStateHolder> {
        every { dailyMixSongs } returns MutableStateFlow(persistentListOf())
    }
    private val userPreferencesRepository = mockk<UserPreferencesRepository> {
        every { dailyMixSongIdsFlow } returns flowOf(emptyList())
    }
    private val tree = AutoMediaBrowseTree(
        context,
        musicRepository,
        playlistRepository,
        engagementDao,
        dailyMixStateHolder,
        userPreferencesRepository,
    )

    /** Resolving ids returns every song, as when no folder is excluded. */
    private fun resolveAllIds() {
        coEvery { musicRepository.getSongsByIdsOnce(any()) } answers {
            firstArg<Collection<String>>().map { song(it) }
        }
    }

    @Test
    fun `root lists the seven folders with localized titles`() = runTest {
        val children = tree.children(AutoMediaIds.idOf(AutoNode.Root(null)), AutoPage.of(0, Int.MAX_VALUE))!!

        assertThat(children.map { it.mediaId }).containsExactly(
            "auto/recent", "auto/favorites", "auto/daily-mix", "auto/playlists",
            "auto/albums", "auto/artists", "auto/songs"
        ).inOrder()
        assertThat(children.map { it.mediaMetadata.title.toString() }).containsExactly(
            "Escuchado recientemente", "Canciones que te gustan", "Mezcla diaria", "Listas",
            "Álbumes", "Artistas", "Canciones"
        ).inOrder()
        assertThat(children.all { it.mediaMetadata.isBrowsable == true && it.mediaMetadata.isPlayable == false })
            .isTrue()
        assertThat(tree.rootItem(childLimit = null).mediaMetadata.title.toString()).isEqualTo("Startune Music")
    }

    @Test
    fun `a limited root moves the remaining folders into Library`() = runTest {
        val rootId = tree.rootItem(childLimit = 4).mediaId
        val children = tree.children(rootId, AutoPage.of(0, Int.MAX_VALUE))!!

        assertThat(children.map { it.mediaId })
            .containsExactly("auto/recent", "auto/favorites", "auto/daily-mix", "auto/more/3").inOrder()
        assertThat(children.last().mediaMetadata.title.toString()).isEqualTo("Biblioteca")

        val more = tree.children("auto/more/3", AutoPage.of(0, Int.MAX_VALUE))!!
        assertThat(more.map { it.mediaId })
            .containsExactly("auto/playlists", "auto/albums", "auto/artists", "auto/songs").inOrder()
    }

    @Test
    fun `songs folder reads the requested page and tags songs with the folder`() = runTest {
        coEvery { musicRepository.getSongsPage(limit = 2, offset = 4) } returns listOf(song("5"), song("6"))

        val children = tree.children("auto/songs", AutoPage.of(page = 2, pageSize = 2))!!

        assertThat(children.map { it.mediaId }).containsExactly("auto/songs#5", "auto/songs#6").inOrder()
        assertThat(children.all { it.mediaMetadata.isPlayable == true }).isTrue()
    }

    @Test
    fun `unbounded requests for large folders are capped`() = runTest {
        coEvery { musicRepository.getAlbumsPage(limit = AutoPage.MAX_PAGE_SIZE, offset = 0) } returns
            listOf(album(3L, "Abbey Road"))

        val children = tree.children("auto/albums", AutoPage.of(0, Int.MAX_VALUE))!!

        assertThat(children.single().mediaId).isEqualTo("auto/album/3")
        assertThat(children.single().mediaMetadata.isBrowsable).isTrue()
    }

    @Test
    fun `album folder pages its songs`() = runTest {
        every { musicRepository.getSongsForAlbum(7L) } returns flowOf((1..5).map { song("$it", albumId = 7L) })
        resolveAllIds()

        val secondPage = tree.children("auto/album/7", AutoPage.of(page = 1, pageSize = 2))!!
        val pastTheEnd = tree.children("auto/album/7", AutoPage.of(page = 3, pageSize = 2))!!

        assertThat(secondPage.map { it.mediaId }).containsExactly("auto/album/7#3", "auto/album/7#4").inOrder()
        assertThat(pastTheEnd).isEmpty()
    }

    @Test
    fun `recently played keeps play order and skips songs no longer in the library`() = runTest {
        coEvery { engagementDao.getRecentlyPlayedSongs(any()) } returns
            listOf(SongEngagementEntity("9"), SongEngagementEntity("gone"), SongEngagementEntity("4"))
        coEvery { musicRepository.getSongsByIdsOnce(listOf("9", "gone", "4")) } returns listOf(song("4"), song("9"))

        val children = tree.children("auto/recent", AutoPage.of(0, Int.MAX_VALUE))!!

        assertThat(children.map { it.mediaId }).containsExactly("auto/recent#9", "auto/recent#4").inOrder()
    }

    @Test
    fun `songs and unknown ids have no children`() = runTest {
        assertThat(tree.children("auto/album/7#3", AutoPage.of(0, 10))).isNull()
        assertThat(tree.children("auto/nothing", AutoPage.of(0, 10))).isNull()
    }

    @Test
    fun `a browsed song resolves to the same id and its library metadata`() = runTest {
        coEvery { musicRepository.getSongsByIdsOnce(listOf("3")) } returns
            listOf(song("3", title = "Something"))

        val item = tree.item("auto/album/7#3")!!

        assertThat(item.mediaId).isEqualTo("auto/album/7#3")
        assertThat(item.mediaMetadata.title.toString()).isEqualTo("Something")
        assertThat(item.mediaMetadata.isPlayable).isTrue()
    }

    @Test
    fun `search groups songs albums artists and playlists, songs keep their album`() = runTest {
        every { musicRepository.searchSongs("road") } returns flowOf(listOf(song("1", albumId = 3L)))
        every { musicRepository.searchAlbums("road", any()) } returns flowOf(listOf(album(3L, "Abbey Road")))
        every { musicRepository.searchArtists("road") } returns flowOf(listOf(artist(8L, "Road Band")))
        coEvery { musicRepository.searchPlaylists("road") } returns listOf(playlist("p1", "Road trip"))

        val results = tree.search("  road ")

        assertThat(results.map { it.mediaId })
            .containsExactly("auto/album/3#1", "auto/album/3", "auto/artist/8", "auto/playlist/p1").inOrder()
        assertThat(tree.search(" ")).isEmpty()
    }

    @Test
    fun `starting a song in an album queues the album from that song`() = runTest {
        every { musicRepository.getSongsForAlbum(7L) } returns flowOf((1..4).map { song("$it", albumId = 7L) })
        resolveAllIds()

        val queue = tree.queueFor("auto/album/7#3")!!

        assertThat(queue.songs.map { it.id }).containsExactly("1", "2", "3", "4").inOrder()
        assertThat(queue.startIndex).isEqualTo(2)
    }

    @Test
    fun `starting a song from the whole library loads only a window around it`() = runTest {
        val sortedIds = (1L..2_000L).toList()
        coEvery { musicRepository.getSongIdsSorted(SortOption.SongDefaultOrder, StorageFilter.ALL) } returns sortedIds
        coEvery { musicRepository.getSongsByIdsOnce(any()) } answers {
            firstArg<Collection<String>>().map { song(it) }
        }

        val queue = tree.queueFor("auto/songs#1500")!!

        assertThat(queue.songs).hasSize(AutoMediaBrowseTree.MAX_QUEUE_SIZE)
        assertThat(queue.songs[queue.startIndex].id).isEqualTo("1500")
        assertThat(queue.startIndex).isEqualTo(AutoMediaBrowseTree.QUEUE_LEAD_IN)
    }

    @Test
    fun `a song that left its folder still plays on its own`() = runTest {
        every { musicRepository.getSongsForAlbum(7L) } returns flowOf(listOf(song("1", albumId = 7L)))
        resolveAllIds()

        val queue = tree.queueFor("auto/album/7#99")!!

        assertThat(queue.songs.map { it.id }).containsExactly("99")
        assertThat(queue.startIndex).isEqualTo(0)
    }

    @Test
    fun `plain song ids keep the caller's own queue`() = runTest {
        assertThat(tree.queueFor("99")).isNull()
        assertThat(tree.queueFor("auto/albums")).isNull()
    }

    @Test
    fun `voice request naming an artist plays that artist`() = runTest {
        every { musicRepository.searchArtists("Queen") } returns
            flowOf(listOf(artist(1L, "Queens of the Stone Age"), artist(2L, "Queen")))
        every { musicRepository.getSongsForArtist(2L) } returns flowOf(listOf(song("20"), song("21")))
        resolveAllIds()

        val queue = tree.voiceQueue(AutoVoiceRequest(query = "Queen"))!!

        assertThat(queue.songs.map { it.id }).containsExactly("20", "21").inOrder()
        coVerify(exactly = 0) { musicRepository.searchSongs(any()) }
    }

    @Test
    fun `voice request for a song puts the exact title by the requested artist first`() = runTest {
        every { musicRepository.searchSongs("yesterday") } returns flowOf(
            listOf(
                song("1", title = "Yesterday Once More", artist = "Carpenters"),
                song("2", title = "Yesterday", artist = "Cover Band"),
                song("3", title = "Yesterday", artist = "The Beatles"),
            )
        )

        val queue = tree.voiceQueue(
            AutoVoiceRequest(
                query = "yesterday",
                focus = AutoVoiceRequest.Focus.SONG,
                artist = "beatles",
            )
        )!!

        assertThat(queue.songs.map { it.id }).containsExactly("3", "2", "1").inOrder()
        assertThat(queue.startIndex).isEqualTo(0)
    }

    @Test
    fun `an empty voice request plays recently played songs`() = runTest {
        coEvery { engagementDao.getRecentlyPlayedSongs(any()) } returns listOf(SongEngagementEntity("4"))
        coEvery { musicRepository.getSongsByIdsOnce(listOf("4")) } returns listOf(song("4"))

        val queue = tree.voiceQueue(AutoVoiceRequest(query = ""))!!

        assertThat(queue.songs.map { it.id }).containsExactly("4")
    }

    @Test
    fun `a voice request that matches nothing plays nothing`() = runTest {
        every { musicRepository.searchArtists(any()) } returns flowOf(emptyList())
        every { musicRepository.searchAlbums(any(), any()) } returns flowOf(emptyList())
        every { musicRepository.searchSongs(any()) } returns flowOf(emptyList())
        coEvery { musicRepository.searchPlaylists(any()) } returns emptyList()

        assertThat(tree.voiceQueue(AutoVoiceRequest(query = "zzz"))).isNull()
    }

    @Test
    fun `playlist folder keeps playlist order and preserves playlist id on queue`() = runTest {
        coEvery { playlistRepository.getPlaylistsOnce() } returns listOf(playlist("p#1", "Mix", listOf("8", "2")))
        coEvery { musicRepository.getSongsByIdsOnce(listOf("8", "2")) } returns listOf(song("2"), song("8"))

        val playlistId = AutoMediaIds.idOf(AutoNode.Playlist("p#1"))
        val children = tree.children(playlistId, AutoPage.of(0, 50))!!
        val queue = tree.queueFor(children[1].mediaId)!!
        val folderQueue = tree.queueFor(playlistId)!!

        assertThat(children.map { AutoMediaIds.parse(it.mediaId) }).containsExactly(
            AutoNode.Track("8", AutoNode.Playlist("p#1")),
            AutoNode.Track("2", AutoNode.Playlist("p#1")),
        ).inOrder()
        assertThat(queue.songs.map { it.id }).containsExactly("8", "2").inOrder()
        assertThat(queue.startIndex).isEqualTo(1)
        assertThat(queue.playlistId).isEqualTo("p#1")
        assertThat(folderQueue.playlistId).isEqualTo("p#1")
    }

    @Test
    fun `playlist browse slices song ids before querying the repository`() = runTest {
        val allIds = (1..20).map(Int::toString)
        coEvery { playlistRepository.getPlaylistsOnce() } returns listOf(playlist("big", "Big Mix", allIds))
        coEvery { musicRepository.getSongsByIdsOnce(listOf("6", "7", "8", "9", "10")) } returns
            (6..10).map { song(it.toString()) }

        val children = tree.children(AutoMediaIds.idOf(AutoNode.Playlist("big")), AutoPage.of(page = 1, pageSize = 5))!!

        assertThat(children.map { it.mediaId }).containsExactly(
            "auto/playlist/big#6",
            "auto/playlist/big#7",
            "auto/playlist/big#8",
            "auto/playlist/big#9",
            "auto/playlist/big#10",
        ).inOrder()
        coVerify(exactly = 1) { musicRepository.getSongsByIdsOnce(listOf("6", "7", "8", "9", "10")) }
    }

    @Test
    fun `voice request naming a playlist preserves playlist id for EQ and transitions`() = runTest {
        every { musicRepository.searchArtists("Road trip") } returns flowOf(emptyList())
        every { musicRepository.searchAlbums("Road trip", any()) } returns flowOf(emptyList())
        coEvery { musicRepository.searchPlaylists("Road trip") } returns
            listOf(playlist("pl-road", "Road trip", listOf("10", "11")))
        coEvery { musicRepository.getSongsByIdsOnce(listOf("10", "11")) } returns listOf(song("10"), song("11"))

        val queue = tree.voiceQueue(AutoVoiceRequest(query = "Road trip"))!!

        assertThat(queue.playlistId).isEqualTo("pl-road")
        assertThat(queue.songs.map { it.id }).containsExactly("10", "11").inOrder()
    }

    @Test
    fun `excluded folder songs never list or queue from an album`() = runTest {
        every { musicRepository.getSongsForAlbum(7L) } returns
            flowOf(listOf(song("1", albumId = 7L), song("2", albumId = 7L), song("3", albumId = 7L)))
        // getSongsByIdsOnce applies the directory filter; song 2 sits in an excluded folder.
        coEvery { musicRepository.getSongsByIdsOnce(any()) } answers {
            firstArg<Collection<String>>().filter { it != "2" }.map { song(it, albumId = 7L) }
        }

        val children = tree.children("auto/album/7", AutoPage.of(0, Int.MAX_VALUE))!!
        assertThat(children.map { it.mediaId }).containsExactly("auto/album/7#1", "auto/album/7#3").inOrder()

        val queue = tree.queueFor("auto/album/7#3")!!
        assertThat(queue.songs.map { it.id }).containsExactly("1", "3").inOrder()
        assertThat(queue.startIndex).isEqualTo(1)

        // A hand crafted id for the excluded song queues nothing and resolves to no item.
        assertThat(tree.queueFor("auto/album/7#2")).isNull()
        assertThat(tree.item("auto/album/7#2")).isNull()
        assertThat(tree.containsSong("2")).isFalse()
        assertThat(tree.containsSong("3")).isTrue()
    }

    @Test
    fun `excluded folder songs never list or queue from an artist or a voice request`() = runTest {
        every { musicRepository.getSongsForArtist(8L) } returns
            flowOf(listOf(song("1"), song("2"), song("3")))
        coEvery { musicRepository.getSongsByIdsOnce(any()) } answers {
            firstArg<Collection<String>>().filter { it != "2" }.map { song(it) }
        }
        every { musicRepository.searchArtists("Queen") } returns flowOf(listOf(artist(8L, "Queen")))

        val children = tree.children("auto/artist/8", AutoPage.of(0, Int.MAX_VALUE))!!
        assertThat(children.map { it.mediaId }).containsExactly("auto/artist/8#1", "auto/artist/8#3").inOrder()

        val queue = tree.voiceQueue(AutoVoiceRequest(query = "Queen"))!!
        assertThat(queue.songs.map { it.id }).containsExactly("1", "3").inOrder()
    }

    @Test
    fun `an album with only excluded songs does not resolve or queue by voice`() = runTest {
        every { musicRepository.getAlbumById(7L) } returns flowOf(album(7L, "Hidden"))
        every { musicRepository.getSongsForAlbum(7L) } returns flowOf(listOf(song("2", albumId = 7L)))
        coEvery { musicRepository.getSongsByIdsOnce(any()) } returns emptyList()
        every { musicRepository.searchAlbums("Hidden", any()) } returns flowOf(listOf(album(7L, "Hidden")))

        assertThat(tree.item("auto/album/7")).isNull()
        assertThat(tree.children("auto/album/7", AutoPage.of(0, Int.MAX_VALUE))!!).isEmpty()
        assertThat(
            tree.voiceQueue(
                AutoVoiceRequest(query = "Hidden", focus = AutoVoiceRequest.Focus.ALBUM)
            )
        ).isNull()
    }

    @Test
    fun `daily mix lists the shown mix in order and queues from a song or the folder`() = runTest {
        every { dailyMixStateHolder.dailyMixSongs } returns
            MutableStateFlow(persistentListOf(song("8"), song("2"), song("5")))
        coEvery { musicRepository.getSongsByIdsOnce(any()) } answers {
            // Repository order is its own; the mix order must win.
            firstArg<Collection<String>>().reversed().map { song(it) }
        }

        val children = tree.children("auto/daily-mix", AutoPage.of(0, Int.MAX_VALUE))!!
        assertThat(children.map { it.mediaId })
            .containsExactly("auto/daily-mix#8", "auto/daily-mix#2", "auto/daily-mix#5").inOrder()
        assertThat(children.all { it.mediaMetadata.isPlayable == true }).isTrue()

        val queue = tree.queueFor("auto/daily-mix#2")!!
        assertThat(queue.songs.map { it.id }).containsExactly("8", "2", "5").inOrder()
        assertThat(queue.startIndex).isEqualTo(1)

        val folderQueue = tree.queueFor("auto/daily-mix")!!
        assertThat(folderQueue.songs.map { it.id }).containsExactly("8", "2", "5").inOrder()
        assertThat(folderQueue.startIndex).isEqualTo(0)
    }

    @Test
    fun `daily mix falls back to the saved mix before the app has loaded it`() = runTest {
        every { userPreferencesRepository.dailyMixSongIdsFlow } returns flowOf(listOf("8", "2"))
        coEvery { musicRepository.getSongsByIdsOnce(listOf("8", "2")) } returns listOf(song("2"), song("8"))

        val children = tree.children("auto/daily-mix", AutoPage.of(0, Int.MAX_VALUE))!!

        assertThat(children.map { it.mediaId }).containsExactly("auto/daily-mix#8", "auto/daily-mix#2").inOrder()
    }

    @Test
    fun `excluded folder songs never list or queue from the daily mix`() = runTest {
        every { dailyMixStateHolder.dailyMixSongs } returns
            MutableStateFlow(persistentListOf(song("1"), song("2"), song("3")))
        // getSongsByIdsOnce applies the directory filter; song 2 sits in an excluded folder.
        coEvery { musicRepository.getSongsByIdsOnce(any()) } answers {
            firstArg<Collection<String>>().filter { it != "2" }.map { song(it) }
        }

        val children = tree.children("auto/daily-mix", AutoPage.of(0, Int.MAX_VALUE))!!
        assertThat(children.map { it.mediaId }).containsExactly("auto/daily-mix#1", "auto/daily-mix#3").inOrder()

        val queue = tree.queueFor("auto/daily-mix#3")!!
        assertThat(queue.songs.map { it.id }).containsExactly("1", "3").inOrder()
        assertThat(queue.startIndex).isEqualTo(1)

        // A hand crafted id for the excluded song queues nothing and resolves to no item.
        assertThat(tree.queueFor("auto/daily-mix#2")).isNull()
        assertThat(tree.item("auto/daily-mix#2")).isNull()
        assertThat(tree.containsSong("2")).isFalse()
    }

    @Test
    fun `voice and search naming the daily mix find the mix`() = runTest {
        every { dailyMixStateHolder.dailyMixSongs } returns
            MutableStateFlow(persistentListOf(song("8"), song("2")))
        resolveAllIds()
        every { musicRepository.searchArtists(any()) } returns flowOf(emptyList())
        every { musicRepository.searchAlbums(any(), any()) } returns flowOf(emptyList())
        every { musicRepository.searchSongs(any()) } returns flowOf(emptyList())
        coEvery { musicRepository.searchPlaylists(any()) } returns emptyList()

        val english = tree.voiceQueue(AutoVoiceRequest(query = "Daily Mix"))!!
        assertThat(english.songs.map { it.id }).containsExactly("8", "2").inOrder()

        val localized = tree.voiceQueue(
            AutoVoiceRequest(query = "Mezcla diaria", focus = AutoVoiceRequest.Focus.PLAYLIST)
        )!!
        assertThat(localized.songs.map { it.id }).containsExactly("8", "2").inOrder()

        val results = tree.search("daily")
        assertThat(results.map { it.mediaId }).containsExactly("auto/daily-mix")
        assertThat(results.single().mediaMetadata.isBrowsable).isTrue()
    }

    private fun song(
        id: String,
        title: String = "Song $id",
        artist: String = "Artist",
        albumId: Long = 1L,
    ) = Song(
        id = id,
        title = title,
        artist = artist,
        artistId = 1L,
        album = "Album",
        albumId = albumId,
        path = "/music/$id.mp3",
        contentUriString = "content://media/external/audio/media/$id",
        albumArtUriString = null,
        duration = 180_000L,
        mimeType = "audio/mpeg",
        bitrate = null,
        sampleRate = null,
    )

    private fun album(id: Long, title: String) = Album(
        id = id,
        title = title,
        artist = "Artist",
        year = 1969,
        dateAdded = 0L,
        albumArtUriString = null,
        songCount = 10,
    )

    private fun artist(id: Long, name: String) = Artist(id = id, name = name, songCount = 3)

    private fun playlist(id: String, name: String, songIds: List<String> = emptyList()) =
        Playlist(id = id, name = name, songIds = songIds)
}
