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
    suspend operator fun invoke(episodeId:String): Boolean {
        if (playback.nowPlaying.first()?.episodeId == episodeId) {
            playback.togglePlayPause()
            return true
        }
        val item = episodes.getEpisode(episodeId)?: return false
        val progress = item.episode.progress
        val start = if (progress == null || progress.isCompleted) 0L else progress.positionMs
        playback.play(item, start)
        playback.setSpeed(settings.settings.first().defaultSpeed)
        return true
    }
}
