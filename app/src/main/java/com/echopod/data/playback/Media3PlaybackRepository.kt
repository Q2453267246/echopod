package com.echopod.data.playback

import android.util.Log
import com.echopod.data.playback.player.PlayerController
import com.echopod.data.playback.player.PlayerMedia
import com.echopod.data.playback.player.PlayerState
import com.echopod.di.ApplicationScope
import com.echopod.domain.playback.model.NowPlaying
import com.echopod.domain.playback.repository.PlaybackRepository
import com.echopod.domain.podcast.model.EpisodeWithPodcast
import com.echopod.domain.podcast.repository.EpisodeRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock

/**
 * 真实播放：把 [PlayerController] 的状态翻译成 domain 的 [NowPlaying]，把 domain 的操作翻译成播放器调用。
 *
 * 进度持久化：创建时在 [scope]（应用级，活到进程结束）里一直收集播放器状态，按 [PlaybackProgressTracker]
 */
@Singleton
class Media3PlaybackRepository @Inject constructor(
    private val player: PlayerController,
    private val episodes: EpisodeRepository,
    private val clock: java.time.Clock,
    @ApplicationScope scope: CoroutineScope
) : PlaybackRepository {

    init {
        val tracker = PlaybackProgressTracker()
        scope.launch {
            player.state.collect { state ->
                tracker.onState(state, clock.instant()).forEach { progress ->
                    try {
                        episodes.saveProgress(progress)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "save progress failed: ${progress.episodeId}", e)
                    }
                }
            }
        }
    }

    override val nowPlaying: Flow<NowPlaying?> =
        player.state.map { it.toNowPlaying() }.distinctUntilChanged()

    override suspend fun play(item: EpisodeWithPodcast, startPositionMs: Long) {
        player.setMedia(item.toPlayerMedia(), startPositionMs, playWhenReady = true)
    }

    override suspend fun restore(
        item: EpisodeWithPodcast,
        startPositionMs: Long
    ): Boolean =
        player.loadIfEmpty(item.toPlayerMedia(), startPositionMs = startPositionMs)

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

    override suspend fun seekTo(positionMs: Long) {
        val state = player.state.value
        if (state.media == null) return
        val max = if (state.durationMs > 0) state.durationMs else Long.MAX_VALUE
        player.seekTo(positionMs.coerceIn(0, max))
    }

    override suspend fun seekBy(seconds: Int) {
        seekTo(player.state.value.positionMs + seconds * 1_000L)
    }

    override suspend fun setSpeed(speed: Float) {
        player.setSpeed(speed)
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
    episodeNumber = episode.number,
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
        episodeNumber = media.episodeNumber,
    )
}
