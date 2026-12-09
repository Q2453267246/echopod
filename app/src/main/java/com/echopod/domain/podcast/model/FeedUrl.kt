package com.echopod.domain.podcast.model

import java.net.URI
import java.net.URISyntaxException

/** 把用户粘贴的地址整理成可以请求的 feed 地址。 */
object FeedUrl {

    /** 播客 App 常用的订阅协议，等同于 https。 */
    private val PODCAST_SCHEMES = listOf("feed://", "itpc://", "pcast://", "podcast://")

    /** 以"协议名:"开头（`mailto:`、`ftp://`、`javascript:`）；冒号后是数字的是端口（`example.com:8080`），不算。 */
    private val OTHER_SCHEME = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:(?!\\d)")

    /**
     * 规则：
     * - 去掉首尾空白；中间有空白的不是地址；
     * - `feed:https://…` → `https://…`；`feed://`、`itpc://`、`pcast://`、`podcast://` → `https://`；
     * - `http://` → `https://`（不开明文 HTTP，见第 3 周计划设计决定 7）；
     * - 没有协议的补 `https://`；
     * - 其他协议（`ftp:`、`mailto:`、`javascript:` 等）、没有主机名、主机名不含 `.` 的返回 null。
     *
     * 同一个节目的不同写法规范化后相同，所以节目 id（由地址生成）也相同。
     */
    fun normalize(input: String): String? {
        var url = input.trim()
        if (url.isEmpty() || url.any(Char::isWhitespace)) return null

        val lower = url.lowercase()
        url = when {
            lower.startsWith("feed:http://") || lower.startsWith("feed:https://") -> url.substringAfter(':')
            else -> PODCAST_SCHEMES.firstOrNull { lower.startsWith(it) }
                ?.let { "https://" + url.substring(it.length) }
                ?: url
        }
        url = when {
            url.lowercase().startsWith("https://") -> url
            url.lowercase().startsWith("http://") -> "https://" + url.substring("http://".length)
            OTHER_SCHEME.containsMatchIn(url) -> return null
            else -> "https://$url"
        }

        val host = try {
            URI(url).host
        } catch (e: URISyntaxException) {
            null
        }
        if (host.isNullOrEmpty() || '.' !in host) return null
        return "https://" + url.substring("https://".length)
    }
}