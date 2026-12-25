package com.echopod.presentation.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme

/** Medium / Expanded 播放器下方（右侧）卡片的三个页签。 */
internal enum class PlayerTab(val labelRes: Int) {
    Summary(R.string.player_tab_summary),
    Chapters(R.string.player_tab_chapters),
    Queue(R.string.player_tab_queue),
}

/**
 * 简介 / 章节 / 队列 卡片（10-播放器-竖向、05-展开-横向播放器双栏）。
 *
 * 本周只有简介有内容（单集的 `summary`）；章节（阶段 6）、队列（阶段 7）先显示空状态，
 * 页签先画出来：路线图要求 Expanded 是"左控制、右 Tab"，第 6 周只需要往里填内容。
 *
 * 选中的页签由调用方保存（FullPlayer 用 rememberSaveable），Medium ↔ Expanded 切换时不会跳回简介。
 *
 * @param fillHeight Expanded 右栏：卡片占满高度，内容在卡片里滚动；Medium 卡片跟着整页滚动。
 */
@Composable
internal fun PlayerInfoCard(
    summary: String?,
    selected: PlayerTab,
    onSelect: (PlayerTab) -> Unit,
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
        PlayerTabRow(selected = selected, onSelect = onSelect)
        val content = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .let { if (fillHeight) it.weight(1f).verticalScroll(rememberScrollState()) else it }
        Box(content) {
            when (selected) {
                PlayerTab.Summary ->
                    if (summary.isNullOrBlank()) {
                        EmptyText(stringResource(R.string.player_summary_empty))
                    } else {
                        Text(summary, style = EchoPodTheme.typography.bodyLarge, color = colors.textPrimary)
                    }
                PlayerTab.Chapters -> EmptyText(stringResource(R.string.player_chapters_empty))
                PlayerTab.Queue -> EmptyText(stringResource(R.string.player_queue_empty))
            }
        }
    }
}

/** 分段页签：底色 `container`，选中的一段 `brandContainer`。每段 48dp 高。 */
@Composable
private fun PlayerTabRow(selected: PlayerTab, onSelect: (PlayerTab) -> Unit) {
    val colors = EchoPodTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(colors.container)
            .padding(4.dp)
            .selectableGroup(),
    ) {
        PlayerTab.entries.forEach { tab ->
            val isSelected = tab == selected
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (isSelected) colors.brandContainer else colors.container)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(tab) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(tab.labelRes),
                    style = if (isSelected) EchoPodTheme.typography.titleSmall else EchoPodTheme.typography.bodyLarge,
                    color = if (isSelected) colors.onBrandContainer else colors.textSecondary,
                )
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
