package com.echopod.presentation.feature.episode

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
import com.echopod.domain.podcast.model.indexAt
import com.echopod.domain.podcast.usecase.ObserveChapterUseCase
import com.echopod.domain.podcast.usecase.ObserveEpisodeNotesUseCase
import com.echopod.domain.podcast.usecase.ObserveEpisodeUseCase
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Clock

@HiltViewModel(assistedFactory = EpisodeDetailViewModel.Factory::class)
class EpisodeDetailViewModel @AssistedInject constructor(
    @Assisted private val episodeId: String,
    private val savedStateHandle: SavedStateHandle,
    observeEpisode: ObserveEpisodeUseCase,
    observeNotes: ObserveEpisodeNotesUseCase,
    observeNowPlaying: ObserveNowPlayingUseCase,
    observeChapters: ObserveChapterUseCase,
    private val clock: Clock,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(episodeId: String): EpisodeDetailViewModel
    }

    /** 用户选过的页签；没选过时为 null，由映射函数按有没有 Show Notes 决定。 */
    private val selectedTab = savedStateHandle.getStateFlow<EpisodeTab?>(KEY_TAB, null)

    /** 只关心"播放器里是不是这一集、在不在播"，去掉每秒都变的位置，整页不用每秒重算。 */
    private val isPlayingThis = observeNowPlaying()
        .map { nowPlaying -> nowPlaying?.takeIf { it.episodeId == episodeId }?.isPlaying }
        .distinctUntilChanged()

    /** 章节，和正在播第几章。位置每秒都变，换算成序号再去重：跨过章节边界时才更新页面。 */
    private val chapters = combine(
        observeChapters(episodeId),
        observeNowPlaying().map { nowPlaying -> nowPlaying?.takeIf { it.episodeId == episodeId }?.positionMs },
    ) { chapters, positionMs -> chapters to positionMs?.let(chapters::indexAt) }
        .distinctUntilChanged()

    val uiState: StateFlow<EpisodeDetailUiState> =
        combine(
            observeEpisode(episodeId),
            observeNotes(episodeId),
            isPlayingThis,
            selectedTab,
            chapters,
        ) { item, notes, isPlayingThis, tab, (chapters, currentChapterIndex) ->
            buildEpisodeDetailUiState(
                item = item,
                notes = notes,
                isPlayingThis = isPlayingThis,
                selectedTab = tab,
                chapters = chapters,
                currentChapterIndex = currentChapterIndex,
                now = clock.instant(),
                zone = clock.zone,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = EpisodeDetailUiState(),
        )

    fun onEvent(event: EpisodeDetailEvent) {
        when (event) {
            is EpisodeDetailEvent.TabSelected -> savedStateHandle[KEY_TAB] = event.tab
            // 导航、播放由宿主处理
            is EpisodeDetailEvent.PodcastClicked,
            is EpisodeDetailEvent.PlayClicked,
            is EpisodeDetailEvent.ChapterClicked,
            EpisodeDetailEvent.BackClicked -> Unit
        }
    }

    private companion object {
        /** 不能叫 "tab"：导航会把 `EpisodeRoute.tab` 按这个名字放进同一个 SavedStateHandle，类型不同，一读就崩。 */
        const val KEY_TAB = "selectedTab"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
