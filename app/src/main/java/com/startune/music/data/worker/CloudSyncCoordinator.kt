package com.startune.music.data.worker

import com.startune.music.data.jellyfin.JellyfinRepository
import com.startune.music.data.navidrome.NavidromeAccounts
import javax.inject.Inject
import javax.inject.Singleton
import timber.log.Timber

@Singleton
class CloudSyncCoordinator @Inject constructor(
    private val jellyfinRepository: JellyfinRepository,
    private val navidromeAccounts: NavidromeAccounts
) {
    val needsActiveCloudSync: Boolean
        get() = false

    suspend fun syncUnifiedCloudLibraries() {
        syncJellyfinCache()
        syncNavidromeCache()
    }

    private suspend fun syncJellyfinCache() {
        if (!jellyfinRepository.isLoggedIn) return
        try {
            jellyfinRepository.syncUnifiedLibrarySongsFromJellyfinIfChanged()
            jellyfinRepository.syncFavorites()
        } catch (error: Exception) {
            Timber.tag(TAG).e(error, "Failed to sync Jellyfin cached data")
        }
    }

    private suspend fun syncNavidromeCache() {
        if (!navidromeAccounts.hasEnabledAccount) return
        try {
            navidromeAccounts.ensureReconciled()
            navidromeAccounts.enabledRepositories.forEach { repository ->
                try {
                    repository.syncUnifiedLibrarySongsFromNavidrome()
                } catch (error: Exception) {
                    Timber.tag(TAG).e(
                        error,
                        "Failed to sync Navidrome cached data for ${repository.accountId}"
                    )
                }
            }
        } catch (error: Exception) {
            Timber.tag(TAG).e(error, "Failed to sync Navidrome cached data")
        }
    }

    private companion object {
        private const val TAG = "CloudSyncCoordinator"
    }
}
