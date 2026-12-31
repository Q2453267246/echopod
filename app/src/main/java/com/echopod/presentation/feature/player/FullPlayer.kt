package com.echopod.presentation.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import com.echopod.R
import com.echopod.core.designsystem.component.PodcastCover
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.domain.playback.model.NowPlaying
import com.echopod.domain.playback.model.PlayingContext
import com.echopod.domain.playback.model.SleepTimer
import com.echopod.domain.podcast.model.Chapter
import com.echopod.domain.podcast.model.indexAt
import com.echopod.presentation.feature.common.PreviewChapters

/** 封面最大边长（Player.dc.html 288）；窄屏按宽度缩小。 */
private val CoverMaxSize = 288.dp

/** Expanded 左栏封面最大边长（05-展开-横向播放器双栏，左栏放不下 288 的封面加整套控制）。 */
private val ExpandedCoverMaxSize = 240.dp

/**
 * 全屏播放器的三种排版，由窗口宽度决定（外壳把 NavigationLayout 换算过来）：
 * Compact（< 600dp）单栏；Medium（600–839dp）单栏放大；Expanded（≥ 840dp）左控制右页签。
 */
enum class PlayerLayout { Compact, Medium, Expanded }

/**
 * 全屏播放器（无状态），外壳级覆盖层里显示（路线图 §3.2）。设计稿 08-全屏播放器、Player.dc.html，
 * 折叠屏 10-播放器-竖向、05-展开-横向播放器双栏。
 *
 * Compact 从上到下：收起 + "正在播放 / 节目名" → 封面 → 标题、"节目 · 第 N 期" → 进度条 → 五个控制按钮 → 倍速、定时。
 * 和设计稿的差别（第 5 周周三、周四决定）：
 * - 背景用 `container` 令牌、按钮用 `inkButton`，不是封面取色的深蓝渐变（取色在阶段 15）；
 * - 顶部第二行是节目名，不是"来自 播放队列"（队列在第 6 周）；右上"更多"不画；
 * - 收藏、下载、队列、简介、"接下来"这些依赖后面阶段的入口先不画（不画点了没反应的按钮）；
 * - Medium / Expanded 和设计稿一样没有上一集 / 下一集按钮（第 6 周由"队列"页签代替）。
 *
 * 内容可以竖向滚动：横屏手机、分屏时高度不够也能操作到下面的按钮。
 *
 * @param sleepTimer 定时关闭的状态，显示在"定时"按钮上。
 * @param layout 由外壳按窗口宽度给出；默认 Compact。
 * @param chapters 这一集的章节，Medium / Expanded 显示在"章节"页签；Compact 不显示（设计稿没有入口）。
 */
@Composable
fun FullPlayer(
    nowPlaying: NowPlaying,
    context: PlayingContext?,
    onEvent: (PlayerEvent) -> Unit,
    modifier: Modifier = Modifier,
    sleepTimer: SleepTimer = SleepTimer.Off,
    layout: PlayerLayout = PlayerLayout.Compact,
    chapters: List<Chapter> = emptyList(),
) {
    // 选中的页签放在这一层：Medium ↔ Expanded（折叠屏旋转）时两种排版共用，不会跳回简介
    var tab by rememberSaveable { mutableStateOf(PlayerTab.Summary) }
    Box(
        modifier
            .fillMaxSize()
            .background(EchoPodTheme.colors.container)
            // 挡住触摸：空白处没有处理触摸的节点时，点击会落到下面的页面（和 Material 3 的 Surface 同样做法）。
            // 放在 windowInsetsPadding 之前，系统栏区域也挡住
            .pointerInput(Unit) {}
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        when (layout) {
            PlayerLayout.Compact -> CompactPlayer(nowPlaying, context, sleepTimer, onEvent)
            PlayerLayout.Medium -> MediumPlayer(nowPlaying, context, sleepTimer, chapters, tab, { tab = it }, onEvent)
            PlayerLayout.Expanded -> ExpandedPlayer(nowPlaying, context, sleepTimer, chapters, tab, { tab = it }, onEvent)
        }
    }
}

@Composable
private fun CompactPlayer(
    nowPlaying: NowPlaying,
    context: PlayingContext?,
    sleepTimer: SleepTimer,
    onEvent: (PlayerEvent) -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
    ) {
        PlayerTopBar(podcastTitle = nowPlaying.podcastTitle, onClose = { onEvent(PlayerEvent.Close) })
        PodcastCover(
            title = nowPlaying.podcastTitle,
            artworkUrl = nowPlaying.artworkUrl,
            cornerRadius = 20.dp,
            modifier = Modifier
                .padding(top = 20.dp)
                .align(Alignment.CenterHorizontally)
                .widthIn(max = CoverMaxSize)
                .fillMaxWidth()
                .aspectRatio(1f),
        )
        PlayerTitle(nowPlaying, context, Modifier.padding(top = 28.dp))
        key(nowPlaying.episodeId) {
            PlayerSeekBar(
                positionMs = nowPlaying.positionMs,
                durationMs = nowPlaying.durationMs,
                onSeekTo = { onEvent(PlayerEvent.SeekTo(it)) },
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        PlayerControls(
            isPlaying = nowPlaying.isPlaying,
            hasPrevious = context?.previousEpisodeId != null,
            hasNext = context?.nextEpisodeId != null,
            onEvent = onEvent,
            modifier = Modifier.padding(top = 14.dp),
        )
        PlayerActions(
            speed = nowPlaying.speed,
            sleepTimer = sleepTimer,
            onEvent = onEvent,
            style = PlayerActionStyle.Labeled,
            modifier = Modifier
                .padding(top = 20.dp)
                .align(Alignment.CenterHorizontally),
        )
    }
}

/**
 * Medium（10-播放器-竖向）：封面在左、标题在右；进度条；左边倍速 / 定时、中间三个控制按钮；下面页签卡片。
 * 控制按钮在倍速 / 定时右侧的剩余宽度里居中（不是整屏居中）：定时开着时按钮变宽，不会和控制按钮叠在一起。
 */
@Composable
private fun MediumPlayer(
    nowPlaying: NowPlaying,
    context: PlayingContext?,
    sleepTimer: SleepTimer,
    chapters: List<Chapter>,
    tab: PlayerTab,
    onTabSelect: (PlayerTab) -> Unit,
    onEvent: (PlayerEvent) -> Unit,
) {
    val currentChapterIndex = chapters.indexAt(nowPlaying.positionMs)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 28.dp, end = 28.dp, top = 16.dp, bottom = 24.dp),
    ) {
        PlayerTopBar(podcastTitle = nowPlaying.podcastTitle, onClose = { onEvent(PlayerEvent.Close) })
        Row(Modifier.padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            PodcastCover(
                title = nowPlaying.podcastTitle,
                artworkUrl = nowPlaying.artworkUrl,
                cornerRadius = 20.dp,
                modifier = Modifier
                    .weight(0.4f)
                    .aspectRatio(1f),
            )
            Spacer(Modifier.size(28.dp))
            Column(Modifier.weight(0.6f)) {
                PlayerTitle(nowPlaying, context)
                if (currentChapterIndex != null) {
                    ChapterBadge(currentChapterIndex + 1, chapters.size, Modifier.padding(top = 16.dp))
                }
            }
        }
        PlayerSeekBar(
            positionMs = nowPlaying.positionMs,
            durationMs = nowPlaying.durationMs,
            onSeekTo = { onEvent(PlayerEvent.SeekTo(it)) },
            modifier = Modifier.padding(top = 24.dp),
        )
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            PlayerActions(nowPlaying.speed, sleepTimer, onEvent, PlayerActionStyle.Pill)
            PlayerControls(
                isPlaying = nowPlaying.isPlaying,
                hasPrevious = false,
                hasNext = false,
                onEvent = onEvent,
                showEpisodeButtons = false,
                modifier = Modifier.weight(1f),
            )
        }
        PlayerInfoCard(
            summary = context?.episode?.summary,
            durationMs = nowPlaying.durationMs,
            selected = tab,
            onSelect = onTabSelect,
            chapters = chapters,
            currentChapterIndex = currentChapterIndex,
            onPlayFrom = { onEvent(PlayerEvent.ChapterClicked(nowPlaying.episodeId, it)) },
            modifier = Modifier
                .padding(top = 24.dp)
                .fillMaxWidth(),
        )
    }
}

/**
 * Expanded：左栏和 Compact 一样竖排（标题居中、没有上一集 / 下一集、倍速定时在最下面），
 * 右栏是占满高度的页签卡片。两栏各占一半。
 */
@Composable
private fun ExpandedPlayer(
    nowPlaying: NowPlaying,
    context: PlayingContext?,
    sleepTimer: SleepTimer,
    chapters: List<Chapter>,
    tab: PlayerTab,
    onTabSelect: (PlayerTab) -> Unit,
    onEvent: (PlayerEvent) -> Unit,
) {
    val currentChapterIndex = chapters.indexAt(nowPlaying.positionMs)
    Row(Modifier.fillMaxSize().padding(16.dp)) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PlayerTopBar(podcastTitle = nowPlaying.podcastTitle, onClose = { onEvent(PlayerEvent.Close) })
            PodcastCover(
                title = nowPlaying.podcastTitle,
                artworkUrl = nowPlaying.artworkUrl,
                cornerRadius = 20.dp,
                modifier = Modifier
                    .padding(top = 16.dp)
                    .widthIn(max = ExpandedCoverMaxSize)
                    .fillMaxWidth()
                    .aspectRatio(1f),
            )
            PlayerTitle(nowPlaying, context, Modifier.padding(top = 24.dp), textAlign = TextAlign.Center)
            PlayerSeekBar(
                positionMs = nowPlaying.positionMs,
                durationMs = nowPlaying.durationMs,
                onSeekTo = { onEvent(PlayerEvent.SeekTo(it)) },
                modifier = Modifier.padding(top = 16.dp),
            )
            PlayerControls(
                isPlaying = nowPlaying.isPlaying,
                hasPrevious = false,
                hasNext = false,
                onEvent = onEvent,
                showEpisodeButtons = false,
                modifier = Modifier.padding(top = 8.dp),
            )
            PlayerActions(
                speed = nowPlaying.speed,
                sleepTimer = sleepTimer,
                onEvent = onEvent,
                style = PlayerActionStyle.Pill,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
        Spacer(Modifier.size(24.dp))
        PlayerInfoCard(
            summary = context?.episode?.summary,
            durationMs = nowPlaying.durationMs,
            selected = tab,
            onSelect = onTabSelect,
            chapters = chapters,
            currentChapterIndex = currentChapterIndex,
            onPlayFrom = { onEvent(PlayerEvent.ChapterClicked(nowPlaying.episodeId, it)) },
            fillHeight = true,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
    }
}

/** 收起（48dp，chevron 26dp）· 正在播放 / 节目名 · 右侧占位保持标题居中。 */
@Composable
internal fun PlayerTopBar(podcastTitle: String, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    // 设计稿两侧按钮比内容边距多伸出 12dp（margin: 0 -12px），图标和下面的封面边缘对齐
    Row(
        modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val bleed = 12.dp.roundToPx()
                val placeable = measurable.measure(constraints.offset(horizontal = bleed * 2))
                layout(placeable.width - bleed * 2, placeable.height) { placeable.place(-bleed, 0) }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onClose,
            modifier = Modifier.size(48.dp),
            colors = IconButtonDefaults.iconButtonColors(contentColor = colors.textPrimary),
        ) {
            Icon(
                painterResource(R.drawable.ic_chevron_down),
                contentDescription = stringResource(R.string.player_collapse),
                modifier = Modifier.size(26.dp),
            )
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(R.string.player_now_playing),
                style = EchoPodTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                color = colors.textSecondary,
            )
            Text(
                text = podcastTitle,
                style = EchoPodTheme.typography.titleSmall.copy(fontSize = 13.sp),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.size(48.dp))
    }
}

/** 标题（22 / 700，最多 3 行）+ "夜航电台 · 第 87 期"（没有期数时只有节目名）。 */
@Composable
internal fun PlayerTitle(
    nowPlaying: NowPlaying,
    context: PlayingContext?,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Start,
) {
    val colors = EchoPodTheme.colors
    val number = context?.episode?.number ?: nowPlaying.episodeNumber
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = nowPlaying.episodeTitle,
            style = EchoPodTheme.typography.headlineSmall.copy(lineHeight = 30.sp),
            color = colors.textPrimary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() },
        )
        Text(
            text = if (number != null) {
                stringResource(R.string.player_source, nowPlaying.podcastTitle, number)
            } else {
                nowPlaying.podcastTitle
            },
            style = EchoPodTheme.typography.bodyLarge.copy(fontSize = 14.sp),
            color = colors.textSecondary,
            textAlign = textAlign,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** "章节 3 / 6"，只有 Medium 显示。只读，不可点：章节列表就在同一页下面。 */
@Composable
private fun ChapterBadge(number: Int, count: Int, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    val description = stringResource(R.string.player_chapter_badge_description, number, count)
    Row(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(colors.card)
            .heightIn(min = 32.dp)
            .padding(horizontal = 12.dp)
            .clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(R.drawable.ic_chapters),
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = colors.textSecondary,
        )
        Text(
            text = stringResource(R.string.player_chapter_badge, number, count),
            style = EchoPodTheme.typography.bodyMedium,
            color = colors.textPrimary,
        )
    }
}

// ---- 预览：与 08-全屏播放器.png 对比（颜色差异见 KDoc） ----

internal val PreviewNowPlaying = NowPlaying(
    episodeId = "e87",
    podcastId = "night",
    episodeTitle = "在深夜写代码的人，都在想些什么",
    podcastTitle = "夜航电台",
    artworkUrl = null,
    positionMs = 38 * 60_000L + 12_000,
    durationMs = 61 * 60_000L + 5_000,
    speed = 1.2f,
    isPlaying = true,
)

@Preview(name = "FullPlayer · Light", widthDp = 390, heightDp = 844)
@Composable
private fun FullPlayerLightPreview() {
    EchoPodTheme(darkTheme = false) { FullPlayer(PreviewNowPlaying, null, {}) }
}

@Preview(name = "FullPlayer · Dark", widthDp = 390, heightDp = 844)
@Composable
private fun FullPlayerDarkPreview() {
    EchoPodTheme(darkTheme = true) { FullPlayer(PreviewNowPlaying, null, {}) }
}

@Preview(name = "FullPlayer · Medium", widthDp = 704, heightDp = 840)
@Composable
private fun FullPlayerMediumPreview() {
    EchoPodTheme(darkTheme = false) { FullPlayer(PreviewNowPlaying, null, {}, layout = PlayerLayout.Medium, chapters = PreviewChapters) }
}

@Preview(name = "FullPlayer · Expanded", widthDp = 840, heightDp = 704)
@Composable
private fun FullPlayerExpandedPreview() {
    EchoPodTheme(darkTheme = true) { FullPlayer(PreviewNowPlaying, null, {}, layout = PlayerLayout.Expanded) }
}
