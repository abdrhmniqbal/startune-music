package com.startune.music.presentation.navidrome.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.startune.music.data.database.NavidromePlaylistEntity
import com.startune.music.data.model.Song
import com.startune.music.data.navidrome.NavidromeAccountSummary
import com.startune.music.data.navidrome.NavidromeCorruptAccount
import com.startune.music.data.navidrome.NavidromeAccounts
import com.startune.music.data.navidrome.NavidromePlaylistWriteBack
import com.startune.music.data.navidrome.NavidromeRepository
import com.startune.music.data.navidrome.NavidromeTranscodeProfile
import com.startune.music.data.navidrome.model.NavidromeMusicFolder
import com.startune.music.data.worker.NavidromeSyncWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class NavidromeDashboardViewModel @Inject constructor(
    private val accounts: NavidromeAccounts,
    private val playlistWriteBack: NavidromePlaylistWriteBack,
    private val workManager: WorkManager
) : ViewModel() {

    val accountSummaries: StateFlow<ImmutableList<NavidromeAccountSummary>> =
        accounts.summaries
            .map { it.toImmutableList() }
            .stateIn(viewModelScope, SharingStarted.Lazily, persistentListOf())

    private val _selectedAccountId = MutableStateFlow<String?>(null)
    val selectedAccountId: StateFlow<String?> = _selectedAccountId.asStateFlow()

    val accountsUnreadable: Boolean get() = accounts.accountsUnreadable

    val corruptAccounts: StateFlow<ImmutableList<NavidromeCorruptAccount>> =
        accounts.corruptAccounts
            .map { it.toImmutableList() }
            .stateIn(viewModelScope, SharingStarted.Lazily, persistentListOf())

    private val selectedRepository: NavidromeRepository?
        get() = _selectedAccountId.value?.let { accounts.repository(it) }
            ?: accounts.enabledRepositories.firstOrNull()
            ?: accounts.repositories.value.firstOrNull()

    val selectedSummary: NavidromeAccountSummary?
        get() = selectedRepository?.summary

    @OptIn(ExperimentalCoroutinesApi::class)
    val playlists: StateFlow<ImmutableList<NavidromePlaylistEntity>> =
        _selectedAccountId
            .flatMapLatest { accountId ->
                val repository = accountId?.let { accounts.repository(it) }
                    ?: accounts.enabledRepositories.firstOrNull()
                    ?: accounts.repositories.value.firstOrNull()
                repository?.getPlaylists() ?: flowOf(emptyList())
            }
            .map { it.toImmutableList() }
            .stateIn(viewModelScope, SharingStarted.Lazily, persistentListOf())

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncProgress = MutableStateFlow<Float?>(null)
    val syncProgress: StateFlow<Float?> = _syncProgress.asStateFlow()

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    private val _selectedPlaylistSongs = MutableStateFlow<ImmutableList<Song>>(persistentListOf())
    val selectedPlaylistSongs: StateFlow<ImmutableList<Song>> = _selectedPlaylistSongs.asStateFlow()

    private val _selectedPlaylistName = MutableStateFlow<String?>(null)
    val selectedPlaylistName: StateFlow<String?> = _selectedPlaylistName.asStateFlow()

    private val _musicFolders = MutableStateFlow<ImmutableList<NavidromeMusicFolder>>(persistentListOf())
    val musicFolders: StateFlow<ImmutableList<NavidromeMusicFolder>> = _musicFolders.asStateFlow()

    private val _musicFoldersLoadFailed = MutableStateFlow(false)
    val musicFoldersLoadFailed: StateFlow<Boolean> = _musicFoldersLoadFailed.asStateFlow()

    private val _selectedMusicFolderIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedMusicFolderIds: StateFlow<Set<String>> = _selectedMusicFolderIds.asStateFlow()

    private val _librarySelectionNeedsSync = MutableStateFlow(false)
    val librarySelectionNeedsSync: StateFlow<Boolean> = _librarySelectionNeedsSync.asStateFlow()

    private var selectedPlaylistJob: Job? = null
    private var syncObserveJob: Job? = null

    /** Server ids of the selected account's read-only playlists. */
    val readOnlyServerPlaylistIds: StateFlow<Set<String>> =
        combine(playlistWriteBack.readOnlyPlaylistIds, _selectedAccountId) { _, accountId ->
            val repository = accountId?.let { accounts.repository(it) }
                ?: accounts.enabledRepositories.firstOrNull()
                ?: accounts.repositories.value.firstOrNull()
            repository?.let { playlistWriteBack.readOnlyServerPlaylistIds(it.accountId) }
                .orEmpty()
        }.stateIn(viewModelScope, SharingStarted.Lazily, emptySet())

    /** Streaming transcoding of the selected account, original until opted in. */
    val transcodeProfile: StateFlow<NavidromeTranscodeProfile> =
        combine(accountSummaries, _selectedAccountId) { summaries, selectedId ->
            val summary = summaries.firstOrNull { it.id == selectedId }
                ?: summaries.firstOrNull { it.enabled }
                ?: summaries.firstOrNull()
            summary?.transcodeProfile ?: NavidromeTranscodeProfile.ORIGINAL
        }.stateIn(
            viewModelScope,
            SharingStarted.Lazily,
            NavidromeTranscodeProfile.ORIGINAL
        )

    fun setTranscodeProfile(profile: NavidromeTranscodeProfile) {
        val repository = selectedRepository ?: return
        accounts.setTranscodeProfile(repository.accountId, profile)
    }

    val username: String? get() = selectedSummary?.displayName
    val serverUrl: String? get() = selectedSummary?.serverUrl
    val isLoggedIn: StateFlow<Boolean> = accounts.hasEnabledAccountFlow
        .stateIn(viewModelScope, SharingStarted.Lazily, accounts.hasEnabledAccount)
    val lastSyncTime: Long get() = selectedSummary?.lastFullSyncTime ?: 0L

    init {
        viewModelScope.launch {
            accounts.ensureReconciled()
            val first = accounts.enabledRepositories.firstOrNull()
                ?: accounts.repositories.value.firstOrNull()
            if (_selectedAccountId.value == null && first != null) {
                selectAccount(first.accountId)
            }
            val now = System.currentTimeMillis()
            accounts.enabledRepositories.forEach { repository ->
                if (now - repository.lastFullSyncTime > NavidromeRepository.SYNC_THRESHOLD_MS) {
                    enqueueSync(repository.accountId)
                }
            }
        }
    }

    fun selectAccount(accountId: String) {
        if (_selectedAccountId.value == accountId) return
        _selectedAccountId.value = accountId
        _selectedPlaylistName.value = null
        _selectedPlaylistSongs.value = persistentListOf()
        _librarySelectionNeedsSync.value = false
        _selectedMusicFolderIds.value =
            accounts.repository(accountId)?.selectedMusicFolderIds ?: emptySet()
        observeSyncWorker(accountId)
        loadMusicFolders()
    }

    private fun observeSyncWorker(accountId: String) {
        syncObserveJob?.cancel()
        syncObserveJob = viewModelScope.launch {
            workManager.getWorkInfosForUniqueWorkFlow(NavidromeSyncWorker.workNameAll(accountId))
                .collect { workInfos ->
                    val workInfo = workInfos.firstOrNull() ?: return@collect
                    when (workInfo.state) {
                        WorkInfo.State.RUNNING -> {
                            _isSyncing.value = true
                            val progress = workInfo.progress
                                .getFloat(NavidromeSyncWorker.PROGRESS_VALUE, 0f)
                            _syncProgress.value = if (progress > 0f) progress else null
                            _syncMessage.value = workInfo.progress
                                .getString(NavidromeSyncWorker.PROGRESS_MESSAGE)
                        }
                        WorkInfo.State.SUCCEEDED -> {
                            _isSyncing.value = false
                            _syncProgress.value = null
                            _librarySelectionNeedsSync.value = false
                        }
                        WorkInfo.State.FAILED -> {
                            _isSyncing.value = false
                            _syncProgress.value = null
                            _syncMessage.value = workInfo.outputData
                                .getString(NavidromeSyncWorker.ERROR_MESSAGE) ?: "Sync failed"
                        }
                        else -> {
                            _isSyncing.value = false
                            _syncProgress.value = null
                        }
                    }
                }
        }
    }

    private fun enqueueSync(accountId: String) {
        workManager.enqueueUniqueWork(
            NavidromeSyncWorker.workNameAll(accountId),
            ExistingWorkPolicy.KEEP,
            NavidromeSyncWorker.startAllSync(accountId)
        )
    }

    fun syncAllPlaylistsAndSongs() {
        selectedRepository?.let { enqueueSync(it.accountId) }
    }

    fun loadMusicFolders() {
        val repository = selectedRepository ?: return
        viewModelScope.launch {
            repository.getMusicFolders()
                .onSuccess { folders ->
                    _musicFolders.value = folders.toImmutableList()
                    _musicFoldersLoadFailed.value = false
                }
                .onFailure {
                    _musicFolders.value = persistentListOf()
                    _musicFoldersLoadFailed.value = true
                }
        }
    }

    fun setSelectedMusicFolderIds(folderIds: Set<String>) {
        val repository = selectedRepository ?: return
        viewModelScope.launch {
            repository.setSelectedMusicFolderIds(folderIds)
            _selectedMusicFolderIds.value = repository.selectedMusicFolderIds
            _librarySelectionNeedsSync.value = true
        }
    }

    fun syncPlaylistSongs(playlistId: String) {
        val repository = selectedRepository ?: return
        workManager.enqueueUniqueWork(
            NavidromeSyncWorker.workNamePlaylist(repository.accountId, playlistId),
            ExistingWorkPolicy.REPLACE,
            NavidromeSyncWorker.startPlaylistSync(repository.accountId, playlistId)
        )
    }

    fun loadPlaylistSongs(playlistId: String, playlistName: String) {
        val repository = selectedRepository ?: return
        _selectedPlaylistName.value = playlistName
        selectedPlaylistJob?.cancel()
        selectedPlaylistJob = viewModelScope.launch {
            repository.getPlaylistSongs(playlistId).collect { songs ->
                _selectedPlaylistSongs.value = songs.toImmutableList()
            }
        }
    }

    /** Creates a playlist on the selected account's server. */
    fun createServerPlaylist(name: String) {
        val repository = selectedRepository ?: return
        if (name.isBlank()) return
        viewModelScope.launch {
            playlistWriteBack.createServerPlaylist(repository.accountId, name.trim())
        }
    }

    fun deletePlaylist(playlistId: String) {
        val repository = selectedRepository ?: return
        viewModelScope.launch { repository.deletePlaylist(playlistId) }
    }

    fun clearSyncMessage() {
        _syncMessage.value = null
    }

    fun renameAccount(accountId: String, customName: String?) {
        accounts.rename(accountId, customName)
    }

    fun setAccountEnabled(accountId: String, enabled: Boolean) {
        viewModelScope.launch {
            accounts.setEnabled(accountId, enabled)
            if (enabled) enqueueSync(accountId)
        }
    }

    fun removeAccount(accountId: String) {
        viewModelScope.launch {
            accounts.remove(accountId)
            if (_selectedAccountId.value == accountId) {
                _selectedAccountId.value = null
                val next = accounts.enabledRepositories.firstOrNull()
                    ?: accounts.repositories.value.firstOrNull()
                if (next != null) selectAccount(next.accountId)
            }
        }
    }

    /** Disconnect in the dashboard removes the selected account. */
    fun logout() {
        selectedRepository?.let { removeAccount(it.accountId) }
    }
}
