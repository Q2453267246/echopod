package com.echopod.presentation.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.echopod.R
import com.echopod.core.common.message.UiMessage
import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
import com.echopod.domain.podcast.usecase.ObserveLatestEpisodesUseCase
import com.echopod.domain.podcast.usecase.ObserveSubscriptionsUseCase
import com.echopod.domain.podcast.usecase.RefreshSubscriptionsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import javax.inject.Inject

/**
 * 首页 ViewModel：合并三个 UseCase，映射成 [HomeUiState]。
 *
 * 没有需要跨进程保存的输入（滚动位置由 `rememberLazyListState` 保存），所以不需要 SavedStateHandle。
 * [clock] 注入而不是直接 `Instant.now()`：单测里用固定时间，"2 小时前"等结果才稳定。
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    observeSubscriptions: ObserveSubscriptionsUseCase,
    observeLatestEpisodes: ObserveLatestEpisodesUseCase,
    observeContinueListening: ObserveContinueListeningUseCase,
    private val refreshSubscriptions: RefreshSubscriptionsUseCase,
    private val clock: Clock,
) : ViewModel() {

    /** 刷新状态单独放：它不来自数据库，和三个数据流合并后一起进 [uiState]。 */
    private val refresh = MutableStateFlow(RefreshState())

    val uiState: StateFlow<HomeUiState> =
        combine(
            observeSubscriptions(),
            observeLatestEpisodes(),
            observeContinueListening(),
            refresh,
        ) { subscriptions, latest, continueListening, refresh ->
            buildHomeUiState(subscriptions, latest, continueListening, clock.instant(), clock.zone)
                .copy(isRefreshing = refresh.isRefreshing, refreshMessage = refresh.message)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = HomeUiState(),
        )

    fun onEvent(event: HomeEvent) {
        if (event == HomeEvent.Refresh) refresh()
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
    }
}