package com.startune.music.data.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import com.startune.music.data.navidrome.NavidromePlaylistWriteBack
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * Retries queued Navidrome playlist changes once the network is back. One unique job
 * for every account; each account's queue is flushed in order and stays separate.
 */
@HiltWorker
class NavidromePlaylistWriteBackWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val writeBack: NavidromePlaylistWriteBack
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result =
        when (writeBack.flushAll()) {
            NavidromePlaylistWriteBack.FlushResult.DONE -> Result.success()
            NavidromePlaylistWriteBack.FlushResult.RETRY ->
                if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
        }

    companion object {
        const val WORK_NAME = "navidrome_playlist_write_back"
        private const val MAX_RETRIES = 5

        fun request() = OneTimeWorkRequestBuilder<NavidromePlaylistWriteBackWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
    }
}
