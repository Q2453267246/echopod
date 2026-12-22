package com.echopod.domain.settings.usecase

import com.echopod.domain.settings.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class NotificationPermissionAskedUseCase @Inject constructor(
    private val settings: SettingsRepository
) {
    operator fun invoke(): Flow<Boolean> =
        settings.settings.map { it.notificationPermissionAsked }.distinctUntilChanged()

    suspend fun markedAsked() = settings.update {
        it.copy(
            notificationPermissionAsked = true
        )
    }

}