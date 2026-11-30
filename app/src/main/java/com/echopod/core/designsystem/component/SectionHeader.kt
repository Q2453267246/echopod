package com.echopod.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme

/**
 * 区块标题："继续收听"、"我的订阅  全部 12 ›"、"最新更新  下拉刷新"。
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    hint: String? = null,
) {
    val colors = EchoPodTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        when {
            actionLabel != null && onAction != null -> SectionAction(actionLabel, onAction)
            hint != null -> Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun SectionAction(label: String, onClick: () -> Unit) {
    val colors = EchoPodTheme.colors
    Row(
        modifier = Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = colors.textSecondary,
        )
    }
}

// ---- 预览：与 01-首页.png 的三个区块标题对比 ----

@Composable
private fun SectionHeaderPreviewContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        SectionHeader(title = "继续收听")
        SectionHeader(title = "我的订阅", actionLabel = "全部 12", onAction = {})
        SectionHeader(title = "最新更新", hint = "下拉刷新")
    }
}

@Preview(name = "SectionHeader · Light", widthDp = 390)
@Composable
private fun SectionHeaderLightPreview() {
    EchoPodTheme(darkTheme = false) { SectionHeaderPreviewContent() }
}

@Preview(name = "SectionHeader · Dark", widthDp = 390)
@Composable
private fun SectionHeaderDarkPreview() {
    EchoPodTheme(darkTheme = true) { SectionHeaderPreviewContent() }
}