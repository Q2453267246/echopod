package com.echopod.presentation.shell

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.echopod.R
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.data.playback.FakePlaybackRepository
import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.data.podcast.chapters.FakeChapterRepository
import com.echopod.data.settings.FakeSettingsRepository
import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
import com.echopod.domain.playback.usecase.ObservePlayingContextUseCase
import com.echopod.domain.playback.usecase.PlayEpisodeUseCase
import com.echopod.domain.playback.usecase.RestoreLastPlayedUseCase
import com.echopod.domain.playback.usecase.SeekPlaybackUseCase
import com.echopod.domain.playback.usecase.SetPlaybackSpeedUseCase
import com.echopod.domain.playback.usecase.SleepTimerUseCase
import com.echopod.domain.playback.usecase.TogglePlaybackUseCase
import com.echopod.domain.podcast.usecase.MarkPodcastViewedUseCase
import com.echopod.domain.podcast.model.Chapter
import com.echopod.domain.podcast.usecase.ObserveChapterUseCase
import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
import com.echopod.domain.podcast.usecase.ObserveEpisodeNotesUseCase
import com.echopod.domain.podcast.usecase.ObserveEpisodeUseCase
import com.echopod.domain.podcast.usecase.ObserveEpisodesUseCase
import com.echopod.domain.podcast.usecase.ObserveLatestEpisodesUseCase
import com.echopod.domain.podcast.usecase.ObservePodcastUseCase
import com.echopod.domain.podcast.usecase.ObserveSubscriptionsUseCase
import com.echopod.domain.podcast.usecase.PreviewFeedUseCase
import com.echopod.domain.podcast.usecase.RefreshSubscriptionsUseCase
import com.echopod.domain.podcast.usecase.SubscribeUseCase
import com.echopod.domain.podcast.usecase.UnsubscribeUseCase
import com.echopod.domain.settings.usecase.NotificationPermissionAskedUseCase
import com.echopod.presentation.feature.common.TopLevelListTag
import com.echopod.presentation.feature.episode.EpisodeDetailListTag
import com.echopod.presentation.feature.episode.EpisodeDetailPaneTag
import com.echopod.presentation.feature.episode.EpisodeListPaneTag
import com.echopod.presentation.feature.episode.EpisodeDetailViewModel
import com.echopod.presentation.feature.home.HomeLatestPaneTag
import com.echopod.presentation.feature.home.HomeViewModel
import com.echopod.presentation.feature.importing.ImportViewModel
import com.echopod.presentation.feature.podcast.PodcastDetailViewModel
import com.echopod.presentation.feature.subscriptions.SubscriptionsDetailPaneTag
import com.echopod.presentation.feature.subscriptions.SubscriptionsViewModel
import com.echopod.presentation.navigation.rememberEchoPodAppState
import com.echopod.testing.onNavItem
import com.echopod.testing.str
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
    private val profile = str(R.string.nav_profile)

    /** "我的 · 第 n 项"：订阅页第 4 周有了真实内容，切 Tab / 恢复状态的测试改用仍是占位列表的"我的"。 */
    private fun profileItem(n: Int) = str(R.string.placeholder_item, profile, n)

    /** 列表索引：0 顶部 Spacer、1 标题，第 n 项位于索引 n + 1。 */
    private fun indexOfItem(n: Int) = n + 1

    /** 首页和节目详情共用一个样本仓库：在详情里取消订阅，首页能看到变化。 */
    private val podcastRepository = FakePodcastRepository()
    private val playbackRepository = FakePlaybackRepository()
    private val chapterRepository = FakeChapterRepository(
        mapOf("coffee-code-140" to listOf(Chapter(0, "开场"), Chapter(600_000, "第一笔收入"))),
    )

    /** 首页 ViewModel：样本数据 + 系统时钟，同样不经过 Hilt。 */
    private fun createHomeViewModel(): HomeViewModel {
        val repository = podcastRepository
        return HomeViewModel(
            observeSubscriptions = ObserveSubscriptionsUseCase(repository),
            observeLatestEpisodes = ObserveLatestEpisodesUseCase(repository, repository),
            observeContinueListening = ObserveContinueListeningUseCase(repository, repository),
            refreshSubscriptions = RefreshSubscriptionsUseCase(repository),
            clock = Clock.systemDefaultZone(),
            savedStateHandle = SavedStateHandle(),
            observeNowPlaying = ObserveNowPlayingUseCase(playbackRepository),
        )
    }

    /** 节目详情 ViewModel：同样不经过 Hilt，辅助注入的 podcastId 直接传给构造函数。 */
    private fun createPodcastDetailViewModel(podcastId: String): PodcastDetailViewModel {
        val repository = podcastRepository
        val clock = Clock.systemDefaultZone()
        return PodcastDetailViewModel(
            podcastId = podcastId,
            savedStateHandle = SavedStateHandle(),
            observePodcast = ObservePodcastUseCase(repository),
            observeEpisodes = ObserveEpisodesUseCase(repository),
            markPodcastViewed = MarkPodcastViewedUseCase(repository, repository, clock),
            unsubscribe = UnsubscribeUseCase(repository),
            clock = clock,
            observeNowPlaying = ObserveNowPlayingUseCase(playbackRepository),
        )
    }

    /** 单集详情 ViewModel：写法同节目详情。 */
    private fun createEpisodeDetailViewModel(episodeId: String) = EpisodeDetailViewModel(
        episodeId = episodeId,
        savedStateHandle = SavedStateHandle(),
        observeEpisode = ObserveEpisodeUseCase(podcastRepository),
        observeNotes = ObserveEpisodeNotesUseCase(podcastRepository),
        observeNowPlaying = ObserveNowPlayingUseCase(playbackRepository),
        observeChapters = ObserveChapterUseCase(chapterRepository),
        clock = Clock.systemDefaultZone(),
    )

    /** 订阅页 ViewModel：和首页同一个样本仓库。 */
    private fun createSubscriptionsViewModel() = SubscriptionsViewModel(
        observeSubscriptions = ObserveSubscriptionsUseCase(podcastRepository),
        refreshSubscriptions = RefreshSubscriptionsUseCase(podcastRepository),
        clock = Clock.systemDefaultZone(),
        savedStateHandle = SavedStateHandle(),
    )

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
        val repository = playbackRepository
        val settings = FakeSettingsRepository()
        return MainShellViewModel(
            savedStateHandle = SavedStateHandle(),
            observeNowPlaying = ObserveNowPlayingUseCase(repository),
            togglePlayback = TogglePlaybackUseCase(repository),
            seekPlayback = SeekPlaybackUseCase(repository),
            playEpisode = PlayEpisodeUseCase(podcastRepository, repository, settings),
            notificationPermissionAsked = NotificationPermissionAskedUseCase(settings),
            restoreLastPlayed = RestoreLastPlayedUseCase(
                ObserveContinueListeningUseCase(podcastRepository, podcastRepository),
                repository,
                settings,
            ),
            observePlayingContext = ObservePlayingContextUseCase(repository, podcastRepository),
            setPlaybackSpeed = SetPlaybackSpeedUseCase(repository, settings),
            sleepTimer = SleepTimerUseCase(repository),
            observeChapters = ObserveChapterUseCase(chapterRepository),
        )
    }

    private fun hasClickLabel(label: String) = SemanticsMatcher("click label = $label") {
        it.config.getOrNull(SemanticsActions.OnClick)?.label == label
    }

    @Composable
    private fun TestApp(viewModel: MainShellViewModel, layout: NavigationLayout) {
        EchoPodTheme {
            EchoPodApp(
                appState = rememberEchoPodAppState(navigationLayout = layout),
                viewModel = viewModel,
                homeViewModel = { viewModel { createHomeViewModel() } },
                importViewModel = { viewModel { createImportViewModel() } },
                podcastDetailViewModel = { id -> viewModel(key = "podcast:$id") { createPodcastDetailViewModel(id) } },
                episodeDetailViewModel = { id -> viewModel(key = "episode:$id") { createEpisodeDetailViewModel(id) } },
                subscriptionsViewModel = { viewModel { createSubscriptionsViewModel() } },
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

        rule.onNavItem(profile).performClick()
        rule.onNodeWithTag(TopLevelListTag).performScrollToIndex(indexOfItem(30))
        rule.onNodeWithText(profileItem(30)).assertIsDisplayed()

        rule.onNavItem(home).performClick()
        rule.onNodeWithText(str(R.string.app_name)).assertIsDisplayed()   // 首页页头"EchoPod"

        rule.onNavItem(profile).performClick()
        rule.onNodeWithText(profileItem(30)).assertIsDisplayed()
    }

    @Test
    fun stateRestoration_keepsTabAndScroll() {
        // ViewModel 在 Activity 重建时本来就会保留，所以放在 setContent 外面，重建前后是同一个实例
        val viewModel = createViewModel()
        val tester = StateRestorationTester(rule)
        tester.setContent { TestApp(viewModel, NavigationLayout.BottomBar) }

        rule.onNavItem(profile).performClick()
        rule.onNodeWithTag(TopLevelListTag).performScrollToIndex(indexOfItem(30))

        // 保存 → 销毁组合 → 用保存的状态重新组合（等价于折叠 / 展开、旋转时的 Activity 重建）
        tester.emulateSavedInstanceStateRestore()

        rule.onNavItem(profile).assertIsSelected()
        rule.onNodeWithText(profileItem(30)).assertIsDisplayed()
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
    fun miniPlayer_opensFullPlayer_backClosesIt() {
        setApp()
        val collapse = str(R.string.player_collapse)

        // 标题和首页"继续收听"卡片相同，用迷你播放器的点击标签"打开播放器"定位
        rule.onNode(hasClickLabel(str(R.string.player_open))).performClick()
        rule.onNodeWithContentDescription(collapse).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.player_now_playing)).assertIsDisplayed()

        Espresso.pressBack()                      // 系统返回：收起播放器，不离开首页
        rule.onNodeWithContentDescription(collapse).assertDoesNotExist()
        rule.onNavItem(home).assertIsSelected()
    }

    @Test
    fun fullPlayer_followsFinger_shortDragReturns_longDragCloses() {
        setApp()
        rule.onNode(hasClickLabel(str(R.string.player_open))).performClick()
        val collapse = rule.onNodeWithContentDescription(str(R.string.player_collapse))
        fun top() = collapse.fetchSemanticsNode().boundsInRoot.top
        val initial = top()
        rule.onRoot().performTouchInput {
            down(Offset(centerX, height * 0.2f))
            moveTo(Offset(centerX, height * 0.25f), 150)
            moveTo(Offset(centerX, height * 0.32f), 150)
        }
        assertTrue(top() > initial)
        rule.onRoot().performTouchInput { advanceEventTime(200); up() }
        assertEquals(initial, top(), 1f)

        rule.onRoot().performTouchInput {
            swipe(Offset(centerX, height * 0.2f), Offset(centerX, height * 0.65f), 700)
        }
        collapse.assertDoesNotExist()
        rule.onNavItem(home).assertIsSelected()
    }

    @Test
    fun fullPlayer_fastShortSwipeCloses() {
        setApp()
        rule.onNode(hasClickLabel(str(R.string.player_open))).performClick()
        rule.onRoot().performTouchInput {
            swipe(Offset(centerX, height * 0.2f), Offset(centerX, height * 0.4f), 90)
        }
        rule.onNodeWithContentDescription(str(R.string.player_collapse)).assertDoesNotExist()
    }

    @Test
    fun fullPlayer_overSubscriptionDetail_backClosesPlayerFirst() {
        setApp()
        rule.onNavItem(subscriptions).performClick()
        rule.onNodeWithText("代码与咖啡").performClick()
        rule.onNodeWithText(str(R.string.podcast_play_latest)).assertIsDisplayed()
        rule.onNode(hasClickLabel(str(R.string.player_open))).performClick()
        val collapse = str(R.string.player_collapse)
        rule.onNodeWithContentDescription(collapse).assertIsDisplayed()

        Espresso.pressBack()                      // 第一次：只收起播放器，下面的节目详情还在
        rule.onNodeWithContentDescription(collapse).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.podcast_play_latest)).assertIsDisplayed()

        Espresso.pressBack()                      // 第二次：才关掉节目详情，回到网格
        rule.onNodeWithText(str(R.string.podcast_play_latest)).assertDoesNotExist()
        rule.onNavItem(subscriptions).assertIsSelected()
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
    fun expanded_paneMiniPlayer_inHomeAndSubscriptionsDetailPane() {
        setApp(NavigationLayout.ExpandedRail)

        // 首页右栏底部：Pane 样式，没有快退 / 快进
        rule.onNodeWithContentDescription(str(R.string.player_pause)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.player_seek_back, 15)).assertDoesNotExist()

        // 订阅页有了详情栏（第 4 周周四），迷你播放器同样停靠在右栏底部
        rule.onNavItem(subscriptions).performClick()
        rule.onNodeWithTag(SubscriptionsDetailPaneTag).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.player_pause)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.player_seek_back, 15)).assertDoesNotExist()

        // 还没有详情栏的页面：外壳在 Expanded 不悬浮迷你播放器
        rule.onNavItem(profile).performClick()
        rule.onNodeWithContentDescription(str(R.string.player_pause)).assertDoesNotExist()
    }

    @Test
    fun compact_openPodcast_hidesBottomBar_backRestoresIt() {
        setApp()

        rule.onNodeWithText("代码与咖啡").performClick()

        rule.onNodeWithText(str(R.string.podcast_play_latest)).assertIsDisplayed()
        rule.onNavItem(home).assertDoesNotExist()   // 二级页隐藏底部导航栏

        rule.onNodeWithContentDescription(str(R.string.action_back)).performClick()

        rule.onNavItem(home).assertIsSelected()
        rule.onNodeWithText(str(R.string.podcast_play_latest)).assertDoesNotExist()
    }

    @Test
    fun compact_unsubscribe_cancelStays_confirmReturnsAndRemovesPodcast() {
        setApp()
        rule.onNodeWithText("代码与咖啡").performClick()
        rule.onNodeWithText(str(R.string.action_subscribed)).performClick()
        rule.onNodeWithText(str(R.string.action_cancel)).performClick()
        rule.onNodeWithText(str(R.string.action_subscribed)).performClick()
        rule.onNodeWithText(str(R.string.podcast_unsubscribe_confirm)).performClick()

        rule.onNavItem(home).assertIsSelected()
        rule.onNodeWithText("代码与咖啡").assertDoesNotExist()
    }

    @Test
    fun medium_switchingTabsRestoresPodcast_reselectingHomeClosesIt() {
        val shell = createViewModel()
        rule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(704.dp, 840.dp))) {
                TestApp(shell, NavigationLayout.MediumRail)
            }
        }
        rule.onNodeWithText("代码与咖啡").performClick()
        rule.onNavItem(home).assertIsSelected()
        rule.onNavItem(subscriptions).performClick()
        rule.onNavItem(home).performClick()
        rule.onNodeWithText(str(R.string.podcast_play_latest)).assertIsDisplayed()

        rule.onNavItem(home).performClick()
        rule.onNodeWithText(str(R.string.podcast_play_latest)).assertDoesNotExist()
        rule.onNodeWithText("代码与咖啡").assertIsDisplayed()
    }

    @Test
    fun expanded_openAndClosePodcast_swapsRightPaneAndKeepsMiniPlayer() {
        val shell = createViewModel()
        rule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(880.dp, 760.dp))) {
                TestApp(shell, NavigationLayout.ExpandedRail)
            }
        }
        rule.onNodeWithTag(HomeLatestPaneTag).assertIsDisplayed()
        rule.onNodeWithText("代码与咖啡").performClick()
        rule.onNodeWithTag(HomeLatestPaneTag).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.podcast_play_latest)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.player_pause)).assertIsDisplayed()

        rule.onNodeWithContentDescription(str(R.string.action_close)).performClick()
        rule.onNodeWithTag(HomeLatestPaneTag).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.podcast_play_latest)).assertDoesNotExist()
    }

    @Test
    fun compact_subscriptionDetail_hidesBottomBar_backRestoresGrid() {
        setApp()
        rule.onNavItem(subscriptions).performClick()

        rule.onNodeWithText("夜航电台").performClick()

        // 订阅页内的单栏详情（不是 NavHost 二级页），同样隐藏底部栏
        rule.onNodeWithText(str(R.string.podcast_play_latest)).assertIsDisplayed()
        rule.onNavItem(subscriptions).assertDoesNotExist()

        rule.onNodeWithContentDescription(str(R.string.action_back)).performClick()

        rule.onNavItem(subscriptions).assertIsSelected()
        // 样本里 3 个节目各有 1 集未听；打开过的夜航电台被标记为已查看，剩 2 集
        rule.onNodeWithText(str(R.string.subscriptions_stats, 12, 2)).assertIsDisplayed()
    }

    @Test
    fun medium_podcastThenEpisode_keepsHomeSelected_backStepByStep() {
        val shell = createViewModel()
        rule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(704.dp, 840.dp))) {
                TestApp(shell, NavigationLayout.MediumRail)
            }
        }
        rule.onNodeWithText("代码与咖啡").performClick()
        rule.onNodeWithText("独立开发者的第一年").performClick()

        rule.onNodeWithTag(EpisodeDetailListTag).assertIsDisplayed()
        rule.onNavItem(home).assertIsSelected()          // 隔了两层仍属于"首页"

        // 切走再切回来：仍停在单集详情；再点一次"首页"直接回到一级页面
        rule.onNavItem(subscriptions).performClick()
        rule.onNavItem(home).performClick()
        rule.onNodeWithTag(EpisodeDetailListTag).assertIsDisplayed()

        rule.onNodeWithContentDescription(str(R.string.action_back)).performClick()
        rule.onNodeWithTag(EpisodeDetailListTag).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.podcast_play_latest)).assertIsDisplayed()

        rule.onNodeWithText("独立开发者的第一年").performClick()
        rule.onNavItem(home).performClick()
        rule.onNodeWithText(str(R.string.home_search_hint)).assertIsDisplayed()
    }

    /** 二级页动画的方向：前进时下层页向左让，返回时从左边回来；切 Tab 只淡入淡出，不滑动。 */
    @Test
    fun medium_secondaryPages_slideWithinTab_fadeBetweenTabs() {
        val shell = createViewModel()
        rule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(704.dp, 840.dp))) {
                TestApp(shell, NavigationLayout.MediumRail)
            }
        }
        fun left(matcher: SemanticsMatcher) = rule.onNode(matcher).fetchSemanticsNode().positionInRoot.x
        fun midway(action: () -> Unit, check: () -> Unit) {
            rule.mainClock.autoAdvance = false
            action()
            rule.mainClock.advanceTimeBy(130)
            check()
            rule.mainClock.autoAdvance = true
            rule.waitForIdle()
        }
        val podcastPage = hasText(str(R.string.podcast_play_latest))
        val episodePage = hasTestTag(EpisodeDetailListTag)

        rule.onNodeWithText("代码与咖啡").performClick()
        val podcastLeft = left(podcastPage)
        midway({ rule.onNodeWithText("独立开发者的第一年").performClick() }) {
            assertTrue(left(podcastPage) < podcastLeft)
        }
        val episodeLeft = left(episodePage)

        rule.onNavItem(subscriptions).performClick()
        midway({ rule.onNavItem(home).performClick() }) {
            assertEquals(episodeLeft, left(episodePage), 0.5f)
        }

        midway({ rule.onNodeWithContentDescription(str(R.string.action_back)).performClick() }) {
            assertTrue(left(episodePage) > episodeLeft)
            assertTrue(left(podcastPage) < podcastLeft)
        }
        assertEquals(podcastLeft, left(podcastPage), 0.5f)
    }

    /** 订阅 → 节目 → 单集三级：左栏换几集都只算一层，返回一次就回到订阅页。点章节从那里开始播。 */
    @Test
    fun expanded_subscriptionEpisode_switchInListPane_chapterPlays_backOnce() {
        val shell = createViewModel()
        rule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(880.dp, 760.dp))) {
                TestApp(shell, NavigationLayout.ExpandedRail)
            }
        }
        rule.onNavItem(subscriptions).performClick()
        rule.onNodeWithText("独立开发者的第一年").performClick()      // 右栏默认是第一个节目"代码与咖啡"
        rule.onNodeWithTag(EpisodeListPaneTag).assertIsDisplayed()
        rule.onNavItem(subscriptions).assertIsSelected()
        rule.onNodeWithContentDescription(str(R.string.player_pause)).assertIsDisplayed()   // 右栏底部的迷你播放器

        rule.onNodeWithText(str(R.string.episode_tab_chapters, 2)).performClick()
        rule.onNodeWithText("第一笔收入").performClick().assertIsSelected()
        rule.runOnIdle {
            val nowPlaying = shell.uiState.value.nowPlaying!!
            assertEquals("coffee-code-140", nowPlaying.episodeId)
            assertEquals(600_000L, nowPlaying.positionMs)
        }

        rule.onNode(hasText("Room 迁移踩坑实录") and hasAnyAncestor(hasTestTag(EpisodeListPaneTag))).performClick()
        rule.onNode(hasText("Room 迁移踩坑实录") and hasAnyAncestor(hasTestTag(EpisodeDetailPaneTag))).assertIsDisplayed()

        rule.onNodeWithContentDescription(str(R.string.action_back)).performClick()
        rule.onNodeWithTag(EpisodeListPaneTag).assertDoesNotExist()
        rule.onNodeWithTag(SubscriptionsDetailPaneTag).assertIsDisplayed()
    }

    @Test
    fun compact_subscriptionEpisode_podcastNameReturnsToDetail_bottomBarNeverFlashes() {
        setApp()
        rule.onNavItem(subscriptions).performClick()
        rule.onNodeWithText("代码与咖啡").performClick()
        rule.onNodeWithText("独立开发者的第一年").performClick()
        rule.onNodeWithTag(EpisodeDetailListTag).assertIsDisplayed()
        rule.onNavItem(subscriptions).assertDoesNotExist()

        // 点节目名：返回订阅页里的节目详情，不再压一层。逐帧检查，底部栏一帧都不能出现
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("代码与咖啡").performClick()
        repeat(30) {
            rule.mainClock.advanceTimeByFrame()
            rule.onNavItem(subscriptions).assertDoesNotExist()
        }
        rule.mainClock.autoAdvance = true

        rule.onNodeWithTag(EpisodeDetailListTag).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.podcast_play_latest)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.action_back)).performClick()
        rule.onNavItem(subscriptions).assertIsSelected()          // 已经回到网格，没有多出来的一层
    }
}
