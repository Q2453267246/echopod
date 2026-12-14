package com.echopod.presentation.feature.importing

import androidx.lifecycle.SavedStateHandle
import com.echopod.R
import com.echopod.core.common.result.DataError
import com.echopod.core.common.result.DataResult
import com.echopod.core.common.time.RelativeTime
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.model.Podcast
import com.echopod.domain.podcast.model.UpdateFrequency
import com.echopod.domain.podcast.repository.PodcastRepository
import com.echopod.domain.podcast.usecase.PreviewFeedUseCase
import com.echopod.domain.podcast.usecase.SubscribeUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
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
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class ImportViewModelTest {

    private val now = Instant.parse("2026-12-08T04:00:00Z")
    private val clock = Clock.fixed(now, ZoneId.of("Asia/Shanghai"))
    private lateinit var repository: ControllableRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        repository = ControllableRepository()
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun createViewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()) = ImportViewModel(
        savedStateHandle,
        PreviewFeedUseCase(repository),
        SubscribeUseCase(repository),
        clock,
    )

    @Test
    fun preview_loadingThenPreviewCard() = runTest {
        val viewModel = createViewModel()
        viewModel.onEvent(ImportEvent.InputChanged("citywalker.example.com/feed.xml"))

        viewModel.onEvent(ImportEvent.PreviewRequested)
        assertEquals(ImportPhase.Loading, viewModel.uiState.value.phase)

        repository.respond(DataResult.Success(preview()))
        val card = (viewModel.uiState.value.phase as ImportPhase.Preview).card
        assertEquals("城市漫游者", card.title)
        assertEquals(3, card.episodeCount)
        assertEquals(RelativeTime.Yesterday, card.lastUpdated)
        assertEquals(UpdateFrequency.Biweekly, card.updateFrequency)
        assertTrue(viewModel.uiState.value.canSubscribe)
        assertEquals("https://citywalker.example.com/feed.xml", repository.requestedUrls.single())
    }

    @Test
    fun preview_failure_showsMessage_retryRequestsAgain() = runTest {
        val viewModel = createViewModel()
        viewModel.onEvent(ImportEvent.Pasted("https://example.com/feed.xml"))
        repository.respond(DataResult.Failure(DataError.Http(404)))

        val error = viewModel.uiState.value.phase as ImportPhase.Error
        assertEquals(R.string.import_error_http, error.message.textRes)
        assertEquals(listOf(404), error.message.formatArgs)

        viewModel.onEvent(ImportEvent.Retry)
        assertEquals(ImportPhase.Loading, viewModel.uiState.value.phase)
        assertEquals(2, repository.requestedUrls.size)
    }

    @Test
    fun invalidInput_showsInvalidUrlWithoutRequest() = runTest {
        val viewModel = createViewModel()

        viewModel.onEvent(ImportEvent.Pasted("城市漫游者"))

        val error = viewModel.uiState.value.phase as ImportPhase.Error
        assertEquals(R.string.import_error_invalid_url, error.message.textRes)
        assertTrue(repository.requestedUrls.isEmpty())
    }

    @Test
    fun newRequest_cancelsOldOne_onlyLatestResultShown() = runTest {
        val viewModel = createViewModel()
        viewModel.onEvent(ImportEvent.Pasted("https://a.example.com/feed.xml"))
        val first = repository.pending!!

        viewModel.onEvent(ImportEvent.Pasted("https://b.example.com/feed.xml"))
        // 旧请求晚到：已被取消，结果不显示
        first.complete(DataResult.Success(preview(title = "旧节目")))
        assertEquals(ImportPhase.Loading, viewModel.uiState.value.phase)

        repository.respond(DataResult.Success(preview(title = "新节目")))
        assertEquals("新节目", (viewModel.uiState.value.phase as ImportPhase.Preview).card.title)
    }

    @Test
    fun editingInput_afterPreview_backToIdle() = runTest {
        val viewModel = createViewModel()
        viewModel.onEvent(ImportEvent.Pasted("https://example.com/feed.xml"))
        repository.respond(DataResult.Success(preview()))

        viewModel.onEvent(ImportEvent.InputChanged("https://example.com/other.xml"))

        assertEquals(ImportPhase.Idle, viewModel.uiState.value.phase)
        assertFalse(viewModel.uiState.value.canSubscribe)
    }

    @Test
    fun subscribe_writesThenSubscribed() = runTest {
        val viewModel = createViewModel()
        viewModel.onEvent(ImportEvent.Pasted("https://example.com/feed.xml"))
        repository.respond(DataResult.Success(preview()))

        viewModel.onEvent(ImportEvent.Subscribe)

        assertEquals(ImportPhase.Subscribed, viewModel.uiState.value.phase)
        assertEquals("城市漫游者", repository.subscribed.single().podcast.title)
    }

    @Test
    fun alreadySubscribed_cannotSubscribeAgain() = runTest {
        val viewModel = createViewModel()
        viewModel.onEvent(ImportEvent.Pasted("https://example.com/feed.xml"))
        repository.respond(DataResult.Success(preview(isAlreadySubscribed = true)))

        assertFalse(viewModel.uiState.value.canSubscribe)
        viewModel.onEvent(ImportEvent.Subscribe)

        assertTrue(viewModel.uiState.value.phase is ImportPhase.Preview)
        assertTrue(repository.subscribed.isEmpty())
    }

    @Test
    fun unavailableSegment_ignored() = runTest {
        val viewModel = createViewModel()

        viewModel.onEvent(ImportEvent.SegmentSelected(ImportSegment.OpmlFile))

        assertEquals(ImportSegment.RssUrl, viewModel.uiState.value.segment)
    }

    @Test
    fun inputRestoredFromSavedState_dismissClearsIt() = runTest {
        val saved = SavedStateHandle()
        createViewModel(saved).onEvent(ImportEvent.InputChanged("https://example.com/feed.xml"))

        // 进程被回收后重建：恢复输入，回到 Idle
        val restored = createViewModel(saved)
        assertEquals("https://example.com/feed.xml", restored.uiState.value.input)
        assertEquals(ImportPhase.Idle, restored.uiState.value.phase)

        restored.onEvent(ImportEvent.Dismissed)
        assertEquals(ImportUiState(), restored.uiState.value)
        assertNull(saved.get<String>("import_input"))
    }

    private fun preview(title: String = "城市漫游者", isAlreadySubscribed: Boolean = false): FeedPreview {
        val latest = now - Duration.ofDays(1)
        val podcast = Podcast(
            id = "p",
            feedUrl = "https://example.com/feed.xml",
            title = title,
            author = "阿岚",
            category = "文化",
            lastUpdatedAt = latest,
            isSubscribed = false,
        )
        val episodes = (0..2).map { i ->
            Episode(
                id = "e$i",
                podcastId = "p",
                title = "第 ${58 - i} 期",
                publishedAt = latest - Duration.ofDays(14L * i),
                durationMs = 3_600_000,
                audioUrl = "https://example.com/$i.mp3",
            )
        }
        return FeedPreview(podcast, episodes, isAlreadySubscribed)
    }

    /** 预览请求挂起，直到测试调用 [respond]；用来覆盖加载中、取消、晚到的结果。 */
    private class ControllableRepository : PodcastRepository {
        val requestedUrls = mutableListOf<String>()
        val subscribed = mutableListOf<FeedPreview>()
        var pending: CompletableDeferred<DataResult<FeedPreview>>? = null

        fun respond(result: DataResult<FeedPreview>) {
            pending!!.complete(result)
        }

        override fun observePodcast(podcastId: String): Flow<Podcast?> = emptyFlow()
        override suspend fun markViewed(podcastId: String, at: Instant) = error("导入不打开详情")
        override suspend fun unsubscribe(podcastId: String) = error("导入不取消订阅")

        override fun observeSubscriptions(): Flow<List<Podcast>> = emptyFlow()

        override suspend fun fetchFeed(feedUrl: String): DataResult<FeedPreview> {
            requestedUrls += feedUrl
            val deferred = CompletableDeferred<DataResult<FeedPreview>>()
            pending = deferred
            return deferred.await()
        }

        override suspend fun subscribe(preview: FeedPreview) {
            subscribed += preview
        }

        override suspend fun refresh(podcastId: String): DataResult<Int> = error("导入不刷新")
    }
}
