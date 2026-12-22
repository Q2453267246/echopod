package com.echopod.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.echopod.domain.settings.model.AppSettings
import com.echopod.domain.settings.model.ThemeMode
import com.echopod.domain.settings.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton


@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = dataStore.data.map { it.toSettings() }

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { prefs -> prefs.write(transform(prefs.toSettings())) }
    }


    private fun Preferences.toSettings(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            themeMode = this[Keys.themeMode]?.let { name ->
                ThemeMode.entries.find { it.name == name }
            } ?: defaults.themeMode,
            dynamicCoverColor = this[Keys.dynamicCoverColor] ?: defaults.dynamicCoverColor,
            defaultSpeed = this[Keys.defaultSpeed] ?: defaults.defaultSpeed,
            skipForwardSeconds = this[Keys.skipForwardSeconds] ?: defaults.skipForwardSeconds,
            skipBackSeconds = this[Keys.skipBackSeconds] ?: defaults.skipBackSeconds,
            autoPlayNext = this[Keys.autoPlayNext] ?: defaults.autoPlayNext,
            pauseOnHeadsetUnplug = this[Keys.pauseOnHeadsetUnplug] ?: defaults.pauseOnHeadsetUnplug,
            wifiOnlyDownload = this[Keys.wifiOnlyDownload] ?: defaults.wifiOnlyDownload,
            refreshIntervalHours = this[Keys.refreshIntervalHours] ?: defaults.refreshIntervalHours,
            autoDownloadNew = this[Keys.autoDownloadNew] ?: defaults.autoDownloadNew,
            notificationPermissionAsked = this[Keys.notificationPermissionAsked] ?: defaults.notificationPermissionAsked,
        )
    }

    private fun MutablePreferences.write(settings: AppSettings) {
        this[Keys.themeMode] = settings.themeMode.name
        this[Keys.dynamicCoverColor] = settings.dynamicCoverColor
        this[Keys.defaultSpeed] = settings.defaultSpeed
        this[Keys.skipForwardSeconds] = settings.skipForwardSeconds
        this[Keys.skipBackSeconds] = settings.skipBackSeconds
        this[Keys.autoPlayNext] = settings.autoPlayNext
        this[Keys.pauseOnHeadsetUnplug] = settings.pauseOnHeadsetUnplug
        this[Keys.wifiOnlyDownload] = settings.wifiOnlyDownload
        this[Keys.refreshIntervalHours] = settings.refreshIntervalHours
        this[Keys.autoDownloadNew] = settings.autoDownloadNew
        this[Keys.notificationPermissionAsked] = settings.notificationPermissionAsked
    }

    /** 键名一旦发布就不能改（改了等于丢掉用户的设置）。 */
    private object Keys {
        val themeMode = stringPreferencesKey("theme_mode")
        val dynamicCoverColor = booleanPreferencesKey("dynamic_cover_color")
        val defaultSpeed = floatPreferencesKey("default_speed")
        val skipForwardSeconds = intPreferencesKey("skip_forward_seconds")
        val skipBackSeconds = intPreferencesKey("skip_back_seconds")
        val autoPlayNext = booleanPreferencesKey("auto_play_next")
        val pauseOnHeadsetUnplug = booleanPreferencesKey("pause_on_headset_unplug")
        val wifiOnlyDownload = booleanPreferencesKey("wifi_only_download")
        val refreshIntervalHours = intPreferencesKey("refresh_interval_hours")
        val autoDownloadNew = booleanPreferencesKey("auto_download_new")

        val notificationPermissionAsked = booleanPreferencesKey("notification_permission_asked")
    }
}