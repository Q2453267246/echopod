package com.echopod.domain.podcast.model

import com.echopod.domain.playback.model.PlaybackProgress
import java.time.Instant

/**
 * 一期单集（来自 RSS 的 `<item>`）。
 *
 * @param id 单集唯一标识，来自 RSS 的 `guid`；缺 `guid` 时用音频地址（第 3 周 RSS 解析器负责）。
 * @param podcastId 所属播客节目的 ID，关联 `Podcast.id`。
 * @param title 单集标题。
 * @param publishedAt 单集发布时间（来自 RSS 的 `pubDate`）。
 * @param durationMs 音频时长（毫秒）；RSS 没提供时为 0。
 * @param audioUrl 音频文件直链（来自 RSS 的 `enclosure`）。
 * @param summary 单集简介，默认为空字符串。
 * @param number 期数（来自 `itunes:episode`），没有时为 `null`。
 * @param sizeBytes 音频文件大小（字节，来自 `enclosure` 的 `length`），没有时为 `null`。
 * @param progress 收听进度，没听过为 `null`。仓库读取时把进度一起带出来，页面不用再单独查。
 */
data class Episode(
    val id: String,
    val podcastId: String,
    val title: String,
    val publishedAt: Instant,
    val durationMs: Long,
    val audioUrl: String,
    val summary: String = "",
    val number: Int? = null,
    val sizeBytes: Long? = null,
    val progress: PlaybackProgress? = null,
)