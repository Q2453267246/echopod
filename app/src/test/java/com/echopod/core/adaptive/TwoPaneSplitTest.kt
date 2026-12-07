package com.echopod.core.adaptive

import org.junit.Assert.assertEquals
import org.junit.Test

/** 以 840dp 窗口、密度 1（1dp = 1px）为例：Rail 80，纸面从 x = 80 开始、宽 752。 */
class TwoPaneSplitTest {

    private val fraction = 392f / 752f

    private fun split(hinge: VerticalHinge?) =
        twoPaneSplit(containerLeft = 80f, containerWidth = 752f, hinge = hinge, defaultFraction = fraction, minPaneWidth = 280f)

    @Test
    fun noHinge_usesDesignFraction() {
        assertEquals(PaneSplit(listWidth = 392f, gap = 0f), split(null))
    }

    @Test
    fun hingeInWindowCenter_listEndsAtHinge() {
        // 窗口中线 x = 420：左栏 420 − 80 = 340，右栏 752 − 340 = 412
        assertEquals(PaneSplit(listWidth = 340f, gap = 0f), split(VerticalHinge(420f, 420f)))
    }

    @Test
    fun hingeWithWidth_leavesGap() {
        assertEquals(PaneSplit(listWidth = 330f, gap = 20f), split(VerticalHinge(410f, 430f)))
    }

    @Test
    fun hingeTooCloseToEdge_fallsBackToFraction() {
        // 左栏只剩 120，比最小栏宽 280 窄：不跟铰链，按默认比例
        assertEquals(PaneSplit(listWidth = 392f, gap = 0f), split(VerticalHinge(200f, 200f)))
    }
}