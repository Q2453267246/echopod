package com.echopod.domain.playback.usecase

import com.echopod.domain.playback.repository.PlaybackRepository
import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * 打开 App 时恢复上次听的单集和位置，
 */
class RestoreLastPlayedUseCase @Inject constructor(
    private val continueListening: ObserveContinueListeningUseCase,
    private val playback: PlaybackRepository
) {
    suspend operator fun invoke() {
        val item = continueListening().first() ?: return
        playback.restore(item, item.episode.progress?.positionMs ?: 0L)
    }
}