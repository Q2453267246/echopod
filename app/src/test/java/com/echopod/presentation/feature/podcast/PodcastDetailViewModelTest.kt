package com.echopod.presentation.feature.podcast

import androidx.lifecycle.SavedStateHandle
import com.echopod.core.common.time.RelativeTime
import com.echopod.data.playback.FakePlaybackRepository
import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.data.podcast.SampleLibrary
import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
import com.echopod.domain.podcast.model.EpisodeFilter
import com.echopod.domain.podcast.model.UpdateFrequency
import com.echopod.domain.podcast.usecase.MarkPodcastViewedUseCase
import com.echopod.domain.podcast.usecase.ObserveEpisodesUseCase
import com.echopod.domain.podcast.usecase.ObservePodcastUseCase
import com.echopod.domain.podcast.usecase.UnsubscribeUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/**
 * 节目详情 ViewModel：样本"代码与咖啡"（#142 新单集、#141 听到一半、#140、#139 已听完）+ 固定时钟。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PodcastDetailViewModelTest {

    private val now = Instant.parse("2026-11-24T02:00:00Z")
    private val clock = Clock.fixed(now, ZoneId.of("Asia/Shanghai"))
    private val repo = FakePodcastRepository(SampleLibrary(now))
    private val playback = FakePlaybackRepository(initial = null)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        podcastId: String = "coffee-code",
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
    ) = PodcastDetailViewModel(
        podcastId = podcastId,
        savedStateHandle = savedStateHandle,
        observePodcast = ObservePodcastUseCase(repo),
        observeEpisodes = ObserveEpisodesUseCase(repo),
        markPodcastViewed = MarkPodcastViewedUseCase(repo, repo, clock),
        unsubscribe = UnsubscribeUseCase(repo),
        clock = clock,
        observeNowPlaying = ObserveNowPlayingUseCase(playback),
    )

    private fun TestScope.collect(viewModel: PodcastDetailViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    @Test
    fun initialState_headerAndEpisodes_newDotKept_podcastMarkedViewed() = runTest {
        val viewModel = createViewModel()
        assertTrue(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.isNotFound)
        collect(viewModel)
        viewModel.markViewed()   // 宿主打开详情时调用

        val state = viewModel.uiState.value
        val header = state.header!!
        assertEquals("代码与咖啡", header.title)
        assertEquals("科技", header.category)
        assertEquals(142, header.episodeCount)
        assertEquals(UpdateFrequency.Weekly, header.updateFrequency)
        assertEquals("coffee-code-142", state.latestEpisodeId)

        val (e142, e141, _, e139) = state.episodes
        assertTrue(e142.isNew)
        assertEquals(RelativeTime.HoursAgo(2), e142.published)
        assertEquals(21, e141.remainingMinutes)
        assertFalse(e141.isNew)
        assertTrue(e139.isPlayed)
        // 已经记为"已查看"：首页的更新圆点会消失，但这次浏览里 #142 的圆点还在
        assertFalse(repo.observePodcast("coffee-code").first()!!.hasNewEpisodes)
    }

    @Test
    fun filterUnplayed_hidesPlayedEpisodes_latestUnchanged() = runTest {
        val viewModel = createViewModel()
        collect(viewModel)

        viewModel.onEvent(PodcastDetailEvent.FilterSelected(EpisodeFilter.Unplayed))

        val state = viewModel.uiState.value
        assertEquals(EpisodeFilter.Unplayed, state.filter)
        assertEquals(listOf("coffee-code-142", "coffee-code-141", "coffee-code-140"), state.episodes.map { it.episodeId })
        assertEquals("coffee-code-142", state.latestEpisodeId)
    }

    @Test
    fun playingEpisode_marksOnlyThatRow_clearedWhenPaused_listNotRebuiltByPosition() = runTest {
        val viewModel = createViewModel()
        collect(viewModel)
        fun playingIds() = viewModel.uiState.value.episodes.filter { it.isPlaying }.map { it.episodeId }
        assertTrue(playingIds().isEmpty())

        playback.play(repo.getEpisode("coffee-code-141")!!, 0)
        assertEquals(listOf("coffee-code-141"), playingIds())

        val before = viewModel.uiState.value
        playback.seekBy(30)                                       // 只有位置变：整页不重算
        assertSame(before, viewModel.uiState.value)

        playback.togglePlayPause()                                // 暂停：按钮变回播放
        assertTrue(playingIds().isEmpty())
    }

    @Test
    fun descriptionToggled_expandsAndCollapses() = runTest {
        val viewModel = createViewModel()
        collect(viewModel)

        viewModel.onEvent(PodcastDetailEvent.DescriptionToggled)
        assertTrue(viewModel.uiState.value.isDescriptionExpanded)

        viewModel.onEvent(PodcastDetailEvent.DescriptionToggled)
        assertFalse(viewModel.uiState.value.isDescriptionExpanded)
    }

    @Test
    fun unsubscribe_confirmFlow_closesWithoutShowingNotFound() = runTest {
        val viewModel = createViewModel()
        collect(viewModel)

        viewModel.onEvent(PodcastDetailEvent.SubscribedClicked)
        assertTrue(viewModel.uiState.value.isUnsubscribeDialogVisible)
        viewModel.onEvent(PodcastDetailEvent.UnsubscribeDismissed)
        assertFalse(viewModel.uiState.value.isUnsubscribeDialogVisible)
        assertTrue(repo.observeSubscriptions().first().any { it.id == "coffee-code" })

        viewModel.onEvent(PodcastDetailEvent.SubscribedClicked)
        viewModel.onEvent(PodcastDetailEvent.UnsubscribeConfirmed)

        val state = viewModel.uiState.value
        assertTrue(state.isClosed)
        assertFalse(state.isUnsubscribeDialogVisible)
        assertFalse(state.isNotFound)   // 关闭动画期间仍显示节目
        assertTrue(repo.observeSubscriptions().first().none { it.id == "coffee-code" })
    }

    @Test
    fun unknownPodcast_isNotFound() = runTest {
        val viewModel = createViewModel(podcastId = "no-such-podcast")
        collect(viewModel)

        val state = viewModel.uiState.value
        assertTrue(state.isNotFound)
        assertNull(state.latestEpisodeId)
    }

    @Test
    fun recreatedFromSavedState_restoresFilterAndDots_withoutMarkingAgain() = runTest {
        val savedState = SavedStateHandle(
            mapOf("filter" to EpisodeFilter.Unplayed, "newEpisodeIds" to arrayListOf("coffee-code-142")),
        )
        val viewModel = createViewModel(savedStateHandle = savedState)
        collect(viewModel)
        viewModel.markViewed()   // 重建后宿主会再调一次

        val state = viewModel.uiState.value
        assertEquals(EpisodeFilter.Unplayed, state.filter)
        assertTrue(state.episodes.first().isNew)
        // 新单集 id 已经在 SavedStateHandle 里，说明之前标记过，这次不再标记
        assertTrue(repo.observePodcast("coffee-code").first()!!.hasNewEpisodes)
    }

    @Test
    fun notMarkedViewed_untilHostAsks() = runTest {
        val viewModel = createViewModel()
        collect(viewModel)

        // 订阅页默认显示的第一个节目：只创建、不标记，首页圆点还在，详情里也没有"新"圆点
        assertTrue(repo.observePodcast("coffee-code").first()!!.hasNewEpisodes)
        assertFalse(viewModel.uiState.value.episodes.first().isNew)

        viewModel.markViewed()
        viewModel.markViewed()   // 第二次直接返回

        assertFalse(repo.observePodcast("coffee-code").first()!!.hasNewEpisodes)
        assertTrue(viewModel.uiState.value.episodes.first().isNew)
    }
}
