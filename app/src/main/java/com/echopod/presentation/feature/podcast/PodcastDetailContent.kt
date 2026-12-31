package com.echopod.presentation.feature.podcast

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echopod.R
import com.echopod.core.common.time.RelativeTime
import com.echopod.core.designsystem.component.ButtonVariant
import com.echopod.core.designsystem.component.EchoPodButton
import com.echopod.core.designsystem.component.EchoPodProgressBar
import com.echopod.core.designsystem.component.FilterChipItem
import com.echopod.core.designsystem.component.FilterChipRow
import com.echopod.core.designsystem.component.PodcastCover
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.domain.podcast.model.EpisodeFilter
import com.echopod.domain.podcast.model.UpdateFrequency
import com.echopod.presentation.feature.common.durationText
import com.echopod.presentation.feature.common.relativeTimeText

/** UI 测试定位单集列表。 */
internal const val PodcastEpisodeListTag = "podcast_episode_list"

/**
 * 两种外观：
 * - [Page]：单独页面（Compact / Medium 的 NavHost 目的地），对应 PodcastDetail.dc.html：
 *   顶栏（返回、分享）、116 大封面 + 标题、两行简介可展开、"已订阅 / 播放最新一集"。
 * - [Pane]：嵌在栏里（首页 Expanded 右栏、订阅页），对应 FoldListDetail.dc.html 的详情栏：
 *   没有顶栏，88 封面横排小头部、简介一行，"播放最新一集"在前、分享按钮在按钮行右侧。
 */
enum class PodcastDetailStyle { Page, Pane }

/** 左上角（[PodcastDetailStyle.Page]）或头部右上角（[PodcastDetailStyle.Pane]）的导航按钮。 */
enum class PodcastDetailNavigation { Back, Close, None }

private val SectionGap = 14.dp
private val PageCoverSize = 116.dp
private val PaneCoverSize = 88.dp
private val CoverRadius = 14.dp
private val EpisodeTitleLineHeight = 21.sp     // 15 × 1.4
private val DescriptionLineHeight = 22.sp      // 14 × 1.6
private val ProgressWidth = 140.dp
private val PaneTop = 20.dp

/**
 * 节目详情内容（无状态）。四个入口共用，外层只负责背景、insets 和事件去向（见 PodcastDetailRoute.kt）。
 *
 * 加载中什么都不画（和首页一样，避免闪一下"找不到"）；[PodcastDetailUiState.isNotFound] 时显示空状态。
 *
 * @param horizontalPadding 页边距：Compact 16、Medium 24、栏内 20。
 * @param bottomPadding 列表底部额外留白（迷你播放器）；系统导航栏由列表最后的 inset 占位处理。
 */
@Composable
fun PodcastDetailContent(
    state: PodcastDetailUiState,
    onEvent: (PodcastDetailEvent) -> Unit,
    modifier: Modifier = Modifier,
    style: PodcastDetailStyle = PodcastDetailStyle.Page,
    navigation: PodcastDetailNavigation = PodcastDetailNavigation.Back,
    horizontalPadding: Dp = 16.dp,
    bottomPadding: Dp = 0.dp,
    listState: LazyListState = rememberLazyListState(),
) {
    Column(modifier) {
        if (style == PodcastDetailStyle.Page) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            PageTopBar(
                navigation = navigation,
                showShare = state.header != null,
                onEvent = onEvent,
                // 图标按钮 48 宽、图标 24：左右各收进 12，图标和内容左边缘对齐
                modifier = Modifier.padding(horizontal = horizontalPadding - 12.dp, vertical = 4.dp),
            )
        }
        val header = state.header
        when {
            state.isNotFound -> PodcastNotFound(
                showBack = navigation != PodcastDetailNavigation.None,
                onBack = { onEvent(PodcastDetailEvent.BackClicked) },
                modifier = Modifier.fillMaxSize(),
            )

            header != null -> LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(PodcastEpisodeListTag),
                contentPadding = PaddingValues(
                    start = horizontalPadding,
                    top = if (style == PodcastDetailStyle.Pane) PaneTop else 8.dp,
                    end = horizontalPadding,
                    bottom = 16.dp + bottomPadding,
                ),
            ) {
                item(key = "header") {
                    if (style == PodcastDetailStyle.Page) {
                        PageHeader(header, state.isDescriptionExpanded, onEvent)
                    } else {
                        PaneHeader(header, navigation, onEvent)
                    }
                }
                item(key = "actions") {
                    ActionRow(style, state.latestEpisodeId, onEvent, Modifier.padding(top = SectionGap))
                }
                item(key = "filters") {
                    EpisodeFilters(filter = state.filter, onEvent = onEvent)
                }
                if (state.episodes.isEmpty()) {
                    item(key = "empty") {
                        EmptyEpisodes(filter = state.filter)
                    }
                }
                itemsIndexed(state.episodes, key = { _, episode -> "episode:${episode.episodeId}" }) { index, episode ->
                    PodcastEpisodeRow(
                        item = episode,
                        onClick = { onEvent(PodcastDetailEvent.EpisodeClicked(episode.episodeId)) },
                        onPlay = { onEvent(PodcastDetailEvent.PlayEpisodeClicked(episode.episodeId)) },
                        showDivider = index < state.episodes.lastIndex,
                    )
                }
                // 系统导航栏：外壳已经消费时（Compact 有底部栏、Expanded 纸面）为 0
                item(key = "nav-bar") { Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars)) }
            }
        }
    }

    val dialogTitle = state.header?.title
    if (state.isUnsubscribeDialogVisible && dialogTitle != null) {
        UnsubscribeDialog(title = dialogTitle, onEvent = onEvent)
    }
}

@Composable
fun PageTopBar(
    navigation: PodcastDetailNavigation,
    showShare: Boolean,
    onEvent: (PodcastDetailEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (navigation != PodcastDetailNavigation.None) {
            NavigationButton(navigation, onClick = { onEvent(PodcastDetailEvent.BackClicked) })
        }
        Spacer(Modifier.weight(1f))
        if (showShare) ShareButton(onClick = { onEvent(PodcastDetailEvent.ShareClicked) })
    }
}

@Composable
private fun NavigationButton(navigation: PodcastDetailNavigation, onClick: () -> Unit) {
    val close = navigation == PodcastDetailNavigation.Close
    IconButton(onClick = onClick) {
        Icon(
            painter = painterResource(if (close) R.drawable.ic_close else R.drawable.ic_back),
            contentDescription = stringResource(if (close) R.string.action_close else R.string.action_back),
            tint = EchoPodTheme.colors.textPrimary,
        )
    }
}

@Composable
private fun ShareButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            painter = painterResource(R.drawable.ic_share),
            contentDescription = stringResource(R.string.action_share),
            modifier = Modifier.size(22.dp),
            tint = EchoPodTheme.colors.textPrimary,
        )
    }
}

@Composable
fun PageHeader(
    header: PodcastHeader,
    isDescriptionExpanded: Boolean,
    onEvent: (PodcastDetailEvent) -> Unit,
) {
    val colors = EchoPodTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(SectionGap)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            PodcastCover(
                title = header.title,
                artworkUrl = header.artworkUrl,
                cornerRadius = CoverRadius,
                modifier = Modifier.size(PageCoverSize)
            )
            Column(modifier = Modifier.padding(bottom = 4.dp)) {
                Text(
                    text = header.title,
                    style = EchoPodTheme.typography.headlineSmall,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (header.author.isNotBlank()) {
                    Text(
                        text = header.author,
                        modifier = Modifier.padding(top = 6.dp),
                        style = EchoPodTheme.typography.bodyLarge.copy(
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        ),
                        color = colors.textBody,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = listOfNotNull(
                        header.category,
                        stringResource(R.string.podcast_episode_count, header.episodeCount),
                        frequencyText(header.updateFrequency)
                    ).joinToString(" · "),
                    modifier = Modifier.padding(top = 6.dp),
                    style = EchoPodTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }
        if (header.description.isNotBlank()) {
            ExpandableDescription(
                text = header.description,
                expanded = isDescriptionExpanded
            ) {
                onEvent(PodcastDetailEvent.DescriptionToggled)
            }
        }
    }
}

@Composable
private fun PaneHeader(
    header: PodcastHeader,
    navigation: PodcastDetailNavigation,
    onEvent: (PodcastDetailEvent) -> Unit,
) {
    val colors = EchoPodTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        PodcastCover(
            title = header.title,
            artworkUrl = header.artworkUrl,
            cornerRadius = CoverRadius,
            modifier = Modifier.size(PaneCoverSize),
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = header.title,
                style = EchoPodTheme.typography.headlineSmall,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(
                    header.author.takeIf { it.isNotBlank() },
                    header.category,
                    stringResource(R.string.podcast_episode_count, header.episodeCount),
                ).joinToString(" · "),
                modifier = Modifier.padding(top = 4.dp),
                style = EchoPodTheme.typography.bodyMedium,
                color = colors.textBody,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (header.description.isNotBlank()) {
                Text(
                    text = header.description,
                    modifier = Modifier.padding(top = 4.dp),
                    style = EchoPodTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (navigation != PodcastDetailNavigation.None) {
            NavigationButton(navigation, onClick = { onEvent(PodcastDetailEvent.BackClicked) })
        }
    }
}

/**
 * 简介：收起时最多两行。只有真的被截断（或已展开）才显示"展开 / 收起"。
 *
 * 设计稿的"展开"接在第二行末尾；这里放在简介下面一行，文字和触控区（48dp 高）都不和正文挤在一起。
 */
@Composable
private fun ExpandableDescription(text: String, expanded: Boolean, onToggle: () -> Unit) {
    val colors = EchoPodTheme.colors
    var overflowed by remember(text) { mutableStateOf(false) }
    Column {
        Text(
            text = text,
            style = EchoPodTheme.typography.bodyLarge.copy(
                fontSize = 14.sp,
                lineHeight = DescriptionLineHeight
            ),
            color = colors.textBody,
            maxLines = if (expanded) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflowed = it.hasVisualOverflow },
        )
        if (overflowed || expanded) {
            Text(
                text = stringResource(if (expanded) R.string.podcast_description_collapse else R.string.podcast_description_expand),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(role = Role.Button, onClick = onToggle),
                style = EchoPodTheme.typography.titleSmall,
                color = colors.brand,
            )
        }
    }
}

@Composable
private fun frequencyText(frequency: UpdateFrequency): String = stringResource(
    when (frequency) {
        UpdateFrequency.Daily -> R.string.podcast_frequency_daily
        UpdateFrequency.Weekly -> R.string.podcast_frequency_weekly
        UpdateFrequency.Biweekly -> R.string.podcast_frequency_biweekly
        UpdateFrequency.Monthly -> R.string.podcast_frequency_monthly
        UpdateFrequency.Irregular -> R.string.podcast_frequency_irregular
    },
)

@Composable
private fun ActionRow(
    style: PodcastDetailStyle,
    latestEpisodeId: String?,
    onEvent: (PodcastDetailEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val subscribed: @Composable () -> Unit = {
        EchoPodButton(
            text = stringResource(R.string.action_subscribed),
            onClick = { onEvent(PodcastDetailEvent.SubscribedClicked) },
            variant = ButtonVariant.Tonal,
            leadingIcon = R.drawable.ic_check,
        )
    }
    val playLatest: @Composable (Modifier) -> Unit = { buttonModifier ->
        EchoPodButton(
            text = stringResource(R.string.podcast_play_latest),
            onClick = { latestEpisodeId?.let { onEvent(PodcastDetailEvent.PlayLatestClicked(it)) } },
            modifier = buttonModifier,
            leadingIcon = R.drawable.ic_play,
            enabled = latestEpisodeId != null,
        )
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (style == PodcastDetailStyle.Page) {
            subscribed()
            playLatest(Modifier.weight(1f))
        } else {
            playLatest(Modifier)
            subscribed()
            Spacer(Modifier.weight(1f))
            ShareButton(onClick = { onEvent(PodcastDetailEvent.ShareClicked) })
        }
    }
}

/** "全部 / 未播放"，单集详情 Expanded 左栏也用。 */
@Composable
internal fun EpisodeFilters(
    filter: EpisodeFilter,
    topPadding: Dp = SectionGap + 6.dp,
    onEvent: (PodcastDetailEvent) -> Unit,
) {
    FilterChipRow(
        items = listOf(
            FilterChipItem(stringResource(R.string.podcast_filter_all)),
            FilterChipItem(stringResource(R.string.podcast_filter_unplayed)),
        ),
        selectedIndex = filter.ordinal,
        onSelect = { onEvent(PodcastDetailEvent.FilterSelected(EpisodeFilter.entries[it])) },
        modifier = Modifier.padding(top = topPadding, bottom = 6.dp),
        contentPadding = PaddingValues(0.dp),
    )
}

@Composable
internal fun EmptyEpisodes(filter: EpisodeFilter) {
    Text(
        text = stringResource(
            when (filter) {
                EpisodeFilter.All -> R.string.podcast_episodes_empty
                EpisodeFilter.Unplayed -> R.string.podcast_episodes_all_played
            },
        ),
        modifier = Modifier.padding(vertical = 24.dp),
        style = EchoPodTheme.typography.bodyMedium,
        color = EchoPodTheme.colors.textSecondary,
    )
}

/**
 * 单集一行（PodcastDetail.dc.html）：元信息在上（新单集圆点 / "剩余 N 分" / "已播放"），标题在下，
 * 正在听时再加一条 140 宽的进度条；右侧 48 圆形播放键，正在听时实心雾青。
 *
 * 和 [com.echopod.core.designsystem.component.EpisodeListItem] 不同：没有封面（整页都是同一个节目），元信息和标题的上下顺序相反，
 * 所以单独写在节目详情里，不放进 designsystem。
 */
@Composable
internal fun PodcastEpisodeRow(
    item: PodcastEpisodeItem,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    showDivider: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    val inProgress = item.remainingMinutes != null
    Column(modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.isNew) {
                        Box(
                            Modifier
                                .size(7.dp)
                                .background(colors.updateDot, CircleShape),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = episodeMetaText(item),
                        style = if (inProgress) {
                            EchoPodTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                        } else {
                            EchoPodTheme.typography.bodySmall
                        },
                        color = if (inProgress) colors.brand else colors.textSecondary,
                        maxLines = 1,
                    )
                }
                Text(
                    text = item.title,
                    modifier = Modifier.padding(top = 4.dp),
                    style = EchoPodTheme.typography.bodyLarge.copy(
                        fontWeight = if (item.isPlayed) FontWeight.Medium else FontWeight.SemiBold,
                        lineHeight = EpisodeTitleLineHeight,
                    ),
                    color = if (item.isPlayed) colors.textSecondary else colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                item.listenProgress?.let { progress ->
                    EchoPodProgressBar(
                        progress = progress,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .width(ProgressWidth),
                        height = 3.dp,
                    )
                }
            }
            EpisodeRowPlayButton(
                isPlaying = item.isPlaying,
                inProgress = inProgress,
                played = item.isPlayed,
                onClick = onPlay,
            )
        }
        if (showDivider) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.divider),
            )
        }
    }
}

/** "2 小时前 · 48 分钟""11月17日 · 剩余 21 分""11月3日 · 已播放"。时长未知（0）时只显示时间。 */
@Composable
internal fun episodeMetaText(item: PodcastEpisodeItem): String {
    val published = relativeTimeText(item.published)
    val second = when {
        item.remainingMinutes != null -> stringResource(R.string.home_episode_remaining, item.remainingMinutes)
        item.isPlayed -> stringResource(R.string.podcast_episode_played)
        item.durationMinutes > 0 -> durationText(item.durationMinutes)
        else -> return published
    }
    return stringResource(R.string.podcast_episode_meta, published, second)
}

/** 正在播的那一集显示暂停；底色和图标颜色只看收听进度，播放和暂停之间不跳变。 */
@Composable
private fun EpisodeRowPlayButton(isPlaying: Boolean, inProgress: Boolean, played: Boolean, onClick: () -> Unit) {
    val colors = EchoPodTheme.colors
    val shape = Modifier
        .size(48.dp)
        .then(
            if (inProgress) Modifier.background(colors.brand, CircleShape)
            else Modifier.border(1.5.dp, colors.outline, CircleShape),
        )
    IconButton(onClick = onClick, modifier = shape) {
        Icon(
            painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
            contentDescription = stringResource(
                when {
                    isPlaying -> R.string.player_pause
                    inProgress -> R.string.player_resume
                    played -> R.string.player_replay
                    else -> R.string.player_play
                },
            ),
            modifier = Modifier.size(18.dp),
            tint = when {
                inProgress -> colors.onBrand
                played -> colors.textSecondary
                else -> colors.textPrimary
            },
        )
    }
}

@Composable
private fun PodcastNotFound(showBack: Boolean, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.podcast_not_found_title),
            style = EchoPodTheme.typography.titleMedium,
            color = colors.textPrimary,
        )
        Text(
            text = stringResource(R.string.podcast_not_found_message),
            modifier = Modifier.padding(top = 8.dp),
            style = EchoPodTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        if (showBack) {
            EchoPodButton(
                text = stringResource(R.string.action_back),
                onClick = onBack,
                modifier = Modifier.padding(top = 16.dp),
                variant = ButtonVariant.Text,
            )
        }
    }
}

/** 取消订阅确认框。颜色全部从令牌传入，不用 M3 默认的 surfaceContainerHigh / primary。 */
@Composable
private fun UnsubscribeDialog(title: String, onEvent: (PodcastDetailEvent) -> Unit) {
    val colors = EchoPodTheme.colors
    val dismiss = { onEvent(PodcastDetailEvent.UnsubscribeDismissed) }
    AlertDialog(
        onDismissRequest = dismiss,
        confirmButton = {
            EchoPodButton(
                text = stringResource(R.string.podcast_unsubscribe_confirm),
                onClick = { onEvent(PodcastDetailEvent.UnsubscribeConfirmed) },
                variant = ButtonVariant.Text,
            )
        },
        dismissButton = {
            EchoPodButton(text = stringResource(R.string.action_cancel), onClick = dismiss, variant = ButtonVariant.Text)
        },
        title = { Text(stringResource(R.string.podcast_unsubscribe_title, title)) },
        text = { Text(stringResource(R.string.podcast_unsubscribe_message)) },
        shape = RoundedCornerShape(24.dp),
        containerColor = colors.card,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
    )
}

// ---- 预览：固定样本，无需网络或 ViewModel ----

private object DetailPreviewData {
    val header = PodcastHeader(
        podcastId = "coffee-code",
        title = "代码与咖啡",
        author = "阿哲 & 小林",
        category = "科技",
        artworkUrl = null,
        feedUrl = "https://example.com/feed.xml",
        description = "两个 Android 工程师边喝咖啡边聊技术、职业与独立开发。" +
            "从第一行代码到应用上架，每周分享一个开发中遇到的真实问题，以及我们最后是怎么解决的。",
        episodeCount = 142,
        updateFrequency = UpdateFrequency.Weekly,
    )

    private val latest = PodcastEpisodeItem(
        episodeId = "e142",
        title = "#142 Compose 重组优化：我们踩过的五个坑",
        published = RelativeTime.HoursAgo(2),
        durationMinutes = 48,
        remainingMinutes = null,
        listenProgress = null,
        isPlayed = false,
        isNew = true,
    )
    val episodes = listOf(
        latest,
        latest.copy(
            episodeId = "e141",
            title = "#141 Media3 后台播放，比想象中复杂",
            published = RelativeTime.Date(11, 17),
            durationMinutes = 50,
            remainingMinutes = 21,
            listenProgress = 0.58f,
            isNew = false,
        ),
        latest.copy(
            episodeId = "e140",
            title = "#140 独立开发者的第一年",
            published = RelativeTime.Date(11, 10),
            durationMinutes = 56,
            isNew = false,
        ),
        latest.copy(
            episodeId = "e139",
            title = "#139 Room 迁移踩坑实录",
            published = RelativeTime.Date(11, 3),
            durationMinutes = 45,
            isPlayed = true,
            isNew = false,
        ),
    )
    val state = PodcastDetailUiState(
        isLoading = false,
        header = header,
        episodes = episodes,
        latestEpisodeId = latest.episodeId,
    )
}

@Composable
private fun DetailPreviewSurface(padding: Dp = 16.dp, content: @Composable () -> Unit) {
    EchoPodTheme {
        // 在 PreviewActivity 单独运行时，模拟宿主为栏内内容和独立控件预留的状态栏空间。
        Box(Modifier.background(EchoPodTheme.colors.background).statusBarsPadding().padding(padding)) {
            content()
        }
    }
}

@Preview(name = "节目详情 · Compact", widthDp = 390, heightDp = 844)
@Preview(name = "节目详情 · Compact 深色", widthDp = 390, heightDp = 844, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PodcastDetailContentPreview() {
    DetailPreviewSurface(padding = 0.dp) {
        PodcastDetailContent(state = DetailPreviewData.state, onEvent = {})
    }
}

@Preview(name = "节目详情 · Medium", widthDp = 640, heightDp = 860)
@Composable
private fun PodcastDetailMediumPreview() {
    DetailPreviewSurface(padding = 0.dp) {
        PodcastDetailContent(state = DetailPreviewData.state, onEvent = {}, horizontalPadding = 24.dp)
    }
}

@Preview(name = "节目详情 · Expanded 右栏", widthDp = 480, heightDp = 720)
@Preview(name = "节目详情 · Expanded 右栏深色", widthDp = 480, heightDp = 720, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PodcastDetailPanePreview() {
    DetailPreviewSurface(padding = 0.dp) {
        PodcastDetailContent(
            state = DetailPreviewData.state,
            onEvent = {},
            style = PodcastDetailStyle.Pane,
            navigation = PodcastDetailNavigation.Close,
            horizontalPadding = 20.dp,
        )
    }
}

@Preview(name = "顶栏", widthDp = 390)
@Composable
private fun PageTopBarPreview() {
    DetailPreviewSurface(padding = 4.dp) {
        PageTopBar(navigation = PodcastDetailNavigation.Back, showShare = true, onEvent = {})
    }
}

@Preview(name = "导航按钮 · 返回 / 关闭")
@Composable
private fun NavigationButtonPreview() {
    DetailPreviewSurface {
        Row {
            NavigationButton(PodcastDetailNavigation.Back, onClick = {})
            NavigationButton(PodcastDetailNavigation.Close, onClick = {})
        }
    }
}

@Preview(name = "分享按钮")
@Composable
private fun ShareButtonPreview() {
    DetailPreviewSurface { ShareButton(onClick = {}) }
}

@Preview(name = "页面头部", widthDp = 390)
@Composable
private fun PageHeaderPreview() {
    DetailPreviewSurface {
        PageHeader(DetailPreviewData.header, isDescriptionExpanded = false, onEvent = {})
    }
}

@Preview(name = "栏内头部", widthDp = 480)
@Composable
private fun PaneHeaderPreview() {
    DetailPreviewSurface(padding = 20.dp) {
        PaneHeader(DetailPreviewData.header, navigation = PodcastDetailNavigation.Close, onEvent = {})
    }
}

@Preview(name = "节目简介 · 展开与收起", widthDp = 390)
@Composable
private fun ExpandableDescriptionPreview() {
    DetailPreviewSurface {
        var expanded by remember { mutableStateOf(false) }
        ExpandableDescription(DetailPreviewData.header.description, expanded) { expanded = !expanded }
    }
}

@Preview(name = "操作栏 · 页面 / 栏内 / 无单集", widthDp = 420)
@Composable
private fun ActionRowPreview() {
    DetailPreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ActionRow(PodcastDetailStyle.Page, DetailPreviewData.state.latestEpisodeId, onEvent = {})
            ActionRow(PodcastDetailStyle.Pane, DetailPreviewData.state.latestEpisodeId, onEvent = {})
            ActionRow(PodcastDetailStyle.Page, latestEpisodeId = null, onEvent = {})
        }
    }
}

@Preview(name = "单集筛选", widthDp = 390)
@Composable
private fun EpisodeFiltersPreview() {
    DetailPreviewSurface {
        var filter by remember { mutableStateOf(EpisodeFilter.All) }
        EpisodeFilters(filter) { if (it is PodcastDetailEvent.FilterSelected) filter = it.filter }
    }
}

@Preview(name = "单集空状态 · 暂无单集 / 全部听完", widthDp = 390)
@Composable
private fun EmptyEpisodesPreview() {
    DetailPreviewSurface {
        Column {
            EmptyEpisodes(EpisodeFilter.All)
            EmptyEpisodes(EpisodeFilter.Unplayed)
        }
    }
}

@Preview(name = "单集行 · 新单集 / 收听中 / 未播放 / 已播放", widthDp = 390)
@Composable
private fun PodcastEpisodeRowPreview() {
    DetailPreviewSurface {
        Column {
            DetailPreviewData.episodes.forEachIndexed { index, episode ->
                PodcastEpisodeRow(
                    item = episode,
                    onClick = {},
                    onPlay = {},
                    showDivider = index < DetailPreviewData.episodes.lastIndex,
                )
            }
        }
    }
}

@Preview(name = "播放按钮 · 播放 / 继续 / 重播 / 暂停")
@Composable
private fun EpisodeRowPlayButtonPreview() {
    DetailPreviewSurface {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            EpisodeRowPlayButton(isPlaying = false, inProgress = false, played = false, onClick = {})
            EpisodeRowPlayButton(isPlaying = false, inProgress = true, played = false, onClick = {})
            EpisodeRowPlayButton(isPlaying = false, inProgress = false, played = true, onClick = {})
            EpisodeRowPlayButton(isPlaying = true, inProgress = true, played = false, onClick = {})
        }
    }
}

@Preview(name = "找不到节目", widthDp = 390, heightDp = 320)
@Composable
private fun PodcastNotFoundPreview() {
    DetailPreviewSurface(padding = 0.dp) {
        PodcastNotFound(showBack = true, onBack = {}, modifier = Modifier.fillMaxSize())
    }
}

@Preview(name = "取消订阅确认框", widthDp = 390, heightDp = 320)
@Composable
private fun UnsubscribeDialogPreview() {
    EchoPodTheme {
        UnsubscribeDialog(title = DetailPreviewData.header.title, onEvent = {})
    }
}
