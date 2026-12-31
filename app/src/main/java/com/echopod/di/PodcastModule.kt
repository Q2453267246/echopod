package com.echopod.di

import com.echopod.data.podcast.PodcastRepositoryImpl
import com.echopod.data.podcast.chapters.ChapterRepositoryImpl
import com.echopod.data.podcast.chapters.ChaptersRemoteDataSource
import com.echopod.data.podcast.chapters.OkHttpChaptersRemoteDataSource
import com.echopod.data.podcast.remote.FeedRemoteDataSource
import com.echopod.data.podcast.remote.OkHttpFeedRemoteDataSource
import com.echopod.domain.podcast.repository.ChapterRepository
import com.echopod.domain.podcast.repository.EpisodeRepository
import com.echopod.domain.podcast.repository.PodcastRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class PodcastModule {

    @Binds
    @Singleton
    abstract fun bindPodcastRepository(impl: PodcastRepositoryImpl): PodcastRepository

    @Binds
    @Singleton
    abstract fun bindEpisodeRepository(impl: PodcastRepositoryImpl): EpisodeRepository

    @Binds
    abstract fun bindFeedRemoteDataSource(impl: OkHttpFeedRemoteDataSource): FeedRemoteDataSource

    @Binds
    @Singleton
    abstract fun bindChapterRepository(impl: ChapterRepositoryImpl): ChapterRepository

    @Binds
    abstract fun bindChaptersRemoteDataSource(impl: OkHttpChaptersRemoteDataSource): ChaptersRemoteDataSource

}