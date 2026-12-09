package com.echopod.debug

import android.content.res.AssetManager
import com.echopod.data.playback.local.PlaybackProgressDao
import com.echopod.data.playback.local.PlaybackProgressEntity
import com.echopod.data.podcast.remote.rss.RssParser
import com.echopod.data.podcast.remote.toParsedFeed
import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.repository.PodcastRepository
import java.time.Clock
import javax.inject.Inject

/**
 * 把 `src/debug/assets/seed/` 里的样本 feed（和 `test/resources/rss/` 同一批）订阅进数据库，
 * 并给第一个节目最新一集写一条收听进度，让"继续收听"也有内容。
 *
 * 从 [DebugSeedReceiver] 里抽出来，测试可以直接调用，不用发广播。
 * 重复执行是幂等的：地址固定 → 节目、单集 id 固定，写入都是 upsert。
 */
class DebugSeeder @Inject constructor(
    private val parser: RssParser,
    private val repository: PodcastRepository,
    private val progressDao: PlaybackProgressDao,
    private val clock: Clock,
) {

    /** @return 写入的节目数。 */
    suspend fun seed(assets: AssetManager): Int {
        val files = assets.list(SEED_DIR).orEmpty().sorted()
        files.forEachIndexed { index, file ->
            val parsed = assets.open("$SEED_DIR/$file").use(parser::parse)
                .toParsedFeed(seedFeedUrl(file))
            repository.subscribe(FeedPreview(parsed.podcast, parsed.episodes, isAlreadySubscribed = false))
            if (index == 0) {
                val episode = parsed.episodes.first()
                progressDao.upsert(
                    PlaybackProgressEntity(
                        episodeId = episode.id,
                        positionMs = episode.durationMs / 3,
                        isCompleted = false,
                        lastPlayedAt = clock.millis(),
                    ),
                )
            }
        }
        return files.size
    }

    companion object {
        const val SEED_DIR = "seed"

        /** 样本的订阅地址。`.debug` 不是真实域名，不会和用户导入的节目撞 id。 */
        fun seedFeedUrl(file: String): String = "https://seed.echopod.debug/$file"
    }
}
