package com.echopod.presentation.feature.podcast

import com.echopod.core.common.time.relativeTimeOf
import com.echopod.core.common.time.roundedMinutes
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.EpisodeFilter
import com.echopod.domain.podcast.model.Podcast
import com.echopod.domain.podcast.model.UpdateFrequency
import com.echopod.presentation.feature.common.inProgressFraction
import com.echopod.presentation.feature.common.remainingMs
import java.time.Instant
import java.time.ZoneId

/**
 * domain → 节目详情界面状态。纯函数，[now]、[zone] 由调用方传入。
 *
 * @param episodes 节目的**全部**单集（从新到旧）：更新频率和"播放最新一集"不受筛选影响，所以筛选在这里做。
 * @param newEpisodeIds 这次打开详情之前就算"新"的单集；还没算出来时为空。
 * @param playingEpisodeId 正在播的单集；没在播（包括暂停）时为 null。
 */
internal fun buildPodcastDetailUiState(
    podcast: Podcast?,
    episodes: List<Episode>,
    filter: EpisodeFilter,
    isDescriptionExpanded: Boolean,
    newEpisodeIds: Set<String>,
    isUnsubscribeDialogVisible: Boolean,
    isClosed: Boolean,
    now: Instant,
    zone: ZoneId,
    playingEpisodeId: String? = null,
): PodcastDetailUiState = PodcastDetailUiState(
    isLoading = false,
    header = podcast?.toDetailPodcastHeader(episodes),
    filter = filter,
    episodes = episodes.filter(filter::matches).map {
        it.toItem(isNew = it.id in newEpisodeIds, isPlaying = it.id == playingEpisodeId, now = now, zone = zone)
    },
    latestEpisodeId = episodes.firstOrNull()?.id,
    isDescriptionExpanded = isDescriptionExpanded,
    isUnsubscribeDialogVisible = isUnsubscribeDialogVisible,
    isClosed = isClosed,
)

private fun Podcast.toDetailPodcastHeader(episodes:List<Episode>): PodcastHeader {
    return PodcastHeader(
        podcastId = id,
        title = title,
        author = author,
        category = category,
        artworkUrl = artworkUrl,
        feedUrl = feedUrl,
        description = description,
        episodeCount = episodeCount,
        updateFrequency = UpdateFrequency.from(episodes.map(Episode::publishedAt))
    )
}

private fun Episode.toItem(isNew: Boolean, isPlaying: Boolean, now: Instant, zone: ZoneId): PodcastEpisodeItem {
    val inProgress = inProgressFraction()
    return PodcastEpisodeItem(
        episodeId = id,
        title = title,
        published = relativeTimeOf(publishedAt, now, zone),
        durationMinutes = roundedMinutes(durationMs),
        remainingMinutes = inProgress?.let { roundedMinutes(remainingMs()) },
        listenProgress = inProgress,
        isPlayed = progress?.isCompleted == true,
        isNew = isNew,
        isPlaying = isPlaying,
    )
}