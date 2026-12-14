package com.echopod.data.podcast.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.echopod.data.local.EchoPodDatabase
import com.echopod.data.playback.local.PlaybackProgressEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PodcastDaoTest {
    private lateinit var db: EchoPodDatabase
    private lateinit var podcastDao: PodcastDao
    private lateinit var episodeDao: EpisodeDao

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, EchoPodDatabase::class.java).build()
        podcastDao = db.podcastDao()
        episodeDao = db.episodeDao()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun observeSubscribed_onlySubscribed_withEpisodeCount() = runTest {
        podcastDao.upsert(podcast("a", subscribed = true))
        podcastDao.upsert(podcast("b", subscribed = false))
        episodeDao.upsertAll(listOf(episode("a1", "a", 1), episode("a2", "a", 2), episode("b1", "b", 3)))

        val result = podcastDao.observeSubscribed().first()

        assertEquals(listOf("a"), result.map { it.podcast.id })
        assertEquals(2, result.single().episodeCount)
    }

    @Test
    fun upsertPodcast_keepsEpisodes() = runTest {
        podcastDao.upsert(podcast("a", subscribed = false))
        episodeDao.upsertAll(listOf(episode("a1", "a", 1)))

        // 订阅时会再写一次节目；如果用 REPLACE，这一步会级联删掉单集
        podcastDao.upsert(podcast("a", subscribed = true))

        assertEquals(1, podcastDao.observeSubscribed().first().single().episodeCount)
    }

    @Test
    fun observeSubscribedById_unsubscribedOrUnknown_emitsNull() = runTest {
        podcastDao.upsert(podcast("a", subscribed = true))
        assertEquals("a", podcastDao.observeSubscribedById("a").first()?.podcast?.id)

        podcastDao.setSubscribed("a", subscribed = false)

        assertNull(podcastDao.observeSubscribedById("a").first())
        assertNull(podcastDao.observeSubscribedById("x").first())
    }

    @Test
    fun markViewed_clearsDotAndUnplayedCount() = runTest {
        podcastDao.upsert(podcast("a", subscribed = true).copy(hasNewEpisodes = true))
        db.episodeDao().upsertAll(listOf(episode("a1", "a", 10), episode("a2", "a", 20), episode("a3", "a", 30)))
        // 听完的不算未听
        db.playbackProgressDao().upsert(PlaybackProgressEntity("a3", 60_000, isCompleted = true, lastPlayedAt = 1))
        assertEquals(2, podcastDao.observeSubscribedById("a").first()!!.unplayedCount)

        podcastDao.markViewed("a", viewedAt = 15)

        val viewed = podcastDao.observeSubscribedById("a").first()!!
        assertFalse(viewed.podcast.hasNewEpisodes)
        assertEquals(15L, viewed.podcast.lastViewedAt)
        assertEquals(1, viewed.unplayedCount)    // 只剩 15 之后发布、没听完的 a2
    }

    @Test
    fun setSubscribed_false_hidesPodcast() = runTest {
        podcastDao.upsert(podcast("a", subscribed = true))

        podcastDao.setSubscribed("a", subscribed = false)

        assertTrue(podcastDao.observeSubscribed().first().isEmpty())
    }
}

internal fun podcast(id: String, subscribed: Boolean) = PodcastEntity(
    id = id,
    feedUrl = "https://example.com/$id.xml",
    title = "节目 $id",
    author = "主播",
    description = "",
    artworkUrl = null,
    category = null,
    lastUpdatedAt = 0,
    isSubscribed = subscribed,
    hasNewEpisodes = false,
)

internal fun episode(id: String, podcastId: String, publishedAt: Long) = EpisodeEntity(
    id = id,
    podcastId = podcastId,
    title = "单集 $id",
    summary = "",
    publishedAt = publishedAt,
    durationMs = 60_000,
    audioUrl = "https://example.com/$id.mp3",
    number = null,
    sizeBytes = null,
)
