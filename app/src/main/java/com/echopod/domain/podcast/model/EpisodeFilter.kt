package com.echopod.domain.podcast.model

/**
 * 节目详情的单集筛选（"全部 / 未播放"两个 Chip）。
 *
 * "已下载""已收藏"依赖的功能还没做（第 8 周、第 9 周），到时在这里加。
 */
enum class EpisodeFilter {
    /** 全部单集 **/
    All,
    /** 没听完的单集：没有进度，或有进度但未听完。和 [Podcast.unplayedCount] 不同，不看发布时间。 */
    Unplayed;

    fun matches(episode: Episode): Boolean {
        return when(this) {
            EpisodeFilter.All -> true
            EpisodeFilter.Unplayed -> episode.progress?.isCompleted != true
        }
    }
}