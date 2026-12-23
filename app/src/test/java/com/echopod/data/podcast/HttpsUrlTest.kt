package com.echopod.data.podcast

import org.junit.Assert.assertEquals
import org.junit.Test

class HttpsUrlTest {

    @Test
    fun http_becomesHttps_keepingTheRest() {
        assertEquals("https://a.com/1.mp3?from=http://b.com", "http://a.com/1.mp3?from=http://b.com".withHttps())
        assertEquals("https://a.com/1.mp3", "HTTP://a.com/1.mp3".withHttps())
    }

    @Test
    fun otherAddresses_areUnchanged() {
        listOf("https://a.com/1.mp3", "file:///sdcard/1.mp3", "").forEach { assertEquals(it, it.withHttps()) }
    }
}
