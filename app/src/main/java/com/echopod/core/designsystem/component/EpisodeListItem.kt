package com.echopod.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme

/**
 * 单集在列表里的状态。一行只显示一个状态；多个状态同时成立时由调用方（ViewModel 映射时）
 * 按"播放中 › 已下载 › 下载中 › 已播放"选出一个，组件里不写业务判断。
 */
sealed interface EpisodeStatus {
    data object None : EpisodeStatus

    /** 已播放：标题降为 textSecondary。 */
    data object Played : EpisodeStatus

    /** 下载中：14dp 环形进度 + "下载中"。[progress] 0f..1f。 */
    data class Downloading(val progress: Float) : EpisodeStatus

    /** 已下载：对勾 + "已下载"，brand SemiBold。 */
    data object Downloaded : EpisodeStatus

    /** 播放中："播放中"，brand SemiBold。 */
    data object Playing : EpisodeStatus
}

/**
 * @param podcastTitle 用于生成封面。
 * @param meta 已格式化的元信息，例如"代码与咖啡 · 2 小时前 · 48 分钟"。
 * @param listenProgress 收听进度 0f..1f；null 时不显示进度条。
 * @param isNew 是否为新单集
 */
@Immutable
data class EpisodeListItemState(
    val title: String,
    val podcastTitle: String,
    val meta: String,
    val status: EpisodeStatus = EpisodeStatus.None,
    val listenProgress: Float? = null,
    val isNew: Boolean = false
)

private val TitleLineHeight = 20.sp     // 15 × 1.35
private val StatusIconSize = 14.dp

private val TrailingButtonSize = 48.dp

private val NewDotSize = 7.dp

/**
 * 单集条目（列表通用）：封面 56 + 标题 / 状态与元信息 / 收听进度 + 尾部插槽。
 *
 * 设计稿：DesignLanguage.dc.html"单集条目"、Main.dc.html"最新更新"。
 * 整行点击打开单集，长按打开快捷菜单（[onLongClick]）；尾部按钮是独立的可点击元素。
 *
 * @param trailing 尾部插槽：首页放 [EpisodeDownloadButton]；节目详情放 [EpisodePlayButton] + [EpisodeMoreButton]。
 */
@Composable
fun EpisodeListItem(
    state: EpisodeListItemState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val colors = EchoPodTheme.colors
    val played = state.status == EpisodeStatus.Played
    val newText = stringResource(R.string.episode_status_new)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics { if (state.isNew) stateDescription = newText }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PodcastCover(title = state.podcastTitle, modifier = Modifier.size(56.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = state.title,
                style = EchoPodTheme.typography.bodyLarge.copy(
                    fontWeight = if (played) FontWeight.Medium else FontWeight.SemiBold,
                    lineHeight = TitleLineHeight,
                ),
                color = if (played) colors.textSecondary else colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.isNew) {
                    Box(Modifier
                        .size(NewDotSize)
                        .background(colors.updateDot, CircleShape))
                }
                EpisodeStatusLabel(state.status)
                Text(
                    text = state.meta,
                    style = EchoPodTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (state.listenProgress != null) {
                EchoPodProgressBar(
                    progress = state.listenProgress,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .width(160.dp),
                    height = 3.dp,
                )
            }
        }
        trailing()
    }
}

@Composable
private fun EpisodeStatusLabel(status: EpisodeStatus) {
    val colors = EchoPodTheme.colors
    val emphasized = EchoPodTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
    when (status) {
        EpisodeStatus.None, EpisodeStatus.Played -> Unit
        EpisodeStatus.Playing -> Text(
            text = stringResource(R.string.episode_status_playing),
            style = emphasized,
            color = colors.brand,
        )

        EpisodeStatus.Downloaded -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_downloaded),
                contentDescription = null,
                modifier = Modifier.size(StatusIconSize),
                tint = colors.brand,
            )
            Text(
                text = stringResource(R.string.episode_status_downloaded),
                style = emphasized,
                color = colors.brand,
            )
        }

        is EpisodeStatus.Downloading -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DownloadRing(progress = status.progress)
            Text(
                text = stringResource(R.string.episode_status_downloading),
                style = EchoPodTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}

/** 14dp 环形下载进度：轨道 outline，进度 brand，从 12 点方向顺时针。 */
@Composable
private fun DownloadRing(progress: Float) {
    val colors = EchoPodTheme.colors
    val value = progress.coerceIn(0f, 1f)
    Canvas(
        Modifier
            .size(StatusIconSize)
            .progressSemantics(value),
    ) {
        val stroke = 2.dp.toPx()
        val inset = stroke / 2
        val arcSize = size.copy(width = size.width - stroke, height = size.height - stroke)
        val topLeft = Offset(inset, inset)
        drawArc(colors.outline, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
        drawArc(
            colors.brand,
            -90f,
            360f * value,
            false,
            topLeft,
            arcSize,
            style = Stroke(stroke, cap = StrokeCap.Round)
        )
    }
}

/** 首页"最新更新"的尾部：下载图标按钮（22dp，textSecondary）。 */
@Composable
fun EpisodeDownloadButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier.size(TrailingButtonSize)) {
        Icon(
            painter = painterResource(R.drawable.ic_download),
            contentDescription = stringResource(R.string.action_download),
            modifier = Modifier.size(22.dp),
            tint = EchoPodTheme.colors.textSecondary,
        )
    }
}

/**
 * 列表尾部：48dp 圆形描边播放按钮（边框 1.5 outline，图标 18）。
 *
 * @param isPlaying 正在播的就是这一集：显示暂停。
 */
@Composable
fun EpisodePlayButton(onClick: () -> Unit, modifier: Modifier = Modifier, isPlaying: Boolean = false) {
    val colors = EchoPodTheme.colors
    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(TrailingButtonSize)
            .border(1.5.dp, colors.outline, CircleShape),
    ) {
        Icon(
            painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
            contentDescription = stringResource(if (isPlaying) R.string.player_pause else R.string.player_play),
            modifier = Modifier.size(18.dp),
            tint = colors.textPrimary,
        )
    }
}

/** 尾部"更多"按钮（20dp，textSecondary）。 */
@Composable
fun EpisodeMoreButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier.size(TrailingButtonSize)) {
        Icon(
            painter = painterResource(R.drawable.ic_more_vert),
            contentDescription = stringResource(R.string.action_more),
            modifier = Modifier.size(20.dp),
            tint = EchoPodTheme.colors.textSecondary,
        )
    }
}

// ---- 预览：与 01-设计语言-QuietPaper.png"单集条目"、01-首页.png"最新更新"对比 ----

@Composable
private fun EpisodeListItemPreviewContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        EpisodeListItem(
            state = EpisodeListItemState(
                "Compose 重组优化：我们踩过的五个坑",
                "代码与咖啡",
                "代码与咖啡 · 2 小时前 · 48 分钟"
            ),
            onClick = {},
            trailing = { EpisodeDownloadButton(onClick = {}) },
        )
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
        EpisodeListItem(
            state = EpisodeListItemState(
                "在深夜写代码的人，都在想些什么",
                "夜航电台",
                "夜航电台 · 剩余 23 分",
                EpisodeStatus.Playing
            ),
            onClick = {},
        )
        EpisodeListItem(
            state = EpisodeListItemState(
                "东京下町散步指南：从谷中到根津",
                "城市漫游者",
                "城市漫游者 · 昨天",
                EpisodeStatus.Downloading(0.4f)
            ),
            onClick = {},
        )
        EpisodeListItem(
            state = EpisodeListItemState("第 88 期：凌晨三点的发布清单", "夜航电台", "夜航电台 · 昨天 · 52 分钟", isNew = true),
            onClick = {},
            trailing = { EpisodePlayButton(onClick = {}) },
        )
        EpisodeListItem(
            state = EpisodeListItemState(
                "Room 迁移踩坑实录",
                "代码与咖啡",
                "11月3日 · 已播放",
                EpisodeStatus.Played
            ),
            onClick = {},
        )
    }
}

@Preview(name = "EpisodeListItem · Light", widthDp = 390)
@Composable
private fun EpisodeListItemLightPreview() {
    EchoPodTheme(darkTheme = false) { EpisodeListItemPreviewContent() }
}

@Preview(name = "EpisodeListItem · Dark", widthDp = 390)
@Composable
private fun EpisodeListItemDarkPreview() {
    EchoPodTheme(darkTheme = true) { EpisodeListItemPreviewContent() }
}