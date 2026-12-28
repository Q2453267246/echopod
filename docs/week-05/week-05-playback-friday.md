# EchoPod 编码步骤：第 5 周周五 · M3 稳定日 —— 修复播放遗留问题、回归验收

> 架构：Clean Architecture + MVVM ｜ 不加新功能，不加新文件、不加依赖
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 5 周 · 整体计划 [week-05-plan.md](week-05-plan.md)
>
> ⚠️ **这一天是 2027-01-01 元旦，排期里是休息日，没有安排任务。** 本文把前四天留下的问题集中到一起，约半天到一天。提前开工时按顺序接在周四后面做；元旦休息的话，放到第 6 周周五的缓冲日。
>
> 前置文档：[week-05-playback-thursday.md](week-05-playback-thursday.md)
>
> **验证情况**：2026-12-22 在临时副本里，先把周一到周四四份步骤文档的代码依次套到当前代码上，再写本文的修改，你的工作区没有改动。
> - 起点（周四结束）：`testDebugUnitTest` **147** 个通过。
> - **先写测试、再修复**：Step 1–3 的四个问题，新测试在修复前都失败，修复后都通过。
> - 修复后：`testDebugUnitTest` **149** 个、设备测试 **118** 个（`Pixel_10_Pro_Fold` 模拟器）全部通过；`assembleDebug` 通过；`lintDebug` 0 错误、41 个警告。
> - **2026-12-23 改写了 Step 3**：保护范围从"所有单集开头 10 秒不写"收窄为"只保护已听完的单集"。按周一到周五的文档重放后，单测仍是 **149** 个，全部通过；单独加到当时的工作区代码（周二结束 + [每秒更新的补充](week-05-playback-tuesday-live-progress.md)）上，141 个全部通过。设备测试只重新编译，没有重跑。
> - **没有做**：Step 5.2 的手动检查和 Step 6 的 M3 回归，要你在模拟器上用真实播客走一遍。

---

## 0. 现状与目标

**已完成（周一到周四）：** 真实播放、进度记忆、全屏播放器、倍速、定时、三种排版。试写和复查中留下了五个问题：

| # | 问题 | 怎么触发 | 影响 | 步骤 |
|---|---|---|---|---|
| 1 | 返回键先关掉播放器下面的页面 | 手机宽度：订阅页 → 打开节目 → 打开播放器 → 返回 | 播放器还开着，下面的节目详情却没了 | Step 1 |
| 2 | 点播放器空白处会点到下面的页面 | Expanded：点两栏中间的空隙、四周边缘 | 看不见的页面被操作 | Step 1 |
| 3 | 连接播放服务失败时抛异常，之后也不会重连 | 系统拒绝绑定服务 | 异常没人接，**App 崩溃**；周二起一打开就会连接，所以可能一启动就崩 | Step 2 |
| 4 | 听完的单集被改回"没听完" | 播完后，或在列表里，点了播放又马上暂停 | "已播放"丢失，单集重新算作没听过 | Step 3 |
| 5 | "最新更新"里正在播的那一行，按钮仍是 ▶ | Expanded 首页播放其中一集 | 图标和按下的效果（暂停）不一致 | Step 4 |

第 4 个就是周四步骤文档 Step 7 问题 1 里"未查明"的现象。那次是谁按了播放**仍然没有查到**，但不管来源是什么，现在都不会再丢掉"已播放"。

**不做：** 播放出错提示、单集详情、队列（第 6 周）；按高度调整排版（阶段 13）；TalkBack 会读到播放器下面的页面（第 9 周无障碍检查）。

**完成标准：**

1. 上面五个问题都不再出现，每个都有测试守着。
2. M3 回归（Step 6）全部通过，排期进度表更新。
3. 四个 Gradle 检查全部通过。

### 设计决定

| # | 决定 | 原因 |
|---|---|---|
| 1 | 播放器的 `BackHandler` **显示时才放进组合**，不再用 `enabled` 开关 | 系统把返回键交给最后注册的、可用的那个。原来的写法在 App 启动时就注册了，订阅页详情的 `BackHandler` 在切到订阅 Tab 时才注册，反而排在后面。显示时才注册，就总是最后一个 |
| 2 | 用空的 `pointerInput(Unit) {}` 挡住触摸 | 背景色不会拦截点击。Material 3 的 `Surface` 内部也是这样做的；不用 `clickable`，它会多出一个读屏能聚焦的节点 |
| 3 | 连接失败时**这次操作无效**，不抛异常，只记日志；下次操作重新连接 | 播放器调用分散在好几处协程里，在最底层处理一次最可靠。界面上表现为"按了没反应，再按一次就好"；错误提示第 6 周和播放出错一起做 |
| 4 | **已听完的单集从头播，开头 10 秒以内不写进度**；没听过、没听完的照常马上写 | 要防的只是"听完"被误点抹掉。放宽到所有单集的话，播放新的一集时"继续收听"要晚 10 秒才换过去 |
| 4a | 是不是已听完，**写库前查数据库**，放在 `Media3PlaybackRepository`；`PlaybackProgressTracker` 不变 | "听完"记在数据库里，播放器状态里没有。查库放在仓库，写库时机的规则仍是纯逻辑。只在开头几秒才查，平时写库不多花一次查询 |
| 5 | 10 秒这个数沿用写库间隔，不另设常量 | 含义一致："不到一次写库间隔的重听不算数" |
| 6 | `HomeEpisode` 另加 `isPlaying`，不从 `status` 推断 | 暂停时 `status` 仍是"播放中"（表示迷你播放器里是这一集），按钮却应该是 ▶ |

**决定 4 带来的变化**：重听一集已听完的，前 10 秒首页"继续收听"仍显示原来那集，之后才换成它。播放其他单集不受影响，一出声就换。

---

## 0.1 文件位置一览

全部是修改，没有新建文件。

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `EchoPodApp.kt` | `app/src/main/java/com/echopod/presentation/shell/EchoPodApp.kt` | `com.echopod.presentation.shell` | 修改 | Step 1 |
| `FullPlayer.kt` | `app/src/main/java/com/echopod/presentation/feature/player/FullPlayer.kt` | `com.echopod.presentation.feature.player` | 修改 | Step 1 |
| `EchoPodAppTest.kt` | `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt` | `com.echopod.presentation.shell` | 修改 | Step 1 |
| `FullPlayerTest.kt` | `app/src/androidTest/java/com/echopod/presentation/feature/player/FullPlayerTest.kt` | `com.echopod.presentation.feature.player` | 修改 | Step 1 |
| `MediaControllerPlayer.kt` | `app/src/main/java/com/echopod/data/playback/player/MediaControllerPlayer.kt` | `com.echopod.data.playback.player` | 修改 | Step 2 |
| `MediaControllerPlayerTest.kt` | `app/src/androidTest/java/com/echopod/data/playback/player/MediaControllerPlayerTest.kt` | `com.echopod.data.playback.player` | 修改 | Step 2 |
| `PlaybackProgressTracker.kt` | `app/src/main/java/com/echopod/data/playback/PlaybackProgressTracker.kt` | `com.echopod.data.playback` | 修改 | Step 3 |
| `Media3PlaybackRepository.kt` | `app/src/main/java/com/echopod/data/playback/Media3PlaybackRepository.kt` | `com.echopod.data.playback` | 修改 | Step 3 |
| `Media3PlaybackRepositoryTest.kt` | `app/src/test/java/com/echopod/data/playback/Media3PlaybackRepositoryTest.kt` | `com.echopod.data.playback` | 修改 | Step 3 |
| `HomeUiState.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeUiState.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 4 |
| `HomeUiStateMapper.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeUiStateMapper.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 4 |
| `EpisodeListItem.kt` | `app/src/main/java/com/echopod/core/designsystem/component/EpisodeListItem.kt` | `com.echopod.core.designsystem.component` | 修改 | Step 4 |
| `HomeTwoPane.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeTwoPane.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 4 |
| `HomeViewModelTest.kt` | `app/src/test/java/com/echopod/presentation/feature/home/HomeViewModelTest.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 4 |
| `DesignSystemComponentsTest.kt` | `app/src/androidTest/java/com/echopod/core/designsystem/component/DesignSystemComponentsTest.kt` | `com.echopod.core.designsystem.component` | 修改 | Step 4 |

**为什么放在这些地方：**

- 返回键在外壳（`presentation/shell`）处理，因为播放器是外壳级覆盖层；挡触摸放在 `FullPlayer` 自己身上，这样它在任何地方使用都不会漏点击。
- 连接失败在 `MediaControllerPlayer` 里处理：只有它知道连接的存在，仓库和界面不用改。
- "听完"的保护放在 `Media3PlaybackRepository` 写库的那一步：要查数据库，而 `PlaybackProgressTracker` 是不碰数据库的纯逻辑。
- 测试和被测类同包；界面、连接相关的在 `src/androidTest`，纯逻辑的在 `src/test`。

---

## Step 0：开工前

1. 周四的代码已合入：单测 147、设备测试 114 通过。
2. 设备测试**只在模拟器上跑**。连着真机时一定要指定 `ANDROID_SERIAL=emulator-5554`：测试结束会卸载 App、清空数据。

每一步都建议先只加测试、跑一次确认失败，再改代码。

看 diff 时注意：`@@ -58,11 +63,16 @@` 这样的行是位置标记，**不要抄进代码**；它前后两段之间可能省略了没有变化的行。

---

## Step 1：全屏播放器 —— 返回键与点击穿透

### 1.1 返回键：显示时才注册

**文件**：`app/src/main/java/com/echopod/presentation/shell/EchoPodApp.kt`（修改）

```diff
@@ -203,7 +203,9 @@
     val last = remember { mutableStateOf(nowPlaying) }
     if (nowPlaying != null) last.value = nowPlaying
     val shown = visible && nowPlaying != null
-    BackHandler(enabled = shown) { onEvent(PlayerEvent.Close) }
+    // 显示时才注册：系统把返回键交给最后注册的 BackHandler。订阅页 Compact 的详情也有一个，
+    // 如果这里一直注册、只切换 enabled，它会比我们晚注册，返回时先关掉下面的详情
+    if (shown) BackHandler { onEvent(PlayerEvent.Close) }
     AnimatedVisibility(
         visible = shown,
         enter = slideInVertically(tween(PlayerAnimMillis)) { it },
```

`onBack` 会在按键那一刻调用，之后 `shown` 变成 false，`BackHandler` 随之离开组合并注销，下面页面的返回键恢复正常。

### 1.2 挡住触摸

**文件**：`app/src/main/java/com/echopod/presentation/feature/player/FullPlayer.kt`（修改）

```diff
@@ -29,6 +29,7 @@
 import androidx.compose.runtime.setValue
 import androidx.compose.ui.Alignment
 import androidx.compose.ui.Modifier
+import androidx.compose.ui.input.pointer.pointerInput
 import androidx.compose.ui.layout.layout
 import androidx.compose.ui.res.painterResource
 import androidx.compose.ui.res.stringResource
@@ -90,6 +91,9 @@
         modifier
             .fillMaxSize()
             .background(EchoPodTheme.colors.container)
+            // 挡住触摸：空白处没有处理触摸的节点时，点击会落到下面的页面（和 Material 3 的 Surface 同样做法）。
+            // 放在 windowInsetsPadding 之前，系统栏区域也挡住
+            .pointerInput(Unit) {}
             .windowInsetsPadding(WindowInsets.safeDrawing),
     ) {
         when (layout) {
```

播放器里面的按钮、滚动、进度条不受影响：触摸先交给更里层的节点，这一层只是让"没人接"的触摸停在这里。

### 1.3 测试（设备 +2）

**文件**：`app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt`（修改，+1）

```diff
@@ -242,6 +242,25 @@
         rule.onNavItem(home).assertIsSelected()
     }
 
+    @Test
+    fun fullPlayer_overSubscriptionDetail_backClosesPlayerFirst() {
+        setApp()
+        rule.onNavItem(subscriptions).performClick()
+        rule.onNodeWithText("代码与咖啡").performClick()
+        rule.onNodeWithText(str(R.string.podcast_play_latest)).assertIsDisplayed()
+        rule.onNode(hasClickLabel(str(R.string.player_open))).performClick()
+        val collapse = str(R.string.player_collapse)
+        rule.onNodeWithContentDescription(collapse).assertIsDisplayed()
+
+        Espresso.pressBack()                      // 第一次：只收起播放器，下面的节目详情还在
+        rule.onNodeWithContentDescription(collapse).assertDoesNotExist()
+        rule.onNodeWithText(str(R.string.podcast_play_latest)).assertIsDisplayed()
+
+        Espresso.pressBack()                      // 第二次：才关掉节目详情，回到网格
+        rule.onNodeWithText(str(R.string.podcast_play_latest)).assertDoesNotExist()
+        rule.onNavItem(subscriptions).assertIsSelected()
+    }
+
     @Test
     fun medium_usesRailFab_andShowsSkipButtons() {
         setApp(NavigationLayout.MediumRail)
```

**文件**：`app/src/androidTest/java/com/echopod/presentation/feature/player/FullPlayerTest.kt`（修改，+1）

```diff
@@ -1,18 +1,25 @@
 package com.echopod.presentation.feature.player
 
+import androidx.compose.foundation.clickable
+import androidx.compose.foundation.layout.Box
+import androidx.compose.foundation.layout.fillMaxSize
 import androidx.compose.runtime.getValue
 import androidx.compose.runtime.mutableStateOf
 import androidx.compose.runtime.setValue
+import androidx.compose.ui.Modifier
 import androidx.compose.ui.test.assertHeightIsAtLeast
 import androidx.compose.ui.test.assertIsDisplayed
 import androidx.compose.ui.test.assertIsEnabled
 import androidx.compose.ui.test.assertIsNotEnabled
 import androidx.compose.ui.test.assertIsSelected
 import androidx.compose.ui.test.assertWidthIsAtLeast
+import androidx.compose.ui.test.click
 import androidx.compose.ui.test.junit4.createComposeRule
 import androidx.compose.ui.test.onNodeWithContentDescription
 import androidx.compose.ui.test.onNodeWithText
+import androidx.compose.ui.test.onRoot
 import androidx.compose.ui.test.performClick
+import androidx.compose.ui.test.performTouchInput
 import androidx.compose.ui.unit.dp
 import androidx.test.ext.junit.runners.AndroidJUnit4
 import com.echopod.R
@@ -101,6 +108,24 @@
         rule.onNodeWithContentDescription(str(R.string.player_seek_back, 15)).assertWidthIsAtLeast(48.dp)
     }
 
+    @Test
+    fun blankArea_doesNotPassTouchesToPageBelow() {
+        var clicksBelow = 0
+        rule.setContent {
+            EchoPodTheme {
+                Box(Modifier.fillMaxSize()) {
+                    Box(Modifier.fillMaxSize().clickable { clicksBelow++ })      // 下面的页面
+                    FullPlayer(SampleNowPlaying, context, onEvent = {}, layout = PlayerLayout.Expanded)
+                }
+            }
+        }
+
+        rule.onRoot().performTouchInput { click(center) }                        // 两栏各一半，正中间是空隙
+        rule.onRoot().performTouchInput { click(topLeft) }                       // 状态栏 / 内边距
+
+        rule.runOnIdle { assertEquals(0, clicksBelow) }
+    }
+
     @Test
     fun speedAndSleepTimer_sendEvents() {
         setPlayer()
```

Expanded 两栏各占一半，所以屏幕正中间一定是空隙，不用算坐标。修复前这个测试的结果是下面的页面收到 2 次点击。

---

## Step 2：连接播放服务失败时不崩溃、能重连

**文件**：`app/src/main/java/com/echopod/data/playback/player/MediaControllerPlayer.kt`（修改）

```diff
@@ -2,6 +2,7 @@
 
 import android.content.ComponentName
 import android.content.Context
+import android.util.Log
 import androidx.annotation.VisibleForTesting
 import androidx.core.content.ContextCompat
 import androidx.media3.common.C
@@ -11,6 +12,7 @@
 import com.echopod.data.playback.service.PlaybackService
 import com.google.common.util.concurrent.ListenableFuture
 import dagger.hilt.android.qualifiers.ApplicationContext
+import kotlinx.coroutines.CancellationException
 import kotlinx.coroutines.CoroutineScope
 import kotlinx.coroutines.Dispatchers
 import kotlinx.coroutines.Job
@@ -31,7 +33,7 @@
  *
  * - **线程**：`MediaController` 只能在主线程用，所有方法都先切到 `Dispatchers.Main.immediate`；
  * - **连接**：第一次调用时才连接（`buildAsync`），连上后一直保持（单例，进程内只有一个）；服务被系统杀掉、
- *   连接断开时清空状态，下次调用重新连接；
+ *   连接断开时清空状态，下次调用重新连接；连接失败时这次操作无效，下次调用再连；
  * - **状态**：`Player.Listener.onEvents` 有任何变化就整体重算一次 [PlayerState]；播放中另起一个协程每秒补一次位置
  *   （位置变化不会触发回调）。
  */
@@ -60,7 +62,7 @@
 
     override suspend fun loadIfEmpty(media: PlayerMedia, startPositionMs: Long): Boolean =
         withContext(Dispatchers.Main.immediate) {
-            val controller = controller()
+            val controller = controller() ?: return@withContext false
             if (controller.currentMediaItem != null) return@withContext false
             // 不 prepare：冷启动时不去缓冲网络音频，用户按播放时 play() 再 prepare
             controller.setMediaItem(media.toMediaItem(), startPositionMs)
@@ -98,12 +100,23 @@
     }
 
     private suspend fun withController(block: MediaController.() -> Unit) =
-        withContext(Dispatchers.Main.immediate) { controller().block() }
+        withContext<Unit>(Dispatchers.Main.immediate) { controller()?.block() }
 
-    /** 主线程调用。连接中再次调用会等同一个 future，不会重复连接。 */
-    private suspend fun controller(): MediaController {
+    /**
+     * 主线程调用。连接中再次调用会等同一个 future，不会重复连接。
+     * 连接失败返回 null，并丢掉失败的 future（失败时没有 onDisconnected 回调），下次调用重新连接。
+     */
+    private suspend fun controller(): MediaController? {
         val future = controllerFuture ?: connect().also { controllerFuture = it }
-        return future.await()
+        return try {
+            future.await()
+        } catch (e: CancellationException) {
+            throw e
+        } catch (e: Exception) {
+            Log.w(TAG, "connect to PlaybackService failed", e)
+            if (controllerFuture === future) controllerFuture = null
+            null
+        }
     }
 
     private fun connect(): ListenableFuture<MediaController> {
@@ -171,6 +184,8 @@
         }
 
     private companion object {
+        const val TAG = "MediaControllerPlayer"
+
         /** 位置刷新间隔：迷你播放器的进度线、全屏播放器的时间每秒走一格。 */
         const val POSITION_UPDATE_MS = 1_000L
     }
```

**容易出错的地方：**

- 连接失败时 Media3 **不会**回调 `onDisconnected`，所以要自己把失败的 `controllerFuture` 丢掉，否则之后每次都拿到同一个失败结果。
- `CancellationException` 要照常抛出，否则协程取消会被当成连接失败。
- 清空前比较 `controllerFuture === future`：等待期间别处可能已经重新连接，不能把新的丢掉。
- `loadIfEmpty` 连不上时返回 `false`（没有载入），周四的恢复逻辑就不会去设倍速。

### 测试（设备 +1）

**文件**：`app/src/androidTest/java/com/echopod/data/playback/player/MediaControllerPlayerTest.kt`（修改，+1）

```diff
@@ -1,6 +1,9 @@
 package com.echopod.data.playback.player
 
 import android.content.Context
+import android.content.ContextWrapper
+import android.content.Intent
+import android.content.ServiceConnection
 import android.net.Uri
 import androidx.test.core.app.ApplicationProvider
 import androidx.test.ext.junit.runners.AndroidJUnit4
@@ -68,4 +71,27 @@
         player.seekTo(3_000)
         assertTrue(player.state.value.positionMs >= 3_000)
     }
+
+    /** 第一次绑定服务失败（系统拒绝等）：这次操作无效但不抛异常，下一次操作重新连接。 */
+    @Test
+    fun connectFailure_isIgnored_andNextCallReconnects() = runBlocking<Unit> {
+        var rejected: ServiceConnection? = null
+        val flaky = object : ContextWrapper(context) {
+            override fun bindService(service: Intent, conn: ServiceConnection, flags: Int): Boolean =
+                if (rejected == null) false.also { rejected = conn } else super.bindService(service, conn, flags)
+
+            // 真实系统里绑定失败的连接也能解绑；这里它没有登记过，直接忽略
+            override fun unbindService(conn: ServiceConnection) {
+                if (conn !== rejected) super.unbindService(conn)
+            }
+        }
+        val player = MediaControllerPlayer(flaky)
+        try {
+            assertFalse(withTimeout(10_000) { player.loadIfEmpty(media, 0) })
+            player.setMedia(media, startPositionMs = 0, playWhenReady = true)
+            withTimeout(10_000) { player.state.first { it.isPlaying } }
+        } finally {
+            InstrumentationRegistry.getInstrumentation().runOnMainSync { player.release() }
+        }
+    }
 }
```

用 `ContextWrapper` 让第一次 `bindService` 返回 false，其余走真实服务。两个细节：

- 要写 `runBlocking<Unit>`：最后一个表达式不是 `Unit` 时，JUnit 会报"should be void"，**整个测试类都跑不起来**。
- 要同时处理 `unbindService`：Media3 在失败后会解绑，而这个连接从来没有真的登记过，不忽略会让测试进程崩溃。

修复前的失败信息是 `SecurityException: Session rejected the connection request.`。

---

## Step 3：保护"听完"

规则只针对**已听完**的单集，其他单集照周二的规则写，播放新的一集仍然马上写库：

| 播放的单集 | 位置 < 10 秒时 |
|---|---|
| 没听过的、没听完的 | 照写。一出声就写一次，首页"继续收听"马上换成它 |
| 已听完的（从头播，或刚播完又碰到播放键） | 不写，仍是"听完" |
| 听到一半往回拖到开头 | 照写 |

### 3.1 判断是不是"刚开头"

**文件**：`app/src/main/java/com/echopod/data/playback/PlaybackProgressTracker.kt`（修改）

```diff
@@ -66,3 +66,7 @@ internal class PlaybackProgressTracker(private val saveIntervalMs: Long = DEFAUL
         const val DEFAULT_SAVE_INTERVAL_MS = 10_000L
     }
 }
+
+/** 还在开头、不到一次写库间隔。这样的进度不能覆盖已经记下的"听完"，见 `Media3PlaybackRepository.save`。 */
+internal fun PlaybackProgress.isBriefStart(): Boolean =
+    !isCompleted && positionMs < PlaybackProgressTracker.DEFAULT_SAVE_INTERVAL_MS
```

`PlaybackProgressTracker` 类本身不用改，只在文件末尾加一个函数。

### 3.2 写库前多看一眼

**文件**：`app/src/main/java/com/echopod/data/playback/Media3PlaybackRepository.kt`（修改）

```diff
@@ -6,6 +6,7 @@ import com.echopod.data.playback.player.PlayerMedia
 import com.echopod.data.playback.player.PlayerState
 import com.echopod.di.ApplicationScope
 import com.echopod.domain.playback.model.NowPlaying
+import com.echopod.domain.playback.model.PlaybackProgress
 import com.echopod.domain.playback.model.SleepTimer
 import com.echopod.domain.playback.model.SleepTimerOption
 import com.echopod.domain.playback.repository.PlaybackRepository
@@ -56,7 +57,7 @@ class Media3PlaybackRepository @Inject constructor(
                 tracker.onState(state, clock.instant()).forEach { progress ->
                     // 一次写失败（磁盘满等）不能让收集停掉，否则之后整个进程都不再记进度
                     try {
-                        episodes.saveProgress(progress)
+                        save(progress)
                     } catch (e: CancellationException) {
                         throw e
                     } catch (e: Exception) {
@@ -67,6 +68,19 @@ class Media3PlaybackRepository @Inject constructor(
         }
     }
 
+    /**
+     * 写库。已听完的单集从头播、还不到 10 秒时不写：误点一下、播完后又碰到播放键，都不会把"听完"改回"没听完"。
+     *
+     * 只有开头这几秒才多查一次库，平时约 10 秒一次的写入不查。
+     */
+    private suspend fun save(progress: PlaybackProgress) {
+        if (progress.isBriefStart() && isSavedAsCompleted(progress.episodeId)) return
+        episodes.saveProgress(progress)
+    }
+
+    private suspend fun isSavedAsCompleted(episodeId: String): Boolean =
+        episodes.getEpisode(episodeId)?.episode?.progress?.isCompleted == true
+
     override val nowPlaying: Flow<NowPlaying?> =
         player.state.map { it.toNowPlaying() }.distinctUntilChanged()
 
```

- `isBriefStart()` 放在前面：只有开头这几秒才会去查数据库，之后约 10 秒一次的写入不多查。
- 播到结尾、达到 95% 时 `isCompleted` 是 true，不属于"刚开头"，一定会写。
- 已听完的单集，听到 10 秒以后的**下一次写入**才变回"没听完"。中途没停就是第 10 秒；如果在第 3 秒暂停过，就从那里再往后数 10 秒，也就是第 13 秒。

### 测试（JVM +2）

**文件**：`app/src/test/java/com/echopod/data/playback/Media3PlaybackRepositoryTest.kt`（修改，+2）

```diff
@@ -192,6 +192,34 @@ class Media3PlaybackRepositoryTest {
         assertFalse(player.state.value.playWhenReady)
     }
 
+    @Test
+    fun completedEpisode_replayedBriefly_staysCompleted() = runTest {
+        val repository = repository()
+        repository.play(item, 0)
+        player.state.update { it.copy(positionMs = 40 * MINUTE, isPlaying = false, isEnded = true) }
+        assertTrue(savedProgress()!!.isCompleted)
+
+        repository.togglePlayPause()                                  // 播完后又碰到播放：从头播
+        player.state.update { it.copy(positionMs = 3_000) }
+        repository.togglePlayPause()                                  // 马上暂停
+        assertTrue(savedProgress()!!.isCompleted)
+
+        repository.togglePlayPause()
+        player.state.update { it.copy(positionMs = 13_000) }          // 真的重听
+        assertEquals(13_000L to false, savedProgress()!!.let { it.positionMs to it.isCompleted })
+    }
+
+    @Test
+    fun newEpisode_savesImmediately_andSeekingBackToStartIsSaved() = runTest {
+        val repository = repository()
+        repository.play(item, 0)                                      // 没听过的：一出声就写，"继续收听"马上换成它
+        assertEquals(0L to false, savedProgress()!!.let { it.positionMs to it.isCompleted })
+
+        player.state.update { it.copy(positionMs = 60_000) }
+        repository.seekBy(-57)                                        // 听到一半拖回开头：照写
+        assertEquals(3_000L, savedProgress()!!.positionMs)
+    }
+
     private suspend fun savedProgress() = episodes.getEpisode("e1")?.episode?.progress
 
     private companion object {
```

第一个测试在修复前失败，第二个修复前后都通过：它守着"播放新的一集马上写库"，防止以后把保护规则写宽了。

`PlaybackProgressTrackerTest` 的四个测试都不用改。

---

## Step 4："最新更新"的播放按钮

**文件**：`app/src/main/java/com/echopod/presentation/feature/home/HomeUiState.kt`（修改）

```diff
@@ -50,6 +50,7 @@
  * @param remainingMinutes 正在听（有进度且未听完）时为剩余分钟数，元信息显示"剩余 12 分"；否则 null，显示时长。
  * @param listenProgress 收听进度 0f..1f，规则同 [remainingMinutes]。
  * @param isNew 新单集（Expanded 元信息前的更新圆点）：节目有更新、这一集是节目最新的一集、还没听过。
+ * @param isPlaying 正在出声的就是这一集（右侧按钮显示暂停）；暂停中为 false，但 [status] 仍是"播放中"。
  */
 @Immutable
 data class HomeEpisode(
@@ -62,6 +63,7 @@
     val listenProgress: Float?,
     val status: EpisodeStatus,
     val isNew: Boolean = false,
+    val isPlaying: Boolean = false,
 )
 
 
```

**文件**：`app/src/main/java/com/echopod/presentation/feature/home/HomeUiStateMapper.kt`（修改）

```diff
@@ -53,6 +53,7 @@
         listenProgress = inProgress,
         status = episodeStatusOf(episode.progress, isPlaying = playing?.episodeId == episode.id),
         isNew = isNewEpisode(),
+        isPlaying = playing?.isPlaying == true && playing.episodeId == episode.id,
     )
 }
 
```

**文件**：`app/src/main/java/com/echopod/core/designsystem/component/EpisodeListItem.kt`（修改）

```diff
@@ -236,9 +236,13 @@
     }
 }
 
-/** 节目详情的尾部：48dp 圆形描边播放按钮（边框 1.5 outline，图标 18）。 */
+/**
+ * 列表尾部：48dp 圆形描边播放按钮（边框 1.5 outline，图标 18）。
+ *
+ * @param isPlaying 正在播的就是这一集：显示暂停。
+ */
 @Composable
-fun EpisodePlayButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
+fun EpisodePlayButton(onClick: () -> Unit, modifier: Modifier = Modifier, isPlaying: Boolean = false) {
     val colors = EchoPodTheme.colors
     IconButton(
         onClick = onClick,
@@ -247,8 +251,8 @@
             .border(1.5.dp, colors.outline, CircleShape),
     ) {
         Icon(
-            painter = painterResource(R.drawable.ic_play),
-            contentDescription = stringResource(R.string.player_play),
+            painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
+            contentDescription = stringResource(if (isPlaying) R.string.player_pause else R.string.player_play),
             modifier = Modifier.size(18.dp),
             tint = colors.textPrimary,
         )
```

`isPlaying` 默认 `false`，组件总览和预览里的调用不用改。

**文件**：`app/src/main/java/com/echopod/presentation/feature/home/HomeTwoPane.kt`（修改）

```diff
@@ -275,7 +275,10 @@
                     onClick = { onEvent(HomeEvent.EpisodeClicked(episode.episodeId)) },
                     modifier = Modifier.padding(vertical = 4.dp),
                     trailing = {
-                        EpisodePlayButton(onClick = { onEvent(HomeEvent.PlayEpisodeClicked(episode.episodeId)) })
+                        EpisodePlayButton(
+                            onClick = { onEvent(HomeEvent.PlayEpisodeClicked(episode.episodeId)) },
+                            isPlaying = episode.isPlaying,
+                        )
                     },
                 )
                 Box(
```

只有 Expanded 右栏的行上有播放按钮；Compact、Medium 的行上是下载按钮，不受影响。

### 测试（JVM 改 1 个，设备 +1）

**文件**：`app/src/test/java/com/echopod/presentation/feature/home/HomeViewModelTest.kt`（修改：在已有测试里加断言）

```diff
@@ -129,6 +129,7 @@
 
         val state = viewModel.uiState.value
         assertEquals(EpisodeStatus.Playing, state.latestEpisodes.first { it.episodeId == item.episode.id }.status)
+        assertEquals(listOf(item.episode.id), state.latestEpisodes.filter { it.isPlaying }.map { it.episodeId })
         val card = state.continueListening!!
         assertEquals(item.episode.id, card.episodeId)
         assertEquals(item.episode.title, card.title)
@@ -141,6 +142,10 @@
         playback.togglePlayPause()
         assertEquals(item.episode.id, viewModel.uiState.value.continueListening!!.episodeId)
         assertFalse(viewModel.uiState.value.continueListening!!.isPlaying)
+        // 暂停：按钮变回播放，"播放中"标签还在
+        val pausedRow = viewModel.uiState.value.latestEpisodes.first { it.episodeId == item.episode.id }
+        assertFalse(pausedRow.isPlaying)
+        assertEquals(EpisodeStatus.Playing, pausedRow.status)
     }
```

**文件**：`app/src/androidTest/java/com/echopod/core/designsystem/component/DesignSystemComponentsTest.kt`（修改，+1）

```diff
@@ -189,6 +189,15 @@
         assertEquals(0, opened)
     }
 
+    @Test
+    fun episodePlayButton_showsPauseWhilePlaying() {
+        rule.setContent { EchoPodTheme { EpisodePlayButton(onClick = {}, isPlaying = true) } }
+
+        rule.onNodeWithContentDescription(str(R.string.player_pause))
+            .assertWidthIsAtLeast(48.dp)
+            .assertHeightIsAtLeast(48.dp)
+    }
+
     @Test
     fun continueCard_playAndOpenAreSeparate() {
         var opened = 0
```

---

## Step 5：验证

### 5.1 自动化

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest          # 149
./gradlew :app:lintDebug
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest   # 118
```

整套设备测试约 3 分半。改的过程中只跑相关的类更快：

```bash
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.echopod.presentation.feature.player.FullPlayerTest
```

### 5.2 手动检查（模拟器，真实 HTTPS 播客）

| # | 操作 | 预期 |
|---|---|---|
| 1 | 合上（Compact）：订阅页 → 打开节目 → 打开播放器 → 返回 → 返回 | 第一次只收起播放器，第二次才回到网格 |
| 2 | 首页 → 节目详情页 → 打开播放器 → 返回 | 只收起播放器，详情页还在 |
| 3 | 展开（Expanded）：打开播放器，点两栏中间和四周边缘，再收起 | 下面的页面没有变化 |
| 4 | 播完一集（拖到最后等它结束），点播放后马上暂停 | 节目详情里仍是"已播放" |
| 5 | 在节目详情点一集已播放的，2 秒内暂停；再点播放，听 10 秒以上 | 前者仍是"已播放"；后者变成"没听完"，出现在"继续收听" |
| 6 | 播放一集没听过的，看首页"继续收听" | 一出声就换成这一集，不用等 10 秒 |
| 7 | Expanded 首页播放"最新更新"里的一集，再暂停 | 按钮 ▶ → ⏸ → ▶，"播放中"标签一直在 |

---

## Step 6：M3 回归

Step 2、3 改到了播放和写库，周四做过的 M3 验收要重走一遍。命令和做法见[周四](week-05-playback-thursday.md) Step 7。

| # | 项目 | 结果 |
|---|---|---|
| 1 | 切后台、息屏 25 秒以上，持续播放 | |
| 2 | 通知栏、锁屏、`KEYCODE_MEDIA_PLAY_PAUSE` 都能控制 | |
| 3 | 播放中合上 → 展开 → 旋转，不中断，倍速不变 | |
| 4 | 播 30 秒以上杀进程，重开后停在约 10 秒以内的位置，不自动播放 | |
| 5 | "继续收听"的剩余时间随播放减少，播完后消失 | |
| 6 | 定时 15 分钟到点暂停；"本集结束"在播完时停 | |
| 7 | 荣耀实体机：装 Debug 包，锁屏播放 10 分钟 | |

第 7 项只手动装包（`adb -s <真机序列号> install -r app/build/outputs/apk/debug/app-debug.apk`），**不跑设备测试**。先在"应用启动管理"里关掉自动管理；仍被系统停掉就记下来，不算 M3 不通过。

全部通过后，更新 [development-schedule.md](../development-schedule.md) §7 第 5 周一行：M3 完成日期、单测 149、设备测试 118、遗留问题。第 4 周那一行还是空的，一起补上。

---

## 测试数量变化

| 日期 | JVM 单测 | 设备测试 | 本日新增 |
|---|---|---|---|
| 周四 | 147 | 114 | — |
| 周五 | 149 | 118 | JVM 2（写库规则）、设备 4（返回键、点击穿透、重连、播放按钮） |

---

## 提交顺序一览

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `fix(player):返回键先收起播放器、空白处不穿透` | Step 1 | 单测 147、设备测试 116 |
| 2 | `fix(playback):播放服务连接失败后可重连` | Step 2 | 设备测试 117 |
| 3 | `fix(playback):短暂重播不覆盖已听完状态` | Step 3 | 单测 149 |
| 4 | `fix(home):最新更新播放中的单集显示暂停` | Step 4 | 设备测试 118 |

四个提交改的文件互不重叠，每个都带着自己的测试，单独就能编过；顺序可以换，也可以只挑其中几个先做。

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| 连接失败时用户只看到"按了没反应" | 第 6 周做播放出错提示时，让 `PlayerController` 把失败告诉界面 |
| 重听已听完的单集，不到 10 秒就关掉，不会记住位置 | 有意这样设计：不到 10 秒当作误点 |
| 以后别的页面也加 `BackHandler`，在播放器打开期间才进入组合，又会排到播放器后面 | 播放器盖住全屏时，下面的页面不会有新的用户操作；`EchoPodAppTest` 里的新测试守着现有的情况 |
| 第 6 周改队列、加单集详情时又碰到这些地方 | 每个问题都有测试，改坏了会马上失败 |

---

## 下一步（本文档之外）

第 6 周：单集详情（点单集行不再直接播放）、章节、播放队列。见 [development-schedule.md](../development-schedule.md) 第 6 周。
