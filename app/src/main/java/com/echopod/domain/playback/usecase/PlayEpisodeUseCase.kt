package com.echopod.domain.playback.usecase

import com.echopod.domain.playback.repository.PlaybackRepository
import com.echopod.domain.podcast.repository.EpisodeRepository
import com.echopod.domain.settings.repository.SettingsRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

class PlayEpisodeUseCase @Inject constructor(
    private val episodes: EpisodeRepository,
    private val playback: PlaybackRepository,
    private val settings: SettingsRepository,
) {
    /**
     * 播放一集。
     *
     * @param startPositionMs 点章节时传：跳到这里并播放。null（点播放键）时，正在播的就是这一集则暂停 / 继续，
     *   换集则从存档位置接着听。
     * @return 单集不存在时为 false。
     */
    suspend operator fun invoke(episodeId: String, startPositionMs: Long? = null): Boolean {
        if (playback.nowPlaying.first()?.episodeId == episodeId) {
            if (startPositionMs == null) playback.togglePlayPause() else playFrom(startPositionMs)
            return true
        }
        val item = episodes.getEpisode(episodeId)?: return false
        val progress = item.episode.progress
        val start = startPositionMs
            ?: if (progress == null || progress.isCompleted) 0L else progress.positionMs
        playback.play(item, start)
        playback.setSpeed(settings.settings.first().defaultSpeed)
        return true
    }

    /** 先跳转再看要不要播放：播完时 togglePlayPause 会回到开头，跳转之后就不是播完状态了。 */
    private suspend fun playFrom(positionMs: Long) {
        playback.seekTo(positionMs)
        if (playback.nowPlaying.first()?.isPlaying == false) playback.togglePlayPause()
    }
}
