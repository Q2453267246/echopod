package com.echopod.presentation.feature.episode

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.echopod.R
import com.echopod.core.common.time.RelativeTime

/** 单集详情的界面状态。加载完 [header] 仍为 null：显示"找不到这一集"。 */
@Immutable
data class EpisodeDetailUiState(
    val isLoading: Boolean = true,
    val header: EpisodeHeader? = null,
    val playState: EpisodePlayState = EpisodePlayState.Play,
    val tab: EpisodeTab = EpisodeTab.ShowNotes,
    val summary: String = "",
    val showNotesHtml: String? = null,
) {
    val isNotFound: Boolean get() = !isLoading && header == null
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

/** 页签，枚举顺序即显示顺序。章节（周二）加在最后。 */
enum class EpisodeTab(@param:StringRes val labelRes: Int) {
    Summary(R.string.player_tab_summary),
    ShowNotes(R.string.episode_tab_show_notes),
}

sealed interface EpisodeDetailEvent {
    data object BackClicked : EpisodeDetailEvent

    /** 点封面或节目名：打开节目详情，由宿主处理。 */
    data class PodcastClicked(val podcastId: String) : EpisodeDetailEvent

    /** 播放 / 继续 / 暂停，都交给外壳的同一个播放入口。 */
    data class PlayClicked(val episodeId: String) : EpisodeDetailEvent

    data class TabSelected(val tab: EpisodeTab) : EpisodeDetailEvent
}
