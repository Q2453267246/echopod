package com.echopod.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.echopod.core.designsystem.theme.EchoPodTheme

/**
 * 收听进度条：轨道 `outline`，已播部分 `brand`，两端全圆角。
 *
 * 高度：继续收听卡片 4dp、单集条目 3dp、迷你播放器 2dp。默认占满宽度；
 * 需要固定宽度时由调用方传 `Modifier.width(160.dp)`，在 Row 里用 `Modifier.weight(1f)`。
 * 从右到左布局时进度从右侧开始。
 *
 * @param progress 0f..1f，超出范围会被截断。
 */
@Composable
fun EchoPodProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 4.dp,
) {
    val colors = EchoPodTheme.colors
    val value = progress.coerceIn(0f, 1f)
    Spacer(
        modifier
            .fillMaxWidth()
            .height(height)
            .progressSemantics(value)
            .clip(CircleShape)
            .drawBehind {
                drawRect(colors.outline)
                if (value > 0f) {
                    val width = size.width * value
                    val x = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
                    drawRoundRect(
                        color = colors.brand,
                        topLeft = Offset(x, 0f),
                        size = Size(width, size.height),
                        cornerRadius = CornerRadius(size.height / 2),
                    )
                }
            },
    )
}

// ---- 预览：三种高度 ----

@Composable
private fun EchoPodProgressBarPreviewContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.card)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        EchoPodProgressBar(progress = 0.62f)                                       // 继续收听
        EchoPodProgressBar(progress = 0.7f, Modifier.width(160.dp), height = 3.dp) // 单集条目
        EchoPodProgressBar(progress = 0.62f, height = 2.dp)                        // 迷你播放器
        EchoPodProgressBar(progress = 0f)
        EchoPodProgressBar(progress = 1f)
    }
}

@Preview(name = "EchoPodProgressBar · Light", widthDp = 390)
@Composable
private fun EchoPodProgressBarLightPreview() {
    EchoPodTheme(darkTheme = false) { EchoPodProgressBarPreviewContent() }
}

@Preview(name = "EchoPodProgressBar · Dark", widthDp = 390)
@Composable
private fun EchoPodProgressBarDarkPreview() {
    EchoPodTheme(darkTheme = true) { EchoPodProgressBarPreviewContent() }
}