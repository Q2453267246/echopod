package com.echopod.presentation.feature.subscriptions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echopod.R
import com.echopod.core.designsystem.component.PodcastCover
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.presentation.feature.common.NoSubscriptionsState

// FoldListDetailPortrait.dc.html：横排项宽 68、封面 58 圆角 13；选中时 3dp 间隙 + 2dp 品牌色描边
private val StripItemWidth = 68.dp
private val StripCoverSize = 58.dp
private val StripCoverRadius = 13.dp
private val StripRingRadius = 17.dp
private val StripRingWidth = 2.dp
private val StripRingGap = 3.dp
private val CardRadius = 24.dp

/**
 * Medium：页头 + 筛选 + 横排封面 + 下方卡片里所选节目的详情（04-订阅-竖向.png，week-04-plan §1.3 决定 8）。
 *
 * 和设计稿的两处不同：
 * - 设计稿没有筛选 Chip；Compact 有，两种形态共用一个筛选状态，Medium 也显示，折叠 / 展开后结果一致；
 * - 卡片占满剩余高度，详情在卡片里滚动，页头和横排封面固定（设计稿是整页一起滚）。
 *   详情列表很长（几百集）时，整页滚动会把横排封面推出屏幕，换节目要滚回顶部。
 *
 * 卡片底部给外壳悬浮的迷你播放器（[bottomExtraPadding]）和系统导航栏留出位置。
 */
@Composable
internal fun SubscriptionsMedium(
    state: SubscriptionsUiState,
    stripState: LazyListState,
    onEvent: (SubscriptionsEvent) -> Unit,
    podcastPane: @Composable (String, Boolean,Dp,Modifier) -> Unit,
    modifier: Modifier,
    horizontalPadding: Dp,
    bottomExtraPadding: Dp,
) {
    Column(modifier.fillMaxSize()) {
        SubscriptionsHeader(
            state = state,
            onEvent = onEvent,
            modifier = Modifier
                .statusBarsPadding()
                .padding(top = 24.dp, bottom = 16.dp)
                .padding(start = horizontalPadding, end = horizontalPadding - 4.dp),
        )
        if (state.isEmpty) {
            NoSubscriptionsState(
                onImportClick = { onEvent(SubscriptionsEvent.ImportClicked) },
                modifier = Modifier.padding(horizontal = horizontalPadding),
            )
            return@Column
        }
        SubscriptionFilterRow(state, onEvent, horizontalPadding, Modifier.padding(bottom = 16.dp))
        LazyRow(
            state = stripState,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(SubscriptionsStripTag),
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(state.podcasts, key = { it.podcastId }) { item ->
                StripItem(
                    item = item,
                    selected = item.podcastId == state.paneSelectedPodcastId,
                    onClick = { onEvent(SubscriptionsEvent.PodcastSelected(item.podcastId)) },
                )
            }
        }
        val paneId = state.paneSelectedPodcastId
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                .padding(start = horizontalPadding, end = horizontalPadding, top = 18.dp, bottom = 16.dp + bottomExtraPadding)
                .clip(RoundedCornerShape(CardRadius))
                .background(EchoPodTheme.colors.card),
        ) {
            if (paneId != null) podcastPane(paneId, paneId == state.selectedPodcastId, 0.dp, Modifier.fillMaxSize())
        }
    }
}

/**
 * 横排封面：选中项加品牌色描边、标题 SemiBold + `textPrimary`；有更新时封面左上角圆点。
 * 整项不加圆角裁剪：圆角会切掉居中标题被省略时的左右两端（"Micro Cos…"的 M 只剩一半）。
 */
@Composable
private fun StripItem(item: SubscriptionItem, selected: Boolean, onClick: () -> Unit) {
    val colors = EchoPodTheme.colors
    val updateText = stringResource(R.string.podcast_has_update)
    Column(
        modifier = Modifier
            .width(StripItemWidth)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics {
                this.selected = selected
                if (item.hasUpdate) stateDescription = updateText
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(StripCoverSize + (StripRingGap + StripRingWidth) * 2)
                .border(StripRingWidth, if (selected) colors.brand else Color.Transparent, RoundedCornerShape(StripRingRadius))
                .padding(StripRingGap + StripRingWidth),
        ) {
            PodcastCover(
                title = item.title,
                modifier = Modifier.size(StripCoverSize),
                hasUpdate = item.hasUpdate,
                dimmed = item.isRefreshFailed,
                cornerRadius = StripCoverRadius,
                artworkUrl = item.artworkUrl,
            )
        }
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) colors.textPrimary else colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}