package com.echopod.presentation.feature.subscriptions

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.echopod.R
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.common.time.RelativeTime
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.testing.str
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 订阅页（无状态）：直接传状态。详情插槽换成一行文字，只验证"显示的是哪个节目"，
 * 节目详情本身由 PodcastDetailScreenTest 覆盖。
 */
@RunWith(AndroidJUnit4::class)
class SubscriptionsScreenTest {

    // 需要 Activity 的返回键分发器，用 createAndroidComposeRule 而不是 createComposeRule
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<SubscriptionsEvent>()

    private val sample = SubscriptionsUiState(
        isLoading = false,
        podcastCount = 3,
        unplayedCount = 4,
        filters = listOf(
            SubscriptionFilterChip(SubscriptionFilter.All),
            SubscriptionFilterChip(SubscriptionFilter.Updated, count = 2),
            SubscriptionFilterChip(SubscriptionFilter.Category("科技")),
        ),
        podcasts = listOf(
            SubscriptionItem("coffee", "代码与咖啡", null, RelativeTime.HoursAgo(2), hasUpdate = false, unplayedCount = 3, isRefreshFailed = false),
            SubscriptionItem("night", "夜航电台", null, RelativeTime.Yesterday, hasUpdate = true, unplayedCount = 1, isRefreshFailed = false),
            SubscriptionItem("cat", "写代码的猫", null, RelativeTime.Date(11, 12), hasUpdate = false, unplayedCount = 0, isRefreshFailed = true),
        ),
        paneSelectedPodcastId = "coffee",
    )

    private fun setScreen(state: SubscriptionsUiState, layout: NavigationLayout) {
        rule.setContent {
            EchoPodTheme {
                SubscriptionsScreen(
                    state = state,
                    layout = layout,
                    onEvent = { events += it },
                    podcastPage = { id -> Text("page:$id") },
                    podcastPane = { id, _, _, modifier -> Text("pane:$id", modifier) },
                )
            }
        }
    }

    @Test
    fun compact_showsStatsGridAndRefreshFailedSubtitle() {
        setScreen(sample, NavigationLayout.BottomBar)

        rule.onNodeWithText(str(R.string.subscriptions_stats, 3, 4)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.subscriptions_filter_updated) + " 2").assertIsDisplayed()
        rule.onNodeWithTag(SubscriptionsGridTag).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.subscriptions_refresh_failed)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.time_yesterday)).assertIsDisplayed()

        rule.onNodeWithText("科技").performClick()
        rule.onNodeWithText("夜航电台").performClick()
        assertEquals(
            listOf(
                SubscriptionsEvent.FilterSelected(SubscriptionFilter.Category("科技")),
                SubscriptionsEvent.PodcastSelected("night"),
            ),
            events,
        )
    }

    @Test
    fun compact_selected_showsDetailInPlace_backClosesIt() {
        setScreen(sample.copy(selectedPodcastId = "night"), NavigationLayout.BottomBar)

        rule.onNodeWithText("page:night").assertIsDisplayed()
        rule.onNodeWithTag(SubscriptionsGridTag).assertDoesNotExist()

        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }

        assertEquals(listOf(SubscriptionsEvent.DetailClosed), events)
    }

    @Test
    fun sortMenu_selectsName() {
        setScreen(sample, NavigationLayout.BottomBar)

        rule.onNodeWithContentDescription(str(R.string.subscriptions_sort)).performClick()
        rule.onNodeWithText(str(R.string.subscriptions_sort_name)).performClick()

        assertEquals(listOf(SubscriptionsEvent.SortSelected(SubscriptionSort.Name)), events)
        rule.onNodeWithText(str(R.string.subscriptions_sort_name)).assertDoesNotExist()   // 菜单已关闭
    }

    @Test
    fun medium_stripSelectionMatchesPane() {
        setScreen(sample.copy(paneSelectedPodcastId = "night"), NavigationLayout.MediumRail)

        rule.onNodeWithTag(SubscriptionsStripTag).assertIsDisplayed()
        rule.onNodeWithText("夜航电台").assertIsSelected()
        rule.onNodeWithText("代码与咖啡").assertIsNotSelected()
        rule.onNodeWithText("pane:night").assertIsDisplayed()

        rule.onNodeWithText("代码与咖啡").performClick()
        assertEquals(listOf(SubscriptionsEvent.PodcastSelected("coffee")), events)
    }

    @Test
    fun medium_stripItemAndHeaderButtons_touchTargetAtLeast48dp() {
        setScreen(sample, NavigationLayout.MediumRail)

        rule.onNodeWithText("夜航电台").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        // M3 图标按钮视觉 40dp，触控区由最小触控尺寸扩到 48dp，要用 assertTouch* 检查
        rule.onNodeWithContentDescription(str(R.string.subscriptions_sort)).assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp)
        rule.onNodeWithContentDescription(str(R.string.subscriptions_refresh)).assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp)
    }
}
