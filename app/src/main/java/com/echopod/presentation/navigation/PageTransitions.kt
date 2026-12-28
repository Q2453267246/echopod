package com.echopod.presentation.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.navigation.NavBackStackEntry

/** Quiet Paper 动效规范：按钮 / 选中态 200ms。一级 Tab 之间只做淡入淡出。 */
private const val TopLevelFadeMillis = 200

/** Quiet Paper 动效规范：页面切换 300ms。 */
private const val PageSlideMillis = 300

/** 下层页只移动 1/4 宽度，和订阅页 Compact 的"网格 → 详情"一致。 */
private const val UnderlyingPageShift = 4

private typealias PageScope = AnimatedContentTransitionScope<NavBackStackEntry>

/**
 * 是否在同一个 Tab 里打开 / 关闭二级页。
 *
 * 切 Tab 时即使某一边停在二级页（恢复上次的单集详情）也算平级切换，用淡入淡出，不滑动。
 */
private fun PageScope.isWithinTab(): Boolean = initialState.owningTab() == targetState.owningTab()

/** 打开二级页：新页从右侧推入。 */
internal fun PageScope.pageEnter(): EnterTransition =
    if (isWithinTab()) slideIntoContainer(SlideDirection.Start, tween(PageSlideMillis))
    else fadeIn(tween(TopLevelFadeMillis))

/** 打开二级页：下层页同时向左让出 1/4，被新页盖住。 */
internal fun PageScope.pageExit(): ExitTransition =
    if (isWithinTab()) slideOutOfContainer(SlideDirection.Start, tween(PageSlideMillis)) { it / UnderlyingPageShift }
    else fadeOut(tween(TopLevelFadeMillis))

/** 返回：下层页从左侧 1/4 处回到原位。 */
internal fun PageScope.pagePopEnter(): EnterTransition =
    if (isWithinTab()) slideIntoContainer(SlideDirection.End, tween(PageSlideMillis)) { it / UnderlyingPageShift }
    else fadeIn(tween(TopLevelFadeMillis))

/** 返回：当前页向右退出。 */
internal fun PageScope.pagePopExit(): ExitTransition =
    if (isWithinTab()) slideOutOfContainer(SlideDirection.End, tween(PageSlideMillis))
    else fadeOut(tween(TopLevelFadeMillis))
