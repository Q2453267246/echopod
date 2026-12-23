package com.echopod.domain.playback.model

import java.time.Instant

/**
 * 一期单集的收听进度。
 *
 * @param episodeId 对应单集的 ID，关联 `Episode.id`。
 * @param positionMs 上次停在的播放位置（毫秒）。
 * @param isCompleted 是否已听完（阶段 4：进度超过约 95% 时标记）。
 * @param lastPlayedAt 最近一次收听的时间，用于"继续收听"和播放历史排序。
 */
data class PlaybackProgress(
    val episodeId: String,
    val positionMs: Long,
    val isCompleted: Boolean,
    val lastPlayedAt: Instant,
) {
    companion object {
        /**
         * 95% 记为听完
         */
        const val COMPLETED_RATIO = 0.95f
        fun isCompleted(positionMs: Long, durationMs: Long): Boolean {
            return durationMs > 0 && positionMs >= durationMs * COMPLETED_RATIO
        }
    }
}