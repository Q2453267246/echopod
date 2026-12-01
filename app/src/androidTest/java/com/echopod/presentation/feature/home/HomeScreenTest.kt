package com.echopod.presentation.feature.home

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.testing.str
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * 首页 Compact 的 UI 测试：直接给无状态的 [HomeScreen] 传样本状态，不经过 ViewModel 和导航。
 */
class HomeScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val events = mutableListOf<HomeEvent>()

    private fun setHome(state: HomeUiState = sampleHomeUiState(), showImportButton: Boolean = true) {
        rule.setContent {
            EchoPodTheme {
                HomeScreen(state = state, showImportButton = showImportButton, onEvent = { events += it })
            }
        }
    }

    @Test
    fun header_showsDateAndUpdatedCount() {
        setHome()

        rule.onNodeWithText(str(R.string.app_name)).assertIsDisplayed()
        val date = str(R.string.time_month_day, 11, 24)
        rule.onNodeWithText(str(R.string.home_subtitle_updates, date, 3)).assertIsDisplayed()
    }

    @Test
    fun sections_inDesignOrder() {
        setHome()

        val continueTop = rule.onNodeWithText(str(R.string.home_section_continue)).getUnclippedBoundsInRoot().top
        val subscriptionsTop = rule.onNodeWithText(str(R.string.home_section_subscriptions)).getUnclippedBoundsInRoot().top
        rule.onNodeWithTag(HomeListTag).performScrollToNode(hasText(str(R.string.home_section_latest)))
        val latestTop = rule.onNodeWithText(str(R.string.home_section_latest)).getUnclippedBoundsInRoot().top

        assertTrue(continueTop < subscriptionsTop)
        // 滚动后"最新更新"仍在"我的订阅"下面（滚动只会让两者一起上移）
        assertTrue(rule.onNodeWithText(str(R.string.home_section_subscriptions)).getUnclippedBoundsInRoot().top < latestTop)
    }

    @Test
    fun latestEpisode_metaIsFormatted() {
        setHome()
        val meta = str(
            R.string.home_episode_meta,
            "代码与咖啡",
            str(R.string.time_hours_ago, 2),
            str(R.string.duration_minutes, 48),
        )

        rule.onNodeWithTag(HomeListTag).performScrollToNode(hasText(meta))
        rule.onNodeWithText(meta).assertIsDisplayed()
    }

    @Test
    fun headerButtons_sendEvents_andMeetTouchTarget() {
        setHome()

        rule.onNodeWithContentDescription(str(R.string.action_search))
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        rule.onNodeWithText(str(R.string.action_import)).performClick()
        rule.onNodeWithText(str(R.string.home_section_subscriptions_all, 12)).performClick()

        assertEquals(
            listOf(HomeEvent.SearchClicked, HomeEvent.ImportClicked, HomeEvent.AllSubscriptionsClicked),
            events,
        )
    }

    @Test
    fun medium_hidesHeaderImportButton() {
        setHome(showImportButton = false)

        rule.onNodeWithText(str(R.string.action_import)).assertDoesNotExist()
        rule.onNodeWithContentDescription(str(R.string.action_search)).assertIsDisplayed()
    }

    @Test
    fun emptyState_showsImportGuide_andNoSections() {
        setHome(HomeUiState(isLoading = false))

        rule.onNodeWithText(str(R.string.home_empty_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.home_section_subscriptions)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.action_import_podcast)).performClick()

        assertEquals(listOf(HomeEvent.ImportClicked), events)
    }

    @Test
    fun loading_showsNeitherEmptyStateNorSections() {
        setHome(HomeUiState())

        rule.onNodeWithText(str(R.string.app_name)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.home_empty_title)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.home_section_continue)).assertDoesNotExist()
    }
}
