# EchoPod 编码步骤：第 4 周周三 · 订阅页 Compact / Medium —— 三列网格、横排封面 + 内嵌详情

> 架构：Clean Architecture + MVVM ｜ 替换占位：订阅页（一级 Tab）
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 4 周周三 · 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 5 第 2、4 项（订阅页、分类筛选）· 整体计划 [week-04-plan.md](week-04-plan.md)
>
> 前置文档：[week-04-refresh-monday.md](week-04-refresh-monday.md)（`unplayedCount`、`isRefreshFailed`、`RefreshSubscriptionsUseCase`）、[week-04-podcast-tuesday.md](week-04-podcast-tuesday.md)（`PodcastDetailRoute`、`PodcastDetailPane`、外壳的 `showNavigationBar`）
>
> **验证情况**：2026-12-10 在临时 worktree 里接着周二的代码按本文完整试写了一遍，你的工作区没有改动。
> - `assembleDebug` 通过；`lintDebug` 0 个错误。
> - `testDebugUnitTest` 共 **119** 个通过（周二 111 + 本文 8）。
> - `connectedDebugAndroidTest` 在 `Pixel_10_Pro_Fold` 模拟器上 **92** 个通过（周二 86 + 本文 6）。
> - 模拟器上 Compact、Medium 都走了一遍（截图见 Step 8）。截图时发现横排标题被省略时左右两端被切掉，去掉了整项的圆角裁剪（Step 5.2）。
> - 试写时改过三处，正文里已经是改好的版本：`Collator` 不能直接当 `Comparator<String>` 用（Step 1.2）；M3 `IconButton` 视觉 40dp，触控区测试要用 `assertTouch*`（Step 7.2）；应用级测试里打开过的节目会被标记为已查看，未听数要减 1（Step 7.2）。

---

## 0. 现状与目标

**已完成（周一、周二）：** `Podcast` 有 `unplayedCount`、`isRefreshFailed`、`category`；首页能刷新、能打开节目详情；`PodcastDetailRoute`（整页）和 `PodcastDetailPane`（栏内）两个宿主可以直接复用；外壳有 `showNavigationBar`。订阅 Tab 仍是 `TopLevelPlaceholder`（"订阅 · 第 n 项"）。

**本日要做：**

1. 订阅页的状态、映射、ViewModel：统计、筛选 Chip、两种排序、选中节目，全部进 `SavedStateHandle`（Step 1、2）。
2. 页头、筛选行、排序菜单；Compact 三列网格 + 页内单栏详情；Medium 横排封面 + 卡片里的详情（Step 3、4、5）。
3. NavHost 接入；Compact 显示详情时外壳隐藏底部栏（Step 6）。
4. 测试：JVM 8 个、设备 6 个；`EchoPodAppTest` 里两个依赖占位列表的测试改到"我的"页（Step 7）。

**不做：** Expanded 的 `ListDetailPaneScaffold`（周四，今天 Expanded 先用 Medium 布局）；Chip 行末尾的"管理分类"虚线按钮、Medium 页头的订阅内搜索（设计稿有，本周没有对应功能）；订阅页的"全部失败"提示（失败已经显示在每个节目的副标题上）。

**完成标准：**

1. 单测 119 个、设备测试 92 个通过，lint 0 个错误。
2. Compact、Medium 和设计稿一致（浅 / 深色）；下拉（Compact）或点刷新按钮能更新。
3. Compact 点节目进入详情、底部栏消失，返回回到网格且滚动位置不变；Medium 点横排封面，下方卡片换成该节目。
4. 筛选、排序、选中节目在切 Tab、旋转、折叠 / 展开后都还在。

### 设计决定

| # | 决定 | 原因 |
|---|---|---|
| 1 | **选中节目有两个字段**：`selectedPodcastId` 是用户点选、并且还在当前列表里的节目；`paneSelectedPodcastId` = `selectedPodcastId ?: 列表第一个` | 计划决定 8：Compact 只有点了才显示详情（null 显示网格）；Medium / Expanded 卡片里总要有一个节目。两个字段由映射算好，三种形态各取所需 |
| 2 | **`SavedStateHandle` 里存的原始值不做修正**：选中的节目被取消订阅、被筛选掉时，映射把它当作没选中；保存的值不改 | 计划写的是"自动改选第一个或清空"。如果真的改写保存的值，从"科技"切回"全部"时原来选中的节目就丢了；只在映射里过滤，切回来它还在 |
| 3 | 筛选存成字符串 key（`"all"`、`"updated"`、`"category:科技"`）；保存的筛选已经没有对应 Chip 时（分类里的节目都退订了）**退回"全部"** | `SavedStateHandle` 只能存可序列化的值，`sealed interface` 用 key 最简单；退回"全部"避免出现一个没有选中 Chip 的空列表 |
| 4 | "有更新" = `hasNewEpisodes || unplayedCount > 0`；分类 Chip 按节目数从多到少，一样多按拼音 | 圆点和未听数任一个有都算有更新；排序稳定，刷新后 Chip 不跳 |
| 5 | 名称排序用 `Collator.getInstance(Locale.CHINA)`（按拼音），每次映射取新实例 | 默认的 `String.compareTo` 按 Unicode 码位，中文顺序没有意义；`Collator` 不是线程安全的，不做成全局单例 |
| 6 | 页头统计"12 个节目 · 7 集未听"**不受筛选影响** | 设计稿筛选"有更新"时统计不变，它描述的是全部订阅 |
| 7 | **Compact 详情在订阅页内切换**（`AnimatedContent`，300ms 从右侧推入），不开 NavHost 路由；`BackHandler` 回到网格；通过 `onDetailVisibleChange` 让外壳隐藏底部栏 | 计划决定 9。周四 Expanded 折叠到 Compact 时，选中状态在 ViewModel 里，直接显示详情，不用在两套返回栈之间同步 |
| 8 | 外壳用 `rememberSaveable` 存"订阅页正在显示详情"；订阅页 `onDispose` 时报告 false | 切到别的 Tab 时订阅页被移出组合，底部栏要回来；旋转时外壳和订阅页都重建，订阅页重新报告 |
| 9 | 详情不在 `SubscriptionsScreen` 里创建 ViewModel，而是两个插槽 `podcastPage` / `podcastPane`，由 `SubscriptionsRoute` 填入 `PodcastDetailRoute` / `PodcastDetailPane` | 和首页的 `podcastPane` 一样：无状态的 Screen 不碰 ViewModel，UI 测试里插槽换成一行文字 |
| 10 | Medium **保留筛选 Chip**（设计稿没有） | 筛选状态三种形态共用；Compact 选了"科技"再展开，Medium 只显示科技节目却看不到原因，不如把 Chip 也显示出来 |
| 11 | Medium 卡片占满剩余高度，**详情在卡片里滚动**；页头和横排封面固定（设计稿是整页一起滚） | 节目有几百集时整页滚动会把横排封面推出屏幕，换节目要滚回顶部；也省掉 `LazyColumn` 嵌套在可滚动页面里的问题 |
| 12 | Medium 页头右侧是**排序 + 刷新**（设计稿是搜索 + 排序）；Medium **不做下拉刷新** | 订阅内搜索不在本周范围；卡片里的详情列表自己会滚动，下拉手势放在外面会和它冲突，刷新按钮更明确 |
| 13 | `HomeEmptyState` 挪到 `feature/common/NoSubscriptionsState.kt`，首页和订阅页共用 | 计划 §2 周三："空状态复用首页的导入引导"；跨 feature 共用的放 common，和周二的 `EpisodeProgress.kt` 一样 |
| 14 | 横排封面：项宽 68、封面 58 圆角 13；选中时外圈 2dp 品牌色描边、3dp 间隙；**未选中也占同样大小**（透明描边） | 对照 FoldListDetailPortrait.dc.html；选中切换时整行不跳动 |

---

## 0.1 文件位置一览

```text
app/src/
├── main/
│   ├── java/com/echopod/presentation/
│   │   ├── feature/common/NoSubscriptionsState.kt                 # 新建：从首页挪过来（Step 3）
│   │   ├── feature/home/HomeScreen.kt                              # 修改：删掉 HomeEmptyState（Step 3）
│   │   ├── feature/home/HomeTwoPane.kt                             # 修改：改调 NoSubscriptionsState（Step 3）
│   │   ├── feature/subscriptions/SubscriptionsUiState.kt           # 新建（Step 1）
│   │   ├── feature/subscriptions/SubscriptionsUiStateMapper.kt     # 新建（Step 1）
│   │   ├── feature/subscriptions/SubscriptionsViewModel.kt         # 新建（Step 2）
│   │   ├── feature/subscriptions/SubscriptionsScreen.kt            # 重写：占位 → 页头、筛选、分支（Step 4）
│   │   ├── feature/subscriptions/SubscriptionsCompact.kt           # 新建（Step 5）
│   │   ├── feature/subscriptions/SubscriptionsMedium.kt            # 新建（Step 5）
│   │   ├── feature/subscriptions/SubscriptionsRoute.kt             # 新建（Step 6）
│   │   ├── navigation/EchoPodNavHost.kt                            # 修改（Step 6）
│   │   └── shell/EchoPodApp.kt                                     # 修改（Step 6）
│   └── res/values/strings.xml                                      # 修改：8 条（Step 4）
├── test/java/com/echopod/presentation/feature/subscriptions/
│   ├── SubscriptionsUiStateMapperTest.kt                           # 新建（Step 7）
│   └── SubscriptionsViewModelTest.kt                               # 新建（Step 7）
└── androidTest/java/com/echopod/presentation/
    ├── feature/subscriptions/SubscriptionsScreenTest.kt            # 新建（Step 7）
    └── shell/EchoPodAppTest.kt                                     # 修改（Step 7）
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `SubscriptionsUiState.kt` / `SubscriptionsUiStateMapper.kt` | `app/src/main/java/com/echopod/presentation/feature/subscriptions/` | `com.echopod.presentation.feature.subscriptions` | 新建 | Step 1 |
| `SubscriptionsViewModel.kt` | 同上 | `com.echopod.presentation.feature.subscriptions` | 新建 | Step 2 |
| `NoSubscriptionsState.kt` | `app/src/main/java/com/echopod/presentation/feature/common/NoSubscriptionsState.kt` | `com.echopod.presentation.feature.common` | 新建 | Step 3 |
| `HomeScreen.kt` / `HomeTwoPane.kt` | `app/src/main/java/com/echopod/presentation/feature/home/` | `com.echopod.presentation.feature.home` | 修改 | Step 3 |
| `SubscriptionsScreen.kt` | `app/src/main/java/com/echopod/presentation/feature/subscriptions/SubscriptionsScreen.kt` | `com.echopod.presentation.feature.subscriptions` | 重写 | Step 4 |
| `strings.xml` | `app/src/main/res/values/strings.xml` | —（资源） | 修改 | Step 4 |
| `SubscriptionsCompact.kt` / `SubscriptionsMedium.kt` | `app/src/main/java/com/echopod/presentation/feature/subscriptions/` | `com.echopod.presentation.feature.subscriptions` | 新建 | Step 5 |
| `SubscriptionsRoute.kt` | 同上 | `com.echopod.presentation.feature.subscriptions` | 新建 | Step 6 |
| `EchoPodNavHost.kt` | `app/src/main/java/com/echopod/presentation/navigation/EchoPodNavHost.kt` | `com.echopod.presentation.navigation` | 修改 | Step 6 |
| `EchoPodApp.kt` | `app/src/main/java/com/echopod/presentation/shell/EchoPodApp.kt` | `com.echopod.presentation.shell` | 修改 | Step 6 |
| `SubscriptionsUiStateMapperTest.kt` / `SubscriptionsViewModelTest.kt` | `app/src/test/java/com/echopod/presentation/feature/subscriptions/` | `com.echopod.presentation.feature.subscriptions` | 新建 | Step 7 |
| `SubscriptionsScreenTest.kt` | `app/src/androidTest/java/com/echopod/presentation/feature/subscriptions/SubscriptionsScreenTest.kt` | `com.echopod.presentation.feature.subscriptions` | 新建 | Step 7 |
| `EchoPodAppTest.kt` | `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt` | `com.echopod.presentation.shell` | 修改 | Step 7 |

**为什么这样放：**

- **全部在 presentation**：订阅页只读已有的两个 UseCase（`ObserveSubscriptionsUseCase`、`RefreshSubscriptionsUseCase`），domain 和 data 今天不改。筛选、排序是"怎么显示"，写在映射里；"未听"的定义周一已经在 data 层算好。
- **`feature/subscriptions/` 按形态拆文件**：`SubscriptionsScreen.kt` 放三种形态共用的页头、筛选行和分支；`SubscriptionsCompact.kt`、`SubscriptionsMedium.kt` 各放一种形态，周四再加 `SubscriptionsExpanded.kt`，和首页 `HomeScreen.kt` / `HomeTwoPane.kt` 的拆法一致。
- **`NoSubscriptionsState.kt` 在 `feature/common/`**：两个 feature 共用的界面片段，用到 `R.string.home_empty_*`，所以不进 `core/designsystem`（设计系统组件不带业务文案）。

---

## Step 0：开工前

1. 周二的代码已合入，单测 111、设备测试 86 通过。
2. 对照设计稿：Compact [04-订阅.png](../../EchoPod-设计稿/PNG/01-手机/04-订阅.png)；Medium [04-订阅-竖向.png](../../EchoPod-设计稿/PNG/02-折叠屏/04-订阅-竖向.png)、[26-订阅-深色-竖向.png](../../EchoPod-设计稿/PNG/02-折叠屏/26-订阅-深色-竖向.png)；间距以 `Subscriptions.dc.html`、`FoldListDetailPortrait.dc.html` 为准。

---

## Step 1：界面状态与映射

### 1.1 `SubscriptionsUiState`

**文件**：`app/src/main/java/com/echopod/presentation/feature/subscriptions/SubscriptionsUiState.kt`（新建）

筛选是 `sealed interface`（分类带名字），排序是 `enum`。`SubscriptionItem` 三种形态共用：网格项、横排封面、周四的列表行。事件和状态写在同一个文件里（首页、导入页也是这样），计划里单列的 `SubscriptionsEvent.kt` 不再单独建。

```kotlin
package com.echopod.presentation.feature.subscriptions

import androidx.compose.runtime.Immutable
import com.echopod.core.common.time.RelativeTime

/**
 * 订阅页的筛选。存进 `SavedStateHandle` 时用 [key]（字符串），恢复时用 [fromKey]。
 */
sealed interface SubscriptionFilter {
    val key: String

    data object All : SubscriptionFilter {
        override val key = "all"
    }

    /** 有更新：有更新圆点，或者有未听的新单集。 */
    data object Updated : SubscriptionFilter {
        override val key = "updated"
    }

    /** 按 RSS 的 `itunes:category` 分类。 */
    data class Category(val name: String) : SubscriptionFilter {
        override val key = "$CATEGORY_PREFIX$name"
    }

    companion object {
        private const val CATEGORY_PREFIX = "category:"

        fun fromKey(key: String): SubscriptionFilter = when {
            key == Updated.key -> Updated
            key.startsWith(CATEGORY_PREFIX) -> Category(key.removePrefix(CATEGORY_PREFIX))
            else -> All
        }
    }
}

/** 排序菜单的两项。 */
enum class SubscriptionSort {
    /** 最近更新在前（默认）。 */
    RecentlyUpdated,

    /** 按名称（中文按拼音）。 */
    Name,
}

/** 筛选 Chip："全部""有更新 4""科技"。[count] 只有"有更新"有。 */
@Immutable
data class SubscriptionFilterChip(val filter: SubscriptionFilter, val count: Int? = null)

/**
 * 订阅页的一个节目（网格项、横排封面、Expanded 列表行共用）。
 *
 * @param lastUpdated 最新一集的发布时间（副标题"2 小时前"）。
 * @param hasUpdate 更新圆点（Medium 横排封面左上角）。
 * @param unplayedCount 未听数（Compact 封面右下角徽标）。
 * @param isRefreshFailed 副标题改为"刷新失败 · 显示缓存"（`warning` 色），封面变暗。
 */
@Immutable
data class SubscriptionItem(
    val podcastId: String,
    val title: String,
    val artworkUrl: String?,
    val lastUpdated: RelativeTime,
    val hasUpdate: Boolean,
    val unplayedCount: Int,
    val isRefreshFailed: Boolean,
)

/**
 * 订阅页界面状态，三种形态共用（week-04-plan §1.3 决定 8、9）。
 *
 * @param podcastCount 页头"12 个节目"：全部订阅，不受筛选影响。
 * @param unplayedCount 页头"7 集未听"：全部订阅的未听数之和。
 * @param filters 筛选 Chip：全部、有更新（有才显示）、各分类（按节目数从多到少）。
 * @param podcasts 筛选、排序后的节目。
 * @param selectedPodcastId 用户点选的节目，并且还在 [podcasts] 里。Compact 不为 null 时显示单栏详情。
 * @param paneSelectedPodcastId Medium / Expanded 详情里显示的节目：[selectedPodcastId]，没有时是列表第一个。
 */
@Immutable
data class SubscriptionsUiState(
    val isLoading: Boolean = true,
    val podcastCount: Int = 0,
    val unplayedCount: Int = 0,
    val filters: List<SubscriptionFilterChip> = emptyList(),
    val filter: SubscriptionFilter = SubscriptionFilter.All,
    val sort: SubscriptionSort = SubscriptionSort.RecentlyUpdated,
    val podcasts: List<SubscriptionItem> = emptyList(),
    val selectedPodcastId: String? = null,
    val paneSelectedPodcastId: String? = null,
    val isRefreshing: Boolean = false,
) {
    /** 加载完且一个订阅都没有：显示导入引导（筛选后为空不算）。 */
    val isEmpty: Boolean get() = !isLoading && podcastCount == 0
}

/** 订阅页的用户操作。 */
sealed interface SubscriptionsEvent {
    data class FilterSelected(val filter: SubscriptionFilter) : SubscriptionsEvent
    data class SortSelected(val sort: SubscriptionSort) : SubscriptionsEvent

    /** 点网格项 / 横排封面 / 列表行。 */
    data class PodcastSelected(val podcastId: String) : SubscriptionsEvent

    /** Compact 详情返回、详情里取消订阅完成：清除选中。 */
    data object DetailClosed : SubscriptionsEvent

    /** 下拉刷新或刷新按钮。 */
    data object Refresh : SubscriptionsEvent

    /** 没有订阅时的"导入播客"：由 SubscriptionsRoute 转给外层。 */
    data object ImportClicked : SubscriptionsEvent
}
```

### 1.2 映射

**文件**：`app/src/main/java/com/echopod/presentation/feature/subscriptions/SubscriptionsUiStateMapper.kt`（新建）

顺序：先算 Chip（基于全部订阅）→ 校正筛选 → 筛选、排序 → 校正选中。

> 试写踩坑：`java.text.Collator` 实现的是 `Comparator<Object>`，直接赋给 `Comparator<String>` 编译报 "Initializer type mismatch"。包一层 `Comparator { a, b -> collator.compare(a, b) }`。

```kotlin
package com.echopod.presentation.feature.subscriptions

import com.echopod.core.common.time.relativeTimeOf
import com.echopod.domain.podcast.model.Podcast
import java.text.Collator
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/**
 * domain → 订阅页界面状态。纯函数，JVM 单测直接测。
 *
 * - 保存的筛选不在当前的 Chip 里（分类里的节目都退订了、没有更新了）时退回"全部"；
 * - 保存的选中节目不在筛选后的列表里时视为没有选中。
 */
internal fun buildSubscriptionsUiState(
    podcasts: List<Podcast>,
    filter: SubscriptionFilter,
    sort: SubscriptionSort,
    selectedPodcastId: String?,
    isRefreshing: Boolean,
    now: Instant,
    zone: ZoneId,
): SubscriptionsUiState {
    val chips = filterChipsOf(podcasts)
    val activeFilter = filter.takeIf { f -> chips.any { it.filter == f } } ?: SubscriptionFilter.All
    val shown = podcasts
        .filter { activeFilter.matches(it) }
        .sortedWith(sort.comparator())
        .map { it.toItem(now, zone) }
    val selected = selectedPodcastId?.takeIf { id -> shown.any { it.podcastId == id } }
    return SubscriptionsUiState(
        isLoading = false,
        podcastCount = podcasts.size,
        unplayedCount = podcasts.sumOf { it.unplayedCount },
        filters = chips,
        filter = activeFilter,
        sort = sort,
        podcasts = shown,
        selectedPodcastId = selected,
        paneSelectedPodcastId = selected ?: shown.firstOrNull()?.podcastId,
        isRefreshing = isRefreshing,
    )
}

/** 全部 → 有更新 N（有才显示）→ 分类（节目多的在前，一样多按名称）。 */
private fun filterChipsOf(podcasts: List<Podcast>): List<SubscriptionFilterChip> {
    val updated = podcasts.count(Podcast::isUpdated)
    val categories = podcasts
        .mapNotNull { it.category?.takeIf(String::isNotBlank) }
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenComparing({ it.key }, NameCollator))
        .map { SubscriptionFilterChip(SubscriptionFilter.Category(it.key)) }
    return buildList {
        add(SubscriptionFilterChip(SubscriptionFilter.All))
        if (updated > 0) add(SubscriptionFilterChip(SubscriptionFilter.Updated, updated))
        addAll(categories)
    }
}

private fun Podcast.isUpdated(): Boolean = hasNewEpisodes || unplayedCount > 0

private fun SubscriptionFilter.matches(podcast: Podcast): Boolean = when (this) {
    SubscriptionFilter.All -> true
    SubscriptionFilter.Updated -> podcast.isUpdated()
    is SubscriptionFilter.Category -> podcast.category == name
}

/**
 * 中文按拼音排序（"慢半拍"排在"夜航电台"前面）。`Collator` 不是线程安全的，每次取一个新实例，不做成全局常量。
 */
private val NameCollator: Comparator<String>
    get() {
        val collator = Collator.getInstance(Locale.CHINA)
        return Comparator { a, b -> collator.compare(a, b) }
    }

private fun SubscriptionSort.comparator(): Comparator<Podcast> = when (this) {
    SubscriptionSort.RecentlyUpdated ->
        compareByDescending<Podcast> { it.lastUpdatedAt }.thenComparing({ it.title }, NameCollator)
    SubscriptionSort.Name -> compareBy(NameCollator) { it.title }
}

private fun Podcast.toItem(now: Instant, zone: ZoneId) = SubscriptionItem(
    podcastId = id,
    title = title,
    artworkUrl = artworkUrl,
    lastUpdated = relativeTimeOf(lastUpdatedAt, now, zone),
    hasUpdate = hasNewEpisodes,
    unplayedCount = unplayedCount,
    isRefreshFailed = isRefreshFailed,
)
```

---

## Step 2：`SubscriptionsViewModel`

**文件**：`app/src/main/java/com/echopod/presentation/feature/subscriptions/SubscriptionsViewModel.kt`（新建）

和 `HomeViewModel` 一样是普通 `@HiltViewModel`（不需要辅助注入：订阅页没有参数）。三个保存的值用 `getStateFlow` 读出来，和订阅流、刷新状态一起 `combine`。

```kotlin
package com.echopod.presentation.feature.subscriptions

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.echopod.domain.podcast.usecase.ObserveSubscriptionsUseCase
import com.echopod.domain.podcast.usecase.RefreshSubscriptionsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import javax.inject.Inject

/**
 * 订阅页 ViewModel，Compact / Medium / Expanded 共用一个实例（作用域是订阅页的返回栈条目）。
 *
 * 筛选、排序、选中的节目都存在 [savedStateHandle]：切换 Tab、折叠 / 展开、Activity 重建、进程被回收后都还在，
 * 三种形态读的是同一份（week-04-plan §1.3 决定 8、9）。
 *
 * 保存的值不直接用：节目被取消订阅、筛选变了以后，映射函数会把不在列表里的选中项、不存在的筛选去掉。
 * 保存的值本身不改，换回原来的筛选时选中项又会出现。
 */
@HiltViewModel
class SubscriptionsViewModel @Inject constructor(
    observeSubscriptions: ObserveSubscriptionsUseCase,
    private val refreshSubscriptions: RefreshSubscriptionsUseCase,
    private val clock: Clock,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val isRefreshing = MutableStateFlow(false)

    val uiState: StateFlow<SubscriptionsUiState> =
        combine(
            observeSubscriptions(),
            savedStateHandle.getStateFlow(KEY_FILTER, SubscriptionFilter.All.key),
            savedStateHandle.getStateFlow(KEY_SORT, SubscriptionSort.RecentlyUpdated.name),
            savedStateHandle.getStateFlow<String?>(KEY_SELECTED_PODCAST, null),
            isRefreshing,
        ) { podcasts, filterKey, sortName, selectedPodcastId, refreshing ->
            buildSubscriptionsUiState(
                podcasts = podcasts,
                filter = SubscriptionFilter.fromKey(filterKey),
                sort = SubscriptionSort.entries.firstOrNull { it.name == sortName } ?: SubscriptionSort.RecentlyUpdated,
                selectedPodcastId = selectedPodcastId,
                isRefreshing = refreshing,
                now = clock.instant(),
                zone = clock.zone,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = SubscriptionsUiState(),
        )

    /** [SubscriptionsEvent.ImportClicked] 由 SubscriptionsRoute 转给外壳，这里不处理。 */
    fun onEvent(event: SubscriptionsEvent) {
        when (event) {
            is SubscriptionsEvent.FilterSelected -> savedStateHandle[KEY_FILTER] = event.filter.key
            is SubscriptionsEvent.SortSelected -> savedStateHandle[KEY_SORT] = event.sort.name
            is SubscriptionsEvent.PodcastSelected -> savedStateHandle[KEY_SELECTED_PODCAST] = event.podcastId
            SubscriptionsEvent.DetailClosed -> savedStateHandle[KEY_SELECTED_PODCAST] = null
            SubscriptionsEvent.Refresh -> refresh()
            SubscriptionsEvent.ImportClicked -> Unit
        }
    }

    /**
     * 和首页一样复用 [RefreshSubscriptionsUseCase]；结果不用合并，仓库写库后订阅流自己会重新发射。
     * 单个节目失败显示在它的副标题上（"刷新失败 · 显示缓存"），订阅页不再弹整体提示。
     */
    private fun refresh() {
        if (isRefreshing.value) return
        isRefreshing.value = true
        viewModelScope.launch {
            try {
                refreshSubscriptions()
            } finally {
                isRefreshing.value = false
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val KEY_FILTER = "filter"
        const val KEY_SORT = "sort"
        const val KEY_SELECTED_PODCAST = "selectedPodcastId"
    }
}
```

---

## Step 3：空状态挪到 common

**文件**：`app/src/main/java/com/echopod/presentation/feature/common/NoSubscriptionsState.kt`（新建）

内容就是首页原来的 `HomeEmptyState`，改名后不带"Home"。

```kotlin
package com.echopod.presentation.feature.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.component.ButtonVariant
import com.echopod.core.designsystem.component.EchoPodButton
import com.echopod.core.designsystem.theme.EchoPodTheme

/**
 * 没有任何订阅时的导入引导：图标 +"还没有订阅"+ 说明 +"导入播客"按钮。
 *
 * 第 2 周写在首页（`HomeEmptyState`），第 4 周订阅页也要用，挪到这里改名。
 */
@Composable
internal fun NoSubscriptionsState(onImportClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_nav_subscriptions),
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = colors.textSecondary,
        )
        Text(
            text = stringResource(R.string.home_empty_title),
            modifier = Modifier.padding(top = 16.dp),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
        )
        Text(
            text = stringResource(R.string.home_empty_message),
            modifier = Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        EchoPodButton(
            text = stringResource(R.string.action_import_podcast),
            onClick = onImportClick,
            modifier = Modifier.padding(top = 20.dp),
            variant = ButtonVariant.Ink,
            leadingIcon = R.drawable.ic_add,
        )
    }
}
```

**文件**：`app/src/main/java/com/echopod/presentation/feature/home/HomeScreen.kt`（修改）

1. 删掉 `HomeEmptyState` 函数和它上面的 KDoc。
2. 调用处 `HomeEmptyState(` 改成 `NoSubscriptionsState(`，加 `import com.echopod.presentation.feature.common.NoSubscriptionsState`。
3. 删掉不再用到的 `import androidx.compose.ui.text.style.TextAlign`（其余 import 首页别处还在用）。

**文件**：`app/src/main/java/com/echopod/presentation/feature/home/HomeTwoPane.kt`（修改）

```kotlin
import com.echopod.presentation.feature.common.NoSubscriptionsState

// HomeListPane 里
if (state.isEmpty) {
    item(key = "empty") {
        NoSubscriptionsState(onImportClick = { onEvent(HomeEvent.ImportClicked) })
    }
}
```

---

## Step 4：`SubscriptionsScreen` 与文案

### 4.1 文案

**文件**：`app/src/main/res/values/strings.xml`（修改，加在文件末尾）

```xml
    <!-- 订阅页（第 4 周周三） -->
    <string name="subscriptions_stats">%1$d 个节目 · %2$d 集未听</string>
    <string name="subscriptions_filter_all">全部</string>
    <string name="subscriptions_filter_updated">有更新</string>
    <string name="subscriptions_sort">排序</string>
    <string name="subscriptions_sort_recent">最近更新</string>
    <string name="subscriptions_sort_name">名称</string>
    <string name="subscriptions_refresh">刷新全部</string>
    <string name="subscriptions_refresh_failed">刷新失败 · 显示缓存</string>
```

"全部"和节目详情的 `podcast_filter_all` 文字相同，但分开定义：两处以后可能分别改（比如订阅页改成"全部 12"）。

### 4.2 `SubscriptionsScreen`

**文件**：`app/src/main/java/com/echopod/presentation/feature/subscriptions/SubscriptionsScreen.kt`（整个文件替换原来的占位）

- 网格和横排的滚动状态在分支**之前**创建：Compact 进详情再返回、Compact ↔ Medium 切换时位置不丢（和首页同样的做法）。
- 排序菜单用 M3 `DropdownMenu`，`containerColor`、`MenuDefaults.itemColors(...)` 全部从令牌传入；material3 1.3 起 `DropdownMenu` 才有 `containerColor` / `shape` 参数，项目的 BOM 2025.05.01 对应 1.3.2，可以直接用。
- 页头按钮用 M3 `IconButton`：视觉 40dp，触控区由最小触控尺寸扩到 48dp。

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
 * 订阅页（无状态）：按导航形态分成 Compact 网格和 Medium 横排封面 + 内嵌详情。
 * Expanded 的 `ListDetailPaneScaffold` 周四再做，今天先用 Medium 布局。
 *
 * 详情不在这里创建 ViewModel，由调用方通过两个插槽提供（和首页的 `podcastPane` 一样），
 * UI 测试可以换成简单的文本。
 *
 * @param podcastPage Compact 选中节目时的单栏详情（整页，带返回键）。
 * @param podcastPane Medium 卡片里的详情（没有返回 / 关闭按钮）。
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
    podcastPane: @Composable (podcastId: String, modifier: Modifier) -> Unit = { _, _ -> },
) {
    // 滚动状态在分支之前创建：Compact 进详情再返回、折叠 / 展开切换形态时位置不丢
    val gridState = rememberLazyGridState()
    val stripState = rememberLazyListState()
    if (layout == NavigationLayout.BottomBar) {
        SubscriptionsCompact(
            state = state,
            gridState = gridState,
            onEvent = onEvent,
            podcastPage = podcastPage,
            modifier = modifier,
            horizontalPadding = horizontalPadding,
            bottomExtraPadding = bottomExtraPadding,
        )
    } else {
        SubscriptionsMedium(
            state = state,
            stripState = stripState,
            onEvent = onEvent,
            podcastPane = podcastPane,
            modifier = modifier,
            horizontalPadding = horizontalPadding,
            bottomExtraPadding = bottomExtraPadding,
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

---

## Step 5：两种形态

### 5.1 Compact

**文件**：`app/src/main/java/com/echopod/presentation/feature/subscriptions/SubscriptionsCompact.kt`（新建）

- 网格：`LazyVerticalGrid` 三列，列间距 12、行间距 16（Subscriptions.dc.html `gap:16px 12px`）；网格项直接用已有的 `PodcastGridItem(emphasizeTitle = true)`，未听数徽标、"刷新失败"副标题的 `warning` 色、封面变暗它都已经支持。
- 网格项**不显示更新圆点**：设计稿 Compact 网格只有未听数徽标；Medium 横排才有圆点。
- 底部留白 = 16 + 迷你播放器高度 + 导航栏 inset。Compact 有底部栏时外壳已经消费了导航栏 inset，这里取到的是 0。

```kotlin
package com.echopod.presentation.feature.subscriptions

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.core.designsystem.component.EchoPodPullToRefreshBox
import com.echopod.core.designsystem.component.PodcastGridItem
import com.echopod.presentation.feature.common.NoSubscriptionsState

/** Quiet Paper 动效规范：页面切换 300ms。和 NavHost 二级页一样从右侧推入。 */
private const val DetailSlideMillis = 300

/**
 * Compact：页头 + 筛选 + 三列网格（04-订阅.png）。
 *
 * 选中节目后在订阅页内切到单栏详情（[podcastPage]），系统返回键 / 详情返回键回到网格。
 * 网格的 [gridState] 由调用方创建，切到详情再回来时滚动位置还在。
 */
@Composable
internal fun SubscriptionsCompact(
    state: SubscriptionsUiState,
    gridState: LazyGridState,
    onEvent: (SubscriptionsEvent) -> Unit,
    podcastPage: @Composable (String) -> Unit,
    modifier: Modifier,
    horizontalPadding: Dp,
    bottomExtraPadding: Dp,
) {
    BackHandler(enabled = state.selectedPodcastId != null) { onEvent(SubscriptionsEvent.DetailClosed) }

    AnimatedContent(
        targetState = state.selectedPodcastId,
        modifier = modifier.fillMaxSize(),
        transitionSpec = {
            if (targetState != null) {
                slideInHorizontally(tween(DetailSlideMillis)) { it } togetherWith
                    slideOutHorizontally(tween(DetailSlideMillis)) { -it / 4 }
            } else {
                slideInHorizontally(tween(DetailSlideMillis)) { -it / 4 } togetherWith
                    slideOutHorizontally(tween(DetailSlideMillis)) { it }
            }
        },
        label = "subscriptionsDetail",
    ) { selectedPodcastId ->
        if (selectedPodcastId != null) {
            podcastPage(selectedPodcastId)
        } else {
            SubscriptionsGrid(state, gridState, onEvent, horizontalPadding, bottomExtraPadding)
        }
    }
}

@Composable
private fun SubscriptionsGrid(
    state: SubscriptionsUiState,
    gridState: LazyGridState,
    onEvent: (SubscriptionsEvent) -> Unit,
    horizontalPadding: Dp,
    bottomExtraPadding: Dp,
) {
    Column(Modifier.fillMaxSize()) {
        SubscriptionsHeader(
            state = state,
            onEvent = onEvent,
            modifier = Modifier
                .statusBarsPadding()
                .padding(top = 20.dp, bottom = 16.dp)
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
        EchoPodPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { onEvent(SubscriptionsEvent.Refresh) },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = gridState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(SubscriptionsGridTag),
                contentPadding = PaddingValues(
                    start = horizontalPadding,
                    end = horizontalPadding,
                    bottom = 16.dp + bottomExtraPadding +
                        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(state.podcasts, key = { it.podcastId }) { item ->
                    PodcastGridItem(
                        title = item.title,
                        onClick = { onEvent(SubscriptionsEvent.PodcastSelected(item.podcastId)) },
                        subtitle = subscriptionSubtitle(item),
                        refreshFailed = item.isRefreshFailed,
                        unreadCount = item.unplayedCount,
                        emphasizeTitle = true,
                        artworkUrl = item.artworkUrl,
                    )
                }
            }
        }
    }
}
```

### 5.2 Medium

**文件**：`app/src/main/java/com/echopod/presentation/feature/subscriptions/SubscriptionsMedium.kt`（新建）

- 卡片：`card` 色、圆角 24，`weight(1f)` 占满剩余高度；底部先 `windowInsetsPadding(navigationBars.only(Bottom))` 再留迷你播放器的高度。`windowInsetsPadding` 会**消费**这部分 inset，所以卡片里详情列表末尾的导航栏占位自动变成 0，不会重复留白。
- 横排项是 `Role.Tab` + `selected` 语义，读屏会读"已选择"。
- 横排项**不要**给整项加 `clip(RoundedCornerShape(...))`：试写第一版加了（想让点按波纹是圆角），结果英文长标题被省略时，居中的文字左右两端被圆角切掉，"Micro Cos…"的 M 只剩一半。

```kotlin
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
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
    podcastPane: @Composable (String, Modifier) -> Unit,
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
            if (paneId != null) podcastPane(paneId, Modifier.fillMaxSize())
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
```

---

## Step 6：接入导航和外壳

### 6.1 `SubscriptionsRoute`

**文件**：`app/src/main/java/com/echopod/presentation/feature/subscriptions/SubscriptionsRoute.kt`（新建）

- `LaunchedEffect(detailVisible)` 每次变化报告一次；`DisposableEffect` 在离开订阅页时报告 false。
- 只有 Compact（`NavigationLayout.BottomBar`）选中节目时算"正在显示详情"：Medium 的详情在卡片里，底部栏本来就不存在。
- Medium 卡片里取消订阅：`PodcastDetailPane` 的 `onClose` 发 `DetailClosed`，卡片自动换成列表第一个节目。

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
        podcastPane = { podcastId, paneModifier ->
            PodcastDetailPane(
                viewModel = podcastDetailViewModel(podcastId),
                // 取消订阅完成：清掉选中，卡片自动换成列表第一个
                onClose = { viewModel.onEvent(SubscriptionsEvent.DetailClosed) },
                modifier = paneModifier,
                navigation = PodcastDetailNavigation.None,
            )
        },
    )
}
```

### 6.2 `EchoPodNavHost`

**文件**：`app/src/main/java/com/echopod/presentation/navigation/EchoPodNavHost.kt`（修改）

```kotlin
import com.echopod.presentation.feature.subscriptions.SubscriptionsRoute
import com.echopod.presentation.feature.subscriptions.SubscriptionsViewModel
// 删掉 import com.echopod.presentation.feature.subscriptions.SubscriptionsScreen

/**
 * ……原有 KDoc……
 * @param subscriptionsViewModel 获取订阅页 ViewModel，同 [homeViewModel]。
 * @param onSubscriptionDetailVisibleChange 订阅页 Compact 正在显示单栏详情：外壳据此隐藏底部栏。
 */
@Composable
fun EchoPodNavHost(
    // ……原有参数……
    podcastDetailViewModel: @Composable (String) -> PodcastDetailViewModel = defaultPodcastDetailViewModel,
    subscriptionsViewModel: @Composable () -> SubscriptionsViewModel = { hiltViewModel() },
    onSubscriptionDetailVisibleChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // ……
        composable<SubscriptionsRoute> {
            SubscriptionsRoute(
                viewModel = subscriptionsViewModel(),
                layout = layout,
                onImportClick = onImportClick,
                onDetailVisibleChange = onSubscriptionDetailVisibleChange,
                podcastDetailViewModel = podcastDetailViewModel,
                horizontalPadding = horizontalPadding,
                bottomExtraPadding = bottomExtraPadding,
            )
        }
```

`composable<SubscriptionsRoute>` 里的 `SubscriptionsRoute` 是路由类（navigation 包），大括号里调用的 `SubscriptionsRoute(...)` 是页面函数（subscriptions 包）。这里和首页的 `HomeRoute` 一样重名但不冲突：路由是 `object`，用作类型参数；函数带参数调用，编译器分得开。

### 6.3 `EchoPodApp`

**文件**：`app/src/main/java/com/echopod/presentation/shell/EchoPodApp.kt`（修改）

```kotlin
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.echopod.presentation.feature.subscriptions.SubscriptionsViewModel

/**
 * ……原有 KDoc……
 * [subscriptionsViewModel] 和 [homeViewModel] 一样，在订阅页目的地里调用。
 */
@Composable
fun EchoPodApp(
    // ……原有参数……
    podcastDetailViewModel: @Composable (String) -> PodcastDetailViewModel = defaultPodcastDetailViewModel,
    subscriptionsViewModel: @Composable () -> SubscriptionsViewModel = { hiltViewModel() },
) {
    // ……
    val onImportClick = { viewModel.onEvent(MainShellEvent.ImportClicked) }
    // 订阅页 Compact 在页内显示单栏详情（不是 NavHost 二级页），由订阅页报告，旋转后由它重新报告
    var subscriptionDetailVisible by rememberSaveable { mutableStateOf(false) }

    EchoPodAppShell(
        // ……
        showNavigationBar = appState.isTopLevelDestination && !subscriptionDetailVisible,
        // ……
    ) {
        EchoPodNavHost(
            // ……
            podcastDetailViewModel = podcastDetailViewModel,
            subscriptionsViewModel = subscriptionsViewModel,
            onSubscriptionDetailVisibleChange = { subscriptionDetailVisible = it },
            // ……
        )
    }
```

周二外壳已经处理好：底部栏隐藏时内容区不消费导航栏 inset，详情列表末尾自己留出手势条的高度，这里不用再改 `EchoPodAppShell`。

---

## Step 7：测试

### 7.1 JVM（8 个）

**文件**：`app/src/test/java/com/echopod/presentation/feature/subscriptions/SubscriptionsUiStateMapperTest.kt`（新建，4 个）

自己构造 6 个节目，覆盖：统计不受筛选影响、Chip 顺序（数量 → 拼音）、"有更新"筛选与失效筛选退回"全部"、两种排序与被筛掉的选中项。

```kotlin
package com.echopod.presentation.feature.subscriptions

import com.echopod.core.common.time.RelativeTime
import com.echopod.domain.podcast.model.Podcast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** 订阅页映射函数：统计、筛选 Chip、筛选、排序。固定"现在"为北京时间 11月24日 10:00。 */
class SubscriptionsUiStateMapperTest {

    private val now = Instant.parse("2026-11-24T02:00:00Z")
    private val zone = ZoneId.of("Asia/Shanghai")

    private val podcasts = listOf(
        podcast("night", "夜航电台", "文化", hoursAgo = 30, unplayed = 1, hasNew = true),
        podcast("coffee", "代码与咖啡", "科技", hoursAgo = 2, unplayed = 3),
        podcast("slow", "慢半拍", "文化", hoursAgo = 72),
        podcast("cat", "写代码的猫", "科技", hoursAgo = 300, failed = true),
        podcast("walk", "城市漫游者", "旅行", hoursAgo = 27),
        podcast("none", "无分类", null, hoursAgo = 500),
    )

    private fun build(
        filter: SubscriptionFilter = SubscriptionFilter.All,
        sort: SubscriptionSort = SubscriptionSort.RecentlyUpdated,
        selected: String? = null,
    ) = buildSubscriptionsUiState(podcasts, filter, sort, selected, isRefreshing = false, now = now, zone = zone)

    @Test
    fun stats_countAllSubscriptions_evenWhenFiltered() {
        val state = build(filter = SubscriptionFilter.Category("旅行"))

        assertEquals(6, state.podcastCount)
        assertEquals(4, state.unplayedCount)
        assertEquals(listOf("walk"), state.podcasts.map { it.podcastId })
        val coffee = build().podcasts.first { it.podcastId == "coffee" }
        assertEquals(RelativeTime.HoursAgo(2), coffee.lastUpdated)
        assertEquals(3, coffee.unplayedCount)
    }

    @Test
    fun filterChips_allThenUpdatedThenCategoriesByCount() {
        val chips = build().filters

        assertEquals(
            listOf(
                SubscriptionFilterChip(SubscriptionFilter.All),
                SubscriptionFilterChip(SubscriptionFilter.Updated, count = 2),
                // 科技、文化都是 2 个节目，一样多按拼音：科(ke) < 文(wen)
                SubscriptionFilterChip(SubscriptionFilter.Category("科技")),
                SubscriptionFilterChip(SubscriptionFilter.Category("文化")),
                SubscriptionFilterChip(SubscriptionFilter.Category("旅行")),
            ),
            chips,
        )
    }

    @Test
    fun updatedFilter_keepsUpdatedOnly_andUnknownFilterFallsBackToAll() {
        assertEquals(listOf("coffee", "night"), build(filter = SubscriptionFilter.Updated).podcasts.map { it.podcastId })

        // 保存的分类已经没有节目了（都退订了）：退回"全部"，不显示空列表
        val fallback = build(filter = SubscriptionFilter.Category("历史"))
        assertEquals(SubscriptionFilter.All, fallback.filter)
        assertEquals(6, fallback.podcasts.size)
    }

    @Test
    fun sort_recentFirstOrByPinyin_andHiddenSelectionFallsBackToFirst() {
        assertEquals(
            listOf("coffee", "walk", "night", "slow", "cat", "none"),
            build().podcasts.map { it.podcastId },
        )
        // 代(dai) < 慢(man) < 无(wu) < 写(xie) < 夜(ye)；城(cheng) 最前
        assertEquals(
            listOf("walk", "coffee", "slow", "none", "cat", "night"),
            build(sort = SubscriptionSort.Name).podcasts.map { it.podcastId },
        )

        val hidden = build(filter = SubscriptionFilter.Category("科技"), selected = "night")
        assertNull(hidden.selectedPodcastId)
        assertEquals("coffee", hidden.paneSelectedPodcastId)
    }

    private fun podcast(
        id: String,
        title: String,
        category: String?,
        hoursAgo: Long,
        unplayed: Int = 0,
        hasNew: Boolean = false,
        failed: Boolean = false,
    ) = Podcast(
        id = id,
        feedUrl = "https://example.com/$id.xml",
        title = title,
        author = "",
        category = category,
        lastUpdatedAt = now - Duration.ofHours(hoursAgo),
        hasNewEpisodes = hasNew,
        unplayedCount = unplayed,
        isRefreshFailed = failed,
    )
}
```

**文件**：`app/src/test/java/com/echopod/presentation/feature/subscriptions/SubscriptionsViewModelTest.kt`（新建，4 个）

用 `SampleLibrary` 的 12 个节目。刷新测试顺便验证了周一的并发上限：第一批只发出 4 个请求。

```kotlin
package com.echopod.presentation.feature.subscriptions

import androidx.lifecycle.SavedStateHandle
import com.echopod.core.common.result.DataResult
import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.data.podcast.SampleLibrary
import com.echopod.domain.podcast.repository.PodcastRepository
import com.echopod.domain.podcast.usecase.ObserveSubscriptionsUseCase
import com.echopod.domain.podcast.usecase.RefreshSubscriptionsUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/**
 * SubscriptionsViewModel 单测：样本数据（12 个节目）+ 固定时钟。
 * 和 HomeViewModelTest 一样，uiState 是 WhileSubscribed，先启动一个收集者。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionsViewModelTest {

    private val now = Instant.parse("2026-11-24T02:00:00Z")
    private val clock = Clock.fixed(now, ZoneId.of("Asia/Shanghai"))

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        repo: FakePodcastRepository = FakePodcastRepository(SampleLibrary(now)),
        refreshRepo: PodcastRepository = repo,
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
    ) = SubscriptionsViewModel(
        observeSubscriptions = ObserveSubscriptionsUseCase(repo),
        refreshSubscriptions = RefreshSubscriptionsUseCase(refreshRepo),
        clock = clock,
        savedStateHandle = savedStateHandle,
    )

    @Test
    fun selectionFilterSort_restoredFromSavedState() = runTest {
        val handle = SavedStateHandle()
        val first = createViewModel(savedStateHandle = handle)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { first.uiState.collect {} }

        first.onEvent(SubscriptionsEvent.FilterSelected(SubscriptionFilter.Category("科技")))
        first.onEvent(SubscriptionsEvent.SortSelected(SubscriptionSort.Name))
        first.onEvent(SubscriptionsEvent.PodcastSelected("coding-cat"))

        // 进程被回收后重建：同一个 SavedStateHandle，新的 ViewModel
        val restored = createViewModel(savedStateHandle = handle)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { restored.uiState.collect {} }
        val state = restored.uiState.value
        assertEquals(SubscriptionFilter.Category("科技"), state.filter)
        assertEquals(SubscriptionSort.Name, state.sort)
        assertEquals("coding-cat", state.selectedPodcastId)
        // 科技：代码与咖啡、代码之外、写代码的猫，按拼音
        assertEquals(listOf("代码与咖啡", "代码之外", "写代码的猫"), state.podcasts.map { it.title })
    }

    @Test
    fun selectedPodcastUnsubscribed_paneFallsBackToFirst() = runTest {
        val repo = FakePodcastRepository(SampleLibrary(now))
        val viewModel = createViewModel(repo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.onEvent(SubscriptionsEvent.PodcastSelected("night-radio"))
        assertEquals("night-radio", viewModel.uiState.value.paneSelectedPodcastId)

        repo.unsubscribe("night-radio")

        val state = viewModel.uiState.value
        assertNull(state.selectedPodcastId)              // Compact：回到网格
        assertEquals("coffee-code", state.paneSelectedPodcastId)   // Medium / Expanded：改选第一个
        assertEquals(11, state.podcastCount)
    }

    @Test
    fun filteredOut_selectionHidden_thenBackWhenFilterCleared() = runTest {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.onEvent(SubscriptionsEvent.PodcastSelected("night-radio"))   // 文化
        viewModel.onEvent(SubscriptionsEvent.FilterSelected(SubscriptionFilter.Category("科技")))
        assertNull(viewModel.uiState.value.selectedPodcastId)
        assertEquals("coffee-code", viewModel.uiState.value.paneSelectedPodcastId)

        viewModel.onEvent(SubscriptionsEvent.FilterSelected(SubscriptionFilter.All))
        assertEquals("night-radio", viewModel.uiState.value.selectedPodcastId)

        viewModel.onEvent(SubscriptionsEvent.DetailClosed)
        assertNull(viewModel.uiState.value.selectedPodcastId)
    }

    @Test
    fun refresh_showsIndicatorUntilDone_andIgnoresSecondRequest() = runTest {
        val repo = FakePodcastRepository(SampleLibrary(now))
        val gate = CompletableDeferred<DataResult<Int>>()
        var calls = 0
        val viewModel = createViewModel(repo, refreshRepo = object : PodcastRepository by repo {
            override suspend fun refresh(podcastId: String): DataResult<Int> {
                calls++
                return gate.await()
            }
        })
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.onEvent(SubscriptionsEvent.Refresh)
        assertTrue(viewModel.uiState.value.isRefreshing)
        viewModel.onEvent(SubscriptionsEvent.Refresh)    // 正在刷新：忽略
        assertEquals(4, calls)                          // 12 个节目，最多同时 4 个

        gate.complete(DataResult.Success(0))
        assertFalse(viewModel.uiState.value.isRefreshing)
        assertEquals(12, calls)
    }
}
```

### 7.2 设备（6 个）

**文件**：`app/src/androidTest/java/com/echopod/presentation/feature/subscriptions/SubscriptionsScreenTest.kt`（新建，5 个）

- 用 `createAndroidComposeRule<ComponentActivity>()`：返回键测试要调 `activity.onBackPressedDispatcher`。
- 详情插槽换成 `Text("page:$id")` / `Text("pane:$id")`，只验证显示的是哪个节目。

> 试写踩坑：页头的排序、刷新按钮一开始用 `assertWidthIsAtLeast(48.dp)` 检查，实际是 40.2dp 报错。M3 `IconButton` 的视觉大小就是 40dp，48dp 是触控区（最小触控尺寸在布局外扩），要用 `assertTouchWidthIsEqualTo` / `assertTouchHeightIsEqualTo`。横排项本身 68dp 宽，用 `assertWidthIsAtLeast` 没问题。

```kotlin
package com.echopod.presentation.feature.subscriptions

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.echopod.R
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.common.time.RelativeTime
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.testing.str
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 订阅页（无状态）：直接传状态。详情插槽换成一行文字，只验证"显示的是哪个节目"，
 * 节目详情本身由 PodcastDetailScreenTest 覆盖。
 */
@RunWith(AndroidJUnit4::class)
class SubscriptionsScreenTest {

    // 需要 Activity 的返回键分发器，用 createAndroidComposeRule 而不是 createComposeRule
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<SubscriptionsEvent>()

    private val sample = SubscriptionsUiState(
        isLoading = false,
        podcastCount = 3,
        unplayedCount = 4,
        filters = listOf(
            SubscriptionFilterChip(SubscriptionFilter.All),
            SubscriptionFilterChip(SubscriptionFilter.Updated, count = 2),
            SubscriptionFilterChip(SubscriptionFilter.Category("科技")),
        ),
        podcasts = listOf(
            SubscriptionItem("coffee", "代码与咖啡", null, RelativeTime.HoursAgo(2), hasUpdate = false, unplayedCount = 3, isRefreshFailed = false),
            SubscriptionItem("night", "夜航电台", null, RelativeTime.Yesterday, hasUpdate = true, unplayedCount = 1, isRefreshFailed = false),
            SubscriptionItem("cat", "写代码的猫", null, RelativeTime.Date(11, 12), hasUpdate = false, unplayedCount = 0, isRefreshFailed = true),
        ),
        paneSelectedPodcastId = "coffee",
    )

    private fun setScreen(state: SubscriptionsUiState, layout: NavigationLayout) {
        rule.setContent {
            EchoPodTheme {
                SubscriptionsScreen(
                    state = state,
                    layout = layout,
                    onEvent = { events += it },
                    podcastPage = { id -> Text("page:$id") },
                    podcastPane = { id, modifier -> Text("pane:$id", modifier) },
                )
            }
        }
    }

    @Test
    fun compact_showsStatsGridAndRefreshFailedSubtitle() {
        setScreen(sample, NavigationLayout.BottomBar)

        rule.onNodeWithText(str(R.string.subscriptions_stats, 3, 4)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.subscriptions_filter_updated) + " 2").assertIsDisplayed()
        rule.onNodeWithTag(SubscriptionsGridTag).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.subscriptions_refresh_failed)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.time_yesterday)).assertIsDisplayed()

        rule.onNodeWithText("科技").performClick()
        rule.onNodeWithText("夜航电台").performClick()
        assertEquals(
            listOf(
                SubscriptionsEvent.FilterSelected(SubscriptionFilter.Category("科技")),
                SubscriptionsEvent.PodcastSelected("night"),
            ),
            events,
        )
    }

    @Test
    fun compact_selected_showsDetailInPlace_backClosesIt() {
        setScreen(sample.copy(selectedPodcastId = "night"), NavigationLayout.BottomBar)

        rule.onNodeWithText("page:night").assertIsDisplayed()
        rule.onNodeWithTag(SubscriptionsGridTag).assertDoesNotExist()

        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }

        assertEquals(listOf(SubscriptionsEvent.DetailClosed), events)
    }

    @Test
    fun sortMenu_selectsName() {
        setScreen(sample, NavigationLayout.BottomBar)

        rule.onNodeWithContentDescription(str(R.string.subscriptions_sort)).performClick()
        rule.onNodeWithText(str(R.string.subscriptions_sort_name)).performClick()

        assertEquals(listOf(SubscriptionsEvent.SortSelected(SubscriptionSort.Name)), events)
        rule.onNodeWithText(str(R.string.subscriptions_sort_name)).assertDoesNotExist()   // 菜单已关闭
    }

    @Test
    fun medium_stripSelectionMatchesPane() {
        setScreen(sample.copy(paneSelectedPodcastId = "night"), NavigationLayout.MediumRail)

        rule.onNodeWithTag(SubscriptionsStripTag).assertIsDisplayed()
        rule.onNodeWithText("夜航电台").assertIsSelected()
        rule.onNodeWithText("代码与咖啡").assertIsNotSelected()
        rule.onNodeWithText("pane:night").assertIsDisplayed()

        rule.onNodeWithText("代码与咖啡").performClick()
        assertEquals(listOf(SubscriptionsEvent.PodcastSelected("coffee")), events)
    }

    @Test
    fun medium_stripItemAndHeaderButtons_touchTargetAtLeast48dp() {
        setScreen(sample, NavigationLayout.MediumRail)

        rule.onNodeWithText("夜航电台").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        // M3 图标按钮视觉 40dp，触控区由最小触控尺寸扩到 48dp，要用 assertTouch* 检查
        rule.onNodeWithContentDescription(str(R.string.subscriptions_sort)).assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp)
        rule.onNodeWithContentDescription(str(R.string.subscriptions_refresh)).assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp)
    }
}
```

**文件**：`app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt`（修改，+1 个，改 2 个）

1. 订阅页不再是占位列表。`switchTabs_keepsScrollPosition`、`stateRestoration_keepsTabAndScroll` 改用仍是占位的"我的"页：

```kotlin
    private val home = str(R.string.nav_home)
    private val subscriptions = str(R.string.nav_subscriptions)
    private val profile = str(R.string.nav_profile)

    /** "我的 · 第 n 项"：订阅页第 4 周有了真实内容，切 Tab / 恢复状态的测试改用仍是占位列表的"我的"。 */
    private fun profileItem(n: Int) = str(R.string.placeholder_item, profile, n)
```

两个测试里的 `rule.onNavItem(subscriptions)` 换成 `rule.onNavItem(profile)`，`subscriptionItem(30)` 换成 `profileItem(30)`，其余不变。

2. `TestApp` 传入订阅页 ViewModel，和首页共用 `podcastRepository`：

```kotlin
import com.echopod.presentation.feature.subscriptions.SubscriptionsViewModel

    /** 订阅页 ViewModel：和首页同一个样本仓库。 */
    private fun createSubscriptionsViewModel() = SubscriptionsViewModel(
        observeSubscriptions = ObserveSubscriptionsUseCase(podcastRepository),
        refreshSubscriptions = RefreshSubscriptionsUseCase(podcastRepository),
        clock = Clock.systemDefaultZone(),
        savedStateHandle = SavedStateHandle(),
    )

    // TestApp 的 EchoPodApp(...) 里加一行
                subscriptionsViewModel = { viewModel { createSubscriptionsViewModel() } },
```

3. 新测试：订阅页的单栏详情也隐藏底部栏。

> 试写踩坑：第一版最后断言"12 个节目 · 3 集未听"，实际是 2 集。打开详情会把夜航电台标记为已查看（周二 `MarkPodcastViewedUseCase`），它的未听数清零了。

```kotlin
    @Test
    fun compact_subscriptionDetail_hidesBottomBar_backRestoresGrid() {
        setApp()
        rule.onNavItem(subscriptions).performClick()

        rule.onNodeWithText("夜航电台").performClick()

        // 订阅页内的单栏详情（不是 NavHost 二级页），同样隐藏底部栏
        rule.onNodeWithText(str(R.string.podcast_play_latest)).assertIsDisplayed()
        rule.onNavItem(subscriptions).assertDoesNotExist()

        rule.onNodeWithContentDescription(str(R.string.action_back)).performClick()

        rule.onNavItem(subscriptions).assertIsSelected()
        // 样本里 3 个节目各有 1 集未听；打开过的夜航电台被标记为已查看，剩 2 集
        rule.onNodeWithText(str(R.string.subscriptions_stats, 12, 2)).assertIsDisplayed()
    }
```

`expanded_miniPlayerOnlyInHomePane` 今天**不用改**：Expanded 订阅页暂时是 Medium 布局，外壳在 Expanded 不悬浮迷你播放器，断言"订阅页没有迷你播放器"仍然成立。周四给订阅页加了详情栏再改。

---

## Step 8：验证

### 8.1 自动化

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
./gradlew :app:lintDebug
```

预期：单测 **119**；设备测试 **92**；lint 0 个错误。

### 8.2 人工检查（`Pixel_10_Pro_Fold` 模拟器）

先按周一 8.2 写入种子、`trim-latest`、下拉刷新，让几个节目有未听单集。

| # | 宽度 | 操作 | 预期 |
|---|---|---|---|
| 1 | Compact（`wm size 1080x2424`） | 点底部栏"订阅" | 页头"N 个节目 · N 集未听"；Chip"全部 / 有更新 N / 各分类"；三列网格，有未听的封面右下角有数字 |
| 2 | Compact | 点"有更新"、再点一个分类 | 网格只剩对应节目；页头统计不变 |
| 3 | Compact | 排序 →"名称" | 按拼音排序；菜单是白底（深色下是 `card` 色），当前项右侧品牌色对勾 |
| 4 | Compact | 网格滚到底，点一个节目 | 详情从右侧推入，底部栏消失；返回后网格还在原来的滚动位置，底部栏回来，这个节目的未听徽标消失 |
| 5 | Compact | 打开详情后切到深色模式（Activity 重建） | 仍显示该节目详情，底部栏仍隐藏；返回回到网格 |
| 6 | Compact | 下拉网格；或点刷新按钮 | 品牌色刷新指示器；完成后消失。断网时刷新，失败的节目副标题变成橙色"刷新失败 · 显示缓存"，封面变暗 |
| 7 | Medium（`wm size 1600x2152`） | 点 Rail"订阅" | 横排封面，第一个有品牌色描边；下方白色卡片是它的详情（88 封面横排头部，没有关闭按钮） |
| 8 | Medium | 点另一个横排封面 | 描边移过去，卡片换成该节目；卡片里的单集列表独立滚动 |
| 9 | Medium | 在卡片里取消订阅 | 节目从横排消失，卡片换成第一个节目 |
| 10 | Compact → Medium | Compact 选"科技"并打开一个节目，然后切到 Medium | 筛选仍是"科技"；横排里该节目被选中，卡片是它的详情 |
| 11 | Medium → Compact | Medium 点了某个节目后切回 Compact | 显示该节目的单栏详情（底部栏隐藏），返回回到网格 |
| 12 | 删除全部订阅（或清数据） | 打开订阅页 | 页头只有"订阅"、"0 个节目 · 0 集未听"，下面是导入引导；点"导入播客"弹出导入对话框 |

第 10、11 步是周四"折叠连续性"的一部分，今天先确认选中、筛选在 Compact 和 Medium 之间是同一份。

试写截图：

![周三：Compact 订阅网格（第 1 步）](../assets/week-04-subscriptions-wednesday-compact.png)

![周三：Medium 横排封面 + 内嵌详情（第 7 步）](../assets/week-04-subscriptions-wednesday-medium.png)

种子只有 3 个节目，所以网格只有一行。Compact 截图是 `trim-latest` + 点刷新之后，三个节目各有 1 集未听；Medium 截图前在 Compact 里打开过 Micro Cosmos，进入 Medium 时又默认显示了城市漫游者，这两个被标记为已查看，所以页头变成"1 集未听"，横排里只有 Code & Coffee 还有圆点。分类是种子 feed 里的英文 `itunes:category`（Science、Society & Culture、Technology），真实中文节目会显示中文分类。

### 8.3 周四的依赖先验证

计划要求今天下班前在临时分支上加 `adaptive-layout` / `adaptive-navigation`，写一个最小的 `ListDetailPaneScaffold` 编译验证。

试写结果（2026-12-10，Google Maven 上的稳定版）：

| 版本 | 结果 |
|---|---|
| 1.3.0（最新稳定版） | 编不过：`checkDebugAarMetadata` 报要求 `compileSdk` ≥ 37、AGP ≥ 9.1.0 |
| 1.2.0 | 能编过，但会把 Compose `ui` / `foundation` 从 BOM 的 **1.8.2** 顶到 **1.9.0**（`./gradlew :app:dependencies --configuration debugRuntimeClasspath` 可以看到 `1.8.2 -> 1.9.0`） |
| **1.1.0** | 能编过，Compose 仍是 1.8.2；和已有的 `adaptive` 同一版本号 |

**周四用 1.1.0。** 1.2.0 等于顺带升级了整个 Compose UI，超出"加一个库"的范围，要升也应该和 BOM 一起升、单独提交、单独跑一遍全部设备测试。`ListDetailPaneScaffold`、`rememberListDetailPaneScaffoldNavigator`、`AnimatedPane` 在 1.1.0 里都有（仍标着 `@ExperimentalMaterial3AdaptiveApi`），最小写法：

```kotlin
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun AdaptiveCheck() {
    val navigator = rememberListDetailPaneScaffoldNavigator<String>()
    ListDetailPaneScaffold(
        directive = navigator.scaffoldDirective,
        value = navigator.scaffoldValue,
        listPane = { AnimatedPane { Text("list") } },
        detailPane = { AnimatedPane { Text("detail") } },
    )
}
```

验证完把这个文件删掉，依赖的改动留到周四第一个提交（`build:引入 material3 adaptive 布局库`）。

---

## 提交顺序一览

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `feat(subscriptions):订阅页状态与 ViewModel` | Step 1、Step 2 的文件 | 编译通过；`SubscriptionsUiStateMapperTest`、`SubscriptionsViewModelTest` 可以先跑（放进这个提交也行） |
| 2 | `refactor(home):空状态挪到 common` | Step 3 的文件 | 编译通过，首页外观不变 |
| 3 | `feat(subscriptions):订阅页 Compact 与 Medium` | Step 4–6 的文件、`strings.xml` | 8.2 全部 |
| 4 | `test(subscriptions):订阅页测试` | Step 7 的文件 | 单测 119、设备测试 92 |

提交 3 之后、提交 4 之前，`EchoPodAppTest` 里两个依赖占位列表的测试会失败（订阅页不再有"订阅 · 第 n 项"）。介意的话把 Step 7 对 `EchoPodAppTest` 的修改并进提交 3。

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| 订阅页每选一个节目就多一个 `PodcastDetailViewModel`，留在订阅页的返回栈条目里 | 和首页 Expanded 右栏一样（周二风险表）：几个 Flow 的开销，订阅页条目销毁时一起清除 |
| 同一个节目取消订阅后重新导入，再在订阅页选中它，旧的 `PodcastDetailViewModel` 还处于"已关闭"状态，会立刻关掉 | 只有不离开订阅页、取消订阅后马上重新导入同一个节目才会遇到。第 5 周 `PodcastDetailViewModel` 加"重新订阅"时，在节目重新出现时清掉 `isClosed` |
| 外壳的 `subscriptionDetailVisible` 和订阅页的选中状态是两份 | 只有订阅页写它，`LaunchedEffect` + `onDispose` 保证进出时都同步；`compact_subscriptionDetail_hidesBottomBar_backRestoresGrid` 覆盖了进出 |
| **Medium 卡片默认显示第一个节目，也会把它标记为已查看**：只是切到订阅 Tab，第一个节目（默认排序下正是最新更新的那个）的圆点和未听数就没了。试写截图时发现 | 今天先接受。周四 Expanded 也有"默认选第一个"，一起改：只有用户点选（`selectedPodcastId` 不为 null）时才标记已查看，见 [week-04-subscriptions-thursday.md](week-04-subscriptions-thursday.md) |
| 节目很多时横排封面很长 | `LazyRow`，只组合可见项；周四 Expanded 改成竖向列表 |

---

## 下一步（本文档之外）

周四：订阅页 Expanded 双栏（`ListDetailPaneScaffold`）、`PodcastListItem`、迷你播放器停靠在订阅页详情栏底部，以及折叠 / 展开连续性测试。见 [week-04-subscriptions-thursday.md](week-04-subscriptions-thursday.md)。
