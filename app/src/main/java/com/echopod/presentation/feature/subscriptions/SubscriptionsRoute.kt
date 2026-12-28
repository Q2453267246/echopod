package com.echopod.presentation.feature.subscriptions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.presentation.feature.podcast.PodcastDetailNavigation
import com.echopod.presentation.feature.podcast.PodcastDetailPane
import com.echopod.presentation.feature.podcast.PodcastDetailRoute
import com.echopod.presentation.feature.podcast.PodcastDetailViewModel

/**
 * 订阅页的有状态入口：收集 [SubscriptionsViewModel] 的状态，按导航形态选布局，把导入事件转给外壳。
 *
 * Compact 下选中节目时订阅页自己切到单栏详情（不开 NavHost 路由，week-04-plan §1.3 决定 9），
 * 这时通过 [onDetailVisibleChange] 让外壳隐藏底部栏；
 * 离开订阅页时不报告，外壳自己判断当前是不是订阅 Tab。
 *
 * @param podcastDetailViewModel 详情用的 ViewModel，和首页同一个工厂（参数是节目 id）。
 * @param onPlayEpisode 详情里的播放入口，交给外壳。
 * @param onOpenEpisode 详情里点单集行：打开单集详情（NavHost 二级页）。
 * @param bottomExtraPadding 网格 / Medium 卡片的底部留白：迷你播放器 + Compact 底部导航栏。
 * @param detailBottomExtraPadding Compact 单栏详情的底部留白：导航栏已隐藏，只有迷你播放器。
 */
@Composable
fun SubscriptionsRoute(
    viewModel: SubscriptionsViewModel,
    layout: NavigationLayout,
    onImportClick: () -> Unit,
    onDetailVisibleChange: (Boolean) -> Unit,
    podcastDetailViewModel: @Composable (String) -> PodcastDetailViewModel,
    onPlayEpisode: (String) -> Unit,
    onOpenEpisode: (String) -> Unit,
    horizontalPadding: Dp,
    bottomExtraPadding: Dp,
    modifier: Modifier = Modifier,
    paneMiniPlayer: (@Composable (Modifier) -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val detailVisible = layout == NavigationLayout.BottomBar && state.selectedPodcastId != null
    val currentOnDetailVisibleChange by rememberUpdatedState(onDetailVisibleChange)
    LaunchedEffect(detailVisible) { currentOnDetailVisibleChange(detailVisible) }

    SubscriptionsScreen(
        state = state,
        layout = layout,
        onEvent = { event ->
            if (event == SubscriptionsEvent.ImportClicked) onImportClick() else viewModel.onEvent(event)
        },
        horizontalPadding = horizontalPadding,
        bottomExtraPadding = bottomExtraPadding,
        modifier = modifier,
        podcastPage = { podcastId ->
            PodcastDetailRoute(
                viewModel = podcastDetailViewModel(podcastId),
                onBack = { viewModel.onEvent(SubscriptionsEvent.DetailClosed) },
                onPlayEpisode = onPlayEpisode,
                onOpenEpisode = onOpenEpisode,
                horizontalPadding = horizontalPadding,
                bottomExtraPadding = bottomExtraPadding,
            )
        },
        podcastPane = { podcastId, markViewed, bottomPadding, paneModifier ->
            PodcastDetailPane(
                viewModel = podcastDetailViewModel(podcastId),
                // 取消订阅完成：清掉选中，卡片 / 右栏自动换成列表第一个
                onClose = { viewModel.onEvent(SubscriptionsEvent.DetailClosed) },
                onPlayEpisode = onPlayEpisode,
                onOpenEpisode = onOpenEpisode,
                modifier = paneModifier,
                navigation = PodcastDetailNavigation.None,
                bottomPadding = bottomPadding,
                markViewed = markViewed,
            )
        },
        paneMiniPlayer = paneMiniPlayer,
    )
}