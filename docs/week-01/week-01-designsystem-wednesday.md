# EchoPod 编码步骤：设计系统基础 —— 颜色令牌、图标集、`PodcastCover`

> 架构：Clean Architecture + MVVM ｜ UI：Jetpack Compose + Material 3
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 1 周周三 · [week-01-plan.md](week-01-plan.md) §周三（3.1–3.4）· 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 1 前半
>
> 前置文档：[week-01-shell-ui-tests-tuesday.md](week-01-shell-ui-tests-tuesday.md)（Step 8 待完成，见本文 Step 0）
>
> **本文代码已试跑**：2026-11-30 在 `Pixel_10_Pro_Fold` 模拟器（API 37）上，`assembleDebug`、`testDebugUnitTest`（含新增 `CoverArtTest` 6 个）、`connectedDebugAndroidTest`（现有 17 个 + 20 个图标逐个加载绘制）全部通过；效果截图见 Step 5 末尾。

---

## 0. 现状与目标

**已完成：** 外壳三种形态与导航；`MiniPlayer`（Compact / Medium）接入外壳；`shadow` 颜色令牌（`Color.kt` 中已写，尚未提交）；`androidTest` 共 17 个 UI 测试（`MiniPlayerTest` 5、`EchoPodAppShellTest` 6、`EchoPodAppTest` 6）在模拟器上全部通过。

**本文要做（对应周计划 3.1–3.4）：**

1. 颜色令牌：`warning`、封面配色 `CoverPalette` × 9（Step 1）。
2. 数字排版：`TextStyle.tabularNumbers()`（Step 2）。
3. 图标集补齐 20 个（Step 3）。
4. 封面纯函数 `CoverArt.kt` + JVM 单测（Step 4）。
5. `PodcastCover` 组件（Step 5），并替换 `MiniPlayer` 里的临时封面（Step 6）。

**不做：** 真实封面图（第 2 周导入对话框时接入 Coil，届时给 `PodcastCover` 加 `artworkUrl`）、Palette 取色、周四的按钮 / 区块标题 / 进度条 / 筛选标签 / 提示条。

**完成标准：**

1. `./gradlew :app:assembleDebug`、`./gradlew :app:testDebugUnitTest` 通过（新增 `CoverArtTest`）。
2. `./gradlew :app:connectedDebugAndroidTest` 在模拟器上仍全部通过（`MiniPlayer` 换封面后不影响现有测试）。
3. `PodcastCover` 浅 / 深色预览与设计稿封面一致；20 个图标在 Resource Manager 中与设计稿一致。

### 与 week-01-plan.md 的差异（逐项对照设计稿 HTML 后的修正）

| # | 周计划写法 | 本文写法 | 依据 |
|---|---|---|---|
| 1 | 封面配色 8 组 | **9 组** | 设计稿还有一组"沙色底 + 砖红圆"（首字"啡"，出现 3 次） |
| 2 | 几何系数：溢出 0.145S、首字 0.46S、距左 0.104S、距底 0.08S | 溢出 **0.14S**、首字 **0.47S**、距左 **0.10S**、距底 **0.072S** | 从设计稿 HTML 中 191 个占位封面、29 种尺寸（36–236dp）逐个量出后取中位；订阅页网格封面直接写的是 `right:-14%; width:50%` |
| 3 | `ic_downloaded`"设计稿未导出路径，按对勾自绘" | 用设计稿的对勾 `m5 12 5 5 9-10` | 设计稿中有该路径（出现 15 次，描边 2.2–3） |
| 4 | — | 描边统一 **1.8** | 设计稿里同一图标有 1.8 / 1.9 两种描边；按 AGENTS.md 统一 1.8 |
| 5 | — | `PodcastCover` 增加 `cornerRadius: Dp? = null` | 自动规则覆盖 36–124dp；全屏播放器 236dp 封面的圆角是 22，由调用方传入 |
| 6 | — | 首字统一取**第一个字母或数字** | 设计稿的首字是人工挑的"代表字"（"代码之外"→"外"、"写代码的猫"→"猫"），程序无法推断；以后数据层可提供自定义首字 |
| 7 | — | 未听数超过 99 显示 "99+" | 设计稿没有大数示例，防止徽标撑破小封面 |
| 8 | 周四 `ic_warning` 写 `M12,8v5` | `M12,7.5v5.5` | 设计稿 `Search.dc.html`；周四做提示条时用这个路径 |

---

## 0.1 文件位置一览（新建 / 修改哪些文件、放在哪个包）

源码根目录：`app/src/main/java/com/echopod/`（包名前缀 `com.echopod`）；资源根目录：`app/src/main/res/`。

```text
app/src/
├── main/
│   ├── java/com/echopod/
│   │   ├── core/designsystem/
│   │   │   ├── theme/
│   │   │   │   ├── Color.kt              # 修改：warning、CoverPalette、coverPalettes（Step 1）
│   │   │   │   └── Type.kt               # 修改：tabularNumbers()（Step 2）
│   │   │   └── component/
│   │   │       ├── CoverArt.kt           # 新建：配色索引、首字、圆角、徽标文字等纯函数（Step 4）
│   │   │       └── PodcastCover.kt       # 新建：封面组件 + 预览（Step 5）
│   │   └── presentation/shell/
│   │       └── MiniPlayer.kt             # 修改：临时封面换成 PodcastCover（Step 6）
│   └── res/drawable/
│       └── ic_*.xml                      # 新建 20 个图标（Step 3）
└── test/java/com/echopod/core/designsystem/component/
    └── CoverArtTest.kt                   # 新建：JVM 单测（Step 4）
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `Color.kt` | `app/src/main/java/com/echopod/core/designsystem/theme/Color.kt` | `com.echopod.core.designsystem.theme` | 修改 | Step 1 |
| `Type.kt` | `app/src/main/java/com/echopod/core/designsystem/theme/Type.kt` | `com.echopod.core.designsystem.theme` | 修改 | Step 2 |
| `ic_*.xml` × 20 | `app/src/main/res/drawable/` | —（资源文件，代码中用 `com.echopod.R.drawable.xxx`） | 新建 | Step 3 |
| `CoverArt.kt` | `app/src/main/java/com/echopod/core/designsystem/component/CoverArt.kt` | `com.echopod.core.designsystem.component` | 新建 | Step 4 |
| `CoverArtTest.kt` | `app/src/test/java/com/echopod/core/designsystem/component/CoverArtTest.kt` | `com.echopod.core.designsystem.component` | 新建 | Step 4 |
| `PodcastCover.kt` | `app/src/main/java/com/echopod/core/designsystem/component/PodcastCover.kt` | `com.echopod.core.designsystem.component` | 新建 | Step 5 |
| `MiniPlayer.kt` | `app/src/main/java/com/echopod/presentation/shell/MiniPlayer.kt` | `com.echopod.presentation.shell` | 修改 | Step 6 |

**为什么这样放：**

- `CoverPalette` 是颜色令牌，放 `theme/Color.kt`：AGENTS.md 规定十六进制色值**只能**出现在 `Color.kt`。
- `PodcastCover` 只接收 `String` 标题，不依赖 `domain` 模型，是与业务无关的通用组件 → `core/designsystem/component`。对比：`MiniPlayer` 直接接收 `NowPlaying`，所以留在 `presentation/shell`。
- `CoverArt.kt` 里是纯函数（不含 `@Composable`），和组件同包，便于 `PodcastCover` 直接调用；函数是 `internal`，所以 `CoverArtTest` 必须放在**同一个包名**下（`src/test` 中），才能不 import 直接访问。
- `CoverArtTest` 是 JVM 单测（`src/test`），不需要模拟器；`Dp` 是纯 Kotlin 值类型，可以在 JVM 单测里直接用。

---

## Step 0：开工前 —— 提交现有改动，完成 M0

工作区里还有今天未提交的改动。先按下面分组提交，再开始本文：

| # | 提交 | 包含的文件 |
|---|---|---|
| 1 | `refactor(shell): rename skip icons and adopt week-1 player strings` | `res/drawable/ic_play.xml`、`ic_pause.xml`、`ic_skip_back.xml`、`ic_skip_forward.xml`（由 `ic_replay` / `ic_forward` 改名）、`res/values/strings.xml`、`MiniPlayer.kt`、`MiniPlayerText.kt`、`test/.../MiniPlayerTextTest.kt`、`docs/week-01-miniplayer-monday.md` |
| 2 | `test(shell): add MiniPlayer UI tests` | `androidTest/.../MiniPlayerTest.kt` |
| 3 | `test(shell): add adaptive shell and app navigation UI tests` | `androidTest/.../EchoPodAppShellTest.kt`、`EchoPodAppTest.kt`、`TopLevelPlaceholder.kt`（`TopLevelListTag`）、`EchoPodApp.kt`（删除无用 import）、`app/build.gradle.kts` + `gradle/libs.versions.toml`（`espresso-core` 3.7.0）、`docs/week-01-shell-ui-tests-tuesday.md` |

- `Color.kt` 里已经写好的 `shadow` 令牌**留到本文 Step 1** 一起提交。
- 暂存区里有一条过时记录：`app/src/test/java/com/echopod/presentation/shell/MiniPlayerTest.kt` 状态为 `AD`（加入过暂存区、文件已删除）。提交 1 之前执行：

```sh
git rm --cached app/src/test/java/com/echopod/presentation/shell/MiniPlayerTest.kt
```

然后完成 [week-01-shell-ui-tests-tuesday.md](week-01-shell-ui-tests-tuesday.md) **Step 8**：更新路线图 / 导航文档 / 排期，并在模拟器上走一遍 M0 人工验收（约 15 分钟）。

> **跑 UI 测试时只用模拟器。** 电脑上同时连着个人手机时，Gradle 会在所有设备上跑。用 `ANDROID_SERIAL` 指定模拟器：
>
> ```sh
> ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
> ```

---

## Step 1：颜色令牌 —— `warning` 与封面配色

> **文件**
> - 修改 `app/src/main/java/com/echopod/core/designsystem/theme/Color.kt`，`package com.echopod.core.designsystem.theme`

### 1.1 `EchoPodColors` 新增两个字段

在 `updateDot` 之后（顺便给已有的 `shadow` 补上注释），`isDark` 之前：

```kotlin
    /** 更新提示，仅用于圆点。 */
    val updateDot: Color,
    /** 投影颜色：使用时 `copy(alpha = …)`。 */
    val shadow: Color,
    /** 警示："刷新失败 · 显示缓存"、提示条图标。 */
    val warning: Color,
    /** 占位封面配色；浅色 / 深色共用同一组（设计稿两种模式下封面颜色相同）。 */
    val coverPalettes: List<CoverPalette>,
    val isDark: Boolean,
)
```

| 令牌 | 浅色 | 深色 | 来源 |
|---|---|---|---|
| `warning` | `#A4561F` | `#F0A060` | 浅色见 `Search.dc.html`、`Subscriptions.dc.html`；**深色设计稿未给出**，暂用更新圆点的深色，待设计确认 |

### 1.2 `CoverPalette` 与 9 组配色

紧跟在 `EchoPodColors` 之后、`EchoPodLightColors` **之前**：

```kotlin
/** 占位封面的一组配色：底色、右上角圆形色块、首字颜色。 */
@Immutable
data class CoverPalette(
    val background: Color,
    val accent: Color,
    val content: Color,
)

/**
 * 设计稿中出现的 9 组封面配色（按出现次数排序）。
 * 必须写在 EchoPodLightColors / EchoPodDarkColors 之前：同一文件的顶层属性按书写顺序初始化。
 */
internal val EchoPodCoverPalettes: List<CoverPalette> = listOf(
    CoverPalette(Color(0xFF2E3A59), Color(0xFFC9783B), Color(0xFFF7F5F0)), // 夜蓝 · 夜
    CoverPalette(Color(0xFF2E6B66), Color(0xFFE8D9B8), Color(0xFFF7F5F0)), // 雾青 · 码
    CoverPalette(Color(0xFF8C4A3C), Color(0xFFE8B07A), Color(0xFFF7F5F0)), // 砖红 · 城
    CoverPalette(Color(0xFFD9C9A8), Color(0xFF2E6B66), Color(0xFF1C1B19)), // 沙色 · 慢
    CoverPalette(Color(0xFF5B5F97), Color(0xFFB9BCE6), Color(0xFFF7F5F0)), // 靛紫 · 微
    CoverPalette(Color(0xFF3B4A3F), Color(0xFFC9783B), Color(0xFFF7F5F0)), // 墨绿 · 商
    CoverPalette(Color(0xFFEFE6D2), Color(0xFF8C4A3C), Color(0xFF1C1B19)), // 纸色 · 纸
    CoverPalette(Color(0xFF1C1B19), Color(0xFF86C6BD), Color(0xFFF7F5F0)), // 墨色 · 外
    CoverPalette(Color(0xFFD9C9A8), Color(0xFF8C4A3C), Color(0xFF1C1B19)), // 沙色 + 砖红 · 啡
)
```

> **顺序很重要：** 如果把 `EchoPodCoverPalettes` 写在 `EchoPodLightColors` 后面，编译能通过，但运行时 `EchoPodLightColors.coverPalettes` 会是 `null`（Kotlin 顶层属性按文件中的书写顺序初始化），在 `PodcastCover` 里取下标时崩溃。
>
> **配色顺序也不要随意调整：** 封面颜色 = 列表[标题哈希 mod 9]。改顺序或增删配色，所有节目的封面颜色都会变。

### 1.3 浅色 / 深色取值

```kotlin
val EchoPodLightColors = EchoPodColors(
    // ……前面不变
    shadow = Color(0xFF1C1B19),
    warning = Color(0xFFA4561F),
    coverPalettes = EchoPodCoverPalettes,
    isDark = false,
)

val EchoPodDarkColors = EchoPodColors(
    // ……前面不变
    shadow = Color(0xFF000000),
    warning = Color(0xFFF0A060), // 设计稿未给出深色值，暂用更新圆点的深色，待设计确认
    coverPalettes = EchoPodCoverPalettes,
    isDark = true,
)
```

`toMaterialColorScheme()` 不用改。

**提交：** 与 Step 2 一起，`feat(designsystem): add shadow, warning and cover palette tokens`

---

## Step 2：等宽数字

> **文件**
> - 修改 `app/src/main/java/com/echopod/core/designsystem/theme/Type.kt`，`package com.echopod.core.designsystem.theme`

在文件末尾追加：

```kotlin
/** 时间、进度、计数使用等宽数字，避免数字变化时宽度跳动（设计语言：时间使用等宽数字）。 */
fun TextStyle.tabularNumbers(): TextStyle = copy(fontFeatureSettings = "tnum")
```

- 本周先用在 Step 5 的未听数徽标；周五"继续收听"卡片的 "38:12 / 61:05" 也用它。
- 设计语言页注明"Android 端可直接用系统 Roboto + 思源黑体回退"，所以不打包 Inter。

---

## Step 3：图标集补齐（20 个）

> **文件**
> - 新建 `app/src/main/res/drawable/` 下 20 个 `ic_*.xml`（资源文件，没有 `package`；代码中通过 `com.echopod.R.drawable.xxx` 引用）

格式与现有 `ic_nav_*.xml`、`ic_play.xml` 一致：`24dp`、视口 24；颜色写 `@android:color/black`，运行时由 `Icon(tint = …)` 着色。

**描边图标模板**（以 `ic_share.xml` 为例，多段路径就写多个 `<path>`）：

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- 分享：向上箭头 + 托盘（Quiet Paper） -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:pathData="M12,3v12M7,8l5,-5l5,5"
        android:strokeWidth="1.8"
        android:strokeColor="@android:color/black"
        android:strokeLineCap="round"
        android:strokeLineJoin="round" />
    <path
        android:pathData="M5,13v7h14v-7"
        android:strokeWidth="1.8"
        android:strokeColor="@android:color/black"
        android:strokeLineCap="round"
        android:strokeLineJoin="round" />
</vector>
```

**填充图标模板**（以 `ic_previous.xml` 为例）：

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- 上一集：三角 + 竖条（Quiet Paper） -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="@android:color/black"
        android:pathData="M17,6v12L8.5,12z" />
    <path
        android:fillColor="@android:color/black"
        android:pathData="M7,6h0.2a1,1 0,0 1,1,1v10a1,1 0,0 1,-1,1H7a1,1 0,0 1,-1,-1V7a1,1 0,0 1,1,-1z" />
</vector>
```

**RTL 自动镜像**（`ic_back`、`ic_chevron_right` 在 `<vector>` 上加 `android:autoMirrored="true"`）：

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- 返回：左箭头（Quiet Paper） -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24"
    android:autoMirrored="true">
    <path
        android:pathData="M15,6l-6,6l6,6"
        android:strokeWidth="2"
        android:strokeColor="@android:color/black"
        android:strokeLineCap="round"
        android:strokeLineJoin="round" />
</vector>
```

**全部 20 个**（`<br>` 分隔的是不同的 `<path>`）：

| 文件 | 含义 | 类型 | `pathData` |
|---|---|---|---|
| `ic_search.xml` | 搜索：放大镜 | 描边 1.8 | `M18,11a7,7 0,1 1,-14,0a7,7 0,1 1,14,0`<br>`M20,20l-3.5,-3.5` |
| `ic_download.xml` | 下载：向下箭头 + 底线 | 描边 1.8 | `M12,4v11M7,10l5,5l5,-5M5,20h14` |
| `ic_downloaded.xml` | 已下载：对勾 | 描边 2.2 | `M5,12l5,5l9,-10` |
| `ic_heart.xml` | 收藏：心形 | 描边 1.8 | `M12,20s-7.5,-4.6 -7.5,-10.2A4.3,4.3 0,0 1,12 7a4.3,4.3 0,0 1,7.5 2.8C19.5,15.4 12,20 12,20z` |
| `ic_queue.xml` | 播放队列：列表 + 加号 | 描边 1.8 | `M4,6h12M4,12h12M4,18h7M18,15v6M15,18h6` |
| `ic_timer.xml` | 睡眠定时：月亮 | 描边 1.8 | `M19.5,14.5A8,8 0,1 1,9.5 4.5a6.5,6.5 0,0 0,10 10z` |
| `ic_link.xml` | 链接：两节链环 | 描边 1.8 | `M10,14a4,4 0,0 0,5.7 0l3,-3a4,4 0,0 0,-5.7 -5.7l-1,1`<br>`M14,10a4,4 0,0 0,-5.7 0l-3,3a4,4 0,0 0,5.7 5.7l1,-1` |
| `ic_history.xml` | 收听历史：时钟 | 描边 1.8 | `M21,12a9,9 0,1 1,-18,0a9,9 0,1 1,18,0`<br>`M12,7v5l3,2` |
| `ic_stats.xml` | 收听统计：三根柱 | 描边 1.8 | `M5,20V11M12,20V4M19,20v-6` |
| `ic_sort.xml` | 排序：上下箭头 | 描边 1.8 | `M7,4v16M4,17l3,3l3,-3M17,20V4M14,7l3,-3l3,3` |
| `ic_refresh.xml` | 刷新：圆弧箭头 | 描边 1.8 | `M20,12a8,8 0,1 1,-2.3,-5.7`<br>`M20,4v4h-4` |
| `ic_share.xml` | 分享：向上箭头 + 托盘 | 描边 1.8 | `M12,3v12M7,8l5,-5l5,5`<br>`M5,13v7h14v-7` |
| `ic_filter_lines.xml` | 筛选：三条递减横线 | 描边 1.8 | `M4,7h16M7,12h10M10,17h4` |
| `ic_chevron_right.xml` | 进入：右箭头 | 描边 2，autoMirrored | `M9,6l6,6l-6,6` |
| `ic_chevron_down.xml` | 展开：下箭头 | 描边 2 | `M6,9l6,6l6,-6` |
| `ic_back.xml` | 返回：左箭头 | 描边 2，autoMirrored | `M15,6l-6,6l6,6` |
| `ic_close.xml` | 关闭：叉号 | 描边 2 | `M7,7l10,10M17,7L7,17` |
| `ic_previous.xml` | 上一集：三角 + 竖条 | 填充 | `M17,6v12L8.5,12z`<br>`M7,6h0.2a1,1 0,0 1,1,1v10a1,1 0,0 1,-1,1H7a1,1 0,0 1,-1,-1V7a1,1 0,0 1,1,-1z` |
| `ic_next.xml` | 下一集：三角 + 竖条 | 填充 | `M7,6v12l8.5,-6z`<br>`M16.8,6h0.2a1,1 0,0 1,1,1v10a1,1 0,0 1,-1,1h-0.2a1,1 0,0 1,-1,-1V7a1,1 0,0 1,1,-1z` |
| `ic_more_vert.xml` | 更多：竖排三点 | 填充 | `M13.6,5.5a1.6,1.6 0,1 1,-3.2,0a1.6,1.6 0,1 1,3.2,0z`<br>`M13.6,12a1.6,1.6 0,1 1,-3.2,0a1.6,1.6 0,1 1,3.2,0z`<br>`M13.6,18.5a1.6,1.6 0,1 1,-3.2,0a1.6,1.6 0,1 1,3.2,0z` |

**从设计稿 SVG 转换时的三条规则**（表里已经转换好，自己补图标时照做）：

1. `<circle cx cy r>` → 两段半圆弧：`M(cx+r),cy a r,r 0,1 1,-2r,0 a r,r 0,1 1,2r,0`。例：圆心 (11,11)、半径 7 → `M18,11a7,7 0,1 1,-14,0a7,7 0,1 1,14,0`。
2. `<rect x y w h rx>`（填充）→ 圆角矩形路径，见 `ic_previous` / `ic_next` 的竖条。
3. SVG 的省略写法（`m-5-5 5 5 5-5`）改成显式的 `l` 命令（`M7,10l5,5l5,-5`），读起来更清楚，也不依赖解析器对隐式命令的处理。

完成后在 Android Studio 的 **Resource Manager → Drawable** 里逐个查看，与设计稿对比；也可以对照 Step 5 末尾的截图。

**提交：** `feat(designsystem): add icon set from design`

---

## Step 4：封面纯函数 `CoverArt.kt` + 单测

> **文件**
> - 新建 `app/src/main/java/com/echopod/core/designsystem/component/CoverArt.kt`，`package com.echopod.core.designsystem.component`
> - 新建 `app/src/test/java/com/echopod/core/designsystem/component/CoverArtTest.kt`，`package com.echopod.core.designsystem.component`（必须与被测文件同包：函数是 `internal`）

把"选哪种配色、显示哪个字、多大圆角、徽标写什么"从 Composable 里拆出来，写成纯函数，JVM 单测几毫秒就能跑完。

```kotlin
package com.echopod.core.designsystem.component

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 按标题稳定地选择配色：同一个节目永远是同一种颜色。
 * `String.hashCode()` 由 Java 规范定义，在所有 JVM / Android 版本上结果一致，可以放心持久依赖。
 */
internal fun coverPaletteIndex(title: String, paletteCount: Int): Int {
    require(paletteCount > 0) { "paletteCount must be > 0" }
    return title.trim().hashCode().mod(paletteCount)   // mod：结果总是非负（hashCode 可能为负）
}

/**
 * 封面首字：第一个字母或数字，跳过空白、标点、书名号、Emoji；拉丁字母转大写。
 * 标题里没有字母或数字时，取第一个非空白字符；空标题返回 "?"。
 * 按 code point 遍历，Emoji 等增补字符不会被截成半个。
 */
internal fun coverInitial(title: String): String {
    var fallback: Int? = null
    var i = 0
    while (i < title.length) {
        val codePoint = title.codePointAt(i)
        if (Character.isLetterOrDigit(codePoint)) {
            return String(Character.toChars(Character.toUpperCase(codePoint)))
        }
        if (fallback == null && !Character.isWhitespace(codePoint)) fallback = codePoint
        i += Character.charCount(codePoint)
    }
    return fallback?.let { String(Character.toChars(it)) } ?: "?"
}

/** 圆角随边长变化：≤ 48dp → 8，≤ 60dp → 10，其余 12。更大的封面（如全屏播放器 22）由调用方指定。 */
internal fun coverCornerRadius(size: Dp): Dp = when {
    size <= 48.dp -> 8.dp
    size <= 60.dp -> 10.dp
    else -> 12.dp
}

/** 未听数徽标文字：≤ 0 不显示（null），超过 99 显示 "99+"。 */
internal fun unreadBadgeText(count: Int): String? = when {
    count <= 0 -> null
    count > 99 -> "99+"
    else -> count.toString()
}
```

**要点：**

- **为什么用 `hashCode()` 而不是随机数：** 同一个节目每次启动、在列表和详情页里都必须是同一种颜色。`String.hashCode()` 的算法写在 Java 规范里，不同设备、不同版本结果相同。
- **为什么用 `mod` 不用 `%`：** `hashCode()` 可能是负数，`-7 % 9 == -7` 会越界；Kotlin 的 `Int.mod()` 结果总在 `0 until 9`。
- **为什么按 code point 遍历：** "🎧" 在 `String` 里占两个 `Char`（代理对），`title.take(1)` 只拿到半个字符，显示成乱码。

**JVM 单测：**

```kotlin
package com.echopod.core.designsystem.component

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverArtTest {

    private val paletteCount = 9

    @Test
    fun paletteIndex_isStable_andIgnoresSurroundingSpaces() {
        val index = coverPaletteIndex("夜航电台", paletteCount)

        assertEquals(index, coverPaletteIndex("夜航电台", paletteCount))
        assertEquals(index, coverPaletteIndex("  夜航电台 ", paletteCount))
    }

    @Test
    fun paletteIndex_staysInRange_andSpreadsAcrossPalettes() {
        // 其中 "代码与咖啡"、"写代码的猫" 的 hashCode 为负数，用来覆盖取模结果为负的情况
        val titles = listOf(
            "夜航电台", "代码与咖啡", "慢慢说", "城市漫游", "微观经济",
            "商业内参", "纸上谈", "代码之外", "写代码的猫", "Compose 周刊",
        )
        val indices = titles.map { coverPaletteIndex(it, paletteCount) }

        assertTrue(indices.all { it in 0 until paletteCount })
        assertTrue("应分布到至少 4 种配色，实际：$indices", indices.toSet().size >= 4)
    }

    @Test
    fun initial_takesFirstLetterOrDigit() {
        assertEquals("代", coverInitial("代码与咖啡"))
        assertEquals("夜", coverInitial("《夜航电台》"))
        assertEquals("1", coverInitial("  #142 Compose"))
        assertEquals("E", coverInitial("echo"))
        assertEquals("播", coverInitial("🎧 播客"))
    }

    @Test
    fun initial_fallsBack_withoutSplittingEmoji() {
        assertEquals("🎧", coverInitial("🎧"))   // 增补字符，length == 2，不能只取一半
        assertEquals("?", coverInitial(""))
        assertEquals("?", coverInitial("   "))
    }

    @Test
    fun cornerRadius_followsSize() {
        assertEquals(8.dp, coverCornerRadius(44.dp))
        assertEquals(8.dp, coverCornerRadius(48.dp))
        assertEquals(10.dp, coverCornerRadius(56.dp))
        assertEquals(12.dp, coverCornerRadius(76.dp))
        assertEquals(12.dp, coverCornerRadius(96.dp))
    }

    @Test
    fun unreadBadgeText_hidesZero_andCapsAt99() {
        assertNull(unreadBadgeText(0))
        assertNull(unreadBadgeText(-1))
        assertEquals("3", unreadBadgeText(3))
        assertEquals("99", unreadBadgeText(99))
        assertEquals("99+", unreadBadgeText(120))
    }
}
```

运行：

```sh
./gradlew :app:testDebugUnitTest --tests "com.echopod.core.designsystem.component.CoverArtTest"
```

---

## Step 5：`PodcastCover` 组件

> **文件**
> - 新建 `app/src/main/java/com/echopod/core/designsystem/component/PodcastCover.kt`，`package com.echopod.core.designsystem.component`
> - 依赖：同包的 `CoverArt.kt`（无需 import）、`com.echopod.core.designsystem.theme.EchoPodTheme`、`com.echopod.core.designsystem.theme.tabularNumbers`

### 5.1 几何规则（S = 封面边长）

从设计稿 HTML 中 191 个占位封面量出（29 种尺寸，36–236dp）：

| 元素 | 规则 | 设计稿实例（S = 44 / 56 / 96） |
|---|---|---|
| 圆角 | S ≤ 48 → 8；S ≤ 60 → 10；否则 12；更大的封面由调用方传 `cornerRadius` | 8 / 10 / 12 |
| 右上角圆形色块 | 直径 0.5S，向右、向上各溢出 0.14S（被圆角裁掉） | 22 溢出 6 / 28 溢出 8 / 48 溢出 14 |
| 首字 | 字号 0.47S、Bold、行高 = 字号；距左 0.10S、距底 0.072S | 字号 20–21 / 26–27 / 44–46 |
| 更新圆点 | 直径 10，距左上 8；外圈 2dp 描边，颜色为封面底色 | 固定 |
| 未听数徽标 | 高 20、圆角 10、水平内边距 7、距右下 6；`inkButton` 底 / `onInkButton` 字，11 SemiBold 等宽数字 | 固定 |
| 刷新失败 | 整体透明度 0.55 | — |

### 5.2 代码

```kotlin
package com.echopod.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.core.designsystem.theme.tabularNumbers

// 几何比例（S = 封面边长），从设计稿 HTML 中 191 个占位封面、29 种尺寸归纳
private const val AccentSizeRatio = 0.5f        // 右上角圆形色块直径
private const val AccentOverflowRatio = 0.14f   // 色块向右、向上溢出（被圆角裁掉）
private const val InitialSizeRatio = 0.47f      // 首字字号
private const val InitialStartRatio = 0.10f     // 首字距左
private const val InitialBottomRatio = 0.072f   // 首字距底
private const val DimmedAlpha = 0.55f           // 刷新失败

/** 首字行高 = 字号，并裁掉字体自带的上下留白，让 "距底 0.072S" 量的是字形本身。 */
private val InitialLineHeightStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.Both,
)

/**
 * 节目封面（占位版）：按标题选择低饱和配色 + 右上角圆形色块 + 首字。
 *
 * 设计稿：PNG/00-设计语言/01-设计语言-QuietPaper.png；HTML 见 Main.dc.html、Subscriptions.dc.html。
 * 尺寸由调用方通过 [modifier] 指定：`Modifier.size(56.dp)` 或 `Modifier.fillMaxWidth()`（自动保持正方形）。
 *
 * 封面是装饰图形，无障碍语义被清空；节目名、未听数由所在条目的文字朗读。
 *
 * @param title 节目标题，决定配色与首字。
 * @param hasUpdate 左上角显示更新圆点。
 * @param unreadCount 右下角未听数徽标；0 不显示。
 * @param dimmed 刷新失败：整体透明度 0.55。
 * @param cornerRadius 圆角；null 时按边长自动选择（见 [coverCornerRadius]）。
 */
@Composable
fun PodcastCover(
    title: String,
    modifier: Modifier = Modifier,
    hasUpdate: Boolean = false,
    unreadCount: Int = 0,
    dimmed: Boolean = false,
    cornerRadius: Dp? = null,
) {
    val colors = EchoPodTheme.colors
    val palette = colors.coverPalettes[coverPaletteIndex(title, colors.coverPalettes.size)]
    val initial = remember(title) { coverInitial(title) }
    val badge = unreadBadgeText(unreadCount)

    BoxWithConstraints(
        modifier
            .aspectRatio(1f)
            .clearAndSetSemantics {},
    ) {
        val side = min(maxWidth, maxHeight)
        // 首字是图形的一部分：用 dp 换算字号，不随系统字体缩放撑破封面
        val initialSize = with(LocalDensity.current) { (side * InitialSizeRatio).toSp() }
        Box(
            Modifier
                .size(side)
                .graphicsLayer { alpha = if (dimmed) DimmedAlpha else 1f }
                .clip(RoundedCornerShape(cornerRadius ?: coverCornerRadius(side)))
                .background(palette.background),
        ) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = side * AccentOverflowRatio, y = -side * AccentOverflowRatio)
                    .size(side * AccentSizeRatio)
                    .background(palette.accent, CircleShape),
            )
            Text(
                text = initial,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = side * InitialStartRatio, bottom = side * InitialBottomRatio),
                color = palette.content,
                maxLines = 1,
                style = TextStyle(
                    fontSize = initialSize,
                    lineHeight = initialSize,
                    fontWeight = FontWeight.Bold,
                    lineHeightStyle = InitialLineHeightStyle,
                ),
            )
            if (hasUpdate) UpdateDot(ringColor = palette.background)
            if (badge != null) UnreadBadge(badge, Modifier.align(Alignment.BottomEnd))
        }
    }
}

/** 更新圆点：直径 10dp、距左上 8dp；外圈 2dp 用封面底色描边，把圆点和封面图案分开。 */
@Composable
private fun UpdateDot(ringColor: Color) {
    Box(
        Modifier
            .padding(start = 6.dp, top = 6.dp)   // 8dp - 2dp 外圈
            .size(14.dp)
            .background(ringColor, CircleShape)
            .padding(2.dp)
            .background(EchoPodTheme.colors.updateDot, CircleShape),
    )
}

/** 未听数徽标：高 20、圆角 10、水平内边距 7，距右下 6；墨色底，11 SemiBold 等宽数字。 */
@Composable
private fun UnreadBadge(text: String, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    val fontSize = with(LocalDensity.current) { 11.dp.toSp() }   // 与首字同理，不随系统字体缩放
    Box(
        modifier
            .padding(6.dp)
            .height(20.dp)
            .background(colors.inkButton, RoundedCornerShape(10.dp))
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = colors.onInkButton,
            style = TextStyle(
                fontSize = fontSize,
                lineHeight = fontSize,
                fontWeight = FontWeight.SemiBold,
            ).tabularNumbers(),
        )
    }
}

// ---- 预览：与 01-设计语言-QuietPaper.png、01-首页.png、04-订阅.png 中的封面对比 ----

@Composable
private fun PodcastCoverPreviewContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 迷你播放器 44 / 单集条目 56 / 继续收听 76 / 首页订阅 96
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
            PodcastCover("夜航电台", Modifier.size(44.dp))
            PodcastCover("代码与咖啡", Modifier.size(56.dp))
            PodcastCover("城市漫游", Modifier.size(76.dp))
            PodcastCover("微观经济", Modifier.size(96.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PodcastCover("商业内参", Modifier.size(96.dp), hasUpdate = true)
            PodcastCover("纸上谈", Modifier.size(96.dp), unreadCount = 3)
            PodcastCover("写代码的猫", Modifier.size(96.dp), dimmed = true)
        }
    }
}

@Preview(name = "PodcastCover · Light", widthDp = 390)
@Composable
private fun PodcastCoverLightPreview() {
    EchoPodTheme(darkTheme = false) { PodcastCoverPreviewContent() }
}

@Preview(name = "PodcastCover · Dark", widthDp = 390)
@Composable
private fun PodcastCoverDarkPreview() {
    EchoPodTheme(darkTheme = true) { PodcastCoverPreviewContent() }
}
```

**要点：**

- **尺寸由调用方决定：** 首页"我的订阅"传 `Modifier.size(96.dp)`，订阅页网格传 `Modifier.fillMaxWidth()`。组件内部加了 `aspectRatio(1f)`，并用 `BoxWithConstraints` 拿到实际边长，再按比例算出所有元素的尺寸。
- **首字、徽标字号不随系统字体缩放：** 它们是图形的一部分，用 `dp.toSp()` 换算。放大系统字体时，节目名等文字照常放大，封面图形不变形。
- **`clearAndSetSemantics {}`：** TalkBack 不会读出"代"、"3"这样没有上下文的字符；节目名与未听数由所在条目（周五的 `PodcastGridItem` 等）的文字朗读。
- **`graphicsLayer { alpha }` 放在 `clip` 之前：** 半透明作用于整块封面（含圆点、徽标），与设计稿 `opacity:.55` 一致。
- **颜色全部来自令牌：** 底色 / 色块 / 首字来自 `coverPalettes`，圆点来自 `updateDot`，徽标来自 `inkButton` / `onInkButton`。文件里没有任何 `Color(0x…)`。

### 5.3 预期效果

试跑时在模拟器上截取的预览内容（上两行为封面，下两行为 Step 3 的 20 个图标）：

| 浅色 | 深色 |
|---|---|
| ![浅色](../assets/week-01-designsystem-wednesday-preview-light.png) | ![深色](../assets/week-01-designsystem-wednesday-preview-dark.png) |

> 注意深色模式下的"墨色"配色（`#1C1B19`，图中"微"）与深色背景 `#131412` 几乎融为一体。设计稿深色页面里用的是同一组封面颜色，因此本文保持一致；**需要请设计确认**是否给深色模式的墨色封面加描边或换色。

**提交：** `feat(designsystem): add cover palette helpers and PodcastCover`（连同 Step 4）

---

## Step 6：`MiniPlayer` 换用 `PodcastCover`

> **文件**
> - 修改 `app/src/main/java/com/echopod/presentation/shell/MiniPlayer.kt`，`package com.echopod.presentation.shell`
> - 新增 import `com.echopod.core.designsystem.component.PodcastCover`

1. 封面那一行：

```kotlin
// 改前
CoverPlaceholder(nowPlaying.podcastTitle, style.coverSize)

// 改后
PodcastCover(title = nowPlaying.podcastTitle, modifier = Modifier.size(style.coverSize))
```

2. 删除整个 `private fun CoverPlaceholder(...)`（包括它上方的 KDoc）。
3. 删除因此不再使用的三个 import：

```kotlin
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
```

- 迷你播放器的封面 44 / 46dp，按自动规则圆角为 8，与设计稿一致，不用传 `cornerRadius`。
- **封面颜色会和设计稿不同，这是预期的：** 设计稿里"夜航电台"是夜蓝色，而按标题哈希算出来是第 9 组（沙色 + 砖红）。占位封面只要求"同一节目颜色固定、不同节目颜色分散"；第 2 周接入真实封面图后，占位封面只在没有图或加载失败时出现。
- 旧的 `CoverPlaceholder` 里的首字会被 TalkBack 读出来，`PodcastCover` 清空了语义，无障碍体验更好。`MiniPlayerTest` 只按标题和按钮描述查找节点，不受影响。

**提交：** `refactor(shell): use PodcastCover in mini player`

---

## Step 7：验证

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
```

**人工检查：**

- [ ] `PodcastCover.kt` 的浅 / 深色预览，与 [01-设计语言-QuietPaper.png](../../EchoPod-设计稿/PNG/00-设计语言/01-设计语言-QuietPaper.png)、[01-首页.png](../../EchoPod-设计稿/PNG/01-手机/01-首页.png)、[04-订阅.png](../../EchoPod-设计稿/PNG/01-手机/04-订阅.png) 中的封面对比：色块位置、首字大小与位置、圆点、徽标。
- [ ] Resource Manager 中 20 个图标与设计稿一致；打开开发者选项"强制使用从右到左的布局方向"时，`ic_back`、`ic_chevron_right` 自动镜像。
- [ ] 模拟器上 Compact / Medium 迷你播放器的封面显示正常，浅 / 深色都看。
- [ ] 颜色规则检查（第一条只应命中 `Color.kt`、`EchoPodNavigationBar.kt` 里提到它的注释；第二条应没有输出）：

```sh
grep -rn "MaterialTheme.colorScheme" app/src/main/java
grep -rn "Color(0x" app/src/main/java | grep -v "theme/Color.kt"
```

> 第二条如果只命中 `@Preview(backgroundColor = 0xFF…)` 之类的预览参数，可以忽略；它不是 `Color(0x…)`。

---

## 提交顺序一览

| # | 提交 | 可验证点 |
|---|---|---|
| 1 | `feat(designsystem): add shadow, warning and cover palette tokens` | `assembleDebug` 通过 |
| 2 | `feat(designsystem): add icon set from design` | Resource Manager 中 20 个图标显示正常 |
| 3 | `feat(designsystem): add cover palette helpers and PodcastCover` | `CoverArtTest` 6 个通过；预览与设计稿一致 |
| 4 | `refactor(shell): use PodcastCover in mini player` | UI 测试 17 个仍全部通过 |

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| 首字在不同字体下上下位置略有偏差（中文字形自带留白） | 已用 `LineHeightStyle.Trim.Both` 裁掉字体留白；以 44 / 56 / 96 三个尺寸的预览对比设计稿为准，只在必要时微调 `InitialBottomRatio`，不追求像素级一致 |
| 深色模式下墨色封面与背景几乎融为一体 | 见 5.3，等设计确认；改动只涉及 `Color.kt` 的配色或给 `PodcastCover` 加一圈描边 |
| `warning` 深色值没有设计依据 | 先用 `#F0A060`，`Color.kt` 注释已标"待设计确认" |
| 以后增删配色会改变所有节目的封面颜色 | 在 `EchoPodCoverPalettes` 的 KDoc 里写明；真要调整时只在列表末尾追加，并接受已有节目颜色变化 |

---

## 下一步（本文档之外）

按 [week-01-plan.md](week-01-plan.md) **周四**：`EchoPodButton`（并改造首页"导入"按钮）、`SectionHeader`、`EchoPodProgressBar`（替换 `MiniPlayer` 里的临时进度线）、`FilterChipRow`、`InlineBanner`（`ic_warning` 用本文差异表第 8 条的路径）。每个组件都直接从 `EchoPodTheme.colors` 取色，按钮与标签的触控区不小于 48dp。
