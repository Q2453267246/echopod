package com.echopod.domain.playback.usecase

import com.echopod.domain.playback.model.PlayingContext
import com.echopod.domain.playback.repository.PlaybackRepository
import com.echopod.domain.podcast.repository.EpisodeRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * 正在播放的单集详情和前后两期（见 [PlayingContext]）；没有在播时为 null。
 *
 * 只在换集时重新查询（正在播放的位置每秒都变，不能每秒查一次库）；去掉单集上的进度再去重，
 * 播放中每 10 秒写一次进度时不会重新发射。
 */
class ObservePlayingContextUseCase @Inject constructor(
    private val playback: PlaybackRepository,
    private val episodes: EpisodeRepository,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<PlayingContext?> =
        playback.nowPlaying
            .map { it?.let { nowPlaying -> nowPlaying.podcastId to nowPlaying.episodeId } }
            .distinctUntilChanged()
            .flatMapLatest { ids ->
                if (ids == null) return@flatMapLatest flowOf(null)
                val (podcastId, episodeId) = ids
                episodes.observeEpisodes(podcastId).map { list ->
                    val oldestFirst = list.sortedBy { it.publishedAt }
                    val index = oldestFirst.indexOfFirst { it.id == episodeId }
                    if (index < 0) return@map null
                    PlayingContext(
                        episode = oldestFirst[index].copy(progress = null),
                        previousEpisodeId = oldestFirst.getOrNull(index - 1)?.id,
                        nextEpisodeId = oldestFirst.getOrNull(index + 1)?.id,
                    )
                }
            }
            .distinctUntilChanged()
}