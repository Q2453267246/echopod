package com.echopod.domain.podcast.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant

class UpdateFrequencyTest {

    private val start = Instant.parse("2026-12-07T12:00:00Z")

    /** 从 [start] 往前，每隔 [gapsInDays] 天一期。 */
    private fun dates(vararg gapsInDays: Long): List<Instant> =
        gapsInDays.runningFold(start) { time, gap -> time - Duration.ofDays(gap) }

    @Test
    fun medianGap_decidesFrequency() {
        assertEquals(UpdateFrequency.Daily, UpdateFrequency.from(dates(1, 1, 1, 1)))
        assertEquals(UpdateFrequency.Weekly, UpdateFrequency.from(dates(7, 7, 7)))
        assertEquals(UpdateFrequency.Biweekly, UpdateFrequency.from(dates(14, 14, 14, 14)))
        assertEquals(UpdateFrequency.Monthly, UpdateFrequency.from(dates(30, 31, 28)))
        assertEquals(UpdateFrequency.Irregular, UpdateFrequency.from(dates(60, 90, 45)))
    }

    @Test
    fun outliers_doNotChangeMedian() {
        // 双周更新，中间停更过一次两个月、加更过一次
        assertEquals(UpdateFrequency.Biweekly, UpdateFrequency.from(dates(14, 14, 60, 14, 2, 14)))
    }

    @Test
    fun tooFewOrUnknownDates_isIrregular() {
        assertEquals(UpdateFrequency.Irregular, UpdateFrequency.from(emptyList()))
        assertEquals(UpdateFrequency.Irregular, UpdateFrequency.from(dates(7)))
        // 解析失败的发布时间（EPOCH）不参与计算
        assertEquals(UpdateFrequency.Irregular, UpdateFrequency.from(dates(7) + Instant.EPOCH))
    }
}
