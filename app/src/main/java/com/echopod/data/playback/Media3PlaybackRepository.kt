package com.echopod.data.playback

import com.echopod.data.playback.player.PlayerController
import com.echopod.data.playback.player.PlayerMedia
import com.echopod.data.playback.player.PlayerState
import com.echopod.domain.playback.model.NowPlaying
import com.echopod.domain.playback.repository.PlaybackRepository
import com.echopod.domain.podcast.model.EpisodeWithPodcast
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 真实播放：把 [PlayerController] 的状态翻译成 domain 的 [NowPlaying]，把 domain 的操作翻译成播放器调用。
 */
@Singleton
class Media3PlaybackRepository @Inject constructor(
    private val player: PlayerController,
) : PlaybackRepository {

    override val nowPlaying: Flow<NowPlaying?> =
        player.state.map { it.toNowPlaying() }.distinctUntilChanged()

    override suspend fun play(item: EpisodeWithPodcast, startPositionMs: Long) {
        player.setMedia(item.toPlayerMedia(), startPositionMs, playWhenReady = true)
    }

    override suspend fun togglePlayPause() {
        val state = player.state.value
        when {
            state.media == null -> Unit
            state.isEnded -> {
                player.seekTo(0)
                player.play()
            }
            // 用 playWhenReady 而不是 isPlaying 判断：缓冲中按钮显示的是"暂停"，按下应该暂停
            state.playWhenReady -> player.pause()
            else -> player.play()
        }
    }

    private suspend fun seekTo(positionMs: Long) {
        val state = player.state.value
        if (state.media == null) return
        val max = if (state.durationMs > 0) state.durationMs else Long.MAX_VALUE
        player.seekTo(positionMs.coerceIn(0, max))
    }

    override suspend fun seekBy(seconds: Int) {
        seekTo(player.state.value.positionMs + seconds * 1_000L)
    }
}

private const val TAG = "Media3PlaybackRepo"

internal fun EpisodeWithPodcast.toPlayerMedia(): PlayerMedia = PlayerMedia(
    episodeId = episode.id,
    podcastId = podcast.id,
    title = episode.title,
    podcastTitle = podcast.title,
    artworkUrl = podcast.artworkUrl,
    audioUrl = episode.audioUrl,
    durationMs = episode.durationMs,
)

internal fun PlayerState.toNowPlaying(): NowPlaying? {
    val media = media ?: return null
    return NowPlaying(
        episodeId = media.episodeId,
        podcastId = media.podcastId,
        episodeTitle = media.title,
        podcastTitle = media.podcastTitle,
        artworkUrl = media.artworkUrl,
        positionMs = positionMs,
        durationMs = durationMs,
        speed = speed,
        isPlaying = playWhenReady && !isEnded,
    )
}