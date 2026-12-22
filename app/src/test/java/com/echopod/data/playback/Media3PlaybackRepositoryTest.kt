package com.echopod.data.playback

import com.echopod.data.playback.player.FakePlayerController
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.EpisodeWithPodcast
import com.echopod.domain.podcast.model.Podcast
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * 播放仓库的翻译规则：播放器状态 → NowPlaying，domain 操作 → 播放器调用。
 * 播放器用内存里的假实现。
 */
class Media3PlaybackRepositoryTest {

    private val player = FakePlayerController()

    private val item = EpisodeWithPodcast(
        episode = Episode(
            id = "e1", podcastId = "p1", title = "在深夜写代码的人", publishedAt = Instant.EPOCH,
            durationMs = 40 * MINUTE, audioUrl = "https://example.com/e1.mp3",
        ),
        podcast = Podcast(
            id = "p1", feedUrl = "https://example.com/feed.xml", title = "夜航电台", author = "阿哲",
            artworkUrl = "https://example.com/cover.jpg", lastUpdatedAt = Instant.EPOCH,
        ),
    )

    private fun repository() = Media3PlaybackRepository(player)

    @Test
    fun emptyPlayer_nowPlayingIsNull_andControlsDoNothing() = runTest {
        val repository = repository()
        assertNull(repository.nowPlaying.first())

        repository.togglePlayPause()
        repository.seekBy(30)

        assertTrue(player.calls.isEmpty())
    }

    @Test
    fun play_loadsEpisode_andMapsStateToNowPlaying() = runTest {
        val repository = repository()
        repository.play(item, startPositionMs = 17 * MINUTE)

        assertEquals(listOf("setMedia:e1@${17 * MINUTE}"), player.calls)
        val nowPlaying = repository.nowPlaying.first()!!
        assertEquals("e1", nowPlaying.episodeId)
        assertEquals("夜航电台", nowPlaying.podcastTitle)
        assertEquals("https://example.com/cover.jpg", nowPlaying.artworkUrl)
        assertEquals(17f / 40f, nowPlaying.progress, 1e-4f)
        assertEquals(23, nowPlaying.remainingMinutes)
        assertTrue(nowPlaying.isPlaying)
    }

    @Test
    fun toggle_usesPlayWhenReady_andRestartsWhenEnded() = runTest {
        val repository = repository()
        repository.play(item, 0)
        player.state.update { it.copy(isPlaying = false) }   // 缓冲中：没出声，但按钮显示"暂停"
        assertTrue(repository.nowPlaying.first()!!.isPlaying)

        repository.togglePlayPause()
        assertFalse(repository.nowPlaying.first()!!.isPlaying)

        player.state.update { it.copy(positionMs = 40 * MINUTE, isEnded = true) }
        player.calls.clear()
        repository.togglePlayPause()
        assertEquals(listOf("seekTo:0", "play"), player.calls)
    }

    @Test
    fun seekBy_isRelative_andClampedToDuration() = runTest {
        val repository = repository()
        repository.play(item, startPositionMs = 10_000)

        repository.seekBy(-15)
        assertEquals(0L, repository.nowPlaying.first()!!.positionMs)

        repository.seekBy(30)
        assertEquals(30_000L, repository.nowPlaying.first()!!.positionMs)

        repository.seekBy(60 * 60)
        assertEquals(40 * MINUTE, repository.nowPlaying.first()!!.positionMs)
    }

    private companion object {
        const val MINUTE = 60_000L
    }
}
