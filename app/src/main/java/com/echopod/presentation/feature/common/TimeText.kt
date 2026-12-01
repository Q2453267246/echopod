package com.echopod.presentation.feature.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.echopod.R
import com.echopod.core.common.time.RelativeTime

/** "刚刚""5 分钟前""2 小时前""昨天""3 天前""11月20日""2025年11月20日"。 */
@Composable
fun relativeTimeText(time: RelativeTime): String = when (time) {
    RelativeTime.JustNow -> stringResource(R.string.time_just_now)
    is RelativeTime.MinutesAgo -> stringResource(R.string.time_minutes_ago, time.minutes)
    is RelativeTime.HoursAgo -> stringResource(R.string.time_hours_ago, time.hours)
    RelativeTime.Yesterday -> stringResource(R.string.time_yesterday)
    is RelativeTime.DaysAgo -> stringResource(R.string.time_days_ago, time.days)
    is RelativeTime.Date -> if (time.year == null) {
        stringResource(R.string.time_month_day, time.month, time.day)
    } else {
        stringResource(R.string.time_year_month_day, time.year, time.month, time.day)
    }
}

/** 单集时长："48 分钟""1 小时 12 分""2 小时"。 */
@Composable
fun durationText(totalMinutes: Int): String {
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours == 0 -> stringResource(R.string.duration_minutes, minutes)
        minutes == 0 -> stringResource(R.string.duration_hours, hours)
        else -> stringResource(R.string.duration_hours_minutes, hours, minutes)
    }
}