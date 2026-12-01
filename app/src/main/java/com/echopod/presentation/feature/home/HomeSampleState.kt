package com.echopod.presentation.feature.home

import com.echopod.data.podcast.SampleLibrary
import com.echopod.domain.podcast.model.EpisodeWithPodcast
import java.time.Instant
import java.time.ZoneId

/**
 * 预览与 UI 测试共用的首页状态：样本数据 + 固定时间（设计稿的"今天"，北京时间 11月24日 10:00）。
 *
 * 只给 `@Preview` 和 `androidTest` 用；运行时首页的数据来自 [HomeViewModel]，不经过这里。
 * 这里按 UseCase 的规则手动排好序，避免预览里收集 Flow。
 */
internal fun sampleHomeUiState(
    now: Instant = Instant.parse("2026-11-24T02:00:00Z"),
    zone: ZoneId = ZoneId.of("Asia/Shanghai"),
): HomeUiState {
    val library = SampleLibrary(now)
    val podcasts = library.podcasts.associateBy { it.id }
    val latest = library.episodes
        .sortedByDescending { it.publishedAt }
        .map { EpisodeWithPodcast(it, podcasts.getValue(it.podcastId)) }
    return buildHomeUiState(
        subscriptions = library.podcasts.sortedByDescending { it.lastUpdatedAt },
        latestEpisodes = latest,
        continueListening = latest.first { it.episode.id == "night-radio-87" },
        now = now,
        zone = zone,
    )
}