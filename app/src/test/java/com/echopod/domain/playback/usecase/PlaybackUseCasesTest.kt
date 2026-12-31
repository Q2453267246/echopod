package com.echopod.domain.playback.usecase

import com.echopod.data.playback.FakePlaybackRepository
import com.echopod.data.playback.Media3PlaybackRepository
import com.echopod.data.playback.player.FakePlayerController
import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.data.settings.FakeSettingsRepository
import com.echopod.domain.playback.model.PlaybackProgress
import com.echopod.domain.playback.model.PlaybackSpeed
import com.echopod.domain.playback.model.SleepTimer
import com.echopod.domain.playback.model.SleepTimerOption
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.Podcast
import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
import com.echopod.domain.settings.model.AppSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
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
    private val settings = FakeSettingsRepository(AppSettings(defaultSpeed = 1.5f))
    private val playEpisode = PlayEpisodeUseCase(episodes, playback, settings)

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
    fun playEpisode_atPosition_seeksAndAlwaysPlays() = runTest {
        playEpisode("half", startPositionMs = 5 * MINUTE)       // 换集：优先于存档的 17 分
        assertEquals(5 * MINUTE, playback.nowPlaying.first()!!.positionMs)

        playEpisode("half", startPositionMs = 9 * MINUTE)       // 正在播：只跳转，不暂停
        assertTrue(playback.nowPlaying.first()!!.isPlaying)

        playback.togglePlayPause()                              // 暂停着：跳转并开始播
        playEpisode("half", startPositionMs = 0)
        val nowPlaying = playback.nowPlaying.first()!!
        assertTrue(nowPlaying.isPlaying)
        assertEquals(0L, nowPlaying.positionMs)
    }

    /** 播完时 togglePlayPause 会回到开头，用真实的播放仓库确认跳转位置没有被它改掉。 */
    @Test
    fun playEpisode_atPosition_afterEnded_staysAtPosition() = runTest {
        val player = FakePlayerController()
        val playEpisode =
            PlayEpisodeUseCase(episodes, Media3PlaybackRepository(player, episodes, Clock.systemUTC(), backgroundScope), settings)
        playEpisode("new")
        player.state.update { it.copy(positionMs = it.durationMs, isPlaying = false, isEnded = true) }

        playEpisode("new", startPositionMs = 9 * MINUTE)

        assertEquals(9 * MINUTE, player.state.value.positionMs)
        assertTrue(player.state.value.playWhenReady)
        assertFalse(player.state.value.isEnded)
    }

    @Test
    fun playEpisode_unknownEpisode_doesNothing() = runTest {
        assertFalse(playEpisode("missing"))
        assertNull(playback.nowPlaying.first())
    }

    @Test
    fun restoreLastPlayed_loadsContinueListeningEpisodePaused_orNothing() = runTest {
        val continueListening = ObserveContinueListeningUseCase(episodes, episodes)

        RestoreLastPlayedUseCase(continueListening, playback, settings)()

        val restored = playback.nowPlaying.first()!!
        assertEquals("half", restored.episodeId)            // 最近收听、没听完的那一集
        assertEquals(17 * MINUTE, restored.positionMs)
        assertFalse(restored.isPlaying)
        assertEquals(1.5f, restored.speed)                  // 上次选的倍速

        val empty = FakePlaybackRepository(initial = null)
        val nothing = FakePodcastRepository(podcasts = listOf(podcast), episodes = listOf(episode("new")))
        RestoreLastPlayedUseCase(ObserveContinueListeningUseCase(nothing, nothing), empty, settings)()
        assertNull(empty.nowPlaying.first())
    }

    @Test
    fun restoreLastPlayed_keepsExistingPlaybackAndSpeed() = runTest {
        playEpisode("new")
        playback.setSpeed(1.8f)
        val before = playback.nowPlaying.first()

        RestoreLastPlayedUseCase(ObserveContinueListeningUseCase(episodes, episodes), playback, settings)()

        assertEquals(before, playback.nowPlaying.first())
    }

    @Test
    fun playEpisode_usesSpeedFromSettings_setSpeedSavesIt() = runTest {
        playEpisode("new")
        assertEquals(1.5f, playback.nowPlaying.first()!!.speed)

        SetPlaybackSpeedUseCase(playback, settings)(2.0f)
        assertEquals(2.0f, playback.nowPlaying.first()!!.speed)
        assertEquals(2.0f, settings.settings.first().defaultSpeed)

        playEpisode("half")                                  // 换集后还是 2.0
        assertEquals(2.0f, playback.nowPlaying.first()!!.speed)
    }

    @Test
    fun playbackSpeed_next_cyclesAndFallsBackToNormal() {
        assertEquals(1.2f, PlaybackSpeed.next(1.0f))
        assertEquals(0.8f, PlaybackSpeed.next(2.0f))
        assertEquals(1.0f, PlaybackSpeed.next(0.8f))        // 一圈回到 1.0
        assertEquals(1.0f, PlaybackSpeed.next(1.25f))       // 不在列表里
    }

    @Test
    fun sleepTimer_setAndObserve() = runTest {
        val sleepTimer = SleepTimerUseCase(playback)
        assertEquals(SleepTimer.Off, sleepTimer().first())

        sleepTimer.set(SleepTimerOption.EndOfEpisode)
        assertEquals(SleepTimer.Off, sleepTimer().first())

        playEpisode("new")
        sleepTimer.set(SleepTimerOption.EndOfEpisode)
        assertEquals(SleepTimer.EndOfEpisode, sleepTimer().first())
    }

    private companion object {
        const val MINUTE = 60_000L
        val T0: Instant = Instant.parse("2026-12-28T00:00:00Z")
    }
}
