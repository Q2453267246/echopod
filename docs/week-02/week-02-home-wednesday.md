# EchoPod 编码步骤：第 2 周周三 · 首页 Medium —— 常驻搜索框、宽版继续收听、订阅 5 列、最新更新 2 列

> 架构：Clean Architecture + MVVM ｜ UI：Jetpack Compose + Material 3
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 2 周周三 · 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 5（首页部分）
>
> 前置文档：[week-02-home-tuesday.md](week-02-home-tuesday.md)（`HomeViewModel`、`HomeRoute` / `HomeScreen`、Compact 首页、`HomeScreenTest`）
>
> **验证情况**：2026-12-01 在项目副本中按本文代码完整试写了一遍。你的工作区只多了本文和一张截图。
> - `assembleDebug` 通过。
> - `testDebugUnitTest` 共 **44** 个通过：本日不改 ViewModel，没有新增单测。
> - `connectedDebugAndroidTest` 在 `Pixel_10_Pro_Fold` 模拟器（API 37）上 **38** 个全部通过：周二结束时 34 个，删掉 1 个旧的 Medium 用例，新增 `HomeScreenTest` 4 个、`EchoPodAppTest` 1 个。
> - 704×840dp 窗口下的效果见 Step 5 末尾截图。
>
> **实际开发进度（12/07）**：Step 1–4 已在工作区实现（尚未提交），Step 6 的测试 12/07 补齐，Step 7 的自动化验证已通过，见 Step 7 末尾的验证记录。

---

## 0. 现状与目标

**已完成：** Compact 首页完整（周二），包括：
- 页头搜索按钮 + "导入"；
- 继续收听卡片；
- 订阅横滑；
- 最新更新列表（带下载键）；
- 无订阅时的导入引导。

Medium / Expanded 目前也显示 Compact 排版，只是隐藏了页头的"导入"。

**本日要做：** 首页在 Medium（600–839dp，折叠屏展开竖持）下按 [02-展开-竖向首页（Medium）.png](../../EchoPod-设计稿/PNG/02-折叠屏/02-展开-竖向首页（Medium）.png) 排版。尺寸以 `FoldHome.dc.html` 为准。

1. `HomeScreen` 的参数 `showImportButton: Boolean` 换成 `layout: NavigationLayout`，`HomeRoute`、`EchoPodNavHost` 跟着改（Step 1、Step 4）。
2. 新增 2 条文案（Step 1）。
3. 宽版继续收听卡片 `ContinueListeningWideCard`，放在 designsystem（Step 2）。
4. 首页宽屏小组件：页头搜索框、订阅网格一行、最新更新卡片（Step 3）。
5. `HomeScreen` 按 `layout` 分支，新增 Medium 浅 / 深色预览（Step 4）。
6. UI 测试：`HomeScreenTest` 新增 4 个 Medium 用例，`EchoPodAppTest` 新增 1 个（Step 6）。

**不做（周四）：** Expanded 双栏。左栏是页头 + 整宽搜索框 + 继续收听 + 订阅 4 列 × 2 行，右侧是最新更新详情栏，迷你播放器停在详情栏底部。本日结束时 Expanded 先用 Medium 排版。

**不做（第 4 周起）：** 点击节目 / 单集 / 继续播放的目标页；Medium 下的下载入口（第 8 周）。

**完成标准：**

1. `assembleDebug`、`testDebugUnitTest` 通过（44 个）。
2. `connectedDebugAndroidTest` 38 个全部通过。
3. 模拟器窗口宽 600–839dp 时，首页与 [02-展开-竖向首页（Medium）.png](../../EchoPod-设计稿/PNG/02-折叠屏/02-展开-竖向首页（Medium）.png) 一致：
   - 页头右侧是"搜索节目或主播"搜索框，没有"导入"；
   - 继续收听是单行宽卡片；
   - 我的订阅 5 列一行；
   - 最新更新是两列卡片。

### 设计决定

| # | 决定 | 原因 |
|---|---|---|
| 1 | `HomeScreen` 接收 `layout: NavigationLayout`，取代 `showImportButton` | Medium 和 Compact 有五处不同（页头、继续收听、订阅、最新更新标题、最新更新列表），一个布尔值不够。直接用外壳已有的 `NavigationLayout`，不再定义首页自己的枚举。窗口宽度仍由外壳读取，页面不读（AGENTS.md §4） |
| 2 | 除 `BottomBar` 外都走宽屏排版，周四再给 `ExpandedRail` 单独做双栏 | 今天结束时 Expanded 的显示比 Compact 排版更接近设计稿。周四只需在 `HomeScreen` 里加一个 `ExpandedRail` 分支 |
| 3 | 页头搜索框是**按钮**，点击切到"发现" Tab，发同一个 `HomeEvent.SearchClicked` | 设计稿里搜索框链接到 `FoldDiscover.dc.html`，首页不输入文字。`HomeRoute` 的事件分发不用改 |
| 4 | 宽版继续收听卡片做成 designsystem 的新组件 `ContinueListeningWideCard`，与 Compact 卡片共用 `ContinueListeningState` | 两种卡片结构不同：Compact 上下两段、有"38:12 / 61:05"；宽版单行、无时间。硬塞进一个组件要加很多参数。周四 Expanded 左栏也用宽版卡片。播放键抽成私有的 `PlayToggleButton`，两个卡片共用 |
| 5 | 订阅只显示前 5 个，一行 5 列，列宽 = (宽度 − 4 × 14) / 5，其余从"全部 12 ›"进入 | 设计稿 Medium 只有一行。不足 5 个时用空位补齐，封面大小不变 |
| 6 | 订阅网格和最新更新两列都用 `Row` + `weight(1f)`，不用 `LazyVerticalGrid` | 它们都在整页的 `LazyColumn` 里，嵌套同方向的懒加载网格会报错（无限高度约束）。最新更新按 2 个一组拆成多行，每行一个 `item`，仍然按需组合 |
| 7 | 同一行两张卡片等高：`Row(Modifier.height(IntrinsicSize.Min))` + 卡片 `fillMaxHeight()` | 设计稿一行两张卡片高度一致；标题一行、一行两行混排时不等高会很显眼 |
| 8 | 最新更新卡片不显示节目名和下载键，元信息只有"2 小时前 · 48 分钟"（正在听的显示"剩余 12 分"） | 设计稿 Medium 卡片就是这样，封面已表明节目。下载入口第 8 周做下载时再定 Medium 放在哪里（长按菜单或单集详情） |
| 9 | 已听完的单集，卡片标题变灰（`textSecondary` + Medium 字重） | 和 Compact `EpisodeListItem` 一致；卡片没有状态图标，这是唯一能看出"已听完"的地方 |
| 10 | 最新更新标题在 Medium 不显示"下拉刷新" | 设计稿 Medium 没有这行提示 |
| 11 | 区块间距 Medium 26、Compact 24；其余间距共用 | 分别取自 `FoldHome.dc.html`（gap 26）和 `Main.dc.html`（gap 24）。顶部：Compact `contentPadding` 20 + 页头 8 = 28，正好等于 Medium 的 `padding-top: 28`，不用分支 |
| 12 | Medium UI 测试用 `DeviceConfigurationOverride.ForcedSize(616×840dp)` 固定内容区尺寸 | 616 = 704dp 窗口 − 88dp Rail，与设计稿一致。测试结果不随模拟器 / 真机的屏幕宽度变化 |

---

## 0.1 文件位置一览（新建 / 修改哪些文件、放在哪个包）

源码根目录：`app/src/main/java/com/echopod/`；测试根目录：`app/src/androidTest/java/com/echopod/`。

```text
app/src/
├── main/
│   ├── java/com/echopod/
│   │   ├── core/designsystem/component/
│   │   │   └── ContinueListeningCard.kt          # 修改：新增 ContinueListeningWideCard，抽出 PlayToggleButton（Step 2）
│   │   └── presentation/
│   │       ├── feature/home/
│   │       │   ├── HomeWideComponents.kt         # 新建：搜索框、订阅网格一行、最新更新卡片（Step 3）
│   │       │   ├── HomeScreen.kt                 # 修改：showImportButton → layout，Medium 分支，Medium 预览（Step 4）
│   │       │   └── HomeRoute.kt                  # 修改：showImportButton → layout（Step 1）
│   │       └── navigation/EchoPodNavHost.kt      # 修改：传 layout（Step 1）
│   └── res/values/strings.xml                    # 修改：新增 2 条（Step 1）
└── androidTest/java/com/echopod/presentation/
    ├── feature/home/HomeScreenTest.kt            # 修改：参数改名，新增 Medium 用例 4 个，删 1 个（Step 6）
    └── shell/EchoPodAppTest.kt                   # 修改：新增 Medium 搜索框 → 发现页（Step 6）
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `strings.xml` | `app/src/main/res/values/strings.xml` | —（资源文件） | 修改 | Step 1 |
| `HomeRoute.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeRoute.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 1 |
| `EchoPodNavHost.kt` | `app/src/main/java/com/echopod/presentation/navigation/EchoPodNavHost.kt` | `com.echopod.presentation.navigation` | 修改 | Step 1 |
| `ContinueListeningCard.kt` | `app/src/main/java/com/echopod/core/designsystem/component/ContinueListeningCard.kt` | `com.echopod.core.designsystem.component` | 修改 | Step 2 |
| `HomeWideComponents.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeWideComponents.kt` | `com.echopod.presentation.feature.home` | 新建 | Step 3 |
| `HomeScreen.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeScreen.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 4 |
| `HomeScreenTest.kt` | `app/src/androidTest/java/com/echopod/presentation/feature/home/HomeScreenTest.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 6 |
| `EchoPodAppTest.kt` | `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt` | `com.echopod.presentation.shell` | 修改 | Step 6 |

**为什么这样放：**

- **`ContinueListeningWideCard` 在 designsystem**：和 Compact 卡片同一个文件，共用 `ContinueListeningState`、阴影、播放键，是通用的卡片样式。
- **搜索框、订阅网格一行、最新更新卡片在 `feature/home`**：三者都只在首页出现，并且直接接收 `HomeSubscription` / `HomeEpisode`。设为 `internal`，周四的 Expanded 分支在同一包里复用。

  发现页的搜索框是可以输入的真输入框，第 7 周单独做。

---

## Step 0：开工前

1. 周二的改动全部提交（[week-02-home-tuesday.md](week-02-home-tuesday.md) 提交 1–4），`testDebugUnitTest` 44 个、`connectedDebugAndroidTest` 34 个通过。
2. 本文的修改以周二文档里的代码为基准。如果你周二的 `HomeScreen.kt` 写法不同（变量名、拆分方式），对照 Step 4 的"改了什么"清单逐处改，不必整文件替换。
3. 对照设计稿：
   - 浅色：[02-展开-竖向首页（Medium）.png](../../EchoPod-设计稿/PNG/02-折叠屏/02-展开-竖向首页（Medium）.png)
   - 深色：[13-展开-竖向首页-深色.png](../../EchoPod-设计稿/PNG/02-折叠屏/13-展开-竖向首页-深色.png)
   - 尺寸：`EchoPod-设计稿/源文件（Claude设计稿HTML）/FoldHome.dc.html`

   | 浅色 | 深色 |
   |---|---|
   | ![02-展开-竖向首页（Medium）](../../EchoPod-设计稿/PNG/02-折叠屏/02-展开-竖向首页（Medium）.png) | ![13-展开-竖向首页-深色](../../EchoPod-设计稿/PNG/02-折叠屏/13-展开-竖向首页-深色.png) |

   本日涉及的 HTML 源文件：

   | 文件 | 用途 |
   |---|---|
   | [FoldHome.dc.html](../../EchoPod-设计稿/源文件（Claude设计稿HTML）/FoldHome.dc.html) | Medium 首页浅色：所有尺寸、间距（下表数值的来源） |
   | [FoldHomeDark.dc.html](../../EchoPod-设计稿/源文件（Claude设计稿HTML）/FoldHomeDark.dc.html) | Medium 首页深色 |
   | [Main.dc.html](../../EchoPod-设计稿/源文件（Claude设计稿HTML）/Main.dc.html) | Compact 首页：Compact 继续收听卡片、区块间距 24（设计决定第 4、11 条） |
   | [FoldDiscover.dc.html](../../EchoPod-设计稿/源文件（Claude设计稿HTML）/FoldDiscover.dc.html) | 页头搜索框点击后的目标页（设计决定第 3 条），本日不实现 |

   > `02-折叠屏/` 里的 `02-首页-竖向.png`、`24-首页-深色-竖向.png` 分别和上面两张是同一个文件（内容完全相同），用哪个都可以。

   从 HTML 读出的数值：

   | 元素 | 数值 |
   |---|---|
   | 内容区内边距 | 上 28、左右 24（外壳已按 Rail 传 24） |
   | 区块间距 | 26；区块标题与内容 12 |
   | 页头搜索框 | 240×48、圆角 24、`container` 底、左右内边距 16、图标 20、图标与文字间距 10、文字 14 |
   | 继续收听 | 圆角 24、内边距 18、间距 18；封面 108；标题 18 / 600；进度条与"剩余"间距 12；播放键 56、图标 22 |
   | 我的订阅 | 5 列、列间距 14；封面与标题间距 8；标题 13 / 500 |
   | 最新更新 | 2 列、行列间距 12；卡片圆角 16、内边距 12；封面 56；标题 14 / 600；元信息 12、上间距 4 |

---

## Step 1：参数改名 + 文案

### 1.1 文案

> **文件**：修改 `app/src/main/res/values/strings.xml`，在 `action_search` 后面加 2 条：

```xml
    <string name="home_search_hint">搜索节目或主播</string>
    <string name="home_episode_meta_short">%1$s · %2$s</string>
```

- `home_search_hint`：Medium 页头搜索框的文字。
- `home_episode_meta_short`：Medium 最新更新卡片的元信息，格式为"2 小时前 · 48 分钟"。

### 1.2 `HomeRoute`

> **文件**：修改 `app/src/main/java/com/echopod/presentation/feature/home/HomeRoute.kt`，`package com.echopod.presentation.feature.home`

三处改动：

```kotlin
// 1) import
import com.echopod.core.adaptive.NavigationLayout

// 2) KDoc 在 @param onOpenSubscriptions 前加一行，onOpenDiscover 的说明补上"搜索框"
 * @param layout 外壳的导航形态，决定首页用 Compact 还是宽屏排版。
 * @param onOpenDiscover 页头搜索按钮 / 搜索框：切到发现 Tab（设计稿搜索按钮链接到发现页，搜索框在那里）。

// 3) 参数与传参：showImportButton: Boolean → layout: NavigationLayout
fun HomeRoute(
    viewModel: HomeViewModel,
    layout: NavigationLayout,
    onImportClick: () -> Unit,
    // …其余参数不变
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(
        state = state,
        layout = layout,
        // …其余不变
    )
}
```

事件分发 `when (event)` 不变：搜索框发的仍是 `HomeEvent.SearchClicked`。

### 1.3 `EchoPodNavHost`

> **文件**：修改 `app/src/main/java/com/echopod/presentation/navigation/EchoPodNavHost.kt`，`package com.echopod.presentation.navigation`

```kotlin
        composable<HomeRoute> {
            HomeRoute(
                viewModel = homeViewModel(),
                layout = layout,                       // 原来是 showImportButton = layout == NavigationLayout.BottomBar
                onImportClick = onImportClick,
                // …其余不变
            )
        }
```

KDoc 里那句也顺手改掉：

```kotlin
 * 页面不自己读窗口尺寸：左右边距、迷你播放器留白、首页排版（[NavigationLayout]）都由这里算好再传入。
```

> 改完这两处，`HomeScreen` 还没改，编译会报错。接着做 Step 2–4 后再编译。

---

## Step 2：宽版继续收听卡片

> **文件**：修改 `app/src/main/java/com/echopod/core/designsystem/component/ContinueListeningCard.kt`，`package com.echopod.core.designsystem.component`

改了什么：

1. 新增 `import androidx.compose.ui.unit.Dp`。
2. Compact 卡片里内联的 48dp 播放键，抽成文件末尾的私有 `PlayToggleButton(isPlaying, onClick, size, iconSize)`，Compact 卡片改成一行调用。
3. 新增 `ContinueListeningWideCard` 和 `WideCardShape`（圆角 24）。
4. 预览新增宽版浅 / 深色两个（宽 616）。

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

private val WideCardShape = RoundedCornerShape(24.dp)

/**
 * 宽屏"继续收听"卡片（Medium 首页）。
 *
 * 设计稿：FoldHome.dc.html。`card` 底、圆角 24、内边距 18、单行排列：
 * 封面 108 + 来源 / 标题 / 进度条与"剩余 23 分钟" + 56dp 播放键。宽屏不显示"38:12 / 61:05"，[ContinueListeningState.time] 不用。
 * 封面与文字整体点击 → [onOpen]；播放键 → [onTogglePlay]。
 */
@Composable
fun ContinueListeningWideCard(
    state: ContinueListeningState,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(CardElevation, WideCardShape, ambientColor = colors.shadow, spotColor = colors.shadow)
            .background(colors.card)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            PodcastCover(title = state.podcastTitle, modifier = Modifier.size(108.dp))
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
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.padding(top = 10.dp),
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
        PlayToggleButton(isPlaying = state.isPlaying, onClick = onTogglePlay, size = 56.dp, iconSize = 22.dp)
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

**说明：**

- **点击区域**：封面 + 文字整体是一个 `clickable`（`onOpen`），播放键是另一个；和 Compact 卡片一样，两个可点击元素不嵌套。
- **标题 `titleLarge`（18 / 600）**：Compact 卡片是 `titleMedium`（16）；宽版卡片更宽，设计稿用 18。
- **`state.time` 不显示**：宽版设计稿只有"剩余 23 分钟"。调用方照样传完整的 `ContinueListeningState`，不用为宽版单独构造。

---

## Step 3：首页宽屏小组件

> **文件**：新建 `app/src/main/java/com/echopod/presentation/feature/home/HomeWideComponents.kt`，`package com.echopod.presentation.feature.home`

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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.component.EpisodeStatus
import com.echopod.core.designsystem.component.PodcastCover
import com.echopod.core.designsystem.component.PodcastGridItem
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.presentation.feature.common.durationText
import com.echopod.presentation.feature.common.relativeTimeText

// 首页宽屏（Medium，周四 Expanded 复用）专用的小组件。设计稿：FoldHome.dc.html。

private val SearchBarShape = RoundedCornerShape(24.dp)
private val EpisodeCardShape = RoundedCornerShape(16.dp)

/** Medium 订阅一行几列（设计稿 5 列，gap 14）。 */
internal const val MediumSubscriptionColumns = 5
private val SubscriptionGridGap = 14.dp

/**
 * 页头右侧的搜索框样式按钮：240×48、圆角 24、`container` 底、图标 20 + "搜索节目或主播"。
 *
 * 首页不在这里输入：设计稿点击后跳到发现页，搜索框在那里。所以它是一个按钮，发 [HomeEvent.SearchClicked]。
 */
@Composable
internal fun HomeSearchBar(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    Row(
        modifier = modifier
            .width(240.dp)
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
 * "我的订阅"网格的一行：[columns] 列等宽，只显示前 [columns] 个，其余从"全部 N"进入订阅页。
 * 不足 [columns] 个时用空位补齐，列宽不变。
 */
@Composable
internal fun SubscriptionGridRow(
    subscriptions: List<HomeSubscription>,
    columns: Int,
    onPodcastClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown = subscriptions.take(columns)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SubscriptionGridGap),
    ) {
        shown.forEach { podcast ->
            PodcastGridItem(
                title = podcast.title,
                onClick = { onPodcastClick(podcast.podcastId) },
                modifier = Modifier.weight(1f),
                hasUpdate = podcast.hasUpdate,
            )
        }
        repeat(columns - shown.size) { Spacer(Modifier.weight(1f)) }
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

**说明：**

- **`HomeSearchBar` 的语义**：`clickable(role = Role.Button)` 会合并子节点文字，读屏读作"搜索节目或主播，按钮"。图标的 `contentDescription = null`，避免读两遍"搜索"。
- **触控目标**：搜索框高 48；订阅网格项约 107×140；卡片高 80 以上，都超过 48dp。
- **`SubscriptionGridRow` 只画一行**：周四 Expanded 要 4 列 × 2 行。到时候把 `take(columns)` 改成 `take(columns * rows)` 并 `chunked(columns)`，现在不提前加参数。

---

## Step 4：`HomeScreen` 按 `layout` 分支

> **文件**：修改 `app/src/main/java/com/echopod/presentation/feature/home/HomeScreen.kt`，`package com.echopod.presentation.feature.home`

改了什么（对照周二的版本）：

| 位置 | 改动 |
|---|---|
| import | 新增 `IntrinsicSize`、`fillMaxHeight`、`height`、`itemsIndexed`、`NavigationLayout`、`ContinueListeningWideCard` |
| 顶部常量 | 新增 `WideSectionGap = 26.dp`、`EpisodeCardGap = 12.dp`、`EpisodeCardColumns = 2` |
| KDoc + 签名 | `showImportButton: Boolean` → `layout: NavigationLayout`；函数开头算出 `compact`、`sectionGap` |
| 页头 | `HomeHeader(state, compact, …)`：Compact 搜索按钮 + "导入"，否则 `HomeSearchBar` |
| 继续收听 | `SectionGap` → `sectionGap`；Compact 用 `ContinueListeningCard`，否则 `ContinueListeningWideCard` |
| 我的订阅 | `SectionGap` → `sectionGap`；Compact 仍是 `LazyRow`，否则 `SubscriptionGridRow`（5 列） |
| 最新更新标题 | `hint` 只在 Compact 显示；下边距 Compact 8，Medium 12 |
| 最新更新列表 | Compact 仍是 `EpisodeListItem` + 下载键；否则按 2 个一组 `itemsIndexed`，每行两张 `LatestEpisodeCard` |
| 预览 | 三个原有预览改传 `layout = NavigationLayout.BottomBar`；新增 "Home · Medium · Light / Dark"（宽 616） |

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

/**
 * 首页（无状态）。区块顺序与设计稿一致：页头 → 继续收听 → 我的订阅 → 最新更新；
 * 加载完且没有订阅时，页头下面只显示导入引导。
 *
 * [layout] 由外壳按窗口宽度算好传入，页面自己不读窗口尺寸：
 * - [NavigationLayout.BottomBar]（Compact）：页头搜索按钮 + "导入"、订阅横滑、最新更新单列列表（带下载键）。
 * - 其余（Medium；Expanded 在周四改成双栏前也先用它）：页头常驻搜索框、无"导入"（Rail 有 +）、
 *   宽版继续收听卡片、订阅 5 列一行、最新更新两列卡片。
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    layout: NavigationLayout,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 16.dp,
    bottomExtraPadding: Dp = 0.dp,
) {
    val compact = layout == NavigationLayout.BottomBar
    val sectionGap = if (compact) SectionGap else WideSectionGap
    LazyColumn(
        state = rememberLazyListState(),
        modifier = modifier
            .fillMaxSize()
            .testTag(HomeListTag),
        contentPadding = PaddingValues(top = 20.dp, bottom = 16.dp + bottomExtraPadding),
    ) {
        item(key = "top-inset") {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        }
        item(key = "header") {
            HomeHeader(state, compact, onEvent, Modifier.padding(horizontal = horizontalPadding))
        }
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
                        SubscriptionGridRow(
                            subscriptions = state.subscriptions,
                            columns = MediumSubscriptionColumns,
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
        item(key = "bottom-inset") {
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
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
    val colors = EchoPodTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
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
                modifier = Modifier.padding(start = 16.dp),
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
private fun HomeEmptyState(onImportClick: () -> Unit, modifier: Modifier = Modifier) {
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

@Composable
private fun HomeContinueListening.toCardState() = ContinueListeningState(
    podcastTitle = podcastTitle,
    source = episodeNumber?.let { stringResource(R.string.home_continue_source, podcastTitle, it) } ?: podcastTitle,
    title = title,
    remaining = stringResource(R.string.home_continue_remaining, remainingMinutes),
    progress = progress,
    time = stringResource(R.string.home_continue_time, formatMinutesSeconds(positionMs), formatMinutesSeconds(durationMs)),
    isPlaying = false, // 阶段 4 接入真实播放后，由"当前播放的是不是这一集"决定
)

@Composable
private fun HomeEpisode.toItemState() = EpisodeListItemState(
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
)

// ---- 预览：Compact 与 01-首页.png、14-首页-深色.png 对比；Medium 与 02-展开-竖向首页（Medium）.png、13-展开-竖向首页-深色.png 对比 ----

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
```

**说明：**

- **`compact` 在函数开头算一次**，下面各区块都用它判断。周四加 Expanded 时，Expanded 走的是另一套双栏结构，届时在函数开头按 `layout` 分到不同的函数，而不是在每个区块里再加一层判断。
- **两列网格的 `key` 取行首单集 ID**：同一行的单集不变，key 就不变，滚动位置稳定。新单集插到最前面时，所有行都会重新分组，会导致整列重组，但最新更新只有几十条，可以接受。
- **列表状态 `rememberLazyListState()` 没变**：Compact ↔ Medium 切换（折叠 / 展开）时，`HomeScreen` 还是同一个调用位置，列表状态保留。区块对应的 item key（`header`、`continue`、`subscriptions`、`latest-header`）两种排版相同，所以第一屏的位置能对上；如果停在最新更新中间，Compact 的单集 key 和 Medium 的行 key 不同，会回到附近的区块，不会回到顶部。

---

## Step 5：编译、看预览、看模拟器

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

预期：构建通过；JVM 单测 44 个通过（本日没有改 ViewModel，不新增单测）。

**看预览：** Android Studio 打开 `HomeScreen.kt`：
- "Home · Medium · Light"对照 [02-展开-竖向首页（Medium）.png](../../EchoPod-设计稿/PNG/02-折叠屏/02-展开-竖向首页（Medium）.png)；
- "Home · Medium · Dark"对照 [13-展开-竖向首页-深色.png](../../EchoPod-设计稿/PNG/02-折叠屏/13-展开-竖向首页-深色.png)；
- 打开 `ContinueListeningCard.kt` 看宽版卡片的两个预览。

**看模拟器：** `Pixel_10_Pro_Fold` 展开后的窗口宽度不一定落在 600–839dp。用 adb 把窗口改成设计稿的 704×840dp（1848×2205px，密度 420）来看 Medium：

```sh
adb -s emulator-5554 shell wm size 1848x2205
adb -s emulator-5554 shell wm density 420
```

看完恢复：

```sh
adb -s emulator-5554 shell wm size reset && adb -s emulator-5554 shell wm density reset
```

试写时的截图（704×840dp，浅色；日期是运行当天，订阅封面颜色按标题哈希选择，与设计稿手选的颜色不同，见周二文档"风险与应对"）：

| 设计稿 | 试写截图 |
|---|---|
| ![02-展开-竖向首页（Medium）](../../EchoPod-设计稿/PNG/02-折叠屏/02-展开-竖向首页（Medium）.png) | ![Medium 首页](../assets/week-02-home-wednesday-medium.png) |

---

## Step 6：UI 测试

### 6.1 `HomeScreenTest`

> **文件**：修改 `app/src/androidTest/java/com/echopod/presentation/feature/home/HomeScreenTest.kt`，`package com.echopod.presentation.feature.home`

改了什么：

1. `setHome` 去掉 `showImportButton` 参数，改传 `layout = NavigationLayout.BottomBar`。新增 `setMediumHome`，把内容区固定为 616×840dp。
2. 删掉周二的 `medium_hidesHeaderImportButton`，由下面第一个新用例取代。
3. 新增 4 个 Medium 用例：

   | 用例 | 验证 |
   |---|---|
   | `medium_headerShowsSearchBar_insteadOfButtons` | 没有"导入"和圆形搜索按钮；搜索框高 ≥ 48dp，点击发 `SearchClicked` |
   | `medium_continueCard_opensAndToggles` | 显示"剩余 23 分钟"、不显示"38:12 / 61:05"；点标题、点播放键发出两个事件；播放键宽 ≥ 48dp |
   | `medium_subscriptions_firstFiveInOneRow` | 前 5 个订阅同一行，第 6 个不显示 |
   | `medium_latestEpisodes_twoColumnCards` | 第 1、2 集同一行且第 2 集在右列，第 3 集换行回左列；元信息"2 小时前 · 48 分钟"；没有下载键；点击发 `EpisodeClicked` |

完整文件：

```kotlin
package com.echopod.presentation.feature.home

import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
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
 * Medium 用例把内容区固定为 616×840dp（704dp 窗口减去 88dp Rail，与设计稿一致），
 * 与模拟器 / 真机的屏幕宽度无关。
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

        val tops = sample.subscriptions.take(5).map {
            rule.onNodeWithText(it.title).assertIsDisplayed().getUnclippedBoundsInRoot().top
        }
        assertEquals(1, tops.distinct().size)
        rule.onNodeWithText(sample.subscriptions[5].title).assertDoesNotExist()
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
}
```

**说明：**

- **`onAllNodesWithText(…).onFirst()`**："在深夜写代码的人，都在想些什么"在最新更新里也有一条。它在 840dp 高的视口之外，但 `LazyColumn` 可能预先组合下一行，所以按树中顺序取第一个，也就是继续收听卡片。
- **`DeviceConfigurationOverride.ForcedSize`**：`ui-test` 1.7 起提供，BOM `2025.05.01` 已包含，不用加依赖。尺寸比屏幕大时会自动缩小密度，测试里的 dp 断言不受影响。

### 6.2 `EchoPodAppTest`

> **文件**：修改 `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt`，`package com.echopod.presentation.shell`

在 `expanded_hidesMiniPlayer` 前面加一个用例（所需 import 已有）：

```kotlin
    @Test
    fun medium_homeSearchBar_opensDiscover() {
        setApp(NavigationLayout.MediumRail)

        rule.onNodeWithText(str(R.string.home_search_hint)).performClick()

        rule.onNavItem(str(R.string.nav_discover)).assertIsSelected()
    }
```

这个用例走完整链路：外壳传 `layout` → `HomeRoute` → 搜索框 → `onOpenDiscover` → 切 Tab。`HomeScreenTest` 只测到事件发出，这里确认事件真的切到了发现页。

---

## Step 7：验证

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
```

预期：构建通过；JVM 单测 **44** 个通过；UI 测试 **38** 个通过。

> **12/07 验证记录**（在 `Pixel_10_Pro_Fold` 模拟器上，API 37）：
>
> | 命令 | 结果 |
> |---|---|
> | `assembleDebug` | ✅ 通过 |
> | `testDebugUnitTest` | ✅ 44 / 44 |
> | `connectedDebugAndroidTest` | ✅ 38 / 38 |
>
> - 测试按 Step 6 的代码加入：`HomeScreenTest` 删掉 `medium_hidesHeaderImportButton`，新增 4 个 Medium 用例；`EchoPodAppTest` 新增 `medium_homeSearchBar_opensDiscover`。
> - `medium_subscriptions_firstFiveInOneRow` 里的 5 改用常量 `MediumSubscriptionColumns`，和实现保持一致。
> - 下面的人工检查尚未进行。

**人工检查：**

- [ ] 模拟器窗口 704×840dp（Step 5 的 adb 命令），对照设计稿检查：
  - 页头右侧是搜索框，没有"导入"；Rail 顶部有 +；
  - 继续收听是单行卡片：封面 108、"剩余 23 分钟"、56dp 播放键；
  - 我的订阅 5 个一行，前三个有更新圆点；"全部 12 ›"在右上；
  - 最新更新两列卡片，同一行等高；
  - 迷你播放器 68dp，带快退 / 快进。
- [ ] 点搜索框切到发现 Tab；点"全部 12 ›"切到订阅 Tab；点 Rail 的 + 弹出导入对话框。
- [ ] 最新更新滚到底，最后一行不被迷你播放器挡住（`bottomExtraPadding`）。
- [ ] 窗口在 Compact ↔ Medium 之间切换（`wm size reset` 与上面的尺寸来回切）：
  - 首页排版跟着变；
  - 迷你播放器继续播放；
  - 停在顶部区块时，滚动位置不跳回顶部。
- [ ] 系统切到深色模式，对照 [13-展开-竖向首页-深色.png](../../EchoPod-设计稿/PNG/02-折叠屏/13-展开-竖向首页-深色.png)。
- [ ] 窗口宽度 ≥ 840dp（Expanded）时：暂时显示 Medium 排版，周四再改成双栏。

---

## 提交顺序一览

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `feat(designsystem): add wide continue listening card` | `ContinueListeningCard.kt` | 编译通过；宽版卡片两个预览 |
| 2 | `feat(home): add medium home layout` | `strings.xml`、`HomeWideComponents.kt`、`HomeScreen.kt`、`HomeRoute.kt`、`EchoPodNavHost.kt` | `assembleDebug`、单测 44 个；Medium 预览与设计稿一致 |
| 3 | `test(home): cover medium home layout` | `HomeScreenTest.kt`、`EchoPodAppTest.kt` | UI 测试 38 个通过 |

> 提交 2 必须同时包含 `HomeRoute.kt` 和 `EchoPodNavHost.kt`。`HomeScreen` 改了参数，单独提交任何一个都编译不过。

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| 订阅标题很长（"城市漫游者与他的朋友们"）时，5 列中的标题被截断 | `PodcastGridItem` 标题单行 + 省略号，与设计稿一致；完整标题在订阅页和节目详情可见 |
| 600dp 附近（Medium 下限）5 列封面偏小 | 600 − 88（Rail）− 48（左右边距）= 464dp，扣掉 4 个间距后每列约 82dp，比 Compact 的 96dp 略小；`PodcastCover` 的首字号按封面边长的 0.47 倍计算，不会溢出 |
| 最新更新数量为奇数时最后一行只有一张卡片 | 用 `Spacer(weight(1f))` 补位，卡片保持半宽，不会拉满整行 |
| 折叠 / 展开时停在最新更新中间，滚动位置偏移 | 见 Step 4 说明：Compact 的单集 key 和 Medium 的行 key 不同。实际回到附近区块；周五的连续性检查再看是否需要按"第一个可见单集"换算位置 |
| Medium 下没有下载入口 | 设计稿如此（设计决定第 8 条）；第 8 周做下载页时在单集详情 / 长按菜单补上，不影响首页 |

---

## 下一步（本文档之外）

按 [development-schedule.md](../development-schedule.md) **第 2 周周四**：首页 Expanded（≥ 840dp），对照 [03-首页-横向.png](../../EchoPod-设计稿/PNG/02-折叠屏/03-首页-横向.png)，尺寸以 `FoldHomeLandscape.dc.html` 为准。

- **左栏**：页头 + 整宽搜索框 + 宽版继续收听（`ContinueListeningWideCard`，封面缩小）+ 我的订阅 4 列 × 2 行（`SubscriptionGridRow` 扩展为多行）。
- **右栏**："最新更新 · 3 集未听"列表，条目带播放键（`EpisodeListItem` + `EpisodePlayButton`）。
- **迷你播放器**：停在右栏底部。
- **结构**：`HomeScreen` 在函数开头按 `layout` 分出 `ExpandedRail` 分支；两栏分隔线与书本模式铰链对齐（AGENTS.md §4）。

文档名：`week-02-home-thursday.md`。
