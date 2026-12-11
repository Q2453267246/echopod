package com.echopod.presentation.feature.importing

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.designsystem.theme.EchoPodTheme
import kotlinx.coroutines.launch

/**
 * 导入对话框入口（有状态）：取 [ImportViewModel]、读剪贴板、按断点选择形态，放进一个 [Dialog]。
 *
 * - Compact：全屏（`usePlatformDefaultWidth = false`、`decorFitsSystemWindows = false`，自己处理 insets）；
 * - Medium / Expanded：居中对话框，四周留 24dp。
 *
 * 进出场动画（[ImportEnterTransition] / [ImportExitTransition]）：各形态统一从中心缩放淡入、缩回淡出。
 * 订阅完成（[ImportPhase.Subscribed]）或用户关闭时先播放退场动画，播完后才清空 ViewModel 状态并通知外壳关闭
 * ——提前清空会让退场过程中的内容闪回空白。
 *
 * @param viewModel 作用域是 Activity（对话框在 NavHost 外）。UI 测试传入手动构造的实例。
 */
@Composable
fun ImportRoute(
    navigationLayout: NavigationLayout,
    onDismiss: () -> Unit,
    viewModel: ImportViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val layout = importLayoutFor(navigationLayout)

    // 进场只播一次：旋转 / 折叠重建 Activity 后直接显示，不重播
    var hasEntered by rememberSaveable { mutableStateOf(false) }
    val visibility = remember { MutableTransitionState(initialState = hasEntered).apply { targetState = true } }
    val requestDismiss = { visibility.targetState = false }

    LaunchedEffect(visibility.currentState) {
        if (visibility.currentState) hasEntered = true
    }
    // 退场动画播完再真正关闭
    LaunchedEffect(visibility.isIdle, visibility.currentState) {
        if (visibility.isIdle && !visibility.currentState) {
            viewModel.onEvent(ImportEvent.Dismissed)
            onDismiss()
        }
    }
    LaunchedEffect(state.phase) {
        if (state.phase == ImportPhase.Subscribed) requestDismiss()
    }

    Dialog(
        onDismissRequest = requestDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = layout != ImportLayout.FullScreen,
        ),
    ) {
        if (layout == ImportLayout.FullScreen) DialogSystemBarsAppearance()
        AnimatedVisibility(
            visibleState = visibility,
            enter = ImportEnterTransition,
            exit = ImportExitTransition,
        ) {
            // 系统遮罩（dim）默认不参与动画：退场时内容已淡出、遮罩却停留到窗口移除才突然消失。
            // 这里让遮罩深浅跟随同一个过渡渐变。
            val dimFraction by transition.animateFloat(
                transitionSpec = {
                    if (targetState == EnterExitState.Visible) tween(ImportEnterMillis)
                    else tween(ImportExitMillis, easing = FastOutLinearInEasing)
                },
                label = "ImportDim",
            ) { if (it == EnterExitState.Visible) 1f else 0f }
            AnimatedDialogDim { dimFraction }
            ImportScreen(
                state = state,
                layout = layout,
                onEvent = viewModel::onEvent,
                onPasteClick = {
                    scope.launch {
                        val text = clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text
                        if (!text.isNullOrBlank()) viewModel.onEvent(ImportEvent.Pasted(text.toString()))
                    }
                },
                onDismiss = requestDismiss,
                modifier = if (layout == ImportLayout.FullScreen) Modifier.fillMaxSize() else Modifier.padding(24.dp),
            )
        }
    }
}

/** Quiet Paper 动效：弹层进场 300ms；退场用按钮级的 200ms，关闭显得干脆。 */
private const val ImportEnterMillis = 300
private const val ImportExitMillis = 200
private const val ImportInitialScale = 0.92f

/** 各形态统一从中心略微放大并淡入。 */
private val ImportEnterTransition: EnterTransition =
    scaleIn(tween(ImportEnterMillis), initialScale = ImportInitialScale) + fadeIn(tween(ImportEnterMillis))

/** 退场是进场的反向：缩回中心并淡出，用加速曲线让离场更干脆。 */
private val ImportExitTransition: ExitTransition =
    scaleOut(tween(ImportExitMillis, easing = FastOutLinearInEasing), targetScale = ImportInitialScale) +
        fadeOut(tween(ImportExitMillis, easing = FastOutLinearInEasing))

/** 把对话框窗口的遮罩深浅设为主题默认值 × [fraction]，随动画逐帧更新。 */
@Composable
private fun AnimatedDialogDim(fraction: () -> Float) {
    val view = LocalView.current
    val window = (view.parent as? DialogWindowProvider)?.window ?: return
    val fullDim = remember(window) { window.attributes.dimAmount }
    LaunchedEffect(window, fullDim) {
        snapshotFlow(fraction).collect { window.setDimAmount(fullDim * it) }
    }
}

/**
 * 全屏对话框有自己的窗口，不继承 Activity 的系统栏外观：浅色主题下要手动把状态栏、导航栏图标设为深色，
 * 否则白色图标落在浅色背景上看不清。
 */
@Composable
private fun DialogSystemBarsAppearance() {
    val view = LocalView.current
    val window = (view.parent as? DialogWindowProvider)?.window ?: return
    val isDark = EchoPodTheme.colors.isDark
    SideEffect {
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }
    }
}