package com.echopod.data.podcast.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** 节目 + 单集数（`COUNT` 子查询得到，不存列）。 */
data class PodcastWithEpisodeCount(
    @Embedded val podcast: PodcastEntity,
    val episodeCount: Int,
)

@Dao
interface PodcastDao {
    /** 所有已订阅的节目，带单集数；节目或单集变化时重新发射。 */
    @Query(
        """
        SELECT p.*, (SELECT COUNT(*) FROM episodes e WHERE e.podcastId = p.id) AS episodeCount
        FROM podcasts p
        WHERE p.isSubscribed = 1
        """,
    )
    fun observeSubscribed(): Flow<List<PodcastWithEpisodeCount>>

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

}