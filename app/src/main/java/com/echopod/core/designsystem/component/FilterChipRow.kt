package com.echopod.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.echopod.core.designsystem.theme.EchoPodTheme

/** 筛选标签。[count] 不为空时显示在标签后，例如"有更新 4"。 */
@Immutable
data class FilterChipItem(val label: String, val count: Int? = null)

private const val ChipAnimMillis = 200

/**
 * 横向筛选标签行：订阅页"全部 / 有更新 4 / 科技…"、节目详情"全部 / 未播放 / 已下载"。
 *
 * 设计稿：DesignLanguage.dc.html"按钮与筛选"、Subscriptions.dc.html。
 * 标签视觉高 36、圆角 18、水平内边距 14、13 Medium；选中 `inkButton`，未选中 `container`。
 * 触控区由 Compose 的最小触控尺寸在上下各扩 6 达到 48dp，不占用布局高度。
 *
 * @param contentPadding 行首尾留白，随内容滚动；由调用方按页边距传入（Compact 16、Medium 24）。
 */
@Composable
fun FilterChipRow(
    items: List<FilterChipItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
) {
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .padding(contentPadding)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEachIndexed { index, item ->
            FilterChip(
                item = item,
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
            )
        }
    }
}

@Composable
private fun FilterChip(item: FilterChipItem, selected: Boolean, onClick: () -> Unit) {
    val colors = EchoPodTheme.colors
    val container by animateColorAsState(
        targetValue = if (selected) colors.inkButton else colors.container,
        animationSpec = tween(ChipAnimMillis),
        label = "chipContainer",
    )
    val content by animateColorAsState(
        targetValue = if (selected) colors.onInkButton else colors.textPrimary,
        animationSpec = tween(ChipAnimMillis),
        label = "chipContent",
    )
    Box(
        modifier = Modifier
            .height(36.dp)
            .clip(CircleShape)
            .background(container)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (item.count == null) item.label else "${item.label} ${item.count}",
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = content,
        )
    }
}

// ---- 预览：与 04-订阅.png 的筛选行对比 ----

@Composable
private fun FilterChipRowPreviewContent() {
    var selected by remember { mutableIntStateOf(0) }
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .padding(vertical = 16.dp),
    ) {
        FilterChipRow(
            items = listOf(
                FilterChipItem("全部"),
                FilterChipItem("有更新", count = 4),
                FilterChipItem("科技"),
                FilterChipItem("通勤"),
                FilterChipItem("睡前"),
            ),
            selectedIndex = selected,
            onSelect = { selected = it },
        )
    }
}

@Preview(name = "FilterChipRow · Light", widthDp = 390)
@Composable
private fun FilterChipRowLightPreview() {
    EchoPodTheme(darkTheme = false) { FilterChipRowPreviewContent() }
}

@Preview(name = "FilterChipRow · Dark", widthDp = 390)
@Composable
private fun FilterChipRowDarkPreview() {
    EchoPodTheme(darkTheme = true) { FilterChipRowPreviewContent() }
}