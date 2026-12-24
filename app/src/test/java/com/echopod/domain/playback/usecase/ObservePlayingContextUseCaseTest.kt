package com.echopod.domain.playback.usecase

import com.echopod.data.playback.FakePlaybackRepository
import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.domain.playback.model.PlaybackProgress
import com.echopod.domain.playback.model.PlayingContext
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.Podcast
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

/** 全屏播放器的"第 N 期"和上一集 / 下一集：同一节目按发布时间，早一期 / 晚一期。 */
@OptIn(ExperimentalCoroutinesApi::class)
class ObservePlayingContextUseCaseTest {

    private val podcast = Podcast(id = "p1", feedUrl = "f", title = "夜航电台", author = "a", lastUpdatedAt = T0)

    private fun episode(number: Int) = Episode(
        id = "e$number", podcastId = "p1", title = "第 $number 期", number = number,
        publishedAt = T0.plusSeconds(number * 86_400L), durationMs = 60_000, audioUrl = "",
    )

    private val episodes = FakePodcastRepository(listOf(podcast), listOf(episode(87), episode(85), episode(86)))
    private val playback = FakePlaybackRepository(initial = null)
    private val observe = ObservePlayingContextUseCase(playback, episodes)

    @Test
    fun neighboursByPublishDate_andNullAtEnds() = runTest {
        val emitted = mutableListOf<PlayingContext?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { observe().collect { emitted += it } }
        assertNull(emitted.last())                              // 没在播

        playback.play(episodes.getEpisode("e86")!!, 0)
        assertEquals(Triple(86, "e85", "e87"), emitted.last()!!.let { Triple(it.episode.number, it.previousEpisodeId, it.nextEpisodeId) })

        playback.play(episodes.getEpisode("e87")!!, 0)
        assertNull(emitted.last()!!.nextEpisodeId)              // 最新一期没有下一集
    }

    @Test
    fun positionTicksAndProgressWrites_doNotReEmit() = runTest {
        val emitted = mutableListOf<PlayingContext?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { observe().collect { emitted += it } }
        playback.play(episodes.getEpisode("e86")!!, 0)
        val count = emitted.size

        playback.seekBy(10)                                     // 位置变化
        episodes.saveProgress(PlaybackProgress("e86", 10_000, false, T0))  // 进度写库

        assertEquals(count, emitted.size)
    }

    private companion object {
        val T0: Instant = Instant.parse("2026-09-01T00:00:00Z")
    }
}
