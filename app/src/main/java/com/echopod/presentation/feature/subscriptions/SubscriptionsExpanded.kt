package com.echopod.presentation.feature.subscriptions

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.component.EchoPodPullToRefreshBox
import com.echopod.core.designsystem.component.PodcastListItem
import com.echopod.presentation.feature.common.DetailPaneSurface
import com.echopod.presentation.feature.common.NoSubscriptionsState
import com.echopod.presentation.feature.common.PaneMiniPlayerMargin
import com.echopod.presentation.feature.common.relativeTimeText

/** UI 测试定位 Expanded 左栏列表、右栏。 */
internal const val SubscriptionsListTag = "subscriptions_list"
internal const val SubscriptionsDetailPaneTag = "subscriptions_detail_pane"

// FoldListDetail.dc.html：左栏宽 300、上 18、左右 12（页头和 Chip 再缩进 4）；行间距 2
private val ListPaneWidth = 300.dp
private val ListPaneHorizontal = 12.dp
private val ListPaneTop = 18.dp
private val ListHeaderInset = 4.dp

/** 右栏换节目：和首页右栏一样淡入淡出 300ms。 */
private const val PaneSwitchMillis = 300

/**
 * Expanded：`ListDetailPaneScaffold` 双栏（03-展开-横向订阅双栏（Expanded）.png，week-04-plan §1.3 决定 8）。
 *
 * - 左栏：页头（统计 + 排序 + 刷新）、筛选、[PodcastListItem] 列表，可下拉刷新；
 * - 右栏：[DetailPaneSurface]（`card` 底 + 分隔线）里的节目详情，底部停靠 Pane 样式迷你播放器。
 *
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun SubscriptionsExpanded(
    state: SubscriptionsUiState,
    listState: LazyListState,
    onEvent: (SubscriptionsEvent) -> Unit,
    podcastPane: @Composable (podcastId: String, markViewed: Boolean, bottomPadding: Dp, modifier: Modifier) -> Unit,
    modifier: Modifier,
    paneBottomPadding: Dp,
    paneMiniPlayer: (@Composable (Modifier) -> Unit)?,
) {

    val directive = calculatePaneScaffoldDirective(currentWindowAdaptiveInfo()).copy(
        maxHorizontalPartitions = 2,
        horizontalPartitionSpacerSize = 0.dp,
    )

    val navigator = rememberListDetailPaneScaffoldNavigator<Nothing>(scaffoldDirective = directive)

    ListDetailPaneScaffold(
        directive = directive,
        value = navigator.scaffoldValue,
        modifier = modifier.fillMaxSize(),
        listPane = {
            AnimatedPane(Modifier.preferredWidth(ListPaneWidth)) {
                SubscriptionListPane(
                    state = state,
                    listState = listState,
                    onEvent = onEvent
                )
            }
        },
        detailPane = {
            AnimatedPane {
                DetailPaneSurface(
                    miniPlayer = paneMiniPlayer,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(SubscriptionsDetailPaneTag),
                ) {
                    Crossfade(
                        targetState = state.paneSelectedPodcastId,
                        animationSpec = tween(PaneSwitchMillis),
                        label = "subscriptionsPane"
                    ) { podcastId ->
                        if (podcastId != null) {
                            podcastPane(
                                podcastId,
                                podcastId == state.selectedPodcastId,
                                PaneMiniPlayerMargin + paneBottomPadding,
                                Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    )

}

@Composable
private fun SubscriptionListPane(
    state: SubscriptionsUiState,
    listState: LazyListState,
    onEvent: (SubscriptionsEvent) -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(top = ListPaneTop),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SubscriptionsHeader(
            state = state,
            onEvent = onEvent,
            modifier = Modifier.padding(
                start = ListPaneHorizontal + ListHeaderInset,
                end = ListPaneHorizontal - 4.dp
            )
        )
        if (state.isEmpty) {
            NoSubscriptionsState(
                onImportClick = { onEvent(SubscriptionsEvent.ImportClicked) },
                modifier = Modifier.padding(horizontal = ListPaneHorizontal),
            )
            return@Column
        }
        SubscriptionFilterRow(state, onEvent, ListPaneHorizontal + ListHeaderInset)

        EchoPodPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { onEvent(SubscriptionsEvent.Refresh) },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(SubscriptionsListTag),
                contentPadding = PaddingValues(start = ListPaneHorizontal, end = ListPaneHorizontal, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(state.podcasts, key = { it.podcastId }) { item ->
                    PodcastListItem(
                        title = item.title,
                        subtitle = listSubtitle(item),
                        selected = item.podcastId == state.paneSelectedPodcastId,
                        onClick = { onEvent(SubscriptionsEvent.PodcastSelected(item.podcastId)) },
                        artworkUrl = item.artworkUrl,
                        hasUpdate = item.hasUpdate,
                        refreshFailed = item.isRefreshFailed
                    )
                }
            }
        }

    }
}

@Composable
private fun listSubtitle(item: SubscriptionItem): String = when {
    item.isRefreshFailed -> stringResource(R.string.subscriptions_refresh_failed)
    item.unplayedCount > 0 ->
        stringResource(R.string.subscriptions_list_subtitle, item.unplayedCount, relativeTimeText(item.lastUpdated))
    else -> relativeTimeText(item.lastUpdated)
}