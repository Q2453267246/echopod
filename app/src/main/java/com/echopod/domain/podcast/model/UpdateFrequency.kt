package com.echopod.domain.podcast.model

import java.time.Duration
import java.time.Instant

/** 节目的更新频率，导入预览卡片的第三格（"双周"）。 */
enum class UpdateFrequency {
    Daily,
    Weekly,
    Biweekly,
    Monthly,
    Irregular;

    companion object {
        /** 只看最近这么多期：节目早年的节奏可能和现在不一样。 */
        private const val SAMPLE_SIZE = 10

        /**
         * 取最近 [SAMPLE_SIZE] 期相邻发布时间间隔的**中位数**（不受个别停更、加更影响）：
         * ≤ 2 天每天，≤ 10 天每周，≤ 20 天双周，≤ 40 天每月，更长为不定期。
         * 少于 3 期（只有 1 个间隔）也算不定期。发布时间为 [Instant.EPOCH]（解析失败）的不参与计算。
         */
        fun from(publishedAt: List<Instant>): UpdateFrequency {
            val recent = publishedAt
                .filter { it != Instant.EPOCH }
                .sortedDescending()
                .take(SAMPLE_SIZE)
            if (recent.size < 3) return Irregular

            val gapsInHours = recent.zipWithNext { newer, older -> Duration.between(older, newer).toHours() }.sorted()
            val medianDays = gapsInHours[gapsInHours.size / 2] / 24.0
            return when {
                medianDays <= 2 -> Daily
                medianDays <= 10 -> Weekly
                medianDays <= 20 -> Biweekly
                medianDays <= 40 -> Monthly
                else -> Irregular
            }
        }
    }
}