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

    /**
     * 复用的 RSS 日期格式器，用于解析预处理后的日期，例如 `8 Dec 2026 9:30:00 +0800`。
     *
     * 格式含义：d = 日，MMM = 英文月份缩写，yyyy = 年，H = 24 小时制小时，mm = 分钟；
     * [:ss] 表示秒可以省略，xx 表示不带冒号的时区偏移（例如 +0800）。
     * 星期前缀、时区缩写和带冒号的偏移由 parseRfc822 先统一处理。
     */
    private val RFC_822: DateTimeFormatter = DateTimeFormatterBuilder()
        .parseCaseInsensitive()                  // 忽略大小写，例如 Dec、DEC、dec 都能识别
        .appendPattern("d MMM yyyy H:mm[:ss] xx") // 指定日期时间格式
        .toFormatter(Locale.ENGLISH)             // 按英语识别月份，例如 Dec 表示 12 月

    // 匹配开头的英文星期及其后的空白，逗号可省略，例如 "Tue, " 或 "Tue "。
    private val LEADING_WEEKDAY = Regex("^[A-Za-z]+,?\\s+")
    // 匹配末尾的带冒号时区偏移，分组分别保留 "+08" 和 "00"，便于拼成 "+0800"。
    private val COLON_OFFSET = Regex("([+-]\\d{2}):(\\d{2})$")

    /** RFC 822 的时区缩写；`CST` 按美国中部时间处理（RFC 822 的定义），不是中国标准时间。 */
    private val ZONE_OFFSETS = mapOf(
        "GMT" to "+0000", "UT" to "+0000", "UTC" to "+0000", "Z" to "+0000",
        "EST" to "-0500", "EDT" to "-0400",
        "CST" to "-0600", "CDT" to "-0500",
        "MST" to "-0700", "MDT" to "-0600",
        "PST" to "-0800", "PDT" to "-0700",
    )

    /** 将发布时间转为统一的时间点；空字符串或两种格式都无法解析时返回 null。 */
    fun parse(text: String): Instant? {
        // 清除首尾空白，将连续空格、换行和制表符统一成一个空格。
        val raw = text.trim().replace(Regex("\\s+"), " ")
        if (raw.isEmpty()) return null
        // 优先尝试 RSS 常见格式，失败后再尝试 ISO 8601。
        return parseRfc822(raw) ?: parseIso8601(raw)
    }

    private fun parseRfc822(raw: String): Instant? {
        // 不依赖星期判断日期，避免 feed 中的星期与实际日期不一致而导致解析失败。
        var value = raw.replace(LEADING_WEEKDAY, "")
        val zone = value.substringAfterLast(' ')
        // 将已知时区缩写替换为固定偏移，例如 GMT → +0000、EST → -0500。
        ZONE_OFFSETS[zone.uppercase(Locale.ROOT)]?.let { value = value.dropLast(zone.length) + it }
        // 去掉时区偏移中的冒号，使其符合格式器的 xx 模式。
        value = value.replace(COLON_OFFSET, "$1$2")
        return try {
            // 按字符串中的时区偏移解析，再转为与设备时区无关的 Instant。
            OffsetDateTime.parse(value, RFC_822).toInstant()
        } catch (e: DateTimeParseException) {
            null
        }
    }

    // 兼容带时区偏移或 Z 的 ISO 日期，例如 2026-12-07T20:00:00+08:00。
    private fun parseIso8601(raw: String): Instant? = try {
        OffsetDateTime.parse(raw, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant()
    } catch (e: DateTimeParseException) {
        null
    }
}
