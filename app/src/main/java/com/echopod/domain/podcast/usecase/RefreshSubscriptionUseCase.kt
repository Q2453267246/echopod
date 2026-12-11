package com.echopod.domain.podcast.usecase

import com.echopod.core.common.result.DataError
import com.echopod.core.common.result.DataResult
import com.echopod.domain.podcast.model.RefreshSummary
import com.echopod.domain.podcast.repository.PodcastRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import javax.inject.Inject

/**
 * 手动刷新全部订阅（首页、订阅页下拉 / 刷新按钮）。
 *
 * - 最多同时刷新 [MAX_CONCURRENT] 个节目，订阅很多时不会同时开几十个连接；
 * - 每个节目的失败单独记录，不影响其他节目（设计决定 4）：仓库返回的 [DataResult.Failure] 计入失败数，
 *   意外异常也按网络错误处理；只有取消会向上传播（用户离开页面时整次刷新一起停止）。
 */
class RefreshSubscriptionsUseCase @Inject constructor(
    private val repository: PodcastRepository,
) {

    suspend operator fun invoke(): RefreshSummary = coroutineScope {
        val podcasts = repository.observeSubscriptions().first()
        val semaphore = Semaphore(MAX_CONCURRENT)
        val results = podcasts.map { podcast ->
            async { semaphore.withPermit { refreshOne(podcast.id) } }
        }.awaitAll()
        val newCounts = results.filterIsInstance<DataResult.Success<Int>>().map { it.data }
        RefreshSummary(
            podcastCount = podcasts.size,
            updatedPodcastCount = newCounts.count { it > 0 },
            newEpisodeCount = newCounts.sum(),
            failedPodcastCount = results.count { it is DataResult.Failure },
        )
    }

    private suspend fun refreshOne(podcastId: String): DataResult<Int> =
        try {
            repository.refresh(podcastId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DataResult.Failure(DataError.Network)
        }

    companion object {
        const val MAX_CONCURRENT = 4
    }
}