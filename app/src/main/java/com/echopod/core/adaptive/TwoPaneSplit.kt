package com.echopod.core.adaptive

import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember

/**
 * 竖向铰链在窗口中的水平范围（px，窗口坐标）。
 * 铰链不占宽度的设备（大多数折叠屏）[left] == [right]。
 */
@Immutable
data class VerticalHinge(val left: Float, val right: Float)


/** 双栏的切分结果（px）：左栏宽 [listWidth]，两栏之间空出 [gap]（铰链宽度），右栏占剩下的宽度。 */
data class PaneSplit(val listWidth: Float, val gap: Float)


/**
 * 计算双栏切分。
 *
 * 有书本模式铰链 [hinge]，并且按铰链切分后两栏都不窄于 [minPaneWidth] 时：左栏右边缘对齐铰链左边缘，
 * 右栏从铰链右边缘开始（AGENTS.md §4：书本模式分隔线与铰链对齐）。
 * 否则（没有铰链、铰链不在容器里、某一栏太窄）按 [defaultFraction] 切分。
 *
 * 纯函数，坐标都是 px，可以直接在 JVM 单测中验证。
 *
 * @param containerLeft 双栏容器左边缘在窗口中的 x。
 * @param containerWidth 双栏容器宽度。
 */
fun twoPaneSplit(
    containerLeft: Float,
    containerWidth: Float,
    hinge: VerticalHinge?,
    defaultFraction: Float,
    minPaneWidth: Float,
): PaneSplit {
    if (hinge != null) {
        val listWidth = hinge.left - containerLeft
        val gap = hinge.right - hinge.left
        val detailWidth = containerWidth - listWidth - gap
        if (listWidth >= minPaneWidth && detailWidth >= minPaneWidth) return PaneSplit(
            listWidth,
            gap
        )
    }
    return PaneSplit(containerWidth * defaultFraction, 0f)

}

@Composable
fun rememberBookModeHinge(): VerticalHinge?  {
    val posture = currentWindowAdaptiveInfo().windowPosture
    return remember(posture) {
        posture.hingeList
            .firstOrNull { it.isVertical && !it.isFlat }
            ?.bounds
            ?.let { VerticalHinge(left = it.left,right = it.right) }
    }
}