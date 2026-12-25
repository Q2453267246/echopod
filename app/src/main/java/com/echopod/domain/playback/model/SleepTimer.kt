package com.echopod.domain.playback.model

import java.time.Instant

/**
 * 定时关闭的当前状态（全屏播放器"定时"按钮显示它）。
 *
 * 计时按真实时间走：暂停期间也在倒数（和大多数播客 App 一样，"30 分钟后关"指的是 30 分钟后）。
 */
sealed interface SleepTimer {
    data object Off : SleepTimer

    /** 到 [endsAt] 时暂停。 */
    data class At(val endsAt: Instant) : SleepTimer

    /** 这一集播完（或换到别的单集）时暂停。 */
    data object EndOfEpisode : SleepTimer
}

/** 用户在"定时"菜单里的选择（路线图阶段 4 第 7 项基础版：15 / 30 / 60 分钟、本集结束）。 */
sealed interface SleepTimerOption {
    data object Off : SleepTimerOption

    data class Minutes(val minutes: Int) : SleepTimerOption

    data object EndOfEpisode : SleepTimerOption

    companion object {
        /** 菜单里的顺序。 */
        val choices: List<SleepTimerOption> = listOf(Off, Minutes(15), Minutes(30), Minutes(60), EndOfEpisode)
    }
}
