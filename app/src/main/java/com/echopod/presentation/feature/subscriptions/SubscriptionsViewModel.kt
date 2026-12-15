package com.echopod.presentation.feature.subscriptions

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.echopod.domain.podcast.usecase.ObserveSubscriptionsUseCase
import com.echopod.domain.podcast.usecase.RefreshSubscriptionsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import javax.inject.Inject

/**
 * 订阅页 ViewModel，Compact / Medium / Expanded 共用一个实例（作用域是订阅页的返回栈条目）。
 *
 * 筛选、排序、选中的节目都存在 [savedStateHandle]：切换 Tab、折叠 / 展开、Activity 重建、进程被回收后都还在，
 *
 * 保存的值不直接用：节目被取消订阅、筛选变了以后，映射函数会把不在列表里的选中项、不存在的筛选去掉。
 * 保存的值本身不改，换回原来的筛选时选中项又会出现。
 */
@HiltViewModel
class SubscriptionsViewModel @Inject constructor(
    observeSubscriptions: ObserveSubscriptionsUseCase,
    private val refreshSubscriptions: RefreshSubscriptionsUseCase,
    private val clock: Clock,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val isRefreshing = MutableStateFlow(false)

    val uiState: StateFlow<SubscriptionsUiState> = combine(
        observeSubscriptions(),
        savedStateHandle.getStateFlow(KEY_FILTER, SubscriptionFilter.All.key),
        savedStateHandle.getStateFlow(KEY_SORT, SubscriptionSort.RecentlyUpdated.name),
        savedStateHandle.getStateFlow<String?>(KEY_SELECTED_PODCAST, null),
        isRefreshing,
    ) { podcasts,filterKey,sortName,selectedPodcastId,refreshing ->
        buildSubscriptionsUiState(
            podcasts = podcasts,
            filter = SubscriptionFilter.fromKey(filterKey),
            sort = SubscriptionSort.entries.firstOrNull { it.name == sortName } ?: SubscriptionSort.RecentlyUpdated,
            selectedPodcastId = selectedPodcastId,
            isRefreshing = refreshing,
            now = clock.instant(),
            zone = clock.zone,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = SubscriptionsUiState()
    )

    /** [SubscriptionsEvent.ImportClicked] 由 SubscriptionsRoute 转给外壳，这里不处理。 */
    fun onEvent(event: SubscriptionsEvent) {
        when (event) {
            is SubscriptionsEvent.FilterSelected -> savedStateHandle[KEY_FILTER] = event.filter.key
            is SubscriptionsEvent.SortSelected -> savedStateHandle[KEY_SORT] = event.sort.name
            is SubscriptionsEvent.PodcastSelected -> savedStateHandle[KEY_SELECTED_PODCAST] = event.podcastId
            SubscriptionsEvent.DetailClosed -> savedStateHandle[KEY_SELECTED_PODCAST] = null
            SubscriptionsEvent.Refresh -> refresh()
            SubscriptionsEvent.ImportClicked -> Unit
        }
    }

    /**
     * 和首页一样复用 [RefreshSubscriptionsUseCase]；结果不用合并，仓库写库后订阅流自己会重新发射。
     * 单个节目失败显示在它的副标题上（"刷新失败 · 显示缓存"），订阅页不再弹整体提示。
     */
    private fun refresh() {
        if (isRefreshing.value) return
        isRefreshing.value = true
        viewModelScope.launch {
            try {
                refreshSubscriptions()
            } finally {
                isRefreshing.value = false
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val KEY_FILTER = "filter"
        const val KEY_SORT = "sort"
        const val KEY_SELECTED_PODCAST = "selectedPodcastId"
    }

}