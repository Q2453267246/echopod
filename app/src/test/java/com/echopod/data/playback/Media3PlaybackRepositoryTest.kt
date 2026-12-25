package com.echopod.data.playback

import com.echopod.data.playback.player.FakePlayerController
import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.domain.playback.model.SleepTimer
import com.echopod.domain.playback.model.SleepTimerOption
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.EpisodeWithPodcast
import com.echopod.domain.podcast.model.Podcast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/**
 * 播放仓库的翻译规则：播放器状态 → NowPlaying，domain 操作 → 播放器调用；以及进度写库（周二）。
 * 播放器用内存里的假实现，写库用 Fake 节目仓库。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Media3PlaybackRepositoryTest {

    private val player = FakePlayerController()

    private val item = EpisodeWithPodcast(
        episode = Episode(
            id = "e1", podcastId = "p1", title = "在深夜写代码的人", publishedAt = Instant.EPOCH,
            durationMs = 40 * MINUTE, audioUrl = "https://example.com/e1.mp3", number = 87,
        ),
        podcast = Podcast(
            id = "p1", feedUrl = "https://example.com/feed.xml", title = "夜航电台", author = "阿哲",
            artworkUrl = "https://example.com/cover.jpg", lastUpdatedAt = Instant.EPOCH,
        ),
    )

    private val episodes = FakePodcastRepository(listOf(item.podcast), listOf(item.episode))

    /** 进度收集跑在 [TestScope.backgroundScope]，Unconfined：播放器状态一变就同步写库。 */
    private fun TestScope.repository() = Media3PlaybackRepository(
        player = player,
        episodes = episodes,
        clock = Clock.fixed(T1, ZoneOffset.UTC),
        scope = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)),
    )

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
        assertEquals(87, nowPlaying.episodeNumber)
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

    @Test
    fun playing_writesProgress_pausingWritesImmediately() = runTest {
        val repository = repository()
        repository.play(item, startPositionMs = 0)
        player.state.update { it.copy(positionMs = 10_000) }        // 播了 10 秒

        assertEquals(10_000L, savedProgress()?.positionMs)

        player.state.update { it.copy(positionMs = 14_000) }
        repository.togglePlayPause()                                  // 暂停：不到 10 秒也马上写
        assertEquals(14_000L, savedProgress()?.positionMs)
        assertEquals(T1, savedProgress()?.lastPlayedAt)
    }

    @Test
    fun restore_loadsPausedOnlyWhenPlayerEmpty_andDoesNotWriteProgress() = runTest {
        val repository = repository()

        repository.restore(item, startPositionMs = 17 * MINUTE)
        val restored = repository.nowPlaying.first()!!
        assertEquals(17 * MINUTE, restored.positionMs)
        assertFalse(restored.isPlaying)
        assertNull(savedProgress())                                   // 没播过，不写

        repository.restore(item.copy(episode = item.episode.copy(id = "other")), 0)
        assertEquals("e1", repository.nowPlaying.first()!!.episodeId) // 已经有内容，不替换
    }

    @Test
    fun setSpeed_isPassedToPlayer_andKeptAcrossEpisodes() = runTest {
        val repository = repository()
        repository.play(item, 0)
        repository.setSpeed(1.5f)
        assertEquals(1.5f, repository.nowPlaying.first()!!.speed)

        repository.play(item.copy(episode = item.episode.copy(id = "e2")), 0)
        assertEquals(1.5f, repository.nowPlaying.first()!!.speed)
    }

    @Test
    fun sleepTimer_minutes_pausesWhenTimeIsUp_andCanBeReplacedOrCancelled() = runTest {
        val repository = repository()
        repository.play(item, 0)

        repository.setSleepTimer(SleepTimerOption.Minutes(15))
        assertEquals(SleepTimer.At(T1.plusSeconds(15 * 60)), repository.sleepTimer.value)

        repository.setSleepTimer(SleepTimerOption.Minutes(30))       // 覆盖：15 分钟到点不暂停
        advanceTimeBy(15 * MINUTE + 1)
        assertTrue(repository.nowPlaying.first()!!.isPlaying)

        advanceTimeBy(15 * MINUTE)                                    // 30 分钟到点
        assertFalse(repository.nowPlaying.first()!!.isPlaying)
        assertEquals(SleepTimer.Off, repository.sleepTimer.value)

        repository.togglePlayPause()
        repository.setSleepTimer(SleepTimerOption.Minutes(15))
        repository.setSleepTimer(SleepTimerOption.Off)                // 取消
        advanceTimeBy(60 * MINUTE)
        assertTrue(repository.nowPlaying.first()!!.isPlaying)
    }

    @Test
    fun sleepTimer_endOfEpisode_pausesWhenEndedOrSwitched_offWhenNothingPlaying() = runTest {
        val repository = repository()
        repository.setSleepTimer(SleepTimerOption.EndOfEpisode)       // 没在播：等于关闭
        assertEquals(SleepTimer.Off, repository.sleepTimer.value)

        repository.play(item, 0)
        repository.setSleepTimer(SleepTimerOption.EndOfEpisode)
        assertEquals(SleepTimer.EndOfEpisode, repository.sleepTimer.value)
        player.state.update { it.copy(positionMs = 39 * MINUTE) }
        assertTrue(player.state.value.playWhenReady)

        player.state.update { it.copy(positionMs = 40 * MINUTE, isEnded = true, isPlaying = false) }
        assertFalse(player.state.value.playWhenReady)
        assertEquals(SleepTimer.Off, repository.sleepTimer.value)

        repository.play(item, 0)
        repository.setSleepTimer(SleepTimerOption.EndOfEpisode)
        repository.play(item.copy(episode = item.episode.copy(id = "e2")), 0) // 换集（第 6 周自动下一集）
        assertFalse(player.state.value.playWhenReady)
    }

    @Test
    fun completedEpisode_replayedBriefly_staysCompleted() = runTest {
        val repository = repository()
        repository.play(item, 0)
        player.state.update { it.copy(positionMs = 40 * MINUTE, isPlaying = false, isEnded = true) }
        assertTrue(savedProgress()!!.isCompleted)

        repository.togglePlayPause()                                  // 播完后又碰到播放：从头播
        player.state.update { it.copy(positionMs = 3_000) }
        repository.togglePlayPause()                                  // 马上暂停
        assertTrue(savedProgress()!!.isCompleted)

        repository.togglePlayPause()
        player.state.update { it.copy(positionMs = 13_000) }          // 真的重听
        assertEquals(13_000L to false, savedProgress()!!.let { it.positionMs to it.isCompleted })
    }

    @Test
    fun newEpisode_savesImmediately_andSeekingBackToStartIsSaved() = runTest {
        val repository = repository()
        repository.play(item, 0)                                      // 没听过的：一出声就写，"继续收听"马上换成它
        assertEquals(0L to false, savedProgress()!!.let { it.positionMs to it.isCompleted })

        player.state.update { it.copy(positionMs = 60_000) }
        repository.seekBy(-57)                                        // 听到一半拖回开头：照写
        assertEquals(3_000L, savedProgress()!!.positionMs)
    }

    private suspend fun savedProgress() = episodes.getEpisode("e1")?.episode?.progress

    private companion object {
        const val MINUTE = 60_000L
        val T1: Instant = Instant.parse("2026-12-29T08:00:00Z")
    }
}
