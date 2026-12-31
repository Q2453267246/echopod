package com.echopod.presentation.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.designsystem.component.NavItem
import com.echopod.domain.playback.model.NowPlaying
import com.echopod.domain.playback.model.PlayingContext
import com.echopod.domain.playback.model.SleepTimer
import com.echopod.domain.podcast.model.Chapter
import com.echopod.presentation.feature.episode.EpisodeDetailViewModel
import com.echopod.presentation.feature.home.HomeViewModel
import com.echopod.presentation.feature.importing.ImportRoute
import com.echopod.presentation.feature.importing.ImportViewModel
import com.echopod.presentation.feature.player.FullPlayer
import com.echopod.presentation.feature.player.PlayerEvent
import com.echopod.presentation.feature.player.PlayerLayout
import com.echopod.presentation.feature.podcast.PodcastDetailViewModel
import com.echopod.presentation.feature.subscriptions.SubscriptionsViewModel
import com.echopod.presentation.navigation.EchoPodAppState
import com.echopod.presentation.navigation.EchoPodNavHost
import com.echopod.presentation.navigation.TopLevelDestination
import com.echopod.presentation.navigation.defaultEpisodeDetailViewModel
import com.echopod.presentation.navigation.defaultPodcastDetailViewModel
import com.echopod.presentation.navigation.rememberEchoPodAppState

private const val MiniPlayerAnimMillis = 300

/** Quiet Paper 动效规范：页面 / 底部面板 300ms。全屏播放器从底部上滑。 */
private const val PlayerAnimMillis = 300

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
 * [episodeDetailViewModel] 在单集详情页里调用，参数是单集 ID。
 * [importViewModel] 只在导入对话框打开时调用，作用域是 Activity。
 */
@Composable
fun EchoPodApp(
    appState: EchoPodAppState = rememberEchoPodAppState(),
    viewModel: MainShellViewModel = hiltViewModel(),
    homeViewModel: @Composable () -> HomeViewModel = { hiltViewModel() },
    importViewModel: @Composable () -> ImportViewModel = { hiltViewModel() },
    podcastDetailViewModel: @Composable (String) -> PodcastDetailViewModel = defaultPodcastDetailViewModel,
    episodeDetailViewModel: @Composable (String) -> EpisodeDetailViewModel = defaultEpisodeDetailViewModel,
    subscriptionsViewModel: @Composable () -> SubscriptionsViewModel = { hiltViewModel() },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val destinations = appState.topLevelDestinations
    val items =
        destinations.map { NavItem(label = stringResource(it.labelRes), iconRes = it.iconRes) }
    // 返回栈尚未建立时为 null，indexOf 返回 -1，即暂不高亮任何导航项
    val currentTab = appState.currentTopLevelDestination
    val selectedIndex = destinations.indexOf(currentTab)
    // 两个导入入口（Compact 首页按钮、Rail FAB）发同一个事件
    val onImportClick = { viewModel.onEvent(MainShellEvent.ImportClicked) }
    val requestNotificationPermission =
        rememberNotificationPermissionRequester(alreadyAsked = uiState.notificationPermissionAsked) {
            viewModel.onEvent(MainShellEvent.NotificationPermissionAsked)
        }
    val playEpisode = { episodeId: String, startPositionMs: Long? ->
        requestNotificationPermission()
        viewModel.onEvent(MainShellEvent.PlayEpisode(episodeId, startPositionMs))
    }
    // 订阅页 Compact 在页内显示单栏详情（不是 NavHost 二级页），由订阅页报告，旋转后由它重新报告。
    // 离开订阅页时它不报告，值保留着：从单集详情返回订阅页的第一帧就是对的，底部栏不会闪一下
    var subscriptionDetailVisible by rememberSaveable { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        EchoPodAppShell(
            navigationLayout = appState.navigationLayout,
            items = items,
            selectedIndex = selectedIndex,
            onItemClick = { index -> appState.navigateToTopLevel(destinations[index]) },
            onImportClick = onImportClick,
            showNavigationBar = appState.isTopLevelDestination &&
                !(currentTab == TopLevelDestination.SUBSCRIPTIONS && subscriptionDetailVisible),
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
                        onClick = { viewModel.onEvent(MainShellEvent.PlayerOpened) },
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
                episodeDetailViewModel = episodeDetailViewModel,
                subscriptionsViewModel = subscriptionsViewModel,
                onSubscriptionDetailVisibleChange = { subscriptionDetailVisible = it },
                onPlayEpisode = { episodeId -> playEpisode(episodeId, null) },
                onPlayEpisodeAt = { episodeId, positionMs -> playEpisode(episodeId, positionMs) },
                // Expanded：迷你播放器不由外壳悬浮，交给页面放在详情栏底部
                paneMiniPlayer = uiState.nowPlaying?.let { nowPlaying ->
                    { modifier ->
                        MiniPlayer(
                            nowPlaying = nowPlaying,
                            style = MiniPlayerStyle.Pane,
                            onClick = { viewModel.onEvent(MainShellEvent.PlayerOpened) },
                            onTogglePlayback = { viewModel.onEvent(MainShellEvent.TogglePlayback) },
                            onSeekBack = { viewModel.onEvent(MainShellEvent.SeekBack) },
                            onSeekForward = { viewModel.onEvent(MainShellEvent.SeekForward) },
                            modifier = modifier,
                        )
                    }
                },
            )
        }

        // 全屏播放器：外壳级覆盖层，盖住导航栏和所有页面（路线图 §3.2），从底部 300ms 上滑
        FullPlayerOverlay(
            visible = uiState.isPlayerExpanded,
            nowPlaying = uiState.nowPlaying,
            context = uiState.playingContext,
            sleepTimer = uiState.sleepTimer,
            layout = appState.navigationLayout.toPlayerLayout(),
            chapters = uiState.chapters,
            onEvent = { event -> viewModel.onEvent(event.toShellEvent()) },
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
 * 全屏播放器覆盖层。没有在播（[nowPlaying] 为 null）时不显示；收起动画期间继续画最后一次的内容。
 * 显示时系统返回键收起播放器，不退出页面。
 */
@Composable
private fun FullPlayerOverlay(
    visible: Boolean,
    nowPlaying: NowPlaying?,
    context: PlayingContext?,
    sleepTimer: SleepTimer,
    layout: PlayerLayout,
    chapters: List<Chapter>,
    onEvent: (PlayerEvent) -> Unit,
) {
    val last = remember { mutableStateOf(nowPlaying) }
    if (nowPlaying != null) last.value = nowPlaying
    val shown = visible && nowPlaying != null
    // 显示时才注册：系统把返回键交给最后注册的 BackHandler。订阅页 Compact 的详情也有一个，
    // 如果这里一直注册、只切换 enabled，它会比我们晚注册，返回时先关掉下面的详情
    if (shown) BackHandler { onEvent(PlayerEvent.Close) }
    AnimatedVisibility(
        visible = shown,
        enter = EnterTransition.None,
        exit = ExitTransition.None,
    ) {
        val playing = last.value ?: return@AnimatedVisibility
        val close by rememberUpdatedState { onEvent(PlayerEvent.Close) }
        val flingThreshold = with(LocalDensity.current) { 1000.dp.toPx() }
        val drag = remember(flingThreshold) { PlayerDismissGesture(flingThreshold) { close() } }
        val hiddenFraction by transition.animateFloat(
            transitionSpec = { tween(PlayerAnimMillis) },
            label = "Player slide",
        ) { if (it == EnterExitState.Visible) 0f else 1f }

        FullPlayer(
            nowPlaying = playing,
            context = context,
            onEvent = onEvent,
            sleepTimer = sleepTimer,
            layout = layout,
            chapters = chapters,
            modifier = Modifier
                .onSizeChanged { drag.height = it.height.toFloat() }
                .graphicsLayer {
                    // 退出只走手指松开后剩下的距离，按钮和系统返回也共用这段动画。
                    translationY = drag.offset + (size.height - drag.offset) * hiddenFraction
                }
                .nestedScroll(drag),
        )
    }
}

/** 先让内容滚回顶部，只有手指继续下拉的距离才移动播放器。 */
private class PlayerDismissGesture(
    private val flingThreshold: Float,
    private val close: () -> Unit,
) : NestedScrollConnection {
    var height = 0f
    var offset by mutableFloatStateOf(0f)
        private set

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
        val delta = available.y.coerceAtMost((height - offset).coerceAtLeast(0f))
        offset += delta
        return Offset(0f, delta)
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        // 手指反向上推时，先把播放器推回原位，再滚动正文。
        if (source != NestedScrollSource.UserInput || available.y >= 0f || offset == 0f) return Offset.Zero
        val delta = available.y.coerceAtLeast(-offset)
        offset += delta
        return Offset(0f, delta)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (offset == 0f) return Velocity.Zero
        val dismiss = available.y >= flingThreshold ||
            (available.y > -flingThreshold && offset >= height * 0.25f)
        if (dismiss) {
            close()
        } else {
            animate(offset, 0f, animationSpec = tween(PlayerAnimMillis)) { value, _ -> offset = value }
        }
        return Velocity(0f, available.y)
    }
}

private fun PlayerEvent.toShellEvent(): MainShellEvent = when (this) {
    PlayerEvent.Close -> MainShellEvent.PlayerClosed
    PlayerEvent.TogglePlay -> MainShellEvent.TogglePlayback
    PlayerEvent.SeekBack -> MainShellEvent.SeekBack
    PlayerEvent.SeekForward -> MainShellEvent.SeekForward
    is PlayerEvent.SeekTo -> MainShellEvent.SeekTo(positionMs)
    is PlayerEvent.ChapterClicked -> MainShellEvent.PlayEpisode(episodeId, startPositionMs = startMs)
    PlayerEvent.Previous -> MainShellEvent.SkipToPrevious
    PlayerEvent.Next -> MainShellEvent.SkipToNext
    PlayerEvent.CycleSpeed -> MainShellEvent.CycleSpeed
    is PlayerEvent.SetSleepTimer -> MainShellEvent.SetSleepTimer(option)
}

/** 播放器排版和外壳导航一样只看窗口宽度（折叠 / 展开、旋转时跟着换，播放不中断）。 */
private fun NavigationLayout.toPlayerLayout(): PlayerLayout = when (this) {
    NavigationLayout.BottomBar -> PlayerLayout.Compact
    NavigationLayout.MediumRail -> PlayerLayout.Medium
    NavigationLayout.ExpandedRail -> PlayerLayout.Expanded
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
