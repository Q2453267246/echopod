package com.echopod.presentation.feature.importing

import com.echopod.core.adaptive.NavigationLayout

/**
 * 导入页的三种形态，由窗口宽度决定（和外壳导航一致）：
 *
 * | 形态 | 断点
 * |---|---|---|
 * | [FullScreen] | Compact
 * | [Dialog] | Medium
 * | [WideDialog] | Expanded
 */
enum class ImportLayout {
    FullScreen,
    Dialog,
    WideDialog
}

fun importLayoutFor(navigationLayout: NavigationLayout): ImportLayout = when(navigationLayout) {
    NavigationLayout.BottomBar -> ImportLayout.FullScreen
    NavigationLayout.MediumRail -> ImportLayout.Dialog
    NavigationLayout.ExpandedRail -> ImportLayout.WideDialog
}