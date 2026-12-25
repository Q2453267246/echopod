# EchoPod 编码步骤：第 4 周周五 · 播放服务开工 —— Media3 `PlaybackService`、通知权限与第 4 周验收

> 架构：Clean Architecture + MVVM ｜ 新增：后台播放服务（本周不接入界面）
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 4 周周五 · 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 6（播放）的准备 · 整体计划 [week-04-plan.md](week-04-plan.md) §1.3 决定 14
>
> 前置文档：[week-04-subscriptions-thursday.md](week-04-subscriptions-thursday.md)
>
> **验证情况**：2026-12-10 在临时 worktree 里接着周四的代码按本文完整试写了一遍，你的工作区没有改动。
> - `assembleDebug` 通过；`lintDebug` 没有错误（新增 2 个警告，见 Step 3、Step 4 末尾）。
> - `testDebugUnitTest` 共 **121** 个通过（周四 120 + 本文 1）。
> - `connectedDebugAndroidTest` 在 `Pixel_10_Pro_Fold` 模拟器（API 37）上 **100** 个通过（周四 98 + 本文 2）。
> - Media3 版本：最新稳定版 1.11.1、1.10.1 都要求 `compileSdk` ≥ 36，用 **1.9.4**（Step 1）。

---

## 0. 现状与目标

**已完成（周一到周四）：** 刷新、节目详情、订阅页三种形态。迷你播放器的数据来自 `FakePlaybackRepository`（`PlaybackModule` 绑定），点播放 / 暂停只是改内存里的状态，没有声音。

**本日要做：**

1. 依赖：Media3 `exoplayer`、`session`（Step 1）。
2. `PlaybackService`：`MediaSessionService` + `ExoPlayer` + `MediaSession`（Step 2）。
3. 清单：服务声明、前台服务和通知权限（Step 3）。
4. 通知权限请求函数：写好、测好，**本周不调用**（Step 4）。
5. 测试：JVM 1 个、设备 2 个（Step 5）。
6. 第 4 周验收（Step 7）。

**不做：** 把 `FakePlaybackRepository` 换成真实实现、迷你播放器接入服务（第 5 周周一，计划 §1.3 决定 14）；播放队列、倍速、睡眠定时；自定义通知按钮（快退 15 / 快进 30，第 5 周）。

**完成标准：**

1. `PlaybackServiceTest` 在模拟器上通过：`MediaController` 能连上服务，能播放、暂停一段本地音频。
2. App 其他功能不受影响（迷你播放器仍是 Fake 数据）。
3. 四个 Gradle 检查全部通过。

### 设计决定

| # | 决定 | 原因 |
|---|---|---|
| 1 | **Media3 用 1.9.4**，不用最新的 1.11.1 | 计划 §1.4："以最新稳定版为准，要求更高 `compileSdk` 时用能编过的最高版本"。1.10.0 起要求 `compileSdk 36`（`checkDebugAarMetadata` 报错），1.9.4 能编过，而且不会顶高 `androidx.core` / `annotation` 等已有依赖的版本（试写时对比了 `dependencies` 输出）。升 `compileSdk` 要另外评估，和 OkHttp 5.4（同样要求 36）一起处理 |
| 2 | `PlaybackService` 放在 `data/playback/service/` | 计划 §2 周五。播放器是"播放"这项数据的来源，界面只通过会话 / 仓库接口和它打交道；第 5 周的 `Media3PlaybackRepository` 也放在 `data/playback/` |
| 3 | 音频属性 `USAGE_MEDIA` + `AUDIO_CONTENT_TYPE_SPEECH`，`handleAudioFocus = true`，`setHandleAudioBecomingNoisy(true)` | 播客是人声（系统在通话、导航播报时的处理更合适）；音频焦点交给 ExoPlayer 自己处理；拔耳机暂停，不突然外放 |
| 4 | 点通知回到 App：用 `packageManager.getLaunchIntentForPackage(packageName)` 构造 `PendingIntent`，不写 `MainActivity::class` | data 层不依赖界面层（`MainActivity` 在根包，引用它会让服务知道界面的具体类） |
| 5 | `onTaskRemoved`：正在播放就继续，没在播放（暂停、没有内容、播完）就 `stopSelf()` | 用户划掉 App 时还在听，应该继续；没在听就别在后台空占一个服务。用 `Player` 的状态判断，不依赖 Media3 各版本默认实现的差异 |
| 6 | 服务 `exported="true"` + `androidx.media3.session.MediaSessionService` intent-filter | 系统媒体控制、蓝牙、Android Auto 在别的进程，要能通过 `MediaController` 连进来；这是 Media3 要求的声明方式 |
| 7 | **通知权限请求不自己保存"问过没有"**：`rememberNotificationPermissionRequester(alreadyAsked, onAsked)`，由调用方传入 / 记录 | 计划要求"拒绝后不再追问"，这需要跨进程记住。存储属于 data 层（DataStore 设置），第 5 周接入时由 `MainShellViewModel` 读写，界面层不直接碰存储。今天把判断规则抽成纯函数 `shouldRequestNotificationPermission` 并写 JVM 单测 |
| 8 | 测试音频**在测试里现场生成**：8 kHz 单声道 16 位静音 WAV，写到 cache 目录 | 计划要求不往仓库放音频；WAV 文件头只有 44 字节，自己写比加测试资源简单，也不需要网络 |
| 9 | 测试里 `MediaController` 的所有调用都放在主线程（`runOnMainSync`） | `MediaController` 只能在它的"应用 Looper"线程上用；测试线程没有 Looper，`buildAsync` 会用主线程 |

---

## 0.1 文件位置一览

```text
app/
├── build.gradle.kts                                                     # 修改（Step 1）
├── src/main/
│   ├── AndroidManifest.xml                                              # 修改（Step 3）
│   └── java/com/echopod/
│       ├── data/playback/service/PlaybackService.kt                     # 新建（Step 2）
│       └── presentation/shell/NotificationPermission.kt                 # 新建（Step 4）
├── src/test/java/com/echopod/presentation/shell/
│   └── NotificationPermissionTest.kt                                    # 新建（Step 5）
└── src/androidTest/java/com/echopod/data/playback/service/
    └── PlaybackServiceTest.kt                                           # 新建（Step 5）
gradle/libs.versions.toml                                                # 修改（Step 1）
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `libs.versions.toml` | `gradle/libs.versions.toml` | — | 修改 | Step 1 |
| `build.gradle.kts` | `app/build.gradle.kts` | — | 修改 | Step 1 |
| `PlaybackService.kt` | `app/src/main/java/com/echopod/data/playback/service/PlaybackService.kt` | `com.echopod.data.playback.service` | 新建 | Step 2 |
| `AndroidManifest.xml` | `app/src/main/AndroidManifest.xml` | — | 修改 | Step 3 |
| `NotificationPermission.kt` | `app/src/main/java/com/echopod/presentation/shell/NotificationPermission.kt` | `com.echopod.presentation.shell` | 新建 | Step 4 |
| `NotificationPermissionTest.kt` | `app/src/test/java/com/echopod/presentation/shell/NotificationPermissionTest.kt` | `com.echopod.presentation.shell` | 新建 | Step 5 |
| `PlaybackServiceTest.kt` | `app/src/androidTest/java/com/echopod/data/playback/service/PlaybackServiceTest.kt` | `com.echopod.data.playback.service` | 新建 | Step 5 |

**为什么这样放：**

- **`data/playback/service/`**：和已有的 `data/playback/FakePlaybackRepository.kt`、`data/playback/local/` 同一个功能目录；单独一个 `service` 子包，因为它是 Android 组件（要在清单里声明），和普通的仓库实现区分开。
- **`NotificationPermission.kt` 在 `presentation/shell/`**：权限请求要用 Activity 的结果回调，只能在界面层；第一次播放的入口（迷你播放器、节目详情的"播放最新一集"）分散在多个页面，统一由外壳处理，所以放 shell。
- **测试的包和被测类一致**：`PlaybackServiceTest` 在 `data.playback.service`，`NotificationPermissionTest` 在 `presentation.shell`（要访问 `internal` 函数）。

---

## Step 0：开工前

1. 周四的代码已合入，单测 120、设备测试 98 通过。
2. 模拟器 `Pixel_10_Pro_Fold` 可用（`ANDROID_SERIAL=emulator-5554`，**不要**在真机上跑 `connectedDebugAndroidTest`：测试结束时会卸载 App、清空数据）。

---

## Step 1：依赖

**文件**：`gradle/libs.versions.toml`（修改）

```toml
[versions]
media3 = "1.9.4"              # 1.10 起要求 compileSdk 36

[libraries]
media3-exoplayer = { module = "androidx.media3:media3-exoplayer", version.ref = "media3" }
media3-session = { module = "androidx.media3:media3-session", version.ref = "media3" }
```

**文件**：`app/build.gradle.kts`（修改）

```kotlin
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
```

版本是怎么试出来的（以后升级时照着做）：

```sh
# 改 media3 版本后只跑这一个任务，几秒就能看到是否要求更高的 compileSdk / AGP
./gradlew :app:checkDebugAarMetadata
# 看会不会顶高已有依赖（比如 androidx.core、Compose）
./gradlew :app:dependencies --configuration debugRuntimeClasspath
```

| 版本 | 结果 |
|---|---|
| 1.11.1（最新稳定版） | `media3-exoplayer`、`extractor`、`container`、`datasource` 都要求 `compileSdk` ≥ 36 |
| 1.10.1 | 同上 |
| **1.9.4** | 通过；`androidx.core` 仍是 1.15.0、`annotation` 1.10.0，和加 Media3 之前一样 |

---

## Step 2：`PlaybackService`

**文件**：`app/src/main/java/com/echopod/data/playback/service/PlaybackService.kt`（新建）

- 不需要 Hilt 注入（今天没有依赖），所以不加 `@AndroidEntryPoint`；第 5 周要注入仓库时再加。
- `MediaSessionService` 会在播放开始时自己调用 `startForeground` 并显示媒体通知，暂停一段时间后退出前台，不用自己写通知。

```kotlin
package com.echopod.data.playback.service

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * 后台播放服务：一个 [ExoPlayer] + 一个 [MediaSession]，界面和系统（通知栏、锁屏、耳机按键、蓝牙）都通过会话控制它。
 *
 * 第 4 周只建好服务、用 `MediaController` 验证能连上并播放（`PlaybackServiceTest`）；
 * 迷你播放器仍然读 `FakePlaybackRepository`，第 5 周周一换成基于 `MediaController` 的实现。
 *
 * - 音频属性：`USAGE_MEDIA` + `AUDIO_CONTENT_TYPE_SPEECH`（播客是人声）；`handleAudioFocus = true` 让 ExoPlayer 自己处理音频焦点
 *   （来电、别的 App 播放时暂停或压低音量）。
 * - `setHandleAudioBecomingNoisy(true)`：拔耳机 / 蓝牙断开时暂停，不外放。
 * - 媒体通知和前台服务由 [MediaSessionService] 自动管理：开始播放时进入前台，暂停一段时间后退出前台。
 *
 * 放在 data 层：它是播放这项"数据源"的实现细节，界面只通过会话 / 仓库接口和它打交道。
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        mediaSession = MediaSession.Builder(this, player)
            .apply { sessionActivity()?.let(::setSessionActivity) }
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    /**
     * 用户从最近任务里划掉 App：正在播放就继续（通知栏还能控制），没在播放就停掉服务，不在后台空占资源。
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    /**
     * 点通知回到 App。用启动 Intent 而不是直接写 `MainActivity::class`：data 层不依赖界面层的类。
     */
    private fun sessionActivity(): PendingIntent? {
        val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return null
        return PendingIntent.getActivity(
            this,
            0,
            launch,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
```

---

## Step 3：清单

**文件**：`app/src/main/AndroidManifest.xml`（修改）

修改后的完整文件：

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <!-- 下载 RSS 和封面 -->
    <uses-permission android:name="android.permission.INTERNET" />

    <!-- 后台播放：媒体会话服务在播放时进入前台（Android 14 起前台服务必须声明类型和对应权限） -->
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />
    <!-- Android 13 起显示媒体通知要运行时权限；拒绝也能播放，只是通知栏没有控制按钮 -->
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

    <application
        android:name=".EchoPodApplication"
        android:icon="@drawable/ic_echopod"
        android:label="@string/app_name"
        android:supportsRtl="true"
        android:theme="@style/Theme.EchoPod">
        <activity
            android:name=".MainActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

        <!-- exported：系统界面、蓝牙、Android Auto 等其他进程要通过 MediaController 连接 -->
        <service
            android:name=".data.playback.service.PlaybackService"
            android:exported="true"
            android:foregroundServiceType="mediaPlayback">
            <intent-filter>
                <action android:name="androidx.media3.session.MediaSessionService" />
            </intent-filter>
        </service>
    </application>
</manifest>
```

| 声明 | 为什么需要 |
|---|---|
| `FOREGROUND_SERVICE` | 所有前台服务都要（Android 9 起） |
| `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Android 14（API 34）起，前台服务必须声明类型并申请对应权限；`targetSdk 35` 不声明的话 `startForeground` 直接抛 `MissingForegroundServiceTypeException` |
| `POST_NOTIFICATIONS` | Android 13 起显示通知要运行时授权；不授权也能播放，只是媒体通知不出现在通知栏（仍在任务管理器里） |
| `foregroundServiceType="mediaPlayback"` | 和上面的权限对应 |

`lintDebug` 会对服务报一个 `ExportedService` 警告（"导出的服务没有要求权限"）。媒体会话服务必须让系统界面、蓝牙等外部控制器连接，不能加权限；第 5 周在 `MediaSession.Callback.onConnect` 里限制可用命令（见风险表）。

---

## Step 4：通知权限请求

**文件**：`app/src/main/java/com/echopod/presentation/shell/NotificationPermission.kt`（新建）

本周只写好，**不调用**：第 5 周周一迷你播放器接入真实播放时，在第一次播放前调用（届时由 `MainShellViewModel` 从设置里读写"问过没有"）。

```kotlin
package com.echopod.presentation.shell

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/**
 * 是否要弹出通知权限对话框。纯函数，JVM 单测直接测。
 *
 * - Android 12 及以下没有这个运行时权限；
 * - 已经授权不用问；
 * - 问过一次（不管同意还是拒绝）不再问：拒绝了照常播放，只是通知栏没有控制按钮，不反复打扰。
 */
internal fun shouldRequestNotificationPermission(sdkInt: Int, granted: Boolean, alreadyAsked: Boolean): Boolean =
    sdkInt >= Build.VERSION_CODES.TIRAMISU && !granted && !alreadyAsked

/**
 * 返回一个函数：第一次播放前调用，需要时弹出系统的通知权限对话框（Android 13+）。
 *
 * "问过没有"由调用方保存并传入（[alreadyAsked]、[onAsked]）：要跨进程记住，第 5 周接入时存到设置里
 * （`MainShellViewModel` 收到第一次播放时读写）。这里不自己存，避免界面层直接读写存储。
 *
 * 结果不用处理：拒绝也能播放。
 */
@Composable
fun rememberNotificationPermissionRequester(alreadyAsked: Boolean, onAsked: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val currentAlreadyAsked by rememberUpdatedState(alreadyAsked)
    val currentOnAsked by rememberUpdatedState(onAsked)
    return remember(context, launcher) {
        {
            val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (shouldRequestNotificationPermission(Build.VERSION.SDK_INT, granted, currentAlreadyAsked)) {
                currentOnAsked()
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
```

第 5 周的调用方式（示意）：

```kotlin
val requestNotificationPermission = rememberNotificationPermissionRequester(
    alreadyAsked = uiState.notificationPermissionAsked,
    onAsked = { viewModel.onEvent(MainShellEvent.NotificationPermissionAsked) },
)
// 第一次播放前
requestNotificationPermission()
```

`lintDebug` 会在 `Manifest.permission.POST_NOTIFICATIONS` 上报 `InlinedApi` 警告：lint 看不出 API 判断写在 `shouldRequestNotificationPermission` 里。这个常量只是字符串，编译时内联，在 API 26 上不会崩；低于 33 时函数直接返回、不会发起请求。

---

## Step 5：测试

### 5.1 JVM（1 个）

**文件**：`app/src/test/java/com/echopod/presentation/shell/NotificationPermissionTest.kt`（新建）

`Build.VERSION_CODES.TIRAMISU` 是编译期常量，JVM 单测里能直接用（不会碰到 android.jar 的 "Stub!"）。

```kotlin
package com.echopod.presentation.shell

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationPermissionTest {

    @Test
    fun onlyAsksOnce_onAndroid13AndAbove_whenNotGranted() {
        assertTrue(shouldRequestNotificationPermission(sdkInt = 33, granted = false, alreadyAsked = false))
        assertFalse(shouldRequestNotificationPermission(sdkInt = 32, granted = false, alreadyAsked = false))  // 12L 没有这个权限
        assertFalse(shouldRequestNotificationPermission(sdkInt = 35, granted = true, alreadyAsked = false))
        assertFalse(shouldRequestNotificationPermission(sdkInt = 35, granted = false, alreadyAsked = true))  // 拒绝过不再问
    }
}
```

### 5.2 设备（2 个）

**文件**：`app/src/androidTest/java/com/echopod/data/playback/service/PlaybackServiceTest.kt`（新建）

- 连的是清单里声明的真实服务（`SessionToken` + `ComponentName`），和第 5 周界面的连接方式一样。
- 用 `Player.Listener.onIsPlayingChanged` + `CountDownLatch` 等待状态变化，不 `sleep`。
- `@After` 里 `stop()` + `release()`：断开后服务没有控制器、也没在播放，会自己停掉，不影响后面的测试。

```kotlin
package com.echopod.data.playback.service

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 播放服务：用 [MediaController] 连接真实的 [PlaybackService]，和第 5 周界面的连接方式一样。
 *
 * [MediaController] 只能在创建它的线程（这里是主线程）上调用，所以所有操作都包在 [onMain] 里。
 * 音频是测试里现场生成的几秒静音 WAV，写到 cache 目录，仓库里不放音频文件。
 */
@RunWith(AndroidJUnit4::class)
class PlaybackServiceTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var controller: MediaController

    @Before
    fun connect() {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        // buildAsync 在没有 Looper 的测试线程上调用时，回调和后续调用都在主线程
        controller = MediaController.Builder(context, token).buildAsync().get(10, TimeUnit.SECONDS)
    }

    @After
    fun release() {
        onMain {
            controller.stop()
            controller.release()
        }
    }

    @Test
    fun controllerConnects_toEmptyPlayer() {
        onMain {
            assertTrue(controller.isConnected)
            assertEquals(0, controller.mediaItemCount)
            assertEquals(Player.STATE_IDLE, controller.playbackState)
        }
    }

    @Test
    fun playAndPause_localWav() {
        val wav = writeSilentWav(File(context.cacheDir, "playback-test.wav"), seconds = 5)
        val playing = CountDownLatch(1)
        val paused = CountDownLatch(1)
        onMain {
            controller.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (isPlaying) playing.countDown() else if (playing.count == 0L) paused.countDown()
                }
            })
            controller.setMediaItem(MediaItem.fromUri(Uri.fromFile(wav)))
            controller.prepare()
            controller.play()
        }

        assertTrue("没有开始播放", playing.await(10, TimeUnit.SECONDS))
        onMain { assertTrue(controller.isPlaying) }

        onMain { controller.pause() }

        assertTrue("没有暂停", paused.await(5, TimeUnit.SECONDS))
        onMain { assertFalse(controller.isPlaying) }
    }

    private fun onMain(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

    /** 8 kHz、单声道、16 位 PCM 的静音 WAV：44 字节文件头 + 全 0 采样。 */
    private fun writeSilentWav(file: File, seconds: Int): File {
        val sampleRate = 8_000
        val dataSize = sampleRate * 2 * seconds
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + dataSize); put("WAVE".toByteArray())
            put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1)   // PCM、单声道
            putInt(sampleRate); putInt(sampleRate * 2); putShort(2); putShort(16)
            put("data".toByteArray()); putInt(dataSize)
        }
        file.outputStream().use {
            it.write(header.array())
            it.write(ByteArray(dataSize))
        }
        return file
    }
}
```

---

## Step 6：验证

### 6.1 自动化

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
./gradlew :app:lintDebug
```

预期：单测 **121**；设备测试 **100**；lint 没有错误（新增 2 个警告，见 Step 3、Step 4 末尾）。

只跑播放服务的两个测试：

```sh
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.echopod.data.playback.service.PlaybackServiceTest
```

### 6.2 试写时记录的系统行为（给第 5 周用）

模拟器 `Pixel_10_Pro_Fold`，API 37，`targetSdk 35`。跑 `PlaybackServiceTest` 时 `adb logcat` 里能看到：

| 时刻 | 日志（节选） | 说明 |
|---|---|---|
| `play()` 后约 0.2 秒 | `ActivityManager: Background started FGS: Allowed [... cmp=com.echopod/.data.playback.service.PlaybackService ...; code:ACTIVITY_STARTER ...]` | Media3 在开始播放时把服务转为前台。这里是被**允许**的"后台启动前台服务"：测试进程算作有可见界面的调用方 |
| 播放中 | `MediaSessionService: onSessionPlaybackStateChanged: ... state=PLAYING(3)` | 系统媒体会话收到播放状态（通知栏、锁屏控制读的就是它） |
| `pause()` 后 | `state=PAUSED(2)` | — |
| `release()` 后 | `destroySessionLocked` | 控制器断开、服务停止 |

**第 5 周要注意：**

1. Android 12 起，App 在后台时**不能**启动前台服务（`ForegroundServiceStartNotAllowedException`）。由界面上的播放按钮触发（App 在前台）没问题；从通知栏、蓝牙耳机按键恢复播放时，由系统通过媒体会话调用，Media3 会处理，**不要**自己在后台 `startForegroundService`。
2. 本周模拟器上没有授予 `POST_NOTIFICATIONS`，媒体通知不会出现在通知栏。第 5 周接入第一次播放的权限请求后，再手动验证"锁屏 / 通知栏暂停"。
3. 测试里的音频只有几秒，服务在 `release()` 后很快停止；第 5 周手动验证时用真实节目（几十分钟），观察暂停后多久退出前台（Media3 默认在暂停约 10 分钟后停止前台状态）。

### 6.3 手动检查

计划里写的"测试运行时观察通知栏出现媒体通知、锁屏后用通知栏按钮暂停"今天**做不了**：

- 测试播放只有不到 1 秒（播放 → 立刻暂停）；
- 模拟器上没有授予通知权限（Step 4 的请求本周不调用），通知不会显示。

改为在第 5 周周一接入界面后验证（见 6.2 第 2 条）。今天只确认 App 其他功能不受影响：首页、订阅页、节目详情照常，迷你播放器的播放 / 暂停仍然只改 Fake 状态。

---

## Step 7：第 4 周验收

| # | 项目 | 试写结果 |
|---|---|---|
| 1 | 首页（三种断点）→ 节目详情 → 返回，首页滚动位置和 Tab 不变 | 通过（周二 9.2） |
| 2 | `trim-latest` 后刷新：首页"N 个节目有更新"、更新圆点、订阅页"有更新 N"和未听数都出现；进入节目详情后该节目的圆点和未听数清零 | 通过（周一 8.2、周四 8.2 第 2 步） |
| 3 | 断网刷新：首页显示一次“刷新失败”短时 Toast，订阅页对应节目显示"刷新失败 · 显示缓存"，缓存仍可浏览 | 周一已验证旧版首页提示，Toast 改版后需用真实 RSS 复测。订阅页"刷新失败"副标题由 `SubscriptionsScreenTest` 覆盖；种子节目走本地拦截器，断网也能刷新成功，模拟器上看不到这个状态，要用真实导入的节目断网验证 |
| 4 | 订阅页三种断点和浅 / 深色对照设计稿，差异已记录 | 通过（周三 8.2、周四 8.2 的差异表） |
| 5 | 周四的四种折叠 / 展开变化全部通过 | 通过（周四 8.2；"Compact 滚到底 → 展开"按设计决定 6 调整） |
| 6 | 取消订阅后节目从首页、订阅页消失；重新导入同一地址，旧进度还在 | 消失：通过（周二、周四）。重新导入后进度还在由周二 `UnsubscribeUseCase` 只改 `isSubscribed` 保证；同一会话里重新选中同一个节目的已知问题见周三风险表 |
| 7 | 四个 Gradle 检查全部通过；更新 [development-schedule.md](../development-schedule.md) §7 进度表 | 检查通过（见本文开头）；进度表在你合入后更新 |

### 测试数量变化

| 日期 | JVM 单测 | 设备测试 | 本日新增 |
|---|---|---|---|
| 第 3 周结束 | 93 | 69 | — |
| 周一 | 100 | 77 | JVM 7、设备 8 |
| 周二 | 111 | 86 | JVM 11、设备 9 |
| 周三 | 119 | 92 | JVM 8、设备 6 |
| 周四 | 120 | 98 | JVM 1、设备 6 |
| 周五 | 121 | 100 | JVM 1、设备 2 |

---

## 提交顺序一览

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `build:引入 Media3` | Step 1 | `assembleDebug` 通过 |
| 2 | `feat(playback):添加 MediaSessionService 播放服务` | Step 2、Step 3 | `assembleDebug`、`lintDebug` 通过 |
| 3 | `feat(shell):通知权限请求` | Step 4、`NotificationPermissionTest.kt` | 单测 121 |
| 4 | `test(playback):播放服务连接与播放测试` | `PlaybackServiceTest.kt` | 设备测试 100 |

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| 停在 Media3 1.9.x，后面的修复拿不到 | 记进第 5 周以后的升级清单：`compileSdk` 升到 36 时（还要看 AGP 8.13 是否支持）和 OkHttp 5.4 一起升 |
| 服务 `exported="true"`，别的 App 也能连上来控制播放 | 这是媒体 App 的标准做法（系统界面、蓝牙要用）；第 5 周在 `MediaSession.Callback.onConnect` 里按需限制可用命令 |
| 通知权限只问一次，用户拒绝后就再也看不到媒体通知 | 第 9 周设置页加"通知"一项，跳转系统设置 |

---

## 下一步（本文档之外）

第 5 周周一：`Media3PlaybackRepository` 替换 `FakePlaybackRepository`（只改 `PlaybackModule` 一处绑定），迷你播放器接入真实播放；第一次播放前调用本日的通知权限请求。见 [development-schedule.md](../development-schedule.md) 第 5 周。
