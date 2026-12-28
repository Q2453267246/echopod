package com.echopod.presentation.feature.episode

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.designsystem.theme.EchoPodTheme

/**
 * 单集详情的有状态入口：收集 [EpisodeDetailViewModel] 的状态，把导航和播放事件转给外层。
 *
 * @param onOpenPodcast 点节目名：打开节目详情，或返回下面那一页（由导航决定）。
 * @param onPlayEpisode 播放 / 继续 / 暂停，交给外壳（通知权限 + PlayEpisodeUseCase 判断是不是同一集）。
 */
@Composable
fun EpisodeDetailRoute(
    viewModel: EpisodeDetailViewModel,
    layout: NavigationLayout,
    onBack: () -> Unit,
    onOpenPodcast: (String) -> Unit,
    onPlayEpisode: (String) -> Unit,
    horizontalPadding: Dp,
    bottomExtraPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    EpisodeDetailScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                EpisodeDetailEvent.BackClicked -> onBack()
                is EpisodeDetailEvent.PodcastClicked -> onOpenPodcast(event.podcastId)
                is EpisodeDetailEvent.PlayClicked -> onPlayEpisode(event.episodeId)
                is EpisodeDetailEvent.TabSelected -> viewModel.onEvent(event)
            }
        },
        modifier = modifier
            .fillMaxSize()
            .background(EchoPodTheme.colors.background),
        style = if (layout == NavigationLayout.BottomBar) EpisodeDetailStyle.Compact else EpisodeDetailStyle.Medium,
        horizontalPadding = horizontalPadding,
        bottomPadding = bottomExtraPadding,
    )
}
