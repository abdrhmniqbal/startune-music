package com.startune.music.presentation.viewmodel

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.startune.music.R
import com.startune.music.data.backup.BackupManager
import com.startune.music.data.backup.model.BackupTransferProgressUpdate
import com.startune.music.data.backup.model.BackupOperationType
import com.startune.music.data.backup.model.BackupSection
import com.startune.music.data.backup.model.RestorePlan
import com.startune.music.data.backup.model.RestoreResult
import com.startune.music.data.preferences.AppThemeMode
import com.startune.music.data.preferences.ThemePreferencesRepository
import com.startune.music.data.preferences.UserPreferencesRepository
import com.startune.music.utils.BatteryOptimization
import com.startune.music.data.repository.MusicRepository
import com.startune.music.data.worker.SyncManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import java.io.File
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

data class SetupUiState(
    val mediaPermissionGranted: Boolean = false,
    val notificationsPermissionGranted: Boolean = false,
    val isLoadingDirectories: Boolean = false,
    val allowedDirectories: Set<String> = emptySet(),
    val blockedDirectories: Set<String> = emptySet(),
    val alarmsPermissionGranted: Boolean = false,
    val batteryOptimizationDisabled: Boolean = false,
    val isInspectingBackup: Boolean = false,
    val isRestoringBackup: Boolean = false,
    val restorePlan: RestorePlan? = null,
    val backupTransferProgress: BackupTransferProgressUpdate? = null,
    val externalLyricsEnabled: Boolean = false,
    val externalArtistImagesEnabled: Boolean = false,
    val externalArtistBiosEnabled: Boolean = false
) {
    val allPermissionsGranted: Boolean
        get() {
            val mediaOk = mediaPermissionGranted
            val notificationsOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) notificationsPermissionGranted else true
            return mediaOk && notificationsOk
        }
}

sealed interface SetupEvent {
    data class Message(val value: String) : SetupEvent
    data class RestoreCompleted(val message: String) : SetupEvent
}

@HiltViewModel
class SetupViewModel @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val themePreferencesRepository: ThemePreferencesRepository,
    private val syncManager: SyncManager,
    private val backupManager: BackupManager,
    private val musicRepository: MusicRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(SetupUiState())
    val uiState = _uiState.asStateFlow()
    private val _events = Channel<SetupEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()
    
    /**
     * Expose sync progress for UI to show during initial setup
     */
    /**
     * Expose sync progress for UI to show during initial setup
     */
    val isSyncing = syncManager.isSyncing

    private val fileExplorerStateHolder = FileExplorerStateHolder(userPreferencesRepository, viewModelScope, context)

    val currentPath = fileExplorerStateHolder.currentPath
    val currentDirectoryChildren = fileExplorerStateHolder.currentDirectoryChildren
    val allowedDirectories = fileExplorerStateHolder.allowedDirectories
    val blockedDirectories = fileExplorerStateHolder.blockedDirectories
    val isWhitelist: StateFlow<Boolean> = combine(
        userPreferencesRepository.folderFilterModeFlow,
        fileExplorerStateHolder.allowedDirectories
    ) { mode, allowed -> mode ?: allowed.isNotEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val availableStorages = fileExplorerStateHolder.availableStorages
    val selectedStorageIndex = fileExplorerStateHolder.selectedStorageIndex
    val isLoadingDirectories = fileExplorerStateHolder.isLoading
    val isExplorerPriming = fileExplorerStateHolder.isPrimingExplorer
    val isExplorerReady = fileExplorerStateHolder.isExplorerReady
    val isCurrentDirectoryResolved = fileExplorerStateHolder.isCurrentDirectoryResolved

    init {
        viewModelScope.launch {
            if (!userPreferencesRepository.initialSetupDoneFlow.first()) {
                themePreferencesRepository.initializeAppThemeMode(AppThemeMode.DARK)
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.blockedDirectoriesFlow.collect { blocked ->
                _uiState.update { it.copy(blockedDirectories = blocked) }
            }
        }

        viewModelScope.launch {
            fileExplorerStateHolder.isLoading.collect { loading ->
                _uiState.update { it.copy(isLoadingDirectories = loading) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.allowedDirectoriesFlow.collect { allowed ->
                _uiState.update { it.copy(allowedDirectories = allowed) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.externalLyricsEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(externalLyricsEnabled = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.externalArtistImagesEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(externalArtistImagesEnabled = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.externalArtistBiosEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(externalArtistBiosEnabled = enabled) }
            }
        }
    }

    fun setExternalLyricsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setExternalLyricsEnabled(enabled)
        }
    }

    fun setExternalArtistImagesEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setExternalArtistImagesEnabled(enabled)
        }
    }

    fun setExternalArtistBiosEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setExternalArtistBiosEnabled(enabled)
        }
    }
    

    fun checkPermissions(context: Context) {
        val mediaPermissionGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }

        val notificationsPermissionGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val alarmsPermissionGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        val batteryOptimizationDisabled = BatteryOptimization.isIgnoringBatteryOptimizations(context)

        _uiState.update {
            it.copy(
                mediaPermissionGranted = mediaPermissionGranted,
                notificationsPermissionGranted = notificationsPermissionGranted,
                alarmsPermissionGranted = alarmsPermissionGranted,
                batteryOptimizationDisabled = batteryOptimizationDisabled
            )
        }
    }

    fun loadMusicDirectories() {
        viewModelScope.launch {
            if (!userPreferencesRepository.initialSetupDoneFlow.first()) {
            }

            userPreferencesRepository.blockedDirectoriesFlow.first().let { blocked ->
                _uiState.update { it.copy(blockedDirectories = blocked) }
            }
            fileExplorerStateHolder.primeExplorerRoot()?.join()
        }
    }

    fun addFolder(path: String) {
        viewModelScope.launch {
            val normalized = File(path).absolutePath
            val allowed = userPreferencesRepository.allowedDirectoriesFlow.first()
            val blocked = userPreferencesRepository.blockedDirectoriesFlow.first()
            val whitelist = userPreferencesRepository.folderFilterModeFlow.first() ?: allowed.isNotEmpty()
            if (whitelist) {
                if (normalized in allowed) return@launch
                fileExplorerStateHolder.noteDirectorySelections(allowed + normalized, blocked - normalized)
                userPreferencesRepository.updateDirectorySelections(allowed + normalized, blocked - normalized)
            } else {
                if (normalized in blocked) return@launch
                fileExplorerStateHolder.noteDirectorySelections(allowed - normalized, blocked + normalized)
                userPreferencesRepository.updateDirectorySelections(allowed - normalized, blocked + normalized)
            }
        }
    }

    fun removeFolder(path: String) {
        viewModelScope.launch {
            val allowed = userPreferencesRepository.allowedDirectoriesFlow.first()
            val blocked = userPreferencesRepository.blockedDirectoriesFlow.first()
            if (path !in allowed && path !in blocked) return@launch
            fileExplorerStateHolder.noteDirectorySelections(allowed - path, blocked - path)
            userPreferencesRepository.updateDirectorySelections(allowed - path, blocked - path)
        }
    }

    fun toggleFolder(path: String) {
        viewModelScope.launch {
            val normalized = File(path).absolutePath
            val allowed = userPreferencesRepository.allowedDirectoriesFlow.first()
            val blocked = userPreferencesRepository.blockedDirectoriesFlow.first()
            val whitelist = userPreferencesRepository.folderFilterModeFlow.first() ?: allowed.isNotEmpty()
            val (nextAllowed, nextBlocked) = if (whitelist) {
                if (normalized in allowed) {
                    (allowed - normalized) to blocked
                } else {
                    (allowed + normalized) to (blocked - normalized)
                }
            } else {
                if (normalized in blocked) {
                    allowed to (blocked - normalized)
                } else {
                    (allowed - normalized) to (blocked + normalized)
                }
            }
            fileExplorerStateHolder.noteDirectorySelections(nextAllowed, nextBlocked)
            userPreferencesRepository.updateDirectorySelections(nextAllowed, nextBlocked)
        }
    }

    fun clearSelectedFolders() {
        viewModelScope.launch {
            val allowed = userPreferencesRepository.allowedDirectoriesFlow.first()
            val blocked = userPreferencesRepository.blockedDirectoriesFlow.first()
            val whitelist = userPreferencesRepository.folderFilterModeFlow.first() ?: allowed.isNotEmpty()
            val (nextAllowed, nextBlocked) = if (whitelist) {
                if (allowed.isEmpty()) return@launch
                emptySet<String>() to blocked
            } else {
                if (blocked.isEmpty()) return@launch
                allowed to emptySet<String>()
            }
            fileExplorerStateHolder.noteDirectorySelections(nextAllowed, nextBlocked)
            userPreferencesRepository.updateDirectorySelections(nextAllowed, nextBlocked)
        }
    }

    fun setFolderFilterMode(whitelist: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setFolderFilterMode(whitelist)
            val allowed = userPreferencesRepository.allowedDirectoriesFlow.first()
            val blocked = userPreferencesRepository.blockedDirectoriesFlow.first()
            val all = allowed + blocked
            if (whitelist) {
                fileExplorerStateHolder.noteDirectorySelections(all, emptySet())
                userPreferencesRepository.updateDirectorySelections(all, emptySet())
            } else {
                fileExplorerStateHolder.noteDirectorySelections(emptySet(), all)
                userPreferencesRepository.updateDirectorySelections(emptySet(), all)
            }
        }
    }

    fun loadDirectory(file: File) {
        fileExplorerStateHolder.loadDirectory(file)
    }

    fun selectStorage(index: Int) {
        fileExplorerStateHolder.selectStorage(index)
    }

    fun refreshAvailableStorages() {
        fileExplorerStateHolder.refreshAvailableStorages()
    }

    fun refreshCurrentDirectory() {
        fileExplorerStateHolder.refreshCurrentDirectory()
    }

    fun primeExplorer() {
        fileExplorerStateHolder.primeExplorerRoot()
    }

    fun openExplorer() {
        fileExplorerStateHolder.openExplorerRoot()
    }

    fun navigateUp() {
        fileExplorerStateHolder.navigateUp()
    }

    fun isAtRoot(): Boolean = fileExplorerStateHolder.isAtRoot()

    fun explorerRoot(): File = fileExplorerStateHolder.rootDirectory()

    fun setSetupComplete() {
        viewModelScope.launch {
            completeSetup(syncAfter = true)
        }
    }
    
    /**
     * Retry the initial sync if it failed.
     * Can be called from UI when user wants to retry after a failure.
     */
    fun retrySync() {
        viewModelScope.launch {
            syncManager.fullSync(deepScan = false)
        }
    }

    fun inspectBackupFile(uri: Uri) {
        if (_uiState.value.isInspectingBackup || _uiState.value.isRestoringBackup) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isInspectingBackup = true,
                    restorePlan = null,
                    backupTransferProgress = null
                )
            }
            val result = backupManager.inspectBackup(uri)
            result.fold(
                onSuccess = { plan ->
                    _uiState.update {
                        it.copy(
                            isInspectingBackup = false,
                            restorePlan = plan
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update { it.copy(isInspectingBackup = false) }
                    _events.send(
                        SetupEvent.Message(
                            context.getString(
                                R.string.backup_invalid_format,
                                error.localizedMessage ?: context.getString(R.string.error_unknown),
                            )
                        )
                    )
                }
            )
        }
    }

    fun updateRestorePlanSelection(selectedModules: Set<BackupSection>) {
        _uiState.update { state ->
            state.restorePlan?.let { plan ->
                state.copy(restorePlan = plan.copy(selectedModules = selectedModules))
            } ?: state
        }
    }

    fun clearRestorePlan() {
        _uiState.update {
            it.copy(
                restorePlan = null,
                isInspectingBackup = false,
                isRestoringBackup = false,
                backupTransferProgress = null
            )
        }
    }

    fun restoreFromPlan(uri: Uri) {
        val plan = _uiState.value.restorePlan ?: return
        if (plan.selectedModules.isEmpty() || _uiState.value.isRestoringBackup) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRestoringBackup = true,
                    backupTransferProgress = BackupTransferProgressUpdate(
                        operation = BackupOperationType.IMPORT,
                        step = 0,
                        totalSteps = 1,
                        title = context.getString(R.string.backup_restore_preparing_title),
                        detail = context.getString(R.string.backup_progress_starting_task),
                    )
                )
            }

            val result = backupManager.restore(uri, plan) { progress ->
                _uiState.update { state -> state.copy(backupTransferProgress = progress) }
            }

            when (result) {
                is RestoreResult.Success -> {
                    _events.send(SetupEvent.RestoreCompleted(context.getString(R.string.restore_completed_success)))
                }
                is RestoreResult.PartialFailure -> {
                    val canFinishSetup = result.succeeded.isNotEmpty() || !result.rolledBack
                    if (canFinishSetup) {
                        _events.send(
                            SetupEvent.RestoreCompleted(
                                context.getString(R.string.restore_completed_partial_issues),
                            )
                        )
                    } else {
                        _events.send(
                            SetupEvent.Message(
                                context.getString(
                                    R.string.restore_could_not_complete,
                                    result.failed.values.joinToString(),
                                ),
                            )
                        )
                    }
                }
                is RestoreResult.TotalFailure -> {
                    _events.send(SetupEvent.Message(context.getString(R.string.restore_failed_format, result.error)))
                }
            }

            _uiState.update {
                it.copy(
                    isRestoringBackup = false,
                    restorePlan = null,
                    backupTransferProgress = null
                )
            }
        }
    }

    private suspend fun completeSetup(syncAfter: Boolean) {
        userPreferencesRepository.setInitialSetupDone(true)
        if (syncAfter) {
            syncManager.fullSync(deepScan = false)
        }
    }
}
