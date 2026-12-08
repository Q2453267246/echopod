package com.echopod.data.podcast.remote.rss

import org.junit.Assert.assertEquals
import org.junit.Test

class HtmlTextTest {

    @Test
    fun stripsTags_decodesEntities_keepsParagraphs() {
        assertEquals(
            "第一段 & 加粗\n第二段 <原样>\n中文“引号”",
            htmlToPlainText("<p>第一段 &amp; <b>加粗</b></p><p>第二段&nbsp;&lt;原样&gt;</p><br/>中文&#8220;引号&#x201D;"),
        )
        assertEquals("&lt; 不被解两次", htmlToPlainText("&amp;lt; 不被解两次"))
        assertEquals("纯文本", htmlToPlainText("  纯文本  "))
    }
}
