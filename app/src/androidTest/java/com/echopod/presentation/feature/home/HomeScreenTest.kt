package com.echopod.presentation.feature.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.common.message.UiMessage
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.testing.str
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * 首页的 UI 测试：直接给无状态的 [HomeScreen] 传样本状态，不经过 ViewModel 和导航。
 *
 * Medium 用例把内容区固定为 616×840dp（704dp 窗口减去 88dp Rail），Expanded 固定为 752×688dp
 * （840×704 窗口减去 80dp Rail 和纸面外边距），都与设计稿一致，与模拟器 / 真机的屏幕宽度无关。
 */
class HomeScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val events = mutableListOf<HomeEvent>()

    private val sample = sampleHomeUiState()

    private fun setHome(state: HomeUiState = sample) {
        rule.setContent {
            EchoPodTheme {
                HomeScreen(
                    state = state,
                    layout = NavigationLayout.BottomBar,
                    onEvent = { events += it },
                )
            }
        }
    }

    private fun setMediumHome(state: HomeUiState = sample) {
        rule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(616.dp, 840.dp))) {
                EchoPodTheme {
                    HomeScreen(
                        state = state,
                        layout = NavigationLayout.MediumRail,
                        onEvent = { events += it },
                        horizontalPadding = 24.dp,
                    )
                }
            }
        }
    }

    private fun setExpandedHome(
        state: HomeUiState = sample,
        paneMiniPlayer: (@Composable (Modifier) -> Unit)? = null,
    ) {
        rule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(752.dp, 688.dp))) {
                EchoPodTheme {
                    HomeScreen(
                        state = state,
                        layout = NavigationLayout.ExpandedRail,
                        onEvent = { events += it },
                        bottomExtraPadding = if (paneMiniPlayer != null) 76.dp else 0.dp,
                        paneMiniPlayer = paneMiniPlayer,
                    )
                }
            }
        }
    }

    @Test
    fun header_showsDateAndUpdatedCount() {
        setHome()

        rule.onNodeWithText(str(R.string.app_name)).assertIsDisplayed()
        val date = str(R.string.time_month_day, 11, 24)
        rule.onNodeWithText(str(R.string.home_subtitle_updates, date, 3)).assertIsDisplayed()
    }

    @Test
    fun sections_inDesignOrder() {
        setHome()

        val continueTop = rule.onNodeWithText(str(R.string.home_section_continue)).getUnclippedBoundsInRoot().top
        val subscriptionsTop = rule.onNodeWithText(str(R.string.home_section_subscriptions)).getUnclippedBoundsInRoot().top
        rule.onNodeWithTag(HomeListTag).performScrollToNode(hasText(str(R.string.home_section_latest)))
        val latestTop = rule.onNodeWithText(str(R.string.home_section_latest)).getUnclippedBoundsInRoot().top

        assertTrue(continueTop < subscriptionsTop)
        // 滚动后"最新更新"仍在"我的订阅"下面（滚动只会让两者一起上移）
        assertTrue(rule.onNodeWithText(str(R.string.home_section_subscriptions)).getUnclippedBoundsInRoot().top < latestTop)
    }

    @Test
    fun latestEpisode_metaIsFormatted() {
        setHome()
        val meta = str(
            R.string.home_episode_meta,
            "代码与咖啡",
            str(R.string.time_hours_ago, 2),
            str(R.string.duration_minutes, 48),
        )

        rule.onNodeWithTag(HomeListTag).performScrollToNode(hasText(meta))
        rule.onNodeWithText(meta).assertIsDisplayed()
    }

    @Test
    fun headerButtons_sendEvents_andMeetTouchTarget() {
        setHome()

        rule.onNodeWithContentDescription(str(R.string.action_search))
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        rule.onNodeWithText(str(R.string.action_import)).performClick()
        rule.onNodeWithText(str(R.string.home_section_subscriptions_all, 12)).performClick()

        assertEquals(
            listOf(HomeEvent.SearchClicked, HomeEvent.ImportClicked, HomeEvent.AllSubscriptionsClicked),
            events,
        )
    }

    @Test
    fun medium_headerShowsSearchBar_insteadOfButtons() {
        setMediumHome()

        rule.onNodeWithText(str(R.string.action_import)).assertDoesNotExist()
        rule.onNodeWithContentDescription(str(R.string.action_search)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.home_search_hint))
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(listOf(HomeEvent.SearchClicked), events)
    }

    @Test
    fun medium_continueCard_opensAndToggles() {
        setMediumHome()

        rule.onNodeWithText(str(R.string.home_continue_remaining, 23)).assertIsDisplayed()
        // 宽版卡片不显示"38:12 / 61:05"
        rule.onNodeWithText(str(R.string.home_continue_time, "38:12", "61:05")).assertDoesNotExist()
        // 同名单集也在"最新更新"里，取树中第一个（继续收听卡片）
        rule.onAllNodesWithText("在深夜写代码的人，都在想些什么").onFirst().performClick()
        rule.onNodeWithContentDescription(str(R.string.player_resume))
            .assertWidthIsAtLeast(48.dp)
            .performClick()

        assertEquals(
            listOf(
                HomeEvent.ContinueListeningClicked("night-radio-87"),
                HomeEvent.TogglePlayClicked("night-radio-87"),
            ),
            events,
        )
    }

    @Test
    fun medium_subscriptions_firstFiveInOneRow() {
        setMediumHome()

        val tops = sample.subscriptions.take(MediumSubscriptionColumns).map {
            rule.onNodeWithText(it.title).assertIsDisplayed().getUnclippedBoundsInRoot().top
        }
        assertEquals(1, tops.distinct().size)
        rule.onNodeWithText(sample.subscriptions[MediumSubscriptionColumns].title).assertDoesNotExist()
    }

    @Test
    fun medium_latestEpisodes_twoColumnCards() {
        setMediumHome()
        val (first, second, third) = sample.latestEpisodes
        rule.onNodeWithTag(HomeListTag).performScrollToNode(hasText(third.title))

        val a = rule.onNodeWithText(first.title).getUnclippedBoundsInRoot()
        val b = rule.onNodeWithText(second.title).getUnclippedBoundsInRoot()
        val c = rule.onNodeWithText(third.title).getUnclippedBoundsInRoot()
        assertEquals(a.top, b.top)        // 第 1、2 集同一行
        assertTrue(b.left > a.right)      // 第 2 集在右列
        assertEquals(a.left, c.left)      // 第 3 集换行回到左列
        assertTrue(c.top > a.bottom)

        // 卡片元信息不带节目名，也没有下载键
        val meta = str(R.string.home_episode_meta_short, str(R.string.time_hours_ago, 2), str(R.string.duration_minutes, 48))
        rule.onNodeWithText(meta).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.action_download)).assertDoesNotExist()

        rule.onNodeWithText(first.title).performClick()
        assertEquals(listOf(HomeEvent.EpisodeClicked(first.episodeId)), events)
    }

    @Test
    fun emptyState_showsImportGuide_andNoSections() {
        setHome(HomeUiState(isLoading = false))

        rule.onNodeWithText(str(R.string.home_empty_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.home_section_subscriptions)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.action_import_podcast)).performClick()

        assertEquals(listOf(HomeEvent.ImportClicked), events)
    }

    @Test
    fun loading_showsNeitherEmptyStateNorSections() {
        setHome(HomeUiState())

        rule.onNodeWithText(str(R.string.app_name)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.home_empty_title)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.home_section_continue)).assertDoesNotExist()
    }

    @Test
    fun loadingThenLoaded_startsAtTop() {
        var state by mutableStateOf(HomeUiState())
        rule.setContent {
            EchoPodTheme {
                HomeScreen(
                    state = state,
                    layout = NavigationLayout.BottomBar,
                    onEvent = { events += it },
                )
            }
        }
        rule.waitForIdle()

        // 数据到达后列表从顶部开始，不能停在底部（回归：加载中列表里只剩底部留白 item 时会成为滚动锚点）
        state = sample
        rule.onNodeWithText(str(R.string.home_section_continue)).assertIsDisplayed()
    }

    @Test
    fun expanded_latestEpisodesInRightPane() {
        setExpandedHome()

        val subscriptions = rule.onNodeWithText(str(R.string.home_section_subscriptions)).getUnclippedBoundsInRoot()
        val latest = rule.onNodeWithText(str(R.string.home_section_latest)).getUnclippedBoundsInRoot()
        assertTrue(latest.left > subscriptions.right)      // 最新更新在右栏
        rule.onNodeWithText(str(R.string.home_new_episode_count, 3)).assertIsDisplayed()
        // 页头只有标题，搜索框在下面整宽；没有"导入"
        rule.onNodeWithText(str(R.string.action_import)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.home_search_hint)).performClick()

        assertEquals(listOf(HomeEvent.SearchClicked), events)
    }

    @Test
    fun expanded_subscriptions_fourByTwo() {
        setExpandedHome()

        val bounds = sample.subscriptions.take(8).map {
            rule.onNodeWithText(it.title).assertIsDisplayed().getUnclippedBoundsInRoot()
        }
        assertEquals(1, bounds.take(4).map { it.top }.distinct().size)   // 第一行 4 个
        assertEquals(bounds[0].left, bounds[4].left)                     // 第 5 个换到第二行第一列
        assertTrue(bounds[4].top > bounds[0].bottom)
        rule.onNodeWithText(sample.subscriptions[8].title).assertDoesNotExist()
    }

    @Test
    fun expanded_episodeRows_newDotAndPlayButton() {
        setExpandedHome()
        val first = sample.latestEpisodes.first()

        // 新单集圆点是装饰，读屏通过 stateDescription"新单集"读出；样本里有 3 集
        rule.onAllNodes(hasStateDescription(str(R.string.episode_status_new))).assertCountEquals(3)
        rule.onAllNodesWithContentDescription(str(R.string.player_play)).onFirst()
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        rule.onNodeWithText(first.title).performClick()

        assertEquals(
            listOf(HomeEvent.PlayEpisodeClicked(first.episodeId), HomeEvent.EpisodeClicked(first.episodeId)),
            events,
        )
    }

    @Test
    fun expanded_paneMiniPlayer_sitsAtBottomOfRightPane() {
        setExpandedHome(
            paneMiniPlayer = { modifier ->
                Box(
                    modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .testTag("pane_mini_player"),
                )
            },
        )

        val pane = rule.onNodeWithTag(HomeLatestPaneTag).getUnclippedBoundsInRoot()
        val player = rule.onNodeWithTag("pane_mini_player").getUnclippedBoundsInRoot()
        // 右栏内，左右下各留 12（dp 换算有小数，允许 1dp 误差）
        assertEquals((pane.left + 12.dp).value, player.left.value, 1f)
        assertEquals((pane.right - 12.dp).value, player.right.value, 1f)
        assertEquals((pane.bottom - 12.dp).value, player.bottom.value, 1f)
    }

    @Test
    fun pullDown_sendsRefresh() {
        setHome()

        rule.onNodeWithTag(HomeListTag).performTouchInput { swipeDown() }
        rule.waitForIdle()   // 松手后 onRefresh 在指示器的动画协程里调用

        assertTrue(HomeEvent.Refresh in events)
    }

    @Test
    fun compact_refreshMessage_consumedOnceWithoutInlineText() {
        setHome(sample.copy(refreshMessage = UiMessage(R.string.home_refresh_all_failed)))
        assertRefreshMessageConsumed()
    }

    @Test
    fun medium_refreshMessage_consumedOnceWithoutInlineText() {
        setMediumHome(sample.copy(refreshMessage = UiMessage(R.string.home_refresh_all_failed)))
        assertRefreshMessageConsumed()
    }

    @Test
    fun expanded_refreshMessage_consumedOnceWithoutInlineText() {
        setExpandedHome(sample.copy(refreshMessage = UiMessage(R.string.home_refresh_all_failed)))
        assertRefreshMessageConsumed()
    }

    private fun assertRefreshMessageConsumed() {
        rule.onNodeWithText(str(R.string.home_refresh_all_failed)).assertDoesNotExist()
        rule.runOnIdle { assertEquals(listOf(HomeEvent.RefreshMessageShown), events) }
    }
}
