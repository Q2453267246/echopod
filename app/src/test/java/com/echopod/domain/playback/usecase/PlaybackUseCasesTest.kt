package com.echopod.domain.playback.usecase

import com.echopod.data.playback.FakePlaybackRepository
import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.domain.playback.model.PlaybackProgress
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.Podcast
import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** 播放相关 UseCase 的单测：Fake 播放仓库 + Fake 节目仓库，不需要 Hilt。 */
class PlaybackUseCasesTest {

    private val podcast = Podcast(
        id = "p1", feedUrl = "https://example.com/feed.xml", title = "夜航电台", author = "阿哲",
        artworkUrl = "https://example.com/cover.jpg", lastUpdatedAt = T0,
    )

    private fun episode(id: String, progress: PlaybackProgress? = null) = Episode(
        id = id, podcastId = "p1", title = "第 $id 期", publishedAt = T0, durationMs = 40 * MINUTE,
        audioUrl = "https://example.com/$id.mp3", progress = progress,
    )

    private val episodes = FakePodcastRepository(
        podcasts = listOf(podcast),
        episodes = listOf(
            episode("new"),
            episode("half", PlaybackProgress("half", 17 * MINUTE, isCompleted = false, lastPlayedAt = T0)),
            episode("done", PlaybackProgress("done", 39 * MINUTE, isCompleted = true, lastPlayedAt = T0)),
        ),
    )
    private val playback = FakePlaybackRepository(initial = null)
    private val playEpisode = PlayEpisodeUseCase(episodes, playback)

    @Test
    fun observeNowPlaying_emitsRepositoryValue() = runTest {
        val nowPlaying = ObserveNowPlayingUseCase(FakePlaybackRepository())().first()!!

        assertEquals("夜航电台", nowPlaying.podcastTitle)
        assertEquals(17f / 40f, nowPlaying.progress, 1e-4f)
        assertEquals(23, nowPlaying.remainingMinutes)
    }

    @Test
    fun toggleAndSeek_updateNowPlaying_seekClampsToDuration() = runTest {
        val repository = FakePlaybackRepository()

        TogglePlaybackUseCase(repository)()
        assertFalse(repository.nowPlaying.first()!!.isPlaying)

        SeekPlaybackUseCase(repository)(10 * 60 * 60)
        assertEquals(1f, repository.nowPlaying.first()!!.progress, 0f)
        SeekPlaybackUseCase(repository)(-10 * 60 * 60)
        assertEquals(0L, repository.nowPlaying.first()!!.positionMs)
    }

    @Test
    fun playEpisode_resumesFromSavedPosition_orStartsOverWhenCompleted() = runTest {
        assertTrue(playEpisode("half"))
        assertEquals(17 * MINUTE, playback.nowPlaying.first()!!.positionMs)

        playEpisode("done")
        assertEquals(0L, playback.nowPlaying.first()!!.positionMs)

        playEpisode("new")
        val nowPlaying = playback.nowPlaying.first()!!
        assertEquals("new", nowPlaying.episodeId)
        assertEquals(0L, nowPlaying.positionMs)
        assertEquals("https://example.com/cover.jpg", nowPlaying.artworkUrl)
    }

    @Test
    fun playEpisode_sameEpisode_togglesWithoutReloading() = runTest {
        playEpisode("half")
        SeekPlaybackUseCase(playback)(60)           // 播放器位置已经离开存档位置

        playEpisode("half")

        val nowPlaying = playback.nowPlaying.first()!!
        assertFalse(nowPlaying.isPlaying)
        assertEquals(18 * MINUTE, nowPlaying.positionMs)   // 没有跳回 17 分
    }

    @Test
    fun playEpisode_unknownEpisode_doesNothing() = runTest {
        assertFalse(playEpisode("missing"))
        assertNull(playback.nowPlaying.first())
    }

    @Test
    fun restoreLastPlayed_loadsContinueListeningEpisodePaused_orNothing() = runTest {
        val continueListening = ObserveContinueListeningUseCase(episodes, episodes)

        RestoreLastPlayedUseCase(continueListening, playback)()

        val restored = playback.nowPlaying.first()!!
        assertEquals("half", restored.episodeId)            // 最近收听、没听完的那一集
        assertEquals(17 * MINUTE, restored.positionMs)
        assertFalse(restored.isPlaying)

        val empty = FakePlaybackRepository(initial = null)
        val nothing = FakePodcastRepository(podcasts = listOf(podcast), episodes = listOf(episode("new")))
        RestoreLastPlayedUseCase(ObserveContinueListeningUseCase(nothing, nothing), empty)()
        assertNull(empty.nowPlaying.first())
    }

    private companion object {
        const val MINUTE = 60_000L
        val T0: Instant = Instant.parse("2026-12-28T00:00:00Z")
    }
}
