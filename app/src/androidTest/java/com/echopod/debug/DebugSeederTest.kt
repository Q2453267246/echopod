package com.echopod.debug

import android.content.res.AssetManager
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.echopod.core.common.result.DataResult
import com.echopod.data.local.EchoPodDatabase
import com.echopod.data.podcast.PodcastRepositoryImpl
import com.echopod.data.podcast.remote.FeedRemoteDataSource
import com.echopod.data.podcast.remote.rss.RssFeed
import com.echopod.data.podcast.remote.rss.RssParser
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/**
 * 用 App 里真实的 `assets/seed/` 样本 + 内存 Room 跑 [DebugSeeder]。
 * 不发广播、不碰设备上 App 的真实数据库。
 */
@RunWith(AndroidJUnit4::class)
class DebugSeederTest {

    private lateinit var db: EchoPodDatabase
    private lateinit var repository: PodcastRepositoryImpl
    private lateinit var seeder: DebugSeeder
    private lateinit var assets: AssetManager
    private lateinit var seedFiles: List<String>

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assets = context.assets
        seedFiles = assets.list(DebugSeeder.SEED_DIR).orEmpty().sorted()
        db = Room.inMemoryDatabaseBuilder(context, EchoPodDatabase::class.java).build()
        repository = PodcastRepositoryImpl(db, db.podcastDao(), db.episodeDao(), db.episodeNotesDao(), db.playbackProgressDao(), NoNetwork, clock)
        seeder = DebugSeeder(
            parser = RssParser(),
            repository = repository,
            progressDao = db.playbackProgressDao(),
            database = db,
            clock = clock,
        )
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun seed_subscribesEverySampleFeed() = runTest {
        assertTrue("assets/seed/ 下应该有样本", seedFiles.isNotEmpty())

        val count = seeder.seed(assets)

        val podcasts = repository.observeSubscriptions().first()
        assertEquals(seedFiles.size, count)
        assertEquals(seedFiles.map(DebugSeeder::seedFeedUrl).toSet(), podcasts.map { it.feedUrl }.toSet())
        assertTrue(podcasts.all { it.isSubscribed && it.episodeCount > 0 })
    }

    @Test
    fun seed_writesProgressForNewestEpisodeOfFirstFeed() = runTest {
        seeder.seed(assets)

        val firstPodcast = repository.observeSubscriptions().first()
            .single { it.feedUrl == DebugSeeder.seedFeedUrl(seedFiles.first()) }
        val newestOfFirst = repository.observeLatestEpisodes(Int.MAX_VALUE).first()
            .first { it.podcastId == firstPodcast.id }
        val recent = repository.observeRecentlyPlayed(10).first().single()
        val progress = requireNotNull(recent.progress)

        assertEquals(newestOfFirst.id, recent.id)
        assertEquals(recent.durationMs / 3, progress.positionMs)
        assertEquals(NOW, progress.lastPlayedAt)
    }

    @Test
    fun seed_twice_isIdempotent() = runTest {
        seeder.seed(assets)
        val podcastsOnce = repository.observeSubscriptions().first().map { it.id }.toSet()
        val episodesOnce = repository.observeLatestEpisodes(Int.MAX_VALUE).first().map { it.id }

        seeder.seed(assets)

        assertEquals(podcastsOnce, repository.observeSubscriptions().first().map { it.id }.toSet())
        assertEquals(episodesOnce, repository.observeLatestEpisodes(Int.MAX_VALUE).first().map { it.id })
        assertEquals(1, repository.observeRecentlyPlayed(10).first().size)
    }

    @Test
    fun trimLatest_thenRefresh_bringsBackOneNewEpisodePerPodcast() = runTest {
        seeder.seed(assets)
        val before = repository.observeSubscriptions().first().associateBy { it.id }

        val trimmed = seeder.trimLatest()
        // 刷新用另一个仓库实例：同一个数据库，但 feed 从 assets 读（debug 构建里由 SeedFeedInterceptor 做同样的事）
        val refresher = PodcastRepositoryImpl(db, db.podcastDao(), db.episodeDao(), db.episodeNotesDao(), db.playbackProgressDao(), AssetFeeds(assets), clock)
        val newCounts = before.keys.map { (refresher.refresh(it) as DataResult.Success).data }

        val after = repository.observeSubscriptions().first()
        assertEquals(seedFiles.size, trimmed)
        assertEquals(List(seedFiles.size) { 1 }, newCounts)
        assertTrue(after.all { it.hasNewEpisodes && it.unplayedCount == 1 })
        assertEquals(before.mapValues { it.value.episodeCount }, after.associate { it.id to it.episodeCount })
    }

    /** 按地址最后一段读 `assets/seed/` 里的样本，模拟 [SeedFeedInterceptor]。 */
    private class AssetFeeds(private val assets: AssetManager) : FeedRemoteDataSource {
        override suspend fun fetch(feedUrl: String): DataResult<RssFeed> {
            val file = feedUrl.substringAfterLast('/')
            return DataResult.Success(assets.open("${DebugSeeder.SEED_DIR}/$file").use(RssParser()::parse))
        }
    }

    /** 种子只读本地 assets，走到网络就是 bug。 */
    private object NoNetwork : FeedRemoteDataSource {
        override suspend fun fetch(feedUrl: String): DataResult<RssFeed> =
            error("DebugSeeder 不应该联网：$feedUrl")
    }

    private companion object {
        val NOW: Instant = Instant.parse("2026-12-09T08:00:00Z")
        val clock: Clock = Clock.fixed(NOW, ZoneOffset.UTC)
    }
}
