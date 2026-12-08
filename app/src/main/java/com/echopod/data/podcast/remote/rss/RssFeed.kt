package com.echopod.data.podcast.remote.rss

import java.time.Instant

/**
 * RSS 解析结果，只在 data 层使用；由 [com.echopod.data.podcast.remote.toParsedFeed] 转成 domain 模型。
 *
 * 字段取值规则（回退顺序）见 [RssParser]。缺失的文本字段是空字符串，缺失的可选字段是 null。
 */
data class RssFeed(
    /** 节目名称，来自 `<channel><title>`；缺失时为空字符串。 */
    val title: String,
    /** 节目作者，优先使用 `itunes:author`，其次使用 `itunes:owner` 中的 `itunes:name`；均缺失时为空字符串。 */
    val author: String,
    /** 节目简介的纯文本，优先使用 `itunes:summary`，其次使用 `description`；均缺失时为空字符串。 */
    val description: String,
    /** 节目封面地址，优先使用 `itunes:image` 的 `href`，其次使用 `<image><url>`；均缺失时为 null。 */
    val artworkUrl: String?,
    /** 节目分类，来自首个 `itunes:category` 的 `text` 属性；缺失时为 null。 */
    val category: String?,
    /** 按 RSS 原始顺序保存的单集列表；没有 `<item>` 时为空列表。 */
    val items: List<RssItem>,)

/**
 * 一个 `<item>`。
 */
data class RssItem(
    /** 单集标识，来自 `guid`；缺失或为空时为 null。 */
    val guid: String?,
    /** 单集标题，来自 `title`；缺失时为空字符串。 */
    val title: String,
    /** 单集发布时间，来自 `pubDate`；缺失或解析失败时为 null。 */
    val publishedAt: Instant?,
    /** 单集时长，单位为毫秒，来自 `itunes:duration`；缺失或无法解析时为 0。 */
    val durationMs: Long,
    /** 音频地址，来自 `enclosure` 的 `url`；缺失时为 null，此时单集无法播放，映射时跳过。 */
    val enclosureUrl: String?,
    /** 音频文件大小，单位为字节，来自 `enclosure` 的 `length`；缺失、无法解析或非正数时为 null。 */
    val enclosureLength: Long?,
    /** 单集期数，来自 `itunes:episode`；缺失或无法解析为整数时为 null。 */
    val number: Int?,
    /** 单集摘要的纯文本，优先使用 `itunes:summary`，其次使用 `description`；均缺失时为空字符串。 */
    val summary: String,
    /** 单集详情的 HTML 原文，优先使用 `content:encoded`，其次使用 `description`；均为空时为 null，供阶段 6 使用。 */
    val showNotesHtml: String?,
    /** 章节文件地址，来自 `podcast:chapters` 的 `url`；缺失时为 null，供阶段 6 使用。 */
    val chaptersUrl: String?,
)

/**
 * 输入不是 RSS（HTML 页面、Atom、XML 格式错误等）。
 *
 * @param message 描述解析失败原因的错误信息。
 * @param cause 导致解析失败的原始异常；没有底层异常时为 null。
 */
class RssParseException(message: String, cause: Throwable? = null) : Exception(message, cause)
