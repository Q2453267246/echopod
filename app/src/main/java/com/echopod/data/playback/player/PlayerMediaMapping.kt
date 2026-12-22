package com.echopod.data.playback.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata


private const val EXTRA_PODCAST_ID = "com.echopod.podcastId"
private const val EXTRA_DURATION_MS = "com.echopod.durationMs"

internal fun PlayerMedia.toMediaItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(episodeId)
        .setUri(audioUrl)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(podcastTitle)
                .setArtworkUri(artworkUrl?.let(Uri::parse))
                .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
                .setExtras(Bundle().apply {
                    // 存入所属播客的 ID（方便后续在播放服务里点击跳转回播客详情页等）
                    putString(EXTRA_PODCAST_ID, podcastId)
                    // 存入单集总时长（毫秒），方便在音频还没缓冲完成、播放器自己解析出时长之前，提前在 UI 上渲染进度条总长度。
                    putLong(EXTRA_DURATION_MS, durationMs)
                }).build()
        ).build()

internal fun MediaItem.toPlayerMedia(): PlayerMedia {
    val extras = mediaMetadata.extras
    return PlayerMedia(
        episodeId = mediaId,
        podcastId = extras?.getString(EXTRA_PODCAST_ID).orEmpty(),
        title = mediaMetadata.title?.toString().orEmpty(),
        podcastTitle = mediaMetadata.artist?.toString().orEmpty(),
        artworkUrl = mediaMetadata.artworkUri?.toString(),
        audioUrl = localConfiguration?.uri?.toString().orEmpty(),
        durationMs = extras?.getLong(EXTRA_DURATION_MS) ?: 0L
    )
}