package com.echopod.presentation.feature.importing

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.echopod.R
import com.echopod.core.common.message.UiMessage
import com.echopod.core.common.time.RelativeTime
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.domain.podcast.model.UpdateFrequency
import com.echopod.testing.str
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 导入页（无状态）：直接传状态，覆盖三种形态各一个关键场景，外加"已订阅按钮不可点""只有 RSS 段可选""触控高度"。
 */
@RunWith(AndroidJUnit4::class)
class ImportScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val card = ImportPreviewCard(
        title = "城市漫游者",
        author = "阿岚",
        category = "文化",
        artworkUrl = null,
        episodeCount = 58,
        lastUpdated = RelativeTime.Yesterday,
        updateFrequency = UpdateFrequency.Biweekly,
        isAlreadySubscribed = false,
    )

    private val events = mutableListOf<ImportEvent>()

    private fun setScreen(state: ImportUiState, layout: ImportLayout) {
        rule.setContent {
            EchoPodTheme {
                ImportScreen(state, layout, onEvent = { events += it }, onPasteClick = {}, onDismiss = {})
            }
        }
    }

    @Test
    fun compact_preview_showsCardStatsAndSubscribe() {
        setScreen(
            ImportUiState(input = "https://example.com/feed.xml", phase = ImportPhase.Preview(card)),
            ImportLayout.FullScreen,
        )

        rule.onNodeWithText(str(R.string.import_card_author_category, "阿岚", "文化")).assertIsDisplayed()
        rule.onNodeWithText("58").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.import_stat_episodes)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.time_yesterday)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.import_frequency_biweekly)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.import_check_episodes, 58)).assertIsDisplayed()

        rule.onNodeWithText(str(R.string.import_action_subscribe, "城市漫游者")).performClick()
        assertEquals(listOf<ImportEvent>(ImportEvent.Subscribe), events)
    }

    @Test
    fun dialog_error_showsMessageAndRetry() {
        val error = ImportPhase.Error(UiMessage(R.string.import_error_http, listOf(404)))
        setScreen(ImportUiState(input = "https://example.com/feed.xml", phase = error), ImportLayout.Dialog)

        rule.onNodeWithText(str(R.string.import_error_http, 404)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.import_action_retry)).performClick()

        assertEquals(listOf<ImportEvent>(ImportEvent.Retry), events)
    }

    @Test
    fun wideDialog_preview_cardBesideInput() {
        setScreen(
            ImportUiState(input = "https://example.com/feed.xml", phase = ImportPhase.Preview(card)),
            ImportLayout.WideDialog,
        )

        val field = rule.onNodeWithContentDescription(str(R.string.import_rss_label)).getBoundsInRoot()
        val cardTitle = rule.onNodeWithText("城市漫游者").getBoundsInRoot()
        // 横向对话框：预览卡片在输入框右侧，不在下方
        assertTrue("卡片应在输入框右侧", cardTitle.left > field.right)
        rule.onNodeWithText(str(R.string.import_stat_episodes_short)).assertIsDisplayed()
    }

    @Test
    fun alreadySubscribed_primaryButtonDisabled() {
        val subscribed = card.copy(isAlreadySubscribed = true)
        setScreen(ImportUiState(input = "x", phase = ImportPhase.Preview(subscribed)), ImportLayout.Dialog)

        // 标签和按钮都显示"已在订阅中"；按钮不可点
        rule.onNode(hasText(str(R.string.import_card_badge_subscribed)) and hasClickAction()).assertIsNotEnabled()
    }

    @Test
    fun segments_onlyRssSelectable() {
        setScreen(ImportUiState(), ImportLayout.FullScreen)

        rule.onNodeWithText(str(R.string.import_segment_rss)).assertIsSelected()
        rule.onNodeWithText(str(R.string.import_segment_xiaoyuzhou)).assertIsNotSelected().assertIsNotEnabled()
        rule.onNodeWithText(str(R.string.import_segment_opml)).assertIsNotEnabled()
    }

    @Test
    fun touchTargets_atLeast48dp() {
        setScreen(ImportUiState(input = "https://example.com/feed.xml"), ImportLayout.FullScreen)

        rule.onNodeWithContentDescription(str(R.string.action_close)).assertTouchHeightIsEqualTo(48.dp)
        rule.onNodeWithText(str(R.string.import_paste)).assertTouchHeightIsEqualTo(48.dp)
        rule.onNodeWithText(str(R.string.import_segment_rss)).assertTouchHeightIsEqualTo(48.dp)
        rule.onNodeWithText(str(R.string.import_action_preview)).assertTouchHeightIsEqualTo(52.dp)
    }
}
