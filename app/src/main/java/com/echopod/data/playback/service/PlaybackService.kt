package com.echopod.data.playback.service

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * 后台播放服务：一个 [ExoPlayer] + 一个 [MediaSession]，界面和系统（通知栏、锁屏、耳机按键、蓝牙）都通过会话控制它。
 *
 * - 音频属性：`USAGE_MEDIA` + `AUDIO_CONTENT_TYPE_SPEECH`（播客是人声）；`handleAudioFocus = true` 让 ExoPlayer 自己处理音频焦点
 *   （来电、别的 App 播放时暂停或压低音量）。
 * - `setHandleAudioBecomingNoisy(true)`：拔耳机 / 蓝牙断开时暂停，不外放。
 * - 媒体通知和前台服务由 [MediaSessionService] 自动管理：开始播放时进入前台，暂停一段时间后退出前台。
 *
 * 放在 data 层：它是播放这项"数据源"的实现细节，界面只通过会话 / 仓库接口和它打交道。
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        player.addListener(PlaybackLogger(player))
        mediaSession = MediaSession.Builder(this, player)
            .apply { sessionActivity()?.let(::setSessionActivity) }
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    /**
     * 用户从最近任务里划掉 App：正在播放就继续（通知栏还能控制），没在播放就停掉服务，不在后台空占资源。
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }


    private fun sessionActivity(): PendingIntent? {
        val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return null
        return PendingIntent.getActivity(
            this,
            0,
            launch,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

}