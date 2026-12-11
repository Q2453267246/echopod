package com.echopod.presentation.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.adaptive.VerticalHinge
import com.echopod.core.common.message.UiMessage
import com.echopod.core.common.time.formatMinutesSeconds
import com.echopod.core.designsystem.component.ButtonVariant
import com.echopod.core.designsystem.component.ContinueListeningCard
import com.echopod.core.designsystem.component.ContinueListeningState
import com.echopod.core.designsystem.component.ContinueListeningWideCard
import com.echopod.core.designsystem.component.EchoPodButton
import com.echopod.core.designsystem.component.EchoPodPullToRefreshBox
import com.echopod.core.designsystem.component.EpisodeDownloadButton
import com.echopod.core.designsystem.component.EpisodeListItem
import com.echopod.core.designsystem.component.EpisodeListItemState
import com.echopod.core.designsystem.component.InlineBanner
import com.echopod.core.designsystem.component.PodcastGridItem
import com.echopod.core.designsystem.component.SectionHeader
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.presentation.feature.common.durationText
import com.echopod.presentation.feature.common.relativeTimeText

/** UI 测试定位首页列表用的标签。 */
internal const val HomeListTag = "home_list"

private val SectionGap = 24.dp          // 区块之间（Main.dc.html：gap 24）
private val WideSectionGap = 26.dp      // Medium 区块之间（FoldHome.dc.html：gap 26）
private val SectionHeaderGap = 12.dp    // 区块标题与内容之间（gap 12）
private val SubscriptionItemWidth = 96.dp
private val EpisodeGap = 4.dp           // 最新更新条目之间（gap 4，加上条目自身上下 6）
private val HeaderButtonGap = 8.dp      // 页头搜索与导入之间
private val EpisodeCardGap = 12.dp      // Medium 最新更新卡片之间（行、列都是 12）
private const val EpisodeCardColumns = 2
private val MediumSearchBarWidth = 240.dp

/**
 * 首页（无状态）。区块顺序与设计稿一致：页头 → 继续收听 → 我的订阅 → 最新更新；
 * 加载完且没有订阅时，页头下面只显示导入引导。
 *
 * [layout] 由外壳按窗口宽度算好传入，页面自己不读窗口尺寸：
 * - [NavigationLayout.BottomBar]（Compact）：页头搜索按钮 + "导入"、订阅横滑、最新更新单列列表（带下载键）。
 * - [NavigationLayout.MediumRail]：页头常驻搜索框、无"导入"（Rail 有 +）、宽版继续收听卡片、订阅 5 列一行、最新更新两列卡片。
 * - [NavigationLayout.ExpandedRail]：双栏，见 [HomeTwoPane]。
 *
 * @param bottomExtraPadding 列表底部额外留白：Compact / Medium 是外壳悬浮迷你播放器的高度；
 *   Expanded 是详情栏底部迷你播放器（[paneMiniPlayer]）的高度，只加在右栏。
 * @param paneMiniPlayer Expanded 详情栏底部的迷你播放器，由外壳提供（首页不依赖播放状态）；没有在播时为 null。
 *   Compact / Medium 不用：迷你播放器由外壳悬浮在内容区底部。
 * @param bookHinge 书本模式的铰链位置；只影响 Expanded 双栏的分割线
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    layout: NavigationLayout,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 16.dp,
    bottomExtraPadding: Dp = 0.dp,
    paneMiniPlayer: (@Composable (Modifier) -> Unit)? = null,
    bookHinge: VerticalHinge? = null,
) {
    // 列表状态在分支之前创建：折叠 / 展开、旋转在单栏和双栏之间切换时，滚动位置不丢
    val listState = rememberLazyListState()
    val paneState = rememberLazyListState()
    if (layout == NavigationLayout.ExpandedRail) {
        HomeTwoPane(
            state = state,
            listState = listState,
            paneState = paneState,
            onEvent = onEvent,
            modifier = modifier,
            paneBottomPadding = bottomExtraPadding,
            paneMiniPlayer = paneMiniPlayer,
            bookHinge = bookHinge
        )
    } else {
        HomeSingleColumn(
            state = state,
            compact = layout == NavigationLayout.BottomBar,
            listState = listState,
            onEvent = onEvent,
            modifier = modifier,
            horizontalPadding = horizontalPadding,
            bottomExtraPadding = bottomExtraPadding,
        )
    }
}

/** Compact / Medium：[HomeHeader] 固定在顶部（Scaffold 的 topBar），下面的区块在一个 `LazyColumn` 里滚动。 */
@Composable
private fun HomeSingleColumn(
    state: HomeUiState,
    compact: Boolean,
    listState: LazyListState,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier,
    horizontalPadding: Dp,
    bottomExtraPadding: Dp,
) {
    val sectionGap = if (compact) SectionGap else WideSectionGap
    Scaffold(
        modifier = modifier.fillMaxSize(),
        // 页头固定在顶部，不随列表滚动；状态栏留白也放在页头里，列表滚动时不会压到状态栏下面
        topBar = {
            HomeHeader(
                state = state,
                compact = compact,
                onEvent = onEvent,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(vertical = 10.dp)
                    .padding(horizontal = horizontalPadding),
            )
        },
        // 底色由外壳的"纸面"提供；系统栏 insets 自己处理（页头加状态栏，列表底部加导航栏）
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
    ) { innerPadding ->
        EchoPodPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { onEvent(HomeEvent.Refresh) },
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(HomeListTag),
                // 导航栏留白放在 contentPadding，不做成 item：加载中列表要保持为空。
                // 否则唯一的 item 成为滚动锚点，数据到达后区块插在它前面，列表会直接停在最底部
                contentPadding = PaddingValues(
                    bottom = 16.dp + bottomExtraPadding + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                ),
            ) {
                state.refreshMessage?.let { message ->
                    item(key = "refresh-message") {
                        HomeRefreshBanner(
                            message = message,
                            modifier = Modifier
                                .padding(horizontal = horizontalPadding)
                                .padding(top = 8.dp),
                        )
                    }
                }
                if (state.isEmpty) {
                    item(key = "empty") {
                        HomeEmptyState(
                            onImportClick = { onEvent(HomeEvent.ImportClicked) },
                            modifier = Modifier.padding(horizontal = horizontalPadding),
                        )
                    }
                }
                state.continueListening?.let { item ->
                    item(key = "continue") {
                        Column(
                            Modifier
                                .padding(horizontal = horizontalPadding)
                                .padding(top = sectionGap),
                            verticalArrangement = Arrangement.spacedBy(SectionHeaderGap),
                        ) {
                            SectionHeader(title = stringResource(R.string.home_section_continue))
                            val cardState = item.toCardState()
                            val onOpen = { onEvent(HomeEvent.ContinueListeningClicked(item.episodeId)) }
                            val onTogglePlay = { onEvent(HomeEvent.TogglePlayClicked(item.episodeId)) }
                            if (compact) {
                                ContinueListeningCard(
                                    cardState,
                                    onOpen = onOpen,
                                    onTogglePlay = onTogglePlay
                                )
                            } else {
                                ContinueListeningWideCard(
                                    cardState,
                                    onOpen = onOpen,
                                    onTogglePlay = onTogglePlay
                                )
                            }
                        }
                    }
                }
                if (state.subscriptions.isNotEmpty()) {
                    item(key = "subscriptions") {
                        Column(
                            Modifier.padding(top = sectionGap),
                            verticalArrangement = Arrangement.spacedBy(SectionHeaderGap),
                        ) {
                            SectionHeader(
                                title = stringResource(R.string.home_section_subscriptions),
                                actionLabel = stringResource(
                                    R.string.home_section_subscriptions_all,
                                    state.subscriptions.size
                                ),
                                onAction = { onEvent(HomeEvent.AllSubscriptionsClicked) },
                                modifier = Modifier.padding(horizontal = horizontalPadding),
                            )
                            if (compact) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontalPadding),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(state.subscriptions, key = { it.podcastId }) { podcast ->
                                        PodcastGridItem(
                                            title = podcast.title,
                                            onClick = { onEvent(HomeEvent.PodcastClicked(podcast.podcastId)) },
                                            modifier = Modifier.width(SubscriptionItemWidth),
                                            hasUpdate = podcast.hasUpdate,
                                        )
                                    }
                                }
                            } else {
                                SubscriptionGrid(
                                    subscriptions = state.subscriptions,
                                    columns = MediumSubscriptionColumns,
                                    rows = 1,
                                    onPodcastClick = { onEvent(HomeEvent.PodcastClicked(it)) },
                                    modifier = Modifier.padding(horizontal = horizontalPadding),
                                )
                            }
                        }
                    }
                }
                if (state.latestEpisodes.isNotEmpty()) {
                    item(key = "latest-header") {
                        SectionHeader(
                            title = stringResource(R.string.home_section_latest),
                            // 下拉刷新提示只在 Compact 设计稿里出现
                            hint = if (compact) stringResource(R.string.home_pull_to_refresh) else null,
                            modifier = Modifier
                                .padding(horizontal = horizontalPadding)
                                .padding(
                                    top = sectionGap,
                                    bottom = if (compact) 8.dp else SectionHeaderGap
                                ),
                        )
                    }
                    if (compact) {
                        items(state.latestEpisodes, key = { it.episodeId }) { episode ->
                            EpisodeListItem(
                                state = episode.toItemState(),
                                onClick = { onEvent(HomeEvent.EpisodeClicked(episode.episodeId)) },
                                modifier = Modifier
                                    .padding(horizontal = horizontalPadding)
                                    .padding(top = EpisodeGap),
                                trailing = {
                                    EpisodeDownloadButton(onClick = {
                                        onEvent(
                                            HomeEvent.DownloadClicked(
                                                episode.episodeId
                                            )
                                        )
                                    })
                                },
                            )
                        }
                    } else {
                        // 两列网格：每行一个 item，key 取行首单集；同一行两张卡片等高
                        itemsIndexed(
                            state.latestEpisodes.chunked(EpisodeCardColumns),
                            key = { _, row -> row.first().episodeId },
                        ) { index, row ->
                            Row(
                                modifier = Modifier
                                    .padding(horizontal = horizontalPadding)
                                    .padding(top = if (index == 0) 0.dp else EpisodeCardGap)
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(EpisodeCardGap),
                            ) {
                                row.forEach { episode ->
                                    LatestEpisodeCard(
                                        episode = episode,
                                        onClick = { onEvent(HomeEvent.EpisodeClicked(episode.episodeId)) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                    )
                                }
                                repeat(EpisodeCardColumns - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 页头：EchoPod + "11月24日 · 3 个节目有更新"。
 * 右侧 Compact 是搜索按钮 + "导入"；Medium 是常驻搜索框（导入在 Rail 的 +）。
 */
@Composable
private fun HomeHeader(
    state: HomeUiState,
    compact: Boolean,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HomeTitle(state, Modifier.weight(1f))
        if (compact) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(HeaderButtonGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchButton(onClick = { onEvent(HomeEvent.SearchClicked) })
                EchoPodButton(
                    text = stringResource(R.string.action_import),
                    onClick = { onEvent(HomeEvent.ImportClicked) },
                    variant = ButtonVariant.Ink,
                    leadingIcon = R.drawable.ic_add,
                )
            }
        } else {
            HomeSearchBar(
                onClick = { onEvent(HomeEvent.SearchClicked) },
                modifier = Modifier
                    .padding(start = 16.dp)
                    .width(MediumSearchBarWidth),
            )
        }
    }
}

/** "EchoPod" + "11月24日 · 3 个节目有更新"（没有更新时只显示日期）。三种宽度共用。 */
@Composable
internal fun HomeTitle(state: HomeUiState, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    Column(modifier) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary,
        )
        state.today?.let { today ->
            val date = stringResource(R.string.time_month_day, today.monthValue, today.dayOfMonth)
            Text(
                text = if (state.updatedPodcastCount > 0) {
                    stringResource(R.string.home_subtitle_updates, date, state.updatedPodcastCount)
                } else {
                    date
                },
                modifier = Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
        }
    }
}

/** 48dp 圆形搜索按钮：`container` 底、图标 22（Main.dc.html 页头）。 */
@Composable
private fun SearchButton(onClick: () -> Unit) {
    val colors = EchoPodTheme.colors
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(colors.container)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = stringResource(R.string.action_search),
            modifier = Modifier.size(22.dp),
            tint = colors.textPrimary,
        )
    }
}

/**
 * 没有订阅时的导入引导。设计稿没有这个状态，按 Quiet Paper 组合：
 * 订阅图标 48（`textSecondary`）+ 标题（`titleMedium`）+ 说明（`bodyMedium`）+ 墨色"导入播客"按钮。
 * Medium / Expanded 页头没有"导入"按钮，这里的按钮是首页唯一的导入入口（Rail 的 + 之外）。
 */
@Composable
internal fun HomeEmptyState(onImportClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_nav_subscriptions),
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = colors.textSecondary,
        )
        Text(
            text = stringResource(R.string.home_empty_title),
            modifier = Modifier.padding(top = 16.dp),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
        )
        Text(
            text = stringResource(R.string.home_empty_message),
            modifier = Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        EchoPodButton(
            text = stringResource(R.string.action_import_podcast),
            onClick = onImportClick,
            modifier = Modifier.padding(top = 20.dp),
            variant = ButtonVariant.Ink,
            leadingIcon = R.drawable.ic_add,
        )
    }
}

/**
 * @param shortRemaining Expanded 左栏卡片窄，用"剩余 23 分"（`home_episode_remaining`）；其余用"剩余 23 分钟"。
 */
@Composable
internal fun HomeContinueListening.toCardState(shortRemaining: Boolean = false) =
    ContinueListeningState(
        podcastTitle = podcastTitle,
        source = episodeNumber?.let {
            stringResource(
                R.string.home_continue_source,
                podcastTitle,
                it
            )
        } ?: podcastTitle,
        title = title,
        remaining = stringResource(
            if (shortRemaining) R.string.home_episode_remaining else R.string.home_continue_remaining,
            remainingMinutes,
        ),
        progress = progress,
        time = stringResource(
            R.string.home_continue_time,
            formatMinutesSeconds(positionMs),
            formatMinutesSeconds(durationMs)
        ),
        isPlaying = false, // 阶段 4 接入真实播放后，由"当前播放的是不是这一集"决定
    )

/** @param showNewDot 只有 Expanded 详情栏显示新单集圆点（Compact 设计稿没有）。 */
@Composable
internal fun HomeEpisode.toItemState(showNewDot: Boolean = false) = EpisodeListItemState(
    title = title,
    podcastTitle = podcastTitle,
    meta = stringResource(
        R.string.home_episode_meta,
        podcastTitle,
        relativeTimeText(published),
        remainingMinutes?.let { stringResource(R.string.home_episode_remaining, it) }
            ?: durationText(durationMinutes),
    ),
    status = status,
    listenProgress = listenProgress,
    isNew = showNewDot && isNew,
)

/** 刷新提示（全部失败时）。没有"重试"按钮：下拉就是重试。Expanded 左栏共用。 */
@Composable
internal fun HomeRefreshBanner(message: UiMessage, modifier: Modifier = Modifier) {
    InlineBanner(
        title = stringResource(R.string.home_refresh_failed_title),
        message = stringResource(message.textRes, *message.formatArgs.toTypedArray()),
        modifier = modifier,
    )
}

// ---- 预览：Compact 与 01-首页.png、14-首页-深色.png 对比；Medium 与 02-展开-竖向首页（Medium）.png、13-展开-竖向首页-深色.png 对比；
// Expanded 与 03-首页-横向.png、25-首页-深色-横向.png 对比（宽 752 = 840 窗口 − 80 Rail − 8 外边距）----

@Preview(name = "Home · Light", widthDp = 390, heightDp = 1400)
@Composable
private fun HomeScreenLightPreview() {
    EchoPodTheme(darkTheme = false) {
        HomeScreen(
            state = sampleHomeUiState(),
            layout = NavigationLayout.BottomBar,
            onEvent = {},
            modifier = Modifier.background(EchoPodTheme.colors.background),
        )
    }
}

@Preview(name = "Home · Dark", widthDp = 390, heightDp = 1400)
@Composable
private fun HomeScreenDarkPreview() {
    EchoPodTheme(darkTheme = true) {
        HomeScreen(
            state = sampleHomeUiState(),
            layout = NavigationLayout.BottomBar,
            onEvent = {},
            modifier = Modifier.background(EchoPodTheme.colors.background),
        )
    }
}

@Preview(name = "Home · Empty", widthDp = 390, heightDp = 700)
@Composable
private fun HomeScreenEmptyPreview() {
    EchoPodTheme(darkTheme = false) {
        HomeScreen(
            state = HomeUiState(isLoading = false, today = sampleHomeUiState().today),
            layout = NavigationLayout.BottomBar,
            onEvent = {},
            modifier = Modifier.background(EchoPodTheme.colors.background),
        )
    }
}

@Preview(name = "Home · Medium · Light", widthDp = 616, heightDp = 1100)
@Composable
private fun HomeScreenMediumLightPreview() {
    EchoPodTheme(darkTheme = false) {
        HomeScreen(
            state = sampleHomeUiState(),
            layout = NavigationLayout.MediumRail,
            onEvent = {},
            modifier = Modifier.background(EchoPodTheme.colors.background),
            horizontalPadding = 24.dp,
        )
    }
}

@Preview(name = "Home · Medium · Dark", widthDp = 616, heightDp = 1100)
@Composable
private fun HomeScreenMediumDarkPreview() {
    EchoPodTheme(darkTheme = true) {
        HomeScreen(
            state = sampleHomeUiState(),
            layout = NavigationLayout.MediumRail,
            onEvent = {},
            modifier = Modifier.background(EchoPodTheme.colors.background),
            horizontalPadding = 24.dp,
        )
    }
}

@Preview(name = "Home · Expanded · Light", widthDp = 752, heightDp = 688)
@Composable
private fun HomeScreenExpandedLightPreview() {
    EchoPodTheme(darkTheme = false) {
        HomeScreen(
            state = sampleHomeUiState(),
            layout = NavigationLayout.ExpandedRail,
            onEvent = {},
            modifier = Modifier.background(EchoPodTheme.colors.background),
        )
    }
}

@Preview(name = "Home · Expanded · Dark", widthDp = 752, heightDp = 688)
@Composable
private fun HomeScreenExpandedDarkPreview() {
    EchoPodTheme(darkTheme = true) {
        HomeScreen(
            state = sampleHomeUiState(),
            layout = NavigationLayout.ExpandedRail,
            onEvent = {},
            modifier = Modifier.background(EchoPodTheme.colors.background),
        )
    }
}