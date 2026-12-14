package com.echopod.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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

/**
 * 节目网格项：方形封面 + 标题 + 可选副标题。
 *
 * 设计稿：Main.dc.html"我的订阅"（固定宽 96，标题 Medium）、Subscriptions.dc.html 网格（填满列宽，标题 SemiBold）。
 * 宽度由调用方决定：首页 `Modifier.width(96.dp)`，订阅页网格不传（填满单元格）。
 *
 * 封面上的更新圆点与未听数徽标是装饰（[PodcastCover] 清空了语义），所以在整项上用
 * `stateDescription` 朗读"有更新，3 集未听"。
 *
 * @param refreshFailed 刷新失败：副标题改用 `warning`，封面变暗。
 * @param artworkUrl 封面图地址，传给 [PodcastCover]，为 null 或加载失败时显示占位封面。
 * @param emphasizeTitle 订阅页 SemiBold；首页 Medium。
 */
@Composable
fun PodcastGridItem(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    refreshFailed: Boolean = false,
    hasUpdate: Boolean = false,
    unreadCount: Int = 0,
    emphasizeTitle: Boolean = false,
    artworkUrl: String? = null,
) {
    val colors = EchoPodTheme.colors
    val updateText = stringResource(R.string.podcast_has_update)
    val unreadText = stringResource(R.string.podcast_unread_count, unreadCount)
    val state = listOfNotNull(
        updateText.takeIf { hasUpdate },
        unreadText.takeIf { unreadCount > 0 },
    ).joinToString("，")
    Column(
        modifier = modifier
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { if (state.isNotEmpty()) stateDescription = state },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PodcastCover(
            title = title,
            modifier = Modifier.fillMaxWidth(),
            hasUpdate = hasUpdate,
            unreadCount = unreadCount,
            dimmed = refreshFailed,
            artworkUrl = artworkUrl,
        )
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (emphasizeTitle) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (refreshFailed) colors.warning else colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// ---- 预览：与 01-首页.png"我的订阅"、04-订阅.png 网格对比 ----

@Composable
private fun PodcastGridItemPreviewContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PodcastGridItem("代码与咖啡", {}, Modifier.width(96.dp), hasUpdate = true)
            PodcastGridItem("夜航电台", {}, Modifier.width(96.dp))
            PodcastGridItem("城市漫游者", {}, Modifier.width(96.dp), hasUpdate = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PodcastGridItem("代码与咖啡", {}, Modifier.weight(1f), subtitle = "2 小时前", unreadCount = 3, emphasizeTitle = true)
            PodcastGridItem("慢读", {}, Modifier.weight(1f), subtitle = "11月12日", emphasizeTitle = true)
            PodcastGridItem("写代码的猫", {}, Modifier.weight(1f), subtitle = "刷新失败 · 显示缓存", refreshFailed = true, emphasizeTitle = true)
        }
    }
}

@Preview(name = "PodcastGridItem · Light", widthDp = 390)
@Composable
private fun PodcastGridItemLightPreview() {
    EchoPodTheme(darkTheme = false) { PodcastGridItemPreviewContent() }
}

@Preview(name = "PodcastGridItem · Dark", widthDp = 390)
@Composable
private fun PodcastGridItemDarkPreview() {
    EchoPodTheme(darkTheme = true) { PodcastGridItemPreviewContent() }
}
