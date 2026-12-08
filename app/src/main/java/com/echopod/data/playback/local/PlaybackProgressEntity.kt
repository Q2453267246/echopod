package com.echopod.data.playback.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import com.echopod.data.podcast.local.EpisodeEntity

/**
 * 表 `playback_progress`：一期单集的收听进度，没听过的单集没有这一行。删除单集时级联删除进度。
 *
 * 本周只读（首页"继续收听"、已听完变灰）；第 4–5 周 Media3 播放时写入。
 *
 * @param lastPlayedAt 最近一次收听的时间，epoch 毫秒。
 */
@Entity(
    tableName = "playback_progress",
    foreignKeys = [
        ForeignKey(
            entity = EpisodeEntity::class,
            parentColumns = ["id"],
            childColumns = ["episodeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PlaybackProgressEntity(
    @PrimaryKey val episodeId: String,
    val positionMs: Long,
    val isCompleted: Boolean,
    val lastPlayedAt: Long,
)