package com.echopod.domain.podcast.usecase

import com.echopod.domain.podcast.model.EpisodeNotes
import com.echopod.domain.podcast.repository.EpisodeRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveEpisodeNotesUseCase @Inject constructor(
    private val repository: EpisodeRepository
) {

    operator fun invoke(episodeId: String): Flow<EpisodeNotes?> = repository.observeNotes(episodeId)

}