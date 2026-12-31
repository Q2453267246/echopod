package com.echopod.presentation.shell

import androidx.compose.runtime.Immutable
import com.echopod.domain.playback.model.NowPlaying
import com.echopod.domain.playback.model.PlayingContext
import com.echopod.domain.playback.model.SleepTimer
import com.echopod.domain.playback.model.SleepTimerOption
import com.echopod.domain.podcast.model.Chapter

/**
 * 应用外壳的 UI 状态（不可变）。
 *
 * 必须是 data class：StateFlow 依靠 equals 去重，内容相同的新实例不会触发多余的重组；
 * 单测也可以直接用 assertEquals 比较整个状态。
 *
 * @property isImportSheetVisible 导入弹窗是否显示（保存在 SavedStateHandle，折叠/展开、进程回收后仍在）。
 * @property nowPlaying 正在播放的单集；null 表示没有播放内容，不显示迷你播放器。
 * @property notificationPermissionAsked 是否已经问过通知权限（存在设置里），问过就不再弹。
 * @property isPlayerExpanded 全屏播放器是否打开（存在 SavedStateHandle：旋转、折叠展开后还开着）。
 *   没有在播（[nowPlaying] 为 null）时即使为 true 也不显示。
 * @property playingContext 正在播的单集详情和上一集 / 下一集，全屏播放器用。
 * @property sleepTimer 定时关闭的状态，全屏播放器"定时"按钮显示。
 * @property chapters 正在播的单集的章节，全屏播放器用；打开过播放器才会去取，没有章节时为空。
 */
@Immutable
data class MainShellUiState(
    val isImportSheetVisible: Boolean = false,
    val nowPlaying: NowPlaying? = null,
    val notificationPermissionAsked: Boolean = false,
    val isPlayerExpanded: Boolean = false,
    val playingContext: PlayingContext? = null,
    val sleepTimer: SleepTimer = SleepTimer.Off,
    val chapters: List<Chapter> = emptyList(),
)

/** 外壳可接收的用户事件，统一通过 [MainShellViewModel.onEvent] 分发。 */
sealed interface MainShellEvent {
    /** 点击导入入口（Compact 首页按钮或 Rail FAB）。 */
    data object ImportClicked : MainShellEvent

    /** 关闭导入弹窗。 */
    data object ImportDismissed : MainShellEvent

    /** 迷你播放器：播放 / 暂停。 */
    data object TogglePlayback : MainShellEvent

    /** 迷你播放器：快退 15 秒。 */
    data object SeekBack : MainShellEvent

    /** 迷你播放器：快进 30 秒。 */
    data object SeekForward : MainShellEvent

    /**
    * 播放某一集：节目详情、首页、订阅页里所有播放入口都汇到外壳（见 EchoPodApp 的 onPlayEpisode）。
    * 正在播的就是这一集时为播放 / 暂停切换。
    *
    * @param startPositionMs 点章节时传：从这里开始播，不做暂停切换。
    */
    data class PlayEpisode(val episodeId: String, val startPositionMs: Long? = null) : MainShellEvent

    /** 通知权限对话框已经弹过（不管结果），记下来以后不再弹。 */
    data object NotificationPermissionAsked : MainShellEvent

    /** 点迷你播放器：打开全屏播放器。 */
    data object PlayerOpened : MainShellEvent

    /** 全屏播放器的收起按钮、系统返回。 */
    data object PlayerClosed : MainShellEvent

    /** 全屏播放器拖动进度条松手。 */
    data class SeekTo(val positionMs: Long) : MainShellEvent

    /** 全屏播放器：上一集（早一期）。 */
    data object SkipToPrevious : MainShellEvent

    /** 全屏播放器：下一集（晚一期）。 */
    data object SkipToNext : MainShellEvent

    /** 全屏播放器倍速按钮：换下一档（PlaybackSpeed.next），并记进设置。 */
    data object CycleSpeed : MainShellEvent

    /** 全屏播放器定时菜单。 */
    data class SetSleepTimer(val option: SleepTimerOption) : MainShellEvent
}
