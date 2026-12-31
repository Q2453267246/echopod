package com.echopod.domain.podcast.repository

import com.echopod.domain.podcast.model.Chapter
import kotlinx.coroutines.flow.Flow

interface ChapterRepository {
    /**
     * 一集的章节
     */
    fun observeChapters(episodeId: String): Flow<List<Chapter>>
}