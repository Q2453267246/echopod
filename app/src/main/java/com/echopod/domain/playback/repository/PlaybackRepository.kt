package com.echopod.domain.playback.repository

import com.echopod.domain.playback.model.NowPlaying
import com.echopod.domain.podcast.model.EpisodeWithPodcast
import kotlinx.coroutines.flow.Flow

interface PlaybackRepository {
    val nowPlaying: Flow<NowPlaying?>
    /** 换成[item]，并且从[startPositionMs]开始播放 */
    suspend fun play(item: EpisodeWithPodcast, startPositionMs: Long)
    suspend fun togglePlayPause()
    suspend fun seekBy(seconds: Int)
}