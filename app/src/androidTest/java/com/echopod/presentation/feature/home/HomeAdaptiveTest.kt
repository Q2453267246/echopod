package com.echopod.presentation.feature.home

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.adaptive.VerticalHinge
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.testing.str
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * 首页在折叠 / 展开、书本模式下的表现：直接切换 [HomeScreen] 的 `layout` / `bookHinge` 参数，
 * 模拟外壳在窗口变化时传入的新值（和真机上同一个 HomeScreen 调用位置收到新参数一致）。
 */
class HomeAdaptiveTest {

    @get:Rule
    val rule = createComposeRule()

    private val sample = sampleHomeUiState()

    @Test
    fun layoutSwitch_compactToMedium_keepsScrollPosition() {
        var layout by mutableStateOf(NavigationLayout.BottomBar)
        rule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(616.dp, 840.dp))) {
                EchoPodTheme {
                    HomeScreen(state = sample, layout = layout, onEvent = {})
                }
            }
        }
        // 滚到最新更新第 5 集，"继续收听"滚出屏幕（页头固定在顶部、一直可见，不能拿它判断有没有回到顶部）
        val continueTitle = str(R.string.home_section_continue)
        rule.onNodeWithTag(HomeListTag).performScrollToNode(hasText(sample.latestEpisodes[4].title))
        rule.onNodeWithText(continueTitle).assertDoesNotExist()

        layout = NavigationLayout.MediumRail      // 展开：同一个 HomeScreen 收到新 layout
        rule.waitForIdle()
        rule.onNodeWithText(continueTitle).assertDoesNotExist()   // 没有跳回顶部

        layout = NavigationLayout.BottomBar       // 再折叠回来
        rule.waitForIdle()
        rule.onNodeWithText(continueTitle).assertDoesNotExist()
    }

    @Test
    fun expanded_bookMode_dividerFollowsHinge() {
        var hinge by mutableStateOf<VerticalHinge?>(null)
        var rootLeft = 0f
        var rootWidth = 0f
        rule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(752.dp, 688.dp))) {
                EchoPodTheme {
                    Box(
                        Modifier.onGloballyPositioned {
                            rootLeft = it.positionInWindow().x
                            rootWidth = it.size.width.toFloat()
                        },
                    ) {
                        HomeScreen(
                            state = sample,
                            layout = NavigationLayout.ExpandedRail,
                            onEvent = {},
                            bookHinge = hinge,
                        )
                    }
                }
            }
        }

        fun listFraction(): Float {
            val list = rule.onNodeWithTag(HomeListTag).getUnclippedBoundsInRoot()
            val pane = rule.onNodeWithTag(HomeLatestPaneTag).getUnclippedBoundsInRoot()
            return (list.right - list.left).value / (pane.right - list.left).value
        }

        // 平放：按设计稿 392 : 752
        assertEquals(392f / 752f, listFraction(), 0.01f)

        // 半开成书本，铰链在双栏 60% 处：分隔线跟着铰链走
        rule.runOnIdle { hinge = VerticalHinge(rootLeft + rootWidth * 0.6f, rootLeft + rootWidth * 0.6f) }
        assertEquals(0.6f, listFraction(), 0.01f)

        // 再展平：回到设计稿比例
        rule.runOnIdle { hinge = null }
        assertEquals(392f / 752f, listFraction(), 0.01f)
    }
}
