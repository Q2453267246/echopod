# EchoPod 编码步骤：第 5 周周三 · 全屏播放器 —— 外壳级覆盖层、下拉跟手收起、拖动进度、快退快进与上一集 / 下一集

> 架构：Clean Architecture + MVVM ｜ 新增：`presentation/feature/player/` 包、`PlayingContext`（正在播的单集详情和前后一期）
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 5 周周三 · 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 4 第 6 项、§3.2（全屏播放器是外壳级覆盖层）· 整体计划 [week-05-plan.md](week-05-plan.md)
>
> 前置文档：[week-05-playback-tuesday.md](week-05-playback-tuesday.md)
>
> **对照设计稿**：[08-全屏播放器.png](../../EchoPod-设计稿/PNG/01-手机/08-全屏播放器.png)，尺寸以 `Player.dc.html` 为准。
>
> **原版试写记录（不含后补手势）**：2026-12-17 在临时 worktree 里接着周二的代码按本文完整试写了一遍，你的工作区没有改动。周三结束时的代码单独编译、跑过测试。
> - `assembleDebug` 通过。
> - `testDebugUnitTest` 共 **140** 个通过（周二 137 + 原版 3）。
> - 设备测试 **111** 个（周二 107 + 原版 4）。试写时 `FullPlayerTest` 第一次跑有 1 个失败（进度条的触控区只有 16dp，见设计决定 9），`EchoPodAppTest` 新测试第一次也失败（迷你播放器标题和"继续收听"卡片重名，见设计决定 12），改完后这两个类 16 个全部通过。
>
> **补充手势后的验证**：当前工作区 Debug 构建通过，JVM 150 个通过。Android 12 模拟器上定向运行 `EchoPodAppTest` 和 `FullPlayerTest`，19 个全部通过。此轮未重跑全量设备测试，手动检查项见 §5.2。

---

## 0. 现状与目标

**已完成（周一、周二）：** 真实播放、进度记忆、冷启动恢复。点迷你播放器没有反应（`onClick` 还是 `TODO(全屏播放器)`）。

**本日要做：**

1. domain：拖动进度 `seekTo`；正在播的单集详情和前后一期 `PlayingContext`（Step 1）。
2. 全屏播放器的界面：进度条、五个控制按钮、整页（Step 2）。
3. 外壳：点迷你播放器从底部滑出全屏播放器，支持下拉跟手收起、收起按钮和系统返回（Step 3）。
4. 测试：JVM 3 个、设备 7 个（Step 4，含进度条拖动 1 个和下拉手势 2 个）。

**不做：** 倍速、定时、Medium / Expanded 两种大屏排版（周四）；收藏、下载、队列、简介入口、"接下来"条（第 6 周起，计划 §1.3）；封面取色背景（阶段 15）。今天在折叠屏展开状态下打开的也是 Compact 排版（内容居中，最大宽度由封面 288dp 限制），周四再换。

**完成标准：**

1. 点迷你播放器（三种断点都行），全屏播放器从底部 300ms 滑上来，盖住导航栏；收起按钮、系统返回都能收起，收起后页面和滚动位置不变。
2. 拖动进度条松手后跳到该位置；拖动过程中时间跟着手指，不会被每秒的位置更新拉回去。
3. 快退 15、快进 30、播放 / 暂停、上一集 / 下一集都能用；已经是最早 / 最新一期时对应按钮不可点。
4. 打开播放器时旋转、折叠 / 展开，播放器还开着，播放不中断。
5. 播放器内容到顶后继续下拉，整页跟手移动。慢速短拉回弹，长拉或快速下甩收起，播放不中断。
6. 四个 Gradle 检查全部通过。

### 设计决定

| # | 决定 | 原因 |
|---|---|---|
| 1 | **外壳级覆盖层**，不是 NavHost 里的一个目的地：`EchoPodApp` 外面包一层 `Box`，最上层放 `AnimatedVisibility`（用 `transition.animateFloat` 驱动整页位移，300ms） | 路线图 §3.2；Quiet Paper 动效：页面 / 底部面板 300ms。不进返回栈，打开 / 收起不影响下面页面的状态和滚动位置 |
| 2 | 打开状态存 `MainShellViewModel` 的 `SavedStateHandle`（键 `player_expanded`）；没有在播时即使为 true 也不显示 | AGENTS.md §4：旋转、折叠展开不能丢状态；进程被杀后恢复的单集还在，播放器跟着恢复也合理 |
| 3 | 系统返回由外壳的 `BackHandler(enabled = 显示中)` 收起；左上角收起按钮和下拉达到收起条件时都发 `PlayerEvent.Close` | 和底部面板一样的返回习惯；不显示时不拦截返回键 |
| 4 | **背景用 `container` 令牌**，播放键用 `inkButton` / `onInkButton`，不是设计稿的深蓝渐变和白色按钮 | 路线图阶段 4 第 6 项："背景色先用 `container` 系列令牌，动态封面取色在阶段 15 做"。深蓝是设计稿用《夜航电台》封面取的色 |
| 5 | 顶部第二行显示**节目名**，不是"来自 播放队列"；右上"更多"不画 | 播放队列第 6 周才有；"更多"菜单里的功能（分享、标记已播放、查看节目）都还没有 |
| 6 | 收藏、下载、队列、简介、"接下来"**都不画** | 计划 §1.3 决定：不画点了没反应的按钮。倍速、定时周四加 |
| 7 | **上一集 / 下一集按同一节目的发布时间**：上一集 = 早一期，下一集 = 晚一期；第 6 周有了队列后改为按队列 | 设计稿的上一集 / 下一集指队列；在那之前，追更时"从旧往新听"最自然 |
| 8 | `ObservePlayingContextUseCase` 只在**换集**时重新查（`nowPlaying` 先映射成 `(podcastId, episodeId)` 再去重），查到的单集去掉进度再去重 | 位置每秒都变，不能每秒查一次库；播放中每 10 秒写一次进度会让单集列表重新发射，去掉进度后内容相同就不重组 |
| 9 | **进度条**：M3 `Slider` 自定义 thumb（16dp 圆点）和 track（4dp），拖动时显示手指的位置、松手才 `seekTo`；时长未知时不可拖。thumb 外面包一个 16×48dp 的透明 `Box` | 默认 M3 轨道太粗，和设计稿不一致（自定义 thumb / track 的重载是实验 API，加 `@OptIn`）。试写时发现 `Slider` 内部按 thumb 尺寸 `requiredSizeIn`，外面加 `height(48.dp)` 不生效，触控区只有 16dp，只能把 thumb 本身做成 48dp 高 |
| 10 | 时间用 `formatMinutesSeconds`（第 2 周的工具函数）+ 等宽数字，剩余时间前面加"-" | 设计稿"38:12""-22:53"；等宽数字每秒变化时文字不左右跳 |
| 11 | 内容整体 `verticalScroll`，`safeDrawing` 内边距 | 横屏手机、分屏时高度不够，下面的按钮也要能操作到；全屏覆盖层自己处理系统栏 |
| 12 | 外壳测试点迷你播放器时用**点击标签**"打开播放器"定位，系统返回用 `Espresso.pressBack()` | 首页"继续收听"卡片的标题和迷你播放器一样（同一集），按文字找到两个节点；`pressBack` 走真实的返回分发，能测到 `BackHandler` |
| 13 | 下拉收起由外壳的 `PlayerDismissGesture` 接收竖向滚动余量，位移留在 Compose 内 | 横屏先滚内容，回到顶部后才能下拉整页。松手决定收起时才发 `PlayerEvent.Close`，避免每次移动都更新 ViewModel |

---

## 0.1 文件位置一览

```text
app/src/
├── androidTest/java/com/echopod/presentation/
│   ├── feature/player/
│   │   └── FullPlayerTest.kt
│   └── shell/
│       └── EchoPodAppTest.kt
├── main/
│   ├── java/com/echopod/
│   │   ├── data/playback/
│   │   │   ├── FakePlaybackRepository.kt
│   │   │   └── Media3PlaybackRepository.kt
│   │   ├── domain/playback/
│   │   │   ├── model/
│   │   │   │   └── PlayingContext.kt
│   │   │   ├── repository/
│   │   │   │   └── PlaybackRepository.kt
│   │   │   └── usecase/
│   │   │       ├── ObservePlayingContextUseCase.kt
│   │   │       └── SeekPlaybackUseCase.kt
│   │   └── presentation/
│   │       ├── feature/player/
│   │       │   ├── FullPlayer.kt
│   │       │   ├── PlayerControls.kt
│   │       │   └── PlayerEvent.kt
│   │       └── shell/
│   │           ├── EchoPodApp.kt
│   │           ├── MainShellUiState.kt
│   │           └── MainShellViewModel.kt
│   └── res/values/
│       └── strings.xml
└── test/java/com/echopod/
    ├── domain/playback/usecase/
    │   └── ObservePlayingContextUseCaseTest.kt
    └── presentation/shell/
        └── MainShellViewModelTest.kt
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `PlaybackRepository.kt` | `app/src/main/java/com/echopod/domain/playback/repository/PlaybackRepository.kt` | `com.echopod.domain.playback.repository` | 修改 | Step 1 |
| `SeekPlaybackUseCase.kt` | `app/src/main/java/com/echopod/domain/playback/usecase/SeekPlaybackUseCase.kt` | `com.echopod.domain.playback.usecase` | 修改 | Step 1 |
| `PlayingContext.kt` | `app/src/main/java/com/echopod/domain/playback/model/PlayingContext.kt` | `com.echopod.domain.playback.model` | 新建 | Step 1 |
| `ObservePlayingContextUseCase.kt` | `app/src/main/java/com/echopod/domain/playback/usecase/ObservePlayingContextUseCase.kt` | `com.echopod.domain.playback.usecase` | 新建 | Step 1 |
| `Media3PlaybackRepository.kt` | `app/src/main/java/com/echopod/data/playback/Media3PlaybackRepository.kt` | `com.echopod.data.playback` | 修改 | Step 1 |
| `FakePlaybackRepository.kt` | `app/src/main/java/com/echopod/data/playback/FakePlaybackRepository.kt` | `com.echopod.data.playback` | 修改 | Step 1 |
| `MainShellUiState.kt` | `app/src/main/java/com/echopod/presentation/shell/MainShellUiState.kt` | `com.echopod.presentation.shell` | 修改 | Step 3 |
| `MainShellViewModel.kt` | `app/src/main/java/com/echopod/presentation/shell/MainShellViewModel.kt` | `com.echopod.presentation.shell` | 修改 | Step 3 |
| `EchoPodApp.kt` | `app/src/main/java/com/echopod/presentation/shell/EchoPodApp.kt` | `com.echopod.presentation.shell` | 修改 | Step 3 |
| `strings.xml` | `app/src/main/res/values/strings.xml` | — | 修改 | Step 2 |
| `PlayerEvent.kt` | `app/src/main/java/com/echopod/presentation/feature/player/PlayerEvent.kt` | `com.echopod.presentation.feature.player` | 新建 | Step 2 |
| `PlayerControls.kt` | `app/src/main/java/com/echopod/presentation/feature/player/PlayerControls.kt` | `com.echopod.presentation.feature.player` | 新建 | Step 2 |
| `FullPlayer.kt` | `app/src/main/java/com/echopod/presentation/feature/player/FullPlayer.kt` | `com.echopod.presentation.feature.player` | 新建 | Step 2 |
| `ObservePlayingContextUseCaseTest.kt` | `app/src/test/java/com/echopod/domain/playback/usecase/ObservePlayingContextUseCaseTest.kt` | `com.echopod.domain.playback.usecase` | 新建 | Step 4 |
| `MainShellViewModelTest.kt` | `app/src/test/java/com/echopod/presentation/shell/MainShellViewModelTest.kt` | `com.echopod.presentation.shell` | 修改 | Step 4 |
| `EchoPodAppTest.kt` | `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt` | `com.echopod.presentation.shell` | 修改 | Step 4 |
| `FullPlayerTest.kt` | `app/src/androidTest/java/com/echopod/presentation/feature/player/FullPlayerTest.kt` | `com.echopod.presentation.feature.player` | 新建 | Step 4 |

**为什么这样放：**

- **`presentation/feature/player/`**：全屏播放器是一个"页面"（虽然不在 NavHost 里），和 `feature/home`、`feature/podcast` 平级；它没有自己的 ViewModel，状态和事件都走外壳（`MainShellViewModel`），因为迷你播放器和全屏播放器是同一份播放状态。
- **`PlayerEvent` 单独一个文件**：播放器有自己的事件类型，外壳负责翻译成 `MainShellEvent`（`toShellEvent()`），播放器的组件不依赖外壳。
- **`PlayingContext` 在 `domain/playback/model/`**：它描述的是"正在播放的这一集在节目里的位置"，不是节目或单集本身的属性。

---

## Step 0：开工前

1. 周二的代码已合入：单测 137、设备测试 107 通过。
2. 打开设计稿 `08-全屏播放器.png` 和 `Player.dc.html` 对照尺寸。

---

## Step 1：domain 与仓库

### 1.1 拖动进度：`seekTo`

**文件**：`app/src/main/java/com/echopod/domain/playback/repository/PlaybackRepository.kt`（修改）

```diff
@@ -25,6 +25,9 @@
     /** 播放 / 暂停当前单集；播完时从头再播；没有内容时什么都不做。 */
     suspend fun togglePlayPause()
 
+    /** 跳到 [positionMs]（全屏播放器拖动进度条），限制在 0..时长 之间。 */
+    suspend fun seekTo(positionMs: Long)
+
     /** 相对跳转 [seconds] 秒（负数为后退），限制在 0..时长 之间。 */
     suspend fun seekBy(seconds: Int)
 }
```

**文件**：`app/src/main/java/com/echopod/domain/playback/usecase/SeekPlaybackUseCase.kt`（修改）

```diff
@@ -3,6 +3,9 @@
 import com.echopod.domain.playback.repository.PlaybackRepository
 import javax.inject.Inject
 
+/** 快退 / 快进（相对秒数），以及拖动进度条（[seekTo]，绝对位置）。 */
 class SeekPlaybackUseCase @Inject constructor(private val repo: PlaybackRepository) {
     suspend operator fun invoke(seconds: Int) = repo.seekBy(seconds)
+
+    suspend fun seekTo(positionMs: Long) = repo.seekTo(positionMs)
 }
```

**文件**：`app/src/main/java/com/echopod/data/playback/Media3PlaybackRepository.kt`（修改：周一写的私有 `seekTo` 改成接口方法）

```diff
@@ -78,7 +78,7 @@
         }
     }
 
-    private suspend fun seekTo(positionMs: Long) {
+    override suspend fun seekTo(positionMs: Long) {
         val state = player.state.value
         if (state.media == null) return
         val max = if (state.durationMs > 0) state.durationMs else Long.MAX_VALUE
```

**文件**：`app/src/main/java/com/echopod/data/playback/FakePlaybackRepository.kt`（修改）

```diff
@@ -44,7 +44,7 @@
         _nowPlaying.update { it?.copy(isPlaying = !it.isPlaying) }
     }
 
-    private fun seekTo(positionMs: Long) {
+    override suspend fun seekTo(positionMs: Long) {
         _nowPlaying.update { it?.copy(positionMs = positionMs.coerceIn(0, it.durationMs)) }
     }
 
```

### 1.2 正在播的单集和前后一期

**文件**：`app/src/main/java/com/echopod/domain/playback/model/PlayingContext.kt`（新建）

```kotlin
package com.echopod.domain.playback.model

import com.echopod.domain.podcast.model.Episode

/**
 * 正在播放的这一集在节目里的位置：全屏播放器的"第 87 期"、简介，以及上一集 / 下一集按钮。
 *
 * 第 6 周有了播放队列后，上一集 / 下一集改为按队列；在那之前按同一节目的发布时间：
 * 上一集 = 早一期，下一集 = 晚一期（追更时从旧往新听）。
 *
 * @param episode 正在播放的单集（不带进度：进度看 [NowPlaying]）。
 * @param previousEpisodeId 早一期；已经是最早的一期时为 null（按钮不可点）。
 * @param nextEpisodeId 晚一期；已经是最新的一期时为 null。
 */
data class PlayingContext(
    val episode: Episode,
    val previousEpisodeId: String?,
    val nextEpisodeId: String?,
)
```

**文件**：`app/src/main/java/com/echopod/domain/playback/usecase/ObservePlayingContextUseCase.kt`（新建）

```kotlin
package com.echopod.domain.playback.usecase

import com.echopod.domain.playback.model.PlayingContext
import com.echopod.domain.playback.repository.PlaybackRepository
import com.echopod.domain.podcast.repository.EpisodeRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * 正在播放的单集详情和前后两期（见 [PlayingContext]）；没有在播时为 null。
 *
 * 只在换集时重新查询（正在播放的位置每秒都变，不能每秒查一次库）；去掉单集上的进度再去重，
 * 播放中每 10 秒写一次进度时不会重新发射。
 */
class ObservePlayingContextUseCase @Inject constructor(
    private val playback: PlaybackRepository,
    private val episodes: EpisodeRepository,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<PlayingContext?> =
        playback.nowPlaying
            .map { it?.let { nowPlaying -> nowPlaying.podcastId to nowPlaying.episodeId } }
            .distinctUntilChanged()
            .flatMapLatest { ids ->
                if (ids == null) return@flatMapLatest flowOf(null)
                val (podcastId, episodeId) = ids
                episodes.observeEpisodes(podcastId).map { list ->
                    val oldestFirst = list.sortedBy { it.publishedAt }
                    val index = oldestFirst.indexOfFirst { it.id == episodeId }
                    if (index < 0) return@map null
                    PlayingContext(
                        episode = oldestFirst[index].copy(progress = null),
                        previousEpisodeId = oldestFirst.getOrNull(index - 1)?.id,
                        nextEpisodeId = oldestFirst.getOrNull(index + 1)?.id,
                    )
                }
            }
            .distinctUntilChanged()
}
```

`observeEpisodes(podcastId)` 是第 4 周周二节目详情用的查询（带进度、按发布时间倒序），这里重新按时间正序排。

---

## Step 2：全屏播放器界面

### 2.1 文案

**文件**：`app/src/main/res/values/strings.xml`（修改）

```diff
@@ -155,4 +155,13 @@
     <!-- 订阅页 Expanded 左栏 ："3 集未听 · 2 小时前" -->
     <string name="subscriptions_list_subtitle">%1$d 集未听 · %2$s</string>
 
+    <!-- 全屏播放器（第 5 周周三） -->
+    <string name="player_collapse">收起播放器</string>
+    <string name="player_now_playing">正在播放</string>
+    <string name="player_source">%1$s · 第 %2$d 期</string>
+    <string name="player_previous">上一集</string>
+    <string name="player_next">下一集</string>
+    <string name="player_seek_bar">播放进度</string>
+    <string name="player_remaining_time">-%1$s</string>
+
 </resources>
```

`player_play`、`player_pause`、`player_seek_back`、`player_seek_forward`、`player_open` 第 1 周迷你播放器已经有了，直接复用。

### 2.2 事件

**文件**：`app/src/main/java/com/echopod/presentation/feature/player/PlayerEvent.kt`（新建）

```kotlin
package com.echopod.presentation.feature.player

/** 全屏播放器的用户操作。外壳（EchoPodApp）把它们转成 MainShellEvent。 */
sealed interface PlayerEvent {
    /** 左上角收起按钮。系统返回由外壳的 BackHandler 处理。 */
    data object Close : PlayerEvent

    data object TogglePlay : PlayerEvent

    data object SeekBack : PlayerEvent

    data object SeekForward : PlayerEvent

    /** 拖动进度条松手的位置。 */
    data class SeekTo(val positionMs: Long) : PlayerEvent

    data object Previous : PlayerEvent

    data object Next : PlayerEvent
}
```

### 2.3 进度条与控制按钮

**文件**：`app/src/main/java/com/echopod/presentation/feature/player/PlayerControls.kt`（新建）

```kotlin
package com.echopod.presentation.feature.player

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.common.time.formatMinutesSeconds
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.core.designsystem.theme.tabularNumbers

/**
 * 快退 / 快进秒数，和迷你播放器、MainShellViewModel 一致。
 * 设置里已经有 skipBackSeconds / skipForwardSeconds，但能改它们的设置页在第 8–9 周，到时一起改成读设置。
 */
internal const val SeekBackSeconds = 15
internal const val SeekForwardSeconds = 30

/**
 * 进度条 + 两端时间（Player.dc.html：轨道 4dp、滑块 16dp，下面"38:12"和"-22:53"）。
 *
 * 拖动时显示手指的位置，松手才跳转（[onSeekTo]）：播放中位置每秒更新，拖动过程中不能被它拉回去。
 * 时长未知时进度条不可拖动。
 *
 * 自定义 thumb / track 的 Slider 重载是实验 API（material3 1.3），换掉默认的 M3 粗轨道才能和设计稿一致。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerSeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    var dragging by remember { mutableStateOf<Float?>(null) }
    val hasDuration = durationMs > 0
    val shownMs = dragging?.toLong() ?: positionMs.coerceIn(0, durationMs.coerceAtLeast(0))
    val seekBarLabel = stringResource(R.string.player_seek_bar)

    Column(modifier.fillMaxWidth()) {
        Slider(
            value = if (hasDuration) shownMs.toFloat() else 0f,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { onSeekTo(it.toLong()) }
                dragging = null
            },
            valueRange = 0f..(if (hasDuration) durationMs.toFloat() else 1f),
            enabled = hasDuration,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = seekBarLabel },
            colors = SliderDefaults.colors(thumbColor = colors.textPrimary, disabledThumbColor = colors.textSecondary),
            // 滑块占 48dp 高（Slider 内部用 requiredSizeIn 按滑块尺寸定高度，外面的 height(48) 不生效），
            // 看得见的只有中间 16dp 的圆点
            thumb = {
                Box(Modifier.size(width = 16.dp, height = 48.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .size(16.dp)
                            .shadow(2.dp, CircleShape)
                            .background(if (hasDuration) colors.textPrimary else colors.textSecondary, CircleShape),
                    )
                }
            },
            track = { sliderState ->
                val range = sliderState.valueRange
                val fraction = ((sliderState.value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.outline),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(fraction)
                            .height(4.dp)
                            .background(colors.textPrimary),
                    )
                }
            },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val timeStyle = EchoPodTheme.typography.bodySmall.tabularNumbers()
            Text(formatMinutesSeconds(shownMs), style = timeStyle, color = colors.textSecondary)
            Text(
                text = stringResource(
                    R.string.player_remaining_time,
                    formatMinutesSeconds((durationMs - shownMs).coerceAtLeast(0)),
                ),
                style = timeStyle,
                color = colors.textSecondary,
            )
        }
    }
}

/**
 * 上一集 · 快退 · 播放 / 暂停 · 快进 · 下一集（Player.dc.html：48 / 56 / 76 / 56 / 48）。
 *
 * @param showEpisodeButtons Expanded 左栏没有上一集 / 下一集（设计稿 05-展开-横向播放器双栏），只有中间三个。
 */
@Composable
internal fun PlayerControls(
    isPlaying: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onEvent: (PlayerEvent) -> Unit,
    modifier: Modifier = Modifier,
    showEpisodeButtons: Boolean = true,
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = if (showEpisodeButtons) Arrangement.SpaceBetween else Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showEpisodeButtons) {
            EpisodeButton(R.drawable.ic_previous, stringResource(R.string.player_previous), hasPrevious) {
                onEvent(PlayerEvent.Previous)
            }
        }
        SkipButton(
            iconRes = R.drawable.ic_skip_back,
            seconds = SeekBackSeconds,
            contentDescription = stringResource(R.string.player_seek_back, SeekBackSeconds),
            onClick = { onEvent(PlayerEvent.SeekBack) },
        )
        PlayPauseButton(isPlaying = isPlaying, onClick = { onEvent(PlayerEvent.TogglePlay) })
        SkipButton(
            iconRes = R.drawable.ic_skip_forward,
            seconds = SeekForwardSeconds,
            contentDescription = stringResource(R.string.player_seek_forward, SeekForwardSeconds),
            onClick = { onEvent(PlayerEvent.SeekForward) },
        )
        if (showEpisodeButtons) {
            EpisodeButton(R.drawable.ic_next, stringResource(R.string.player_next), hasNext) {
                onEvent(PlayerEvent.Next)
            }
        }
    }
}

/** 76dp 墨色圆形按钮（设计稿是白底：深色封面背景要等阶段 15 取色，现在用 inkButton 令牌）。 */
@Composable
private fun PlayPauseButton(isPlaying: Boolean, onClick: () -> Unit) {
    val colors = EchoPodTheme.colors
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(76.dp)
            .shadow(8.dp, CircleShape, ambientColor = colors.shadow, spotColor = colors.shadow),
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = colors.inkButton,
            contentColor = colors.onInkButton,
        ),
    ) {
        Icon(
            painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
            contentDescription = stringResource(if (isPlaying) R.string.player_pause else R.string.player_play),
            modifier = Modifier.size(30.dp),
        )
    }
}

@Composable
private fun EpisodeButton(@DrawableRes iconRes: Int, contentDescription: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = EchoPodTheme.colors
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(48.dp),
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = colors.textSecondary,
            disabledContentColor = colors.outline,
        ),
    ) {
        Icon(painterResource(iconRes), contentDescription = contentDescription, modifier = Modifier.size(22.dp))
    }
}

/** 56dp 按钮里 34dp 圆弧箭头 + 居中秒数（和迷你播放器同一套图标，放大）。 */
@Composable
private fun SkipButton(
    @DrawableRes iconRes: Int,
    seconds: Int,
    contentDescription: String,
    onClick: () -> Unit,
    size: Dp = 56.dp,
    iconSize: Dp = 34.dp,
) {
    // 数字是图标的一部分，按图标比例换算（迷你播放器 26dp 图标配 7.5dp 数字），不随系统字体缩放
    val labelSize = with(LocalDensity.current) { (iconSize * (7.5f / 26f)).toSp() }
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(size),
        colors = IconButtonDefaults.iconButtonColors(contentColor = EchoPodTheme.colors.textPrimary),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(iconRes), contentDescription = contentDescription, modifier = Modifier.size(iconSize))
            Text(
                text = seconds.toString(),
                modifier = Modifier
                    .offset(y = 1.dp)
                    .clearAndSetSemantics {},
                fontSize = labelSize,
                lineHeight = labelSize,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
```

`showEpisodeButtons` 今天都是 true；周四 Medium / Expanded 排版按设计稿不显示上一集 / 下一集时用。快退 / 快进的秒数和迷你播放器一样写死 15 / 30：设置里已经有这两项，但能改它们的设置页在第 8–9 周，到时候一起改成读设置。

### 2.4 整页

**文件**：`app/src/main/java/com/echopod/presentation/feature/player/FullPlayer.kt`（新建）

```kotlin
package com.echopod.presentation.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import com.echopod.R
import com.echopod.core.designsystem.component.PodcastCover
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.domain.playback.model.NowPlaying
import com.echopod.domain.playback.model.PlayingContext

/** 封面最大边长（Player.dc.html 288）；窄屏按宽度缩小。 */
private val CoverMaxSize = 288.dp

/**
 * 全屏播放器（无状态），外壳级覆盖层里显示（路线图 §3.2）。设计稿 08-全屏播放器、Player.dc.html。
 *
 * 从上到下：收起 + "正在播放 / 节目名" → 封面 → 标题、"节目 · 第 N 期" → 进度条 → 五个控制按钮。
 * 和设计稿的差别（第 5 周周三决定）：
 * - 背景用 `container` 令牌、按钮用 `inkButton`，不是封面取色的深蓝渐变（取色在阶段 15）；
 * - 顶部第二行是节目名，不是"来自 播放队列"（队列在第 6 周）；右上"更多"不画；
 * - 收藏、下载、队列、简介、"接下来"这些依赖后面阶段的入口先不画（不画点了没反应的按钮）；倍速、定时在周四加。
 *
 * 内容可以竖向滚动：横屏手机、分屏时高度不够也能操作到下面的按钮。
 */
@Composable
fun FullPlayer(
    nowPlaying: NowPlaying,
    context: PlayingContext?,
    onEvent: (PlayerEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    Column(
        modifier
            .fillMaxSize()
            .background(colors.container)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
    ) {
        PlayerTopBar(podcastTitle = nowPlaying.podcastTitle, onClose = { onEvent(PlayerEvent.Close) })
        PodcastCover(
            title = nowPlaying.podcastTitle,
            artworkUrl = nowPlaying.artworkUrl,
            cornerRadius = 20.dp,
            modifier = Modifier
                .padding(top = 20.dp)
                .align(Alignment.CenterHorizontally)
                .widthIn(max = CoverMaxSize)
                .fillMaxWidth()
                .aspectRatio(1f),
        )
        PlayerTitle(nowPlaying, context, Modifier.padding(top = 28.dp))
        PlayerSeekBar(
            positionMs = nowPlaying.positionMs,
            durationMs = nowPlaying.durationMs,
            onSeekTo = { onEvent(PlayerEvent.SeekTo(it)) },
            modifier = Modifier.padding(top = 8.dp),
        )
        PlayerControls(
            isPlaying = nowPlaying.isPlaying,
            hasPrevious = context?.previousEpisodeId != null,
            hasNext = context?.nextEpisodeId != null,
            onEvent = onEvent,
            modifier = Modifier.padding(top = 14.dp),
        )
    }
}

/** 收起（48dp，chevron 26dp）· 正在播放 / 节目名 · 右侧占位保持标题居中。 */
@Composable
internal fun PlayerTopBar(podcastTitle: String, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    // 设计稿两侧按钮比内容边距多伸出 12dp（margin: 0 -12px），图标和下面的封面边缘对齐
    Row(
        modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val bleed = 12.dp.roundToPx()
                val placeable = measurable.measure(constraints.offset(horizontal = bleed * 2))
                layout(placeable.width - bleed * 2, placeable.height) { placeable.place(-bleed, 0) }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onClose,
            modifier = Modifier.size(48.dp),
            colors = IconButtonDefaults.iconButtonColors(contentColor = colors.textPrimary),
        ) {
            Icon(
                painterResource(R.drawable.ic_chevron_down),
                contentDescription = stringResource(R.string.player_collapse),
                modifier = Modifier.size(26.dp),
            )
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(R.string.player_now_playing),
                style = EchoPodTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                color = colors.textSecondary,
            )
            Text(
                text = podcastTitle,
                style = EchoPodTheme.typography.titleSmall.copy(fontSize = 13.sp),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.size(48.dp))
    }
}

/** 标题（22 / 700，最多 3 行）+ "夜航电台 · 第 87 期"（没有期数时只有节目名）。 */
@Composable
internal fun PlayerTitle(
    nowPlaying: NowPlaying,
    context: PlayingContext?,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Start,
) {
    val colors = EchoPodTheme.colors
    val number = context?.episode?.number
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = nowPlaying.episodeTitle,
            style = EchoPodTheme.typography.headlineSmall.copy(lineHeight = 30.sp),
            color = colors.textPrimary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() },
        )
        Text(
            text = if (number != null) {
                stringResource(R.string.player_source, nowPlaying.podcastTitle, number)
            } else {
                nowPlaying.podcastTitle
            },
            style = EchoPodTheme.typography.bodyLarge.copy(fontSize = 14.sp),
            color = colors.textSecondary,
            textAlign = textAlign,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ---- 预览：与 08-全屏播放器.png 对比（颜色差异见 KDoc） ----

internal val PreviewNowPlaying = NowPlaying(
    episodeId = "e87",
    podcastId = "night",
    episodeTitle = "在深夜写代码的人，都在想些什么",
    podcastTitle = "夜航电台",
    artworkUrl = null,
    positionMs = 38 * 60_000L + 12_000,
    durationMs = 61 * 60_000L + 5_000,
    speed = 1.2f,
    isPlaying = true,
)

@Preview(name = "FullPlayer · Light", widthDp = 390, heightDp = 844)
@Composable
private fun FullPlayerLightPreview() {
    EchoPodTheme(darkTheme = false) { FullPlayer(PreviewNowPlaying, null, {}) }
}

@Preview(name = "FullPlayer · Dark", widthDp = 390, heightDp = 844)
@Composable
private fun FullPlayerDarkPreview() {
    EchoPodTheme(darkTheme = true) { FullPlayer(PreviewNowPlaying, null, {}) }
}
```

---

## Step 3：外壳 —— 打开、收起与覆盖层

### 3.1 状态与事件

**文件**：`app/src/main/java/com/echopod/presentation/shell/MainShellUiState.kt`（修改）

```diff
@@ -2,6 +2,7 @@
 
 import androidx.compose.runtime.Immutable
 import com.echopod.domain.playback.model.NowPlaying
+import com.echopod.domain.playback.model.PlayingContext
 
 /**
  * 应用外壳的 UI 状态（不可变）。
@@ -12,12 +13,17 @@
  * @property isImportSheetVisible 导入弹窗是否显示（保存在 SavedStateHandle，折叠/展开、进程回收后仍在）。
  * @property nowPlaying 正在播放的单集；null 表示没有播放内容，不显示迷你播放器。
  * @property notificationPermissionAsked 是否已经问过通知权限（存在设置里），问过就不再弹。
+ * @property isPlayerExpanded 全屏播放器是否打开（存在 SavedStateHandle：旋转、折叠展开后还开着）。
+ *   没有在播（[nowPlaying] 为 null）时即使为 true 也不显示。
+ * @property playingContext 正在播的单集详情和上一集 / 下一集，全屏播放器用。
  */
 @Immutable
 data class MainShellUiState(
     val isImportSheetVisible: Boolean = false,
     val nowPlaying: NowPlaying? = null,
     val notificationPermissionAsked: Boolean = false,
+    val isPlayerExpanded: Boolean = false,
+    val playingContext: PlayingContext? = null,
 )
 
 /** 外壳可接收的用户事件，统一通过 [MainShellViewModel.onEvent] 分发。 */
@@ -45,4 +51,19 @@
 
     /** 通知权限对话框已经弹过（不管结果），记下来以后不再弹。 */
     data object NotificationPermissionAsked : MainShellEvent
+
+    /** 点迷你播放器：打开全屏播放器。 */
+    data object PlayerOpened : MainShellEvent
+
+    /** 全屏播放器的收起按钮、系统返回。 */
+    data object PlayerClosed : MainShellEvent
+
+    /** 全屏播放器拖动进度条松手。 */
+    data class SeekTo(val positionMs: Long) : MainShellEvent
+
+    /** 全屏播放器：上一集（早一期）。 */
+    data object SkipToPrevious : MainShellEvent
+
+    /** 全屏播放器：下一集（晚一期）。 */
+    data object SkipToNext : MainShellEvent
 }
```

### 3.2 `MainShellViewModel`

**文件**：`app/src/main/java/com/echopod/presentation/shell/MainShellViewModel.kt`（修改）

```diff
@@ -4,6 +4,7 @@
 import androidx.lifecycle.ViewModel
 import androidx.lifecycle.viewModelScope
 import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
+import com.echopod.domain.playback.usecase.ObservePlayingContextUseCase
 import com.echopod.domain.playback.usecase.PlayEpisodeUseCase
 import com.echopod.domain.playback.usecase.RestoreLastPlayedUseCase
 import com.echopod.domain.playback.usecase.SeekPlaybackUseCase
@@ -40,6 +41,7 @@
     private val playEpisode: PlayEpisodeUseCase,
     private val notificationPermissionAsked: NotificationPermissionAskedUseCase,
     restoreLastPlayed: RestoreLastPlayedUseCase,
+    observePlayingContext: ObservePlayingContextUseCase,
 ) : ViewModel() {
 
     init {
@@ -51,17 +53,24 @@
             savedStateHandle.getStateFlow(KEY_IMPORT_VISIBLE, false),
             observeNowPlaying(),
             notificationPermissionAsked(),
-        ) { isImportVisible, nowPlaying, permissionAsked ->
+            savedStateHandle.getStateFlow(KEY_PLAYER_EXPANDED, false),
+            observePlayingContext(),
+        ) { isImportVisible, nowPlaying, permissionAsked, playerExpanded, playingContext ->
             MainShellUiState(
                 isImportSheetVisible = isImportVisible,
                 nowPlaying = nowPlaying,
                 notificationPermissionAsked = permissionAsked,
+                isPlayerExpanded = playerExpanded,
+                playingContext = playingContext,
             )
         }.stateIn(
             viewModelScope,
             SharingStarted.WhileSubscribed(5_000),
             // 初始值直接读 SavedStateHandle：进程重建后第一帧就恢复弹窗，避免先隐藏再闪现
-            MainShellUiState(isImportSheetVisible = savedStateHandle[KEY_IMPORT_VISIBLE] ?: false),
+            MainShellUiState(
+                isImportSheetVisible = savedStateHandle[KEY_IMPORT_VISIBLE] ?: false,
+                isPlayerExpanded = savedStateHandle[KEY_PLAYER_EXPANDED] ?: false,
+            ),
         )
 
     fun onEvent(event: MainShellEvent) {
@@ -74,10 +83,22 @@
             is MainShellEvent.PlayEpisode -> viewModelScope.launch { playEpisode(event.episodeId) }
             MainShellEvent.NotificationPermissionAsked ->
                 viewModelScope.launch { notificationPermissionAsked.markAsked() }
+            MainShellEvent.PlayerOpened -> savedStateHandle[KEY_PLAYER_EXPANDED] = true
+            MainShellEvent.PlayerClosed -> savedStateHandle[KEY_PLAYER_EXPANDED] = false
+            is MainShellEvent.SeekTo -> viewModelScope.launch { seekPlayback.seekTo(event.positionMs) }
+            MainShellEvent.SkipToPrevious -> skipTo(uiState.value.playingContext?.previousEpisodeId)
+            MainShellEvent.SkipToNext -> skipTo(uiState.value.playingContext?.nextEpisodeId)
         }
+    }
+
+    /** 换到前后一期：和点单集播放一样（有进度的接着听）。没有前后一期时按钮不可点，这里只防一下。 */
+    private fun skipTo(episodeId: String?) {
+        episodeId ?: return
+        viewModelScope.launch { playEpisode(episodeId) }
     }
 
     private companion object {
         const val KEY_IMPORT_VISIBLE = "import_visible"
+        const val KEY_PLAYER_EXPANDED = "player_expanded"
     }
 }
```

### 3.3 覆盖层

**文件**：`app/src/main/java/com/echopod/presentation/shell/EchoPodApp.kt`（修改）

```diff
@@ -1,14 +1,22 @@
 package com.echopod.presentation.shell
 
+import androidx.activity.compose.BackHandler
 import androidx.compose.animation.AnimatedVisibility
+import androidx.compose.animation.EnterExitState
+import androidx.compose.animation.EnterTransition
+import androidx.compose.animation.ExitTransition
+import androidx.compose.animation.core.animate
+import androidx.compose.animation.core.animateFloat
 import androidx.compose.animation.core.tween
 import androidx.compose.animation.fadeIn
 import androidx.compose.animation.fadeOut
 import androidx.compose.animation.slideInVertically
 import androidx.compose.animation.slideOutVertically
+import androidx.compose.foundation.layout.Box
 import androidx.compose.foundation.layout.WindowInsets
 import androidx.compose.foundation.layout.WindowInsetsSides
 import androidx.compose.foundation.layout.displayCutout
+import androidx.compose.foundation.layout.fillMaxSize
 import androidx.compose.foundation.layout.navigationBars
 import androidx.compose.foundation.layout.only
 import androidx.compose.foundation.layout.padding
@@ -16,19 +24,34 @@
 import androidx.compose.foundation.layout.windowInsetsPadding
 import androidx.compose.runtime.Composable
 import androidx.compose.runtime.getValue
+import androidx.compose.runtime.mutableFloatStateOf
 import androidx.compose.runtime.mutableStateOf
 import androidx.compose.runtime.remember
+import androidx.compose.runtime.rememberUpdatedState
 import androidx.compose.runtime.saveable.rememberSaveable
 import androidx.compose.runtime.setValue
 import androidx.compose.ui.Alignment
 import androidx.compose.ui.Modifier
+import androidx.compose.ui.geometry.Offset
+import androidx.compose.ui.graphics.graphicsLayer
+import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
+import androidx.compose.ui.input.nestedscroll.NestedScrollSource
+import androidx.compose.ui.input.nestedscroll.nestedScroll
+import androidx.compose.ui.layout.onSizeChanged
+import androidx.compose.ui.platform.LocalDensity
 import androidx.compose.ui.res.stringResource
+import androidx.compose.ui.unit.Velocity
+import androidx.compose.ui.unit.dp
 import androidx.hilt.navigation.compose.hiltViewModel
 import androidx.lifecycle.compose.collectAsStateWithLifecycle
 import com.echopod.core.designsystem.component.NavItem
+import com.echopod.domain.playback.model.NowPlaying
+import com.echopod.domain.playback.model.PlayingContext
 import com.echopod.presentation.feature.home.HomeViewModel
 import com.echopod.presentation.feature.importing.ImportRoute
 import com.echopod.presentation.feature.importing.ImportViewModel
+import com.echopod.presentation.feature.player.FullPlayer
+import com.echopod.presentation.feature.player.PlayerEvent
 import com.echopod.presentation.feature.podcast.PodcastDetailViewModel
 import com.echopod.presentation.feature.subscriptions.SubscriptionsViewModel
 import com.echopod.presentation.navigation.EchoPodAppState
@@ -36,8 +59,10 @@
 import com.echopod.presentation.navigation.defaultPodcastDetailViewModel
 import com.echopod.presentation.navigation.rememberEchoPodAppState
 
-
 private const val MiniPlayerAnimMillis = 300
+
+/** Quiet Paper 动效规范：页面 / 底部面板 300ms。全屏播放器从底部上滑。 */
+private const val PlayerAnimMillis = 300
 
 /**
  * 应用根 Composable（有状态入口），由 MainActivity 调用。
@@ -81,73 +106,83 @@
     // 订阅页 Compact 在页内显示单栏详情（不是 NavHost 二级页），由订阅页报告，旋转后由它重新报告
     var subscriptionDetailVisible by rememberSaveable { mutableStateOf(false) }
 
-    EchoPodAppShell(
-        navigationLayout = appState.navigationLayout,
-        items = items,
-        selectedIndex = selectedIndex,
-        onItemClick = { index -> appState.navigateToTopLevel(destinations[index]) },
-        onImportClick = onImportClick,
-        showNavigationBar = appState.isTopLevelDestination && !subscriptionDetailVisible,
-        miniPlayer = { layout ->
-            val style = miniPlayerStyleFor(layout)
-            val nowPlaying = uiState.nowPlaying
-            // 先写后读：退出动画期间继续用最后一次非空值绘制
-            val lastNowPlaying = remember { mutableStateOf(nowPlaying) }
-            if (nowPlaying != null) lastNowPlaying.value = nowPlaying
-            AnimatedVisibility(
-                visible = style != null && nowPlaying != null,
-                modifier = Modifier.align(Alignment.BottomCenter),
-                enter = slideInVertically(tween(MiniPlayerAnimMillis)) { it } + fadeIn(
-                    tween(
-                        MiniPlayerAnimMillis
-                    )
-                ),
-                exit = slideOutVertically(tween(MiniPlayerAnimMillis)) { it } + fadeOut(
-                    tween(
-                        MiniPlayerAnimMillis
-                    )
-                ),
-            ) {
-                val shown = lastNowPlaying.value ?: return@AnimatedVisibility
-                val shownStyle = style ?: MiniPlayerStyle.Compact
-                MiniPlayer(
-                    nowPlaying = shown,
-                    style = shownStyle,
-                    onClick = { /* TODO(全屏播放器) */ },
-                    onTogglePlayback = { viewModel.onEvent(MainShellEvent.TogglePlayback) },
-                    onSeekBack = { viewModel.onEvent(MainShellEvent.SeekBack) },
-                    onSeekForward = { viewModel.onEvent(MainShellEvent.SeekForward) },
-                    modifier = Modifier
-                        .windowInsetsPadding(MiniPlayerInsets)
-                        .padding(horizontal = shownStyle.horizontalMargin)
-                        .padding(bottom = shownStyle.bottomMargin),
-                )
-            }
-        }
-    ) {
-        EchoPodNavHost(
-            appState = appState,
+    Box(Modifier.fillMaxSize()) {
+        EchoPodAppShell(
+            navigationLayout = appState.navigationLayout,
+            items = items,
+            selectedIndex = selectedIndex,
+            onItemClick = { index -> appState.navigateToTopLevel(destinations[index]) },
             onImportClick = onImportClick,
-            hasMiniPlayer = uiState.nowPlaying != null,
-            homeViewModel = homeViewModel,
-            podcastDetailViewModel = podcastDetailViewModel,
-            subscriptionsViewModel = subscriptionsViewModel,
-            onPlayEpisode = onPlayEpisode,
-            onSubscriptionDetailVisibleChange = { subscriptionDetailVisible = it },
-            // Expanded：迷你播放器不由外壳悬浮，交给页面放在详情栏底部
-            paneMiniPlayer = uiState.nowPlaying?.let { nowPlaying ->
-                { modifier ->
+            showNavigationBar = appState.isTopLevelDestination  && !subscriptionDetailVisible,
+            miniPlayer = { layout ->
+                val style = miniPlayerStyleFor(layout)
+                val nowPlaying = uiState.nowPlaying
+                // 先写后读：退出动画期间继续用最后一次非空值绘制
+                val lastNowPlaying = remember { mutableStateOf(nowPlaying) }
+                if (nowPlaying != null) lastNowPlaying.value = nowPlaying
+                AnimatedVisibility(
+                    visible = style != null && nowPlaying != null,
+                    modifier = Modifier.align(Alignment.BottomCenter),
+                    enter = slideInVertically(tween(MiniPlayerAnimMillis)) { it } + fadeIn(
+                        tween(
+                            MiniPlayerAnimMillis
+                        )
+                    ),
+                    exit = slideOutVertically(tween(MiniPlayerAnimMillis)) { it } + fadeOut(
+                        tween(
+                            MiniPlayerAnimMillis
+                        )
+                    ),
+                ) {
+                    val shown = lastNowPlaying.value ?: return@AnimatedVisibility
+                    val shownStyle = style ?: MiniPlayerStyle.Compact
                     MiniPlayer(
-                        nowPlaying = nowPlaying,
-                        style = MiniPlayerStyle.Pane,
-                        onClick = { /* TODO(全屏播放器) */ },
+                        nowPlaying = shown,
+                        style = shownStyle,
+                        onClick = { viewModel.onEvent(MainShellEvent.PlayerOpened) },
                         onTogglePlayback = { viewModel.onEvent(MainShellEvent.TogglePlayback) },
                         onSeekBack = { viewModel.onEvent(MainShellEvent.SeekBack) },
                         onSeekForward = { viewModel.onEvent(MainShellEvent.SeekForward) },
-                        modifier = modifier,
+                        modifier = Modifier
+                            .windowInsetsPadding(MiniPlayerInsets)
+                            .padding(horizontal = shownStyle.horizontalMargin)
+                            .padding(bottom = shownStyle.bottomMargin),
                     )
                 }
-            },
+            }
+        ) {
+            EchoPodNavHost(
+                appState = appState,
+                onImportClick = onImportClick,
+                hasMiniPlayer = uiState.nowPlaying != null,
+                homeViewModel = homeViewModel,
+                podcastDetailViewModel = podcastDetailViewModel,
+                subscriptionsViewModel = subscriptionsViewModel,
+                onSubscriptionDetailVisibleChange = { subscriptionDetailVisible = it },
+                onPlayEpisode = onPlayEpisode,
+                // Expanded：迷你播放器不由外壳悬浮，交给页面放在详情栏底部
+                paneMiniPlayer = uiState.nowPlaying?.let { nowPlaying ->
+                    { modifier ->
+                        MiniPlayer(
+                            nowPlaying = nowPlaying,
+                            style = MiniPlayerStyle.Pane,
+                            onClick = { viewModel.onEvent(MainShellEvent.PlayerOpened) },
+                            onTogglePlayback = { viewModel.onEvent(MainShellEvent.TogglePlayback) },
+                            onSeekBack = { viewModel.onEvent(MainShellEvent.SeekBack) },
+                            onSeekForward = { viewModel.onEvent(MainShellEvent.SeekForward) },
+                            modifier = modifier,
+                        )
+                    }
+                },
+            )
+        }
+
+        // 全屏播放器：外壳级覆盖层，盖住导航栏和所有页面（路线图 §3.2），从底部 300ms 上滑
+        FullPlayerOverlay(
+            visible = uiState.isPlayerExpanded,
+            nowPlaying = uiState.nowPlaying,
+            context = uiState.playingContext,
+            onEvent = { event -> viewModel.onEvent(event.toShellEvent()) },
         )
     }
 
@@ -160,6 +195,96 @@
     }
 }
 
+/**
+ * 全屏播放器覆盖层。没有在播（[nowPlaying] 为 null）时不显示；收起动画期间继续画最后一次的内容。
+ * 显示时系统返回键收起播放器，不退出页面。
+ */
+@Composable
+private fun FullPlayerOverlay(
+    visible: Boolean,
+    nowPlaying: NowPlaying?,
+    context: PlayingContext?,
+    onEvent: (PlayerEvent) -> Unit,
+) {
+    val last = remember { mutableStateOf(nowPlaying) }
+    if (nowPlaying != null) last.value = nowPlaying
+    val shown = visible && nowPlaying != null
+    BackHandler(enabled = shown) { onEvent(PlayerEvent.Close) }
+    AnimatedVisibility(
+        visible = shown,
+        enter = EnterTransition.None,
+        exit = ExitTransition.None,
+    ) {
+        val playing = last.value ?: return@AnimatedVisibility
+        val close by rememberUpdatedState { onEvent(PlayerEvent.Close) }
+        val flingThreshold = with(LocalDensity.current) { 1000.dp.toPx() }
+        val drag = remember(flingThreshold) { PlayerDismissGesture(flingThreshold) { close() } }
+        val hiddenFraction by transition.animateFloat(
+            transitionSpec = { tween(PlayerAnimMillis) },
+            label = "Player slide",
+        ) { if (it == EnterExitState.Visible) 0f else 1f }
+
+        FullPlayer(
+            nowPlaying = playing,
+            context = context,
+            onEvent = onEvent,
+            modifier = Modifier
+                .onSizeChanged { drag.height = it.height.toFloat() }
+                .graphicsLayer {
+                    // 退出只走手指松开后剩下的距离，按钮和系统返回也共用这段动画。
+                    translationY = drag.offset + (size.height - drag.offset) * hiddenFraction
+                }
+                .nestedScroll(drag),
+        )
+    }
+}
+
+/** 先让内容滚回顶部，只有手指继续下拉的距离才移动播放器。 */
+private class PlayerDismissGesture(
+    private val flingThreshold: Float,
+    private val close: () -> Unit,
+) : NestedScrollConnection {
+    var height = 0f
+    var offset by mutableFloatStateOf(0f)
+        private set
+
+    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
+        if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
+        val delta = available.y.coerceAtMost((height - offset).coerceAtLeast(0f))
+        offset += delta
+        return Offset(0f, delta)
+    }
+
+    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
+        // 手指反向上推时，先把播放器推回原位，再滚动正文。
+        if (source != NestedScrollSource.UserInput || available.y >= 0f || offset == 0f) return Offset.Zero
+        val delta = available.y.coerceAtLeast(-offset)
+        offset += delta
+        return Offset(0f, delta)
+    }
+
+    override suspend fun onPreFling(available: Velocity): Velocity {
+        if (offset == 0f) return Velocity.Zero
+        val dismiss = available.y >= flingThreshold ||
+            (available.y > -flingThreshold && offset >= height * 0.25f)
+        if (dismiss) {
+            close()
+        } else {
+            animate(offset, 0f, animationSpec = tween(PlayerAnimMillis)) { value, _ -> offset = value }
+        }
+        return Velocity(0f, available.y)
+    }
+}
+
+private fun PlayerEvent.toShellEvent(): MainShellEvent = when (this) {
+    PlayerEvent.Close -> MainShellEvent.PlayerClosed
+    PlayerEvent.TogglePlay -> MainShellEvent.TogglePlayback
+    PlayerEvent.SeekBack -> MainShellEvent.SeekBack
+    PlayerEvent.SeekForward -> MainShellEvent.SeekForward
+    is PlayerEvent.SeekTo -> MainShellEvent.SeekTo(positionMs)
+    PlayerEvent.Previous -> MainShellEvent.SkipToPrevious
+    PlayerEvent.Next -> MainShellEvent.SkipToNext
+}
 
 /**
  * 迷你播放器需要避开的系统区域：手势条 / 三键导航栏、横屏挖孔（只取左右与底部）。
```

导入对话框仍放在 `Box` 外面：它是 `Dialog`，本来就在独立窗口里，在播放器上面还是下面都一样。

### 3.4 下拉跟手收起

§3.3 的补丁已经包含完整实现。对照 [EchoPodApp.kt](../../app/src/main/java/com/echopod/presentation/shell/EchoPodApp.kt) 的 `FullPlayerOverlay` 和 `PlayerDismissGesture` 阅读下面的流程，无需再添加第二套手势。

#### 先滚内容，再移动整页

`FullPlayer` 把外壳传入的 `Modifier` 放在自身 `verticalScroll` 外侧。这样，外壳的 `nestedScroll(drag)` 能和内容协商每次竖向移动各用多少。向下为正，向上为负，距离单位是 px。

1. **向下拉**时，内容先向顶部滚动。`onPostScroll` 只接收内容用剩的正向 `available.y`。例如手指下拉 80px，内容滚回顶部用掉 50px，播放器只下移 30px。
2. **反向上推**时，`onPreScroll` 先把 `offset` 减到 0。接上例，上推 45px 时播放器先复位 30px，剩余 15px 才交给内容。
3. 两个回调只处理 `NestedScrollSource.UserInput`，返回实际消耗的 `Offset(0f, delta)`。惯性滚动不会启动下拉，横向进度拖动由 `Slider` 处理。

`onSizeChanged` 记录播放器实际高度 `height`，`offset` 是整页当前下移的距离。两者都在覆盖层内维护。播放进度更新时，`remember(flingThreshold)` 保留同一个手势对象，`rememberUpdatedState` 让它调用最新的关闭回调。

#### 松手时判断距离和速度

`onPreFling` 收到的 `available.y` 单位是 px/s。`LocalDensity` 把 1000dp/s 换算为相同单位的速度阈值 `flingThreshold`。按下表从上到下判断。

| 条件 | 结果 |
|---|---|
| `offset == 0f` | 没有拉动整页，返回 `Velocity.Zero`，让内容继续处理惯性 |
| 向下速度 ≥ 1000dp/s | 快速下甩，距离不足 25% 也收起 |
| 向上速度 ≥ 1000dp/s | 快速上推取消，距离已达 25% 也回弹 |
| 其余速度，`offset >= height * 0.25f` | 收起，刚好四分之一也算 |
| 其余情况 | 用 `animate` 在 300ms 内把 `offset` 恢复到 0，保持打开 |

只要整页已经下移，松手后就消费这次竖向速度，避免内容接着滑动。收起走 `PlayerEvent.Close → MainShellEvent.PlayerClosed → player_expanded = false`，和点击收起按钮共用同一条路径，不调用暂停或切集。

#### 为什么松手后不会跳回顶部

`AnimatedVisibility` 使用 `EnterTransition.None` 和 `ExitTransition.None`，实际动画由它的 `transition.animateFloat` 驱动。`graphicsLayer` 只计算一次整页位移。

```kotlin
translationY = drag.offset + (size.height - drag.offset) * hiddenFraction
```

- 打开时，`hiddenFraction` 用 300ms 从 1 变为 0。完全展开后它保持为 0，位移直接等于手指拖出的 `offset`。
- 收起时，`hiddenFraction` 用 300ms 从 0 变为 1。假设高度为 2000px，松手时已下拉 600px，只需再移 1400px。动画值为 0、0.5、1 时，页面顶部依次位于 600、1300、2000px。
- 直接点收起按钮或按系统返回时，通常 `offset = 0`，同一公式会让播放器滑完整页。迷你播放器沿用自己的滑入滑出动画。

---

## Step 4：测试

### 4.1 JVM（3 个）

**文件**：`app/src/test/java/com/echopod/domain/playback/usecase/ObservePlayingContextUseCaseTest.kt`（新建，2 个）

```kotlin
package com.echopod.domain.playback.usecase

import com.echopod.data.playback.FakePlaybackRepository
import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.domain.playback.model.PlaybackProgress
import com.echopod.domain.playback.model.PlayingContext
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.Podcast
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

/** 全屏播放器的"第 N 期"和上一集 / 下一集：同一节目按发布时间，早一期 / 晚一期。 */
@OptIn(ExperimentalCoroutinesApi::class)
class ObservePlayingContextUseCaseTest {

    private val podcast = Podcast(id = "p1", feedUrl = "f", title = "夜航电台", author = "a", lastUpdatedAt = T0)

    private fun episode(number: Int) = Episode(
        id = "e$number", podcastId = "p1", title = "第 $number 期", number = number,
        publishedAt = T0.plusSeconds(number * 86_400L), durationMs = 60_000, audioUrl = "",
    )

    private val episodes = FakePodcastRepository(listOf(podcast), listOf(episode(87), episode(85), episode(86)))
    private val playback = FakePlaybackRepository(initial = null)
    private val observe = ObservePlayingContextUseCase(playback, episodes)

    @Test
    fun neighboursByPublishDate_andNullAtEnds() = runTest {
        val emitted = mutableListOf<PlayingContext?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { observe().collect { emitted += it } }
        assertNull(emitted.last())                              // 没在播

        playback.play(episodes.getEpisode("e86")!!, 0)
        assertEquals(Triple(86, "e85", "e87"), emitted.last()!!.let { Triple(it.episode.number, it.previousEpisodeId, it.nextEpisodeId) })

        playback.play(episodes.getEpisode("e87")!!, 0)
        assertNull(emitted.last()!!.nextEpisodeId)              // 最新一期没有下一集
    }

    @Test
    fun positionTicksAndProgressWrites_doNotReEmit() = runTest {
        val emitted = mutableListOf<PlayingContext?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { observe().collect { emitted += it } }
        playback.play(episodes.getEpisode("e86")!!, 0)
        val count = emitted.size

        playback.seekBy(10)                                     // 位置变化
        episodes.saveProgress(PlaybackProgress("e86", 10_000, false, T0))  // 进度写库

        assertEquals(count, emitted.size)
    }

    private companion object {
        val T0: Instant = Instant.parse("2026-09-01T00:00:00Z")
    }
}
```

**文件**：`app/src/test/java/com/echopod/presentation/shell/MainShellViewModelTest.kt`（修改，+1）

```diff
@@ -6,6 +6,7 @@
 import com.echopod.data.podcast.SampleLibrary
 import com.echopod.data.settings.FakeSettingsRepository
 import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
+import com.echopod.domain.playback.usecase.ObservePlayingContextUseCase
 import com.echopod.domain.playback.usecase.PlayEpisodeUseCase
 import com.echopod.domain.playback.usecase.RestoreLastPlayedUseCase
 import com.echopod.domain.playback.usecase.SeekPlaybackUseCase
@@ -60,6 +61,7 @@
             playEpisode = PlayEpisodeUseCase(podcasts, repository),
             notificationPermissionAsked = NotificationPermissionAskedUseCase(settings),
             restoreLastPlayed = RestoreLastPlayedUseCase(ObserveContinueListeningUseCase(podcasts, podcasts), repository),
+            observePlayingContext = ObservePlayingContextUseCase(repository, podcasts),
         )
 
     @Test
@@ -155,4 +157,26 @@
         assertEquals(expected.episode.progress!!.positionMs, restored.positionMs)
         assertFalse(restored.isPlaying)
     }
+
+    @Test
+    fun fullPlayer_openCloseSurvivesRecreation_andSkipsToNeighbourEpisodes() = runTest {
+        val handle = SavedStateHandle()
+        val viewModel = createViewModel(handle)
+        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
+        viewModel.onEvent(MainShellEvent.PlayerOpened)
+        assertTrue(createViewModel(handle).uiState.value.isPlayerExpanded)   // 旋转 / 折叠后还开着
+
+        val ordered = library.episodes.filter { it.podcastId == library.episodes.first().podcastId }
+            .sortedBy { it.publishedAt }
+        viewModel.onEvent(MainShellEvent.PlayEpisode(ordered[0].id))
+        viewModel.onEvent(MainShellEvent.SkipToNext)
+        assertEquals(ordered[1].id, viewModel.uiState.value.nowPlaying!!.episodeId)
+        viewModel.onEvent(MainShellEvent.SkipToPrevious)
+        assertEquals(ordered[0].id, viewModel.uiState.value.nowPlaying!!.episodeId)
+
+        viewModel.onEvent(MainShellEvent.SeekTo(5_000))
+        assertEquals(5_000L, viewModel.uiState.value.nowPlaying!!.positionMs)
+        viewModel.onEvent(MainShellEvent.PlayerClosed)
+        assertFalse(viewModel.uiState.value.isPlayerExpanded)
+    }
 }
```

### 4.2 设备（7 个）

**文件**：`app/src/androidTest/java/com/echopod/presentation/feature/player/FullPlayerTest.kt`（新建，4 个）

```kotlin
package com.echopod.presentation.feature.player

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.domain.playback.model.PlayingContext
import com.echopod.domain.podcast.model.Episode
import com.echopod.testing.SampleNowPlaying
import com.echopod.testing.str
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class FullPlayerTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = PlayingContext(
        episode = Episode(
            id = SampleNowPlaying.episodeId, podcastId = SampleNowPlaying.podcastId,
            title = SampleNowPlaying.episodeTitle, publishedAt = Instant.EPOCH,
            durationMs = SampleNowPlaying.durationMs, audioUrl = "", number = 87,
        ),
        previousEpisodeId = "e86",
        nextEpisodeId = null,
    )

    private val events = mutableListOf<PlayerEvent>()

    private fun setPlayer(context: PlayingContext? = this.context) = rule.setContent {
        EchoPodTheme { FullPlayer(SampleNowPlaying, context, onEvent = { events += it }) }
    }

    @Test
    fun showsTitleSourceAndTimes() {
        setPlayer()

        rule.onNodeWithText(SampleNowPlaying.episodeTitle).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.player_source, "夜航电台", 87)).assertIsDisplayed()
        rule.onNodeWithText("23:00").assertIsDisplayed()                                   // 位置
        rule.onNodeWithText(str(R.string.player_remaining_time, "23:00")).assertIsDisplayed() // 剩余
    }

    @Test
    fun episodeButtons_enabledByNeighbours_andControlsSendEvents() {
        setPlayer()

        rule.onNodeWithContentDescription(str(R.string.player_previous)).assertIsEnabled().performClick()
        rule.onNodeWithContentDescription(str(R.string.player_next)).assertIsNotEnabled()
        rule.onNodeWithContentDescription(str(R.string.player_pause)).performClick()
        rule.onNodeWithContentDescription(str(R.string.player_seek_back, 15)).performClick()
        rule.onNodeWithContentDescription(str(R.string.player_seek_forward, 30)).performClick()
        rule.onNodeWithContentDescription(str(R.string.player_collapse)).performClick()

        assertEquals(
            listOf(PlayerEvent.Previous, PlayerEvent.TogglePlay, PlayerEvent.SeekBack, PlayerEvent.SeekForward, PlayerEvent.Close),
            events,
        )
    }

    @Test
    fun seekBar_ignoresPlaybackTicksDuringDrag_andSeeksOnceOnRelease() {
        val playing = mutableStateOf(SampleNowPlaying)
        rule.setContent {
            EchoPodTheme { FullPlayer(playing.value, context, onEvent = { events += it }) }
        }
        val bar = rule.onNodeWithContentDescription(str(R.string.player_seek_bar))
        bar.performTouchInput {
            down(center)
            moveTo(Offset(width * 0.65f, center.y))
            moveTo(Offset(width * 0.75f, center.y))
        }
        rule.runOnIdle {
            assertTrue(events.isEmpty())
            playing.value = SampleNowPlaying.copy(positionMs = 1_000)
        }
        rule.onNodeWithText("0:01").assertDoesNotExist()
        rule.runOnIdle { assertTrue(events.isEmpty()) }
        bar.performTouchInput { up() }
        rule.runOnIdle {
            val target = (events.single() as PlayerEvent.SeekTo).positionMs
            assertTrue(target in (SampleNowPlaying.durationMs * 7 / 10)..(SampleNowPlaying.durationMs * 8 / 10))
        }
    }

    @Test
    fun allControls_haveMinimumTouchTarget() {
        setPlayer()

        listOf(
            R.string.player_collapse, R.string.player_previous, R.string.player_next,
            R.string.player_pause, R.string.player_seek_bar,
        ).forEach { id ->
            rule.onNodeWithContentDescription(str(id))
                .assertWidthIsAtLeast(48.dp)
                .assertHeightIsAtLeast(48.dp)
        }
        rule.onNodeWithContentDescription(str(R.string.player_seek_back, 15)).assertWidthIsAtLeast(48.dp)
    }
}
```

**文件**：`app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt`（修改，+3）

```diff
@@ -1,8 +1,12 @@
 package com.echopod.presentation.shell
 
 import androidx.compose.runtime.Composable
+import androidx.compose.ui.geometry.Offset
+import androidx.compose.ui.semantics.SemanticsActions
+import androidx.compose.ui.semantics.getOrNull
 import androidx.compose.ui.test.DeviceConfigurationOverride
 import androidx.compose.ui.test.ForcedSize
+import androidx.compose.ui.test.SemanticsMatcher
 import androidx.compose.ui.test.assertIsDisplayed
 import androidx.compose.ui.test.assertIsSelected
 import androidx.compose.ui.test.junit4.StateRestorationTester
@@ -10,12 +14,16 @@
 import androidx.compose.ui.test.onNodeWithContentDescription
 import androidx.compose.ui.test.onNodeWithTag
 import androidx.compose.ui.test.onNodeWithText
+import androidx.compose.ui.test.onRoot
 import androidx.compose.ui.test.performClick
 import androidx.compose.ui.test.performScrollToIndex
+import androidx.compose.ui.test.performTouchInput
+import androidx.compose.ui.test.swipe
 import androidx.compose.ui.unit.DpSize
 import androidx.compose.ui.unit.dp
 import androidx.lifecycle.SavedStateHandle
 import androidx.lifecycle.viewmodel.compose.viewModel
+import androidx.test.espresso.Espresso
 import androidx.test.ext.junit.runners.AndroidJUnit4
 import com.echopod.R
 import com.echopod.core.adaptive.NavigationLayout
@@ -24,6 +32,7 @@
 import com.echopod.data.podcast.FakePodcastRepository
 import com.echopod.data.settings.FakeSettingsRepository
 import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
+import com.echopod.domain.playback.usecase.ObservePlayingContextUseCase
 import com.echopod.domain.playback.usecase.PlayEpisodeUseCase
 import com.echopod.domain.playback.usecase.RestoreLastPlayedUseCase
 import com.echopod.domain.playback.usecase.SeekPlaybackUseCase
@@ -49,6 +58,8 @@
 import com.echopod.presentation.navigation.rememberEchoPodAppState
 import com.echopod.testing.onNavItem
 import com.echopod.testing.str
+import org.junit.Assert.assertEquals
+import org.junit.Assert.assertTrue
 import org.junit.Rule
 import org.junit.Test
 import org.junit.runner.RunWith
@@ -137,7 +148,12 @@
                 ObserveContinueListeningUseCase(podcastRepository, podcastRepository),
                 repository,
             ),
+            observePlayingContext = ObservePlayingContextUseCase(repository, podcastRepository),
         )
+    }
+
+    private fun hasClickLabel(label: String) = SemanticsMatcher("click label = $label") {
+        it.config.getOrNull(SemanticsActions.OnClick)?.label == label
     }
 
     @Composable
@@ -213,6 +229,54 @@
     }
 
     @Test
+    fun miniPlayer_opensFullPlayer_backClosesIt() {
+        setApp()
+        val collapse = str(R.string.player_collapse)
+
+        // 标题和首页"继续收听"卡片相同，用迷你播放器的点击标签"打开播放器"定位
+        rule.onNode(hasClickLabel(str(R.string.player_open))).performClick()
+        rule.onNodeWithContentDescription(collapse).assertIsDisplayed()
+        rule.onNodeWithText(str(R.string.player_now_playing)).assertIsDisplayed()
+
+        Espresso.pressBack()                      // 系统返回：收起播放器，不离开首页
+        rule.onNodeWithContentDescription(collapse).assertDoesNotExist()
+        rule.onNavItem(home).assertIsSelected()
+    }
+
+    @Test
+    fun fullPlayer_followsFinger_shortDragReturns_longDragCloses() {
+        setApp()
+        rule.onNode(hasClickLabel(str(R.string.player_open))).performClick()
+        val collapse = rule.onNodeWithContentDescription(str(R.string.player_collapse))
+        fun top() = collapse.fetchSemanticsNode().boundsInRoot.top
+        val initial = top()
+        rule.onRoot().performTouchInput {
+            down(Offset(centerX, height * 0.2f))
+            moveTo(Offset(centerX, height * 0.25f), 150)
+            moveTo(Offset(centerX, height * 0.32f), 150)
+        }
+        assertTrue(top() > initial)
+        rule.onRoot().performTouchInput { advanceEventTime(200); up() }
+        assertEquals(initial, top(), 1f)
+
+        rule.onRoot().performTouchInput {
+            swipe(Offset(centerX, height * 0.2f), Offset(centerX, height * 0.65f), 700)
+        }
+        collapse.assertDoesNotExist()
+        rule.onNavItem(home).assertIsSelected()
+    }
+
+    @Test
+    fun fullPlayer_fastShortSwipeCloses() {
+        setApp()
+        rule.onNode(hasClickLabel(str(R.string.player_open))).performClick()
+        rule.onRoot().performTouchInput {
+            swipe(Offset(centerX, height * 0.2f), Offset(centerX, height * 0.4f), 90)
+        }
+        rule.onNodeWithContentDescription(str(R.string.player_collapse)).assertDoesNotExist()
+    }
+
+    @Test
     fun medium_usesRailFab_andShowsSkipButtons() {
         setApp(NavigationLayout.MediumRail)
 
```

**手势测试怎么读**

- `fullPlayer_followsFinger_shortDragReturns_longDragCloses` 用收起按钮的 `boundsInRoot.top` 观察整页位移。手指未松开时先断言按钮下移，停 200ms 再松手，确认回到初始位置（误差 ≤ 1px）。接着用 700ms 从屏高 20% 滑到 65%，确认播放器消失、首页仍选中。
- `fullPlayer_fastShortSwipeCloses` 用 90ms 从屏高 20% 滑到 40%，总距离只有 20%，单独验证速度达到阈值也能收起。

---

## Step 5：验证

### 5.1 自动化

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
```

只回归播放器和外壳时，指定模拟器序列号并运行这两个类（按 `adb devices` 的结果替换序列号）。

```bash
ANDROID_SERIAL=emulator-5558 ./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.echopod.presentation.shell.EchoPodAppTest,com.echopod.presentation.feature.player.FullPlayerTest
```

### 5.2 手动检查（模拟器，浅色 / 深色各一遍）

| # | 操作 | 预期 |
|---|---|---|
| 1 | Compact 首页点迷你播放器 | 播放器从底部滑上来，盖住底部导航栏；顶部"正在播放 / 节目名" |
| 2 | 拖动进度条到中间，停住不松手 | 左边时间跟着手指，右边剩余时间同步变化；松手后从这里播放 |
| 3 | 连点下一集直到最新一期 | 每次换成晚一期（有进度的从存档位置开始）；到最新一期时"下一集"变灰 |
| 4 | 系统返回 | 播放器收起，回到首页原来的滚动位置；再按返回才退出 App |
| 5 | 打开播放器后旋转、折叠 / 展开 | 播放器还开着，播放不中断 |
| 6 | 和 `08-全屏播放器.png` 对照 | 差异只有设计决定 4–6 列出的几项 |
| 7 | 从封面缓慢下拉约 10%，停住再松手 | 整页跟手下移，露出原页面，松手后回弹，播放继续 |
| 8 | 缓慢下拉超过 25% 后松手，再打开并快速短距离下甩 | 两次都从松手位置继续向下滑出，原页面滚动位置不变 |
| 9 | 下拉超过 25% 后快速上推，在仍有位移时松手 | 播放器回弹并保持打开 |
| 10 | 横屏滚到内容中部再下拉，随后横拖进度条 | 先滚回顶部，剩余下拉距离才移动整页。横拖只改变播放位置 |

---

## 测试数量变化

| 日期 | JVM 单测 | 设备测试 | 本日新增 |
|---|---|---|---|
| 周二 | 137 | 107 | — |
| 周三（按周二基线推算） | 140 | 114 | JVM 3（前后一期 2、外壳 +1）、设备 7（播放器 4、外壳 +3） |

表中按原排期基线计数。当前工作区的实际运行结果见文首，114 是预计用例数。

---

## 提交顺序一览

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `feat(playback):拖动进度与前后一期` | Step 1 | `assembleDebug` 通过 |
| 2 | `feat(player):全屏播放器` | Step 2、Step 3 | `assembleDebug`、`lintDebug` 通过；点迷你播放器能打开 |
| 3 | `test(player):全屏播放器测试` | Step 4 | 新增 3 个单测、7 个设备测试通过 |

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| `Slider` 自定义 thumb / track 是实验 API，升级 material3 后可能改签名 | 只在 `PlayerSeekBar` 一处使用；升级 Compose BOM 时先编这个文件 |
| 上一集 / 下一集按发布时间，和用户期待的"队列里的下一个"不一致 | 第 6 周有了队列后改为按队列，`PlayingContext` 的两个字段含义不变，界面不用改 |
| 节目单集很多（几百集）时每次换集重新排序 | 只在换集时算一次；几百条排序在毫秒级。第 6 周改按队列后不再需要 |

---

## 下一步（本文档之外）

周四：倍速、定时关闭；Medium 单栏放大、Expanded 左控制右页签；M3 验收。见 [week-05-playback-thursday.md](week-05-playback-thursday.md)。
