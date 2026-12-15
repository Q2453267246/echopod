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
 * 订阅 —— 一级页面（占位）。
 *
 * 当前只用于验证导航外壳的切换与状态保留；
 * 真实内容实现时，按 MVVM 增加 SubscriptionsViewModel + SubscriptionsUiState，本函数改为接收 state 与事件回调。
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
    podcastPane: @Composable (podcastId: String, modifier: Modifier) -> Unit = { _, _ -> },
) {
    // 滚动状态在分支之前创建：Compact 进详情再返回、折叠 / 展开切换形态时位置不丢
    val gridState = rememberLazyGridState()
    val stripState = rememberLazyListState()
    if (layout == NavigationLayout.BottomBar) {
        SubscriptionsCompact(
            state = state,
            onEvent = onEvent,
            modifier = modifier,
            horizontalPadding = horizontalPadding,
            bottomExtraPadding = bottomExtraPadding,
            podcastPage = podcastPage,
            gridState = gridState
        )
    } else {
        SubscriptionsMedium(
            state = state,
            stripState = stripState,
            onEvent = onEvent,
            podcastPane = podcastPane,
            modifier = modifier,
            horizontalPadding = horizontalPadding,
            bottomExtraPadding = bottomExtraPadding,
        )
    }
}

@Composable
internal fun SubscriptionsHeader(
    state: SubscriptionsUiState,
    onEvent: (SubscriptionsEvent) -> Unit,
    modifier: Modifier = Modifier
) {

    val colors = EchoPodTheme.colors
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.nav_subscriptions),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )
            if (!state.isLoading) {
                Text(
                    text = stringResource(
                        R.string.subscriptions_stats,
                        state.podcastCount,
                        state.unplayedCount
                    ),
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            }
        }
        if (!state.isEmpty) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SortButton(
                    sort = state.sort,
                    onSelect = { onEvent(SubscriptionsEvent.SortSelected(it)) })
                IconButton(
                    onClick = { onEvent(SubscriptionsEvent.Refresh) },
                    enabled = !state.isRefreshing
                ) {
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

@Composable
fun SortButton(
    sort: SubscriptionSort,
    onSelect: (SubscriptionSort) -> Unit,
    modifier: Modifier = Modifier
) {

    val colors = EchoPodTheme.colors
    var expanded by rememberSaveable {
        mutableStateOf(false)
    }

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
            containerColor = colors.card
        ) {
            SubscriptionSort.entries.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(option.labelRes()),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                    trailingIcon = if (option == sort) {
                        {
                            Icon(
                                painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        null
                    },
                    colors = MenuDefaults.itemColors(
                        textColor = colors.textPrimary,
                        trailingIconColor = colors.brand
                    ),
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