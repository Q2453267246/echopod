package com.echopod.domain.playback.model

/**
 * 可选倍速。全屏播放器的倍速按钮每点一次换下一档，最后一档再点回到原速。
 * 0.8 放在最后：常用的是"原速往上调"，从 1.0 开始点一圈最后才到慢速。
 */
object PlaybackSpeed {
    val choices: List<Float> = listOf(1.0f, 1.2f, 1.5f, 1.8f, 2.0f, 0.8f)

    /** [current] 的下一档；不在列表里（以后设置页允许自定义）时回到 1.0。 */
    fun next(current: Float): Float {
        val index = choices.indexOfFirst { kotlin.math.abs(it - current) < 0.01f }
        return if (index < 0) choices.first() else choices[(index + 1) % choices.size]
    }
}
