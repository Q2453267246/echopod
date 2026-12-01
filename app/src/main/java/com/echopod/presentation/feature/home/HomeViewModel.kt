package com.echopod.presentation.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
import com.echopod.domain.podcast.usecase.ObserveLatestEpisodesUseCase
import com.echopod.domain.podcast.usecase.ObserveSubscriptionsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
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
    private val clock: Clock,
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> =
        combine(
            observeSubscriptions(),
            observeLatestEpisodes(),
            observeContinueListening(),
        ) { subscriptions, latest, continueListening ->
            buildHomeUiState(subscriptions, latest, continueListening, clock.instant(), clock.zone)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = HomeUiState(),
        )

    private companion object {
        /** 与 MainShellViewModel 一致：旋转 / 折叠展开时 Activity 重建不超过 5 秒，期间不断开上游。 */
        const val STOP_TIMEOUT_MS = 5_000L
    }
}