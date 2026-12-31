package com.echopod.presentation.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.component.SegmentedTabRow
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.domain.podcast.model.Chapter
import com.echopod.presentation.feature.common.ChapterList
import com.echopod.presentation.feature.common.rememberTimeLinkedText

/** Medium / Expanded 播放器下方（右侧）卡片的三个页签。 */
internal enum class PlayerTab(val labelRes: Int) {
    Summary(R.string.player_tab_summary),
    Chapters(R.string.player_tab_chapters),
    Queue(R.string.player_tab_queue),
}

/**
 * 简介 / 章节 / 队列 卡片（10-播放器-竖向、05-展开-横向播放器双栏）。
 *
 * 三个页签固定都显示，没有内容时写一行空状态；队列（阶段 7）周四填内容。
 *
 * 选中的页签由调用方保存（FullPlayer 用 rememberSaveable），Medium ↔ Expanded 切换时不会跳回简介。
 *
 * @param durationMs 单集时长，简介里超过它的时间不可点。
 * @param currentChapterIndex 正在播第几章（从 0 开始）；还没到第一章时为 null。
 * @param onPlayFrom 点章节或简介里的时间，参数是位置（毫秒）。
 * @param fillHeight Expanded 右栏：卡片占满高度，内容在卡片里滚动；Medium 卡片跟着整页滚动。
 */
@Composable
internal fun PlayerInfoCard(
    summary: String?,
    durationMs: Long,
    selected: PlayerTab,
    onSelect: (PlayerTab) -> Unit,
    chapters: List<Chapter>,
    currentChapterIndex: Int?,
    onPlayFrom: (Long) -> Unit,
    modifier: Modifier = Modifier,
    fillHeight: Boolean = false,
) {
    val colors = EchoPodTheme.colors
    Column(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .background(colors.card)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SegmentedTabRow(
            labels = PlayerTab.entries.map { stringResource(it.labelRes) },
            selectedIndex = selected.ordinal,
            onSelect = { onSelect(PlayerTab.entries[it]) },
        )
        val content = Modifier
            .fillMaxWidth()
            // 章节行自己有内边距，高亮底色和页签同宽
            .padding(horizontal = if (selected == PlayerTab.Chapters) 0.dp else 8.dp)
            .let { if (fillHeight) it.weight(1f).verticalScroll(rememberScrollState()) else it }
        Box(content) {
            when (selected) {
                PlayerTab.Summary ->
                    if (summary.isNullOrBlank()) {
                        EmptyText(stringResource(R.string.player_summary_empty))
                    } else {
                        Text(
                            text = rememberTimeLinkedText(AnnotatedString(summary), durationMs, onPlayFrom),
                            style = EchoPodTheme.typography.bodyLarge,
                            color = colors.textPrimary,
                        )
                    }
                PlayerTab.Chapters ->
                    if (chapters.isEmpty()) {
                        EmptyText(stringResource(R.string.player_chapters_empty))
                    } else {
                        ChapterList(chapters, currentChapterIndex, { onPlayFrom(it.startMs) })
                    }
                PlayerTab.Queue -> EmptyText(stringResource(R.string.player_queue_empty))
            }
        }
    }
}

@Composable
private fun EmptyText(text: String) {
    Text(
        text = text,
        style = EchoPodTheme.typography.bodyMedium,
        color = EchoPodTheme.colors.textSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
    )
}
