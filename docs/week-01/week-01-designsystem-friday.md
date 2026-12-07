# EchoPod 编码步骤：首页组件 —— 节目网格项、单集条目、继续收听卡片

> 架构：Clean Architecture + MVVM ｜ UI：Jetpack Compose + Material 3
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 1 周周五 · [week-01-plan.md](week-01-plan.md) §周五（5.1–5.6，按"首页优先"调整）· 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 1 收尾
>
> 前置文档：[week-01-designsystem-thursday.md](week-01-designsystem-thursday.md)（周四：按钮、区块标题、进度条、筛选标签、提示条）
>
> **2026-11-30 调整（首页优先）**：项目节奏改为"首页 → 导入 → 其余"，"我的订阅"是首页最重要的内容。所以本文只做首页用到的三个组件，按 **我的订阅 → 最新更新 → 继续收听** 的顺序；搜索结果用的 `PodcastListItem` 延后到阶段 8，代码保留在 [附录 A](#附录-a延后到阶段-8-的-podcastlistitem)。
>
> **验证情况**：2026-11-30 在项目副本中按本文代码完整试写了一遍（你的工作区没有改动），在 `Pixel_10_Pro_Fold` 模拟器（API 37）上 `assembleDebug`、`testDebugUnitTest`、`connectedDebugAndroidTest`（现有 23 个 + 本文 4 个，共 **27** 个）全部通过；颜色规则 `grep` 检查通过。附录 A 的代码也在同一副本中验证过（`TextHighlightTest` 4 个、对应 UI 测试 1 个通过）。

---

## 0. 现状与目标

**已完成：** 外壳与导航（M0）；`MiniPlayer`；颜色令牌、`tabularNumbers()`、图标集、`PodcastCover`；周四的 `EchoPodButton`、`SectionHeader`、`EchoPodProgressBar`、`FilterChipRow`、`InlineBanner`；`DesignSystemComponentsTest`（周四 6 个）。UI 测试共 23 个全部通过。

**本文要做（按首页从重要到次要排序）：**

| 顺序 | 组件 | 首页位置 | 步骤 |
|---|---|---|---|
| 1 | `PodcastGridItem` | **我的订阅**（Compact 横滑、Medium 5 列网格）；订阅页网格也用它 | Step 2 |
| 2 | `EpisodeListItem` + 尾部按钮 | 最新更新（Compact 1 列、Medium 2 列） | Step 3 |
| 3 | `ContinueListeningCard` | 继续收听 | Step 4 |
| — | 文案 | 三个组件共用 | Step 1 |
| — | `DesignSystemGallery` | 组件总览预览 | Step 5 |
| — | 追加 4 个 UI 测试 | — | Step 6 |
| — | 第 1 周验收 | — | Step 7 |

**不做：**

- `PodcastListItem` 与关键词高亮 `keywordRanges`：只在搜索结果用，延后到阶段 8（第 7 周），代码见附录 A。
- 首页本身（`HomeViewModel`、三种断点布局）：第 2 周，见文末"下一步"。
- 节目详情页的单集列表样式（见差异表第 9 条）；下载、长按菜单的实际功能（本周只暴露回调）。

**完成标准：**

1. `assembleDebug`、`testDebugUnitTest` 通过。
2. `connectedDebugAndroidTest` 在模拟器上 27 个全部通过。
3. 组件总览的浅 / 深色预览与 [01-设计语言-QuietPaper.png](../../EchoPod-设计稿/PNG/00-设计语言/01-设计语言-QuietPaper.png)、[01-首页.png](../../EchoPod-设计稿/PNG/01-手机/01-首页.png) 对比通过。

### 与 week-01-plan.md 的差异（逐项对照设计稿 HTML 后的修正）

| # | 周计划写法 | 本文写法 | 依据 |
|---|---|---|---|
| 1 | 周五做 `EpisodeListItem`、`PodcastGridItem` / `PodcastListItem`、`ContinueListeningCard` | 只做首页三件套，顺序：网格项 → 单集条目 → 继续收听；`PodcastListItem` 延后到阶段 8 | 2026-11-30 节奏调整：首页优先，"我的订阅"最重要 |
| 2 | `PodcastGridItem(subtitleIsWarning)`，另说"封面 dimmed" | 合并为 **`refreshFailed`**：同时控制副标题 `warning` 色和封面变暗 | Subscriptions.dc.html 中两者总是同时出现（"写代码的猫"：封面 `opacity:.55` + 副标题 `#A4561F`），分成两个参数容易只设一个 |
| 3 | `podcastGrid_unreadBadge`：显示"3" | 断言整项的 **`stateDescription`** 为"3 集未听" | `PodcastCover` 清空了语义（徽标是装饰），测试找不到文字"3"；读屏应读"代码与咖啡，3 集未听"而不是孤零零的"3" |
| 4 | 尾部只给 `trailing` 插槽 | 另提供 `EpisodeDownloadButton`、`EpisodePlayButton`、`EpisodeMoreButton` | 首页和节目详情都要用，放在组件文件里避免每个页面各写一遍 |
| 5 | — | 尾部按钮 `Modifier.size(48.dp)` | M3 `IconButton` 可见区域只有 40dp，测试量到 40.2dp 失败；设计稿是 48，`MiniPlayer` 的 `SkipButton` 也是这样做的 |
| 6 | 已播放"标题改为 textSecondary" | 同时字重降为 **Medium** | PodcastDetail.dc.html 已播放单集 `font-weight:500;color:#6B675F` |
| 7 | 下载中（未定颜色） | 环形进度 + "下载中"用 `textSecondary` 常规字重 | 设计稿没有下载中的条目示例；已下载 / 播放中是完成态才用 brand 强调 |
| 8 | 继续收听"`shadow` 两层投影" | 一层 `Modifier.shadow(4.dp)`，颜色用 `shadow` 令牌 | Compose 的 `shadow` 只有一层；4dp 的系统阴影已经同时有近处深、远处淡的效果 |
| 9 | `EpisodeListItem`"节目详情为圆形描边播放按钮 + 更多" | 本文只做带封面的通用条目 | 节目详情页的单集列表不带封面、元信息在标题**上方**、行间有分割线（PodcastDetail.dc.html），结构不同；做节目详情时再决定加参数还是单独写 |
| 10 | 文案 5 条 | 文案 **8** 条 | 另加 `player_resume`（"继续播放"）、`podcast_has_update`、`podcast_unread_count`；`action_subscribe` / `action_subscribed` 随 `PodcastListItem` 放到附录 A |
| 11 | 组件测试共 5 个 | 周四 6 个 + 周五 4 个 = 10 个 | 周五新增：网格徽标语义、长按、尾部按钮独立点击、卡片播放 / 打开分离 |

---

## 0.1 文件位置一览（新建 / 修改哪些文件、放在哪个包）

源码根目录：`app/src/main/java/com/echopod/`（包名前缀 `com.echopod`）；资源根目录：`app/src/main/res/`。

```text
app/src/
├── main/
│   ├── java/com/echopod/core/designsystem/component/
│   │   ├── PodcastGridItem.kt           # 新建：节目网格项（我的订阅）（Step 2）
│   │   ├── EpisodeListItem.kt           # 新建：单集条目 + 状态 + 三个尾部按钮（Step 3）
│   │   ├── ContinueListeningCard.kt     # 新建：继续收听卡片（Step 4）
│   │   └── DesignSystemGallery.kt       # 新建：组件总览，只有 @Preview（Step 5）
│   └── res/values/
│       └── strings.xml                  # 修改：新增 8 条文案（Step 1）
└── androidTest/java/com/echopod/core/designsystem/component/
    └── DesignSystemComponentsTest.kt    # 修改：追加 4 个测试（Step 6）
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `strings.xml` | `app/src/main/res/values/strings.xml` | —（资源文件，代码中用 `com.echopod.R.string.xxx`） | 修改 | Step 1 |
| `PodcastGridItem.kt` | `app/src/main/java/com/echopod/core/designsystem/component/PodcastGridItem.kt` | `com.echopod.core.designsystem.component` | 新建 | Step 2 |
| `EpisodeListItem.kt` | `app/src/main/java/com/echopod/core/designsystem/component/EpisodeListItem.kt` | `com.echopod.core.designsystem.component` | 新建 | Step 3 |
| `ContinueListeningCard.kt` | `app/src/main/java/com/echopod/core/designsystem/component/ContinueListeningCard.kt` | `com.echopod.core.designsystem.component` | 新建 | Step 4 |
| `DesignSystemGallery.kt` | `app/src/main/java/com/echopod/core/designsystem/component/DesignSystemGallery.kt` | `com.echopod.core.designsystem.component` | 新建 | Step 5 |
| `DesignSystemComponentsTest.kt` | `app/src/androidTest/java/com/echopod/core/designsystem/component/DesignSystemComponentsTest.kt` | `com.echopod.core.designsystem.component` | 修改 | Step 6 |

附录 A 的三个文件（`PodcastListItem.kt`、`TextHighlight.kt`、`TextHighlightTest.kt`）到阶段 8 再建，位置见附录。

**为什么这样放：**

- 三个组件只接收 `String`、`Float`、`Boolean` 和本文件里定义的小数据类（`EpisodeListItemState`、`ContinueListeningState`），**不依赖 `domain` 模型**，所以是通用组件 → `core/designsystem/component`。第 2 周做首页时，由 `HomeViewModel` 把 `Podcast` / `Episode` 映射成这些状态，组件不知道业务模型长什么样。
- `EpisodeStatus`、`EpisodeListItemState` 和组件写在同一个文件：它们只为这个组件存在。
- `DesignSystemGallery.kt` 只有 `private` 预览函数，不会被任何运行时代码调用；放在组件同包，能直接访问所有组件。

---

## Step 0：开工前

1. 周四的改动先按 [week-01-designsystem-thursday.md](week-01-designsystem-thursday.md)"提交顺序一览"提交完（共 4 次）。
2. 跑一遍 UI 测试，确认起点是 23 个全部通过：

   ```sh
   ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
   ```

3. 对照设计稿：[01-首页.png](../../EchoPod-设计稿/PNG/01-手机/01-首页.png)（我的订阅 / 最新更新 / 继续收听）、[02-首页-竖向.png](../../EchoPod-设计稿/PNG/02-折叠屏/02-首页-竖向.png)（Medium 5 列订阅）、[04-订阅.png](../../EchoPod-设计稿/PNG/01-手机/04-订阅.png)（网格项的副标题、徽标、刷新失败）、[01-设计语言-QuietPaper.png](../../EchoPod-设计稿/PNG/00-设计语言/01-设计语言-QuietPaper.png)"单集条目"。

---

## Step 1：文案

> **文件**：修改 `app/src/main/res/values/strings.xml`（资源文件，无 `package`）

在 `</resources>` 前追加：

```xml
    <!-- 设计系统组件：首页的节目网格项、单集条目、继续收听卡片 -->
    <string name="episode_status_playing">播放中</string>
    <string name="episode_status_downloaded">已下载</string>
    <string name="episode_status_downloading">下载中</string>
    <string name="action_download">下载</string>
    <string name="action_more">更多</string>
    <string name="player_resume">继续播放</string>
    <string name="podcast_has_update">有更新</string>
    <string name="podcast_unread_count">%1$d 集未听</string>
```

- `podcast_unread_count` 用 `%1$d`：中文没有单复数，不需要 `plurals`。以后加英文时改成 `<plurals>`。
- `podcast_has_update` / `podcast_unread_count` 给 Step 2 的读屏用；`episode_*` / `action_download` / `action_more` 给 Step 3；`player_resume` 给 Step 4。

---

## Step 2：`PodcastGridItem`（我的订阅）

> **文件**：新建 `app/src/main/java/com/echopod/core/designsystem/component/PodcastGridItem.kt`，`package com.echopod.core.designsystem.component`

首页最重要的区块，先做。

| 用法 | 宽度 | 标题 | 副标题 |
|---|---|---|---|
| 首页"我的订阅"（Compact 横滑） | `Modifier.width(96.dp)` | 13 Medium | 无 |
| 首页"我的订阅"（Medium 5 列网格） | 填满单元格 | 13 Medium | 无 |
| 订阅页网格（第 4 周） | 填满单元格 | 13 SemiBold（`emphasizeTitle = true`） | 12 `textSecondary`，上边距 2；刷新失败时 `warning` |

封面与标题间距 8；封面可带更新圆点（`hasUpdate`）、未听数徽标（`unreadCount`）、刷新失败变暗（`refreshFailed`）。

```kotlin
package com.echopod.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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

/**
 * 节目网格项：方形封面 + 标题 + 可选副标题。
 *
 * 设计稿：Main.dc.html"我的订阅"（固定宽 96，标题 Medium）、Subscriptions.dc.html 网格（填满列宽，标题 SemiBold）。
 * 宽度由调用方决定：首页 `Modifier.width(96.dp)`，订阅页网格不传（填满单元格）。
 *
 * 封面上的更新圆点与未听数徽标是装饰（[PodcastCover] 清空了语义），所以在整项上用
 * `stateDescription` 朗读"有更新，3 集未听"。
 *
 * @param refreshFailed 刷新失败：副标题改用 `warning`，封面变暗。
 * @param emphasizeTitle 订阅页 SemiBold；首页 Medium。
 */
@Composable
fun PodcastGridItem(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    refreshFailed: Boolean = false,
    hasUpdate: Boolean = false,
    unreadCount: Int = 0,
    emphasizeTitle: Boolean = false,
) {
    val colors = EchoPodTheme.colors
    val updateText = stringResource(R.string.podcast_has_update)
    val unreadText = stringResource(R.string.podcast_unread_count, unreadCount)
    val state = listOfNotNull(
        updateText.takeIf { hasUpdate },
        unreadText.takeIf { unreadCount > 0 },
    ).joinToString("，")
    Column(
        modifier = modifier
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { if (state.isNotEmpty()) stateDescription = state },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PodcastCover(
            title = title,
            modifier = Modifier.fillMaxWidth(),
            hasUpdate = hasUpdate,
            unreadCount = unreadCount,
            dimmed = refreshFailed,
        )
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (emphasizeTitle) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (refreshFailed) colors.warning else colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// ---- 预览：与 01-首页.png"我的订阅"、04-订阅.png 网格对比 ----

@Composable
private fun PodcastGridItemPreviewContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PodcastGridItem("代码与咖啡", {}, Modifier.width(96.dp), hasUpdate = true)
            PodcastGridItem("夜航电台", {}, Modifier.width(96.dp))
            PodcastGridItem("城市漫游者", {}, Modifier.width(96.dp), hasUpdate = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PodcastGridItem("代码与咖啡", {}, Modifier.weight(1f), subtitle = "2 小时前", unreadCount = 3, emphasizeTitle = true)
            PodcastGridItem("慢读", {}, Modifier.weight(1f), subtitle = "11月12日", emphasizeTitle = true)
            PodcastGridItem("写代码的猫", {}, Modifier.weight(1f), subtitle = "刷新失败 · 显示缓存", refreshFailed = true, emphasizeTitle = true)
        }
    }
}

@Preview(name = "PodcastGridItem · Light", widthDp = 390)
@Composable
private fun PodcastGridItemLightPreview() {
    EchoPodTheme(darkTheme = false) { PodcastGridItemPreviewContent() }
}

@Preview(name = "PodcastGridItem · Dark", widthDp = 390)
@Composable
private fun PodcastGridItemDarkPreview() {
    EchoPodTheme(darkTheme = true) { PodcastGridItemPreviewContent() }
}
```

**说明：**

- **读屏朗读**：`PodcastCover` 用 `clearAndSetSemantics {}` 清空了语义，徽标"3"读屏读不到。这里在整项上设置 `stateDescription`，读屏会读成"代码与咖啡，有更新，3 集未听，按钮"。
- `clickable` 会合并子元素语义，所以测试里 `onNodeWithText("代码与咖啡")` 找到的是整项，可以直接断言 `stateDescription`。
- 宽度交给调用方：Compact 横滑行里每项 `width(96.dp)`；Medium 网格里不传宽度，由 `LazyVerticalGrid` 的单元格决定，封面自动保持正方形。

**可验证点：** 预览与 [01-首页.png](../../EchoPod-设计稿/PNG/01-手机/01-首页.png)"我的订阅"、[04-订阅.png](../../EchoPod-设计稿/PNG/01-手机/04-订阅.png) 网格一致。

---

## Step 3：`EpisodeListItem`（最新更新）

> **文件**：新建 `app/src/main/java/com/echopod/core/designsystem/component/EpisodeListItem.kt`，`package com.echopod.core.designsystem.component`

| 项 | 规格（DesignLanguage.dc.html"单集条目"、Main.dc.html"最新更新"） |
|---|---|
| 封面 | 56，圆角 10（`PodcastCover` 按边长自动选） |
| 标题 | 15 SemiBold，行高 1.35（20sp），最多 2 行；已播放改为 Medium + `textSecondary` |
| 状态 + 元信息 | 上边距 4；状态标签在前，间距 8；12 `textSecondary`，单行省略 |
| 收听进度 | 有进度时显示：上边距 8、宽 160、高 3 |
| 行 | 上下内边距 6、元素间距 12；整行 `combinedClickable(onClick, onLongClick)` |
| 尾部 | 插槽；`EpisodeDownloadButton`（图标 22，首页用）/ `EpisodePlayButton`（描边 1.5 `outline`，图标 18）/ `EpisodeMoreButton`（图标 20），都是 48dp |

| 状态 | 显示 |
|---|---|
| `None` | 无标签 |
| `Played` | 无标签；标题降为 Medium + `textSecondary` |
| `Downloading(progress)` | 14dp 环形进度（轨道 `outline`、进度 `brand`，从 12 点顺时针）+ "下载中"（`textSecondary`） |
| `Downloaded` | `ic_downloaded` 14dp + "已下载"，`brand` SemiBold |
| `Playing` | "播放中"，`brand` SemiBold |

```kotlin
package com.echopod.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme

/**
 * 单集在列表里的状态。一行只显示一个状态；多个状态同时成立时由调用方（ViewModel 映射时）
 * 按"播放中 › 已下载 › 下载中 › 已播放"选出一个，组件里不写业务判断。
 */
sealed interface EpisodeStatus {
    data object None : EpisodeStatus

    /** 已播放：标题降为 textSecondary。 */
    data object Played : EpisodeStatus

    /** 下载中：14dp 环形进度 + "下载中"。[progress] 0f..1f。 */
    data class Downloading(val progress: Float) : EpisodeStatus

    /** 已下载：对勾 + "已下载"，brand SemiBold。 */
    data object Downloaded : EpisodeStatus

    /** 播放中："播放中"，brand SemiBold。 */
    data object Playing : EpisodeStatus
}

/**
 * @param podcastTitle 用于生成封面。
 * @param meta 已格式化的元信息，例如"代码与咖啡 · 2 小时前 · 48 分钟"。
 * @param listenProgress 收听进度 0f..1f；null 时不显示进度条。
 */
@Immutable
data class EpisodeListItemState(
    val title: String,
    val podcastTitle: String,
    val meta: String,
    val status: EpisodeStatus = EpisodeStatus.None,
    val listenProgress: Float? = null,
)

private val TitleLineHeight = 20.sp     // 15 × 1.35
private val StatusIconSize = 14.dp

/** M3 IconButton 的可见区域是 40dp；设计稿尾部按钮是 48dp（与 MiniPlayer 的 SkipButton 一致）。 */
private val TrailingButtonSize = 48.dp

/**
 * 单集条目（列表通用）：封面 56 + 标题 / 状态与元信息 / 收听进度 + 尾部插槽。
 *
 * 设计稿：DesignLanguage.dc.html"单集条目"、Main.dc.html"最新更新"。
 * 整行点击打开单集，长按打开快捷菜单（[onLongClick]）；尾部按钮是独立的可点击元素。
 *
 * @param trailing 尾部插槽：首页放 [EpisodeDownloadButton]；节目详情放 [EpisodePlayButton] + [EpisodeMoreButton]。
 */
@Composable
fun EpisodeListItem(
    state: EpisodeListItemState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val colors = EchoPodTheme.colors
    val played = state.status == EpisodeStatus.Played
    Row(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PodcastCover(title = state.podcastTitle, modifier = Modifier.size(56.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = state.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (played) FontWeight.Medium else FontWeight.SemiBold,
                    lineHeight = TitleLineHeight,
                ),
                color = if (played) colors.textSecondary else colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EpisodeStatusLabel(state.status)
                Text(
                    text = state.meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (state.listenProgress != null) {
                EchoPodProgressBar(
                    progress = state.listenProgress,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .width(160.dp),
                    height = 3.dp,
                )
            }
        }
        trailing()
    }
}

@Composable
private fun EpisodeStatusLabel(status: EpisodeStatus) {
    val colors = EchoPodTheme.colors
    val emphasized = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
    when (status) {
        EpisodeStatus.None, EpisodeStatus.Played -> Unit
        EpisodeStatus.Playing -> Text(
            text = stringResource(R.string.episode_status_playing),
            style = emphasized,
            color = colors.brand,
        )
        EpisodeStatus.Downloaded -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_downloaded),
                contentDescription = null,
                modifier = Modifier.size(StatusIconSize),
                tint = colors.brand,
            )
            Text(
                text = stringResource(R.string.episode_status_downloaded),
                style = emphasized,
                color = colors.brand,
            )
        }
        is EpisodeStatus.Downloading -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DownloadRing(progress = status.progress)
            Text(
                text = stringResource(R.string.episode_status_downloading),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}

/** 14dp 环形下载进度：轨道 outline，进度 brand，从 12 点方向顺时针。 */
@Composable
private fun DownloadRing(progress: Float) {
    val colors = EchoPodTheme.colors
    val value = progress.coerceIn(0f, 1f)
    Canvas(
        Modifier
            .size(StatusIconSize)
            .progressSemantics(value),
    ) {
        val stroke = 2.dp.toPx()
        val inset = stroke / 2
        val arcSize = size.copy(width = size.width - stroke, height = size.height - stroke)
        val topLeft = Offset(inset, inset)
        drawArc(colors.outline, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
        drawArc(colors.brand, -90f, 360f * value, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

/** 首页"最新更新"的尾部：下载图标按钮（22dp，textSecondary）。 */
@Composable
fun EpisodeDownloadButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier.size(TrailingButtonSize)) {
        Icon(
            painter = painterResource(R.drawable.ic_download),
            contentDescription = stringResource(R.string.action_download),
            modifier = Modifier.size(22.dp),
            tint = EchoPodTheme.colors.textSecondary,
        )
    }
}

/** 节目详情的尾部：48dp 圆形描边播放按钮（边框 1.5 outline，图标 18）。 */
@Composable
fun EpisodePlayButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(TrailingButtonSize)
            .border(1.5.dp, colors.outline, CircleShape),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_play),
            contentDescription = stringResource(R.string.player_play),
            modifier = Modifier.size(18.dp),
            tint = colors.textPrimary,
        )
    }
}

/** 尾部"更多"按钮（20dp，textSecondary）。 */
@Composable
fun EpisodeMoreButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier.size(TrailingButtonSize)) {
        Icon(
            painter = painterResource(R.drawable.ic_more_vert),
            contentDescription = stringResource(R.string.action_more),
            modifier = Modifier.size(20.dp),
            tint = EchoPodTheme.colors.textSecondary,
        )
    }
}

// ---- 预览：与 01-设计语言-QuietPaper.png"单集条目"、01-首页.png"最新更新"对比 ----

@Composable
private fun EpisodeListItemPreviewContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        EpisodeListItem(
            state = EpisodeListItemState("Compose 重组优化：我们踩过的五个坑", "代码与咖啡", "代码与咖啡 · 2 小时前 · 48 分钟"),
            onClick = {},
            trailing = { EpisodeDownloadButton(onClick = {}) },
        )
        EpisodeListItem(
            state = EpisodeListItemState(
                title = "细胞里的快递系统",
                podcastTitle = "微观宇宙",
                meta = "微观宇宙 · 11月20日 · 剩余 12 分",
                status = EpisodeStatus.Downloaded,
                listenProgress = 0.7f,
            ),
            onClick = {},
            trailing = {
                EpisodePlayButton(onClick = {})
                EpisodeMoreButton(onClick = {})
            },
        )
        EpisodeListItem(
            state = EpisodeListItemState("在深夜写代码的人，都在想些什么", "夜航电台", "夜航电台 · 剩余 23 分", EpisodeStatus.Playing),
            onClick = {},
        )
        EpisodeListItem(
            state = EpisodeListItemState("东京下町散步指南：从谷中到根津", "城市漫游者", "城市漫游者 · 昨天", EpisodeStatus.Downloading(0.4f)),
            onClick = {},
        )
        EpisodeListItem(
            state = EpisodeListItemState("Room 迁移踩坑实录", "代码与咖啡", "11月3日 · 已播放", EpisodeStatus.Played),
            onClick = {},
        )
    }
}

@Preview(name = "EpisodeListItem · Light", widthDp = 390)
@Composable
private fun EpisodeListItemLightPreview() {
    EchoPodTheme(darkTheme = false) { EpisodeListItemPreviewContent() }
}

@Preview(name = "EpisodeListItem · Dark", widthDp = 390)
@Composable
private fun EpisodeListItemDarkPreview() {
    EchoPodTheme(darkTheme = true) { EpisodeListItemPreviewContent() }
}
```

**说明：**

- **状态只渲染一个**：多种状态同时成立时（例如已下载又正在播放），由 ViewModel 按"播放中 › 已下载 › 下载中 › 已播放"选一个传进来。组件里不写这种优先级判断，以后改规则只改 ViewModel 和它的单测。
- **尾部按钮不会触发整行点击**：`combinedClickable` 会合并子元素的语义，但遇到自身也可点击的子元素（`IconButton`）就停下，所以尾部按钮有独立的语义节点和点击区域。Step 6 的 `episodeItem_trailingButtonIsSeparateFromRow` 验证这一点。
- **`combinedClickable`** 在当前 Compose 版本（BOM 2025.05.01）已是稳定 API，不需要 `@OptIn`。
- **`EpisodePlayButton` 的边框**：`border` 写在 `size(48.dp)` 之后，画在 48dp 外框上，和设计稿 `width:48px; border:1.5px` 一致。

---

## Step 4：`ContinueListeningCard`（继续收听）

> **文件**：新建 `app/src/main/java/com/echopod/core/designsystem/component/ContinueListeningCard.kt`，`package com.echopod.core.designsystem.component`

| 项 | 规格（Main.dc.html"继续收听"） |
|---|---|
| 容器 | `card`、圆角 20、内边距 16、上下两部分间距 14；`shadow` 令牌 4dp 投影 |
| 上部 | 封面 76 + 间距 14：来源行（12 `textSecondary`）、标题（16 SemiBold，`titleMedium`，上边距 4，最多 2 行）、剩余时间（12 SemiBold `brand`，上边距 6） |
| 下部 | 进度条（4dp，`weight(1f)`）+ 时间（12 `textSecondary`，等宽数字）+ 播放键（48 圆形 `brand` 底，图标 20 `onBrand`），间距 12 |
| 点击 | 上部整体 → `onOpen`；播放键 → `onTogglePlay`，`contentDescription`"继续播放"/"暂停" |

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
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.brand)
                    .clickable(role = Role.Button, onClick = onTogglePlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                    contentDescription = stringResource(
                        if (state.isPlaying) R.string.player_pause else R.string.player_resume,
                    ),
                    modifier = Modifier.size(20.dp),
                    tint = colors.onBrand,
                )
            }
        }
    }
}

// ---- 预览：与 01-首页.png"继续收听"对比 ----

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
```

**说明：**

- **`shadow` 在 `background` 之前**：`shadow` 默认 `clip = true`，后面的背景和内容都会裁成圆角，和 `MiniPlayer` 的写法相同。
- **播放键用 `Box` 而不是 `IconButton`**：设计稿播放键是 48dp 实心圆，`IconButton` 的可见区域是 40dp；`FilledIconButton` 同样是 40dp。
- **时间用 `tabularNumbers()`**：播放时数字每秒变化，等宽数字不会让时间左右抖动。

---

## Step 5：组件总览 `DesignSystemGallery`

> **文件**：新建 `app/src/main/java/com/echopod/core/designsystem/component/DesignSystemGallery.kt`，`package com.echopod.core.designsystem.component`

按设计语言页的顺序排列已完成的组件，分浅色、深色两个预览，宽 390、高 1500。只有 `@Preview`，不参与运行。阶段 8 做完 `PodcastListItem` 后再加进来。

```kotlin
package com.echopod.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme

/*
 * 组件总览：只有 @Preview，不参与运行。
 * 按 01-设计语言-QuietPaper.png 的顺序排列，与设计语言页并排对比。
 */

@Composable
private fun DesignSystemGalleryContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // 封面
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PodcastCover("夜航电台", Modifier.size(56.dp))
            PodcastCover("代码与咖啡", Modifier.size(56.dp), hasUpdate = true)
            PodcastCover("城市漫游者", Modifier.size(56.dp), unreadCount = 3)
        }
        // 按钮与筛选
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EchoPodButton("订阅", {})
            EchoPodButton("导入", {}, variant = ButtonVariant.Ink, leadingIcon = R.drawable.ic_add)
            EchoPodButton("已订阅", {}, variant = ButtonVariant.Tonal)
            EchoPodButton("全部", {}, variant = ButtonVariant.Text)
        }
        FilterChipRow(
            items = listOf(FilterChipItem("全部"), FilterChipItem("未播放"), FilterChipItem("已下载"), FilterChipItem("已收藏")),
            selectedIndex = 0,
            onSelect = {},
            contentPadding = PaddingValues(0.dp),
        )
        // 区块标题 + 继续收听
        SectionHeader(title = "继续收听")
        ContinueListeningCard(
            state = ContinueListeningState(
                podcastTitle = "夜航电台",
                source = "夜航电台 · 第 87 期",
                title = "在深夜写代码的人，都在想些什么",
                remaining = "剩余 23 分钟",
                progress = 0.62f,
                time = "38:12 / 61:05",
                isPlaying = false,
            ),
            onOpen = {},
            onTogglePlay = {},
        )
        // 我的订阅
        SectionHeader(title = "我的订阅", actionLabel = "全部 12", onAction = {})
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PodcastGridItem("代码与咖啡", {}, Modifier.width(96.dp), hasUpdate = true)
            PodcastGridItem("夜航电台", {}, Modifier.width(96.dp))
            PodcastGridItem("写代码的猫", {}, Modifier.width(96.dp), subtitle = "刷新失败", refreshFailed = true)
        }
        // 单集条目
        SectionHeader(title = "最新更新", hint = "下拉刷新")
        EpisodeListItem(
            state = EpisodeListItemState(
                title = "细胞里的快递系统",
                podcastTitle = "微观宇宙",
                meta = "微观宇宙 · 11月20日 · 剩余 12 分",
                status = EpisodeStatus.Downloaded,
                listenProgress = 0.7f,
            ),
            onClick = {},
            trailing = {
                EpisodePlayButton(onClick = {})
                EpisodeMoreButton(onClick = {})
            },
        )
        // 提示条
        InlineBanner(title = "海外目录暂时无法连接", message = "已显示本地与国内目录结果", actionLabel = "重试", onAction = {})
    }
}

@Preview(name = "Design system · Light", widthDp = 390, heightDp = 1500)
@Composable
private fun DesignSystemGalleryLightPreview() {
    EchoPodTheme(darkTheme = false) { DesignSystemGalleryContent() }
}

@Preview(name = "Design system · Dark", widthDp = 390, heightDp = 1500)
@Composable
private fun DesignSystemGalleryDarkPreview() {
    EchoPodTheme(darkTheme = true) { DesignSystemGalleryContent() }
}
```

用法：Android Studio 打开这个文件，切到 Split / Design 视图，和 [01-设计语言-QuietPaper.png](../../EchoPod-设计稿/PNG/00-设计语言/01-设计语言-QuietPaper.png) 并排对比。中段"继续收听 → 我的订阅 → 最新更新"的排列和首页一致，可以顺便和 [01-首页.png](../../EchoPod-设计稿/PNG/01-手机/01-首页.png) 对比。

---

## Step 6：追加组件 UI 测试

> **文件**：修改 `app/src/androidTest/java/com/echopod/core/designsystem/component/DesignSystemComponentsTest.kt`，`package com.echopod.core.designsystem.component`

| 测试 | 断言 |
|---|---|
| `podcastGrid_unreadBadge` | `unreadCount = 3` 时整项 `stateDescription` 为"3 集未听"；为 0 时没有 `stateDescription` |
| `episodeItem_longClick` | 长按触发 `onLongClick`，不触发 `onClick` |
| `episodeItem_trailingButtonIsSeparateFromRow` | 下载按钮 ≥ 48dp；点击它只触发下载回调，不打开单集 |
| `continueCard_playAndOpenAreSeparate` | 播放键 ≥ 48dp；点击只触发 `onTogglePlay`；点击标题触发 `onOpen` |

**1）新增 import**（按字母顺序插入到现有 import 中）：

```kotlin
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import com.echopod.R
import com.echopod.testing.str
```

**2）在类的最后一个 `}` 之前追加：**

```kotlin
    // ---- 周五：条目与卡片 ----

    @Test
    fun podcastGrid_unreadBadge() {
        rule.setContent {
            EchoPodTheme {
                Column {
                    PodcastGridItem(title = "代码与咖啡", onClick = {}, unreadCount = 3)
                    PodcastGridItem(title = "夜航电台", onClick = {}, unreadCount = 0)
                }
            }
        }
        rule.onNodeWithText("代码与咖啡").assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.StateDescription,
                str(R.string.podcast_unread_count, 3),
            ),
        )
        rule.onNodeWithText("夜航电台").assert(
            SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription),
        )
    }

    @Test
    fun episodeItem_longClick() {
        var opened = 0
        var longPressed = 0
        rule.setContent {
            EchoPodTheme {
                EpisodeListItem(
                    state = EpisodeListItemState("细胞里的快递系统", "微观宇宙", "微观宇宙 · 11月20日"),
                    onClick = { opened++ },
                    onLongClick = { longPressed++ },
                )
            }
        }
        rule.onNodeWithText("细胞里的快递系统").performTouchInput { longClick() }
        assertEquals(1, longPressed)
        assertEquals(0, opened)
    }

    @Test
    fun episodeItem_trailingButtonIsSeparateFromRow() {
        var opened = 0
        var downloads = 0
        rule.setContent {
            EchoPodTheme {
                EpisodeListItem(
                    state = EpisodeListItemState("Compose 重组优化", "代码与咖啡", "代码与咖啡 · 2 小时前"),
                    onClick = { opened++ },
                    trailing = { EpisodeDownloadButton(onClick = { downloads++ }) },
                )
            }
        }
        rule.onNodeWithContentDescription(str(R.string.action_download))
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, downloads)
        assertEquals(0, opened)
    }

    @Test
    fun continueCard_playAndOpenAreSeparate() {
        var opened = 0
        var toggled = 0
        rule.setContent {
            EchoPodTheme {
                ContinueListeningCard(
                    state = ContinueListeningState(
                        podcastTitle = "夜航电台",
                        source = "夜航电台 · 第 87 期",
                        title = "在深夜写代码的人，都在想些什么",
                        remaining = "剩余 23 分钟",
                        progress = 0.62f,
                        time = "38:12 / 61:05",
                        isPlaying = false,
                    ),
                    onOpen = { opened++ },
                    onTogglePlay = { toggled++ },
                )
            }
        }
        rule.onNodeWithContentDescription(str(R.string.player_resume))
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, toggled)
        assertEquals(0, opened)
        rule.onNodeWithText("在深夜写代码的人，都在想些什么").performClick()
        assertEquals(1, opened)
    }
```

**说明：** 周五的测试用 `str(R.string.xxx)` 读取组件内部的文案（"下载"、"继续播放"、"3 集未听"），因为这些文字来自 `strings.xml`；周四的测试直接写中文，因为那些文字是测试自己传进组件的。

**运行：**

```sh
./gradlew :app:testDebugUnitTest
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
```

预期：JVM 单测全部通过；UI 测试 23 + 4 = **27** 个全部通过。

---

## Step 7：第 1 周验收（周五下午）

对应周计划 5.6：

- [ ] `./gradlew :app:assembleDebug` 通过
- [ ] `./gradlew :app:testDebugUnitTest` 通过
- [ ] `ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest` 27 个通过（外壳、导航、组件）
- [ ] 模拟器上三种断点的迷你播放器与设计稿一致，浅 / 深色都检查
- [ ] `DesignSystemGallery` 浅 / 深色预览与设计语言页、首页对比通过
- [ ] 颜色规则检查（第一条只应命中 `Color.kt`、`EchoPodNavigationBar.kt` 的两条注释；第二条应没有输出）：

  ```sh
  grep -rn "MaterialTheme.colorScheme" app/src/main/java
  grep -rn "Color(0x" app/src/main/java | grep -v "theme/Color.kt"
  ```

- [ ] 所有可点击元素触控区 ≥ 48dp（UI 测试已覆盖按钮、筛选标签、区块标题操作、尾部按钮、卡片播放键）
- [ ] 更新文档：
  - `docs/development-roadmap.md`：阶段 1 已完成的项打勾（`PodcastListItem` 那项标注"阶段 8"）；
  - `docs/development-schedule.md`：§7 第 1 周"实际完成"补上"阶段 1 组件库（首页三件套）"，填写偏差（人日）。

**需要设计确认的事项**（第 2 周首页开工前确认）：

1. 深色 `warning` 的取值（目前暂用 `#F0A060`）。
2. 深色模式下墨色封面 `#1C1B19` 与背景 `#131412` 几乎分不出来：改配色，还是给 `PodcastCover` 加描边——**首页"我的订阅"会直接受影响，优先确认**。
3. 节目详情页单集列表（无封面、元信息在上）是否沿用 `EpisodeListItem` 的状态样式。

---

## 提交顺序一览

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `feat(designsystem): add podcast grid item` | `strings.xml`（全部 8 条）、`PodcastGridItem.kt` | 预览与首页"我的订阅"、订阅页网格一致 |
| 2 | `feat(designsystem): add episode list item` | `EpisodeListItem.kt` | 预览与首页"最新更新"、设计语言页"单集条目"一致 |
| 3 | `feat(designsystem): add continue listening card` | `ContinueListeningCard.kt` | 预览与首页"继续收听"一致 |
| 4 | `test(designsystem): add home component UI tests and gallery preview` | `DesignSystemComponentsTest.kt`、`DesignSystemGallery.kt` | UI 测试 27 个通过 |
| 5 | `docs: update roadmap and schedule after week 1` | 路线图、排期 | — |

> 第 1 个提交包含全部 8 条文案（其中 6 条给第 2、3 个提交的组件用）。如果想让每个提交的文案都只服务本提交的组件，可以把 `episode_*` / `action_download` / `action_more` 挪到第 2 个、`player_resume` 挪到第 3 个。

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| 首页"我的订阅"横向排列时，96dp 宽的 `PodcastGridItem` 标题被截断 | 设计稿就是单行省略；完整标题由读屏和节目详情页提供 |
| Medium 5 列 / 订阅页网格在更宽屏幕下封面过大 | 网格列数由页面决定（首页 Medium 固定 5 列；订阅页用 `GridCells.Adaptive(minSize = 104.dp)`），组件只负责填满单元格 |
| `combinedClickable` 长按与列表滚动冲突 | Compose 的长按需要手指静止约 500ms，滚动会取消长按；真机上走一遍确认 |
| `stateDescription` 的拼接符"，"在英文下不合适 | 加英文时把拼接改为字符串资源（例如 `podcast_state_separator`） |
| 继续收听卡片的单层阴影和设计稿两层阴影有细微差别 | 先以预览对比为准；差异明显时再用 `drawBehind` 画两层 `drawRoundRect` 模拟 |

---

## 下一步（本文档之外）

第 1 周结束，阶段 1（首页所需组件）完成。按调整后的 [development-schedule.md](../development-schedule.md) **第 2 周（12/07 – 12/11）· 首页 UI（Fake 数据）→ M1 首页**：

1. 周一：`domain` 核心模型（`Podcast`、`Episode`、`PlaybackProgress`）与仓库接口；`FakePodcastRepository`（设计稿里的 12 个订阅、最新更新、继续收听样本数据）；首页 UseCase + 单测。
2. 周二：`HomeViewModel` + `HomeUiState`（含 `EpisodeStatus` 优先级映射）+ 单测；`HomeRoute` / `HomeScreen` 骨架。
3. 周三：首页 Compact：页头、**我的订阅横滑（先做）**、继续收听、最新更新；无订阅时的空状态（引导导入）。
4. 周四：首页 Medium（订阅 5 列、更新 2 列、常驻搜索框）与 Expanded（首页 + 详情占位栏，迷你播放器停靠详情栏底部）。
5. 周五：首页三断点 UI 测试、深色对照 → **M1 首页**验收。

第 3 周再做导入：Room + RSS + 仓库实现，把首页的 Fake 仓库换成真实数据，导入对话框 v1 订阅后直接出现在"我的订阅"里。

---

## 附录 A：延后到阶段 8 的 `PodcastListItem`

> 只在搜索结果页（[03-搜索结果.png](../../EchoPod-设计稿/PNG/01-手机/03-搜索结果.png)）使用，首页用不到，随阶段 8（第 7 周）一起做。下面的代码 2026-11-30 已在项目副本中验证通过，届时可以直接用。

| 文件 | 完整路径 | `package` |
|---|---|---|
| `TextHighlight.kt` | `app/src/main/java/com/echopod/core/designsystem/component/TextHighlight.kt` | `com.echopod.core.designsystem.component` |
| `TextHighlightTest.kt` | `app/src/test/java/com/echopod/core/designsystem/component/TextHighlightTest.kt` | `com.echopod.core.designsystem.component` |
| `PodcastListItem.kt` | `app/src/main/java/com/echopod/core/designsystem/component/PodcastListItem.kt` | `com.echopod.core.designsystem.component` |

**与周计划的差异：**

- 标题传 `title` + `highlight` 关键词，组件内部生成高亮，而不是调用方传 `AnnotatedString`：高亮颜色属于设计系统，调用方不该自己拼 `SpanStyle`；查找逻辑抽成纯函数 `keywordRanges` 并写 JVM 单测。
- 已订阅按钮带对勾图标（`ic_downloaded`），对应 Search.dc.html"✓ 已订阅"；设计稿图标 14 / 内边距 12，`Small` 带图标为 16 / 14，差 2dp 可接受。

### A.1 文案

```xml
    <string name="action_subscribe">订阅</string>
    <string name="action_subscribed">已订阅</string>
```

"订阅 / 已订阅"与导航栏的 `nav_subscriptions`（"订阅"）文字相同但含义不同（动作 vs. 页面），所以单独一条。

### A.2 `TextHighlight.kt`

```kotlin
package com.echopod.core.designsystem.component

/**
 * 在 [text] 中查找 [keyword] 的所有出现位置（忽略大小写、不重叠），用于搜索结果高亮。
 *
 * 纯 Kotlin，可在 JVM 单测中验证；[PodcastListItem] 用它生成 `AnnotatedString`。
 * [keyword] 为空或只有空白时返回空列表。
 */
internal fun keywordRanges(text: String, keyword: String?): List<IntRange> {
    val key = keyword?.trim().orEmpty()
    if (key.isEmpty()) return emptyList()
    val ranges = mutableListOf<IntRange>()
    var start = text.indexOf(key, ignoreCase = true)
    while (start >= 0) {
        ranges += start until start + key.length
        start = text.indexOf(key, startIndex = start + key.length, ignoreCase = true)
    }
    return ranges
}
```

### A.3 `TextHighlightTest.kt`

```kotlin
package com.echopod.core.designsystem.component

import org.junit.Assert.assertEquals
import org.junit.Test

class TextHighlightTest {

    @Test
    fun keywordRanges_findsAllOccurrences() {
        assertEquals(listOf(0..1, 5..6), keywordRanges("代码与咖啡代码", "代码"))
    }

    @Test
    fun keywordRanges_ignoresCase() {
        assertEquals(listOf(0..6), keywordRanges("Compose 重组", "compose"))
    }

    @Test
    fun keywordRanges_blankKeywordReturnsEmpty() {
        assertEquals(emptyList<IntRange>(), keywordRanges("代码之外", null))
        assertEquals(emptyList<IntRange>(), keywordRanges("代码之外", "  "))
    }

    @Test
    fun keywordRanges_noMatchReturnsEmpty() {
        assertEquals(emptyList<IntRange>(), keywordRanges("代码之外", "咖啡"))
    }
}
```

### A.4 `PodcastListItem.kt`

| 项 | 规格（Search.dc.html） |
|---|---|
| 封面 | 64，圆角 12（自动） |
| 标题 | 15 SemiBold，命中关键词的部分用 `brand`，最多 2 行 |
| 主播 | 12 `textSecondary`，上边距 3 |
| 元信息 | "科技 · 142 集 · 每周更新"，12 `textSecondary`，上边距 2 |
| 行 | 上下内边距 8、元素间距 12；整行点击打开节目 |
| 尾部 | 未订阅：`EchoPodButton(Brand, Small)`"订阅"；已订阅：`EchoPodButton(Tonal, Small, leadingIcon = ic_downloaded)`"已订阅" |

```kotlin
package com.echopod.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme

/**
 * 节目列表项（搜索结果）：封面 64 + 标题（关键词高亮）/ 主播 / "分类 · N 集" + 订阅按钮。
 *
 * 设计稿：Search.dc.html。标题 15 SemiBold，[highlight] 命中的部分用 `brand`；
 * 尾部 `EchoPodButton(Small)`：未订阅"订阅"（Brand），已订阅"✓ 已订阅"（Tonal）。
 *
 * @param highlight 搜索关键词；null 不高亮。
 * @param meta 已格式化的"科技 · 142 集 · 每周更新"。
 */
@Composable
fun PodcastListItem(
    title: String,
    author: String,
    meta: String,
    isSubscribed: Boolean,
    onClick: () -> Unit,
    onSubscribeClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlight: String? = null,
) {
    val colors = EchoPodTheme.colors
    val annotatedTitle = remember(title, highlight, colors.brand) {
        buildAnnotatedString {
            append(title)
            keywordRanges(title, highlight).forEach { range ->
                addStyle(SpanStyle(color = colors.brand), range.first, range.last + 1)
            }
        }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PodcastCover(title = title, modifier = Modifier.size(64.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = annotatedTitle,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = author,
                modifier = Modifier.padding(top = 3.dp),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = meta,
                modifier = Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isSubscribed) {
            EchoPodButton(
                text = stringResource(R.string.action_subscribed),
                onClick = onSubscribeClick,
                variant = ButtonVariant.Tonal,
                size = ButtonSize.Small,
                leadingIcon = R.drawable.ic_downloaded,
            )
        } else {
            EchoPodButton(
                text = stringResource(R.string.action_subscribe),
                onClick = onSubscribeClick,
                size = ButtonSize.Small,
            )
        }
    }
}

// ---- 预览：与 03-搜索结果.png 对比（关键词"代码"） ----

@Composable
private fun PodcastListItemPreviewContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        PodcastListItem("代码与咖啡", "阿哲 & 小林", "科技 · 142 集 · 每周更新", isSubscribed = true, onClick = {}, onSubscribeClick = {}, highlight = "代码")
        PodcastListItem("代码之外", "独立开发者周刊", "科技 · 86 集", isSubscribed = false, onClick = {}, onSubscribeClick = {}, highlight = "代码")
        PodcastListItem("咖啡馆里写代码", "Lena", "生活 · 24 集", isSubscribed = false, onClick = {}, onSubscribeClick = {}, highlight = "代码")
    }
}

@Preview(name = "PodcastListItem · Light", widthDp = 390)
@Composable
private fun PodcastListItemLightPreview() {
    EchoPodTheme(darkTheme = false) { PodcastListItemPreviewContent() }
}

@Preview(name = "PodcastListItem · Dark", widthDp = 390)
@Composable
private fun PodcastListItemDarkPreview() {
    EchoPodTheme(darkTheme = true) { PodcastListItemPreviewContent() }
}
```

- `remember(title, highlight, colors.brand)`：深浅色切换时 `brand` 变化，高亮颜色会跟着更新。
- 订阅按钮在两种状态下都调用 `onSubscribeClick`；是订阅还是取消订阅由页面的 ViewModel 决定。

### A.5 UI 测试（追加到 `DesignSystemComponentsTest`）

需要额外 import `androidx.compose.runtime.getValue`、`mutableStateOf`、`setValue`。

```kotlin
    @Test
    fun podcastList_subscribeButtonLabelFollowsState() {
        var clicks = 0
        var subscribed by mutableStateOf(false)
        rule.setContent {
            EchoPodTheme {
                PodcastListItem(
                    title = "代码与咖啡",
                    author = "阿哲 & 小林",
                    meta = "科技 · 142 集",
                    isSubscribed = subscribed,
                    onClick = {},
                    onSubscribeClick = { clicks++ },
                    highlight = "代码",
                )
            }
        }
        rule.onNodeWithText(str(R.string.action_subscribe)).performClick()
        assertEquals(1, clicks)
        subscribed = true
        rule.onNodeWithText(str(R.string.action_subscribed)).assertExists()
        rule.onNodeWithText(str(R.string.action_subscribe)).assertDoesNotExist()
    }
```

在测试线程里改 `mutableStateOf` 后，下一次 `onNodeWithText` 会等界面重组完成再查找，不需要手动 `waitForIdle()`。
