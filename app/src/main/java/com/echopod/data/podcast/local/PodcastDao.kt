package com.echopod.data.podcast.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * 节目 + 统计（`COUNT` 子查询得到，不存列）。
 *
 * @param unplayedCount 未听数：[PodcastEntity.lastViewedAt] 之后发布、没听完的单集。
 */
data class PodcastWithEpisodeCount(
    @Embedded val podcast: PodcastEntity,
    val episodeCount: Int,
    val unplayedCount: Int = 0,
)

@Dao
interface PodcastDao {
    /** 所有已订阅的节目，带单集数和未听数；节目、单集或进度变化时重新发射。 */
    @Query(
        """
        SELECT p.*, $EPISODE_COUNT, $UNPLAYED_COUNT
        FROM podcasts p
        WHERE p.isSubscribed = 1
        """,
    )
    fun observeSubscribed(): Flow<List<PodcastWithEpisodeCount>>

    /** 一个已订阅的节目，统计规则同 [observeSubscribed]；不存在或已取消订阅时发射 null。 */
    @Query(
        """
        SELECT p.*, $EPISODE_COUNT, $UNPLAYED_COUNT
        FROM podcasts p
        WHERE p.id = :id AND p.isSubscribed = 1
        """,
    )
    fun observeSubscribedById(id: String): Flow<PodcastWithEpisodeCount?>

    @Query("SELECT * FROM podcasts WHERE id = :id")
    suspend fun getById(id: String): PodcastEntity?

    /**
     * 插入或更新。用 `@Upsert` 而不是 `@Insert(onConflict = REPLACE)`：
     * REPLACE 会先删除旧行，触发外键级联，把这个节目的单集和进度一起删掉。
     */
    @Upsert
    suspend fun upsert(podcast: PodcastEntity)

    @Query("UPDATE podcasts SET isSubscribed = :subscribed WHERE id = :id")
    suspend fun setSubscribed(id: String, subscribed: Boolean)

    @Query("UPDATE podcasts SET lastRefreshFailed = :failed WHERE id = :id")
    suspend fun setRefreshFailed(id: String, failed: Boolean)

    /** 打开节目详情，记录查看时间（epoch 毫秒）,清除更新圆点 */
    @Query("UPDATE podcasts SET lastViewedAt = :viewedAt, hasNewEpisodes = 0 WHERE id = :id")
    suspend fun markViewed(id: String, viewedAt: Long)

    companion object {
        const val EPISODE_COUNT =
            "(SELECT COUNT(*) FROM episodes e WHERE e.podcastId = p.id) AS episodeCount"

        /** 设计决定 1：发布时间晚于上次查看、并且没有听完。没有进度记录时 `pp.isCompleted` 为 NULL。 */
        const val UNPLAYED_COUNT = """(SELECT COUNT(*) FROM episodes e
            LEFT JOIN playback_progress pp ON pp.episodeId = e.id
            WHERE e.podcastId = p.id AND e.publishedAt > p.lastViewedAt
                AND (pp.isCompleted IS NULL OR pp.isCompleted = 0)) AS unplayedCount"""
    }
}
