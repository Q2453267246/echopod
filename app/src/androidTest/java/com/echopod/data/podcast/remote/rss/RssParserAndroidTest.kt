package com.echopod.data.podcast.remote.rss

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * App 里 [RssParser] 用 `android.util.Xml` 创建解析器，JVM 单测用的是 kxml2。
 * 这里在设备上确认 Android 自带的解析器同样处理命名空间、CDATA 和截断。
 */
@RunWith(AndroidJUnit4::class)
class RssParserAndroidTest {

    private val parser = RssParser()

    @Test
    fun platformParser_handlesNamespacesAndCdata() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd"
                 xmlns:podcast="https://podcastindex.org/namespace/1.0">
              <channel>
                <title><![CDATA[城市漫游者]]></title>
                <itunes:author>阿岚</itunes:author>
                <itunes:image href="https://example.com/cover.jpg"/>
                <item>
                  <title>第 58 期</title>
                  <guid>58</guid>
                  <enclosure url="https://example.com/58.m4a" length="100" type="audio/x-m4a"/>
                  <itunes:duration>1:02:03</itunes:duration>
                  <podcast:chapters url="https://example.com/58.json" type="application/json+chapters"/>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val feed = parser.parse(xml.byteInputStream())

        assertEquals("城市漫游者", feed.title)
        assertEquals("阿岚", feed.author)
        assertEquals("https://example.com/cover.jpg", feed.artworkUrl)
        val item = feed.items.single()
        assertEquals(3_723_000L, item.durationMs)
        assertEquals("https://example.com/58.json", item.chaptersUrl)
    }

    @Test(expected = RssParseException::class)
    fun platformParser_truncatedXml_throws() {
        parser.parse("<rss><channel><title>未闭合".byteInputStream())
    }
}
