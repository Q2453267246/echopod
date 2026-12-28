package com.echopod.data.local

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import com.echopod.data.playback.local.PlaybackProgressDao
import com.echopod.data.playback.local.PlaybackProgressEntity
import com.echopod.data.podcast.local.EpisodeDao
import com.echopod.data.podcast.local.EpisodeEntity
import com.echopod.data.podcast.local.EpisodeNotesDao
import com.echopod.data.podcast.local.EpisodeNotesEntity
import com.echopod.data.podcast.local.PodcastDao
import com.echopod.data.podcast.local.PodcastEntity

/**
 * EchoPod 本地数据库
 *
 * `exportSchema = true`：每个版本的 schema JSON 写到 `app/schemas/`，提交进仓库，以后加列时用它写迁移。
 */
@Database(
    entities = [PodcastEntity::class, EpisodeEntity::class, PlaybackProgressEntity::class, EpisodeNotesEntity::class],
    version = 3,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)]
)
abstract class EchoPodDatabase : RoomDatabase() {
    abstract fun podcastDao(): PodcastDao
    abstract fun episodeDao(): EpisodeDao
    abstract fun playbackProgressDao(): PlaybackProgressDao
    abstract fun episodeNotesDao(): EpisodeNotesDao
    companion object {
        const val NAME = "echopod.db"
    }
}