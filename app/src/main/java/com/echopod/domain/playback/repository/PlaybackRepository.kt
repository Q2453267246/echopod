package com.echopod.domain.playback.repository

import com.echopod.domain.playback.model.NowPlaying
import com.echopod.domain.playback.model.SleepTimer
import com.echopod.domain.playback.model.SleepTimerOption
import com.echopod.domain.podcast.model.EpisodeWithPodcast
import kotlinx.coroutines.flow.Flow

interface PlaybackRepository {
    val nowPlaying: Flow<NowPlaying?>
    /** 换成[item]，并且从[startPositionMs]开始播放 */
    suspend fun play(item: EpisodeWithPodcast, startPositionMs: Long)

    /**
     * 冷启动的时候，将[item]载入到播放器,停留在[startPositionMs]，不自动播放。
     * 仅在播放器为空且成功载入时返回 true。
     */
    suspend fun restore(item: EpisodeWithPodcast, startPositionMs: Long): Boolean
    suspend fun togglePlayPause()

    /**
     * 跳到[positionMs]处
     */
    suspend fun seekTo(positionMs: Long)
    suspend fun seekBy(seconds: Int)

    suspend fun setSpeed(speed: Float)

    /** 定时关闭的状态；默认 [SleepTimer.Off]。 */
    val sleepTimer: Flow<SleepTimer>

    /** 设置或取消定时关闭；新的设置覆盖旧的。没有在播时选"本集结束"等于关闭。 */
    suspend fun setSleepTimer(option: SleepTimerOption)
}
