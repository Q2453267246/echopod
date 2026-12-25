package com.echopod.presentation.feature.home

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.echopod.R
import com.echopod.core.common.message.UiMessage
import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
import com.echopod.domain.podcast.usecase.ObserveLatestEpisodesUseCase
import com.echopod.domain.podcast.usecase.ObserveSubscriptionsUseCase
import com.echopod.domain.podcast.usecase.RefreshSubscriptionsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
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
import javax.inject.Inject

/**
 * 首页 ViewModel：合并三个 UseCase，映射成 [HomeUiState]。
 *
 * [savedStateHandle] 只存 Expanded 右栏选中的节目，折叠再展开、进程重建后右栏还是那个节目。
 * 滚动位置由 `rememberLazyListState` 保存。
 * [clock] 注入而不是直接 `Instant.now()`：单测里用固定时间，"2 小时前"等结果才稳定。
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    observeSubscriptions: ObserveSubscriptionsUseCase,
    observeLatestEpisodes: ObserveLatestEpisodesUseCase,
    observeContinueListening: ObserveContinueListeningUseCase,
    private val refreshSubscriptions: RefreshSubscriptionsUseCase,
    private val clock: Clock,
    private val savedStateHandle: SavedStateHandle,
    observeNowPlaying: ObserveNowPlayingUseCase
) : ViewModel() {

    private val nowPlaying = observeNowPlaying()

    /** 列表只关心"哪一集、在不在播"，去掉每秒都变的位置，整页不用每秒重算。 */
    private val playing = nowPlaying.map { it?.let { nowPlaying ->
        PlayingEpisode(nowPlaying.episodeId,nowPlaying.isPlaying)
    } }.distinctUntilChanged()

    /** 刷新状态单独放：它不来自数据库，和三个数据流合并后一起进 [uiState]。 */
    private val refresh = MutableStateFlow(RefreshState())

    /** 除"继续收听"跟随播放器以外的整页内容：数据库、刷新状态、"在播哪一集"变化时才重算。 */
    private val content: Flow<HomeUiState> =
        combine(
            observeSubscriptions(),
            observeLatestEpisodes(),
            observeContinueListening(),
            combine(refresh,playing,::Pair),
            savedStateHandle.getStateFlow<String?>(KEY_SELECTED_PODCAST, null)
        ) { subscriptions, latest, continueListening, (refresh,playing),selectedPodcastId ->
            buildHomeUiState(subscriptions, latest, continueListening, clock.instant(), clock.zone,playing)
                .copy(isRefreshing = refresh.isRefreshing, refreshMessage = refresh.message, selectedPodcastId = selectedPodcastId)
        }

    /** 播放中每秒更新一次，但每次只换"继续收听"卡片（见 [withNowPlaying]）。 */
    val uiState: StateFlow<HomeUiState> =
        combine(content, nowPlaying) { state, nowPlaying -> state.withNowPlaying(nowPlaying) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = HomeUiState(),
            )

    /** 首页 ViewModel 只处理刷新和 Expanded 右栏的选中；其余事件由 HomeRoute 转给外层。 */
    fun onEvent(event: HomeEvent) {
        when (event) {
            HomeEvent.Refresh -> refresh()
            HomeEvent.RefreshMessageShown -> refresh.update { it.copy(message = null) }
            is HomeEvent.PodcastClicked -> savedStateHandle[KEY_SELECTED_PODCAST] = event.podcastId
            HomeEvent.PodcastPaneClosed -> savedStateHandle[KEY_SELECTED_PODCAST] = null
            else -> Unit
        }
    }

    /**
     * 刷新结果不用手动合并进列表：仓库写库后，三个数据流自己会重新发射。
     * 正在刷新时再次下拉忽略，不重复发请求。
     */
    private fun refresh() {
        if (refresh.value.isRefreshing) return
        refresh.value = RefreshState(isRefreshing = true)
        viewModelScope.launch {
            val summary = refreshSubscriptions()
            refresh.update {
                RefreshState(message = if (summary.allFailed) UiMessage(R.string.home_refresh_all_failed) else null)
            }
        }
    }

    private data class RefreshState(val isRefreshing: Boolean = false, val message: UiMessage? = null)

    private companion object {
        /** 与 MainShellViewModel 一致：旋转 / 折叠展开时 Activity 重建不超过 5 秒，期间不断开上游。 */
        const val STOP_TIMEOUT_MS = 5_000L

        const val KEY_SELECTED_PODCAST = "selectedPodcastId"
    }
}