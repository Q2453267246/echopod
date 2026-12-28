package com.echopod.data.podcast

import com.echopod.core.common.result.DataError
import com.echopod.core.common.result.DataResult
import com.echopod.domain.playback.model.PlaybackProgress
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.EpisodeNotes
import com.echopod.domain.podcast.model.EpisodeWithPodcast
import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.model.Podcast
import com.echopod.domain.podcast.repository.EpisodeRepository
import com.echopod.domain.podcast.repository.PodcastRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 内存里的节目与单集，同时实现 [PodcastRepository] 和 [EpisodeRepository]，供首页开发使用。
 *
 */
@Singleton
class FakePodcastRepository(
    podcasts: List<Podcast>,
    episodes: List<Episode>,
    notes: List<EpisodeNotes> = emptyList(),
) : PodcastRepository, EpisodeRepository {

    constructor(library: SampleLibrary) : this(library.podcasts, library.episodes)

    @Inject
    constructor() : this(SampleLibrary(Instant.now()))

    private val podcastState = MutableStateFlow(podcasts)
    private val episodeState = MutableStateFlow(episodes)
    private val notesState = MutableStateFlow(notes.associateBy { it.episodeId })

    override fun observeSubscriptions(): Flow<List<Podcast>> =
        podcastState.map { list -> list.filter { it.isSubscribed } }

    override fun observePodcast(podcastId: String): Flow<Podcast?> {
        return podcastState.map { list -> list.find { it.id == podcastId && it.isSubscribed } }
    }

    override suspend fun fetchFeed(feedUrl: String): DataResult<FeedPreview> {
        val podcast =
            podcastState.value.find { it.feedUrl == feedUrl } ?: return DataResult.Failure(
                DataError.NotAFeed
            )
        return DataResult.Success(
            FeedPreview(
                podcast = podcast,
                episodes = episodeState.value.filter { it.podcastId == podcast.id },
                isAlreadySubscribed = podcast.isSubscribed
            )
        )
    }

    override suspend fun subscribe(preview: FeedPreview) {
        val podcast = preview.podcast.copy(isSubscribed = true)
        podcastState.update { list -> list.filterNot { it.id == podcast.id } + podcast }
        episodeState.update { list ->
            val known = list.mapTo(HashSet()) { it.id }
            list + preview.episodes.filterNot { it.id in known }
        }
        notesState.update { it + preview.notes.associateBy(EpisodeNotes::episodeId) }
    }

    /** 不联网：总是成功、没有新单集。需要失败或新单集的测试用自己的假仓库。 */
    override suspend fun refresh(podcastId: String): DataResult<Int> = DataResult.Success(0)
    override suspend fun markViewed(podcastId: String, at: Instant) {
        podcastState.update { list ->
            list.map {
                if (it.id == podcastId) it.copy(
                    hasNewEpisodes = false,
                    unplayedCount = 0
                ) else it
            }
        }
    }

    override suspend fun unsubscribe(podcastId: String) {
        podcastState.update { list -> list.map { if (it.id == podcastId) it.copy(isSubscribed = false) else it } }
    }

    override fun observeLatestEpisodes(limit: Int): Flow<List<Episode>> =
        combine(podcastState, episodeState) { podcasts, episodes ->
            val subscribedIds = podcasts.filter { it.isSubscribed }.mapTo(HashSet()) { it.id }
            episodes
                .filter { it.podcastId in subscribedIds }
                .sortedByDescending { it.publishedAt }
                .take(limit)
        }

    override fun observeRecentlyPlayed(limit: Int): Flow<List<Episode>> =
        episodeState.map { episodes ->
            episodes
                .filter { it.progress != null }
                .sortedByDescending { it.progress!!.lastPlayedAt }
                .take(limit)
        }

    override fun observeEpisodes(podcastId: String): Flow<List<Episode>> =
        episodeState.map { episodes ->
            episodes.filter { it.podcastId == podcastId }.sortedByDescending { it.publishedAt }
        }

    override fun observeEpisode(episodeId: String): Flow<EpisodeWithPodcast?> =
        combine(podcastState, episodeState) { podcasts, episodes ->
            val episode = episodes.find { it.id == episodeId } ?: return@combine null
            podcasts.find { it.id == episode.podcastId }?.let { EpisodeWithPodcast(episode, it) }
        }

    override fun observeNotes(episodeId: String): Flow<EpisodeNotes?> = notesState.map { it[episodeId] }

    override suspend fun getEpisode(episodeId: String): EpisodeWithPodcast? {
        val episode = episodeState.value.find { it.id == episodeId } ?: return null
        val podcast = podcastState.value.find { it.id == episode.podcastId } ?: return null
        return EpisodeWithPodcast(episode = episode, podcast = podcast)
    }

    override suspend fun saveProgress(progress: PlaybackProgress) {
        episodeState.update { list ->
            list.map { if (it.id == progress.episodeId) it.copy(progress = progress) else it }
        }
    }

}
