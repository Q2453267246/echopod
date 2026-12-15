package com.echopod.presentation.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.echopod.R
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.designsystem.component.NavItem
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.testing.SampleNowPlaying
import com.echopod.testing.onNavItem
import com.echopod.testing.str
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EchoPodAppShellTest {

    @get:Rule
    val rule = createComposeRule()

    private val labels = listOf(
        R.string.nav_home, R.string.nav_discover, R.string.nav_subscriptions, R.string.nav_profile,
    ).map { str(it) }

    private val items = labels.zip(
        listOf(R.drawable.ic_nav_home, R.drawable.ic_nav_discover, R.drawable.ic_nav_subscriptions, R.drawable.ic_nav_profile),
    ) { label, icon -> NavItem(label, icon) }

    private val importFab get() = rule.onNodeWithContentDescription(str(R.string.action_import_podcast))

    // 外部状态：测试中直接修改，外壳随之重组（模拟窗口宽度变化 / ViewModel 更新）
    private var layout by mutableStateOf(NavigationLayout.BottomBar)
    private var selectedIndex by mutableIntStateOf(0)
    private var showNavigationBar by mutableStateOf(true)
    private var contentHeight = 0
    private val clickedIndices = mutableListOf<Int>()
    private var contentCreations = 0

    private fun setShell(
        initial: NavigationLayout,
        miniPlayer: @Composable BoxScope.(NavigationLayout) -> Unit = {},
    ) {
        layout = initial
        rule.setContent {
            EchoPodTheme {
                EchoPodAppShell(
                    navigationLayout = layout,
                    items = items,
                    selectedIndex = selectedIndex,
                    onItemClick = { index ->
                        clickedIndices += index
                        selectedIndex = index
                    },
                    onImportClick = {},
                    showNavigationBar = showNavigationBar,
                    miniPlayer = miniPlayer,
                ) {
                    // content 每被重新创建一次，remember 就会再执行一次
                    remember { contentCreations++ }
                    Box(Modifier.fillMaxSize().onSizeChanged { contentHeight = it.height })
                }
            }
        }
    }

    private fun switchTo(newLayout: NavigationLayout) {
        layout = newLayout
        rule.waitForIdle()
    }

    @Test
    fun bottomBar_showsFourItems_withoutFab() {
        setShell(NavigationLayout.BottomBar)

        labels.forEach { rule.onNavItem(it).assertIsDisplayed() }
        importFab.assertDoesNotExist()
    }

    @Test
    fun rails_showFabAndFourItems() {
        setShell(NavigationLayout.MediumRail)

        listOf(NavigationLayout.MediumRail, NavigationLayout.ExpandedRail).forEach { rail ->
            switchTo(rail)
            importFab.assertIsDisplayed()
            labels.forEach { rule.onNavItem(it).assertIsDisplayed() }
        }
    }

    @Test
    fun clickItem_reportsIndex_andMarksSelected() {
        setShell(NavigationLayout.BottomBar)

        rule.onNavItem(labels[2]).performClick()

        assertEquals(listOf(2), clickedIndices)
        rule.onNavItem(labels[2]).assertIsSelected()
        rule.onNavItem(labels[0]).assertIsNotSelected()
    }

    @Test
    fun navigationTargets_areAtLeast48dp() {
        setShell(NavigationLayout.BottomBar)

        NavigationLayout.entries.forEach { navLayout ->
            switchTo(navLayout)
            labels.forEach {
                rule.onNavItem(it).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            }
            if (navLayout != NavigationLayout.BottomBar) {
                importFab.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            }
        }
    }

    @Test
    fun switchingLayout_keepsContentInstance() {
        setShell(NavigationLayout.BottomBar)

        switchTo(NavigationLayout.MediumRail)
        switchTo(NavigationLayout.ExpandedRail)
        switchTo(NavigationLayout.BottomBar)

        // content（真实应用中是 NavHost）始终是同一个实例 → Tab 与滚动位置不会因形态切换而丢失
        assertEquals(1, contentCreations)
    }

    @Test
    fun miniPlayerSlot_followsLayout() {
        setShell(NavigationLayout.BottomBar) { navLayout ->
            miniPlayerStyleFor(navLayout)?.let { style ->
                MiniPlayer(SampleNowPlaying, style, onClick = {}, onTogglePlayback = {}, onSeekBack = {}, onSeekForward = {})
            }
        }
        val pause = str(R.string.player_pause)
        val seekBack = str(R.string.player_seek_back, 15)

        rule.onNodeWithContentDescription(pause).assertIsDisplayed()
        rule.onNodeWithContentDescription(seekBack).assertDoesNotExist()

        switchTo(NavigationLayout.MediumRail)
        rule.onNodeWithContentDescription(seekBack).assertIsDisplayed()

        switchTo(NavigationLayout.ExpandedRail)
        rule.onNodeWithContentDescription(pause).assertDoesNotExist()
    }

    @Test
    fun bottomBar_hideAndShow_keepsContentHeight() {
        setShell(NavigationLayout.BottomBar)
        val heightWithBar = contentHeight

        showNavigationBar = false
        rule.waitForIdle()
        labels.forEach { rule.onNavItem(it).assertDoesNotExist() }
        // 导航栏浮在内容上方：隐藏时内容区不变高，页面不会跳
        assertEquals(heightWithBar, contentHeight)

        showNavigationBar = true
        rule.waitForIdle()
        labels.forEach { rule.onNavItem(it).assertIsDisplayed() }
        assertEquals(heightWithBar, contentHeight)
        assertEquals(1, contentCreations)
    }
}
