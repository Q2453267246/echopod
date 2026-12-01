package com.echopod.di

import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.domain.podcast.respository.EpisodeRepository
import com.echopod.domain.podcast.respository.PodcastRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import jakarta.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class PodcastModule {

    @Binds
    @Singleton
    abstract fun bindPodcastRepository(impl: FakePodcastRepository): PodcastRepository

    @Binds
    @Singleton
    abstract fun bindEpisodeRepository(impl: FakePodcastRepository): EpisodeRepository

}