package com.echopod.data.podcast.chapters

import com.echopod.domain.podcast.model.Chapter
import com.echopod.domain.podcast.model.indexAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChapterParsersTest {

    private val hour = 3_600_000L

    private fun ms(minutes: Int, seconds: Int) = (minutes * 60L + seconds) * 1000

    @Test
    fun timestamps_leading_inVariousFormats() {
        val html = """
            <p>本期聊聊：</p>
            <p>00:00 开场</p><p>[04:32] - 坑一</p>
            <ul><li>（12：08）坑二 &amp; 坑三</li><li><a href="#t">21:45</a> | 坑四</li></ul>
            33:10 - 40:00 坑五<br>1:02:03 片尾
        """.trimIndent()

        assertEquals(
            listOf(
                Chapter(0, "开场"),
                Chapter(ms(4, 32), "坑一"),
                Chapter(ms(12, 8), "坑二 & 坑三"),
                Chapter(ms(21, 45), "坑四"),
                Chapter(ms(33, 10), "坑五"),            // 时间段只取开始
                Chapter(hour + ms(2, 3), "片尾"),
            ),
            parseTimestampChapters(html, durationMs = 2 * hour),
        )
    }

    @Test
    fun timestamps_trailing_andMinutesOverSixty() {
        val text = "开场 00:00\n谷中银座（05:12）\n尾声 - 75:30"

        assertEquals(
            listOf(Chapter(0, "开场"), Chapter(ms(5, 12), "谷中银座"), Chapter(ms(75, 30), "尾声")),
            parseTimestampChapters(text, durationMs = 2 * hour),
        )
    }

    @Test
    fun timestamps_ordinaryTimesInText_areNotChapters() {
        fun parse(text: String) = parseTimestampChapters(text, durationMs = hour)

        assertEquals(emptyList<Chapter>(), parse("每周一 10:30 更新，周四 21:00 直播"))
        assertEquals(emptyList<Chapter>(), parse("直播时间 20:30"))              // 只有一行
        assertEquals(emptyList<Chapter>(), parse("20:30 开始\n10:15 结束"))      // 不是递增
        assertEquals(emptyList<Chapter>(), parse(""))
    }

    @Test
    fun timestamps_beyondDuration_areDropped_unknownDurationKeepsAll() {
        val text = "00:00 开场\n10:00 正题\n50:00 不属于这一集"

        assertEquals(listOf("开场", "正题"), parseTimestampChapters(text, ms(30, 0)).map { it.title })
        assertEquals(3, parseTimestampChapters(text, durationMs = 0).size)
        // 去掉超出的只剩一行：不算章节
        assertEquals(emptyList<Chapter>(), parseTimestampChapters(text, ms(5, 0)))
    }

    @Test
    fun json_sortsAndSkipsHidden_invalidContentIsEmpty() {
        val chapters = parseChaptersJson(
            """
            {"version":"1.2.0","chapters":[
              {"startTime":272.5,"title":" 坑一 ","img":"https://example.com/1.png"},
              {"startTime":0,"title":"开场"},
              {"startTime":100,"title":"广告","toc":false},
              {"startTime":300},
              {"title":"没有时间"}
            ]}
            """.trimIndent(),
        )

        assertEquals(listOf(Chapter(0, "开场"), Chapter(272_500, "坑一")), chapters)
        listOf("", "<!DOCTYPE html><html></html>", "[]", """{"chapters":[{"startTime":0,"ti""").forEach {
            assertEquals(it, emptyList<Chapter>(), parseChaptersJson(it))
        }
    }

    @Test
    fun indexAt_returnsLastStartedChapter_nullBeforeFirst() {
        val chapters = listOf(Chapter(1_000, "一"), Chapter(5_000, "二"))

        assertNull(chapters.indexAt(999))
        assertEquals(0, chapters.indexAt(1_000))
        assertEquals(0, chapters.indexAt(4_999))
        assertEquals(1, chapters.indexAt(60_000))
        assertNull(emptyList<Chapter>().indexAt(0))
    }
}
