package com.echopod.core.common.time

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class RelativeTimeTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = Instant.parse("2026-11-24T02:00:00Z")   // 北京时间 11月24日 10:00

    private fun ago(duration: Duration) = relativeTimeOf(now - duration, now, zone)

    @Test
    fun sameDay_minutesAndHours() {
        assertEquals(RelativeTime.JustNow, ago(Duration.ofSeconds(30)))
        assertEquals(RelativeTime.MinutesAgo(5), ago(Duration.ofMinutes(5)))
        assertEquals(RelativeTime.HoursAgo(2), ago(Duration.ofHours(2)))
    }

    @Test
    fun yesterday_isByCalendarDay() {
        // 11月23日 23:00：只差 11 小时，但已经是"昨天"
        assertEquals(RelativeTime.Yesterday, ago(Duration.ofHours(11)))
        assertEquals(RelativeTime.Yesterday, ago(Duration.ofDays(1).plusHours(3)))
    }

    @Test
    fun twoToThreeDays_thenDate() {
        assertEquals(RelativeTime.DaysAgo(3), ago(Duration.ofDays(3)))
        assertEquals(RelativeTime.Date(month = 11, day = 20), ago(Duration.ofDays(4)))
    }

    @Test
    fun previousYear_includesYear() {
        assertEquals(RelativeTime.Date(month = 11, day = 24, year = 2025), ago(Duration.ofDays(365)))
    }

    @Test
    fun futureTime_isJustNow() {
        assertEquals(RelativeTime.JustNow, relativeTimeOf(now + Duration.ofMinutes(3), now, zone))
    }

    @Test
    fun roundedMinutes_roundsAndKeepsAtLeastOne() {
        assertEquals(0, roundedMinutes(0))
        assertEquals(1, roundedMinutes(10_000))                                   // 10 秒也算 1 分钟
        assertEquals(23, roundedMinutes(Duration.ofMinutes(22).plusSeconds(53).toMillis()))
    }

    @Test
    fun formatMinutesSeconds_doesNotCarryIntoHours() {
        assertEquals("38:12",
            formatMinutesSeconds(Duration.ofMinutes(38).plusSeconds(12).toMillis())
        )
        assertEquals("61:05",
            formatMinutesSeconds(Duration.ofMinutes(61).plusSeconds(5).toMillis())
        )
        assertEquals("0:00", formatMinutesSeconds(-1))
    }
}