package com.echopod.presentation.feature.subscriptions

import com.echopod.core.common.time.relativeTimeOf
import com.echopod.domain.podcast.model.Podcast
import java.text.Collator
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/**
 * domain → 订阅页界面状态。纯函数，JVM 单测直接测。
 *
 * - 保存的筛选不在当前的 Chip 里（分类里的节目都退订了、没有更新了）时退回"全部"；
 * - 保存的选中节目不在筛选后的列表里时视为没有选中。
 */
internal fun buildSubscriptionsUiState(
    podcasts: List<Podcast>,
    filter: SubscriptionFilter,
    sort: SubscriptionSort,
    selectedPodcastId: String?,
    isRefreshing: Boolean,
    now: Instant,
    zone: ZoneId,
): SubscriptionsUiState {
    val chips = filterChipsOf(podcasts)
    val activeFilter = filter.takeIf { f -> chips.any { it.filter == f } } ?: SubscriptionFilter.All
    val shown = podcasts
        .filter { activeFilter.matches(it) }
        .sortedWith(sort.comparator())
        .map { it.toItem(now, zone) }
    val selected = selectedPodcastId?.takeIf { id -> shown.any { it.podcastId == id } }
    return SubscriptionsUiState(
        isLoading = false,
        podcastCount = podcasts.size,
        unplayedCount = podcasts.sumOf { it.unplayedCount },
        filters = chips,
        filter = activeFilter,
        sort = sort,
        podcasts = shown,
        selectedPodcastId = selected,
        paneSelectedPodcastId = selected ?: shown.firstOrNull()?.podcastId,
        isRefreshing = isRefreshing,
    )
}

/** 全部 → 有更新 N（有才显示）→ 分类（节目多的在前，一样多按名称）。 */
private fun filterChipsOf(podcasts: List<Podcast>): List<SubscriptionFilterChip> {
    val updated = podcasts.count(Podcast::isUpdated)
    val categories = podcasts
        .mapNotNull { it.category?.takeIf(String::isNotBlank) }
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenComparing({ it.key }, NameCollator))
        .map { SubscriptionFilterChip(SubscriptionFilter.Category(it.key)) }
    return buildList {
        add(SubscriptionFilterChip(SubscriptionFilter.All))
        if (updated > 0) add(SubscriptionFilterChip(SubscriptionFilter.Updated, updated))
        addAll(categories)
    }
}

private fun Podcast.isUpdated(): Boolean = hasNewEpisodes || unplayedCount > 0

private fun SubscriptionFilter.matches(podcast: Podcast): Boolean = when (this) {
    SubscriptionFilter.All -> true
    SubscriptionFilter.Updated -> podcast.isUpdated()
    is SubscriptionFilter.Category -> podcast.category == name
}

/**
 * 中文按拼音排序（"慢半拍"排在"夜航电台"前面）。`Collator` 不是线程安全的，每次取一个新实例，不做成全局常量。
 */
private val NameCollator: Comparator<String>
    get() {
        val collator = Collator.getInstance(Locale.CHINA)
        return Comparator { a, b -> collator.compare(a, b) }
    }

private fun SubscriptionSort.comparator(): Comparator<Podcast> = when (this) {
    SubscriptionSort.RecentlyUpdated ->
        compareByDescending<Podcast> { it.lastUpdatedAt }.thenComparing({ it.title }, NameCollator)
    SubscriptionSort.Name -> compareBy(NameCollator) { it.title }
}

private fun Podcast.toItem(now: Instant, zone: ZoneId) = SubscriptionItem(
    podcastId = id,
    title = title,
    artworkUrl = artworkUrl,
    lastUpdated = relativeTimeOf(lastUpdatedAt, now, zone),
    hasUpdate = hasNewEpisodes,
    unplayedCount = unplayedCount,
    isRefreshFailed = isRefreshFailed,
)