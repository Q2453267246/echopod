package com.echopod.core.designsystem.component

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverArtTest {

    private val paletteCount = 9

    @Test
    fun paletteIndex_isStable_andIgnoresSurroundingSpaces() {
        val index = coverPaletteIndex("夜航电台", paletteCount)

        assertEquals(index, coverPaletteIndex("夜航电台", paletteCount))
        assertEquals(index, coverPaletteIndex("  夜航电台 ", paletteCount))
    }

    @Test
    fun paletteIndex_staysInRange_andSpreadsAcrossPalettes() {
        // 其中 "代码与咖啡"、"写代码的猫" 的 hashCode 为负数，用来覆盖取模结果为负的情况
        val titles = listOf(
            "夜航电台", "代码与咖啡", "慢慢说", "城市漫游", "微观经济",
            "商业内参", "纸上谈", "代码之外", "写代码的猫", "Compose 周刊",
        )
        val indices = titles.map { coverPaletteIndex(it, paletteCount) }

        assertTrue(indices.all { it in 0 until paletteCount })
        assertTrue("应分布到至少 4 种配色，实际：$indices", indices.toSet().size >= 4)
    }

    @Test
    fun initial_takesFirstLetterOrDigit() {
        assertEquals("代", coverInitial("代码与咖啡"))
        assertEquals("夜", coverInitial("《夜航电台》"))
        assertEquals("1", coverInitial("  #142 Compose"))
        assertEquals("E", coverInitial("echo"))
        assertEquals("播", coverInitial("🎧 播客"))
    }

    @Test
    fun initial_fallsBack_withoutSplittingEmoji() {
        assertEquals("🎧", coverInitial("🎧"))   // 增补字符，length == 2，不能只取一半
        assertEquals("?", coverInitial(""))
        assertEquals("?", coverInitial("   "))
    }

    @Test
    fun cornerRadius_followsSize() {
        assertEquals(8.dp, coverCornerRadius(44.dp))
        assertEquals(8.dp, coverCornerRadius(48.dp))
        assertEquals(10.dp, coverCornerRadius(56.dp))
        assertEquals(12.dp, coverCornerRadius(76.dp))
        assertEquals(12.dp, coverCornerRadius(96.dp))
    }

    @Test
    fun unreadBadgeText_hidesZero_andCapsAt99() {
        assertNull(unreadBadgeText(0))
        assertNull(unreadBadgeText(-1))
        assertEquals("3", unreadBadgeText(3))
        assertEquals("99", unreadBadgeText(99))
        assertEquals("99+", unreadBadgeText(120))
    }
}