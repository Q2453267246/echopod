package com.echopod.domain.podcast.usecase

import com.echopod.core.common.result.DataError
import com.echopod.core.common.result.DataResult
import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.model.Podcast
import com.echopod.domain.podcast.model.RefreshSummary
import com.echopod.domain.podcast.repository.PodcastRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class RefreshSubscriptionsUseCaseTest {

    @Test
    fun allSucceed_sumsNewEpisodes() = runTest {
        val repo = FakeRepository(ids = listOf("a", "b", "c"), results = mapOf("a" to ok(2), "b" to ok(0), "c" to ok(1)))

        val summary = RefreshSubscriptionsUseCase(repo)()

        assertEquals(RefreshSummary(podcastCount = 3, updatedPodcastCount = 2, newEpisodeCount = 3, failedPodcastCount = 0), summary)
        assertFalse(summary.allFailed)
    }

    @Test
    fun oneFailsOrThrows_othersStillRefreshed() = runTest {
        val repo = FakeRepository(
            ids = listOf("a", "b", "c"),
            results = mapOf("a" to DataResult.Failure(DataError.Http(500)), "c" to ok(1)),
            throwFor = setOf("b"),
        )

        val summary = RefreshSubscriptionsUseCase(repo)()

        assertEquals(setOf("a", "b", "c"), repo.refreshed.toSet())
        assertEquals(2, summary.failedPodcastCount)
        assertEquals(1, summary.newEpisodeCount)
        assertFalse(summary.allFailed)
    }

    @Test
    fun atMostFourAtTheSameTime() = runTest {
        val repo = FakeRepository(ids = (1..10).map { "p$it" }, delayMs = 100)

        val summary = RefreshSubscriptionsUseCase(repo)()

        assertEquals(10, repo.refreshed.size)
        assertEquals(RefreshSubscriptionsUseCase.MAX_CONCURRENT, repo.maxInFlight)
        assertEquals(0, summary.failedPodcastCount)
    }

    @Test
    fun noSubscriptions_noRequests() = runTest {
        val repo = FakeRepository(ids = emptyList())

        val summary = RefreshSubscriptionsUseCase(repo)()

        assertTrue(repo.refreshed.isEmpty())
        assertFalse(summary.allFailed)   // 没有订阅不算"全部失败"，首页不提示断网
    }

    private fun ok(newEpisodes: Int) = DataResult.Success(newEpisodes)

    /**
     * 只实现刷新用到的两个方法。[delayMs] 模拟网络耗时，记录同时进行的最大请求数。
     * 没在 [results] 里的节目默认成功、没有新单集。
     */
    private class FakeRepository(
        private val ids: List<String>,
        private val results: Map<String, DataResult<Int>> = emptyMap(),
        private val throwFor: Set<String> = emptySet(),
        private val delayMs: Long = 0,
    ) : PodcastRepository {
        val refreshed = mutableListOf<String>()
        var maxInFlight = 0
        private var inFlight = 0

        override fun observePodcast(podcastId: String): Flow<Podcast?> = error("不应该调用")
        override suspend fun markViewed(podcastId: String, at: Instant) = error("不应该调用")
        override suspend fun unsubscribe(podcastId: String) = error("不应该调用")

        override fun observeSubscriptions(): Flow<List<Podcast>> = flowOf(
            ids.map { Podcast(id = it, feedUrl = "https://example.com/$it.xml", title = it, author = "", lastUpdatedAt = Instant.EPOCH) },
        )

        override suspend fun refresh(podcastId: String): DataResult<Int> {
            refreshed += podcastId
            inFlight++
            maxInFlight = maxOf(maxInFlight, inFlight)
            try {
                delay(delayMs)
                if (podcastId in throwFor) throw IllegalStateException("解析器崩了")
                return results[podcastId] ?: DataResult.Success(0)
            } finally {
                inFlight--
            }
        }

        override suspend fun fetchFeed(feedUrl: String): DataResult<FeedPreview> = error("不应该调用")
        override suspend fun subscribe(preview: FeedPreview) = error("不应该调用")
    }
}
