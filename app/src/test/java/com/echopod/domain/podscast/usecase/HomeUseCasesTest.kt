package com.echopod.domain.podscast.usecase

import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.domain.playback.model.PlaybackProgress
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.Podcast
import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
import com.echopod.domain.podcast.usecase.ObserveLatestEpisodesUseCase
import com.echopod.domain.podcast.usecase.ObserveSubscriptionsUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant

/** 首页三个 UseCase 的规则单测：用 Fake 仓库 + 每个测试自己的小数据，不依赖样本数据。 */
class HomeUseCasesTest {

    private val now = Instant.parse("2026-11-24T02:00:00Z")

    @Test
    fun subscriptions_newestFirst_andOnlySubscribed() = runTest {
        val repo = FakePodcastRepository(
            podcasts = listOf(
                podcast("old", updatedDaysAgo = 9),
                podcast("new", updatedDaysAgo = 1),
                podcast("gone", updatedDaysAgo = 0, subscribed = false),
                podcast("mid", updatedDaysAgo = 3),
            ),
            episodes = emptyList(),
        )

        val ids = ObserveSubscriptionsUseCase(repo)().first().map { it.id }

        assertEquals(listOf("new", "mid", "old"), ids)
    }

    @Test
    fun latestEpisodes_newestFirst_withPodcast_andLimit() = runTest {
        val repo = FakePodcastRepository(
            podcasts = listOf(podcast("a"), podcast("b")),
            episodes = listOf(
                episode("a-1", "a", publishedDaysAgo = 5),
                episode("b-1", "b", publishedDaysAgo = 1),
                episode("a-2", "a", publishedDaysAgo = 2),
            ),
        )

        val latest = ObserveLatestEpisodesUseCase(repo, repo)(limit = 2).first()

        assertEquals(listOf("b-1", "a-2"), latest.map { it.episode.id })
        assertEquals(listOf("b", "a"), latest.map { it.podcast.id })
    }

    @Test
    fun latestEpisodes_skipUnsubscribedPodcasts() = runTest {
        val repo = FakePodcastRepository(
            podcasts = listOf(podcast("a"), podcast("gone", subscribed = false)),
            episodes = listOf(
                episode("a-1", "a", publishedDaysAgo = 3),
                episode("gone-1", "gone", publishedDaysAgo = 1),
            ),
        )

        val latest = ObserveLatestEpisodesUseCase(repo, repo)().first()

        assertEquals(listOf("a-1"), latest.map { it.episode.id })
    }

    @Test
    fun continueListening_picksMostRecentUnfinished() = runTest {
        val repo = FakePodcastRepository(
            podcasts = listOf(podcast("a"), podcast("b")),
            episodes = listOf(
                episode("a-1", "a", playedHoursAgo = 5, positionMs = 60_000),
                episode("b-1", "b", playedHoursAgo = 1, positionMs = 60_000, completed = true),
                episode("b-2", "b", playedHoursAgo = 2, positionMs = 60_000),
                episode("a-2", "a", playedHoursAgo = 0, positionMs = 0),
            ),
        )

        val result = ObserveContinueListeningUseCase(repo, repo)().first()

        // b-1 已听完、a-2 还没开始听，都跳过；剩下的里 b-2 最近听过
        assertEquals("b-2", result?.episode?.id)
        assertEquals("b", result?.podcast?.id)
    }

    @Test
    fun continueListening_skipsUnsubscribedPodcast() = runTest {
        val repo = FakePodcastRepository(
            podcasts = listOf(podcast("a"), podcast("gone", subscribed = false)),
            episodes = listOf(
                episode("gone-1", "gone", playedHoursAgo = 1, positionMs = 60_000),
                episode("a-1", "a", playedHoursAgo = 3, positionMs = 60_000),
            ),
        )

        assertEquals("a-1", ObserveContinueListeningUseCase(repo, repo)().first()?.episode?.id)
    }

    @Test
    fun continueListening_nullWhenNothingInProgress() = runTest {
        val repo = FakePodcastRepository(
            podcasts = listOf(podcast("a")),
            episodes = listOf(
                episode("a-1", "a"),
                episode("a-2", "a", playedHoursAgo = 1, positionMs = 60_000, completed = true),
            ),
        )

        assertNull(ObserveContinueListeningUseCase(repo, repo)().first())
    }

    private fun podcast(id: String, updatedDaysAgo: Long = 0, subscribed: Boolean = true) = Podcast(
        id = id,
        feedUrl = "https://example.com/$id.xml",
        title = id,
        author = "author",
        lastUpdatedAt = now - Duration.ofDays(updatedDaysAgo),
        isSubscribed = subscribed,
    )

    private fun episode(
        id: String,
        podcastId: String,
        publishedDaysAgo: Long = 0,
        playedHoursAgo: Long? = null,
        positionMs: Long = 0,
        completed: Boolean = false,
    ) = Episode(
        id = id,
        podcastId = podcastId,
        title = id,
        publishedAt = now - Duration.ofDays(publishedDaysAgo),
        durationMs = 3_600_000,
        audioUrl = "https://example.com/$id.mp3",
        progress = playedHoursAgo?.let {
            PlaybackProgress(id, positionMs, completed, now - Duration.ofHours(it))
        },
    )
}