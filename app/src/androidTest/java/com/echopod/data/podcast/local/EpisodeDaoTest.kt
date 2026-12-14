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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EpisodeDaoTest {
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
    fun observeLatest_subscribedOnly_newestFirst_limited() = runTest {
        podcastDao.upsert(podcast("a", subscribed = true))
        podcastDao.upsert(podcast("b", subscribed = false))
        episodeDao.upsertAll(
            listOf(episode("a1", "a", 1), episode("a2", "a", 2), episode("a3", "a", 3), episode("b9", "b", 9)),
        )

        val latest = episodeDao.observeLatest(limit = 2).first()

        assertEquals(listOf("a3", "a2"), latest.map { it.episode.id })
    }

    @Test
    fun observeLatest_joinsProgress() = runTest {
        podcastDao.upsert(podcast("a", subscribed = true))
        episodeDao.upsertAll(listOf(episode("a1", "a", 1), episode("a2", "a", 2)))
        db.playbackProgressDao().upsert(progress("a1", lastPlayedAt = 10))

        val latest = episodeDao.observeLatest(limit = 10).first().associateBy { it.episode.id }

        assertEquals(30_000L, latest.getValue("a1").progress?.positionMs)
        assertNull(latest.getValue("a2").progress)
    }

    @Test
    fun upsertAll_again_keepsProgress() = runTest {
        podcastDao.upsert(podcast("a", subscribed = true))
        episodeDao.upsertAll(listOf(episode("a1", "a", 1)))
        db.playbackProgressDao().upsert(progress("a1", lastPlayedAt = 10))

        // 刷新时同一集会再写一次（标题可能改了）
        episodeDao.upsertAll(listOf(episode("a1", "a", 1).copy(title = "新标题")))

        val recent = episodeDao.observeRecentlyPlayed(limit = 10).first().single()
        assertEquals("新标题", recent.episode.title)
        assertEquals(30_000L, recent.progress?.positionMs)
    }

    @Test
    fun observeRecentlyPlayed_newestPlayedFirst() = runTest {
        podcastDao.upsert(podcast("a", subscribed = true))
        episodeDao.upsertAll(listOf(episode("a1", "a", 1), episode("a2", "a", 2), episode("a3", "a", 3)))
        db.playbackProgressDao().upsert(progress("a1", lastPlayedAt = 20))
        db.playbackProgressDao().upsert(progress("a2", lastPlayedAt = 10))

        val recent = episodeDao.observeRecentlyPlayed(limit = 10).first()

        assertEquals(listOf("a1", "a2"), recent.map { it.episode.id })
    }

    @Test
    fun observeByPodcast_thisPodcastOnly_newestFirst_withProgress_evenIfUnsubscribed() = runTest {
        podcastDao.upsert(podcast("a", subscribed = false))
        podcastDao.upsert(podcast("b", subscribed = true))
        episodeDao.upsertAll(listOf(episode("a1", "a", 1), episode("a2", "a", 2), episode("b1", "b", 3)))
        db.playbackProgressDao().upsert(progress("a1", lastPlayedAt = 10))

        val episodes = episodeDao.observeByPodcast("a").first()

        assertEquals(listOf("a2", "a1"), episodes.map { it.episode.id })
        assertEquals(30_000L, episodes.last().progress?.positionMs)
        assertNull(episodes.first().progress)
    }

    @Test
    fun deletePodcast_cascadesToEpisodesAndProgress() = runTest {
        podcastDao.upsert(podcast("a", subscribed = true))
        episodeDao.upsertAll(listOf(episode("a1", "a", 1)))
        db.playbackProgressDao().upsert(progress("a1", lastPlayedAt = 10))

        db.openHelper.writableDatabase.execSQL("DELETE FROM podcasts WHERE id = 'a'")

        assertTrue(episodeDao.observeRecentlyPlayed(limit = 10).first().isEmpty())
        assertTrue(episodeDao.observeLatest(limit = 10).first().isEmpty())
    }

    private fun progress(episodeId: String, lastPlayedAt: Long) = PlaybackProgressEntity(
        episodeId = episodeId,
        positionMs = 30_000,
        isCompleted = false,
        lastPlayedAt = lastPlayedAt,
    )
}
