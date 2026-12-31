package com.echopod.data.podcast.chapters

import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.data.podcast.SampleLibrary
import com.echopod.domain.playback.model.PlaybackProgress
import com.echopod.domain.podcast.model.Chapter
import com.echopod.domain.podcast.model.EpisodeNotes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ChapterRepositoryImplTest {

    private val now = Instant.parse("2026-12-28T00:00:00Z")
    private val library = SampleLibrary(now)
    private val episodeId = "coffee-code-142"
    private val url = "https://example.com/142.json"
    private val fromNotes = listOf(Chapter(0, "开场"), Chapter(272_000, "坑一"))
    private val fromJson = listOf(Chapter(0, "开场（JSON）"), Chapter(272_500, "坑一（JSON）"))

    private val episodes = FakePodcastRepository(
        podcasts = library.podcasts,
        episodes = library.episodes,
        notes = listOf(EpisodeNotes(episodeId, "<p>00:00 开场</p><p>04:32 坑一</p>", chaptersUrl = url)),
    )

    private class FakeRemote : ChaptersRemoteDataSource {
        val requests = mutableListOf<String>()
        var response = CompletableDeferred<List<Chapter>>()

        override suspend fun fetch(url: String): List<Chapter> {
            requests += url
            return response.await()
        }
    }

    private val remote = FakeRemote()

    private fun TestScope.repository() =
        ChapterRepositoryImpl(episodes, remote, UnconfinedTestDispatcher(testScheduler))

    private fun TestScope.collect(repository: ChapterRepositoryImpl): List<List<Chapter>> {
        val emitted = mutableListOf<List<Chapter>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.observeChapters(episodeId).collect { emitted += it }
        }
        return emitted
    }

    @Test
    fun timestampsFirst_thenJson_downloadedOnlyOnce() = runTest {
        val repository = repository()
        val emitted = collect(repository)
        assertEquals(listOf(fromNotes), emitted)            // 下载完之前就有内容

        remote.response.complete(fromJson)
        assertEquals(listOf(fromNotes, fromJson), emitted)

        // 播放中写进度：不重新解析、不重新下载
        episodes.saveProgress(PlaybackProgress(episodeId, 60_000, isCompleted = false, lastPlayedAt = now))
        assertEquals(2, emitted.size)

        assertEquals(listOf(fromJson), collect(repository))  // 第二次打开直接用内存里的
        assertEquals(listOf(url), remote.requests)
    }

    @Test
    fun downloadFails_keepsTimestamps_retriesNextTime() = runTest {
        val repository = repository()
        remote.response.complete(emptyList())
        assertEquals(listOf(fromNotes), collect(repository))

        remote.response = CompletableDeferred(fromJson)
        assertEquals(fromJson, collect(repository).last())
        assertEquals(2, remote.requests.size)
    }
}
