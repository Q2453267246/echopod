package com.echopod.domain.settings.repository

import com.echopod.domain.settings.model.AppSettings
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    /** 当前设置；没有存过的项取 [AppSettings] 的默认值。 */
    val settings: Flow<AppSettings>

    /** 原子地读取—修改—写回。 */
    suspend fun update(transform: (AppSettings) -> AppSettings)
}