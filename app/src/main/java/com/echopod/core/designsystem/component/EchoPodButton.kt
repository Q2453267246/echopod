package com.echopod.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodColors
import com.echopod.core.designsystem.theme.EchoPodTheme

enum class ButtonVariant {
    /** 雾青实心：订阅、播放最新一集。 */
    Brand,

    /** 墨色实心：导入。 */
    Ink,

    /** 品牌容器色：已订阅。 */
    Tonal,

    /** 透明底、品牌色文字：全部、重试。 */
    Text,
}

/**
 * 按钮尺寸。视觉高度 [height]；M3 `Button` 自带 `minimumInteractiveComponentSize`，触控区始终 ≥ 48dp。
 *
 * @param padding 实心按钮的水平内边距。
 * @param iconPadding 带前置图标时的水平内边距。
 * @param textPadding [ButtonVariant.Text] 的水平内边距（没有底色，内边距更窄）。
 */
enum class ButtonSize(
    val height: Dp,
    val padding: Dp,
    val iconPadding: Dp,
    val textPadding: Dp,
    val iconSize: Dp,
) {
    Large(height = 48.dp, padding = 22.dp, iconPadding = 18.dp, textPadding = 16.dp, iconSize = 18.dp),
    Small(height = 36.dp, padding = 16.dp, iconPadding = 14.dp, textPadding = 14.dp, iconSize = 16.dp),
}

private const val DisabledContainerAlpha = 0.12f
private val IconTextGap = 6.dp

/**
 * Quiet Paper 按钮（全圆角、无投影）。
 *
 * 设计稿：DesignLanguage.dc.html"按钮与筛选"、Main.dc.html 标题栏"导入"、Search.dc.html"订阅 / 重试"。
 *
 * @param leadingIcon 前置图标（描边图标，随文字着色），与文字间距 6dp。
 */
@Composable
fun EchoPodButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ButtonVariant = ButtonVariant.Brand,
    size: ButtonSize = ButtonSize.Large,
    @DrawableRes leadingIcon: Int? = null,
    enabled: Boolean = true,
) {
    val colors = EchoPodTheme.colors
    val (container, content) = variant.colors(colors)
    val horizontalPadding = when {
        variant == ButtonVariant.Text -> size.textPadding
        leadingIcon != null -> size.iconPadding
        else -> size.padding
    }
    Button(
        onClick = onClick,
        modifier = modifier.height(size.height),
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = if (variant == ButtonVariant.Text) {
                Color.Transparent
            } else {
                colors.textPrimary.copy(alpha = DisabledContainerAlpha)
            },
            disabledContentColor = colors.textSecondary,
        ),
        elevation = null,
        contentPadding = PaddingValues(horizontal = horizontalPadding),
    ) {
        if (leadingIcon != null) {
            Icon(
                painter = painterResource(leadingIcon),
                contentDescription = null,
                modifier = Modifier.size(size.iconSize),
            )
            Spacer(Modifier.width(IconTextGap))
        }
        Text(text = text, style = size.textStyle())
    }
}

private fun ButtonVariant.colors(colors: EchoPodColors): Pair<Color, Color> = when (this) {
    ButtonVariant.Brand -> colors.brand to colors.onBrand
    ButtonVariant.Ink -> colors.inkButton to colors.onInkButton
    ButtonVariant.Tonal -> colors.brandContainer to colors.onBrandContainer
    ButtonVariant.Text -> Color.Transparent to colors.brand
}

/** Large 15 SemiBold（labelLarge）；Small 13 SemiBold。 */
@Composable
private fun ButtonSize.textStyle() = when (this) {
    ButtonSize.Large -> MaterialTheme.typography.labelLarge
    ButtonSize.Small -> MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
}

// ---- 预览：与 01-设计语言-QuietPaper.png"按钮与筛选"对比 ----

@Composable
private fun EchoPodButtonPreviewContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ButtonSize.entries.forEach { size ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EchoPodButton("订阅", {}, variant = ButtonVariant.Brand, size = size)
                EchoPodButton("导入", {}, variant = ButtonVariant.Ink, size = size)
                EchoPodButton("已订阅", {}, variant = ButtonVariant.Tonal, size = size)
                EchoPodButton("全部", {}, variant = ButtonVariant.Text, size = size)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EchoPodButton("导入", {}, variant = ButtonVariant.Ink, leadingIcon = R.drawable.ic_add)
            EchoPodButton("订阅", {}, enabled = false)
        }
    }
}

@Preview(name = "EchoPodButton · Light", widthDp = 390)
@Composable
private fun EchoPodButtonLightPreview() {
    EchoPodTheme(darkTheme = false) { EchoPodButtonPreviewContent() }
}

@Preview(name = "EchoPodButton · Dark", widthDp = 390)
@Composable
private fun EchoPodButtonDarkPreview() {
    EchoPodTheme(darkTheme = true) { EchoPodButtonPreviewContent() }
}