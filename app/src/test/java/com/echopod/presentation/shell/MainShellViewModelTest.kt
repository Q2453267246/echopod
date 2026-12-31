package com.echopod.presentation.shell

import androidx.lifecycle.SavedStateHandle
import com.echopod.data.playback.FakePlaybackRepository
import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.data.podcast.SampleLibrary
import com.echopod.data.podcast.chapters.FakeChapterRepository
import com.echopod.data.settings.FakeSettingsRepository
import com.echopod.domain.playback.model.SleepTimer
import com.echopod.domain.playback.model.SleepTimerOption
import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
import com.echopod.domain.playback.usecase.ObservePlayingContextUseCase
import com.echopod.domain.playback.usecase.PlayEpisodeUseCase
import com.echopod.domain.playback.usecase.RestoreLastPlayedUseCase
import com.echopod.domain.playback.usecase.SeekPlaybackUseCase
import com.echopod.domain.playback.usecase.SetPlaybackSpeedUseCase
import com.echopod.domain.playback.usecase.SleepTimerUseCase
import com.echopod.domain.playback.usecase.TogglePlaybackUseCase
import com.echopod.domain.podcast.model.Chapter
import com.echopod.domain.podcast.usecase.ObserveChapterUseCase
import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
import com.echopod.domain.settings.usecase.NotificationPermissionAskedUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * MainShellViewModel 单测：不需要 Hilt，手动构造 Fake 仓库、UseCase 与 ViewModel。
 *
 * uiState 使用 WhileSubscribed，测试里先启动一个收集者，状态才会随上游更新。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainShellViewModelTest {

    private lateinit var repository: FakePlaybackRepository
    private val library = SampleLibrary(java.time.Instant.parse("2026-12-28T00:00:00Z"))
    private val settings = FakeSettingsRepository()
    private val podcasts = FakePodcastRepository(library)
    private val chapters = FakeChapterRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        repository = FakePlaybackRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()) =
        MainShellViewModel(
            savedStateHandle = savedStateHandle,
            observeNowPlaying = ObserveNowPlayingUseCase(repository),
            togglePlayback = TogglePlaybackUseCase(repository),
            seekPlayback = SeekPlaybackUseCase(repository),
            playEpisode = PlayEpisodeUseCase(podcasts, repository, settings),
            notificationPermissionAsked = NotificationPermissionAskedUseCase(settings),
            restoreLastPlayed = RestoreLastPlayedUseCase(ObserveContinueListeningUseCase(podcasts, podcasts), repository, settings),
            observePlayingContext = ObservePlayingContextUseCase(repository, podcasts),
            setPlaybackSpeed = SetPlaybackSpeedUseCase(repository, settings),
            sleepTimer = SleepTimerUseCase(repository),
            observeChapters = ObserveChapterUseCase(chapters),
        )

    @Test
    fun importDialog_hiddenByDefault_shownOnClick_hiddenOnDismiss() = runTest {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        assertFalse(viewModel.uiState.value.isImportSheetVisible)

        viewModel.onEvent(MainShellEvent.ImportClicked)
        assertTrue(viewModel.uiState.value.isImportSheetVisible)

        viewModel.onEvent(MainShellEvent.ImportDismissed)
        assertFalse(viewModel.uiState.value.isImportSheetVisible)
    }

    @Test
    fun importDialog_restoredFromSavedStateHandle() {
        val viewModel = createViewModel(SavedStateHandle(mapOf("import_visible" to true)))

        // 初始值直接来自 SavedStateHandle，无需等待收集
        assertTrue(viewModel.uiState.value.isImportSheetVisible)
    }

    @Test
    fun nowPlaying_passedThroughFromRepository() = runTest {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        assertEquals(repository.nowPlaying.first(), viewModel.uiState.value.nowPlaying)
    }

    @Test
    fun chapters_loadedOnlyWhenPlayerOpened_followEpisode() = runTest {
        val first = listOf(Chapter(0, "开场"))
        val second = listOf(Chapter(0, "片头"))
        chapters.chapters.value = mapOf("coffee-code-142" to first, "coffee-code-141" to second)
        repository.play(podcasts.getEpisode("coffee-code-142")!!, 0)
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertEquals(emptyList<Chapter>(), viewModel.uiState.value.chapters)

        viewModel.onEvent(MainShellEvent.PlayerOpened)
        assertEquals(first, viewModel.uiState.value.chapters)

        viewModel.onEvent(MainShellEvent.PlayEpisode("coffee-code-141", startPositionMs = 60_000))
        assertEquals(second, viewModel.uiState.value.chapters)
        assertEquals(60_000L, viewModel.uiState.value.nowPlaying!!.positionMs)

        viewModel.onEvent(MainShellEvent.PlayerClosed)                      // 收起动画期间内容还在
        assertEquals(second, viewModel.uiState.value.chapters)
        viewModel.onEvent(MainShellEvent.PlayEpisode("coffee-code-142"))    // 收起后换集：不显示上一集的
        assertEquals(emptyList<Chapter>(), viewModel.uiState.value.chapters)
    }

    @Test
    fun togglePlayback_updatesNowPlaying() = runTest {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val before = viewModel.uiState.value.nowPlaying!!.isPlaying

        viewModel.onEvent(MainShellEvent.TogglePlayback)

        assertEquals(!before, viewModel.uiState.value.nowPlaying!!.isPlaying)
    }

    @Test
    fun seekBack_and_seekForward_updateProgress() = runTest {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val start = viewModel.uiState.value.nowPlaying!!.progress
        viewModel.onEvent(MainShellEvent.SeekBack)
        val afterBack = viewModel.uiState.value.nowPlaying!!.progress
        assertTrue(afterBack < start)

        viewModel.onEvent(MainShellEvent.SeekForward)
        assertTrue(viewModel.uiState.value.nowPlaying!!.progress > afterBack)

    }

    @Test
    fun playEpisode_replacesNowPlaying() = runTest {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val episode = library.episodes.first()

        viewModel.onEvent(MainShellEvent.PlayEpisode(episode.id))

        val nowPlaying = viewModel.uiState.value.nowPlaying!!
        assertEquals(episode.id, nowPlaying.episodeId)
        assertEquals(episode.title, nowPlaying.episodeTitle)
        assertTrue(nowPlaying.isPlaying)
    }

    @Test
    fun notificationPermissionAsked_isReadFromSettings_andPersisted() = runTest {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertFalse(viewModel.uiState.value.notificationPermissionAsked)

        viewModel.onEvent(MainShellEvent.NotificationPermissionAsked)

        assertTrue(viewModel.uiState.value.notificationPermissionAsked)
        assertTrue(settings.settings.first().notificationPermissionAsked)
    }

    @Test
    fun created_restoresContinueListeningEpisode_pausedAtSavedPosition() = runTest {
        repository = FakePlaybackRepository(initial = null)
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        val restored = viewModel.uiState.value.nowPlaying!!
        val expected = ObserveContinueListeningUseCase(podcasts, podcasts)().first()!!
        assertEquals(expected.episode.id, restored.episodeId)
        assertEquals(expected.episode.progress!!.positionMs, restored.positionMs)
        assertFalse(restored.isPlaying)
    }

    @Test
    fun fullPlayer_openCloseSurvivesRecreation_andSkipsToNeighbourEpisodes() = runTest {
        val handle = SavedStateHandle()
        val viewModel = createViewModel(handle)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        viewModel.onEvent(MainShellEvent.PlayerOpened)
        assertTrue(createViewModel(handle).uiState.value.isPlayerExpanded)   // 旋转 / 折叠后还开着

        val ordered = library.episodes.filter { it.podcastId == library.episodes.first().podcastId }
            .sortedBy { it.publishedAt }
        viewModel.onEvent(MainShellEvent.PlayEpisode(ordered[0].id))
        viewModel.onEvent(MainShellEvent.SkipToNext)
        assertEquals(ordered[1].id, viewModel.uiState.value.nowPlaying!!.episodeId)
        viewModel.onEvent(MainShellEvent.SkipToPrevious)
        assertEquals(ordered[0].id, viewModel.uiState.value.nowPlaying!!.episodeId)

        viewModel.onEvent(MainShellEvent.SeekTo(5_000))
        assertEquals(5_000L, viewModel.uiState.value.nowPlaying!!.positionMs)
        viewModel.onEvent(MainShellEvent.PlayerClosed)
        assertFalse(viewModel.uiState.value.isPlayerExpanded)
    }

    @Test
    fun cycleSpeed_andSleepTimer_updateState() = runTest {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertEquals(1.2f, viewModel.uiState.value.nowPlaying!!.speed)   // FakePlaybackRepository 的示例

        viewModel.onEvent(MainShellEvent.CycleSpeed)
        assertEquals(1.5f, viewModel.uiState.value.nowPlaying!!.speed)
        assertEquals(1.5f, settings.settings.first().defaultSpeed)

        viewModel.onEvent(MainShellEvent.SetSleepTimer(SleepTimerOption.EndOfEpisode))
        assertEquals(SleepTimer.EndOfEpisode, viewModel.uiState.value.sleepTimer)
    }
}
