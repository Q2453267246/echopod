package com.echopod.data.podcast.chapters

import com.echopod.data.podcast.remote.rss.htmlToPlainText
import com.echopod.domain.podcast.model.Chapter

/** "4:32"、"75:30"、"1:02:03"，全角冒号也算。三个分组：时、分、秒。 */
private const val TIME = """(?:(\d{1,2})[:：])?(\d{1,3})[:：]([0-5]\d)(?!\d)"""

/** 时间段的后半截，如"00:00 - 04:32 开场"里的"- 04:32"：只用开始时间，这里跳过。 */
private const val RANGE_END = """(?:\s*[-–—~～至]\s*(?:\d{1,2}[:：])?\d{1,3}[:：][0-5]\d(?!\d))?"""

/** "00:00 开场"、"[1:02:03] - 标题"、"（12:08）标题"。 */
private val LEADING =
    Regex("""^[\s•·*\-–—]*[(\[（【]?\s*$TIME$RANGE_END\s*[)\]）】]?\s*[-–—|:：]?\s*(\S.*)$""")

/** "开场 00:00"、"开场（12:08）"。 */
private val TRAILING =
    Regex("""^[\s•·*\-–—]*(\S.*?)\s*[-–—|]?\s*[(\[（【]?\s*(?<![\d:：])$TIME\s*[)\]）】]?\s*$""")

/**
 * 从 Show Notes 里找章节：一行里时间在最前或最后，其余文字是标题。
 *
 * 正文里也会有时间（"每周一 10:30 更新"），所以全部满足才算章节：至少两行、时间递增、小于单集时长。
 *
 * @param durationMs 单集时长；未知（0）时不检查上限。
 */
internal fun parseTimestampChapters(html: String, durationMs: Long): List<Chapter> {
    val chapters = htmlToPlainText(html).lineSequence()
        .mapNotNull(::parseLine)
        .filter { durationMs <= 0 || it.startMs < durationMs }
        .toList()
    val isAscending = chapters.zipWithNext().all { (a, b) -> a.startMs < b.startMs }
    return if (chapters.size >= 2 && isAscending) chapters else emptyList()
}

private fun parseLine(line: String): Chapter? {
    LEADING.matchEntire(line)?.let { match ->
        val (hours, minutes, seconds, title) = match.destructured
        return Chapter(toMs(hours, minutes, seconds), title.trim())
    }
    TRAILING.matchEntire(line)?.let { match ->
        val (title, hours, minutes, seconds) = match.destructured
        return Chapter(toMs(hours, minutes, seconds), title.trim())
    }
    return null
}

private fun toMs(hours: String, minutes: String, seconds: String): Long =
    ((hours.toLongOrNull() ?: 0L) * 3600 + minutes.toLong() * 60 + seconds.toLong()) * 1000