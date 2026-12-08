package com.echopod.data.podcast.remote.rss

private val BLOCK_TAG = Regex("(?i)<\\s*(br|/p|/div|/li|/h[1-6])\\b[^>]*>")
private val ANY_TAG = Regex("<[^>]*>")
private val NUMERIC_ENTITY = Regex("&#(x?)([0-9a-fA-F]+);")
private val SPACES = Regex("[ \\t\\u00A0]+")
private val BLANK_LINES = Regex("\\s*\\n\\s*")

private val NAMED_ENTITIES = mapOf(
    "&nbsp;" to " ", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"", "&apos;" to "'", "&amp;" to "&",
)

/**
 * 把 RSS 简介里的 HTML 转成纯文本：块级标签换行，其余标签去掉，常见实体解码，空白合并。
 *
 * 不用 `android.text.Html`：它在 JVM 单测里不可用，而简介只需要粗略的纯文本（列表、详情里显示两三行）。
 */
internal fun htmlToPlainText(html: String): String {
    if ('<' !in html && '&' !in html) return html.trim()
    var text = html.replace(BLOCK_TAG, "\n").replace(ANY_TAG, "")
    text = NUMERIC_ENTITY.replace(text) { match ->
        val radix = if (match.groupValues[1].isEmpty()) 10 else 16
        match.groupValues[2].toIntOrNull(radix)?.let { String(Character.toChars(it)) } ?: match.value
    }
    // &amp; 最后解码，避免 "&amp;lt;" 被解成 "<"
    NAMED_ENTITIES.forEach { (entity, char) -> text = text.replace(entity, char) }
    return text.replace(SPACES, " ").replace(BLANK_LINES, "\n").trim()
}