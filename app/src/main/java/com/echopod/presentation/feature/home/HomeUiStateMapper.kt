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

/**
 * "继续收听"卡片就是播放器里这一集时，时间、进度条、剩余分钟换成播放器的实时位置（播放中每秒更新）。
 *
 * 数据库里的进度约 10 秒才写一次，只够恢复用，直接拿来显示会 10 秒跳一次。
 * 卡片是别的单集、或播放器里没有内容时原样返回，继续显示数据库里的进度。
 *
 * 只换 [HomeUiState.continueListening]，其余字段还是原来的对象，列表不用重算。
 */
internal fun HomeUiState.withLivePosition(nowPlaying: NowPlaying?): HomeUiState {
    val card = continueListening ?: return this
    if (nowPlaying?.episodeId != card.episodeId) return this
    // 播放器和 RSS 都没给出时长时 nowPlaying.durationMs 为 0，沿用卡片原来的
    val durationMs = if (nowPlaying.durationMs > 0) nowPlaying.durationMs else card.durationMs
    val positionMs = nowPlaying.positionMs
    return copy(
        continueListening = card.copy(
            progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
            positionMs = positionMs,
            durationMs = durationMs,
            remainingMinutes = roundedMinutes(durationMs - positionMs)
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