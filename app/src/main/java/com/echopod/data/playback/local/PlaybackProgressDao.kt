package com.echopod.data.playback.local

import androidx.room.Dao
import androidx.room.Upsert

@Dao
interface PlaybackProgressDao {
    /** 写入或更新一条进度。 */
    @Upsert
    suspend fun upsert(progress: PlaybackProgressEntity)
}