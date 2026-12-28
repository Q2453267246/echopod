package com.echopod.presentation.feature.episode

/** 连同内容一起删掉的标签。 */
private val DROP_WITH_CONTENT = Regex("(?is)<(script|style|iframe|video|audio|svg)\\b[^>]*>.*?</\\1\\s*>")

/** 只删标签、保留里面文字的标签。 */
private val DROP_TAG = Regex("(?i)</?(img|font|iframe|input|button|source)\\b[^>]*>")

/** 会改颜色、对齐的属性：作者按白底写的黑字，在深色主题下看不见。 */
private val STYLE_ATTR = Regex("(?i)\\s(style|color|bgcolor|align|class)\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+)")
private val TAG = Regex("<[a-zA-Z/][^>]*>")
private val BARE_URL = Regex("https?://[^\\s<>\"'，。；、（）【】]+")

/** 渲染前的清理：去掉图片、脚本和颜色样式；纯文本的 Show Notes 补上换行和链接。 */
internal fun prepareShowNotesHtml(raw: String): String {
    if (!TAG.containsMatchIn(raw)) {
        return raw.trim()
            .replace("<", "&lt;")
            .replace(BARE_URL) { "<a href=\"${it.value}\">${it.value}</a>" }
            .replace("\r\n", "\n")
            .replace("\n", "<br>")
    }
    return TAG.replace(raw.replace(DROP_WITH_CONTENT, "").replace(DROP_TAG, "")) { it.value.replace(STYLE_ATTR, "") }
}

/** feed 内容不可信：只把网页和邮件链接交给系统，`intent:`、`file:`、`javascript:` 一律不打开。 */
internal fun isOpenableLink(url: String): Boolean =
    listOf("https://", "http://", "mailto:").any { url.startsWith(it, ignoreCase = true) }
