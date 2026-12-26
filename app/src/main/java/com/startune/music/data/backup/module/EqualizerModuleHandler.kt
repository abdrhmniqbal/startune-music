package com.startune.music.data.backup.module

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.startune.music.data.backup.model.BackupSection
import com.startune.music.data.preferences.PreferenceBackupEntry
import com.startune.music.data.preferences.UserPreferencesRepository
import com.startune.music.di.BackupGson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EqualizerModuleHandler @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    @BackupGson private val gson: Gson
) : BackupModuleHandler {

    override val section = BackupSection.EQUALIZER

    override suspend fun export(): String = withContext(Dispatchers.IO) {
        gson.toJson(entries())
    }

    override suspend fun countEntries(): Int = withContext(Dispatchers.IO) {
        entries().size
    }

    /**
     * Stored equalizer entries, with the advanced audio keys filled in at their defaults when
     * they were never touched. That way a backup from this version always carries them, and
     * restoring it resets advanced audio exactly, while a backup from an older version (which
     * has none of them) is recognisable in [restore] and leaves them alone.
     */
    private suspend fun entries(): List<PreferenceBackupEntry> {
        val stored = userPreferencesRepository.exportPreferencesForBackup()
            .filter { it.key in EQUALIZER_KEYS }
        val present = stored.map { it.key }.toSet()
        val defaults = ADVANCED_DEFAULTS.filter { it.key !in present }
        return stored + defaults
    }

    override suspend fun snapshot(): String = export()

    override suspend fun restore(payload: String) = withContext(Dispatchers.IO) {
        val type = TypeToken.getParameterized(List::class.java, PreferenceBackupEntry::class.java).type
        val entries: List<PreferenceBackupEntry> = gson.fromJson(payload, type)
        // Older backups know nothing about advanced audio: clearing its keys for them would
        // silently reset parametric EQ, headphone correction and crossfeed on restore.
        val payloadKeys = entries.map { it.key }.toSet()
        val keysToClear = if (payloadKeys.any { it in ADVANCED_KEYS }) EQUALIZER_KEYS else LEGACY_KEYS
        userPreferencesRepository.clearPreferencesByKeys(keysToClear)
        if (entries.isNotEmpty()) {
            userPreferencesRepository.importPreferencesFromBackup(entries, clearExisting = false)
        }
    }

    override suspend fun rollback(snapshot: String) = restore(snapshot)

    companion object {
        private val LEGACY_KEYS = setOf(
            "custom_presets_json",
            "pinned_presets_json"
        )

        private val ADVANCED_KEYS = setOf(
            "parametric_eq_json",
            "headphone_correction_json",
            "crossfeed_enabled",
            "crossfeed_level"
        )

        val EQUALIZER_KEYS = LEGACY_KEYS + ADVANCED_KEYS

        /** Advanced audio at its defaults, for keys that were never stored. */
        private val ADVANCED_DEFAULTS = listOf(
            PreferenceBackupEntry(key = "parametric_eq_json", type = "string", stringValue = "{}"),
            PreferenceBackupEntry(key = "headphone_correction_json", type = "string", stringValue = "{}"),
            PreferenceBackupEntry(key = "crossfeed_enabled", type = "boolean", booleanValue = false),
            PreferenceBackupEntry(key = "crossfeed_level", type = "string", stringValue = "light")
        )
    }
}
