package com.echopod.presentation.feature.home

import com.echopod.core.common.time.relativeTimeOf
import com.echopod.core.common.time.roundedMinutes
import com.echopod.core.designsystem.component.EpisodeStatus
import com.echopod.domain.playback.model.NowPlaying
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
        continueListening = continueListening?.toContinueListening(),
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

/**
 * "继续收听"卡片跟随播放器：播放器里有单集时就显示它，和底部的迷你播放器同时切换，位置播放中每秒更新。
 *
 * 不等数据库：新单集要等真正出声才写进度，之后约 10 秒写一次，只看数据库的话卡片会晚切换、10 秒跳一次。
 * 下面几种情况原样返回，继续显示数据库里最近没听完的一集：
 * - 播放器里没有内容；
 * - 这一集已经听完，也没有在播（和写库的"听完"规则一致）；
 * - 所属节目不在订阅里（和 `ObserveContinueListeningUseCase` 一致）。
 *
 * 只换 [HomeUiState.continueListening]，其余字段还是原来的对象，列表不用重算。
 */
internal fun HomeUiState.withNowPlaying(nowPlaying: NowPlaying?): HomeUiState {
    if (nowPlaying == null || subscriptions.none { it.podcastId == nowPlaying.podcastId }) return this
    val finished = !nowPlaying.isPlaying &&
        PlaybackProgress.isCompleted(nowPlaying.positionMs, nowPlaying.durationMs)
    if (finished) return this
    return copy(
        continueListening = HomeContinueListening(
            episodeId = nowPlaying.episodeId,
            podcastTitle = nowPlaying.podcastTitle,
            episodeNumber = nowPlaying.episodeNumber,
            title = nowPlaying.episodeTitle,
            progress = nowPlaying.progress,
            positionMs = nowPlaying.positionMs,
            durationMs = nowPlaying.durationMs,
            remainingMinutes = roundedMinutes(nowPlaying.durationMs - nowPlaying.positionMs),
            isPlaying = nowPlaying.isPlaying,
        )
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
        isPlaying = playing?.isPlaying == true && playing.episodeId == episode.id,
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

/** 数据库里的"继续收听"，播放器里没有这一集时才显示，所以总是没在播；在播的见 [withNowPlaying]。 */
private fun EpisodeWithPodcast.toContinueListening(): HomeContinueListening {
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