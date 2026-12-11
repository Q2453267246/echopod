package com.echopod.data.podcast.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 表 `podcasts`：一个节目（RSS 的 `<channel>`）。字段和 domain [com.echopod.domain.podcast.model.Podcast] 一一对应，
 * 只有 `episodeCount` 不存，由 [PodcastDao.observeSubscribed] 查询时统计。
 *
 * @param lastUpdatedAt 最新一集的发布时间，epoch 毫秒。
 * @param lastViewedAt 上次打开节目详情（或订阅）的时间，epoch 毫秒；之后发布、没听完的单集算"未听"。版本 2 新增。
 * @param lastRefreshFailed 最近一次刷新失败（订阅页"刷新失败 · 显示缓存"）；下次刷新成功时清除。版本 2 新增。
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
    @ColumnInfo(defaultValue = "0") val lastViewedAt: Long = 0,
    @ColumnInfo(defaultValue = "0") val lastRefreshFailed: Boolean = false
)