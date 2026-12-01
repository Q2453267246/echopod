package com.echopod.domain.podcast.model

/**
 * 单集 + 所属节目的复合模型：首页"最新更新"和"继续收听"都需要同时展示单集信息和所属节目信息（封面、来源行等）。
 *
 * @param episode 单集信息。
 * @param podcast 该单集所属的播客节目信息。
 */
data class EpisodeWithPodcast(
    val episode: Episode,
    val podcast: Podcast,
)