package com.echopod.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme

/*
 * 组件总览：只有 @Preview，不参与运行。
 * 按 01-设计语言-QuietPaper.png 的顺序排列，与设计语言页并排对比。
 */

@Composable
private fun DesignSystemGalleryContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // 封面
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PodcastCover("夜航电台", Modifier.size(56.dp))
            PodcastCover("代码与咖啡", Modifier.size(56.dp), hasUpdate = true)
            PodcastCover("城市漫游者", Modifier.size(56.dp), unreadCount = 3)
        }
        // 按钮与筛选
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EchoPodButton("订阅", {})
            EchoPodButton("导入", {}, variant = ButtonVariant.Ink, leadingIcon = R.drawable.ic_add)
            EchoPodButton("已订阅", {}, variant = ButtonVariant.Tonal)
            EchoPodButton("全部", {}, variant = ButtonVariant.Text)
        }
        FilterChipRow(
            items = listOf(FilterChipItem("全部"), FilterChipItem("未播放"), FilterChipItem("已下载"), FilterChipItem("已收藏")),
            selectedIndex = 0,
            onSelect = {},
            contentPadding = PaddingValues(0.dp),
        )
        // 区块标题 + 继续收听
        SectionHeader(title = "继续收听")
        ContinueListeningCard(
            state = ContinueListeningState(
                podcastTitle = "夜航电台",
                source = "夜航电台 · 第 87 期",
                title = "在深夜写代码的人，都在想些什么",
                remaining = "剩余 23 分钟",
                progress = 0.62f,
                time = "38:12 / 61:05",
                isPlaying = false,
            ),
            onOpen = {},
            onTogglePlay = {},
        )
        // 我的订阅
        SectionHeader(title = "我的订阅", actionLabel = "全部 12", onAction = {})
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PodcastGridItem("代码与咖啡", {}, Modifier.width(96.dp), hasUpdate = true)
            PodcastGridItem("夜航电台", {}, Modifier.width(96.dp))
            PodcastGridItem("写代码的猫", {}, Modifier.width(96.dp), subtitle = "刷新失败", refreshFailed = true)
        }
        // 单集条目
        SectionHeader(title = "最新更新", hint = "下拉刷新")
        EpisodeListItem(
            state = EpisodeListItemState(
                title = "细胞里的快递系统",
                podcastTitle = "微观宇宙",
                meta = "微观宇宙 · 11月20日 · 剩余 12 分",
                status = EpisodeStatus.Downloaded,
                listenProgress = 0.7f,
            ),
            onClick = {},
            trailing = {
                EpisodePlayButton(onClick = {})
                EpisodeMoreButton(onClick = {})
            },
        )
        // 提示条
        InlineBanner(title = "海外目录暂时无法连接", message = "已显示本地与国内目录结果", actionLabel = "重试", onAction = {})
    }
}

@Preview(name = "Design system · Light", widthDp = 390, heightDp = 1500)
@Composable
private fun DesignSystemGalleryLightPreview() {
    EchoPodTheme(darkTheme = false) { DesignSystemGalleryContent() }
}

@Preview(name = "Design system · Dark", widthDp = 390, heightDp = 1500)
@Composable
private fun DesignSystemGalleryDarkPreview() {
    EchoPodTheme(darkTheme = true) { DesignSystemGalleryContent() }
}
