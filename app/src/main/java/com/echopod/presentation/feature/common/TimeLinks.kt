package com.echopod.presentation.feature.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.echopod.core.designsystem.theme.EchoPodTheme

/** "4:32"、"75:30"、"1:02:03"，全角冒号也算。三个分组：时、分、秒。写法和 TimestampChapterParser 一致。 */
private const val TIME = """(?:(\d{1,2})[:：])?(\d{1,3})[:：]([0-5]\d)(?![\d:：])"""

/** 行首的时间，前面允许有项目符号和括号："04:32 坑一"、"• [04:32] 坑一"。 */
private val LEADING = Regex("""^[\s\u00A0•·*\-–—]*[(\[（【]?\s*$TIME""")

/** 行尾的时间："坑一 04:32"、"坑一（04:32）"。 */
private val TRAILING = Regex("""(?<![\d:：.])$TIME[\s\u00A0]*[)\]）】]?[\s\u00A0]*$""")

/** 正文里一处可以点的时间：[start]（含）到 [end]（不含）是文字下标，只包括数字，不含括号。 */
internal data class TimeLink(val start: Int, val end: Int, val positionMs: Long)

/**
 * 找出正文里的时间轴。中文播客大多把它写在简介里，每行一个、时间在最前面。
 *
 * 只认行首和行尾的时间：句子中间的多半是别的意思（"每周一 10:30 更新"、"以 1:59:30 夺冠"）。
 * 和章节解析不同，不要求至少两行、时间递增：点错了也只是跳转一下，而参考资料后面的时间同样值得点。
 *
 * @param durationMs 单集时长，不小于它的时间不可点；未知（0）时不检查。
 * @param paragraphBreaks 换行符以外的分行位置（下标）：HTML 列表项之间只有段落样式，文字里没有换行。
 */
internal fun findTimeLinks(
    text: String,
    durationMs: Long,
    paragraphBreaks: Collection<Int> = emptyList(),
): List<TimeLink> = buildList {
    val afterNewlines = text.indices.filter { text[it] == '\n' }.map { it + 1 }
    val bounds = (afterNewlines + paragraphBreaks + 0 + text.length).filter { it in 0..text.length }.toSortedSet()
    bounds.zipWithNext { lineStart, lineEnd ->
        val line = text.substring(lineStart, lineEnd).removeSuffix("\n")
        val match = LEADING.find(line) ?: TRAILING.find(line)
        if (match != null) {
            val (hours, minutes, seconds) = match.destructured
            val positionMs =
                ((hours.toLongOrNull() ?: 0L) * 3600 + minutes.toLong() * 60 + seconds.toLong()) * 1000
            if (durationMs <= 0 || positionMs < durationMs) {
                val first = (match.groups[1] ?: match.groups[2])!!.range.first
                val last = match.groups[3]!!.range.last
                add(TimeLink(lineStart + first, lineStart + last + 1, positionMs))
            }
        }
    }
}

/**
 * 给 [text] 里的时间轴加上点击，样式同设计稿 07-单集详情（品牌色、半粗，没有下划线）。
 *
 * @param onTimeClick 参数是从单集开头算起的位置（毫秒）。
 */
@Composable
internal fun rememberTimeLinkedText(
    text: AnnotatedString,
    durationMs: Long,
    onTimeClick: (Long) -> Unit,
): AnnotatedString {
    val brand = EchoPodTheme.colors.brand
    val currentOnTimeClick by rememberUpdatedState(onTimeClick)
    return remember(text, durationMs, brand) {
        val styles = TextLinkStyles(SpanStyle(color = brand, fontWeight = FontWeight.SemiBold))
        buildAnnotatedString {
            append(text)
            findTimeLinks(text.text, durationMs, text.paragraphStyles.flatMap { listOf(it.start, it.end) })
                // 作者自己给时间加了链接：点它打开的是网页，不改
                .filter { !text.hasLinkAnnotations(it.start, it.end) }
                .forEach { link ->
                    addLink(
                        LinkAnnotation.Clickable("time", styles) { currentOnTimeClick(link.positionMs) },
                        link.start,
                        link.end,
                    )
                }
        }
    }
}
