package com.echopod.data.podcast.remote.rss

/**
 * 解析 `itunes:duration`，返回毫秒。支持：
 *
 * - 纯秒数：`3125`、`3125.6`（小数部分舍去）；
 * - `MM:SS`：`59:12`；
 * - `HH:MM:SS`：`1:02:03`、`01:02:03`。
 *
 * 空值或无法解析时返回 0（页面不显示时长）。
 */
object ItunesDurationParser {

    fun parseMillis(text: String): Long {
        val value = text.trim()
        if (value.isEmpty()) return 0
        val parts = value.split(':')
        if (parts.size > 3) return 0
        var seconds = 0L
        for ((index, part) in parts.withIndex()) {
            val isLast = index == parts.lastIndex
            val number = if (isLast) part.toDoubleOrNull()?.toLong() else part.toLongOrNull()
            if (number == null || number < 0) return 0
            seconds = seconds * 60 + number
        }
        return seconds * 1000
    }
}