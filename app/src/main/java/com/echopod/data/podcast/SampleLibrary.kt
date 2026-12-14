package com.echopod.data.podcast

import com.echopod.domain.playback.model.PlaybackProgress
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.Podcast
import java.time.Duration
import java.time.Instant

/**
 *
 * 时间都相对 [now] 计算
 * 设计稿只露出 9 个节目名；标题栏写"12 个节目"，最后 3 个（周末厨房、深夜书房、旧物志）是补的。
 * 主播名除"阿哲 & 小林""独立开发者周刊""猫叔"外也是补的。
 *
 * 第 3 周接入 Room 后，这份数据改作 Debug 种子数据。
 */
class SampleLibrary(now: Instant) {

    val podcasts: List<Podcast> = listOf(
        podcast("coffee-code", "代码与咖啡", "阿哲 & 小林", "科技", 142, now - hours(2), hasNew = true),
        podcast("night-radio", "夜航电台", "阿岚", "文化", 88, now - days(1), hasNew = true),
        podcast("city-walker", "城市漫游者", "小满", "旅行", 64, now - days(1) - hours(3), hasNew = true),
        podcast("slow-beat", "慢半拍", "林间", "生活", 37, now - days(3)),
        podcast("micro-cosmos", "微观宇宙", "周博士", "科学", 52, now - days(4)),
        podcast("business-talk", "闲谈商业", "老陈", "商业", 120, now - days(6)),
        podcast("paper-echo", "纸上回声", "书影", "读书", 45, now - days(9)),
        podcast("beyond-code", "代码之外", "独立开发者周刊", "科技", 86, now - days(12)),
        podcast("coding-cat", "写代码的猫", "猫叔", "科技", 31, now - days(15)),
        podcast("weekend-kitchen", "周末厨房", "阿杏", "美食", 22, now - days(20)),
        podcast("night-study", "深夜书房", "南风", "读书", 58, now - days(26)),
        podcast("old-things", "旧物志", "木子", "生活", 19, now - days(40)),
    )

    val episodes: List<Episode> = listOf(
        episode("coffee-code", 142, "Compose 重组优化：我们踩过的五个坑", now - hours(2), minutes(48)),
        episode(
            "coffee-code", 141, "Media3 后台播放，比想象中复杂", now - days(7), minutes(50),
            playedTo = minutes(29), playedAt = now - days(2),
        ),
        episode("coffee-code", 140, "独立开发者的第一年", now - days(14), minutes(56)),
        episode(
            "coffee-code", 139, "Room 迁移踩坑实录", now - days(21), minutes(45),
            playedTo = minutes(45), playedAt = now - days(10), completed = true,
        ),
        episode("night-radio", 88, "第 88 期：凌晨三点的发布清单", now - days(1), minutes(52)),
        episode(
            "night-radio", 87, "在深夜写代码的人，都在想些什么", now - days(8), minutes(61) + seconds(5),
            playedTo = minutes(38) + seconds(12), playedAt = now - hours(1),
        ),
        episode("city-walker", 31, "东京下町散步指南：从谷中到根津", now - days(1) - hours(3), minutes(72)),
        episode("slow-beat", 12, "慢下来，是一种能力吗？", now - days(3), minutes(42)),
        episode(
            "micro-cosmos", 20, "细胞里的快递系统", now - days(4), minutes(38),
            playedTo = minutes(26), playedAt = now - days(3),
        ),
    )

    private fun podcast(
        id: String,
        title: String,
        author: String,
        category: String,
        episodeCount: Int,
        lastUpdatedAt: Instant,
        hasNew: Boolean = false,
    ) = Podcast(
        id = id,
        feedUrl = "https://example.com/feeds/$id.xml",
        title = title,
        author = author,
        category = category,
        episodeCount = episodeCount,
        lastUpdatedAt = lastUpdatedAt,
        hasNewEpisodes = hasNew,
        unplayedCount = if (hasNew) 1 else 0,
    )

    /** [playedAt] 不为 null 时生成收听进度：停在 [playedTo]，[completed] 表示已听完。 */
    private fun episode(
        podcastId: String,
        number: Int,
        title: String,
        publishedAt: Instant,
        durationMs: Long,
        playedTo: Long = 0,
        playedAt: Instant? = null,
        completed: Boolean = false,
    ): Episode {
        val id = "$podcastId-$number"
        return Episode(
            id = id,
            podcastId = podcastId,
            title = title,
            publishedAt = publishedAt,
            durationMs = durationMs,
            audioUrl = "https://example.com/audio/$id.mp3",
            number = number,
            progress = playedAt?.let { PlaybackProgress(id, playedTo, completed, it) },
        )
    }

    private fun hours(n: Long) = Duration.ofHours(n)
    private fun days(n: Long) = Duration.ofDays(n)
    private fun minutes(n: Long) = Duration.ofMinutes(n).toMillis()
    private fun seconds(n: Long) = Duration.ofSeconds(n).toMillis()
}
