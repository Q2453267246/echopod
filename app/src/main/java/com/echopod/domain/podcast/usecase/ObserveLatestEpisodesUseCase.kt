package com.echopod.domain.podcast.usecase

import com.echopod.domain.podcast.model.EpisodeWithPodcast
import com.echopod.domain.podcast.respository.EpisodeRepository
import com.echopod.domain.podcast.respository.PodcastRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

/**
 * 首页"最新更新"：已订阅节目的最新单集，附带所属节目。
 *
 * 找不到所属节目（例如刚退订）的单集会被丢弃，避免页面显示没有封面和节目名的条目。
 */
class ObserveLatestEpisodesUseCase
@Inject
constructor(
    private val podcasts: PodcastRepository,
    private val episodes: EpisodeRepository
) {
    operator fun invoke(limit: Int = DEFAULT_LIMIT): Flow<List<EpisodeWithPodcast>> =
        combine(
            podcasts.observeSubscriptions(),
            episodes.observeLatestEpisodes(limit),
        ) { subscribed, latest ->
            val byId = subscribed.associateBy { it.id }
            latest.mapNotNull { episode ->
                byId[episode.podcastId]?.let { EpisodeWithPodcast(episode, it) }
            }
        }

    companion object {
        const val DEFAULT_LIMIT = 20
    }
}
