# EchoPod 编码步骤：设计系统基础组件 —— 按钮、区块标题、进度条、筛选标签、提示条

> 架构：Clean Architecture + MVVM ｜ UI：Jetpack Compose + Material 3
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 1 周周四 · [week-01-plan.md](week-01-plan.md) §周四（4.1–4.6）· 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 1
>
> 前置文档：[week-01-designsystem-wednesday.md](week-01-designsystem-wednesday.md)（`warning` 令牌、`tabularNumbers()`、20 个图标、`PodcastCover` 已完成）
>
> **验证情况**：2026-11-30 在 `Pixel_10_Pro_Fold` 模拟器（API 37）上，`assembleDebug`、`testDebugUnitTest`、`connectedDebugAndroidTest`（现有 17 个 + 本文 Step 7 的 6 个，共 23 个）全部通过；"触控区靠 Compose 自动扩展到 48dp"已由 Step 7 的边缘外点击测试确认。

---

## 0. 现状与目标

**已完成：** 外壳与导航（M0）；`MiniPlayer`；颜色令牌 `shadow`、`warning`、9 组封面配色；`tabularNumbers()`；图标 20 个 + 原有导航 / 播放图标；`PodcastCover` 与 `CoverArtTest`。

**本文要做（对应周计划 4.1–4.6）：**

1. `EchoPodButton`，并把首页标题栏手写的"+ 导入"按钮换掉（Step 1–2）。
2. `EchoPodProgressBar`，并替换 `MiniPlayer` 里的临时进度线（Step 3）。
3. `SectionHeader`（Step 4）。
4. `FilterChipRow`（Step 5）。
5. `ic_warning` + `InlineBanner`（Step 6）。
6. 组件 UI 测试（Step 7），验证（Step 8）。

**不做：** 周五的 `EpisodeListItem`、`PodcastGridItem` / `PodcastListItem`、`ContinueListeningCard`、组件总览预览；这些组件在真实页面里的使用（第 2 周起）。

**完成标准：**

1. `assembleDebug`、`testDebugUnitTest` 通过。
2. `connectedDebugAndroidTest` 在模拟器上全部通过：现有 17 个 + 本文新增 6 个。
3. 每个组件的浅 / 深色预览与设计稿一致；首页"导入"按钮外观不变，`importButton_opensAndClosesDialog` 仍通过。

### 与 week-01-plan.md 的差异（逐项对照设计稿 HTML 后的修正）

| # | 周计划写法 | 本文写法 | 依据 |
|---|---|---|---|
| 1 | `Text` 按钮的内边距未单列 | `Text` 按钮内边距 Large **16**、Small **14** | DesignLanguage.dc.html"全部"`padding:0 16px`；Search.dc.html"重试"`padding:0 14px` |
| 2 | `Small` 带图标未定义 | `Small` 带图标：内边距 14、图标 **16dp** | 设计稿没有示例；按 Large（18 图标 / 18 内边距）等比缩小 |
| 3 | 首页"导入"按钮 | 统一用 15 SemiBold（`labelLarge`） | Main.dc.html 写的是 14，DesignLanguage 的按钮是 15；以设计语言页为准，差 1sp 肉眼看不出 |
| 4 | `SectionHeader` 操作区用 `minimumInteractiveComponentSize()` | **不加**，靠 Compose 的最小触控尺寸自动扩展 | `minimumInteractiveComponentSize()` 会占 48dp 布局高度，把标题行撑高；设计稿的 `height:48px; margin:-12px 0` 恰恰是"热区 48、不占高度"。Step 7 用测试确认 |
| 5 | 筛选标签"上下各扩 6 达到 48" | 同第 4 条：标签只占 36dp 布局，热区自动扩展 | 同上 |
| 6 | `FilterChipRow`（未指定实现） | `Row + horizontalScroll`，不用 `LazyRow` | 标签只有几个；`LazyRow` 不会创建屏幕外的项，测试里会找不到节点 |
| 7 | `EchoPodProgressBar` 宽度未说明 | 默认占满宽度，调用方用 `width(160.dp)` / `weight(1f)` 覆盖；RTL 时从右往左 | 三处用法：迷你播放器占满、单集条目 160、继续收听卡片 `weight(1f)` |
| 8 | 进度条"圆角 = 高度 / 2" | 轨道裁成全圆角，已播部分也画圆角 | 继续收听卡片两端都是圆的；单集条目已播部分末端是直的，迷你播放器都不圆——2–3dp 高时看不出区别，统一一种画法 |
| 9 | `ic_warning`：`M12,8v5`、描边 1.9 | `M12,7.5v5.5`、描边 **1.8** | 路径来自 Search.dc.html；描边按 AGENTS.md 统一 1.8（同基础文档差异表第 4、8 条） |
| 10 | 组件测试放在周五 `DesignSystemComponentsTest.kt` | 周四先建这个文件，写本文 5 个组件的 6 个测试；周五往里追加 | 组件写完就测，周五不用一次补齐 |

---

## 0.1 文件位置一览（新建 / 修改哪些文件、放在哪个包）

源码根目录：`app/src/main/java/com/echopod/`（包名前缀 `com.echopod`）；资源根目录：`app/src/main/res/`。

```text
app/src/
├── main/
│   ├── java/com/echopod/
│   │   ├── core/designsystem/component/
│   │   │   ├── EchoPodButton.kt          # 新建：按钮 + ButtonVariant / ButtonSize（Step 1）
│   │   │   ├── EchoPodProgressBar.kt     # 新建：进度条（Step 3）
│   │   │   ├── SectionHeader.kt          # 新建：区块标题（Step 4）
│   │   │   ├── FilterChipRow.kt          # 新建：筛选标签行 + FilterChipItem（Step 5）
│   │   │   └── InlineBanner.kt           # 新建：提示条（Step 6）
│   │   └── presentation/
│   │       ├── feature/home/HomeScreen.kt  # 修改：导入按钮改用 EchoPodButton（Step 2）
│   │       └── shell/MiniPlayer.kt         # 修改：临时进度线换成 EchoPodProgressBar（Step 3）
│   └── res/drawable/
│       └── ic_warning.xml                # 新建（Step 6）
└── androidTest/java/com/echopod/core/designsystem/component/
    └── DesignSystemComponentsTest.kt     # 新建：组件 UI 测试（Step 7，周五追加）
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `EchoPodButton.kt` | `app/src/main/java/com/echopod/core/designsystem/component/EchoPodButton.kt` | `com.echopod.core.designsystem.component` | 新建 | Step 1 |
| `HomeScreen.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeScreen.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 2 |
| `EchoPodProgressBar.kt` | `app/src/main/java/com/echopod/core/designsystem/component/EchoPodProgressBar.kt` | `com.echopod.core.designsystem.component` | 新建 | Step 3 |
| `MiniPlayer.kt` | `app/src/main/java/com/echopod/presentation/shell/MiniPlayer.kt` | `com.echopod.presentation.shell` | 修改 | Step 3 |
| `SectionHeader.kt` | `app/src/main/java/com/echopod/core/designsystem/component/SectionHeader.kt` | `com.echopod.core.designsystem.component` | 新建 | Step 4 |
| `FilterChipRow.kt` | `app/src/main/java/com/echopod/core/designsystem/component/FilterChipRow.kt` | `com.echopod.core.designsystem.component` | 新建 | Step 5 |
| `ic_warning.xml` | `app/src/main/res/drawable/ic_warning.xml` | —（资源文件，代码中用 `com.echopod.R.drawable.ic_warning`） | 新建 | Step 6 |
| `InlineBanner.kt` | `app/src/main/java/com/echopod/core/designsystem/component/InlineBanner.kt` | `com.echopod.core.designsystem.component` | 新建 | Step 6 |
| `DesignSystemComponentsTest.kt` | `app/src/androidTest/java/com/echopod/core/designsystem/component/DesignSystemComponentsTest.kt` | `com.echopod.core.designsystem.component` | 新建 | Step 7 |

**为什么这样放：**

- 5 个组件只接收 `String`、`Float`、回调等基础类型，不依赖 `domain` 模型，是通用 UI → `core/designsystem/component`，和 `PodcastCover` 同包。
- `ButtonVariant`、`ButtonSize`、`FilterChipItem` 是组件参数的一部分，和组件写在同一个文件里，调用方 import 一个包就够了。
- `HomeScreen`、`MiniPlayer` 是业务页面 / 外壳，只是"使用"组件，所以是修改，不搬家。
- `DesignSystemComponentsTest` 要在设备上渲染 Compose → `src/androidTest`；包名和组件相同，方便以后测试 `internal` 成员。周计划写的路径 `androidTest/.../designsystem/` 指的就是这个目录。

---

## Step 0：开工前

1. 启动模拟器，跑一遍现有 UI 测试，确认起点是好的（17 个全部通过）：

   ```sh
   ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
   ```

2. 对照设计稿：[01-设计语言-QuietPaper.png](../../EchoPod-设计稿/PNG/00-设计语言/01-设计语言-QuietPaper.png)"按钮与筛选"、[01-首页.png](../../EchoPod-设计稿/PNG/01-手机/01-首页.png) 的区块标题、[04-订阅.png](../../EchoPod-设计稿/PNG/01-手机/04-订阅.png) 的筛选行、[03-搜索结果.png](../../EchoPod-设计稿/PNG/01-手机/03-搜索结果.png) 的提示条。

---

## Step 1：`EchoPodButton`

> **文件**：新建 `app/src/main/java/com/echopod/core/designsystem/component/EchoPodButton.kt`，`package com.echopod.core.designsystem.component`

### 1.1 规格

| 变体 | 背景 / 文字 | 设计稿用途 |
|---|---|---|
| `Brand` | `brand` / `onBrand` | 订阅、播放最新一集 |
| `Ink` | `inkButton` / `onInkButton` | 导入 |
| `Tonal` | `brandContainer` / `onBrandContainer` | 已订阅 |
| `Text` | 透明 / `brand` | 全部、重试 |

| 尺寸 | 视觉高度 | 实心内边距 | 带图标内边距 | `Text` 内边距 | 图标 | 文字 |
|---|---|---|---|---|---|---|
| `Large` | 48 | 22 | 18 | 16 | 18 | 15 SemiBold（`labelLarge`） |
| `Small` | 36 | 16 | 14 | 14 | 16 | 13 SemiBold |

- 基于 M3 `Button`：`shape = CircleShape`、`elevation = null`，四个颜色（含不可用状态）全部显式传入。
- 不可用状态：底色 `textPrimary` 12% 透明度（`Text` 变体保持透明），文字 `textSecondary`。设计稿没有不可用状态，这是参照 M3 的做法。
- 触控区：M3 `Button` 内部自带 `minimumInteractiveComponentSize()`，`Small` 视觉 36dp 时触控区仍是 48dp（Step 7 有测试）。

### 1.2 代码

```kotlin
package com.echopod.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodColors
import com.echopod.core.designsystem.theme.EchoPodTheme

/** 按钮配色，对应设计稿"按钮与筛选"中的四种按钮。 */
enum class ButtonVariant {
    /** 雾青实心：订阅、播放最新一集。 */
    Brand,

    /** 墨色实心：导入。 */
    Ink,

    /** 品牌容器色：已订阅。 */
    Tonal,

    /** 透明底、品牌色文字：全部、重试。 */
    Text,
}

/**
 * 按钮尺寸。视觉高度 [height]；M3 `Button` 自带 `minimumInteractiveComponentSize`，触控区始终 ≥ 48dp。
 *
 * @param padding 实心按钮的水平内边距。
 * @param iconPadding 带前置图标时的水平内边距。
 * @param textPadding [ButtonVariant.Text] 的水平内边距（没有底色，内边距更窄）。
 */
enum class ButtonSize(
    val height: Dp,
    val padding: Dp,
    val iconPadding: Dp,
    val textPadding: Dp,
    val iconSize: Dp,
) {
    Large(height = 48.dp, padding = 22.dp, iconPadding = 18.dp, textPadding = 16.dp, iconSize = 18.dp),
    Small(height = 36.dp, padding = 16.dp, iconPadding = 14.dp, textPadding = 14.dp, iconSize = 16.dp),
}

private const val DisabledContainerAlpha = 0.12f
private val IconTextGap = 6.dp

/**
 * Quiet Paper 按钮（全圆角、无投影）。
 *
 * 设计稿：DesignLanguage.dc.html"按钮与筛选"、Main.dc.html 标题栏"导入"、Search.dc.html"订阅 / 重试"。
 *
 * @param leadingIcon 前置图标（描边图标，随文字着色），与文字间距 6dp。
 */
@Composable
fun EchoPodButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ButtonVariant = ButtonVariant.Brand,
    size: ButtonSize = ButtonSize.Large,
    @DrawableRes leadingIcon: Int? = null,
    enabled: Boolean = true,
) {
    val colors = EchoPodTheme.colors
    val (container, content) = variant.colors(colors)
    val horizontalPadding = when {
        variant == ButtonVariant.Text -> size.textPadding
        leadingIcon != null -> size.iconPadding
        else -> size.padding
    }
    Button(
        onClick = onClick,
        modifier = modifier.height(size.height),
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = if (variant == ButtonVariant.Text) {
                Color.Transparent
            } else {
                colors.textPrimary.copy(alpha = DisabledContainerAlpha)
            },
            disabledContentColor = colors.textSecondary,
        ),
        elevation = null,
        contentPadding = PaddingValues(horizontal = horizontalPadding),
    ) {
        if (leadingIcon != null) {
            Icon(
                painter = painterResource(leadingIcon),
                contentDescription = null,
                modifier = Modifier.size(size.iconSize),
            )
            Spacer(Modifier.width(IconTextGap))
        }
        Text(text = text, style = size.textStyle())
    }
}

private fun ButtonVariant.colors(colors: EchoPodColors): Pair<Color, Color> = when (this) {
    ButtonVariant.Brand -> colors.brand to colors.onBrand
    ButtonVariant.Ink -> colors.inkButton to colors.onInkButton
    ButtonVariant.Tonal -> colors.brandContainer to colors.onBrandContainer
    ButtonVariant.Text -> Color.Transparent to colors.brand
}

/** Large 15 SemiBold（labelLarge）；Small 13 SemiBold。 */
@Composable
private fun ButtonSize.textStyle() = when (this) {
    ButtonSize.Large -> MaterialTheme.typography.labelLarge
    ButtonSize.Small -> MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
}

// ---- 预览：与 01-设计语言-QuietPaper.png"按钮与筛选"对比 ----

@Composable
private fun EchoPodButtonPreviewContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ButtonSize.entries.forEach { size ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EchoPodButton("订阅", {}, variant = ButtonVariant.Brand, size = size)
                EchoPodButton("导入", {}, variant = ButtonVariant.Ink, size = size)
                EchoPodButton("已订阅", {}, variant = ButtonVariant.Tonal, size = size)
                EchoPodButton("全部", {}, variant = ButtonVariant.Text, size = size)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EchoPodButton("导入", {}, variant = ButtonVariant.Ink, leadingIcon = R.drawable.ic_add)
            EchoPodButton("订阅", {}, enabled = false)
        }
    }
}

@Preview(name = "EchoPodButton · Light", widthDp = 390)
@Composable
private fun EchoPodButtonLightPreview() {
    EchoPodTheme(darkTheme = false) { EchoPodButtonPreviewContent() }
}

@Preview(name = "EchoPodButton · Dark", widthDp = 390)
@Composable
private fun EchoPodButtonDarkPreview() {
    EchoPodTheme(darkTheme = true) { EchoPodButtonPreviewContent() }
}
```

**说明：**

- `Color.Transparent` 是 Compose 内置常量，不是十六进制色值，不违反"`Color(0x…)` 只出现在 `Color.kt`"的规则。
- M3 `Button` 内部有 `minWidth = 58dp`，所以 `Small` 的"重试"（14 + 26 + 14 = 54）会被撑到 58，比设计稿宽 4dp，可以接受。

---

## Step 2：首页"导入"按钮改用 `EchoPodButton`

> **文件**：修改 `app/src/main/java/com/echopod/presentation/feature/home/HomeScreen.kt`，`package com.echopod.presentation.feature.home`

把 `titleAction` 里手写的 `Button { Icon; Spacer; Text }` 整段换成一行组件调用。改完后的完整文件：

```kotlin
package com.echopod.presentation.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.component.ButtonVariant
import com.echopod.core.designsystem.component.EchoPodButton
import com.echopod.presentation.feature.common.TopLevelPlaceholder

/**
 * 首页 —— 一级页面（占位）。
 *
 * 当前只用于验证导航外壳的切换与状态保留；
 * 真实内容实现时，按 MVVM 增加 HomeViewModel + HomeUiState，本函数改为接收 state 与事件回调。
 */
@Composable
fun HomeScreen(
    showImportButton: Boolean,
    onImportClick: () -> Unit,
    horizontalPadding: Dp = 16.dp,
    bottomExtraPadding: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    TopLevelPlaceholder(
        title = stringResource(R.string.nav_home),
        horizontalPadding = horizontalPadding,
        bottomExtraPadding = bottomExtraPadding,
        titleAction = if (showImportButton) {
            {
                EchoPodButton(
                    text = stringResource(R.string.action_import),
                    onClick = onImportClick,
                    variant = ButtonVariant.Ink,
                    leadingIcon = R.drawable.ic_add,
                )
            }
        } else {
            null
        },
        modifier = modifier,
    )
}
```

- 原来的 `PaddingValues`、`Spacer`、`height`、`size`、`width`、`RoundedCornerShape`、`Button`、`ButtonDefaults`、`Icon`、`MaterialTheme`、`Text`、`painterResource`、`EchoPodTheme` 这些 import 都不再需要，一并删除。
- 外观对比：原来是 `RoundedCornerShape(24.dp)` + 高 48 + 内边距 18 + 图标 18 + 间距 6，和 `EchoPodButton(Ink, Large, leadingIcon)` 完全一样，所以首页看起来不会变。
- `EchoPodAppTest.importButton_opensAndClosesDialog` 用 `onNodeWithText(str(R.string.action_import))` 找按钮，文字没变，测试不用改。

**可验证点：** `assembleDebug` 通过；首页（Compact）的"+ 导入"按钮与改之前一致，点击仍弹出导入对话框。

---

## Step 3：`EchoPodProgressBar`，并替换迷你播放器的临时进度线

### 3.1 新建组件

> **文件**：新建 `app/src/main/java/com/echopod/core/designsystem/component/EchoPodProgressBar.kt`，`package com.echopod.core.designsystem.component`

| 用法 | 高度 | 宽度 |
|---|---|---|
| 继续收听卡片 | 4（默认） | `Modifier.weight(1f)` |
| 单集条目 | 3 | `Modifier.width(160.dp)` |
| 迷你播放器 | 2 | 占满（默认） |

```kotlin
package com.echopod.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.echopod.core.designsystem.theme.EchoPodTheme

/**
 * 收听进度条：轨道 `outline`，已播部分 `brand`，两端全圆角。
 *
 * 高度：继续收听卡片 4dp、单集条目 3dp、迷你播放器 2dp。默认占满宽度；
 * 需要固定宽度时由调用方传 `Modifier.width(160.dp)`，在 Row 里用 `Modifier.weight(1f)`。
 * 从右到左布局时进度从右侧开始。
 *
 * @param progress 0f..1f，超出范围会被截断。
 */
@Composable
fun EchoPodProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 4.dp,
) {
    val colors = EchoPodTheme.colors
    val value = progress.coerceIn(0f, 1f)
    Spacer(
        modifier
            .fillMaxWidth()
            .height(height)
            .progressSemantics(value)
            .clip(CircleShape)
            .drawBehind {
                drawRect(colors.outline)
                if (value > 0f) {
                    val width = size.width * value
                    val x = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
                    drawRoundRect(
                        color = colors.brand,
                        topLeft = Offset(x, 0f),
                        size = Size(width, size.height),
                        cornerRadius = CornerRadius(size.height / 2),
                    )
                }
            },
    )
}

// ---- 预览：三种高度 ----

@Composable
private fun EchoPodProgressBarPreviewContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.card)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        EchoPodProgressBar(progress = 0.62f)                                       // 继续收听
        EchoPodProgressBar(progress = 0.7f, Modifier.width(160.dp), height = 3.dp) // 单集条目
        EchoPodProgressBar(progress = 0.62f, height = 2.dp)                        // 迷你播放器
        EchoPodProgressBar(progress = 0f)
        EchoPodProgressBar(progress = 1f)
    }
}

@Preview(name = "EchoPodProgressBar · Light", widthDp = 390)
@Composable
private fun EchoPodProgressBarLightPreview() {
    EchoPodTheme(darkTheme = false) { EchoPodProgressBarPreviewContent() }
}

@Preview(name = "EchoPodProgressBar · Dark", widthDp = 390)
@Composable
private fun EchoPodProgressBarDarkPreview() {
    EchoPodTheme(darkTheme = true) { EchoPodProgressBarPreviewContent() }
}
```

**说明：**

- 用 `drawBehind` 画两层，而不是两个嵌套 `Box`：少一层布局，进度变化时只重画、不重新测量。
- `fillMaxWidth()` 写在调用方 `modifier` **之后**：调用方传了 `width(160.dp)` 时，宽度已经固定，`fillMaxWidth()` 不起作用；传 `weight(1f)` 时同理。
- `clip(CircleShape)` 把轨道裁成全圆角；4dp 高时两端半径 2dp，与设计稿的 `border-radius:2px` 一致。

### 3.2 `MiniPlayer` 换用组件

> **文件**：修改 `app/src/main/java/com/echopod/presentation/shell/MiniPlayer.kt`，`package com.echopod.presentation.shell`

1. 删除整个 `MiniPlayerProgress` 函数（从注释 `/** 贴底 2dp 进度线：轨道 outline，已播部分 brand。 */` 到函数结束）。
2. 调用处改成组件，高度沿用文件里已有的 `ProgressHeight`（2dp）：

   ```kotlin
   EchoPodProgressBar(
       progress = nowPlaying.progress,
       height = ProgressHeight,
       modifier = Modifier
           .align(Alignment.BottomCenter)
           .padding(horizontal = style.progressInset),
   )
   ```

3. import 调整：
   - 新增 `import com.echopod.core.designsystem.component.EchoPodProgressBar`；
   - 删除 `import androidx.compose.foundation.progressSemantics`（只有被删的函数用到）；
   - `fillMaxHeight`、`fillMaxWidth`、`background` 文件里其他地方还在用，**保留**。

**可验证点：** `MiniPlayerTest` 5 个仍通过；迷你播放器底部进度线位置、颜色与改之前一致（2dp 高时圆角看不出来）。

---

## Step 4：`SectionHeader`

> **文件**：新建 `app/src/main/java/com/echopod/core/designsystem/component/SectionHeader.kt`，`package com.echopod.core.designsystem.component`

| 部分 | 规格（Main.dc.html） |
|---|---|
| 标题 | 18 SemiBold（`titleLarge`）`textPrimary`，单行省略 |
| 操作（可点击） | "全部 12" 13 `textSecondary` + `ic_chevron_right` 16dp，间距 2；热区 48 但不撑高标题行 |
| 提示（不可点击） | "下拉刷新" 12 `textSecondary` |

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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme

/**
 * 区块标题："继续收听"、"我的订阅  全部 12 ›"、"最新更新  下拉刷新"。
 *
 * 设计稿：Main.dc.html。标题 18 SemiBold（titleLarge）；右侧二选一：
 * - [actionLabel] + [onAction]：13 textSecondary + 16dp chevron，可点击；
 * - [hint]：12 textSecondary，不可点击。
 *
 * 操作区的视觉高度只有一行字，不撑高标题行；触控区由 Compose 的最小触控尺寸扩展到 48dp
 * （等同设计稿的 `height:48px; margin:-12px 0`）。
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    hint: String? = null,
) {
    val colors = EchoPodTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        when {
            actionLabel != null && onAction != null -> SectionAction(actionLabel, onAction)
            hint != null -> Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun SectionAction(label: String, onClick: () -> Unit) {
    val colors = EchoPodTheme.colors
    Row(
        modifier = Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = colors.textSecondary,
        )
    }
}

// ---- 预览：与 01-首页.png 的三个区块标题对比 ----

@Composable
private fun SectionHeaderPreviewContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        SectionHeader(title = "继续收听")
        SectionHeader(title = "我的订阅", actionLabel = "全部 12", onAction = {})
        SectionHeader(title = "最新更新", hint = "下拉刷新")
    }
}

@Preview(name = "SectionHeader · Light", widthDp = 390)
@Composable
private fun SectionHeaderLightPreview() {
    EchoPodTheme(darkTheme = false) { SectionHeaderPreviewContent() }
}

@Preview(name = "SectionHeader · Dark", widthDp = 390)
@Composable
private fun SectionHeaderDarkPreview() {
    EchoPodTheme(darkTheme = true) { SectionHeaderPreviewContent() }
}
```

**为什么不用 `minimumInteractiveComponentSize()`（差异表第 4 条）：** 它会让操作区占 48dp 布局高度，标题行从 26 被撑到 48，区块之间的间距就和设计稿对不上了。Compose 在命中测试时，会把小于 48dp 的可点击元素的热区自动扩到 48dp（`ViewConfiguration.minimumTouchTargetSize`），效果正好是设计稿的"热区 48、不占高度"。这一点由 Step 7 的 `sectionHeader_action_touchTarget` 确认。

- `ic_chevron_right` 在基础文档 Step 3 中设置了 `autoMirrored`，从右到左布局时自动变成 ‹。
- "全部 12"由调用方格式化并放进 `strings.xml`（第 2 周首页实现时加 `section_action_all`），组件不拼字符串。

---

## Step 5：`FilterChipRow`

> **文件**：新建 `app/src/main/java/com/echopod/core/designsystem/component/FilterChipRow.kt`，`package com.echopod.core.designsystem.component`

| 项 | 规格（DesignLanguage.dc.html、Subscriptions.dc.html） |
|---|---|
| 标签 | 视觉高 36、全圆角、水平内边距 14；13 Medium |
| 选中 | `inkButton` / `onInkButton` |
| 未选中 | `container` / `textPrimary` |
| 间距 | 8；整行可横向滚动，首尾留白由调用方传入（Compact 16、Medium 24） |
| 触控 | 热区上下各扩 6 达到 48，不占布局高度（同 Step 4） |
| 动效 | 选中态颜色 `animateColorAsState(tween(200))` |
| 语义 | 外层 `selectableGroup()`；每个标签 `selectable(role = Role.Tab)` |

```kotlin
package com.echopod.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.echopod.core.designsystem.theme.EchoPodTheme

/** 筛选标签。[count] 不为空时显示在标签后，例如"有更新 4"。 */
@Immutable
data class FilterChipItem(val label: String, val count: Int? = null)

private const val ChipAnimMillis = 200

/**
 * 横向筛选标签行：订阅页"全部 / 有更新 4 / 科技…"、节目详情"全部 / 未播放 / 已下载"。
 *
 * 设计稿：DesignLanguage.dc.html"按钮与筛选"、Subscriptions.dc.html。
 * 标签视觉高 36、圆角 18、水平内边距 14、13 Medium；选中 `inkButton`，未选中 `container`。
 * 触控区由 Compose 的最小触控尺寸在上下各扩 6 达到 48dp，不占用布局高度。
 *
 * @param contentPadding 行首尾留白，随内容滚动；由调用方按页边距传入（Compact 16、Medium 24）。
 */
@Composable
fun FilterChipRow(
    items: List<FilterChipItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
) {
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .padding(contentPadding)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEachIndexed { index, item ->
            FilterChip(
                item = item,
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
            )
        }
    }
}

@Composable
private fun FilterChip(item: FilterChipItem, selected: Boolean, onClick: () -> Unit) {
    val colors = EchoPodTheme.colors
    val container by animateColorAsState(
        targetValue = if (selected) colors.inkButton else colors.container,
        animationSpec = tween(ChipAnimMillis),
        label = "chipContainer",
    )
    val content by animateColorAsState(
        targetValue = if (selected) colors.onInkButton else colors.textPrimary,
        animationSpec = tween(ChipAnimMillis),
        label = "chipContent",
    )
    Box(
        modifier = Modifier
            .height(36.dp)
            .clip(CircleShape)
            .background(container)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (item.count == null) item.label else "${item.label} ${item.count}",
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = content,
        )
    }
}

// ---- 预览：与 04-订阅.png 的筛选行对比 ----

@Composable
private fun FilterChipRowPreviewContent() {
    var selected by remember { mutableIntStateOf(0) }
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .padding(vertical = 16.dp),
    ) {
        FilterChipRow(
            items = listOf(
                FilterChipItem("全部"),
                FilterChipItem("有更新", count = 4),
                FilterChipItem("科技"),
                FilterChipItem("通勤"),
                FilterChipItem("睡前"),
            ),
            selectedIndex = selected,
            onSelect = { selected = it },
        )
    }
}

@Preview(name = "FilterChipRow · Light", widthDp = 390)
@Composable
private fun FilterChipRowLightPreview() {
    EchoPodTheme(darkTheme = false) { FilterChipRowPreviewContent() }
}

@Preview(name = "FilterChipRow · Dark", widthDp = 390)
@Composable
private fun FilterChipRowDarkPreview() {
    EchoPodTheme(darkTheme = true) { FilterChipRowPreviewContent() }
}
```

**说明：**

- `horizontalScroll` 写在 `padding(contentPadding)` **之前**：留白属于可滚动内容，滚到头时首尾仍留 16dp；反过来写，留白会固定在屏幕边上，标签滚动时被切掉一截。
- 选中状态由调用方保存（`selectedIndex` + `onSelect`），组件本身无状态；页面实现时放进 ViewModel 的 `UiState`，折叠 / 展开不丢。
- 订阅页设计稿里行末的虚线"+"（管理分类）是页面专属按钮，不放进组件，第 2 周做订阅页时在 `FilterChipRow` 后面单独加。
- 预览里的 `remember { mutableIntStateOf(0) }` 只用于在 Android Studio 交互预览中点选，组件本身不持有状态。

---

## Step 6：`ic_warning` + `InlineBanner`

### 6.1 图标

> **文件**：新建 `app/src/main/res/drawable/ic_warning.xml`（资源文件，无 `package`）

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- 警示：圆 + 感叹号（Quiet Paper，路径来自 Search.dc.html 提示条） -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:pathData="M21,12a9,9 0,1 1,-18,0a9,9 0,1 1,18,0"
        android:strokeWidth="1.8"
        android:strokeColor="@android:color/black"
        android:strokeLineCap="round"
        android:strokeLineJoin="round" />
    <path
        android:pathData="M12,7.5v5.5M12,16.5v0.01"
        android:strokeWidth="1.8"
        android:strokeColor="@android:color/black"
        android:strokeLineCap="round"
        android:strokeLineJoin="round" />
</vector>
```

- 圆 `cx=12 cy=12 r=9` 写成两段圆弧（VectorDrawable 没有 `circle`），和 `ic_history` 的写法一样。
- `M12,16.5v0.01` 是长度几乎为 0 的线段，配合圆头端点画出感叹号的点。

### 6.2 组件

> **文件**：新建 `app/src/main/java/com/echopod/core/designsystem/component/InlineBanner.kt`，`package com.echopod.core.designsystem.component`

| 项 | 规格（Search.dc.html） |
|---|---|
| 容器 | `card` 背景、圆角 16、内边距 上下 12 / 起始 16 / 结束 8、元素间距 12 |
| 图标 | 20dp，`warning` |
| 文字 | 标题 13 SemiBold `textPrimary`；说明 13 `textSecondary`；行高 1.45（19sp） |
| 操作 | `EchoPodButton(variant = Text, size = Small)`，例如"重试" |

```kotlin
package com.echopod.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme

private val BannerShape = RoundedCornerShape(16.dp)
private val BannerLineHeight = 19.sp   // 13 × 1.45

/**
 * 页面内提示条："海外目录暂时无法连接 / 已显示本地与国内目录结果  重试"。
 *
 * 设计稿：Search.dc.html。`card` 底、圆角 16、内边距 上下 12 / 起始 16 / 结束 8、元素间距 12；
 * 图标 20dp `warning`；操作按钮为 [ButtonVariant.Text] + [ButtonSize.Small]。
 */
@Composable
fun InlineBanner(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int = R.drawable.ic_warning,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = EchoPodTheme.colors
    val textStyle = MaterialTheme.typography.bodyMedium.copy(lineHeight = BannerLineHeight)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(BannerShape)
            .background(colors.card)
            .padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = colors.warning,
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = textStyle.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
            )
            Text(
                text = message,
                style = textStyle,
                color = colors.textSecondary,
            )
        }
        if (actionLabel != null && onAction != null) {
            EchoPodButton(
                text = actionLabel,
                onClick = onAction,
                variant = ButtonVariant.Text,
                size = ButtonSize.Small,
            )
        }
    }
}

// ---- 预览：与 03-搜索结果.png 的提示条对比 ----

@Composable
private fun InlineBannerPreviewContent() {
    Column(
        Modifier
            .background(EchoPodTheme.colors.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        InlineBanner(
            title = "海外目录暂时无法连接",
            message = "已显示本地与国内目录结果",
            actionLabel = "重试",
            onAction = {},
        )
        InlineBanner(title = "刷新失败", message = "正在显示缓存内容")
    }
}

@Preview(name = "InlineBanner · Light", widthDp = 390)
@Composable
private fun InlineBannerLightPreview() {
    EchoPodTheme(darkTheme = false) { InlineBannerPreviewContent() }
}

@Preview(name = "InlineBanner · Dark", widthDp = 390)
@Composable
private fun InlineBannerDarkPreview() {
    EchoPodTheme(darkTheme = true) { InlineBannerPreviewContent() }
}
```

**说明：**

- 图标是装饰（`contentDescription = null`），提示内容由标题和说明朗读。
- 设计稿"重试"按钮高 40；`Small` 视觉高 36，但 `Text` 变体是透明底，差 4dp 看不出来。按钮的 48dp 触控区会超出提示条的上下内边距，但不会撑高提示条（见 Step 1 说明）。
- 深色 `warning` 暂用 `#F0A060`（待设计确认，见基础文档"风险与应对"）；深色预览里注意看它在 `card` 底上是否够清楚。

---

## Step 7：组件 UI 测试

> **文件**：新建 `app/src/androidTest/java/com/echopod/core/designsystem/component/DesignSystemComponentsTest.kt`，`package com.echopod.core.designsystem.component`

周计划 5.4 的测试文件，周四先放本文 5 个组件的 6 个测试，周五再追加条目、卡片的测试。测试里直接写中文文案：组件的文字由调用方传入，不来自 `strings.xml`。

| 测试 | 断言 |
|---|---|
| `buttons_smallSize_hasTouchTargetOf48` | `Small` 按钮的触控高度为 48dp |
| `buttons_smallSize_clickNearEdgeHits` | 在视觉边缘外 4dp 处点击仍触发回调 |
| `sectionHeader_action_touchTarget` | 操作区触控高度 48dp；在文字上方 10dp 处点击仍触发 |
| `filterChips_selectAndTouchTarget` | 选中项 `assertIsSelected()`；触控高度 48dp；点击第 2 个标签下边缘外 4dp 回调 1 |
| `progressBar_clampsProgressInSemantics` | 传 1.4f，语义里的进度是 1f |
| `inlineBanner_action` | 点击"重试"触发回调 |

```kotlin
package com.echopod.core.designsystem.component

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.echopod.core.designsystem.theme.EchoPodTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DesignSystemComponentsTest {

    @get:Rule
    val rule = createComposeRule()

    private val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    @Test
    fun buttons_smallSize_hasTouchTargetOf48() {
        rule.setContent {
            EchoPodTheme { EchoPodButton(text = "订阅", onClick = {}, size = ButtonSize.Small) }
        }
        rule.onNodeWithText("订阅").assertTouchHeightIsEqualTo(48.dp)
    }

    @Test
    fun buttons_smallSize_clickNearEdgeHits() {
        var clicks = 0
        rule.setContent {
            EchoPodTheme { EchoPodButton(text = "订阅", onClick = { clicks++ }, size = ButtonSize.Small) }
        }
        // 视觉 36dp：在上边缘外 4dp 处点击，仍应命中（触控区 48dp）
        rule.onNodeWithText("订阅").performTouchInput { click(Offset(centerX, -4.dp.toPx())) }
        assertEquals(1, clicks)
    }

    @Test
    fun sectionHeader_action_touchTarget() {
        var clicks = 0
        rule.setContent {
            EchoPodTheme {
                SectionHeader(title = "我的订阅", actionLabel = "全部 12", onAction = { clicks++ })
            }
        }
        val action = rule.onNodeWithText("全部 12")
        action.assertTouchHeightIsEqualTo(48.dp)
        action.performTouchInput { click(Offset(centerX, -10.dp.toPx())) }
        assertEquals(1, clicks)
    }

    @Test
    fun filterChips_selectAndTouchTarget() {
        var selected = -1
        rule.setContent {
            EchoPodTheme {
                FilterChipRow(
                    items = listOf(
                        FilterChipItem("全部"),
                        FilterChipItem("有更新", count = 4),
                        FilterChipItem("科技"),
                    ),
                    selectedIndex = 0,
                    onSelect = { selected = it },
                )
            }
        }
        rule.onNode(hasText("全部") and isTab)
            .assertIsSelected()
            .assertTouchHeightIsEqualTo(48.dp)
        rule.onNode(hasText("有更新 4") and isTab)
            .assertIsNotSelected()
            .performTouchInput { click(Offset(centerX, height + 4.dp.toPx())) }
        assertEquals(1, selected)
    }

    @Test
    fun progressBar_clampsProgressInSemantics() {
        rule.setContent {
            EchoPodTheme { EchoPodProgressBar(progress = 1.4f, modifier = Modifier.testTag("bar")) }
        }
        rule.onNodeWithTag("bar").assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.ProgressBarRangeInfo,
                ProgressBarRangeInfo(1f, 0f..1f),
            ),
        )
    }

    @Test
    fun inlineBanner_action() {
        var retried = false
        rule.setContent {
            EchoPodTheme {
                InlineBanner(
                    title = "海外目录暂时无法连接",
                    message = "已显示本地与国内目录结果",
                    actionLabel = "重试",
                    onAction = { retried = true },
                )
            }
        }
        rule.onNodeWithText("重试").performClick()
        assertTrue(retried)
    }
}
```

**运行：**

```sh
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
```

**如果触控区相关的测试失败**（`sectionHeader_action_touchTarget`、`filterChips_selectAndTouchTarget` 依赖"自动扩展热区"；2026-11-30 在 API 37 模拟器上已通过，升级 Compose 版本后若失败按下表处理）：

| 失败现象 | 原因 | 改法 |
|---|---|---|
| `assertTouchHeightIsEqualTo(48.dp)` 报实际高度 20 / 36 | 当前 Compose 版本的自动扩展不反映在测试的触控边界里 | 先只删这一句断言，保留"边缘外点击"断言；点击能命中就说明热区确实是 48 |
| 边缘外点击没有触发回调 | 自动扩展没有生效 | 在可点击元素前加 `Modifier.minimumInteractiveComponentSize()`：`SectionAction` 写在 `.clickable` 之前，`FilterChip` 写在 `.height(36.dp)` 之前。代价是布局高度变成 48，排版时把上下间距各减 6dp |

`Small` 按钮的两个测试依赖 M3 `Button` 自带的 `minimumInteractiveComponentSize()`，应该能直接通过。

---

## Step 8：验证

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
```

预期：构建通过；JVM 单测全部通过（本文没有新增 JVM 单测，组件都是 UI）；UI 测试 17 + 6 = **23** 个全部通过。

**人工检查：**

- [ ] `EchoPodButton` 预览：4 种变体 × 2 种尺寸、带图标、不可用，浅 / 深色都和 [01-设计语言-QuietPaper.png](../../EchoPod-设计稿/PNG/00-设计语言/01-设计语言-QuietPaper.png)"按钮与筛选"一致。
- [ ] 首页（Compact，模拟器折叠外屏）"+ 导入"按钮和改之前一样，点击弹出导入对话框。
- [ ] 迷你播放器底部进度线和改之前一样（Compact / Medium）。
- [ ] `SectionHeader` 预览与 [01-首页.png](../../EchoPod-设计稿/PNG/01-手机/01-首页.png) 的"继续收听 / 我的订阅 全部 12 › / 最新更新 下拉刷新"一致；标题行没有被撑高。
- [ ] `FilterChipRow` 预览与 [04-订阅.png](../../EchoPod-设计稿/PNG/01-手机/04-订阅.png) 一致；在交互预览中点选，颜色有 200ms 过渡；行可以横向滚动，滚到头首尾都留白。
- [ ] `InlineBanner` 预览与 [03-搜索结果.png](../../EchoPod-设计稿/PNG/01-手机/03-搜索结果.png) 一致；深色下 `warning` 图标是否够清楚（记录下来，和设计一起确认）。
- [ ] 打开开发者选项"强制使用从右到左的布局方向"：`SectionHeader` 的 chevron 变成 ‹，进度条从右往左走。
- [ ] 颜色规则检查（第一条只应命中 `Color.kt`、`EchoPodNavigationBar.kt` 的两条注释；第二条应没有输出）：

```sh
grep -rn "MaterialTheme.colorScheme" app/src/main/java
grep -rn "Color(0x" app/src/main/java | grep -v "theme/Color.kt"
```

---

## 提交顺序一览

周计划把周四合成一次提交，这里按 CLAUDE.md"小而可审"拆成四次，每次都能单独构建、单独回退。

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `feat(designsystem): add EchoPodButton and use it for home import` | `EchoPodButton.kt`、`HomeScreen.kt` | 首页"导入"外观不变；`EchoPodAppTest` 6 个通过 |
| 2 | `feat(designsystem): add EchoPodProgressBar and use it in mini player` | `EchoPodProgressBar.kt`、`MiniPlayer.kt` | `MiniPlayerTest` 5 个通过 |
| 3 | `feat(designsystem): add section header, filter chips and inline banner` | `SectionHeader.kt`、`FilterChipRow.kt`、`ic_warning.xml`、`InlineBanner.kt` | 三个组件的浅 / 深色预览与设计稿一致 |
| 4 | `test(designsystem): add basic component UI tests` | `DesignSystemComponentsTest.kt` | UI 测试共 23 个全部通过 |

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| 自动扩展热区在测试里不生效 | 按 Step 7 的表格处理：先看"边缘外点击"能否命中，再决定是否改用 `minimumInteractiveComponentSize()` |
| 热区扩展后与相邻元素重叠（例如 `SectionHeader` 的"全部"紧挨着下面的网格封面） | Compose 会把触点分给离得最近的元素；页面实现时保持区块标题与内容间距 ≥ 12dp（设计稿就是 12） |
| M3 `Button` 的最小宽度 58dp 让很短的 `Small` 按钮比设计稿宽几 dp | 可以接受；如果页面里明显不对，再在 `EchoPodButton` 里改用 `Surface` 自己实现 |
| 深色 `warning` 在 `card` 上不够清楚 | 只改 `Color.kt` 的 `warning` 深色值，组件不动 |

---

## 下一步（本文档之外）

周五按"首页优先"只做首页三件套，逐步骤见 [week-01-designsystem-friday.md](week-01-designsystem-friday.md)：

1. `PodcastGridItem`（首页"我的订阅"，最重要，先做）。
2. `EpisodeListItem`（首页"最新更新"；用 `PodcastCover` 56、`EchoPodProgressBar` 3dp × 160、`ic_downloaded`、`ic_more_vert`）。
3. `ContinueListeningCard`（`EchoPodProgressBar` 4dp + `weight(1f)`、`tabularNumbers()`）。
4. 往 `DesignSystemComponentsTest` 追加 4 个测试；新建 `DesignSystemGallery.kt` 总览预览。
5. 周验收：路线图阶段 1 打勾，排期 §7 填写第 1 周偏差。

`PodcastListItem`（搜索结果）延后到阶段 8。第 2 周做首页 UI，见 [development-schedule.md](../development-schedule.md)。
