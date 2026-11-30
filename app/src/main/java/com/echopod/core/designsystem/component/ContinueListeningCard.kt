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
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.brand)
                    .clickable(role = Role.Button, onClick = onTogglePlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                    contentDescription = stringResource(
                        if (state.isPlaying) R.string.player_pause else R.string.player_resume,
                    ),
                    modifier = Modifier.size(20.dp),
                    tint = colors.onBrand,
                )
            }
        }
    }
}

// ---- 预览：与 01-首页.png"继续收听"对比 ----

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
