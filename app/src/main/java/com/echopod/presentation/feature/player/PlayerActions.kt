package com.echopod.presentation.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.domain.playback.model.SleepTimer
import com.echopod.domain.playback.model.SleepTimerOption
import com.echopod.presentation.shell.formatSpeed
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 倍速、定时两个按钮的样式。
 * - [Labeled]：Compact，上面是"1.2x"或月亮图标、下面一行小字（08-全屏播放器）；
 * - [Pill]：Medium / Expanded，48dp 高的圆角按钮（10-播放器-竖向、05-展开-横向播放器双栏）。
 */
internal enum class PlayerActionStyle { Labeled, Pill }

/**
 * 倍速 + 定时（路线图阶段 4 第 6、7 项）。下载、队列、简介、收藏要等后面的阶段，先不画。
 *
 * - 倍速：点一下换下一档（1.0 → 1.2 → 1.5 → 1.8 → 2.0 → 0.8 → 1.0），不弹菜单：最常用的几档点一两下就到；
 * - 定时：点开菜单选 关闭 / 15 / 30 / 60 分钟 / 本集结束。开着时按钮显示"23:40 停"或"本集结束"，
 *   显示结束时刻而不是倒数：不用每秒重组，锁屏回来一眼也能看懂。
 */
@Composable
internal fun PlayerActions(
    speed: Float,
    sleepTimer: SleepTimer,
    onEvent: (PlayerEvent) -> Unit,
    style: PlayerActionStyle,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(if (style == PlayerActionStyle.Labeled) 32.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpeedButton(speed = speed, style = style, onClick = { onEvent(PlayerEvent.CycleSpeed) })
        SleepTimerButton(
            sleepTimer = sleepTimer,
            style = style,
            onSelect = { onEvent(PlayerEvent.SetSleepTimer(it)) },
        )
    }
}

@Composable
private fun SpeedButton(speed: Float, style: PlayerActionStyle, onClick: () -> Unit) {
    val colors = EchoPodTheme.colors
    val value = stringResource(R.string.player_speed_value, formatSpeed(speed))
    val description = stringResource(R.string.player_speed_description, formatSpeed(speed))
    ActionButton(
        style = style,
        description = description,
        onClick = onClick,
        label = stringResource(R.string.player_speed),
    ) {
        Text(
            text = value,
            style = if (style == PlayerActionStyle.Labeled) {
                EchoPodTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            } else {
                EchoPodTheme.typography.labelLarge
            },
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun SleepTimerButton(sleepTimer: SleepTimer, style: PlayerActionStyle, onSelect: (SleepTimerOption) -> Unit) {
    val colors = EchoPodTheme.colors
    var menuOpen by remember { mutableStateOf(false) }
    val state = sleepTimerLabel(sleepTimer)
    val title = stringResource(R.string.player_sleep_timer)
    Box {
        ActionButton(
            style = style,
            description = if (state != null) "$title：$state" else title,
            onClick = { menuOpen = true },
            label = state ?: title,
            labelActive = state != null,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    painterResource(R.drawable.ic_timer),
                    contentDescription = null,
                    tint = if (state != null) colors.brand else colors.textPrimary,
                    modifier = Modifier.size(24.dp),
                )
                // 圆角按钮没有下面那行小字，开着定时把状态写在图标右边
                if (style == PlayerActionStyle.Pill && state != null) {
                    Text(state, style = EchoPodTheme.typography.labelMedium, color = colors.brand)
                }
            }
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            containerColor = colors.card,
        ) {
            SleepTimerOption.choices.forEach { option ->
                DropdownMenuItem(
                    text = { Text(sleepTimerOptionLabel(option), style = EchoPodTheme.typography.bodyLarge) },
                    onClick = {
                        menuOpen = false
                        onSelect(option)
                    },
                    colors = MenuDefaults.itemColors(textColor = colors.textPrimary),
                )
            }
        }
    }
}

/**
 * 两种样式共用的按钮外壳：至少 48×48dp 的点按区域，整体一个无障碍节点（读 [description]）。
 *
 * @param label 只在 [PlayerActionStyle.Labeled] 下显示的那行小字。
 */
@Composable
private fun ActionButton(
    style: PlayerActionStyle,
    description: String,
    onClick: () -> Unit,
    label: String,
    labelActive: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colors = EchoPodTheme.colors
    val semantics = Modifier.clearAndSetSemantics {
        contentDescription = description
        role = Role.Button
    }
    when (style) {
        PlayerActionStyle.Labeled -> Column(
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .then(semantics)
                .defaultMinSize(minWidth = 64.dp, minHeight = 56.dp)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) { content() }
            Text(
                text = label,
                style = EchoPodTheme.typography.bodySmall,
                color = if (labelActive) colors.brand else colors.textSecondary,
            )
        }
        PlayerActionStyle.Pill -> Box(
            Modifier
                .clip(RoundedCornerShape(24.dp))
                .background(colors.card)
                .clickable(onClick = onClick)
                .then(semantics)
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}

/** 定时开着时的状态文字（"23:40 停" / "本集结束"）；关着时为 null。 */
@Composable
private fun sleepTimerLabel(sleepTimer: SleepTimer): String? = when (sleepTimer) {
    SleepTimer.Off -> null
    SleepTimer.EndOfEpisode -> stringResource(R.string.player_sleep_timer_end_of_episode)
    is SleepTimer.At -> stringResource(
        R.string.player_sleep_timer_until,
        EndTimeFormatter.format(sleepTimer.endsAt.atZone(ZoneId.systemDefault())),
    )
}

@Composable
private fun sleepTimerOptionLabel(option: SleepTimerOption): String = when (option) {
    SleepTimerOption.Off -> stringResource(R.string.player_sleep_timer_off)
    SleepTimerOption.EndOfEpisode -> stringResource(R.string.player_sleep_timer_end_of_episode)
    is SleepTimerOption.Minutes -> stringResource(R.string.player_sleep_timer_minutes, option.minutes)
}

private val EndTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
