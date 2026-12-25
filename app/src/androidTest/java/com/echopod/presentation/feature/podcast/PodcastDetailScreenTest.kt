package com.echopod.presentation.feature.podcast

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.echopod.R
import com.echopod.core.common.time.RelativeTime
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.domain.podcast.model.EpisodeFilter
import com.echopod.domain.podcast.model.UpdateFrequency
import com.echopod.testing.str
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 节目详情（无状态）：直接传状态，和设计稿 06-节目详情 的四集对照。 */
@RunWith(AndroidJUnit4::class)
class PodcastDetailScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val events = mutableListOf<PodcastDetailEvent>()

    private val sample = PodcastDetailUiState(
        isLoading = false,
        header = PodcastHeader(
            podcastId = "coffee-code",
            title = "代码与咖啡",
            author = "阿哲 & 小林",
            category = "科技",
            artworkUrl = null,
            feedUrl = "https://example.com/feed.xml",
            description = "两个 Android 工程师边喝咖啡边聊技术、职业与独立开发。不追热点，只聊真正踩过的坑。".repeat(3),
            episodeCount = 142,
            updateFrequency = UpdateFrequency.Weekly,
        ),
        episodes = listOf(
            item("e142", "#142 Compose 重组优化：我们踩过的五个坑", RelativeTime.HoursAgo(2), isNew = true),
            item("e141", "#141 Media3 后台播放，比想象中复杂", RelativeTime.Date(11, 17), remaining = 21),
            item("e139", "#139 Room 迁移踩坑实录", RelativeTime.Date(11, 3), played = true),
        ),
        latestEpisodeId = "e142",
    )

    private fun item(
        id: String,
        title: String,
        published: RelativeTime,
        isNew: Boolean = false,
        remaining: Int? = null,
        played: Boolean = false,
    ) = PodcastEpisodeItem(
        episodeId = id,
        title = title,
        published = published,
        durationMinutes = 48,
        remainingMinutes = remaining,
        listenProgress = remaining?.let { 0.58f },
        isPlayed = played,
        isNew = isNew,
    )

    private fun setScreen(state: PodcastDetailUiState = sample, style: PodcastDetailStyle = PodcastDetailStyle.Page) {
        rule.setContent {
            EchoPodTheme {
                PodcastDetailContent(state = state, onEvent = { events += it }, style = style)
            }
        }
    }

    @Test
    fun page_headerMetaAndEpisodeStates() {
        setScreen()

        rule.onNodeWithText("代码与咖啡").assertIsDisplayed()
        rule.onNodeWithText("科技 · 142 集 · ${str(R.string.podcast_frequency_weekly)}").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.podcast_episode_meta, str(R.string.time_hours_ago, 2), str(R.string.duration_minutes, 48)))
            .assertIsDisplayed()
        rule.onNodeWithText(
            str(R.string.podcast_episode_meta, str(R.string.time_month_day, 11, 17), str(R.string.home_episode_remaining, 21)),
        ).assertIsDisplayed()
        rule.onNodeWithText(
            str(R.string.podcast_episode_meta, str(R.string.time_month_day, 11, 3), str(R.string.podcast_episode_played)),
        ).assertIsDisplayed()

        rule.onNodeWithText(str(R.string.podcast_play_latest)).performClick()
        assertEquals(listOf<PodcastDetailEvent>(PodcastDetailEvent.PlayLatestClicked("e142")), events)
    }

    @Test
    fun playingRow_showsPause_clickStillSendsPlayEpisode() {
        // 正在听的 #141 在播：它的按钮从"继续播放"变成"暂停"，其他行不变
        setScreen(sample.copy(episodes = sample.episodes.map { it.copy(isPlaying = it.episodeId == "e141") }))

        rule.onNodeWithContentDescription(str(R.string.player_resume)).assertDoesNotExist()
        rule.onNodeWithContentDescription(str(R.string.player_replay)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.player_pause)).assertTouchWidthIsEqualTo(48.dp).performClick()

        assertEquals(listOf<PodcastDetailEvent>(PodcastDetailEvent.PlayEpisodeClicked("e141")), events)
    }

    @Test
    fun filterChip_sendsFilterSelected() {
        setScreen()

        rule.onNodeWithText(str(R.string.podcast_filter_all)).assertIsSelected()
        rule.onNodeWithText(str(R.string.podcast_filter_unplayed)).performClick()

        assertEquals(listOf<PodcastDetailEvent>(PodcastDetailEvent.FilterSelected(EpisodeFilter.Unplayed)), events)
    }

    @Test
    fun longDescription_showsExpand_expandedShowsCollapse() {
        setScreen()
        rule.onNodeWithText(str(R.string.podcast_description_expand)).performClick()
        assertEquals(listOf<PodcastDetailEvent>(PodcastDetailEvent.DescriptionToggled), events)
    }

    @Test
    fun subscribed_opensDialog_confirmSendsEvent() {
        setScreen(sample.copy(isUnsubscribeDialogVisible = true))

        rule.onNodeWithText(str(R.string.podcast_unsubscribe_title, "代码与咖啡")).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.podcast_unsubscribe_confirm)).performClick()

        assertEquals(listOf<PodcastDetailEvent>(PodcastDetailEvent.UnsubscribeConfirmed), events)
    }

    @Test
    fun touchTargets_atLeast48dp() {
        setScreen()

        rule.onNodeWithContentDescription(str(R.string.action_back)).assertTouchWidthIsEqualTo(48.dp)
        rule.onNodeWithContentDescription(str(R.string.action_share)).assertTouchHeightIsEqualTo(48.dp)
        rule.onNodeWithText(str(R.string.podcast_filter_unplayed)).assertTouchHeightIsEqualTo(48.dp)
        rule.onNodeWithText(str(R.string.podcast_description_expand)).assertTouchHeightIsEqualTo(48.dp)
        rule.onAllNodesWithContentDescription(str(R.string.player_play)).onFirst().assertTouchHeightIsEqualTo(48.dp)
        rule.onNodeWithContentDescription(str(R.string.player_resume)).assertTouchWidthIsEqualTo(48.dp)
    }
}
