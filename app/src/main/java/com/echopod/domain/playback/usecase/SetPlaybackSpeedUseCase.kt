package com.echopod.domain.playback.usecase

import com.echopod.domain.playback.repository.PlaybackRepository
import com.echopod.domain.settings.repository.SettingsRepository
import javax.inject.Inject

/**
 * 改倍速，并记进设置（`AppSettings.defaultSpeed`）：换集、杀进程重开后还是这个倍速
 * （PlayEpisodeUseCase、RestoreLastPlayedUseCase 载入单集后都会应用它）。
 */
class SetPlaybackSpeedUseCase @Inject constructor(
    private val playback: PlaybackRepository,
    private val settings: SettingsRepository,
) {
    suspend operator fun invoke(speed: Float) {
        playback.setSpeed(speed)
        settings.update { it.copy(defaultSpeed = speed) }
    }
}
