package com.echopod.data.podcast.local

import com.echopod.data.playback.local.PlaybackProgressEntity
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.Podcast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class PodcastLocalMappersTest {

    @Test
    fun podcast_roundTrip_keepsAllStoredFields() {
        val podcast = Podcast(
            id = "p1",
            feedUrl = "https://example.com/feed.xml",
            title = "城市漫游者",
            author = "阿岚",
            description = "简介",
            artworkUrl = "https://example.com/cover.jpg",
            category = "文化",
            episodeCount = 58,
            lastUpdatedAt = Instant.ofEpochMilli(1_700_000_000_000),
            isSubscribed = true,
            hasNewEpisodes = true,
        )

        // episodeCount 不存列，由查询统计后传回来
        val restored = PodcastWithEpisodeCount(podcast.toEntity(), episodeCount = 58).toDomain()

        assertEquals(podcast, restored)
    }

    @Test
    fun episode_roundTrip_withProgress() {
        val episode = Episode(
            id = "e1",
            podcastId = "p1",
            title = "第 88 期",
            publishedAt = Instant.ofEpochMilli(1_700_000_000_000),
            durationMs = 3_600_000,
            audioUrl = "https://example.com/88.mp3",
            summary = "简介",
            number = 88,
            sizeBytes = 1024,
        )
        val progress = PlaybackProgressEntity(
            episodeId = "e1",
            positionMs = 1_000,
            isCompleted = false,
            lastPlayedAt = 1_700_000_100_000,
        )

        val restored = EpisodeWithProgress(episode.toEntity(), progress).toDomain()

        assertEquals(episode.copy(progress = progress.toDomain()), restored)
        assertEquals(Instant.ofEpochMilli(1_700_000_100_000), restored.progress?.lastPlayedAt)
    }

    @Test
    fun storedHttpAddresses_areReadAsHttps() {
        val podcast = PodcastEntity(
            id = "p1",
            feedUrl = "https://example.com/feed.xml",
            title = "城市漫游者",
            author = "阿岚",
            description = "",
            artworkUrl = "http://example.com/cover.jpg",
            category = null,
            lastUpdatedAt = 0,
            isSubscribed = true,
            hasNewEpisodes = false,
        )
        val episode = EpisodeEntity(
            id = "e1",
            podcastId = "p1",
            title = "第 88 期",
            summary = "",
            publishedAt = 0,
            durationMs = 0,
            audioUrl = "http://example.com/88.mp3",
            number = null,
            sizeBytes = null,
        )

        assertEquals("https://example.com/cover.jpg", podcast.toDomain().artworkUrl)
        assertNull(podcast.copy(artworkUrl = null).toDomain().artworkUrl)
        assertEquals("https://example.com/88.mp3", episode.toDomain().audioUrl)
    }
}
