# EchoPod 编码步骤：第 4 周周四 · 订阅页 Expanded 双栏 —— `ListDetailPaneScaffold`、`PodcastListItem` 与折叠连续性

> 架构：Clean Architecture + MVVM ｜ 订阅页第三种形态 + 三断点连续性
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 4 周周四 · 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 5 验收（"Expanded 双栏折叠后详情变为单栏当前页"）· 整体计划 [week-04-plan.md](week-04-plan.md)
>
> 前置文档：[week-04-subscriptions-wednesday.md](week-04-subscriptions-wednesday.md)（订阅页状态、Compact / Medium、§8.3 依赖版本验证）
>
> **验证情况**：2026-12-10 在临时 worktree 里接着周三的代码按本文完整试写了一遍，你的工作区没有改动。
> - `assembleDebug` 通过；`lintDebug` 0 个错误。
> - `testDebugUnitTest` 共 **120** 个通过（周三 119 + 本文 1）。
> - `connectedDebugAndroidTest` 在 `Pixel_10_Pro_Fold` 模拟器上 **98** 个通过（周三 92 + 本文 6）。
> - 模拟器上逐一走了 Step 8.2 的连续性检查，浅色 / 深色截图见 Step 8。
> - 模拟器在窗口大小来回切换后偶尔弹出"Pixel Launcher isn't responding"，是系统桌面的问题，点"Close app"即可，和 EchoPod 无关。
> - 今天顺带修了周三风险表里的问题："默认显示的第一个节目也被标记为已查看"（Step 1）。

---

## 0. 现状与目标

**已完成（周三）：** 订阅页 Compact（网格 + 页内单栏详情）、Medium（横排封面 + 卡片详情）；选中、筛选、排序在 `SubscriptionsViewModel` 的 `SavedStateHandle` 里，三种形态共用。Expanded 暂时用 Medium 布局；Expanded 下订阅页没有迷你播放器（外壳在 Expanded 不悬浮，只有首页右栏有）。

**本日要做：**

1. 修正"默认显示即标记已查看"：`PodcastDetailViewModel` 创建时不再标记，由宿主调用 `markViewed()`（Step 1）。
2. 依赖：`adaptive-layout`、`adaptive-navigation` 1.1.0（Step 2）。
3. designsystem：`PodcastListItem`（订阅列表行，带选中态）（Step 3）。
4. `DetailPaneSurface` 从首页挪到 `feature/common`；`SubscriptionsExpanded`：`ListDetailPaneScaffold` 双栏，右栏底部停靠迷你播放器（Step 4、5）。
5. 接入：`SubscriptionsScreen` 三个分支、`SubscriptionsRoute` / NavHost 传迷你播放器插槽（Step 6）。
6. 测试：JVM 1 个、设备 6 个，`expanded_miniPlayerOnlyInHomePane` 改写（Step 7）。

**不做：** 左栏 Chip 末尾的"管理分类"；右栏节目内搜索、"更多"菜单（周二已说明）；Compact 网格和 Expanded 列表之间的滚动位置换算（见设计决定 6）；书本模式的真机验证（模拟器只能验证平放，见风险）。

**完成标准：**

1. 单测 120 个、设备测试 98 个通过，lint 0 个错误。
2. Expanded 和设计稿 03 / 05 / 27 号一致（浅 / 深色）。
3. Step 8.2 的四种折叠 / 展开变化逐一通过。

### 设计决定

| # | 决定 | 原因 |
|---|---|---|
| 1 | **"已查看"改由宿主触发**：`PodcastDetailViewModel` 去掉 `init` 里的标记，加公开方法 `markViewed()`；整页详情、首页右栏总是调用，订阅页 Medium / Expanded 只在 `selectedPodcastId == 这个节目`（用户点选过）时调用 | 周三截图时发现：右栏 / 卡片默认显示第一个节目，只是切到订阅 Tab 就把它（默认排序下正是最新更新的那个）的圆点和未听数清掉了。ViewModel 不知道自己是被"点开"还是被"默认显示"，只能由宿主说 |
| 2 | 默认显示的节目**没有"新单集"圆点**；用户点它以后才出现 | 新单集 id 是标记那一刻算出来的（周二设计决定 1），不标记就没有。只为预览再写一个"算新单集但不标记"的 UseCase 不值得：列表行上已经有圆点和"N 集未听" |
| 3 | `PodcastDetailPane` 加参数 `markViewed: Boolean = true`，用 `LaunchedEffect(viewModel, markViewed)` 调用；从 false 变成 true 时（用户点了默认显示的那个）再标记 | 不用换 ViewModel 实例（key 不变，界面不闪），重复调用由 ViewModel 自己挡住 |
| 4 | **`ListDetailPaneScaffold` 的指令强制两栏**：`calculatePaneScaffoldDirective(...).copy(maxHorizontalPartitions = 2, horizontalPartitionSpacerSize = 0.dp)` | 只有 `NavigationLayout.ExpandedRail` 才走到这里，显示几栏以外壳的判断为准，和 Rail / 首页一致；不强制的话 scaffold 会按窗口自己再算一遍，UI 测试里窗口大小和传入的 layout 不一致时只显示一栏。栏间距 0：设计稿两栏紧挨，中间是右栏自带的 1dp 分隔线。`excludedBounds` 保留，书本模式下自动避开铰链 |
| 5 | navigator 只用来生成 `scaffoldValue`，**不调用 `navigateTo`**；右栏显示哪个节目只看 `paneSelectedPodcastId` | 计划："选中状态以 ViewModel 为准，navigator 只负责当前显示哪一栏"。两栏同时显示时"当前栏"没有意义；折叠到 Compact 时 Compact 读的也是 ViewModel |
| 6 | 三种形态的列表**各自保留**滚动位置（网格、横排、竖排三个状态），不互相换算 | 计划写"Compact 网格滚到底 → 展开后左栏列表位置对应"。网格一行 3 个、列表一行 1 个，换算需要"第一个可见项"同步，收益小；来回折叠时同一种形态回到原来的位置（AGENTS.md §4 的要求）已经满足。计划的这一条改为"不跳回顶部、选中项可见"——选中项高亮在左栏，用户能找到 |
| 7 | 左栏宽 300（`AnimatedPane(Modifier.preferredWidth(300.dp))`），右栏占剩下的 | FoldListDetail.dc.html。首页 Expanded 用的是 392 : 360 比例切分，订阅页按设计稿用固定宽度：列表行内容固定，右栏的单集列表越宽越好 |
| 8 | `DetailPaneSurface`（`card` 底 + 分隔线 + 底部迷你播放器）从 `HomeTwoPane.kt` 挪到 `feature/common/`，连同 `PaneMiniPlayerMargin` | 订阅页右栏和首页右栏外观完全一样（FoldListDetail.dc.html / FoldHomeLandscape.dc.html），共用一份 |
| 9 | `PodcastListItem` **不沿用** week-01 附录 A 的搜索结果行，按 FoldListDetail.dc.html 重写：封面 48、标题 14 SemiBold、副标题 12，选中 `brandContainer` 底 + `onBrandContainer` 文字；`Role.Tab` + `selectable` | 附录 A 是搜索结果（主播、元信息、订阅按钮、关键词高亮），和订阅列表行只有"封面 + 文字"相同。计划说"以附录 A 为基础、先不加高亮"，试写后发现剩下的部分也对不上，不如按设计稿重写。第 7 周搜索结果再决定是扩展它还是另写 |
| 10 | 左栏行副标题："3 集未听 · 2 小时前"；没有未听只有时间；刷新失败"刷新失败 · 显示缓存"（`warning`） | FoldListDetail.dc.html；和 Compact 网格只显示时间不同，左栏有空间 |
| 11 | 右栏换节目用 `Crossfade` 300ms | 和首页右栏一致（Quiet Paper：页面切换 300ms） |

---

## 0.1 文件位置一览

```text
app/
├── build.gradle.kts                                                    # 修改（Step 2）
├── src/main/
│   ├── java/com/echopod/
│   │   ├── core/designsystem/component/PodcastListItem.kt              # 新建（Step 3）
│   │   └── presentation/
│   │       ├── feature/podcast/PodcastDetailViewModel.kt               # 修改（Step 1）
│   │       ├── feature/podcast/PodcastDetailRoute.kt                   # 修改（Step 1）
│   │       ├── feature/common/DetailPaneSurface.kt                     # 新建：从首页挪过来（Step 4）
│   │       ├── feature/home/HomeTwoPane.kt                             # 修改（Step 4）
│   │       ├── feature/subscriptions/SubscriptionsExpanded.kt          # 新建（Step 5）
│   │       ├── feature/subscriptions/SubscriptionsScreen.kt            # 修改（Step 6）
│   │       ├── feature/subscriptions/SubscriptionsMedium.kt            # 修改（Step 6）
│   │       ├── feature/subscriptions/SubscriptionsRoute.kt             # 修改（Step 6）
│   │       └── navigation/EchoPodNavHost.kt                            # 修改（Step 6）
│   └── res/values/strings.xml                                          # 修改：1 条（Step 5）
├── src/test/java/com/echopod/presentation/feature/podcast/
│   └── PodcastDetailViewModelTest.kt                                   # 修改（Step 7）
└── src/androidTest/java/com/echopod/
    ├── core/designsystem/component/PodcastListItemTest.kt              # 新建（Step 7）
    ├── presentation/feature/subscriptions/SubscriptionsAdaptiveTest.kt # 新建（Step 7）
    ├── presentation/feature/subscriptions/SubscriptionsScreenTest.kt   # 修改（Step 7）
    └── presentation/shell/EchoPodAppTest.kt                            # 修改（Step 7）
gradle/libs.versions.toml                                               # 修改（Step 2）
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `PodcastDetailViewModel.kt` / `PodcastDetailRoute.kt` | `app/src/main/java/com/echopod/presentation/feature/podcast/` | `com.echopod.presentation.feature.podcast` | 修改 | Step 1 |
| `libs.versions.toml` | `gradle/libs.versions.toml` | — | 修改 | Step 2 |
| `build.gradle.kts` | `app/build.gradle.kts` | — | 修改 | Step 2 |
| `PodcastListItem.kt` | `app/src/main/java/com/echopod/core/designsystem/component/PodcastListItem.kt` | `com.echopod.core.designsystem.component` | 新建 | Step 3 |
| `DetailPaneSurface.kt` | `app/src/main/java/com/echopod/presentation/feature/common/DetailPaneSurface.kt` | `com.echopod.presentation.feature.common` | 新建 | Step 4 |
| `HomeTwoPane.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeTwoPane.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 4 |
| `SubscriptionsExpanded.kt` | `app/src/main/java/com/echopod/presentation/feature/subscriptions/SubscriptionsExpanded.kt` | `com.echopod.presentation.feature.subscriptions` | 新建 | Step 5 |
| `strings.xml` | `app/src/main/res/values/strings.xml` | —（资源） | 修改 | Step 5 |
| `SubscriptionsScreen.kt` / `SubscriptionsMedium.kt` / `SubscriptionsRoute.kt` | `app/src/main/java/com/echopod/presentation/feature/subscriptions/` | `com.echopod.presentation.feature.subscriptions` | 修改 | Step 6 |
| `EchoPodNavHost.kt` | `app/src/main/java/com/echopod/presentation/navigation/EchoPodNavHost.kt` | `com.echopod.presentation.navigation` | 修改 | Step 6 |
| `PodcastDetailViewModelTest.kt` | `app/src/test/java/com/echopod/presentation/feature/podcast/PodcastDetailViewModelTest.kt` | `com.echopod.presentation.feature.podcast` | 修改 | Step 7 |
| `PodcastListItemTest.kt` | `app/src/androidTest/java/com/echopod/core/designsystem/component/PodcastListItemTest.kt` | `com.echopod.core.designsystem.component` | 新建 | Step 7 |
| `SubscriptionsAdaptiveTest.kt` / `SubscriptionsScreenTest.kt` | `app/src/androidTest/java/com/echopod/presentation/feature/subscriptions/` | `com.echopod.presentation.feature.subscriptions` | 新建 / 修改 | Step 7 |
| `EchoPodAppTest.kt` | `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt` | `com.echopod.presentation.shell` | 修改 | Step 7 |

**为什么这样放：**

- **`PodcastListItem` 在 `core/designsystem/component`**：纯外观组件（参数是字符串和布尔值），不认识 `SubscriptionItem`，和 `PodcastGridItem` 放一起；文案由调用方格式化好再传入。
- **`DetailPaneSurface` 在 `feature/common`**：首页、订阅页两个 feature 共用；它只画背景和分隔线、摆放迷你播放器，但"迷你播放器停在右栏底部"是页面布局规则，不是设计系统组件，所以不进 `core/designsystem`。
- **`SubscriptionsExpanded.kt` 和 `SubscriptionsCompact.kt`、`SubscriptionsMedium.kt` 并列**：三种形态一个文件一种，`SubscriptionsScreen.kt` 只做分支。
- **"已查看"的修改在 `feature/podcast`**：规则本身（新单集怎么算）还在 domain 的 `MarkPodcastViewedUseCase` 里不变，改的只是"什么时候调用"，属于 presentation。

---

## Step 0：开工前

1. 周三的代码已合入，单测 119、设备测试 92 通过。
2. 对照设计稿：[03-展开-横向订阅双栏（Expanded）.png](../../EchoPod-设计稿/PNG/02-折叠屏/03-展开-横向订阅双栏（Expanded）.png)、[05-订阅-横向.png](../../EchoPod-设计稿/PNG/02-折叠屏/05-订阅-横向.png)、[27-订阅-深色-横向.png](../../EchoPod-设计稿/PNG/02-折叠屏/27-订阅-深色-横向.png)；间距以 `FoldListDetail.dc.html`、`FoldListDetailDark.dc.html` 为准。
3. 周三 §8.3 已确认用 `adaptive` 1.1.0。

---

## Step 1：只在用户打开节目时标记"已查看"

### 1.1 `PodcastDetailViewModel`

**文件**：`app/src/main/java/com/echopod/presentation/feature/podcast/PodcastDetailViewModel.kt`（修改）

删掉 `init` 块，换成公开方法 `markViewed()`；类 KDoc 补一句。`markViewedJob` 挡住"标记还没写完又被调用"：`newEpisodeIds` 要等 UseCase 返回才有值。

```kotlin
import kotlinx.coroutines.Job

/**
 * ……原有 KDoc……
 * 新单集 id 存起来还有一个作用：它不为 null 说明已经标记过"已查看"，进程被杀后重建不会再标记一次（那时已经算不出新单集了）。
 * 什么时候标记由宿主决定（[markViewed]），创建 ViewModel 本身不标记。
 */
// ……

    // 删掉：
    // init {
    //     if (newEpisodeIds.value == null) {
    //         viewModelScope.launch {
    //             savedStateHandle[KEY_NEW_EPISODE_IDS] = ArrayList(markPodcastViewed(podcastId))
    //         }
    //     }
    // }

    private var markViewedJob: Job? = null

    /**
     * 标记"已查看"（清首页圆点、未听数归零），由宿主在用户**真正打开**这个节目时调用：
     * 整页详情、首页 Expanded 右栏、订阅页里用户点选的节目。
     * 订阅页 Medium / Expanded 默认显示的第一个节目不调用：只是切到订阅 Tab，不应该把它的圆点清掉（第 4 周周四）。
     *
     * 重复调用无害：新单集 id 已经保存（之前标记过，包括进程重建前）或正在标记时直接返回。
     */
    fun markViewed() {
        if (newEpisodeIds.value != null || markViewedJob != null) return
        markViewedJob = viewModelScope.launch {
            savedStateHandle[KEY_NEW_EPISODE_IDS] = ArrayList(markPodcastViewed(podcastId))
        }
    }
```

### 1.2 两个宿主

**文件**：`app/src/main/java/com/echopod/presentation/feature/podcast/PodcastDetailRoute.kt`（修改）

```kotlin
@Composable
fun PodcastDetailRoute(/* 参数不变 */) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // 整页详情总是用户点进来的
    LaunchedEffect(viewModel) { viewModel.markViewed() }
    PodcastDetailContent(/* 不变 */)
}

/**
 * ……原有 KDoc……
 * @param markViewed 是否标记"已查看"。订阅页 Medium / Expanded 没有点选、只是默认显示第一个节目时传 false；
 *   之后用户点了它，参数变成 true 再标记。
 */
@Composable
fun PodcastDetailPane(
    viewModel: PodcastDetailViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    navigation: PodcastDetailNavigation = PodcastDetailNavigation.Close,
    bottomPadding: Dp = 0.dp,
    markViewed: Boolean = true,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel, markViewed) {
        if (markViewed) viewModel.markViewed()
    }
    PodcastDetailContent(/* 不变 */)
}
```

首页 Expanded 右栏用默认值 `true`，`HomeRoute` 不用改。

---

## Step 2：依赖

**文件**：`gradle/libs.versions.toml`（修改）

```toml
[versions]
adaptive = "1.1.0"            # currentWindowAdaptiveInfo()、ListDetailPaneScaffold；1.2.0 会把 Compose UI 顶到 1.9，1.3.0 要求 compileSdk 37

[libraries]
adaptive = { module = "androidx.compose.material3.adaptive:adaptive", version.ref = "adaptive" }
adaptive-layout = { module = "androidx.compose.material3.adaptive:adaptive-layout", version.ref = "adaptive" }
adaptive-navigation = { module = "androidx.compose.material3.adaptive:adaptive-navigation", version.ref = "adaptive" }
```

**文件**：`app/build.gradle.kts`（修改）

```kotlin
    implementation(libs.adaptive)
    implementation(libs.adaptive.layout)
    implementation(libs.adaptive.navigation)
```

版本的选择过程见周三 §8.3。

---

## Step 3：`PodcastListItem`

**文件**：`app/src/main/java/com/echopod/core/designsystem/component/PodcastListItem.kt`（新建）

- 未选中的底色用 `brandContainer.copy(alpha = 0f)`（透明），而不是 `Color.Transparent`：`animateColorAsState` 在两个颜色之间插值，透明的同色相过渡时不会先变灰。
- 选中用 `selectable(role = Role.Tab)`：读屏读"已选择"，UI 测试用 `assertIsSelected`。

```kotlin
package com.echopod.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme

private const val SelectAnimMillis = 200

/**
 * 节目列表行（订阅页 Expanded 左栏）：封面 48 + 标题 + 副标题，选中时 `brandContainer` 底。
 *
 * 设计稿：FoldListDetail.dc.html 的"订阅列表"。行内边距 8、圆角 16、封面与文字间距 12；
 * 标题 14 SemiBold、副标题 12；选中时文字换成 `onBrandContainer`。
 * 行高 64（48 + 8 × 2），满足 48dp 触控区。
 *
 * 和 week-01-designsystem-friday.md 附录 A 的搜索结果行不同：没有订阅按钮和关键词高亮，多了选中态。
 * 第 7 周做搜索结果时在这个组件上加 `highlight`、`trailing` 参数，或另写一个搜索专用的行。
 *
 * 封面上的更新圆点是装饰（[PodcastCover] 清空了语义），整行用 `stateDescription` 朗读"有更新"。
 *
 * @param subtitle 已格式化的"3 集未听 · 2 小时前"或"刷新失败 · 显示缓存"。
 * @param refreshFailed 副标题用 `warning` 色、封面变暗（选中时也一样）。
 */
@Composable
fun PodcastListItem(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    artworkUrl: String? = null,
    hasUpdate: Boolean = false,
    refreshFailed: Boolean = false,
) {
    val colors = EchoPodTheme.colors
    val container by animateColorAsState(
        targetValue = if (selected) colors.brandContainer else colors.brandContainer.copy(alpha = 0f),
        animationSpec = tween(SelectAnimMillis),
        label = "podcastListItemContainer",
    )
    val updateText = stringResource(R.string.podcast_has_update)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(container)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .semantics { if (hasUpdate) stateDescription = updateText }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PodcastCover(
            title = title,
            modifier = Modifier.size(48.dp),
            hasUpdate = hasUpdate,
            dimmed = refreshFailed,
            artworkUrl = artworkUrl,
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (selected) colors.onBrandContainer else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                modifier = Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.bodySmall,
                color = when {
                    refreshFailed -> colors.warning
                    selected -> colors.onBrandContainer
                    else -> colors.textSecondary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ---- 预览：与 03-展开-横向订阅双栏（Expanded）.png 左栏对比 ----

@Composable
private fun PodcastListItemPreviewContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .width(300.dp)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        PodcastListItem("代码与咖啡", "3 集未听 · 2 小时前", selected = true, onClick = {})
        PodcastListItem("夜航电台", "1 集未听 · 昨天", selected = false, onClick = {}, hasUpdate = true)
        PodcastListItem("微观宇宙", "11月20日", selected = false, onClick = {})
        PodcastListItem("写代码的猫", "刷新失败 · 显示缓存", selected = false, onClick = {}, refreshFailed = true)
    }
}

@Preview(name = "PodcastListItem · Light")
@Composable
private fun PodcastListItemLightPreview() {
    EchoPodTheme(darkTheme = false) { PodcastListItemPreviewContent() }
}

@Preview(name = "PodcastListItem · Dark")
@Composable
private fun PodcastListItemDarkPreview() {
    EchoPodTheme(darkTheme = true) { PodcastListItemPreviewContent() }
}
```

---

## Step 4：`DetailPaneSurface` 挪到 common

**文件**：`app/src/main/java/com/echopod/presentation/feature/common/DetailPaneSurface.kt`（新建）

内容就是 `HomeTwoPane.kt` 里原来的私有函数，改成 `internal`，`PaneMiniPlayerMargin` 一起搬过来。

```kotlin
package com.echopod.presentation.feature.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.echopod.core.designsystem.theme.EchoPodTheme

/** Expanded 详情栏底部迷你播放器四周的留白（FoldHomeLandscape.dc.html、FoldListDetail.dc.html 都是 12）。 */
internal val PaneMiniPlayerMargin = 12.dp

/**
 * Expanded 双栏的右栏外壳：`card` 底、左侧 1dp `outline` 分隔线，底部 [miniPlayer] 悬浮在内容上。
 * 内容要自己在底部留出迷你播放器的高度（[PaneMiniPlayerMargin] + `MiniPlayerStyle.Pane.reservedHeight`）。
 *
 * 第 2 周写在首页（`HomeTwoPane.kt` 里的私有函数），第 4 周订阅页 Expanded 也要用，挪到这里。
 */
@Composable
internal fun DetailPaneSurface(
    miniPlayer: (@Composable (Modifier) -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = EchoPodTheme.colors
    Box(
        modifier
            .background(colors.card)
            .drawBehind {
                val x = 0.5.dp.toPx()
                drawLine(
                    colors.outline,
                    Offset(x, 0f),
                    Offset(x, size.height),
                    strokeWidth = 1.dp.toPx(),
                )
            },
    ) {
        content()
        miniPlayer?.invoke(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(PaneMiniPlayerMargin),
        )
    }
}
```

**文件**：`app/src/main/java/com/echopod/presentation/feature/home/HomeTwoPane.kt`（修改）

1. 删掉私有函数 `DetailPaneSurface` 和它的 KDoc。
2. 删掉 `private val PaneMiniPlayerMargin = 12.dp`。
3. 加 import：

```kotlin
import com.echopod.presentation.feature.common.DetailPaneSurface
import com.echopod.presentation.feature.common.PaneMiniPlayerMargin
```

4. 删掉不再用到的 import：`androidx.compose.ui.draw.drawBehind`、`androidx.compose.ui.geometry.Offset`、`androidx.compose.ui.Alignment`（不删只是编译警告；删掉更干净）。

---

## Step 5：`SubscriptionsExpanded`

### 5.1 文案

**文件**：`app/src/main/res/values/strings.xml`（修改，接在周三的订阅页文案后面）

```xml
    <!-- 订阅页 Expanded 左栏（第 4 周周四）："3 集未听 · 2 小时前" -->
    <string name="subscriptions_list_subtitle">%1$d 集未听 · %2$s</string>
```

### 5.2 双栏

**文件**：`app/src/main/java/com/echopod/presentation/feature/subscriptions/SubscriptionsExpanded.kt`（新建）

- `calculatePaneScaffoldDirective`、`ListDetailPaneScaffold`、`AnimatedPane`、`rememberListDetailPaneScaffoldNavigator` 在 1.1.0 里还是 `@ExperimentalMaterial3AdaptiveApi`，整个函数 `@OptIn`。
- `PaneScaffoldDirective.copy(...)`、`Modifier.preferredWidth(...)`（在 `AnimatedPane` 的作用域里）1.1.0 都有，试写编译通过。
- 左栏不加 `statusBarsPadding`：Expanded 外壳的"纸面"已经避开了系统栏（第 2 周）。
- 右栏传给详情的底部留白 = `PaneMiniPlayerMargin` + 迷你播放器高度，和首页右栏一样；没有在播时 NavHost 传 0。

```kotlin
package com.echopod.presentation.feature.subscriptions

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.component.EchoPodPullToRefreshBox
import com.echopod.core.designsystem.component.PodcastListItem
import com.echopod.presentation.feature.common.DetailPaneSurface
import com.echopod.presentation.feature.common.NoSubscriptionsState
import com.echopod.presentation.feature.common.PaneMiniPlayerMargin
import com.echopod.presentation.feature.common.relativeTimeText

/** UI 测试定位 Expanded 左栏列表、右栏。 */
internal const val SubscriptionsListTag = "subscriptions_list"
internal const val SubscriptionsDetailPaneTag = "subscriptions_detail_pane"

// FoldListDetail.dc.html：左栏宽 300、上 18、左右 12（页头和 Chip 再缩进 4）；行间距 2
private val ListPaneWidth = 300.dp
private val ListPaneHorizontal = 12.dp
private val ListPaneTop = 18.dp
private val ListHeaderInset = 4.dp

/** 右栏换节目：和首页右栏一样淡入淡出 300ms。 */
private const val PaneSwitchMillis = 300

/**
 * Expanded：`ListDetailPaneScaffold` 双栏（03-展开-横向订阅双栏（Expanded）.png，week-04-plan §1.3 决定 8）。
 *
 * - 左栏：页头（统计 + 排序 + 刷新）、筛选、[PodcastListItem] 列表，可下拉刷新；
 * - 右栏：[DetailPaneSurface]（`card` 底 + 分隔线）里的节目详情，底部停靠 Pane 样式迷你播放器。
 *
 * 只在 Expanded 调用，所以指令里**强制两栏**（`maxHorizontalPartitions = 2`）：显示几栏由外壳的
 * `NavigationLayout` 决定，和首页、Rail 用同一个判断，不再让 scaffold 按窗口自己算一遍（UI 测试里窗口大小和
 * 传入的 layout 也可能不一致）。指令里的 `excludedBounds` 保留：书本模式下两栏自动避开铰链。
 * 栏间距设为 0：设计稿两栏紧挨着，中间是右栏自带的 1dp 分隔线。
 *
 * 右栏显示哪个节目只看 [SubscriptionsUiState.paneSelectedPodcastId]，navigator 只用来生成 scaffold 的值，不调用
 * `navigateTo`：两栏同时显示时 navigator 的"当前栏"没有意义，选中状态以 ViewModel 为准（折叠到 Compact 时也读它）。
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun SubscriptionsExpanded(
    state: SubscriptionsUiState,
    listState: LazyListState,
    onEvent: (SubscriptionsEvent) -> Unit,
    podcastPane: @Composable (podcastId: String, markViewed: Boolean, bottomPadding: Dp, modifier: Modifier) -> Unit,
    modifier: Modifier,
    paneBottomPadding: Dp,
    paneMiniPlayer: (@Composable (Modifier) -> Unit)?,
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
            AnimatedPane(Modifier.preferredWidth(ListPaneWidth)) {
                SubscriptionsListPane(state, listState, onEvent)
            }
        },
        detailPane = {
            AnimatedPane {
                DetailPaneSurface(
                    miniPlayer = paneMiniPlayer,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(SubscriptionsDetailPaneTag),
                ) {
                    Crossfade(
                        targetState = state.paneSelectedPodcastId,
                        animationSpec = tween(PaneSwitchMillis),
                        label = "subscriptionsPane",
                    ) { podcastId ->
                        if (podcastId != null) {
                            podcastPane(
                                podcastId,
                                podcastId == state.selectedPodcastId,
                                PaneMiniPlayerMargin + paneBottomPadding,
                                Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun SubscriptionsListPane(
    state: SubscriptionsUiState,
    listState: LazyListState,
    onEvent: (SubscriptionsEvent) -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(top = ListPaneTop),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SubscriptionsHeader(
            state = state,
            onEvent = onEvent,
            modifier = Modifier.padding(start = ListPaneHorizontal + ListHeaderInset, end = ListPaneHorizontal - 4.dp),
        )
        if (state.isEmpty) {
            NoSubscriptionsState(
                onImportClick = { onEvent(SubscriptionsEvent.ImportClicked) },
                modifier = Modifier.padding(horizontal = ListPaneHorizontal),
            )
            return@Column
        }
        SubscriptionFilterRow(state, onEvent, ListPaneHorizontal + ListHeaderInset)
        EchoPodPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { onEvent(SubscriptionsEvent.Refresh) },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(SubscriptionsListTag),
                // 外壳的"纸面"已经避开系统栏，这里只留和设计稿一样的底边
                contentPadding = PaddingValues(start = ListPaneHorizontal, end = ListPaneHorizontal, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(state.podcasts, key = { it.podcastId }) { item ->
                    PodcastListItem(
                        title = item.title,
                        subtitle = listSubtitle(item),
                        selected = item.podcastId == state.paneSelectedPodcastId,
                        onClick = { onEvent(SubscriptionsEvent.PodcastSelected(item.podcastId)) },
                        artworkUrl = item.artworkUrl,
                        hasUpdate = item.hasUpdate,
                        refreshFailed = item.isRefreshFailed,
                    )
                }
            }
        }
    }
}

/** "3 集未听 · 2 小时前"；没有未听时只有时间；刷新失败时"刷新失败 · 显示缓存"。 */
@Composable
private fun listSubtitle(item: SubscriptionItem): String = when {
    item.isRefreshFailed -> stringResource(R.string.subscriptions_refresh_failed)
    item.unplayedCount > 0 ->
        stringResource(R.string.subscriptions_list_subtitle, item.unplayedCount, relativeTimeText(item.lastUpdated))
    else -> relativeTimeText(item.lastUpdated)
}
```

---

## Step 6：接入

### 6.1 `SubscriptionsScreen`

**文件**：`app/src/main/java/com/echopod/presentation/feature/subscriptions/SubscriptionsScreen.kt`（修改）

1. `podcastPane` 插槽多两个参数 `markViewed`、`bottomPadding`；加 `paneMiniPlayer` 参数。
2. 分支从 `if / else` 改成 `when (layout)` 三个分支，多一个竖排列表的 `listState`。
3. KDoc 去掉"Expanded 周四再做"。

修改后的完整文件：

```kotlin
package com.echopod.presentation.feature.subscriptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.designsystem.component.FilterChipItem
import com.echopod.core.designsystem.component.FilterChipRow
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.presentation.feature.common.relativeTimeText

/** UI 测试定位：Compact 网格、Medium 横排封面。 */
internal const val SubscriptionsGridTag = "subscriptions_grid"
internal const val SubscriptionsStripTag = "subscriptions_strip"

/**
 * 订阅页（无状态）：按导航形态分成 Compact 网格、Medium 横排封面 + 内嵌详情、Expanded 双栏（周四）。
 *
 * 详情不在这里创建 ViewModel，由调用方通过两个插槽提供（和首页的 `podcastPane` 一样），
 * UI 测试可以换成简单的文本。
 *
 * @param podcastPage Compact 选中节目时的单栏详情（整页，带返回键）。
 * @param podcastPane Medium 卡片、Expanded 右栏里的详情（没有返回 / 关闭按钮）。`markViewed` 为 false 表示
 *   用户没有点选、只是默认显示列表第一个，不标记"已查看"；`bottomPadding` 是 Expanded 给迷你播放器留的高度。
 * @param bottomExtraPadding Compact / Medium：外壳悬浮迷你播放器的高度；Expanded：右栏底部 Pane 迷你播放器的高度。
 * @param paneMiniPlayer Expanded 右栏底部的迷你播放器（外壳提供，和首页同一个插槽）；没有在播时为 null。
 */
@Composable
fun SubscriptionsScreen(
    state: SubscriptionsUiState,
    layout: NavigationLayout,
    onEvent: (SubscriptionsEvent) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 16.dp,
    bottomExtraPadding: Dp = 0.dp,
    podcastPage: @Composable (podcastId: String) -> Unit = {},
    podcastPane: @Composable (podcastId: String, markViewed: Boolean, bottomPadding: Dp, modifier: Modifier) -> Unit =
        { _, _, _, _ -> },
    paneMiniPlayer: (@Composable (Modifier) -> Unit)? = null,
) {
    // 滚动状态在分支之前创建：Compact 进详情再返回、折叠 / 展开切换形态时位置不丢。
    // 三种形态各自的列表不同（网格、横排、竖排），各自一个状态；同一形态来回切换时位置还在
    val gridState = rememberLazyGridState()
    val stripState = rememberLazyListState()
    val listState = rememberLazyListState()
    when (layout) {
        NavigationLayout.BottomBar -> SubscriptionsCompact(
            state = state,
            gridState = gridState,
            onEvent = onEvent,
            podcastPage = podcastPage,
            modifier = modifier,
            horizontalPadding = horizontalPadding,
            bottomExtraPadding = bottomExtraPadding,
        )
        NavigationLayout.MediumRail -> SubscriptionsMedium(
            state = state,
            stripState = stripState,
            onEvent = onEvent,
            podcastPane = podcastPane,
            modifier = modifier,
            horizontalPadding = horizontalPadding,
            bottomExtraPadding = bottomExtraPadding,
        )
        NavigationLayout.ExpandedRail -> SubscriptionsExpanded(
            state = state,
            listState = listState,
            onEvent = onEvent,
            podcastPane = podcastPane,
            modifier = modifier,
            paneBottomPadding = bottomExtraPadding,
            paneMiniPlayer = paneMiniPlayer,
        )
    }
}

/**
 * 页头："订阅" + "12 个节目 · 7 集未听"，右侧排序、刷新两个 48dp 图标按钮（Subscriptions.dc.html）。
 * Medium 设计稿右侧是搜索 + 排序；订阅内搜索不在本周范围，换成刷新（Medium 不做下拉刷新）。
 */
@Composable
internal fun SubscriptionsHeader(
    state: SubscriptionsUiState,
    onEvent: (SubscriptionsEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.nav_subscriptions),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary,
            )
            if (!state.isLoading) {
                Text(
                    text = stringResource(R.string.subscriptions_stats, state.podcastCount, state.unplayedCount),
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            }
        }
        if (!state.isEmpty) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SortButton(sort = state.sort, onSelect = { onEvent(SubscriptionsEvent.SortSelected(it)) })
                IconButton(onClick = { onEvent(SubscriptionsEvent.Refresh) }, enabled = !state.isRefreshing) {
                    Icon(
                        painter = painterResource(R.drawable.ic_refresh),
                        contentDescription = stringResource(R.string.subscriptions_refresh),
                        tint = if (state.isRefreshing) colors.textSecondary else colors.textPrimary,
                    )
                }
            }
        }
    }
}

/**
 * 排序按钮 + 下拉菜单。菜单颜色全部从令牌传入：`card` 底、`textPrimary` 文字、选中项右侧 `brand` 对勾。
 * 菜单是否展开用 `rememberSaveable`：只是界面上的临时状态，不进 ViewModel。
 */
@Composable
private fun SortButton(sort: SubscriptionSort, onSelect: (SubscriptionSort) -> Unit) {
    val colors = EchoPodTheme.colors
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                painter = painterResource(R.drawable.ic_sort),
                contentDescription = stringResource(R.string.subscriptions_sort),
                tint = colors.textPrimary,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = colors.card,
        ) {
            SubscriptionSort.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.labelRes()), style = MaterialTheme.typography.bodyLarge) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                    trailingIcon = if (option == sort) {
                        { Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(20.dp)) }
                    } else {
                        null
                    },
                    colors = MenuDefaults.itemColors(textColor = colors.textPrimary, trailingIconColor = colors.brand),
                )
            }
        }
    }
}

private fun SubscriptionSort.labelRes(): Int = when (this) {
    SubscriptionSort.RecentlyUpdated -> R.string.subscriptions_sort_recent
    SubscriptionSort.Name -> R.string.subscriptions_sort_name
}

/** 筛选 Chip 行；行首尾留白随内容滚动（和页边距一致）。 */
@Composable
internal fun SubscriptionFilterRow(
    state: SubscriptionsUiState,
    onEvent: (SubscriptionsEvent) -> Unit,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val allLabel = stringResource(R.string.subscriptions_filter_all)
    val updatedLabel = stringResource(R.string.subscriptions_filter_updated)
    FilterChipRow(
        items = state.filters.map { chip ->
            when (val filter = chip.filter) {
                SubscriptionFilter.All -> FilterChipItem(allLabel)
                SubscriptionFilter.Updated -> FilterChipItem(updatedLabel, chip.count)
                is SubscriptionFilter.Category -> FilterChipItem(filter.name)
            }
        },
        selectedIndex = state.filters.indexOfFirst { it.filter == state.filter },
        onSelect = { onEvent(SubscriptionsEvent.FilterSelected(state.filters[it].filter)) },
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = horizontalPadding),
    )
}

/** 网格副标题：刷新失败时换成"刷新失败 · 显示缓存"。 */
@Composable
internal fun subscriptionSubtitle(item: SubscriptionItem): String =
    if (item.isRefreshFailed) {
        stringResource(R.string.subscriptions_refresh_failed)
    } else {
        relativeTimeText(item.lastUpdated)
    }
```

### 6.2 `SubscriptionsMedium`

**文件**：`app/src/main/java/com/echopod/presentation/feature/subscriptions/SubscriptionsMedium.kt`（修改两行）

```kotlin
    podcastPane: @Composable (podcastId: String, markViewed: Boolean, bottomPadding: Dp, modifier: Modifier) -> Unit,

            // 卡片里：只有用户点选过的节目才标记已查看；迷你播放器由外壳悬浮，卡片已经让开，不用再留
            if (paneId != null) podcastPane(paneId, paneId == state.selectedPodcastId, 0.dp, Modifier.fillMaxSize())
```

### 6.3 `SubscriptionsRoute`

**文件**：`app/src/main/java/com/echopod/presentation/feature/subscriptions/SubscriptionsRoute.kt`（修改）

加 `paneMiniPlayer` 参数并转给 `SubscriptionsScreen`；`podcastPane` 把两个新参数传给 `PodcastDetailPane`。修改后的完整文件：

```kotlin
package com.echopod.presentation.feature.subscriptions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.presentation.feature.podcast.PodcastDetailNavigation
import com.echopod.presentation.feature.podcast.PodcastDetailPane
import com.echopod.presentation.feature.podcast.PodcastDetailRoute
import com.echopod.presentation.feature.podcast.PodcastDetailViewModel

/**
 * 订阅页的有状态入口：收集 [SubscriptionsViewModel] 的状态，按导航形态选布局，把导入事件转给外壳。
 *
 * Compact 下选中节目时订阅页自己切到单栏详情（不开 NavHost 路由，week-04-plan §1.3 决定 9），
 * 这时通过 [onDetailVisibleChange] 让外壳隐藏底部栏；离开订阅页（切 Tab）时报告 false。
 *
 * @param podcastDetailViewModel 详情用的 ViewModel，和首页同一个工厂（参数是节目 id）。
 * @param paneMiniPlayer Expanded 右栏底部的迷你播放器，见 [SubscriptionsScreen]。
 */
@Composable
fun SubscriptionsRoute(
    viewModel: SubscriptionsViewModel,
    layout: NavigationLayout,
    onImportClick: () -> Unit,
    onDetailVisibleChange: (Boolean) -> Unit,
    podcastDetailViewModel: @Composable (String) -> PodcastDetailViewModel,
    horizontalPadding: Dp,
    bottomExtraPadding: Dp,
    modifier: Modifier = Modifier,
    paneMiniPlayer: (@Composable (Modifier) -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val detailVisible = layout == NavigationLayout.BottomBar && state.selectedPodcastId != null
    val currentOnDetailVisibleChange by rememberUpdatedState(onDetailVisibleChange)
    LaunchedEffect(detailVisible) { currentOnDetailVisibleChange(detailVisible) }
    DisposableEffect(Unit) {
        onDispose { currentOnDetailVisibleChange(false) }
    }

    SubscriptionsScreen(
        state = state,
        layout = layout,
        onEvent = { event ->
            if (event == SubscriptionsEvent.ImportClicked) onImportClick() else viewModel.onEvent(event)
        },
        horizontalPadding = horizontalPadding,
        bottomExtraPadding = bottomExtraPadding,
        modifier = modifier,
        podcastPage = { podcastId ->
            PodcastDetailRoute(
                viewModel = podcastDetailViewModel(podcastId),
                onBack = { viewModel.onEvent(SubscriptionsEvent.DetailClosed) },
                horizontalPadding = horizontalPadding,
                bottomExtraPadding = bottomExtraPadding,
            )
        },
        podcastPane = { podcastId, markViewed, bottomPadding, paneModifier ->
            PodcastDetailPane(
                viewModel = podcastDetailViewModel(podcastId),
                // 取消订阅完成：清掉选中，卡片 / 右栏自动换成列表第一个
                onClose = { viewModel.onEvent(SubscriptionsEvent.DetailClosed) },
                modifier = paneModifier,
                navigation = PodcastDetailNavigation.None,
                bottomPadding = bottomPadding,
                markViewed = markViewed,
            )
        },
        paneMiniPlayer = paneMiniPlayer,
    )
}
```

### 6.4 `EchoPodNavHost`

**文件**：`app/src/main/java/com/echopod/presentation/navigation/EchoPodNavHost.kt`（修改）

订阅页和首页一样：Expanded 时底部留白换成 Pane 迷你播放器的高度，并把插槽传进去。

```kotlin
 * @param paneMiniPlayer Expanded 下放在页面详情栏底部的迷你播放器（外壳不悬浮）；首页、订阅页共用；没有在播时为 null。

        composable<SubscriptionsRoute> {
            SubscriptionsRoute(
                viewModel = subscriptionsViewModel(),
                layout = layout,
                onImportClick = onImportClick,
                onDetailVisibleChange = onSubscriptionDetailVisibleChange,
                podcastDetailViewModel = podcastDetailViewModel,
                horizontalPadding = horizontalPadding,
                // 和首页一样：Expanded 的迷你播放器停靠在右栏底部，右栏留出它的高度
                bottomExtraPadding = if (layout == NavigationLayout.ExpandedRail && paneMiniPlayer != null) {
                    MiniPlayerStyle.Pane.reservedHeight
                } else {
                    bottomExtraPadding
                },
                paneMiniPlayer = paneMiniPlayer,
            )
        }
```

`EchoPodApp` 不用改：`paneMiniPlayer` 周二已经传给 NavHost 了。

---

## Step 7：测试

### 7.1 JVM（+1 个，改 2 个）

**文件**：`app/src/test/java/com/echopod/presentation/feature/podcast/PodcastDetailViewModelTest.kt`（修改）

1. `initialState_headerAndEpisodes_newDotKept_podcastMarkedViewed`：`collect(viewModel)` 后加一行 `viewModel.markViewed()   // 宿主打开详情时调用`。
2. `recreatedFromSavedState_restoresFilterAndDots_withoutMarkingAgain`：同样加 `viewModel.markViewed()   // 重建后宿主会再调一次`，断言不变（仍然不会再标记）——比原来更能说明问题。
3. 新测试：

```kotlin
    @Test
    fun notMarkedViewed_untilHostAsks() = runTest {
        val viewModel = createViewModel()
        collect(viewModel)

        // 订阅页默认显示的第一个节目：只创建、不标记，首页圆点还在，详情里也没有"新"圆点
        assertTrue(repo.observePodcast("coffee-code").first()!!.hasNewEpisodes)
        assertFalse(viewModel.uiState.value.episodes.first().isNew)

        viewModel.markViewed()
        viewModel.markViewed()   // 第二次直接返回

        assertFalse(repo.observePodcast("coffee-code").first()!!.hasNewEpisodes)
        assertTrue(viewModel.uiState.value.episodes.first().isNew)
    }
```

### 7.2 设备（+6 个，改 2 个）

**文件**：`app/src/androidTest/java/com/echopod/core/designsystem/component/PodcastListItemTest.kt`（新建，1 个）

```kotlin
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
```

**文件**：`app/src/androidTest/java/com/echopod/presentation/feature/subscriptions/SubscriptionsAdaptiveTest.kt`（新建，5 个）

用真实的 `SubscriptionsViewModel` + 样本仓库，直接切 `layout` 参数模拟折叠 / 展开（和 `HomeAdaptiveTest` 同一个做法）。详情插槽显示 `pane:<id>:viewed` / `pane:<id>:preview`，顺便验证 Step 1 的"默认显示不标记"。

```kotlin
package com.echopod.presentation.feature.subscriptions

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.data.podcast.SampleLibrary
import com.echopod.domain.podcast.usecase.ObserveSubscriptionsUseCase
import com.echopod.domain.podcast.usecase.RefreshSubscriptionsUseCase
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant

/**
 * 订阅页三种形态之间的连续性（AGENTS.md §4）：用真实的 [SubscriptionsViewModel] + 样本仓库，
 * 直接切换 `layout` 参数，模拟折叠 / 展开时外壳传入的新值（和 HomeAdaptiveTest 同一个做法）。
 *
 * 详情插槽换成一行文字："pane:<id>:viewed" 表示会标记已查看，"pane:<id>:preview" 表示只是默认显示。
 */
class SubscriptionsAdaptiveTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val repo = FakePodcastRepository(SampleLibrary(Instant.now()))

    private fun createViewModel(handle: SavedStateHandle = SavedStateHandle()) = SubscriptionsViewModel(
        observeSubscriptions = ObserveSubscriptionsUseCase(repo),
        refreshSubscriptions = RefreshSubscriptionsUseCase(repo),
        clock = Clock.systemDefaultZone(),
        savedStateHandle = handle,
    )

    @Composable
    private fun Harness(viewModel: SubscriptionsViewModel, layout: NavigationLayout) {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        EchoPodTheme {
            SubscriptionsScreen(
                state = state,
                layout = layout,
                onEvent = viewModel::onEvent,
                podcastPage = { id -> Text("page:$id") },
                podcastPane = { id, markViewed, _, modifier ->
                    Text("pane:$id:${if (markViewed) "viewed" else "preview"}", modifier)
                },
            )
        }
    }

    @Test
    fun expanded_showsBothPanes_defaultFirstIsPreviewOnly() {
        val viewModel = createViewModel()
        rule.setContent { Harness(viewModel, NavigationLayout.ExpandedRail) }

        rule.onNodeWithTag(SubscriptionsListTag).assertIsDisplayed()
        rule.onNodeWithTag(SubscriptionsDetailPaneTag).assertIsDisplayed()
        rule.onNodeWithText("代码与咖啡").assertIsSelected()          // 默认选中第一个（高亮）
        rule.onNodeWithText("pane:coffee-code:preview").assertIsDisplayed()   // 但不标记已查看
    }

    @Test
    fun expanded_clickListItem_switchesDetail() {
        val viewModel = createViewModel()
        rule.setContent { Harness(viewModel, NavigationLayout.ExpandedRail) }

        rule.onNodeWithText("夜航电台").performClick()

        rule.onNodeWithText("夜航电台").assertIsSelected()
        rule.onNodeWithText("pane:night-radio:viewed").assertIsDisplayed()
    }

    @Test
    fun stateRestoration_keepsSelectionAndFilter() {
        // ViewModel 在 Activity 重建时本来就保留（和 EchoPodAppTest 一样放在 setContent 外面）
        val viewModel = createViewModel()
        val tester = StateRestorationTester(rule)
        tester.setContent { Harness(viewModel, NavigationLayout.ExpandedRail) }

        rule.onNodeWithText("科技").performClick()
        rule.onNodeWithText("写代码的猫").performClick()

        tester.emulateSavedInstanceStateRestore()

        rule.onNodeWithText("科技").assertIsSelected()
        rule.onNodeWithText("写代码的猫").assertIsSelected()
        rule.onNodeWithText("pane:coding-cat:viewed").assertIsDisplayed()
        rule.onNodeWithText("夜航电台").assertDoesNotExist()   // 文化，被筛掉
    }

    @Test
    fun expandedToCompact_showsSelectedDetail_backReturnsToFilteredGrid() {
        val viewModel = createViewModel()
        var layout by mutableStateOf(NavigationLayout.ExpandedRail)
        rule.setContent { Harness(viewModel, layout) }
        rule.onNodeWithText("科技").performClick()
        rule.onNodeWithText("写代码的猫").performClick()

        layout = NavigationLayout.BottomBar        // 折叠
        rule.onNodeWithText("page:coding-cat").assertIsDisplayed()

        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }

        rule.onNodeWithTag(SubscriptionsGridTag).assertIsDisplayed()
        rule.onNodeWithText("代码与咖啡").assertIsDisplayed()
        rule.onNodeWithText("夜航电台").assertDoesNotExist()   // 筛选仍是"科技"
    }

    @Test
    fun compactToMedium_selectionConsistent() {
        val viewModel = createViewModel()
        var layout by mutableStateOf(NavigationLayout.BottomBar)
        rule.setContent { Harness(viewModel, layout) }
        rule.onNodeWithText("夜航电台").performClick()
        rule.onNodeWithText("page:night-radio").assertIsDisplayed()

        layout = NavigationLayout.MediumRail       // 展开成竖向
        rule.onNodeWithTag(SubscriptionsStripTag).assertIsDisplayed()
        rule.onNodeWithText("夜航电台").assertIsSelected()
        rule.onNodeWithText("pane:night-radio:viewed").assertIsDisplayed()
    }
}
```

**文件**：`app/src/androidTest/java/com/echopod/presentation/feature/subscriptions/SubscriptionsScreenTest.kt`（修改一行：插槽多了两个参数）

```kotlin
                    podcastPane = { id, _, _, modifier -> Text("pane:$id", modifier) },
```

**文件**：`app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt`（修改）

`expanded_miniPlayerOnlyInHomePane` 改名并改写：订阅页现在也有 Pane 迷你播放器；"没有详情栏的页面没有迷你播放器"改用"我的"验证。

```kotlin
import com.echopod.presentation.feature.subscriptions.SubscriptionsDetailPaneTag

    @Test
    fun expanded_paneMiniPlayer_inHomeAndSubscriptionsDetailPane() {
        setApp(NavigationLayout.ExpandedRail)

        // 首页右栏底部：Pane 样式，没有快退 / 快进
        rule.onNodeWithContentDescription(str(R.string.player_pause)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.player_seek_back, 15)).assertDoesNotExist()

        // 订阅页有了详情栏（第 4 周周四），迷你播放器同样停靠在右栏底部
        rule.onNavItem(subscriptions).performClick()
        rule.onNodeWithTag(SubscriptionsDetailPaneTag).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.player_pause)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.player_seek_back, 15)).assertDoesNotExist()

        // 还没有详情栏的页面：外壳在 Expanded 不悬浮迷你播放器
        rule.onNavItem(profile).performClick()
        rule.onNodeWithContentDescription(str(R.string.player_pause)).assertDoesNotExist()
    }
```

---

## Step 8：验证

### 8.1 自动化

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
adb -s emulator-5554 shell wm size reset      # 截图时改过窗口大小的话先恢复
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
./gradlew :app:lintDebug
```

预期：单测 **120**；设备测试 **98**；lint 0 个错误。

### 8.2 折叠 / 展开连续性（`Pixel_10_Pro_Fold` 模拟器，本周重点）

先写入种子、`trim-latest`、点刷新，让三个节目都有 1 集未听。模拟器默认窗口（`wm size reset`，852dp）就是 Expanded；Compact 用 `wm size 1080x2424`，Medium 用 `wm size 1600x2152`。

| # | 变化 | 预期 | 试写结果 |
|---|---|---|---|
| 1 | 切到订阅 Tab（Expanded） | 左栏第一个节目高亮、右栏是它的详情；**它的圆点和"1 集未听"还在**（默认显示不算查看） | 通过 |
| 2 | 点左栏第一个节目 | 页头未听数减 1，左栏这一行的圆点消失；右栏最新一集出现橙色圆点 | 通过（3 → 2 集未听） |
| 3 | Expanded 选中一个节目、筛选一个分类 → 折叠到 Compact | 显示该节目的单栏详情，底部栏隐藏；返回后是该分类筛选下的网格，底部栏回来 | 通过 |
| 4 | Compact 在网格里滚动 → 展开到 Expanded | 左栏不跳回顶部（左栏用自己的滚动状态，见设计决定 6）；右栏是之前选中的节目或第一个 | 种子只有 3 个节目，滚不动；由 `HomeAdaptiveTest` 同样的机制保证，没有单独验证 |
| 5 | Medium 选中某节目 → 切到 Expanded | 同一个节目在右栏，筛选不变 | 通过（Medium 默认显示的城市漫游者也保留了圆点） |
| 6 | Expanded 下切深色模式（Activity 重建） | 选中、筛选、排序都在；颜色全部来自令牌 | 通过 |
| 7 | Expanded 右栏底部 | Pane 样式迷你播放器（没有快退 / 快进），最后一集不被它挡住 | 样式通过；种子节目只有 2–3 集，列表到不了播放器的位置，底部留白和首页右栏是同一个值（`PaneMiniPlayerMargin` + `MiniPlayerStyle.Pane.reservedHeight`） |
| 8 | 在右栏取消订阅 | 节目从左栏消失，右栏换成第一个节目（不标记已查看） | 通过（3 个节目 → 2 个，右栏换成城市漫游者，它仍是"1 集未听"） |

试写截图：

![周四：Expanded 双栏（第 1 步，默认显示的城市漫游者保留了圆点和"1 集未听"）](../assets/week-04-subscriptions-thursday-expanded.png)

![周四：Expanded 深色（第 6 步）](../assets/week-04-subscriptions-thursday-expanded-dark.png)

![周四：从 Expanded 折叠到 Compact（第 3 步）](../assets/week-04-subscriptions-thursday-folded.png)

和设计稿的差异：

| 位置 | 设计稿 | 实现 | 原因 |
|---|---|---|---|
| 左栏页头右侧 | 只有排序 | 排序 + 刷新 | 三种形态共用 `SubscriptionsHeader`；Expanded 左栏也能下拉刷新，刷新按钮多一个入口 |
| 左栏 Chip | 全部 / 有更新 / 科技，末尾没有更多 | Chip 行可以横向滚动 | 分类多时放不下 |
| 右栏按钮行 | 搜索、"更多" | 分享 | 周二设计决定，节目内搜索和"更多"本周不做 |
| 右栏 Chip | 已下载、已收藏 | 只有全部 / 未播放 | 计划 §1.3 决定 10 |

---

## 提交顺序一览

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `fix(podcast):默认显示的节目不标记已查看` | Step 1、`PodcastDetailViewModelTest.kt` | 单测 120；首页进入详情后圆点仍然消失 |
| 2 | `build:引入 material3 adaptive 布局库` | Step 2 | 编译通过 |
| 3 | `feat(designsystem):PodcastListItem` | Step 3 | 编译通过，预览和设计稿一致 |
| 4 | `refactor(home):右栏外壳挪到 common` | Step 4 | 首页 Expanded 外观不变 |
| 5 | `feat(subscriptions):订阅页 Expanded 双栏` | Step 5、Step 6 | 8.2 第 1–8 步 |
| 6 | `test(subscriptions):三断点与折叠连续性测试` | Step 7 的设备测试 | 设备测试 98 |

提交 5 之后、提交 6 之前，`expanded_miniPlayerOnlyInHomePane` 会失败（订阅页现在有迷你播放器了）；`SubscriptionsScreenTest` 也编译不过（插槽参数变了）。介意的话把这两个文件的修改并进提交 5。

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| 书本模式没有在真机上验证：`ListDetailPaneScaffold` 靠指令里的 `excludedBounds` 避开铰链，左栏固定 300 时分隔线不一定正好在铰链上 | 首页书本模式用的是自己的 `twoPaneSplit`（第 2 周）并有 `HomeAdaptiveTest.expanded_bookMode_dividerFollowsHinge`；订阅页的效果要等有真机或模拟器折叠姿态时确认。不对齐的话改成和首页一样按 `bookHinge` 算左栏宽度 |
| `ListDetailPaneScaffold` 等 API 在 1.1.0 是实验性的，升级到 1.2 / 1.3 时可能改签名 | 用到的只有一个文件；升级时和 Compose BOM 一起升，单独提交 |
| 默认显示的节目右栏没有"新单集"圆点（设计决定 2），用户可能以为没有更新 | 左栏同一行有圆点和"N 集未听"；用户点一下就会出现。第 5 周有播放后再看要不要补"预览也算新单集" |
| 订阅页每看一个节目就多一个 `PodcastDetailViewModel`，Expanded 下点得更频繁 | 同周三风险表 |

---

## 下一步（本文档之外）

周五：播放服务开工——Media3 `PlaybackService` 建好、能被 `MediaController` 连上并播放，但不接入界面。见 [week-04-playback-friday.md](week-04-playback-friday.md)。
