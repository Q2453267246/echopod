package com.echopod.presentation.feature.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.domain.playback.model.PlayingContext
import com.echopod.domain.playback.model.SleepTimer
import com.echopod.domain.playback.model.SleepTimerOption
import com.echopod.domain.podcast.model.Chapter
import com.echopod.domain.podcast.model.Episode
import com.echopod.testing.SampleNowPlaying
import com.echopod.testing.str
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FullPlayerTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = PlayingContext(
        episode = Episode(
            id = SampleNowPlaying.episodeId, podcastId = SampleNowPlaying.podcastId,
            title = SampleNowPlaying.episodeTitle, publishedAt = Instant.EPOCH,
            durationMs = SampleNowPlaying.durationMs, audioUrl = "", number = 87,
            summary = "今晚聊聊深夜写代码的人。",
        ),
        previousEpisodeId = "e86",
        nextEpisodeId = null,
    )

    private val events = mutableListOf<PlayerEvent>()

    private fun setPlayer(
        context: PlayingContext? = this.context,
        sleepTimer: SleepTimer = SleepTimer.Off,
        layout: PlayerLayout = PlayerLayout.Compact,
    ) = rule.setContent {
        EchoPodTheme {
            FullPlayer(SampleNowPlaying, context, onEvent = { events += it }, sleepTimer = sleepTimer, layout = layout)
        }
    }

    private val speedDescription get() = str(R.string.player_speed_description, "1.2")

    @Test
    fun showsTitleSourceAndTimes() {
        setPlayer()

        rule.onNodeWithText(SampleNowPlaying.episodeTitle).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.player_source, "夜航电台", 87)).assertIsDisplayed()
        rule.onNodeWithText("23:00").assertIsDisplayed()                                   // 位置
        rule.onNodeWithText(str(R.string.player_remaining_time, "23:00")).assertIsDisplayed() // 剩余
    }

    @Test
    fun episodeButtons_enabledByNeighbours_andControlsSendEvents() {
        setPlayer()

        rule.onNodeWithContentDescription(str(R.string.player_previous)).assertIsEnabled().performClick()
        rule.onNodeWithContentDescription(str(R.string.player_next)).assertIsNotEnabled()
        rule.onNodeWithContentDescription(str(R.string.player_pause)).performClick()
        rule.onNodeWithContentDescription(str(R.string.player_seek_back, 15)).performClick()
        rule.onNodeWithContentDescription(str(R.string.player_seek_forward, 30)).performClick()
        rule.onNodeWithContentDescription(str(R.string.player_collapse)).performClick()

        assertEquals(
            listOf(PlayerEvent.Previous, PlayerEvent.TogglePlay, PlayerEvent.SeekBack, PlayerEvent.SeekForward, PlayerEvent.Close),
            events,
        )
    }

    @Test
    fun seekBar_ignoresPlaybackTicksDuringDrag_andSeeksOnceOnRelease() {
        val playing = mutableStateOf(SampleNowPlaying)
        rule.setContent {
            EchoPodTheme { FullPlayer(playing.value, context, onEvent = { events += it }) }
        }
        val bar = rule.onNodeWithContentDescription(str(R.string.player_seek_bar))
        bar.performTouchInput {
            down(center)
            moveTo(Offset(width * 0.65f, center.y))
            moveTo(Offset(width * 0.75f, center.y))
        }
        rule.runOnIdle {
            assertTrue(events.isEmpty())
            playing.value = SampleNowPlaying.copy(positionMs = 1_000)
        }
        rule.onNodeWithText("0:01").assertDoesNotExist()
        rule.runOnIdle { assertTrue(events.isEmpty()) }
        bar.performTouchInput { up() }
        rule.runOnIdle {
            val target = (events.single() as PlayerEvent.SeekTo).positionMs
            assertTrue(target in (SampleNowPlaying.durationMs * 7 / 10)..(SampleNowPlaying.durationMs * 8 / 10))
        }
    }

    @Test
    fun allControls_haveMinimumTouchTarget() {
        setPlayer()

        listOf(
            R.string.player_collapse, R.string.player_previous, R.string.player_next,
            R.string.player_pause, R.string.player_seek_bar, R.string.player_sleep_timer,
        ).map { str(it) }.plus(speedDescription).forEach { description ->
            rule.onNodeWithContentDescription(description)
                .assertWidthIsAtLeast(48.dp)
                .assertHeightIsAtLeast(48.dp)
        }
        rule.onNodeWithContentDescription(str(R.string.player_seek_back, 15)).assertWidthIsAtLeast(48.dp)
    }

    /** 三种排版的边缘（状态栏一带）、Expanded 两栏之间的空隙，都不能点到下面的页面。 */
    @Test
    fun blankArea_doesNotPassTouchesToPageBelow() {
        var clicksBelow = 0
        var layout by mutableStateOf(PlayerLayout.Compact)
        rule.setContent {
            EchoPodTheme {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().clickable { clicksBelow++ })      // 下面的页面
                    FullPlayer(SampleNowPlaying, context, onEvent = {}, layout = layout)
                }
            }
        }

        PlayerLayout.entries.forEach {
            layout = it
            rule.waitForIdle()
            rule.onRoot().performTouchInput { click(topLeft) }                   // 状态栏 / 内边距
            rule.runOnIdle { assertEquals("$it", 0, clicksBelow) }
        }
        rule.onRoot().performTouchInput { click(center) }                        // Expanded 两栏各一半，正中间是空隙
        rule.runOnIdle { assertEquals(0, clicksBelow) }
    }

    @Test
    fun speedAndSleepTimer_sendEvents() {
        setPlayer()

        rule.onNodeWithContentDescription(speedDescription).assertIsDisplayed().performClick() // 读屏读出当前倍速
        rule.onNodeWithContentDescription(str(R.string.player_sleep_timer)).performClick()
        rule.onNodeWithText(str(R.string.player_sleep_timer_minutes, 30)).performClick()

        assertEquals(listOf(PlayerEvent.CycleSpeed, PlayerEvent.SetSleepTimer(SleepTimerOption.Minutes(30))), events)
        rule.onNodeWithText(str(R.string.player_sleep_timer_minutes, 30)).assertDoesNotExist() // 菜单已关
    }

    @Test
    fun sleepTimerOn_buttonShowsState() {
        setPlayer(sleepTimer = SleepTimer.EndOfEpisode)

        val state = str(R.string.player_sleep_timer_end_of_episode)
        rule.onNodeWithContentDescription("${str(R.string.player_sleep_timer)}：$state").assertIsDisplayed()
    }

    @Test
    fun mediumAndExpanded_showTabs_keepSelectedTabWhenLayoutChanges() {
        var layout by mutableStateOf(PlayerLayout.Medium)
        rule.setContent {
            EchoPodTheme { FullPlayer(SampleNowPlaying, context, onEvent = { events += it }, layout = layout) }
        }

        rule.onNodeWithText("今晚聊聊深夜写代码的人。").assertIsDisplayed()          // 默认"简介"
        rule.onNodeWithContentDescription(str(R.string.player_previous)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.player_tab_queue)).performClick()
        rule.onNodeWithText(str(R.string.player_queue_empty)).assertIsDisplayed()

        layout = PlayerLayout.Expanded                                                 // 折叠屏横过来
        rule.onNodeWithText(str(R.string.player_tab_queue)).assertIsSelected()
        rule.onNodeWithText(str(R.string.player_queue_empty)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.player_pause)).assertIsDisplayed()
    }

    @Test
    fun chapters_tabAndMediumBadgeFollowPosition_clickSendsStart() {
        var layout by mutableStateOf(PlayerLayout.Medium)
        var chapters by mutableStateOf(listOf(Chapter(0, "开场"), Chapter(600_000, "正题"), Chapter(1_800_000, "片尾")))
        rule.setContent {
            EchoPodTheme {
                FullPlayer(SampleNowPlaying, context, { events += it }, layout = layout, chapters = chapters)
            }
        }
        val badge = str(R.string.player_chapter_badge_description, 2, 3)     // 播到 23:00，第二章

        rule.onNodeWithContentDescription(badge).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.player_tab_chapters)).performClick()
        rule.onNodeWithText("正题").assertIsSelected()
        rule.onNodeWithText("片尾").performScrollTo().performClick()
        assertEquals(listOf<PlayerEvent>(PlayerEvent.ChapterClicked(SampleNowPlaying.episodeId, 1_800_000)), events)

        layout = PlayerLayout.Expanded                                        // 章节标签只有 Medium 有
        rule.onNodeWithText("正题").assertIsSelected()
        rule.onNodeWithContentDescription(badge).assertDoesNotExist()

        chapters = emptyList()
        rule.onNodeWithText(str(R.string.player_chapters_empty)).assertIsDisplayed()
        layout = PlayerLayout.Medium
        rule.onNodeWithContentDescription(badge).assertDoesNotExist()
    }

    @Test
    fun timeInSummary_playsFromThere() {
        val withTimes = context.copy(episode = context.episode.copy(summary = "今晚聊聊\n31:05 结对编程的夜晚"))
        setPlayer(context = withTimes, layout = PlayerLayout.Expanded)

        rule.onNodeWithText("结对编程的夜晚", substring = true).performFirstLinkClick()

        assertEquals(listOf<PlayerEvent>(PlayerEvent.ChapterClicked(SampleNowPlaying.episodeId, 1_865_000)), events)
    }
}
