package com.echopod.core.designsystem.component

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.echopod.core.designsystem.theme.EchoPodTheme


/**
 * 下拉刷新容器：Material 3 的 [PullToRefreshBox]，指示器颜色从 Quiet Paper 令牌传入（`card` 底、`brand` 圈），
 * 不用 M3 默认的 `surfaceContainerHigh` / `primary`。
 *
 * 首页、订阅页共用。[content] 里放可滚动的列表或网格；指示器在容器顶部居中。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EchoPodPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {

    val state = rememberPullToRefreshState()
    val colors = EchoPodTheme.colors

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = state,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = state,
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = colors.card,
                color = colors.brand,
            )
        },
        content = content,
    )
}