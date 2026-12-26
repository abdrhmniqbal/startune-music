package com.startune.music.data.backup.module

import com.google.common.truth.Truth.assertThat
import com.google.gson.Gson
import com.startune.music.data.preferences.PreferenceBackupEntry
import com.startune.music.data.preferences.UserPreferencesRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class EqualizerModuleHandlerTest {

    private val repository = mockk<UserPreferencesRepository>(relaxed = true)
    private val handler = EqualizerModuleHandler(repository, Gson())

    @Test
    fun export_fillsAdvancedDefaultsWhenNeverStored() = runTest {
        coEvery { repository.exportPreferencesForBackup() } returns listOf(
            PreferenceBackupEntry(key = "custom_presets_json", type = "string", stringValue = "[]"),
            PreferenceBackupEntry(key = "unrelated_key", type = "string", stringValue = "x"),
        )

        val payload = handler.export()

        assertThat(payload).contains("parametric_eq_json")
        assertThat(payload).contains("headphone_correction_json")
        assertThat(payload).contains("crossfeed_enabled")
        assertThat(payload).contains("crossfeed_level")
        assertThat(payload).doesNotContain("unrelated_key")
        assertThat(handler.countEntries()).isEqualTo(5)
    }

    @Test
    fun restore_oldBackupWithoutAdvancedKeys_leavesAdvancedAudioAlone() = runTest {
        val cleared = slot<Set<String>>()
        coEvery { repository.clearPreferencesByKeys(capture(cleared)) } returns Unit
        val oldPayload = Gson().toJson(
            listOf(PreferenceBackupEntry(key = "custom_presets_json", type = "string", stringValue = "[]"))
        )

        handler.restore(oldPayload)

        assertThat(cleared.captured).containsExactly("custom_presets_json", "pinned_presets_json")
    }

    @Test
    fun restore_newBackupWithAdvancedKeys_clearsEveryEqualizerKey() = runTest {
        val cleared = slot<Set<String>>()
        coEvery { repository.clearPreferencesByKeys(capture(cleared)) } returns Unit
        val newPayload = Gson().toJson(
            listOf(PreferenceBackupEntry(key = "crossfeed_enabled", type = "boolean", booleanValue = true))
        )

        handler.restore(newPayload)

        assertThat(cleared.captured).isEqualTo(EqualizerModuleHandler.EQUALIZER_KEYS)
        coVerify { repository.importPreferencesFromBackup(any(), clearExisting = false) }
    }
}
