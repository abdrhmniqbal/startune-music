package com.startune.music.data.worker

import android.content.Context
import android.content.pm.ServiceInfo
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.startune.music.data.navidrome.NavidromeAccounts
import com.startune.music.data.network.navidrome.SubsonicApiException
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import timber.log.Timber
import java.util.concurrent.TimeUnit

/**
 * Syncs one Navidrome account. Work is unique per account and tagged by account, so
 * disabling or removing an account cancels only its jobs. Jobs enqueued by the
 * single-server version carry no account id; they sync the migrated account, or do
 * nothing when there is none.
 */
@HiltWorker
class NavidromeSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val accounts: NavidromeAccounts
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val syncType = inputData.getString(KEY_SYNC_TYPE) ?: SYNC_TYPE_ALL
        val playlistId = inputData.getString(KEY_PLAYLIST_ID)
        val accountId = inputData.getString(KEY_ACCOUNT_ID) ?: accounts.legacyAccountId

        if (accountId == null) {
            Timber.d("NavidromeSyncWorker: No account to sync")
            return Result.success()
        }
        accounts.ensureReconciled()
        val repository = accounts.repository(accountId)
        if (repository == null || !repository.record.enabled) {
            Timber.d("NavidromeSyncWorker: Account $accountId is gone or switched off")
            return Result.success()
        }

        Timber.d(
            "NavidromeSyncWorker: Starting sync (account=$accountId, type=$syncType, " +
                "playlistId=$playlistId)"
        )
        return try {
            val result = when (syncType) {
                SYNC_TYPE_PLAYLISTS -> repository.syncPlaylists().map { }
                SYNC_TYPE_PLAYLIST_SONGS -> {
                    if (playlistId == null) {
                        kotlin.Result.success(Unit)
                    } else {
                        repository.syncPlaylistSongs(playlistId).map { }
                            .onSuccess { repository.syncUnifiedLibrarySongsFromNavidrome() }
                    }
                }
                else -> {
                    val accountName = repository.summary.displayName
                    runCatching {
                        setForeground(
                            ForegroundInfo(
                                NavidromeSyncNotification.NOTIFICATION_ID,
                                NavidromeSyncNotification.build(
                                    applicationContext, id, accountName, null, null
                                ),
                                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                            )
                        )
                    }
                    repository.syncAllPlaylistsAndSongs { progress, message ->
                        setProgressAsync(
                            workDataOf(
                                PROGRESS_VALUE to progress,
                                PROGRESS_MESSAGE to message,
                                KEY_ACCOUNT_ID to accountId
                            )
                        )
                        NavidromeSyncNotification.showProgress(
                            applicationContext,
                            id,
                            accountName,
                            (progress * 100).toInt(),
                            message
                        )
                    }.map { }
                }
            }
            result.fold(
                onSuccess = { Result.success() },
                onFailure = { error -> failureResult(error) }
            )
        } catch (e: Exception) {
            Timber.e(e, "NavidromeSyncWorker: Sync failed for account $accountId")
            failureResult(e)
        }
    }

    /**
     * Transient failures retry with backoff. Auth failures never retry: repeated failed
     * sign-ins can lock the user out of the server.
     */
    private fun failureResult(error: Throwable): Result {
        val isAuthError = error is SubsonicApiException && error.code in AUTH_ERROR_CODES
        return if (!isAuthError && runAttemptCount < MAX_RETRIES) {
            Result.retry()
        } else {
            Result.failure(workDataOf(ERROR_MESSAGE to error.message))
        }
    }

    companion object {
        /** Unique work name of the pre-multi-server worker; old jobs no-op or sync legacy. */
        const val WORK_NAME_ALL = "navidrome_sync_all"

        const val KEY_ACCOUNT_ID = "account_id"
        const val KEY_SYNC_TYPE = "sync_type"
        const val KEY_PLAYLIST_ID = "playlist_id"

        const val SYNC_TYPE_ALL = "all"
        const val SYNC_TYPE_PLAYLISTS = "playlists"
        const val SYNC_TYPE_PLAYLIST_SONGS = "playlist_songs"

        const val PROGRESS_VALUE = "progress_value"
        const val PROGRESS_MESSAGE = "progress_message"
        const val ERROR_MESSAGE = "error_message"

        private const val MAX_RETRIES = 3
        private val AUTH_ERROR_CODES = setOf(40, 44)

        fun workNameAll(accountId: String): String = "navidrome_sync_all_$accountId"

        fun workNamePlaylist(accountId: String, playlistId: String): String =
            "navidrome_sync_playlist_${accountId}_$playlistId"

        fun tagForAccount(accountId: String): String = "navidrome_sync_account_$accountId"

        private fun constraints(): Constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        fun startAllSync(accountId: String) = OneTimeWorkRequestBuilder<NavidromeSyncWorker>()
            .setInputData(
                workDataOf(
                    KEY_SYNC_TYPE to SYNC_TYPE_ALL,
                    KEY_ACCOUNT_ID to accountId
                )
            )
            .setConstraints(constraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag(tagForAccount(accountId))
            .build()

        fun startPlaylistSync(accountId: String, playlistId: String) =
            OneTimeWorkRequestBuilder<NavidromeSyncWorker>()
                .setInputData(
                    workDataOf(
                        KEY_SYNC_TYPE to SYNC_TYPE_PLAYLIST_SONGS,
                        KEY_ACCOUNT_ID to accountId,
                        KEY_PLAYLIST_ID to playlistId
                    )
                )
                .setConstraints(constraints())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .addTag(tagForAccount(accountId))
                .build()
    }
}
