package com.echopod.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme

private val BannerShape = RoundedCornerShape(16.dp)
private val BannerLineHeight = 19.sp   // 13 × 1.45

/**
 * 页面内提示条："海外目录暂时无法连接 / 已显示本地与国内目录结果  重试"。
 *
 * 设计稿：Search.dc.html。`card` 底、圆角 16、内边距 上下 12 / 起始 16 / 结束 8、元素间距 12；
 * 图标 20dp `warning`；操作按钮为 [ButtonVariant.Text] + [ButtonSize.Small]。
 */
@Composable
fun InlineBanner(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int = R.drawable.ic_warning,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = EchoPodTheme.colors
    val textStyle = MaterialTheme.typography.bodyMedium.copy(lineHeight = BannerLineHeight)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(BannerShape)
            .background(colors.card)
            .padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = colors.warning,
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = textStyle.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
            )
            Text(
                text = message,
                style = textStyle,
                color = colors.textSecondary,
            )
        }
        if (actionLabel != null && onAction != null) {
            EchoPodButton(
                text = actionLabel,
                onClick = onAction,
                variant = ButtonVariant.Text,
                size = ButtonSize.Small,
            )
        }
    }
}

// ---- 预览：与 03-搜索结果.png 的提示条对比 ----

@Composable
private fun InlineBannerPreviewContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        InlineBanner(
            title = "海外目录暂时无法连接",
            message = "已显示本地与国内目录结果",
            actionLabel = "重试",
            onAction = {},
        )
        InlineBanner(title = "刷新失败", message = "正在显示缓存内容")
    }
}

@Preview(name = "InlineBanner · Light", widthDp = 390)
@Composable
private fun InlineBannerLightPreview() {
    EchoPodTheme(darkTheme = false) { InlineBannerPreviewContent() }
}

@Preview(name = "InlineBanner · Dark", widthDp = 390)
@Composable
private fun InlineBannerDarkPreview() {
    EchoPodTheme(darkTheme = true) { InlineBannerPreviewContent() }
}