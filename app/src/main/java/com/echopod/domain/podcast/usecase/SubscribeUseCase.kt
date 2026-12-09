package com.echopod.domain.podcast.usecase

import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.repository.PodcastRepository
import javax.inject.Inject
/** 导入第二步：订阅预览的节目。已经订阅过的不重复写。 */
class SubscribeUseCase @Inject constructor(
    private val repository: PodcastRepository
) {

    suspend operator fun invoke(preview: FeedPreview) {
        if (preview.isAlreadySubscribed) return
        return repository.subscribe(preview)
    }
}