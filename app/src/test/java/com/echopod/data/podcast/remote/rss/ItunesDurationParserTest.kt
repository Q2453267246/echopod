package com.echopod.data.podcast.remote.rss

import org.junit.Assert.assertEquals
import org.junit.Test

class ItunesDurationParserTest {

    @Test
    fun supportedFormats() {
        val cases = mapOf(
            "3125" to 3_125_000L,
            "3125.6" to 3_125_000L,
            "59:12" to (59 * 60 + 12) * 1000L,
            "1:02:03" to (3600 + 2 * 60 + 3) * 1000L,
            "01:02:03" to (3600 + 2 * 60 + 3) * 1000L,
            " 45:00 " to 45 * 60 * 1000L,
            "0" to 0L,
        )
        cases.forEach { (input, expected) -> assertEquals("输入：$input", expected, ItunesDurationParser.parseMillis(input)) }
    }

    @Test
    fun invalid_returnsZero() {
        listOf("", "abc", "1:2:3:4", "-5", "12:ab", "1h20m")
            .forEach { assertEquals("输入：$it", 0L, ItunesDurationParser.parseMillis(it)) }
    }
}
