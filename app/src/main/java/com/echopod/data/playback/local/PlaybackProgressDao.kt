package com.echopod.data.playback.local

import androidx.room.Dao
import androidx.room.Upsert

@Dao
interface PlaybackProgressDao {
    /** 写入或更新一条进度。本周只有 DAO 测试和 Debug 种子数据调用；第 4–5 周播放时使用。 */
    @Upsert
    suspend fun upsert(progress: PlaybackProgressEntity)
}