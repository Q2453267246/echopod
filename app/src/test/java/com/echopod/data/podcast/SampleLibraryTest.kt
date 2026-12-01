package com.echopod.data.podcast

import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
import com.echopod.domain.podcast.usecase.ObserveLatestEpisodesUseCase
import com.echopod.domain.podcast.usecase.ObserveSubscriptionsUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant

/** 样本数据要和设计稿首页对得上：第 2 周的首页 UI 测试和预览都依赖它。 */
class SampleLibraryTest {

    private val repo = FakePodcastRepository(SampleLibrary(Instant.parse("2026-11-24T02:00:00Z")))

    @Test
    fun subscriptions_match_design() = runTest {
        val subscriptions = ObserveSubscriptionsUseCase(repo)().first()

        assertEquals(12, subscriptions.size)                               // "12 个节目"
        assertEquals(3, subscriptions.count { it.hasNewEpisodes })         // "3 个节目有更新"
        assertEquals("代码与咖啡", subscriptions.first().title)
    }

    @Test
    fun latestEpisodes_startWithDesignOrder() = runTest {
        val titles = ObserveLatestEpisodesUseCase(repo, repo)().first().take(3).map { it.episode.title }

        assertEquals(
            listOf("Compose 重组优化：我们踩过的五个坑", "第 88 期：凌晨三点的发布清单", "东京下町散步指南：从谷中到根津"),
            titles,
        )
    }

    @Test
    fun continueListening_isNightRadio87_with23MinutesLeft() = runTest {
        val item = ObserveContinueListeningUseCase(repo, repo)().first()!!
        val progress = item.episode.progress!!
        val remaining = Duration.ofMillis(item.episode.durationMs - progress.positionMs)

        assertEquals("夜航电台", item.podcast.title)
        assertEquals(87, item.episode.number)
        assertEquals(23, Math.round(remaining.seconds / 60.0).toInt())   // "剩余 23 分钟"
    }
}
