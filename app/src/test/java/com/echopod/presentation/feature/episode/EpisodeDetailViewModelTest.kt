package com.echopod.presentation.feature.episode

import androidx.lifecycle.SavedStateHandle
import com.echopod.core.common.time.RelativeTime
import com.echopod.data.playback.FakePlaybackRepository
import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.data.podcast.SampleLibrary
import com.echopod.data.podcast.chapters.FakeChapterRepository
import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
import com.echopod.domain.podcast.model.Chapter
import com.echopod.domain.podcast.model.EpisodeNotes
import com.echopod.domain.podcast.usecase.ObserveChapterUseCase
import com.echopod.domain.podcast.usecase.ObserveEpisodeNotesUseCase
import com.echopod.domain.podcast.usecase.ObserveEpisodeUseCase
import com.echopod.presentation.navigation.TopLevelDestination
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

/** 单集详情 ViewModel：样本"代码与咖啡" #142（没听过）、#141（听到一半）、#139（已听完）+ 固定时钟。 */
@OptIn(ExperimentalCoroutinesApi::class)
class EpisodeDetailViewModelTest {

    private val now = Instant.parse("2026-11-24T02:00:00Z")
    private val library = SampleLibrary(now)
    private val repo = FakePodcastRepository(
        podcasts = library.podcasts,
        episodes = library.episodes.map { if (it.number == 142) it.copy(sizeBytes = 36_909_875) else it },
        notes = listOf(EpisodeNotes("coffee-code-142", showNotesHtml = "<p>五个坑</p>")),
    )
    private val playback = FakePlaybackRepository(initial = null)
    private val chapters = FakeChapterRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.createViewModel(
        episodeId: String,
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
    ): EpisodeDetailViewModel {
        val viewModel = EpisodeDetailViewModel(
            episodeId = episodeId,
            savedStateHandle = savedStateHandle,
            observeEpisode = ObserveEpisodeUseCase(repo),
            observeNotes = ObserveEpisodeNotesUseCase(repo),
            observeNowPlaying = ObserveNowPlayingUseCase(playback),
            observeChapters = ObserveChapterUseCase(chapters),
            clock = Clock.fixed(now, ZoneId.of("Asia/Shanghai")),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    @Test
    fun header_showsDateDurationAndSize_missingFieldsAreNull() = runTest {
        val header = createViewModel("coffee-code-142").uiState.value.header!!

        assertEquals("代码与咖啡", header.podcastTitle)
        assertEquals(142, header.number)
        assertEquals(RelativeTime.Date(11, 24), header.published)   // 2 小时前发布，仍显示日期
        assertEquals(48, header.durationMinutes)
        assertEquals("35.2", header.sizeMb)

        assertNull(createViewModel("coffee-code-141").uiState.value.header!!.sizeMb)
    }

    @Test
    fun defaultTab_dependsOnNotes_userChoiceIsSaved() = runTest {
        assertEquals(EpisodeTab.Summary, createViewModel("coffee-code-141").uiState.value.tab)

        val savedState = SavedStateHandle()
        val viewModel = createViewModel("coffee-code-142", savedState)
        assertEquals(EpisodeTab.ShowNotes, viewModel.uiState.value.tab)
        assertEquals("<p>五个坑</p>", viewModel.uiState.value.showNotesHtml)

        viewModel.onEvent(EpisodeDetailEvent.TabSelected(EpisodeTab.Summary))
        assertEquals(EpisodeTab.Summary, viewModel.uiState.value.tab)
        assertEquals(EpisodeTab.Summary, createViewModel("coffee-code-142", savedState).uiState.value.tab)

        // 导航会把路由参数按名字放进同一个 SavedStateHandle：路由的 tab 不能和页签的键重名，否则一打开就崩
        val fromRoute = SavedStateHandle(
            mapOf("episodeId" to "coffee-code-142", "tab" to TopLevelDestination.SUBSCRIPTIONS),
        )
        assertEquals(EpisodeTab.ShowNotes, createViewModel("coffee-code-142", fromRoute).uiState.value.tab)
    }

    @Test
    fun playState_followsPlayerAndProgress_positionDoesNotRebuildState() = runTest {
        assertEquals(EpisodePlayState.Play, createViewModel("coffee-code-139").uiState.value.playState)   // 已听完
        assertEquals(EpisodePlayState.Resume, createViewModel("coffee-code-141").uiState.value.playState)

        val viewModel = createViewModel("coffee-code-142")
        assertEquals(EpisodePlayState.Play, viewModel.uiState.value.playState)

        playback.play(repo.getEpisode("coffee-code-142")!!, 0)
        assertEquals(EpisodePlayState.Pause, viewModel.uiState.value.playState)

        val before = viewModel.uiState.value
        playback.seekBy(30)                                       // 只有位置变：整页不重算
        assertSame(before, viewModel.uiState.value)

        playback.togglePlayPause()
        assertEquals(EpisodePlayState.Resume, viewModel.uiState.value.playState)

        playback.play(repo.getEpisode("coffee-code-141")!!, 0)    // 换成别的单集：这一集回到自己的进度
        assertEquals(EpisodePlayState.Play, viewModel.uiState.value.playState)
    }

    @Test
    fun chapters_followPosition_tabFallsBackWhenEmpty() = runTest {
        val id = "coffee-code-142"
        chapters.chapters.value = mapOf(id to listOf(Chapter(0, "开场"), Chapter(60_000, "坑一")))
        val viewModel = createViewModel(id)
        assertEquals(EpisodeTab.entries, viewModel.uiState.value.tabs)
        assertNull(viewModel.uiState.value.currentChapterIndex)          // 没在播这一集

        playback.play(repo.getEpisode(id)!!, 0)
        assertEquals(0, viewModel.uiState.value.currentChapterIndex)
        val before = viewModel.uiState.value
        playback.seekBy(30)                                              // 还在第一章：整页不重算
        assertSame(before, viewModel.uiState.value)
        playback.seekBy(30)
        assertEquals(1, viewModel.uiState.value.currentChapterIndex)

        viewModel.onEvent(EpisodeDetailEvent.TabSelected(EpisodeTab.Chapters))
        assertEquals(EpisodeTab.Chapters, viewModel.uiState.value.tab)
        chapters.chapters.value = emptyMap()                             // 章节没了：不停在空页签上
        assertEquals(EpisodeTab.ShowNotes, viewModel.uiState.value.tab)
        assertEquals(listOf(EpisodeTab.Summary, EpisodeTab.ShowNotes), viewModel.uiState.value.tabs)
    }

    @Test
    fun missingEpisode_isNotFound_unsubscribedPodcastStillWorks() = runTest {
        assertTrue(createViewModel("no-such-episode").uiState.value.isNotFound)

        repo.unsubscribe("coffee-code")
        val state = createViewModel("coffee-code-141").uiState.value
        assertFalse(state.isNotFound)
        assertEquals("代码与咖啡", state.header!!.podcastTitle)
    }
}
