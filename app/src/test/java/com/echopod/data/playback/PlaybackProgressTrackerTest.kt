package com.echopod.data.playback

import com.echopod.data.playback.player.PlayerMedia
import com.echopod.data.playback.player.PlayerState
import com.echopod.domain.playback.model.PlaybackProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** 进度写库规则：直接喂播放器状态序列，看每一步要写什么。 */
class PlaybackProgressTrackerTest {

    private val tracker = PlaybackProgressTracker()

    private fun media(id: String) = PlayerMedia(id, "p1", id, "节目", null, "", durationMs = 40 * MINUTE)

    private fun playing(id: String, positionMs: Long) =
        PlayerState(media(id), positionMs, 40 * MINUTE, playWhenReady = true, isPlaying = true)

    private fun feed(state: PlayerState) = tracker.onState(state, NOW)

    @Test
    fun whilePlaying_savesAboutEveryTenSeconds() {
        assertEquals(listOf(0L), feed(playing("a", 0)).map { it.positionMs })   // 开始播放先写一次
        assertTrue(feed(playing("a", 5_000)).isEmpty())
        assertTrue(feed(playing("a", 9_000)).isEmpty())
        assertEquals(listOf(10_000L), feed(playing("a", 10_000)).map { it.positionMs })
        assertTrue(feed(playing("a", 15_000)).isEmpty())
    }

    @Test
    fun pause_andSwitchEpisode_saveImmediately() {
        feed(playing("a", 0))
        val paused = feed(playing("a", 4_000).copy(playWhenReady = false, isPlaying = false))
        assertEquals(listOf(4_000L), paused.map { it.positionMs })

        feed(playing("a", 6_000))
        val switched = feed(playing("b", 0))
        assertEquals(listOf("a" to 6_000L, "b" to 0L), switched.map { it.episodeId to it.positionMs })
    }

    @Test
    fun ninetyFivePercentOrEnded_marksCompleted() {
        feed(playing("a", 0))
        assertFalse(feed(playing("a", 37 * MINUTE)).single().isCompleted)
        assertTrue(feed(playing("a", 38 * MINUTE)).single().isCompleted)      // 38 / 40 = 95%

        assertFalse(PlaybackProgress.isCompleted(positionMs = 60_000, durationMs = 0))  // 时长未知不算
        val ended = feed(playing("a", 38 * MINUTE + 1_000).copy(isPlaying = false, isEnded = true))
        assertTrue(ended.single().isCompleted)
    }

    @Test
    fun loadedButNeverPlayed_writesNothing() {
        val restored = PlayerState(media("a"), positionMs = 17 * MINUTE, durationMs = 40 * MINUTE)
        assertTrue(feed(restored).isEmpty())
        assertTrue(feed(restored.copy(positionMs = 30 * MINUTE)).isEmpty())   // 恢复后拖动、但没播
        assertEquals(listOf("b"), feed(playing("b", 0)).map { it.episodeId })  // 换集也不写 a
    }

    private companion object {
        const val MINUTE = 60_000L
        val NOW: Instant = Instant.parse("2026-12-29T08:00:00Z")
    }
}
