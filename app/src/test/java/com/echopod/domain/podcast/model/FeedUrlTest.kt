package com.echopod.domain.podcast.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedUrlTest {

    @Test
    fun normalizes_commonInputs() {
        val cases = mapOf(
            "https://example.com/feed.xml" to "https://example.com/feed.xml",
            "  https://example.com/feed.xml\n" to "https://example.com/feed.xml",
            "http://example.com/feed.xml" to "https://example.com/feed.xml",
            "HTTPS://Example.com/Feed.xml" to "https://Example.com/Feed.xml",
            "example.com/feed.xml" to "https://example.com/feed.xml",
            "example.com:8080/feed" to "https://example.com:8080/feed",
            "feed://example.com/feed.xml" to "https://example.com/feed.xml",
            "feed:https://example.com/feed.xml" to "https://example.com/feed.xml",
            "itpc://example.com/feed.xml" to "https://example.com/feed.xml",
            "podcast://example.com/feed.xml" to "https://example.com/feed.xml",
            "https://example.com/feed?format=rss&id=1" to "https://example.com/feed?format=rss&id=1",
        )
        cases.forEach { (input, expected) -> assertEquals("输入：$input", expected, FeedUrl.normalize(input)) }
    }

    @Test
    fun rejects_nonUrls() {
        listOf(
            "", "   ", "城市漫游者", "https://", "https://localhost/feed", "example com/feed",
            "ftp://example.com/feed.xml", "mailto:someone@example.com", "javascript:alert(1)",
        ).forEach { assertNull("输入：$it", FeedUrl.normalize(it)) }
    }
}
