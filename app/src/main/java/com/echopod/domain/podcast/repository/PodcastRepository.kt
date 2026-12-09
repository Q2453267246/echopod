package com.echopod.domain.podcast.repository

import com.echopod.core.common.result.DataResult
import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.model.Podcast
import kotlinx.coroutines.flow.Flow

interface PodcastRepository {

    /** 所有已订阅的节目；订阅、退订、刷新后重新发射。顺序不做保证，由 UseCase 排序。 */
    fun observeSubscriptions(): Flow<List<Podcast>>


    /** 拉取并解析 [feedUrl]，**不写库**。[feedUrl] 应该已经规范化（`FeedUrl.normalize`）。 */
    suspend fun fetchFeed(feedUrl: String): DataResult<FeedPreview>

    /** 把预览的节目和单集写入数据库并标记为已订阅；已有的收听进度保留。 */
    suspend fun subscribe(preview: FeedPreview)

}