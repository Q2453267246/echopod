package com.echopod.core.designsystem.component


import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 按标题稳定地选择配色：同一个节目永远是同一种颜色。
 * `String.hashCode()` 由 Java 规范定义，在所有 JVM / Android 版本上结果一致，可以放心持久依赖。
 */
internal fun coverPaletteIndex(title: String, paletteCount: Int): Int {
    require(paletteCount > 0) { "paletteCount must be > 0" }
    return title.trim().hashCode().mod(paletteCount)   // mod：结果总是非负（hashCode 可能为负）
}

/**
 * 封面首字：第一个字母或数字，跳过空白、标点、书名号、Emoji；拉丁字母转大写。
 * 标题里没有字母或数字时，取第一个非空白字符；空标题返回 "?"。
 * 按 code point 遍历，Emoji 等增补字符不会被截成半个。
 */
internal fun coverInitial(title: String): String {
    var fallback: Int? = null
    var i = 0
    while (i < title.length) {
        val codePoint = title.codePointAt(i)
        if (Character.isLetterOrDigit(codePoint)) {
            return String(Character.toChars(Character.toUpperCase(codePoint)))
        }
        if (fallback == null && !Character.isWhitespace(codePoint)) fallback = codePoint
        i += Character.charCount(codePoint)
    }
    return fallback?.let { String(Character.toChars(it)) } ?: "?"
}

/** 圆角随边长变化：≤ 48dp → 8，≤ 60dp → 10，其余 12。更大的封面（如全屏播放器 22）由调用方指定。 */
internal fun coverCornerRadius(size: Dp): Dp = when {
    size <= 48.dp -> 8.dp
    size <= 60.dp -> 10.dp
    else -> 12.dp
}

/** 未听数徽标文字：≤ 0 不显示（null），超过 99 显示 "99+"。 */
internal fun unreadBadgeText(count: Int): String? = when {
    count <= 0 -> null
    count > 99 -> "99+"
    else -> count.toString()
}