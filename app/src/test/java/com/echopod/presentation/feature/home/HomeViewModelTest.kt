package com.echopod.presentation.feature.home

import androidx.lifecycle.SavedStateHandle
import com.echopod.R
import com.echopod.core.common.message.UiMessage
import com.echopod.core.common.result.DataError
import com.echopod.core.common.result.DataResult
import com.echopod.core.common.time.RelativeTime
import com.echopod.core.designsystem.component.EpisodeStatus
import com.echopod.data.playback.FakePlaybackRepository
import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.data.podcast.SampleLibrary
import com.echopod.domain.playback.repository.PlaybackRepository
import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
import com.echopod.domain.podcast.repository.PodcastRepository
import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
import com.echopod.domain.podcast.usecase.ObserveLatestEpisodesUseCase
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
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * HomeViewModel 单测：样本数据 + 固定时钟（北京时间 11月24日 10:00，和设计稿的"今天"一致）。
 * uiState 使用 WhileSubscribed，测试里先启动一个收集者，状态才会更新。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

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

    /** @param refreshRepo 刷新用的仓库；默认就是 [repo]（总是成功、没有新单集），测试失败或"刷新中"时换掉。 */
    private fun createViewModel(
        repo: FakePodcastRepository = FakePodcastRepository(SampleLibrary(now)),
        refreshRepo: PodcastRepository = repo,
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
        playback: PlaybackRepository = FakePlaybackRepository(initial = null),
    ) =
        HomeViewModel(
            observeSubscriptions = ObserveSubscriptionsUseCase(repo),
            observeLatestEpisodes = ObserveLatestEpisodesUseCase(repo, repo),
            observeContinueListening = ObserveContinueListeningUseCase(repo, repo),
            refreshSubscriptions = RefreshSubscriptionsUseCase(refreshRepo),
            clock = clock,
            savedStateHandle = savedStateHandle,
            observeNowPlaying = ObserveNowPlayingUseCase(playback),
        )

    @Test
    fun initialState_isLoading() {
        val state = createViewModel().uiState.value

        assertTrue(state.isLoading)
        assertFalse(state.isEmpty)   // 加载中不显示空状态，避免闪一下"还没有订阅"
    }

    @Test
    fun header_dateAndUpdatedCount() = runTest {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val state = viewModel.uiState.value

        assertFalse(state.isLoading)
        assertEquals(LocalDate.of(2026, 11, 24), state.today)
        assertEquals(3, state.updatedPodcastCount)              // "3 个节目有更新"
    }

    @Test
    fun subscriptions_mapTitleAndUpdateDot() = runTest {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val subscriptions = viewModel.uiState.value.subscriptions

        assertEquals(12, subscriptions.size)
        assertEquals(HomeSubscription("coffee-code", "代码与咖啡", hasUpdate = true), subscriptions.first())
    }

    @Test
    fun continueListening_matchesDesign() = runTest {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val card = viewModel.uiState.value.continueListening!!

        assertEquals("夜航电台", card.podcastTitle)
        assertEquals(87, card.episodeNumber)
        assertEquals(23, card.remainingMinutes)                 // "剩余 23 分钟"
        assertEquals(0.625f, card.progress, 0.001f)             // 38:12 / 61:05
    }

    @Test
    fun nowPlaying_marksLatestEpisodePlaying_andContinueCardSwitchesAtOnce() = runTest {
        val repo = FakePodcastRepository(SampleLibrary(now))
        val playback = FakePlaybackRepository(initial = null)
        val viewModel = createViewModel(repo = repo, playback = playback)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val item = repo.getEpisode(
            viewModel.uiState.value.latestEpisodes.first { it.title.startsWith("第 88 期") }.episodeId
        )!!
        assertNull(item.episode.progress)                         // 没听过：数据库里没有它的进度

        playback.play(item, 0)                                    // 只载入，没有写库

        val state = viewModel.uiState.value
        assertEquals(EpisodeStatus.Playing, state.latestEpisodes.first { it.episodeId == item.episode.id }.status)
        assertEquals(listOf(item.episode.id), state.latestEpisodes.filter { it.isPlaying }.map { it.episodeId })
        val card = state.continueListening!!
        assertEquals(item.episode.id, card.episodeId)
        assertEquals(item.episode.title, card.title)
        assertEquals(item.podcast.title, card.podcastTitle)
        assertEquals(item.episode.number, card.episodeNumber)
        assertEquals(0L, card.positionMs)
        assertEquals(0f, card.progress, 0f)
        assertTrue(card.isPlaying)

        playback.togglePlayPause()
        assertEquals(item.episode.id, viewModel.uiState.value.continueListening!!.episodeId)
        assertFalse(viewModel.uiState.value.continueListening!!.isPlaying)
        // 暂停：按钮变回播放，"播放中"标签还在
        val pausedRow = viewModel.uiState.value.latestEpisodes.first { it.episodeId == item.episode.id }
        assertFalse(pausedRow.isPlaying)
        assertEquals(EpisodeStatus.Playing, pausedRow.status)
    }

    @Test
    fun continueCard_followsPlayerPosition_withoutRebuildingLists() = runTest {
        val repo = FakePodcastRepository(SampleLibrary(now))
        val playback = FakePlaybackRepository(initial = null)
        val viewModel = createViewModel(repo = repo, playback = playback)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val saved = viewModel.uiState.value.continueListening!!

        playback.play(repo.getEpisode(saved.episodeId)!!, saved.positionMs)
        val before = viewModel.uiState.value
        playback.seekBy(1)                                       // 播放器走了 1 秒，没有写库

        val after = viewModel.uiState.value
        assertEquals(saved.positionMs + 1_000, after.continueListening!!.positionMs)
        assertSame(before.latestEpisodes, after.latestEpisodes)  // 列表是同一个对象，没有重算
        assertSame(before.subscriptions, after.subscriptions)

        playback.seekBy(10 * 60)
        val card = viewModel.uiState.value.continueListening!!
        assertEquals(13, card.remainingMinutes)                  // 61:05 - 48:13
        assertEquals(card.positionMs.toFloat() / card.durationMs, card.progress, 0.001f)
    }

    @Test
    fun continueCard_playerEpisodeFinished_showsSavedOneAgain() = runTest {
        val repo = FakePodcastRepository(SampleLibrary(now))
        val playback = FakePlaybackRepository(initial = null)
        val viewModel = createViewModel(repo = repo, playback = playback)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val saved = viewModel.uiState.value.continueListening!!
        val other = viewModel.uiState.value.latestEpisodes.first { it.episodeId != saved.episodeId }
        val item = repo.getEpisode(other.episodeId)!!

        playback.play(item, item.episode.durationMs - 1_000)      // 快播完，还在播：卡片不换走
        assertEquals(other.episodeId, viewModel.uiState.value.continueListening!!.episodeId)

        playback.togglePlayPause()                                // 听完并停下：回到没听完的那一集
        assertEquals(saved, viewModel.uiState.value.continueListening)
    }

    @Test
    fun continueCard_playerPodcastUnsubscribed_showsSavedOne() = runTest {
        val repo = FakePodcastRepository(SampleLibrary(now))
        val playback = FakePlaybackRepository(initial = null)
        val viewModel = createViewModel(repo = repo, playback = playback)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val saved = viewModel.uiState.value.continueListening!!
        val item = viewModel.uiState.value.latestEpisodes
            .map { repo.getEpisode(it.episodeId)!! }
            .first { it.podcast.title != saved.podcastTitle }
        playback.play(item, 0)

        repo.unsubscribe(item.podcast.id)

        assertEquals(saved, viewModel.uiState.value.continueListening)
    }

    @Test
    fun latestEpisodes_timeDurationAndStatus() = runTest {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val latest = viewModel.uiState.value.latestEpisodes

        val first = latest.first()
        assertEquals("Compose 重组优化：我们踩过的五个坑", first.title)
        assertEquals(RelativeTime.HoursAgo(2), first.published)  // "2 小时前"
        assertEquals(48, first.durationMinutes)                  // "48 分钟"
        assertNull(first.listenProgress)

        val listening = latest.first { it.title == "细胞里的快递系统" }
        assertEquals(RelativeTime.Date(11, 20), listening.published)
        assertEquals(12, listening.remainingMinutes)             // "剩余 12 分"
        assertEquals(26f / 38f, listening.listenProgress!!, 0.001f)

        val played = latest.first { it.title == "Room 迁移踩坑实录" }
        assertEquals(EpisodeStatus.Played, played.status)
        assertNull(played.listenProgress)                        // 听完的不显示进度条
    }

    @Test
    fun latestEpisodes_newDotAndCount() = runTest {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val state = viewModel.uiState.value

        // 设计稿 Expanded：代码与咖啡、城市漫游者、夜航电台最新一集有圆点，标题栏"3 集未听"
        val newTitles = state.latestEpisodes.filter { it.isNew }.map { it.title }
        assertEquals(
            setOf("Compose 重组优化：我们踩过的五个坑", "第 88 期：凌晨三点的发布清单", "东京下町散步指南：从谷中到根津"),
            newTitles.toSet(),
        )
        assertEquals(3, state.newEpisodeCount)
        // 同一节目的旧单集、没有更新的节目，都不算新单集
        assertFalse(state.latestEpisodes.first { it.title == "Media3 后台播放，比想象中复杂" }.isNew)
        assertFalse(state.latestEpisodes.first { it.title == "慢下来，是一种能力吗？" }.isNew)
    }

    @Test
    fun noSubscriptions_isEmpty() = runTest {
        val viewModel = createViewModel(FakePodcastRepository(podcasts = emptyList(), episodes = emptyList()))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val state = viewModel.uiState.value

        assertTrue(state.isEmpty)
        assertNull(state.continueListening)
        assertEquals(0, state.updatedPodcastCount)
        assertEquals(0, state.newEpisodeCount)
    }

    @Test
    fun refresh_showsIndicatorUntilDone() = runTest {
        val repo = FakePodcastRepository(SampleLibrary(now))
        val gate = CompletableDeferred<DataResult<Int>>()
        val viewModel = createViewModel(repo, refreshRepo = object : PodcastRepository by repo {
            override suspend fun refresh(podcastId: String) = gate.await()
        })
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.onEvent(HomeEvent.Refresh)
        assertTrue(viewModel.uiState.value.isRefreshing)

        gate.complete(DataResult.Success(0))
        assertFalse(viewModel.uiState.value.isRefreshing)
        assertNull(viewModel.uiState.value.refreshMessage)
    }

    @Test
    fun refresh_allFailed_showsOfflineMessage() = runTest {
        val repo = FakePodcastRepository(SampleLibrary(now))
        val viewModel = createViewModel(repo, refreshRepo = object : PodcastRepository by repo {
            override suspend fun refresh(podcastId: String) = DataResult.Failure(DataError.Network)
        })
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.onEvent(HomeEvent.Refresh)

        assertFalse(viewModel.uiState.value.isRefreshing)
        assertEquals(UiMessage(R.string.home_refresh_all_failed), viewModel.uiState.value.refreshMessage)

        viewModel.onEvent(HomeEvent.RefreshMessageShown)
        assertNull(viewModel.uiState.value.refreshMessage)

        viewModel.onEvent(HomeEvent.Refresh)
        assertEquals(UiMessage(R.string.home_refresh_all_failed), viewModel.uiState.value.refreshMessage)
    }

    @Test
    fun refresh_messageClearedWhenNextRefreshStarts() = runTest {
        val repo = FakePodcastRepository(SampleLibrary(now))
        var fail = true
        val viewModel = createViewModel(repo, refreshRepo = object : PodcastRepository by repo {
            override suspend fun refresh(podcastId: String): DataResult<Int> =
                if (fail) DataResult.Failure(DataError.Network) else DataResult.Success(0)
        })
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        viewModel.onEvent(HomeEvent.Refresh)

        fail = false
        viewModel.onEvent(HomeEvent.Refresh)

        assertNull(viewModel.uiState.value.refreshMessage)
    }

    @Test
    fun podcastClicked_selectsPaneAndSurvivesRecreation_closeClears() = runTest {
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedStateHandle = savedState)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.onEvent(HomeEvent.PodcastClicked("night-radio"))
        assertEquals("night-radio", viewModel.uiState.value.selectedPodcastId)

        // 进程重建：同一个 SavedStateHandle 交给新的 ViewModel，右栏还是这个节目
        val recreated = createViewModel(savedStateHandle = savedState)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { recreated.uiState.collect {} }
        assertEquals("night-radio", recreated.uiState.value.selectedPodcastId)

        recreated.onEvent(HomeEvent.PodcastPaneClosed)
        assertNull(recreated.uiState.value.selectedPodcastId)
    }
}
