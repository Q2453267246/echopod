package com.echopod.debug

import android.content.res.AssetManager
import androidx.room.withTransaction
import com.echopod.data.local.EchoPodDatabase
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
    private val database: EchoPodDatabase,
    private val clock: Clock,
) {

    /** @return 写入的节目数。 */
    suspend fun seed(assets: AssetManager): Int {
        val files = assets.list(SEED_DIR).orEmpty().sorted()
        files.forEachIndexed { index, file ->
            val parsed = assets.open("$SEED_DIR/$file").use(parser::parse)
                .toParsedFeed(seedFeedUrl(file))
            repository.subscribe(
                FeedPreview(parsed.podcast, parsed.episodes, isAlreadySubscribed = false, notes = parsed.notes),
            )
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

    /**
     * 模拟"节目方刚发了新一集"：删掉每个已订阅节目最新的一集，并把"上次查看"退回到那一集发布之前、清掉更新圆点。
     * 之后下拉刷新，这一集作为新单集回来：更新圆点、"1 集未听"都会出现。
     *
     * 被删的单集如果有收听进度，进度随外键级联删除（种子数据里第一个节目的最新一集就是"继续收听"那一集）。
     * 用原始 SQL 而不是给 DAO 加方法：这是只有 debug 用的操作，不进 main 的接口。
     * 放在 [withTransaction] 里，事务结束时 Room 通知观察者，首页立刻刷新。
     *
     * @return 处理的节目数。
     */
    suspend fun trimLatest(): Int = database.withTransaction {
        val db = database.openHelper.writableDatabase
        db.execSQL(
            """
            UPDATE podcasts
            SET lastViewedAt = (SELECT MAX(e.publishedAt) - 1 FROM episodes e WHERE e.podcastId = podcasts.id),
                hasNewEpisodes = 0
            WHERE isSubscribed = 1 AND EXISTS (SELECT 1 FROM episodes e WHERE e.podcastId = podcasts.id)
            """,
        )
        db.compileStatement(
            """
            DELETE FROM episodes WHERE id IN (
                SELECT e.id FROM episodes e
                INNER JOIN podcasts p ON p.id = e.podcastId
                WHERE p.isSubscribed = 1
                  AND e.publishedAt = (SELECT MAX(x.publishedAt) FROM episodes x WHERE x.podcastId = e.podcastId)
            )
            """,
        ).executeUpdateDelete()
    }

    companion object {
        const val SEED_DIR = "seed"
        const val SEED_HOST = "seed.echopod.debug"

        /** 样本的订阅地址。`.debug` 不是真实域名，不会和用户导入的节目撞 id；debug 构建里由 [SeedFeedInterceptor] 应答。 */
        fun seedFeedUrl(file: String): String = "https://$SEED_HOST/$file"
    }
}
