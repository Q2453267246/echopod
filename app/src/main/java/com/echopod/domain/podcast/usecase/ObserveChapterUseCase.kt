package com.echopod.domain.podcast.usecase

import com.echopod.domain.podcast.model.Chapter
import com.echopod.domain.podcast.repository.ChapterRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveChapterUseCase @Inject constructor(private val repository: ChapterRepository) {

    operator fun invoke(episodeId: String): Flow<List<Chapter>> =
        repository.observeChapters(episodeId)
}