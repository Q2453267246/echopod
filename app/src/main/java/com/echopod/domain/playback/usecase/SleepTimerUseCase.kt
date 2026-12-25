package com.echopod.domain.playback.usecase

import com.echopod.domain.playback.model.SleepTimer
import com.echopod.domain.playback.model.SleepTimerOption
import com.echopod.domain.playback.repository.PlaybackRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/** 定时关闭：观察当前状态、设置 / 取消。计时由播放仓库负责（界面关了也要能停）。 */
class SleepTimerUseCase @Inject constructor(private val playback: PlaybackRepository) {
    operator fun invoke(): Flow<SleepTimer> = playback.sleepTimer

    suspend fun set(option: SleepTimerOption) = playback.setSleepTimer(option)
}
