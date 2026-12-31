package com.echopod.data.podcast.chapters

import com.echopod.domain.podcast.model.Chapter
import com.echopod.domain.podcast.repository.ChapterRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** 内存里的章节，只给单测和外壳 UI 测试用（测试宿主不经过 Hilt）。改 [chapters] 模拟章节后到、变空。 */
class FakeChapterRepository(chapters: Map<String, List<Chapter>> = emptyMap()) : ChapterRepository {

    val chapters = MutableStateFlow(chapters)

    override fun observeChapters(episodeId: String): Flow<List<Chapter>> =
        chapters.map { it[episodeId].orEmpty() }
}
