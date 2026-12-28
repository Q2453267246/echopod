package com.echopod.data.podcast.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Query
import androidx.room.Upsert
import com.echopod.data.playback.local.PlaybackProgressEntity
import kotlinx.coroutines.flow.Flow

/** 单集 + 收听进度（`LEFT JOIN`，没听过时 [progress] 为 null）。 */
data class EpisodeWithProgress(
    @Embedded val episode: EpisodeEntity,
    @Embedded(prefix = "progress_") val progress: PlaybackProgressEntity?,
)

@Dao
interface EpisodeDao {
    /** 已订阅节目的单集，按发布时间从新到旧，最多 [limit] 条；带收听进度。 */
    @Query(
        """
        SELECT e.*, $PROGRESS_COLUMNS
        FROM episodes e
        INNER JOIN podcasts p ON p.id = e.podcastId
        LEFT JOIN playback_progress pp ON pp.episodeId = e.id
        WHERE p.isSubscribed = 1
        ORDER BY e.publishedAt DESC
        LIMIT :limit
        """,
    )
    fun observeLatest(limit: Int): Flow<List<EpisodeWithProgress>>

    /** 有收听记录的单集（含已听完、含已退订节目），按最近收听时间从新到旧，最多 [limit] 条。 */
    @Query(
        """
        SELECT e.*, $PROGRESS_COLUMNS
        FROM playback_progress pp
        INNER JOIN episodes e ON e.id = pp.episodeId
        ORDER BY pp.lastPlayedAt DESC
        LIMIT :limit
        """,
    )
    fun observeRecentlyPlayed(limit: Int): Flow<List<EpisodeWithProgress>>

    /** 某个节目已入库的单集 id；刷新时用来判断哪些是新单集。 */
    @Query("SELECT id FROM episodes WHERE podcastId = :podcastId")
    suspend fun getIds(podcastId: String): List<String>

    /** 某个节目的全部单集，按发布时间从新到旧；带收听进度。 */
    @Query(
        """
        SELECT e.*, $PROGRESS_COLUMNS
        FROM episodes e
        LEFT JOIN playback_progress pp ON pp.episodeId = e.id
        WHERE e.podcastId = :podcastId
        ORDER BY e.publishedAt DESC
        """,
    )
    fun observeByPodcast(podcastId: String): Flow<List<EpisodeWithProgress>>

    /** 一集（带收听进度），播放前取一次；不存在时为 null。 */
    @Query(
        "SELECT e.*,$PROGRESS_COLUMNS FROM episodes e LEFT JOIN playback_progress pp ON pp.episodeId == e.id WHERE e.id = :episodeId"
    )
    suspend fun getWithProgress(episodeId: String): EpisodeWithProgress?

    /** 一集（带收听进度），进度或单集变化时重新发射；不存在时为 null。 */
    @Query(
        "SELECT e.*,$PROGRESS_COLUMNS FROM episodes e LEFT JOIN playback_progress pp ON pp.episodeId == e.id WHERE e.id = :episodeId"
    )
    fun observeWithProgress(episodeId: String): Flow<EpisodeWithProgress?>

    /** 插入或更新；不会删除旧行，所以已有的收听进度保留（见 [PodcastDao.upsert] 的说明）。 */
    @Upsert
    suspend fun upsertAll(episodes: List<EpisodeEntity>)

    private companion object {
        /** 进度表的列加上 `progress_` 前缀，对应 [EpisodeWithProgress.progress] 的 `@Embedded(prefix)`。 */
        const val PROGRESS_COLUMNS =
            "pp.episodeId AS progress_episodeId, pp.positionMs AS progress_positionMs, " +
                    "pp.isCompleted AS progress_isCompleted, pp.lastPlayedAt AS progress_lastPlayedAt"
    }
}