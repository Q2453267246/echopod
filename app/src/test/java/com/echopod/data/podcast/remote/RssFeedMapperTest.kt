package com.echopod.data.podcast.remote

import com.echopod.data.podcast.remote.rss.RssFeed
import com.echopod.data.podcast.remote.rss.RssParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.kxml2.io.KXmlParser
import java.time.Instant

class RssFeedMapperTest {

    private val parser = RssParser { KXmlParser() }

    private fun parse(name: String): RssFeed =
        javaClass.getResourceAsStream("/rss/$name")!!.use(parser::parse)

    @Test
    fun ids_areStable_andScopedByPodcast() {
        val feed = parse("chinese_indie.xml")

        val a = feed.toParsedFeed("https://citywalker.example.com/feed.xml")
        val again = feed.toParsedFeed("https://citywalker.example.com/feed.xml")
        val otherUrl = feed.toParsedFeed("https://mirror.example.com/feed.xml")

        assertEquals(a.podcast.id, again.podcast.id)
        assertEquals(a.episodes.map { it.id }, again.episodes.map { it.id })
        assertEquals(32, a.podcast.id.length)
        // 同样的 guid 在不同节目下是不同的单集 id
        assertNotEquals(a.episodes.first().id, otherUrl.episodes.first().id)
        assertEquals(a.podcast.id, a.episodes.first().podcastId)
    }

    @Test
    fun episodes_skipNoEnclosure_dedupe_sortNewestFirst() {
        val parsed = parse("edge_cases.xml").toParsedFeed("https://oldthings.example.com/feed.xml")

        // 5 个 item：1 个没有音频、1 个 guid 重复 → 3 集
        assertEquals(
            listOf("没有 guid 的一集", "重复 guid · 第一条", "日期写成了中文"),
            parsed.episodes.map { it.title },
        )
        // 日期无法解析 → EPOCH，排在最后
        assertEquals(Instant.EPOCH, parsed.episodes.last().publishedAt)
    }

    @Test
    fun podcast_summaryFields() {
        val parsed = parse("chinese_indie.xml").toParsedFeed("https://citywalker.example.com/feed.xml")

        with(parsed.podcast) {
            assertEquals("城市漫游者", title)
            assertEquals(3, episodeCount)
            assertEquals(Instant.parse("2026-12-07T12:00:00Z"), lastUpdatedAt)
            assertEquals("https://citywalker.example.com/feed.xml", feedUrl)
            assertFalse(isSubscribed)
        }
    }

    @Test
    fun httpAddresses_becomeHttps_withoutChangingEpisodeId() {
        val feedUrl = "https://oldthings.example.com/feed.xml"
        val feed = parse("edge_cases.xml")
        val item = feed.items.first { it.enclosureUrl != null }
            .copy(guid = null, enclosureUrl = "http://cdn.example.com/1.mp3")

        val parsed = feed.copy(artworkUrl = "http://cdn.example.com/cover.jpg", items = listOf(item))
            .toParsedFeed(feedUrl)

        assertEquals("https://cdn.example.com/cover.jpg", parsed.podcast.artworkUrl)
        assertEquals("https://cdn.example.com/1.mp3", parsed.episodes.single().audioUrl)
        // 没有 guid 时 id 由原始地址算出，和升级前存下的单集是同一个
        assertEquals(
            FeedIds.episodeId(FeedIds.podcastId(feedUrl), "http://cdn.example.com/1.mp3"),
            parsed.episodes.single().id,
        )
    }
}
