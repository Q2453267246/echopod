package com.echopod.data.playback.player

import kotlinx.coroutines.flow.StateFlow

interface PlayerController {
    /**
     * 播放器当前状态。
     */
    val state: StateFlow<PlayerState>

    /** 换成 [media]，定位到 [startPositionMs]；[playWhenReady] 为 true 时缓冲好就开始播放。 */
    suspend fun setMedia(media: PlayerMedia,startPositionMs:Long,playWhenReady: Boolean)

    /**
     * 播放器里没有内容时载入 [media]、停在 [startPositionMs]，不播放、不缓冲（第一次 [play] 时才 prepare）。
     * 已有内容，直接返回 false
     */
    suspend fun loadIfEmpty(media: PlayerMedia,startPositionMs: Long) : Boolean
    suspend fun play()

    suspend fun pause()

    suspend fun seekTo(positionMs: Long)

    suspend fun setSpeed(speed: Float)
}


/**
 * 播放器里的一集
 * [episodeId] 是 `mediaId`，标题、节目名、封面写进 `MediaMetadata`，通知栏和锁屏也读它们。
 *
 * @param durationMs RSS 里的时长，播放器读到真实时长之前先用它；未知时为 0。
 * @param episodeNumber 第几期；RSS 没给时为 null。
 */
data class PlayerMedia(
    val episodeId: String,
    val podcastId: String,
    val title: String,
    val podcastTitle: String,
    val artworkUrl: String?,
    val audioUrl: String,
    val durationMs: Long,
    val episodeNumber: Int? = null,
)

/**
 * @param media 当前单集；播放器里没有内容时为 null。
 * @param playWhenReady 用户要求的状态（按了播放）。缓冲中 [isPlaying] 为 false，但 [playWhenReady] 为 true。
 * @param isPlaying 真的在出声。
 * @param isEnded 播到了结尾。
 */
data class PlayerState(
    val media: PlayerMedia? = null,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val speed: Float = 1f,
    val playWhenReady: Boolean = false,
    val isPlaying: Boolean = false,
    val isEnded: Boolean = false,
)