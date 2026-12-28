package com.echopod.presentation.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.adaptive.VerticalHinge
import com.echopod.presentation.feature.podcast.PodcastDetailPane
import com.echopod.presentation.feature.podcast.PodcastDetailViewModel

/**
 * 首页的有状态入口：收集 [HomeViewModel] 的状态，把事件分给外层。
 *
 * ViewModel 由调用方（[com.echopod.presentation.navigation.EchoPodNavHost]）传入：
 * App 里用 `hiltViewModel()`，UI 测试里手动构造，测试不需要启动 Hilt。
 *
 * @param layout 导航形态，决定使用单栏还是双栏布局
 * @param paneMiniPlayer Expanded 详情栏底部的迷你播放器（外壳提供），见 [HomeScreen]。
 * @param onOpenSubscriptions "我的订阅 · 全部 N"：切到订阅 Tab。
 * @param onOpenDiscover 页头搜索按钮：切到发现 Tab（设计稿搜索按钮链接到发现页，搜索框在那里）。
 * @param onOpenPodcast Compact / Medium 点订阅时打开节目详情页。
 * @param onPlayEpisode 播放某一集（交给外壳）：最新更新、继续收听的播放键。
 * @param onOpenEpisode 打开单集详情：最新更新的行、继续收听的封面和文字、右栏节目详情的单集行。
 * @param podcastDetailViewModel Expanded 右栏的节目详情 ViewModel，作用域是首页返回栈条目。
 * @param bookHinge 书本模式的铰链位
 */
@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    layout: NavigationLayout,
    onImportClick: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenDiscover: () -> Unit,
    onOpenPodcast: (String) -> Unit,
    onPlayEpisode: (String) -> Unit,
    onOpenEpisode: (String) -> Unit,
    podcastDetailViewModel: @Composable (String) -> PodcastDetailViewModel,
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
                HomeEvent.Refresh, HomeEvent.RefreshMessageShown, HomeEvent.PodcastPaneClosed -> viewModel.onEvent(event)
                is HomeEvent.PodcastClicked ->
                    if (layout == NavigationLayout.ExpandedRail) viewModel.onEvent(event) else onOpenPodcast(
                        event.podcastId
                    )
                // 继续收听的播放键：正在播的就是这一集时是暂停 / 继续（PlayEpisodeUseCase 处理）
                is HomeEvent.TogglePlayClicked -> onPlayEpisode(event.episodeId)
                is HomeEvent.PlayEpisodeClicked -> onPlayEpisode(event.episodeId)
                is HomeEvent.EpisodeClicked -> onOpenEpisode(event.episodeId)
                is HomeEvent.ContinueListeningClicked -> onOpenEpisode(event.episodeId)
                // 下载第 8 周做
                is HomeEvent.DownloadClicked -> Unit
                HomeEvent.AllSubscriptionsClicked -> onOpenSubscriptions()
                HomeEvent.ImportClicked -> onImportClick()
                HomeEvent.SearchClicked -> onOpenDiscover()
            }
        },
        modifier = modifier,
        paneMiniPlayer = paneMiniPlayer,
        bookHinge = bookHinge,
        podcastPane = { podcastId, bottomPadding ->
            PodcastDetailPane(
                viewModel = podcastDetailViewModel(podcastId),
                onClose = { viewModel.onEvent(HomeEvent.PodcastPaneClosed) },
                onPlayEpisode = onPlayEpisode,
                onOpenEpisode = onOpenEpisode,
                bottomPadding = bottomPadding,
            )
        }
    )
}
