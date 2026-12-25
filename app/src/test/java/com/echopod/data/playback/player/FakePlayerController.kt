package com.echopod.data.playback.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * 内存里的播放器：方法调用直接改状态，记下调用顺序。
 *
 * 和真实播放器的差别：[play] 后立刻 `isPlaying = true`（没有缓冲）。要测缓冲中的状态，直接改 [state]。
 */
class FakePlayerController : PlayerController {
    override val state = MutableStateFlow(PlayerState())

    /** 调用记录，例如 `"seekTo:0"`、`"play"`。 */
    val calls = mutableListOf<String>()

    override suspend fun setMedia(media: PlayerMedia, startPositionMs: Long, playWhenReady: Boolean) {
        calls += "setMedia:${media.episodeId}@$startPositionMs"
        state.value = PlayerState(
            media = media,
            positionMs = startPositionMs,
            durationMs = media.durationMs,
            speed = state.value.speed,
            playWhenReady = playWhenReady,
            isPlaying = playWhenReady,
        )
    }

    override suspend fun loadIfEmpty(media: PlayerMedia, startPositionMs: Long): Boolean {
        if (state.value.media != null) return false
        calls += "load:${media.episodeId}@$startPositionMs"
        state.value = PlayerState(media = media, positionMs = startPositionMs, durationMs = media.durationMs)
        return true
    }

    override suspend fun play() {
        calls += "play"
        state.update { it.copy(playWhenReady = true, isPlaying = true, isEnded = false) }
    }

    override suspend fun pause() {
        calls += "pause"
        state.update { it.copy(playWhenReady = false, isPlaying = false) }
    }

    override suspend fun seekTo(positionMs: Long) {
        calls += "seekTo:$positionMs"
        state.update { it.copy(positionMs = positionMs, isEnded = false) }
    }

    override suspend fun setSpeed(speed: Float) {
        calls += "setSpeed:$speed"
        state.update { it.copy(speed = speed) }
    }
}
