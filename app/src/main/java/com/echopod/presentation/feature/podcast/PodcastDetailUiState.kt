package com.echopod.presentation.feature.podcast

import androidx.compose.runtime.Immutable
import com.echopod.core.common.time.RelativeTime
import com.echopod.domain.podcast.model.EpisodeFilter
import com.echopod.domain.podcast.model.UpdateFrequency

/**
 * 节目详情的界面状态。和首页一样只放算好的值，文字由 [PodcastDetailContent] 用字符串资源拼。
 *
 * @param header 节目信息；加载完但节目不存在（或已取消订阅）时为 null，见 [isNotFound]。
 * @param episodes 按 [filter] 过滤后的单集，按发布时间从新到旧。
 * @param latestEpisodeId "播放最新一集"播哪一集（不受筛选影响）；没有单集时为 null，按钮不可点。
 * @param isClosed 取消订阅已完成，页面应该关闭（单独页面返回上一页、栏内回到列表）。
 */
@Immutable
data class PodcastDetailUiState(
    val isLoading: Boolean = true,
    val header: PodcastHeader? = null,
    val filter: EpisodeFilter = EpisodeFilter.All,
    val episodes: List<PodcastEpisodeItem> = emptyList(),
    val latestEpisodeId: String? = null,
    val isDescriptionExpanded: Boolean = false,
    val isUnsubscribeDialogVisible: Boolean = false,
    val isClosed: Boolean = false,
) {
    val isNotFound: Boolean get() = !isLoading && header == null
}

/**
 * 头部："代码与咖啡 / 阿哲 & 小林 / 科技 · 142 集 · 每周更新" + 简介。
 *
 * @param updateFrequency 由最近 10 期的发布间隔推算（[UpdateFrequency.from]），和导入预览一致。
 */
@Immutable
data class PodcastHeader(
    val podcastId: String,
    val title: String,
    val author: String,
    val category: String?,
    val artworkUrl: String?,
    val feedUrl: String,
    val description: String,
    val episodeCount: Int,
    val updateFrequency: UpdateFrequency,
)


/**
 * 单集列表的一行。规则和首页"最新更新"一致：
 * 正在听（有进度、未听完）显示"剩余 N 分"和进度条，听完显示"已播放"，其余显示时长。
 *
 * @param isNew 这次打开详情之前就算"新"的单集（元信息前的更新圆点），见 MarkPodcastViewedUseCase。
 * @param isPlaying 正在播的就是这一集：右侧按钮显示暂停；暂停中为 false。
 */
@Immutable
data class PodcastEpisodeItem(
    val episodeId: String,
    val title: String,
    val published: RelativeTime,
    val durationMinutes: Int,
    val remainingMinutes: Int?,
    val listenProgress: Float?,
    val isPlayed: Boolean,
    val isNew: Boolean,
    val isPlaying: Boolean = false,
)


/** 节目详情的用户操作 */
sealed interface PodcastDetailEvent {

    data class FilterSelected(val filter: EpisodeFilter) : PodcastDetailEvent

    /** 简介"展开 / 收起"。 */
    data object DescriptionToggled : PodcastDetailEvent

    /** 点"已订阅"：弹出取消订阅确认框。 */
    data object SubscribedClicked : PodcastDetailEvent

    data object UnsubscribeConfirmed : PodcastDetailEvent

    data object UnsubscribeDismissed : PodcastDetailEvent

    /** 返回（单独页面）或关闭（栏内）。 */
    data object BackClicked : PodcastDetailEvent

    /** 分享：系统分享面板，内容是 RSS 地址。 */
    data object ShareClicked : PodcastDetailEvent

    data class PlayLatestClicked(val episodeId: String) : PodcastDetailEvent

    /** 点击单个单集item */
    data class EpisodeClicked(val episodeId: String) : PodcastDetailEvent

    /** 点击单集右边的播放按钮 */
    data class PlayEpisodeClicked(val episodeId: String) : PodcastDetailEvent

}
