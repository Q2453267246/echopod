package com.echopod.core.designsystem.component

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.echopod.core.designsystem.theme.EchoPodTheme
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
}
