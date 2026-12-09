package com.echopod.domain.podcast.usecase

import com.echopod.core.common.result.DataError
import com.echopod.core.common.result.DataResult
import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.model.FeedUrl
import com.echopod.domain.podcast.repository.PodcastRepository
import javax.inject.Inject

/** 导入第一步：规范化地址 → 拉取并解析，不写库。地址不合法时不发请求。 */
class PreviewFeedUseCase @Inject constructor(
    private val repository: PodcastRepository
) {

    suspend operator fun invoke(input: String): DataResult<FeedPreview> {
        val url = FeedUrl.normalize(input) ?: return DataResult.Failure(DataError.InvalidUrl)
        return repository.fetchFeed(url)
    }
}

