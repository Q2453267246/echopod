package com.echopod.data.podcast.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.echopod.data.local.EchoPodDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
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
