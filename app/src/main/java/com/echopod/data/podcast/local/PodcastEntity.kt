package com.echopod.data.podcast.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 表 `podcasts`：一个节目（RSS 的 `<channel>`）。字段和 domain [com.echopod.domain.podcast.model.Podcast] 一一对应，
 * 只有 `episodeCount` 不存，由 [PodcastDao.observeSubscribed] 查询时统计。
 *
 * @param lastUpdatedAt 最新一集的发布时间，epoch 毫秒。
 */
@Entity(
    tableName = "podcasts",
    indices = [Index(value = ["feedUrl"], unique = true)]
)
data class PodcastEntity(
    @PrimaryKey val id: String,
    val feedUrl: String,
    val title: String,
    val author: String,
    val description: String,
    val artworkUrl: String?,
    val category: String?,
    val lastUpdatedAt: Long,
    val isSubscribed: Boolean,
    val hasNewEpisodes: Boolean,
)