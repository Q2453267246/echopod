package com.echopod.data.playback

import android.util.Log
import com.echopod.data.playback.player.PlayerController
import com.echopod.data.playback.player.PlayerMedia
import com.echopod.data.playback.player.PlayerState
import com.echopod.di.ApplicationScope
import com.echopod.domain.playback.model.NowPlaying
import com.echopod.domain.playback.model.PlaybackProgress
import com.echopod.domain.playback.model.SleepTimer
import com.echopod.domain.playback.model.SleepTimerOption
import com.echopod.domain.playback.repository.PlaybackRepository
import com.echopod.domain.podcast.model.EpisodeWithPodcast
import com.echopod.domain.podcast.repository.EpisodeRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 真实播放：把 [PlayerController] 的状态翻译成 domain 的 [NowPlaying]，把 domain 的操作翻译成播放器调用。
 *
 * 进度持久化：创建时在 [scope]（应用级，活到进程结束）里一直收集播放器状态，按 [PlaybackProgressTracker] 的规则保存进度。
 * 定时任务也使用该作用域，收起播放器后仍然生效。
 */
@Singleton
class Media3PlaybackRepository @Inject constructor(
    private val player: PlayerController,
    private val episodes: EpisodeRepository,
    private val clock: java.time.Clock,
    @ApplicationScope private val scope: CoroutineScope
) : PlaybackRepository {

    private val _sleepTimer = MutableStateFlow<SleepTimer>(SleepTimer.Off)
    override val sleepTimer: StateFlow<SleepTimer> = _sleepTimer.asStateFlow()
    private var sleepTimerJob: Job? = null

    init {
        val tracker = PlaybackProgressTracker()
        scope.launch {
            player.state.collect { state ->
                tracker.onState(state, clock.instant()).forEach { progress ->
                    try {
                        save(progress)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "save progress failed: ${progress.episodeId}", e)
                    }
                }
            }
        }
    }

    /**
     * 写库。已听完的单集从头播、还不到 10 秒时不写：误点一下、播完后又碰到播放键，都不会把"听完"改回"没听完"。
     *
     * 只有开头这几秒才多查一次库，平时约 10 秒一次的写入不查。
     */
    private suspend fun save(progress: PlaybackProgress) {
        if (progress.isBriefStart() && isSavedAsCompleted(progress.episodeId)) return
        episodes.saveProgress(progress)
    }

    private suspend fun isSavedAsCompleted(episodeId: String): Boolean =
        episodes.getEpisode(episodeId)?.episode?.progress?.isCompleted == true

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

    /**
     * - 按分钟：[delay] 到点后暂停（用协程计时而不是读 [clock]，单测可以用虚拟时间快进）；显示用的结束时刻来自 [clock]；
     * - 本集结束：等到播放器播完，或者换成了别的单集（第 6 周自动播下一集时，在下一集开始前停下）。
     */
    override suspend fun setSleepTimer(option: SleepTimerOption) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        val episodeId = player.state.value.media?.episodeId
        when {
            option is SleepTimerOption.Minutes -> {
                _sleepTimer.value = SleepTimer.At(clock.instant().plusSeconds(option.minutes * 60L))
                sleepTimerJob = scope.launch {
                    delay(option.minutes * 60_000L)
                    fireSleepTimer()
                }
            }
            option is SleepTimerOption.EndOfEpisode && episodeId != null -> {
                _sleepTimer.value = SleepTimer.EndOfEpisode
                sleepTimerJob = scope.launch {
                    player.state.first { it.isEnded || it.media?.episodeId != episodeId }
                    fireSleepTimer()
                }
            }
            else -> _sleepTimer.value = SleepTimer.Off
        }
    }

    private suspend fun fireSleepTimer() {
        player.pause()
        _sleepTimer.value = SleepTimer.Off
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
