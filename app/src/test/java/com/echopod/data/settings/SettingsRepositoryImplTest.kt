package com.echopod.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.echopod.domain.settings.model.AppSettings
import com.echopod.domain.settings.model.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SettingsRepositoryImplTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun TestScope.repository(file: File = tmp.newFile("settings.preferences_pb").also { it.delete() }) =
        SettingsRepositoryImpl(PreferenceDataStoreFactory.create(scope = backgroundScope) { file })

    @Test
    fun empty_returnsDesignDefaults() = runTest {
        val settings = repository().settings.first()

        assertEquals(AppSettings(), settings)
        assertEquals(30, settings.skipForwardSeconds)
        assertEquals(15, settings.skipBackSeconds)
        assertEquals(6, settings.refreshIntervalHours)
    }

    @Test
    fun update_persistsChangedFields() = runTest {
        val repository = repository()

        repository.update { it.copy(themeMode = ThemeMode.Dark, defaultSpeed = 1.5f) }

        val settings = repository.settings.first()
        assertEquals(ThemeMode.Dark, settings.themeMode)
        assertEquals(1.5f, settings.defaultSpeed)
        assertEquals(AppSettings().skipForwardSeconds, settings.skipForwardSeconds)
    }
}