package com.echopod.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.adaptive.rememberBookModeHinge
import com.echopod.core.designsystem.component.NavigationBarContainerHeight
import com.echopod.presentation.feature.discover.DiscoverScreen
import com.echopod.presentation.feature.episode.EpisodeDetailRoute
import com.echopod.presentation.feature.episode.EpisodeDetailViewModel
import com.echopod.presentation.feature.home.HomeRoute
import com.echopod.presentation.feature.home.HomeViewModel
import com.echopod.presentation.feature.podcast.PodcastDetailRoute
import com.echopod.presentation.feature.podcast.PodcastDetailViewModel
import com.echopod.presentation.feature.profile.ProfileScreen
import com.echopod.presentation.feature.subscriptions.SubscriptionsRoute
import com.echopod.presentation.feature.subscriptions.SubscriptionsViewModel
import com.echopod.presentation.shell.MiniPlayerStyle
import com.echopod.presentation.shell.miniPlayerStyleFor

/**
 * 获取节目详情 ViewModel 的默认方式：Hilt 辅助注入，[podcastId] 作为参数。
 * `key` 让同一个宿主（例如首页 Expanded 右栏）里不同节目各有自己的实例。
 */
val defaultPodcastDetailViewModel: @Composable (String) -> PodcastDetailViewModel = { podcastId ->
    hiltViewModel<PodcastDetailViewModel, PodcastDetailViewModel.Factory>(key = "podcast:$podcastId") { factory ->
        factory.create(podcastId)
    }
}

/** 获取单集详情 ViewModel 的默认方式，写法同 [defaultPodcastDetailViewModel]。 */
val defaultEpisodeDetailViewModel: @Composable (String) -> EpisodeDetailViewModel = { episodeId ->
    hiltViewModel<EpisodeDetailViewModel, EpisodeDetailViewModel.Factory>(key = "episode:$episodeId") { factory ->
        factory.create(episodeId)
    }
}

/**
 * 应用导航图。起始页为首页。
 *
 * 一级 Tab 之间用 200ms 淡入淡出，而不是左右滑动：
 * Tab 是平级关系，滑动会暗示前进/后退的层级。
 * 二级页面（节目详情、单集详情）用 300ms 从右侧推入、返回时向右退出。
 * 动画统一写在 PageTransitions.kt，`composable<…>` 里不要单独写：
 * 只写 `enterTransition` 时 `popEnterTransition` 会沿用它，返回时下层页也从右边滑进来。
 *
 * 页面不自己读窗口尺寸：左右边距、迷你播放器留白、是否显示首页"导入"按钮都由这里按导航形态算好再传入。
 *
 * @param onImportClick 首页标题栏"导入"按钮的点击（仅 Compact 显示），与 Rail FAB 发同一个事件。
 * @param hasMiniPlayer 当前是否显示悬浮迷你播放器；为 true 时列表底部额外留出播放器高度。
 *   Compact 一级页面还会额外留出底部导航栏的高度（导航栏浮在内容上方）。
 * @param homeViewModel 获取首页 ViewModel 的工厂函数；默认在首页目的地内通过 `hiltViewModel()` 获取，UI 测试中可替换为手动构造的实例。
 * @param podcastDetailViewModel 获取节目详情 ViewModel，UI 测试可替换为手动构造的实例。
 * @param episodeDetailViewModel 获取单集详情 ViewModel，同上。
 * @param paneMiniPlayer Expanded 下放在页面详情栏底部的迷你播放器（外壳不悬浮）；没有在播时为 null。
 * @param onPlayEpisode 各页面的播放入口，由外壳统一处理（通知权限 + PlayEpisodeUseCase）。
 * @param onPlayEpisodeAt 从指定位置（毫秒）播放一集，单集详情点章节用；同样由外壳处理。
 */
@Composable
fun EchoPodNavHost(
    appState: EchoPodAppState,
    onImportClick: () -> Unit,
    hasMiniPlayer: Boolean = false,
    homeViewModel: @Composable () -> HomeViewModel = { hiltViewModel() },
    podcastDetailViewModel: @Composable (String) -> PodcastDetailViewModel = defaultPodcastDetailViewModel,
    episodeDetailViewModel: @Composable (String) -> EpisodeDetailViewModel = defaultEpisodeDetailViewModel,
    subscriptionsViewModel: @Composable () -> SubscriptionsViewModel = { hiltViewModel() },
    onPlayEpisode: (String) -> Unit = {},
    onPlayEpisodeAt: (String, Long) -> Unit = { _, _ -> },
    onSubscriptionDetailVisibleChange: (Boolean) -> Unit = {},
    paneMiniPlayer: (@Composable (Modifier) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val layout = appState.navigationLayout
    val bookHinge = rememberBookModeHinge()
    val horizontalPadding = when (layout) {
        NavigationLayout.BottomBar -> 16.dp
        else -> 24.dp
    }

    // 迷你播放器占位高度与 MiniPlayerStyle 同源；Expanded 返回 null → 0dp
    val bottomExtraPadding =
        if (hasMiniPlayer) miniPlayerStyleFor(layout)?.reservedHeight ?: 0.dp else 0.dp
    // Compact：外壳的底部导航栏浮在内容上方，显示它的一级页面在底部额外让出它的高度；
    // 二级页（节目详情、订阅页单栏详情）导航栏已隐藏，只留迷你播放器
    val topLevelBottomPadding = bottomExtraPadding +
            if (layout == NavigationLayout.BottomBar) NavigationBarContainerHeight else 0.dp
    NavHost(
        navController = appState.navController,
        startDestination = HomeRoute,
        // 下层页会向左移出 1/4，裁掉超出部分，不盖住左边的 Rail
        modifier = modifier.clipToBounds(),
        enterTransition = { pageEnter() },
        exitTransition = { pageExit() },
        popEnterTransition = { pagePopEnter() },
        popExitTransition = { pagePopExit() },
    ) {
        composable<HomeRoute> {
            HomeRoute(
                viewModel = homeViewModel(),
                layout = layout,
                onImportClick = onImportClick,
                onOpenSubscriptions = { appState.navigateToTopLevel(TopLevelDestination.SUBSCRIPTIONS) },
                onOpenDiscover = { appState.navigateToTopLevel(TopLevelDestination.DISCOVER) },
                onPlayEpisode = onPlayEpisode,
                onOpenEpisode = appState::navigateToEpisode,
                horizontalPadding = horizontalPadding,
                onOpenPodcast = appState::navigateToPodcast,
                podcastDetailViewModel = podcastDetailViewModel,
                // Expanded：外壳不悬浮迷你播放器，首页右栏底部要给 Pane 样式留位置
                bottomExtraPadding = if (layout == NavigationLayout.ExpandedRail && paneMiniPlayer != null) {
                    MiniPlayerStyle.Pane.reservedHeight
                } else {
                    topLevelBottomPadding
                },
                paneMiniPlayer = paneMiniPlayer,
                bookHinge = bookHinge,
            )
        }

        composable<PodcastRoute> { entry ->
            val podcastId = entry.toRoute<PodcastRoute>().podcastId
            PodcastDetailRoute(
                viewModel = podcastDetailViewModel(podcastId),
                onBack = { appState.popBackStackFrom(entry) },
                onPlayEpisode = onPlayEpisode,
                onOpenEpisode = appState::navigateToEpisode,
                horizontalPadding = horizontalPadding,
                // Expanded 没有悬浮迷你播放器（它在首页右栏里），不需要留白
                bottomExtraPadding = if (layout == NavigationLayout.ExpandedRail) 0.dp else bottomExtraPadding,
            )
        }

        composable<EpisodeRoute> { entry ->
            val episodeId = entry.toRoute<EpisodeRoute>().episodeId
            EpisodeDetailRoute(
                initialEpisodeId = episodeId,
                episodeDetailViewModel = episodeDetailViewModel,
                podcastDetailViewModel = podcastDetailViewModel,
                layout = layout,
                onBack = { appState.popBackStackFrom(entry) },
                onOpenPodcast = { podcastId -> appState.openPodcastFromEpisode(entry, podcastId) },
                onPlayEpisode = onPlayEpisode,
                onPlayEpisodeAt = onPlayEpisodeAt,
                horizontalPadding = horizontalPadding,
                // 和首页、订阅页一样：Expanded 的迷你播放器停靠在右栏底部，右栏留出它的高度
                bottomExtraPadding = if (layout == NavigationLayout.ExpandedRail && paneMiniPlayer != null) {
                    MiniPlayerStyle.Pane.reservedHeight
                } else {
                    bottomExtraPadding
                },
                paneMiniPlayer = paneMiniPlayer,
            )
        }

        composable<DiscoverRoute> {
            DiscoverScreen(
                horizontalPadding = horizontalPadding,
                bottomExtraPadding = topLevelBottomPadding
            )
        }
        composable<SubscriptionsRoute> {
            SubscriptionsRoute(
                viewModel = subscriptionsViewModel(),
                layout = layout,
                onImportClick = onImportClick,
                onDetailVisibleChange = onSubscriptionDetailVisibleChange,
                podcastDetailViewModel = podcastDetailViewModel,
                onPlayEpisode = onPlayEpisode,
                onOpenEpisode = appState::navigateToEpisode,
                horizontalPadding = horizontalPadding,
                // 和首页一样：Expanded 的迷你播放器停靠在右栏底部，右栏留出它的高度
                bottomExtraPadding = if (layout == NavigationLayout.ExpandedRail && paneMiniPlayer != null) {
                    MiniPlayerStyle.Pane.reservedHeight
                } else {
                    bottomExtraPadding
                },
                paneMiniPlayer = paneMiniPlayer,
            )
        }
        composable<ProfileRoute> {
            ProfileScreen(
                horizontalPadding = horizontalPadding,
                bottomExtraPadding = topLevelBottomPadding
            )
        }
    }
}
