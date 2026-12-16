package com.echopod.core.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.testing.str
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** 订阅列表行：选中语义、"有更新"朗读、48dp 触控区。 */
class PodcastListItemTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun selectedSemantics_updateState_andTouchTarget() {
        var clicks = 0
        rule.setContent {
            EchoPodTheme {
                Column {
                    PodcastListItem("代码与咖啡", "3 集未听 · 2 小时前", selected = true, onClick = {})
                    PodcastListItem("夜航电台", "昨天", selected = false, onClick = { clicks++ }, hasUpdate = true)
                }
            }
        }

        rule.onNodeWithText("代码与咖啡").assertIsSelected()
        rule.onNodeWithText("夜航电台")
            .assertIsNotSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, str(R.string.podcast_has_update)))
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, clicks)
    }
}
