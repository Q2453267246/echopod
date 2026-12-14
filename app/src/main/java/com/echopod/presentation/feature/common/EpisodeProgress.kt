package com.echopod.presentation.feature.common

import com.echopod.domain.podcast.model.Episode

/** 正在听的进度 0f..1f：有进度、未听完、位置 > 0、时长已知；否则 null（不显示进度条）。 */
internal fun Episode.inProgressFraction(): Float? {
    val p = progress ?: return null
    if (p.isCompleted || p.positionMs <= 0 || durationMs <= 0) return null
    return (p.positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
}

internal fun Episode.remainingMs(): Long =
    (durationMs - (progress?.positionMs ?: 0)).coerceAtLeast(0)