package com.echopod.presentation.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.component.EpisodeStatus
import com.echopod.core.designsystem.component.PodcastCover
import com.echopod.core.designsystem.component.PodcastGridItem
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.presentation.feature.common.durationText
import com.echopod.presentation.feature.common.relativeTimeText

// 首页宽屏（Medium，周四 Expanded 复用）专用的小组件。设计稿：FoldHome.dc.html。

private val SearchBarShape = RoundedCornerShape(24.dp)
private val EpisodeCardShape = RoundedCornerShape(16.dp)

/** Medium 订阅一行几列（设计稿 5 列，gap 14）。 */
internal const val MediumSubscriptionColumns = 5
private val SubscriptionGridGap = 14.dp

/**
 * 页头右侧的搜索框样式按钮：240×48、圆角 24、`container` 底、图标 20 + "搜索节目或主播"。
 *
 * 首页不在这里输入：设计稿点击后跳到发现页，搜索框在那里。所以它是一个按钮，发 [HomeEvent.SearchClicked]。
 */
@Composable
internal fun HomeSearchBar(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    Row(
        modifier = modifier
            .width(240.dp)
            .height(48.dp)
            .clip(SearchBarShape)
            .background(colors.container)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = colors.textSecondary,
        )
        Text(
            text = stringResource(R.string.home_search_hint),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Normal),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * "我的订阅"网格的一行：[columns] 列等宽，只显示前 [columns] 个，其余从"全部 N"进入订阅页。
 * 不足 [columns] 个时用空位补齐，列宽不变。
 */
@Composable
internal fun SubscriptionGridRow(
    subscriptions: List<HomeSubscription>,
    columns: Int,
    onPodcastClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown = subscriptions.take(columns)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SubscriptionGridGap),
    ) {
        shown.forEach { podcast ->
            PodcastGridItem(
                title = podcast.title,
                onClick = { onPodcastClick(podcast.podcastId) },
                modifier = Modifier.weight(1f),
                hasUpdate = podcast.hasUpdate,
            )
        }
        repeat(columns - shown.size) { Spacer(Modifier.weight(1f)) }
    }
}

/**
 * "最新更新"卡片（两列网格里的一格）：`card` 底、圆角 16、内边距 12；封面 56 + 标题（两行）+ "2 小时前 · 48 分钟"。
 *
 * 设计稿的卡片没有节目名（封面已经表明）和下载键；已听完的单集标题变灰，与 [com.echopod.core.designsystem.component.EpisodeListItem] 一致。
 */
@Composable
internal fun LatestEpisodeCard(
    episode: HomeEpisode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    val played = episode.status == EpisodeStatus.Played
    Row(
        modifier = modifier
            .clip(EpisodeCardShape)
            .background(colors.card)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PodcastCover(title = episode.podcastTitle, modifier = Modifier.size(56.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = episode.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (played) FontWeight.Medium else FontWeight.SemiBold,
                ),
                color = if (played) colors.textSecondary else colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    R.string.home_episode_meta_short,
                    relativeTimeText(episode.published),
                    episode.remainingMinutes?.let { stringResource(R.string.home_episode_remaining, it) }
                        ?: durationText(episode.durationMinutes),
                ),
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}