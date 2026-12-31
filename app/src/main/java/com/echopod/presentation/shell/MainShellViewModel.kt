package com.echopod.presentation.shell

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.echopod.domain.playback.model.PlaybackSpeed
import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
import com.echopod.domain.playback.usecase.ObservePlayingContextUseCase
import com.echopod.domain.playback.usecase.PlayEpisodeUseCase
import com.echopod.domain.playback.usecase.RestoreLastPlayedUseCase
import com.echopod.domain.playback.usecase.SeekPlaybackUseCase
import com.echopod.domain.playback.usecase.SetPlaybackSpeedUseCase
import com.echopod.domain.playback.usecase.SleepTimerUseCase
import com.echopod.domain.playback.usecase.TogglePlaybackUseCase
import com.echopod.domain.podcast.model.Chapter
import com.echopod.domain.podcast.usecase.ObserveChapterUseCase
import com.echopod.domain.settings.usecase.NotificationPermissionAskedUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 应用外壳的 ViewModel（作用域为 Activity，由 EchoPodApp 中的 hiltViewModel() 获取）。
 *
 * - 导入弹窗是否显示：存在 [SavedStateHandle]，Activity 重建、进程回收后都能恢复；
 * - 正在播放：来自 domain 层的 [ObserveNowPlayingUseCase]，与弹窗状态 combine 成一个 [MainShellUiState]。
 *
 * 创建是恢复上次听的单集
 *
 * 单测不需要 Hilt，直接手动构造：`MainShellViewModel(SavedStateHandle(), ...)`。
 */
@HiltViewModel
class MainShellViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    observeNowPlaying: ObserveNowPlayingUseCase,
    private val togglePlayback: TogglePlaybackUseCase,
    private val seekPlayback: SeekPlaybackUseCase,
    private val playEpisode: PlayEpisodeUseCase,
    private val notificationPermissionAsked: NotificationPermissionAskedUseCase,
    restoreLastPlayed: RestoreLastPlayedUseCase,
    observePlayingContext: ObservePlayingContextUseCase,
    private val setPlaybackSpeed: SetPlaybackSpeedUseCase,
    private val sleepTimer: SleepTimerUseCase,
    observeChapters: ObserveChapterUseCase,
) : ViewModel() {

    init {
        viewModelScope.launch { restoreLastPlayed() }
    }

    private val playerExpanded = savedStateHandle.getStateFlow(KEY_PLAYER_EXPANDED, false)

    /**
     * 正在播的单集 ID 和它的章节。只在全屏播放器打开时去取，不为每次播放多发一个请求。
     * 收起后不清空：收起动画的 300ms 里播放器还看得见。
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val chapters: Flow<Pair<String, List<Chapter>>?> =
        combine(playerExpanded, observeNowPlaying().map { it?.episodeId }, ::Pair)
            .distinctUntilChanged()
            .flatMapLatest { (expanded, episodeId) ->
                if (!expanded || episodeId == null) emptyFlow()
                else observeChapters(episodeId).map { episodeId to it }
            }
            .onStart<Pair<String, List<Chapter>>?> { emit(null) }

    val uiState: StateFlow<MainShellUiState> =
        combine(
            savedStateHandle.getStateFlow(KEY_IMPORT_VISIBLE, false),
            observeNowPlaying(),
            notificationPermissionAsked(),
            playerExpanded,
            combine(observePlayingContext(), sleepTimer(), chapters, ::Triple),
        ) { isImportVisible, nowPlaying, permissionAsked, playerExpanded, (playingContext, timer, chapters) ->
            MainShellUiState(
                isImportSheetVisible = isImportVisible,
                nowPlaying = nowPlaying,
                notificationPermissionAsked = permissionAsked,
                isPlayerExpanded = playerExpanded,
                sleepTimer = timer,
                playingContext = playingContext?.takeIf { it.episode.id == nowPlaying?.episodeId },
                chapters = chapters?.takeIf { (episodeId, _) -> episodeId == nowPlaying?.episodeId }?.second.orEmpty(),
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            // 初始值直接读 SavedStateHandle：进程重建后第一帧就恢复弹窗，避免先隐藏再闪现
            MainShellUiState(
                isImportSheetVisible = savedStateHandle[KEY_IMPORT_VISIBLE] ?: false,
                isPlayerExpanded = savedStateHandle[KEY_PLAYER_EXPANDED] ?: false,
            ),
        )

    fun onEvent(event: MainShellEvent) {
        when (event) {
            MainShellEvent.ImportClicked -> savedStateHandle[KEY_IMPORT_VISIBLE] = true
            MainShellEvent.ImportDismissed -> savedStateHandle[KEY_IMPORT_VISIBLE] = false
            MainShellEvent.TogglePlayback -> viewModelScope.launch { togglePlayback() }
            MainShellEvent.SeekBack -> viewModelScope.launch { seekPlayback(-15) }
            MainShellEvent.SeekForward -> viewModelScope.launch { seekPlayback(30) }
            is MainShellEvent.PlayEpisode ->
                viewModelScope.launch { playEpisode(event.episodeId, event.startPositionMs) }
            MainShellEvent.NotificationPermissionAsked ->
                viewModelScope.launch { notificationPermissionAsked.markAsked() }
            MainShellEvent.PlayerOpened -> savedStateHandle[KEY_PLAYER_EXPANDED] = true
            MainShellEvent.PlayerClosed -> savedStateHandle[KEY_PLAYER_EXPANDED] = false
            is MainShellEvent.SeekTo -> viewModelScope.launch { seekPlayback.seekTo(event.positionMs) }
            MainShellEvent.SkipToPrevious -> skipTo(uiState.value.playingContext?.previousEpisodeId)
            MainShellEvent.SkipToNext -> skipTo(uiState.value.playingContext?.nextEpisodeId)
            MainShellEvent.CycleSpeed -> {
                val current = uiState.value.nowPlaying?.speed ?: return
                viewModelScope.launch { setPlaybackSpeed(PlaybackSpeed.next(current)) }
            }
            is MainShellEvent.SetSleepTimer -> viewModelScope.launch { sleepTimer.set(event.option) }
        }
    }

    /** 换到前后一期：和点单集播放一样（有进度的接着听）。没有前后一期时按钮不可点，这里只防一下。 */
    private fun skipTo(episodeId: String?) {
        episodeId ?: return
        viewModelScope.launch { playEpisode(episodeId) }
    }

    private companion object {
        const val KEY_IMPORT_VISIBLE = "import_visible"
        const val KEY_PLAYER_EXPANDED = "player_expanded"
    }
}
