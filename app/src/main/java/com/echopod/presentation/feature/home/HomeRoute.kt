package com.echopod.presentation.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.adaptive.VerticalHinge

/**
 * 首页的有状态入口：收集 [HomeViewModel] 的状态，把事件分给外层。
 *
 * ViewModel 由调用方（[com.echopod.presentation.navigation.EchoPodNavHost]）传入：
 * App 里用 `hiltViewModel()`，UI 测试里手动构造，测试不需要启动 Hilt。
 *
 * @param layout 导航形态，确认了使用 compat 还是 宽屏布局
 * @param paneMiniPlayer Expanded 详情栏底部的迷你播放器（外壳提供），见 [HomeScreen]。
 * @param onOpenSubscriptions "我的订阅 · 全部 N"：切到订阅 Tab。
 * @param onOpenDiscover 页头搜索按钮：切到发现 Tab（设计稿搜索按钮链接到发现页，搜索框在那里）。
 * @param bookHinge 书本模式的铰链位
 */
@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    layout: NavigationLayout,
    onImportClick: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenDiscover: () -> Unit,
    horizontalPadding: Dp,
    bottomExtraPadding: Dp,
    modifier: Modifier = Modifier,
    paneMiniPlayer: (@Composable (Modifier) -> Unit)? = null,
    bookHinge: VerticalHinge? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(
        state = state,
        layout = layout,
        horizontalPadding = horizontalPadding,
        bottomExtraPadding = bottomExtraPadding,
        onEvent = { event ->
            when (event) {
                HomeEvent.ImportClicked -> onImportClick()
                HomeEvent.SearchClicked -> onOpenDiscover()
                HomeEvent.AllSubscriptionsClicked -> onOpenSubscriptions()
                // 节目详情（第 4 周）、单集详情与播放（第 5–6 周）、下载（第 8 周）的目标页还不存在
                is HomeEvent.PodcastClicked,
                is HomeEvent.EpisodeClicked,
                is HomeEvent.DownloadClicked,
                is HomeEvent.ContinueListeningClicked,
                is HomeEvent.TogglePlayClicked,
                is HomeEvent.PlayEpisodeClicked -> Unit
                is HomeEvent.Refresh -> viewModel.onEvent(event)
            }
        },
        modifier = modifier,
        paneMiniPlayer = paneMiniPlayer,
        bookHinge = bookHinge
    )
}