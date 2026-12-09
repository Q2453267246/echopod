package com.echopod.presentation.feature.importing

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.echopod.core.common.result.DataResult
import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.usecase.PreviewFeedUseCase
import com.echopod.domain.podcast.usecase.SubscribeUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import javax.inject.Inject

@HiltViewModel
class ImportViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val previewFeed: PreviewFeedUseCase,
    private val subscribe: SubscribeUseCase,
    private val clock: Clock
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ImportUiState(
            segment = savedStateHandle.get<String>(KEY_SEGMENT)
                ?.let { name -> ImportSegment.entries.find { it.name == name } }
                ?: ImportSegment.RssUrl,
            input = savedStateHandle[KEY_INPUT] ?: ""
        ),
    )
    val uiState: StateFlow<ImportUiState> = _uiState.asStateFlow()

    private var preview: FeedPreview? = null
    private var job: Job? = null

    fun onEvent(event: ImportEvent) {
        when (event) {
            ImportEvent.Dismissed -> reset()
            is ImportEvent.InputChanged -> changeInput(event.text)
            is ImportEvent.Pasted -> {
                changeInput(event.text.trim())
                requestPreview()
            }
            ImportEvent.PreviewRequested, ImportEvent.Retry -> requestPreview()
            is ImportEvent.SegmentSelected -> selectSegment(event.segment)
            ImportEvent.Subscribe -> subscribePreview()
        }
    }

    private fun selectSegment(segment: ImportSegment) {
        if (!segment.isAvailable) return
        savedStateHandle[KEY_SEGMENT] = segment.name
        _uiState.update { it.copy(segment = segment) }
    }

    private fun changeInput(text: String) {
        savedStateHandle[KEY_INPUT] = text
        val phase = _uiState.value.phase
        if (phase is ImportPhase.Preview && phase.isSubscribing) {
            // 正在写库时不打断订阅，只更新输入
            _uiState.update { it.copy(input = text) }
            return
        }
        cancelAndClearPreview()
        _uiState.update { it.copy(input = text, phase = ImportPhase.Idle) }
    }

    private fun requestPreview() {
        val input = _uiState.value.input
        if (input.isBlank()) return
        cancelAndClearPreview()
        _uiState.update { it.copy(phase = ImportPhase.Loading) }
        job = viewModelScope.launch {
            val phase = when (val result = previewFeed(input)) {
                is DataResult.Success -> {
                    preview = result.data
                    ImportPhase.Preview(result.data.toCard(clock.instant(), clock.zone))
                }

                is DataResult.Failure -> ImportPhase.Error(result.error.toUiMessage())
            }
            _uiState.update { it.copy(phase = phase) }
        }
    }

    private fun subscribePreview() {
        val state = _uiState.value
        val target = preview
        if (!state.canSubscribe || target == null) return
        val phase = state.phase as ImportPhase.Preview
        _uiState.update { it.copy(phase = phase.copy(isSubscribing = true)) }
        job = viewModelScope.launch {
            subscribe(target)
            _uiState.update { it.copy(phase = ImportPhase.Subscribed) }
        }
    }

    private fun cancelAndClearPreview() {
        job?.cancel()
        job = null
        preview = null
    }

    private fun reset() {
        cancelAndClearPreview()
        savedStateHandle.remove<String>(KEY_SEGMENT)
        savedStateHandle.remove<String>(KEY_INPUT)
        _uiState.value = ImportUiState()
    }

    private companion object {
        const val KEY_SEGMENT = "import_segment"
        const val KEY_INPUT = "import_input"
    }

}