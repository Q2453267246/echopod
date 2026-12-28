package com.echopod.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.adaptive.rememberNavigationLayout

/**
 * 应用外壳的「导航 UI 逻辑」状态持有者。
 *
 * 为什么不是 ViewModel：这里只有纯 UI 逻辑（当前在哪个 Tab、怎么切 Tab、用哪种导航形态），
 * 没有业务数据。NavController 本身就是导航状态的唯一真相，并且会随 rememberSaveable
 * 在配置变更（折叠/展开、旋转）后自动恢复；在 ViewModel 里再存一份当前 Tab 反而会产生
 * 两个数据源、出现不一致。业务相关的外壳状态（导入弹窗、迷你播放器）交给 MainShellViewModel（Step 7）。
 *
 * @property navController 应用唯一的 NavController。
 * @property navigationLayout 当前窗口宽度对应的导航形态（底部栏 / Medium Rail / Expanded Rail）。
 */
@Stable
class EchoPodAppState(
    val navController: NavHostController,
    val navigationLayout: NavigationLayout,
) {

    /** 一级页面列表，顺序即导航项显示顺序。 */
    val topLevelDestinations: List<TopLevelDestination> = TopLevelDestination.entries

    /**
     * 当前所属的一级页面；返回栈尚未建立时为 null。
     *
     * 在二级页（节目详情、单集详情）时取路由里记下的 `tab`：从首页一路点进去，不论隔几层，"首页"都保持选中。
     * 不遍历返回栈：`NavController.currentBackStack` 是受限 API（lint RestrictedApi 报错）。
     */
    val currentTopLevelDestination: TopLevelDestination?
        @Composable get() {
            val backStackEntry by navController.currentBackStackEntryAsState()
            return backStackEntry?.owningTab()
        }

    /** 当前是否在一级页面。二级页（节目详情等）为 false，Compact 隐藏底部导航栏（路线图 §3.2）。返回栈尚未建立时为 true。 */
    val isTopLevelDestination: Boolean
        @Composable get() {
            val backStackEntry by navController.currentBackStackEntryAsState()
            val destination = backStackEntry?.destination ?: return true
            return destination.isTopLevel()
        }

    /** 打开节目详情（单独页面），归属当前 Tab。 */
    fun navigateToPodcast(podcastId: String) {
        navController.navigate(PodcastRoute(podcastId, tab = currentTabNow()))
    }

    /** 打开单集详情，归属当前 Tab。连点两次同一集只开一页。 */
    fun navigateToEpisode(episodeId: String) {
        val current = navController.currentBackStackEntry
        val isAlreadyOpen = current?.destination?.hasRoute<EpisodeRoute>() == true &&
            current.toRoute<EpisodeRoute>().episodeId == episodeId
        if (isAlreadyOpen) return
        navController.navigate(EpisodeRoute(episodeId, tab = currentTabNow()))
    }

    /**
     * 在单集详情 [entry] 里点节目名。下面那一页就是这个节目的详情时返回它，不再压一层
     * （否则"节目 → 单集 → 节目 → 单集"越叠越深）：
     * - 节目详情页，而且是同一个节目；
     * - 订阅页：它只能从节目详情里打开单集，返回就是那个节目。
     */
    fun openPodcastFromEpisode(entry: NavBackStackEntry, podcastId: String) {
        if (navController.currentBackStackEntry?.id != entry.id) return
        val previous = navController.previousBackStackEntry
        val cameFromPodcast = when {
            previous == null -> false
            previous.destination.hasRoute<PodcastRoute>() -> previous.toRoute<PodcastRoute>().podcastId == podcastId
            else -> previous.destination.hasRoute<SubscriptionsRoute>()
        }
        if (cameFromPodcast) navController.popBackStack() else navigateToPodcast(podcastId)
    }

    private fun currentTabNow(): TopLevelDestination =
        navController.currentBackStackEntry?.owningTab() ?: TopLevelDestination.HOME

    /**
     * 关闭 [entry] 对应的页面。只有它还在栈顶时才出栈：连点返回、取消订阅完成后的自动返回撞在一起时，
     * 不会把下面的首页也弹掉。
     */
    fun popBackStackFrom(entry: NavBackStackEntry) {
        if (navController.currentBackStackEntry?.id == entry.id) navController.popBackStack()
    }

    /**
     * 切换到指定一级页面，使用官方「多返回栈」配置：
     * - popUpTo(起始页) + saveState：离开当前 Tab 时保存它的返回栈与页面状态（含滚动位置）；
     * - launchSingleTop：重复点击同一个 Tab 不会叠加多个相同页面；
     * - restoreState：回到某个 Tab 时恢复之前保存的状态。
     */
    fun navigateToTopLevel(destination: TopLevelDestination) {
        // 在二级页上点当前所属的 Tab（Rail 一直可见）：回到这个 Tab 的一级页面
        val current = navController.currentBackStackEntry?.owningTab()
        val onSecondary = navController.currentDestination?.isTopLevel() == false
        if (onSecondary && current == destination) {
            navController.popBackStack(destination.route, inclusive = false)
            return
        }
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }
}

/** 当前页所属的一级页面：一级页是它自己，二级页是打开它的那个 Tab。 */
internal fun NavBackStackEntry.owningTab(): TopLevelDestination? = when {
    destination.hasRoute<PodcastRoute>() -> toRoute<PodcastRoute>().tab
    destination.hasRoute<EpisodeRoute>() -> toRoute<EpisodeRoute>().tab
    else -> destination.topLevel()
}

private fun NavDestination.topLevel(): TopLevelDestination? =
    TopLevelDestination.entries.firstOrNull { topLevel -> hierarchy.any { it.hasRoute(topLevel.route::class) } }

private fun NavDestination.isTopLevel(): Boolean = topLevel() != null

/**
 * 创建并记住 [EchoPodAppState]。
 *
 * navigationLayout 随窗口宽度变化时会生成新的 EchoPodAppState，但 navController
 * 是同一个实例，因此导航返回栈与各 Tab 的状态不受影响。
 */
@Composable
fun rememberEchoPodAppState(
    navController: NavHostController = rememberNavController(),
    navigationLayout: NavigationLayout = rememberNavigationLayout(),
): EchoPodAppState = remember(navController, navigationLayout) {
    EchoPodAppState(navController, navigationLayout)
}