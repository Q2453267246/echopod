package com.echopod.domain.podcast.repository

import com.echopod.domain.playback.model.PlaybackProgress
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.EpisodeNotes
import com.echopod.domain.podcast.model.EpisodeWithPodcast
import kotlinx.coroutines.flow.Flow

interface EpisodeRepository {
    /** 已订阅节目的单集，按发布时间从新到旧，最多 [limit] 条；带收听进度。 */
    fun observeLatestEpisodes(limit: Int): Flow<List<Episode>>

    /** 有收听记录的单集（含已听完），按最近收听时间从新到旧，最多 [limit] 条；带收听进度。 */
    fun observeRecentlyPlayed(limit: Int): Flow<List<Episode>>

    /** 一个节目的全部单集 */
    fun observeEpisodes(podcastId:String):Flow<List<Episode>>

    /** 一集和它所属的节目，随收听进度更新；不存在时为 null。不要求节目仍在订阅。 */
    fun observeEpisode(episodeId:String):Flow<EpisodeWithPodcast?>

    /** 一集的 Show Notes 和章节地址，不存在时为 null。 */
    fun observeNotes(episodeId:String): Flow<EpisodeNotes?>

    /**
     * 一集（带收听进度）和它所属的节目，播放前取一次；不存在时为 null。
     */
    suspend fun getEpisode(episodeId:String): EpisodeWithPodcast?

    /**
     * 写入或覆写一集的收听进度
     */
    suspend fun saveProgress(progress: PlaybackProgress)
}