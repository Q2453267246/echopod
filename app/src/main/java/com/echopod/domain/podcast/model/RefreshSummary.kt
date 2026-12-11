package com.echopod.domain.podcast.model

/**
 * 一次"刷新全部订阅"的结果汇总。
 *
 * @param podcastCount 参与刷新的节目数。
 * @param updatedPodcastCount 有新单集的节目数。
 * @param newEpisodeCount 新单集总数。
 * @param failedPodcastCount 刷新失败的节目数（这些节目保留缓存）。
 */
data class RefreshSummary(
    val podcastCount: Int,
    val updatedPodcastCount: Int,
    val newEpisodeCount: Int,
    val failedPodcastCount: Int,
) {
    /** 有节目、并且全部失败：通常是断网，首页提示一次"显示的是缓存"。 */
    val allFailed: Boolean get() = podcastCount > 0 && failedPodcastCount == podcastCount
}