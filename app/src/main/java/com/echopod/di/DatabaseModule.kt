package com.echopod.di

import android.content.Context
import androidx.room.Room
import com.echopod.data.local.EchoPodDatabase
import com.echopod.data.playback.local.PlaybackProgressDao
import com.echopod.data.podcast.local.EpisodeDao
import com.echopod.data.podcast.local.EpisodeNotesDao
import com.echopod.data.podcast.local.PodcastDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): EchoPodDatabase =
        Room.databaseBuilder(
            context,
            EchoPodDatabase::class.java, EchoPodDatabase.NAME
        ).build()

    @Provides
    fun providePodcastDao(database: EchoPodDatabase): PodcastDao = database.podcastDao()

    @Provides
    fun provideEpisodeDao(database: EchoPodDatabase): EpisodeDao = database.episodeDao()

    @Provides
    fun providePlaybackProgressDao(database: EchoPodDatabase): PlaybackProgressDao =
        database.playbackProgressDao()

    @Provides
    fun provideEpisodeNotesDao(database: EchoPodDatabase): EpisodeNotesDao =database.episodeNotesDao()

}