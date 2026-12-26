package com.startune.music.data.navidrome

import android.content.Context
import androidx.work.WorkManager
import com.startune.music.data.database.FavoritesDao
import com.startune.music.data.database.MusicDao
import com.startune.music.data.database.NavidromeDao
import com.startune.music.data.database.OfflineTrackDao
import com.startune.music.data.image.RemoteArtworkCache
import com.startune.music.data.navidrome.model.NavidromeAuthMethod
import com.startune.music.data.navidrome.model.NavidromeCredentials
import com.startune.music.data.network.navidrome.NavidromeApiService
import com.startune.music.data.network.navidrome.ServerCapabilities
import com.startune.music.data.preferences.PlaylistPreferencesRepository
import com.startune.music.data.preferences.UserPreferencesRepository
import com.startune.music.data.worker.NavidromeSyncWorker
import com.startune.music.di.AppScope
import com.startune.music.utils.DirectoryRuleResolver
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * All Navidrome/Subsonic accounts. Holds one [NavidromeRepository] per saved account, each
 * with its own API client, and routes song and cover references to the owning account.
 * Legacy single-server references resolve to the migrated account.
 */
@Singleton
class NavidromeAccounts @Inject constructor(
    private val store: NavidromeAccountStore,
    private val dao: NavidromeDao,
    private val musicDao: MusicDao,
    private val favoritesDao: FavoritesDao,
    private val offlineTrackDao: OfflineTrackDao,
    private val playlistPreferencesRepository: PlaylistPreferencesRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val workManager: WorkManager,
    private val okHttpClient: OkHttpClient,
    private val streamProxyProvider: Provider<NavidromeStreamProxy>,
    private val playlistWriteBackProvider: Provider<NavidromePlaylistWriteBack>,
    @ApplicationContext private val context: Context,
    @AppScope private val appScope: CoroutineScope
) {
    companion object {
        private const val TAG = "NavidromeAccounts"
        private const val SYNC_STATE_DIR = "navidrome-sync"
        private const val NAVIDROME_PARENT_DIRECTORY = "/Cloud/Navidrome"
    }

    private val repositoriesLock = Any()
    private val repositoriesById = LinkedHashMap<String, NavidromeRepository>()

    private val _repositories = MutableStateFlow<List<NavidromeRepository>>(emptyList())
    val repositories: StateFlow<List<NavidromeRepository>> = _repositories.asStateFlow()

    val summaries: StateFlow<List<NavidromeAccountSummary>> =
        MutableStateFlow<List<NavidromeAccountSummary>>(emptyList()).also { flow ->
            appScope.launch {
                store.accounts.collect { records ->
                    flow.value = records.map { it.toSummary() }
                }
            }
        }

    val enabledRepositories: List<NavidromeRepository>
        get() = _repositories.value.filter { it.record.enabled }

    val hasEnabledAccount: Boolean
        get() = store.accounts.value.any { it.enabled }

    val hasEnabledAccountFlow: Flow<Boolean> =
        store.accounts.map { records -> records.any { it.enabled } }

    val hasAnyAccountFlow: Flow<Boolean> =
        store.accounts.map { records -> records.isNotEmpty() }

    /** True when accounts saved by an older version could not be read or migrated. */
    val accountsUnreadable: Boolean get() = store.legacyStoreUnreadable

    /**
     * Accounts whose stored credentials could not be read. They have no repository and
     * their songs do not play, but every other account keeps working. Signing in again
     * to the same server and user heals the entry; removing it deletes its data.
     */
    val corruptAccounts: StateFlow<List<NavidromeCorruptAccount>> = store.corruptAccounts

    val legacyAccountId: String? get() = store.legacyAccountId

    private val reconcileMutex = Mutex()
    @Volatile
    private var reconciled = false

    init {
        RemoteArtworkCache.navidromeLegacyAccountIdProvider = { legacyAccountId }
        reconcileRepositories(store.accounts.value)
        appScope.launch {
            store.accounts.collect { records -> reconcileRepositories(records) }
        }
        appScope.launch {
            runCatching { ensureReconciled() }
                .onFailure { Timber.e(it, "$TAG: First-launch reconcile failed") }
        }
    }

    private fun reconcileRepositories(records: List<NavidromeAccountRecord>) {
        synchronized(repositoriesLock) {
            val recordIds = records.map { it.id }.toSet()
            repositoriesById.keys.retainAll(recordIds)
            records.forEach { record ->
                val existing = repositoriesById[record.id]
                if (existing == null) {
                    repositoriesById[record.id] = NavidromeRepository(
                        initialRecord = record,
                        api = NavidromeApiService(okHttpClient),
                        dao = dao,
                        musicDao = musicDao,
                        playlistPreferencesRepository = playlistPreferencesRepository,
                        favoritesDao = favoritesDao,
                        syncStateDir = syncStateDir(),
                        isLibraryVisible = { isNavidromeLibraryVisible() },
                        context = context,
                        onRecordChanged = { updated ->
                            store.update(updated.id) { updated }
                        },
                        isCurrentAccount = {
                            store.account(record.id)?.enabled == true
                        },
                        playlistWriteBackProvider = playlistWriteBackProvider
                    )
                } else if (existing.record != record) {
                    existing.onRecordUpdated(record)
                }
            }
            _repositories.value = records.mapNotNull { repositoriesById[it.id] }
        }
    }

    /** Per-account sync state (favourites, playlist ops, queue) in the no-backup directory. */
    internal fun syncStateDir(): File = File(context.noBackupFilesDir, SYNC_STATE_DIR)

    /**
     * False while the shared Navidrome folder is excluded by the folder rules, so sync
     * passes leave hidden songs and their likes alone.
     */
    internal suspend fun isNavidromeLibraryVisible(): Boolean {
        val allowed = userPreferencesRepository.allowedDirectoriesFlow.first()
        val blocked = userPreferencesRepository.blockedDirectoriesFlow.first()
        if (allowed.isEmpty() && blocked.isEmpty()) return true
        return !DirectoryRuleResolver(allowed, blocked).isBlocked(NAVIDROME_PARENT_DIRECTORY)
    }

    fun repository(accountId: String): NavidromeRepository? =
        synchronized(repositoriesLock) { repositoriesById[accountId] }

    /** The enabled repository owning [ref], or null for a disabled or unknown account. */
    fun forSong(ref: NavidromeSongRef): NavidromeRepository? {
        val accountId = ref.resolveAccountId(legacyAccountId) ?: return null
        return repository(accountId)?.takeIf { it.record.enabled }
    }

    fun forSongUri(uri: String?): NavidromeRepository? =
        NavidromeSongUri.parse(uri)?.let { forSong(it) }

    fun forCover(ref: NavidromeCoverRef): NavidromeRepository? {
        val accountId = ref.resolveAccountId(legacyAccountId) ?: return null
        return repository(accountId)?.takeIf { it.record.enabled }
    }

    /**
     * Reads a server's type, version and extensions without credentials, for
     * the login screen, so API key sign-in is only offered where the server
     * advertises `apiKeyAuthentication`.
     */
    suspend fun probeServer(serverUrl: String): Result<ServerCapabilities> {
        val credentials = NavidromeCredentials(serverUrl.trim(), "", "")
        credentials.connectionValidationError()?.let { error ->
            return Result.failure(IllegalArgumentException(error))
        }
        return NavidromeApiService(okHttpClient).probeServer(serverUrl)
    }

    /**
     * Signs in to a server and saves the account. One ping only: auth failures are returned
     * as-is and never retried, because Navidrome locks users out after repeated failures.
     * Signing in again to the same server and user updates the saved account in place and
     * preserves its name, folders, enabled state and legacy ids. A different server URL or
     * username is a different account; the old one stays until it is removed.
     *
     * With an API key the username may be blank: after the ping, `tokenInfo`
     * names the key's owner and that names the account, so signing in with a
     * key for an existing password account updates that account and switches
     * it to key auth. The key is stored in the account's own encrypted entry,
     * like a password, and is never logged.
     */
    suspend fun login(request: NavidromeLoginRequest): Result<NavidromeAccountSummary> {
        ensureReconciled()
        return withContext(Dispatchers.IO) {
            try {
                var credentials = request.credentials
                credentials.connectionValidationError()?.let { error ->
                    return@withContext Result.failure(IllegalArgumentException(error))
                }
                if (!credentials.isValidFor(request.authMethod)) {
                    return@withContext Result.failure(
                        IllegalArgumentException(
                            if (request.authMethod == NavidromeAuthMethod.API_KEY) {
                                "Enter a server URL and an API key."
                            } else {
                                "Enter a server URL, username and password."
                            }
                        )
                    )
                }
                fun accountIdFor(username: String) = NavidromeAccountKey.of(
                    credentials.normalizedServerUrl,
                    username
                ).accountId
                var existing = store.account(accountIdFor(credentials.username))
                val api = NavidromeApiService(okHttpClient)
                // A password sign-in reuses the method this server was known
                // to accept; an API key sign-in always uses the key.
                val startMethod = when {
                    request.authMethod == NavidromeAuthMethod.API_KEY ->
                        NavidromeAuthMethod.API_KEY
                    existing?.authMethod == NavidromeAuthMethod.PASSWORD ->
                        NavidromeAuthMethod.PASSWORD
                    else -> NavidromeAuthMethod.TOKEN
                }
                api.setCredentials(
                    credentials.copy(serverUrl = credentials.normalizedServerUrl),
                    startMethod
                )
                val pingResult = api.ping()
                if (pingResult.isFailure) {
                    return@withContext Result.failure(
                        pingResult.exceptionOrNull() ?: Exception("Connection failed")
                    )
                }
                if (request.authMethod == NavidromeAuthMethod.API_KEY) {
                    // The key's owner names the account; a typed username is
                    // only a fallback when the server does not report one.
                    val owner = api.getTokenInfoUsername().getOrNull()
                    if (!owner.isNullOrBlank() && owner != credentials.username) {
                        credentials = credentials.copy(username = owner)
                        api.setCredentials(
                            credentials.copy(
                                serverUrl = credentials.normalizedServerUrl
                            ),
                            NavidromeAuthMethod.API_KEY,
                            api.cachedCapabilities
                        )
                        existing = store.account(accountIdFor(owner))
                    }
                }
                // Signing in again heals a corrupt entry. Its index hints preserve the
                // name, enabled state and legacy identity the entry itself cannot.
                val corrupt = if (existing == null) {
                    store.corruptAccount(accountIdFor(credentials.username))
                } else {
                    null
                }
                // Cache what the server supports; a failed probe keeps any
                // answer already saved and never blocks the sign-in.
                val capabilities = api.serverCapabilities().getOrNull()
                    ?: existing?.capabilities
                val record = NavidromeAccountRecord(
                    credentials = credentials.copy(
                        serverUrl = credentials.normalizedServerUrl
                    ),
                    authMethod = api.activeAuthMethod,
                    customName = existing?.customName ?: corrupt?.customName,
                    enabled = existing?.enabled ?: corrupt?.enabled ?: true,
                    legacyIds = existing?.legacyIds ?: corrupt?.legacyIds ?: false,
                    lastFullSyncTime = existing?.lastFullSyncTime ?: 0L,
                    musicFolderIds = existing?.musicFolderIds ?: emptySet(),
                    addedAt = existing?.addedAt?.takeIf { it > 0 }
                        ?: System.currentTimeMillis(),
                    catalogComplete = existing?.catalogComplete ?: false,
                    capabilities = capabilities,
                    transcodeProfile = existing?.transcodeProfile
                        ?: NavidromeTranscodeProfile.ORIGINAL
                )
                store.upsert(record)
                reconcileRepositories(store.accounts.value)
                streamProxyProvider.get().invalidateAccount(record.id)
                deleteOrphanedLegacyRowsIfNeeded()
                Timber.d("$TAG: Signed in account ${record.id}")
                Result.success(record.toSummary())
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Timber.e(e, "$TAG: Login failed")
                Result.failure(e)
            }
        }
    }

    /**
     * Sets one account's streaming transcoding and drops its cached stream
     * URLs, so the next song already uses the new profile. Other accounts
     * keep streaming exactly as before.
     */
    fun setTranscodeProfile(accountId: String, profile: NavidromeTranscodeProfile) {
        val repository = repository(accountId) ?: return
        if (repository.transcodeProfile == profile) return
        repository.setTranscodeProfile(profile)
        streamProxyProvider.get().invalidateAccount(accountId)
    }

    fun rename(accountId: String, customName: String?) {
        store.update(accountId) {
            it.copy(customName = customName?.trim()?.ifBlank { null })
        }
    }

    /**
     * Switches an account off or on. Off hides its songs from the unified library while
     * keeping likes, lyrics and cached rows; on rebuilds them under the same ids.
     */
    suspend fun setEnabled(accountId: String, enabled: Boolean) {
        val record = store.account(accountId) ?: return
        if (record.enabled == enabled) return
        store.update(accountId) { it.copy(enabled = enabled) }
        reconcileRepositories(store.accounts.value)
        val repository = repository(accountId) ?: return
        if (enabled) {
            repository.syncUnifiedLibrarySongsFromNavidrome()
        } else {
            workManager.cancelUniqueWork(NavidromeSyncWorker.workNameAll(accountId))
            workManager.cancelAllWorkByTag(NavidromeSyncWorker.tagForAccount(accountId))
            streamProxyProvider.get().invalidateAccount(accountId)
            repository.hideFromLibrary()
        }
    }

    /**
     * Removes an account and only its data. Other accounts are untouched. A corrupt
     * account has no repository, so its cached rows, unified songs and mirrored
     * playlists are deleted by account id directly.
     */
    suspend fun remove(accountId: String) {
        val repository = repository(accountId)
        val corrupt = store.corruptAccount(accountId)
        streamProxyProvider.get().invalidateAccount(accountId)
        workManager.cancelUniqueWork(NavidromeSyncWorker.workNameAll(accountId))
        workManager.cancelAllWorkByTag(NavidromeSyncWorker.tagForAccount(accountId))
        if (repository != null) {
            repository.removeAccountData()
        } else if (corrupt != null) {
            deleteCorruptAccountData(accountId, corrupt.legacyIds)
        }
        deleteCoverPartition(accountId)
        if (repository != null) {
            repository.clearFavoriteSyncState()
        } else {
            NavidromeFavoriteSyncStore(syncStateDir()).clear(accountId)
        }
        playlistWriteBackProvider.get().onAccountRemoved(accountId)
        store.remove(accountId)
        reconcileRepositories(store.accounts.value)
        Timber.d("$TAG: Removed account $accountId")
    }

    private suspend fun deleteCorruptAccountData(accountId: String, legacyIds: Boolean) {
        dao.getAllPlaylistsList(accountId).forEach { playlist ->
            // Both id forms: which one the mirror used depends on the legacy flag,
            // and deleting an id that does not exist is a no-op.
            playlistPreferencesRepository.withoutWriteBack {
                playlistPreferencesRepository.deletePlaylist(
                    NavidromeAppPlaylistIds.forServerPlaylist(accountId, false, playlist.id)
                )
                playlistPreferencesRepository.deletePlaylist(
                    NavidromeAppPlaylistIds.forServerPlaylist(accountId, true, playlist.id)
                )
            }
        }
        val ids = musicDao.getNavidromeSongIdsWithUriPrefix(
            NavidromeSongUri.accountPrefix(accountId)
        )
        musicDao.deleteSongsAndRelatedData(ids)
        dao.clearAccount(accountId)
        if (legacyIds) {
            // The migrated account may also still own unclaimed sentinel rows and
            // legacy-form URIs if it went corrupt before the first reconcile.
            deleteLegacyOrphanData()
        }
    }

    private fun deleteCoverPartition(accountId: String) {
        val prefix = "navidrome_cover_${accountId}_"
        runCatching {
            context.cacheDir.listFiles { file -> file.name.startsWith(prefix) }
                ?.forEach { it.delete() }
        }.onFailure { Timber.w(it, "$TAG: Failed to delete cover partition") }
    }

    /**
     * First-launch reconcile after the multi-server upgrade. Idempotent and safe to run on
     * every launch until it completes: claims sentinel cache rows for the migrated account,
     * moves the music folder selection into its record, and rewrites stored legacy URIs in
     * the unified library, offline downloads and the queue snapshot so everything names its
     * account explicitly. With no migrated account, orphan rows stay hidden until the first
     * account is added.
     */
    suspend fun ensureReconciled() {
        if (reconciled) return
        reconcileMutex.withLock {
            if (reconciled) return
            try {
                withContext(Dispatchers.IO) {
                    val legacy = store.accounts.value.firstOrNull { it.legacyIds }
                    if (legacy != null) {
                        val claimed = dao.claimLegacyRows(legacy.id)
                        if (claimed > 0) {
                            Timber.d("$TAG: Claimed $claimed legacy cache rows for ${legacy.id}")
                        }
                        migrateMusicFolderSelection(legacy)
                        rewriteStoredUris(legacy.id)
                        renameLegacyCoverFiles(legacy.id)
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                // Leave reconciled false so the next sync or dashboard visit retries.
                Timber.e(e, "$TAG: First-launch reconcile failed; will retry")
                return
            }
            reconciled = true
        }
    }

    private suspend fun migrateMusicFolderSelection(legacy: NavidromeAccountRecord) {
        val saved = userPreferencesRepository.navidromeSelectedMusicFolderIdsFlow.first()
        if (saved.isNotEmpty() && legacy.musicFolderIds.isEmpty()) {
            store.update(legacy.id) { it.copy(musicFolderIds = saved) }
            reconcileRepositories(store.accounts.value)
        }
        if (saved.isNotEmpty()) {
            userPreferencesRepository.clearNavidromeSelectedMusicFolderIds()
        }
    }

    private suspend fun rewriteStoredUris(accountId: String) {
        musicDao.getAllNavidromeSongUriMappings().forEach { mapping ->
            val claimed = NavidromeSongUri.claimLegacy(mapping.contentUriString, accountId)
            if (claimed != mapping.contentUriString) {
                musicDao.updateNavidromeSongContentUri(mapping.id, claimed)
            }
        }
        musicDao.getNavidromeSongCoverUriMappings().forEach { mapping ->
            val claimed = NavidromeCoverUri.claimLegacy(mapping.contentUriString, accountId)
            if (claimed != mapping.contentUriString) {
                musicDao.updateNavidromeSongCoverUri(mapping.id, claimed)
            }
        }
        musicDao.getNavidromeAlbumCoverUriMappings().forEach { mapping ->
            val claimed = NavidromeCoverUri.claimLegacy(mapping.contentUriString, accountId)
            if (claimed != mapping.contentUriString) {
                musicDao.updateAlbumCoverUri(mapping.id, claimed)
            }
        }
        offlineTrackDao.getNavidromeSourceUris().forEach { sourceUri ->
            val claimed = NavidromeSongUri.claimLegacy(sourceUri, accountId)
            if (claimed != sourceUri) {
                runCatching { offlineTrackDao.updateSourceUri(sourceUri, claimed) }
                    .onFailure {
                        // The same song was already downloaded under the account-scoped
                        // URI; the legacy row is a duplicate of it.
                        offlineTrackDao.deleteBySourceUri(sourceUri)
                    }
            }
        }
        val snapshot = userPreferencesRepository.getPlaybackQueueSnapshotOnce()
        if (snapshot != null) {
            val rewritten = snapshot.copy(
                items = snapshot.items.map { item ->
                    item.copy(
                        uri = NavidromeSongUri.claimLegacy(item.uri, accountId),
                        artworkUri = item.artworkUri?.let {
                            NavidromeCoverUri.claimLegacy(it, accountId)
                        }
                    )
                }
            )
            if (rewritten != snapshot) {
                userPreferencesRepository.setPlaybackQueueSnapshot(rewritten)
            }
        }
    }

    private fun renameLegacyCoverFiles(accountId: String) {
        val prefix = "navidrome_cover_"
        val partitionPrefix = "$prefix${accountId}_"
        runCatching {
            context.cacheDir.listFiles { file ->
                file.name.startsWith(prefix) && !file.name.startsWith(partitionPrefix)
            }?.forEach { file ->
                val target = File(context.cacheDir, partitionPrefix + file.name.removePrefix(prefix))
                if (!target.exists()) {
                    file.renameTo(target)
                }
            }
        }.onFailure { Timber.w(it, "$TAG: Failed to rename legacy cover files") }
    }

    /**
     * Sentinel rows with no migrated account belong to an unknown server. They are deleted
     * when the first account is added after the upgrade, together with the unified songs
     * and app playlists that still name no account, instead of being attributed to a
     * server they may not belong to.
     */
    private suspend fun deleteOrphanedLegacyRowsIfNeeded() {
        if (store.accounts.value.any { it.legacyIds }) return
        if (store.corruptAccounts.value.any { it.legacyIds }) return
        if (dao.countUnclaimedLegacyRows() == 0) return
        Timber.w("$TAG: Deleting orphaned legacy Navidrome rows with no migrated account")
        deleteLegacyOrphanData()
    }

    private suspend fun deleteLegacyOrphanData() {
        dao.clearUnclaimedLegacyRows()
        val orphanSongIds = musicDao.getAllNavidromeSongUriMappings()
            .filter { NavidromeSongUri.parse(it.contentUriString)?.accountId == null }
            .map { it.id }
        musicDao.deleteSongsAndRelatedData(orphanSongIds)
        playlistPreferencesRepository.userPlaylistsFlow.first()
            .filter { playlist ->
                val ref = NavidromeAppPlaylistIds.parse(playlist.id)
                ref != null && ref.accountId == null
            }
            .forEach { playlistPreferencesRepository.deletePlaylist(it.id) }
    }
}
