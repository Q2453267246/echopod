package com.echopod.presentation.feature.importing

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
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
 * 订阅完成（[ImportPhase.Subscribed]）或用户关闭时，先清空 ViewModel 状态再通知外壳关闭。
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
    val dismiss = {
        viewModel.onEvent(ImportEvent.Dismissed)
        onDismiss()
    }

    LaunchedEffect(state.phase) {
        if (state.phase == ImportPhase.Subscribed) dismiss()
    }

    Dialog(
        onDismissRequest = dismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = layout != ImportLayout.FullScreen,
        ),
    ) {
        if (layout == ImportLayout.FullScreen) DialogSystemBarsAppearance()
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
            onDismiss = dismiss,
            modifier = if (layout == ImportLayout.FullScreen) Modifier.fillMaxSize() else Modifier.padding(24.dp),
        )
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