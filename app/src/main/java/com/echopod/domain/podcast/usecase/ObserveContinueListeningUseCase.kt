package com.echopod.domain.podcast.usecase

import com.echopod.domain.podcast.model.EpisodeWithPodcast
import com.echopod.domain.podcast.respository.EpisodeRepository
import com.echopod.domain.podcast.respository.PodcastRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

/**
 * 首页"继续收听"：最近收听、还没听完的一集；没有时为 null（首页隐藏卡片）。
 *
 * 规则：有进度、`positionMs > 0`、未听完、所属节目仍在订阅中；取最近收听的一条。
 */
class ObserveContinueListeningUseCase @Inject constructor(
    private val podcasts: PodcastRepository,
    private val episodes: EpisodeRepository,
) {
    operator fun invoke(): Flow<EpisodeWithPodcast?> =
        combine(
            podcasts.observeSubscriptions(),
            episodes.observeRecentlyPlayed(RECENT_LIMIT),
        ) { subscribed, recent ->
            val byId = subscribed.associateBy { it.id }
            recent
                .asSequence()
                .filter { episode ->
                    val progress = episode.progress
                    progress != null && !progress.isCompleted && progress.positionMs > 0
                }
                .sortedByDescending { it.progress!!.lastPlayedAt }
                .firstNotNullOfOrNull { episode ->
                    byId[episode.podcastId]?.let { EpisodeWithPodcast(episode, it) }
                }
        }

    private companion object {
        /** 只看最近 10 条收听记录：更早的未听完单集不再算"继续收听"。 */
        const val RECENT_LIMIT = 10
    }
}