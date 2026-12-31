package com.echopod.data.podcast.chapters

import com.echopod.di.IoDispatcher
import com.echopod.domain.podcast.model.Chapter
import com.echopod.domain.podcast.repository.ChapterRepository
import com.echopod.domain.podcast.repository.EpisodeRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 章节的两个来源：`podcast:chapters` 的 JSON 优先，没有时用 Show Notes 里的时间戳。
 *
 * 不存库（第 6 周计划决定 4）：下载过的 JSON 放内存，进程结束就没了，下次再取（OkHttp 有磁盘缓存）。
 */
@Singleton
class ChapterRepositoryImpl @Inject constructor(
    private val episodes: EpisodeRepository,
    private val remote: ChaptersRemoteDataSource,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ChapterRepository {

    /** 按文件地址缓存：feed 刷新后换了地址，会重新下载。 */
    private val downloaded = ConcurrentHashMap<String, List<Chapter>>()

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeChapters(episodeId: String): Flow<List<Chapter>> =
        combine(
            episodes.observeNotes(episodeId),
            episodes.observeEpisode(episodeId).map { it?.episode?.durationMs ?: 0L },
            ::Pair,
        )
            .distinctUntilChanged()     // 播放中每 10 秒写一次进度，单集会重新发射，章节不用重算
            .transformLatest { (notes, durationMs) ->
                val url = notes?.chaptersUrl
                val cached = url?.let(downloaded::get)
                if (cached != null) {
                    emit(cached)
                    return@transformLatest
                }
                emit(parseTimestampChapters(notes?.showNotesHtml.orEmpty(), durationMs))
                if (url == null) return@transformLatest
                val fromJson = remote.fetch(url)
                if (fromJson.isNotEmpty()) {
                    downloaded[url] = fromJson
                    emit(fromJson)
                }
            }
            .distinctUntilChanged()
            .flowOn(ioDispatcher)
}
