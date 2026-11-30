package com.echopod.core.designsystem.component

/**
 * 在 [text] 中查找 [keyword] 的所有出现位置（忽略大小写、不重叠），用于搜索结果高亮。
 *
 * 纯 Kotlin，可在 JVM 单测中验证；[PodcastListItem] 用它生成 `AnnotatedString`。
 * [keyword] 为空或只有空白时返回空列表。
 */
internal fun keywordRanges(text: String, keyword: String?): List<IntRange> {
    val key = keyword?.trim().orEmpty()
    if (key.isEmpty()) return emptyList()
    val ranges = mutableListOf<IntRange>()
    var start = text.indexOf(key, ignoreCase = true)
    while (start >= 0) {
        ranges += start until start + key.length
        start = text.indexOf(key, startIndex = start + key.length, ignoreCase = true)
    }
    return ranges
}