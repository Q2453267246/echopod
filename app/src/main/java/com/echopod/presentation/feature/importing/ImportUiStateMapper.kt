package com.echopod.presentation.feature.importing

import com.echopod.R
import com.echopod.core.common.message.UiMessage
import com.echopod.core.common.result.DataError
import com.echopod.core.common.time.relativeTimeOf
import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.model.UpdateFrequency
import java.time.Instant
import java.time.ZoneId

internal fun FeedPreview.toCard(now: Instant, zone: ZoneId): ImportPreviewCard = ImportPreviewCard(
    title = podcast.title,
    author = podcast.author,
    category = podcast.category,
    artworkUrl = podcast.artworkUrl,
    episodeCount = episodes.size,
    lastUpdated = relativeTimeOf(podcast.lastUpdatedAt, now, zone),
    updateFrequency = UpdateFrequency.from(episodes.map { it.publishedAt }),
    isAlreadySubscribed = isAlreadySubscribed,
)

/** 错误类型 → 文案。只说用户能做什么，不显示异常信息。 */
internal fun DataError.toUiMessage(): UiMessage = when (this) {
    DataError.InvalidUrl -> UiMessage(R.string.import_error_invalid_url)
    DataError.Network -> UiMessage(R.string.import_error_network)
    is DataError.Http -> UiMessage(R.string.import_error_http, listOf(code))
    DataError.NotAFeed -> UiMessage(R.string.import_error_not_a_feed)
}