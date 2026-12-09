package com.echopod.data.podcast

import androidx.room.withTransaction
import com.echopod.core.common.result.DataResult
import com.echopod.data.local.EchoPodDatabase
import com.echopod.data.podcast.local.EpisodeDao
import com.echopod.data.podcast.local.EpisodeWithProgress
import com.echopod.data.podcast.local.PodcastDao
import com.echopod.data.podcast.local.PodcastWithEpisodeCount
import com.echopod.data.podcast.local.toDomain
import com.echopod.data.podcast.local.toEntity
import com.echopod.data.podcast.remote.FeedRemoteDataSource
import com.echopod.data.podcast.remote.toParsedFeed
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.model.Podcast
import com.echopod.domain.podcast.repository.EpisodeRepository
import com.echopod.domain.podcast.repository.PodcastRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PodcastRepositoryImpl @Inject constructor(
    private val dataBase: EchoPodDatabase,
    private val podcastDao: PodcastDao,
    private val episodeDao: EpisodeDao,
    private val remote: FeedRemoteDataSource
) : PodcastRepository, EpisodeRepository {

    override fun observeSubscriptions(): Flow<List<Podcast>> {
        return podcastDao.observeSubscribed().map { list ->
            list.map(PodcastWithEpisodeCount::toDomain)
        }
    }

    override fun observeLatestEpisodes(limit: Int): Flow<List<Episode>> {
        return episodeDao.observeLatest(limit).map { list -> list.map(EpisodeWithProgress::toDomain) }
    }

    override fun observeRecentlyPlayed(limit: Int): Flow<List<Episode>> {
        return episodeDao.observeRecentlyPlayed(limit).map { list -> list.map(EpisodeWithProgress::toDomain) }
    }

    override suspend fun fetchFeed(feedUrl: String): DataResult<FeedPreview> {
        return when(val result = remote.fetch(feedUrl)) {
            is DataResult.Failure -> result
            is DataResult.Success -> {
                val parsed = result.data.toParsedFeed(feedUrl)
                val existing = podcastDao.getById(parsed.podcast.id)
                DataResult.Success(
                    FeedPreview(
                        podcast = parsed.podcast,
                        episodes = parsed.episodes,
                        isAlreadySubscribed = existing?.isSubscribed == true
                    )
                )
            }
        }
    }

    override suspend fun subscribe(preview: FeedPreview) {
        upsertFeed(preview.podcast.copy(isSubscribed = true), preview.episodes)
    }

    /**
     * 在一个事务里写节目和单集：首页的 `Flow` 只在事务提交后发射一次，不会看到"有节目没单集"的中间状态。
     * 第 4 周刷新订阅时复用。
     */
    private suspend fun upsertFeed(podcast: Podcast,episodes:List<Episode>) {
        dataBase.withTransaction {
            podcastDao.upsert(podcast.toEntity())
            episodeDao.upsertAll(episodes.map(Episode::toEntity))
        }
    }

}