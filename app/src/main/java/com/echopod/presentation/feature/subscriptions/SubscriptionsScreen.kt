package com.echopod.presentation.feature.subscriptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.designsystem.component.FilterChipItem
import com.echopod.core.designsystem.component.FilterChipRow
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.presentation.feature.common.relativeTimeText

/** UI 测试定位：Compact 网格、Medium 横排封面。 */
internal const val SubscriptionsGridTag = "subscriptions_grid"
internal const val SubscriptionsStripTag = "subscriptions_strip"

/**
 * 订阅页（无状态）：按导航形态分成 Compact 网格、Medium 横排封面 + 内嵌详情、Expanded 双栏（周四）。
 *
 * 详情不在这里创建 ViewModel，由调用方通过两个插槽提供（和首页的 `podcastPane` 一样），
 * UI 测试可以换成简单的文本。
 *
 * @param podcastPage Compact 选中节目时的单栏详情（整页，带返回键）。
 * @param podcastPane Medium 卡片、Expanded 右栏里的详情（没有返回 / 关闭按钮）。`markViewed` 为 false 表示
 *   用户没有点选、只是默认显示列表第一个，不标记"已查看"；`bottomPadding` 是 Expanded 给迷你播放器留的高度。
 * @param bottomExtraPadding Compact / Medium：外壳悬浮迷你播放器的高度；Expanded：右栏底部 Pane 迷你播放器的高度。
 * @param paneMiniPlayer Expanded 右栏底部的迷你播放器（外壳提供，和首页同一个插槽）；没有在播时为 null。
 */
@Composable
fun SubscriptionsScreen(
    state: SubscriptionsUiState,
    layout: NavigationLayout,
    onEvent: (SubscriptionsEvent) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 16.dp,
    bottomExtraPadding: Dp = 0.dp,
    podcastPage: @Composable (podcastId: String) -> Unit = {},
    podcastPane: @Composable (podcastId: String, markViewed: Boolean, bottomPadding: Dp, modifier: Modifier) -> Unit =
        { _, _, _, _ -> },
    paneMiniPlayer: (@Composable (Modifier) -> Unit)? = null,
) {
    // 滚动状态在分支之前创建：Compact 进详情再返回、折叠 / 展开切换形态时位置不丢。
    // 三种形态各自的列表不同（网格、横排、竖排），各自一个状态；同一形态来回切换时位置还在
    val gridState = rememberLazyGridState()
    val stripState = rememberLazyListState()
    val listState = rememberLazyListState()
    when (layout) {
        NavigationLayout.BottomBar -> SubscriptionsCompact(
            state = state,
            gridState = gridState,
            onEvent = onEvent,
            podcastPage = podcastPage,
            modifier = modifier,
            horizontalPadding = horizontalPadding,
            bottomExtraPadding = bottomExtraPadding,
        )
        NavigationLayout.MediumRail -> SubscriptionsMedium(
            state = state,
            stripState = stripState,
            onEvent = onEvent,
            podcastPane = podcastPane,
            modifier = modifier,
            horizontalPadding = horizontalPadding,
            bottomExtraPadding = bottomExtraPadding,
        )
        NavigationLayout.ExpandedRail -> SubscriptionsExpanded(
            state = state,
            listState = listState,
            onEvent = onEvent,
            podcastPane = podcastPane,
            modifier = modifier,
            paneBottomPadding = bottomExtraPadding,
            paneMiniPlayer = paneMiniPlayer,
        )
    }
}

/**
 * 页头："订阅" + "12 个节目 · 7 集未听"，右侧排序、刷新两个 48dp 图标按钮（Subscriptions.dc.html）。
 * Medium 设计稿右侧是搜索 + 排序；订阅内搜索不在本周范围，换成刷新（Medium 不做下拉刷新）。
 */
@Composable
internal fun SubscriptionsHeader(
    state: SubscriptionsUiState,
    onEvent: (SubscriptionsEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.nav_subscriptions),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary,
            )
            if (!state.isLoading) {
                Text(
                    text = stringResource(R.string.subscriptions_stats, state.podcastCount, state.unplayedCount),
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            }
        }
        if (!state.isEmpty) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SortButton(sort = state.sort, onSelect = { onEvent(SubscriptionsEvent.SortSelected(it)) })
                IconButton(onClick = { onEvent(SubscriptionsEvent.Refresh) }, enabled = !state.isRefreshing) {
                    Icon(
                        painter = painterResource(R.drawable.ic_refresh),
                        contentDescription = stringResource(R.string.subscriptions_refresh),
                        tint = if (state.isRefreshing) colors.textSecondary else colors.textPrimary,
                    )
                }
            }
        }
    }
}

/**
 * 排序按钮 + 下拉菜单。菜单颜色全部从令牌传入：`card` 底、`textPrimary` 文字、选中项右侧 `brand` 对勾。
 * 菜单是否展开用 `rememberSaveable`：只是界面上的临时状态，不进 ViewModel。
 */
@Composable
private fun SortButton(sort: SubscriptionSort, onSelect: (SubscriptionSort) -> Unit) {
    val colors = EchoPodTheme.colors
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                painter = painterResource(R.drawable.ic_sort),
                contentDescription = stringResource(R.string.subscriptions_sort),
                tint = colors.textPrimary,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = colors.card,
        ) {
            SubscriptionSort.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.labelRes()), style = MaterialTheme.typography.bodyLarge) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                    trailingIcon = if (option == sort) {
                        { Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(20.dp)) }
                    } else {
                        null
                    },
                    colors = MenuDefaults.itemColors(textColor = colors.textPrimary, trailingIconColor = colors.brand),
                )
            }
        }
    }
}

private fun SubscriptionSort.labelRes(): Int = when (this) {
    SubscriptionSort.RecentlyUpdated -> R.string.subscriptions_sort_recent
    SubscriptionSort.Name -> R.string.subscriptions_sort_name
}

/** 筛选 Chip 行；行首尾留白随内容滚动（和页边距一致）。 */
@Composable
internal fun SubscriptionFilterRow(
    state: SubscriptionsUiState,
    onEvent: (SubscriptionsEvent) -> Unit,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val allLabel = stringResource(R.string.subscriptions_filter_all)
    val updatedLabel = stringResource(R.string.subscriptions_filter_updated)
    FilterChipRow(
        items = state.filters.map { chip ->
            when (val filter = chip.filter) {
                SubscriptionFilter.All -> FilterChipItem(allLabel)
                SubscriptionFilter.Updated -> FilterChipItem(updatedLabel, chip.count)
                is SubscriptionFilter.Category -> FilterChipItem(filter.name)
            }
        },
        selectedIndex = state.filters.indexOfFirst { it.filter == state.filter },
        onSelect = { onEvent(SubscriptionsEvent.FilterSelected(state.filters[it].filter)) },
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = horizontalPadding),
    )
}

/** 网格副标题：刷新失败时换成"刷新失败 · 显示缓存"。 */
@Composable
internal fun subscriptionSubtitle(item: SubscriptionItem): String =
    if (item.isRefreshFailed) {
        stringResource(R.string.subscriptions_refresh_failed)
    } else {
        relativeTimeText(item.lastUpdated)
    }