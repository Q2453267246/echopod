package com.echopod.data.podcast.remote

import com.echopod.data.podcast.remote.rss.RssFeed
import com.echopod.data.podcast.withHttps
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.EpisodeNotes
import com.echopod.domain.podcast.model.Podcast
import java.security.MessageDigest
import java.time.Instant


/**
 * 一份 feed 转成的 domain 数据：节目 + 可播放的单集（按发布时间从新到旧）。
 *
 * @param notes 只含有内容的单集；每一条的 `episodeId` 都在 [episodes] 里（数据库外键要求）。
 */
data class ParsedFeed(
    val podcast: Podcast,
    val episodes: List<Episode>,
    val notes: List<EpisodeNotes>
)

fun RssFeed.toParsedFeed(feedUrl: String): ParsedFeed {
    val podcastId = FeedIds.podcastId(feedUrl)
    // 单集和它的 Show Notes 成对去重、排序，最后再拆开：重复 guid 时两边留下的是同一条
    val pairs = items.mapNotNull { item ->
        val audioUrl = item.enclosureUrl ?: return@mapNotNull null
        val episode = Episode(
            // 用 feed 里的原始地址算 id：改成 https 后再算，没有 guid 的旧单集 id 会变，进度就对不上了
            id = FeedIds.episodeId(podcastId, item.guid ?: audioUrl),
            podcastId = podcastId,
            title = item.title,
            publishedAt = item.publishedAt ?: Instant.EPOCH,
            durationMs = item.durationMs,
            audioUrl = audioUrl.withHttps(),
            summary = item.summary,
            number = item.number,
            sizeBytes = item.enclosureLength,
        )
        episode to EpisodeNotes(
            episodeId = episode.id,
            showNotesHtml = item.showNotesHtml,
            chaptersUrl = item.chaptersUrl?.withHttps()
        )
    }
        .distinctBy { (episode, _) -> episode.id }
        .sortedByDescending { (episode, _) -> episode.publishedAt }
    val episodes = pairs.map { it.first }
    val podcast = Podcast(
        id = podcastId,
        feedUrl = feedUrl,
        title = title.ifEmpty { feedUrl },
        author = author,
        description = description,
        artworkUrl = artworkUrl?.withHttps(),
        category = category,
        episodeCount = episodes.size,
        lastUpdatedAt = episodes.firstOrNull()?.publishedAt ?: Instant.EPOCH,
        isSubscribed = false,
        hasNewEpisodes = false,
    )
    return ParsedFeed(
        podcast,
        episodes,
        notes = pairs.map { it.second }
            .filter { it.showNotesHtml != null || it.chaptersUrl != null })
}

/** 节目、单集 id：SHA-256 取前 32 个十六进制字符（128 位），足够避免碰撞，又不会太长。 */
internal object FeedIds {
    fun podcastId(feedUrl: String): String = sha256Hex(feedUrl)

    fun episodeId(podcastId: String, guidOrUrl: String): String = sha256Hex("$podcastId|$guidOrUrl")

    private fun sha256Hex(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(32)
}