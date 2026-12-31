package com.echopod.presentation.feature.common

import org.junit.Assert.assertEquals
import org.junit.Test

class TimeLinksTest {

    private val hour = 3_600_000L

    /** 可点的文字 → 跳转到第几秒。 */
    private fun find(text: String, durationMs: Long = 2 * hour): List<Pair<String, Long>> =
        findTimeLinks(text, durationMs).map { text.substring(it.start, it.end) to it.positionMs / 1000 }

    @Test
    fun leadingAndTrailingTimes_areLinks_withoutBrackets() {
        val text = """
            本期聊聊：
            00:00 开场
            • [02:39] “震惊瘫坐”
            （12：08）坑二
            33:10 - 40:00 坑五

            01:02:48 听众提问
            尾声（75:30）
        """.trimIndent()

        assertEquals(
            listOf(
                "00:00" to 0L,
                "02:39" to 159L,
                "12：08" to 728L,
                "33:10" to 1990L,               // 时间段只有开始可点
                "01:02:48" to 3768L,
                "75:30" to 4530L,
            ),
            find(text),
        )
    }

    /** 声东击西的写法：章节后面是参考资料，时间又从头开始。不算章节，但都能点。 */
    @Test
    fun timesNeedNotAscend() {
        assertEquals(listOf("59:12" to 3552L, "33:42" to 2022L), find("[59:12] 比起预测未来\n[33:42] 冯骥"))
    }

    @Test
    fun timesInSentences_datesAndBeyondDuration_areNotLinks() {
        assertEquals(emptyList<Pair<String, Long>>(), find("每周一 10:30 更新\n以 1:59:30 创造世界纪录\n2026.11.29 5:30pm~8pm"))
        assertEquals(emptyList<Pair<String, Long>>(), find("Day 1：11月28日\n比分 3:1\n"))
        assertEquals(listOf("59:59" to 3599L), find("59:59 片尾\n60:00 下期见", durationMs = hour))
        assertEquals(listOf("60:00" to 3600L), find("60:00 片尾", durationMs = 0))     // 时长未知：不检查
    }

    /** HTML 列表项之间没有换行符，只有段落边界。 */
    @Test
    fun paragraphBreaks_startNewLines() {
        val text = "00:00 开场04:32 坑一"
        val second = text.indexOf("04:32")

        assertEquals(listOf(0), findTimeLinks(text, hour).map { it.start })
        assertEquals(listOf(0, second), findTimeLinks(text, hour, paragraphBreaks = listOf(second)).map { it.start })
    }
}
