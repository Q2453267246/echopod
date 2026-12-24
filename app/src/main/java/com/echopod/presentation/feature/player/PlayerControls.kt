package com.echopod.presentation.feature.player

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.common.time.formatMinutesSeconds
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.core.designsystem.theme.tabularNumbers

/**
 * 快退 / 快进秒数，和迷你播放器、MainShellViewModel 一致。
 * 设置里已经有 skipBackSeconds / skipForwardSeconds，但能改它们的设置页在第 8–9 周，到时一起改成读设置。
 */
internal const val SeekBackSeconds = 15
internal const val SeekForwardSeconds = 30

/**
 * 进度条 + 两端时间（Player.dc.html：轨道 4dp、滑块 16dp，下面"38:12"和"-22:53"）。
 *
 * 拖动时显示手指的位置，松手才跳转（[onSeekTo]）：播放中位置每秒更新，拖动过程中不能被它拉回去。
 * 时长未知时进度条不可拖动。
 *
 * 自定义 thumb / track 的 Slider 重载是实验 API（material3 1.3），换掉默认的 M3 粗轨道才能和设计稿一致。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerSeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    var dragging by remember { mutableStateOf<Float?>(null) }
    val hasDuration = durationMs > 0
    val shownMs = dragging?.toLong() ?: positionMs.coerceIn(0, durationMs.coerceAtLeast(0))
    val seekBarLabel = stringResource(R.string.player_seek_bar)

    Column(modifier.fillMaxWidth()) {
        Slider(
            value = if (hasDuration) shownMs.toFloat() else 0f,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { onSeekTo(it.toLong()) }
                dragging = null
            },
            valueRange = 0f..(if (hasDuration) durationMs.toFloat() else 1f),
            enabled = hasDuration,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = seekBarLabel },
            colors = SliderDefaults.colors(thumbColor = colors.textPrimary, disabledThumbColor = colors.textSecondary),
            // 滑块占 48dp 高（Slider 内部用 requiredSizeIn 按滑块尺寸定高度，外面的 height(48) 不生效），
            // 看得见的只有中间 16dp 的圆点
            thumb = {
                Box(Modifier.size(width = 16.dp, height = 48.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .size(16.dp)
                            .shadow(2.dp, CircleShape)
                            .background(if (hasDuration) colors.textPrimary else colors.textSecondary, CircleShape),
                    )
                }
            },
            track = { sliderState ->
                val range = sliderState.valueRange
                val fraction = ((sliderState.value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.outline),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(fraction)
                            .height(4.dp)
                            .background(colors.textPrimary),
                    )
                }
            },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val timeStyle = EchoPodTheme.typography.bodySmall.tabularNumbers()
            Text(formatMinutesSeconds(shownMs), style = timeStyle, color = colors.textSecondary)
            Text(
                text = stringResource(
                    R.string.player_remaining_time,
                    formatMinutesSeconds((durationMs - shownMs).coerceAtLeast(0)),
                ),
                style = timeStyle,
                color = colors.textSecondary,
            )
        }
    }
}

/**
 * 上一集 · 快退 · 播放 / 暂停 · 快进 · 下一集（Player.dc.html：48 / 56 / 76 / 56 / 48）。
 *
 * @param showEpisodeButtons Expanded 左栏没有上一集 / 下一集（设计稿 05-展开-横向播放器双栏），只有中间三个。
 */
@Composable
internal fun PlayerControls(
    isPlaying: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onEvent: (PlayerEvent) -> Unit,
    modifier: Modifier = Modifier,
    showEpisodeButtons: Boolean = true,
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = if (showEpisodeButtons) Arrangement.SpaceBetween else Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showEpisodeButtons) {
            EpisodeButton(R.drawable.ic_previous, stringResource(R.string.player_previous), hasPrevious) {
                onEvent(PlayerEvent.Previous)
            }
        }
        SkipButton(
            iconRes = R.drawable.ic_skip_back,
            seconds = SeekBackSeconds,
            contentDescription = stringResource(R.string.player_seek_back, SeekBackSeconds),
            onClick = { onEvent(PlayerEvent.SeekBack) },
        )
        PlayPauseButton(
            isPlaying = isPlaying,
            onClick = { onEvent(PlayerEvent.TogglePlay) },
            // 窄屏先给两侧按钮留足触控空间。
            modifier = Modifier.weight(1f, fill = false),
        )
        SkipButton(
            iconRes = R.drawable.ic_skip_forward,
            seconds = SeekForwardSeconds,
            contentDescription = stringResource(R.string.player_seek_forward, SeekForwardSeconds),
            onClick = { onEvent(PlayerEvent.SeekForward) },
        )
        if (showEpisodeButtons) {
            EpisodeButton(R.drawable.ic_next, stringResource(R.string.player_next), hasNext) {
                onEvent(PlayerEvent.Next)
            }
        }
    }
}

/** 76dp 墨色圆形按钮（设计稿是白底：深色封面背景要等阶段 15 取色，现在用 inkButton 令牌）。 */
@Composable
private fun PlayPauseButton(isPlaying: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = EchoPodTheme.colors
    IconButton(
        onClick = onClick,
        modifier = modifier
            .sizeIn(maxWidth = 76.dp)
            .aspectRatio(1f)
            .shadow(8.dp, CircleShape, ambientColor = colors.shadow, spotColor = colors.shadow),
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = colors.inkButton,
            contentColor = colors.onInkButton,
        ),
    ) {
        Icon(
            painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
            contentDescription = stringResource(if (isPlaying) R.string.player_pause else R.string.player_play),
            modifier = Modifier.size(30.dp),
        )
    }
}

@Composable
private fun EpisodeButton(@DrawableRes iconRes: Int, contentDescription: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = EchoPodTheme.colors
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(48.dp),
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = colors.textSecondary,
            disabledContentColor = colors.outline,
        ),
    ) {
        Icon(painterResource(iconRes), contentDescription = contentDescription, modifier = Modifier.size(22.dp))
    }
}

/** 56dp 按钮里 34dp 圆弧箭头 + 居中秒数（和迷你播放器同一套图标，放大）。 */
@Composable
private fun SkipButton(
    @DrawableRes iconRes: Int,
    seconds: Int,
    contentDescription: String,
    onClick: () -> Unit,
    size: Dp = 56.dp,
    iconSize: Dp = 34.dp,
) {
    // 数字是图标的一部分，按图标比例换算（迷你播放器 26dp 图标配 7.5dp 数字），不随系统字体缩放
    val labelSize = with(LocalDensity.current) { (iconSize * (7.5f / 26f)).toSp() }
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(size),
        colors = IconButtonDefaults.iconButtonColors(contentColor = EchoPodTheme.colors.textPrimary),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(iconRes), contentDescription = contentDescription, modifier = Modifier.size(iconSize))
            Text(
                text = seconds.toString(),
                modifier = Modifier
                    .offset(y = 1.dp)
                    .clearAndSetSemantics {},
                style = EchoPodTheme.typography.labelSmall,
                color = EchoPodTheme.colors.textPrimary,
                fontSize = labelSize,
                lineHeight = labelSize,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
