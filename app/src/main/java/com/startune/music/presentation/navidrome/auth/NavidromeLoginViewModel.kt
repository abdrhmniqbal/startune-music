package com.startune.music.presentation.navidrome.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkManager
import com.startune.music.data.navidrome.NavidromeAccountSummary
import com.startune.music.data.navidrome.NavidromeAccounts
import com.startune.music.data.navidrome.NavidromeLoginRequest
import com.startune.music.data.navidrome.model.NavidromeAuthMethod
import com.startune.music.data.navidrome.model.NavidromeMusicFolder
import com.startune.music.data.network.navidrome.OpenSubsonicExtension
import com.startune.music.data.network.navidrome.ServerCapabilities
import com.startune.music.data.worker.NavidromeSyncWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface NavidromeLoginState {
    data object Idle : NavidromeLoginState
    data object Loading : NavidromeLoginState

    /**
     * Authenticated, but the server exposes more than one music folder —
     * ask which ones to sync before the first sync runs.
     */
    data class SelectLibraries(
        val username: String,
        val musicFolders: ImmutableList<NavidromeMusicFolder>
    ) : NavidromeLoginState

    data class Success(val username: String) : NavidromeLoginState
    data class Error(val message: String) : NavidromeLoginState
}

@HiltViewModel
class NavidromeLoginViewModel @Inject constructor(
    private val accounts: NavidromeAccounts,
    private val workManager: WorkManager
) : ViewModel() {

    private val _state = MutableStateFlow<NavidromeLoginState>(NavidromeLoginState.Idle)
    val state: StateFlow<NavidromeLoginState> = _state.asStateFlow()

    /**
     * What the typed server advertises, probed without credentials as the
     * URL settles. Null while unknown, so API key sign-in is only offered
     * where the server lists `apiKeyAuthentication`.
     */
    private val _probedCapabilities = MutableStateFlow<ServerCapabilities?>(null)
    val probedCapabilities: StateFlow<ServerCapabilities?> =
        _probedCapabilities.asStateFlow()

    val apiKeyOffered: Boolean
        get() = _probedCapabilities.value
            ?.supports(OpenSubsonicExtension.API_KEY_AUTHENTICATION) == true

    private var probeJob: Job? = null
    private var probedUrl: String? = null

    /** Probes [serverUrl] after a short pause in typing; failures stay unknown. */
    fun probeServer(serverUrl: String) {
        val url = serverUrl.trim()
        if (url == probedUrl) return
        probedUrl = url
        probeJob?.cancel()
        _probedCapabilities.value = null
        if (url.isBlank() || !url.contains('.')) return
        probeJob = viewModelScope.launch {
            delay(PROBE_DELAY_MS)
            _probedCapabilities.value = accounts.probeServer(url).getOrNull()
        }
    }

    fun login(
        serverUrl: String,
        username: String,
        secret: String,
        authMethod: NavidromeAuthMethod = NavidromeAuthMethod.TOKEN
    ) {
        if (_state.value is NavidromeLoginState.Loading) return

        viewModelScope.launch {
            _state.value = NavidromeLoginState.Loading

            val result = accounts.login(
                NavidromeLoginRequest(serverUrl, username, secret, authMethod)
            )

            _state.value = result.fold(
                onSuccess = { summary -> stateAfterLogin(summary) },
                onFailure = { NavidromeLoginState.Error(it.message ?: "Login failed") }
            )
        }
    }

    /**
     * Fetch the server's music folders right after login. With more than one
     * folder the user picks what to sync; otherwise the first sync starts
     * immediately with everything included.
     */
    private var pendingAccountId: String? = null

    private suspend fun stateAfterLogin(summary: NavidromeAccountSummary): NavidromeLoginState {
        pendingAccountId = summary.id
        val repository = accounts.repository(summary.id)
        val musicFolders = repository?.getMusicFolders()?.getOrElse { emptyList() }
            ?: emptyList()

        return if (musicFolders.size > 1) {
            NavidromeLoginState.SelectLibraries(summary.username, musicFolders.toImmutableList())
        } else {
            enqueueInitialSync()
            NavidromeLoginState.Success(summary.username)
        }
    }

    fun confirmLibrarySelection(folderIds: Set<String>) {
        val current = _state.value as? NavidromeLoginState.SelectLibraries ?: return
        viewModelScope.launch {
            pendingAccountId?.let { accountId ->
                accounts.repository(accountId)?.setSelectedMusicFolderIds(folderIds)
            }
            enqueueInitialSync()
            _state.value = NavidromeLoginState.Success(current.username)
        }
    }

    /** Dismissing the picker keeps the default: sync every music folder. */
    fun skipLibrarySelection() {
        val current = _state.value as? NavidromeLoginState.SelectLibraries ?: return
        enqueueInitialSync()
        _state.value = NavidromeLoginState.Success(current.username)
    }

    private fun enqueueInitialSync() {
        val accountId = pendingAccountId ?: return
        workManager.enqueueUniqueWork(
            NavidromeSyncWorker.workNameAll(accountId),
            ExistingWorkPolicy.KEEP,
            NavidromeSyncWorker.startAllSync(accountId)
        )
    }

    fun clearError() {
        if (_state.value is NavidromeLoginState.Error) {
            _state.value = NavidromeLoginState.Idle
        }
    }

    fun reset() {
        _state.value = NavidromeLoginState.Idle
    }

    private companion object {
        const val PROBE_DELAY_MS = 600L
    }
}
