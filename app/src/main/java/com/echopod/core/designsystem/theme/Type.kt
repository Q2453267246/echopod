package com.echopod.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Quiet Paper type scale (DesignLanguage.dc.html · 字体层级).
// The design uses Inter + Noto Sans SC; on Android the spec allows falling back to
// the system font (Roboto + 思源黑体), so no font files are bundled.

private val EchoPodFontFamily = FontFamily.Default

private fun style(
    size: Int,
    weight: FontWeight,
    lineHeight: Int,
    letterSpacing: Double = 0.0,
) = TextStyle(
    fontFamily = EchoPodFontFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = letterSpacing.sp,
)

/**
 * Quiet Paper V1.0 type tokens.
 *
 * UI code must read text styles from `EchoPodTheme.typography`, never from
 * `MaterialTheme.typography`. The Material typography is derived from these tokens
 * only so that M3 components using their default text style (menus, text fields,
 * dialogs) still render in the Quiet Paper scale.
 *
 * Role names follow Material 3 so each role maps one-to-one onto [Typography].
 * Selected navigation labels use [labelMedium] with FontWeight.SemiBold.
 */
@Immutable
data class EchoPodTypography(
    /** 页面标题 "EchoPod"：28 / 700。 */
    val headlineMedium: TextStyle,
    /** 播放器 / 节目详情标题：22 / 700。 */
    val headlineSmall: TextStyle,
    /** 区块标题 "继续收听"：18 / 600。 */
    val titleLarge: TextStyle,
    /** 内容标题（单集标题）：16 / 600。 */
    val titleMedium: TextStyle,
    /** 小标题、搜索框文字：14 / 600。 */
    val titleSmall: TextStyle,
    /** 正文：15 / 400。 */
    val bodyLarge: TextStyle,
    /** 辅助信息：13 / 400。 */
    val bodyMedium: TextStyle,
    /** 次级辅助：12 / 400。 */
    val bodySmall: TextStyle,
    /** 按钮：15 / 600。 */
    val labelLarge: TextStyle,
    /** 导航标签、筛选标签：12 / 500。 */
    val labelMedium: TextStyle,
    /** 角标：11 / 500。 */
    val labelSmall: TextStyle,
)

internal val DefaultEchoPodTypography = EchoPodTypography(
    headlineMedium = style(size = 28, weight = FontWeight.Bold, lineHeight = 36, letterSpacing = -0.6),
    headlineSmall = style(size = 22, weight = FontWeight.Bold, lineHeight = 28),
    titleLarge = style(size = 18, weight = FontWeight.SemiBold, lineHeight = 26),
    titleMedium = style(size = 16, weight = FontWeight.SemiBold, lineHeight = 22),
    titleSmall = style(size = 14, weight = FontWeight.SemiBold, lineHeight = 20),
    bodyLarge = style(size = 15, weight = FontWeight.Normal, lineHeight = 24),
    bodyMedium = style(size = 13, weight = FontWeight.Normal, lineHeight = 20),
    bodySmall = style(size = 12, weight = FontWeight.Normal, lineHeight = 18),
    labelLarge = style(size = 15, weight = FontWeight.SemiBold, lineHeight = 20),
    labelMedium = style(size = 12, weight = FontWeight.Medium, lineHeight = 16),
    labelSmall = style(size = 11, weight = FontWeight.Medium, lineHeight = 14),
)

internal val LocalEchoPodTypography = staticCompositionLocalOf { DefaultEchoPodTypography }

/**
 * Derives the Material typography from Quiet Paper tokens (single source of truth).
 * Display and headlineLarge are not part of the Quiet Paper scale and keep the M3 defaults.
 */
internal fun EchoPodTypography.toMaterialTypography(): Typography = Typography(
    headlineMedium = headlineMedium,
    headlineSmall = headlineSmall,
    titleLarge = titleLarge,
    titleMedium = titleMedium,
    titleSmall = titleSmall,
    bodyLarge = bodyLarge,
    bodyMedium = bodyMedium,
    bodySmall = bodySmall,
    labelLarge = labelLarge,
    labelMedium = labelMedium,
    labelSmall = labelSmall,
)

fun TextStyle.tabularNumbers(): TextStyle = copy(fontFeatureSettings = "tnum")
