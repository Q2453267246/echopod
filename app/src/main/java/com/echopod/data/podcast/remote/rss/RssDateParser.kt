package com.echopod.data.podcast.remote.rss

import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DateTimeParseException
import java.util.Locale

/**
 * 解析 RSS `pubDate`。标准是 RFC 822，但真实 feed 的写法很多，这里兼容：
 *
 * - 星期缺失或写错（直接去掉星期，不校验）；
 * - 日期、小时是一位数；没有秒；
 * - 时区写成 `+0800`、`+08:00`、`GMT` / `UT` / `UTC` / `Z`，或美国时区缩写（`EST`、`PDT` 等，按 RFC 822 的含义）；
 * - 月份大小写不规范；
 * - 少数 feed 用 ISO 8601（`2026-12-07T20:00:00+08:00`）。
 *
 * 无法解析时返回 null。
 */
object RssDateParser {

    private val RFC_822: DateTimeFormatter = DateTimeFormatterBuilder()
        .parseCaseInsensitive()
        .appendPattern("d MMM yyyy H:mm[:ss] xx")
        .toFormatter(Locale.ENGLISH)

    private val LEADING_WEEKDAY = Regex("^[A-Za-z]+,?\\s+")
    private val COLON_OFFSET = Regex("([+-]\\d{2}):(\\d{2})$")

    /** RFC 822 的时区缩写；`CST` 按美国中部时间处理（RFC 822 的定义），不是中国标准时间。 */
    private val ZONE_OFFSETS = mapOf(
        "GMT" to "+0000", "UT" to "+0000", "UTC" to "+0000", "Z" to "+0000",
        "EST" to "-0500", "EDT" to "-0400",
        "CST" to "-0600", "CDT" to "-0500",
        "MST" to "-0700", "MDT" to "-0600",
        "PST" to "-0800", "PDT" to "-0700",
    )

    fun parse(text: String): Instant? {
        val raw = text.trim().replace(Regex("\\s+"), " ")
        if (raw.isEmpty()) return null
        return parseRfc822(raw) ?: parseIso8601(raw)
    }

    private fun parseRfc822(raw: String): Instant? {
        var value = raw.replace(LEADING_WEEKDAY, "")
        val zone = value.substringAfterLast(' ')
        ZONE_OFFSETS[zone.uppercase(Locale.ROOT)]?.let { value = value.dropLast(zone.length) + it }
        value = value.replace(COLON_OFFSET, "$1$2")
        return try {
            OffsetDateTime.parse(value, RFC_822).toInstant()
        } catch (e: DateTimeParseException) {
            null
        }
    }

    private fun parseIso8601(raw: String): Instant? = try {
        OffsetDateTime.parse(raw, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant()
    } catch (e: DateTimeParseException) {
        null
    }
}