package com.echopod.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.echopod.core.designsystem.theme.EchoPodTheme

/**
 * 分段页签：底色 `container`，几段等宽，每段 48dp 高。全屏播放器和单集详情共用。
 *
 * @param labels 每一段的文字，顺序即显示顺序。
 * @param selectedColor 选中段的底色。播放器在 `card` 上，用默认的 `brandContainer`；单集详情在 `background` 上，用 `card`。
 */
@Composable
fun SegmentedTabRow(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    selectedColor: Color = EchoPodTheme.colors.brandContainer,
    selectedTextColor: Color = EchoPodTheme.colors.onBrandContainer,
) {
    val colors = EchoPodTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(colors.container)
            .padding(4.dp)
            .selectableGroup(),
    ) {
        labels.forEachIndexed { index, label ->
            val isSelected = index == selectedIndex
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (isSelected) selectedColor else colors.container)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(index) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = if (isSelected) EchoPodTheme.typography.titleSmall else EchoPodTheme.typography.bodyLarge,
                    color = if (isSelected) selectedTextColor else colors.textSecondary,
                )
            }
        }
    }
}
