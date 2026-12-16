package com.echopod.presentation.feature.subscriptions

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.data.podcast.SampleLibrary
import com.echopod.domain.podcast.usecase.ObserveSubscriptionsUseCase
import com.echopod.domain.podcast.usecase.RefreshSubscriptionsUseCase
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant

/**
 * 订阅页三种形态之间的连续性（AGENTS.md §4）：用真实的 [SubscriptionsViewModel] + 样本仓库，
 * 直接切换 `layout` 参数，模拟折叠 / 展开时外壳传入的新值（和 HomeAdaptiveTest 同一个做法）。
 *
 * 详情插槽换成一行文字："pane:<id>:viewed" 表示会标记已查看，"pane:<id>:preview" 表示只是默认显示。
 */
class SubscriptionsAdaptiveTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val repo = FakePodcastRepository(SampleLibrary(Instant.now()))

    private fun createViewModel(handle: SavedStateHandle = SavedStateHandle()) = SubscriptionsViewModel(
        observeSubscriptions = ObserveSubscriptionsUseCase(repo),
        refreshSubscriptions = RefreshSubscriptionsUseCase(repo),
        clock = Clock.systemDefaultZone(),
        savedStateHandle = handle,
    )

    @Composable
    private fun Harness(viewModel: SubscriptionsViewModel, layout: NavigationLayout) {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        EchoPodTheme {
            SubscriptionsScreen(
                state = state,
                layout = layout,
                onEvent = viewModel::onEvent,
                podcastPage = { id -> Text("page:$id") },
                podcastPane = { id, markViewed, _, modifier ->
                    Text("pane:$id:${if (markViewed) "viewed" else "preview"}", modifier)
                },
            )
        }
    }

    @Test
    fun expanded_showsBothPanes_defaultFirstIsPreviewOnly() {
        val viewModel = createViewModel()
        rule.setContent { Harness(viewModel, NavigationLayout.ExpandedRail) }

        rule.onNodeWithTag(SubscriptionsListTag).assertIsDisplayed()
        rule.onNodeWithTag(SubscriptionsDetailPaneTag).assertIsDisplayed()
        rule.onNodeWithText("代码与咖啡").assertIsSelected()          // 默认选中第一个（高亮）
        rule.onNodeWithText("pane:coffee-code:preview").assertIsDisplayed()   // 但不标记已查看
    }

    @Test
    fun expanded_clickListItem_switchesDetail() {
        val viewModel = createViewModel()
        rule.setContent { Harness(viewModel, NavigationLayout.ExpandedRail) }

        rule.onNodeWithText("夜航电台").performClick()

        rule.onNodeWithText("夜航电台").assertIsSelected()
        rule.onNodeWithText("pane:night-radio:viewed").assertIsDisplayed()
    }

    @Test
    fun stateRestoration_keepsSelectionAndFilter() {
        // ViewModel 在 Activity 重建时本来就保留（和 EchoPodAppTest 一样放在 setContent 外面）
        val viewModel = createViewModel()
        val tester = StateRestorationTester(rule)
        tester.setContent { Harness(viewModel, NavigationLayout.ExpandedRail) }

        rule.onNodeWithText("科技").performClick()
        rule.onNodeWithText("写代码的猫").performClick()

        tester.emulateSavedInstanceStateRestore()

        rule.onNodeWithText("科技").assertIsSelected()
        rule.onNodeWithText("写代码的猫").assertIsSelected()
        rule.onNodeWithText("pane:coding-cat:viewed").assertIsDisplayed()
        rule.onNodeWithText("夜航电台").assertDoesNotExist()   // 文化，被筛掉
    }

    @Test
    fun expandedToCompact_showsSelectedDetail_backReturnsToFilteredGrid() {
        val viewModel = createViewModel()
        var layout by mutableStateOf(NavigationLayout.ExpandedRail)
        rule.setContent { Harness(viewModel, layout) }
        rule.onNodeWithText("科技").performClick()
        rule.onNodeWithText("写代码的猫").performClick()

        layout = NavigationLayout.BottomBar        // 折叠
        rule.onNodeWithText("page:coding-cat").assertIsDisplayed()

        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }

        rule.onNodeWithTag(SubscriptionsGridTag).assertIsDisplayed()
        rule.onNodeWithText("代码与咖啡").assertIsDisplayed()
        rule.onNodeWithText("夜航电台").assertDoesNotExist()   // 筛选仍是"科技"
    }

    @Test
    fun compactToMedium_selectionConsistent() {
        val viewModel = createViewModel()
        var layout by mutableStateOf(NavigationLayout.BottomBar)
        rule.setContent { Harness(viewModel, layout) }
        rule.onNodeWithText("夜航电台").performClick()
        rule.onNodeWithText("page:night-radio").assertIsDisplayed()

        layout = NavigationLayout.MediumRail       // 展开成竖向
        rule.onNodeWithTag(SubscriptionsStripTag).assertIsDisplayed()
        rule.onNodeWithText("夜航电台").assertIsSelected()
        rule.onNodeWithText("pane:night-radio:viewed").assertIsDisplayed()
    }
}
