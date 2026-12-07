# EchoPod 编码步骤：外壳 Compose UI 测试 → M0 外壳验收

> 架构：Clean Architecture + MVVM ｜ UI：Jetpack Compose + Material 3
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 1 周周二 · [week-01-plan.md](week-01-plan.md) §周二 · 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 0 最后两项
>
> 前置文档：[week-00-navigation-tuesday.md](../week-00-navigation-tuesday.md)（11.2 待实现）、[week-01-miniplayer-monday.md](week-01-miniplayer-monday.md)（7.3 待实现）

---

## 0. 现状与目标

**已完成：** 外壳三种形态、导航、导入弹窗占位、Fake 播放链路、`MiniPlayer` 及其 JVM 单测（`MiniPlayerStyleTest`、`MiniPlayerTextTest`、`MainShellViewModelTest`）。

**还没有：** `app/src/androidTest/` 目录不存在，所有 Compose UI 测试都还没写（包括 `week-01-miniplayer-monday.md` 7.3 的 `MiniPlayerTest`）。

**开工前发现的问题（必须先修，见 Step 0、Step 1）：**

| # | 问题 | 位置 | 影响 |
|---|---|---|---|
| 1 | 删掉了 `androidTestImplementation(platform(libs.compose.bom))` | `app/build.gradle.kts` | `ui-test-junit4` 没有版本号，Gradle 报 `Could not find androidx.compose.ui:ui-test-junit4:.`，**所有 UI 测试都无法编译** |
| 2 | 新增了 `implementation(libs.androidx.junit.ktx)` | `app/build.gradle.kts`、`gradle/libs.versions.toml` | 测试库进入 `implementation`，会被打进 Release APK；main 代码并未使用它 |
| 3 | `hilt-navigation-compose` 的注释"提供 hiltViewModel()"被挪到了 `junit-ktx` 行 | `gradle/libs.versions.toml` | 注释错位，误导后来者 |
| 4 | `slideInVertically(tween(MiniPlayerAnimMillis) { it })` 括号位置错了 | `presentation/shell/EchoPodApp.kt` | `{ it }` 被当成 `tween` 的 `easing`（线性），入场偏移用了默认值 `-高度/2` → 播放器**从上往下**滑入，而不是从底部升起 |
| 5 | 未使用的 `import androidx.compose.ui.text.style.LineHeightStyle` | `presentation/shell/EchoPodApp.kt` | lint 警告 |

**本文要做：**

1. 修复构建配置与入场动画（Step 0、Step 1）。
2. 给占位列表加测试标签（Step 2）。
3. 建立 androidTest 目录与共用测试工具（Step 3）。
4. 三个测试类：`MiniPlayerTest`（组件）、`EchoPodAppShellTest`（无状态外壳）、`EchoPodAppTest`（真实 NavHost + ViewModel）（Step 4–6）。
5. 运行、排错、更新文档，完成 **M0 外壳** 验收（Step 7、8）。

**不做：** 截图测试、Hilt 测试库（`hilt-android-testing`）、Espresso、真实设备宽度断点测试（外壳不读窗口尺寸，直接传 `NavigationLayout` 即可覆盖三种断点）。

**完成标准：**
1. `./gradlew :app:assembleDebug`、`./gradlew :app:testDebugUnitTest` 通过。
2. `./gradlew :app:connectedDebugAndroidTest` 在 API 26+ 模拟器上全部通过。
3. 路线图阶段 0 全部打勾，M0 达成。

---

## 0.1 文件位置一览（新建 / 修改哪些文件、放在哪个包）

```text
gradle/
└── libs.versions.toml                          # 修改：删除 junit-ktx，恢复注释（Step 0）

app/
├── build.gradle.kts                            # 修改：恢复 androidTest BOM、删除 junit-ktx（Step 0）
└── src/
    ├── main/java/com/echopod/presentation/
    │   ├── shell/
    │   │   └── EchoPodApp.kt                   # 修改：修正入场动画、删除无用 import（Step 1）
    │   └── feature/common/
    │       └── TopLevelPlaceholder.kt          # 修改：新增 TopLevelListTag 并挂到 LazyColumn（Step 2）
    └── androidTest/java/com/echopod/           # 目录目前不存在，需新建
        ├── testing/
        │   └── ComposeTestUtils.kt             # 新建：str()、onNavItem()、SampleNowPlaying（Step 3）
        └── presentation/shell/
            ├── MiniPlayerTest.kt               # 新建（Step 4）
            ├── EchoPodAppShellTest.kt          # 新建（Step 5）
            └── EchoPodAppTest.kt               # 新建（Step 6）
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `libs.versions.toml` | `gradle/libs.versions.toml` | —（版本目录） | 修改 | Step 0 |
| `build.gradle.kts` | `app/build.gradle.kts` | —（构建脚本） | 修改 | Step 0 |
| `EchoPodApp.kt` | `app/src/main/java/com/echopod/presentation/shell/EchoPodApp.kt` | `com.echopod.presentation.shell` | 修改 | Step 1 |
| `TopLevelPlaceholder.kt` | `app/src/main/java/com/echopod/presentation/feature/common/TopLevelPlaceholder.kt` | `com.echopod.presentation.feature.common` | 修改 | Step 2 |
| `ComposeTestUtils.kt` | `app/src/androidTest/java/com/echopod/testing/ComposeTestUtils.kt` | `com.echopod.testing` | 新建 | Step 3 |
| `MiniPlayerTest.kt` | `app/src/androidTest/java/com/echopod/presentation/shell/MiniPlayerTest.kt` | `com.echopod.presentation.shell` | 新建 | Step 4 |
| `EchoPodAppShellTest.kt` | `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppShellTest.kt` | `com.echopod.presentation.shell` | 新建 | Step 5 |
| `EchoPodAppTest.kt` | `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt` | `com.echopod.presentation.shell` | 新建 | Step 6 |

**包的安排：**

- 三个测试类与被测代码同包（`com.echopod.presentation.shell`），可以直接用 `MiniPlayer`、`EchoPodAppShell`、`miniPlayerStyleFor` 等，不用 import。
- 共用工具放在独立的 `com.echopod.testing` 包：它不属于任何一个功能，以后 `designsystem`、`feature/*` 的 UI 测试也会用到；放在 `shell` 包下会让别的测试反向依赖外壳。
- `TopLevelListTag` 是 `internal`：AGP 会把 androidTest 设为 main 的"友元"编译单元，测试里可以访问 `internal` 声明，不必为了测试改成 `public`。

**不需要改动的文件：** `EchoPodAppShell.kt`、`MiniPlayer.kt`、`MainShellViewModel.kt`、`EchoPodNavHost.kt`、导航组件、domain / data / di。

---

## Step 0：修复构建配置

> **文件**
> - 修改 `app/build.gradle.kts`（构建脚本，无 `package`）
> - 修改 `gradle/libs.versions.toml`（版本目录，无 `package`）

`app/build.gradle.kts` 的 `dependencies { }`：

```kotlin
dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    // ✂ 删除：implementation(libs.androidx.junit.ktx)
    //   测试库放进 implementation 会被打进 Release APK；main 代码没有用到它
    implementation(libs.compose.material3)
    // ……其余 implementation / ksp / debugImplementation / testImplementation 不变……

    androidTestImplementation(platform(libs.compose.bom))   // ← 恢复：ui-test-junit4 不写版本，靠 BOM 对齐
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.junit)
}
```

`gradle/libs.versions.toml`：

```toml
[versions]
# ……
hilt-navigation-compose = "1.2.0"    # 提供 hiltViewModel()
# ✂ 删除：junit-ktx = "1.3.0"

[libraries]
# ……
# ✂ 删除：androidx-junit-ktx = { group = "androidx.test.ext", name = "junit-ktx", version.ref = "junit-ktx" }
```

> 为什么不保留 `junit-ktx` 给 androidTest 用：`androidx.test.ext:junit`（已有）提供 `AndroidJUnit4` 运行器就够了；`junit-ktx` 只多了 `ActivityScenario` 的 Kotlin 扩展，本阶段用不到。按 CLAUDE.md"不引入未使用的第三方库"，先删掉。

**验证依赖能解析：**

```sh
./gradlew -q :app:dependencyInsight --configuration debugAndroidTestRuntimeClasspath --dependency androidx.compose.ui:ui-test-junit4
```

输出应显示具体版本号（由 BOM `2025.05.01` 决定），不再是 `FAILED`。`ui-test-junit4` 会传递引入 `espresso-core` → `androidx.test:runner`，`defaultConfig` 里的 `AndroidJUnitRunner` 因此可用，不需要额外声明 runner。

**提交：** `build: restore compose BOM for androidTest and drop unused junit-ktx`

---

## Step 1：修正迷你播放器入场动画

> **文件**
> - 修改 `app/src/main/java/com/echopod/presentation/shell/EchoPodApp.kt`，`package com.echopod.presentation.shell`

```kotlin
// ✗ 现在：{ it } 是 tween 的 easing（线性），slideInVertically 用默认偏移 -height/2（从上方滑入）
enter = slideInVertically(tween(MiniPlayerAnimMillis) { it }) + fadeIn(tween(MiniPlayerAnimMillis)),

// ✓ 改为：{ it } 是 initialOffsetY，从自身高度处（底部）升起；tween 使用默认 FastOutSlowIn
enter = slideInVertically(tween(MiniPlayerAnimMillis)) { it } + fadeIn(tween(MiniPlayerAnimMillis)),
```

同时删除文件顶部未使用的 `import androidx.compose.ui.text.style.LineHeightStyle`。

> 这种错误编译器不会报：`Easing` 是 `fun interface`，`{ it }` 恰好能 SAM 转换成 `Easing`。写成 `slideInVertically(animationSpec = tween(...), initialOffsetY = { it })` 用命名参数可以避免再犯。

**提交：** `fix(shell): slide mini player in from the bottom`

---

## Step 2：给占位列表加测试标签

> **文件**
> - 修改 `app/src/main/java/com/echopod/presentation/feature/common/TopLevelPlaceholder.kt`，`package com.echopod.presentation.feature.common`

测试需要定位"当前页面的列表"来执行 `performScrollToIndex`。在文件顶部（`PlaceholderItemCount` 旁边）加常量，并挂到 `LazyColumn`：

```kotlin
import androidx.compose.ui.platform.testTag

/** UI 测试定位一级页面占位列表用的标签。 */
internal const val TopLevelListTag = "top_level_list"

    LazyColumn(
        state = rememberLazyListState(),
        modifier = modifier
            .fillMaxSize()
            .testTag(TopLevelListTag),
        contentPadding = PaddingValues(top = 20.dp, bottom = 16.dp + bottomExtraPadding),
    ) { …… }
```

**列表索引对照**（测试里滚动要用）：

| 索引 | 内容 |
|---|---|
| 0 | 顶部状态栏 Spacer（`key = "top-inset"`） |
| 1 | 标题行（`key = "title"`） |
| `n + 1` | "页面名 · 第 n 项"（n 从 1 开始）→ **索引 31 = 第 30 项** |
| 52 | 底部 Spacer（`key = "bottom-inset"`） |

> NavHost 同一时刻只组合当前页面（Tab 切换的 200ms 淡入淡出结束后），所以 `onNodeWithTag(TopLevelListTag)` 只会匹配到一个节点。测试规则会自动等待动画结束。

**提交：** 与 Step 6 一起提交（只为测试服务）。

---

## Step 3：androidTest 目录与共用测试工具

> **文件**
> - 新建目录 `app/src/androidTest/java/com/echopod/testing/` 与 `app/src/androidTest/java/com/echopod/presentation/shell/`
> - 新建 `app/src/androidTest/java/com/echopod/testing/ComposeTestUtils.kt`，`package com.echopod.testing`

Android Studio 中：在 Project 视图切到 **Project**，右键 `app/src` → New → Directory → 选 `androidTest/java`，再建包。

```kotlin
package com.echopod.testing

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.hasText
import androidx.test.platform.app.InstrumentationRegistry
import com.echopod.domain.playback.model.NowPlaying

/**
 * 读取 App 的字符串资源。测试里不硬编码中文：文案改动时测试不用跟着改。
 */
fun str(@StringRes id: Int, vararg formatArgs: Any): String =
    InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *formatArgs)

/**
 * 定位导航项（底部导航栏 / Rail 中的 Tab）。
 *
 * 不能直接 onNodeWithText("订阅")：页面大标题也是"订阅"，会匹配到两个节点。
 * M3 的 NavigationBarItem / NavigationRailItem 都带 Role.Tab，并合并了子节点文字，用它区分。
 */
fun SemanticsNodeInteractionsProvider.onNavItem(label: String): SemanticsNodeInteraction =
    onNode(hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))

/** 与设计稿一致的示例播放数据，组件测试与外壳测试共用。 */
val SampleNowPlaying = NowPlaying(
    episodeTitle = "在深夜写代码的人，都在想些什么",
    podcastTitle = "夜航电台",
    speed = 1.2f,
    progress = 0.5f,
    remainingMinutes = 23,
    isPlaying = true,
)
```

> `ComposeContentTestRule` 实现了 `SemanticsNodeInteractionsProvider`，所以写 `rule.onNavItem("订阅")` 即可。

---

## Step 4：`MiniPlayerTest`（组件测试）

> **文件**
> - 新建 `app/src/androidTest/java/com/echopod/presentation/shell/MiniPlayerTest.kt`，`package com.echopod.presentation.shell`
> - import `com.echopod.testing.str`、`com.echopod.testing.SampleNowPlaying`；`MiniPlayer`、`MiniPlayerStyle` 同包无需 import

即 [week-01-miniplayer-monday.md](week-01-miniplayer-monday.md) 7.3，改为使用 Step 3 的共用工具：

```kotlin
package com.echopod.presentation.shell

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.domain.playback.model.NowPlaying
import com.echopod.testing.SampleNowPlaying
import com.echopod.testing.str
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MiniPlayerTest {

    @get:Rule
    val rule = createComposeRule()

    private fun setMiniPlayer(
        style: MiniPlayerStyle,
        nowPlaying: NowPlaying = SampleNowPlaying,
        onToggle: () -> Unit = {},
        onBack: () -> Unit = {},
        onForward: () -> Unit = {},
    ) = rule.setContent {
        EchoPodTheme {
            MiniPlayer(nowPlaying, style, onClick = {}, onToggle, onBack, onForward)
        }
    }

    @Test
    fun compact_showsPauseOnly() {
        setMiniPlayer(MiniPlayerStyle.Compact)

        rule.onNodeWithText(SampleNowPlaying.episodeTitle).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.mini_player_subtitle, "夜航电台", "1.2")).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.player_pause)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.player_seek_back, 15)).assertDoesNotExist()
        rule.onNodeWithContentDescription(str(R.string.player_seek_forward, 30)).assertDoesNotExist()
    }

    @Test
    fun medium_showsSkipButtonsAndRemaining() {
        setMiniPlayer(MiniPlayerStyle.Medium)

        rule.onNodeWithText(str(R.string.mini_player_subtitle_remaining, "夜航电台", "1.2", 23)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.player_seek_back, 15)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.player_seek_forward, 30)).assertIsDisplayed()
    }

    @Test
    fun paused_showsPlayIcon() {
        setMiniPlayer(MiniPlayerStyle.Compact, nowPlaying = SampleNowPlaying.copy(isPlaying = false))

        rule.onNodeWithContentDescription(str(R.string.player_play)).assertIsDisplayed()
    }

    @Test
    fun buttons_forwardClicks() {
        var toggles = 0
        var backs = 0
        var forwards = 0
        setMiniPlayer(
            MiniPlayerStyle.Medium,
            onToggle = { toggles++ },
            onBack = { backs++ },
            onForward = { forwards++ },
        )

        rule.onNodeWithContentDescription(str(R.string.player_pause)).performClick()
        rule.onNodeWithContentDescription(str(R.string.player_seek_back, 15)).performClick()
        rule.onNodeWithContentDescription(str(R.string.player_seek_forward, 30)).performClick()

        assertEquals(1, toggles)
        assertEquals(1, backs)
        assertEquals(1, forwards)
    }

    @Test
    fun buttons_meetMinimumTouchTarget() {
        setMiniPlayer(MiniPlayerStyle.Medium)

        listOf(
            str(R.string.player_pause),
            str(R.string.player_seek_back, 15),
            str(R.string.player_seek_forward, 30),
        ).forEach { description ->
            rule.onNodeWithContentDescription(description)
                .assertWidthIsAtLeast(48.dp)
                .assertHeightIsAtLeast(48.dp)
        }
    }
}
```

**提交：** `test(shell): add MiniPlayer UI tests`

---

## Step 5：`EchoPodAppShellTest`（无状态外壳）

> **文件**
> - 新建 `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppShellTest.kt`，`package com.echopod.presentation.shell`
> - 依赖：`com.echopod.core.adaptive.NavigationLayout`、`com.echopod.core.designsystem.component.NavItem`、`com.echopod.testing.*`

外壳不读窗口尺寸，测试直接把 `NavigationLayout` 放进 `mutableStateOf`，在**同一次组合**里切换形态 —— 既覆盖三种断点，又能验证"切换形态时 content 不重建"。

| 测试 | 断言 |
|---|---|
| `bottomBar_showsFourItems_withoutFab` | 4 个导航项存在；"导入播客" FAB 不存在 |
| `rails_showFabAndFourItems` | Medium、Expanded 下 FAB 与 4 项都存在 |
| `clickItem_reportsIndex_andMarksSelected` | 点"订阅"→ 回调收到 2；"订阅"已选中、"首页"未选中 |
| `navigationTargets_areAtLeast48dp` | 三种形态下所有导航项与 FAB 宽高 ≥ 48dp |
| `switchingLayout_keepsContentInstance` | Bar → Medium → Expanded → Bar 循环后，content 中的 `remember` 只执行过 1 次 |
| `miniPlayerSlot_followsLayout` | Compact 有暂停无快退；Medium 有快退；Expanded 无播放器 |

```kotlin
package com.echopod.presentation.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.echopod.R
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.designsystem.component.NavItem
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.testing.SampleNowPlaying
import com.echopod.testing.onNavItem
import com.echopod.testing.str
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EchoPodAppShellTest {

    @get:Rule
    val rule = createComposeRule()

    private val labels = listOf(
        R.string.nav_home, R.string.nav_discover, R.string.nav_subscriptions, R.string.nav_profile,
    ).map { str(it) }

    private val items = labels.zip(
        listOf(R.drawable.ic_nav_home, R.drawable.ic_nav_discover, R.drawable.ic_nav_subscriptions, R.drawable.ic_nav_profile),
    ) { label, icon -> NavItem(label, icon) }

    private val importFab get() = rule.onNodeWithContentDescription(str(R.string.action_import_podcast))

    // 外部状态：测试中直接修改，外壳随之重组（模拟窗口宽度变化 / ViewModel 更新）
    private var layout by mutableStateOf(NavigationLayout.BottomBar)
    private var selectedIndex by mutableIntStateOf(0)
    private val clickedIndices = mutableListOf<Int>()
    private var contentCreations = 0

    private fun setShell(
        initial: NavigationLayout,
        miniPlayer: @Composable BoxScope.(NavigationLayout) -> Unit = {},
    ) {
        layout = initial
        rule.setContent {
            EchoPodTheme {
                EchoPodAppShell(
                    navigationLayout = layout,
                    items = items,
                    selectedIndex = selectedIndex,
                    onItemClick = { index ->
                        clickedIndices += index
                        selectedIndex = index
                    },
                    onImportClick = {},
                    miniPlayer = miniPlayer,
                ) {
                    // content 每被重新创建一次，remember 就会再执行一次
                    remember { contentCreations++ }
                    Box(Modifier.fillMaxSize())
                }
            }
        }
    }

    private fun switchTo(newLayout: NavigationLayout) {
        layout = newLayout
        rule.waitForIdle()
    }

    @Test
    fun bottomBar_showsFourItems_withoutFab() {
        setShell(NavigationLayout.BottomBar)

        labels.forEach { rule.onNavItem(it).assertIsDisplayed() }
        importFab.assertDoesNotExist()
    }

    @Test
    fun rails_showFabAndFourItems() {
        setShell(NavigationLayout.MediumRail)

        listOf(NavigationLayout.MediumRail, NavigationLayout.ExpandedRail).forEach { rail ->
            switchTo(rail)
            importFab.assertIsDisplayed()
            labels.forEach { rule.onNavItem(it).assertIsDisplayed() }
        }
    }

    @Test
    fun clickItem_reportsIndex_andMarksSelected() {
        setShell(NavigationLayout.BottomBar)

        rule.onNavItem(labels[2]).performClick()

        assertEquals(listOf(2), clickedIndices)
        rule.onNavItem(labels[2]).assertIsSelected()
        rule.onNavItem(labels[0]).assertIsNotSelected()
    }

    @Test
    fun navigationTargets_areAtLeast48dp() {
        setShell(NavigationLayout.BottomBar)

        NavigationLayout.entries.forEach { navLayout ->
            switchTo(navLayout)
            labels.forEach {
                rule.onNavItem(it).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            }
            if (navLayout != NavigationLayout.BottomBar) {
                importFab.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            }
        }
    }

    @Test
    fun switchingLayout_keepsContentInstance() {
        setShell(NavigationLayout.BottomBar)

        switchTo(NavigationLayout.MediumRail)
        switchTo(NavigationLayout.ExpandedRail)
        switchTo(NavigationLayout.BottomBar)

        // content（真实应用中是 NavHost）始终是同一个实例 → Tab 与滚动位置不会因形态切换而丢失
        assertEquals(1, contentCreations)
    }

    @Test
    fun miniPlayerSlot_followsLayout() {
        setShell(NavigationLayout.BottomBar) { navLayout ->
            miniPlayerStyleFor(navLayout)?.let { style ->
                MiniPlayer(SampleNowPlaying, style, onClick = {}, onTogglePlayback = {}, onSeekBack = {}, onSeekForward = {})
            }
        }
        val pause = str(R.string.player_pause)
        val seekBack = str(R.string.player_seek_back, 15)

        rule.onNodeWithContentDescription(pause).assertIsDisplayed()
        rule.onNodeWithContentDescription(seekBack).assertDoesNotExist()

        switchTo(NavigationLayout.MediumRail)
        rule.onNodeWithContentDescription(seekBack).assertIsDisplayed()

        switchTo(NavigationLayout.ExpandedRail)
        rule.onNodeWithContentDescription(pause).assertDoesNotExist()
    }
}
```

> **为什么 `switchingLayout_keepsContentInstance` 重要：** 它把 [week-00-navigation-tuesday.md](../week-00-navigation-tuesday.md) Step 9 里"`content()` 必须处于固定调用位置"的约定变成了自动检查。以后谁把外壳改成 `when (layout) { … content() … }`，这个测试会立刻失败（计数变成 4）。

**提交：** `test(shell): add adaptive shell UI tests`

---

## Step 6：`EchoPodAppTest`（真实 NavHost + 手动构造 ViewModel）

> **文件**
> - 新建 `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt`，`package com.echopod.presentation.shell`
> - 依赖：`com.echopod.data.playback.FakePlaybackRepository`、`com.echopod.domain.playback.usecase.*`、`com.echopod.presentation.navigation.rememberEchoPodAppState`、`com.echopod.presentation.feature.common.TopLevelListTag`（`internal`，androidTest 可见）

`createComposeRule()` 的宿主 Activity 不是 `@AndroidEntryPoint`，**不能**走 `hiltViewModel()` 默认参数；必须显式传入手动构造的 `MainShellViewModel`。这也是 `EchoPodApp` 把 `viewModel` 暴露成参数的原因。

| 测试 | 步骤与断言 |
|---|---|
| `switchTabs_keepsScrollPosition` | 点"订阅"→ 滚到第 30 项 → 点"首页"→ 点"订阅"→ 第 30 项仍可见 |
| `stateRestoration_keepsTabAndScroll` | `StateRestorationTester`：切到"订阅"并滚动 → 模拟重建 → "订阅"仍选中、第 30 项仍可见 |
| `importButton_opensAndClosesDialog` | Compact 首页点"导入"→ 弹窗出现 → 点"关闭"→ 弹窗消失 |
| `miniPlayer_togglesPlayback` | 点"暂停"→ 变成"播放"（经 ViewModel → UseCase → Fake 仓库 → UiState 全链路） |
| `medium_usesRailFab_andShowsSkipButtons` | Medium：没有首页"导入"按钮、有 FAB；迷你播放器有快退 |
| `expanded_hidesMiniPlayer` | Expanded：没有暂停按钮 |

```kotlin
package com.echopod.presentation.shell

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.echopod.R
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.data.playback.FakePlaybackRepository
import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
import com.echopod.domain.playback.usecase.SeekPlaybackUseCase
import com.echopod.domain.playback.usecase.TogglePlaybackUseCase
import com.echopod.presentation.feature.common.TopLevelListTag
import com.echopod.presentation.navigation.rememberEchoPodAppState
import com.echopod.testing.onNavItem
import com.echopod.testing.str
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EchoPodAppTest {

    @get:Rule
    val rule = createComposeRule()

    private val home = str(R.string.nav_home)
    private val subscriptions = str(R.string.nav_subscriptions)

    /** "订阅 · 第 n 项" */
    private fun subscriptionItem(n: Int) = str(R.string.placeholder_item, subscriptions, n)

    /** 列表索引：0 顶部 Spacer、1 标题，第 n 项位于索引 n + 1。 */
    private fun indexOfItem(n: Int) = n + 1

    /** 不经过 Hilt，手动组装 Fake 仓库 → UseCase → ViewModel。 */
    private fun createViewModel(): MainShellViewModel {
        val repository = FakePlaybackRepository()
        return MainShellViewModel(
            savedStateHandle = SavedStateHandle(),
            observeNowPlaying = ObserveNowPlayingUseCase(repository),
            togglePlayback = TogglePlaybackUseCase(repository),
            seekPlayback = SeekPlaybackUseCase(repository),
        )
    }

    @Composable
    private fun TestApp(viewModel: MainShellViewModel, layout: NavigationLayout) {
        EchoPodTheme {
            EchoPodApp(
                appState = rememberEchoPodAppState(navigationLayout = layout),
                viewModel = viewModel,
            )
        }
    }

    private fun setApp(layout: NavigationLayout = NavigationLayout.BottomBar) {
        val viewModel = createViewModel()
        rule.setContent { TestApp(viewModel, layout) }
    }

    @Test
    fun switchTabs_keepsScrollPosition() {
        setApp()

        rule.onNavItem(subscriptions).performClick()
        rule.onNodeWithTag(TopLevelListTag).performScrollToIndex(indexOfItem(30))
        rule.onNodeWithText(subscriptionItem(30)).assertIsDisplayed()

        rule.onNavItem(home).performClick()
        rule.onNodeWithText(str(R.string.placeholder_item, home, 1)).assertIsDisplayed()

        rule.onNavItem(subscriptions).performClick()
        rule.onNodeWithText(subscriptionItem(30)).assertIsDisplayed()
    }

    @Test
    fun stateRestoration_keepsTabAndScroll() {
        // ViewModel 在 Activity 重建时本来就会保留，所以放在 setContent 外面，重建前后是同一个实例
        val viewModel = createViewModel()
        val tester = StateRestorationTester(rule)
        tester.setContent { TestApp(viewModel, NavigationLayout.BottomBar) }

        rule.onNavItem(subscriptions).performClick()
        rule.onNodeWithTag(TopLevelListTag).performScrollToIndex(indexOfItem(30))

        // 保存 → 销毁组合 → 用保存的状态重新组合（等价于折叠 / 展开、旋转时的 Activity 重建）
        tester.emulateSavedInstanceStateRestore()

        rule.onNavItem(subscriptions).assertIsSelected()
        rule.onNodeWithText(subscriptionItem(30)).assertIsDisplayed()
    }

    @Test
    fun importButton_opensAndClosesDialog() {
        setApp()
        val message = str(R.string.import_dialog_placeholder_message)

        rule.onNodeWithText(str(R.string.action_import)).performClick()
        rule.onNodeWithText(message).assertIsDisplayed()

        rule.onNodeWithText(str(R.string.action_close)).performClick()
        rule.onNodeWithText(message).assertDoesNotExist()
    }

    @Test
    fun miniPlayer_togglesPlayback() {
        setApp()

        rule.onNodeWithContentDescription(str(R.string.player_pause)).performClick()

        rule.onNodeWithContentDescription(str(R.string.player_play)).assertIsDisplayed()
    }

    @Test
    fun medium_usesRailFab_andShowsSkipButtons() {
        setApp(NavigationLayout.MediumRail)

        rule.onNodeWithText(str(R.string.action_import)).assertDoesNotExist()
        rule.onNodeWithContentDescription(str(R.string.action_import_podcast)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.player_seek_back, 15)).assertIsDisplayed()
    }

    @Test
    fun expanded_hidesMiniPlayer() {
        setApp(NavigationLayout.ExpandedRail)

        rule.onNodeWithContentDescription(str(R.string.player_pause)).assertDoesNotExist()
    }
}
```

**说明：**

- `rememberEchoPodAppState(navigationLayout = …)` 直接指定形态，测试结果与模拟器的真实宽度无关。Medium / Expanded 在手机尺寸的模拟器上会显得拥挤，但不影响断言。
- 迷你播放器的入场：`MainShellViewModel.uiState` 初始值的 `nowPlaying` 为 null，Fake 仓库发出数据后 `AnimatedVisibility` 播放 300ms 入场动画。Compose 测试规则在每次查找前会自动推进时钟、等待动画结束，测试中不需要 `sleep`。
- 弹窗是独立窗口，`onNodeWithText` 会同时搜索所有 Compose 根节点，能直接找到弹窗里的文字。

**提交：** `test(shell): add app navigation and state restoration UI tests`（连同 Step 2 的 `TopLevelListTag`）

---

## Step 7：运行与排错

先启动一个 API 26+ 的模拟器（推荐 **Pixel Fold** 或 **Resizable (Experimental)**），**不要**在个人真机上跑。

```sh
./gradlew :app:connectedDebugAndroidTest
```

只跑一个测试类：

```sh
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.echopod.presentation.shell.EchoPodAppTest
```

报告位置：`app/build/reports/androidTests/connected/debug/index.html`。

| 现象 | 原因与处理 |
|---|---|
| `Could not find androidx.compose.ui:ui-test-junit4:.` | Step 0 没做：缺少 `androidTestImplementation(platform(libs.compose.bom))` |
| 全部用例在 `Espresso.onIdle` 失败：`NoSuchMethodException: android.hardware.input.InputManager.getInstance` | `ui-test-junit4` 传递引入的 `espresso-core` 3.5.0 调用了新版 Android 已删除的方法（API 37 模拟器实测）。在版本目录加 `espresso = "3.7.0"` 与 `androidx-espresso-core`，并 `androidTestImplementation(libs.androidx.espresso.core)` |
| `Unable to find instrumentation info for ... AndroidJUnitRunner` | runner 没被传递引入：在版本目录增加 `androidx.test:runner` 并 `androidTestImplementation` |
| `Hilt ... is not an @AndroidEntryPoint` / `hiltViewModel` 崩溃 | 测试里调用了 `EchoPodApp()` 而没传 `viewModel` |
| `Expected exactly '1' node but found '2'`（"订阅"） | 用了 `onNodeWithText("订阅")`，改用 `onNavItem("订阅")` |
| `stateRestoration_…` 中 NavController 恢复失败 | 确认 `rememberEchoPodAppState` 在 `tester.setContent { }` **内部**调用（NavController 靠 `rememberSaveable` 恢复）；仍失败时改用 `createAndroidComposeRule<ComponentActivity>()` + `rule.activityRule.scenario.recreate()` 做真实重建 |
| 偶发找不到节点 | 关闭模拟器系统动画：设置 → 开发者选项 → 三项动画缩放设为"关闭"（Compose 动画已由测试时钟控制，主要影响弹窗窗口动画） |

每次提交前仍需执行：

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

---

## Step 8：更新文档 → M0 验收

> **文件**（都是文档，无 `package`）
> - `docs/development-roadmap.md`：阶段 0 两项打勾，标题由"✅（收尾中）"改为"✅"
> - `docs/week-00-navigation-tuesday.md`：Step 8 标题改为"✅ 已完成"；11.2 由"⏳ 待实现"改为"✅ 已完成"；提交表第 8、9、11 行更新
> - `docs/week-01-miniplayer-monday.md`：7.3 标注"已在 week-01-shell-ui-tests-tuesday.md Step 4 实现"
> - `docs/development-schedule.md`：§7 进度表第 1 周"实际完成"填入"阶段 0（M0）"

**M0 人工验收**（模拟器上走一遍，约 15 分钟）：

- [ ] 三种断点下导航形态与设计稿一致（浅色 + 深色）。
- [ ] 迷你播放器冷启动时**从底部**升起（Step 1 修复后）；Compact / Medium 尺寸正确；Expanded 不显示。
- [ ] "订阅"滚到第 30 项 → 折叠 / 展开 / 旋转 / 拖动分屏 → 仍在"订阅"第 30 项附近。
- [ ] 暂停后折叠 / 展开 → 仍为暂停。
- [ ] 导入弹窗打开后折叠 / 展开 → 弹窗仍在。
- [ ] `connectedDebugAndroidTest` 全部通过（`MiniPlayerTest` 5 个、`EchoPodAppShellTest` 6 个、`EchoPodAppTest` 6 个）。

---

## 提交顺序一览

| # | 提交 | 可验证点 |
|---|---|---|
| 1 | `build: restore compose BOM for androidTest and drop unused junit-ktx` | `dependencyInsight` 显示 `ui-test-junit4` 版本号；`assembleDebug` 通过 |
| 2 | `fix(shell): slide mini player in from the bottom` | 冷启动时播放器从底部升起 |
| 3 | `test(shell): add MiniPlayer UI tests` | `MiniPlayerTest` 5 个通过 |
| 4 | `test(shell): add adaptive shell UI tests` | `EchoPodAppShellTest` 6 个通过 |
| 5 | `test(shell): add app navigation and state restoration UI tests` | `EchoPodAppTest` 6 个通过（含 `TopLevelListTag`） |
| 6 | `docs: mark stage 0 complete (M0)` | 路线图阶段 0 全部打勾 |

---

## 下一步（本文档之外）

按 [week-01-plan.md](week-01-plan.md) 周三 – 周五进入**阶段 1：设计系统组件库**：`warning` 与封面配色令牌、等宽数字、图标集补齐、`PodcastCover`、`EchoPodButton`、`SectionHeader`、`EchoPodProgressBar`、`FilterChipRow`、`InlineBanner`、`EpisodeListItem`、`PodcastGridItem` / `PodcastListItem`、`ContinueListeningCard`。组件 UI 测试复用本文 Step 3 的 `com.echopod.testing` 工具。
