package com.startune.music.data.service.auto

import android.content.Context
import android.os.Bundle
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.annotation.StringRes
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaConstants
import com.startune.music.R
import com.startune.music.data.database.EngagementDao
import com.startune.music.data.model.Album
import com.startune.music.data.model.Artist
import com.startune.music.data.model.Playlist
import com.startune.music.data.model.Song
import com.startune.music.data.model.SortOption
import com.startune.music.data.model.StorageFilter
import com.startune.music.data.preferences.PlaylistPreferencesRepository
import com.startune.music.data.preferences.UserPreferencesRepository
import com.startune.music.data.repository.MusicRepository
import com.startune.music.presentation.viewmodel.DailyMixStateHolder
import com.startune.music.utils.MediaItemBuilder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** Offset and size of one requested page. Unbounded requests are capped at [MAX_PAGE_SIZE]. */
internal data class AutoPage(val offset: Int, val limit: Int) {

    fun <T> slice(items: List<T>): List<T> {
        if (offset >= items.size) return emptyList()
        val end = (offset.toLong() + limit).coerceAtMost(items.size.toLong()).toInt()
        return items.subList(offset, end)
    }

    companion object {
        /**
         * Legacy browsers such as Android Auto ask for whole folders at once. Larger lists cost
         * a long binder transfer and the car cannot show them while driving anyway.
         */
        const val MAX_PAGE_SIZE = 200

        fun of(page: Int, pageSize: Int): AutoPage {
            val size = if (pageSize > 0) pageSize else MAX_PAGE_SIZE
            val offset = (page.coerceAtLeast(0).toLong() * size)
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt()
            return AutoPage(offset = offset, limit = size.coerceAtMost(MAX_PAGE_SIZE))
        }
    }
}

/** Songs to queue, the one to start from, and the playlist they belong to (if any). */
internal data class AutoQueue(
    val songs: List<Song>,
    val startIndex: Int,
    val playlistId: String? = null,
)

/**
 * The part of a list queued when a song starts from a large folder: at most [maxSize] items,
 * starting up to [leadIn] items before [index] so Previous still works.
 */
internal fun autoQueueWindow(
    size: Int,
    index: Int,
    maxSize: Int = AutoMediaBrowseTree.MAX_QUEUE_SIZE,
    leadIn: Int = AutoMediaBrowseTree.QUEUE_LEAD_IN,
): IntRange {
    if (size <= 0) return IntRange.EMPTY
    val safeIndex = index.coerceIn(0, size - 1)
    val start = (safeIndex - leadIn).coerceIn(0, (size - maxSize).coerceAtLeast(0))
    return start until (start + maxSize).coerceAtMost(size)
}

/** A "play …" voice request, from the search query and the structured MediaStore extras. */
internal data class AutoVoiceRequest(
    val query: String,
    val focus: Focus = Focus.ANY,
    val artist: String? = null,
    val album: String? = null,
    val title: String? = null,
    val playlist: String? = null,
) {
    enum class Focus { ANY, SONG, ALBUM, ARTIST, PLAYLIST }

    companion object {
        fun from(query: String, extras: Bundle?): AutoVoiceRequest {
            val focus = when (extras?.getString(MediaStore.EXTRA_MEDIA_FOCUS)) {
                MediaStore.Audio.Media.ENTRY_CONTENT_TYPE -> Focus.SONG
                MediaStore.Audio.Albums.ENTRY_CONTENT_TYPE -> Focus.ALBUM
                MediaStore.Audio.Artists.ENTRY_CONTENT_TYPE -> Focus.ARTIST
                MediaStore.Audio.Playlists.ENTRY_CONTENT_TYPE -> Focus.PLAYLIST
                else -> Focus.ANY
            }
            return AutoVoiceRequest(
                query = query,
                focus = focus,
                artist = extras?.getString(MediaStore.EXTRA_MEDIA_ARTIST)?.takeIf { it.isNotBlank() },
                album = extras?.getString(MediaStore.EXTRA_MEDIA_ALBUM)?.takeIf { it.isNotBlank() },
                title = extras?.getString(MediaStore.EXTRA_MEDIA_TITLE)?.takeIf { it.isNotBlank() },
                playlist = extras?.getString(MediaStore.EXTRA_MEDIA_PLAYLIST)?.takeIf { it.isNotBlank() },
            )
        }
    }
}

/**
 * The media library browsed from Android Auto and other media browsers: Recently played,
 * Liked songs, Daily Mix, Playlists, Albums, Artists and Songs. Local and Navidrome/Jellyfin songs are
 * listed alike; cloud songs play through the engine's usual stream resolution. Songs in
 * excluded folders never list or queue: album and artist song lists are re-resolved through
 * [MusicRepository.getSongsByIdsOnce], the call that applies the directory filter.
 */
@OptIn(UnstableApi::class)
@Singleton
class AutoMediaBrowseTree @Inject constructor(
    @ApplicationContext private val context: Context,
    private val musicRepository: MusicRepository,
    private val playlistPreferencesRepository: PlaylistPreferencesRepository,
    private val engagementDao: EngagementDao,
    private val dailyMixStateHolder: DailyMixStateHolder,
    private val userPreferencesRepository: UserPreferencesRepository,
) {

    internal fun rootItem(childLimit: Int?): MediaItem = folderItem(
        node = AutoNode.Root(childLimit),
        title = context.getString(R.string.app_name),
        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
    )

    /** Children of [parentId], or null when it is not a folder of this tree. */
    internal suspend fun children(parentId: String, page: AutoPage): List<MediaItem>? {
        return when (val node = AutoMediaIds.parse(parentId)) {
            is AutoNode.Root -> page.slice(rootChildren(node.childLimit))
            is AutoNode.More -> page.slice(AutoCategory.entries.drop(node.fromIndex).map(::categoryItem))
            is AutoNode.Category -> categoryChildren(node, page)
            is AutoNode.Album, is AutoNode.Artist ->
                page.slice(songsIn(node)).map { songItem(it, parent = node) }
            is AutoNode.Playlist -> {
                val playlist = findPlaylist(node.playlistId) ?: return emptyList()
                songsByIds(page.slice(playlist.songIds)).map { songItem(it, parent = node) }
            }
            is AutoNode.Track, null -> null
        }
    }

    internal suspend fun item(mediaId: String): MediaItem? {
        return when (val node = AutoMediaIds.parse(mediaId)) {
            is AutoNode.Root -> rootItem(node.childLimit)
            is AutoNode.More -> moreItem(node)
            is AutoNode.Category -> categoryItem(node.category)
            // An album or artist whose songs are all in excluded folders does not exist here.
            is AutoNode.Album -> musicRepository.getAlbumById(node.albumId).first()
                ?.takeIf { songsIn(node).isNotEmpty() }?.let(::albumItem)
            is AutoNode.Artist -> musicRepository.getArtistById(node.artistId).first()
                ?.takeIf { songsIn(node).isNotEmpty() }?.let(::artistItem)
            is AutoNode.Playlist -> findPlaylist(node.playlistId)?.let(::playlistItem)
            is AutoNode.Track -> songsByIds(listOf(node.songId)).firstOrNull()
                ?.let { songItem(it, parent = node.parent) }
            null -> null
        }
    }

    /** Whether [songId] may list or queue from the tree; excluded folder songs may not. */
    internal suspend fun containsSong(songId: String): Boolean =
        songsByIds(listOf(songId)).isNotEmpty()

    /** Songs, albums, artists and playlists matching [query], each group under its own title. */
    internal suspend fun search(query: String): List<MediaItem> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()

        val songs = musicRepository.searchSongs(trimmed).first().take(MAX_SEARCH_SONGS)
        val albums = musicRepository.searchAlbums(trimmed).first().take(MAX_SEARCH_GROUP)
        val artists = musicRepository.searchArtists(trimmed).first().take(MAX_SEARCH_GROUP)
        val playlists = musicRepository.searchPlaylists(trimmed).take(MAX_SEARCH_GROUP)

        val songsTitle = label(AutoCategory.SONGS)
        val albumsTitle = label(AutoCategory.ALBUMS)
        val artistsTitle = label(AutoCategory.ARTISTS)
        val playlistsTitle = label(AutoCategory.PLAYLISTS)
        return buildList(songs.size + albums.size + artists.size + playlists.size + 1) {
            // A song found by search plays on with the rest of its album.
            songs.forEach { add(songItem(it, AutoNode.Album(it.albumId), groupTitle = songsTitle)) }
            albums.forEach { add(albumItem(it, groupTitle = albumsTitle)) }
            artists.forEach { add(artistItem(it, groupTitle = artistsTitle)) }
            playlists.forEach { add(playlistItem(it, groupTitle = playlistsTitle)) }
            if (isDailyMixSearch(trimmed)) {
                add(categoryItem(AutoCategory.DAILY_MIX, groupTitle = playlistsTitle))
            }
        }
    }

    /**
     * Queue for a browse id: a song in a folder queues that folder from the song, a folder
     * queues itself from the start. Plain song ids return null and keep the caller's queue.
     */
    internal suspend fun queueFor(mediaId: String): AutoQueue? {
        return when (val node = AutoMediaIds.parse(mediaId)) {
            is AutoNode.Track -> node.parent?.let { folderQueue(it, songId = node.songId) }
            is AutoNode.Category -> node.takeIf { it.category.holdsSongs }?.let { folderQueue(it, songId = null) }
            is AutoNode.Album, is AutoNode.Artist, is AutoNode.Playlist -> folderQueue(node, songId = null)
            is AutoNode.Root, is AutoNode.More, null -> null
        }
    }

    /**
     * Queue for a voice request. An unstructured query prefers an artist, album or playlist
     * named exactly like it, then matching songs, then the closest artist, album or playlist.
     * An empty query plays recently played songs, or the library when nothing was played yet.
     */
    internal suspend fun voiceQueue(request: AutoVoiceRequest): AutoQueue? {
        val query = request.query.trim()
        return when (request.focus) {
            AutoVoiceRequest.Focus.ARTIST -> artistQueue(request.artist ?: query, exact = false)
            AutoVoiceRequest.Focus.ALBUM -> albumQueue(request.album ?: query, exact = false)
            AutoVoiceRequest.Focus.PLAYLIST -> playlistQueue(request.playlist ?: query, exact = false)
                ?: dailyMixQueue(request.playlist ?: query)
            AutoVoiceRequest.Focus.SONG -> songQueue(request.title ?: query, request.artist)
            AutoVoiceRequest.Focus.ANY -> if (query.isEmpty()) {
                queueOf(recentSongs(), startIndex = 0)
                    ?: queueOf(musicRepository.getSongsPage(limit = MAX_QUEUE_SIZE, offset = 0), startIndex = 0)
            } else {
                artistQueue(query, exact = true)
                    ?: albumQueue(query, exact = true)
                    ?: playlistQueue(query, exact = true)
                    ?: dailyMixQueue(query)
                    ?: songQueue(query, artist = null)
                    ?: artistQueue(query, exact = false)
                    ?: albumQueue(query, exact = false)
                    ?: playlistQueue(query, exact = false)
            }
        }
    }

    // --- Folders ---

    private fun rootChildren(childLimit: Int?): List<MediaItem> {
        val categories = AutoCategory.entries
        if (childLimit == null || childLimit >= categories.size) return categories.map(::categoryItem)
        // Browsers that show only a few root folders (Android Auto tabs) get the rest in Library.
        val shown = (childLimit - 1).coerceAtLeast(0)
        return categories.take(shown).map(::categoryItem) + moreItem(AutoNode.More(shown))
    }

    private suspend fun categoryChildren(node: AutoNode.Category, page: AutoPage): List<MediaItem> {
        return when (node.category) {
            AutoCategory.RECENT -> page.slice(recentSongs()).map { songItem(it, parent = node) }
            AutoCategory.FAVORITES -> musicRepository
                .getFavoriteSongsPage(limit = page.limit, offset = page.offset)
                .map { songItem(it, parent = node) }
            AutoCategory.DAILY_MIX -> page.slice(dailyMixSongs()).map { songItem(it, parent = node) }
            AutoCategory.PLAYLISTS -> page.slice(playlistPreferencesRepository.getPlaylistsOnce())
                .map(::playlistItem)
            AutoCategory.ALBUMS -> musicRepository
                .getAlbumsPage(limit = page.limit, offset = page.offset)
                .map(::albumItem)
            AutoCategory.ARTISTS -> musicRepository
                .getArtistsPage(limit = page.limit, offset = page.offset)
                .map(::artistItem)
            AutoCategory.SONGS -> musicRepository
                .getSongsPage(limit = page.limit, offset = page.offset)
                .map { songItem(it, parent = node) }
        }
    }

    private suspend fun songsIn(folder: AutoNode): List<Song> = when (folder) {
        // getSongsForAlbum and getSongsForArtist ignore excluded folders, so their song
        // lists are re-resolved through getSongsByIdsOnce, which applies the filter.
        is AutoNode.Album -> filteredSongs(musicRepository.getSongsForAlbum(folder.albumId).first())
        is AutoNode.Artist -> filteredSongs(musicRepository.getSongsForArtist(folder.artistId).first())
        is AutoNode.Playlist -> findPlaylist(folder.playlistId)?.let { songsByIds(it.songIds) }.orEmpty()
        is AutoNode.Category -> when (folder.category) {
            AutoCategory.RECENT -> recentSongs()
            AutoCategory.DAILY_MIX -> dailyMixSongs()
            else -> emptyList()
        }
        else -> emptyList()
    }

    /** [songs] without the ones in excluded folders, order kept. */
    private suspend fun filteredSongs(songs: List<Song>): List<Song> =
        songsByIds(songs.map { it.id })

    private suspend fun recentSongs(): List<Song> {
        val ids = engagementDao.getRecentlyPlayedSongs(MAX_RECENT_SONGS).map { it.songId }
        return songsByIds(ids)
    }

    /**
     * Today's Daily Mix in mix order. The shown mix wins while the app has one, so songs
     * removed from it or a replacement applied for today hold in the car too; before the
     * app has loaded it (a cold start from Android Auto) the saved mix ids stand in.
     * Either way the ids are re-resolved through [songsByIds], so songs in excluded
     * folders never list or queue, exactly like the rest of the tree.
     */
    private suspend fun dailyMixSongs(): List<Song> {
        val shownIds = dailyMixStateHolder.dailyMixSongs.value.map { it.id }
        val ids = shownIds.ifEmpty { userPreferencesRepository.dailyMixSongIdsFlow.first() }
        return songsByIds(ids)
    }

    private suspend fun findPlaylist(playlistId: String): Playlist? =
        playlistPreferencesRepository.getPlaylistsOnce().firstOrNull { it.id == playlistId }

    /** Songs for [ids] in the order of [ids]; ids missing from the library are skipped. */
    private suspend fun songsByIds(ids: List<String>): List<Song> {
        if (ids.isEmpty()) return emptyList()
        val byId = musicRepository.getSongsByIdsOnce(ids).associateBy { it.id }
        return ids.mapNotNull(byId::get)
    }

    // --- Queues ---

    private suspend fun folderQueue(folder: AutoNode, songId: String?): AutoQueue? {
        if (folder is AutoNode.Category &&
            (folder.category == AutoCategory.SONGS || folder.category == AutoCategory.FAVORITES)
        ) {
            val sortedIds = when (folder.category) {
                AutoCategory.SONGS ->
                    musicRepository.getSongIdsSorted(SortOption.SongDefaultOrder, StorageFilter.ALL)
                else ->
                    musicRepository.getFavoriteSongIdsSorted(SortOption.LikedSongTitleAZ, StorageFilter.ALL)
            }
            return sortedIdsQueue(sortedIds.map(Long::toString), songId) ?: songId?.let { singleSongQueue(it) }
        }
        val playlistId = (folder as? AutoNode.Playlist)?.playlistId
        val songs = songsIn(folder)
        val index = songId?.let { id -> songs.indexOfFirst { it.id == id } } ?: 0
        if (index < 0) return songId?.let { singleSongQueue(it) }
        return queueOf(songs, index, playlistId = playlistId)
    }

    /** Loads only the window around [songId] so a large library never becomes one huge queue. */
    private suspend fun sortedIdsQueue(sortedIds: List<String>, songId: String?): AutoQueue? {
        val index = songId?.let(sortedIds::indexOf) ?: 0
        if (index < 0) return null
        val window = autoQueueWindow(sortedIds.size, index)
        if (window.isEmpty()) return null
        val songs = songsByIds(sortedIds.subList(window.first, window.last + 1))
        val startIndex = songId?.let { id -> songs.indexOfFirst { it.id == id } } ?: 0
        if (startIndex < 0) return null
        return AutoQueue(songs, startIndex)
    }

    private suspend fun singleSongQueue(songId: String): AutoQueue? =
        queueOf(songsByIds(listOf(songId)), startIndex = 0)

    private fun queueOf(songs: List<Song>, startIndex: Int, playlistId: String? = null): AutoQueue? {
        if (songs.isEmpty()) return null
        val window = autoQueueWindow(songs.size, startIndex)
        return AutoQueue(
            songs = songs.subList(window.first, window.last + 1),
            startIndex = startIndex - window.first,
            playlistId = playlistId,
        )
    }

    /** Queue for a voice request naming the Daily Mix, in the app language or English. */
    private suspend fun dailyMixQueue(name: String): AutoQueue? {
        if (!isDailyMixName(name)) return null
        return queueOf(dailyMixSongs(), startIndex = 0)
    }

    private fun isDailyMixName(name: String): Boolean {
        val trimmed = name.trim()
        return trimmed.equals(label(AutoCategory.DAILY_MIX), ignoreCase = true) ||
            trimmed.equals(DAILY_MIX_ENGLISH_NAME, ignoreCase = true) ||
            trimmed.equals("my $DAILY_MIX_ENGLISH_NAME", ignoreCase = true)
    }

    private fun isDailyMixSearch(query: String): Boolean =
        label(AutoCategory.DAILY_MIX).contains(query, ignoreCase = true) ||
            DAILY_MIX_ENGLISH_NAME.contains(query, ignoreCase = true)

    private suspend fun artistQueue(name: String, exact: Boolean): AutoQueue? {
        val artist = pickByName(musicRepository.searchArtists(name.trim()).first(), name, exact) { it.name }
            ?: return null
        return queueOf(songsIn(AutoNode.Artist(artist.id)), startIndex = 0)
    }

    private suspend fun albumQueue(name: String, exact: Boolean): AutoQueue? {
        val album = pickByName(musicRepository.searchAlbums(name.trim()).first(), name, exact) { it.title }
            ?: return null
        return queueOf(songsIn(AutoNode.Album(album.id)), startIndex = 0)
    }

    private suspend fun playlistQueue(name: String, exact: Boolean): AutoQueue? {
        val playlist = pickByName(musicRepository.searchPlaylists(name.trim()), name, exact) { it.name }
            ?: return null
        return queueOf(songsByIds(playlist.songIds), startIndex = 0, playlistId = playlist.id)
    }

    /** Matching songs, the exact title and requested artist first. */
    private suspend fun songQueue(title: String, artist: String?): AutoQueue? {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty()) return null
        val results = musicRepository.searchSongs(trimmedTitle).first()
        val ranked = results.sortedByDescending { song ->
            var score = 0
            if (song.title.equals(trimmedTitle, ignoreCase = true)) score += 2
            if (!artist.isNullOrBlank() && song.displayArtist.contains(artist, ignoreCase = true)) score += 1
            score
        }
        return queueOf(ranked, startIndex = 0)
    }

    private fun <T> pickByName(candidates: List<T>, name: String, exact: Boolean, nameOf: (T) -> String): T? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        return candidates.firstOrNull { nameOf(it).equals(trimmed, ignoreCase = true) }
            ?: if (exact) null else candidates.firstOrNull()
    }

    // --- MediaItems ---

    private fun label(category: AutoCategory): String = context.getString(labelRes(category))

    @StringRes
    private fun labelRes(category: AutoCategory): Int = when (category) {
        AutoCategory.RECENT -> R.string.presentation_batch_g_recently_played_title
        AutoCategory.FAVORITES -> R.string.queue_name_liked_songs
        AutoCategory.DAILY_MIX -> R.string.presentation_batch_b_daily_mix_title
        AutoCategory.PLAYLISTS -> R.string.library_tab_playlists
        AutoCategory.ALBUMS -> R.string.library_tab_albums
        AutoCategory.ARTISTS -> R.string.library_tab_artists
        AutoCategory.SONGS -> R.string.library_tab_songs
    }

    private fun categoryItem(category: AutoCategory, groupTitle: String? = null): MediaItem {
        val mediaType = when (category) {
            AutoCategory.PLAYLISTS, AutoCategory.DAILY_MIX -> MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS
            AutoCategory.ALBUMS -> MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS
            AutoCategory.ARTISTS -> MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS
            AutoCategory.RECENT, AutoCategory.FAVORITES, AutoCategory.SONGS ->
                MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
        }
        val childStyle = if (category == AutoCategory.ALBUMS) {
            MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM
        } else {
            MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
        }
        return folderItem(
            node = AutoNode.Category(category),
            title = label(category),
            mediaType = mediaType,
            browsableChildStyle = childStyle,
            groupTitle = groupTitle,
        )
    }

    private fun moreItem(node: AutoNode.More): MediaItem = folderItem(
        node = node,
        title = context.getString(R.string.tab_library),
        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
    )

    private fun albumItem(album: Album, groupTitle: String? = null): MediaItem = folderItem(
        node = AutoNode.Album(album.id),
        title = album.title,
        subtitle = album.albumArtist?.takeIf { it.isNotBlank() } ?: album.artist,
        artwork = album.albumArtUriString,
        mediaType = MediaMetadata.MEDIA_TYPE_ALBUM,
        groupTitle = groupTitle,
    )

    private fun artistItem(artist: Artist, groupTitle: String? = null): MediaItem = folderItem(
        node = AutoNode.Artist(artist.id),
        title = artist.name,
        artwork = artist.effectiveImageUrl,
        mediaType = MediaMetadata.MEDIA_TYPE_ARTIST,
        groupTitle = groupTitle,
    )

    private fun playlistItem(playlist: Playlist, groupTitle: String? = null): MediaItem = folderItem(
        node = AutoNode.Playlist(playlist.id),
        title = playlist.name,
        artwork = playlist.coverImageUri,
        mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST,
        groupTitle = groupTitle,
    )

    private fun folderItem(
        node: AutoNode,
        title: String,
        mediaType: Int,
        subtitle: String? = null,
        artwork: String? = null,
        browsableChildStyle: Int = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM,
        groupTitle: String? = null,
    ): MediaItem {
        val extras = Bundle().apply {
            putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, browsableChildStyle)
            putInt(
                MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE,
                MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
            )
            groupTitle?.let { putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, it) }
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(subtitle)
            .setArtworkUri(MediaItemBuilder.externalControllerArtworkUri(context, artwork))
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(mediaType)
            .setExtras(extras)
            .build()
        return MediaItem.Builder()
            .setMediaId(AutoMediaIds.idOf(node))
            .setMediaMetadata(metadata)
            .build()
    }

    private fun songItem(song: Song, parent: AutoNode?, groupTitle: String? = null): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(song.title)
            .setArtist(song.displayArtist)
            .setAlbumTitle(song.album)
            .setDurationMs(song.duration.takeIf { it > 0L })
            .setArtworkUri(MediaItemBuilder.externalControllerArtworkUri(context, song.albumArtUriString))
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        if (groupTitle != null) {
            metadata.setExtras(
                Bundle().apply { putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, groupTitle) }
            )
        }
        return MediaItem.Builder()
            .setMediaId(AutoMediaIds.idOf(AutoNode.Track(song.id, parent)))
            .setMediaMetadata(metadata.build())
            .build()
    }

    internal companion object {
        const val MAX_QUEUE_SIZE = 500
        const val QUEUE_LEAD_IN = 100
        private const val MAX_RECENT_SONGS = 50
        private const val MAX_SEARCH_SONGS = 50
        private const val MAX_SEARCH_GROUP = 20
        private const val DAILY_MIX_ENGLISH_NAME = "Daily Mix"
    }
}
