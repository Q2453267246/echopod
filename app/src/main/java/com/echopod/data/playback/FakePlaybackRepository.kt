package com.echopod.data.playback

import com.echopod.domain.playback.model.NowPlaying
import com.echopod.domain.playback.model.SleepTimer
import com.echopod.domain.playback.model.SleepTimerOption
import com.echopod.domain.playback.repository.PlaybackRepository
import com.echopod.domain.podcast.model.EpisodeWithPodcast
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 内存里的播放状态，不出声。第 5 周起 App 用 [Media3PlaybackRepository]，这个类只给单测和外壳 UI 测试用
 * （测试宿主不经过 Hilt，也不连接播放服务）。
 *
 * @param initial 初始的正在播放；默认是设计稿里的"夜航电台"，传 null 表示什么都没播。
 */
class FakePlaybackRepository(initial: NowPlaying? = SampleNowPlaying) : PlaybackRepository {

    private val _nowPlaying = MutableStateFlow(initial)

    override val nowPlaying: Flow<NowPlaying?> = _nowPlaying.asStateFlow()

    private val _sleepTimer = MutableStateFlow<SleepTimer>(SleepTimer.Off)
    override val sleepTimer: Flow<SleepTimer> = _sleepTimer.asStateFlow()

    /** 不计时，只记下选择：按分钟的结束时刻固定写成 [java.time.Instant.EPOCH] 之后 N 分钟。 */
    override suspend fun setSleepTimer(option: SleepTimerOption) {
        _sleepTimer.value = when (option) {
            SleepTimerOption.Off -> SleepTimer.Off
            SleepTimerOption.EndOfEpisode -> if (_nowPlaying.value == null) SleepTimer.Off else SleepTimer.EndOfEpisode
            is SleepTimerOption.Minutes -> SleepTimer.At(java.time.Instant.EPOCH.plusSeconds(option.minutes * 60L))
        }
    }

    override suspend fun setSpeed(speed: Float) {
        _nowPlaying.update { it?.copy(speed = speed) }
    }

    override suspend fun play(item: EpisodeWithPodcast, startPositionMs: Long) {
        _nowPlaying.value = NowPlaying(
            episodeId = item.episode.id,
            podcastId = item.podcast.id,
            episodeTitle = item.episode.title,
            podcastTitle = item.podcast.title,
            artworkUrl = item.podcast.artworkUrl,
            positionMs = startPositionMs,
            durationMs = item.episode.durationMs,
            speed = _nowPlaying.value?.speed ?: 1f,
            isPlaying = true,
            episodeNumber = item.episode.number,
        )
    }

    override suspend fun restore(
        item: EpisodeWithPodcast,
        startPositionMs: Long
    ): Boolean {
        if (_nowPlaying.value != null) return false
        play(item, startPositionMs)
        _nowPlaying.update { it?.copy(isPlaying = false) }
        return true
    }

    override suspend fun togglePlayPause() {
        _nowPlaying.update { it?.copy(isPlaying = !it.isPlaying) }
    }

    override suspend fun seekTo(positionMs: Long) {
        _nowPlaying.update { it?.copy(positionMs = positionMs.coerceIn(0, it.durationMs)) }
    }

    override suspend fun seekBy(seconds: Int) {
        val current = _nowPlaying.value ?: return
        seekTo(current.positionMs + seconds * 1_000L)
    }

    companion object {
        /** 设计稿 01-首页 的迷你播放器：40 分钟的一集听到第 17 分钟，1.2 倍速。 */
        val SampleNowPlaying = NowPlaying(
            episodeId = "sample-night-87",
            podcastId = "sample-night",
            episodeTitle = "在深夜写代码的人，都在想些什么",
            podcastTitle = "夜航电台",
            artworkUrl = null,
            positionMs = 17 * 60_000L,
            durationMs = 40 * 60_000L,
            speed = 1.2f,
            isPlaying = true,
        )
    }
}
