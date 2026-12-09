package com.echopod.domain.podcast.usecase

import com.echopod.core.common.result.DataError
import com.echopod.core.common.result.DataResult
import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.data.podcast.SampleLibrary
import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.repository.PodcastRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ImportUseCasesTest {

    private val library = SampleLibrary(Instant.parse("2026-12-07T12:00:00Z"))

    @Test
    fun preview_invalidInput_failsWithoutRequest() = runTest {
        var requested = false
        val repository = object : PodcastRepository by FakePodcastRepository(library) {
            override suspend fun fetchFeed(feedUrl: String): DataResult<FeedPreview> {
                requested = true
                error("不应该发请求")
            }
        }

        val result = PreviewFeedUseCase(repository)("不是地址")

        assertEquals(DataResult.Failure(DataError.InvalidUrl), result)
        assertTrue(!requested)
    }

    @Test
    fun preview_normalizesBeforeFetching() = runTest {
        var requestedUrl: String? = null
        val repository = object : PodcastRepository by FakePodcastRepository(library) {
            override suspend fun fetchFeed(feedUrl: String): DataResult<FeedPreview> {
                requestedUrl = feedUrl
                return DataResult.Failure(DataError.Network)
            }
        }

        PreviewFeedUseCase(repository)("  feed://example.com/feed.xml ")

        assertEquals("https://example.com/feed.xml", requestedUrl)
    }

    @Test
    fun subscribe_writesNewPodcast_skipsAlreadySubscribed() = runTest {
        val repository = FakePodcastRepository(emptyList(), emptyList())
        val podcast = library.podcasts.first().copy(isSubscribed = false)
        val subscribe = SubscribeUseCase(repository)

        subscribe(FeedPreview(podcast, emptyList(), isAlreadySubscribed = true))
        assertTrue(repository.observeSubscriptions().first().isEmpty())

        subscribe(FeedPreview(podcast, emptyList(), isAlreadySubscribed = false))
        assertEquals(listOf(podcast.id), repository.observeSubscriptions().first().map { it.id })
    }
}
