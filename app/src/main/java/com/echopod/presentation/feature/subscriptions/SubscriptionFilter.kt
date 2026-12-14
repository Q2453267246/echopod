package com.echopod.presentation.feature.subscriptions

import androidx.compose.runtime.Immutable
import com.echopod.core.common.time.RelativeTime
import com.echopod.presentation.feature.subscriptions.SubscriptionFilter.Companion.fromKey

/**
 * 订阅页的筛选。存进 `SavedStateHandle` 时用 [key]（字符串），恢复时用 [fromKey]。
 */
sealed interface SubscriptionFilter {
    val key: String

    data object All : SubscriptionFilter {
        override val key = "all"
    }

    /** 有更新：有更新圆点，或者有未听的新单集。 */
    data object Updated : SubscriptionFilter {
        override val key = "updated"
    }

    /** 按 RSS 的 `itunes:category` 分类。 */
    data class Category(val name: String) : SubscriptionFilter {
        override val key = "$CATEGORY_PREFIX$name"
    }

    companion object {
        private const val CATEGORY_PREFIX = "category:"

        fun fromKey(key: String): SubscriptionFilter = when {
            key == Updated.key -> Updated
            key.startsWith(CATEGORY_PREFIX) -> Category(key.removePrefix(CATEGORY_PREFIX))
            else -> All
        }
    }
}

/** 排序菜单的两项。 */
enum class SubscriptionSort {
    /** 最近更新在前（默认）。 */
    RecentlyUpdated,

    /** 按名称（中文按拼音）。 */
    Name,
}

/** 筛选 Chip："全部""有更新 4""科技"。[count] 只有"有更新"有。 */
@Immutable
data class SubscriptionFilterChip(val filter: SubscriptionFilter, val count: Int? = null)

/**
 * 订阅页的一个节目（网格项、横排封面、Expanded 列表行共用）。
 *
 * @param lastUpdated 最新一集的发布时间（副标题"2 小时前"）。
 * @param hasUpdate 更新圆点（Medium 横排封面左上角）。
 * @param unplayedCount 未听数（Compact 封面右下角徽标）。
 * @param isRefreshFailed 副标题改为"刷新失败 · 显示缓存"（`warning` 色），封面变暗。
 */
@Immutable
data class SubscriptionItem(
    val podcastId: String,
    val title: String,
    val artworkUrl: String?,
    val lastUpdated: RelativeTime,
    val hasUpdate: Boolean,
    val unplayedCount: Int,
    val isRefreshFailed: Boolean,
)

/**
 * 订阅页界面状态，三种形态共用（week-04-plan §1.3 决定 8、9）。
 *
 * @param podcastCount 页头"12 个节目"：全部订阅，不受筛选影响。
 * @param unplayedCount 页头"7 集未听"：全部订阅的未听数之和。
 * @param filters 筛选 Chip：全部、有更新（有才显示）、各分类（按节目数从多到少）。
 * @param podcasts 筛选、排序后的节目。
 * @param selectedPodcastId 用户点选的节目，并且还在 [podcasts] 里。Compact 不为 null 时显示单栏详情。
 * @param paneSelectedPodcastId Medium / Expanded 详情里显示的节目：[selectedPodcastId]，没有时是列表第一个。
 */
@Immutable
data class SubscriptionsUiState(
    val isLoading: Boolean = true,
    val podcastCount: Int = 0,
    val unplayedCount: Int = 0,
    val filters: List<SubscriptionFilterChip> = emptyList(),
    val filter: SubscriptionFilter = SubscriptionFilter.All,
    val sort: SubscriptionSort = SubscriptionSort.RecentlyUpdated,
    val podcasts: List<SubscriptionItem> = emptyList(),
    val selectedPodcastId: String? = null,
    val paneSelectedPodcastId: String? = null,
    val isRefreshing: Boolean = false,
) {
    /** 加载完且一个订阅都没有：显示导入引导（筛选后为空不算）。 */
    val isEmpty: Boolean get() = !isLoading && podcastCount == 0
}

/** 订阅页的用户操作。 */
sealed interface SubscriptionsEvent {
    data class FilterSelected(val filter: SubscriptionFilter) : SubscriptionsEvent
    data class SortSelected(val sort: SubscriptionSort) : SubscriptionsEvent

    /** 点网格项 / 横排封面 / 列表行。 */
    data class PodcastSelected(val podcastId: String) : SubscriptionsEvent

    /** Compact 详情返回、详情里取消订阅完成：清除选中。 */
    data object DetailClosed : SubscriptionsEvent

    /** 下拉刷新或刷新按钮。 */
    data object Refresh : SubscriptionsEvent

    /** 没有订阅时的"导入播客"：由 SubscriptionsRoute 转给外层。 */
    data object ImportClicked : SubscriptionsEvent
}