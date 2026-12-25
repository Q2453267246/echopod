package com.echopod.presentation.feature.home

import androidx.compose.runtime.Immutable
import com.echopod.core.common.message.UiMessage
import com.echopod.core.common.time.RelativeTime
import com.echopod.core.designsystem.component.EpisodeStatus
import java.time.LocalDate

/**
 * 首页界面状态。只放"算好的值"，不放拼好的文字：
 * 文字需要字符串资源，由 [HomeScreen] 拼；这样 ViewModel 不依赖 Context，可以在 JVM 单测中验证。
 *
 * @param today 页头日期"11月24日"。
 * @param updatedPodcastCount 页头"N 个节目有更新"；为 0 时只显示日期。
 * @param newEpisodeCount Expanded 详情栏标题右侧"N 集未听"：最新更新里 [HomeEpisode.isNew] 的数量。
 * @param continueListening 继续收听；null 时不显示这一区块。
 * @param isRefreshing 正在下拉刷新（显示刷新指示器）。
 * @param selectedPodcastId Expanded 右栏选中的节目，null 时显示最新更新。
 * @param refreshMessage 全部刷新失败时待展示的提示，显示后清除。
 */
@Immutable
data class HomeUiState(
    val isLoading: Boolean = true,
    val today: LocalDate? = null,
    val updatedPodcastCount: Int = 0,
    val newEpisodeCount: Int = 0,
    val continueListening: HomeContinueListening? = null,
    val subscriptions: List<HomeSubscription> = emptyList(),
    val latestEpisodes: List<HomeEpisode> = emptyList(),
    val isRefreshing: Boolean = false,
    val refreshMessage: UiMessage? = null,
    val selectedPodcastId: String? = null,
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
    val artworkUrl: String? = null
)

/**
 * "最新更新"中的一集。
 *
 * @param remainingMinutes 正在听（有进度且未听完）时为剩余分钟数，元信息显示"剩余 12 分"；否则 null，显示时长。
 * @param listenProgress 收听进度 0f..1f，规则同 [remainingMinutes]。
 * @param isNew 新单集（Expanded 元信息前的更新圆点）：节目有更新、这一集是节目最新的一集、还没听过。
 * @param isPlaying 正在播的就是这一集（右侧按钮显示暂停）；暂停中为 false，但 [status] 仍是"播放中"。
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
    val isNew: Boolean = false,
    val isPlaying: Boolean = false,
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
    val isPlaying: Boolean = false
)

/** 首页的用户操作。导航类事件由 [HomeRoute] 转给外层，ViewModel 暂时不需要处理事件。 */
sealed interface HomeEvent {

    /** 下拉刷新：由 [HomeViewModel] 处理，其余事件都由 HomeRoute 转给外层。 */
    data object Refresh : HomeEvent

    data object RefreshMessageShown : HomeEvent

    /**
     * 导入播客：Compact 页头的"导入"按钮、无订阅时引导里的"导入播客"按钮。
     * 打开导入对话框（Medium / Expanded 的导入入口是 Rail 顶部的 +，不经过首页）。
     */
    data object ImportClicked : HomeEvent

    /**
     * 搜索：Compact 页头的圆形搜索按钮、Medium / Expanded 的搜索框。
     * 首页不输入文字，切到"发现" Tab，搜索框在那里（设计稿链接到 Discover.dc.html）。
     */
    data object SearchClicked : HomeEvent

    /** "我的订阅"右上角的"全部 N ›"：切到"订阅" Tab。 */
    data object AllSubscriptionsClicked : HomeEvent

    // ---- 内容点击 ----

    /**
     * 点"我的订阅"里的某个节目：Compact / Medium 由 HomeRoute 打开节目详情页；
     * Expanded 由 [HomeViewModel] 记下选中的节目，右栏换成节目详情。
     */
    data class PodcastClicked(val podcastId: String) : HomeEvent

    /** Expanded 右栏节目详情的关闭按钮（或在详情里取消订阅后）：右栏回到"最新更新"。 */
    data object PodcastPaneClosed : HomeEvent

    /**
     * 点"最新更新"里的某一集（Compact 列表行、Medium 卡片、Expanded 右栏行）：打开单集详情（第 6 周）。
     * 只是查看，不开始播放；播放用 [PlayEpisodeClicked]。
     */
    data class EpisodeClicked(val episodeId: String) : HomeEvent

    /** Compact"最新更新"行右侧的下载键：下载这一集（第 8 周离线下载）。Medium / Expanded 没有下载键。 */
    data class DownloadClicked(val episodeId: String) : HomeEvent

    /**
     * 点"继续收听"卡片的封面或文字（不含播放键）：打开这一集的单集详情（第 6 周，设计稿 EpisodeDetail.dc.html）。
     */
    data class ContinueListeningClicked(val episodeId: String) : HomeEvent

    // ---- 播放：阶段 4 接入 Media3 后由 ViewModel / 播放 UseCase 处理，HomeRoute 暂不处理 ----

    /**
     * "继续收听"卡片的播放键：对正在听的这一集暂停 / 继续，从上次的位置接着播。
     * 不换集；换一集播放用 [PlayEpisodeClicked]。
     */
    data class TogglePlayClicked(val episodeId: String) : HomeEvent

    /**
     * Expanded 右栏"最新更新"每一行的描边播放键：开始播放这一集，会替换当前正在播的单集。
     * 只有 Expanded 有这个键（Compact 是下载键，Medium 卡片没有按钮）。
     */
    data class PlayEpisodeClicked(val episodeId: String) : HomeEvent
}
