package com.echopod.presentation.shell

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.echopod.R
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.data.playback.FakePlaybackRepository
import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
import com.echopod.domain.playback.usecase.SeekPlaybackUseCase
import com.echopod.domain.playback.usecase.TogglePlaybackUseCase
import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
import com.echopod.domain.podcast.usecase.ObserveLatestEpisodesUseCase
import com.echopod.domain.podcast.usecase.ObserveSubscriptionsUseCase
import com.echopod.domain.podcast.usecase.PreviewFeedUseCase
import com.echopod.domain.podcast.usecase.RefreshSubscriptionsUseCase
import com.echopod.domain.podcast.usecase.SubscribeUseCase
import com.echopod.presentation.feature.common.TopLevelListTag
import com.echopod.presentation.feature.home.HomeViewModel
import com.echopod.presentation.feature.importing.ImportViewModel
import com.echopod.presentation.navigation.rememberEchoPodAppState
import com.echopod.testing.onNavItem
import com.echopod.testing.str
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock

@RunWith(AndroidJUnit4::class)
class EchoPodAppTest {

    @get:Rule
    val rule = createComposeRule()

    private val home = str(R.string.nav_home)
    private val subscriptions = str(R.string.nav_subscriptions)

    /** "订阅 · 第 n 项" */
    private fun subscriptionItem(n: Int) = str(R.string.placeholder_item, subscriptions, n)

    /** 列表索引：0 顶部 Spacer、1 标题，第 n 项位于索引 n + 1。 */
    private fun indexOfItem(n: Int) = n + 1

    /** 首页 ViewModel：样本数据 + 系统时钟，同样不经过 Hilt。 */
    private fun createHomeViewModel(): HomeViewModel {
        val repository = FakePodcastRepository()
        return HomeViewModel(
            observeSubscriptions = ObserveSubscriptionsUseCase(repository),
            observeLatestEpisodes = ObserveLatestEpisodesUseCase(repository, repository),
            observeContinueListening = ObserveContinueListeningUseCase(repository, repository),
            refreshSubscriptions = RefreshSubscriptionsUseCase(repository),
            clock = Clock.systemDefaultZone(),
        )
    }

    /** 导入 ViewModel：Fake 仓库，同样不经过 Hilt。 */
    private fun createImportViewModel(): ImportViewModel {
        val repository = FakePodcastRepository()
        return ImportViewModel(
            savedStateHandle = SavedStateHandle(),
            previewFeed = PreviewFeedUseCase(repository),
            subscribe = SubscribeUseCase(repository),
            clock = Clock.systemDefaultZone(),
        )
    }

    /** 不经过 Hilt，手动组装 Fake 仓库 → UseCase → ViewModel。 */
    private fun createViewModel(): MainShellViewModel {
        val repository = FakePlaybackRepository()
        return MainShellViewModel(
            savedStateHandle = SavedStateHandle(),
            observeNowPlaying = ObserveNowPlayingUseCase(repository),
            togglePlayback = TogglePlaybackUseCase(repository),
            seekPlayback = SeekPlaybackUseCase(repository),
        )
    }

    @Composable
    private fun TestApp(viewModel: MainShellViewModel, layout: NavigationLayout) {
        EchoPodTheme {
            EchoPodApp(
                appState = rememberEchoPodAppState(navigationLayout = layout),
                viewModel = viewModel,
                homeViewModel = { viewModel { createHomeViewModel() } },
                importViewModel = { viewModel { createImportViewModel() } },
            )
        }
    }

    private fun setApp(layout: NavigationLayout = NavigationLayout.BottomBar) {
        val viewModel = createViewModel()
        rule.setContent { TestApp(viewModel, layout) }
    }

    @Test
    fun switchTabs_keepsScrollPosition() {
        setApp()

        rule.onNavItem(subscriptions).performClick()
        rule.onNodeWithTag(TopLevelListTag).performScrollToIndex(indexOfItem(30))
        rule.onNodeWithText(subscriptionItem(30)).assertIsDisplayed()

        rule.onNavItem(home).performClick()
        rule.onNodeWithText(str(R.string.app_name)).assertIsDisplayed()   // 首页页头"EchoPod"

        rule.onNavItem(subscriptions).performClick()
        rule.onNodeWithText(subscriptionItem(30)).assertIsDisplayed()
    }

    @Test
    fun stateRestoration_keepsTabAndScroll() {
        // ViewModel 在 Activity 重建时本来就会保留，所以放在 setContent 外面，重建前后是同一个实例
        val viewModel = createViewModel()
        val tester = StateRestorationTester(rule)
        tester.setContent { TestApp(viewModel, NavigationLayout.BottomBar) }

        rule.onNavItem(subscriptions).performClick()
        rule.onNodeWithTag(TopLevelListTag).performScrollToIndex(indexOfItem(30))

        // 保存 → 销毁组合 → 用保存的状态重新组合（等价于折叠 / 展开、旋转时的 Activity 重建）
        tester.emulateSavedInstanceStateRestore()

        rule.onNavItem(subscriptions).assertIsSelected()
        rule.onNodeWithText(subscriptionItem(30)).assertIsDisplayed()
    }

    @Test
    fun importButton_opensAndClosesDialog() {
        setApp()
        val rssSegment = str(R.string.import_segment_rss)

        rule.onNodeWithText(str(R.string.action_import)).performClick()
        rule.onNodeWithText(rssSegment).assertIsDisplayed()

        rule.onNodeWithContentDescription(str(R.string.action_close)).performClick()
        rule.onNodeWithText(rssSegment).assertDoesNotExist()
    }

    @Test
    fun miniPlayer_togglesPlayback() {
        setApp()

        rule.onNodeWithContentDescription(str(R.string.player_pause)).performClick()

        rule.onNodeWithContentDescription(str(R.string.player_play)).assertIsDisplayed()
    }

    @Test
    fun medium_usesRailFab_andShowsSkipButtons() {
        setApp(NavigationLayout.MediumRail)

        rule.onNodeWithText(str(R.string.action_import)).assertDoesNotExist()
        rule.onNodeWithContentDescription(str(R.string.action_import_podcast)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.player_seek_back, 15)).assertIsDisplayed()
    }

    @Test
    fun medium_homeSearchBar_opensDiscover() {
        setApp(NavigationLayout.MediumRail)

        rule.onNodeWithText(str(R.string.home_search_hint)).performClick()

        rule.onNavItem(str(R.string.nav_discover)).assertIsSelected()
    }

    @Test
    fun expanded_miniPlayerOnlyInHomePane() {
        setApp(NavigationLayout.ExpandedRail)

        // 首页右栏底部：Pane 样式，没有快退 / 快进
        rule.onNodeWithContentDescription(str(R.string.player_pause)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.player_seek_back, 15)).assertDoesNotExist()

        // 订阅页还没有详情栏，外壳在 Expanded 不悬浮迷你播放器
        rule.onNavItem(subscriptions).performClick()
        rule.onNodeWithContentDescription(str(R.string.player_pause)).assertDoesNotExist()
    }
}
