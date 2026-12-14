package com.echopod.domain.podcast.usecase

import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.EpisodeFilter
import com.echopod.domain.podcast.repository.EpisodeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** 一个节目的单集（带收听进度），按 [filter] 过滤，按发布时间从新到旧。 */
class ObserveEpisodesUseCase @Inject constructor(private val episodeRepository: EpisodeRepository) {

    operator fun invoke(podcastId: String, filter: EpisodeFilter = EpisodeFilter.All): Flow<List<Episode>> =
        episodeRepository.observeEpisodes(podcastId).map { episodes ->
            episodes.filter(filter::matches).sortedByDescending { it.publishedAt }
        }
}