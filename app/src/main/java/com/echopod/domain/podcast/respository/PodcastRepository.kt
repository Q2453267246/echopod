package com.echopod.domain.podcast.respository

import com.echopod.domain.podcast.model.Podcast
import kotlinx.coroutines.flow.Flow

interface PodcastRepository {

    /** 所有已订阅的节目；订阅、退订、刷新后重新发射。顺序不做保证，由 UseCase 排序。 */
    fun observeSubscriptions(): Flow<List<Podcast>>

}