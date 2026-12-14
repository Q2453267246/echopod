package com.echopod.domain.podcast.usecase

import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.data.podcast.SampleLibrary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/**
 * 节目详情的四个 UseCase，各一个测试。样本里"代码与咖啡"有 4 集：
 * #142（新单集，没听过）、#141（听到一半）、#140、#139（已听完）。
 */
class PodcastDetailUseCasesTest {

    private val now = Instant.parse("2026-11-24T02:00:00Z")
    private val repo = FakePodcastRepository(SampleLibrary(now))

    @Test
    fun observePodcast_unsubscribedOrUnknown_emitsNull() = runTest {
        val observe = ObservePodcastUseCase(repo)

        assertEquals("代码与咖啡", observe("coffee-code").first()?.title)
        assertNull(observe("no-such-podcast").first())
    }

    @Test
    fun observeEpisodes_onlyThisPodcast_newestFirst() = runTest {
        val episodes = ObserveEpisodesUseCase(repo)("coffee-code").first()

        assertEquals(listOf(142, 141, 140, 139), episodes.map { it.number })
    }

    @Test
    fun markViewed_returnsNewEpisodes_thenClearsDot() = runTest {
        val markViewed = MarkPodcastViewedUseCase(repo, repo, Clock.fixed(now, ZoneOffset.UTC))

        val newIds = markViewed("coffee-code")

        assertEquals(setOf("coffee-code-142"), newIds)
        val podcast = repo.observePodcast("coffee-code").first()!!
        assertFalse(podcast.hasNewEpisodes)
        assertEquals(0, podcast.unplayedCount)
        // 第二次打开：已经没有新单集
        assertTrue(markViewed("coffee-code").isEmpty())
    }

    @Test
    fun unsubscribe_removesFromSubscriptions_keepsEpisodes() = runTest {
        UnsubscribeUseCase(repo)("coffee-code")

        assertTrue(repo.observeSubscriptions().first().none { it.id == "coffee-code" })
        assertEquals(4, repo.observeEpisodes("coffee-code").first().size)
    }
}
