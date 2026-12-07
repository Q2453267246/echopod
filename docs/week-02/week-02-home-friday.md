# EchoPod 编码步骤：第 2 周周五 · 首页收尾 —— 书本模式对齐铰链、折叠连续性、浅 / 深色对照 → M1 首页验收

> 架构：Clean Architecture + MVVM ｜ UI：Jetpack Compose + Material 3
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 2 周周五（M1 首页，12/11）· 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 5（首页部分）
>
> 前置文档：[week-02-home-thursday.md](week-02-home-thursday.md)（Expanded 双栏、详情栏迷你播放器）
>
> **验证情况**：2026-12-01 在项目副本中按本文代码完整试写了一遍。你的工作区只多了本文和三张深色截图。
> - `assembleDebug` 通过。
> - `testDebugUnitTest` 共 **49** 个通过：周四 45 个 + `TwoPaneSplitTest` 4 个。
> - `connectedDebugAndroidTest` 在 `Pixel_10_Pro_Fold` 模拟器（API 37）上 **45** 个全部通过：周四 42 个 + `HomeAdaptiveTest` 2 个 + `EchoPodAppTest` 1 个。
> - 三种宽度的深色截图见 Step 5。
>
> **2026-12-07 更新**：周四实现时追加了"页头固定"：页头放进 `Scaffold` 的 `topBar`，加载后列表从顶部开始（周四设计决定第 15、16 条），本文按此调整：
> - Step 2.1 的 `HomeTwoPane` 完整代码改为在周四当前文件上加铰链切分，保留左栏固定的标题和搜索框。
> - Step 3.1 `layoutSwitch_compactToMedium_keepsScrollPosition` 的判断从"EchoPod 标题不在"改为"继续收听标题不在"：页头固定后 EchoPod 一直可见，原写法必然失败。
> - 测试数量：周四是单测 45、UI 测试 43，本日完成后预期单测 **49**、UI 测试 **46**。
> - 差异表第 7 条已由页头固定解决。
>
> 同日在临时 worktree 里按调整后的代码（Step 1–3）重新试写：`assembleDebug` 通过，`testDebugUnitTest` 49/49，`connectedDebugAndroidTest`（emulator-5554）46/46。

---

## 0. 现状与目标

**已完成：** 首页 Compact（周二）、Medium（周三）、Expanded 双栏（周四），Fake 数据。

**本日要做：** 首页阶段收尾，验收 **M1 首页**。

1. **书本模式对齐铰链**（AGENTS.md §4）：折叠屏半开、铰链竖着（书本模式）时，Expanded 双栏的分隔线对齐铰链。切分规则写成纯函数 + JVM 单测（Step 1–2）。
2. **连续性测试**：折叠 / 展开时首页滚动位置不跳回顶部；播放状态、选中 Tab 不变（Step 3）。
3. **人工检查**：三种宽度 × 浅 / 深色对照设计稿，记录差异（Step 4–5）。
4. **M1 验收**：逐条过清单，通过后更新路线图（Step 6）。

上午做 1–2（约 3 小时），下午做 3–4（约 2 小时），剩余约半天作缓冲，用来修对照中发现、需要当天改的问题。

**不做：** 桌面模式（横向铰链）——首页没有播放控制区，桌面模式只影响全屏播放器（第 5 周）。

**完成标准：**

1. `assembleDebug`、`testDebugUnitTest` 通过（49 个）。
2. `connectedDebugAndroidTest` 46 个全部通过。
3. Step 6 的 M1 清单全部打勾。

### 设计决定

| # | 决定 | 原因 |
|---|---|---|
| 1 | 只在**书本模式**（竖向铰链、`isFlat == false`）时对齐铰链；平放展开时仍按设计稿 392 : 360 | AGENTS.md §4 只要求书本模式对齐。平放时铰链在屏幕正中，按中线切分会让左栏只有 340dp，订阅 4 列放不下（每列约 70dp）；设计稿 840dp 横向首页也没有按中线切 |
| 2 | 切分规则写成纯函数 `twoPaneSplit`，坐标全部用 px | 铰链位置（`HingeInfo.bounds`）是窗口坐标 px，直接和容器的 `positionInWindow()` 比较，不用换算；纯函数可以在 JVM 单测里覆盖各种铰链位置 |
| 3 | 铰链切出来的某一栏窄于 280dp 时，不跟铰链，退回默认比例 | 窗口被分屏挤到铰链一侧时，铰链可能贴近窗口边缘；硬对齐会得到一条几十 dp 宽的栏 |
| 4 | 铰链在 `EchoPodNavHost` 读（`rememberBookModeHinge()`），作为 `bookHinge` 参数一路传给 `HomeTwoPane` | 和 `NavigationLayout` 一样：窗口信息只在外壳 / 导航层读取，页面只接收结果，UI 测试可以直接传一个假的铰链 |
| 5 | 有宽度的铰链（`left < right`）在两栏中间空出铰链宽度 | 有物理间隙的设备上，内容不压在铰链上；大多数折叠屏铰链宽度为 0，不受影响 |
| 6 | 连续性测试直接切换 `HomeScreen` 的 `layout` 参数，不在测试里真的折叠设备 | 真机上折叠 / 展开时，同一个 `HomeScreen` 调用位置收到新的 `layout`，和测试里改参数是同一件事；模拟器折叠需要图形界面，CI 跑不了 |

---

## 0.1 文件位置一览（新建 / 修改哪些文件、放在哪个包）

```text
app/src/
├── main/java/com/echopod/
│   ├── core/adaptive/
│   │   └── TwoPaneSplit.kt                   # 新建：铰链位置 + 切分纯函数（Step 1）
│   └── presentation/
│       ├── feature/home/
│       │   ├── HomeTwoPane.kt                # 修改：按 twoPaneSplit 切分（Step 2）
│       │   ├── HomeScreen.kt                 # 修改：透传 bookHinge（Step 2）
│       │   └── HomeRoute.kt                  # 修改：透传 bookHinge（Step 2）
│       └── navigation/EchoPodNavHost.kt      # 修改：读取书本模式铰链（Step 2）
├── test/java/com/echopod/core/adaptive/
│   └── TwoPaneSplitTest.kt                   # 新建：4 个（Step 1）
└── androidTest/java/com/echopod/presentation/
    ├── feature/home/HomeAdaptiveTest.kt      # 新建：折叠连续性 + 书本模式（Step 3）
    └── shell/EchoPodAppTest.kt               # 修改：折叠 / 展开保留 Tab 与播放状态（Step 3）
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `TwoPaneSplit.kt` | `app/src/main/java/com/echopod/core/adaptive/TwoPaneSplit.kt` | `com.echopod.core.adaptive` | 新建 | Step 1 |
| `TwoPaneSplitTest.kt` | `app/src/test/java/com/echopod/core/adaptive/TwoPaneSplitTest.kt` | `com.echopod.core.adaptive` | 新建 | Step 1 |
| `HomeTwoPane.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeTwoPane.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 2 |
| `HomeScreen.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeScreen.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 2 |
| `HomeRoute.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeRoute.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 2 |
| `EchoPodNavHost.kt` | `app/src/main/java/com/echopod/presentation/navigation/EchoPodNavHost.kt` | `com.echopod.presentation.navigation` | 修改 | Step 2 |
| `HomeAdaptiveTest.kt` | `app/src/androidTest/java/com/echopod/presentation/feature/home/HomeAdaptiveTest.kt` | `com.echopod.presentation.feature.home` | 新建 | Step 3 |
| `EchoPodAppTest.kt` | `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt` | `com.echopod.presentation.shell` | 修改 | Step 3 |

**为什么这样放：** `core/adaptive` 是"窗口尺寸类别与折叠屏姿态"的家（AGENTS.md §2），`NavigationLayout.kt` 已经在这里。订阅页（第 3 周）的 `ListDetailPaneScaffold` 也会遇到铰链对齐，可以复用 `twoPaneSplit` 的规则。

---

## Step 0：开工前

1. 周四的改动全部提交（[week-02-home-thursday.md](week-02-home-thursday.md) 提交 1–6，含页头固定），`testDebugUnitTest` 45 个、`connectedDebugAndroidTest` 43 个通过。
3. 周四 Step 9 的人工检查（840×704dp 对照、深色、页头固定）如果还没做，放到本日 Step 4–5 一起做。
2. 确认依赖：`HingeInfo` / `Posture.hingeList` 来自已有的 `androidx.compose.material3.adaptive:adaptive`（`libs.versions.toml` 里 `adaptive = "1.1.0"`），不加新库。

---

## Step 1：切分规则（纯函数）

> **文件**：新建 `app/src/main/java/com/echopod/core/adaptive/TwoPaneSplit.kt`，`package com.echopod.core.adaptive`

```kotlin
package com.echopod.core.adaptive

import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember

/**
 * 竖向铰链在窗口中的水平范围（px，窗口坐标）。
 * 铰链不占宽度的设备（大多数折叠屏）[left] == [right]。
 */
@Immutable
data class VerticalHinge(val left: Float, val right: Float)

/** 双栏的切分结果（px）：左栏宽 [listWidth]，两栏之间空出 [gap]（铰链宽度），右栏占剩下的宽度。 */
data class PaneSplit(val listWidth: Float, val gap: Float)

/**
 * 计算双栏切分。
 *
 * 有书本模式铰链 [hinge]，并且按铰链切分后两栏都不窄于 [minPaneWidth] 时：左栏右边缘对齐铰链左边缘，
 * 右栏从铰链右边缘开始（AGENTS.md §4：书本模式分隔线与铰链对齐）。
 * 否则（没有铰链、铰链不在容器里、某一栏太窄）按 [defaultFraction] 切分。
 *
 * 纯函数，坐标都是 px，可以直接在 JVM 单测中验证。
 *
 * @param containerLeft 双栏容器左边缘在窗口中的 x。
 * @param containerWidth 双栏容器宽度。
 */
fun twoPaneSplit(
    containerLeft: Float,
    containerWidth: Float,
    hinge: VerticalHinge?,
    defaultFraction: Float,
    minPaneWidth: Float,
): PaneSplit {
    if (hinge != null) {
        val listWidth = hinge.left - containerLeft
        val gap = hinge.right - hinge.left
        val detailWidth = containerWidth - listWidth - gap
        if (listWidth >= minPaneWidth && detailWidth >= minPaneWidth) return PaneSplit(listWidth, gap)
    }
    return PaneSplit(containerWidth * defaultFraction, 0f)
}

/**
 * 书本模式（竖向铰链、半开）时的铰链位置；平放展开、合上、没有铰链时为 null。
 *
 * 和 [rememberNavigationLayout] 一样只在外壳 / 导航层读取，再作为参数传给页面。
 */
@Composable
fun rememberBookModeHinge(): VerticalHinge? {
    val posture = currentWindowAdaptiveInfo().windowPosture
    return remember(posture) {
        posture.hingeList
            .firstOrNull { it.isVertical && !it.isFlat }
            ?.bounds
            ?.let { VerticalHinge(left = it.left, right = it.right) }
    }
}
```

**说明：**

- **`rememberBookModeHinge` 的判断**：`isVertical`（铰链竖着，两栏左右排）且 `!isFlat`（半开）。平放展开时 `isFlat == true`，返回 null，走默认比例。
- **`remember(posture)`**：`Posture` 是不可变值，姿态变化时 `currentWindowAdaptiveInfo()` 给出新对象，结果跟着重算。
- 这个文件引用了 `androidx.compose.material3.adaptive`，所以放在 `core/adaptive`（UI 层的工具包），**不是** `domain`。`twoPaneSplit` 本身只用 `Float`，JVM 单测不需要 Android。

### 单测

> **文件**：新建 `app/src/test/java/com/echopod/core/adaptive/TwoPaneSplitTest.kt`，`package com.echopod.core.adaptive`

```kotlin
package com.echopod.core.adaptive

import org.junit.Assert.assertEquals
import org.junit.Test

/** 以 840dp 窗口、密度 1（1dp = 1px）为例：Rail 80，纸面从 x = 80 开始、宽 752。 */
class TwoPaneSplitTest {

    private val fraction = 392f / 752f

    private fun split(hinge: VerticalHinge?) =
        twoPaneSplit(containerLeft = 80f, containerWidth = 752f, hinge = hinge, defaultFraction = fraction, minPaneWidth = 280f)

    @Test
    fun noHinge_usesDesignFraction() {
        assertEquals(PaneSplit(listWidth = 392f, gap = 0f), split(null))
    }

    @Test
    fun hingeInWindowCenter_listEndsAtHinge() {
        // 窗口中线 x = 420：左栏 420 − 80 = 340，右栏 752 − 340 = 412
        assertEquals(PaneSplit(listWidth = 340f, gap = 0f), split(VerticalHinge(420f, 420f)))
    }

    @Test
    fun hingeWithWidth_leavesGap() {
        assertEquals(PaneSplit(listWidth = 330f, gap = 20f), split(VerticalHinge(410f, 430f)))
    }

    @Test
    fun hingeTooCloseToEdge_fallsBackToFraction() {
        // 左栏只剩 120，比最小栏宽 280 窄：不跟铰链，按默认比例
        assertEquals(PaneSplit(listWidth = 392f, gap = 0f), split(VerticalHinge(200f, 200f)))
    }
}
```

```sh
./gradlew :app:testDebugUnitTest --tests "com.echopod.core.adaptive.TwoPaneSplitTest"
```

---

## Step 2：首页按铰链切分

### 2.1 `HomeTwoPane`

> **文件**：修改 `app/src/main/java/com/echopod/presentation/feature/home/HomeTwoPane.kt`，`package com.echopod.presentation.feature.home`

改了什么（对照周四的版本）：

| 位置 | 改动 |
|---|---|
| 常量 | `ListPaneWeight` / `DetailPaneWeight` 换成 `ListPaneFraction = 392f / 752f`；新增 `MinPaneWidth = 280.dp`；其余（`ListPaneHorizontal` / `ListPaneTop` / `ListPaneBottom` 等）不变 |
| `HomeTwoPane` 签名 | 末尾加 `bookHinge: VerticalHinge? = null`；KDoc 补一段切分说明 |
| `HomeTwoPane` 函数体 | 外层改成 `BoxWithConstraints`：`onGloballyPositioned` 记下容器在窗口中的 x，`constraints.maxWidth` 是容器宽度，交给 `twoPaneSplit`；左栏 `width(listWidth)`，有铰链宽度时中间加 `Spacer`，右栏 `weight(1f)` |
| import | 新增 `BoxWithConstraints`、`Spacer`、`width`、`getValue` / `setValue` / `mutableFloatStateOf` / `remember`、`onGloballyPositioned`、`positionInWindow`、`LocalDensity`、`VerticalHinge`、`twoPaneSplit` |
| `HomeListPane`、`LatestEpisodesPane` | 不改：左栏仍是 `Scaffold`（标题 + 搜索框固定在 `topBar`），只是宽度从 `weight` 改成调用方给的 `width` |

完整文件：

```kotlin
package com.echopod.presentation.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.adaptive.VerticalHinge
import com.echopod.core.adaptive.twoPaneSplit
import com.echopod.core.designsystem.component.ContinueListeningWideCard
import com.echopod.core.designsystem.component.EpisodeListItem
import com.echopod.core.designsystem.component.EpisodePlayButton
import com.echopod.core.designsystem.component.SectionHeader
import com.echopod.core.designsystem.component.WideCardSize
import com.echopod.core.designsystem.theme.EchoPodTheme

/** UI 测试定位 Expanded 右栏（最新更新）用的标签。左栏沿用 [HomeListTag]。 */
internal const val HomeLatestPaneTag = "home_latest_pane"

// 数值取自 FoldHomeLandscape.dc.html（840×704 窗口：Rail 80 + 纸面 752 = 左栏 392 + 右栏 360）
private const val ListPaneFraction = 392f / 752f
private val MinPaneWidth = 280.dp           // 跟随铰链时，任何一栏都不窄于它
private val ListPaneHorizontal = 16.dp
private val ListPaneTop = 18.dp
private val ListPaneBottom = 16.dp
private val ListPaneGap = 16.dp            // 左栏各块之间
private val ListSectionHeaderGap = 10.dp   // 区块标题与内容之间
private val DetailPaneHorizontal = 20.dp
private val DetailPaneTop = 20.dp
private val PaneMiniPlayerMargin = 12.dp
private const val ExpandedSubscriptionColumns = 4
private const val ExpandedSubscriptionRows = 2

/**
 * Expanded 首页：左栏（固定的页头与整宽搜索框，下面滚动的继续收听、我的订阅 4 × 2）+ 右栏详情栏（最新更新 + 迷你播放器）。
 *
 * 外壳的"纸面"已经避开系统栏并裁好圆角，这里不再加 inset 留白。
 * 左栏是页面底色（纸面的 `background`），右栏是 `card` 底，中间 1dp `outline` 分隔线。
 * 两栏各自滚动；[listState]、[paneState] 由 [HomeScreen] 在分支之前创建。
 *
 * 默认按设计稿 392 : 360 切分；书本模式（[bookHinge] 不为 null）时左栏右边缘对齐铰链，见 [twoPaneSplit]。
 * 铰链是窗口坐标，所以要先知道双栏容器在窗口中的 x（`onGloballyPositioned`）。
 */
@Composable
internal fun HomeTwoPane(
    state: HomeUiState,
    listState: LazyListState,
    paneState: LazyListState,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
    paneBottomPadding: Dp = 0.dp,
    paneMiniPlayer: (@Composable (Modifier) -> Unit)? = null,
    bookHinge: VerticalHinge? = null,
) {
    var containerLeft by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { containerLeft = it.positionInWindow().x },
    ) {
        val density = LocalDensity.current
        val split = twoPaneSplit(
            containerLeft = containerLeft,
            containerWidth = constraints.maxWidth.toFloat(),
            hinge = bookHinge,
            defaultFraction = ListPaneFraction,
            minPaneWidth = with(density) { MinPaneWidth.toPx() },
        )
        Row(Modifier.fillMaxSize()) {
            HomeListPane(
                state = state,
                listState = listState,
                onEvent = onEvent,
                modifier = Modifier
                    .width(with(density) { split.listWidth.toDp() })
                    .fillMaxHeight(),
            )
            if (split.gap > 0f) {
                Spacer(Modifier.width(with(density) { split.gap.toDp() }))
            }
            LatestEpisodesPane(
                state = state,
                paneState = paneState,
                onEvent = onEvent,
                bottomPadding = paneBottomPadding,
                miniPlayer = paneMiniPlayer,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
    }
}

/**
 * 左栏。标题和整宽搜索框是 Scaffold 的 topBar，固定在顶部；下面的区块在 `LazyColumn` 里滚动。
 * 没有订阅时，搜索框下面只显示导入引导。
 */
@Composable
private fun HomeListPane(
    state: HomeUiState,
    listState: LazyListState,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            Column(
                modifier = Modifier.padding(start = ListPaneHorizontal, top = ListPaneTop, end = ListPaneHorizontal),
                verticalArrangement = Arrangement.spacedBy(ListPaneGap),
            ) {
                HomeTitle(state)
                HomeSearchBar(
                    onClick = { onEvent(HomeEvent.SearchClicked) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        // 底色由外壳的"纸面"提供；纸面已经避开系统栏，这里不再加 insets
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .testTag(HomeListTag),
            // 上边距 = 搜索框与第一个区块的间距
            contentPadding = PaddingValues(
                start = ListPaneHorizontal,
                top = ListPaneGap,
                end = ListPaneHorizontal,
                bottom = ListPaneBottom,
            ),
            verticalArrangement = Arrangement.spacedBy(ListPaneGap),
        ) {
            if (state.isEmpty) {
                item(key = "empty") {
                    HomeEmptyState(onImportClick = { onEvent(HomeEvent.ImportClicked) })
                }
            }
            state.continueListening?.let { item ->
                item(key = "continue") {
                    Column(verticalArrangement = Arrangement.spacedBy(ListSectionHeaderGap)) {
                        SectionHeader(title = stringResource(R.string.home_section_continue))
                        ContinueListeningWideCard(
                            state = item.toCardState(shortRemaining = true),
                            onOpen = { onEvent(HomeEvent.ContinueListeningClicked(item.episodeId)) },
                            onTogglePlay = { onEvent(HomeEvent.TogglePlayClicked(item.episodeId)) },
                            size = WideCardSize.Dense,
                        )
                    }
                }
            }
            if (state.subscriptions.isNotEmpty()) {
                item(key = "subscriptions") {
                    Column(verticalArrangement = Arrangement.spacedBy(ListSectionHeaderGap)) {
                        SectionHeader(
                            title = stringResource(R.string.home_section_subscriptions),
                            actionLabel = stringResource(R.string.home_section_subscriptions_all, state.subscriptions.size),
                            onAction = { onEvent(HomeEvent.AllSubscriptionsClicked) },
                        )
                        SubscriptionGrid(
                            subscriptions = state.subscriptions,
                            columns = ExpandedSubscriptionColumns,
                            rows = ExpandedSubscriptionRows,
                            onPodcastClick = { onEvent(HomeEvent.PodcastClicked(it)) },
                            columnGap = 10.dp,
                            rowGap = 12.dp,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 右栏：最新更新（标题右侧"3 集未听"）+ 单集列表（新单集圆点、描边播放键、行间分隔线）；
 * 底部 [miniPlayer] 悬浮在列表上，列表底部留出 [bottomPadding]。
 */
@Composable
private fun LatestEpisodesPane(
    state: HomeUiState,
    paneState: LazyListState,
    onEvent: (HomeEvent) -> Unit,
    bottomPadding: Dp,
    miniPlayer: (@Composable (Modifier) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    Box(
        modifier
            .background(colors.card)
            .drawBehind {
                val x = 0.5.dp.toPx()
                drawLine(colors.outline, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
            },
    ) {
        LazyColumn(
            state = paneState,
            modifier = Modifier
                .fillMaxSize()
                .testTag(HomeLatestPaneTag),
            contentPadding = PaddingValues(
                start = DetailPaneHorizontal,
                top = DetailPaneTop,
                end = DetailPaneHorizontal,
                bottom = PaneMiniPlayerMargin + bottomPadding,
            ),
        ) {
            if (state.latestEpisodes.isNotEmpty()) {
                item(key = "latest-header") {
                    SectionHeader(
                        title = stringResource(R.string.home_section_latest),
                        hint = state.newEpisodeCount.takeIf { it > 0 }
                            ?.let { stringResource(R.string.home_new_episode_count, it) },
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
            }
            items(state.latestEpisodes, key = { it.episodeId }) { episode ->
                Column {
                    EpisodeListItem(
                        state = episode.toItemState(showNewDot = true),
                        onClick = { onEvent(HomeEvent.EpisodeClicked(episode.episodeId)) },
                        modifier = Modifier.padding(vertical = 4.dp),
                        trailing = {
                            EpisodePlayButton(onClick = { onEvent(HomeEvent.PlayEpisodeClicked(episode.episodeId)) })
                        },
                    )
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(colors.divider),
                    )
                }
            }
        }
        miniPlayer?.invoke(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(PaneMiniPlayerMargin),
        )
    }
}
```

**说明：**

- **`containerLeft` 第一帧是 0**：`onGloballyPositioned` 在布局之后才回调，下一帧才按真实位置切分。没有铰链时用不到它；书本模式下只会在进入那一刻闪一帧，可以接受。
- **右栏用 `weight(1f)`**：左栏宽度和间隙算出来以后，右栏占剩下的宽度，不会因为 px → dp 取整差 1px 而留缝。

### 2.2 `HomeScreen`、`HomeRoute`

> **文件**：修改 `app/src/main/java/com/echopod/presentation/feature/home/HomeScreen.kt`，`package com.echopod.presentation.feature.home`

```kotlin
// 1) import
import com.echopod.core.adaptive.VerticalHinge

// 2) KDoc，在 @param paneMiniPlayer 的说明后面
 * @param bookHinge 书本模式的铰链位置（外壳读取后传入）；只影响 Expanded 双栏的分隔线。

// 3) 参数末尾
    bookHinge: VerticalHinge? = null,

// 4) Expanded 分支传给 HomeTwoPane
            paneMiniPlayer = paneMiniPlayer,
            bookHinge = bookHinge,
```

> **文件**：修改 `app/src/main/java/com/echopod/presentation/feature/home/HomeRoute.kt`，`package com.echopod.presentation.feature.home`

```kotlin
// 1) import
import com.echopod.core.adaptive.VerticalHinge

// 2) KDoc，在 @param paneMiniPlayer 后面
 * @param bookHinge 书本模式的铰链位置，见 [HomeScreen]。

// 3) 参数末尾
    bookHinge: VerticalHinge? = null,

// 4) 传给 HomeScreen
        paneMiniPlayer = paneMiniPlayer,
        bookHinge = bookHinge,
```

### 2.3 `EchoPodNavHost`

> **文件**：修改 `app/src/main/java/com/echopod/presentation/navigation/EchoPodNavHost.kt`，`package com.echopod.presentation.navigation`

```kotlin
// 1) import
import com.echopod.core.adaptive.rememberBookModeHinge

// 2) KDoc 那句改成
 * 页面不自己读窗口尺寸：左右边距、迷你播放器留白、首页排版（[NavigationLayout]）、书本模式铰链都由这里算好再传入。

// 3) val layout = appState.navigationLayout 下面
    // 书本模式铰链：和导航形态一样在这里读，页面只接收结果
    val bookHinge = rememberBookModeHinge()

// 4) composable<HomeRoute> 里，paneMiniPlayer 后面
                bookHinge = bookHinge,
```

```sh
./gradlew :app:assembleDebug
```

---

## Step 3：连续性 UI 测试

### 3.1 `HomeAdaptiveTest`

> **文件**：新建 `app/src/androidTest/java/com/echopod/presentation/feature/home/HomeAdaptiveTest.kt`，`package com.echopod.presentation.feature.home`

```kotlin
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
```

**说明：**

- **`layoutSwitch_compactToMedium_keepsScrollPosition`**：滚到第 5 集后在 Compact ↔ Medium 之间来回切，"继续收听"标题一直不出现，说明没有跳回顶部。页头固定在 `topBar`，"EchoPod"始终可见，所以用列表里第一个区块的标题来判断。只断言"没回顶部"，不断言停在哪一集：Compact 的 item 是单集，Medium 的 item 是"两集一行"，key 不完全对应（周三文档 Step 4 说明），停的位置会差一两行。
- **`expanded_bookMode_dividerFollowsHinge`**：先量出 HomeScreen 外层在窗口中的位置和宽度，再把铰链放在 60% 处，断言左栏占双栏宽度的 60%；去掉铰链后回到 392 : 752。比较的是比例，不受 `ForcedSize` 缩放密度的影响。
- **用 `waitForIdle()` / `runOnIdle`**：改 `mutableStateOf` 后要等重组完成再断言。

### 3.2 `EchoPodAppTest`

> **文件**：修改 `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt`，`package com.echopod.presentation.shell`

import 新增 3 行：

```kotlin
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
```

在 `medium_usesRailFab_andShowsSkipButtons` 前面加：

```kotlin
    @Test
    fun layoutSwitch_keepsTabAndPlaybackState() {
        val viewModel = createViewModel()
        var layout by mutableStateOf(NavigationLayout.BottomBar)
        rule.setContent { TestApp(viewModel, layout) }

        // Compact：在悬浮迷你播放器上暂停
        rule.onNodeWithContentDescription(str(R.string.player_pause)).performClick()

        // 展开到 Expanded：迷你播放器换到首页右栏，仍是暂停状态（右栏单集也有"播放"键，这里只确认没有"暂停"）；首页 Tab 仍选中
        layout = NavigationLayout.ExpandedRail
        rule.onNodeWithContentDescription(str(R.string.player_pause)).assertDoesNotExist()
        rule.onNavItem(home).assertIsSelected()

        // 竖持（Medium）：悬浮迷你播放器仍是暂停状态（Medium 只有它一个"播放"键）
        layout = NavigationLayout.MediumRail
        rule.onNodeWithContentDescription(str(R.string.player_play)).assertIsDisplayed()
        rule.onNavItem(home).assertIsSelected()
    }
```

`TestApp` 里 `rememberEchoPodAppState(navigationLayout = layout)` 会随 `layout` 重建 `EchoPodAppState`，但 `navController` 和 `MainShellViewModel` 不变，所以 Tab 和播放状态都保留，这正是真机折叠 / 展开时的情况。

```sh
./gradlew :app:testDebugUnitTest
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
```

预期：JVM 单测 **49** 个、UI 测试 **46** 个全部通过（周四 43 + `HomeAdaptiveTest` 2 + `EchoPodAppTest` 1）。

---

## Step 4：模拟器上的折叠检查

UI 测试覆盖了参数切换；真机 / 模拟器上再走一遍真实的窗口变化。下面的命令都在 `emulator-5554`（`Pixel_10_Pro_Fold`）上执行，带图形界面启动模拟器（不要加 `-no-window`）。

| # | 操作 | 预期 |
|---|---|---|
| 1 | 首页往下滚到"最新更新"，模拟器工具栏点"折叠 / 展开"（或 `adb -s emulator-5554 emu fold` / `adb -s emulator-5554 emu unfold`） | 外屏 Compact ↔ 内屏 Medium / Expanded 切换；不跳回顶部，迷你播放器继续播放 |
| 2 | 展开状态旋转模拟器 | 竖持 Medium ↔ 横持 Expanded；左栏滚动位置保留 |
| 3 | 在 Expanded 首页右栏迷你播放器上暂停，再折叠 | Compact 悬浮迷你播放器也是暂停状态 |
| 4 | 切到订阅 Tab 再折叠 / 展开 | 仍在订阅 Tab |
| 5 | 模拟器 Extended controls → Virtual sensors → 把铰链角度调到 90° 左右（书本模式），首页横持 | 双栏分隔线落在铰链处；调回 180° 后回到 392 : 360 |
| 6 | 分屏：首页和另一个应用各占一半 | 窗口 < 600dp → Compact；拖动分隔条时排版跟着变，不崩溃 |

第 5 项如果模拟器版本不支持调铰链角度，以 Step 3 的 `expanded_bookMode_dividerFollowsHinge` 为准，在验收清单里注明"书本模式只在测试中验证"。

---

## Step 5：三种宽度 × 浅 / 深色对照

用 `wm size` / `wm density` 把模拟器窗口调成设计稿尺寸，`cmd uimode night yes|no` 切深浅色，逐张对照：

| 宽度 | 窗口（dp） | `wm size`（密度 420） | 浅色设计稿 | 深色设计稿 | 浅色截图 |
|---|---|---|---|---|---|
| Compact | 411×923 | `1080x2424` | [01-首页.png](../../EchoPod-设计稿/PNG/01-手机/01-首页.png) | [14-首页-深色.png](../../EchoPod-设计稿/PNG/01-手机/14-首页-深色.png) | [周二截图](../assets/week-02-home-tuesday-compact.png) |
| Medium | 704×840 | `1848x2205` | [02-展开-竖向首页（Medium）.png](../../EchoPod-设计稿/PNG/02-折叠屏/02-展开-竖向首页（Medium）.png) | [13-展开-竖向首页-深色.png](../../EchoPod-设计稿/PNG/02-折叠屏/13-展开-竖向首页-深色.png) | [周三截图](../assets/week-02-home-wednesday-medium.png) |
| Expanded | 840×704 | `2205x1848` | [03-首页-横向.png](../../EchoPod-设计稿/PNG/02-折叠屏/03-首页-横向.png) | [25-首页-深色-横向.png](../../EchoPod-设计稿/PNG/02-折叠屏/25-首页-深色-横向.png) | [周四截图](../assets/week-02-home-thursday-expanded.png) |

```sh
adb -s emulator-5554 shell wm density 420
adb -s emulator-5554 shell wm size 1848x2205
adb -s emulator-5554 shell cmd uimode night yes
```

看完恢复：

```sh
adb -s emulator-5554 shell wm size reset && adb -s emulator-5554 shell wm density reset && adb -s emulator-5554 shell cmd uimode night no
```

试写时的深色截图：

| Compact | Medium | Expanded |
|---|---|---|
| ![Compact 深色](../assets/week-02-home-friday-compact-dark.png) | ![Medium 深色](../assets/week-02-home-friday-medium-dark.png) | ![Expanded 深色](../assets/week-02-home-friday-expanded-dark.png) |

### 试写时对照出的差异

| # | 差异 | 结论 |
|---|---|---|
| 1 | 封面颜色和首字：设计稿每个节目手选了颜色和代表字（"码""城"），实现按标题哈希选配色、取第一个字（"代""城"）；首页显示的前 8 个节目里有 5 个是米色系 | **接受**。第 1 周周三的设计决定；第 3 周接入 Coil 后显示真实封面，占位封面只在没有图时出现。如果想让占位封面更分散，可以改 `PodcastCover` 的哈希（改 designsystem，单独提交） |
| 2 | 日期显示运行当天，"2 小时前"等相对时间按样本数据算 | **接受**。样本时间相对"现在"生成，任何一天打开都和设计稿的相对关系一致 |
| 3 | 最新更新顺序：设计稿"东京下町散步指南"（昨天）排在"第 88 期"（昨天）前面，实现按发布时间排，第 88 期更新（晚 3 小时）在前 | **接受**，实现是对的；设计稿两条都写"昨天"，看不出先后 |
| 4 | Expanded 左栏字号比设计稿大 1–2sp | **接受**，周四设计决定第 12 条 |
| 5 | 深色模式下黑底封面（"慢半拍""代码之外"）和背景几乎融在一起 | **接受**，深色设计稿里"代码之外"同样如此；真实封面一般不是纯黑 |
| 6 | Compact 深色：继续收听标题设计稿折成两行，实现一行 | **接受**，屏幕宽度不同（设计稿 390dp，模拟器 411dp） |
| 7 | 首页往下滚时，内容直接滑到透明状态栏下面，时间和图标压在封面上（12/07 周二人工验收发现） | **已解决**（12/07 周四）。页头连同状态栏留白一起固定在 `Scaffold` 的 `topBar`，列表在页头下沿裁切，不会再滑到状态栏下面（周四设计决定第 15 条）。对照时确认一下即可 |
| 8 | 空状态说明文字在 Compact 下折行后，最后一行只剩"来。"一个字（12/07 周二人工验收发现） | **待周五定**。设计稿没有画空状态，只能参照 [01-设计语言-QuietPaper.png](../../EchoPod-设计稿/PNG/00-设计语言/01-设计语言-QuietPaper.png) 的排版规范。可以调整文案长度，或给 `Text` 加 `LineBreak.Paragraph` 让折行更均衡 |

对照时如果发现**新的**差异，按下面分三类：
- 颜色用错令牌、间距和 `*.dc.html` 不一致：当天改，放进缓冲时间；
- 设计稿自身前后不一致：在上表记一条，选一个说得通的；
- 需要新组件或新数据：记到对应阶段，不在 M1 里做。

---

## Step 6：M1 首页验收

路线图 [development-roadmap.md](../development-roadmap.md) 的 M1 验收标准："首页三种断点与设计稿一致：我的订阅、继续收听、最新更新（Fake 数据），无订阅时引导导入"。逐条打勾：

**功能**

- [ ] 首页三块内容：继续收听、我的订阅（有更新圆点、"全部 12 ›"）、最新更新（相对时间、时长 / 剩余、已听完变灰）。
- [ ] 无订阅时显示导入引导，加载中不闪空状态（"Home · Empty"预览 + `HomeScreenTest`）。
- [ ] 页头：Compact 搜索按钮 + "导入"；Medium 搜索框；Expanded 左栏整宽搜索框；搜索都切到发现 Tab。
- [ ] 页头固定在顶部，不随列表滚动；冷启动时列表从顶部开始（`loadingThenLoaded_startsAtTop`）。
- [ ] "全部 12 ›"切到订阅 Tab；"导入"和 Rail 的 + 都打开导入对话框。

**自适应**

- [ ] Compact：底部导航 + 订阅横滑 + 单列列表 + 悬浮迷你播放器（64dp）。
- [ ] Medium：Rail + 订阅 5 列 + 最新更新两列卡片 + 悬浮迷你播放器（68dp，快退 / 快进）。
- [ ] Expanded：Rail + 双栏（订阅 4 × 2、右栏单集列表带新单集圆点）+ 右栏底部迷你播放器。
- [ ] 书本模式分隔线对齐铰链（Step 4 第 5 项，或测试 `expanded_bookMode_dividerFollowsHinge`）。

**连续性**（AGENTS.md §4）

- [ ] 折叠 / 展开 / 旋转：不跳回顶部、播放不中断、Tab 不变（Step 4 第 1–4 项）。
- [ ] `AndroidManifest.xml` 没有锁屏幕方向。

**视觉**

- [ ] 三种宽度 × 浅 / 深色对照完成，差异都在 Step 5 的表里有结论。
- [ ] 所有颜色来自 `EchoPodTheme.colors`：

  ```sh
  grep -rn "MaterialTheme.colorScheme\|Color(0x" app/src/main/java --include='*.kt' | grep -v "theme/Color.kt"
  ```

  预期只有 `EchoPodNavigationBar.kt` 里一行注释（"不使用 MaterialTheme.colorScheme"），没有代码行。

- [ ] 触控目标 ≥ 48dp：`HomeScreenTest` 里的搜索按钮、搜索框、播放键断言都通过。

**工程**

- [ ] `./gradlew :app:assembleDebug`、`:app:testDebugUnitTest`（49）、`:app:connectedDebugAndroidTest`（46）全部通过。
- [ ] `./gradlew :app:lintDebug` 没有新增 error。
- [ ] 第 2 周的提交都在 `home` 分支上；是否合入 `main` 按你的习惯。

全部打勾后：

1. 在 [development-roadmap.md](../development-roadmap.md) 里把 M1 标为 ✅，写上完成日期。
2. 在 [development-schedule.md](../development-schedule.md) 第 2 周后面记一行实际用时（是否用了缓冲、用在哪）。
3. 可选：打标签 `git tag m1-home`，以后对比"Fake 数据首页"时有个固定点。

---

## 提交顺序一览

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `feat(adaptive): add two-pane split aligned with book-mode hinge` | `TwoPaneSplit.kt`、`TwoPaneSplitTest.kt` | 单测 49 个通过 |
| 2 | `feat(home): align expanded panes with hinge in book mode` | `HomeTwoPane.kt`、`HomeScreen.kt`、`HomeRoute.kt`、`EchoPodNavHost.kt` | `assembleDebug`；平放时外观和周四一致 |
| 3 | `test(home): cover fold continuity and book mode` | `HomeAdaptiveTest.kt`、`EchoPodAppTest.kt` | UI 测试 46 个通过 |
| 4 | `docs: mark M1 home milestone` | `development-roadmap.md`、`development-schedule.md` | Step 6 清单全部打勾后再提交 |

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| 模拟器调不了铰链角度，书本模式只能靠测试 | 测试覆盖切分规则（JVM 4 个）和接线（UI 1 个）；第 9 周周三 Pixel Fold 模拟器全流程回归时再看一次 |
| `onGloballyPositioned` 让书本模式切换时闪一帧 | 只在姿态变化那一刻发生；如果肉眼可见，改用 `Modifier.layout { }` 在测量阶段拿位置（需要自定义布局，M1 不做） |
| 订阅页做双栏时又要写一遍铰链对齐 | `twoPaneSplit` 在 `core/adaptive`，订阅页直接用；如果订阅页用 `ListDetailPaneScaffold`，它自带铰链处理，届时按它的方式 |
| 对照中发现的差异半天改不完 | 按 Step 5 的三类分流；只有"令牌 / 间距错误"必须在 M1 前改完，其余记到后续阶段 |

---

## 下一步（本文档之外）

按 [development-schedule.md](../development-schedule.md) **第 3 周 · 导入 → M2 能订阅**。周一是阶段 2 后半：Room 实体、DAO、`exportSchema`（上午先验证 Room / KSP / OkHttp 与 `compileSdk 35` 兼容）。文档名按当天阶段取，例如 `week-03-data-monday.md`。

周三"首页从 Fake 换成真实仓库"只改 DI 绑定，本周的首页 UI 和测试都不用动。
