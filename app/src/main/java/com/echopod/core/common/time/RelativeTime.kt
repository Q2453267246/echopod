package com.echopod.core.common.time

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToLong

/**
 * 相对时间的"档位"，界面再按档位取文案（"2 小时前""昨天""11月20日"）。
 *
 * 只做计算、不拼文字：文字在 Composable 里用字符串资源拼，这里保持纯 Kotlin，可在 JVM 单测中验证。
 */
sealed interface RelativeTime {
    /** 1 分钟内，或时间在未来（时钟误差）。 */
    data object JustNow : RelativeTime
    data class MinutesAgo(val minutes: Int) : RelativeTime
    data class HoursAgo(val hours: Int) : RelativeTime

    /** 按日历算的前一天，不论相隔几小时。 */
    data object Yesterday : RelativeTime
    data class DaysAgo(val days: Int) : RelativeTime

    /** 更早：显示日期；不是今年时 [year] 不为 null。 */
    data class Date(val month: Int, val day: Int, val year: Int? = null) : RelativeTime
}


/** 2–3 天前显示"N 天前"，从第 4 天起显示日期（设计稿：慢半拍"3 天前"、微观宇宙"11月20日"）。 */
private const val MAX_DAYS_AGO = 3

/**
 * 计算 [time] 相对 [now] 的档位。今天 / 昨天按 [zone] 的日历日期判断。
 *
 * 用 `atZone(...).toLocalDate()` 而不是 `LocalDate.ofInstant`：后者在 Android 上需要 API 34。
 */
fun relativeTimeOf(time: Instant, now: Instant, zone: ZoneId): RelativeTime {
    if (!time.isBefore(now)) return RelativeTime.JustNow
    val elapsed = Duration.between(time, now)
    val date = time.atZone(zone).toLocalDate()
    val today = now.atZone(zone).toLocalDate()
    val days = ChronoUnit.DAYS.between(date, today)
    return when {
        days == 0L && elapsed.toMinutes() < 1 -> RelativeTime.JustNow
        days == 0L && elapsed.toHours() < 1 -> RelativeTime.MinutesAgo(elapsed.toMinutes().toInt())
        days == 0L -> RelativeTime.HoursAgo(elapsed.toHours().toInt())
        days == 1L -> RelativeTime.Yesterday
        days <= MAX_DAYS_AGO -> RelativeTime.DaysAgo(days.toInt())
        date.year == today.year -> RelativeTime.Date(date.monthValue, date.dayOfMonth)
        else -> RelativeTime.Date(date.monthValue, date.dayOfMonth, date.year)
    }
}

/** 毫秒 → 四舍五入的分钟数；大于 0 的时长至少算 1 分钟（"剩余 0 分钟"没有意义）。 */
fun roundedMinutes(ms: Long): Int = when {
    ms <= 0 -> 0
    else -> (ms / 60_000.0).roundToLong().coerceAtLeast(1).toInt()
}

/** 毫秒 → "38:12"、"61:05"：分钟不进位成小时，和设计稿"38:12 / 61:05"一致。 */
fun formatMinutesSeconds(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0) / 1000)
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}