package com.echopod.presentation.feature.episode

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.echopod.R
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.data.playback.FakePlaybackRepository
import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.data.podcast.SampleLibrary
import com.echopod.data.podcast.chapters.FakeChapterRepository
import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
import com.echopod.domain.podcast.usecase.MarkPodcastViewedUseCase
import com.echopod.domain.podcast.usecase.ObserveChapterUseCase
import com.echopod.domain.podcast.usecase.ObserveEpisodeNotesUseCase
import com.echopod.domain.podcast.usecase.ObserveEpisodeUseCase
import com.echopod.domain.podcast.usecase.ObserveEpisodesUseCase
import com.echopod.domain.podcast.usecase.ObservePodcastUseCase
import com.echopod.domain.podcast.usecase.UnsubscribeUseCase
import com.echopod.presentation.feature.podcast.PodcastDetailViewModel
import com.echopod.testing.str
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** 单集详情单栏 ↔ 双栏：真实 ViewModel + 样本仓库，直接切换 `layout` 模拟折叠 / 展开（同 SubscriptionsAdaptiveTest）。 */
@RunWith(AndroidJUnit4::class)
class EpisodeAdaptiveTest {

    @get:Rule
    val rule = createComposeRule()

    private val library = SampleLibrary(Instant.now())
    private val base = library.episodes.first { it.id == "coffee-code-140" }

    /** 样本之外再加 40 集旧的，左栏才需要滚动。 */
    private val repo = FakePodcastRepository(
        podcasts = library.podcasts,
        episodes = library.episodes + (1..40).map { n ->
            base.copy(id = "old-$n", title = "旧单集 $n", publishedAt = base.publishedAt - Duration.ofDays(30L + n))
        },
    )
    private val nowPlaying = ObserveNowPlayingUseCase(FakePlaybackRepository(initial = null))
    private var layout by mutableStateOf(NavigationLayout.ExpandedRail)

    private fun episodeViewModel(id: String) = EpisodeDetailViewModel(
        episodeId = id,
        savedStateHandle = SavedStateHandle(),
        observeEpisode = ObserveEpisodeUseCase(repo),
        observeNotes = ObserveEpisodeNotesUseCase(repo),
        observeNowPlaying = nowPlaying,
        observeChapters = ObserveChapterUseCase(FakeChapterRepository()),
        clock = Clock.systemDefaultZone(),
    )

    private fun podcastViewModel(id: String) = PodcastDetailViewModel(
        podcastId = id,
        savedStateHandle = SavedStateHandle(),
        observePodcast = ObservePodcastUseCase(repo),
        observeEpisodes = ObserveEpisodesUseCase(repo),
        markPodcastViewed = MarkPodcastViewedUseCase(repo, repo, Clock.systemDefaultZone()),
        unsubscribe = UnsubscribeUseCase(repo),
        clock = Clock.systemDefaultZone(),
        observeNowPlaying = nowPlaying,
    )

    @Composable
    private fun Harness(episodeId: String) {
        val size = if (layout == NavigationLayout.ExpandedRail) DpSize(760.dp, 700.dp) else DpSize(400.dp, 700.dp)
        DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(size)) {
            EchoPodTheme {
                EpisodeDetailRoute(
                    initialEpisodeId = episodeId,
                    episodeDetailViewModel = { id -> viewModel(key = "episode:$id") { episodeViewModel(id) } },
                    podcastDetailViewModel = { id -> viewModel(key = "podcast:$id") { podcastViewModel(id) } },
                    layout = layout,
                    onBack = {},
                    onOpenPodcast = {},
                    onPlayEpisode = {},
                    onPlayEpisodeAt = { _, _ -> },
                    horizontalPadding = 16.dp,
                    bottomExtraPadding = 0.dp,
                )
            }
        }
    }

    private fun inList(text: String) = rule.onNode(hasText(text) and hasAnyAncestor(hasTestTag(EpisodeListPaneTag)))
    private fun inDetail(text: String) = rule.onNode(hasText(text) and hasAnyAncestor(hasTestTag(EpisodeDetailPaneTag)))

    @Test
    fun expanded_showsBothPanes_clickingListSwitchesDetail() {
        rule.setContent { Harness("coffee-code-142") }
        inList("Compose 重组优化：我们踩过的五个坑").assertIsSelected().assertHeightIsAtLeast(48.dp)
        inDetail("Compose 重组优化：我们踩过的五个坑").assertIsDisplayed()

        inList("独立开发者的第一年").performClick().assertIsSelected()
        inDetail("独立开发者的第一年").assertIsDisplayed()
        inDetail("Compose 重组优化：我们踩过的五个坑").assertDoesNotExist()

        // 筛掉右栏正在看的那一集：右栏不变
        inList("Room 迁移踩坑实录").performClick()
        rule.onNodeWithText(str(R.string.podcast_filter_unplayed)).performClick()
        inList("Room 迁移踩坑实录").assertDoesNotExist()
        inDetail("Room 迁移踩坑实录").assertIsDisplayed()
    }

    @Test
    fun fold_keepsSelectedEpisode_unfoldKeepsListPosition() {
        val tester = StateRestorationTester(rule)
        tester.setContent { Harness("coffee-code-142") }
        rule.onNodeWithTag(EpisodeListPaneTag).performScrollToIndex(30)
        inList("旧单集 28").performClick()

        layout = NavigationLayout.BottomBar
        tester.emulateSavedInstanceStateRestore()        // 真机上折叠会重建 Activity
        rule.onNodeWithTag(EpisodeListPaneTag).assertDoesNotExist()
        rule.onNodeWithText("旧单集 28").assertIsDisplayed()

        layout = NavigationLayout.ExpandedRail
        tester.emulateSavedInstanceStateRestore()
        inList("旧单集 28").assertIsDisplayed().assertIsSelected()
        inDetail("旧单集 28").assertIsDisplayed()
    }

    @Test
    fun expanded_opensWithSelectedRowVisible_unsubscribedPodcastStillListsEpisodes() {
        runBlocking { repo.unsubscribe("coffee-code") }
        rule.setContent { Harness("old-25") }

        inList("旧单集 25").assertIsDisplayed().assertIsSelected()
        rule.onNodeWithText(str(R.string.episode_list_sort_latest)).assertIsDisplayed()   // 退订后没有总集数
    }
}
