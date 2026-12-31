package com.echopod.presentation.feature.episode

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echopod.R
import com.echopod.core.common.time.RelativeTime
import com.echopod.core.designsystem.component.ButtonVariant
import com.echopod.core.designsystem.component.EchoPodButton
import com.echopod.core.designsystem.component.PodcastCover
import com.echopod.core.designsystem.component.SegmentedTabRow
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.domain.podcast.model.Chapter
import com.echopod.presentation.feature.common.ChapterList
import com.echopod.presentation.feature.common.durationText
import com.echopod.presentation.feature.common.relativeTimeText
import com.echopod.presentation.feature.common.rememberTimeLinkedText

/** UI 测试定位整页列表。 */
internal const val EpisodeDetailListTag = "episode_detail_list"

/** 右栏内容的上边距（FoldEpisode.dc.html）；没有顶栏。 */
private val PaneTop = 22.dp

/**
 * 三种头部，其余内容相同：
 * - [Compact]：对应 EpisodeDetail.dc.html，56 小封面 + 节目名，标题单独一行；
 * - [Medium]：对应 FoldEpisodePortrait.dc.html，124 大封面在左、标题在右，顶栏显示节目名；
 * - [Pane]：对应 FoldEpisode.dc.html 的右栏，没有封面和顶栏（返回、节目名在左栏）。
 */
enum class EpisodeDetailStyle(internal val sectionGap: Dp, internal val playButtonHeight: Dp) {
    Compact(sectionGap = 16.dp, playButtonHeight = 52.dp),
    Medium(sectionGap = 18.dp, playButtonHeight = 48.dp),
    Pane(sectionGap = 14.dp, playButtonHeight = 48.dp),
}

/**
 * 单集详情（无状态）。整页一个列表：头部、播放按钮、页签、内容依次是一项，一起滚动。
 *
 * 加载中什么都不画（和节目详情一样，避免闪一下"找不到"）。
 *
 * @param horizontalPadding 页边距：Compact 16、Medium 24、右栏 22。
 * @param bottomPadding 底部额外留白（迷你播放器）；系统导航栏由列表最后的 inset 占位处理。
 */
@Composable
fun EpisodeDetailScreen(
    state: EpisodeDetailUiState,
    onEvent: (EpisodeDetailEvent) -> Unit,
    modifier: Modifier = Modifier,
    style: EpisodeDetailStyle = EpisodeDetailStyle.Compact,
    horizontalPadding: Dp = 16.dp,
    bottomPadding: Dp = 0.dp,
    listState: LazyListState = rememberLazyListState(),
) {
    val header = state.header
    Column(modifier) {
        if (style != EpisodeDetailStyle.Pane) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            TopBar(
                podcastTitle = header?.podcastTitle.takeIf { style == EpisodeDetailStyle.Medium },
                onBack = { onEvent(EpisodeDetailEvent.BackClicked) },
                onPodcastClick = { header?.let { onEvent(EpisodeDetailEvent.PodcastClicked(it.podcastId)) } },
                // 图标按钮 48 宽、图标 24：左右各收进 12，图标和内容左边缘对齐
                modifier = Modifier.padding(horizontal = horizontalPadding - 12.dp, vertical = 4.dp),
            )
        }
        when {
            state.isNotFound -> EpisodeNotFound(
                onBack = { onEvent(EpisodeDetailEvent.BackClicked) },
                modifier = Modifier.fillMaxSize(),
            )

            header != null -> LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(EpisodeDetailListTag),
                contentPadding = PaddingValues(
                    start = horizontalPadding,
                    top = if (style == EpisodeDetailStyle.Pane) PaneTop else 8.dp,
                    end = horizontalPadding,
                    bottom = 16.dp + bottomPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(style.sectionGap),
            ) {
                item(key = "header") {
                    when (style) {
                        EpisodeDetailStyle.Compact -> CompactHeader(header, onEvent)
                        EpisodeDetailStyle.Medium -> MediumHeader(header)
                        EpisodeDetailStyle.Pane -> PaneHeader(header)
                    }
                }
                item(key = "play") {
                    PlayButton(
                        playState = state.playState,
                        onClick = { onEvent(EpisodeDetailEvent.PlayClicked(header.episodeId)) },
                        modifier = Modifier.height(style.playButtonHeight),
                    )
                }
                item(key = "tabs") {
                    SegmentedTabRow(
                        labels = state.tabs.map { tabLabel(it, state.chapters.size) },
                        selectedIndex = state.tabs.indexOf(state.tab),
                        onSelect = { onEvent(EpisodeDetailEvent.TabSelected(state.tabs[it])) },
                        selectedColor = EchoPodTheme.colors.card,
                        selectedTextColor = EchoPodTheme.colors.textPrimary,
                    )
                }
                item(key = "content") {
                    TabContent(state) { startMs ->
                        onEvent(EpisodeDetailEvent.ChapterClicked(header.episodeId, startMs))
                    }
                }
                item(key = "nav-bar") { Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars)) }
            }
        }
    }
}

/** 返回按钮；Medium 右边是可点的节目名（[podcastTitle] 为 null 时不画）。 */
@Composable
private fun TopBar(
    podcastTitle: String?,
    onBack: () -> Unit,
    onPodcastClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(
                painter = painterResource(R.drawable.ic_back),
                contentDescription = stringResource(R.string.action_back),
                tint = colors.textPrimary,
            )
        }
        if (podcastTitle != null) {
            Box(
                Modifier
                    .weight(1f, fill = false)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClick = onPodcastClick)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = podcastTitle,
                    style = EchoPodTheme.typography.labelLarge,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Compact 头部：小封面 + 节目名（整行可点）、标题、元信息。 */
@Composable
private fun CompactHeader(header: EpisodeHeader, onEvent: (EpisodeDetailEvent) -> Unit) {
    val colors = EchoPodTheme.colors
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button) { onEvent(EpisodeDetailEvent.PodcastClicked(header.podcastId)) },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PodcastCover(
                title = header.podcastTitle,
                artworkUrl = header.artworkUrl,
                cornerRadius = 10.dp,
                modifier = Modifier.size(56.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = header.podcastTitle,
                        modifier = Modifier.weight(1f, fill = false),
                        style = EchoPodTheme.typography.titleSmall,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        modifier = Modifier
                            .padding(start = 2.dp)
                            .size(16.dp),
                        tint = colors.textSecondary,
                    )
                }
                SourceLine(listOfNotNull(numberText(header), dateText(header)))
            }
        }
        EpisodeTitle(header.title, Modifier.padding(top = 16.dp), fontSize = 22, lineHeight = 30)
        MetaLine(header, Modifier.padding(top = 10.dp))
    }
}

/** Medium 头部：大封面在左，来源、标题、元信息在右。 */
@Composable
private fun MediumHeader(header: EpisodeHeader) {
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
        PodcastCover(
            title = header.podcastTitle,
            artworkUrl = header.artworkUrl,
            cornerRadius = 18.dp,
            modifier = Modifier.size(124.dp),
        )
        Column(Modifier.weight(1f)) {
            SourceLine(listOfNotNull(header.podcastTitle, numberText(header), dateText(header)))
            EpisodeTitle(header.title, Modifier.padding(top = 6.dp), fontSize = 24, lineHeight = 31)
            MetaLine(header, Modifier.padding(top = 8.dp))
        }
    }
}

/** 右栏头部：只有文字，封面和返回在左栏。 */
@Composable
private fun PaneHeader(header: EpisodeHeader) {
    Column {
        SourceLine(listOfNotNull(header.podcastTitle, numberText(header), dateText(header)))
        EpisodeTitle(header.title, Modifier.padding(top = 6.dp), fontSize = 22, lineHeight = 30)
        MetaLine(header, Modifier.padding(top = 6.dp))
    }
}

/** 只有"章节 5"要带数量；多传的参数对没有占位符的文字没有影响，但分开写更清楚。 */
@Composable
private fun tabLabel(tab: EpisodeTab, chapterCount: Int): String =
    if (tab == EpisodeTab.Chapters) stringResource(tab.labelRes, chapterCount) else stringResource(tab.labelRes)

@Composable
private fun numberText(header: EpisodeHeader): String? =
    header.number?.let { stringResource(R.string.episode_number, it) }

@Composable
private fun dateText(header: EpisodeHeader): String? = header.published?.let { relativeTimeText(it) }

@Composable
private fun SourceLine(parts: List<String>) {
    if (parts.isEmpty()) return
    Text(
        text = parts.joinToString(" · "),
        style = EchoPodTheme.typography.bodySmall,
        color = EchoPodTheme.colors.textSecondary,
    )
}

/** 完整显示，不截断：详情页是唯一能看到全名的地方。 */
@Composable
private fun EpisodeTitle(title: String, modifier: Modifier, fontSize: Int, lineHeight: Int) {
    Text(
        text = title,
        modifier = modifier.semantics { heading() },
        style = EchoPodTheme.typography.headlineSmall.copy(fontSize = fontSize.sp, lineHeight = lineHeight.sp),
        color = EchoPodTheme.colors.textPrimary,
    )
}

/** "48 分钟 · 35.2 MB · 来源 RSS"，feed 没给的不显示。 */
@Composable
private fun MetaLine(header: EpisodeHeader, modifier: Modifier = Modifier) {
    Text(
        text = listOfNotNull(
            header.durationMinutes?.let { durationText(it) },
            header.sizeMb?.let { stringResource(R.string.episode_size_mb, it) },
            stringResource(R.string.episode_source_rss),
        ).joinToString(" · "),
        modifier = modifier,
        style = EchoPodTheme.typography.bodyMedium,
        color = EchoPodTheme.colors.textSecondary,
    )
}

@Composable
private fun PlayButton(playState: EpisodePlayState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    EchoPodButton(
        text = stringResource(
            when (playState) {
                EpisodePlayState.Play -> R.string.player_play
                EpisodePlayState.Resume -> R.string.player_resume
                EpisodePlayState.Pause -> R.string.player_pause
            },
        ),
        onClick = onClick,
        modifier = modifier,
        variant = ButtonVariant.Brand,
        leadingIcon = if (playState == EpisodePlayState.Pause) R.drawable.ic_pause else R.drawable.ic_play,
    )
}

@Composable
private fun TabContent(state: EpisodeDetailUiState, onPlayFrom: (Long) -> Unit) {
    when (state.tab) {
        EpisodeTab.Summary ->
            if (state.summary.isEmpty()) {
                EmptyText(stringResource(R.string.player_summary_empty))
            } else {
                Text(
                    text = rememberTimeLinkedText(AnnotatedString(state.summary), state.durationMs, onPlayFrom),
                    style = EchoPodTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                    color = EchoPodTheme.colors.textPrimary,
                )
            }

        EpisodeTab.ShowNotes ->
            if (state.showNotesHtml == null) {
                EmptyText(stringResource(R.string.episode_show_notes_empty))
            } else {
                ShowNotes(state.showNotesHtml, state.durationMs, onPlayFrom)
            }

        EpisodeTab.Chapters -> ChapterList(state.chapters, state.currentChapterIndex, { onPlayFrom(it.startMs) })
    }
}

@Composable
private fun EmptyText(text: String) {
    Text(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        style = EchoPodTheme.typography.bodyMedium,
        color = EchoPodTheme.colors.textSecondary,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun EpisodeNotFound(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.episode_not_found_title),
            style = EchoPodTheme.typography.titleMedium,
            color = colors.textPrimary,
        )
        Text(
            text = stringResource(R.string.episode_not_found_message),
            modifier = Modifier.padding(top = 8.dp),
            style = EchoPodTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        EchoPodButton(
            text = stringResource(R.string.action_back),
            onClick = onBack,
            modifier = Modifier.padding(top = 16.dp),
            variant = ButtonVariant.Text,
        )
    }
}

// ---- 预览：固定样本，无需网络或 ViewModel ----

private val PreviewState = EpisodeDetailUiState(
    isLoading = false,
    header = EpisodeHeader(
        episodeId = "e142",
        podcastId = "coffee-code",
        podcastTitle = "代码与咖啡",
        artworkUrl = null,
        title = "Compose 重组优化：我们踩过的五个坑",
        number = 142,
        published = RelativeTime.Date(11, 24),
        durationMinutes = 48,
        sizeMb = "35.2",
    ),
    showNotesHtml = """
        <p>这一期聊聊 <b>重组</b>。</p>
        <ul><li>坑一：不稳定的 lambda 参数</li><li>坑二：直接读取高频状态</li></ul>
        <p>工具：<a href="https://example.com/metrics">Compose Compiler Metrics</a>、
        <a href="https://example.com/inspector">Layout Inspector</a></p>
    """.trimIndent(),
    chapters = listOf(Chapter(0, "开场：最近都在忙什么"), Chapter(272_000, "坑一：不稳定的 lambda 参数")),
)

@Composable
private fun PreviewSurface(darkTheme: Boolean, style: EpisodeDetailStyle, padding: Dp) {
    EchoPodTheme(darkTheme = darkTheme) {
        EpisodeDetailScreen(
            state = PreviewState,
            onEvent = {},
            modifier = Modifier.background(EchoPodTheme.colors.background),
            style = style,
            horizontalPadding = padding,
        )
    }
}

@Preview(name = "单集详情 · Compact · Light", widthDp = 390, heightDp = 844)
@Composable
private fun EpisodeDetailCompactPreview() = PreviewSurface(false, EpisodeDetailStyle.Compact, 16.dp)

@Preview(name = "单集详情 · Compact · Dark", widthDp = 390, heightDp = 844)
@Composable
private fun EpisodeDetailCompactDarkPreview() = PreviewSurface(true, EpisodeDetailStyle.Compact, 16.dp)

@Preview(name = "单集详情 · Medium", widthDp = 616, heightDp = 840)
@Composable
private fun EpisodeDetailMediumPreview() = PreviewSurface(false, EpisodeDetailStyle.Medium, 24.dp)

@Preview(name = "单集详情 · Expanded 右栏", widthDp = 450, heightDp = 688)
@Composable
private fun EpisodeDetailPanePreview() = PreviewSurface(false, EpisodeDetailStyle.Pane, 22.dp)
