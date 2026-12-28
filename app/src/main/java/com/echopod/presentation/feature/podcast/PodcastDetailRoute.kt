package com.echopod.presentation.feature.podcast

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme

/** Compact / Medium 的独立节目详情页，导航和迷你播放器由外壳管理。 */
@Composable
fun PodcastDetailRoute(
    viewModel: PodcastDetailViewModel,
    onBack: () -> Unit,
    onPlayEpisode: (String) -> Unit,
    onOpenEpisode: (String) -> Unit,
    horizontalPadding: Dp,
    bottomExtraPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.markViewed()
    }
    PodcastDetailContent(
        state = state,
        onEvent = rememberHostEventHandler(state, viewModel, onBack, onPlayEpisode, onOpenEpisode),
        modifier = modifier
            .fillMaxSize()
            .background(EchoPodTheme.colors.background),
        style = PodcastDetailStyle.Page,
        navigation = PodcastDetailNavigation.Back,
        horizontalPadding = horizontalPadding,
        bottomPadding = bottomExtraPadding,
    )
}

/**
 * 嵌在栏里的节目详情
 *
 * @param onClose 关闭按钮、取消订阅完成后：宿主回到列表 / "最新更新"。
 * @param onPlayEpisode 播放某一集，交给外壳（第一次播放前请求通知权限）。
 * @param onOpenEpisode 点单集行：打开单集详情。
 * @param markViewed 是否标记"已查看"。订阅页 Medium / Expanded 没有点选、只是默认显示第一个节目时传 false；
 *   之后用户点了它，参数变成 true 再标记。
 */
@Composable
fun PodcastDetailPane(
    viewModel: PodcastDetailViewModel,
    onClose: () -> Unit,
    onPlayEpisode: (String) -> Unit,
    onOpenEpisode: (String) -> Unit,
    modifier: Modifier = Modifier,
    navigation: PodcastDetailNavigation = PodcastDetailNavigation.Close,
    bottomPadding: Dp = 0.dp,
    markViewed: Boolean = true,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel, markViewed) {
        if (markViewed) viewModel.markViewed()
    }
    PodcastDetailContent(
        state = state,
        onEvent = rememberHostEventHandler(state, viewModel, onClose, onPlayEpisode, onOpenEpisode),
        modifier = modifier,
        style = PodcastDetailStyle.Pane,
        navigation = navigation,
        horizontalPadding = 20.dp,
        bottomPadding = bottomPadding,
    )
}

/**
 * 详情页和右栏共用事件处理。取消订阅写库完成后关闭。
 *
 * 点单集行打开单集详情；行右侧的播放键和"播放最新一集"直接播放，都交给外壳。
 */
@Composable
private fun rememberHostEventHandler(
    state: PodcastDetailUiState,
    viewModel: PodcastDetailViewModel,
    onClose: () -> Unit,
    onPlayEpisode: (String) -> Unit,
    onOpenEpisode: (String) -> Unit,
): (PodcastDetailEvent) -> Unit {
    val context = LocalContext.current
    val shareTitle = stringResource(R.string.podcast_share_title)
    val currentOnClose by rememberUpdatedState(onClose)
    val currentOnPlayEpisode by rememberUpdatedState(onPlayEpisode)
    val currentOnOpenEpisode by rememberUpdatedState(onOpenEpisode)
    val header by rememberUpdatedState(state.header)

    LaunchedEffect(state.isClosed) {
        if (state.isClosed) currentOnClose()
    }
    return { event ->
        when (event) {
            PodcastDetailEvent.BackClicked -> currentOnClose()
            PodcastDetailEvent.ShareClicked -> header?.let { context.shareFeed(it, shareTitle) }
            is PodcastDetailEvent.PlayLatestClicked -> currentOnPlayEpisode(event.episodeId)
            is PodcastDetailEvent.PlayEpisodeClicked -> currentOnPlayEpisode(event.episodeId)
            is PodcastDetailEvent.EpisodeClicked -> currentOnOpenEpisode(event.episodeId)
            else -> viewModel.onEvent(event)
        }
    }
}

/** 系统分享面板：节目名 + RSS 地址（别人可以直接导入）。 */
private fun Context.shareFeed(header: PodcastHeader, chooserTitle: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, header.title)
        putExtra(Intent.EXTRA_TEXT, "${header.title}\n${header.feedUrl}")
    }
    startActivity(Intent.createChooser(send, chooserTitle))
}
