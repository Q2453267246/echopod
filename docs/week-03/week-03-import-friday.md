# EchoPod 编码步骤：第 3 周周五 · 导入 —— 三种断点的导入对话框、Coil 封面与 M2 验收

> 架构：Clean Architecture + MVVM ｜ 本日写导入页的 Composable，接入外壳，替换第 1 周的占位对话框
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 3 周周五 · 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 2 收尾（导入 RSS）· 里程碑 **M2：能真实订阅一个 RSS 节目** · 整体计划 [week-03-plan.md](week-03-plan.md)
>
> 前置文档：[week-03-import-thursday.md](week-03-import-thursday.md)（`ImportViewModel`、`ImportUiState`）
>
> 设计稿：Compact `EchoPod-设计稿/PNG/01-手机/10-小宇宙导入-预览.png`（`Import.dc.html`）；Medium `PNG/02-折叠屏/22-导入对话框-竖向.png`（`FoldImport.dc.html`）；Expanded `PNG/02-折叠屏/23-导入对话框-横向.png`（`FoldImportLandscape.dc.html`）
>
> **验证情况**：2026-12-08 在临时 worktree（基于提交 `4cb5558` + 周一至周四代码）里按本文代码完整试写了一遍，你的工作区没有改动。
> - `assembleDebug` 通过；`lintDebug` 0 个错误（新增的警告只有"有新版本"提示，原因见周一 Step 1）。
> - `testDebugUnitTest` 共 **93** 个通过（本日没有新增 JVM 测试）。
> - `connectedDebugAndroidTest` 共 **66** 个在 `emulator-5554`（`Pixel_10_Pro_Fold`，API 37）上全部通过（周四 60 + 本文 6；你的分支补上第 2 周那 1 个后应为 67）。周三后来补了 `DebugSeederTest` 3 个，所以你的分支上应为 **70** 个（少第 2 周那 1 个时是 69）。
> - M2 人工验收用一个公开的真实 RSS 走完了"粘贴 → 预览 → 订阅 → 首页出现 → 杀进程仍在"，见 Step 8。

---

## 0. 现状与目标

**已完成：** 导入的 domain、ViewModel 和错误文案（周四）；导入入口（首页空状态的"导入播客"按钮、Medium / Expanded 导航栏顶部的 `+`）打开第 1 周的占位对话框。

**本日要做：**

1. 依赖：Coil 3（`coil-compose` + `coil-network-okhttp`），全局 `ImageLoader` 复用周三的 `OkHttpClient`（Step 1）。
2. `PodcastCover` 加 `artworkUrl`：有地址时用 Coil 加载，盖在占位封面上（Step 2）。
3. 文案与图标：导入页 34 条文案、`ic_check`（Step 3）。
4. 导入页：`ImportLayout`（断点 → 形态）、`ImportComponents`（分段控件、地址输入框、检查项、预览卡片）、`ImportScreen`（无状态）、`ImportRoute`（有状态，放进 `Dialog`）（Step 4–6）。
5. 外壳接入 `ImportRoute`，删除 `ImportPlaceholderDialog`（Step 7）。
6. 测试：`ImportScreenTest` 6 个；更新 `EchoPodAppTest`（Step 7）。
7. M2 验收（Step 8）。

**不做：** 小宇宙链接、OPML 导入（第 7 周；分段控件显示但不可选，设计稿的"批量导入"提示条不画）；首页的真实封面（第 4 周周二，本日只有预览卡片使用 `artworkUrl`）。

**完成标准：**

1. 三种断点下的导入对话框与设计稿一致；浅色 / 深色都正常。
2. 真实 RSS 能预览、订阅；订阅后对话框关闭、首页出现该节目；杀进程重开仍在。
3. 非 RSS 地址显示"没能获取订阅源"和"重试"。
4. 折叠 / 展开、切换深色模式（Activity 重建）时输入和预览不丢。
5. 所有可点击元素触控高度 ≥ 48dp；颜色只来自 `EchoPodTheme.colors`。

### 设计决定

| # | 决定 | 原因 |
|---|---|---|
| 1 | 三种形态由**导航布局**（即窗口宽度）决定：`BottomBar` → 全屏页，`MediumRail` → 560dp 对话框，`ExpandedRail` → 640dp 对话框（卡片在输入框右侧） | AGENTS.md §4：按窗口宽度适配，不按设备；和外壳用同一个 `NavigationLayout`，不会出现"导航是 Rail、导入是全屏"的组合 |
| 2 | Compact 也用 `Dialog`（全屏），**不做成导航目的地** | 三种断点同一个 `ImportRoute`；展开 / 折叠时只是形态切换，输入和预览都在 Activity 作用域的 ViewModel 里，不会因为返回栈变化而丢失；外壳的当前标签和首页滚动位置也不受影响 |
| 3 | 全屏形态 `decorFitsSystemWindows = false`，内容自己加 `WindowInsets.safeDrawing` | 边到边（AGENTS.md §5）；`safeDrawing` 包含输入法，键盘弹出时底部按钮跟着上移 |
| 4 | 全屏对话框里**手动设置系统栏图标颜色**（`DialogSystemBarsAppearance`） | 对话框有自己的窗口，不继承 Activity 的设置；试写时浅色主题下状态栏图标是白色，看不清 |
| 5 | 分段控件每段的**点击区是 48dp 整行**，选中的白色胶囊缩进 4dp 绘制 | 设计稿每段视觉高 38–40dp，直接照做不满足 48dp 触控（AGENTS.md §3）；这样视觉不变 |
| 6 | 主按钮的文字和可点状态随阶段变化：预览 → 正在获取… → 订阅「节目名」/ 已在订阅中 → 正在订阅…；出错时是"重试" | 一个按钮完成整个流程，用户不需要找下一步在哪；对应周四的状态机 |
| 7 | Coil 用 **3.3.0**；`EchoPodApplication` 实现 `SingletonImageLoader.Factory`，网络层用 `OkHttpNetworkFetcherFactory` 接共享的 `OkHttpClient`（`dagger.Lazy`，首次加载图片时才创建） | 3.4 起会把 Compose 升到 1.9、kotlin-stdlib 升到 2.3，与当前 BOM 不一致（周一 Step 1 验证）；共用连接池、User-Agent 和缓存目录策略 |
| 8 | 淡入 200ms | AGENTS.md：按钮 / 选择态动效 200ms |
| 9 | `PodcastCover` 的 `artworkUrl` **叠在占位封面上**，默认 null | 加载中、失败、没有封面时自然显示首字占位，不需要单独的占位 / 错误图；默认 null 让首页现有调用不受影响（首页接入在第 4 周） |
| 10 | 粘贴用 Compose 1.8 的 `LocalClipboard`（挂起的 `getClipEntry()`） | `LocalClipboardManager` 在 1.8 已弃用；读剪贴板在 Route 里做，`ImportScreen` 保持无状态、可预览 |
| 11 | 订阅完成用 `LaunchedEffect(state.phase)` 关闭；所有关闭路径都走同一个 `dismiss`（先发 `Dismissed` 再通知外壳） | 关闭按钮、取消、返回键、点外面、订阅完成，五种路径行为一致，下次打开从头开始 |
| 12 | 错误提示复用设计系统的 `InlineBanner`，按钮复用 `EchoPodButton` | 不新造组件；颜色、圆角和其他页面一致 |
| 13 | 删除 `ImportPlaceholderDialog.kt` 和它的文案 `import_dialog_placeholder_message` | 已无引用；留着只会让 lint 报未使用资源 |

---

## 0.1 文件位置一览（新建 / 修改哪些文件、放在哪个包）

```text
（项目根）
├── gradle/libs.versions.toml                                 # 修改：coil（Step 1）
└── app/
    ├── build.gradle.kts                                      # 修改：coil 两个库（Step 1）
    └── src/
        ├── main/
        │   ├── java/com/echopod/
        │   │   ├── EchoPodApplication.kt                     # 修改：全局 ImageLoader（Step 1）
        │   │   ├── core/designsystem/component/PodcastCover.kt   # 修改：artworkUrl（Step 2）
        │   │   ├── presentation/feature/importing/
        │   │   │   ├── ImportLayout.kt                       # 新建（Step 4）
        │   │   │   ├── ImportComponents.kt                   # 新建（Step 5）
        │   │   │   ├── ImportScreen.kt                       # 新建（Step 6）
        │   │   │   └── ImportRoute.kt                        # 新建（Step 6）
        │   │   └── presentation/shell/
        │   │       ├── EchoPodApp.kt                         # 修改：接入 ImportRoute（Step 7）
        │   │       └── ImportPlaceholderDialog.kt            # 删除（Step 7）
        │   └── res/
        │       ├── drawable/ic_check.xml                     # 新建（Step 3）
        │       └── values/strings.xml                        # 修改（Step 3）
        └── androidTest/java/com/echopod/presentation/
            ├── feature/importing/ImportScreenTest.kt         # 新建（Step 7）
            └── shell/EchoPodAppTest.kt                       # 修改（Step 7）
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `libs.versions.toml` | `gradle/libs.versions.toml` | —（版本目录） | 修改 | Step 1 |
| `build.gradle.kts`（app） | `app/build.gradle.kts` | —（构建脚本） | 修改 | Step 1 |
| `EchoPodApplication.kt` | `app/src/main/java/com/echopod/EchoPodApplication.kt` | `com.echopod` | 修改 | Step 1 |
| `PodcastCover.kt` | `app/src/main/java/com/echopod/core/designsystem/component/PodcastCover.kt` | `com.echopod.core.designsystem.component` | 修改 | Step 2 |
| `ic_check.xml` | `app/src/main/res/drawable/ic_check.xml` | —（资源） | 新建 | Step 3 |
| `strings.xml` | `app/src/main/res/values/strings.xml` | —（资源） | 修改 | Step 3 |
| `ImportLayout.kt` | `app/src/main/java/com/echopod/presentation/feature/importing/ImportLayout.kt` | `com.echopod.presentation.feature.importing` | 新建 | Step 4 |
| `ImportComponents.kt` | `app/src/main/java/com/echopod/presentation/feature/importing/ImportComponents.kt` | `com.echopod.presentation.feature.importing` | 新建 | Step 5 |
| `ImportScreen.kt` | `app/src/main/java/com/echopod/presentation/feature/importing/ImportScreen.kt` | `com.echopod.presentation.feature.importing` | 新建 | Step 6 |
| `ImportRoute.kt` | `app/src/main/java/com/echopod/presentation/feature/importing/ImportRoute.kt` | `com.echopod.presentation.feature.importing` | 新建 | Step 6 |
| `EchoPodApp.kt` | `app/src/main/java/com/echopod/presentation/shell/EchoPodApp.kt` | `com.echopod.presentation.shell` | 修改 | Step 7 |
| `ImportPlaceholderDialog.kt` | `app/src/main/java/com/echopod/presentation/shell/ImportPlaceholderDialog.kt` | `com.echopod.presentation.shell` | **删除** | Step 7 |
| `ImportScreenTest.kt` | `app/src/androidTest/java/com/echopod/presentation/feature/importing/ImportScreenTest.kt` | `com.echopod.presentation.feature.importing` | 新建 | Step 7 |
| `EchoPodAppTest.kt` | `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt` | `com.echopod.presentation.shell` | 修改 | Step 7 |

**为什么这样放：**

- **导入页四个文件都在 `presentation/feature/importing/`**，和周四的 ViewModel、UiState 同包：`Route`（有状态）/ `Screen`（无状态）/ `Components`（只给本页用的小组件，`internal`）/ `Layout`（断点映射）的拆法与第 2 周首页一致。
- **`ImportComponents` 不放 `core/designsystem/`**：分段控件、预览卡片目前只有导入页用；第 7 周 OPML 导入如果复用再挪过去。
- **`PodcastCover` 在 `core/designsystem/component/`**：第 1 周已有，所有页面共用，所以 Coil 加载放在这里，而不是只在导入页包一层。
- **`EchoPodApplication` 在根包 `com.echopod`**：Hilt 的 `@HiltAndroidApp` 已在这里；全局 `ImageLoader` 是进程级配置，跟 Application 走。
- **测试**：`ImportScreenTest` 和被测的 `ImportScreen` 同包，可以访问 `internal` 的 `PreviewCardSize` 等；`EchoPodAppTest` 保持原位。

---

## Step 0：开工前

1. 周一至周四的提交已完成，单测 93 个通过。
2. 打开三张设计稿和三份 HTML（见文首），对照尺寸：Compact 输入框高 56、卡片封面 72；对话框圆角 28、内边距 24、输入框高 52、卡片封面 64；Medium 检查项列宽 170；Expanded 卡片宽 250。
3. 模拟器能联网（Step 8 要用真实 RSS）。

---

## Step 1：Coil 与全局 ImageLoader

**文件**：`gradle/libs.versions.toml`、`app/build.gradle.kts`（构建文件，没有包名）；`EchoPodApplication.kt`（包 `com.echopod`）。

`libs.versions.toml` 的 `[versions]`（放在 `kxml2` 前）：

```toml
coil = "3.3.0"                # 3.4 会把 Compose 带到 1.9、kotlin-stdlib 带到 2.3；3.3 与当前 BOM 一致
```

`[libraries]`：

```toml
coil-compose = { module = "io.coil-kt.coil3:coil-compose", version.ref = "coil" }
coil-network-okhttp = { module = "io.coil-kt.coil3:coil-network-okhttp", version.ref = "coil" }
```

`app/build.gradle.kts` 的 `dependencies`（放在 `okhttp`、`datastore` 后面）：

```kotlin
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
```

`EchoPodApplication`：

```kotlin
package com.echopod

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltAndroidApp
class EchoPodApplication : Application(), SingletonImageLoader.Factory {

    /** 和 RSS 下载共用一个 [OkHttpClient]（连接池、User-Agent）。`Lazy`：第一次加载图片时才创建。 */
    @Inject
    lateinit var okHttpClient: Lazy<OkHttpClient>

    /** Coil 全局 ImageLoader：走共享的 OkHttp；淡入 200ms（AGENTS.md 选择态动效时长）。 */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { okHttpClient.get() })) }
            .crossfade(200)
            .build()
}
```

`coil-network-okhttp` 只是 Coil 的网络适配层。它声明依赖 OkHttp 4.12.0，Gradle 会统一解析到周一加的 5.3.2（`./gradlew :app:dependencies` 里显示为 `4.12.0 -> 5.3.2`），App 里只有一个 OkHttp。

---

## Step 2：`PodcastCover` 支持封面图

**文件**：`core/designsystem/component/PodcastCover.kt`（包 `com.echopod.core.designsystem.component`）。三处改动：

1. 参数列表末尾加 `artworkUrl`，KDoc 加一行：

   ```kotlin
    * @param artworkUrl 封面图地址。用 Coil 加载，盖在占位封面上；加载中、失败或为 null 时显示占位封面。
   ```

   ```kotlin
       cornerRadius: Dp? = null,
       artworkUrl: String? = null,
   ) {
   ```

2. 在首字 `Text` 之后、`UpdateDot` 之前加：

   ```kotlin
               if (artworkUrl != null) {
                   AsyncImage(
                       model = artworkUrl,
                       contentDescription = null,
                       contentScale = ContentScale.Crop,
                       modifier = Modifier.matchParentSize(),
                   )
               }
   ```

   放在这个位置，更新圆点和未听徽标仍然画在图片上面；圆角裁剪沿用外层 `Box` 的 `clip`。`contentDescription = null`：节目名已经在旁边的文字里，读屏不用重复。

3. import：

   ```kotlin
   import androidx.compose.ui.layout.ContentScale
   import coil3.compose.AsyncImage
   ```

---

## Step 3：文案与图标

### 3.1 `ic_check`

**文件**：`app/src/main/res/drawable/ic_check.xml`（资源，没有包名）。检查项前的对勾。它显示在 20dp 的品牌色圆点里、绘制尺寸 14dp，描边按设计稿加粗到 2.4（缩小后视觉约等于设计稿 12px 图标的 3px 描边），圆头圆角；不是 24dp 导航图标，所以不套用 1.8 描边的规则。

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- 勾选：导入检查项（Quiet Paper） -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:pathData="M6,12.5l4,4L18,8"
        android:strokeWidth="2.4"
        android:strokeColor="@android:color/black"
        android:strokeLineCap="round"
        android:strokeLineJoin="round" />
</vector>
```

### 3.2 文案

**文件**：`app/src/main/res/values/strings.xml`（资源，没有包名）。

删除第 1 周的占位文案：

```xml
    <string name="import_dialog_placeholder_message">支持通过 RSS 链接或 OPML 文件导入播客，功能开发中。</string>
```

在周四的错误文案后面加：

```xml
    <!-- 导入对话框（第 3 周周五） -->
    <string name="action_cancel">取消</string>
    <string name="import_segment_xiaoyuzhou">小宇宙链接</string>
    <string name="import_segment_rss">RSS 地址</string>
    <string name="import_segment_opml">OPML 文件</string>
    <string name="import_segment_coming_soon">即将支持</string>
    <string name="import_rss_label">节目的 RSS 订阅地址</string>
    <string name="import_rss_placeholder">https://example.com/feed.xml</string>
    <string name="import_paste">粘贴</string>
    <string name="import_loading">正在获取订阅源…</string>
    <string name="import_error_title">没能获取订阅源</string>
    <string name="import_check_url">地址格式正确</string>
    <string name="import_check_fetched">成功获取订阅源</string>
    <string name="import_check_episodes">解析到 %1$d 集</string>
    <string name="import_card_author">主播 %1$s</string>
    <string name="import_card_author_category">主播 %1$s · %2$s</string>
    <string name="import_card_badge_valid">RSS 有效</string>
    <string name="import_card_badge_subscribed">已在订阅中</string>
    <string name="import_stat_episodes">可导入单集</string>
    <string name="import_stat_episodes_short">可导入</string>
    <string name="import_stat_updated">最近更新</string>
    <string name="import_stat_frequency">更新频率</string>
    <string name="import_frequency_daily">每天</string>
    <string name="import_frequency_weekly">每周</string>
    <string name="import_frequency_biweekly">双周</string>
    <string name="import_frequency_monthly">每月</string>
    <string name="import_frequency_irregular">不定期</string>
    <string name="import_action_preview">预览</string>
    <string name="import_action_loading">正在获取…</string>
    <string name="import_action_subscribe">订阅「%1$s」</string>
    <string name="import_action_subscribing">正在订阅…</string>
    <string name="import_action_retry">重试</string>
```

`import_check_episodes` 写成"解析到 %1$d 集"而不是更长的"找到 N 集可播放的单集"：试写时 Medium 对话框的检查项列只有 170dp，长句会折行。`import_stat_episodes_short` 给小号卡片用。

---

## Step 4：断点 → 形态

**文件**：`presentation/feature/importing/ImportLayout.kt`（包 `com.echopod.presentation.feature.importing`）。

```kotlin
package com.echopod.presentation.feature.importing

import com.echopod.core.adaptive.NavigationLayout

/**
 * 导入页的三种形态，由窗口宽度决定（和外壳导航一致）：
 *
 * | 形态 | 断点 | 设计稿 |
 * |---|---|---|
 * | [FullScreen] | Compact | 10-小宇宙导入-预览.png（Import.dc.html） |
 * | [Dialog] | Medium | 22-导入对话框-竖向.png（FoldImport.dc.html，宽 560） |
 * | [WideDialog] | Expanded | 23-导入对话框-横向.png（FoldImportLandscape.dc.html，宽 640） |
 */
enum class ImportLayout {
    FullScreen,
    Dialog,
    WideDialog,
}

fun importLayoutFor(navigationLayout: NavigationLayout): ImportLayout = when (navigationLayout) {
    NavigationLayout.BottomBar -> ImportLayout.FullScreen
    NavigationLayout.MediumRail -> ImportLayout.Dialog
    NavigationLayout.ExpandedRail -> ImportLayout.WideDialog
}
```

---

## Step 5：本页组件

**文件**：`presentation/feature/importing/ImportComponents.kt`（包 `com.echopod.presentation.feature.importing`）。

| 组件 | 说明 |
|---|---|
| `ImportSegmentedControl` | 三段；点击区 48dp（设计决定 5）；不可用段灰色、`enabled = false`，读屏念"即将支持" |
| `ImportUrlField` | 链接图标 + 输入框 + "粘贴"按钮（视觉高 40，`minimumInteractiveComponentSize` 补到 48dp 触控）；网址键盘、单行，键盘"前往"键触发预览 |
| `ImportLoadingRow` | 小号进度圈 + "正在获取订阅源…" |
| `ImportChecks` | 三条对勾：地址格式正确 / 成功获取订阅源 / 解析到 N 集 |
| `ImportPreviewCardView` | 封面（`PodcastCover` + `artworkUrl`）、名称、"主播 · 分类"、状态标签（RSS 有效 / 已在订阅中）、三格统计；`PreviewCardSize.Large` / `Small` 两套尺寸 |

所有颜色取 `EchoPodTheme.colors`；用到的 Material 组件（`CircularProgressIndicator`、`Icon`）显式传入 token 颜色。

```kotlin
package com.echopod.presentation.feature.importing

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echopod.R
import com.echopod.core.designsystem.component.PodcastCover
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.core.designsystem.theme.tabularNumbers
import com.echopod.domain.podcast.model.UpdateFrequency
import com.echopod.presentation.feature.common.relativeTimeText

/**
 * 三段分段控件（小宇宙链接 / RSS 地址 / OPML 文件）。
 *
 * 设计稿每段视觉高 40（Compact）/ 38（对话框），外框内边距 4。这里每段的**点击区**是整行 48dp 高，
 * 选中的白色胶囊在里面缩进 4dp 绘制，视觉一样，触控区满足 48dp。
 * 不可用的分段（第 7 周才做）显示为灰色，读屏念"即将支持"。
 */
@Composable
internal fun ImportSegmentedControl(
    selected: ImportSegment,
    onSelect: (ImportSegment) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    val comingSoon = stringResource(R.string.import_segment_coming_soon)
    Row(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(colors.container)
            .padding(horizontal = 2.dp)
            .selectableGroup(),
    ) {
        ImportSegment.entries.forEach { segment ->
            val isSelected = segment == selected
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .selectable(
                        selected = isSelected,
                        enabled = segment.isAvailable,
                        role = Role.Tab,
                        onClick = { onSelect(segment) },
                    )
                    .then(if (segment.isAvailable) Modifier else Modifier.semantics { stateDescription = comingSoon })
                    .padding(horizontal = 2.dp, vertical = 4.dp)
                    .then(
                        if (isSelected) {
                            Modifier
                                .shadow(1.dp, RoundedCornerShape(20.dp), ambientColor = colors.shadow, spotColor = colors.shadow)
                                .background(colors.card, RoundedCornerShape(20.dp))
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(segment.labelRes),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = when {
                        isSelected -> colors.textPrimary
                        segment.isAvailable -> colors.textSecondary
                        else -> colors.textSecondary.copy(alpha = DisabledAlpha)
                    },
                )
            }
        }
    }
}

private val ImportSegment.labelRes: Int
    get() = when (this) {
        ImportSegment.XiaoyuzhouLink -> R.string.import_segment_xiaoyuzhou
        ImportSegment.RssUrl -> R.string.import_segment_rss
        ImportSegment.OpmlFile -> R.string.import_segment_opml
    }

/**
 * 地址输入框：标签 + 白底描边输入框（链接图标、输入、"粘贴"按钮）。
 *
 * 键盘的"前往"键触发预览。"粘贴"按钮视觉高 40，`minimumInteractiveComponentSize` 把触控区补到 48。
 */
@Composable
internal fun ImportUrlField(
    value: String,
    onValueChange: (String) -> Unit,
    onGo: () -> Unit,
    onPasteClick: () -> Unit,
    fieldHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    val label = stringResource(R.string.import_rss_label)
    val textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, color = colors.textPrimary)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textBody,
        )
        Row(
            Modifier
                .fillMaxWidth()
                .height(fieldHeight)
                .clip(RoundedCornerShape(16.dp))
                .background(colors.card)
                .border(1.5.dp, colors.outline, RoundedCornerShape(16.dp))
                .padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_link),
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp),
            )
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = label },
                singleLine = true,
                textStyle = textStyle,
                cursorBrush = SolidColor(colors.brand),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onGo() }),
                decorationBox = { inner ->
                    if (value.isEmpty()) {
                        Text(
                            text = stringResource(R.string.import_rss_placeholder),
                            style = textStyle,
                            color = colors.textSecondary,
                            maxLines = 1,
                        )
                    }
                    inner()
                },
            )
            Box(
                Modifier
                    .minimumInteractiveComponentSize()
                    .height(fieldHeight - 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.container)
                    .selectable(selected = false, role = Role.Button, onClick = onPasteClick)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.import_paste),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                )
            }
        }
    }
}

/** 加载中：小号转圈 + "正在获取订阅源…"。 */
@Composable
internal fun ImportLoadingRow(modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            color = colors.brand,
            trackColor = colors.container,
            strokeWidth = 2.dp,
        )
        Text(stringResource(R.string.import_loading), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
    }
}

/** 预览成功后的三条检查项（设计稿：雾青圆点 + 白色勾）。 */
@Composable
internal fun ImportChecks(episodeCount: Int, gap: Dp, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        CheckRow(stringResource(R.string.import_check_url))
        CheckRow(stringResource(R.string.import_check_fetched))
        CheckRow(stringResource(R.string.import_check_episodes, episodeCount))
    }
}

@Composable
private fun CheckRow(text: String) {
    val colors = EchoPodTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier
                .size(20.dp)
                .background(colors.brand, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = colors.onBrand,
                modifier = Modifier.size(14.dp),
            )
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
    }
}

/** 预览卡片两种尺寸：Compact 页面用大号，对话框用小号（数值来自 Import.dc.html / FoldImport.dc.html）。 */
internal enum class PreviewCardSize(
    val cover: Dp,
    val padding: Dp,
    val gap: Dp,
    val titleSize: Int,
    val subtitleSize: Int,
    val statValueSize: Int,
    val statLabelSize: Int,
    val badgeHeight: Dp,
) {
    Large(cover = 72.dp, padding = 16.dp, gap = 14.dp, titleSize = 17, subtitleSize = 13, statValueSize = 17, statLabelSize = 12, badgeHeight = 24.dp),
    Small(cover = 64.dp, padding = 14.dp, gap = 12.dp, titleSize = 16, subtitleSize = 12, statValueSize = 15, statLabelSize = 11, badgeHeight = 22.dp),
}

/** 预览卡片：封面、名称、"主播 · 分类"、状态标签、三格统计（可导入 / 最近更新 / 更新频率）。 */
@Composable
internal fun ImportPreviewCardView(card: ImportPreviewCard, size: PreviewCardSize, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(colors.card)
            .padding(size.padding),
        verticalArrangement = Arrangement.spacedBy(size.gap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(size.gap)) {
            PodcastCover(title = card.title, artworkUrl = card.artworkUrl, modifier = Modifier.size(size.cover))
            Column(Modifier.weight(1f)) {
                Text(
                    text = card.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = size.titleSize.sp, fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = when {
                    card.author.isEmpty() -> card.category.orEmpty()
                    card.category == null -> stringResource(R.string.import_card_author, card.author)
                    else -> stringResource(R.string.import_card_author_category, card.author, card.category)
                }
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = size.subtitleSize.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                PreviewBadge(card.isAlreadySubscribed, size.badgeHeight, Modifier.padding(top = 6.dp))
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.background)
                .padding(vertical = if (size == PreviewCardSize.Large) 10.dp else 8.dp),
        ) {
            val episodesLabel = if (size == PreviewCardSize.Large) R.string.import_stat_episodes else R.string.import_stat_episodes_short
            Stat(card.episodeCount.toString(), stringResource(episodesLabel), size, Modifier.weight(1f))
            Stat(relativeTimeText(card.lastUpdated), stringResource(R.string.import_stat_updated), size, Modifier.weight(1f))
            Stat(stringResource(card.updateFrequency.labelRes), stringResource(R.string.import_stat_frequency), size, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PreviewBadge(isAlreadySubscribed: Boolean, height: Dp, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    val (background, content) = if (isAlreadySubscribed) {
        colors.container to colors.textBody
    } else {
        colors.brandContainer to colors.onBrandContainer
    }
    Box(
        modifier
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(background)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(if (isAlreadySubscribed) R.string.import_card_badge_subscribed else R.string.import_card_badge_valid),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            color = content,
        )
    }
}

@Composable
private fun Stat(value: String, label: String, size: PreviewCardSize, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = size.statValueSize.sp, fontWeight = FontWeight.Bold).tabularNumbers(),
            color = colors.textPrimary,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = size.statLabelSize.sp),
            color = colors.textSecondary,
            maxLines = 1,
        )
    }
}

private val UpdateFrequency.labelRes: Int
    get() = when (this) {
        UpdateFrequency.Daily -> R.string.import_frequency_daily
        UpdateFrequency.Weekly -> R.string.import_frequency_weekly
        UpdateFrequency.Biweekly -> R.string.import_frequency_biweekly
        UpdateFrequency.Monthly -> R.string.import_frequency_monthly
        UpdateFrequency.Irregular -> R.string.import_frequency_irregular
    }

private const val DisabledAlpha = 0.5f
```

---

## Step 6：页面与入口

### 6.1 `ImportScreen`（无状态）

**文件**：`presentation/feature/importing/ImportScreen.kt`（包 `com.echopod.presentation.feature.importing`）。

- **全屏**：顶部"× 导入播客"，内容可滚动，主按钮贴底（高 52）。
- **对话框**：标题 + 右上角 ×；底部"取消"（文字按钮）+ 主按钮，右对齐。Medium 的检查项和卡片在输入框下方左右排列；Expanded 的卡片在输入框右侧。
- 关闭按钮用 `Modifier.offset` 抵消 48dp 触控区多出的边距，让图标和内容边缘对齐（设计稿 `margin: 0 -12px` / `-8px`）。
- 文件末尾有 4 个 `@Preview`（Compact 浅色 / 深色、Medium 预览、Expanded 错误）。

```kotlin
package com.echopod.presentation.feature.importing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echopod.R
import com.echopod.core.common.message.UiMessage
import com.echopod.core.common.time.RelativeTime
import com.echopod.core.designsystem.component.ButtonVariant
import com.echopod.core.designsystem.component.EchoPodButton
import com.echopod.core.designsystem.component.InlineBanner
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.domain.podcast.model.UpdateFrequency

/**
 * 导入页（无状态）。按 [layout] 画成 Compact 全屏页或 Medium / Expanded 居中对话框的内容。
 *
 * 本周只有"RSS 地址"分段可用；设计稿里的"批量导入"提示条属于第 7 周，不画。
 *
 * @param onPasteClick 读剪贴板由 Route 做（需要 Clipboard），这里只通知点击。
 */
@Composable
fun ImportScreen(
    state: ImportUiState,
    layout: ImportLayout,
    onEvent: (ImportEvent) -> Unit,
    onPasteClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (layout) {
        ImportLayout.FullScreen -> ImportFullScreen(state, onEvent, onPasteClick, onDismiss, modifier)
        ImportLayout.Dialog, ImportLayout.WideDialog ->
            ImportDialogContent(state, wide = layout == ImportLayout.WideDialog, onEvent, onPasteClick, onDismiss, modifier)
    }
}

/** Compact：全屏页面，内容可滚动，订阅按钮贴底（随键盘上移）。 */
@Composable
private fun ImportFullScreen(
    state: ImportUiState,
    onEvent: (ImportEvent) -> Unit,
    onPasteClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    Column(
        modifier
            .fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 关闭按钮在标题左侧；48dp 按钮左移 12dp，让图标和下方内容左对齐（设计稿 margin: 0 -12px）
            Row(Modifier.offset(x = (-12).dp), verticalAlignment = Alignment.CenterVertically) {
                CloseButton(onDismiss)
                Text(
                    text = stringResource(R.string.action_import_podcast),
                    style = MaterialTheme.typography.headlineSmall.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                )
            }
            ImportSegmentedControl(state.segment, onSelect = { onEvent(ImportEvent.SegmentSelected(it)) })
            ImportUrlField(
                value = state.input,
                onValueChange = { onEvent(ImportEvent.InputChanged(it)) },
                onGo = { onEvent(ImportEvent.PreviewRequested) },
                onPasteClick = onPasteClick,
                fieldHeight = 56.dp,
            )
            when (val phase = state.phase) {
                ImportPhase.Loading -> ImportLoadingRow(Modifier.padding(horizontal = 4.dp))
                is ImportPhase.Error -> ErrorBanner(phase.message)
                is ImportPhase.Preview -> {
                    ImportChecks(phase.card.episodeCount, gap = 8.dp, modifier = Modifier.padding(horizontal = 4.dp))
                    ImportPreviewCardView(phase.card, PreviewCardSize.Large, Modifier.fillMaxWidth())
                }
                ImportPhase.Idle, ImportPhase.Subscribed -> Unit
            }
        }
        PrimaryActionButton(
            state = state,
            onEvent = onEvent,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp)
                .height(52.dp),
        )
    }
}

/**
 * Medium / Expanded：居中对话框（圆角 28、内边距 24、元素间距 16）。
 *
 * - Medium（宽 560）：输入框整行；下面左侧检查项（170dp），右侧预览卡片。
 * - Expanded（宽 640）：左侧输入框 + 检查项，右侧预览卡片（250dp）。
 */
@Composable
private fun ImportDialogContent(
    state: ImportUiState,
    wide: Boolean,
    onEvent: (ImportEvent) -> Unit,
    onPasteClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    val preview = state.phase as? ImportPhase.Preview
    Column(
        modifier
            .widthIn(max = if (wide) 640.dp else 560.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.action_import_podcast),
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            // 设计稿 margin-right: -8px：图标和内容右边缘对齐
            CloseButton(onDismiss, Modifier.offset(x = 8.dp))
        }
        ImportSegmentedControl(state.segment, onSelect = { onEvent(ImportEvent.SegmentSelected(it)) })

        val field = @Composable { m: Modifier ->
            ImportUrlField(
                value = state.input,
                onValueChange = { onEvent(ImportEvent.InputChanged(it)) },
                onGo = { onEvent(ImportEvent.PreviewRequested) },
                onPasteClick = onPasteClick,
                fieldHeight = 52.dp,
                modifier = m,
            )
        }
        if (wide) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    field(Modifier)
                    if (preview != null) ImportChecks(preview.card.episodeCount, gap = 12.dp)
                    if (state.phase == ImportPhase.Loading) ImportLoadingRow()
                }
                if (preview != null) {
                    ImportPreviewCardView(preview.card, PreviewCardSize.Small, Modifier.width(250.dp))
                }
            }
        } else {
            field(Modifier)
            if (preview != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    ImportChecks(preview.card.episodeCount, gap = 12.dp, modifier = Modifier.width(170.dp).padding(top = 4.dp))
                    ImportPreviewCardView(preview.card, PreviewCardSize.Small, Modifier.weight(1f))
                }
            }
            if (state.phase == ImportPhase.Loading) ImportLoadingRow()
        }
        (state.phase as? ImportPhase.Error)?.let { ErrorBanner(it.message) }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            EchoPodButton(
                text = stringResource(R.string.action_cancel),
                onClick = onDismiss,
                variant = ButtonVariant.Text,
            )
            PrimaryActionButton(state, onEvent)
        }
    }
}

/**
 * 主按钮随阶段变化：预览 → 正在获取… → 订阅「名称」/ 已在订阅中 → 正在订阅…；出错时为"重试"。
 */
@Composable
private fun PrimaryActionButton(state: ImportUiState, onEvent: (ImportEvent) -> Unit, modifier: Modifier = Modifier) {
    val (text, event) = when (val phase = state.phase) {
        ImportPhase.Idle -> stringResource(R.string.import_action_preview) to
            ImportEvent.PreviewRequested.takeIf { state.canPreview }
        ImportPhase.Loading -> stringResource(R.string.import_action_loading) to null
        is ImportPhase.Preview -> when {
            phase.card.isAlreadySubscribed -> stringResource(R.string.import_card_badge_subscribed) to null
            phase.isSubscribing -> stringResource(R.string.import_action_subscribing) to null
            else -> stringResource(R.string.import_action_subscribe, phase.card.title) to ImportEvent.Subscribe
        }
        is ImportPhase.Error -> stringResource(R.string.import_action_retry) to ImportEvent.Retry
        ImportPhase.Subscribed -> stringResource(R.string.action_subscribed) to null
    }
    EchoPodButton(
        text = text,
        onClick = { event?.let(onEvent) },
        enabled = event != null,
        modifier = modifier,
    )
}

@Composable
private fun ErrorBanner(message: UiMessage) {
    InlineBanner(
        title = stringResource(R.string.import_error_title),
        message = stringResource(message.textRes, *message.formatArgs.toTypedArray()),
    )
}

@Composable
private fun CloseButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(
            painter = painterResource(R.drawable.ic_close),
            contentDescription = stringResource(R.string.action_close),
            tint = EchoPodTheme.colors.textPrimary,
        )
    }
}

// ---- 预览 ----

internal val SamplePreviewCard = ImportPreviewCard(
    title = "城市漫游者",
    author = "阿岚",
    category = "文化",
    artworkUrl = null,
    episodeCount = 58,
    lastUpdated = RelativeTime.Yesterday,
    updateFrequency = UpdateFrequency.Biweekly,
    isAlreadySubscribed = false,
)

private val SampleState = ImportUiState(
    input = "https://citywalker.example.com/feed.xml",
    phase = ImportPhase.Preview(SamplePreviewCard),
)

@Preview(name = "Import · Compact", widthDp = 390, heightDp = 844)
@Composable
private fun ImportCompactPreview() {
    EchoPodTheme(darkTheme = false) { ImportScreen(SampleState, ImportLayout.FullScreen, {}, {}, {}) }
}

@Preview(name = "Import · Compact · Dark", widthDp = 390, heightDp = 844)
@Composable
private fun ImportCompactDarkPreview() {
    EchoPodTheme(darkTheme = true) { ImportScreen(SampleState, ImportLayout.FullScreen, {}, {}, {}) }
}

@Preview(name = "Import · Medium dialog", widthDp = 704, heightDp = 840)
@Composable
private fun ImportDialogPreview() {
    EchoPodTheme(darkTheme = false) { ImportScreen(SampleState, ImportLayout.Dialog, {}, {}, {}, Modifier.padding(72.dp)) }
}

@Preview(name = "Import · Expanded dialog · Error", widthDp = 840, heightDp = 704)
@Composable
private fun ImportWideDialogErrorPreview() {
    val state = SampleState.copy(phase = ImportPhase.Error(UiMessage(R.string.import_error_not_a_feed)))
    EchoPodTheme(darkTheme = false) { ImportScreen(state, ImportLayout.WideDialog, {}, {}, {}, Modifier.padding(68.dp)) }
}
```

### 6.2 `ImportRoute`（有状态）

**文件**：`presentation/feature/importing/ImportRoute.kt`（包 `com.echopod.presentation.feature.importing`）。

```kotlin
package com.echopod.presentation.feature.importing

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.designsystem.theme.EchoPodTheme
import kotlinx.coroutines.launch

/**
 * 导入对话框入口（有状态）：取 [ImportViewModel]、读剪贴板、按断点选择形态，放进一个 [Dialog]。
 *
 * - Compact：全屏（`usePlatformDefaultWidth = false`、`decorFitsSystemWindows = false`，自己处理 insets）；
 * - Medium / Expanded：居中对话框，四周留 24dp。
 *
 * 订阅完成（[ImportPhase.Subscribed]）或用户关闭时，先清空 ViewModel 状态再通知外壳关闭。
 *
 * @param viewModel 作用域是 Activity（对话框在 NavHost 外）。UI 测试传入手动构造的实例。
 */
@Composable
fun ImportRoute(
    navigationLayout: NavigationLayout,
    onDismiss: () -> Unit,
    viewModel: ImportViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val layout = importLayoutFor(navigationLayout)
    val dismiss = {
        viewModel.onEvent(ImportEvent.Dismissed)
        onDismiss()
    }

    LaunchedEffect(state.phase) {
        if (state.phase == ImportPhase.Subscribed) dismiss()
    }

    Dialog(
        onDismissRequest = dismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = layout != ImportLayout.FullScreen,
        ),
    ) {
        if (layout == ImportLayout.FullScreen) DialogSystemBarsAppearance()
        ImportScreen(
            state = state,
            layout = layout,
            onEvent = viewModel::onEvent,
            onPasteClick = {
                scope.launch {
                    val text = clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text
                    if (!text.isNullOrBlank()) viewModel.onEvent(ImportEvent.Pasted(text.toString()))
                }
            },
            onDismiss = dismiss,
            modifier = if (layout == ImportLayout.FullScreen) Modifier.fillMaxSize() else Modifier.padding(24.dp),
        )
    }
}

/**
 * 全屏对话框有自己的窗口，不继承 Activity 的系统栏外观：浅色主题下要手动把状态栏、导航栏图标设为深色，
 * 否则白色图标落在浅色背景上看不清。
 */
@Composable
private fun DialogSystemBarsAppearance() {
    val view = LocalView.current
    val window = (view.parent as? DialogWindowProvider)?.window ?: return
    val isDark = EchoPodTheme.colors.isDark
    SideEffect {
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }
    }
}
```

---

## Step 7：接入外壳与测试

### 7.1 `EchoPodApp`

**文件**：`presentation/shell/EchoPodApp.kt`（包 `com.echopod.presentation.shell`）。

1. 参数加 `importViewModel`（和第 2 周的 `homeViewModel` 同样的写法：UI 测试传手动构造的实例），KDoc 加一行：

   ```kotlin
    * [importViewModel] 只在导入对话框打开时调用，作用域是 Activity。
    */
   @Composable
   fun EchoPodApp(
       appState: EchoPodAppState = rememberEchoPodAppState(),
       viewModel: MainShellViewModel = hiltViewModel(),
       homeViewModel: @Composable () -> HomeViewModel = { hiltViewModel() },
       importViewModel: @Composable () -> ImportViewModel = { hiltViewModel() },
   ) {
   ```

2. 把占位对话框换成 `ImportRoute`：

   ```kotlin
       if (uiState.isImportSheetVisible) {
           ImportRoute(
               navigationLayout = appState.navigationLayout,
               onDismiss = { viewModel.onEvent(MainShellEvent.ImportDismissed) },
               viewModel = importViewModel(),
           )
       }
   ```

3. import：

   ```kotlin
   import com.echopod.presentation.feature.importing.ImportRoute
   import com.echopod.presentation.feature.importing.ImportViewModel
   ```

4. 删除 `presentation/shell/ImportPlaceholderDialog.kt`。

### 7.2 `ImportScreenTest`（设备，6 个）

**文件**：`app/src/androidTest/java/com/echopod/presentation/feature/importing/ImportScreenTest.kt`（包 `com.echopod.presentation.feature.importing`）。

直接给 `ImportScreen` 传状态，覆盖三种形态各一个关键场景，外加"已订阅按钮不可点""只有 RSS 段可选""触控高度"。

```kotlin
package com.echopod.presentation.feature.importing

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.echopod.R
import com.echopod.core.common.message.UiMessage
import com.echopod.core.common.time.RelativeTime
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.domain.podcast.model.UpdateFrequency
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImportScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private fun str(id: Int, vararg args: Any) =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)

    private val card = ImportPreviewCard(
        title = "城市漫游者",
        author = "阿岚",
        category = "文化",
        artworkUrl = null,
        episodeCount = 58,
        lastUpdated = RelativeTime.Yesterday,
        updateFrequency = UpdateFrequency.Biweekly,
        isAlreadySubscribed = false,
    )

    private val events = mutableListOf<ImportEvent>()

    private fun setScreen(state: ImportUiState, layout: ImportLayout) {
        rule.setContent {
            EchoPodTheme {
                ImportScreen(state, layout, onEvent = { events += it }, onPasteClick = {}, onDismiss = {})
            }
        }
    }

    @Test
    fun compact_preview_showsCardStatsAndSubscribe() {
        setScreen(ImportUiState(input = "https://example.com/feed.xml", phase = ImportPhase.Preview(card)), ImportLayout.FullScreen)

        rule.onNodeWithText(str(R.string.import_card_author_category, "阿岚", "文化")).assertIsDisplayed()
        rule.onNodeWithText("58").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.import_stat_episodes)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.time_yesterday)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.import_frequency_biweekly)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.import_check_episodes, 58)).assertIsDisplayed()

        rule.onNodeWithText(str(R.string.import_action_subscribe, "城市漫游者")).performClick()
        assertEquals(listOf<ImportEvent>(ImportEvent.Subscribe), events)
    }

    @Test
    fun dialog_error_showsMessageAndRetry() {
        val error = ImportPhase.Error(UiMessage(R.string.import_error_http, listOf(404)))
        setScreen(ImportUiState(input = "https://example.com/feed.xml", phase = error), ImportLayout.Dialog)

        rule.onNodeWithText(str(R.string.import_error_http, 404)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.import_action_retry)).performClick()

        assertEquals(listOf<ImportEvent>(ImportEvent.Retry), events)
    }

    @Test
    fun wideDialog_preview_cardBesideInput() {
        setScreen(ImportUiState(input = "https://example.com/feed.xml", phase = ImportPhase.Preview(card)), ImportLayout.WideDialog)

        val field = rule.onNodeWithContentDescription(str(R.string.import_rss_label)).getBoundsInRoot()
        val cardTitle = rule.onNodeWithText("城市漫游者").getBoundsInRoot()
        // 横向对话框：预览卡片在输入框右侧，不在下方
        assertTrue("卡片应在输入框右侧", cardTitle.left > field.right)
        rule.onNodeWithText(str(R.string.import_stat_episodes_short)).assertIsDisplayed()
    }

    @Test
    fun alreadySubscribed_primaryButtonDisabled() {
        val subscribed = card.copy(isAlreadySubscribed = true)
        setScreen(ImportUiState(input = "x", phase = ImportPhase.Preview(subscribed)), ImportLayout.Dialog)

        // 标签和按钮都显示"已在订阅中"；按钮不可点
        rule.onNode(hasText(str(R.string.import_card_badge_subscribed)) and hasClickAction()).assertIsNotEnabled()
    }

    @Test
    fun segments_onlyRssSelectable() {
        setScreen(ImportUiState(), ImportLayout.FullScreen)

        rule.onNodeWithText(str(R.string.import_segment_rss)).assertIsSelected()
        rule.onNodeWithText(str(R.string.import_segment_xiaoyuzhou)).assertIsNotSelected().assertIsNotEnabled()
        rule.onNodeWithText(str(R.string.import_segment_opml)).assertIsNotEnabled()
    }

    @Test
    fun touchTargets_atLeast48dp() {
        setScreen(ImportUiState(input = "https://example.com/feed.xml"), ImportLayout.FullScreen)

        rule.onNodeWithContentDescription(str(R.string.action_close)).assertTouchHeightIsEqualTo(48.dp)
        rule.onNodeWithText(str(R.string.import_paste)).assertTouchHeightIsEqualTo(48.dp)
        rule.onNodeWithText(str(R.string.import_segment_rss)).assertTouchHeightIsEqualTo(48.dp)
        rule.onNodeWithText(str(R.string.import_action_preview)).assertTouchHeightIsEqualTo(52.dp)
    }
}
```

### 7.3 `EchoPodAppTest`

**文件**：`app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt`（包 `com.echopod.presentation.shell`）。

1. 加一个手动组装的导入 ViewModel（放在 `createHomeViewModel` 后面）：

   ```kotlin
       /** 导入 ViewModel：Fake 仓库，同样不经过 Hilt。 */
       private fun createImportViewModel(): ImportViewModel {
           val repository = FakePodcastRepository()
           return ImportViewModel(
               savedStateHandle = SavedStateHandle(),
               previewFeed = PreviewFeedUseCase(repository),
               subscribe = SubscribeUseCase(repository),
               clock = Clock.systemDefaultZone(),
           )
       }
   ```

2. `setApp` 里传给 `EchoPodApp`：

   ```kotlin
                   homeViewModel = { viewModel { createHomeViewModel() } },
                   importViewModel = { viewModel { createImportViewModel() } },
   ```

3. `importButton_opensAndClosesDialog` 改为检查"RSS 地址"分段；关闭按钮现在是图标，按内容描述查找：

   ```kotlin
       @Test
       fun importButton_opensAndClosesDialog() {
           setApp()
           val rssSegment = str(R.string.import_segment_rss)

           rule.onNodeWithText(str(R.string.action_import)).performClick()
           rule.onNodeWithText(rssSegment).assertIsDisplayed()

           rule.onNodeWithContentDescription(str(R.string.action_close)).performClick()
           rule.onNodeWithText(rssSegment).assertDoesNotExist()
       }
   ```

4. import：

   ```kotlin
   import com.echopod.domain.podcast.usecase.PreviewFeedUseCase
   import com.echopod.domain.podcast.usecase.SubscribeUseCase
   import com.echopod.presentation.feature.importing.ImportViewModel
   ```

   （`SavedStateHandle`、`Clock`、`onNodeWithContentDescription` 如果文件里还没有，一并 import。）

---

## Step 8：验证与 M2 验收

### 8.1 自动化

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
./gradlew :app:lintDebug
grep -rn "MaterialTheme.colorScheme\|Color(0x" app/src/main/java --include=*.kt | grep -v "theme/Color.kt"
```

预期：

- 单测 **93** 个通过；
- 设备测试 **70** 个通过（含周三后补的 `DebugSeederTest` 3 个；少第 2 周那 1 个时是 69）；
- lint 0 个错误；
- 颜色 `grep` 只剩已有的注释行，没有新增的硬编码颜色。

### 8.2 M2 人工验收

```sh
./gradlew :app:installDebug
```

用任意一个你常听的、公开的播客 RSS 地址（试写时用的是一个海外新闻机构的经济类节目，355 集）。

| # | 操作 | 预期 |
|---|---|---|
| 1 | Expanded（展开态横向）点导航栏顶部 `+` | 640dp 对话框；"RSS 地址"分段选中，另两段灰色不可点；主按钮"预览"不可点 |
| 2 | 复制 RSS 地址，点"粘贴" | 自动填入并开始预览；按钮"正在获取…"；随后出现三条对勾、右侧预览卡片（真实封面淡入）、"可导入单集 / 最近更新 / 更新频率" |
| 3 | 点"订阅「节目名」" | 按钮"正在订阅…"，随后对话框关闭；首页"我的订阅"和"最新更新"出现该节目（首页封面仍是首字占位，第 4 周接入） |
| 4 | `adb shell am force-stop com.echopod` 后重开 | 订阅还在 |
| 5 | 再次导入同一地址 | 标签和按钮都显示"已在订阅中"，按钮不可点 |
| 6 | 输入一个网站首页（不是 RSS），点"预览" | "没能获取订阅源 / 这个地址不是 RSS 订阅源…"，主按钮变"重试" |
| 7 | 折叠到 Compact（或 `adb shell wm size 1080x2424`） | 变成全屏页，输入和预览保留；状态栏图标在浅色主题下是深色 |
| 8 | 预览状态下切换深色模式（Activity 重建） | 预览保留，颜色正确 |
| 9 | Medium（展开态竖向）打开 | 560dp 对话框，检查项在左、卡片在右，"解析到 N 集"不折行 |

截图（试写环境；含第三方节目封面的预览截图不放进仓库）：

![周五：Expanded 空状态](../assets/week-03-import-friday-expanded-idle.png)

![周五：Expanded 深色，非 RSS 地址](../assets/week-03-import-friday-expanded-dark-error.png)

![周五：订阅后首页](../assets/week-03-import-friday-home-subscribed.png)

试写过程中发现并已在本文代码里修正的问题：

| 问题 | 修正 |
|---|---|
| Compact 全屏对话框在浅色主题下状态栏图标是白色 | `DialogSystemBarsAppearance`（设计决定 4） |
| 错误文案里的 `"RSS"` 显示成 `RSS`，引号被吃掉 | 周四文案改用中文引号 `“ ”` |
| Medium 检查项"找到 N 集可播放的单集"折行 | 改为"解析到 N 集" |

验收完成后恢复模拟器：

```sh
adb shell wm size reset
adb shell wm density reset
adb shell cmd uimode night no
```

---

## 提交顺序一览

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `feat(designsystem): load podcast artwork with coil` | `libs.versions.toml`、`app/build.gradle.kts`、`EchoPodApplication.kt`、`PodcastCover.kt` | 编译通过；首页外观不变 |
| 2 | `feat(import): adaptive import dialog for rss feeds` | `importing/` 下 4 个新文件、`ic_check.xml`、`strings.xml`、`ImportScreenTest.kt` | `ImportScreenTest` 6 个通过；Compose 预览正常 |
| 3 | `feat(shell): open import dialog from shell, remove placeholder` | `EchoPodApp.kt`、删除 `ImportPlaceholderDialog.kt`、`EchoPodAppTest.kt` | 设备测试 70；M2 验收 |
| 4 | `docs: record week 3 friday acceptance` | 本文档、`week-03-plan.md`、`docs/assets/` 截图 | — |

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| 大型 feed（上千集）预览要等好几秒 | 有"正在获取…"状态，可以随时关闭或改输入（会取消请求）；第 4 周刷新时再看是否需要限制写入的单集数量 |
| 有的封面图很大（3000×3000） | Coil 按显示尺寸解码，内存只占 64–72dp 大小；磁盘缓存由 Coil 管理 |
| 键盘遮挡 Compact 底部按钮 | `safeDrawing` 包含 IME；试写时键盘弹出后按钮在键盘上方 |
| `Dialog` 在折叠 / 展开时重建 | 状态全在 ViewModel；`Dialog` 只是容器，重建后内容一致（验收第 7 步） |
| 截图里出现第三方节目的封面和名称 | 仓库只放不含第三方封面的截图；节目名、单集名只出现在"订阅后首页"一张里，属于公开的 feed 元数据 |

---

## 下一步（本文档之外）

第 4 周（12/21 – 12/25）：周一手动刷新订阅（`RefreshSubscriptionsUseCase`，首页下拉刷新）；周二节目详情页，同时首页封面传入 `artworkUrl`；周三、周四订阅页三种断点；周五播放服务开工。详见 [development-schedule.md](../development-schedule.md) 第 4 周。
