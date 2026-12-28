package com.echopod.data.podcast.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface EpisodeNotesDao {

    @Query(
        "SELECT * FROM episode_notes WHERE episodeId = :episodeId"
    )
    fun observe(episodeId: String): Flow<EpisodeNotesEntity?>

    @Upsert
    suspend fun upsertAll(notes: List<EpisodeNotesEntity>)

}