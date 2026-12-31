package com.echopod.presentation.feature.episode

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.common.time.RelativeTime
import com.echopod.core.designsystem.component.EchoPodProgressBar
import com.echopod.core.designsystem.component.PodcastCover
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.presentation.feature.podcast.EmptyEpisodes
import com.echopod.presentation.feature.podcast.EpisodeFilters
import com.echopod.presentation.feature.podcast.PodcastDetailEvent
import com.echopod.presentation.feature.podcast.PodcastDetailUiState
import com.echopod.presentation.feature.podcast.PodcastEpisodeItem
import com.echopod.presentation.feature.podcast.episodeMetaText
import kotlinx.coroutines.flow.first

/** UI 测试定位左栏列表。 */
internal const val EpisodeListPaneTag = "episode_list_pane"

// FoldEpisode.dc.html 左栏：上 14、左右 12（页头和筛选再缩进 4）；行内边距 12 × 10，行间距 2
private val PaneTop = 14.dp
private val PaneHorizontal = 12.dp
private val HeaderInset = 4.dp

/**
 * 单集详情 Expanded 左栏：节目名（点了返回）、筛选、这个节目的单集列表，正在看的那一集高亮。
 *
 * 数据来自节目详情的 ViewModel，筛选规则也和那里一致。
 *
 * @param podcastTitle 节目名和封面取自单集，不取 [state] 的头部：节目退订后那里是空的，列表仍然有。
 * @param selectedEpisodeId 右栏正在显示的单集。
 */
@Composable
internal fun EpisodeListPane(
    state: PodcastDetailUiState,
    podcastTitle: String,
    artworkUrl: String?,
    selectedEpisodeId: String,
    onBack: () -> Unit,
    onEpisodeClick: (String) -> Unit,
    onEvent: (PodcastDetailEvent) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    ScrollToSelectedOnce(state.episodes, selectedEpisodeId, listState)
    Column(
        modifier
            .fillMaxSize()
            .padding(top = PaneTop),
    ) {
        PaneHeader(
            podcastTitle = podcastTitle,
            artworkUrl = artworkUrl,
            episodeCount = state.header?.episodeCount,
            onBack = onBack,
            modifier = Modifier.padding(horizontal = PaneHorizontal),
        )
        Box(Modifier.padding(horizontal = PaneHorizontal + HeaderInset)) {
            EpisodeFilters(filter = state.filter, topPadding = 8.dp, onEvent = onEvent)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag(EpisodeListPaneTag),
            contentPadding = PaddingValues(start = PaneHorizontal, top = 6.dp, end = PaneHorizontal, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (!state.isLoading && state.episodes.isEmpty()) {
                item(key = "empty") {
                    Box(Modifier.padding(horizontal = HeaderInset)) { EmptyEpisodes(filter = state.filter) }
                }
            }
            items(state.episodes, key = { it.episodeId }) { episode ->
                EpisodeListRow(
                    item = episode,
                    selected = episode.episodeId == selectedEpisodeId,
                    onClick = { onEpisodeClick(episode.episodeId) },
                )
            }
        }
    }
}

/**
 * 打开时选中行不在屏幕里，就滚到能看见它（上面多留一行）。只做一次：之后点别的行、改筛选都不动列表。
 * 已经滚动过（折叠后再展开）也不动。
 */
@Composable
private fun ScrollToSelectedOnce(
    episodes: List<PodcastEpisodeItem>,
    selectedEpisodeId: String,
    listState: LazyListState,
) {
    val currentEpisodes by rememberUpdatedState(episodes)
    LaunchedEffect(listState) {
        val loaded = snapshotFlow { currentEpisodes }.first { it.isNotEmpty() }
        val index = loaded.indexOfFirst { it.episodeId == selectedEpisodeId }
        val layout = snapshotFlow { listState.layoutInfo }.first { info -> info.totalItemsCount == loaded.size }
        val hasScrolled = listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        val isVisible = layout.visibleItemsInfo.any { it.index == index && it.offset + it.size <= layout.viewportEndOffset }
        if (index > 0 && !hasScrolled && !isVisible) listState.scrollToItem(index - 1)
    }
}

/** 整行都是返回：箭头 + 40 封面 + 节目名 / "142 集 · 按最新排序"。 */
@Composable
private fun PaneHeader(
    podcastTitle: String,
    artworkUrl: String?,
    episodeCount: Int?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.action_back), onClick = onBack)
            .heightIn(min = 48.dp)
            .padding(HeaderInset),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_back),
            contentDescription = stringResource(R.string.action_back),
            modifier = Modifier.size(20.dp),
            tint = colors.textPrimary,
        )
        PodcastCover(
            title = podcastTitle,
            artworkUrl = artworkUrl,
            cornerRadius = 8.dp,
            modifier = Modifier.size(40.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = podcastTitle,
                style = EchoPodTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (episodeCount != null) {
                    stringResource(R.string.episode_list_subtitle, episodeCount)
                } else {
                    stringResource(R.string.episode_list_sort_latest)
                },
                style = EchoPodTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
    }
}

/** 左栏的一行：没有播放键和分隔线，其余规则同节目详情的 `PodcastEpisodeRow`。 */
@Composable
private fun EpisodeListRow(item: PodcastEpisodeItem, selected: Boolean, onClick: () -> Unit) {
    val colors = EchoPodTheme.colors
    val inProgress = item.remainingMinutes != null
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(if (selected) Modifier.background(colors.brandContainer) else Modifier)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = episodeMetaText(item),
            style = EchoPodTheme.typography.bodySmall.copy(
                fontWeight = if (inProgress) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = when {
                selected -> colors.onBrandContainer
                inProgress -> colors.brand
                else -> colors.textSecondary
            },
            maxLines = 1,
        )
        Text(
            text = item.title,
            modifier = Modifier.padding(top = 3.dp),
            style = EchoPodTheme.typography.titleSmall.copy(
                fontWeight = if (item.isPlayed) FontWeight.Medium else FontWeight.SemiBold,
            ),
            color = when {
                selected -> colors.onBrandContainer
                item.isPlayed -> colors.textSecondary
                else -> colors.textPrimary
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        item.listenProgress?.let { progress ->
            EchoPodProgressBar(
                progress = progress,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .width(120.dp),
                height = 3.dp,
            )
        }
    }
}

// ---- 预览 ----

@Preview(name = "单集列表左栏", widthDp = 300, heightDp = 560)
@Composable
private fun EpisodeListPanePreview() {
    val first = PodcastEpisodeItem(
        episodeId = "e142",
        title = "#142 Compose 重组优化：我们踩过的五个坑",
        published = RelativeTime.HoursAgo(2),
        durationMinutes = 48,
        remainingMinutes = null,
        listenProgress = null,
        isPlayed = false,
        isNew = false,
    )
    val episodes = listOf(
        first,
        first.copy(
            episodeId = "e141",
            title = "#141 Media3 后台播放，比想象中复杂",
            published = RelativeTime.Date(11, 17),
            remainingMinutes = 21,
            listenProgress = 0.58f,
        ),
        first.copy(
            episodeId = "e139",
            title = "#139 Room 迁移踩坑实录",
            published = RelativeTime.Date(11, 3),
            isPlayed = true,
        ),
    )
    EchoPodTheme {
        EpisodeListPane(
            state = PodcastDetailUiState(isLoading = false, episodes = episodes),
            podcastTitle = "代码与咖啡",
            artworkUrl = null,
            selectedEpisodeId = "e142",
            onBack = {},
            onEpisodeClick = {},
            onEvent = {},
            modifier = Modifier.background(EchoPodTheme.colors.background),
        )
    }
}
