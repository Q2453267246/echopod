package com.echopod.presentation.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.echopod.core.designsystem.component.NavItem
import com.echopod.presentation.feature.home.HomeViewModel
import com.echopod.presentation.feature.importing.ImportRoute
import com.echopod.presentation.feature.importing.ImportViewModel
import com.echopod.presentation.feature.podcast.PodcastDetailViewModel
import com.echopod.presentation.feature.subscriptions.SubscriptionsViewModel
import com.echopod.presentation.navigation.EchoPodAppState
import com.echopod.presentation.navigation.EchoPodNavHost
import com.echopod.presentation.navigation.defaultPodcastDetailViewModel
import com.echopod.presentation.navigation.rememberEchoPodAppState


private const val MiniPlayerAnimMillis = 300

/**
 * 应用根 Composable（有状态入口），由 MainActivity 调用。
 *
 * - 从 [EchoPodAppState] 读取导航形态与当前一级页面；
 * - 把 TopLevelDestination 映射为设计系统需要的 [NavItem]；
 * - 把点击事件转发给 AppState（切换 Tab）或 [MainShellViewModel]（导入、播放控制）；
 * - 把 EchoPodNavHost 放进无状态的 [EchoPodAppShell]。
 *
 * [viewModel] 在 NavHost 外获取，作用域为 Activity，整个外壳共用一个实例；
 * 作为参数暴露，UI 测试可以直接传入手动构造的实例（测试宿主不是 @AndroidEntryPoint）。
 * [homeViewModel] 同理，但在 NavHost 的首页目的地里才调用，作用域是首页的返回栈条目。
 * [podcastDetailViewModel] 在节目详情页或首页 Expanded 右栏里调用，参数是节目 ID。
 * [importViewModel] 只在导入对话框打开时调用，作用域是 Activity。
 */
@Composable
fun EchoPodApp(
    appState: EchoPodAppState = rememberEchoPodAppState(),
    viewModel: MainShellViewModel = hiltViewModel(),
    homeViewModel: @Composable () -> HomeViewModel = { hiltViewModel() },
    importViewModel: @Composable () -> ImportViewModel = { hiltViewModel() },
    podcastDetailViewModel: @Composable (String) -> PodcastDetailViewModel = defaultPodcastDetailViewModel,
    subscriptionsViewModel: @Composable () -> SubscriptionsViewModel = { hiltViewModel() },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val destinations = appState.topLevelDestinations
    val items =
        destinations.map { NavItem(label = stringResource(it.labelRes), iconRes = it.iconRes) }
    // 返回栈尚未建立时为 null，indexOf 返回 -1，即暂不高亮任何导航项
    val selectedIndex = destinations.indexOf(appState.currentTopLevelDestination)
    // 两个导入入口（Compact 首页按钮、Rail FAB）发同一个事件
    val onImportClick = { viewModel.onEvent(MainShellEvent.ImportClicked) }
    val requestNotificationPermission =
        rememberNotificationPermissionRequester(alreadyAsked = uiState.notificationPermissionAsked) {
            viewModel.onEvent(MainShellEvent.NotificationPermissionAsked)
        }
    val onPlayEpisode = { episodeId: String ->
        requestNotificationPermission()
        viewModel.onEvent(MainShellEvent.PlayEpisode(episodeId))
    }
    // 订阅页 Compact 在页内显示单栏详情（不是 NavHost 二级页），由订阅页报告，旋转后由它重新报告
    var subscriptionDetailVisible by rememberSaveable { mutableStateOf(false) }

    EchoPodAppShell(
        navigationLayout = appState.navigationLayout,
        items = items,
        selectedIndex = selectedIndex,
        onItemClick = { index -> appState.navigateToTopLevel(destinations[index]) },
        onImportClick = onImportClick,
        showNavigationBar = appState.isTopLevelDestination && !subscriptionDetailVisible,
        miniPlayer = { layout ->
            val style = miniPlayerStyleFor(layout)
            val nowPlaying = uiState.nowPlaying
            // 先写后读：退出动画期间继续用最后一次非空值绘制
            val lastNowPlaying = remember { mutableStateOf(nowPlaying) }
            if (nowPlaying != null) lastNowPlaying.value = nowPlaying
            AnimatedVisibility(
                visible = style != null && nowPlaying != null,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(tween(MiniPlayerAnimMillis)) { it } + fadeIn(
                    tween(
                        MiniPlayerAnimMillis
                    )
                ),
                exit = slideOutVertically(tween(MiniPlayerAnimMillis)) { it } + fadeOut(
                    tween(
                        MiniPlayerAnimMillis
                    )
                ),
            ) {
                val shown = lastNowPlaying.value ?: return@AnimatedVisibility
                val shownStyle = style ?: MiniPlayerStyle.Compact
                MiniPlayer(
                    nowPlaying = shown,
                    style = shownStyle,
                    onClick = { /* TODO(全屏播放器) */ },
                    onTogglePlayback = { viewModel.onEvent(MainShellEvent.TogglePlayback) },
                    onSeekBack = { viewModel.onEvent(MainShellEvent.SeekBack) },
                    onSeekForward = { viewModel.onEvent(MainShellEvent.SeekForward) },
                    modifier = Modifier
                        .windowInsetsPadding(MiniPlayerInsets)
                        .padding(horizontal = shownStyle.horizontalMargin)
                        .padding(bottom = shownStyle.bottomMargin),
                )
            }
        }
    ) {
        EchoPodNavHost(
            appState = appState,
            onImportClick = onImportClick,
            hasMiniPlayer = uiState.nowPlaying != null,
            homeViewModel = homeViewModel,
            podcastDetailViewModel = podcastDetailViewModel,
            subscriptionsViewModel = subscriptionsViewModel,
            onPlayEpisode = onPlayEpisode,
            onSubscriptionDetailVisibleChange = { subscriptionDetailVisible = it },
            // Expanded：迷你播放器不由外壳悬浮，交给页面放在详情栏底部
            paneMiniPlayer = uiState.nowPlaying?.let { nowPlaying ->
                { modifier ->
                    MiniPlayer(
                        nowPlaying = nowPlaying,
                        style = MiniPlayerStyle.Pane,
                        onClick = { /* TODO(全屏播放器) */ },
                        onTogglePlayback = { viewModel.onEvent(MainShellEvent.TogglePlayback) },
                        onSeekBack = { viewModel.onEvent(MainShellEvent.SeekBack) },
                        onSeekForward = { viewModel.onEvent(MainShellEvent.SeekForward) },
                        modifier = modifier,
                    )
                }
            },
        )
    }

    if (uiState.isImportSheetVisible) {
        ImportRoute(
            navigationLayout = appState.navigationLayout,
            onDismiss = { viewModel.onEvent(MainShellEvent.ImportDismissed) },
            viewModel = importViewModel(),
        )
    }
}


/**
 * 迷你播放器需要避开的系统区域：手势条 / 三键导航栏、横屏挖孔（只取左右与底部）。
 *
 * - Compact：外壳内容区不消费 insets，这里得到手势条高度；外壳再把整个槽位上移导航栏容器高度，卡片距导航栏正好 8dp；
 * - Medium：外壳只消费了起始侧，这里会加上底部手势条与结束侧（横屏三键导航）的高度；
 * - 刻意不用 safeDrawing：它包含 IME，键盘弹出时播放器会被顶上去。
 */
private val MiniPlayerInsets: WindowInsets
    @Composable get() = WindowInsets.navigationBars
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
