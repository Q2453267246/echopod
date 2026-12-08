package com.echopod.data.podcast.remote.rss

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject

/**
 * 用 [XmlPullParser] 流式解析播客 RSS。
 *
 * 容错原则：只有"根元素不是 `<rss>` / 没有 `<channel>` / XML 本身损坏"才抛 [RssParseException]；
 * 单个字段缺失或格式不对时取默认值，不影响其他字段。
 *
 * | 字段 | 取值顺序 |
 * |---|---|
 * | 节目封面 | `itunes:image@href` → `image/url` |
 * | 节目简介 | `itunes:summary` → `description`（去 HTML 标签） |
 * | 作者 | `itunes:author` → `itunes:owner/itunes:name` → 空 |
 * | 分类 | 第一个 `itunes:category@text` |
 * | 单集简介 | `itunes:summary` → `description`（去 HTML 标签） |
 * | Show Notes | `content:encoded` → `description`（保留 HTML） |
 *
 * @param newParser 创建解析器。App 里用 `android.util.Xml`；JVM 单测里传 kxml2 的 `KXmlParser`。
 */
class RssParser(private val newParser: () -> XmlPullParser) {

    @Inject
    constructor() : this(Xml::newPullParser)

    /** 编码由 XML 声明决定（默认 UTF-8）。 */
    fun parse(input: InputStream): RssFeed = try {
        val parser = newParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setInput(input, null)
        }
        parser.nextTag()
        if (parser.name != "rss" || parser.namespace.isNotEmpty()) {
            throw RssParseException("根元素是 <${parser.name}>，不是 <rss>")
        }
        readRss(parser)
    } catch (e: XmlPullParserException) {
        throw RssParseException("XML 格式错误", e)
    } catch (e: IOException) {
        throw RssParseException("读取失败", e)
    }

    private fun readRss(parser: XmlPullParser): RssFeed {
        var feed: RssFeed? = null
        parser.forEachChild {
            if (parser.isTag(NS_NONE, "channel") && feed == null) feed = readChannel(parser) else parser.skip()
        }
        return feed ?: throw RssParseException("缺少 <channel>")
    }

    private fun readChannel(parser: XmlPullParser): RssFeed {
        var title = ""
        var itunesAuthor = ""
        var ownerName = ""
        var itunesSummary = ""
        var description = ""
        var itunesImage: String? = null
        var imageUrl: String? = null
        var category: String? = null
        val items = mutableListOf<RssItem>()

        parser.forEachChild {
            when {
                parser.isTag(NS_NONE, "title") -> title = parser.readText()
                parser.isTag(NS_NONE, "description") -> description = parser.readText()
                parser.isTag(NS_NONE, "image") -> imageUrl = readImageUrl(parser)
                parser.isTag(NS_NONE, "item") -> items += readItem(parser)
                parser.isTag(NS_ITUNES, "author") -> itunesAuthor = parser.readText()
                parser.isTag(NS_ITUNES, "summary") -> itunesSummary = parser.readText()
                parser.isTag(NS_ITUNES, "owner") -> ownerName = readOwnerName(parser)
                parser.isTag(NS_ITUNES, "image") -> {
                    itunesImage = parser.attr("href")
                    parser.skip()
                }
                parser.isTag(NS_ITUNES, "category") -> {
                    if (category == null) category = parser.attr("text")
                    parser.skip()
                }
                else -> parser.skip()
            }
        }

        return RssFeed(
            title = title,
            author = itunesAuthor.ifEmpty { ownerName },
            description = htmlToPlainText(itunesSummary.ifEmpty { description }),
            artworkUrl = itunesImage ?: imageUrl,
            category = category,
            items = items,
        )
    }

    private fun readItem(parser: XmlPullParser): RssItem {
        var guid: String? = null
        var title = ""
        var pubDate = ""
        var duration = ""
        var enclosureUrl: String? = null
        var enclosureLength: Long? = null
        var episode = ""
        var itunesSummary = ""
        var description = ""
        var contentEncoded = ""
        var chaptersUrl: String? = null

        parser.forEachChild {
            when {
                parser.isTag(NS_NONE, "guid") -> guid = parser.readText().ifEmpty { null }
                parser.isTag(NS_NONE, "title") -> title = parser.readText()
                parser.isTag(NS_NONE, "pubDate") -> pubDate = parser.readText()
                parser.isTag(NS_NONE, "description") -> description = parser.readText()
                parser.isTag(NS_NONE, "enclosure") -> {
                    enclosureUrl = parser.attr("url")
                    enclosureLength = parser.attr("length")?.toLongOrNull()?.takeIf { it > 0 }
                    parser.skip()
                }
                parser.isTag(NS_ITUNES, "duration") -> duration = parser.readText()
                parser.isTag(NS_ITUNES, "episode") -> episode = parser.readText()
                parser.isTag(NS_ITUNES, "summary") -> itunesSummary = parser.readText()
                parser.isTag(NS_CONTENT, "encoded") -> contentEncoded = parser.readText()
                parser.isTag(NS_PODCAST, "chapters") -> {
                    chaptersUrl = parser.attr("url")
                    parser.skip()
                }
                else -> parser.skip()
            }
        }

        return RssItem(
            guid = guid,
            title = title,
            publishedAt = RssDateParser.parse(pubDate),
            durationMs = ItunesDurationParser.parseMillis(duration),
            enclosureUrl = enclosureUrl,
            enclosureLength = enclosureLength,
            number = episode.toIntOrNull(),
            summary = htmlToPlainText(itunesSummary.ifEmpty { description }),
            showNotesHtml = contentEncoded.ifEmpty { description }.ifEmpty { null },
            chaptersUrl = chaptersUrl,
        )
    }

    /** `<image><url>…</url></image>` */
    private fun readImageUrl(parser: XmlPullParser): String? {
        var url: String? = null
        parser.forEachChild {
            if (parser.isTag(NS_NONE, "url")) url = parser.readText().ifEmpty { null } else parser.skip()
        }
        return url
    }

    /** `<itunes:owner><itunes:name>…</itunes:name></itunes:owner>` */
    private fun readOwnerName(parser: XmlPullParser): String {
        var name = ""
        parser.forEachChild {
            if (parser.isTag(NS_ITUNES, "name")) name = parser.readText() else parser.skip()
        }
        return name
    }

    private companion object {
        const val NS_NONE = ""
        const val NS_ITUNES = "http://www.itunes.com/dtds/podcast-1.0.dtd"
        const val NS_CONTENT = "http://purl.org/rss/1.0/modules/content/"
        const val NS_PODCAST = "https://podcastindex.org/namespace/1.0"
    }
}

// ---- XmlPullParser 小工具：调用时解析器都停在某个 START_TAG 上 ----

private fun XmlPullParser.isTag(namespace: String, name: String): Boolean =
    this.namespace == namespace && this.name == name

/** 属性值，去掉首尾空白；没有或为空时返回 null。 */
private fun XmlPullParser.attr(name: String): String? =
    getAttributeValue(null, name)?.trim()?.ifEmpty { null }

/** 依次停在当前元素的每个直接子元素上调用 [block]；[block] 必须把这个子元素读完（readText / skip / forEachChild）。 */
private inline fun XmlPullParser.forEachChild(block: () -> Unit) {
    val depth = depth
    while (true) {
        when (next()) {
            XmlPullParser.START_TAG -> block()
            XmlPullParser.END_TAG -> if (this.depth == depth) return
            XmlPullParser.END_DOCUMENT -> throw truncated()
        }
    }
}

/** 读当前元素的文本（CDATA 一并读出），读到它的结束标签为止；子元素里的文本忽略。 */
private fun XmlPullParser.readText(): String {
    val depth = depth
    val text = StringBuilder()
    while (true) {
        when (next()) {
            XmlPullParser.TEXT -> if (this.depth == depth) text.append(this.text)
            XmlPullParser.END_TAG -> if (this.depth == depth) return text.toString().trim()
            XmlPullParser.END_DOCUMENT -> throw truncated()
        }
    }
}

/** 跳过当前元素（含所有子元素）。 */
private fun XmlPullParser.skip() {
    val depth = depth
    while (true) {
        when (next()) {
            XmlPullParser.END_TAG -> if (this.depth == depth) return
            XmlPullParser.END_DOCUMENT -> throw truncated()
        }
    }
}

/** 元素还没闭合就到了文档结尾：下载被截断。kxml 在这种情况下不报错，需要自己判断。 */
private fun truncated() = RssParseException("XML 不完整")