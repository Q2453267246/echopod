package com.echopod.domain.playback.model

import kotlin.math.ceil

/**
 * 正在播放（或已载入、暂停中）的单集。迷你播放器、全屏播放器、首页"继续收听"的播放键都读它。
 *
 * 只放播放器给出的原始值，进度比例和剩余分钟由下面两个属性算出来，界面不用自己除。
 *
 * @param episodeId 单集 ID（`Episode.id`），也是 Media3 `MediaItem.mediaId`。
 * @param podcastId 所属节目 ID。
 * @param episodeTitle 单集标题。
 * @param podcastTitle 节目名。
 * @param artworkUrl 节目封面，没有时为 null（显示首字占位）。
 * @param positionMs 当前位置（毫秒）。播放中每秒更新一次。
 * @param durationMs 时长（毫秒）。播放器还没读到时用 RSS 里的时长；都没有时为 0。
 * @param speed 播放速度，1.0 为原速。
 * @param isPlaying 是否处于"播放"状态：缓冲中也算（按钮显示暂停），暂停和播完不算。
 * @param episodeNumber 第几期；RSS 没给时为 null。
 */
data class NowPlaying(
    val episodeId: String,
    val podcastId: String,
    val episodeTitle: String,
    val podcastTitle: String,
    val artworkUrl: String?,
    val positionMs: Long,
    val durationMs: Long,
    val speed: Float,
    val isPlaying: Boolean,
    val episodeNumber: Int? = null,
) {
    /** 进度 0f..1f；时长未知时为 0。 */
    val progress: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    /** 剩余分钟数，向上取整（还剩 10 秒显示"剩余 1 分"）；时长未知时为 0。 */
    val remainingMinutes: Int
        get() = if (durationMs > 0) ceil((durationMs - positionMs).coerceAtLeast(0) / 60_000.0).toInt() else 0
}