# EchoPod 编码步骤：第 5 周周四 · 倍速、定时关闭与大屏播放器 —— M3 能听验收

> 架构：Clean Architecture + MVVM ｜ 新增：`PlaybackSpeed`、`SleepTimer`、播放器三种排版（`PlayerLayout`）
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 5 周周四 · 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 4 第 6、7 项与验收 · 整体计划 [week-05-plan.md](week-05-plan.md)
>
> 前置文档：[week-05-playback-wednesday.md](week-05-playback-wednesday.md)
>
> **对照设计稿**：Compact [08-全屏播放器.png](../../EchoPod-设计稿/PNG/01-手机/08-全屏播放器.png)；Medium [10-播放器-竖向.png](../../EchoPod-设计稿/PNG/02-折叠屏/10-播放器-竖向.png)；Expanded [05-展开-横向播放器双栏.png](../../EchoPod-设计稿/PNG/02-折叠屏/05-展开-横向播放器双栏.png)。
>
> **验证情况**：2026-12-17 在临时 worktree 里接着周三的代码按本文完整试写了一遍，你的工作区没有改动。
> - `assembleDebug` 通过；`lintDebug` 没有错误（40 个警告，比第 4 周结束时的 45 个少 5 个，都是少了的 `UnusedResources`，没有新类型）。
> - `testDebugUnitTest` 共 **147** 个通过（周三 140 + 本文 7）。
> - `connectedDebugAndroidTest` 在 `Pixel_10_Pro_Fold` 模拟器（API 37）上 **114** 个全部通过（周三 111 + 本文 3）。
> - 手动检查和 M3 验收在同一台模拟器上做，导入真实播客 Up First from NPR（HTTPS）播放；结果见 Step 6.2、Step 7。**有一项未查明的异常**（Step 7 的问题 1）。

---

## 0. 现状与目标

**已完成（周一到周三）：** 真实播放、进度记忆、冷启动恢复、全屏播放器（Compact 排版）。播放速度固定 1.0（迷你播放器显示的倍速是真实值，但没有地方能改）；没有定时关闭；折叠屏展开后的全屏播放器还是手机排版。

**本日要做：**

1. domain：可选倍速、定时关闭的模型；改倍速并记住；播放 / 恢复时用记住的倍速（Step 1）。
2. data：播放器设倍速；仓库里计时（Step 2）。
3. 播放器界面：倍速、定时按钮；简介 / 章节 / 队列页签卡片；Medium、Expanded 两种排版（Step 3）。
4. 外壳：倍速、定时事件；按窗口宽度选排版（Step 4）。
5. 测试：JVM 7 个、设备 3 个（Step 5）。
6. **M3 能听**验收（Step 7）。

**不做：** 自定义倍速、定时"再延长 5 分钟"（设置页 / 打磨阶段）；章节内容（阶段 6，第 6 周）、队列内容（阶段 7，第 6 周）；半折叠的桌面 / 书本模式播放器（阶段 13）；快退 / 快进秒数读设置（设置页第 8–9 周）。

**完成标准：**

1. 点倍速按钮依次切换 1.0 → 1.2 → 1.5 → 1.8 → 2.0 → 0.8 → 1.0，迷你播放器副标题同步；换集、杀进程重开后还是这个倍速。
2. 定时 15 / 30 / 60 分钟到点暂停；"本集结束"在这一集播完时停，不会接着播别的；选"关闭定时"取消。
3. 折叠屏展开竖持（Medium）显示单栏放大排版，横持（Expanded）显示左控制右页签；三种排版之间切换时播放不中断，选中的页签不变。
4. 四个 Gradle 检查全部通过；M3 验收（Step 7）通过。

### 设计决定

| # | 决定 | 原因 |
|---|---|---|
| 1 | **倍速按钮点一下换一档**（1.0、1.2、1.5、1.8、2.0、0.8 循环），不弹菜单；可选值放在 domain 的 `PlaybackSpeed` | 设计稿的倍速是一个按钮；常用的几档点一两下就到。0.8 排在最后：从原速出发先往快调 |
| 2 | **倍速记进设置**（`AppSettings.defaultSpeed`，第 3 周就有这个字段）：`SetPlaybackSpeedUseCase` 同时改播放器和设置；`PlayEpisodeUseCase` 每次换集后再设一次；冷启动恢复时也设 | 播放服务被系统回收后，新建的 ExoPlayer 是 1.0 倍；只靠播放器自己记不住 |
| 3 | `PlaybackRepository.restore` 改为返回 `Boolean`（是否真的载入了），**载入了才恢复倍速** | 服务还在播、只是 Activity 重建时，不应该去动正在播的倍速 |
| 4 | **定时关闭在播放仓库里计时**（应用级作用域），不在 ViewModel 里 | 界面关掉、只剩通知栏在播时也要按时停；和周二写库同一个理由 |
| 5 | 按分钟的定时按**真实时间**倒数（暂停期间也在走），到点调用 `pause()`；新的设置覆盖旧的 | 大多数播客 App 的做法："30 分钟后关"指 30 分钟后的那个时刻。用协程 `delay` 计时，单测用虚拟时间快进 |
| 6 | "本集结束"：等到播放器**播完，或者换成了别的单集**就暂停；没有在播时选它等于关闭 | 第 6 周有自动播下一集后，要在下一集开始前停下；判断"换集"现在就写好 |
| 7 | 定时按钮显示**结束时刻**（"23:40 停"）或"本集结束"，不显示倒数 | 不用每秒重组；锁屏一会儿回来也一眼能看懂 |
| 8 | 定时选项用锚在按钮上的 `DropdownMenu`（底色 `card` 令牌），不用底部面板 | 只有 5 个短选项；底部面板在 Expanded 宽屏上很空 |
| 9 | **三种排版只看窗口宽度**：外壳把 `NavigationLayout` 换算成 `PlayerLayout`（Compact / Medium / Expanded），`FullPlayer` 只收参数 | AGENTS.md §4 断点规则；和导航形态用同一个判断，不会出现"导航是 Rail、播放器是手机排版"。参数化后 UI 测试可以直接指定排版 |
| 10 | **Medium**（10-播放器-竖向）：封面在左（40%）、标题在右；倍速 / 定时在左，三个控制按钮在**剩余宽度里居中**；下面页签卡片 | 设计稿把控制按钮整屏居中；定时开着时左边的按钮变宽，整屏居中会叠在一起 |
| 11 | **Expanded**（05-展开-横向播放器双栏）：左栏和 Compact 一样竖排（标题居中，封面最大 240dp），右栏页签卡片占满高度、内容在卡片里滚动；两栏各一半 | 和设计稿一致；左栏放不下 288dp 封面加整套控制 |
| 12 | **页签先画三个**：简介显示单集简介（RSS `summary`，第 3 周已经去掉 HTML），章节、队列显示空状态 | 路线图阶段 4 第 6 项："章节数据在阶段 6 完成前显示空状态"；第 6 周只往里填内容，排版不用再动 |
| 13 | 选中的页签用 `rememberSaveable` 存在 `FullPlayer` 这一层 | Medium ↔ Expanded（折叠屏转一下）两种排版共用，不会跳回"简介" |
| 14 | Medium / Expanded **不显示上一集 / 下一集**（`showEpisodeButtons = false`） | 设计稿两种大屏排版都没有；第 6 周由"队列"页签代替 |
| 15 | Compact 动作行只有倍速、定时两个（"1.2x / 倍速"、月亮 / "定时"），按钮至少 64×56dp | 下载、队列、简介依赖后面的阶段，按计划不画；两个按钮居中排开 |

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
│   │   │   ├── player/
│   │   │   │   ├── MediaControllerPlayer.kt
│   │   │   │   └── PlayerController.kt
│   │   │   ├── FakePlaybackRepository.kt
│   │   │   └── Media3PlaybackRepository.kt
│   │   ├── domain/playback/
│   │   │   ├── model/
│   │   │   │   ├── PlaybackSpeed.kt
│   │   │   │   └── SleepTimer.kt
│   │   │   ├── repository/
│   │   │   │   └── PlaybackRepository.kt
│   │   │   └── usecase/
│   │   │       ├── PlayEpisodeUseCase.kt
│   │   │       ├── RestoreLastPlayedUseCase.kt
│   │   │       ├── SetPlaybackSpeedUseCase.kt
│   │   │       └── SleepTimerUseCase.kt
│   │   └── presentation/
│   │       ├── feature/player/
│   │       │   ├── FullPlayer.kt
│   │       │   ├── PlayerActions.kt
│   │       │   ├── PlayerEvent.kt
│   │       │   └── PlayerInfoCard.kt
│   │       └── shell/
│   │           ├── EchoPodApp.kt
│   │           ├── MainShellUiState.kt
│   │           └── MainShellViewModel.kt
│   └── res/values/
│       └── strings.xml
└── test/java/com/echopod/
    ├── data/playback/
    │   ├── player/
    │   │   └── FakePlayerController.kt
    │   └── Media3PlaybackRepositoryTest.kt
    ├── domain/playback/usecase/
    │   └── PlaybackUseCasesTest.kt
    └── presentation/shell/
        └── MainShellViewModelTest.kt
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `PlaybackRepository.kt` | `app/src/main/java/com/echopod/domain/playback/repository/PlaybackRepository.kt` | `com.echopod.domain.playback.repository` | 修改 | Step 1 |
| `PlayEpisodeUseCase.kt` | `app/src/main/java/com/echopod/domain/playback/usecase/PlayEpisodeUseCase.kt` | `com.echopod.domain.playback.usecase` | 修改 | Step 1 |
| `RestoreLastPlayedUseCase.kt` | `app/src/main/java/com/echopod/domain/playback/usecase/RestoreLastPlayedUseCase.kt` | `com.echopod.domain.playback.usecase` | 修改 | Step 1 |
| `SleepTimer.kt` | `app/src/main/java/com/echopod/domain/playback/model/SleepTimer.kt` | `com.echopod.domain.playback.model` | 新建 | Step 1 |
| `PlaybackSpeed.kt` | `app/src/main/java/com/echopod/domain/playback/model/PlaybackSpeed.kt` | `com.echopod.domain.playback.model` | 新建 | Step 1 |
| `SetPlaybackSpeedUseCase.kt` | `app/src/main/java/com/echopod/domain/playback/usecase/SetPlaybackSpeedUseCase.kt` | `com.echopod.domain.playback.usecase` | 新建 | Step 1 |
| `SleepTimerUseCase.kt` | `app/src/main/java/com/echopod/domain/playback/usecase/SleepTimerUseCase.kt` | `com.echopod.domain.playback.usecase` | 新建 | Step 1 |
| `PlayerController.kt` | `app/src/main/java/com/echopod/data/playback/player/PlayerController.kt` | `com.echopod.data.playback.player` | 修改 | Step 2 |
| `MediaControllerPlayer.kt` | `app/src/main/java/com/echopod/data/playback/player/MediaControllerPlayer.kt` | `com.echopod.data.playback.player` | 修改 | Step 2 |
| `Media3PlaybackRepository.kt` | `app/src/main/java/com/echopod/data/playback/Media3PlaybackRepository.kt` | `com.echopod.data.playback` | 修改 | Step 2 |
| `FakePlaybackRepository.kt` | `app/src/main/java/com/echopod/data/playback/FakePlaybackRepository.kt` | `com.echopod.data.playback` | 修改 | Step 2 |
| `MainShellUiState.kt` | `app/src/main/java/com/echopod/presentation/shell/MainShellUiState.kt` | `com.echopod.presentation.shell` | 修改 | Step 4 |
| `MainShellViewModel.kt` | `app/src/main/java/com/echopod/presentation/shell/MainShellViewModel.kt` | `com.echopod.presentation.shell` | 修改 | Step 4 |
| `EchoPodApp.kt` | `app/src/main/java/com/echopod/presentation/shell/EchoPodApp.kt` | `com.echopod.presentation.shell` | 修改 | Step 4 |
| `strings.xml` | `app/src/main/res/values/strings.xml` | — | 修改 | Step 3 |
| `PlayerEvent.kt` | `app/src/main/java/com/echopod/presentation/feature/player/PlayerEvent.kt` | `com.echopod.presentation.feature.player` | 修改 | Step 3 |
| `FullPlayer.kt` | `app/src/main/java/com/echopod/presentation/feature/player/FullPlayer.kt` | `com.echopod.presentation.feature.player` | 修改 | Step 3 |
| `PlayerActions.kt` | `app/src/main/java/com/echopod/presentation/feature/player/PlayerActions.kt` | `com.echopod.presentation.feature.player` | 新建 | Step 3 |
| `PlayerInfoCard.kt` | `app/src/main/java/com/echopod/presentation/feature/player/PlayerInfoCard.kt` | `com.echopod.presentation.feature.player` | 新建 | Step 3 |
| `PlaybackUseCasesTest.kt` | `app/src/test/java/com/echopod/domain/playback/usecase/PlaybackUseCasesTest.kt` | `com.echopod.domain.playback.usecase` | 修改 | Step 5 |
| `Media3PlaybackRepositoryTest.kt` | `app/src/test/java/com/echopod/data/playback/Media3PlaybackRepositoryTest.kt` | `com.echopod.data.playback` | 修改 | Step 5 |
| `FakePlayerController.kt` | `app/src/test/java/com/echopod/data/playback/player/FakePlayerController.kt` | `com.echopod.data.playback.player` | 修改 | Step 5 |
| `MainShellViewModelTest.kt` | `app/src/test/java/com/echopod/presentation/shell/MainShellViewModelTest.kt` | `com.echopod.presentation.shell` | 修改 | Step 5 |
| `EchoPodAppTest.kt` | `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt` | `com.echopod.presentation.shell` | 修改 | Step 5 |
| `FullPlayerTest.kt` | `app/src/androidTest/java/com/echopod/presentation/feature/player/FullPlayerTest.kt` | `com.echopod.presentation.feature.player` | 修改 | Step 5 |

**为什么这样放：**

- **`PlaybackSpeed`、`SleepTimer` 在 `domain/playback/model/`**：可选倍速、定时的选项和状态是业务规则，界面和仓库都用。
- **`PlayerActions.kt`、`PlayerInfoCard.kt` 单独成文件**：三种排版都用倍速 / 定时按钮，两种大屏排版都用页签卡片；`FullPlayer.kt` 只负责摆放。

---

## Step 0：开工前

1. 周三的代码已合入：单测 140、设备测试 111 通过。
2. 打开三张设计稿对照。

---

## Step 1：domain

### 1.1 模型

**文件**：`app/src/main/java/com/echopod/domain/playback/model/PlaybackSpeed.kt`（新建）

```kotlin
package com.echopod.domain.playback.model

/**
 * 可选倍速。全屏播放器的倍速按钮每点一次换下一档，到头回到最慢的一档。
 * 0.8 放在最后：常用的是"原速往上调"，从 1.0 开始点一圈最后才到慢速。
 */
object PlaybackSpeed {
    val choices: List<Float> = listOf(1.0f, 1.2f, 1.5f, 1.8f, 2.0f, 0.8f)

    /** [current] 的下一档；不在列表里（以后设置页允许自定义）时回到 1.0。 */
    fun next(current: Float): Float {
        val index = choices.indexOfFirst { kotlin.math.abs(it - current) < 0.01f }
        return if (index < 0) choices.first() else choices[(index + 1) % choices.size]
    }
}
```

**文件**：`app/src/main/java/com/echopod/domain/playback/model/SleepTimer.kt`（新建）

```kotlin
package com.echopod.domain.playback.model

import java.time.Instant

/**
 * 定时关闭的当前状态（全屏播放器"定时"按钮显示它）。
 *
 * 计时按真实时间走：暂停期间也在倒数（和大多数播客 App 一样，"30 分钟后关"指的是 30 分钟后）。
 */
sealed interface SleepTimer {
    data object Off : SleepTimer

    /** 到 [endsAt] 时暂停。 */
    data class At(val endsAt: Instant) : SleepTimer

    /** 这一集播完（或换到别的单集）时暂停。 */
    data object EndOfEpisode : SleepTimer
}

/** 用户在"定时"菜单里的选择（路线图阶段 4 第 7 项基础版：15 / 30 / 60 分钟、本集结束）。 */
sealed interface SleepTimerOption {
    data object Off : SleepTimerOption

    data class Minutes(val minutes: Int) : SleepTimerOption

    data object EndOfEpisode : SleepTimerOption

    companion object {
        /** 菜单里的顺序。 */
        val choices: List<SleepTimerOption> = listOf(Off, Minutes(15), Minutes(30), Minutes(60), EndOfEpisode)
    }
}
```

### 1.2 仓库接口

**文件**：`app/src/main/java/com/echopod/domain/playback/repository/PlaybackRepository.kt`（修改）

```diff
@@ -1,6 +1,8 @@
 package com.echopod.domain.playback.repository
 
 import com.echopod.domain.playback.model.NowPlaying
+import com.echopod.domain.playback.model.SleepTimer
+import com.echopod.domain.playback.model.SleepTimerOption
 import com.echopod.domain.podcast.model.EpisodeWithPodcast
 import kotlinx.coroutines.flow.Flow
 
@@ -19,8 +21,10 @@
     /**
      * 冷启动恢复：把 [item] 载入播放器、停在 [startPositionMs]，**不播放**，也不预先缓冲。
      * 播放器里已经有内容（服务还在播，只是 Activity 重建了）时什么都不做。
+     *
+     * @return 是否真的载入了（周四：载入了才恢复倍速，不改正在播的倍速）。
      */
-    suspend fun restore(item: EpisodeWithPodcast, startPositionMs: Long)
+    suspend fun restore(item: EpisodeWithPodcast, startPositionMs: Long): Boolean
 
     /** 播放 / 暂停当前单集；播完时从头再播；没有内容时什么都不做。 */
     suspend fun togglePlayPause()
@@ -30,4 +34,13 @@
 
     /** 相对跳转 [seconds] 秒（负数为后退），限制在 0..时长 之间。 */
     suspend fun seekBy(seconds: Int)
+
+    /** 播放速度，换集后保持。 */
+    suspend fun setSpeed(speed: Float)
+
+    /** 定时关闭的状态；默认 [SleepTimer.Off]。 */
+    val sleepTimer: Flow<SleepTimer>
+
+    /** 设置或取消定时关闭；新的设置覆盖旧的。没有在播时选"本集结束"等于关闭。 */
+    suspend fun setSleepTimer(option: SleepTimerOption)
 }
```

### 1.3 UseCase

**文件**：`app/src/main/java/com/echopod/domain/playback/usecase/SetPlaybackSpeedUseCase.kt`（新建）

```kotlin
package com.echopod.domain.playback.usecase

import com.echopod.domain.playback.repository.PlaybackRepository
import com.echopod.domain.settings.repository.SettingsRepository
import javax.inject.Inject

/**
 * 改倍速，并记进设置（`AppSettings.defaultSpeed`）：换集、杀进程重开后还是这个倍速
 * （PlayEpisodeUseCase、RestoreLastPlayedUseCase 播放前都会应用它）。
 */
class SetPlaybackSpeedUseCase @Inject constructor(
    private val playback: PlaybackRepository,
    private val settings: SettingsRepository,
) {
    suspend operator fun invoke(speed: Float) {
        playback.setSpeed(speed)
        settings.update { it.copy(defaultSpeed = speed) }
    }
}
```

**文件**：`app/src/main/java/com/echopod/domain/playback/usecase/SleepTimerUseCase.kt`（新建）

```kotlin
package com.echopod.domain.playback.usecase

import com.echopod.domain.playback.model.SleepTimer
import com.echopod.domain.playback.model.SleepTimerOption
import com.echopod.domain.playback.repository.PlaybackRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/** 定时关闭：观察当前状态、设置 / 取消。计时由播放仓库负责（界面关了也要能停）。 */
class SleepTimerUseCase @Inject constructor(private val playback: PlaybackRepository) {
    operator fun invoke(): Flow<SleepTimer> = playback.sleepTimer

    suspend fun set(option: SleepTimerOption) = playback.setSleepTimer(option)
}
```

**文件**：`app/src/main/java/com/echopod/domain/playback/usecase/PlayEpisodeUseCase.kt`（修改）

```diff
@@ -2,6 +2,7 @@
 
 import com.echopod.domain.playback.repository.PlaybackRepository
 import com.echopod.domain.podcast.repository.EpisodeRepository
+import com.echopod.domain.settings.repository.SettingsRepository
 import kotlinx.coroutines.flow.first
 import javax.inject.Inject
 
@@ -9,12 +10,13 @@
  * 播放一集。所有"播放某一集"的入口（节目详情、首页最新更新、继续收听）都走这里。
  *
  * - 点的就是正在播的这一集：播放 / 暂停切换，不重新载入（不会跳回上次存的位置）；
- * - 换一集：有进度且没听完的，从上次的位置接着播；听完的、没听过的从头播；
+ * - 换一集：有进度且没听完的，从上次的位置接着播；听完的、没听过的从头播；用设置里的倍速；
  * - 单集不存在（已被删除）：什么都不做，返回 false。
  */
 class PlayEpisodeUseCase @Inject constructor(
     private val episodes: EpisodeRepository,
     private val playback: PlaybackRepository,
+    private val settings: SettingsRepository,
 ) {
     suspend operator fun invoke(episodeId: String): Boolean {
         if (playback.nowPlaying.first()?.episodeId == episodeId) {
@@ -25,6 +27,8 @@
         val progress = item.episode.progress
         val start = if (progress == null || progress.isCompleted) 0L else progress.positionMs
         playback.play(item, start)
+        // 播放服务被系统回收过的话，新建的播放器是 1.0 倍：每次换集都按设置再设一次
+        playback.setSpeed(settings.settings.first().defaultSpeed)
         return true
     }
 }
```

**文件**：`app/src/main/java/com/echopod/domain/playback/usecase/RestoreLastPlayedUseCase.kt`（修改）

```diff
@@ -2,6 +2,7 @@
 
 import com.echopod.domain.playback.repository.PlaybackRepository
 import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
+import com.echopod.domain.settings.repository.SettingsRepository
 import kotlinx.coroutines.flow.first
 import javax.inject.Inject
 
@@ -10,13 +11,17 @@
  *
  * "上次听的"和首页"继续收听"是同一集（最近收听、没听完、节目还在订阅中）：迷你播放器和卡片显示的一致，
  * 听完的单集不恢复。播放器里已经有内容时由仓库忽略。
+ * 真的载入了才把倍速恢复成设置里的 `defaultSpeed`（上次选的倍速）；服务还在播时不动它的倍速。
  */
 class RestoreLastPlayedUseCase @Inject constructor(
     private val continueListening: ObserveContinueListeningUseCase,
     private val playback: PlaybackRepository,
+    private val settings: SettingsRepository,
 ) {
     suspend operator fun invoke() {
         val item = continueListening().first() ?: return
-        playback.restore(item, item.episode.progress?.positionMs ?: 0L)
+        if (playback.restore(item, item.episode.progress?.positionMs ?: 0L)) {
+            playback.setSpeed(settings.settings.first().defaultSpeed)
+        }
     }
 }
```

---

## Step 2：data

### 2.1 播放器设倍速

**文件**：`app/src/main/java/com/echopod/data/playback/player/PlayerController.kt`（修改）

```diff
@@ -26,6 +26,8 @@
     suspend fun pause()
 
     suspend fun seekTo(positionMs: Long)
+
+    suspend fun setSpeed(speed: Float)
 }
 
 /**
```

**文件**：`app/src/main/java/com/echopod/data/playback/player/MediaControllerPlayer.kt`（修改）

```diff
@@ -78,6 +78,11 @@
     override suspend fun seekTo(positionMs: Long) = withController {
         seekTo(positionMs)
         publish(this)          // 暂停时拖动进度也要马上反映出来，不等下一次回调
+    }
+
+    override suspend fun setSpeed(speed: Float) = withController {
+        setPlaybackSpeed(speed)
+        publish(this)
     }
 
     /**
```

`setPlaybackSpeed` 只改速度、不改音调（Media3 的 `PlaybackParameters` 默认 `pitch = 1`），人声不会变尖。

### 2.2 仓库：倍速、定时、`restore` 的返回值

**文件**：`app/src/main/java/com/echopod/data/playback/Media3PlaybackRepository.kt`（修改）

```diff
@@ -6,13 +6,21 @@
 import com.echopod.data.playback.player.PlayerState
 import com.echopod.di.ApplicationScope
 import com.echopod.domain.playback.model.NowPlaying
+import com.echopod.domain.playback.model.SleepTimer
+import com.echopod.domain.playback.model.SleepTimerOption
 import com.echopod.domain.playback.repository.PlaybackRepository
 import com.echopod.domain.podcast.model.EpisodeWithPodcast
 import com.echopod.domain.podcast.repository.EpisodeRepository
 import kotlinx.coroutines.CancellationException
 import kotlinx.coroutines.CoroutineScope
+import kotlinx.coroutines.Job
+import kotlinx.coroutines.delay
 import kotlinx.coroutines.flow.Flow
+import kotlinx.coroutines.flow.MutableStateFlow
+import kotlinx.coroutines.flow.StateFlow
+import kotlinx.coroutines.flow.asStateFlow
 import kotlinx.coroutines.flow.distinctUntilChanged
+import kotlinx.coroutines.flow.first
 import kotlinx.coroutines.flow.map
 import kotlinx.coroutines.launch
 import java.time.Clock
@@ -26,14 +34,20 @@
  *
  * 进度持久化：创建时在 [scope]（应用级，活到进程结束）里一直收集播放器状态，按 [PlaybackProgressTracker]
  * 的规则写库。界面关掉、只剩通知栏在播时也照常写。
+ *
+ * 定时关闭也在 [scope] 里计时（周四），原因相同：界面关了也要按时停。
  */
 @Singleton
 class Media3PlaybackRepository @Inject constructor(
     private val player: PlayerController,
     private val episodes: EpisodeRepository,
     private val clock: Clock,
-    @ApplicationScope scope: CoroutineScope,
+    @ApplicationScope private val scope: CoroutineScope,
 ) : PlaybackRepository {
+
+    private val _sleepTimer = MutableStateFlow<SleepTimer>(SleepTimer.Off)
+    override val sleepTimer: StateFlow<SleepTimer> = _sleepTimer.asStateFlow()
+    private var sleepTimerJob: Job? = null
 
     init {
         val tracker = PlaybackProgressTracker()
@@ -60,9 +74,8 @@
         player.setMedia(item.toPlayerMedia(), startPositionMs, playWhenReady = true)
     }
 
-    override suspend fun restore(item: EpisodeWithPodcast, startPositionMs: Long) {
+    override suspend fun restore(item: EpisodeWithPodcast, startPositionMs: Long): Boolean =
         player.loadIfEmpty(item.toPlayerMedia(), startPositionMs)
-    }
 
     override suspend fun togglePlayPause() {
         val state = player.state.value
@@ -87,6 +100,42 @@
 
     override suspend fun seekBy(seconds: Int) {
         seekTo(player.state.value.positionMs + seconds * 1_000L)
+    }
+
+    override suspend fun setSpeed(speed: Float) {
+        player.setSpeed(speed)
+    }
+
+    /**
+     * - 按分钟：[delay] 到点后暂停（用协程计时而不是读 [clock]，单测可以用虚拟时间快进）；显示用的结束时刻来自 [clock]；
+     * - 本集结束：等到播放器播完，或者换成了别的单集（第 6 周自动播下一集时，在下一集开始前停下）。
+     */
+    override suspend fun setSleepTimer(option: SleepTimerOption) {
+        sleepTimerJob?.cancel()
+        sleepTimerJob = null
+        val episodeId = player.state.value.media?.episodeId
+        when {
+            option is SleepTimerOption.Minutes -> {
+                _sleepTimer.value = SleepTimer.At(clock.instant().plusSeconds(option.minutes * 60L))
+                sleepTimerJob = scope.launch {
+                    delay(option.minutes * 60_000L)
+                    fireSleepTimer()
+                }
+            }
+            option is SleepTimerOption.EndOfEpisode && episodeId != null -> {
+                _sleepTimer.value = SleepTimer.EndOfEpisode
+                sleepTimerJob = scope.launch {
+                    player.state.first { it.isEnded || it.media?.episodeId != episodeId }
+                    fireSleepTimer()
+                }
+            }
+            else -> _sleepTimer.value = SleepTimer.Off
+        }
+    }
+
+    private suspend fun fireSleepTimer() {
+        player.pause()
+        _sleepTimer.value = SleepTimer.Off
     }
 }
 
```

**文件**：`app/src/main/java/com/echopod/data/playback/FakePlaybackRepository.kt`（修改）

```diff
@@ -1,6 +1,8 @@
 package com.echopod.data.playback
 
 import com.echopod.domain.playback.model.NowPlaying
+import com.echopod.domain.playback.model.SleepTimer
+import com.echopod.domain.playback.model.SleepTimerOption
 import com.echopod.domain.playback.repository.PlaybackRepository
 import com.echopod.domain.podcast.model.EpisodeWithPodcast
 import kotlinx.coroutines.flow.Flow
@@ -20,6 +22,22 @@
 
     override val nowPlaying: Flow<NowPlaying?> = _nowPlaying.asStateFlow()
 
+    private val _sleepTimer = MutableStateFlow<SleepTimer>(SleepTimer.Off)
+    override val sleepTimer: Flow<SleepTimer> = _sleepTimer.asStateFlow()
+
+    /** 不计时，只记下选择：按分钟的结束时刻固定写成 [java.time.Instant.EPOCH] 之后 N 分钟。 */
+    override suspend fun setSleepTimer(option: SleepTimerOption) {
+        _sleepTimer.value = when (option) {
+            SleepTimerOption.Off -> SleepTimer.Off
+            SleepTimerOption.EndOfEpisode -> SleepTimer.EndOfEpisode
+            is SleepTimerOption.Minutes -> SleepTimer.At(java.time.Instant.EPOCH.plusSeconds(option.minutes * 60L))
+        }
+    }
+
+    override suspend fun setSpeed(speed: Float) {
+        _nowPlaying.update { it?.copy(speed = speed) }
+    }
+
     override suspend fun play(item: EpisodeWithPodcast, startPositionMs: Long) {
         _nowPlaying.value = NowPlaying(
             episodeId = item.episode.id,
@@ -34,10 +52,11 @@
         )
     }
 
-    override suspend fun restore(item: EpisodeWithPodcast, startPositionMs: Long) {
-        if (_nowPlaying.value != null) return
+    override suspend fun restore(item: EpisodeWithPodcast, startPositionMs: Long): Boolean {
+        if (_nowPlaying.value != null) return false
         play(item, startPositionMs)
         _nowPlaying.update { it?.copy(isPlaying = false) }
+        return true
     }
 
     override suspend fun togglePlayPause() {
```

---

## Step 3：播放器界面

### 3.1 文案与事件

**文件**：`app/src/main/res/values/strings.xml`（修改）

```diff
@@ -164,4 +164,19 @@
     <string name="player_seek_bar">播放进度</string>
     <string name="player_remaining_time">-%1$s</string>
 
+    <!-- 全屏播放器：倍速、定时、页签（第 5 周周四） -->
+    <string name="player_speed">倍速</string>
+    <string name="player_speed_value">%1$sx</string>
+    <string name="player_speed_description">播放速度 %1$s 倍，点按切换</string>
+    <string name="player_sleep_timer">定时</string>
+    <string name="player_sleep_timer_until">%1$s 停</string>
+    <string name="player_sleep_timer_end_of_episode">本集结束</string>
+    <string name="player_sleep_timer_off">关闭定时</string>
+    <string name="player_sleep_timer_minutes">%1$d 分钟</string>
+    <string name="player_tab_summary">简介</string>
+    <string name="player_tab_chapters">章节</string>
+    <string name="player_tab_queue">队列</string>
+    <string name="player_summary_empty">这一期没有简介</string>
+    <string name="player_chapters_empty">这一期没有章节信息</string>
+    <string name="player_queue_empty">播放队列还是空的</string>
 </resources>
```

**文件**：`app/src/main/java/com/echopod/presentation/feature/player/PlayerEvent.kt`（修改）

```diff
@@ -1,4 +1,6 @@
 package com.echopod.presentation.feature.player
+
+import com.echopod.domain.playback.model.SleepTimerOption
 
 /** 全屏播放器的用户操作。外壳（EchoPodApp）把它们转成 MainShellEvent。 */
 sealed interface PlayerEvent {
@@ -17,4 +19,10 @@
     data object Previous : PlayerEvent
 
     data object Next : PlayerEvent
+
+    /** 倍速按钮：换下一档。 */
+    data object CycleSpeed : PlayerEvent
+
+    /** 定时菜单里选了一项。 */
+    data class SetSleepTimer(val option: SleepTimerOption) : PlayerEvent
 }
```

### 3.2 倍速、定时按钮

**文件**：`app/src/main/java/com/echopod/presentation/feature/player/PlayerActions.kt`（新建）

```kotlin
package com.echopod.presentation.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.domain.playback.model.SleepTimer
import com.echopod.domain.playback.model.SleepTimerOption
import com.echopod.presentation.shell.formatSpeed
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 倍速、定时两个按钮的样式。
 * - [Labeled]：Compact，上面是"1.2x"或月亮图标、下面一行小字（08-全屏播放器）；
 * - [Pill]：Medium / Expanded，48dp 高的圆角按钮（10-播放器-竖向、05-展开-横向播放器双栏）。
 */
internal enum class PlayerActionStyle { Labeled, Pill }

/**
 * 倍速 + 定时（路线图阶段 4 第 6、7 项）。下载、队列、简介、收藏要等后面的阶段，先不画。
 *
 * - 倍速：点一下换下一档（1.0 → 1.2 → 1.5 → 1.8 → 2.0 → 0.8 → 1.0），不弹菜单：最常用的几档点一两下就到；
 * - 定时：点开菜单选 关闭 / 15 / 30 / 60 分钟 / 本集结束。开着时按钮显示"23:40 停"或"本集结束"，
 *   显示结束时刻而不是倒数：不用每秒重组，锁屏回来一眼也能看懂。
 */
@Composable
internal fun PlayerActions(
    speed: Float,
    sleepTimer: SleepTimer,
    onEvent: (PlayerEvent) -> Unit,
    style: PlayerActionStyle,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(if (style == PlayerActionStyle.Labeled) 32.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpeedButton(speed = speed, style = style, onClick = { onEvent(PlayerEvent.CycleSpeed) })
        SleepTimerButton(
            sleepTimer = sleepTimer,
            style = style,
            onSelect = { onEvent(PlayerEvent.SetSleepTimer(it)) },
        )
    }
}

@Composable
private fun SpeedButton(speed: Float, style: PlayerActionStyle, onClick: () -> Unit) {
    val colors = EchoPodTheme.colors
    val value = stringResource(R.string.player_speed_value, formatSpeed(speed))
    val description = stringResource(R.string.player_speed_description, formatSpeed(speed))
    ActionButton(
        style = style,
        description = description,
        onClick = onClick,
        label = stringResource(R.string.player_speed),
    ) {
        Text(
            text = value,
            style = if (style == PlayerActionStyle.Labeled) {
                EchoPodTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            } else {
                EchoPodTheme.typography.labelLarge
            },
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun SleepTimerButton(sleepTimer: SleepTimer, style: PlayerActionStyle, onSelect: (SleepTimerOption) -> Unit) {
    val colors = EchoPodTheme.colors
    var menuOpen by remember { mutableStateOf(false) }
    val state = sleepTimerLabel(sleepTimer)
    val title = stringResource(R.string.player_sleep_timer)
    Box {
        ActionButton(
            style = style,
            description = if (state != null) "$title：$state" else title,
            onClick = { menuOpen = true },
            label = state ?: title,
            labelActive = state != null,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    painterResource(R.drawable.ic_timer),
                    contentDescription = null,
                    tint = if (state != null) colors.brand else colors.textPrimary,
                    modifier = Modifier.size(24.dp),
                )
                // 圆角按钮没有下面那行小字，开着定时把状态写在图标右边
                if (style == PlayerActionStyle.Pill && state != null) {
                    Text(state, style = EchoPodTheme.typography.labelMedium, color = colors.brand)
                }
            }
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            containerColor = colors.card,
        ) {
            SleepTimerOption.choices.forEach { option ->
                DropdownMenuItem(
                    text = { Text(sleepTimerOptionLabel(option), style = EchoPodTheme.typography.bodyLarge) },
                    onClick = {
                        menuOpen = false
                        onSelect(option)
                    },
                    colors = MenuDefaults.itemColors(textColor = colors.textPrimary),
                )
            }
        }
    }
}

/**
 * 两种样式共用的按钮外壳：至少 48×48dp 的点按区域，整体一个无障碍节点（读 [description]）。
 *
 * @param label 只在 [PlayerActionStyle.Labeled] 下显示的那行小字。
 */
@Composable
private fun ActionButton(
    style: PlayerActionStyle,
    description: String,
    onClick: () -> Unit,
    label: String,
    labelActive: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colors = EchoPodTheme.colors
    val semantics = Modifier.clearAndSetSemantics {
        contentDescription = description
        role = Role.Button
    }
    when (style) {
        PlayerActionStyle.Labeled -> Column(
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .then(semantics)
                .defaultMinSize(minWidth = 64.dp, minHeight = 56.dp)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) { content() }
            Text(
                text = label,
                style = EchoPodTheme.typography.bodySmall,
                color = if (labelActive) colors.brand else colors.textSecondary,
            )
        }
        PlayerActionStyle.Pill -> Box(
            Modifier
                .clip(RoundedCornerShape(24.dp))
                .background(colors.card)
                .clickable(onClick = onClick)
                .then(semantics)
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}

/** 定时开着时的状态文字（"23:40 停" / "本集结束"）；关着时为 null。 */
@Composable
private fun sleepTimerLabel(sleepTimer: SleepTimer): String? = when (sleepTimer) {
    SleepTimer.Off -> null
    SleepTimer.EndOfEpisode -> stringResource(R.string.player_sleep_timer_end_of_episode)
    is SleepTimer.At -> stringResource(
        R.string.player_sleep_timer_until,
        EndTimeFormatter.format(sleepTimer.endsAt.atZone(ZoneId.systemDefault())),
    )
}

@Composable
private fun sleepTimerOptionLabel(option: SleepTimerOption): String = when (option) {
    SleepTimerOption.Off -> stringResource(R.string.player_sleep_timer_off)
    SleepTimerOption.EndOfEpisode -> stringResource(R.string.player_sleep_timer_end_of_episode)
    is SleepTimerOption.Minutes -> stringResource(R.string.player_sleep_timer_minutes, option.minutes)
}

private val EndTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
```

`formatSpeed` 是第 1 周迷你播放器的函数（`presentation/shell/MiniPlayerText.kt`，`internal`），同一模块直接用，两处显示一致。

### 3.3 页签卡片

**文件**：`app/src/main/java/com/echopod/presentation/feature/player/PlayerInfoCard.kt`（新建）

```kotlin
package com.echopod.presentation.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme

/** Medium / Expanded 播放器下方（右侧）卡片的三个页签。 */
internal enum class PlayerTab(val labelRes: Int) {
    Summary(R.string.player_tab_summary),
    Chapters(R.string.player_tab_chapters),
    Queue(R.string.player_tab_queue),
}

/**
 * 简介 / 章节 / 队列 卡片（10-播放器-竖向、05-展开-横向播放器双栏）。
 *
 * 本周只有简介有内容（单集的 `summary`）；章节（阶段 6）、队列（阶段 7）先显示空状态，
 * 页签先画出来：路线图要求 Expanded 是"左控制、右 Tab"，第 6 周只需要往里填内容。
 *
 * 选中的页签由调用方保存（FullPlayer 用 rememberSaveable），Medium ↔ Expanded 切换时不会跳回简介。
 *
 * @param fillHeight Expanded 右栏：卡片占满高度，内容在卡片里滚动；Medium 卡片跟着整页滚动。
 */
@Composable
internal fun PlayerInfoCard(
    summary: String?,
    selected: PlayerTab,
    onSelect: (PlayerTab) -> Unit,
    modifier: Modifier = Modifier,
    fillHeight: Boolean = false,
) {
    val colors = EchoPodTheme.colors
    Column(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .background(colors.card)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PlayerTabRow(selected = selected, onSelect = onSelect)
        val content = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .let { if (fillHeight) it.weight(1f).verticalScroll(rememberScrollState()) else it }
        Box(content) {
            when (selected) {
                PlayerTab.Summary ->
                    if (summary.isNullOrBlank()) {
                        EmptyText(stringResource(R.string.player_summary_empty))
                    } else {
                        Text(summary, style = EchoPodTheme.typography.bodyLarge, color = colors.textPrimary)
                    }
                PlayerTab.Chapters -> EmptyText(stringResource(R.string.player_chapters_empty))
                PlayerTab.Queue -> EmptyText(stringResource(R.string.player_queue_empty))
            }
        }
    }
}

/** 分段页签：底色 `container`，选中的一段 `brandContainer`。每段 48dp 高。 */
@Composable
private fun PlayerTabRow(selected: PlayerTab, onSelect: (PlayerTab) -> Unit) {
    val colors = EchoPodTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(colors.container)
            .padding(4.dp)
            .selectableGroup(),
    ) {
        PlayerTab.entries.forEach { tab ->
            val isSelected = tab == selected
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (isSelected) colors.brandContainer else colors.container)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(tab) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(tab.labelRes),
                    style = if (isSelected) EchoPodTheme.typography.titleSmall else EchoPodTheme.typography.bodyLarge,
                    color = if (isSelected) colors.onBrandContainer else colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun EmptyText(text: String) {
    Text(
        text = text,
        style = EchoPodTheme.typography.bodyMedium,
        color = EchoPodTheme.colors.textSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
    )
}
```

### 3.4 三种排版

**文件**：`app/src/main/java/com/echopod/presentation/feature/player/FullPlayer.kt`（修改：拆成三个排版函数，`PlayerTopBar`、`PlayerTitle` 不变）

```diff
@@ -2,11 +2,13 @@
 
 import androidx.compose.foundation.background
 import androidx.compose.foundation.layout.Arrangement
+import androidx.compose.foundation.layout.Box
 import androidx.compose.foundation.layout.Column
 import androidx.compose.foundation.layout.Row
 import androidx.compose.foundation.layout.Spacer
 import androidx.compose.foundation.layout.WindowInsets
 import androidx.compose.foundation.layout.aspectRatio
+import androidx.compose.foundation.layout.fillMaxHeight
 import androidx.compose.foundation.layout.fillMaxSize
 import androidx.compose.foundation.layout.fillMaxWidth
 import androidx.compose.foundation.layout.padding
@@ -21,6 +23,10 @@
 import androidx.compose.material3.IconButtonDefaults
 import androidx.compose.material3.Text
 import androidx.compose.runtime.Composable
+import androidx.compose.runtime.getValue
+import androidx.compose.runtime.mutableStateOf
+import androidx.compose.runtime.saveable.rememberSaveable
+import androidx.compose.runtime.setValue
 import androidx.compose.ui.Alignment
 import androidx.compose.ui.Modifier
 import androidx.compose.ui.layout.layout
@@ -39,20 +45,35 @@
 import com.echopod.core.designsystem.theme.EchoPodTheme
 import com.echopod.domain.playback.model.NowPlaying
 import com.echopod.domain.playback.model.PlayingContext
+import com.echopod.domain.playback.model.SleepTimer
 
 /** 封面最大边长（Player.dc.html 288）；窄屏按宽度缩小。 */
 private val CoverMaxSize = 288.dp
 
+/** Expanded 左栏封面最大边长（05-展开-横向播放器双栏，左栏放不下 288 的封面加整套控制）。 */
+private val ExpandedCoverMaxSize = 240.dp
+
 /**
- * 全屏播放器（无状态），外壳级覆盖层里显示（路线图 §3.2）。设计稿 08-全屏播放器、Player.dc.html。
+ * 全屏播放器的三种排版，由窗口宽度决定（外壳把 NavigationLayout 换算过来）：
+ * Compact（< 600dp）单栏；Medium（600–839dp）单栏放大；Expanded（≥ 840dp）左控制右页签。
+ */
+enum class PlayerLayout { Compact, Medium, Expanded }
+
+/**
+ * 全屏播放器（无状态），外壳级覆盖层里显示（路线图 §3.2）。设计稿 08-全屏播放器、Player.dc.html，
+ * 折叠屏 10-播放器-竖向、05-展开-横向播放器双栏。
  *
- * 从上到下：收起 + "正在播放 / 节目名" → 封面 → 标题、"节目 · 第 N 期" → 进度条 → 五个控制按钮。
- * 和设计稿的差别（第 5 周周三决定）：
+ * Compact 从上到下：收起 + "正在播放 / 节目名" → 封面 → 标题、"节目 · 第 N 期" → 进度条 → 五个控制按钮 → 倍速、定时。
+ * 和设计稿的差别（第 5 周周三、周四决定）：
  * - 背景用 `container` 令牌、按钮用 `inkButton`，不是封面取色的深蓝渐变（取色在阶段 15）；
  * - 顶部第二行是节目名，不是"来自 播放队列"（队列在第 6 周）；右上"更多"不画；
- * - 收藏、下载、队列、简介、"接下来"这些依赖后面阶段的入口先不画（不画点了没反应的按钮）；倍速、定时在周四加。
+ * - 收藏、下载、队列、简介、"接下来"这些依赖后面阶段的入口先不画（不画点了没反应的按钮）；
+ * - Medium / Expanded 和设计稿一样没有上一集 / 下一集按钮（第 6 周由"队列"页签代替）。
  *
  * 内容可以竖向滚动：横屏手机、分屏时高度不够也能操作到下面的按钮。
+ *
+ * @param sleepTimer 定时关闭的状态，显示在"定时"按钮上。
+ * @param layout 由外壳按窗口宽度给出；默认 Compact。
  */
 @Composable
 fun FullPlayer(
@@ -60,13 +81,35 @@
     context: PlayingContext?,
     onEvent: (PlayerEvent) -> Unit,
     modifier: Modifier = Modifier,
+    sleepTimer: SleepTimer = SleepTimer.Off,
+    layout: PlayerLayout = PlayerLayout.Compact,
 ) {
-    val colors = EchoPodTheme.colors
-    Column(
+    // 选中的页签放在这一层：Medium ↔ Expanded（折叠屏旋转）时两种排版共用，不会跳回简介
+    var tab by rememberSaveable { mutableStateOf(PlayerTab.Summary) }
+    Box(
         modifier
             .fillMaxSize()
-            .background(colors.container)
-            .windowInsetsPadding(WindowInsets.safeDrawing)
+            .background(EchoPodTheme.colors.container)
+            .windowInsetsPadding(WindowInsets.safeDrawing),
+    ) {
+        when (layout) {
+            PlayerLayout.Compact -> CompactPlayer(nowPlaying, context, sleepTimer, onEvent)
+            PlayerLayout.Medium -> MediumPlayer(nowPlaying, context, sleepTimer, tab, { tab = it }, onEvent)
+            PlayerLayout.Expanded -> ExpandedPlayer(nowPlaying, context, sleepTimer, tab, { tab = it }, onEvent)
+        }
+    }
+}
+
+@Composable
+private fun CompactPlayer(
+    nowPlaying: NowPlaying,
+    context: PlayingContext?,
+    sleepTimer: SleepTimer,
+    onEvent: (PlayerEvent) -> Unit,
+) {
+    Column(
+        Modifier
+            .fillMaxSize()
             .verticalScroll(rememberScrollState())
             .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
     ) {
@@ -95,6 +138,144 @@
             hasNext = context?.nextEpisodeId != null,
             onEvent = onEvent,
             modifier = Modifier.padding(top = 14.dp),
+        )
+        PlayerActions(
+            speed = nowPlaying.speed,
+            sleepTimer = sleepTimer,
+            onEvent = onEvent,
+            style = PlayerActionStyle.Labeled,
+            modifier = Modifier
+                .padding(top = 20.dp)
+                .align(Alignment.CenterHorizontally),
+        )
+    }
+}
+
+/**
+ * Medium（10-播放器-竖向）：封面在左、标题在右；进度条；左边倍速 / 定时、中间三个控制按钮；下面页签卡片。
+ * 控制按钮在倍速 / 定时右侧的剩余宽度里居中（不是整屏居中）：定时开着时按钮变宽，不会和控制按钮叠在一起。
+ */
+@Composable
+private fun MediumPlayer(
+    nowPlaying: NowPlaying,
+    context: PlayingContext?,
+    sleepTimer: SleepTimer,
+    tab: PlayerTab,
+    onTabSelect: (PlayerTab) -> Unit,
+    onEvent: (PlayerEvent) -> Unit,
+) {
+    Column(
+        Modifier
+            .fillMaxSize()
+            .verticalScroll(rememberScrollState())
+            .padding(start = 28.dp, end = 28.dp, top = 16.dp, bottom = 24.dp),
+    ) {
+        PlayerTopBar(podcastTitle = nowPlaying.podcastTitle, onClose = { onEvent(PlayerEvent.Close) })
+        Row(Modifier.padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
+            PodcastCover(
+                title = nowPlaying.podcastTitle,
+                artworkUrl = nowPlaying.artworkUrl,
+                cornerRadius = 20.dp,
+                modifier = Modifier
+                    .weight(0.4f)
+                    .aspectRatio(1f),
+            )
+            Spacer(Modifier.size(28.dp))
+            PlayerTitle(nowPlaying, context, Modifier.weight(0.6f))
+        }
+        PlayerSeekBar(
+            positionMs = nowPlaying.positionMs,
+            durationMs = nowPlaying.durationMs,
+            onSeekTo = { onEvent(PlayerEvent.SeekTo(it)) },
+            modifier = Modifier.padding(top = 24.dp),
+        )
+        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
+            PlayerActions(nowPlaying.speed, sleepTimer, onEvent, PlayerActionStyle.Pill)
+            PlayerControls(
+                isPlaying = nowPlaying.isPlaying,
+                hasPrevious = false,
+                hasNext = false,
+                onEvent = onEvent,
+                showEpisodeButtons = false,
+                modifier = Modifier.weight(1f),
+            )
+        }
+        PlayerInfoCard(
+            summary = context?.episode?.summary,
+            selected = tab,
+            onSelect = onTabSelect,
+            modifier = Modifier
+                .padding(top = 24.dp)
+                .fillMaxWidth(),
+        )
+    }
+}
+
+/**
+ * Expanded（05-展开-横向播放器双栏）：左栏和 Compact 一样竖排（标题居中、没有上一集 / 下一集、倍速定时在最下面），
+ * 右栏是占满高度的页签卡片。两栏各占一半。
+ */
+@Composable
+private fun ExpandedPlayer(
+    nowPlaying: NowPlaying,
+    context: PlayingContext?,
+    sleepTimer: SleepTimer,
+    tab: PlayerTab,
+    onTabSelect: (PlayerTab) -> Unit,
+    onEvent: (PlayerEvent) -> Unit,
+) {
+    Row(Modifier.fillMaxSize().padding(16.dp)) {
+        Column(
+            Modifier
+                .weight(1f)
+                .fillMaxHeight()
+                .verticalScroll(rememberScrollState())
+                .padding(horizontal = 20.dp),
+            horizontalAlignment = Alignment.CenterHorizontally,
+        ) {
+            PlayerTopBar(podcastTitle = nowPlaying.podcastTitle, onClose = { onEvent(PlayerEvent.Close) })
+            PodcastCover(
+                title = nowPlaying.podcastTitle,
+                artworkUrl = nowPlaying.artworkUrl,
+                cornerRadius = 20.dp,
+                modifier = Modifier
+                    .padding(top = 16.dp)
+                    .widthIn(max = ExpandedCoverMaxSize)
+                    .fillMaxWidth()
+                    .aspectRatio(1f),
+            )
+            PlayerTitle(nowPlaying, context, Modifier.padding(top = 24.dp), textAlign = TextAlign.Center)
+            PlayerSeekBar(
+                positionMs = nowPlaying.positionMs,
+                durationMs = nowPlaying.durationMs,
+                onSeekTo = { onEvent(PlayerEvent.SeekTo(it)) },
+                modifier = Modifier.padding(top = 16.dp),
+            )
+            PlayerControls(
+                isPlaying = nowPlaying.isPlaying,
+                hasPrevious = false,
+                hasNext = false,
+                onEvent = onEvent,
+                showEpisodeButtons = false,
+                modifier = Modifier.padding(top = 8.dp),
+            )
+            PlayerActions(
+                speed = nowPlaying.speed,
+                sleepTimer = sleepTimer,
+                onEvent = onEvent,
+                style = PlayerActionStyle.Pill,
+                modifier = Modifier.padding(top = 16.dp),
+            )
+        }
+        Spacer(Modifier.size(24.dp))
+        PlayerInfoCard(
+            summary = context?.episode?.summary,
+            selected = tab,
+            onSelect = onTabSelect,
+            fillHeight = true,
+            modifier = Modifier
+                .weight(1f)
+                .fillMaxHeight(),
         )
     }
 }
@@ -205,3 +386,15 @@
 private fun FullPlayerDarkPreview() {
     EchoPodTheme(darkTheme = true) { FullPlayer(PreviewNowPlaying, null, {}) }
 }
+
+@Preview(name = "FullPlayer · Medium", widthDp = 704, heightDp = 840)
+@Composable
+private fun FullPlayerMediumPreview() {
+    EchoPodTheme(darkTheme = false) { FullPlayer(PreviewNowPlaying, null, {}, layout = PlayerLayout.Medium) }
+}
+
+@Preview(name = "FullPlayer · Expanded", widthDp = 840, heightDp = 704)
+@Composable
+private fun FullPlayerExpandedPreview() {
+    EchoPodTheme(darkTheme = true) { FullPlayer(PreviewNowPlaying, null, {}, layout = PlayerLayout.Expanded) }
+}
```

---

## Step 4：外壳

**文件**：`app/src/main/java/com/echopod/presentation/shell/MainShellUiState.kt`（修改）

```diff
@@ -3,6 +3,8 @@
 import androidx.compose.runtime.Immutable
 import com.echopod.domain.playback.model.NowPlaying
 import com.echopod.domain.playback.model.PlayingContext
+import com.echopod.domain.playback.model.SleepTimer
+import com.echopod.domain.playback.model.SleepTimerOption
 
 /**
  * 应用外壳的 UI 状态（不可变）。
@@ -16,6 +18,7 @@
  * @property isPlayerExpanded 全屏播放器是否打开（存在 SavedStateHandle：旋转、折叠展开后还开着）。
  *   没有在播（[nowPlaying] 为 null）时即使为 true 也不显示。
  * @property playingContext 正在播的单集详情和上一集 / 下一集，全屏播放器用。
+ * @property sleepTimer 定时关闭的状态，全屏播放器"定时"按钮显示。
  */
 @Immutable
 data class MainShellUiState(
@@ -24,6 +27,7 @@
     val notificationPermissionAsked: Boolean = false,
     val isPlayerExpanded: Boolean = false,
     val playingContext: PlayingContext? = null,
+    val sleepTimer: SleepTimer = SleepTimer.Off,
 )
 
 /** 外壳可接收的用户事件，统一通过 [MainShellViewModel.onEvent] 分发。 */
@@ -66,4 +70,10 @@
 
     /** 全屏播放器：下一集（晚一期）。 */
     data object SkipToNext : MainShellEvent
+
+    /** 全屏播放器倍速按钮：换下一档（PlaybackSpeed.next），并记进设置。 */
+    data object CycleSpeed : MainShellEvent
+
+    /** 全屏播放器定时菜单。 */
+    data class SetSleepTimer(val option: SleepTimerOption) : MainShellEvent
 }
```

**文件**：`app/src/main/java/com/echopod/presentation/shell/MainShellViewModel.kt`（修改）

```diff
@@ -3,11 +3,14 @@
 import androidx.lifecycle.SavedStateHandle
 import androidx.lifecycle.ViewModel
 import androidx.lifecycle.viewModelScope
+import com.echopod.domain.playback.model.PlaybackSpeed
 import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
 import com.echopod.domain.playback.usecase.ObservePlayingContextUseCase
 import com.echopod.domain.playback.usecase.PlayEpisodeUseCase
 import com.echopod.domain.playback.usecase.RestoreLastPlayedUseCase
 import com.echopod.domain.playback.usecase.SeekPlaybackUseCase
+import com.echopod.domain.playback.usecase.SetPlaybackSpeedUseCase
+import com.echopod.domain.playback.usecase.SleepTimerUseCase
 import com.echopod.domain.playback.usecase.TogglePlaybackUseCase
 import com.echopod.domain.settings.usecase.NotificationPermissionAskedUseCase
 import dagger.hilt.android.lifecycle.HiltViewModel
@@ -23,7 +26,8 @@
  *
  * - 导入弹窗是否显示：存在 [SavedStateHandle]，Activity 重建、进程回收后都能恢复；
  * - 正在播放：来自 domain 层的 [ObserveNowPlayingUseCase]；
- * - 通知权限问过没有：来自设置（[NotificationPermissionAskedUseCase]）。
+ * - 通知权限问过没有：来自设置（[NotificationPermissionAskedUseCase]）；
+ * - 倍速、定时关闭（周四）：[SetPlaybackSpeedUseCase]、[SleepTimerUseCase]。
  *
  * 播放入口分散在首页、节目详情、订阅页，都通过 [MainShellEvent.PlayEpisode] 汇到这里，页面自己不碰播放 UseCase。
  *
@@ -42,6 +46,8 @@
     private val notificationPermissionAsked: NotificationPermissionAskedUseCase,
     restoreLastPlayed: RestoreLastPlayedUseCase,
     observePlayingContext: ObservePlayingContextUseCase,
+    private val setPlaybackSpeed: SetPlaybackSpeedUseCase,
+    private val sleepTimer: SleepTimerUseCase,
 ) : ViewModel() {
 
     init {
@@ -54,14 +60,16 @@
             observeNowPlaying(),
             notificationPermissionAsked(),
             savedStateHandle.getStateFlow(KEY_PLAYER_EXPANDED, false),
-            observePlayingContext(),
-        ) { isImportVisible, nowPlaying, permissionAsked, playerExpanded, playingContext ->
+            // combine 的类型安全重载最多 5 个流：全屏播放器的两项先合成一个
+            combine(observePlayingContext(), sleepTimer(), ::Pair),
+        ) { isImportVisible, nowPlaying, permissionAsked, playerExpanded, (playingContext, timer) ->
             MainShellUiState(
                 isImportSheetVisible = isImportVisible,
                 nowPlaying = nowPlaying,
                 notificationPermissionAsked = permissionAsked,
                 isPlayerExpanded = playerExpanded,
                 playingContext = playingContext,
+                sleepTimer = timer,
             )
         }.stateIn(
             viewModelScope,
@@ -88,6 +96,11 @@
             is MainShellEvent.SeekTo -> viewModelScope.launch { seekPlayback.seekTo(event.positionMs) }
             MainShellEvent.SkipToPrevious -> skipTo(uiState.value.playingContext?.previousEpisodeId)
             MainShellEvent.SkipToNext -> skipTo(uiState.value.playingContext?.nextEpisodeId)
+            MainShellEvent.CycleSpeed -> {
+                val current = uiState.value.nowPlaying?.speed ?: return
+                viewModelScope.launch { setPlaybackSpeed(PlaybackSpeed.next(current)) }
+            }
+            is MainShellEvent.SetSleepTimer -> viewModelScope.launch { sleepTimer.set(event.option) }
         }
     }
 
```

**文件**：`app/src/main/java/com/echopod/presentation/shell/EchoPodApp.kt`（修改）

```diff
@@ -28,20 +28,24 @@
 import androidx.compose.ui.res.stringResource
 import androidx.hilt.navigation.compose.hiltViewModel
 import androidx.lifecycle.compose.collectAsStateWithLifecycle
+import com.echopod.core.adaptive.NavigationLayout
 import com.echopod.core.designsystem.component.NavItem
 import com.echopod.domain.playback.model.NowPlaying
 import com.echopod.domain.playback.model.PlayingContext
+import com.echopod.domain.playback.model.SleepTimer
 import com.echopod.presentation.feature.home.HomeViewModel
 import com.echopod.presentation.feature.importing.ImportRoute
 import com.echopod.presentation.feature.importing.ImportViewModel
 import com.echopod.presentation.feature.player.FullPlayer
 import com.echopod.presentation.feature.player.PlayerEvent
+import com.echopod.presentation.feature.player.PlayerLayout
 import com.echopod.presentation.feature.podcast.PodcastDetailViewModel
 import com.echopod.presentation.feature.subscriptions.SubscriptionsViewModel
 import com.echopod.presentation.navigation.EchoPodAppState
 import com.echopod.presentation.navigation.EchoPodNavHost
 import com.echopod.presentation.navigation.defaultPodcastDetailViewModel
 import com.echopod.presentation.navigation.rememberEchoPodAppState
+
 
 private const val MiniPlayerAnimMillis = 300
 
@@ -167,6 +171,8 @@
             visible = uiState.isPlayerExpanded,
             nowPlaying = uiState.nowPlaying,
             context = uiState.playingContext,
+            sleepTimer = uiState.sleepTimer,
+            layout = appState.navigationLayout.toPlayerLayout(),
             onEvent = { event -> viewModel.onEvent(event.toShellEvent()) },
         )
     }
@@ -179,6 +185,7 @@
         )
     }
 }
+
 
 /**
  * 全屏播放器覆盖层。没有在播（[nowPlaying] 为 null）时不显示；收起动画期间继续画最后一次的内容。
@@ -189,6 +196,8 @@
     visible: Boolean,
     nowPlaying: NowPlaying?,
     context: PlayingContext?,
+    sleepTimer: SleepTimer,
+    layout: PlayerLayout,
     onEvent: (PlayerEvent) -> Unit,
 ) {
     val last = remember { mutableStateOf(nowPlaying) }
@@ -201,7 +210,13 @@
         exit = slideOutVertically(tween(PlayerAnimMillis)) { it },
     ) {
         val playing = last.value ?: return@AnimatedVisibility
-        FullPlayer(nowPlaying = playing, context = context, onEvent = onEvent)
+        FullPlayer(
+            nowPlaying = playing,
+            context = context,
+            onEvent = onEvent,
+            sleepTimer = sleepTimer,
+            layout = layout,
+        )
     }
 }
 
@@ -213,6 +228,15 @@
     is PlayerEvent.SeekTo -> MainShellEvent.SeekTo(positionMs)
     PlayerEvent.Previous -> MainShellEvent.SkipToPrevious
     PlayerEvent.Next -> MainShellEvent.SkipToNext
+    PlayerEvent.CycleSpeed -> MainShellEvent.CycleSpeed
+    is PlayerEvent.SetSleepTimer -> MainShellEvent.SetSleepTimer(option)
+}
+
+/** 播放器排版和外壳导航一样只看窗口宽度（折叠 / 展开、旋转时跟着换，播放不中断）。 */
+private fun NavigationLayout.toPlayerLayout(): PlayerLayout = when (this) {
+    NavigationLayout.BottomBar -> PlayerLayout.Compact
+    NavigationLayout.MediumRail -> PlayerLayout.Medium
+    NavigationLayout.ExpandedRail -> PlayerLayout.Expanded
 }
 
 /**
```

---

## Step 5：测试

### 5.1 JVM（7 个）

**文件**：`app/src/test/java/com/echopod/data/playback/player/FakePlayerController.kt`（修改）

```diff
@@ -47,4 +47,9 @@
         calls += "seekTo:$positionMs"
         state.update { it.copy(positionMs = positionMs, isEnded = false) }
     }
+
+    override suspend fun setSpeed(speed: Float) {
+        calls += "setSpeed:$speed"
+        state.update { it.copy(speed = speed) }
+    }
 }
```

**文件**：`app/src/test/java/com/echopod/data/playback/Media3PlaybackRepositoryTest.kt`（修改，+3）

```diff
@@ -2,6 +2,8 @@
 
 import com.echopod.data.playback.player.FakePlayerController
 import com.echopod.data.podcast.FakePodcastRepository
+import com.echopod.domain.playback.model.SleepTimer
+import com.echopod.domain.playback.model.SleepTimerOption
 import com.echopod.domain.podcast.model.Episode
 import com.echopod.domain.podcast.model.EpisodeWithPodcast
 import com.echopod.domain.podcast.model.Podcast
@@ -9,6 +11,7 @@
 import kotlinx.coroutines.flow.update
 import kotlinx.coroutines.test.TestScope
 import kotlinx.coroutines.test.UnconfinedTestDispatcher
+import kotlinx.coroutines.test.advanceTimeBy
 import kotlinx.coroutines.test.runTest
 import org.junit.Assert.assertEquals
 import org.junit.Assert.assertFalse
@@ -20,7 +23,7 @@
 import java.time.ZoneOffset
 
 /**
- * 播放仓库的翻译规则：播放器状态 → NowPlaying，domain 操作 → 播放器调用；以及进度写库（周二）。
+ * 播放仓库的翻译规则：播放器状态 → NowPlaying，domain 操作 → 播放器调用；以及进度写库（周二）、倍速和定时关闭（周四）。
  * 播放器用内存里的假实现，写库用 Fake 节目仓库。
  */
 class Media3PlaybackRepositoryTest {
@@ -133,6 +136,62 @@
         assertEquals("e1", repository.nowPlaying.first()!!.episodeId) // 已经有内容，不替换
     }
 
+    @Test
+    fun setSpeed_isPassedToPlayer_andKeptAcrossEpisodes() = runTest {
+        val repository = repository()
+        repository.play(item, 0)
+        repository.setSpeed(1.5f)
+        assertEquals(1.5f, repository.nowPlaying.first()!!.speed)
+
+        repository.play(item.copy(episode = item.episode.copy(id = "e2")), 0)
+        assertEquals(1.5f, repository.nowPlaying.first()!!.speed)
+    }
+
+    @Test
+    fun sleepTimer_minutes_pausesWhenTimeIsUp_andCanBeReplacedOrCancelled() = runTest {
+        val repository = repository()
+        repository.play(item, 0)
+
+        repository.setSleepTimer(SleepTimerOption.Minutes(15))
+        assertEquals(SleepTimer.At(T1.plusSeconds(15 * 60)), repository.sleepTimer.value)
+
+        repository.setSleepTimer(SleepTimerOption.Minutes(30))       // 覆盖：15 分钟到点不暂停
+        advanceTimeBy(15 * MINUTE + 1)
+        assertTrue(repository.nowPlaying.first()!!.isPlaying)
+
+        advanceTimeBy(15 * MINUTE)                                    // 30 分钟到点
+        assertFalse(repository.nowPlaying.first()!!.isPlaying)
+        assertEquals(SleepTimer.Off, repository.sleepTimer.value)
+
+        repository.togglePlayPause()
+        repository.setSleepTimer(SleepTimerOption.Minutes(15))
+        repository.setSleepTimer(SleepTimerOption.Off)                // 取消
+        advanceTimeBy(60 * MINUTE)
+        assertTrue(repository.nowPlaying.first()!!.isPlaying)
+    }
+
+    @Test
+    fun sleepTimer_endOfEpisode_pausesWhenEndedOrSwitched_offWhenNothingPlaying() = runTest {
+        val repository = repository()
+        repository.setSleepTimer(SleepTimerOption.EndOfEpisode)       // 没在播：等于关闭
+        assertEquals(SleepTimer.Off, repository.sleepTimer.value)
+
+        repository.play(item, 0)
+        repository.setSleepTimer(SleepTimerOption.EndOfEpisode)
+        assertEquals(SleepTimer.EndOfEpisode, repository.sleepTimer.value)
+        player.state.update { it.copy(positionMs = 39 * MINUTE) }
+        assertTrue(player.state.value.playWhenReady)
+
+        player.state.update { it.copy(positionMs = 40 * MINUTE, isEnded = true, isPlaying = false) }
+        assertFalse(player.state.value.playWhenReady)
+        assertEquals(SleepTimer.Off, repository.sleepTimer.value)
+
+        repository.play(item, 0)
+        repository.setSleepTimer(SleepTimerOption.EndOfEpisode)
+        repository.play(item.copy(episode = item.episode.copy(id = "e2")), 0) // 换集（第 6 周自动下一集）
+        assertFalse(player.state.value.playWhenReady)
+    }
+
     private suspend fun savedProgress() = episodes.getEpisode("e1")?.episode?.progress
 
     private companion object {
```

**文件**：`app/src/test/java/com/echopod/domain/playback/usecase/PlaybackUseCasesTest.kt`（修改，+3）

```diff
@@ -2,7 +2,12 @@
 
 import com.echopod.data.playback.FakePlaybackRepository
 import com.echopod.data.podcast.FakePodcastRepository
+import com.echopod.data.settings.FakeSettingsRepository
+import com.echopod.domain.playback.model.PlaybackSpeed
+import com.echopod.domain.playback.model.SleepTimer
+import com.echopod.domain.playback.model.SleepTimerOption
 import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
+import com.echopod.domain.settings.model.AppSettings
 import com.echopod.domain.playback.model.PlaybackProgress
 import com.echopod.domain.podcast.model.Episode
 import com.echopod.domain.podcast.model.Podcast
@@ -37,7 +42,8 @@
         ),
     )
     private val playback = FakePlaybackRepository(initial = null)
-    private val playEpisode = PlayEpisodeUseCase(episodes, playback)
+    private val settings = FakeSettingsRepository(AppSettings(defaultSpeed = 1.5f))
+    private val playEpisode = PlayEpisodeUseCase(episodes, playback, settings)
 
     @Test
     fun observeNowPlaying_emitsRepositoryValue() = runTest {
@@ -98,17 +104,48 @@
     fun restoreLastPlayed_loadsContinueListeningEpisodePaused_orNothing() = runTest {
         val continueListening = ObserveContinueListeningUseCase(episodes, episodes)
 
-        RestoreLastPlayedUseCase(continueListening, playback)()
+        RestoreLastPlayedUseCase(continueListening, playback, settings)()
 
         val restored = playback.nowPlaying.first()!!
         assertEquals("half", restored.episodeId)            // 最近收听、没听完的那一集
         assertEquals(17 * MINUTE, restored.positionMs)
         assertFalse(restored.isPlaying)
+        assertEquals(1.5f, restored.speed)                  // 上次选的倍速
 
         val empty = FakePlaybackRepository(initial = null)
         val nothing = FakePodcastRepository(podcasts = listOf(podcast), episodes = listOf(episode("new")))
-        RestoreLastPlayedUseCase(ObserveContinueListeningUseCase(nothing, nothing), empty)()
+        RestoreLastPlayedUseCase(ObserveContinueListeningUseCase(nothing, nothing), empty, settings)()
         assertNull(empty.nowPlaying.first())
+    }
+
+    @Test
+    fun playEpisode_usesSpeedFromSettings_setSpeedSavesIt() = runTest {
+        playEpisode("new")
+        assertEquals(1.5f, playback.nowPlaying.first()!!.speed)
+
+        SetPlaybackSpeedUseCase(playback, settings)(2.0f)
+        assertEquals(2.0f, playback.nowPlaying.first()!!.speed)
+        assertEquals(2.0f, settings.settings.first().defaultSpeed)
+
+        playEpisode("half")                                  // 换集后还是 2.0
+        assertEquals(2.0f, playback.nowPlaying.first()!!.speed)
+    }
+
+    @Test
+    fun playbackSpeed_next_cyclesAndFallsBackToNormal() {
+        assertEquals(1.2f, PlaybackSpeed.next(1.0f))
+        assertEquals(0.8f, PlaybackSpeed.next(2.0f))
+        assertEquals(1.0f, PlaybackSpeed.next(0.8f))        // 一圈回到 1.0
+        assertEquals(1.0f, PlaybackSpeed.next(1.25f))       // 不在列表里
+    }
+
+    @Test
+    fun sleepTimer_setAndObserve() = runTest {
+        val sleepTimer = SleepTimerUseCase(playback)
+        assertEquals(SleepTimer.Off, sleepTimer().first())
+
+        sleepTimer.set(SleepTimerOption.EndOfEpisode)
+        assertEquals(SleepTimer.EndOfEpisode, sleepTimer().first())
     }
 
     private companion object {
```

**文件**：`app/src/test/java/com/echopod/presentation/shell/MainShellViewModelTest.kt`（修改，+1）

```diff
@@ -5,11 +5,15 @@
 import com.echopod.data.podcast.FakePodcastRepository
 import com.echopod.data.podcast.SampleLibrary
 import com.echopod.data.settings.FakeSettingsRepository
+import com.echopod.domain.playback.model.SleepTimer
+import com.echopod.domain.playback.model.SleepTimerOption
 import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
 import com.echopod.domain.playback.usecase.ObservePlayingContextUseCase
 import com.echopod.domain.playback.usecase.PlayEpisodeUseCase
 import com.echopod.domain.playback.usecase.RestoreLastPlayedUseCase
 import com.echopod.domain.playback.usecase.SeekPlaybackUseCase
+import com.echopod.domain.playback.usecase.SetPlaybackSpeedUseCase
+import com.echopod.domain.playback.usecase.SleepTimerUseCase
 import com.echopod.domain.playback.usecase.TogglePlaybackUseCase
 import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
 import com.echopod.domain.settings.usecase.NotificationPermissionAskedUseCase
@@ -58,10 +62,12 @@
             observeNowPlaying = ObserveNowPlayingUseCase(repository),
             togglePlayback = TogglePlaybackUseCase(repository),
             seekPlayback = SeekPlaybackUseCase(repository),
-            playEpisode = PlayEpisodeUseCase(podcasts, repository),
+            playEpisode = PlayEpisodeUseCase(podcasts, repository, settings),
             notificationPermissionAsked = NotificationPermissionAskedUseCase(settings),
-            restoreLastPlayed = RestoreLastPlayedUseCase(ObserveContinueListeningUseCase(podcasts, podcasts), repository),
+            restoreLastPlayed = RestoreLastPlayedUseCase(ObserveContinueListeningUseCase(podcasts, podcasts), repository, settings),
             observePlayingContext = ObservePlayingContextUseCase(repository, podcasts),
+            setPlaybackSpeed = SetPlaybackSpeedUseCase(repository, settings),
+            sleepTimer = SleepTimerUseCase(repository),
         )
 
     @Test
@@ -179,4 +185,18 @@
         viewModel.onEvent(MainShellEvent.PlayerClosed)
         assertFalse(viewModel.uiState.value.isPlayerExpanded)
     }
+
+    @Test
+    fun cycleSpeed_andSleepTimer_updateState() = runTest {
+        val viewModel = createViewModel()
+        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
+        assertEquals(1.2f, viewModel.uiState.value.nowPlaying!!.speed)   // FakePlaybackRepository 的示例
+
+        viewModel.onEvent(MainShellEvent.CycleSpeed)
+        assertEquals(1.5f, viewModel.uiState.value.nowPlaying!!.speed)
+        assertEquals(1.5f, settings.settings.first().defaultSpeed)
+
+        viewModel.onEvent(MainShellEvent.SetSleepTimer(SleepTimerOption.EndOfEpisode))
+        assertEquals(SleepTimer.EndOfEpisode, viewModel.uiState.value.sleepTimer)
+    }
 }
```

### 5.2 设备（3 个）

**文件**：`app/src/androidTest/java/com/echopod/presentation/feature/player/FullPlayerTest.kt`（修改，+3）

```diff
@@ -1,11 +1,13 @@
 package com.echopod.presentation.feature.player
 
 import androidx.compose.runtime.getValue
+import androidx.compose.runtime.mutableStateOf
 import androidx.compose.runtime.setValue
 import androidx.compose.ui.test.assertHeightIsAtLeast
 import androidx.compose.ui.test.assertIsDisplayed
 import androidx.compose.ui.test.assertIsEnabled
 import androidx.compose.ui.test.assertIsNotEnabled
+import androidx.compose.ui.test.assertIsSelected
 import androidx.compose.ui.test.assertWidthIsAtLeast
 import androidx.compose.ui.test.junit4.createComposeRule
 import androidx.compose.ui.test.onNodeWithContentDescription
@@ -16,6 +18,8 @@
 import com.echopod.R
 import com.echopod.core.designsystem.theme.EchoPodTheme
 import com.echopod.domain.playback.model.PlayingContext
+import com.echopod.domain.playback.model.SleepTimer
+import com.echopod.domain.playback.model.SleepTimerOption
 import com.echopod.domain.podcast.model.Episode
 import com.echopod.testing.SampleNowPlaying
 import com.echopod.testing.str
@@ -35,6 +39,7 @@
             id = SampleNowPlaying.episodeId, podcastId = SampleNowPlaying.podcastId,
             title = SampleNowPlaying.episodeTitle, publishedAt = Instant.EPOCH,
             durationMs = SampleNowPlaying.durationMs, audioUrl = "", number = 87,
+            summary = "今晚聊聊深夜写代码的人。",
         ),
         previousEpisodeId = "e86",
         nextEpisodeId = null,
@@ -42,9 +47,17 @@
 
     private val events = mutableListOf<PlayerEvent>()
 
-    private fun setPlayer(context: PlayingContext? = this.context) = rule.setContent {
-        EchoPodTheme { FullPlayer(SampleNowPlaying, context, onEvent = { events += it }) }
+    private fun setPlayer(
+        context: PlayingContext? = this.context,
+        sleepTimer: SleepTimer = SleepTimer.Off,
+        layout: PlayerLayout = PlayerLayout.Compact,
+    ) = rule.setContent {
+        EchoPodTheme {
+            FullPlayer(SampleNowPlaying, context, onEvent = { events += it }, sleepTimer = sleepTimer, layout = layout)
+        }
     }
+
+    private val speedDescription get() = str(R.string.player_speed_description, "1.2")
 
     @Test
     fun showsTitleSourceAndTimes() {
@@ -79,12 +92,50 @@
 
         listOf(
             R.string.player_collapse, R.string.player_previous, R.string.player_next,
-            R.string.player_pause, R.string.player_seek_bar,
-        ).forEach { id ->
-            rule.onNodeWithContentDescription(str(id))
+            R.string.player_pause, R.string.player_seek_bar, R.string.player_sleep_timer,
+        ).map { str(it) }.plus(speedDescription).forEach { description ->
+            rule.onNodeWithContentDescription(description)
                 .assertWidthIsAtLeast(48.dp)
                 .assertHeightIsAtLeast(48.dp)
         }
         rule.onNodeWithContentDescription(str(R.string.player_seek_back, 15)).assertWidthIsAtLeast(48.dp)
     }
+
+    @Test
+    fun speedAndSleepTimer_sendEvents() {
+        setPlayer()
+
+        rule.onNodeWithContentDescription(speedDescription).assertIsDisplayed().performClick() // 读屏读出当前倍速
+        rule.onNodeWithContentDescription(str(R.string.player_sleep_timer)).performClick()
+        rule.onNodeWithText(str(R.string.player_sleep_timer_minutes, 30)).performClick()
+
+        assertEquals(listOf(PlayerEvent.CycleSpeed, PlayerEvent.SetSleepTimer(SleepTimerOption.Minutes(30))), events)
+        rule.onNodeWithText(str(R.string.player_sleep_timer_minutes, 30)).assertDoesNotExist() // 菜单已关
+    }
+
+    @Test
+    fun sleepTimerOn_buttonShowsState() {
+        setPlayer(sleepTimer = SleepTimer.EndOfEpisode)
+
+        val state = str(R.string.player_sleep_timer_end_of_episode)
+        rule.onNodeWithContentDescription("${str(R.string.player_sleep_timer)}：$state").assertIsDisplayed()
+    }
+
+    @Test
+    fun mediumAndExpanded_showTabs_keepSelectedTabWhenLayoutChanges() {
+        var layout by mutableStateOf(PlayerLayout.Medium)
+        rule.setContent {
+            EchoPodTheme { FullPlayer(SampleNowPlaying, context, onEvent = { events += it }, layout = layout) }
+        }
+
+        rule.onNodeWithText("今晚聊聊深夜写代码的人。").assertIsDisplayed()          // 默认"简介"
+        rule.onNodeWithContentDescription(str(R.string.player_previous)).assertDoesNotExist()
+        rule.onNodeWithText(str(R.string.player_tab_queue)).performClick()
+        rule.onNodeWithText(str(R.string.player_queue_empty)).assertIsDisplayed()
+
+        layout = PlayerLayout.Expanded                                                 // 折叠屏横过来
+        rule.onNodeWithText(str(R.string.player_tab_queue)).assertIsSelected()
+        rule.onNodeWithText(str(R.string.player_queue_empty)).assertIsDisplayed()
+        rule.onNodeWithContentDescription(str(R.string.player_pause)).assertIsDisplayed()
+    }
 }
```

**文件**：`app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt`（修改：外壳 ViewModel 的新参数）

```diff
@@ -32,6 +32,8 @@
 import com.echopod.domain.playback.usecase.PlayEpisodeUseCase
 import com.echopod.domain.playback.usecase.RestoreLastPlayedUseCase
 import com.echopod.domain.playback.usecase.SeekPlaybackUseCase
+import com.echopod.domain.playback.usecase.SetPlaybackSpeedUseCase
+import com.echopod.domain.playback.usecase.SleepTimerUseCase
 import com.echopod.domain.playback.usecase.TogglePlaybackUseCase
 import com.echopod.domain.podcast.usecase.MarkPodcastViewedUseCase
 import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
@@ -136,13 +138,16 @@
             observeNowPlaying = ObserveNowPlayingUseCase(repository),
             togglePlayback = TogglePlaybackUseCase(repository),
             seekPlayback = SeekPlaybackUseCase(repository),
-            playEpisode = PlayEpisodeUseCase(podcastRepository, repository),
+            playEpisode = PlayEpisodeUseCase(podcastRepository, repository, settings),
             notificationPermissionAsked = NotificationPermissionAskedUseCase(settings),
             restoreLastPlayed = RestoreLastPlayedUseCase(
                 ObserveContinueListeningUseCase(podcastRepository, podcastRepository),
                 repository,
+                settings,
             ),
             observePlayingContext = ObservePlayingContextUseCase(repository, podcastRepository),
+            setPlaybackSpeed = SetPlaybackSpeedUseCase(repository, settings),
+            sleepTimer = SleepTimerUseCase(repository),
         )
     }
 
```

---

## Step 6：验证

### 6.1 自动化

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest          # 147
./gradlew :app:lintDebug
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest   # 114
```

试写时第一次跑设备测试，`speedAndSleepTimer_sendEvents` 失败过一次：原来先用 `onNodeWithText("1.2x")` 断言倍速显示。`ActionButton` 用 `clearAndSetSemantics` 把按钮合成一个节点，里面的"1.2x"文字不在语义树里，找不到。改成断言内容描述"播放速度 1.2 倍，点按切换"（读屏读的就是它，也带着倍速），上面 5.2 的代码已经是改过的。

### 6.2 手动检查（模拟器）

**准备**：种子数据的音频地址是假的，放不出声音。在导入对话框的"RSS 地址"里导入一个真实的 HTTPS 播客（试写用的是 `https://feeds.npr.org/510318/podcast.xml`，每集 13 分钟左右）。模拟器展开时内屏是 852dp 宽（Expanded），合上后外屏是 443dp 宽（Compact）；Medium 用 `adb shell wm size 1700x2152`（约 697dp）临时模拟，看完 `adb shell wm size reset`。

| # | 操作 | 预期 | 试写结果 |
|---|---|---|---|
| 1 | Expanded 打开播放器 | 左边控制、右边页签卡片，默认"简介"，是节目的纯文本简介 | 通过 |
| 2 | 点倍速 | 1x → 1.2x，播放速度马上变（媒体会话 `speed=1.2`） | 通过 |
| 3 | 点定时 → 15 分钟 | 菜单在按钮上方弹出；按钮显示"HH:mm 停" | 通过（16:17 设，显示"16:32 停"） |
| 4 | 切到"队列"页签后合上 | Compact 排版，播放器还开着，倍速、定时状态不变 | 通过 |
| 5 | 外屏横过来（970dp 宽 → Expanded），再展开 | 两次都还是"队列"页签 | 通过；外屏横放时只有 443dp 高，左栏的控制按钮要往下滚才看得到（见 Step 7 的问题 3） |
| 6 | `wm size` 切到 Medium，再切深色 | 封面在左、标题在右；倍速 / 定时在左、三个控制按钮在中间；下面页签卡片；深色颜色正确 | 通过（截图见下） |
| 7 | 定时到点 | 暂停，按钮回到"定时"（关闭） | 通过（16:32 暂停） |
| 8 | 换一集播放 | 用记住的倍速 | 通过（第二集起播就是 1.2x） |

![周四：Compact（合上后的外屏，倍速 1.2x、定时开着）](../assets/week-05-playback-thursday-compact.png)

![周四：Expanded（"队列"页签的空状态、定时"16:32 停"）](../assets/week-05-playback-thursday-expanded.png)

![周四：Medium 浅色](../assets/week-05-playback-thursday-medium.png)

![周四：Medium 深色](../assets/week-05-playback-thursday-medium-dark.png)

---

## Step 7：M3 能听验收

模拟器 `Pixel_10_Pro_Fold`（API 37），节目同 6.2。播放状态用 `adb shell dumpsys media_session` 看（`state=PLAYING(3)`、`position=…`），进度表用 `adb exec-out run-as com.echopod cat databases/echopod.db`（连同 `-wal`、`-shm`）拷出来用 `sqlite3` 查。模拟器没有设锁屏密码，"锁屏"指息屏，以及合上后外屏出现的锁屏界面。

| # | 项目（路线图阶段 4 验收、排期第 5 周可演示） | 怎么做 | 试写结果 |
|---|---|---|---|
| 1 | 锁屏 / 切后台持续播放 | 播放中按 Home，再息屏 25 秒 | 通过：一直是 `PLAYING`，位置一直往前走 |
| 2 | 通知栏可控 | 第一次播放时弹通知权限 → 允许；下拉通知栏 | 通过：媒体通知有封面、标题、暂停键；点暂停 → `PAUSED` |
| 3 | 锁屏、耳机按键可控 | 合上（外屏是锁屏界面）；`adb shell input keyevent KEYCODE_MEDIA_PLAY_PAUSE` 两次 | 通过：锁屏界面有媒体控件（截图见下）；按键两次 `PLAYING` → `PAUSED`。实体蓝牙耳机没有测 |
| 4 | 折叠 / 展开 / 旋转不中断 | 播放中合上 → 展开 → 旋转 → 转回 | 通过：四次之后位置连续、一直是 `PLAYING`，1.2x 不变 |
| 5 | 杀进程后恢复进度 | 播到 5:33.8 时 `am force-stop`，重新打开 | 通过：迷你播放器停在 5:31.7（早 2 秒，最近一次写库），按钮是"播放"，没有自动播放；按播放从 5:31 接着播 |
| 6 | 首页"继续收听"是真实进度 | 播放中看首页 | 通过：卡片的剩余分钟随播放减少（13 → 9 → 8 → 5 分）；一集播完后从卡片里消失 |
| 7 | 迷你播放器是真实数据 | — | 通过：真实封面、标题、节目名、倍速 |
| 8 | 听完（≥95%）记为已播放 | 第二集播到结尾 | 通过：`playback_progress` 里 `isCompleted = 1`，节目详情"未播放"筛选里不再有它。第一集见下面的问题 1 |
| 9 | 四个 Gradle 检查 | 6.1 | 通过 |

![周四：合上后外屏的锁屏界面，媒体控件在播放](../assets/week-05-playback-thursday-lockscreen.png)

![周四：杀进程后重新打开，迷你播放器停在杀进程前的位置，倍速 1.2x](../assets/week-05-playback-thursday-restored.png)

**试写中发现的问题**（本文没有改代码；第 1、2 项的修复见[周五](week-05-playback-friday.md) Step 3、Step 4）：

1. **未查明**：第一集播完（`STOPPED`，`isCompleted` 应为 1）后，又合上、展开、按返回收起了播放器。约 20 秒后日志里出现一次 `BUFFERING position=0` → `PAUSED position=0`：像是被"从头播放"后又暂停了。结果 `playback_progress` 里这一集变成 `positionMs = 0, isCompleted = 0`，节目详情里又算"未播放"。之后用第二集按同样的顺序试了三次（播完 → 返回；播完 → 合上 / 展开 → 返回；打开播放器 → 旋转 → 合上 / 展开 → 返回），都没有复现。代码里能产生"从 0 开始再暂停"的只有对已播完的单集连按两次播放 / 暂停（`togglePlayPause` 的 `isEnded` 分支，再按一次就暂停）；那段时间没有点屏幕，来源没有查到。写库规则本身符合设计（重新播放就是从头，暂停时写入）。建议第 6 周加单集详情时，在 `PlaybackProgressTracker` 上加一条"播完后、真的播到 10 秒以上之前不覆盖听完状态"，顺手把这个情况补成单测。
2. 首页"最新更新"里正在播的那一行，右边按钮还是 ▶（按下会暂停）；"继续收听"卡片已经会变成 ⏸（周二设计决定 11 只改了卡片）。小问题，可以第 6 周一起改。
3. 外屏横放时宽 970dp，按宽度走 Expanded，但高只有 443dp，左栏的控制按钮在封面和标题下面，要滚动才看得到。属于阶段 13（按高度 / 姿态调整）的范围。
4. RSS 里写的时长和实际音频可能不一样（试写的一集 RSS 写 12:38，实际 13:47，插了广告）：列表显示 RSS 的时长，播放器显示实际时长；95% 按播放器拿到的实际时长算，所以不影响"听完"。

### 测试数量变化

| 日期 | JVM 单测 | 设备测试 | 本日新增 |
|---|---|---|---|
| 第 4 周结束 | 121 | 104 | — |
| 周一 | 128 | 107 | JVM 7、设备 3 |
| 周二 | 137 | 107 | JVM 9 |
| 周三 | 140 | 111 | JVM 3、设备 4 |
| 周四 | 147 | 114 | JVM 7（仓库 +3、UseCase +3、外壳 +1）、设备 3（播放器 +3） |

---

## 提交顺序一览

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `feat(playback):倍速与定时关闭` | Step 1、Step 2 | `assembleDebug` 通过 |
| 2 | `feat(player):倍速、定时按钮与大屏播放器排版` | Step 3、Step 4 | `assembleDebug`、`lintDebug` 通过 |
| 3 | `test(player):倍速、定时与大屏排版测试` | Step 5 | 单测 147、设备测试 114 |

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| 定时到点时进程已经被系统杀掉（只剩服务在播的情况很少见，但可能） | 计时协程随进程结束；服务也随进程结束，不会出现"定时失效还在播"。被杀后重开，定时是关闭状态 |
| 设计稿 Medium 的控制按钮整屏居中，我们在剩余宽度里居中，看起来偏右一点 | 设计决定 10 的取舍；第 6 周右侧加了下载、收藏按钮后左右对称，再改回整屏居中 |
| 简介是纯文本（RSS 去掉 HTML 后的 `summary`），段落、链接丢失 | 第 6 周单集详情会用 `showNotesHtml` 渲染完整节目笔记；播放器里的简介保持纯文本摘要 |

---

## 下一步（本文档之外）

第 6 周：单集详情（点单集行不再直接播放）、章节、播放队列（上一集 / 下一集改按队列，"队列"页签有内容）。见 [development-schedule.md](../development-schedule.md) 第 6 周。
