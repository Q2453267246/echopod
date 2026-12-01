package com.echopod.domain.podcast.usecase

import com.echopod.domain.podcast.model.Podcast
import com.echopod.domain.podcast.respository.PodcastRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** 首页"我的订阅"：已订阅节目，最近有更新的排在前面。 */
class ObserveSubscriptionsUseCase @Inject constructor(
    private val podcasts: PodcastRepository
) {

    operator fun invoke(): Flow<List<Podcast>> =
        podcasts.observeSubscriptions().map { list ->
            list.sortedWith(compareByDescending<Podcast> { it.lastUpdatedAt }.thenBy { it.title })
        }

}