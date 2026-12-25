package com.echopod.domain.playback.repository

import com.echopod.domain.playback.model.NowPlaying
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
}
