package com.echopod.domain.podcast.usecase

import com.echopod.domain.podcast.repository.EpisodeRepository
import com.echopod.domain.podcast.repository.PodcastRepository
import kotlinx.coroutines.flow.first
import java.time.Clock
import javax.inject.Inject


/**
 * 打开节目详情时调用：把"上次查看"记为现在、清除更新圆点（未听数随之归零）。
 *
 * 标记之前先算出哪些是"新单集"并返回：标记之后数据库里就分不出来了，
 * 节目详情要在这次浏览期间继续给它们显示圆点。
 *
 * 新单集 = 未听完的单集里，按发布时间最新的 [com.echopod.domain.podcast.model.Podcast.unplayedCount] 集。
 * 未听数的定义是"上次查看之后发布、没听完"，所以这正好是那几集，不需要把"上次查看时间"放进 domain。
 *
 * @return 新单集的 id；节目不存在时为空。
 */
class MarkPodcastViewedUseCase @Inject constructor(
    private val podcastRepository: PodcastRepository,
    private val episodeRepository: EpisodeRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(podcastId: String): Set<String> {
        val podcast = podcastRepository.observePodcast(podcastId).first() ?: return emptySet()
        val newIds = if (podcast.unplayedCount == 0) {
            emptySet()
        } else {
            episodeRepository.observeEpisodes(podcastId).first()
                .filter { it.progress?.isCompleted != true }
                .sortedByDescending { it.publishedAt }
                .take(podcast.unplayedCount)
                .mapTo(LinkedHashSet()) { it.id }
        }
        podcastRepository.markViewed(podcastId, clock.instant())
        return newIds
    }
}