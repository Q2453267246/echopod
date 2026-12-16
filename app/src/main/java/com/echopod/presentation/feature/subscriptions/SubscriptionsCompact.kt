package com.echopod.presentation.feature.subscriptions

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.core.designsystem.component.EchoPodPullToRefreshBox
import com.echopod.core.designsystem.component.PodcastGridItem
import com.echopod.presentation.feature.common.NoSubscriptionsState

/** Quiet Paper 动效规范：页面切换 300ms。和 NavHost 二级页一样从右侧推入。 */
private const val DetailSlideMillis = 300

/**
 * Compact：页头 + 筛选 + 三列网格（04-订阅.png）。
 *
 * 选中节目后在订阅页内切到单栏详情（[podcastPage]），系统返回键 / 详情返回键回到网格。
 * 网格的 [gridState] 由调用方创建，切到详情再回来时滚动位置还在。
 */
@Composable
internal fun SubscriptionsCompact(
    state: SubscriptionsUiState,
    gridState: LazyGridState,
    onEvent: (SubscriptionsEvent) -> Unit,
    podcastPage: @Composable (String) -> Unit,
    modifier: Modifier,
    horizontalPadding: Dp,
    bottomExtraPadding: Dp,
) {
    BackHandler(enabled = state.selectedPodcastId != null) { onEvent(SubscriptionsEvent.DetailClosed) }

    AnimatedContent(
        targetState = state.selectedPodcastId,
        modifier = modifier.fillMaxSize(),
        transitionSpec = {
            if (targetState != null) {
                slideInHorizontally(tween(DetailSlideMillis)) { it } togetherWith
                        slideOutHorizontally(tween(DetailSlideMillis)) { -it / 4 }
            } else {
                // 返回：AnimatedContent 默认把新内容（网格）画在上层，没有背景的网格会叠在滑出的详情上。
                // 和 NavHost 返回一样，让退出的详情留在上层，滑走后露出下面的网格
                (slideInHorizontally(tween(DetailSlideMillis)) { -it / 4 } togetherWith
                        slideOutHorizontally(tween(DetailSlideMillis)) { it })
                    .apply { targetContentZIndex = -1f }
            }
        },
        label = "subscriptionsDetail",
    ) { selectedPodcastId ->
        if (selectedPodcastId != null) {
            podcastPage(selectedPodcastId)
        } else {
            SubscriptionsGrid(state, gridState, onEvent, horizontalPadding, bottomExtraPadding)
        }

    }
}

@Composable
private fun SubscriptionsGrid(
    state: SubscriptionsUiState,
    gridState: LazyGridState,
    onEvent: (SubscriptionsEvent) -> Unit,
    horizontalPadding: Dp,
    bottomExtraPadding: Dp,
) {
    Column(Modifier.fillMaxSize()) {
        SubscriptionsHeader(
            state = state,
            onEvent = onEvent,
            modifier = Modifier
                .statusBarsPadding()
                .padding(top = 20.dp, bottom = 16.dp)
                .padding(start = horizontalPadding, end = horizontalPadding - 4.dp),
        )
        if (state.isEmpty) {
            NoSubscriptionsState(
                onImportClick = { onEvent(SubscriptionsEvent.ImportClicked) },
                modifier = Modifier.padding(horizontal = horizontalPadding),
            )
            return@Column
        }
        SubscriptionFilterRow(state, onEvent, horizontalPadding, Modifier.padding(bottom = 16.dp))
        EchoPodPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { onEvent(SubscriptionsEvent.Refresh) },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = gridState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(SubscriptionsGridTag),
                contentPadding = PaddingValues(
                    start = horizontalPadding,
                    end = horizontalPadding,
                    bottom = 16.dp + bottomExtraPadding +
                            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(state.podcasts, key = { it.podcastId }) { item ->
                    PodcastGridItem(
                        title = item.title,
                        onClick = { onEvent(SubscriptionsEvent.PodcastSelected(item.podcastId)) },
                        subtitle = subscriptionSubtitle(item),
                        refreshFailed = item.isRefreshFailed,
                        unreadCount = item.unplayedCount,
                        emphasizeTitle = true,
                        artworkUrl = item.artworkUrl,
                    )
                }
            }
        }
    }
}