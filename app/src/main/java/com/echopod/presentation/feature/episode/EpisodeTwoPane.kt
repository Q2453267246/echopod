package com.echopod.presentation.feature.episode

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.echopod.presentation.feature.common.DetailPaneSurface

/** UI 测试定位右栏。 */
internal const val EpisodeDetailPaneTag = "episode_detail_pane"

private val ListPaneWidth = 300.dp

/** 右栏换单集：和订阅页右栏一样淡入淡出 300ms。 */
private const val PaneSwitchMillis = 300

/**
 * 单集详情 Expanded 双栏（07-展开-横向单集列表与详情.png）：左边单集列表，右边单集详情 + Pane 样式迷你播放器。
 * 写法同订阅页的 `SubscriptionsExpanded`，两页的分栏位置一致，来回切换时分隔线不跳。
 *
 * @param detailPane 参数是要显示的单集 ID：淡入淡出期间新旧两集同时在，不能直接读外面的 [selectedEpisodeId]。
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun EpisodeTwoPane(
    selectedEpisodeId: String,
    miniPlayer: (@Composable (Modifier) -> Unit)?,
    listPane: @Composable () -> Unit,
    detailPane: @Composable (episodeId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val directive = calculatePaneScaffoldDirective(currentWindowAdaptiveInfo()).copy(
        maxHorizontalPartitions = 2,
        horizontalPartitionSpacerSize = 0.dp,
    )
    val navigator = rememberListDetailPaneScaffoldNavigator<Nothing>(scaffoldDirective = directive)
    ListDetailPaneScaffold(
        directive = directive,
        value = navigator.scaffoldValue,
        modifier = modifier.fillMaxSize(),
        listPane = {
            AnimatedPane(Modifier.preferredWidth(ListPaneWidth)) { listPane() }
        },
        detailPane = {
            AnimatedPane {
                DetailPaneSurface(
                    miniPlayer = miniPlayer,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(EpisodeDetailPaneTag),
                ) {
                    Crossfade(
                        targetState = selectedEpisodeId,
                        animationSpec = tween(PaneSwitchMillis),
                        label = "episodePane",
                    ) { episodeId -> detailPane(episodeId) }
                }
            }
        },
    )
}
