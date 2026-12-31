package com.echopod.presentation.feature.episode

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.presentation.feature.common.PaneMiniPlayerMargin
import com.echopod.presentation.feature.podcast.PodcastDetailViewModel

/** 右栏内容的左右边距（FoldEpisode.dc.html）。 */
private val PaneHorizontal = 22.dp

/**
 * 单集详情的有状态入口：按导航形态选单栏或双栏，把导航和播放事件转给外层。
 *
 * Expanded 双栏里点左栏另一集，只换右栏，不压返回栈；返回一次就回到来的地方。
 * 当前看的是哪一集存在这里，单栏也读它：在双栏换到另一集再折叠，看到的就是那一集。
 *
 * @param initialEpisodeId 路由里的单集，打开时显示它。
 * @param episodeDetailViewModel 参数是单集 ID；每一集各有自己的实例，选过的页签互不影响。
 * @param podcastDetailViewModel 左栏列表用，参数是节目 ID；只在 Expanded 调用。
 * @param onOpenPodcast 单栏里点节目名：打开节目详情，或返回下面那一页（由导航决定）。
 * @param onPlayEpisode 播放 / 继续 / 暂停，交给外壳（通知权限 + PlayEpisodeUseCase 判断是不是同一集）。
 * @param onPlayEpisodeAt 点章节：从指定位置（毫秒）开始播，同样交给外壳。
 * @param bottomExtraPadding 迷你播放器的高度：单栏是悬浮的那个，Expanded 是右栏底部的 [paneMiniPlayer]。
 */
@Composable
fun EpisodeDetailRoute(
    initialEpisodeId: String,
    episodeDetailViewModel: @Composable (String) -> EpisodeDetailViewModel,
    podcastDetailViewModel: @Composable (String) -> PodcastDetailViewModel,
    layout: NavigationLayout,
    onBack: () -> Unit,
    onOpenPodcast: (String) -> Unit,
    onPlayEpisode: (String) -> Unit,
    onPlayEpisodeAt: (String, Long) -> Unit,
    horizontalPadding: Dp,
    bottomExtraPadding: Dp,
    modifier: Modifier = Modifier,
    paneMiniPlayer: (@Composable (Modifier) -> Unit)? = null,
) {
    var episodeId by rememberSaveable { mutableStateOf(initialEpisodeId) }
    // 两个滚动位置都放在这一层：单栏和双栏是两处不同的调用，放在里面折叠 / 展开时会丢
    val listPaneState = rememberLazyListState()
    val detailState = rememberSaveable(episodeId, saver = LazyListState.Saver) { LazyListState() }

    val detail: @Composable (String, EpisodeDetailStyle, Dp, Dp, Modifier) -> Unit =
        { id, style, horizontal, bottom, detailModifier ->
            val viewModel = episodeDetailViewModel(id)
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            // 记住第一次拿到的那个：右栏淡出中的上一集继续用它自己的位置，不会先跳回顶部
            val listState = remember(id) { detailState }
            EpisodeDetailScreen(
                state = state,
                onEvent = { event ->
                    when (event) {
                        EpisodeDetailEvent.BackClicked -> onBack()
                        is EpisodeDetailEvent.PodcastClicked -> onOpenPodcast(event.podcastId)
                        is EpisodeDetailEvent.PlayClicked -> onPlayEpisode(event.episodeId)
                        is EpisodeDetailEvent.ChapterClicked -> onPlayEpisodeAt(event.episodeId, event.startMs)
                        is EpisodeDetailEvent.TabSelected -> viewModel.onEvent(event)
                    }
                },
                modifier = detailModifier.fillMaxSize(),
                style = style,
                horizontalPadding = horizontal,
                bottomPadding = bottom,
                listState = listState,
            )
        }

    // 不透明底色：切换动画期间，下面的页面不能透出来
    val pageModifier = modifier
        .fillMaxSize()
        .background(EchoPodTheme.colors.background)
    if (layout == NavigationLayout.ExpandedRail) {
        EpisodeTwoPane(
            selectedEpisodeId = episodeId,
            miniPlayer = paneMiniPlayer,
            listPane = {
                EpisodeListPaneRoute(
                    episodeId = episodeId,
                    episodeDetailViewModel = episodeDetailViewModel,
                    podcastDetailViewModel = podcastDetailViewModel,
                    listState = listPaneState,
                    onBack = onBack,
                    onEpisodeClick = { episodeId = it },
                )
            },
            detailPane = { id ->
                detail(id, EpisodeDetailStyle.Pane, PaneHorizontal, PaneMiniPlayerMargin + bottomExtraPadding, Modifier)
            },
            modifier = pageModifier,
        )
    } else {
        val style = if (layout == NavigationLayout.BottomBar) EpisodeDetailStyle.Compact else EpisodeDetailStyle.Medium
        detail(episodeId, style, horizontalPadding, bottomExtraPadding, pageModifier)
    }
}

/** 左栏：先从单集得到它属于哪个节目，再用节目详情的 ViewModel 取列表。 */
@Composable
private fun EpisodeListPaneRoute(
    episodeId: String,
    episodeDetailViewModel: @Composable (String) -> EpisodeDetailViewModel,
    podcastDetailViewModel: @Composable (String) -> PodcastDetailViewModel,
    listState: LazyListState,
    onBack: () -> Unit,
    onEpisodeClick: (String) -> Unit,
) {
    val detailState by episodeDetailViewModel(episodeId).uiState.collectAsStateWithLifecycle()
    // 先写后读：换到另一集时新的状态还没加载出来，沿用上一集的节目，左栏不会闪一下空白
    val lastHeader = remember { mutableStateOf<EpisodeHeader?>(null) }
    detailState.header?.let { lastHeader.value = it }
    val header = lastHeader.value ?: return

    val podcastViewModel = podcastDetailViewModel(header.podcastId)
    val listPaneState by podcastViewModel.uiState.collectAsStateWithLifecycle()
    EpisodeListPane(
        state = listPaneState,
        podcastTitle = header.podcastTitle,
        artworkUrl = header.artworkUrl,
        selectedEpisodeId = episodeId,
        onBack = onBack,
        onEpisodeClick = onEpisodeClick,
        onEvent = podcastViewModel::onEvent,
        listState = listState,
    )
}
