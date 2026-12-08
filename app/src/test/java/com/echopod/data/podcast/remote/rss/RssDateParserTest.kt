package com.echopod.data.podcast.remote.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class RssDateParserTest {

    private fun assertParses(expected: String, vararg inputs: String) {
        inputs.forEach { input ->
            assertEquals("输入：$input", Instant.parse(expected), RssDateParser.parse(input))
        }
    }

    @Test
    fun rfc822_variants() {
        assertParses(
            "2026-12-07T12:00:00Z",
            "Mon, 07 Dec 2026 20:00:00 +0800",
            "07 Dec 2026 20:00:00 +0800", // 没有星期
            "Fri, 07 Dec 2026 20:00:00 +0800", // 星期写错
            "Mon, 7 Dec 2026 20:00:00 +0800", // 一位数日期
            "Mon, 07 DEC 2026 20:00:00 +0800", // 月份大写
            "Mon,  07 Dec 2026   20:00:00   +08:00", // 多余空格、带冒号的时区
            "Monday, 07 Dec 2026 20:00:00 +0800", // 星期全称
        )
        assertParses("2026-12-07T12:00:00Z", "Mon, 07 Dec 2026 12:00 GMT") // 没有秒
        assertParses("2026-12-07T09:05:00Z", "7 Dec 2026 9:05:00 +0000") // 一位数小时
    }

    @Test
    fun namedZones() {
        assertParses("2026-12-07T12:00:00Z", "Mon, 07 Dec 2026 12:00:00 GMT", "Mon, 07 Dec 2026 12:00:00 UT", "Mon, 07 Dec 2026 12:00:00 Z")
        assertParses("2026-12-07T17:00:00Z", "Mon, 07 Dec 2026 12:00:00 EST")
        assertParses("2026-12-07T20:00:00Z", "Mon, 07 Dec 2026 12:00:00 PST")
        assertParses("2026-12-07T18:00:00Z", "Mon, 07 Dec 2026 12:00:00 CST")
    }

    @Test
    fun iso8601() {
        assertParses("2026-11-18T01:00:00Z", "2026-11-18T09:00:00+08:00", "2026-11-18T01:00:00Z")
    }

    @Test
    fun unparseable_returnsNull() {
        listOf("", "   ", "2026年11月1日", "yesterday", "Mon, 32 Dec 2026 12:00:00 GMT", "Mon, 07 Dec 2026 12:00:00 XYZ")
            .forEach { assertNull("输入：$it", RssDateParser.parse(it)) }
    }
}
