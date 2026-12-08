package com.echopod.data.podcast.remote.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.kxml2.io.KXmlParser
import java.time.Instant

class RssParserTest {

    // JVM 单测里没有 android.util.Xml，用 kxml2（Android 内置的也是 kxml）
    private val parser = RssParser { KXmlParser() }

    private fun parse(name: String): RssFeed =
        javaClass.getResourceAsStream("/rss/$name")!!.use(parser::parse)

    @Test
    fun chineseIndie_channel() {
        val feed = parse("chinese_indie.xml")

        assertEquals("城市漫游者", feed.title)
        assertEquals("阿岚", feed.author)
        assertEquals("每两周一次，带你走进一座城市的街巷。", feed.description)
        assertEquals("https://citywalker.example.com/cover.jpg", feed.artworkUrl)
        // 取第一个顶层分类，不取嵌套的子分类
        assertEquals("Society & Culture", feed.category)
    }

    @Test
    fun chineseIndie_items() {
        val items = parse("chinese_indie.xml").items

        assertEquals(3, items.size)
        val first = items.first()
        assertEquals("citywalker-58", first.guid)
        assertEquals("第 58 期：东京下町散步指南", first.title)
        assertEquals(Instant.parse("2026-12-07T12:00:00Z"), first.publishedAt)
        assertEquals((1 * 3600 + 2 * 60 + 3) * 1000L, first.durationMs)
        assertEquals(58, first.number)
        assertEquals(62_914_560L, first.enclosureLength)
        assertEquals("从谷中走到根津，聊聊下町的日常。\n本期时间轴见 Show Notes。", first.summary)
        assertEquals("<p>00:00 开场</p><p>05:12 谷中银座</p><p>31:40 根津神社</p>", first.showNotesHtml)
        // 没有 content:encoded 时 Show Notes 用 description 原文
        assertEquals("京都的咖啡馆比想象中多。", items[1].showNotesHtml)
    }

    @Test
    fun hostedEnglish_prefersItunesFields() {
        val feed = parse("hosted_english.xml")

        assertEquals("Code & Coffee", feed.title)
        assertEquals("Alex & Lin", feed.author)
        assertEquals("Weekly chats about Android development, Kotlin and indie apps.", feed.description)
        assertEquals("https://img.example.com/code-coffee-3000.png", feed.artworkUrl)

        val (first, second) = feed.items
        assertEquals("Stability, skipping and remember.", first.summary)
        assertEquals(3_125_000L, first.durationMs)
        assertEquals("https://media.example.com/code-coffee/142.mp3?source=feed", first.enclosureUrl)
        // 没有 itunes:summary 时用 description；length="0" 视为未知
        assertEquals("Foreground services, notifications and MediaSession.", second.summary)
        assertNull(second.enclosureLength)
        assertEquals(2_999_000L, second.durationMs)
    }

    @Test
    fun podcasting20_chaptersAndLenientDates() {
        val items = parse("podcasting20_chapters.xml").items

        assertEquals("https://microcosmos.example.com/ep/20/chapters.json", items[0].chaptersUrl)
        // 星期写错也照样解析
        assertEquals(Instant.parse("2026-12-02T11:30:00Z"), items[0].publishedAt)
        assertEquals(38 * 60 * 1000L + 10_000, items[0].durationMs)
        assertEquals(Instant.parse("2026-11-18T01:00:00Z"), items[1].publishedAt)
        assertNull(items[1].chaptersUrl)
    }

    @Test
    fun edgeCases_fallBackToDefaults() {
        val feed = parse("edge_cases.xml")

        assertEquals("木子", feed.author)
        assertEquals("讲讲旧东西背后的故事 & 人。", feed.description)
        assertNull(feed.artworkUrl)
        assertNull(feed.category)
        assertEquals(5, feed.items.size)

        val noGuid = feed.items[0]
        assertNull(noGuid.guid)
        assertEquals(Instant.parse("2026-12-03T14:05:00Z"), noGuid.publishedAt)
        assertEquals(0L, noGuid.durationMs)

        assertNull(feed.items[1].enclosureUrl)
        assertEquals(0L, feed.items[2].durationMs)
        assertEquals(Instant.parse("2026-12-01T02:00:00Z"), feed.items[2].publishedAt)
        assertNull(feed.items[4].publishedAt)
        assertNull(feed.items[4].number)
    }

    @Test(expected = RssParseException::class)
    fun htmlPage_throws() {
        parse("not_a_feed.html")
    }

    @Test(expected = RssParseException::class)
    fun rssWithoutChannel_throws() {
        parser.parse("<rss version=\"2.0\"><foo/></rss>".byteInputStream())
    }

    @Test(expected = RssParseException::class)
    fun brokenXml_throws() {
        parser.parse("<rss><channel><title>未闭合".byteInputStream())
    }
}