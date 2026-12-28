package com.echopod.domain.podcast.model

/**
 * 单集的长文内容，只有单集详情页要用，所以不放进 [Episode]：列表一次读几百集，不该把每集几十 KB 的 HTML 一起带出来。
 *
 * @param episodeId 所属单集，和 [Episode.id] 相同。
 * @param showNotesHtml Show Notes 原文（来自 `content:encoded`，没有时用 `description`），未清理；feed 没给时为 null。
 * @param chaptersUrl Podcasting 2.0 章节 JSON 的地址（来自 `podcast:chapters`）；没有时为 null。
 */
data class EpisodeNotes(
    val episodeId: String,
    val showNotesHtml: String? = null,
    val chaptersUrl: String? = null,
)