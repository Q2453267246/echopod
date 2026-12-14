package com.echopod.domain.podcast.repository

import com.echopod.core.common.result.DataResult
import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.model.Podcast
import kotlinx.coroutines.flow.Flow
import java.time.Instant

interface PodcastRepository {

    /** 所有已订阅的节目；订阅、退订、刷新后重新发射。顺序不做保证，由 UseCase 排序。 */
    fun observeSubscriptions(): Flow<List<Podcast>>

    /** 一个**已订阅**的节目（带单集数、未听数）；不存在或已取消订阅时发射 `null`。 */
    fun observePodcast(podcastId: String): Flow<Podcast?>

    /** 拉取并解析 [feedUrl]，**不写库**。[feedUrl] 应该已经规范化（`FeedUrl.normalize`）。 */
    suspend fun fetchFeed(feedUrl: String): DataResult<FeedPreview>

    /** 把预览的节目和单集写入数据库并标记为已订阅；已有的收听进度保留。 */
    suspend fun subscribe(preview: FeedPreview)

    /**
     * 重新拉取节目 [podcastId] 的 feed 并写库：已有单集只更新元数据（进度不动），新单集置更新圆点，
     * feed 里消失的单集不删除。失败时保留缓存、标记"刷新失败"，并原样返回错误。
     *
     * @return 本次新出现的单集数。
     */
    suspend fun refresh(podcastId: String): DataResult<Int>

    /**
     * 打开节目详情，把上次查看时间记为 [at]，清除更新圆点，之前发布的单集不再算"未听"
     */
    suspend fun markViewed(podcastId: String, at: Instant)

    /**
     * 取消订阅，只改订阅状态，单集和收听进度保留
     */
    suspend fun unsubscribe(podcastId: String)
}
