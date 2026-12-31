package com.echopod.data.podcast.chapters

import com.echopod.domain.podcast.model.Chapter
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Podcasting 2.0 的章节文件，只取用得到的字段。 */
@Serializable
private data class ChaptersDto(val chapters: List<ChapterDto> = emptyList())

/** @param toc 为 false 时不进目录，多半是广告或只换一张图。 */
@Serializable
private data class ChapterDto(
    val startTime: Double = -1.0,
    val title: String? = null,
    val toc: Boolean? = null,
)

private val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}

/** 解析 `podcast:chapters` 指向的 JSON。不是章节文件（例如 404 页面）、内容不完整时返回空列表。 */
internal fun parseChaptersJson(text: String): List<Chapter> {
    val dto = try {
        json.decodeFromString<ChaptersDto>(text)
    } catch (_: SerializationException) {
        return emptyList()
    }
    return dto.chapters
        .filter { it.toc != false && it.startTime >= 0 && !it.title.isNullOrBlank() }
        .map { Chapter((it.startTime * 1000).toLong(), it.title.orEmpty().trim()) }
        .sortedBy { it.startMs }
        .distinctBy { it.startMs }
}