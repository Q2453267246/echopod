package com.echopod.domain.podcast.usecase

import com.echopod.domain.podcast.model.EpisodeWithPodcast
import com.echopod.domain.podcast.repository.EpisodeRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveEpisodeUseCase @Inject constructor(private val repository: EpisodeRepository) {
    operator fun invoke(episodeId: String): Flow<EpisodeWithPodcast?> =
        repository.observeEpisode(episodeId)
}