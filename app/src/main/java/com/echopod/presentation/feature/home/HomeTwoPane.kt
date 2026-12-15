package com.echopod.presentation.feature.home

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.adaptive.VerticalHinge
import com.echopod.core.adaptive.twoPaneSplit
import com.echopod.core.designsystem.component.ContinueListeningWideCard
import com.echopod.core.designsystem.component.EchoPodPullToRefreshBox
import com.echopod.core.designsystem.component.EpisodeListItem
import com.echopod.core.designsystem.component.EpisodePlayButton
import com.echopod.core.designsystem.component.SectionHeader
import com.echopod.core.designsystem.component.WideCardSize
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.presentation.feature.common.NoSubscriptionsState

/** UI 测试定位 Expanded 右栏（最新更新）用的标签。左栏沿用 [HomeListTag]。 */
internal const val HomeLatestPaneTag = "home_latest_pane"

// 数值取自 FoldHomeLandscape.dc.html（840×704 窗口：Rail 80 + 纸面 752 = 左栏 392 + 右栏 360）
private const val ListPaneWeight = 392f
private const val DetailPaneWeight = 360f
private const val ListPaneFraction = 392f / 752f
private val MinPaneWidth = 280.dp           // 跟随铰链时，任何一栏都不窄于它
private val ListPaneHorizontal = 16.dp
private val ListPaneTop = 18.dp
private val ListPaneBottom = 16.dp
private val ListPaneGap = 16.dp            // 左栏各块之间
private val ListSectionHeaderGap = 10.dp   // 区块标题与内容之间
private val DetailPaneHorizontal = 20.dp
private val DetailPaneTop = 20.dp
private val PaneMiniPlayerMargin = 12.dp
private const val ExpandedSubscriptionColumns = 4
private const val ExpandedSubscriptionRows = 2

/** 右栏在"最新更新"和节目详情之间切换：页面切换 300ms。 */
private const val PaneSwitchMillis = 300

/**
 * Expanded 首页：左栏（固定的页头与整宽搜索框，下面滚动的继续收听、我的订阅 4 × 2）+ 右栏详情栏（最新更新 + 迷你播放器）。
 *
 * 外壳的"纸面"已经避开系统栏并裁好圆角，这里不再加 inset 留白。
 * 左栏是页面底色（纸面的 `background`），右栏是 `card` 底，中间 1dp `outline` 分隔线。
 * 点击左栏订阅时，通过 [podcastPane] 在右栏展示详情，关闭后回到最新更新。
 * 两栏各自滚动；[listState]、[paneState] 由 [HomeScreen] 在分支之前创建。
 *
 * 默认按设计稿 392 : 360 切分；书本模式（[bookHinge] 不为 null）时左栏右边缘对齐铰链，见 [twoPaneSplit]。
 * 铰链是窗口坐标，所以要先知道双栏容器在窗口中的 x（`onGloballyPositioned`）。
 */
@Composable
internal fun HomeTwoPane(
    state: HomeUiState,
    listState: LazyListState,
    paneState: LazyListState,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
    paneBottomPadding: Dp = 0.dp,
    paneMiniPlayer: (@Composable (Modifier) -> Unit)? = null,
    bookHinge: VerticalHinge? = null,
    podcastPane: (@Composable (podcastId: String, bottomPadding: Dp) -> Unit)? = null,
) {
    var containerLeft by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { containerLeft = it.positionInWindow().x },
    ) {
        val density = LocalDensity.current
        val split = twoPaneSplit(
            containerLeft = containerLeft,
            containerWidth = constraints.maxWidth.toFloat(),
            hinge = bookHinge,
            defaultFraction = ListPaneFraction,
            minPaneWidth = with(density) { MinPaneWidth.toPx() },
        )
        Row(Modifier.fillMaxSize()) {
            HomeListPane(
                state = state,
                listState = listState,
                onEvent = onEvent,
                modifier = Modifier
                    .width(with(density) { split.listWidth.toDp() })
                    .fillMaxHeight(),
            )
            if (split.gap > 0f) {
                Spacer(Modifier.width(with(density) { split.gap.toDp() }))
            }
            DetailPaneSurface(
                miniPlayer = paneMiniPlayer,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                val selected = state.selectedPodcastId.takeIf { podcastPane != null }
                Crossfade(targetState = selected, animationSpec = tween(PaneSwitchMillis), label = "homePane") { podcastId ->
                    if (podcastId != null && podcastPane != null) {
                        podcastPane(podcastId, PaneMiniPlayerMargin + paneBottomPadding)
                    } else {
                        LatestEpisodesList(
                            state = state,
                            paneState = paneState,
                            onEvent = onEvent,
                            bottomPadding = paneBottomPadding,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 右栏的外壳：`card` 底、左侧 1dp `outline` 分隔线，底部 [miniPlayer] 悬浮在内容上。
 * 内容是"最新更新"或节目详情，两者都要自己在底部留出迷你播放器的高度。
 */
@Composable
private fun DetailPaneSurface(
    miniPlayer: (@Composable (Modifier) -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = EchoPodTheme.colors
    Box(
        modifier
            .background(colors.card)
            .drawBehind {
                val x = 0.5.dp.toPx()
                drawLine(
                    colors.outline,
                    Offset(x, 0f),
                    Offset(x, size.height),
                    strokeWidth = 1.dp.toPx()
                )
            },
    ) {
        content()
        miniPlayer?.invoke(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(PaneMiniPlayerMargin),
        )
    }
}

/**
 * 左栏。标题和整宽搜索框是 Scaffold 的 topBar，固定在顶部；下面的区块在 `LazyColumn` 里滚动。
 * 没有订阅时，搜索框下面只显示导入引导。
 */
@Composable
private fun HomeListPane(
    state: HomeUiState,
    listState: LazyListState,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            Column(
                modifier = Modifier.padding(start = ListPaneHorizontal, top = ListPaneTop, end = ListPaneHorizontal),
                verticalArrangement = Arrangement.spacedBy(ListPaneGap),
            ) {
                HomeTitle(state)
                HomeSearchBar(
                    onClick = { onEvent(HomeEvent.SearchClicked) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        // 底色由外壳的"纸面"提供；纸面已经避开系统栏，这里不再加 insets
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
    ) { innerPadding ->
        EchoPodPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { onEvent(HomeEvent.Refresh) },
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(HomeListTag),
                // 上边距 = 搜索框与第一个区块的间距
                contentPadding = PaddingValues(
                    start = ListPaneHorizontal,
                    top = ListPaneGap,
                    end = ListPaneHorizontal,
                    bottom = ListPaneBottom,
                ),
                verticalArrangement = Arrangement.spacedBy(ListPaneGap),
            ) {
                if (state.isEmpty) {
                    item(key = "empty") {
                        NoSubscriptionsState(onImportClick = { onEvent(HomeEvent.ImportClicked) })
                    }
                }
                state.continueListening?.let { item ->
                    item(key = "continue") {
                        Column(verticalArrangement = Arrangement.spacedBy(ListSectionHeaderGap)) {
                            SectionHeader(title = stringResource(R.string.home_section_continue))
                            ContinueListeningWideCard(
                                state = item.toCardState(shortRemaining = true),
                                onOpen = { onEvent(HomeEvent.ContinueListeningClicked(item.episodeId)) },
                                onTogglePlay = { onEvent(HomeEvent.TogglePlayClicked(item.episodeId)) },
                                size = WideCardSize.Dense,
                            )
                        }
                    }
                }
                if (state.subscriptions.isNotEmpty()) {
                    item(key = "subscriptions") {
                        Column(verticalArrangement = Arrangement.spacedBy(ListSectionHeaderGap)) {
                            SectionHeader(
                                title = stringResource(R.string.home_section_subscriptions),
                                actionLabel = stringResource(R.string.home_section_subscriptions_all, state.subscriptions.size),
                                onAction = { onEvent(HomeEvent.AllSubscriptionsClicked) },
                            )
                            SubscriptionGrid(
                                subscriptions = state.subscriptions,
                                columns = ExpandedSubscriptionColumns,
                                rows = ExpandedSubscriptionRows,
                                onPodcastClick = { onEvent(HomeEvent.PodcastClicked(it)) },
                                columnGap = 10.dp,
                                rowGap = 12.dp,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 右栏"最新更新"：标题右侧"3 集未听"+ 单集列表（新单集圆点、描边播放键、行间分隔线），底部留出 [bottomPadding]。 */
@Composable
private fun LatestEpisodesList(
    state: HomeUiState,
    paneState: LazyListState,
    onEvent: (HomeEvent) -> Unit,
    bottomPadding: Dp,
) {
    val colors = EchoPodTheme.colors
    LazyColumn(
        state = paneState,
        modifier = Modifier
            .fillMaxSize()
            .testTag(HomeLatestPaneTag),
        contentPadding = PaddingValues(
            start = DetailPaneHorizontal,
            top = DetailPaneTop,
            end = DetailPaneHorizontal,
            bottom = PaneMiniPlayerMargin + bottomPadding,
        ),
    ) {
        if (state.latestEpisodes.isNotEmpty()) {
            item(key = "latest-header") {
                SectionHeader(
                    title = stringResource(R.string.home_section_latest),
                    hint = state.newEpisodeCount.takeIf { it > 0 }
                        ?.let { stringResource(R.string.home_new_episode_count, it) },
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
        }
        items(state.latestEpisodes, key = { it.episodeId }) { episode ->
            Column {
                EpisodeListItem(
                    state = episode.toItemState(showNewDot = true),
                    onClick = { onEvent(HomeEvent.EpisodeClicked(episode.episodeId)) },
                    modifier = Modifier.padding(vertical = 4.dp),
                    trailing = {
                        EpisodePlayButton(onClick = { onEvent(HomeEvent.PlayEpisodeClicked(episode.episodeId)) })
                    },
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(colors.divider),
                )
            }
        }
    }
}
