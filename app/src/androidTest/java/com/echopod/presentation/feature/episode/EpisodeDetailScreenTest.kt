package com.echopod.presentation.feature.episode

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.echopod.R
import com.echopod.core.common.time.RelativeTime
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.domain.podcast.model.Chapter
import com.echopod.testing.str
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 单集详情（无状态）：直接传状态，和设计稿 07-单集详情、08-单集详情-竖向 对照。 */
@RunWith(AndroidJUnit4::class)
class EpisodeDetailScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val events = mutableListOf<EpisodeDetailEvent>()
    private val openedUris = mutableListOf<String>()

    private val sample = EpisodeDetailUiState(
        isLoading = false,
        header = EpisodeHeader(
            episodeId = "e142",
            podcastId = "coffee-code",
            podcastTitle = "代码与咖啡",
            artworkUrl = null,
            title = "Compose 重组优化：我们踩过的五个坑",
            number = 142,
            published = RelativeTime.Date(11, 24),
            durationMinutes = 48,
            sizeMb = "35.2",
        ),
        showNotesHtml = """<p style="color:#000000">这一期聊<b>重组</b>。</p>""" +
            """<p><a href="https://example.com/metrics">Compiler Metrics</a> 和 <a href="intent://x#Intent;end">危险链接</a></p>""",
    )

    private val source = "${str(R.string.episode_number, 142)} · ${str(R.string.time_month_day, 11, 24)}"
    private val meta = listOf(
        str(R.string.duration_minutes, 48), str(R.string.episode_size_mb, "35.2"), str(R.string.episode_source_rss),
    ).joinToString(" · ")

    private fun setScreen(state: EpisodeDetailUiState = sample, style: EpisodeDetailStyle = EpisodeDetailStyle.Compact) {
        val uriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                openedUris += uri
            }
        }
        rule.setContent {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) {
                EchoPodTheme {
                    EpisodeDetailScreen(state = state, onEvent = { events += it }, style = style)
                }
            }
        }
    }

    @Test
    fun compact_headerMeta_playAndPodcastSendEvents() {
        setScreen(sample.copy(playState = EpisodePlayState.Resume))

        rule.onNodeWithText(sample.header!!.title).assertIsDisplayed()
        rule.onNodeWithText(meta).assertIsDisplayed()
        // 整行合并成一个可点节点，按其中的来源文字就能找到它
        rule.onNodeWithText(source).assertIsDisplayed().performClick()
        rule.onNodeWithText(str(R.string.player_resume)).assertTouchHeightIsEqualTo(52.dp).performClick()
        rule.onNodeWithContentDescription(str(R.string.action_back)).assertTouchHeightIsEqualTo(48.dp).performClick()

        assertEquals(
            listOf(
                EpisodeDetailEvent.PodcastClicked("coffee-code"),
                EpisodeDetailEvent.PlayClicked("e142"),
                EpisodeDetailEvent.BackClicked,
            ),
            events,
        )
    }

    @Test
    fun tabs_selectSendsEvent_emptyContentShowsHint() {
        setScreen(sample.copy(showNotesHtml = null))

        rule.onNodeWithText(str(R.string.episode_tab_show_notes)).assertIsSelected()
        rule.onNodeWithText(str(R.string.episode_show_notes_empty)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.player_tab_summary)).assertTouchHeightIsEqualTo(48.dp).performClick()

        assertEquals(listOf<EpisodeDetailEvent>(EpisodeDetailEvent.TabSelected(EpisodeTab.Summary)), events)
    }

    @Test
    fun showNotes_linksOpenInBrowser_unsafeLinksIgnored_authorColorsRemoved() {
        setScreen()
        val body = rule.onNodeWithText("这一期聊重组", substring = true).assertIsDisplayed()

        body.performFirstLinkClick { (it.item as LinkAnnotation.Url).url.startsWith("intent:") }
        assertTrue(openedUris.isEmpty())
        body.performFirstLinkClick { (it.item as LinkAnnotation.Url).url.startsWith("https:") }
        assertEquals(listOf("https://example.com/metrics"), openedUris)

        // 第一段没有写死的颜色，深色主题才看得清（后面链接的品牌色是我们自己加的）；粗体保留
        val text = body.fetchSemanticsNode().config[SemanticsProperties.Text].single()
        assertTrue(text.spanStyles.none { it.start < "这一期聊重组。".length && it.item.color.isSpecified })
        assertTrue(text.spanStyles.any { it.item.fontWeight != null })

        // "本期提到"只列能打开的链接
        rule.onNodeWithText(str(R.string.episode_mentioned)).assertIsDisplayed()
        rule.onNodeWithText("Compiler Metrics").assertIsDisplayed()
    }

    /** 中文播客常把时间轴写在简介和 Show Notes 里：两处的时间都能点，作者自己加的链接照旧。 */
    @Test
    fun timesInSummaryAndShowNotes_playFromThere() {
        var state by mutableStateOf(
            sample.copy(
                tab = EpisodeTab.Summary,
                summary = "每周一 10:30 更新\n[04:32] 坑一\n59:00 下期预告",
                durationMs = 48 * 60_000L,
                showNotesHtml = "<p>00:00 开场</p><ul><li><b>12:08</b> 坑二</li><li>15:30 插曲</li>" +
                    "<li><a href=\"https://example.com/t\">21:45</a> 坑三</li></ul>33:10 坑四<br>片尾（45:00）",
            ),
        )
        rule.setContent { EchoPodTheme { EpisodeDetailScreen(state = state, onEvent = { events += it }) } }
        fun clickableTimes(line: String): List<String> {
            val text = rule.onNodeWithText(line, substring = true).fetchSemanticsNode()
                .config[SemanticsProperties.Text].single()
            return text.getLinkAnnotations(0, text.length)
                .filter { it.item is LinkAnnotation.Clickable }
                .map { text.substring(it.start, it.end) }
        }

        assertEquals(listOf("04:32"), clickableTimes("坑一"))
        rule.onNodeWithText("坑一", substring = true).performFirstLinkClick()
        assertEquals(listOf<EpisodeDetailEvent>(EpisodeDetailEvent.ChapterClicked("e142", 272_000)), events)

        state = state.copy(tab = EpisodeTab.ShowNotes)
        assertEquals(listOf("00:00", "12:08", "15:30", "33:10", "45:00"), clickableTimes("坑四"))
    }

    @Test
    fun chapters_clickSendsStart_currentIsSelected_tabHiddenWhenEmpty() {
        var state by mutableStateOf(
            sample.copy(
                tab = EpisodeTab.Chapters,
                chapters = listOf(Chapter(0, "开场"), Chapter(272_000, "坑一"), Chapter(3_723_000, "片尾")),
                currentChapterIndex = 1,
            ),
        )
        rule.setContent { EchoPodTheme { EpisodeDetailScreen(state = state, onEvent = { events += it }) } }

        rule.onNodeWithText(str(R.string.episode_tab_chapters, 3)).assertIsSelected()
        rule.onNodeWithText("坑一").assertIsSelected().assertHeightIsAtLeast(48.dp)
        rule.onNodeWithText("1:02:03").assertIsNotSelected().performClick()
        assertEquals(listOf<EpisodeDetailEvent>(EpisodeDetailEvent.ChapterClicked("e142", 3_723_000)), events)

        state = sample
        rule.onNodeWithText(str(R.string.episode_tab_show_notes)).assertIsSelected()
        rule.onNodeWithText(str(R.string.episode_tab_chapters, 0)).assertDoesNotExist()
    }

    @Test
    fun medium_topBarShowsPodcast_sourceLineIncludesPodcast() {
        setScreen(style = EpisodeDetailStyle.Medium)

        rule.onNodeWithText("代码与咖啡 · $source").assertIsDisplayed()
        rule.onNodeWithText("代码与咖啡").assertTouchHeightIsEqualTo(48.dp).performClick()

        assertEquals(listOf<EpisodeDetailEvent>(EpisodeDetailEvent.PodcastClicked("coffee-code")), events)
    }
}
