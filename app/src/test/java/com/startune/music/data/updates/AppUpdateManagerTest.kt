package com.startune.music.data.updates

import android.content.Context
import com.google.common.truth.Truth.assertThat
import com.startune.music.data.preferences.UserPreferencesRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test

class AppUpdateManagerTest {

    private val context: Context = mockk(relaxed = true)
    private val releasesRepository: GitHubReleasesRepository = mockk(relaxed = true)
    private val userPreferencesRepository: UserPreferencesRepository = mockk(relaxed = true)

    private fun createManager() = AppUpdateManager(
        context = context,
        releasesRepository = releasesRepository,
        userPreferencesRepository = userPreferencesRepository
    )

    @Test
    fun `checkNewVersionChangelog triggers once when installed version differs from last seen`() = runBlocking {
        val manager = createManager()
        every { userPreferencesRepository.lastSeenAppVersionFlow } returns flowOf("1.0.0")

        manager.checkNewVersionChangelog()
        delay(100)

        assertThat(manager.showNewVersionChangelog.value).isTrue()
        coVerify(exactly = 1) { userPreferencesRepository.setLastSeenAppVersion(manager.currentVersion) }

        manager.dismissNewVersionChangelog()
        assertThat(manager.showNewVersionChangelog.value).isFalse()

        // Subsequent call in same session is a no-op
        manager.checkNewVersionChangelog()
        delay(50)
        assertThat(manager.showNewVersionChangelog.value).isFalse()
    }

    @Test
    fun `checkNewVersionChangelog stays hidden when current version already seen`() = runBlocking {
        val manager = createManager()
        every { userPreferencesRepository.lastSeenAppVersionFlow } returns flowOf(manager.currentVersion)

        manager.checkNewVersionChangelog()
        delay(100)

        assertThat(manager.showNewVersionChangelog.value).isFalse()
        coVerify(exactly = 0) { userPreferencesRepository.setLastSeenAppVersion(any()) }
    }

    @Test
    fun `checkOnStartup does nothing when startup check preference is disabled`() = runBlocking {
        val manager = createManager()
        every { userPreferencesRepository.checkUpdatesOnStartupFlow } returns flowOf(false)

        manager.checkOnStartup()
        delay(100)

        assertThat(manager.pendingUpdate.value).isNull()
        coVerify(exactly = 0) { releasesRepository.checkForUpdate(any(), any()) }
    }

    @Test
    fun `checkOnStartup skips dismissed version but still reminds when previously notified`() = runBlocking {
        val update = AppUpdateInfo(
            currentVersion = "2.4.0",
            newVersion = "v2.5.0",
            releaseName = "v2.5.0",
            body = "Release notes",
            htmlUrl = "https://example.com/release",
            downloadUrl = "https://example.com/app.apk",
            apkFileName = "startune-v2.5.0.apk",
            prerelease = false
        )
        every { userPreferencesRepository.checkUpdatesOnStartupFlow } returns flowOf(true)
        every { userPreferencesRepository.includePrereleasesFlow } returns flowOf(false)
        every { userPreferencesRepository.appUpdateNotificationsEnabledFlow } returns flowOf(false)
        every { userPreferencesRepository.lastNotifiedUpdateVersionFlow } returns flowOf("v2.5.0")
        coEvery { releasesRepository.checkForUpdate(any(), false) } returns update

        // Skipped version stays hidden
        every { userPreferencesRepository.dismissedUpdateVersionFlow } returns flowOf("v2.5.0")
        val skippedManager = createManager()
        skippedManager.checkOnStartup()
        delay(100)
        assertThat(skippedManager.pendingUpdate.value).isNull()

        // Remind me later (not dismissed, even though already notified) still opens sheet
        every { userPreferencesRepository.dismissedUpdateVersionFlow } returns flowOf("")
        val remindManager = createManager()
        remindManager.checkOnStartup()
        delay(100)
        assertThat(remindManager.pendingUpdate.value).isEqualTo(update)
    }
}
