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
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/**
 * 真实 Room（内存）+ 假网络，覆盖"预览不写库、订阅写库、重复订阅保留进度"，以及第 4 周的刷新合并规则。
 *
 * 时钟固定在 [NOW]（12/08）：样本的两集（11/23、12/07）都在订阅之前发布，订阅后未听数为 0。
 */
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
        repository = PodcastRepositoryImpl(db, db.podcastDao(), db.episodeDao(), db.episodeNotesDao(), db.playbackProgressDao(), remote, Clock.fixed(NOW, ZoneOffset.UTC))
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

    @Test
    fun refresh_newEpisode_setsDotAndUnplayedCount() = runTest {
        repository.subscribe(repository.fetchFeed(FEED_URL).success())
        val podcastId = repository.observeSubscriptions().first().single().id
        Assert.assertEquals(0, repository.observeSubscriptions().first().single().unplayedCount)

        remote.addItem("3", "2026-12-09T12:00:00Z")
        val result = repository.refresh(podcastId)

        val podcast = repository.observeSubscriptions().first().single()
        Assert.assertEquals(DataResult.Success(1), result)
        Assert.assertTrue(podcast.hasNewEpisodes)
        Assert.assertEquals(1, podcast.unplayedCount)
        Assert.assertEquals(3, podcast.episodeCount)
    }

    @Test
    fun refresh_keepsProgressSubscriptionAndExistingDot() = runTest {
        val preview = repository.fetchFeed(FEED_URL).success()
        repository.subscribe(preview)
        val podcastId = preview.podcast.id
        db.playbackProgressDao().upsert(PlaybackProgressEntity(preview.episodes.first().id, 60_000, false, 1))
        remote.addItem("3", "2026-12-09T12:00:00Z")
        repository.refresh(podcastId)

        // 第二次刷新没有新单集：圆点不会被清掉（只有打开节目详情才清）
        Assert.assertEquals(DataResult.Success(0), repository.refresh(podcastId))

        val podcast = repository.observeSubscriptions().first().single()
        Assert.assertTrue(podcast.isSubscribed)
        Assert.assertTrue(podcast.hasNewEpisodes)
        Assert.assertEquals(60_000L, repository.observeRecentlyPlayed(10).first().single().progress?.positionMs)
    }

    @Test
    fun refresh_failure_keepsCacheAndMarksFailed_untilNextSuccess() = runTest {
        repository.subscribe(repository.fetchFeed(FEED_URL).success())
        val podcastId = repository.observeSubscriptions().first().single().id
        val feed = remote.result

        remote.result = DataResult.Failure(DataError.Network)
        Assert.assertEquals(DataResult.Failure(DataError.Network), repository.refresh(podcastId))
        val failed = repository.observeSubscriptions().first().single()
        Assert.assertTrue(failed.isRefreshFailed)
        Assert.assertEquals(2, failed.episodeCount)

        remote.result = feed
        repository.refresh(podcastId)
        Assert.assertFalse(repository.observeSubscriptions().first().single().isRefreshFailed)
    }

    @Test
    fun refresh_episodeRemovedFromFeed_isKept() = runTest {
        repository.subscribe(repository.fetchFeed(FEED_URL).success())
        val podcastId = repository.observeSubscriptions().first().single().id

        remote.removeItem("1")
        repository.refresh(podcastId)

        Assert.assertEquals(2, repository.observeSubscriptions().first().single().episodeCount)
    }

    @Test
    fun getEpisode_returnsEpisodeWithProgressAndPodcast_orNull() = runTest {
        val preview = repository.fetchFeed(FEED_URL).success()
        repository.subscribe(preview)
        val episodeId = preview.episodes.first().id
        db.playbackProgressDao().upsert(PlaybackProgressEntity(episodeId, 60_000, false, 1))

        val item = repository.getEpisode(episodeId)!!

        Assert.assertEquals(episodeId, item.episode.id)
        Assert.assertEquals(60_000L, item.episode.progress?.positionMs)
        Assert.assertEquals("城市漫游者", item.podcast.title)
        Assert.assertNull(repository.getEpisode("missing"))
    }

    @Test
    fun notes_savedOnSubscribeAndRefresh_progressKept() = runTest {
        remote.setShowNotes("1", "<p>第一版</p>")
        val preview = repository.fetchFeed(FEED_URL).success()
        repository.subscribe(preview)
        val (latest, first) = preview.episodes.map { it.id }
        Assert.assertEquals("<p>第一版</p>", repository.observeNotes(first).first()?.showNotesHtml)
        Assert.assertNull(repository.observeNotes(latest).first())          // feed 没给：不写行

        db.playbackProgressDao().upsert(PlaybackProgressEntity(first, 60_000, false, 1))
        remote.setShowNotes("1", "<p>第二版</p>")
        repository.refresh(preview.podcast.id)

        Assert.assertEquals("<p>第二版</p>", repository.observeNotes(first).first()?.showNotesHtml)
        val item = repository.observeEpisode(first).first()!!
        Assert.assertEquals(60_000L, item.episode.progress?.positionMs)
        Assert.assertEquals("城市漫游者", item.podcast.title)
        Assert.assertNull(repository.observeEpisode("missing").first())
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

        /** 节目方发了新一集。 */
        fun addItem(n: String, publishedAt: String) {
            val feed = (result as DataResult.Success).data
            result = DataResult.Success(feed.copy(items = feed.items + item(n, publishedAt)))
        }

        /** 节目方下架了某一集。 */
        fun removeItem(n: String) {
            val feed = (result as DataResult.Success).data
            result = DataResult.Success(feed.copy(items = feed.items.filterNot { it.guid == n }))
        }

        /** 节目方改了某一集的 Show Notes。 */
        fun setShowNotes(n: String, html: String) {
            val feed = (result as DataResult.Success).data
            result = DataResult.Success(
                feed.copy(items = feed.items.map { if (it.guid == n) it.copy(showNotesHtml = html) else it }),
            )
        }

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
        val NOW: Instant = Instant.parse("2026-12-08T00:00:00Z")
    }
}