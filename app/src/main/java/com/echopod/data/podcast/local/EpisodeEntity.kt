package com.echopod.data.podcast.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 表 `episodes`：一期单集（RSS 的 `<item>`）。删除节目时级联删除它的单集。
 *
 * `(podcastId, publishedAt)` 索引同时服务两种查询：按节目取单集（第 4 周节目详情）、按发布时间排序（首页最新更新）。
 *
 * @param publishedAt 发布时间，epoch 毫秒。
 */
@Entity(
    tableName = "episodes",
    foreignKeys = [
        ForeignKey(
            entity = PodcastEntity::class,
            parentColumns = ["id"],
            childColumns = ["podcastId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["podcastId", "publishedAt"])],
)
data class EpisodeEntity(
    @PrimaryKey val id: String,
    val podcastId: String,
    val title: String,
    val summary: String,
    val publishedAt: Long,
    val durationMs: Long,
    val audioUrl: String,
    val number: Int?,
    val sizeBytes: Long?,
)