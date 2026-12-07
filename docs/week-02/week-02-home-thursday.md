# EchoPod 编码步骤：第 2 周周四 · 首页 Expanded —— 双栏、详情栏迷你播放器、新单集圆点

> 架构：Clean Architecture + MVVM ｜ UI：Jetpack Compose + Material 3
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 2 周周四 · 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 5（首页部分）
>
> 前置文档：[week-02-home-wednesday.md](week-02-home-wednesday.md)（`layout` 参数、宽版继续收听卡片、搜索框、订阅网格、Medium 首页）
>
> **验证情况**：2026-12-01 在项目副本中按本文代码完整试写了一遍。你的工作区只多了本文和一张截图。
> - `assembleDebug` 通过。
> - `testDebugUnitTest` 共 **45** 个通过：周三 44 个 + `HomeViewModelTest` 1 个；`MiniPlayerStyleTest` 多一条断言，用例数不变。
> - `connectedDebugAndroidTest` 在 `Pixel_10_Pro_Fold` 模拟器（API 37）上 **42** 个全部通过：周三 38 个 + `HomeScreenTest` 4 个；`EchoPodAppTest` 的 `expanded_hidesMiniPlayer` 改写为 `expanded_miniPlayerOnlyInHomePane`，数量不变。
> - 840×704dp 窗口下的效果见 Step 7 末尾截图。
>
> **2026-12-07 更新**：实现时追加了"页头固定"（设计决定第 15、16 条）。Step 6 与 Step 8.2 的完整代码已经换成当前文件，UI 测试变为 **43** 个（多了 `loadingThenLoaded_startsAtTop`）。

---

## 0. 现状与目标

**已完成：** Compact、Medium 首页（周二、周三）。目前窗口 ≥ 840dp（Expanded）时也显示 Medium 排版；外壳在 Expanded 不显示迷你播放器（`miniPlayerStyleFor` 返回 null，"由双栏详情栏负责"，一直没有接上）。

**本日要做：** 首页在 Expanded（≥ 840dp，折叠屏展开横持、平板）下按 [03-首页-横向.png](../../EchoPod-设计稿/PNG/02-折叠屏/03-首页-横向.png) 做成双栏。尺寸以 `FoldHomeLandscape.dc.html` 为准。

1. 状态：最新更新的单集加"新单集"标记，首页状态加"N 集未听"计数，加"播放这一集"事件（Step 1）。
2. 文案 2 条（Step 2）。
3. designsystem：`EpisodeListItem` 支持新单集圆点；宽版继续收听卡片加紧凑尺寸 `WideCardSize.Dense`（Step 3）。
4. 迷你播放器新增 `MiniPlayerStyle.Pane`（描边、放在详情栏底部）（Step 4）。
5. 首页宽屏小组件：搜索框宽度交给调用方，订阅网格支持多行（Step 5）。
6. `HomeTwoPane`（左栏 + 右栏详情栏），`HomeScreen` 按 `layout` 分到单栏 / 双栏（Step 6）。
7. 外壳 → 导航 → 首页传入"详情栏迷你播放器"（Step 7）。
8. 测试：ViewModel 单测 1 个、`HomeScreenTest` 5 个、`EchoPodAppTest` 改 1 个（Step 8）。
9. （12/07 追加）页头固定：Compact / Medium 的 `HomeHeader`、Expanded 左栏的标题 + 搜索框都放进 `Scaffold` 的 `topBar`，不随列表滚动（Step 6）。

**不做（周五）：** 书本模式（半开、竖向铰链）时分隔线对齐铰链；三种宽度浅 / 深色对照与折叠连续性验收。

**不做（以后）：** 右栏播放键真正播放（阶段 4）；订阅等其他页面的双栏和详情栏迷你播放器（第 3 周起各页面自己接）。

**完成标准：**

1. `assembleDebug`、`testDebugUnitTest` 通过（45 个）。
2. `connectedDebugAndroidTest` 43 个全部通过。
3. 模拟器窗口 ≥ 840dp 时，首页与 [03-首页-横向.png](../../EchoPod-设计稿/PNG/02-折叠屏/03-首页-横向.png) 一致：
   - 左栏：EchoPod + 日期，下面整宽搜索框，继续收听（紧凑宽卡片，"剩余 23 分"），我的订阅 4 列 × 2 行；
   - 右栏：`card` 底，"最新更新 · 3 集未听"，单集行带新单集圆点、描边播放键和分隔线；
   - 迷你播放器在右栏底部，描边、无投影，只有播放 / 暂停。
4. 三种宽度下页头都固定在顶部，只有下面的区块滚动；冷启动时列表从顶部开始。

### 设计决定

| # | 决定 | 原因 |
|---|---|---|
| 1 | 双栏用 `Row` + 两个 `LazyColumn`，不用 `ListDetailPaneScaffold` | AGENTS.md 要求 Expanded 用 `ListDetailPaneScaffold`，它面向"列表选中一项 → 详情显示这一项"。首页右栏是固定的"最新更新"，没有选中关系，也不需要返回栈。订阅页（第 3 周）点节目看详情才是真正的列表-详情，到时候用 `ListDetailPaneScaffold` |
| 2 | 左右栏按设计稿 392 : 360 的比例切分，不写死 392 | 设计稿是 840dp 窗口。平板 1200dp 时左栏写死 392，右栏会变得很宽；按比例两栏一起变宽。周五再加"书本模式对齐铰链" |
| 3 | 两个列表状态都在 `HomeScreen` 开头、分支之前创建 | 折叠 / 展开时 `HomeScreen` 在单栏、双栏之间切换。状态在分支外，切换后两个 `LazyColumn` 拿到的还是同一个状态对象，滚动位置靠 item key 对上（单栏和左栏都有 `continue`、`subscriptions`；页头固定后两边的列表里都没有 `header` 了）。写在分支里面，每次切换都会回到顶部 |
| 4 | 迷你播放器由外壳**传给**首页（`paneMiniPlayer: @Composable (Modifier) -> Unit`），首页只决定放在哪 | 播放状态在外壳的 `MainShellViewModel`，首页不该依赖它。外壳传一个"画迷你播放器"的函数（没有在播时为 null），首页在右栏底部调用。Compact / Medium 仍由外壳悬浮，不受影响 |
| 5 | 新增 `MiniPlayerStyle.Pane`（64 高、圆角 16、`background` 底 + 1dp `outline` 描边、无投影、外边距 12、只有播放 / 暂停），`miniPlayerStyleFor(ExpandedRail)` 仍返回 null | 设计稿右栏是 `card` 底，卡片投影在白底上看不出来，所以改用描边。`miniPlayerStyleFor` 表示"外壳悬浮用哪种"，Expanded 仍然不悬浮 |
| 6 | 订阅页等其他页面在 Expanded 下**暂时没有**迷你播放器 | 和现在一样（外壳从来没在 Expanded 显示过）。各页面做双栏时接 `paneMiniPlayer`，`EchoPodNavHost` 的参数已经准备好 |
| 7 | "新单集" = 节目有更新 + 是节目最新的一集 + 没听过；右栏标题旁"3 集未听"是它的数量 | 设计稿圆点正好落在代码与咖啡、城市漫游者、夜航电台的最新一集上，共 3 集。现在没有"上次查看时间"，阶段 10（后台刷新）记录每次刷新带来的单集后，改成"上次查看之后发布的单集" |
| 8 | 新单集圆点只在 Expanded 显示，Compact、Medium 不显示 | 对照 `Main.dc.html`、`FoldHome.dc.html`：只有订阅封面有圆点，单集没有 |
| 9 | 圆点用 `EpisodeListItemState.isNew` 加在 designsystem 组件里，读屏通过 `stateDescription` 读"新单集" | 节目详情（第 4 周）也会标新单集；圆点是装饰，不加文字说明的话读屏用户无从知道 |
| 10 | 右栏单集的播放键发新事件 `HomeEvent.PlayEpisodeClicked`，`HomeRoute` 暂不处理 | 和"继续播放"一样，阶段 4 接入播放后由 ViewModel / 播放 UseCase 处理 |
| 11 | 宽版继续收听卡片加 `size: WideCardSize`（`Regular` / `Dense`），不新建第三个卡片 | 布局完全相同，只有尺寸不同（封面 108 → 84、内边距 18 → 14、播放键 56 → 48、标题 18 → 16）。Expanded 的剩余时间用短格式"剩余 23 分"（复用 `home_episode_remaining`） |
| 12 | 左栏字号沿用现有排版令牌，比设计稿大 1–2sp：标题 26 → 28、区块标题 16 → 18、订阅名 12 → 13、单集标题 14 → 15 | 不为一个断点新增排版样式；视觉差别很小，周五对照时确认可以接受 |
| 13 | Expanded 不加系统栏留白 | 外壳的"纸面"已经避开系统栏并消费了 insets（`EchoPodAppShell.contentAreaModifier`） |
| 14 | 没有订阅时：左栏显示导入引导，右栏只有空白的 `card` 底 | 结构不变，避免空状态 ↔ 有数据时布局跳动；导入第一个节目后右栏直接出现单集 |
| 15 | （12/07 追加）页头固定：Compact / Medium 的 `HomeHeader`、Expanded 左栏的 `HomeTitle` + 搜索框放进 `Scaffold(topBar = …)`，下面的区块在 `LazyColumn` 里滚动。`Scaffold` 用透明底（`containerColor = Color.Transparent`）、`contentWindowInsets = WindowInsets(0)` | 搜索、导入始终可点。单栏的状态栏留白随页头一起固定（`statusBarsPadding()`），滚动后内容不再压到状态栏下面，顺带解决了周五差异表第 7 条。底色继续由外壳的"纸面"提供，insets 由页面自己处理，不让 `Scaffold` 再加一层 |
| 16 | （12/07 追加）单栏列表底部的导航栏留白写进 `contentPadding`，不再做成 `bottom-inset` item | `LazyColumn` 恢复滚动位置时，会盯住第一个可见 item 的 key，让它保持在原位。页头移出列表后，加载中列表里只剩 `bottom-inset` 这一项；数据到达后各区块插在它前面，列表就直接停在了最底部。改成 `contentPadding` 后，加载中列表为空，没有需要保持位置的项，数据到达后从顶部开始显示。回归测试：`loadingThenLoaded_startsAtTop` |

---

## 0.1 文件位置一览（新建 / 修改哪些文件、放在哪个包）

```text
app/src/
├── main/
│   ├── java/com/echopod/
│   │   ├── core/designsystem/component/
│   │   │   ├── EpisodeListItem.kt            # 修改：isNew 圆点 + 读屏（Step 3）
│   │   │   └── ContinueListeningCard.kt      # 修改：WideCardSize.Regular / Dense（Step 3）
│   │   └── presentation/
│   │       ├── feature/home/
│   │       │   ├── HomeUiState.kt            # 修改：newEpisodeCount、isNew、PlayEpisodeClicked（Step 1）
│   │       │   ├── HomeUiStateMapper.kt      # 修改：新单集规则（Step 1）
│   │       │   ├── HomeWideComponents.kt     # 修改：搜索框宽度、SubscriptionGrid 多行（Step 5）
│   │       │   ├── HomeTwoPane.kt            # 新建：Expanded 双栏（Step 6）
│   │       │   ├── HomeScreen.kt             # 修改：单栏 / 双栏分支，Expanded 预览（Step 6）
│   │       │   └── HomeRoute.kt              # 修改：paneMiniPlayer、PlayEpisodeClicked（Step 7）
│   │       ├── navigation/EchoPodNavHost.kt  # 修改：paneMiniPlayer + 右栏留白（Step 7）
│   │       └── shell/
│   │           ├── MiniPlayerStyle.kt        # 修改：Pane 样式（Step 4）
│   │           ├── MiniPlayer.kt             # 修改：描边外观 + Pane 预览（Step 4）
│   │           └── EchoPodApp.kt             # 修改：构造 paneMiniPlayer（Step 7）
│   └── res/values/strings.xml                # 修改：新增 2 条（Step 2）
├── test/java/com/echopod/presentation/
│   ├── feature/home/HomeViewModelTest.kt     # 修改：新增 1 个（Step 8）
│   └── shell/MiniPlayerStyleTest.kt          # 修改：Pane 留白断言（Step 8）
└── androidTest/java/com/echopod/presentation/
    ├── feature/home/HomeScreenTest.kt        # 修改：新增 Expanded 用例 4 个（Step 8）
    └── shell/EchoPodAppTest.kt               # 修改：Expanded 迷你播放器用例改写（Step 8）
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `HomeUiState.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeUiState.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 1 |
| `HomeUiStateMapper.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeUiStateMapper.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 1 |
| `strings.xml` | `app/src/main/res/values/strings.xml` | —（资源文件） | 修改 | Step 2 |
| `EpisodeListItem.kt` | `app/src/main/java/com/echopod/core/designsystem/component/EpisodeListItem.kt` | `com.echopod.core.designsystem.component` | 修改 | Step 3 |
| `ContinueListeningCard.kt` | `app/src/main/java/com/echopod/core/designsystem/component/ContinueListeningCard.kt` | `com.echopod.core.designsystem.component` | 修改 | Step 3 |
| `MiniPlayerStyle.kt` | `app/src/main/java/com/echopod/presentation/shell/MiniPlayerStyle.kt` | `com.echopod.presentation.shell` | 修改 | Step 4 |
| `MiniPlayer.kt` | `app/src/main/java/com/echopod/presentation/shell/MiniPlayer.kt` | `com.echopod.presentation.shell` | 修改 | Step 4 |
| `HomeWideComponents.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeWideComponents.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 5 |
| `HomeTwoPane.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeTwoPane.kt` | `com.echopod.presentation.feature.home` | 新建 | Step 6 |
| `HomeScreen.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeScreen.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 6 |
| `HomeRoute.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeRoute.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 7 |
| `EchoPodNavHost.kt` | `app/src/main/java/com/echopod/presentation/navigation/EchoPodNavHost.kt` | `com.echopod.presentation.navigation` | 修改 | Step 7 |
| `EchoPodApp.kt` | `app/src/main/java/com/echopod/presentation/shell/EchoPodApp.kt` | `com.echopod.presentation.shell` | 修改 | Step 7 |
| `HomeViewModelTest.kt` | `app/src/test/java/com/echopod/presentation/feature/home/HomeViewModelTest.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 8 |
| `MiniPlayerStyleTest.kt` | `app/src/test/java/com/echopod/presentation/shell/MiniPlayerStyleTest.kt` | `com.echopod.presentation.shell` | 修改 | Step 8 |
| `HomeScreenTest.kt` | `app/src/androidTest/java/com/echopod/presentation/feature/home/HomeScreenTest.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 8 |
| `EchoPodAppTest.kt` | `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt` | `com.echopod.presentation.shell` | 修改 | Step 8 |

**为什么这样放：**

- **`HomeTwoPane.kt` 单独一个文件**：`HomeScreen.kt` 已经有单栏的全部区块和三组预览。双栏的两个栏各自是一个函数，放在一起更好读。它和 `HomeScreen` 同包，用 `internal` 共享 `HomeTitle`、`HomeEmptyState`、`toCardState()`、`toItemState()`。
- **`MiniPlayerStyle.Pane` 在 shell**：迷你播放器整个属于外壳；首页只拿到一个画好它的函数，不 import shell 包里的任何东西。

---

## Step 0：开工前

1. 周三的改动全部提交（[week-02-home-wednesday.md](week-02-home-wednesday.md) 提交 1–3），`testDebugUnitTest` 44 个、`connectedDebugAndroidTest` 38 个通过。
2. 对照设计稿：
   - 浅色：[03-首页-横向.png](../../EchoPod-设计稿/PNG/02-折叠屏/03-首页-横向.png)
   - 深色：[25-首页-深色-横向.png](../../EchoPod-设计稿/PNG/02-折叠屏/25-首页-深色-横向.png)
   - 尺寸：`EchoPod-设计稿/源文件（Claude设计稿HTML）/FoldHomeLandscape.dc.html`

   | 浅色 | 深色 |
   |---|---|
   | ![03-首页-横向](../../EchoPod-设计稿/PNG/02-折叠屏/03-首页-横向.png) | ![25-首页-深色-横向](../../EchoPod-设计稿/PNG/02-折叠屏/25-首页-深色-横向.png) |

   本日涉及的 HTML 源文件：

   | 文件 | 用途 |
   |---|---|
   | [FoldHomeLandscape.dc.html](../../EchoPod-设计稿/源文件（Claude设计稿HTML）/FoldHomeLandscape.dc.html) | Expanded 首页浅色：左右栏、紧凑继续收听卡片、订阅 4×2、右栏单集与迷你播放器的所有尺寸（下表数值的来源） |
   | [FoldHomeDarkLandscape.dc.html](../../EchoPod-设计稿/源文件（Claude设计稿HTML）/FoldHomeDarkLandscape.dc.html) | Expanded 首页深色 |
   | [FoldHome.dc.html](../../EchoPod-设计稿/源文件（Claude设计稿HTML）/FoldHome.dc.html) | Medium 首页：`WideCardSize.Regular` 的尺寸；确认单集没有新单集圆点（设计决定第 8 条） |
   | [Main.dc.html](../../EchoPod-设计稿/源文件（Claude设计稿HTML）/Main.dc.html) | Compact 首页：确认单集没有新单集圆点（设计决定第 8 条） |

   > 周五的书本模式（分隔线对齐铰链）参照 [12-半折叠-书本模式播放器（竖向）.png](../../EchoPod-设计稿/PNG/02-折叠屏/12-半折叠-书本模式播放器（竖向）.png) 和 [01-折叠屏适配规则.png](../../EchoPod-设计稿/PNG/02-折叠屏/01-折叠屏适配规则.png)，本日不做。

   从 HTML 读出的数值（窗口 840×704）：

   | 元素 | 数值 |
   |---|---|
   | 外壳 | Rail 80（透明）；纸面外边距 8、圆角 24（外壳已实现） |
   | 左栏 | 宽 392、`background` 底；内边距 上 18 / 左右 16；各块间距 16；区块标题与内容 10 |
   | 搜索框 | 整宽、高 48、圆角 24 |
   | 继续收听 | 圆角 20、内边距 14、间距 14；封面 84；标题 15 / 600；"剩余 23 分"；播放键 48、图标 20 |
   | 我的订阅 | 4 列 × 2 行；列间距 10、行间距 12；标题 12 / 500 |
   | 右栏 | `card` 底、左侧 1px `outline` 分隔线；内边距 上 20 / 左右 20；标题 18 / 600 + 右侧"3 集未听" 13 |
   | 单集行 | 上下内边距 10、行间 1px 分隔线；封面 52；标题 14 / 600（两行）；元信息前 7dp 更新圆点；描边播放键 40 |
   | 迷你播放器 | 距右栏左右下各 12；高 64、圆角 16、`background` 底 + 1px `outline`；封面 44；副标题"夜航电台 · 1.2x"；只有暂停键 |

---

## Step 1：状态与新单集规则

### 1.1 `HomeUiState`

> **文件**：修改 `app/src/main/java/com/echopod/presentation/feature/home/HomeUiState.kt`，`package com.echopod.presentation.feature.home`

四处新增：

```kotlin
// 1) HomeUiState 的 KDoc，在 @param updatedPodcastCount 下面
 * @param newEpisodeCount Expanded 详情栏标题右侧"N 集未听"：最新更新里 [HomeEpisode.isNew] 的数量。

// 2) HomeUiState，在 updatedPodcastCount 后面
    val newEpisodeCount: Int = 0,

// 3) HomeEpisode 的 KDoc 末尾加一行，status 后面加字段（有默认值，已有的构造不用改）
 * @param isNew 新单集（Expanded 元信息前的更新圆点）：节目有更新、这一集是节目最新的一集、还没听过。
    val isNew: Boolean = false,

// 4) HomeEvent，在 TogglePlayClicked 后面
    data class PlayEpisodeClicked(val episodeId: String) : HomeEvent
```

### 1.2 `HomeUiStateMapper`

> **文件**：修改 `app/src/main/java/com/echopod/presentation/feature/home/HomeUiStateMapper.kt`，`package com.echopod.presentation.feature.home`

`buildHomeUiState` 改成先映射单集、再数新单集：

```kotlin
): HomeUiState {
    val episodes = latestEpisodes.map { it.toHomeEpisode(now, zone) }
    return HomeUiState(
        isLoading = false,
        today = now.atZone(zone).toLocalDate(),
        updatedPodcastCount = subscriptions.count { it.hasNewEpisodes },
        newEpisodeCount = episodes.count { it.isNew },
        continueListening = continueListening?.toContinueListening(),
        subscriptions = subscriptions.map { HomeSubscription(it.id, it.title, it.hasNewEpisodes) },
        latestEpisodes = episodes,
    )
}
```

`toHomeEpisode` 的 `HomeEpisode(...)` 末尾加 `isNew = isNewEpisode(),`，函数后面新增：

```kotlin
/**
 * 新单集：节目有更新，这一集就是节目最新的一集（发布时间 = 节目的 `lastUpdatedAt`），而且还没听过。
 *
 * 现在没有"上次查看时间"，只能把"节目最新一集"当作新单集；阶段 10（后台刷新）记录每次刷新带来的单集后再改。
 */
private fun EpisodeWithPodcast.isNewEpisode(): Boolean =
    podcast.hasNewEpisodes &&
        episode.progress == null &&
        !episode.publishedAt.isBefore(podcast.lastUpdatedAt)
```

用 `!isBefore` 而不是 `==`：RSS 里同一节目可能有两集同一时刻发布，两集都算新单集。

---

## Step 2：文案

> **文件**：修改 `app/src/main/res/values/strings.xml`，在 `home_episode_meta_short` 后面加 2 条：

```xml
    <string name="home_new_episode_count">%1$d 集未听</string>
    <string name="episode_status_new">新单集</string>
```

- `home_new_episode_count`：右栏标题旁的计数。
- `episode_status_new`：新单集圆点的读屏文字。

---

## Step 3：designsystem 组件

### 3.1 `EpisodeListItem` 新单集圆点

> **文件**：修改 `app/src/main/java/com/echopod/core/designsystem/component/EpisodeListItem.kt`，`package com.echopod.core.designsystem.component`

```kotlin
// 1) import
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

// 2) EpisodeListItemState：KDoc 加一行，末尾加字段
 * @param isNew 新单集：元信息前显示 7dp 更新圆点（Expanded 首页详情栏）。
    val isNew: Boolean = false,

// 3) 常量
private val NewDotSize = 7.dp

// 4) EpisodeListItem 里：取文案，整行加 stateDescription
    val newText = stringResource(R.string.episode_status_new)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics { if (state.isNew) stateDescription = newText }   // 圆点是装饰，读屏读"新单集"
            .padding(vertical = 6.dp),
        // …

// 5) 元信息那一行，EpisodeStatusLabel 前面
                if (state.isNew) {
                    Box(
                        Modifier
                            .size(NewDotSize)
                            .background(colors.updateDot, CircleShape),
                    )
                }
                EpisodeStatusLabel(state.status)
```

预览里在"东京下町散步指南"后面加一条新单集示例：

```kotlin
        EpisodeListItem(
            state = EpisodeListItemState("第 88 期：凌晨三点的发布清单", "夜航电台", "夜航电台 · 昨天 · 52 分钟", isNew = true),
            onClick = {},
            trailing = { EpisodePlayButton(onClick = {}) },
        )
```

### 3.2 宽版继续收听卡片的紧凑尺寸

> **文件**：修改 `app/src/main/java/com/echopod/core/designsystem/component/ContinueListeningCard.kt`，`package com.echopod.core.designsystem.component`

改了什么：

1. 删掉 `WideCardShape`，新增 `enum class WideCardSize`（圆角、内边距、间距、封面、播放键、播放图标六个尺寸）。
2. `ContinueListeningWideCard` 加参数 `size: WideCardSize = WideCardSize.Regular`，尺寸都从它取。标题 `Regular` 用 `titleLarge`、`Dense` 用 `titleMedium`；进度行上间距 10 / 8。
3. 预览在宽版下面加一张 `Dense`（宽 360，"剩余 23 分"）。
4. 新增 `import androidx.compose.foundation.layout.width`。

周三调用 `ContinueListeningWideCard` 的地方不传 `size`，行为不变。

完整文件：

```kotlin
package com.echopod.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.core.designsystem.theme.tabularNumbers

/**
 * 继续收听卡片的显示数据，文字都由调用方格式化好。
 *
 * @param source "夜航电台 · 第 87 期"。
 * @param remaining "剩余 23 分钟"。
 * @param time "38:12 / 61:05"。
 */
@Immutable
data class ContinueListeningState(
    val podcastTitle: String,
    val source: String,
    val title: String,
    val remaining: String,
    val progress: Float,
    val time: String,
    val isPlaying: Boolean,
)

private val CardShape = RoundedCornerShape(20.dp)
private val CardElevation = 4.dp

/**
 * 首页"继续收听"卡片。
 *
 * 设计稿：Main.dc.html。`card` 底、圆角 20、内边距 16、上下两部分间距 14、`shadow` 投影。
 * 上部（封面 76 + 来源 / 标题 / 剩余）整体点击 → [onOpen]；
 * 下部：进度条（4dp，占满剩余宽度）+ 时间（等宽数字）+ 48dp 播放键 → [onTogglePlay]。
 */
@Composable
fun ContinueListeningCard(
    state: ContinueListeningState,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(CardElevation, CardShape, ambientColor = colors.shadow, spotColor = colors.shadow)
            .background(colors.card)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PodcastCover(title = state.podcastTitle, modifier = Modifier.size(76.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = state.source,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = state.title,
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = state.remaining,
                    modifier = Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.brand,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            EchoPodProgressBar(progress = state.progress, modifier = Modifier.weight(1f))
            Text(
                text = state.time,
                style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                color = colors.textSecondary,
            )
            PlayToggleButton(isPlaying = state.isPlaying, onClick = onTogglePlay, size = 48.dp, iconSize = 20.dp)
        }
    }
}

/**
 * 宽版卡片的两种尺寸。
 * - [Regular]：Medium 首页（FoldHome.dc.html）。
 * - [Dense]：Expanded 首页左栏（FoldHomeLandscape.dc.html），栏宽只有 392，封面、间距、标题都缩小。
 */
enum class WideCardSize(
    val cornerRadius: Dp,
    val padding: Dp,
    val spacing: Dp,
    val coverSize: Dp,
    val playButtonSize: Dp,
    val playIconSize: Dp,
) {
    Regular(cornerRadius = 24.dp, padding = 18.dp, spacing = 18.dp, coverSize = 108.dp, playButtonSize = 56.dp, playIconSize = 22.dp),
    Dense(cornerRadius = 20.dp, padding = 14.dp, spacing = 14.dp, coverSize = 84.dp, playButtonSize = 48.dp, playIconSize = 20.dp),
}

/**
 * 宽屏"继续收听"卡片（Medium 首页、Expanded 首页左栏）。
 *
 * `card` 底、单行排列：封面 + 来源 / 标题 / 进度条与剩余时间 + 圆形播放键，尺寸见 [WideCardSize]。
 * 宽屏不显示"38:12 / 61:05"，[ContinueListeningState.time] 不用；剩余时间直接显示 [ContinueListeningState.remaining]
 * （Medium"剩余 23 分钟"，Expanded"剩余 23 分"，由调用方格式化）。
 * 封面与文字整体点击 → [onOpen]；播放键 → [onTogglePlay]。
 */
@Composable
fun ContinueListeningWideCard(
    state: ContinueListeningState,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier,
    size: WideCardSize = WideCardSize.Regular,
) {
    val colors = EchoPodTheme.colors
    val shape = RoundedCornerShape(size.cornerRadius)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(CardElevation, shape, ambientColor = colors.shadow, spotColor = colors.shadow)
            .background(colors.card)
            .padding(size.padding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(size.spacing),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(size.spacing),
        ) {
            PodcastCover(title = state.podcastTitle, modifier = Modifier.size(size.coverSize))
            Column(Modifier.weight(1f)) {
                Text(
                    text = state.source,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = state.title,
                    modifier = Modifier.padding(top = 4.dp),
                    style = if (size == WideCardSize.Regular) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.padding(top = if (size == WideCardSize.Regular) 10.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    EchoPodProgressBar(progress = state.progress, modifier = Modifier.weight(1f))
                    Text(
                        text = state.remaining,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.brand,
                    )
                }
            }
        }
        PlayToggleButton(
            isPlaying = state.isPlaying,
            onClick = onTogglePlay,
            size = size.playButtonSize,
            iconSize = size.playIconSize,
        )
    }
}

/** `brand` 圆形播放 / 暂停键，两种卡片共用；尺寸都不小于 48dp。 */
@Composable
private fun PlayToggleButton(isPlaying: Boolean, onClick: () -> Unit, size: Dp, iconSize: Dp) {
    val colors = EchoPodTheme.colors
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(colors.brand)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
            contentDescription = stringResource(if (isPlaying) R.string.player_pause else R.string.player_resume),
            modifier = Modifier.size(iconSize),
            tint = colors.onBrand,
        )
    }
}

// ---- 预览：与 01-首页.png、02-展开-竖向首页（Medium）.png"继续收听"对比 ----

private val PreviewState = ContinueListeningState(
    podcastTitle = "夜航电台",
    source = "夜航电台 · 第 87 期",
    title = "在深夜写代码的人，都在想些什么",
    remaining = "剩余 23 分钟",
    progress = 0.62f,
    time = "38:12 / 61:05",
    isPlaying = false,
)

@Composable
private fun ContinueListeningCardPreviewContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .padding(16.dp),
    ) {
        ContinueListeningCard(state = PreviewState, onOpen = {}, onTogglePlay = {})
    }
}

@Composable
private fun ContinueListeningWideCardPreviewContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .padding(24.dp),
    ) {
        ContinueListeningWideCard(state = PreviewState, onOpen = {}, onTogglePlay = {})
        ContinueListeningWideCard(
            state = PreviewState.copy(remaining = "剩余 23 分"),
            onOpen = {},
            onTogglePlay = {},
            modifier = Modifier
                .padding(top = 24.dp)
                .width(360.dp),
            size = WideCardSize.Dense,
        )
    }
}

@Preview(name = "ContinueListeningCard · Light", widthDp = 390)
@Composable
private fun ContinueListeningCardLightPreview() {
    EchoPodTheme(darkTheme = false) { ContinueListeningCardPreviewContent() }
}

@Preview(name = "ContinueListeningCard · Dark", widthDp = 390)
@Composable
private fun ContinueListeningCardDarkPreview() {
    EchoPodTheme(darkTheme = true) { ContinueListeningCardPreviewContent() }
}

@Preview(name = "ContinueListeningWideCard · Light", widthDp = 616)
@Composable
private fun ContinueListeningWideCardLightPreview() {
    EchoPodTheme(darkTheme = false) { ContinueListeningWideCardPreviewContent() }
}

@Preview(name = "ContinueListeningWideCard · Dark", widthDp = 616)
@Composable
private fun ContinueListeningWideCardDarkPreview() {
    EchoPodTheme(darkTheme = true) { ContinueListeningWideCardPreviewContent() }
}
```

---

## Step 4：详情栏迷你播放器样式

### 4.1 `MiniPlayerStyle`

> **文件**：修改 `app/src/main/java/com/echopod/presentation/shell/MiniPlayerStyle.kt`，`package com.echopod.presentation.shell`

改了什么：构造参数末尾加 `outlined: Boolean = false`（Compact、Medium 不用改）；新增 `Pane`；更新 `reservedHeight`、`miniPlayerStyleFor` 的 KDoc。

完整文件：

```kotlin
package com.echopod.presentation.shell

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.core.adaptive.NavigationLayout

/**
 * 迷你播放器的两种尺寸规格（数值取自 Main.dc.html / FoldHome.dc.html）。
 *
 * @property height 卡片高度。
 * @property cornerRadius 卡片圆角。
 * @property coverSize 封面边长。
 * @property paddingStart 卡片左内边距。
 * @property paddingEnd 卡片右内边距。
 * @property spacing 子项间距。
 * @property progressInset 底部进度线左右缩进。
 * @property horizontalMargin 卡片与内容区左右边缘的距离。
 * @property bottomMargin 卡片与内容区底边（Compact 为导航栏顶部）的距离。
 * @property showSkipButtons 是否显示快退 15 / 快进 30。
 * @property showRemaining 副标题是否显示"剩余 N 分"。
 * @property filledPlayButton 播放/暂停是否为墨色圆形按钮。
 * @property outlined 描边卡片：`background` 底 + 1dp `outline` 边框、无投影（放在 `card` 底的详情栏里）。
 */
enum class MiniPlayerStyle(

    val height: Dp,
    val cornerRadius: Dp,
    val coverSize: Dp,
    val paddingStart: Dp,
    val paddingEnd: Dp,
    val spacing: Dp,
    val progressInset: Dp,
    val horizontalMargin: Dp,
    val bottomMargin: Dp,
    val showSkipButtons: Boolean,
    val showRemaining: Boolean,
    val filledPlayButton: Boolean,
    val outlined: Boolean = false,

) {
    Compact(
        height = 64.dp,
        cornerRadius = 16.dp,
        coverSize = 44.dp,
        paddingStart = 10.dp,
        paddingEnd = 4.dp,
        spacing = 10.dp,
        progressInset = 12.dp,
        horizontalMargin = 8.dp,
        bottomMargin = 8.dp,
        showSkipButtons = false,
        showRemaining = false,
        filledPlayButton = false,
    ),
    Medium(
        height = 68.dp,
        cornerRadius = 18.dp,
        coverSize = 46.dp,
        paddingStart = 12.dp,
        paddingEnd = 8.dp,
        spacing = 12.dp,
        progressInset = 14.dp,
        horizontalMargin = 24.dp,
        bottomMargin = 16.dp,
        showSkipButtons = true,
        showRemaining = true,
        filledPlayButton = true,
    ),

    /** Expanded：不由外壳悬浮，而是放在页面详情栏底部（FoldHomeLandscape.dc.html）。 */
    Pane(
        height = 64.dp,
        cornerRadius = 16.dp,
        coverSize = 44.dp,
        paddingStart = 10.dp,
        paddingEnd = 4.dp,
        spacing = 10.dp,
        progressInset = 12.dp,
        horizontalMargin = 12.dp,
        bottomMargin = 12.dp,
        showSkipButtons = false,
        showRemaining = false,
        filledPlayButton = false,
        outlined = true,
    );

    /** 页面列表底部需要额外留出的高度：卡片高度 + 底边距（Compact 72dp，Medium 84dp，Pane 76dp）。 */
    val reservedHeight: Dp
        get() = height + bottomMargin
}


/**
 * 导航形态 → 外壳悬浮迷你播放器的规格。Expanded 返回 null：外壳不渲染，由页面详情栏用 [MiniPlayerStyle.Pane] 放在栏底。
 *
 * 纯函数，可直接在 JVM 单测中验证。
 */
fun miniPlayerStyleFor(layout: NavigationLayout): MiniPlayerStyle? = when (layout) {
    NavigationLayout.BottomBar -> MiniPlayerStyle.Compact
    NavigationLayout.MediumRail -> MiniPlayerStyle.Medium
    NavigationLayout.ExpandedRail -> null
}
```

### 4.2 `MiniPlayer`

> **文件**：修改 `app/src/main/java/com/echopod/presentation/shell/MiniPlayer.kt`，`package com.echopod.presentation.shell`

```kotlin
// 1) import
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip

// 2) 卡片外观：原来的 .shadow(...).background(colors.card) 换成
    Box(
        modifier
            .fillMaxWidth()
            .height(style.height)
            .then(
                if (style.outlined) {
                    // 详情栏是 card 底：换成 background 底 + 描边，不加投影
                    Modifier
                        .clip(shape)
                        .background(colors.background)
                        .border(1.dp, colors.outline, shape)
                } else {
                    Modifier
                        .shadow(MiniPlayerElevation, shape)   // shadow 默认 clip = true，后续背景与内容都裁成圆角
                        .background(colors.card)
                },
            ),
    ) {
```

文件末尾加两个预览，放在 `card` 底上看描边效果：

```kotlin
@Preview(name = "MiniPlayer · Pane · Light", widthDp = 360)
@Composable
private fun MiniPlayerPaneLightPreview() {
    EchoPodTheme(darkTheme = false) {
        Box(Modifier.background(EchoPodTheme.colors.card)) {
            MiniPlayer(PreviewNowPlaying, MiniPlayerStyle.Pane, {}, {}, {}, {}, Modifier.padding(12.dp))
        }
    }
}

@Preview(name = "MiniPlayer · Pane · Dark", widthDp = 360)
@Composable
private fun MiniPlayerPaneDarkPreview() {
    EchoPodTheme(darkTheme = true) {
        Box(Modifier.background(EchoPodTheme.colors.card)) {
            MiniPlayer(PreviewNowPlaying, MiniPlayerStyle.Pane, {}, {}, {}, {}, Modifier.padding(12.dp))
        }
    }
}
```

`Pane` 的副标题是"夜航电台 · 1.2x"（`showRemaining = false`），播放键透明底（`filledPlayButton = false`），这两项沿用 Compact 的分支，`MiniPlayer` 不用再改。

---

## Step 5：首页宽屏小组件

> **文件**：修改 `app/src/main/java/com/echopod/presentation/feature/home/HomeWideComponents.kt`，`package com.echopod.presentation.feature.home`

改了什么：

1. `HomeSearchBar` 去掉写死的 `.width(240.dp)`，宽度由调用方决定（Medium 页头 240、Expanded 整宽）；删掉 `width` 的 import。
2. `SubscriptionGridRow` 改名为 `SubscriptionGrid`，加 `rows`、`columnGap`、`rowGap` 参数，按 `columns × rows` 取前几个再 `chunked(columns)` 分行。
3. 新增 `import androidx.compose.ui.unit.Dp`；文件开头注释补上 Expanded 设计稿。

完整文件：

```kotlin
package com.echopod.presentation.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.component.EpisodeStatus
import com.echopod.core.designsystem.component.PodcastCover
import com.echopod.core.designsystem.component.PodcastGridItem
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.presentation.feature.common.durationText
import com.echopod.presentation.feature.common.relativeTimeText

// 首页宽屏（Medium、Expanded）专用的小组件。设计稿：FoldHome.dc.html、FoldHomeLandscape.dc.html。

private val SearchBarShape = RoundedCornerShape(24.dp)
private val EpisodeCardShape = RoundedCornerShape(16.dp)

/** Medium 订阅一行几列（设计稿 5 列，gap 14）。 */
internal const val MediumSubscriptionColumns = 5
private val SubscriptionGridGap = 14.dp

/**
 * 搜索框样式的按钮：高 48、圆角 24、`container` 底、图标 20 + "搜索节目或主播"。
 * 宽度由调用方决定：Medium 页头右侧 240，Expanded 左栏整宽。
 *
 * 首页不在这里输入：设计稿点击后跳到发现页，搜索框在那里。所以它是一个按钮，发 [HomeEvent.SearchClicked]。
 */
@Composable
internal fun HomeSearchBar(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(SearchBarShape)
            .background(colors.container)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = colors.textSecondary,
        )
        Text(
            text = stringResource(R.string.home_search_hint),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Normal),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * "我的订阅"网格：[columns] 列等宽、最多 [rows] 行，只显示前 `columns × rows` 个，其余从"全部 N"进入订阅页。
 * 最后一行不足 [columns] 个时用空位补齐，列宽不变。
 *
 * Medium 5 列 × 1 行（列间距 14）；Expanded 4 列 × 2 行（列间距 10、行间距 12）。
 */
@Composable
internal fun SubscriptionGrid(
    subscriptions: List<HomeSubscription>,
    columns: Int,
    rows: Int,
    onPodcastClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    columnGap: Dp = SubscriptionGridGap,
    rowGap: Dp = 12.dp,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(rowGap),
    ) {
        subscriptions.take(columns * rows).chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(columnGap)) {
                row.forEach { podcast ->
                    PodcastGridItem(
                        title = podcast.title,
                        onClick = { onPodcastClick(podcast.podcastId) },
                        modifier = Modifier.weight(1f),
                        hasUpdate = podcast.hasUpdate,
                    )
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * "最新更新"卡片（两列网格里的一格）：`card` 底、圆角 16、内边距 12；封面 56 + 标题（两行）+ "2 小时前 · 48 分钟"。
 *
 * 设计稿的卡片没有节目名（封面已经表明）和下载键；已听完的单集标题变灰，与 [com.echopod.core.designsystem.component.EpisodeListItem] 一致。
 */
@Composable
internal fun LatestEpisodeCard(
    episode: HomeEpisode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    val played = episode.status == EpisodeStatus.Played
    Row(
        modifier = modifier
            .clip(EpisodeCardShape)
            .background(colors.card)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PodcastCover(title = episode.podcastTitle, modifier = Modifier.size(56.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = episode.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (played) FontWeight.Medium else FontWeight.SemiBold,
                ),
                color = if (played) colors.textSecondary else colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    R.string.home_episode_meta_short,
                    relativeTimeText(episode.published),
                    episode.remainingMinutes?.let { stringResource(R.string.home_episode_remaining, it) }
                        ?: durationText(episode.durationMinutes),
                ),
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
```

---

## Step 6：双栏 + `HomeScreen` 分支

### 6.1 `HomeTwoPane`

> **文件**：新建 `app/src/main/java/com/echopod/presentation/feature/home/HomeTwoPane.kt`，`package com.echopod.presentation.feature.home`

```kotlin
package com.echopod.presentation.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.component.ContinueListeningWideCard
import com.echopod.core.designsystem.component.EpisodeListItem
import com.echopod.core.designsystem.component.EpisodePlayButton
import com.echopod.core.designsystem.component.SectionHeader
import com.echopod.core.designsystem.component.WideCardSize
import com.echopod.core.designsystem.theme.EchoPodTheme

/** UI 测试定位 Expanded 右栏（最新更新）用的标签。左栏沿用 [HomeListTag]。 */
internal const val HomeLatestPaneTag = "home_latest_pane"

// 数值取自 FoldHomeLandscape.dc.html（840×704 窗口：Rail 80 + 纸面 752 = 左栏 392 + 右栏 360）
private const val ListPaneWeight = 392f
private const val DetailPaneWeight = 360f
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
) {
    Row(modifier.fillMaxSize()) {
        HomeListPane(
            state = state,
            listState = listState,
            onEvent = onEvent,
            modifier = Modifier
                .weight(ListPaneWeight)
                .fillMaxHeight(),
        )
        LatestEpisodesPane(
            state = state,
            paneState = paneState,
            onEvent = onEvent,
            bottomPadding = paneBottomPadding,
            miniPlayer = paneMiniPlayer,
            modifier = Modifier
                .weight(DetailPaneWeight)
                .fillMaxHeight(),
        )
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

- **右栏分隔线用 `drawBehind` 画**：不占布局宽度，和设计稿 `border-left: 1px` 一致。
- **右栏底部留白 = 12 + `paneBottomPadding`**：有迷你播放器时 `paneBottomPadding` 是 `Pane.reservedHeight`（76），最后一集停在播放器上方 12；没有时只留 12。
- **左栏 `testTag` 沿用 `HomeListTag`**：已有测试里"滚动首页列表"在 Expanded 下滚的是左栏。
- **左栏标题 + 搜索框固定**（设计决定第 15 条）：放在 `Scaffold` 的 `topBar`，上 18、左右 16、两者间距 16；列表的上边距是 16，正好等于"搜索框与第一个区块"的间距，所以初始画面和设计稿一样。

### 6.2 `HomeScreen`

> **文件**：修改 `app/src/main/java/com/echopod/presentation/feature/home/HomeScreen.kt`，`package com.echopod.presentation.feature.home`

改了什么（对照周三的版本）：

| 位置 | 改动 |
|---|---|
| import | 新增 `LazyListState`；12/07 追加 `Scaffold`、`Color`、`statusBarsPadding`、`asPaddingValues`，去掉 `statusBars`、`windowInsetsTopHeight`、`windowInsetsBottomHeight` |
| 常量 | 新增 `MediumSearchBarWidth = 240.dp` |
| `HomeScreen` | KDoc 补上 Expanded 与两个新参数；签名加 `paneMiniPlayer`；函数体只剩"创建两个列表状态 + 按 `layout` 分支" |
| `HomeSingleColumn` | 新的私有函数，内容就是周三 `HomeScreen` 的 `LazyColumn`，`state` 改用传入的 `listState`；订阅改调 `SubscriptionGrid(rows = 1)` |
| `HomeSingleColumn`（12/07 追加） | 外面包一层 `Scaffold`，`HomeHeader` 放进 `topBar`（带 `statusBarsPadding()`）；列表去掉 `top-inset`、`header`、`bottom-inset` 三个 item，导航栏留白并入 `contentPadding`（设计决定第 15、16 条） |
| `HomeHeader` | 标题部分抽成 `internal fun HomeTitle`（双栏左栏也用）；Medium 搜索框传 `.width(MediumSearchBarWidth)` |
| `HomeEmptyState` | `private` → `internal` |
| `toCardState()` | `private` → `internal`，加参数 `shortRemaining`（Expanded"剩余 23 分"） |
| `toItemState()` | `private` → `internal`，加参数 `showNewDot`（只有右栏传 true） |
| 预览 | 新增 "Home · Expanded · Light / Dark"（752×688 = 840×704 窗口减去 Rail 和纸面外边距） |

完整文件：

```kotlin
package com.echopod.presentation.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.common.time.formatMinutesSeconds
import com.echopod.core.designsystem.component.ButtonVariant
import com.echopod.core.designsystem.component.ContinueListeningCard
import com.echopod.core.designsystem.component.ContinueListeningState
import com.echopod.core.designsystem.component.ContinueListeningWideCard
import com.echopod.core.designsystem.component.EchoPodButton
import com.echopod.core.designsystem.component.EpisodeDownloadButton
import com.echopod.core.designsystem.component.EpisodeListItem
import com.echopod.core.designsystem.component.EpisodeListItemState
import com.echopod.core.designsystem.component.PodcastGridItem
import com.echopod.core.designsystem.component.SectionHeader
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.presentation.feature.common.durationText
import com.echopod.presentation.feature.common.relativeTimeText

/** UI 测试定位首页列表用的标签。 */
internal const val HomeListTag = "home_list"

private val SectionGap = 24.dp          // 区块之间（Main.dc.html：gap 24）
private val WideSectionGap = 26.dp      // Medium 区块之间（FoldHome.dc.html：gap 26）
private val SectionHeaderGap = 12.dp    // 区块标题与内容之间（gap 12）
private val SubscriptionItemWidth = 96.dp
private val EpisodeGap = 4.dp           // 最新更新条目之间（gap 4，加上条目自身上下 6）
private val HeaderButtonGap = 8.dp      // 页头搜索与导入之间
private val EpisodeCardGap = 12.dp      // Medium 最新更新卡片之间（行、列都是 12）
private const val EpisodeCardColumns = 2
private val MediumSearchBarWidth = 240.dp

/**
 * 首页（无状态）。区块顺序与设计稿一致：页头 → 继续收听 → 我的订阅 → 最新更新；
 * 加载完且没有订阅时，页头下面只显示导入引导。
 *
 * [layout] 由外壳按窗口宽度算好传入，页面自己不读窗口尺寸：
 * - [NavigationLayout.BottomBar]（Compact）：页头搜索按钮 + "导入"、订阅横滑、最新更新单列列表（带下载键）。
 * - [NavigationLayout.MediumRail]：页头常驻搜索框、无"导入"（Rail 有 +）、宽版继续收听卡片、订阅 5 列一行、最新更新两列卡片。
 * - [NavigationLayout.ExpandedRail]：双栏，见 [HomeTwoPane]。
 *
 * @param bottomExtraPadding 列表底部额外留白：Compact / Medium 是外壳悬浮迷你播放器的高度；
 *   Expanded 是详情栏底部迷你播放器（[paneMiniPlayer]）的高度，只加在右栏。
 * @param paneMiniPlayer Expanded 详情栏底部的迷你播放器，由外壳提供（首页不依赖播放状态）；没有在播时为 null。
 *   Compact / Medium 不用：迷你播放器由外壳悬浮在内容区底部。
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    layout: NavigationLayout,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 16.dp,
    bottomExtraPadding: Dp = 0.dp,
    paneMiniPlayer: (@Composable (Modifier) -> Unit)? = null,
) {
    // 列表状态在分支之前创建：折叠 / 展开、旋转在单栏和双栏之间切换时，滚动位置不丢
    val listState = rememberLazyListState()
    val paneState = rememberLazyListState()
    if (layout == NavigationLayout.ExpandedRail) {
        HomeTwoPane(
            state = state,
            listState = listState,
            paneState = paneState,
            onEvent = onEvent,
            modifier = modifier,
            paneBottomPadding = bottomExtraPadding,
            paneMiniPlayer = paneMiniPlayer,
        )
    } else {
        HomeSingleColumn(
            state = state,
            compact = layout == NavigationLayout.BottomBar,
            listState = listState,
            onEvent = onEvent,
            modifier = modifier,
            horizontalPadding = horizontalPadding,
            bottomExtraPadding = bottomExtraPadding,
        )
    }
}

/** Compact / Medium：[HomeHeader] 固定在顶部（Scaffold 的 topBar），下面的区块在一个 `LazyColumn` 里滚动。 */
@Composable
private fun HomeSingleColumn(
    state: HomeUiState,
    compact: Boolean,
    listState: LazyListState,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier,
    horizontalPadding: Dp,
    bottomExtraPadding: Dp,
) {
    val sectionGap = if (compact) SectionGap else WideSectionGap
    Scaffold(
        modifier = modifier.fillMaxSize(),
        // 页头固定在顶部，不随列表滚动；状态栏留白也放在页头里，列表滚动时不会压到状态栏下面
        topBar = {
            HomeHeader(
                state = state,
                compact = compact,
                onEvent = onEvent,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(vertical = 10.dp)
                    .padding(horizontal = horizontalPadding),
            )
        },
        // 底色由外壳的"纸面"提供；系统栏 insets 自己处理（页头加状态栏，列表底部加导航栏）
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .testTag(HomeListTag),
            // 导航栏留白放在 contentPadding，不做成 item：加载中列表要保持为空。
            // 否则唯一的 item 成为滚动锚点，数据到达后区块插在它前面，列表会直接停在最底部
            contentPadding = PaddingValues(
                bottom = 16.dp + bottomExtraPadding + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
            ),
        ) {
            if (state.isEmpty) {
                item(key = "empty") {
                    HomeEmptyState(
                        onImportClick = { onEvent(HomeEvent.ImportClicked) },
                        modifier = Modifier.padding(horizontal = horizontalPadding),
                    )
                }
            }
            state.continueListening?.let { item ->
                item(key = "continue") {
                    Column(
                        Modifier
                            .padding(horizontal = horizontalPadding)
                            .padding(top = sectionGap),
                        verticalArrangement = Arrangement.spacedBy(SectionHeaderGap),
                    ) {
                        SectionHeader(title = stringResource(R.string.home_section_continue))
                        val cardState = item.toCardState()
                        val onOpen = { onEvent(HomeEvent.ContinueListeningClicked(item.episodeId)) }
                        val onTogglePlay = { onEvent(HomeEvent.TogglePlayClicked(item.episodeId)) }
                        if (compact) {
                            ContinueListeningCard(cardState, onOpen = onOpen, onTogglePlay = onTogglePlay)
                        } else {
                            ContinueListeningWideCard(cardState, onOpen = onOpen, onTogglePlay = onTogglePlay)
                        }
                    }
                }
            }
            if (state.subscriptions.isNotEmpty()) {
                item(key = "subscriptions") {
                    Column(
                        Modifier.padding(top = sectionGap),
                        verticalArrangement = Arrangement.spacedBy(SectionHeaderGap),
                    ) {
                        SectionHeader(
                            title = stringResource(R.string.home_section_subscriptions),
                            actionLabel = stringResource(R.string.home_section_subscriptions_all, state.subscriptions.size),
                            onAction = { onEvent(HomeEvent.AllSubscriptionsClicked) },
                            modifier = Modifier.padding(horizontal = horizontalPadding),
                        )
                        if (compact) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = horizontalPadding),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(state.subscriptions, key = { it.podcastId }) { podcast ->
                                    PodcastGridItem(
                                        title = podcast.title,
                                        onClick = { onEvent(HomeEvent.PodcastClicked(podcast.podcastId)) },
                                        modifier = Modifier.width(SubscriptionItemWidth),
                                        hasUpdate = podcast.hasUpdate,
                                    )
                                }
                            }
                        } else {
                            SubscriptionGrid(
                                subscriptions = state.subscriptions,
                                columns = MediumSubscriptionColumns,
                                rows = 1,
                                onPodcastClick = { onEvent(HomeEvent.PodcastClicked(it)) },
                                modifier = Modifier.padding(horizontal = horizontalPadding),
                            )
                        }
                    }
                }
            }
            if (state.latestEpisodes.isNotEmpty()) {
                item(key = "latest-header") {
                    SectionHeader(
                        title = stringResource(R.string.home_section_latest),
                        // 下拉刷新提示只在 Compact 设计稿里出现
                        hint = if (compact) stringResource(R.string.home_pull_to_refresh) else null,
                        modifier = Modifier
                            .padding(horizontal = horizontalPadding)
                            .padding(top = sectionGap, bottom = if (compact) 8.dp else SectionHeaderGap),
                    )
                }
                if (compact) {
                    items(state.latestEpisodes, key = { it.episodeId }) { episode ->
                        EpisodeListItem(
                            state = episode.toItemState(),
                            onClick = { onEvent(HomeEvent.EpisodeClicked(episode.episodeId)) },
                            modifier = Modifier
                                .padding(horizontal = horizontalPadding)
                                .padding(top = EpisodeGap),
                            trailing = {
                                EpisodeDownloadButton(onClick = { onEvent(HomeEvent.DownloadClicked(episode.episodeId)) })
                            },
                        )
                    }
                } else {
                    // 两列网格：每行一个 item，key 取行首单集；同一行两张卡片等高
                    itemsIndexed(
                        state.latestEpisodes.chunked(EpisodeCardColumns),
                        key = { _, row -> row.first().episodeId },
                    ) { index, row ->
                        Row(
                            modifier = Modifier
                                .padding(horizontal = horizontalPadding)
                                .padding(top = if (index == 0) 0.dp else EpisodeCardGap)
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(EpisodeCardGap),
                        ) {
                            row.forEach { episode ->
                                LatestEpisodeCard(
                                    episode = episode,
                                    onClick = { onEvent(HomeEvent.EpisodeClicked(episode.episodeId)) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                )
                            }
                            repeat(EpisodeCardColumns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 页头：EchoPod + "11月24日 · 3 个节目有更新"。
 * 右侧 Compact 是搜索按钮 + "导入"；Medium 是常驻搜索框（导入在 Rail 的 +）。
 */
@Composable
private fun HomeHeader(
    state: HomeUiState,
    compact: Boolean,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HomeTitle(state, Modifier.weight(1f))
        if (compact) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(HeaderButtonGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchButton(onClick = { onEvent(HomeEvent.SearchClicked) })
                EchoPodButton(
                    text = stringResource(R.string.action_import),
                    onClick = { onEvent(HomeEvent.ImportClicked) },
                    variant = ButtonVariant.Ink,
                    leadingIcon = R.drawable.ic_add,
                )
            }
        } else {
            HomeSearchBar(
                onClick = { onEvent(HomeEvent.SearchClicked) },
                modifier = Modifier
                    .padding(start = 16.dp)
                    .width(MediumSearchBarWidth),
            )
        }
    }
}

/** "EchoPod" + "11月24日 · 3 个节目有更新"（没有更新时只显示日期）。三种宽度共用。 */
@Composable
internal fun HomeTitle(state: HomeUiState, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    Column(modifier) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary,
        )
        state.today?.let { today ->
            val date = stringResource(R.string.time_month_day, today.monthValue, today.dayOfMonth)
            Text(
                text = if (state.updatedPodcastCount > 0) {
                    stringResource(R.string.home_subtitle_updates, date, state.updatedPodcastCount)
                } else {
                    date
                },
                modifier = Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
        }
    }
}

/** 48dp 圆形搜索按钮：`container` 底、图标 22（Main.dc.html 页头）。 */
@Composable
private fun SearchButton(onClick: () -> Unit) {
    val colors = EchoPodTheme.colors
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(colors.container)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = stringResource(R.string.action_search),
            modifier = Modifier.size(22.dp),
            tint = colors.textPrimary,
        )
    }
}

/**
 * 没有订阅时的导入引导。设计稿没有这个状态，按 Quiet Paper 组合：
 * 订阅图标 48（`textSecondary`）+ 标题（`titleMedium`）+ 说明（`bodyMedium`）+ 墨色"导入播客"按钮。
 * Medium / Expanded 页头没有"导入"按钮，这里的按钮是首页唯一的导入入口（Rail 的 + 之外）。
 */
@Composable
internal fun HomeEmptyState(onImportClick: () -> Unit, modifier: Modifier = Modifier) {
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

/**
 * @param shortRemaining Expanded 左栏卡片窄，用"剩余 23 分"（`home_episode_remaining`）；其余用"剩余 23 分钟"。
 */
@Composable
internal fun HomeContinueListening.toCardState(shortRemaining: Boolean = false) = ContinueListeningState(
    podcastTitle = podcastTitle,
    source = episodeNumber?.let { stringResource(R.string.home_continue_source, podcastTitle, it) } ?: podcastTitle,
    title = title,
    remaining = stringResource(
        if (shortRemaining) R.string.home_episode_remaining else R.string.home_continue_remaining,
        remainingMinutes,
    ),
    progress = progress,
    time = stringResource(R.string.home_continue_time, formatMinutesSeconds(positionMs), formatMinutesSeconds(durationMs)),
    isPlaying = false, // 阶段 4 接入真实播放后，由"当前播放的是不是这一集"决定
)

/** @param showNewDot 只有 Expanded 详情栏显示新单集圆点（Compact 设计稿没有）。 */
@Composable
internal fun HomeEpisode.toItemState(showNewDot: Boolean = false) = EpisodeListItemState(
    title = title,
    podcastTitle = podcastTitle,
    meta = stringResource(
        R.string.home_episode_meta,
        podcastTitle,
        relativeTimeText(published),
        remainingMinutes?.let { stringResource(R.string.home_episode_remaining, it) } ?: durationText(durationMinutes),
    ),
    status = status,
    listenProgress = listenProgress,
    isNew = showNewDot && isNew,
)

// ---- 预览：Compact 与 01-首页.png、14-首页-深色.png 对比；Medium 与 02-展开-竖向首页（Medium）.png、13-展开-竖向首页-深色.png 对比；
// Expanded 与 03-首页-横向.png、25-首页-深色-横向.png 对比（宽 752 = 840 窗口 − 80 Rail − 8 外边距）----

@Preview(name = "Home · Light", widthDp = 390, heightDp = 1400)
@Composable
private fun HomeScreenLightPreview() {
    EchoPodTheme(darkTheme = false) {
        HomeScreen(
            state = sampleHomeUiState(),
            layout = NavigationLayout.BottomBar,
            onEvent = {},
            modifier = Modifier.background(EchoPodTheme.colors.background),
        )
    }
}

@Preview(name = "Home · Dark", widthDp = 390, heightDp = 1400)
@Composable
private fun HomeScreenDarkPreview() {
    EchoPodTheme(darkTheme = true) {
        HomeScreen(
            state = sampleHomeUiState(),
            layout = NavigationLayout.BottomBar,
            onEvent = {},
            modifier = Modifier.background(EchoPodTheme.colors.background),
        )
    }
}

@Preview(name = "Home · Empty", widthDp = 390, heightDp = 700)
@Composable
private fun HomeScreenEmptyPreview() {
    EchoPodTheme(darkTheme = false) {
        HomeScreen(
            state = HomeUiState(isLoading = false, today = sampleHomeUiState().today),
            layout = NavigationLayout.BottomBar,
            onEvent = {},
            modifier = Modifier.background(EchoPodTheme.colors.background),
        )
    }
}

@Preview(name = "Home · Medium · Light", widthDp = 616, heightDp = 1100)
@Composable
private fun HomeScreenMediumLightPreview() {
    EchoPodTheme(darkTheme = false) {
        HomeScreen(
            state = sampleHomeUiState(),
            layout = NavigationLayout.MediumRail,
            onEvent = {},
            modifier = Modifier.background(EchoPodTheme.colors.background),
            horizontalPadding = 24.dp,
        )
    }
}

@Preview(name = "Home · Medium · Dark", widthDp = 616, heightDp = 1100)
@Composable
private fun HomeScreenMediumDarkPreview() {
    EchoPodTheme(darkTheme = true) {
        HomeScreen(
            state = sampleHomeUiState(),
            layout = NavigationLayout.MediumRail,
            onEvent = {},
            modifier = Modifier.background(EchoPodTheme.colors.background),
            horizontalPadding = 24.dp,
        )
    }
}

@Preview(name = "Home · Expanded · Light", widthDp = 752, heightDp = 688)
@Composable
private fun HomeScreenExpandedLightPreview() {
    EchoPodTheme(darkTheme = false) {
        HomeScreen(
            state = sampleHomeUiState(),
            layout = NavigationLayout.ExpandedRail,
            onEvent = {},
            modifier = Modifier.background(EchoPodTheme.colors.background),
        )
    }
}

@Preview(name = "Home · Expanded · Dark", widthDp = 752, heightDp = 688)
@Composable
private fun HomeScreenExpandedDarkPreview() {
    EchoPodTheme(darkTheme = true) {
        HomeScreen(
            state = sampleHomeUiState(),
            layout = NavigationLayout.ExpandedRail,
            onEvent = {},
            modifier = Modifier.background(EchoPodTheme.colors.background),
        )
    }
}
```

---

## Step 7：外壳把迷你播放器传给首页

### 7.1 `HomeRoute`

> **文件**：修改 `app/src/main/java/com/echopod/presentation/feature/home/HomeRoute.kt`，`package com.echopod.presentation.feature.home`

```kotlin
// 1) KDoc，在 @param onOpenDiscover 前面
 * @param paneMiniPlayer Expanded 详情栏底部的迷你播放器（外壳提供），见 [HomeScreen]。

// 2) 参数末尾（modifier 后面）
    paneMiniPlayer: (@Composable (Modifier) -> Unit)? = null,

// 3) 传给 HomeScreen
        paneMiniPlayer = paneMiniPlayer,

// 4) 事件分发：新事件和其他"目标页还不存在"的事件一起忽略
                is HomeEvent.TogglePlayClicked,
                is HomeEvent.PlayEpisodeClicked -> Unit
```

### 7.2 `EchoPodNavHost`

> **文件**：修改 `app/src/main/java/com/echopod/presentation/navigation/EchoPodNavHost.kt`，`package com.echopod.presentation.navigation`

```kotlin
// 1) import
import com.echopod.presentation.shell.MiniPlayerStyle

// 2) KDoc，在 @param homeViewModel 前面
 * @param paneMiniPlayer Expanded 下放在页面详情栏底部的迷你播放器（外壳不悬浮）；没有在播时为 null。
 *   目前只有首页有详情栏；订阅等页面做双栏时同样接入。

// 3) 参数（homeViewModel 后面、modifier 前面）
    paneMiniPlayer: (@Composable (Modifier) -> Unit)? = null,

// 4) composable<HomeRoute> 里
            HomeRoute(
                // …前面不变
                horizontalPadding = horizontalPadding,
                // Expanded：外壳不悬浮迷你播放器，首页右栏底部要给 Pane 样式留位置
                bottomExtraPadding = if (layout == NavigationLayout.ExpandedRail && paneMiniPlayer != null) {
                    MiniPlayerStyle.Pane.reservedHeight
                } else {
                    bottomExtraPadding
                },
                paneMiniPlayer = paneMiniPlayer,
            )
```

`navigation` 包依赖 `shell` 包的 `MiniPlayerStyle`，周二起就是这样（`miniPlayerStyleFor`），不是新的依赖方向。

### 7.3 `EchoPodApp`

> **文件**：修改 `app/src/main/java/com/echopod/presentation/shell/EchoPodApp.kt`，`package com.echopod.presentation.shell`

`EchoPodNavHost(...)` 调用加一个参数：

```kotlin
        EchoPodNavHost(
            appState = appState,
            onImportClick = onImportClick,
            hasMiniPlayer = uiState.nowPlaying != null,
            homeViewModel = homeViewModel,
            // Expanded：迷你播放器不由外壳悬浮，交给页面放在详情栏底部
            paneMiniPlayer = uiState.nowPlaying?.let { nowPlaying ->
                { modifier ->
                    MiniPlayer(
                        nowPlaying = nowPlaying,
                        style = MiniPlayerStyle.Pane,
                        onClick = { /* TODO(全屏播放器) */ },
                        onTogglePlayback = { viewModel.onEvent(MainShellEvent.TogglePlayback) },
                        onSeekBack = { viewModel.onEvent(MainShellEvent.SeekBack) },
                        onSeekForward = { viewModel.onEvent(MainShellEvent.SeekForward) },
                        modifier = modifier,
                    )
                }
            },
        )
```

外壳悬浮的那个迷你播放器（`miniPlayer = { layout -> … }`）不用改：Expanded 下 `miniPlayerStyleFor` 返回 null，它照旧不显示。两处读的是同一个 `uiState.nowPlaying`，折叠 / 展开时播放状态不会断。

### 7.4 编译、看预览、看模拟器

```sh
./gradlew :app:assembleDebug
```

**看预览**：
- `HomeScreen.kt` 里 "Home · Expanded · Light / Dark"，对照 [03-首页-横向.png](../../EchoPod-设计稿/PNG/02-折叠屏/03-首页-横向.png)、[25-首页-深色-横向.png](../../EchoPod-设计稿/PNG/02-折叠屏/25-首页-深色-横向.png)。预览里没有迷你播放器（它由外壳提供）；
- `MiniPlayer.kt` 里 "MiniPlayer · Pane"；
- `ContinueListeningCard.kt` 的宽版预览里，下面那张是 `Dense`。

**看模拟器**：把窗口改成设计稿的 840×704dp（2205×1848px，密度 420）：

```sh
adb -s emulator-5554 shell wm size 2205x1848
adb -s emulator-5554 shell wm density 420
```

看完恢复：

```sh
adb -s emulator-5554 shell wm size reset && adb -s emulator-5554 shell wm density reset
```

试写时的截图（840×704dp，浅色；日期是运行当天，封面颜色按标题哈希选择）：

| 设计稿 | 试写截图 |
|---|---|
| ![03-首页-横向](../../EchoPod-设计稿/PNG/02-折叠屏/03-首页-横向.png) | ![Expanded 首页](../assets/week-02-home-thursday-expanded.png) |

---

## Step 8：测试

### 8.1 JVM 单测

> **文件**：修改 `app/src/test/java/com/echopod/presentation/feature/home/HomeViewModelTest.kt`，`package com.echopod.presentation.feature.home`

新增 `import org.junit.Assert.assertFalse`；在 `noSubscriptions_isEmpty` 前面加一个用例，并在 `noSubscriptions_isEmpty` 末尾加一行断言：

```kotlin
    @Test
    fun latestEpisodes_newDotAndCount() = runTest {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val state = viewModel.uiState.value

        // 设计稿 Expanded：代码与咖啡、城市漫游者、夜航电台最新一集有圆点，标题栏"3 集未听"
        val newTitles = state.latestEpisodes.filter { it.isNew }.map { it.title }
        assertEquals(
            setOf("Compose 重组优化：我们踩过的五个坑", "第 88 期：凌晨三点的发布清单", "东京下町散步指南：从谷中到根津"),
            newTitles.toSet(),
        )
        assertEquals(3, state.newEpisodeCount)
        // 同一节目的旧单集、没有更新的节目，都不算新单集
        assertFalse(state.latestEpisodes.first { it.title == "Media3 后台播放，比想象中复杂" }.isNew)
        assertFalse(state.latestEpisodes.first { it.title == "慢下来，是一种能力吗？" }.isNew)
    }
```

```kotlin
    // noSubscriptions_isEmpty 末尾
        assertEquals(0, state.newEpisodeCount)
```

> **文件**：修改 `app/src/test/java/com/echopod/presentation/shell/MiniPlayerStyleTest.kt`，`package com.echopod.presentation.shell`

`reservedHeight_matchesDesign` 末尾加一行：

```kotlin
        assertEquals(76.dp, MiniPlayerStyle.Pane.reservedHeight)    // 64 + 12
```

### 8.2 `HomeScreenTest`

> **文件**：修改 `app/src/androidTest/java/com/echopod/presentation/feature/home/HomeScreenTest.kt`，`package com.echopod.presentation.feature.home`

改了什么：

1. 新增 `setExpandedHome`：内容区固定为 752×688dp，可以传一个假的 `paneMiniPlayer`。
2. 新增 4 个 Expanded 用例和 1 个加载用例：

   | 用例 | 验证 |
   |---|---|
   | `expanded_latestEpisodesInRightPane` | "最新更新"在"我的订阅"右边；显示"3 集未听"；没有"导入"；点搜索框发 `SearchClicked` |
   | `expanded_subscriptions_fourByTwo` | 前 8 个订阅 4 个一行、第 5 个换到第二行第一列，第 9 个不显示 |
   | `expanded_episodeRows_newDotAndPlayButton` | 3 个单集带"新单集" `stateDescription`；播放键宽 ≥ 48dp，点击发 `PlayEpisodeClicked`；点标题发 `EpisodeClicked` |
   | `expanded_paneMiniPlayer_sitsAtBottomOfRightPane` | 传入的迷你播放器在右栏内，左、右、下各留 12dp |
   | `loadingThenLoaded_startsAtTop`（12/07 追加） | 先显示加载状态，再给样本数据，"继续收听"在屏幕上：列表从顶部开始，没有停在底部（设计决定第 16 条） |

3. 新增的 import 见文件开头。

完整文件：

```kotlin
package com.echopod.presentation.feature.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.testing.str
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * 首页的 UI 测试：直接给无状态的 [HomeScreen] 传样本状态，不经过 ViewModel 和导航。
 *
 * Medium 用例把内容区固定为 616×840dp（704dp 窗口减去 88dp Rail），Expanded 固定为 752×688dp
 * （840×704 窗口减去 80dp Rail 和纸面外边距），都与设计稿一致，与模拟器 / 真机的屏幕宽度无关。
 */
class HomeScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val events = mutableListOf<HomeEvent>()

    private val sample = sampleHomeUiState()

    private fun setHome(state: HomeUiState = sample) {
        rule.setContent {
            EchoPodTheme {
                HomeScreen(state = state, layout = NavigationLayout.BottomBar, onEvent = { events += it })
            }
        }
    }

    private fun setMediumHome(state: HomeUiState = sample) {
        rule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(616.dp, 840.dp))) {
                EchoPodTheme {
                    HomeScreen(
                        state = state,
                        layout = NavigationLayout.MediumRail,
                        onEvent = { events += it },
                        horizontalPadding = 24.dp,
                    )
                }
            }
        }
    }

    private fun setExpandedHome(
        state: HomeUiState = sample,
        paneMiniPlayer: (@Composable (Modifier) -> Unit)? = null,
    ) {
        rule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(752.dp, 688.dp))) {
                EchoPodTheme {
                    HomeScreen(
                        state = state,
                        layout = NavigationLayout.ExpandedRail,
                        onEvent = { events += it },
                        bottomExtraPadding = if (paneMiniPlayer != null) 76.dp else 0.dp,
                        paneMiniPlayer = paneMiniPlayer,
                    )
                }
            }
        }
    }

    @Test
    fun header_showsDateAndUpdatedCount() {
        setHome()

        rule.onNodeWithText(str(R.string.app_name)).assertIsDisplayed()
        val date = str(R.string.time_month_day, 11, 24)
        rule.onNodeWithText(str(R.string.home_subtitle_updates, date, 3)).assertIsDisplayed()
    }

    @Test
    fun sections_inDesignOrder() {
        setHome()

        val continueTop = rule.onNodeWithText(str(R.string.home_section_continue)).getUnclippedBoundsInRoot().top
        val subscriptionsTop = rule.onNodeWithText(str(R.string.home_section_subscriptions)).getUnclippedBoundsInRoot().top
        rule.onNodeWithTag(HomeListTag).performScrollToNode(hasText(str(R.string.home_section_latest)))
        val latestTop = rule.onNodeWithText(str(R.string.home_section_latest)).getUnclippedBoundsInRoot().top

        assertTrue(continueTop < subscriptionsTop)
        // 滚动后"最新更新"仍在"我的订阅"下面（滚动只会让两者一起上移）
        assertTrue(rule.onNodeWithText(str(R.string.home_section_subscriptions)).getUnclippedBoundsInRoot().top < latestTop)
    }

    @Test
    fun latestEpisode_metaIsFormatted() {
        setHome()
        val meta = str(
            R.string.home_episode_meta,
            "代码与咖啡",
            str(R.string.time_hours_ago, 2),
            str(R.string.duration_minutes, 48),
        )

        rule.onNodeWithTag(HomeListTag).performScrollToNode(hasText(meta))
        rule.onNodeWithText(meta).assertIsDisplayed()
    }

    @Test
    fun headerButtons_sendEvents_andMeetTouchTarget() {
        setHome()

        rule.onNodeWithContentDescription(str(R.string.action_search))
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        rule.onNodeWithText(str(R.string.action_import)).performClick()
        rule.onNodeWithText(str(R.string.home_section_subscriptions_all, 12)).performClick()

        assertEquals(
            listOf(HomeEvent.SearchClicked, HomeEvent.ImportClicked, HomeEvent.AllSubscriptionsClicked),
            events,
        )
    }

    @Test
    fun medium_headerShowsSearchBar_insteadOfButtons() {
        setMediumHome()

        rule.onNodeWithText(str(R.string.action_import)).assertDoesNotExist()
        rule.onNodeWithContentDescription(str(R.string.action_search)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.home_search_hint))
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(listOf(HomeEvent.SearchClicked), events)
    }

    @Test
    fun medium_continueCard_opensAndToggles() {
        setMediumHome()

        rule.onNodeWithText(str(R.string.home_continue_remaining, 23)).assertIsDisplayed()
        // 宽版卡片不显示"38:12 / 61:05"
        rule.onNodeWithText(str(R.string.home_continue_time, "38:12", "61:05")).assertDoesNotExist()
        // 同名单集也在"最新更新"里，取树中第一个（继续收听卡片）
        rule.onAllNodesWithText("在深夜写代码的人，都在想些什么").onFirst().performClick()
        rule.onNodeWithContentDescription(str(R.string.player_resume))
            .assertWidthIsAtLeast(48.dp)
            .performClick()

        assertEquals(
            listOf(
                HomeEvent.ContinueListeningClicked("night-radio-87"),
                HomeEvent.TogglePlayClicked("night-radio-87"),
            ),
            events,
        )
    }

    @Test
    fun medium_subscriptions_firstFiveInOneRow() {
        setMediumHome()

        val tops = sample.subscriptions.take(MediumSubscriptionColumns).map {
            rule.onNodeWithText(it.title).assertIsDisplayed().getUnclippedBoundsInRoot().top
        }
        assertEquals(1, tops.distinct().size)
        rule.onNodeWithText(sample.subscriptions[MediumSubscriptionColumns].title).assertDoesNotExist()
    }

    @Test
    fun medium_latestEpisodes_twoColumnCards() {
        setMediumHome()
        val (first, second, third) = sample.latestEpisodes
        rule.onNodeWithTag(HomeListTag).performScrollToNode(hasText(third.title))

        val a = rule.onNodeWithText(first.title).getUnclippedBoundsInRoot()
        val b = rule.onNodeWithText(second.title).getUnclippedBoundsInRoot()
        val c = rule.onNodeWithText(third.title).getUnclippedBoundsInRoot()
        assertEquals(a.top, b.top)        // 第 1、2 集同一行
        assertTrue(b.left > a.right)      // 第 2 集在右列
        assertEquals(a.left, c.left)      // 第 3 集换行回到左列
        assertTrue(c.top > a.bottom)

        // 卡片元信息不带节目名，也没有下载键
        val meta = str(R.string.home_episode_meta_short, str(R.string.time_hours_ago, 2), str(R.string.duration_minutes, 48))
        rule.onNodeWithText(meta).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.action_download)).assertDoesNotExist()

        rule.onNodeWithText(first.title).performClick()
        assertEquals(listOf(HomeEvent.EpisodeClicked(first.episodeId)), events)
    }

    @Test
    fun emptyState_showsImportGuide_andNoSections() {
        setHome(HomeUiState(isLoading = false))

        rule.onNodeWithText(str(R.string.home_empty_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.home_section_subscriptions)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.action_import_podcast)).performClick()

        assertEquals(listOf(HomeEvent.ImportClicked), events)
    }

    @Test
    fun loading_showsNeitherEmptyStateNorSections() {
        setHome(HomeUiState())

        rule.onNodeWithText(str(R.string.app_name)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.home_empty_title)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.home_section_continue)).assertDoesNotExist()
    }

    @Test
    fun loadingThenLoaded_startsAtTop() {
        var state by mutableStateOf(HomeUiState())
        rule.setContent {
            EchoPodTheme {
                HomeScreen(state = state, layout = NavigationLayout.BottomBar, onEvent = { events += it })
            }
        }
        rule.waitForIdle()

        // 数据到达后列表从顶部开始，不能停在底部（回归：加载中列表里只剩底部留白 item 时会成为滚动锚点）
        state = sample
        rule.onNodeWithText(str(R.string.home_section_continue)).assertIsDisplayed()
    }

    @Test
    fun expanded_latestEpisodesInRightPane() {
        setExpandedHome()

        val subscriptions = rule.onNodeWithText(str(R.string.home_section_subscriptions)).getUnclippedBoundsInRoot()
        val latest = rule.onNodeWithText(str(R.string.home_section_latest)).getUnclippedBoundsInRoot()
        assertTrue(latest.left > subscriptions.right)      // 最新更新在右栏
        rule.onNodeWithText(str(R.string.home_new_episode_count, 3)).assertIsDisplayed()
        // 页头只有标题，搜索框在下面整宽；没有"导入"
        rule.onNodeWithText(str(R.string.action_import)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.home_search_hint)).performClick()

        assertEquals(listOf(HomeEvent.SearchClicked), events)
    }

    @Test
    fun expanded_subscriptions_fourByTwo() {
        setExpandedHome()

        val bounds = sample.subscriptions.take(8).map {
            rule.onNodeWithText(it.title).assertIsDisplayed().getUnclippedBoundsInRoot()
        }
        assertEquals(1, bounds.take(4).map { it.top }.distinct().size)   // 第一行 4 个
        assertEquals(bounds[0].left, bounds[4].left)                     // 第 5 个换到第二行第一列
        assertTrue(bounds[4].top > bounds[0].bottom)
        rule.onNodeWithText(sample.subscriptions[8].title).assertDoesNotExist()
    }

    @Test
    fun expanded_episodeRows_newDotAndPlayButton() {
        setExpandedHome()
        val first = sample.latestEpisodes.first()

        // 新单集圆点是装饰，读屏通过 stateDescription"新单集"读出；样本里有 3 集
        rule.onAllNodes(hasStateDescription(str(R.string.episode_status_new))).assertCountEquals(3)
        rule.onAllNodesWithContentDescription(str(R.string.player_play)).onFirst()
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        rule.onNodeWithText(first.title).performClick()

        assertEquals(
            listOf(HomeEvent.PlayEpisodeClicked(first.episodeId), HomeEvent.EpisodeClicked(first.episodeId)),
            events,
        )
    }

    @Test
    fun expanded_paneMiniPlayer_sitsAtBottomOfRightPane() {
        setExpandedHome(
            paneMiniPlayer = { modifier ->
                Box(
                    modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .testTag("pane_mini_player"),
                )
            },
        )

        val pane = rule.onNodeWithTag(HomeLatestPaneTag).getUnclippedBoundsInRoot()
        val player = rule.onNodeWithTag("pane_mini_player").getUnclippedBoundsInRoot()
        // 右栏内，左右下各留 12（dp 换算有小数，允许 1dp 误差）
        assertEquals((pane.left + 12.dp).value, player.left.value, 1f)
        assertEquals((pane.right - 12.dp).value, player.right.value, 1f)
        assertEquals((pane.bottom - 12.dp).value, player.bottom.value, 1f)
    }
}
```

### 8.3 `EchoPodAppTest`

> **文件**：修改 `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt`，`package com.echopod.presentation.shell`

`expanded_hidesMiniPlayer` 和本日行为冲突（Expanded 首页现在有迷你播放器），改写为：

```kotlin
    @Test
    fun expanded_miniPlayerOnlyInHomePane() {
        setApp(NavigationLayout.ExpandedRail)

        // 首页右栏底部：Pane 样式，没有快退 / 快进
        rule.onNodeWithContentDescription(str(R.string.player_pause)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.player_seek_back, 15)).assertDoesNotExist()

        // 订阅页还没有详情栏，外壳在 Expanded 不悬浮迷你播放器
        rule.onNavItem(subscriptions).performClick()
        rule.onNodeWithContentDescription(str(R.string.player_pause)).assertDoesNotExist()
    }
```

---

## Step 9：验证

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
```

预期：构建通过；JVM 单测 **45** 个通过；UI 测试 **43** 个通过。

> **2026-12-07 验证记录**：Step 1–7 已实现，同日补上 Step 7.1 的 `paneMiniPlayer` 参数和 Step 8 的全部测试。
> - `assembleDebug` ✅
> - `testDebugUnitTest` 45/45 ✅
> - `connectedDebugAndroidTest`（emulator-5554）42/42 ✅
>
> 同日追加"页头固定"和滚动锚点修复（设计决定第 15、16 条），之后重新验证：
> - `assembleDebug` ✅
> - `testDebugUnitTest` 45/45 ✅
> - `connectedDebugAndroidTest` 43/43 ✅
> - 模拟器（Pixel_10_Pro_Fold）：
>   - 折叠态冷启动，首页从顶部"继续收听"开始；滚动时页头不动。
>   - 展开态左栏标题和搜索框固定、右栏正常。2076×2152 窗口下左栏内容不足一屏，没法滚动，所以"滚动时页头不动"在这个尺寸下没有实际看到。
> - 下面的人工检查尚未进行。

**人工检查：**

- [ ] 模拟器窗口 840×704dp（Step 7.4 的 adb 命令），对照 [03-首页-横向.png](../../EchoPod-设计稿/PNG/02-折叠屏/03-首页-横向.png)：
  - 左栏：标题 + 日期，整宽搜索框，紧凑继续收听卡片（"剩余 23 分"），订阅 4 × 2；
  - 右栏：分隔线、"最新更新 · 3 集未听"，前 3 集有橙色圆点，每行描边播放键和分隔线；
  - 迷你播放器在右栏底部，描边、无投影，滚到底最后一集不被挡住。
- [ ] 点右栏迷你播放器的暂停 → 变成播放；把窗口改回手机宽度（`wm size reset`）→ 悬浮迷你播放器也是暂停状态。
- [ ] 切到订阅 Tab：Expanded 下没有迷你播放器（预期，设计决定第 6 条）；切回首页又出现。
- [ ] 左栏、右栏各自滚动；左栏滚到订阅后切到 Compact，不会跳回顶部。
- [ ] 三种宽度下滚动时页头（Expanded 是左栏标题 + 搜索框）固定不动；冷启动时列表从顶部开始。
- [ ] 系统深色模式，对照 [25-首页-深色-横向.png](../../EchoPod-设计稿/PNG/02-折叠屏/25-首页-深色-横向.png)。

---

## 提交顺序一览

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `feat(home): mark new episodes in home state` | `HomeUiState.kt`、`HomeUiStateMapper.kt`、`HomeViewModelTest.kt` | 单测 45 个通过 |
| 2 | `feat(designsystem): add new-episode dot and dense wide card` | `strings.xml`、`EpisodeListItem.kt`、`ContinueListeningCard.kt` | 两个组件的预览 |
| 3 | `feat(shell): add pane mini player style` | `MiniPlayerStyle.kt`、`MiniPlayer.kt`、`MiniPlayerStyleTest.kt` | Pane 预览；单测通过 |
| 4 | `feat(home): add expanded two-pane home` | `HomeWideComponents.kt`、`HomeTwoPane.kt`、`HomeScreen.kt`、`HomeRoute.kt`、`EchoPodNavHost.kt`、`EchoPodApp.kt` | Expanded 预览；模拟器 840×704dp；页头固定 |
| 5 | `test(home): cover expanded home layout` | `HomeScreenTest.kt`、`EchoPodAppTest.kt` | UI 测试 43 个通过 |

> 提交 1 先不加 `PlayEpisodeClicked`（Step 1.1 第 4 处），放到提交 4 和 `HomeRoute.kt` 一起加：`HomeRoute` 里的 `when (event)` 要覆盖所有事件，只加事件不加分支会编译不过。

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| "新单集"规则是近似：节目一天更新两集，只有最新一集有圆点 | 设计决定第 7 条；阶段 10 有"上次查看时间"后改规则，只动 `isNewEpisode()` 和它的单测 |
| 其他页面在 Expanded 没有迷你播放器，用户切到订阅 Tab 就看不到播放控制 | 第 3 周订阅页做双栏时接 `paneMiniPlayer`；在那之前，发现、我的两个占位页也一样。如果第 3 周前就要演示，可以临时让外壳在 Expanded 用 `Pane` 样式悬浮在内容区右下角 |
| 平板（≥ 1200dp）上右栏太宽，单集标题一行很长 | 按比例切分后右栏约 530dp，仍可接受；第 9 周周三全流程回归时如果需要，再给右栏加最大宽度 |
| 左栏在矮窗口（横屏手机 ≥ 840dp 宽但只有 400dp 高）放不下 | 左栏本身是 `LazyColumn`，可以滚动 |
| 书本模式时双栏分隔线压在铰链上 | 周五处理（AGENTS.md §4） |

---

## 下一步（本文档之外）

按 [development-schedule.md](../development-schedule.md) **第 2 周周五**：[week-02-home-friday.md](week-02-home-friday.md)。

- 书本模式（半开、竖向铰链）时，双栏分隔线对齐铰链；
- 折叠 / 展开时滚动位置、播放状态、选中 Tab 的连续性测试；
- 三种宽度浅 / 深色对照设计稿，然后验收 **M1 首页**。
- 差异表第 7 条"滚动后状态栏压住内容"：本日页头固定后已经不会出现，周五对照时确认后改为"已解决"。
