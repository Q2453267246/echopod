package com.echopod.presentation.feature.subscriptions

import com.echopod.core.common.time.RelativeTime
import com.echopod.domain.podcast.model.Podcast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** 订阅页映射函数：统计、筛选 Chip、筛选、排序。固定"现在"为北京时间 11月24日 10:00。 */
class SubscriptionsUiStateMapperTest {

    private val now = Instant.parse("2026-11-24T02:00:00Z")
    private val zone = ZoneId.of("Asia/Shanghai")

    private val podcasts = listOf(
        podcast("night", "夜航电台", "文化", hoursAgo = 30, unplayed = 1, hasNew = true),
        podcast("coffee", "代码与咖啡", "科技", hoursAgo = 2, unplayed = 3),
        podcast("slow", "慢半拍", "文化", hoursAgo = 72),
        podcast("cat", "写代码的猫", "科技", hoursAgo = 300, failed = true),
        podcast("walk", "城市漫游者", "旅行", hoursAgo = 27),
        podcast("none", "无分类", null, hoursAgo = 500),
    )

    private fun build(
        filter: SubscriptionFilter = SubscriptionFilter.All,
        sort: SubscriptionSort = SubscriptionSort.RecentlyUpdated,
        selected: String? = null,
    ) = buildSubscriptionsUiState(podcasts, filter, sort, selected, isRefreshing = false, now = now, zone = zone)

    @Test
    fun stats_countAllSubscriptions_evenWhenFiltered() {
        val state = build(filter = SubscriptionFilter.Category("旅行"))

        assertEquals(6, state.podcastCount)
        assertEquals(4, state.unplayedCount)
        assertEquals(listOf("walk"), state.podcasts.map { it.podcastId })
        val coffee = build().podcasts.first { it.podcastId == "coffee" }
        assertEquals(RelativeTime.HoursAgo(2), coffee.lastUpdated)
        assertEquals(3, coffee.unplayedCount)
    }

    @Test
    fun filterChips_allThenUpdatedThenCategoriesByCount() {
        val chips = build().filters

        assertEquals(
            listOf(
                SubscriptionFilterChip(SubscriptionFilter.All),
                SubscriptionFilterChip(SubscriptionFilter.Updated, count = 2),
                // 科技、文化都是 2 个节目，一样多按拼音：科(ke) < 文(wen)
                SubscriptionFilterChip(SubscriptionFilter.Category("科技")),
                SubscriptionFilterChip(SubscriptionFilter.Category("文化")),
                SubscriptionFilterChip(SubscriptionFilter.Category("旅行")),
            ),
            chips,
        )
    }

    @Test
    fun updatedFilter_keepsUpdatedOnly_andUnknownFilterFallsBackToAll() {
        assertEquals(listOf("coffee", "night"), build(filter = SubscriptionFilter.Updated).podcasts.map { it.podcastId })

        // 保存的分类已经没有节目了（都退订了）：退回"全部"，不显示空列表
        val fallback = build(filter = SubscriptionFilter.Category("历史"))
        assertEquals(SubscriptionFilter.All, fallback.filter)
        assertEquals(6, fallback.podcasts.size)
    }

    @Test
    fun sort_recentFirstOrByPinyin_andHiddenSelectionFallsBackToFirst() {
        assertEquals(
            listOf("coffee", "walk", "night", "slow", "cat", "none"),
            build().podcasts.map { it.podcastId },
        )
        // 代(dai) < 慢(man) < 无(wu) < 写(xie) < 夜(ye)；城(cheng) 最前
        assertEquals(
            listOf("walk", "coffee", "slow", "none", "cat", "night"),
            build(sort = SubscriptionSort.Name).podcasts.map { it.podcastId },
        )

        val hidden = build(filter = SubscriptionFilter.Category("科技"), selected = "night")
        assertNull(hidden.selectedPodcastId)
        assertEquals("coffee", hidden.paneSelectedPodcastId)
    }

    private fun podcast(
        id: String,
        title: String,
        category: String?,
        hoursAgo: Long,
        unplayed: Int = 0,
        hasNew: Boolean = false,
        failed: Boolean = false,
    ) = Podcast(
        id = id,
        feedUrl = "https://example.com/$id.xml",
        title = title,
        author = "",
        category = category,
        lastUpdatedAt = now - Duration.ofHours(hoursAgo),
        hasNewEpisodes = hasNew,
        unplayedCount = unplayed,
        isRefreshFailed = failed,
    )
}
