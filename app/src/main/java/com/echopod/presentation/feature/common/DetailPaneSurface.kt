package com.echopod.presentation.feature.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.echopod.core.designsystem.theme.EchoPodTheme

internal val PaneMiniPlayerMargin = 12.dp

/**
 * 右栏的外壳：`card` 底、左侧 1dp `outline` 分隔线，底部 [miniPlayer] 悬浮在内容上。
 * 内容是"最新更新"或节目详情，两者都要自己在底部留出迷你播放器的高度。
 */
@Composable
internal fun DetailPaneSurface(
    miniPlayer: (@Composable (Modifier) -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = EchoPodTheme.colors
    Box(
        modifier
            .background(colors.card)
            .drawBehind {
                val x = 0.5.dp.toPx()
                drawLine(
                    colors.outline,
                    Offset(x, 0f),
                    Offset(x, size.height),
                    strokeWidth = 1.dp.toPx()
                )
            },
    ) {
        content()
        miniPlayer?.invoke(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(PaneMiniPlayerMargin),
        )
    }
}