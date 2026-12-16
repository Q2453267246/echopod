package com.echopod.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme

private const val SelectAnimMillis = 300

/**
 * 节目列表行（订阅页 Expanded 左栏）：封面 48 + 标题 + 副标题，选中时 `brandContainer` 底。
 *
 * @param subtitle 已格式化的"3 集未听 · 2 小时前"或"刷新失败 · 显示缓存"。
 * @param refreshFailed 副标题用 `warning` 色、封面变暗（选中时也一样）。
 */
@Composable
fun PodcastListItem(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    artworkUrl: String? = null,
    hasUpdate: Boolean = false,
    refreshFailed: Boolean = false
) {
    val colors = EchoPodTheme.colors
    val container by animateColorAsState(
        targetValue = if (selected) colors.brandContainer else colors.brandContainer.copy(alpha = 0f),
        animationSpec = tween(SelectAnimMillis),
        label = "podcastListItemContainer",
    )
    val updateText = stringResource(R.string.podcast_has_update)
    Row(
        modifier = modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(container)
            .selectable(selected = selected,role = Role.Tab,onClick = onClick)
            .semantics { if (hasUpdate) stateDescription = updateText }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PodcastCover(
            title = title,
            modifier = Modifier.size(48.dp),
            hasUpdate = hasUpdate,
            dimmed = refreshFailed,
            artworkUrl = artworkUrl
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (selected) colors.onBrandContainer else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                modifier = Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.bodySmall,
                color = when {
                    refreshFailed -> colors.warning
                    selected -> colors.onBrandContainer
                    else -> colors.textSecondary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

}

@Composable
private fun PodcastListItemPreviewContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .width(300.dp)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        PodcastListItem("代码与咖啡", "3 集未听 · 2 小时前", selected = true, onClick = {})
        PodcastListItem("夜航电台", "1 集未听 · 昨天", selected = false, onClick = {}, hasUpdate = true)
        PodcastListItem("微观宇宙", "11月20日", selected = false, onClick = {})
        PodcastListItem("写代码的猫", "刷新失败 · 显示缓存", selected = false, onClick = {}, refreshFailed = true)
    }
}

@Preview(name = "PodcastListItem · Light")
@Composable
private fun PodcastListItemLightPreview() {
    EchoPodTheme(darkTheme = false) { PodcastListItemPreviewContent() }
}

@Preview(name = "PodcastListItem · Dark")
@Composable
private fun PodcastListItemDarkPreview() {
    EchoPodTheme(darkTheme = true) { PodcastListItemPreviewContent() }
}