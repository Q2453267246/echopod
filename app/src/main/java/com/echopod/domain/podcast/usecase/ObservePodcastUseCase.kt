package com.echopod.domain.podcast.usecase

import com.echopod.domain.podcast.model.Podcast
import com.echopod.domain.podcast.repository.PodcastRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/** 观察一个**已订阅**的节目（带单集数、未听数）；不存在或已取消订阅时发射 `null`。 */
class ObservePodcastUseCase @Inject constructor(private val repository: PodcastRepository) {
    operator fun invoke(podcastId: String): Flow<Podcast?> = repository.observePodcast(podcastId)
}