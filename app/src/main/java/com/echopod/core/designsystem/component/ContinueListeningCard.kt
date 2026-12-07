package com.echopod.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.core.designsystem.theme.tabularNumbers

/**
 * 继续收听卡片的显示数据，文字都由调用方格式化好。
 *
 * @param source "夜航电台 · 第 87 期"。
 * @param remaining "剩余 23 分钟"。
 * @param time "38:12 / 61:05"。
 */
@Immutable
data class ContinueListeningState(
    val podcastTitle: String,
    val source: String,
    val title: String,
    val remaining: String,
    val progress: Float,
    val time: String,
    val isPlaying: Boolean,
)

private val CardShape = RoundedCornerShape(20.dp)
private val CardElevation = 4.dp

/**
 * 首页"继续收听"卡片。
 *
 * 设计稿：Main.dc.html。`card` 底、圆角 20、内边距 16、上下两部分间距 14、`shadow` 投影。
 * 上部（封面 76 + 来源 / 标题 / 剩余）整体点击 → [onOpen]；
 * 下部：进度条（4dp，占满剩余宽度）+ 时间（等宽数字）+ 48dp 播放键 → [onTogglePlay]。
 */
@Composable
fun ContinueListeningCard(
    state: ContinueListeningState,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(CardElevation, CardShape, ambientColor = colors.shadow, spotColor = colors.shadow)
            .background(colors.card)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PodcastCover(title = state.podcastTitle, modifier = Modifier.size(76.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = state.source,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = state.title,
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = state.remaining,
                    modifier = Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.brand,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            EchoPodProgressBar(progress = state.progress, modifier = Modifier.weight(1f))
            Text(
                text = state.time,
                style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                color = colors.textSecondary,
            )
            PlayToggleButton(isPlaying = state.isPlaying, onClick = onTogglePlay, size = 48.dp, iconSize = 20.dp)
        }
    }
}

/**
 * 宽版卡片的两种尺寸。
 * - [Regular]：Medium 首页（FoldHome.dc.html）。
 * - [Dense]：Expanded 首页左栏（FoldHomeLandscape.dc.html），栏宽只有 392，封面、间距、标题都缩小。
 */
enum class WideCardSize(
    val cornerRadius: Dp,
    val padding: Dp,
    val spacing: Dp,
    val coverSize: Dp,
    val playButtonSize: Dp,
    val playIconSize: Dp,
) {
    Regular(cornerRadius = 24.dp, padding = 18.dp, spacing = 18.dp, coverSize = 108.dp, playButtonSize = 56.dp, playIconSize = 22.dp),
    Dense(cornerRadius = 20.dp, padding = 14.dp, spacing = 14.dp, coverSize = 84.dp, playButtonSize = 48.dp, playIconSize = 20.dp),
}

/**
 * 宽屏"继续收听"卡片（Medium 首页、Expanded 首页左栏）。
 *
 * `card` 底、单行排列：封面 + 来源 / 标题 / 进度条与剩余时间 + 圆形播放键，尺寸见 [WideCardSize]。
 * 宽屏不显示"38:12 / 61:05"，[ContinueListeningState.time] 不用；剩余时间直接显示 [ContinueListeningState.remaining]
 * （Medium"剩余 23 分钟"，Expanded"剩余 23 分"，由调用方格式化）。
 * 封面与文字整体点击 → [onOpen]；播放键 → [onTogglePlay]。
 */
@Composable
fun ContinueListeningWideCard(
    state: ContinueListeningState,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier,
    size: WideCardSize = WideCardSize.Regular,
) {
    val colors = EchoPodTheme.colors
    val shape = RoundedCornerShape(size.cornerRadius)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(CardElevation, shape, ambientColor = colors.shadow, spotColor = colors.shadow)
            .background(colors.card)
            .padding(size.padding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(size.spacing),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(size.spacing),
        ) {
            PodcastCover(title = state.podcastTitle, modifier = Modifier.size(size.coverSize))
            Column(Modifier.weight(1f)) {
                Text(
                    text = state.source,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = state.title,
                    modifier = Modifier.padding(top = 4.dp),
                    style = if (size == WideCardSize.Regular) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.padding(top = if (size == WideCardSize.Regular) 10.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    EchoPodProgressBar(progress = state.progress, modifier = Modifier.weight(1f))
                    Text(
                        text = state.remaining,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.brand,
                    )
                }
            }
        }
        PlayToggleButton(
            isPlaying = state.isPlaying,
            onClick = onTogglePlay,
            size = size.playButtonSize,
            iconSize = size.playIconSize,
        )
    }
}

/** `brand` 圆形播放 / 暂停键，两种卡片共用；尺寸都不小于 48dp。 */
@Composable
private fun PlayToggleButton(isPlaying: Boolean, onClick: () -> Unit, size: Dp, iconSize: Dp) {
    val colors = EchoPodTheme.colors
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(colors.brand)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
            contentDescription = stringResource(if (isPlaying) R.string.player_pause else R.string.player_resume),
            modifier = Modifier.size(iconSize),
            tint = colors.onBrand,
        )
    }
}

// ---- 预览：与 01-首页.png、02-展开-竖向首页（Medium）.png"继续收听"对比 ----

private val PreviewState = ContinueListeningState(
    podcastTitle = "夜航电台",
    source = "夜航电台 · 第 87 期",
    title = "在深夜写代码的人，都在想些什么",
    remaining = "剩余 23 分钟",
    progress = 0.62f,
    time = "38:12 / 61:05",
    isPlaying = false,
)

@Composable
private fun ContinueListeningCardPreviewContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .padding(16.dp),
    ) {
        ContinueListeningCard(state = PreviewState, onOpen = {}, onTogglePlay = {})
    }
}

@Composable
private fun ContinueListeningWideCardPreviewContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .padding(24.dp),
    ) {
        ContinueListeningWideCard(state = PreviewState, onOpen = {}, onTogglePlay = {})
        ContinueListeningWideCard(
            state = PreviewState.copy(remaining = "剩余 23 分"),
            onOpen = {},
            onTogglePlay = {},
            modifier = Modifier
                .padding(top = 24.dp)
                .width(360.dp),
            size = WideCardSize.Dense,
        )
    }
}

@Preview(name = "ContinueListeningCard · Light", widthDp = 390)
@Composable
private fun ContinueListeningCardLightPreview() {
    EchoPodTheme(darkTheme = false) { ContinueListeningCardPreviewContent() }
}

@Preview(name = "ContinueListeningCard · Dark", widthDp = 390)
@Composable
private fun ContinueListeningCardDarkPreview() {
    EchoPodTheme(darkTheme = true) { ContinueListeningCardPreviewContent() }
}

@Preview(name = "ContinueListeningWideCard · Light", widthDp = 616)
@Composable
private fun ContinueListeningWideCardLightPreview() {
    EchoPodTheme(darkTheme = false) { ContinueListeningWideCardPreviewContent() }
}

@Preview(name = "ContinueListeningWideCard · Dark", widthDp = 616)
@Composable
private fun ContinueListeningWideCardDarkPreview() {
    EchoPodTheme(darkTheme = true) { ContinueListeningWideCardPreviewContent() }
}