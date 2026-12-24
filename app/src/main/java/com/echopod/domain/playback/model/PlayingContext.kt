package com.echopod.domain.playback.model

import com.echopod.domain.podcast.model.Episode

/**
 * 正在播放的这一集的上下文
 */
data class PlayingContext(
    val episode: Episode,
    val previousEpisodeId: String?,
    val nextEpisodeId: String?
)