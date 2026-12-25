package com.echopod.domain.playback.usecase

import com.echopod.domain.playback.repository.PlaybackRepository
import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
import com.echopod.domain.settings.repository.SettingsRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * 冷启动时恢复上次听的单集、位置和倍速。服务已有播放内容时保留当前状态。
 */
class RestoreLastPlayedUseCase @Inject constructor(
    private val continueListening: ObserveContinueListeningUseCase,
    private val playback: PlaybackRepository,
    private val settings: SettingsRepository,
) {
    suspend operator fun invoke() {
        val item = continueListening().first() ?: return
        if (playback.restore(item, item.episode.progress?.positionMs ?: 0L)) {
            playback.setSpeed(settings.settings.first().defaultSpeed)
        }
    }
}
