package com.echopod.presentation.feature.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.core.designsystem.theme.tabularNumbers
import com.echopod.domain.podcast.model.Chapter
import java.util.Locale

private const val HOUR_MS = 3_600_000L

/** 正在播标记的三根竖条高度（FoldPlayer.dc.html）。 */
private val PlayingBarHeights = listOf(8.dp, 14.dp, 10.dp)

/**
 * 章节列表，单集详情和全屏播放器共用（FoldEpisode.dc.html、FoldPlayer.dc.html）。
 *
 * 不是 LazyColumn：两处都放在可以滚动的页面里，一集的章节也就几十行。
 *
 * @param currentIndex 正在播的章节：整行高亮，之前的变淡；没在播这一集，或还没到第一章时为 null。
 */
@Composable
internal fun ChapterList(
    chapters: List<Chapter>,
    currentIndex: Int?,
    onChapterClick: (Chapter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasHours = chapters.any { it.startMs >= HOUR_MS }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        chapters.forEachIndexed { index, chapter ->
            ChapterRow(
                chapter = chapter,
                isCurrent = index == currentIndex,
                isPast = currentIndex != null && index < currentIndex,
                hasHours = hasHours,
                onClick = { onChapterClick(chapter) },
            )
        }
    }
}

@Composable
private fun ChapterRow(
    chapter: Chapter,
    isCurrent: Boolean,
    isPast: Boolean,
    hasHours: Boolean,
    onClick: () -> Unit,
) {
    val colors = EchoPodTheme.colors
    val shape = RoundedCornerShape(14.dp)
    // 时间列宽用 sp 换算：系统字体放大时跟着变宽，标题仍然对齐
    val timeWidth = with(LocalDensity.current) { (if (hasHours) 60.sp else 44.sp).toDp() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (isCurrent) Modifier.background(colors.brandContainer) else Modifier)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.chapter_play_from_here),
                onClick = onClick,
            )
            .semantics { selected = isCurrent }
            .heightIn(min = 50.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = chapterTimeText(chapter.startMs),
            modifier = Modifier.widthIn(min = timeWidth),
            style = EchoPodTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold).tabularNumbers(),
            color = when {
                isCurrent -> colors.onBrandContainer
                isPast -> colors.textSecondary
                else -> colors.brand
            },
            maxLines = 1,
        )
        Text(
            text = chapter.title,
            modifier = Modifier.weight(1f),
            style = if (isCurrent) {
                EchoPodTheme.typography.labelLarge
            } else {
                EchoPodTheme.typography.bodyLarge.copy(fontSize = 14.sp, lineHeight = 20.sp)
            },
            color = when {
                isCurrent -> colors.onBrandContainer
                isPast -> colors.textSecondary
                else -> colors.textPrimary
            },
        )
        if (isCurrent) PlayingBars()
    }
}

/** 三根竖条。只是装饰，"当前章节"由整行的选中状态读出来。 */
@Composable
private fun PlayingBars() {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        PlayingBarHeights.forEach { barHeight ->
            Box(
                Modifier
                    .width(3.dp)
                    .height(barHeight)
                    .background(EchoPodTheme.colors.onBrandContainer, RoundedCornerShape(1.dp)),
            )
        }
    }
}

/** "04:32"；到一小时以后是 "1:02:03"。 */
internal fun chapterTimeText(startMs: Long): String {
    val seconds = startMs / 1000
    val hours = seconds / 3600
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, seconds / 60 % 60, seconds % 60)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
    }
}

// ---- 预览 ----

internal val PreviewChapters = listOf(
    Chapter(0, "开场：今晚的值班表"),
    Chapter(580_000, "为什么灵感总在深夜"),
    Chapter(1_865_000, "结对编程的夜晚"),
    Chapter(2_538_000, "听众来信：凌晨上线的事故"),
    Chapter(3_150_000, "怎样和作息握手言和"),
    Chapter(3_490_000, "片尾与下期预告"),
)

@Preview(name = "章节 · 播放中 · Light", widthDp = 360)
@Composable
private fun ChapterListPreview() {
    EchoPodTheme(darkTheme = false) {
        ChapterList(PreviewChapters, 2, {}, Modifier.background(EchoPodTheme.colors.card))
    }
}

@Preview(name = "章节 · 播放中 · Dark", widthDp = 360)
@Composable
private fun ChapterListDarkPreview() {
    EchoPodTheme(darkTheme = true) {
        ChapterList(PreviewChapters, 2, {}, Modifier.background(EchoPodTheme.colors.card))
    }
}
