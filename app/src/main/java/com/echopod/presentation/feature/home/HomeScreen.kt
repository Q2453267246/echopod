package com.echopod.presentation.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.common.time.formatMinutesSeconds
import com.echopod.core.designsystem.component.ButtonVariant
import com.echopod.core.designsystem.component.ContinueListeningCard
import com.echopod.core.designsystem.component.ContinueListeningState
import com.echopod.core.designsystem.component.EchoPodButton
import com.echopod.core.designsystem.component.EpisodeDownloadButton
import com.echopod.core.designsystem.component.EpisodeListItem
import com.echopod.core.designsystem.component.EpisodeListItemState
import com.echopod.core.designsystem.component.PodcastGridItem
import com.echopod.core.designsystem.component.SectionHeader
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.presentation.feature.common.durationText
import com.echopod.presentation.feature.common.relativeTimeText

/** UI 测试定位首页列表用的标签。 */
internal const val HomeListTag = "home_list"

private val SectionGap = 24.dp          // 区块之间（Main.dc.html：gap 24）
private val SectionHeaderGap = 12.dp    // 区块标题与内容之间（gap 12）
private val SubscriptionItemWidth = 96.dp
private val EpisodeGap = 4.dp           // 最新更新条目之间（gap 4，加上条目自身上下 6）
private val HeaderButtonGap = 8.dp      // 页头搜索与导入之间


/**
 * 首页（无状态），Compact 布局；Medium / Expanded 在周三、周四调整。
 *
 * 区块顺序与设计稿一致：页头 → 继续收听 → 我的订阅 → 最新更新；
 * 加载完且没有订阅时，页头下面只显示导入引导。
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    showImportButton: Boolean,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 16.dp,
    bottomExtraPadding: Dp = 0.dp,
) {
    LazyColumn(
        state = rememberLazyListState(),
        modifier = modifier
            .fillMaxSize()
            .testTag(HomeListTag),
        contentPadding = PaddingValues(top = 20.dp, bottom = 16.dp + bottomExtraPadding),
    ) {
        item(key = "top-inset") {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        }
        item(key = "header") {
            HomeHeader(state, showImportButton, onEvent, Modifier.padding(horizontal = horizontalPadding))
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
                        .padding(top = SectionGap),
                    verticalArrangement = Arrangement.spacedBy(SectionHeaderGap),
                ) {
                    SectionHeader(title = stringResource(R.string.home_section_continue))
                    ContinueListeningCard(
                        state = item.toCardState(),
                        onOpen = { onEvent(HomeEvent.ContinueListeningClicked(item.episodeId)) },
                        onTogglePlay = { onEvent(HomeEvent.TogglePlayClicked(item.episodeId)) },
                    )
                }
            }
        }
        if (state.subscriptions.isNotEmpty()) {
            item(key = "subscriptions") {
                Column(
                    Modifier.padding(top = SectionGap),
                    verticalArrangement = Arrangement.spacedBy(SectionHeaderGap),
                ) {
                    SectionHeader(
                        title = stringResource(R.string.home_section_subscriptions),
                        actionLabel = stringResource(R.string.home_section_subscriptions_all, state.subscriptions.size),
                        onAction = { onEvent(HomeEvent.AllSubscriptionsClicked) },
                        modifier = Modifier.padding(horizontal = horizontalPadding),
                    )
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
                }
            }
        }
        if (state.latestEpisodes.isNotEmpty()) {
            item(key = "latest-header") {
                SectionHeader(
                    title = stringResource(R.string.home_section_latest),
                    hint = stringResource(R.string.home_pull_to_refresh),
                    modifier = Modifier
                        .padding(horizontal = horizontalPadding)
                        .padding(top = SectionGap, bottom = 8.dp),
                )
            }
            items(state.latestEpisodes, key = { it.episodeId }) { episode ->
                EpisodeListItem(
                    state = episode.toItemState(),
                    onClick = { onEvent(HomeEvent.EpisodeClicked(episode.episodeId)) },
                    modifier = Modifier
                        .padding(horizontal = horizontalPadding)
                        .padding(top = EpisodeGap),
                    trailing = {
                        EpisodeDownloadButton(onClick = { onEvent(HomeEvent.DownloadClicked(episode.episodeId)) })
                    },
                )
            }
        }
        item(key = "bottom-inset") {
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

/** 页头：EchoPod + "11月24日 · 3 个节目有更新"；右侧搜索按钮，Compact 再加"导入"。 */
@Composable
private fun HomeHeader(
    state: HomeUiState,
    showImportButton: Boolean,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = EchoPodTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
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
        Row(
            horizontalArrangement = Arrangement.spacedBy(HeaderButtonGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SearchButton(onClick = { onEvent(HomeEvent.SearchClicked) })
            if (showImportButton) {
                EchoPodButton(
                    text = stringResource(R.string.action_import),
                    onClick = { onEvent(HomeEvent.ImportClicked) },
                    variant = ButtonVariant.Ink,
                    leadingIcon = R.drawable.ic_add,
                )
            }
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
private fun HomeEmptyState(onImportClick: () -> Unit, modifier: Modifier = Modifier) {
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

@Composable
private fun HomeContinueListening.toCardState() = ContinueListeningState(
    podcastTitle = podcastTitle,
    source = episodeNumber?.let { stringResource(R.string.home_continue_source, podcastTitle, it) }
        ?: podcastTitle,
    title = title,
    remaining = stringResource(R.string.home_continue_remaining, remainingMinutes),
    progress = progress,
    time = stringResource(
        R.string.home_continue_time,
        formatMinutesSeconds(positionMs),
        formatMinutesSeconds(durationMs)
    ),
    isPlaying = false, // 阶段 4 接入真实播放后，由"当前播放的是不是这一集"决定
)

@Composable
private fun HomeEpisode.toItemState() = EpisodeListItemState(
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
)

// ---- 预览：与 01-首页.png、14-首页-深色.png 对比 ----

@Preview(name = "Home · Light", widthDp = 390, heightDp = 1400)
@Composable
private fun HomeScreenLightPreview() {
    EchoPodTheme(darkTheme = false) {
        HomeScreen(
            state = sampleHomeUiState(),
            showImportButton = true,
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
            showImportButton = true,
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
            showImportButton = true,
            onEvent = {},
            modifier = Modifier.background(EchoPodTheme.colors.background),
        )
    }
}