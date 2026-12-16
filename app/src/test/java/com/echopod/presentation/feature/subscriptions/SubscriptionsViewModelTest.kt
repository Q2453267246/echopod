package com.echopod.presentation.feature.subscriptions

import androidx.lifecycle.SavedStateHandle
import com.echopod.core.common.result.DataResult
import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.data.podcast.SampleLibrary
import com.echopod.domain.podcast.repository.PodcastRepository
import com.echopod.domain.podcast.usecase.ObserveSubscriptionsUseCase
import com.echopod.domain.podcast.usecase.RefreshSubscriptionsUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/**
 * SubscriptionsViewModel 单测：样本数据（12 个节目）+ 固定时钟。
 * 和 HomeViewModelTest 一样，uiState 是 WhileSubscribed，先启动一个收集者。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionsViewModelTest {

    private val now = Instant.parse("2026-11-24T02:00:00Z")
    private val clock = Clock.fixed(now, ZoneId.of("Asia/Shanghai"))

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        repo: FakePodcastRepository = FakePodcastRepository(SampleLibrary(now)),
        refreshRepo: PodcastRepository = repo,
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
    ) = SubscriptionsViewModel(
        observeSubscriptions = ObserveSubscriptionsUseCase(repo),
        refreshSubscriptions = RefreshSubscriptionsUseCase(refreshRepo),
        clock = clock,
        savedStateHandle = savedStateHandle,
    )

    @Test
    fun selectionFilterSort_restoredFromSavedState() = runTest {
        val handle = SavedStateHandle()
        val first = createViewModel(savedStateHandle = handle)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { first.uiState.collect {} }

        first.onEvent(SubscriptionsEvent.FilterSelected(SubscriptionFilter.Category("科技")))
        first.onEvent(SubscriptionsEvent.SortSelected(SubscriptionSort.Name))
        first.onEvent(SubscriptionsEvent.PodcastSelected("coding-cat"))

        // 进程被回收后重建：同一个 SavedStateHandle，新的 ViewModel
        val restored = createViewModel(savedStateHandle = handle)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { restored.uiState.collect {} }
        val state = restored.uiState.value
        assertEquals(SubscriptionFilter.Category("科技"), state.filter)
        assertEquals(SubscriptionSort.Name, state.sort)
        assertEquals("coding-cat", state.selectedPodcastId)
        // 科技：代码与咖啡、代码之外、写代码的猫，按拼音
        assertEquals(listOf("代码与咖啡", "代码之外", "写代码的猫"), state.podcasts.map { it.title })
    }

    @Test
    fun selectedPodcastUnsubscribed_paneFallsBackToFirst() = runTest {
        val repo = FakePodcastRepository(SampleLibrary(now))
        val viewModel = createViewModel(repo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.onEvent(SubscriptionsEvent.PodcastSelected("night-radio"))
        assertEquals("night-radio", viewModel.uiState.value.paneSelectedPodcastId)

        repo.unsubscribe("night-radio")

        val state = viewModel.uiState.value
        assertNull(state.selectedPodcastId)              // Compact：回到网格
        assertEquals("coffee-code", state.paneSelectedPodcastId)   // Medium / Expanded：改选第一个
        assertEquals(11, state.podcastCount)
    }

    @Test
    fun filteredOut_selectionHidden_thenBackWhenFilterCleared() = runTest {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.onEvent(SubscriptionsEvent.PodcastSelected("night-radio"))   // 文化
        viewModel.onEvent(SubscriptionsEvent.FilterSelected(SubscriptionFilter.Category("科技")))
        assertNull(viewModel.uiState.value.selectedPodcastId)
        assertEquals("coffee-code", viewModel.uiState.value.paneSelectedPodcastId)

        viewModel.onEvent(SubscriptionsEvent.FilterSelected(SubscriptionFilter.All))
        assertEquals("night-radio", viewModel.uiState.value.selectedPodcastId)

        viewModel.onEvent(SubscriptionsEvent.DetailClosed)
        assertNull(viewModel.uiState.value.selectedPodcastId)
    }

    @Test
    fun refresh_showsIndicatorUntilDone_andIgnoresSecondRequest() = runTest {
        val repo = FakePodcastRepository(SampleLibrary(now))
        val gate = CompletableDeferred<DataResult<Int>>()
        var calls = 0
        val viewModel = createViewModel(repo, refreshRepo = object : PodcastRepository by repo {
            override suspend fun refresh(podcastId: String): DataResult<Int> {
                calls++
                return gate.await()
            }
        })
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.onEvent(SubscriptionsEvent.Refresh)
        assertTrue(viewModel.uiState.value.isRefreshing)
        viewModel.onEvent(SubscriptionsEvent.Refresh)    // 正在刷新：忽略
        assertEquals(4, calls)                          // 12 个节目，最多同时 4 个

        gate.complete(DataResult.Success(0))
        assertFalse(viewModel.uiState.value.isRefreshing)
        assertEquals(12, calls)
    }
}
