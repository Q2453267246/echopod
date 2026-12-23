package com.echopod.presentation.feature.home

import com.echopod.core.common.time.relativeTimeOf
import com.echopod.core.common.time.roundedMinutes
import com.echopod.core.designsystem.component.EpisodeStatus
import com.echopod.domain.playback.model.PlaybackProgress
import com.echopod.domain.podcast.model.EpisodeWithPodcast
import com.echopod.domain.podcast.model.Podcast
import com.echopod.presentation.feature.common.inProgressFraction
import com.echopod.presentation.feature.common.remainingMs
import java.time.Instant
import java.time.ZoneId

/** 正在播放的是哪一集、是否在播。 */
internal data class PlayingEpisode(val episodeId: String, val isPlaying: Boolean)

/**
 * domain 模型 → 首页界面状态。纯函数，[now] 与 [zone] 由调用方传入，方便单测固定时间。
 */
internal fun buildHomeUiState(
    subscriptions: List<Podcast>,
    latestEpisodes: List<EpisodeWithPodcast>,
    continueListening: EpisodeWithPodcast?,
    now: Instant,
    zone: ZoneId,
    playing: PlayingEpisode? = null
): HomeUiState {
    val episodes = latestEpisodes.map { it.toHomeEpisode(now, zone, playing) }
    return HomeUiState(
        isLoading = false,
        today = now.atZone(zone).toLocalDate(),
        updatedPodcastCount = subscriptions.count { it.hasNewEpisodes },
        newEpisodeCount = episodes.count { it.isNew },
        continueListening = continueListening?.toContinueListening(isPlaying = playing?.isPlaying == true && playing.episodeId == continueListening.episode.id),
        subscriptions = subscriptions.map {
            HomeSubscription(
                it.id,
                it.title,
                it.hasNewEpisodes,
                it.artworkUrl
            )
        },
        latestEpisodes = episodes,
    )
}

private fun EpisodeWithPodcast.toHomeEpisode(
    now: Instant,
    zone: ZoneId,
    playing: PlayingEpisode?
): HomeEpisode {
    val inProgress = episode.inProgressFraction()
    return HomeEpisode(
        episodeId = episode.id,
        title = episode.title,
        podcastTitle = podcast.title,
        published = relativeTimeOf(episode.publishedAt, now, zone),
        durationMinutes = roundedMinutes(episode.durationMs),
        remainingMinutes = inProgress?.let { roundedMinutes(episode.remainingMs()) },
        listenProgress = inProgress,
        status = episodeStatusOf(episode.progress, isPlaying = playing?.episodeId == episode.id),
        isNew = isNewEpisode(),
    )
}

/**
 * 新单集：节目有更新，这一集就是节目最新的一集（发布时间 = 节目的 `lastUpdatedAt`），而且还没听过。
 *
 * 现在没有"上次查看时间"，只能把"节目最新一集"当作新单集；阶段 10（后台刷新）记录每次刷新带来的单集后再改。
 */
private fun EpisodeWithPodcast.isNewEpisode(): Boolean =
    podcast.hasNewEpisodes &&
            episode.progress == null &&
            !episode.publishedAt.isBefore(podcast.lastUpdatedAt)

private fun EpisodeWithPodcast.toContinueListening(isPlaying: Boolean): HomeContinueListening {
    val position = episode.progress?.positionMs ?: 0
    return HomeContinueListening(
        episodeId = episode.id,
        podcastTitle = podcast.title,
        episodeNumber = episode.number,
        title = episode.title,
        progress = episode.inProgressFraction() ?: 0f,
        positionMs = position,
        durationMs = episode.durationMs,
        remainingMinutes = roundedMinutes(episode.remainingMs()),
        isPlaying = isPlaying
    )
}

/**
 * 单集在列表里显示哪个状态（优先级：播放中 › 已下载 › 下载中 › 已播放）。
 *
 * 现在只有收听进度这一个数据来源，所以只会得到 [EpisodeStatus.Played] 或 [EpisodeStatus.None]；
 * 阶段 4（播放中）、阶段 11（下载）再按优先级在这里加分支。
 */
internal fun episodeStatusOf(progress: PlaybackProgress?, isPlaying: Boolean): EpisodeStatus =
    when {
        isPlaying -> EpisodeStatus.Playing
        progress?.isCompleted == true -> EpisodeStatus.Played
        else -> EpisodeStatus.None
    }