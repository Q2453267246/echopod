package com.echopod.domain.podcast.model

import java.time.Instant

/**
 * 一个播客节目（来自 RSS 的 `<channel>`）。
 *
 * @param id 节目 ID；第 3 周接入 RSS 后由 `feedUrl` 生成，现在由 Fake 数据指定。
 * @param feedUrl 播客的 RSS 订阅源地址（XML 链接）。
 * @param title 播客节目标题。
 * @param author 主播或出品方名称。
 * @param description 节目简介，默认为空字符串。
 * @param artworkUrl 节目封面图片地址，没有时为 `null`。
 * @param category 节目分类（如"科技""文化"），没有时为 `null`。
 * @param episodeCount 节目总单集数，默认为 0。
 * @param lastUpdatedAt 最新一集的发布时间，首页"我的订阅"按它排序。
 * @param isSubscribed 是否已订阅，默认为 `true`。
 * @param hasNewEpisodes 是否有未看过的新单集，用于显示更新圆点；进入节目详情后清除（阶段 10）。
 */
data class Podcast(
    val id: String,
    val feedUrl: String,
    val title: String,
    val author: String,
    val description: String = "",
    val artworkUrl: String? = null,
    val category: String? = null,
    val episodeCount: Int = 0,
    val lastUpdatedAt: Instant,
    val isSubscribed: Boolean = true,
    val hasNewEpisodes: Boolean = false,
)