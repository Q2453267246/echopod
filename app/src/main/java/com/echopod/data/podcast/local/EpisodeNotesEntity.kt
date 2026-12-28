package com.echopod.data.podcast.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

@Entity(
    tableName = "episode_notes",
    foreignKeys = [ForeignKey(EpisodeEntity::class, ["id"], ["episodeId"], onDelete = ForeignKey.CASCADE)],
)
data class EpisodeNotesEntity(
    @PrimaryKey val episodeId: String,
    val showNotesHtml: String?,
    val chaptersUrl: String?,
)