package com.echopod.data.podcast.local

import com.echopod.data.playback.local.PlaybackProgressEntity
import com.echopod.data.podcast.withHttps
import com.echopod.domain.playback.model.PlaybackProgress
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.EpisodeNotes
import com.echopod.domain.podcast.model.Podcast
import java.time.Instant

fun PodcastWithEpisodeCount.toDomain(): Podcast = podcast.toDomain(episodeCount, unplayedCount)

/** 封面地址读出时改成 https，数据库里已有的旧地址不用刷新也能用。 */
fun PodcastEntity.toDomain(episodeCount: Int = 0, unplayedCount: Int = 0): Podcast = Podcast(
    id = id,
    feedUrl = feedUrl,
    title = title,
    author = author,
    description = description,
    artworkUrl = artworkUrl?.withHttps(),
    category = category,
    episodeCount = episodeCount,
    lastUpdatedAt = Instant.ofEpochMilli(lastUpdatedAt),
    isSubscribed = isSubscribed,
    hasNewEpisodes = hasNewEpisodes,
    unplayedCount = unplayedCount,
    isRefreshFailed = lastRefreshFailed,
)

fun Podcast.toEntity(lastViewedAt: Long = 0): PodcastEntity = PodcastEntity(
    id = id,
    feedUrl = feedUrl,
    title = title,
    author = author,
    description = description,
    artworkUrl = artworkUrl,
    category = category,
    lastUpdatedAt = lastUpdatedAt.toEpochMilli(),
    isSubscribed = isSubscribed,
    hasNewEpisodes = hasNewEpisodes,
    lastViewedAt = lastViewedAt,
    lastRefreshFailed = isRefreshFailed,

    )

fun EpisodeWithProgress.toDomain(): Episode = episode.toDomain(progress?.toDomain())

/** 音频地址读出时改成 https，数据库里已有的旧地址不用刷新也能播放。 */
fun EpisodeEntity.toDomain(progress: PlaybackProgress? = null): Episode = Episode(
    id = id,
    podcastId = podcastId,
    title = title,
    publishedAt = Instant.ofEpochMilli(publishedAt),
    durationMs = durationMs,
    audioUrl = audioUrl.withHttps(),
    summary = summary,
    number = number,
    sizeBytes = sizeBytes,
    progress = progress,
)

/** 不写进度：进度单独存在 `playback_progress` 表，由播放流程写入。 */
fun Episode.toEntity(): EpisodeEntity = EpisodeEntity(
    id = id,
    podcastId = podcastId,
    title = title,
    summary = summary,
    publishedAt = publishedAt.toEpochMilli(),
    durationMs = durationMs,
    audioUrl = audioUrl,
    number = number,
    sizeBytes = sizeBytes,
)

fun PlaybackProgressEntity.toDomain(): PlaybackProgress = PlaybackProgress(
    episodeId = episodeId,
    positionMs = positionMs,
    isCompleted = isCompleted,
    lastPlayedAt = Instant.ofEpochMilli(lastPlayedAt),
)

fun PlaybackProgress.toEntity(): PlaybackProgressEntity {
    return PlaybackProgressEntity(
        episodeId = episodeId,
        positionMs = positionMs,
        isCompleted = isCompleted,
        lastPlayedAt = lastPlayedAt.toEpochMilli(),
    )
}


fun EpisodeNotesEntity.toDomain(): EpisodeNotes {
    return EpisodeNotes(
        episodeId = episodeId,
        showNotesHtml = showNotesHtml,
        chaptersUrl = chaptersUrl
    )
}

fun EpisodeNotes.toEntity(): EpisodeNotesEntity {
    return EpisodeNotesEntity(
        episodeId = episodeId,
        showNotesHtml = showNotesHtml,
        chaptersUrl = chaptersUrl
    )
}