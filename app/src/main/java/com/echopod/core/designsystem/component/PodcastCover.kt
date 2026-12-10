package com.echopod.core.designsystem.component

import android.annotation.SuppressLint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import coil3.compose.AsyncImage
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.core.designsystem.theme.tabularNumbers

// 几何比例（S = 封面边长），从设计稿 HTML 中 191 个占位封面、29 种尺寸归纳
private const val AccentSizeRatio = 0.5f        // 右上角圆形色块直径
private const val AccentOverflowRatio = 0.14f   // 色块向右、向上溢出（被圆角裁掉）
private const val InitialSizeRatio = 0.47f      // 首字字号
private const val InitialStartRatio = 0.10f     // 首字距左
private const val InitialBottomRatio = 0.072f   // 首字距底
private const val DimmedAlpha = 0.55f           // 刷新失败

/** 首字行高 = 字号，并裁掉字体自带的上下留白，让 "距底 0.072S" 量的是字形本身。 */
private val InitialLineHeightStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.Both,
)

/**
 * 节目封面（占位版）：按标题选择低饱和配色 + 右上角圆形色块 + 首字。
 *
 * 设计稿：PNG/00-设计语言/01-设计语言-QuietPaper.png；HTML 见 Main.dc.html、Subscriptions.dc.html。
 * 尺寸由调用方通过 [modifier] 指定：`Modifier.size(56.dp)` 或 `Modifier.fillMaxWidth()`（自动保持正方形）。
 *
 * 封面是装饰图形，无障碍语义被清空；节目名、未听数由所在条目的文字朗读。
 *
 * @param title 节目标题，决定配色与首字。
 * @param hasUpdate 左上角显示更新圆点。
 * @param unreadCount 右下角未听数徽标；0 不显示。
 * @param dimmed 刷新失败：整体透明度 0.55。
 * @param cornerRadius 圆角；null 时按边长自动选择（见 [coverCornerRadius]）。
 * @param artworkUrl 封面图地址。用 Coil 加载，盖在占位封面上；加载中、失败或为 null 时显示占位封面。
 */
@SuppressLint("UnusedBoxWithConstraintsScope")
@Composable
fun PodcastCover(
    title: String,
    modifier: Modifier = Modifier,
    hasUpdate: Boolean = false,
    unreadCount: Int = 0,
    dimmed: Boolean = false,
    cornerRadius: Dp? = null,
    artworkUrl: String? = null
) {
    val colors = EchoPodTheme.colors
    val palette = colors.coverPalettes[coverPaletteIndex(title, colors.coverPalettes.size)]
    val initial = remember(title) { coverInitial(title) }
    val badge = unreadBadgeText(unreadCount)

    BoxWithConstraints(
        modifier
            .aspectRatio(1f)
            .clearAndSetSemantics {},
    ) {
        val side = min(maxWidth, maxHeight)
        // 首字是图形的一部分：用 dp 换算字号，不随系统字体缩放撑破封面
        val initialSize = with(LocalDensity.current) { (side * InitialSizeRatio).toSp() }
        Box(
            Modifier
                .size(side)
                .graphicsLayer { alpha = if (dimmed) DimmedAlpha else 1f }
                .clip(RoundedCornerShape(cornerRadius ?: coverCornerRadius(side)))
                .background(palette.background),
        ) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = side * AccentOverflowRatio, y = -side * AccentOverflowRatio)
                    .size(side * AccentSizeRatio)
                    .background(palette.accent, CircleShape),
            )
            Text(
                text = initial,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = side * InitialStartRatio, bottom = side * InitialBottomRatio),
                color = palette.content,
                maxLines = 1,
                style = TextStyle(
                    fontSize = initialSize,
                    lineHeight = initialSize,
                    fontWeight = FontWeight.Bold,
                    lineHeightStyle = InitialLineHeightStyle,
                ),
            )
            if (artworkUrl != null) {
                AsyncImage(
                    model = artworkUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
            }
            if (hasUpdate) UpdateDot(ringColor = palette.background)
            if (badge != null) UnreadBadge(badge, Modifier.align(Alignment.BottomEnd))
        }
    }
}

/** 更新圆点：直径 10dp、距左上 8dp；外圈 2dp 用封面底色描边，把圆点和封面图案分开。 */
@Composable
private fun UpdateDot(ringColor: Color) {
    Box(
        Modifier
            .padding(start = 6.dp, top = 6.dp)   // 8dp - 2dp 外圈
            .size(14.dp)
            .background(ringColor, CircleShape)
            .padding(2.dp)
            .background(EchoPodTheme.colors.updateDot, CircleShape),
    )
}

/** 未听数徽标：高 20、圆角 10、水平内边距 7，距右下 6；墨色底，11 SemiBold 等宽数字。 */
@Composable
private fun UnreadBadge(text: String, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    val fontSize = with(LocalDensity.current) { 11.dp.toSp() }   // 与首字同理，不随系统字体缩放
    Box(
        modifier
            .padding(6.dp)
            .height(20.dp)
            .background(colors.inkButton, RoundedCornerShape(10.dp))
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = colors.onInkButton,
            style = TextStyle(
                fontSize = fontSize,
                lineHeight = fontSize,
                fontWeight = FontWeight.SemiBold,
            ).tabularNumbers(),
        )
    }
}

// ---- 预览：与 01-设计语言-QuietPaper.png、01-首页.png、04-订阅.png 中的封面对比 ----

@Composable
private fun PodcastCoverPreviewContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 迷你播放器 44 / 单集条目 56 / 继续收听 76 / 首页订阅 96
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
            PodcastCover("夜航电台", Modifier.size(44.dp))
            PodcastCover("代码与咖啡", Modifier.size(56.dp))
            PodcastCover("城市漫游", Modifier.size(76.dp))
            PodcastCover("微观经济", Modifier.size(96.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PodcastCover("商业内参", Modifier.size(96.dp), hasUpdate = true)
            PodcastCover("纸上谈", Modifier.size(96.dp), unreadCount = 3)
            PodcastCover("写代码的猫", Modifier.size(96.dp), dimmed = true)
        }
    }
}

@Preview(name = "PodcastCover · Light", widthDp = 390)
@Composable
private fun PodcastCoverLightPreview() {
    EchoPodTheme(darkTheme = false) { PodcastCoverPreviewContent() }
}

@Preview(name = "PodcastCover · Dark", widthDp = 390)
@Composable
private fun PodcastCoverDarkPreview() {
    EchoPodTheme(darkTheme = true) { PodcastCoverPreviewContent() }
}