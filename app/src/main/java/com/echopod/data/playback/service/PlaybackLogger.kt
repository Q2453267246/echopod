package com.echopod.data.playback.service

import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource

/** 播放日志统一用这个 TAG：`adb logcat -s EchoPodPlayer`。 */
internal const val PLAYBACK_LOG_TAG = "EchoPodPlayer"

/**
 * 把播放器的状态变化写进 logcat，用来追踪一次播放是成功还是失败、失败的原因是什么。
 *
 * 直接挂在 [PlaybackService] 的 ExoPlayer 上，而不是界面那边的 MediaController：错误经过会话传递后会丢掉
 * HTTP 状态码等细节；从通知栏、蓝牙发起的操作在这里也都能看到。
 *
 * - 搜"播放成功"：这一集第一次真正出声；
 * - 搜"播放失败"：错误码、可能的原因、HTTP 状态码和完整的异常链。
 */
internal class PlaybackLogger(private val player: Player) : Player.Listener {

    /** 这一集是否已经出过声，用来区分"播放成功"和暂停、缓冲之后的"继续播放"。 */
    private var started = false

    /** 开始缓冲的时刻，用来算从开始加载到出声等了多久；没在等时为 null。 */
    private var loadingSinceMs: Long? = null

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        started = false
        loadingSinceMs = null
        if (mediaItem == null) info("清空播放内容") else info("载入单集 ${mediaItem.describe()}")
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_BUFFERING && !started && loadingSinceMs == null) {
            loadingSinceMs = SystemClock.elapsedRealtime()
        }
        info("状态 → ${playbackStateName(playbackState)}，${position()}")
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        info("${if (playWhenReady) "要求播放" else "要求暂停"}（${playWhenReadyReasonName(reason)}），${position()}")
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        when {
            !isPlaying -> info("停止出声，${position()}")
            started -> info("继续播放，${position()}")
            else -> {
                started = true
                val waited = loadingSinceMs?.let { "，加载用时 ${SystemClock.elapsedRealtime() - it}ms" }.orEmpty()
                info("播放成功 ${player.currentMediaItem.describe()}，${position()}$waited")
            }
        }
    }

    /** 想播却被系统压住没出声，例如临时失去音频焦点（来电、别的 App 播报）。 */
    override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
        info("播放被抑制：${suppressionReasonName(playbackSuppressionReason)}")
    }

    override fun onPlayerError(error: PlaybackException) {
        // 出错后再按播放会重新加载，成功时应该重新记一次"播放成功"
        started = false
        loadingSinceMs = null
        val status = error.httpStatus()?.let { "\n  HTTP 状态码：$it" }.orEmpty()
        // 异常链要自己写出来：原因是 UnknownHostException 时，Log 不会打印堆栈
        Log.e(
            PLAYBACK_LOG_TAG,
            "播放失败 ${player.currentMediaItem.describe()}，${position()}" +
                "\n  原因：${playbackErrorHint(error.errorCode)}" +
                "\n  错误码：${error.errorCodeName}（${error.errorCode}）" +
                status +
                "\n  异常链：${causeChain(error)}",
            error,
        )
    }

    private fun position(): String {
        val duration = player.duration.takeIf { it != C.TIME_UNSET }
        return "位置 ${player.currentPosition}/${duration ?: "未知"}ms"
    }

    private fun info(message: String) {
        Log.i(PLAYBACK_LOG_TAG, message)
    }
}

private fun MediaItem?.describe(): String {
    if (this == null) return "（无单集）"
    return "《${mediaMetadata.title ?: "无标题"}》 id=$mediaId url=${localConfiguration?.uri?.withoutSecrets() ?: "无"}"
}

/** 去掉账号密码和查询参数：私人订阅的音频地址常把令牌放在里面，不能写进日志。 */
private fun Uri.withoutSecrets(): String =
    if (host == null) "$scheme:$path" else "$scheme://$host${if (port != -1) ":$port" else ""}$path"

@OptIn(UnstableApi::class)
private fun PlaybackException.httpStatus(): Int? =
    generateSequence<Throwable>(this) { it.cause }
        .take(MAX_CAUSES)
        .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
        .firstOrNull()?.responseCode

/** 异常链，从外到内，例如 `HttpDataSourceException: ... ← UnknownHostException: Unable to resolve host`。 */
internal fun causeChain(error: Throwable): String =
    generateSequence(error) { it.cause }
        .take(MAX_CAUSES)
        .joinToString(" ← ") { "${it.javaClass.simpleName}: ${it.message}" }

/** 错误码 → 看得懂的原因。没有列出的错误码看日志里的错误码名和异常链。 */
internal fun playbackErrorHint(errorCode: Int): String = when (errorCode) {
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED -> "连不上服务器（没有网络、域名不存在或服务器拒绝连接）"
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "网络超时"
    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "服务器返回错误状态码（404 音频不存在，403 没有权限）"
    PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE -> "服务器返回的不是音频"
    PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED -> "音频地址是 http://，系统禁止明文流量"
    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "本地文件不存在"
    PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> "没有读取权限"
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED -> "音频文件损坏"
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED -> "不是音频文件，或格式不支持"
    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> "音频解码失败"
    PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
    PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED -> "系统音频输出出错"
    else -> "未归类，看错误码和异常链"
}

internal fun playbackStateName(state: Int): String = when (state) {
    Player.STATE_IDLE -> "空闲（没有加载，或已停止、出错）"
    Player.STATE_BUFFERING -> "缓冲中"
    Player.STATE_READY -> "就绪"
    Player.STATE_ENDED -> "播放结束"
    else -> "未知($state)"
}

internal fun playWhenReadyReasonName(reason: Int): String = when (reason) {
    Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST -> "用户或代码操作"
    Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> "失去音频焦点"
    Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "耳机或蓝牙断开"
    Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE -> "远程设备操作"
    Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM -> "播到单集结尾"
    else -> "其他($reason)"
}

internal fun suppressionReasonName(reason: Int): String = when (reason) {
    Player.PLAYBACK_SUPPRESSION_REASON_NONE -> "已解除"
    Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS -> "临时失去音频焦点"
    else -> "其他($reason)"
}

/** 异常链最多看几层，防止异常互相引用时死循环。 */
private const val MAX_CAUSES = 8
