package com.echopod.domain.podcast.usecase

import com.echopod.domain.podcast.repository.PodcastRepository
import javax.inject.Inject

/** 取消订阅：只把节目标记为未订阅，单集和收听进度都保留，重新订阅时进度还在。 */
class UnsubscribeUseCase @Inject constructor(private val repository: PodcastRepository) {

    suspend operator fun invoke(podcastId: String) {
        repository.unsubscribe(podcastId)
    }

}