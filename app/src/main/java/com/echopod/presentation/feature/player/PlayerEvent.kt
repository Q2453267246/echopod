package com.echopod.presentation.feature.player

import com.echopod.domain.playback.model.SleepTimerOption

/** 全屏播放器的用户操作。外壳（EchoPodApp）把它们转成 MainShellEvent。 */
sealed interface PlayerEvent {
    /** 左上角收起按钮。系统返回由外壳的 BackHandler 处理。 */
    data object Close : PlayerEvent

    data object TogglePlay : PlayerEvent

    data object SeekBack : PlayerEvent

    data object SeekForward : PlayerEvent

    /** 拖动进度条松手的位置。 */
    data class SeekTo(val positionMs: Long) : PlayerEvent

    /** 点章节，或简介里的时间：跳到 [startMs]；暂停着也开始播，和单集详情里点章节一样。 */
    data class ChapterClicked(val episodeId: String, val startMs: Long) : PlayerEvent

    data object Previous : PlayerEvent

    data object Next : PlayerEvent

    /** 倍速按钮：换下一档。 */
    data object CycleSpeed : PlayerEvent

    /** 定时菜单里选了一项。 */
    data class SetSleepTimer(val option: SleepTimerOption) : PlayerEvent
}
