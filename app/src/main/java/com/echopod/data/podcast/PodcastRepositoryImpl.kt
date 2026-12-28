package com.echopod.data.podcast

import androidx.room.withTransaction
import com.echopod.core.common.result.DataResult
import com.echopod.data.local.EchoPodDatabase
import com.echopod.data.playback.local.PlaybackProgressDao
import com.echopod.data.podcast.local.EpisodeDao
import com.echopod.data.podcast.local.EpisodeNotesDao
import com.echopod.data.podcast.local.EpisodeWithProgress
import com.echopod.data.podcast.local.PodcastDao
import com.echopod.data.podcast.local.PodcastEntity
import com.echopod.data.podcast.local.PodcastWithEpisodeCount
import com.echopod.data.podcast.local.toDomain
import com.echopod.data.podcast.local.toEntity
import com.echopod.data.podcast.remote.FeedRemoteDataSource
import com.echopod.data.podcast.remote.toParsedFeed
import com.echopod.domain.playback.model.PlaybackProgress
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.EpisodeNotes
import com.echopod.domain.podcast.model.EpisodeWithPodcast
import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.model.Podcast
import com.echopod.domain.podcast.repository.EpisodeRepository
import com.echopod.domain.podcast.repository.PodcastRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PodcastRepositoryImpl @Inject constructor(
    private val dataBase: EchoPodDatabase,
    private val podcastDao: PodcastDao,
    private val episodeDao: EpisodeDao,
    private val notesDao: EpisodeNotesDao,
    private val progressDao: PlaybackProgressDao,
    private val remote: FeedRemoteDataSource,
    private val clock: Clock
) : PodcastRepository, EpisodeRepository {

    override fun observeSubscriptions(): Flow<List<Podcast>> {
        return podcastDao.observeSubscribed().map { list ->
            list.map(PodcastWithEpisodeCount::toDomain)
        }
    }

    override fun observePodcast(podcastId: String): Flow<Podcast?> {
        return podcastDao.observeSubscribedById(podcastId).map { it?.toDomain() }
    }

    override fun observeLatestEpisodes(limit: Int): Flow<List<Episode>> {
        return episodeDao.observeLatest(limit)
            .map { list -> list.map(EpisodeWithProgress::toDomain) }
    }

    override fun observeRecentlyPlayed(limit: Int): Flow<List<Episode>> {
        return episodeDao.observeRecentlyPlayed(limit)
            .map { list -> list.map(EpisodeWithProgress::toDomain) }
    }

    override fun observeEpisodes(podcastId: String): Flow<List<Episode>> {
        return episodeDao.observeByPodcast(podcastId).map { list ->
            list.map(EpisodeWithProgress::toDomain)
        }
    }

    override fun observeEpisode(episodeId: String): Flow<EpisodeWithPodcast?> {
        return episodeDao.observeWithProgress(episodeId).map { it?.withPodcast() }
    }

    override fun observeNotes(episodeId: String): Flow<EpisodeNotes?> {
        return notesDao.observe(episodeId).map { it?.toDomain() }
    }

    override suspend fun getEpisode(episodeId: String): EpisodeWithPodcast? {
        return episodeDao.getWithProgress(episodeId)?.withPodcast()
    }

    /** 补上所属节目；用 `getById`，不要求节目仍在订阅。 */
    private suspend fun EpisodeWithProgress.withPodcast(): EpisodeWithPodcast? {
        val podcast = podcastDao.getById(episode.podcastId) ?: return null
        return EpisodeWithPodcast(toDomain(), podcast.toDomain())
    }

    override suspend fun saveProgress(progress: PlaybackProgress) {
        progressDao.upsert(progress.toEntity())
    }

    override suspend fun fetchFeed(feedUrl: String): DataResult<FeedPreview> {
        return when (val result = remote.fetch(feedUrl)) {
            is DataResult.Failure -> result
            is DataResult.Success -> {
                val parsed = result.data.toParsedFeed(feedUrl)
                val existing = podcastDao.getById(parsed.podcast.id)
                DataResult.Success(
                    FeedPreview(
                        podcast = parsed.podcast,
                        episodes = parsed.episodes,
                        isAlreadySubscribed = existing?.isSubscribed == true,
                        notes = parsed.notes,
                    )
                )
            }
        }
    }

    override suspend fun subscribe(preview: FeedPreview) {
        upsertFeed(
            preview.podcast.copy(isSubscribed = true).toEntity(lastViewedAt = clock.millis()),
            preview.episodes,
            preview.notes,
        )
    }

    override suspend fun refresh(podcastId: String): DataResult<Int> {
        val existing = podcastDao.getById(podcastId) ?: return DataResult.Success(0)
        return when (val result = remote.fetch(existing.feedUrl)) {
            is DataResult.Failure -> {
                podcastDao.setRefreshFailed(podcastId, true)
                result
            }

            is DataResult.Success -> {
                val parsed = result.data.toParsedFeed(existing.feedUrl)
                val knownIds = episodeDao.getIds(podcastId).toHashSet()
                val newCount = parsed.episodes.count { it.id !in knownIds }
                val podcast = parsed.podcast.toEntity().copy(
                    isSubscribed = existing.isSubscribed,
                    hasNewEpisodes = existing.hasNewEpisodes || newCount > 0,
                    lastViewedAt = existing.lastViewedAt,
                    lastRefreshFailed = false,
                )
                upsertFeed(podcast, parsed.episodes, parsed.notes)
                DataResult.Success(newCount)
            }
        }
    }

    override suspend fun markViewed(podcastId: String, at: Instant) {
        podcastDao.markViewed(podcastId, at.toEpochMilli())
    }

    override suspend fun unsubscribe(podcastId: String) {
        podcastDao.setSubscribed(podcastId, false)
    }

    /**
     * 在一个事务里写节目、单集和 Show Notes（后写，外键指向单集）：首页的 `Flow` 只在事务提交后发射一次，不会看到"有节目没单集"的中间状态。
     * 第 4 周刷新订阅时复用。
     */
    private suspend fun upsertFeed(podcastEntity: PodcastEntity, episodes: List<Episode>, notes: List<EpisodeNotes>) {
        dataBase.withTransaction {
            podcastDao.upsert(podcastEntity)
            episodeDao.upsertAll(episodes.map(Episode::toEntity))
            notesDao.upsertAll(notes.map(EpisodeNotes::toEntity))
        }
    }

}