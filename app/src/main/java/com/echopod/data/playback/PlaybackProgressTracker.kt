package com.echopod.data.playback

import com.echopod.data.playback.player.PlayerState
import com.echopod.domain.playback.model.PlaybackProgress
import java.time.Instant
import kotlin.math.abs

/**
 * 播放进度追踪器：根据播放器状态流的变化，按节流与事件规则计算需要持久化的 [PlaybackProgress] 列表。
 *
 * 保存规则：
 * 1. 这一集**真的播过**之后才写：冷启动恢复、只载入没播放的单集不写（位置本来就是存档里的）；
 * 2. 位置和上次写入的相差 [saveIntervalMs]（默认 10 秒）以上就写：播放中大约 10 秒一次，暂停时拖动、快进快退也会写；
 * 3. 暂停（`playWhenReady` 由 `true` 变 `false`）、播到结尾时马上写；
 * 4. 换集时先把上一集最后的位置写掉；
 * 5. 位置达到 95% 或播到结尾时记为听完（[PlaybackProgress.isCompleted]）。
 *
 * 进程被杀时最多丢 10 秒左右的进度。
 *
 * @property saveIntervalMs 触发保存所需的最小播放位置变化阈值（毫秒），默认为 [DEFAULT_SAVE_INTERVAL_MS]。
 */
internal class PlaybackProgressTracker(private val saveIntervalMs: Long = DEFAULT_SAVE_INTERVAL_MS) {

    /**
     * 上一次调用 [onState] 时接收到的播放器状态快照，用于对比判断是否发生换集、暂停或播放结束。
     */
    private var last: PlayerState? = null

    /**
     * 当前单集上一次生成保存记录时的播放位置（毫秒）；尚未保存过或切换单集后为 `null`。
     */
    private var lastSavedPositionMs: Long? = null

    /**
     * 标记当前单集是否至少实际播放过一次（即出现过 `isPlaying == true`）。
     * 用于避免仅加载/恢复历史状态但未真正播放的单集被重复写入。
     */
    private var played = false

    /**
     * 接收最新的播放器状态快照，并计算本次状态变化需要持久化的播放进度记录。
     *
     * 返回值可能包含 0 条、1 条或 2 条记录：
     * - 0 条：未达到保存条件，或当前单集尚未真正播放；
     * - 1 条：当前单集触发了暂停、播完或位移达到阈值，或切集/清空时仅补存了上一集进度；
     * - 2 条：从已播放的上一集切换到新单集且新单集已处于播放中（先补存上一集，再记录新单集）。
     *
     * @param state 最新的播放器状态快照。
     * @param now 当前时间戳，用于填充生成的 [PlaybackProgress.lastPlayedAt]。
     * @return 本次需要持久化的 [PlaybackProgress] 列表（按发生顺序排列）。
     */
    fun onState(state: PlayerState, now: Instant): List<PlaybackProgress> {
        val saves = mutableListOf<PlaybackProgress>()
        val previous = last
        last = state

        val previousMedia = previous?.media
        val switched = previousMedia != null && previousMedia.episodeId != state.media?.episodeId
        if (switched) {
            if (played) saves += previous.toProgress(now)
            played = false
            lastSavedPositionMs = null
        }

        if (state.media == null) return saves
        if (state.isPlaying) played = true
        if (!played) return saves

        val sameEpisode = !switched && previousMedia != null
        val paused = sameEpisode && previous.playWhenReady && !state.playWhenReady
        val ended = state.isEnded && previous?.isEnded != true
        val moved = lastSavedPositionMs?.let { abs(state.positionMs - it) >= saveIntervalMs } ?: true
        if (paused || ended || moved) {
            saves += state.toProgress(now)
            lastSavedPositionMs = state.positionMs
        }
        return saves
    }

    /**
     * 将当前非空媒体的 [PlayerState] 转换为可持久化的 [PlaybackProgress] 领域模型。
     *
     * 当播放器已到达结尾（[PlayerState.isEnded]）或播放进度达到 95%（[PlaybackProgress.isCompleted]）时，
     * 会将 `isCompleted` 标记为 `true`。
     *
     * @param now 记录为最近播放时间的时间戳。
     * @return 对应的 [PlaybackProgress] 实例。
     * @throws IllegalArgumentException 当 [PlayerState.media] 为 `null` 时抛出。
     */
    private fun PlayerState.toProgress(now: Instant): PlaybackProgress {
        val episodeId = requireNotNull(media).episodeId
        return PlaybackProgress(
            episodeId = episodeId,
            positionMs = positionMs,
            isCompleted = isEnded || PlaybackProgress.isCompleted(positionMs, durationMs),
            lastPlayedAt = now,
        )
    }

    companion object {
        /**
         * 默认的进度保存位置间隔阈值：10,000 毫秒（10 秒）。
         */
        const val DEFAULT_SAVE_INTERVAL_MS = 10_000L
    }
}

/** 还在开头、不到一次写库间隔。这样的进度不能覆盖已经记下的"听完"，见 `Media3PlaybackRepository.save`。 */
internal fun PlaybackProgress.isBriefStart(): Boolean =
    !isCompleted && positionMs < PlaybackProgressTracker.DEFAULT_SAVE_INTERVAL_MS
