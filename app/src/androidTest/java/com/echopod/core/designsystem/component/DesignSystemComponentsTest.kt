package com.echopod.core.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.testing.str
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DesignSystemComponentsTest {

    @get:Rule
    val rule = createComposeRule()

    private val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    @Test
    fun buttons_smallSize_hasTouchTargetOf48() {
        rule.setContent {
            EchoPodTheme { EchoPodButton(text = "订阅", onClick = {}, size = ButtonSize.Small) }
        }
        rule.onNodeWithText("订阅").assertTouchHeightIsEqualTo(48.dp)
    }

    @Test
    fun buttons_smallSize_clickNearEdgeHits() {
        var clicks = 0
        rule.setContent {
            EchoPodTheme { EchoPodButton(text = "订阅", onClick = { clicks++ }, size = ButtonSize.Small) }
        }
        // 视觉 36dp：在上边缘外 4dp 处点击，仍应命中（触控区 48dp）
        rule.onNodeWithText("订阅").performTouchInput { click(Offset(centerX, -4.dp.toPx())) }
        assertEquals(1, clicks)
    }

    @Test
    fun sectionHeader_action_touchTarget() {
        var clicks = 0
        rule.setContent {
            EchoPodTheme {
                SectionHeader(title = "我的订阅", actionLabel = "全部 12", onAction = { clicks++ })
            }
        }
        val action = rule.onNodeWithText("全部 12")
        action.assertTouchHeightIsEqualTo(48.dp)
        action.performTouchInput { click(Offset(centerX, -10.dp.toPx())) }
        assertEquals(1, clicks)
    }

    @Test
    fun filterChips_selectAndTouchTarget() {
        var selected = -1
        rule.setContent {
            EchoPodTheme {
                FilterChipRow(
                    items = listOf(
                        FilterChipItem("全部"),
                        FilterChipItem("有更新", count = 4),
                        FilterChipItem("科技"),
                    ),
                    selectedIndex = 0,
                    onSelect = { selected = it },
                )
            }
        }
        rule.onNode(hasText("全部") and isTab)
            .assertIsSelected()
            .assertTouchHeightIsEqualTo(48.dp)
        rule.onNode(hasText("有更新 4") and isTab)
            .assertIsNotSelected()
            .performTouchInput { click(Offset(centerX, height + 4.dp.toPx())) }
        assertEquals(1, selected)
    }

    @Test
    fun progressBar_clampsProgressInSemantics() {
        rule.setContent {
            EchoPodTheme { EchoPodProgressBar(progress = 1.4f, modifier = Modifier.testTag("bar")) }
        }
        rule.onNodeWithTag("bar").assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.ProgressBarRangeInfo,
                ProgressBarRangeInfo(1f, 0f..1f),
            ),
        )
    }

    @Test
    fun inlineBanner_action() {
        var retried = false
        rule.setContent {
            EchoPodTheme {
                InlineBanner(
                    title = "海外目录暂时无法连接",
                    message = "已显示本地与国内目录结果",
                    actionLabel = "重试",
                    onAction = { retried = true },
                )
            }
        }
        rule.onNodeWithText("重试").performClick()
        assertTrue(retried)
    }

    // ---- 周五：条目与卡片 ----

    @Test
    fun podcastGrid_unreadBadge() {
        rule.setContent {
            EchoPodTheme {
                Column {
                    PodcastGridItem(title = "代码与咖啡", onClick = {}, unreadCount = 3)
                    PodcastGridItem(title = "夜航电台", onClick = {}, unreadCount = 0)
                }
            }
        }
        rule.onNodeWithText("代码与咖啡").assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.StateDescription,
                str(R.string.podcast_unread_count, 3),
            ),
        )
        rule.onNodeWithText("夜航电台").assert(
            SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription),
        )
    }

    @Test
    fun episodeItem_longClick() {
        var opened = 0
        var longPressed = 0
        rule.setContent {
            EchoPodTheme {
                EpisodeListItem(
                    state = EpisodeListItemState("细胞里的快递系统", "微观宇宙", "微观宇宙 · 11月20日"),
                    onClick = { opened++ },
                    onLongClick = { longPressed++ },
                )
            }
        }
        rule.onNodeWithText("细胞里的快递系统").performTouchInput { longClick() }
        assertEquals(1, longPressed)
        assertEquals(0, opened)
    }

    @Test
    fun episodeItem_trailingButtonIsSeparateFromRow() {
        var opened = 0
        var downloads = 0
        rule.setContent {
            EchoPodTheme {
                EpisodeListItem(
                    state = EpisodeListItemState("Compose 重组优化", "代码与咖啡", "代码与咖啡 · 2 小时前"),
                    onClick = { opened++ },
                    trailing = { EpisodeDownloadButton(onClick = { downloads++ }) },
                )
            }
        }
        rule.onNodeWithContentDescription(str(R.string.action_download))
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, downloads)
        assertEquals(0, opened)
    }

    @Test
    fun episodePlayButton_showsPauseWhilePlaying() {
        rule.setContent { EchoPodTheme { EpisodePlayButton(onClick = {}, isPlaying = true) } }

        rule.onNodeWithContentDescription(str(R.string.player_pause))
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun continueCard_playAndOpenAreSeparate() {
        var opened = 0
        var toggled = 0
        rule.setContent {
            EchoPodTheme {
                ContinueListeningCard(
                    state = ContinueListeningState(
                        podcastTitle = "夜航电台",
                        source = "夜航电台 · 第 87 期",
                        title = "在深夜写代码的人，都在想些什么",
                        remaining = "剩余 23 分钟",
                        progress = 0.62f,
                        time = "38:12 / 61:05",
                        isPlaying = false,
                    ),
                    onOpen = { opened++ },
                    onTogglePlay = { toggled++ },
                )
            }
        }
        rule.onNodeWithContentDescription(str(R.string.player_resume))
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, toggled)
        assertEquals(0, opened)
        rule.onNodeWithText("在深夜写代码的人，都在想些什么").performClick()
        assertEquals(1, opened)
    }
}
