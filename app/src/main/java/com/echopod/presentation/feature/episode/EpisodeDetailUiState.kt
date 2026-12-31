package com.echopod.presentation.feature.episode

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.echopod.R
import com.echopod.core.common.time.RelativeTime
import com.echopod.domain.podcast.model.Chapter

/**
 * 单集详情的界面状态。加载完 [header] 仍为 null：显示"找不到这一集"。
 *
 * @param durationMs 单集时长；未知时为 0。正文里超过它的时间不可点。
 * @param currentChapterIndex 播放器里是这一集时，正在播第几章（从 0 开始）；否则为 null。
 */
@Immutable
data class EpisodeDetailUiState(
    val isLoading: Boolean = true,
    val header: EpisodeHeader? = null,
    val playState: EpisodePlayState = EpisodePlayState.Play,
    val tab: EpisodeTab = EpisodeTab.ShowNotes,
    val summary: String = "",
    val durationMs: Long = 0,
    val showNotesHtml: String? = null,
    val chapters: List<Chapter> = emptyList(),
    val currentChapterIndex: Int? = null,
) {
    val isNotFound: Boolean get() = !isLoading && header == null

    /** 要显示的页签：没有章节时不显示"章节"。 */
    val tabs: List<EpisodeTab>
        get() = if (chapters.isEmpty()) EpisodeTab.entries - EpisodeTab.Chapters else EpisodeTab.entries
}

/**
 * 头部信息。feed 里缺的字段为 null，界面不显示那一段。
 *
 * @param published 发布日期；feed 里的日期无法解析时为 null。
 * @param durationMinutes 时长（分钟）；未知时为 null。
 * @param sizeMb 文件大小，已经格式化成"35.2"；未知时为 null。
 */
@Immutable
data class EpisodeHeader(
    val episodeId: String,
    val podcastId: String,
    val podcastTitle: String,
    val artworkUrl: String?,
    val title: String,
    val number: Int?,
    val published: RelativeTime.Date?,
    val durationMinutes: Int?,
    val sizeMb: String?,
)

/** 播放按钮的三种样子。 */
enum class EpisodePlayState {
    /** 没听过，或已经听完。 */
    Play,

    /** 听到一半，或正是播放器里暂停着的那一集。 */
    Resume,

    /** 正在播这一集。 */
    Pause,
}

/** 页签，枚举顺序即显示顺序。[Chapters] 的文字带章节数（"章节 5"）。 */
enum class EpisodeTab(@param:StringRes val labelRes: Int) {
    Summary(R.string.player_tab_summary),
    ShowNotes(R.string.episode_tab_show_notes),
    Chapters(R.string.episode_tab_chapters),
}

sealed interface EpisodeDetailEvent {
    data object BackClicked : EpisodeDetailEvent

    /** 点封面或节目名：打开节目详情，由宿主处理。 */
    data class PodcastClicked(val podcastId: String) : EpisodeDetailEvent

    /** 播放 / 继续 / 暂停，都交给外壳的同一个播放入口。 */
    data class PlayClicked(val episodeId: String) : EpisodeDetailEvent

    /** 点章节，或简介、Show Notes 正文里的时间：从 [startMs] 开始播，也交给外壳。 */
    data class ChapterClicked(val episodeId: String, val startMs: Long) : EpisodeDetailEvent

    data class TabSelected(val tab: EpisodeTab) : EpisodeDetailEvent
}
