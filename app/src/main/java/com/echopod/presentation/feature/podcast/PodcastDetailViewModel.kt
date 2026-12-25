package com.echopod.presentation.feature.podcast

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
import com.echopod.domain.podcast.model.EpisodeFilter
import com.echopod.domain.podcast.model.Podcast
import com.echopod.domain.podcast.usecase.MarkPodcastViewedUseCase
import com.echopod.domain.podcast.usecase.ObserveEpisodesUseCase
import com.echopod.domain.podcast.usecase.ObservePodcastUseCase
import com.echopod.domain.podcast.usecase.UnsubscribeUseCase
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock

@HiltViewModel(
    assistedFactory = PodcastDetailViewModel.Factory::class
)
class PodcastDetailViewModel @AssistedInject constructor(
    @Assisted private val podcastId: String,
    private val savedStateHandle: SavedStateHandle,
    observePodcast: ObservePodcastUseCase,
    observeEpisodes: ObserveEpisodesUseCase,
    private val markPodcastViewed: MarkPodcastViewedUseCase,
    private val unsubscribe: UnsubscribeUseCase,
    private val clock: Clock,
    observeNowPlaying: ObserveNowPlayingUseCase,
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(podcastId: String): PodcastDetailViewModel
    }

    private val filter = savedStateHandle.getStateFlow(KEY_FILTER, EpisodeFilter.All)
    private val descriptionExpanded = savedStateHandle.getStateFlow(KEY_DESCRIPTION_EXPANDED, false)
    private val newEpisodeIds =
        savedStateHandle.getStateFlow<ArrayList<String>?>(KEY_NEW_EPISODE_IDS, null)

    private val transient = MutableStateFlow(Transient())

    /** 列表只关心"哪一集在播"（暂停时为 null），去掉每秒都变的位置，几百集的列表不用每秒重算。 */
    private val playingEpisodeId = observeNowPlaying()
        .map { nowPlaying -> nowPlaying?.takeIf { it.isPlaying }?.episodeId }
        .distinctUntilChanged()

    /** 取消订阅后节目查询会发射 null；关闭动画期间继续显示最后一次的节目，不闪出"找不到节目"。 */
    private var lastPodcast: Podcast? = null

    val uiState: StateFlow<PodcastDetailUiState> =
        combine(
            observePodcast(podcastId),
            observeEpisodes(podcastId),
            combine(filter, descriptionExpanded, ::Pair),
            combine(newEpisodeIds, playingEpisodeId, ::Pair),
            transient
        ) { podcast, episodes, (filter, expanded), (newIds, playingEpisodeId), transient ->
            if (podcast != null) lastPodcast = podcast
            buildPodcastDetailUiState(
                podcast = podcast ?: lastPodcast.takeIf { transient.isClosing },
                episodes = episodes,
                filter = filter,
                isDescriptionExpanded = expanded,
                newEpisodeIds = newIds.orEmpty().toSet(),
                isUnsubscribeDialogVisible = transient.isDialogVisible,
                isClosed = transient.isClosed,
                now = clock.instant(),
                zone = clock.zone,
                playingEpisodeId = playingEpisodeId,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = PodcastDetailUiState(),
        )

    private var markViewedJob: Job? = null
    fun markViewed() {
        if (newEpisodeIds.value != null || markViewedJob != null) return
        markViewedJob = viewModelScope.launch {
            savedStateHandle[KEY_NEW_EPISODE_IDS] = ArrayList(markPodcastViewed(podcastId))
        }
    }

    fun onEvent(event: PodcastDetailEvent) {
        when (event) {
            is PodcastDetailEvent.FilterSelected -> savedStateHandle[KEY_FILTER] = event.filter
            PodcastDetailEvent.DescriptionToggled ->
                savedStateHandle[KEY_DESCRIPTION_EXPANDED] = !descriptionExpanded.value

            PodcastDetailEvent.SubscribedClicked -> transient.update { it.copy(isDialogVisible = true) }
            PodcastDetailEvent.UnsubscribeDismissed -> transient.update { it.copy(isDialogVisible = false) }
            PodcastDetailEvent.UnsubscribeConfirmed -> confirmUnsubscribe()
            // 导航、分享、播放由宿主处理
            else -> Unit
        }
    }

    /**
     * 写库完成后才把 [PodcastDetailUiState.isClosed] 置为 true，由宿主关闭页面。
     * 不能先关页面再写：页面出栈时 ViewModel 被清除，viewModelScope 里的写操作会被取消。
     */
    private fun confirmUnsubscribe() {
        if (transient.value.isClosing) return
        transient.update { it.copy(isDialogVisible = false, isClosing = true) }
        viewModelScope.launch {
            unsubscribe(podcastId)
            transient.update { it.copy(isClosed = true) }
        }
    }

    private data class Transient(
        val isDialogVisible: Boolean = false,
        val isClosing: Boolean = false,
        val isClosed: Boolean = false,
    )

    private companion object {
        const val KEY_FILTER = "filter"
        const val KEY_DESCRIPTION_EXPANDED = "descriptionExpanded"
        const val KEY_NEW_EPISODE_IDS = "newEpisodeIds"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
