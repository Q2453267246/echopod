package com.echopod.domain.podcast.model

/**
 * 导入时的预览：拉取、解析了 feed，但**还没有写入数据库**。用户点"订阅"后才交给仓库保存。
 *
 * @param podcast 节目信息，`isSubscribed` 为 false。
 * @param episodes 可播放的单集，按发布时间从新到旧；数量就是预览卡片的"可导入单集"。
 * @param isAlreadySubscribed 这个地址已经订阅过：预览卡片显示"已在订阅中"，不能重复订阅。
 * @param notes 各单集 Show notes 和章节地址
 */
data class FeedPreview(
    val podcast: Podcast,
    val episodes: List<Episode>,
    val isAlreadySubscribed: Boolean,
    val notes: List<EpisodeNotes> = emptyList()
)