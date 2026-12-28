package com.echopod.presentation.feature.episode

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShowNotesHtmlTest {

    @Test
    fun html_dropsScriptsImagesAndColors_keepsStructureAndLinks() {
        val raw = """<p style="color:#000" class="a">正文 <b>重点</b></p><script>alert(1)</script>""" +
            """<img src="https://cdn.example.com/a.png"/><font color=black>旧标签</font>""" +
            """<a style='color:red' href="https://example.com/?a=1&amp;b=2">链接</a>"""

        assertEquals(
            """<p>正文 <b>重点</b></p>旧标签<a href="https://example.com/?a=1&amp;b=2">链接</a>""",
            prepareShowNotesHtml(raw),
        )
    }

    @Test
    fun plainText_getsLineBreaksAndLinks_onlyWebAndMailLinksOpen() {
        assertEquals(
            """00:00 开场<br>官网：<a href="https://example.com/a">https://example.com/a</a>。1 &lt; 2""",
            prepareShowNotesHtml("00:00 开场\r\n官网：https://example.com/a。1 < 2\n"),
        )

        listOf("https://example.com", "HTTP://example.com", "mailto:hi@example.com").forEach {
            assertTrue(it, isOpenableLink(it))
        }
        listOf("intent://scan#Intent;end", "file:///sdcard/a", "javascript:alert(1)", "/relative", "").forEach {
            assertFalse(it, isOpenableLink(it))
        }
    }
}
