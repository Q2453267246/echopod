package com.echopod.presentation.feature.home

import androidx.compose.runtime.Immutable
import com.echopod.core.common.time.RelativeTime
import com.echopod.core.designsystem.component.EpisodeStatus
import java.time.LocalDate

/**
 * 首页界面状态。只放"算好的值"，不放拼好的文字：
 * 文字需要字符串资源，由 [HomeScreen] 拼；这样 ViewModel 不依赖 Context，可以在 JVM 单测中验证。
 *
 * @param today 页头日期"11月24日"。
 * @param updatedPodcastCount 页头"N 个节目有更新"；为 0 时只显示日期。
 * @param continueListening 继续收听；null 时不显示这一区块。
 */
@Immutable
data class HomeUiState(
    val isLoading: Boolean = true,
    val today: LocalDate? = null,
    val updatedPodcastCount: Int = 0,
    val continueListening: HomeContinueListening? = null,
    val subscriptions: List<HomeSubscription> = emptyList(),
    val latestEpisodes: List<HomeEpisode> = emptyList(),
) {
    /** 加载完且没有任何订阅：显示导入引导。 */
    val isEmpty: Boolean get() = !isLoading && subscriptions.isEmpty()
}

/** "我的订阅"中的一项。 */
@Immutable
data class HomeSubscription(
    val podcastId: String,
    val title: String,
    val hasUpdate: Boolean,
)

/**
 * "最新更新"中的一集。
 *
 * @param remainingMinutes 正在听（有进度且未听完）时为剩余分钟数，元信息显示"剩余 12 分"；否则 null，显示时长。
 * @param listenProgress 收听进度 0f..1f，规则同 [remainingMinutes]。
 */
@Immutable
data class HomeEpisode(
    val episodeId: String,
    val title: String,
    val podcastTitle: String,
    val published: RelativeTime,
    val durationMinutes: Int,
    val remainingMinutes: Int?,
    val listenProgress: Float?,
    val status: EpisodeStatus,
)


/** "继续收听"卡片。 */
@Immutable
data class HomeContinueListening(
    val episodeId: String,
    val podcastTitle: String,
    val episodeNumber: Int?,
    val title: String,
    val progress: Float,
    val positionMs: Long,
    val durationMs: Long,
    val remainingMinutes: Int,
)

/** 首页的用户操作。导航类事件由 [HomeRoute] 转给外层，ViewModel 暂时不需要处理事件。 */
sealed interface HomeEvent {
    data object ImportClicked : HomeEvent
    data object SearchClicked : HomeEvent
    data object AllSubscriptionsClicked : HomeEvent
    data class PodcastClicked(val podcastId: String) : HomeEvent
    data class EpisodeClicked(val episodeId: String) : HomeEvent
    data class DownloadClicked(val episodeId: String) : HomeEvent
    data class ContinueListeningClicked(val episodeId: String) : HomeEvent
    data class TogglePlayClicked(val episodeId: String) : HomeEvent
}