package com.echopod.presentation.shell

import kotlin.math.roundToInt

/**
 * 播放倍速数字：1.0 → "1"，1.2 → "1.2"，1.25 → "1.25"，0.75 → "0.75"。与系统区域无关。
 * 后缀 "x" 由文案 `mini_player_subtitle` / `mini_player_subtitle_remaining` 提供。
 */
internal fun formatSpeed(speed:Float): String {
    val hundredths = (speed * 100).roundToInt()
    val whole = hundredths / 100
    val fraction = hundredths % 100
    return when {
        fraction == 0 -> "$whole"
        fraction % 10 == 0 -> "$whole.${fraction / 10}"
        else -> "$whole.${fraction.toString().padStart(2, '0')}"
    }
}
