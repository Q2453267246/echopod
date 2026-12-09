package com.echopod.data.podcast

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.echopod.core.common.result.DataError
import com.echopod.core.common.result.DataResult
import com.echopod.data.local.EchoPodDatabase
import com.echopod.data.playback.local.PlaybackProgressEntity
import com.echopod.data.podcast.remote.FeedRemoteDataSource
import com.echopod.data.podcast.remote.rss.RssFeed
import com.echopod.data.podcast.remote.rss.RssItem
import com.echopod.domain.podcast.model.FeedPreview
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/** 真实 Room（内存）+ 假网络，覆盖"预览不写库、订阅写库、重复订阅保留进度"。 */
@RunWith(AndroidJUnit4::class)
class PodcastRepositoryImplTest {

    private lateinit var db: EchoPodDatabase
    private lateinit var remote: FakeFeedRemoteDataSource
    private lateinit var repository: PodcastRepositoryImpl

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, com.echopod.data.local.EchoPodDatabase::class.java).build()
        remote = FakeFeedRemoteDataSource()
        repository = PodcastRepositoryImpl(db, db.podcastDao(), db.episodeDao(), remote)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun fetchFeed_doesNotWriteDatabase() = runTest {
        val preview = repository.fetchFeed(FEED_URL).success()

        Assert.assertEquals(2, preview.episodes.size)
        Assert.assertFalse(preview.isAlreadySubscribed)
        Assert.assertTrue(repository.observeSubscriptions().first().isEmpty())
    }

    @Test
    fun subscribe_showsUpInSubscriptionsAndLatest() = runTest {
        repository.subscribe(repository.fetchFeed(FEED_URL).success())

        val podcast = repository.observeSubscriptions().first().single()
        Assert.assertEquals("城市漫游者", podcast.title)
        Assert.assertTrue(podcast.isSubscribed)
        Assert.assertEquals(2, podcast.episodeCount)
        Assert.assertEquals(
            listOf("第 2 集", "第 1 集"),
            repository.observeLatestEpisodes(10).first().map { it.title })
    }

    @Test
    fun fetchFeed_afterSubscribe_marksAlreadySubscribed() = runTest {
        repository.subscribe(repository.fetchFeed(FEED_URL).success())

        Assert.assertTrue(repository.fetchFeed(FEED_URL).success().isAlreadySubscribed)
    }

    @Test
    fun subscribeAgain_keepsProgress() = runTest {
        val preview = repository.fetchFeed(FEED_URL).success()
        repository.subscribe(preview)
        val episodeId = preview.episodes.first().id
        db.playbackProgressDao().upsert(PlaybackProgressEntity(episodeId, 60_000, false, 1))

        repository.subscribe(repository.fetchFeed(FEED_URL).success())

        val recent = repository.observeRecentlyPlayed(10).first().single()
        Assert.assertEquals(60_000L, recent.progress?.positionMs)
    }

    @Test
    fun fetchFeed_failure_passesThrough() = runTest {
        remote.result = DataResult.Failure(DataError.Http(404))

        Assert.assertEquals(DataResult.Failure(DataError.Http(404)), repository.fetchFeed(FEED_URL))
    }

    private fun DataResult<FeedPreview>.success(): FeedPreview = (this as DataResult.Success).data

    private class FakeFeedRemoteDataSource : FeedRemoteDataSource {
        var result: DataResult<RssFeed> = DataResult.Success(
            RssFeed(
                title = "城市漫游者",
                author = "阿岚",
                description = "",
                artworkUrl = null,
                category = "文化",
                items = listOf(
                    item("1", "2026-11-23T12:00:00Z"),
                    item("2", "2026-12-07T12:00:00Z")
                ),
            ),
        )

        override suspend fun fetch(feedUrl: String): DataResult<RssFeed> = result

        private fun item(n: String, publishedAt: String) = RssItem(
            guid = n,
            title = "第 $n 集",
            publishedAt = Instant.parse(publishedAt),
            durationMs = 60_000,
            enclosureUrl = "https://example.com/$n.mp3",
            enclosureLength = null,
            number = n.toInt(),
            summary = "",
            showNotesHtml = null,
            chaptersUrl = null,
        )
    }

    private companion object {
        const val FEED_URL = "https://citywalker.example.com/feed.xml"
    }
}