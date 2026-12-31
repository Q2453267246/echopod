package com.echopod.presentation.feature.episode

import com.echopod.core.common.time.RelativeTime
import com.echopod.core.common.time.roundedMinutes
import com.echopod.domain.podcast.model.Chapter
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.EpisodeNotes
import com.echopod.domain.podcast.model.EpisodeWithPodcast
import com.echopod.presentation.feature.common.inProgressFraction
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/**
 * domain → 单集详情界面状态。纯函数，[now]、[zone] 由调用方传入。
 *
 * @param isPlayingThis 播放器里是不是这一集：true 正在播，false 暂停着，null 是别的单集或没有在播。
 * @param selectedTab 用户选过的页签；没选过时为 null，有 Show Notes 就默认显示它，没有就显示简介。
 *   选的是章节、但现在没有章节时，同样按没选过处理。
 */
internal fun buildEpisodeDetailUiState(
    item: EpisodeWithPodcast?,
    notes: EpisodeNotes?,
    isPlayingThis: Boolean?,
    selectedTab: EpisodeTab?,
    chapters: List<Chapter>,
    currentChapterIndex: Int?,
    now: Instant,
    zone: ZoneId,
): EpisodeDetailUiState {
    if (item == null) return EpisodeDetailUiState(isLoading = false)
    val showNotes = notes?.showNotesHtml?.takeIf { it.isNotBlank() }
    return EpisodeDetailUiState(
        isLoading = false,
        header = item.toHeader(now, zone),
        playState = when {
            isPlayingThis == true -> EpisodePlayState.Pause
            isPlayingThis == false || item.episode.inProgressFraction() != null -> EpisodePlayState.Resume
            else -> EpisodePlayState.Play
        },
        tab = selectedTab?.takeUnless { it == EpisodeTab.Chapters && chapters.isEmpty() }
            ?: if (showNotes != null) EpisodeTab.ShowNotes else EpisodeTab.Summary,
        summary = item.episode.summary.trim(),
        durationMs = item.episode.durationMs,
        showNotesHtml = showNotes,
        chapters = chapters,
        currentChapterIndex = currentChapterIndex,
    )
}

private fun EpisodeWithPodcast.toHeader(now: Instant, zone: ZoneId) = EpisodeHeader(
    episodeId = episode.id,
    podcastId = podcast.id,
    podcastTitle = podcast.title,
    artworkUrl = podcast.artworkUrl,
    title = episode.title,
    number = episode.number,
    published = episode.publishedDate(now, zone),
    durationMinutes = roundedMinutes(episode.durationMs).takeIf { it > 0 },
    sizeMb = episode.sizeBytes?.let(::sizeMbText),
)

/** 设计稿这里一直显示日期（"11月24日"），不用列表里的"2 小时前"；不是今年时带上年份。 */
private fun Episode.publishedDate(now: Instant, zone: ZoneId): RelativeTime.Date? {
    if (publishedAt == Instant.EPOCH) return null   // feed 的日期解析不出来时存的就是 EPOCH
    val date = publishedAt.atZone(zone).toLocalDate()
    val isThisYear = date.year == now.atZone(zone).year
    return RelativeTime.Date(date.monthValue, date.dayOfMonth, date.year.takeUnless { isThisYear })
}

/** 字节数 → "35.2"。不少 feed 的 `length` 写成 0 或 1，不到 0.1 MB 的当作未知。 */
private fun sizeMbText(bytes: Long): String? {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb < 0.1) null else String.format(Locale.ROOT, "%.1f", mb)
}
