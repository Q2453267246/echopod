# EchoPod 编码步骤：第 5 周周一 · 真实播放 —— `Media3PlaybackRepository`、MediaController 连接与播放入口

> 架构：Clean Architecture + MVVM ｜ 换掉：`FakePlaybackRepository`（只改 `PlaybackModule` 的绑定）｜ 新增：`PlayerController` 抽象、播放单集 UseCase
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 5 周周一 · 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 4 第 2、4、5 项 · 整体计划 [week-05-plan.md](week-05-plan.md)
>
> 前置文档：[week-04-playback-friday.md](../week-04/week-04-playback-friday.md)（`PlaybackService`、通知权限请求函数）
>
> **验证情况**：2026-12-17 在临时 worktree 里接着第 4 周周五的代码按本文完整试写了一遍，你的工作区没有改动。本文的代码从试写代码里按天截取，周一结束时的代码单独编译、跑过测试。
>
> - `assembleDebug` 通过。
> - `testDebugUnitTest` 共 **128** 个通过（第 4 周结束 121 + 本文 7）。
> - `connectedDebugAndroidTest` 在 `Pixel_10_Pro_Fold` 模拟器（API 37）上 **107** 个（第 4 周结束 104 + 本文 3）。第一次整套跑有 1 个失败：`PlaybackServiceTest.controllerConnects_toEmptyPlayer` 被前一个测试留在服务里的单集影响，加了 Step 7.2 的 `clearPlaybackService` 后通过（见设计决定 12）。

---

## 0. 现状与目标

**已完成（第 4 周）：** `PlaybackService`（`MediaSessionService` + ExoPlayer）能被 `MediaController` 连上并播放；通知权限请求函数 `rememberNotificationPermissionRequester` 写好但没有调用。迷你播放器的数据仍来自 `FakePlaybackRepository`，节目详情的"播放最新一集"、单集行，首页"最新更新"的播放键都是空操作。

> 第 4 周文档写的设备测试是 100 个；实际合入后（第 4 周周四、周五的修订）是 **104** 个，本文以 104 为起点。

**本日要做：**

1. domain：`NowPlaying` 改成播放器的原始值（单集 ID、位置、时长）；`PlaybackRepository.play`；`PlayEpisodeUseCase`（Step 1）。
2. 设置里记"通知权限问过没有"（Step 2）。
3. 按 ID 取一集（带进度和节目）（Step 3）。
4. 播放器抽象 `PlayerController` 和真实实现 `MediaControllerPlayer`（Step 4）。
5. `Media3PlaybackRepository` 替换 Fake，只改 `PlaybackModule`（Step 5）。
6. 所有播放入口汇到外壳：第一次播放前请求通知权限，再交给 `MainShellViewModel`（Step 6）。
7. 测试：JVM 7 个、设备 3 个（Step 7）。

**不做：** 进度写库、冷启动恢复（周二）；全屏播放器、拖动进度（周三）；倍速、定时关闭（周四）；单集详情（第 6 周，在那之前点单集行直接播放）。

**完成标准：**

1. 节目详情点"播放最新一集"或单集的播放键，有声音，迷你播放器显示这一集（标题、节目、封面、进度每秒走）。
2. 第一次播放时（Android 13+）弹通知权限，之后不再弹；同意后通知栏、锁屏有媒体控制。
3. 切后台、锁屏继续播放；迷你播放器的播放 / 暂停、快退 15、快进 30 控制的是真实播放。
4. 四个 Gradle 检查全部通过。

### 设计决定

| # | 决定 | 原因 |
|---|---|---|
| 1 | **抽出 `PlayerController` 接口**（`data/playback/player/`），`Media3PlaybackRepository` 只依赖它；真实实现 `MediaControllerPlayer`，JVM 单测用内存里的 `FakePlayerController` | 路线图阶段 4"测试：抽象出 `PlayerController` 接口来测进度保存逻辑"。`MediaController` 要主线程 Looper、要连服务，JVM 上测不了；翻译规则（状态 → `NowPlaying`、播完再按播放从头开始）在 JVM 上测 |
| 2 | **播放器是唯一的数据源**：仓库不另存"当前单集"，`nowPlaying` 直接由播放器状态映射 | Activity 重建、从通知栏 / 蓝牙操作后，界面读到的都是服务里真实的内容；两份状态迟早不一致 |
| 3 | `NowPlaying` 只放原始值（`positionMs`、`durationMs`），`progress`、`remainingMinutes` 改为计算属性 | 原来的 `progress`、`remainingMinutes` 是 Fake 编出来的；全屏播放器（周三）要显示精确时间，迷你播放器要比例，从同一组原始值算 |
| 4 | `isPlaying = playWhenReady && !isEnded`：缓冲中也算"在播" | 按下播放到真正出声之间（网络缓冲）按钮应该已经是"暂停"，否则用户会以为没按到再按一次 |
| 5 | **时长**：播放器读到真实时长前用 RSS 的 `itunes:duration`（放进 `MediaItem` 的 extras） | 刚开始播的一两秒内迷你播放器的进度条和"剩余 N 分"就能显示；RSS 没写时长时为 0，进度条为空 |
| 6 | `MediaItem` 的标题 / 节目名 / 封面写进 `MediaMetadata`，`mediaType = MEDIA_TYPE_PODCAST_EPISODE`；节目 ID 写进 extras | 通知栏、锁屏、车机读的是 `MediaMetadata`；控制器拿回来的 `MediaItem` 不一定带音频地址（跨进程时 `localConfiguration` 为空），所以状态里需要的字段都走 metadata |
| 7 | `MediaControllerPlayer`：所有调用切到 `Dispatchers.Main.immediate`；第一次调用时才连接，连上后单例一直保持；`onDisconnected` 时清空状态，下次调用重连 | `MediaController` 只能在主线程用；冷启动不用立刻连服务（周二的恢复会触发连接）；服务被系统回收后能自己恢复 |
| 8 | 状态更新：`Player.Listener.onEvents` 有任何变化就整体重算；播放中另起协程每 **1 秒**补一次位置 | 位置变化不会触发回调；迷你播放器的进度线、全屏播放器的时间每秒走一格就够，不需要更密 |
| 9 | **`PlayEpisodeUseCase`**：点的就是正在播的这一集 → 播放 / 暂停；换一集 → 有进度且没听完的从上次位置接着播，听完的、没听过的从头播；单集不存在 → 返回 false | 首页"继续收听"的播放键和节目详情里同一集的播放键，按下应该是暂停而不是从存档位置重新载入 |
| 10 | **所有播放入口汇到外壳**：页面只把 `onPlayEpisode(episodeId)` 往上交，外壳先调用第 4 周的通知权限请求，再发 `MainShellEvent.PlayEpisode` | 入口分散在首页、节目详情（页面和栏内两种宿主）、订阅页；权限只应该在一个地方问。页面的 ViewModel 不需要依赖播放 UseCase |
| 11 | **"问过通知权限"存在设置里**（`AppSettings.notificationPermissionAsked`，DataStore 键 `notification_permission_asked`） | 第 4 周周五决定 7：请求函数不自己记，由调用方读写；要跨进程、跨重启记住，属于 data 层 |
| 12 | 设备测试共用同一个播放服务，测试结束时**清空服务**（`clearPlaybackService`：stop + clearMediaItems + release） | 试写时整套跑，`MediaControllerPlayerTest` 留在服务里的单集让后面的 `PlaybackServiceTest`（期待空播放器）失败；`release()` 只是断开控制器，服务里的内容还在 |
| 13 | 点单集行（`EpisodeClicked`）**先直接播放**，代码里留 `TODO(第 6 周)` | 单集详情页第 6 周才有；Compact 首页"最新更新"的行上没有单独的播放键，不接的话 Compact 上没有地方能播放最新单集 |
| 14 | `FakePlaybackRepository` 去掉 `@Inject` / `@Singleton`，留在 `main` 给两种测试用；新增同样放在 `main` 的 `FakeSettingsRepository` | 和第 3 周 `FakePodcastRepository` 的做法一致：JVM 单测和外壳 UI 测试都要用，`main` 是两边都能看到的源集 |

---

## 0.1 文件位置一览

```text
app/src/
├── androidTest/java/com/echopod/
│   ├── data/
│   │   ├── playback/
│   │   │   ├── player/
│   │   │   │   └── MediaControllerPlayerTest.kt
│   │   │   └── service/
│   │   │       └── PlaybackServiceTest.kt
│   │   └── podcast/
│   │       └── PodcastRepositoryImplTest.kt
│   ├── presentation/shell/
│   │   └── EchoPodAppTest.kt
│   └── testing/
│       ├── ComposeTestUtils.kt
│       ├── PlaybackServiceCleaner.kt
│       └── SilentWav.kt
├── main/java/com/echopod/
│   ├── data/
│   │   ├── playback/
│   │   │   ├── player/
│   │   │   │   ├── MediaControllerPlayer.kt
│   │   │   │   ├── PlayerController.kt
│   │   │   │   └── PlayerMediaMapping.kt
│   │   │   ├── FakePlaybackRepository.kt
│   │   │   └── Media3PlaybackRepository.kt
│   │   ├── podcast/
│   │   │   ├── local/
│   │   │   │   └── EpisodeDao.kt
│   │   │   ├── FakePodcastRepository.kt
│   │   │   └── PodcastRepositoryImpl.kt
│   │   └── settings/
│   │       ├── FakeSettingsRepository.kt
│   │       └── SettingsRepositoryImpl.kt
│   ├── di/
│   │   └── PlaybackModule.kt
│   ├── domain/
│   │   ├── playback/
│   │   │   ├── model/
│   │   │   │   └── NowPlaying.kt
│   │   │   ├── repository/
│   │   │   │   └── PlaybackRepository.kt
│   │   │   └── usecase/
│   │   │       └── PlayEpisodeUseCase.kt
│   │   ├── podcast/repository/
│   │   │   └── EpisodeRepository.kt
│   │   └── settings/
│   │       ├── model/
│   │       │   └── AppSettings.kt
│   │       └── usecase/
│   │           └── NotificationPermissionAskedUseCase.kt
│   └── presentation/
│       ├── feature/
│       │   ├── home/
│       │   │   └── HomeRoute.kt
│       │   ├── podcast/
│       │   │   └── PodcastDetailRoute.kt
│       │   └── subscriptions/
│       │       └── SubscriptionsRoute.kt
│       ├── navigation/
│       │   └── EchoPodNavHost.kt
│       └── shell/
│           ├── EchoPodApp.kt
│           ├── MainShellUiState.kt
│           ├── MainShellViewModel.kt
│           └── MiniPlayer.kt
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
| `NowPlaying.kt` | `app/src/main/java/com/echopod/domain/playback/model/NowPlaying.kt` | `com.echopod.domain.playback.model` | 修改 | Step 1 |
| `PlaybackRepository.kt` | `app/src/main/java/com/echopod/domain/playback/repository/PlaybackRepository.kt` | `com.echopod.domain.playback.repository` | 修改 | Step 1 |
| `EpisodeRepository.kt` | `app/src/main/java/com/echopod/domain/podcast/repository/EpisodeRepository.kt` | `com.echopod.domain.podcast.repository` | 修改 | Step 1 |
| `AppSettings.kt` | `app/src/main/java/com/echopod/domain/settings/model/AppSettings.kt` | `com.echopod.domain.settings.model` | 修改 | Step 2 |
| `PlayEpisodeUseCase.kt` | `app/src/main/java/com/echopod/domain/playback/usecase/PlayEpisodeUseCase.kt` | `com.echopod.domain.playback.usecase` | 新建 | Step 1 |
| `NotificationPermissionAskedUseCase.kt` | `app/src/main/java/com/echopod/domain/settings/usecase/NotificationPermissionAskedUseCase.kt` | `com.echopod.domain.settings.usecase` | 新建 | Step 2 |
| `PlayerController.kt` | `app/src/main/java/com/echopod/data/playback/player/PlayerController.kt` | `com.echopod.data.playback.player` | 新建 | Step 4 |
| `PlayerMediaMapping.kt` | `app/src/main/java/com/echopod/data/playback/player/PlayerMediaMapping.kt` | `com.echopod.data.playback.player` | 新建 | Step 4 |
| `MediaControllerPlayer.kt` | `app/src/main/java/com/echopod/data/playback/player/MediaControllerPlayer.kt` | `com.echopod.data.playback.player` | 新建 | Step 4 |
| `Media3PlaybackRepository.kt` | `app/src/main/java/com/echopod/data/playback/Media3PlaybackRepository.kt` | `com.echopod.data.playback` | 新建 | Step 5 |
| `FakePlaybackRepository.kt` | `app/src/main/java/com/echopod/data/playback/FakePlaybackRepository.kt` | `com.echopod.data.playback` | 修改 | Step 5 |
| `FakeSettingsRepository.kt` | `app/src/main/java/com/echopod/data/settings/FakeSettingsRepository.kt` | `com.echopod.data.settings` | 新建 | Step 2 |
| `FakePodcastRepository.kt` | `app/src/main/java/com/echopod/data/podcast/FakePodcastRepository.kt` | `com.echopod.data.podcast` | 修改 | Step 3 |
| `PodcastRepositoryImpl.kt` | `app/src/main/java/com/echopod/data/podcast/PodcastRepositoryImpl.kt` | `com.echopod.data.podcast` | 修改 | Step 3 |
| `EpisodeDao.kt` | `app/src/main/java/com/echopod/data/podcast/local/EpisodeDao.kt` | `com.echopod.data.podcast.local` | 修改 | Step 3 |
| `SettingsRepositoryImpl.kt` | `app/src/main/java/com/echopod/data/settings/SettingsRepositoryImpl.kt` | `com.echopod.data.settings` | 修改 | Step 2 |
| `PlaybackModule.kt` | `app/src/main/java/com/echopod/di/PlaybackModule.kt` | `com.echopod.di` | 修改 | Step 5 |
| `MainShellUiState.kt` | `app/src/main/java/com/echopod/presentation/shell/MainShellUiState.kt` | `com.echopod.presentation.shell` | 修改 | Step 6 |
| `MainShellViewModel.kt` | `app/src/main/java/com/echopod/presentation/shell/MainShellViewModel.kt` | `com.echopod.presentation.shell` | 修改 | Step 6 |
| `EchoPodApp.kt` | `app/src/main/java/com/echopod/presentation/shell/EchoPodApp.kt` | `com.echopod.presentation.shell` | 修改 | Step 6 |
| `EchoPodNavHost.kt` | `app/src/main/java/com/echopod/presentation/navigation/EchoPodNavHost.kt` | `com.echopod.presentation.navigation` | 修改 | Step 6 |
| `HomeRoute.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeRoute.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 6 |
| `PodcastDetailRoute.kt` | `app/src/main/java/com/echopod/presentation/feature/podcast/PodcastDetailRoute.kt` | `com.echopod.presentation.feature.podcast` | 修改 | Step 6 |
| `SubscriptionsRoute.kt` | `app/src/main/java/com/echopod/presentation/feature/subscriptions/SubscriptionsRoute.kt` | `com.echopod.presentation.feature.subscriptions` | 修改 | Step 6 |
| `MiniPlayer.kt` | `app/src/main/java/com/echopod/presentation/shell/MiniPlayer.kt` | `com.echopod.presentation.shell` | 修改 | Step 5 |
| `PlaybackUseCasesTest.kt` | `app/src/test/java/com/echopod/domain/playback/usecase/PlaybackUseCasesTest.kt` | `com.echopod.domain.playback.usecase` | 修改 | Step 7 |
| `Media3PlaybackRepositoryTest.kt` | `app/src/test/java/com/echopod/data/playback/Media3PlaybackRepositoryTest.kt` | `com.echopod.data.playback` | 新建 | Step 7 |
| `FakePlayerController.kt` | `app/src/test/java/com/echopod/data/playback/player/FakePlayerController.kt` | `com.echopod.data.playback.player` | 新建 | Step 7 |
| `MainShellViewModelTest.kt` | `app/src/test/java/com/echopod/presentation/shell/MainShellViewModelTest.kt` | `com.echopod.presentation.shell` | 修改 | Step 7 |
| `SilentWav.kt` | `app/src/androidTest/java/com/echopod/testing/SilentWav.kt` | `com.echopod.testing` | 新建 | Step 7 |
| `PlaybackServiceCleaner.kt` | `app/src/androidTest/java/com/echopod/testing/PlaybackServiceCleaner.kt` | `com.echopod.testing` | 新建 | Step 7 |
| `PlaybackServiceTest.kt` | `app/src/androidTest/java/com/echopod/data/playback/service/PlaybackServiceTest.kt` | `com.echopod.data.playback.service` | 修改 | Step 7 |
| `MediaControllerPlayerTest.kt` | `app/src/androidTest/java/com/echopod/data/playback/player/MediaControllerPlayerTest.kt` | `com.echopod.data.playback.player` | 新建 | Step 7 |
| `ComposeTestUtils.kt` | `app/src/androidTest/java/com/echopod/testing/ComposeTestUtils.kt` | `com.echopod.testing` | 修改 | Step 7 |
| `PodcastRepositoryImplTest.kt` | `app/src/androidTest/java/com/echopod/data/podcast/PodcastRepositoryImplTest.kt` | `com.echopod.data.podcast` | 修改 | Step 7 |
| `EchoPodAppTest.kt` | `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt` | `com.echopod.presentation.shell` | 修改 | Step 7 |

**为什么这样放：**

- **`data/playback/player/`**：播放器抽象和它的 Media3 实现、`MediaItem` 转换放一起；`Media3PlaybackRepository` 在上一层 `data/playback/`，和第 4 周的 `service/` 平级。仓库只认识 `PlayerController`，不 import 任何 `androidx.media3`。
- **`PlayEpisodeUseCase` 在 `domain/playback/usecase/`**：它用到节目仓库（取单集）和播放仓库，按"做的是什么事"放在播放下。
- **`NotificationPermissionAskedUseCase` 在 `domain/settings/usecase/`**：读写的是设置。
- **`FakePlayerController` 在 `test/` 而不是 `main/`**：只有 JVM 单测用；设备测试直接用真实的 `MediaControllerPlayer`。

---

## Step 0：开工前

1. 第 4 周的代码已合入：JVM 单测 121、设备测试 104 通过。
2. 模拟器 `Pixel_10_Pro_Fold` 可用（`ANDROID_SERIAL=emulator-5554`）。**不要**在真机上跑 `connectedDebugAndroidTest`：测试结束会卸载 App、清空数据。
3. 准备一个能播放的节目：Debug 种子数据（第 3 周）里的音频地址是 `example.com` 之类的假地址，**放不出声音**。手动检查前在模拟器里导入一个真实的 HTTPS 播客 RSS（模拟器要能上网）；App 没有开明文 HTTP，本机 `http://10.0.2.2` 起的服务用不了。

---

## Step 1：domain —— `NowPlaying`、播放仓库接口、播放单集

### 1.1 `NowPlaying`

**文件**：`app/src/main/java/com/echopod/domain/playback/model/NowPlaying.kt`（改写）

```kotlin
package com.echopod.domain.playback.model

import kotlin.math.ceil

/**
 * 正在播放（或已载入、暂停中）的单集。迷你播放器、全屏播放器、首页"继续收听"的播放键都读它。
 *
 * 只放播放器给出的原始值，进度比例和剩余分钟由下面两个属性算出来，界面不用自己除。
 *
 * @param episodeId 单集 ID（`Episode.id`），也是 Media3 `MediaItem.mediaId`。
 * @param podcastId 所属节目 ID。
 * @param episodeTitle 单集标题。
 * @param podcastTitle 节目名。
 * @param artworkUrl 节目封面，没有时为 null（显示首字占位）。
 * @param positionMs 当前位置（毫秒）。播放中每秒更新一次。
 * @param durationMs 时长（毫秒）。播放器还没读到时用 RSS 里的时长；都没有时为 0。
 * @param speed 播放速度，1.0 为原速。
 * @param isPlaying 是否处于"播放"状态：缓冲中也算（按钮显示暂停），暂停和播完不算。
 */
data class NowPlaying(
    val episodeId: String,
    val podcastId: String,
    val episodeTitle: String,
    val podcastTitle: String,
    val artworkUrl: String?,
    val positionMs: Long,
    val durationMs: Long,
    val speed: Float,
    val isPlaying: Boolean,
) {
    /** 进度 0f..1f；时长未知时为 0。 */
    val progress: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    /** 剩余分钟数，向上取整（还剩 10 秒显示"剩余 1 分"）；时长未知时为 0。 */
    val remainingMinutes: Int
        get() = if (durationMs > 0) ceil((durationMs - positionMs).coerceAtLeast(0) / 60_000.0).toInt() else 0
}
```

### 1.2 `PlaybackRepository` 加 `play`

**文件**：`app/src/main/java/com/echopod/domain/playback/repository/PlaybackRepository.kt`（修改）

```kotlin
package com.echopod.domain.playback.repository

import com.echopod.domain.playback.model.NowPlaying
import com.echopod.domain.podcast.model.EpisodeWithPodcast
import kotlinx.coroutines.flow.Flow

/**
 * 播放控制。第 5 周起由 `Media3PlaybackRepository`（通过 MediaController 连接 PlaybackService）实现。
 *
 * 所有方法都可以在任意线程调用，实现自己切到播放器要求的线程。
 */
interface PlaybackRepository {
    /** 正在播放的单集；播放器里没有内容时为 null（不显示迷你播放器）。 */
    val nowPlaying: Flow<NowPlaying?>

    /** 换成 [item] 并从 [startPositionMs] 开始播放。从哪里开始由调用方决定（见 PlayEpisodeUseCase）。 */
    suspend fun play(item: EpisodeWithPodcast, startPositionMs: Long)

    /** 播放 / 暂停当前单集；播完时从头再播；没有内容时什么都不做。 */
    suspend fun togglePlayPause()

    /** 相对跳转 [seconds] 秒（负数为后退），限制在 0..时长 之间。 */
    suspend fun seekBy(seconds: Int)
}
```

### 1.3 `EpisodeRepository.getEpisode`

**文件**：`app/src/main/java/com/echopod/domain/podcast/repository/EpisodeRepository.kt`（修改）

```diff
@@ -1,6 +1,7 @@
 package com.echopod.domain.podcast.repository
 
 import com.echopod.domain.podcast.model.Episode
+import com.echopod.domain.podcast.model.EpisodeWithPodcast
 import kotlinx.coroutines.flow.Flow
 
 interface EpisodeRepository {
@@ -12,4 +13,7 @@
 
     /** 一个节目的全部单集 */
     fun observeEpisodes(podcastId:String):Flow<List<Episode>>
+
+    /** 一集（带收听进度）和它所属的节目，播放前取一次；不存在时为 null。不论节目是否还在订阅中。	 */
+    suspend fun getEpisode(episodeId: String): EpisodeWithPodcast?
 }
```

`EpisodeWithPodcast` 是第 3 周已有的模型（首页"继续收听""最新更新"用的就是它），播放需要节目名和封面，直接复用。

### 1.4 `PlayEpisodeUseCase`

**文件**：`app/src/main/java/com/echopod/domain/playback/usecase/PlayEpisodeUseCase.kt`（新建）

```kotlin
package com.echopod.domain.playback.usecase

import com.echopod.domain.playback.repository.PlaybackRepository
import com.echopod.domain.podcast.repository.EpisodeRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * 播放一集。所有"播放某一集"的入口（节目详情、首页最新更新、继续收听）都走这里。
 *
 * - 点的就是正在播的这一集：播放 / 暂停切换，不重新载入（不会跳回上次存的位置）；
 * - 换一集：有进度且没听完的，从上次的位置接着播；听完的、没听过的从头播；
 * - 单集不存在（已被删除）：什么都不做，返回 false。
 */
class PlayEpisodeUseCase @Inject constructor(
    private val episodes: EpisodeRepository,
    private val playback: PlaybackRepository,
) {
    suspend operator fun invoke(episodeId: String): Boolean {
        if (playback.nowPlaying.first()?.episodeId == episodeId) {
            playback.togglePlayPause()
            return true
        }
        val item = episodes.getEpisode(episodeId) ?: return false
        val progress = item.episode.progress
        val start = if (progress == null || progress.isCompleted) 0L else progress.positionMs
        playback.play(item, start)
        return true
    }
}
```

---

## Step 2：设置 —— 记住"问过通知权限"

### 2.1 `AppSettings`

**文件**：`app/src/main/java/com/echopod/domain/settings/model/AppSettings.kt`（修改）

```diff
@@ -4,6 +4,8 @@
  * 用户设置。默认值来自设计稿 [13-设置.png]（跟随系统、1.0x、快进 30 秒 / 快退 15 秒、每 6 小时刷新等）。
  *
  * 本周只建好存取，设置页在第 8–9 周（阶段 12）。
+ *
+ * [notificationPermissionAsked] 不在设置页显示：第一次播放前问过通知权限后置为 true，之后不再弹（第 5 周周一）。
  */
 data class AppSettings(
     val themeMode: ThemeMode = ThemeMode.System,
@@ -16,6 +18,7 @@
     val wifiOnlyDownload: Boolean = true,
     val refreshIntervalHours: Int = 6,
     val autoDownloadNew: Boolean = false,
+    val notificationPermissionAsked: Boolean = false,
 )
 
 enum class ThemeMode { System, Light, Dark }
```

### 2.2 `SettingsRepositoryImpl`

**文件**：`app/src/main/java/com/echopod/data/settings/SettingsRepositoryImpl.kt`（修改）

```diff
@@ -44,6 +44,8 @@
             wifiOnlyDownload = this[Keys.wifiOnlyDownload] ?: defaults.wifiOnlyDownload,
             refreshIntervalHours = this[Keys.refreshIntervalHours] ?: defaults.refreshIntervalHours,
             autoDownloadNew = this[Keys.autoDownloadNew] ?: defaults.autoDownloadNew,
+            notificationPermissionAsked = this[Keys.notificationPermissionAsked]
+                ?: defaults.notificationPermissionAsked,
         )
     }
 
@@ -58,6 +60,7 @@
         this[Keys.wifiOnlyDownload] = settings.wifiOnlyDownload
         this[Keys.refreshIntervalHours] = settings.refreshIntervalHours
         this[Keys.autoDownloadNew] = settings.autoDownloadNew
+        this[Keys.notificationPermissionAsked] = settings.notificationPermissionAsked
     }
 
     /** 键名一旦发布就不能改（改了等于丢掉用户的设置）。 */
@@ -72,5 +75,6 @@
         val wifiOnlyDownload = booleanPreferencesKey("wifi_only_download")
         val refreshIntervalHours = intPreferencesKey("refresh_interval_hours")
         val autoDownloadNew = booleanPreferencesKey("auto_download_new")
+        val notificationPermissionAsked = booleanPreferencesKey("notification_permission_asked")
     }
 }
```

### 2.3 `NotificationPermissionAskedUseCase`

**文件**：`app/src/main/java/com/echopod/domain/settings/usecase/NotificationPermissionAskedUseCase.kt`（新建）

```kotlin
package com.echopod.domain.settings.usecase

import com.echopod.domain.settings.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * 通知权限"问过没有"：第一次播放前问一次，不管同意还是拒绝都记下来，以后不再弹（第 4 周周五决定 7）。
 * 存在设置里，杀进程、重装前都记得。
 */
class NotificationPermissionAskedUseCase @Inject constructor(
    private val settings: SettingsRepository,
) {
    operator fun invoke(): Flow<Boolean> =
        settings.settings.map { it.notificationPermissionAsked }.distinctUntilChanged()

    suspend fun markAsked() = settings.update { it.copy(notificationPermissionAsked = true) }
}
```

### 2.4 `FakeSettingsRepository`

**文件**：`app/src/main/java/com/echopod/data/settings/FakeSettingsRepository.kt`（新建）

```kotlin
package com.echopod.data.settings

import com.echopod.domain.settings.model.AppSettings
import com.echopod.domain.settings.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 内存里的设置，单测和外壳 UI 测试用（和 FakePodcastRepository、FakePlaybackRepository 一样放在 main，两种测试共用）。 */
class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {
    private val state = MutableStateFlow(initial)

    override val settings: Flow<AppSettings> = state.asStateFlow()

    override suspend fun update(transform: (AppSettings) -> AppSettings) = state.update(transform)
}
```

---

## Step 3：data —— 按 ID 取一集

### 3.1 `EpisodeDao.getWithProgress`

**文件**：`app/src/main/java/com/echopod/data/podcast/local/EpisodeDao.kt`（修改）

```diff
@@ -57,6 +57,17 @@
     )
     fun observeByPodcast(podcastId: String): Flow<List<EpisodeWithProgress>>
 
+    /** 一集（带收听进度），播放前取一次；不存在时为 null。 */
+    @Query(
+        """
+        SELECT e.*, $PROGRESS_COLUMNS
+        FROM episodes e
+        LEFT JOIN playback_progress pp ON pp.episodeId = e.id
+        WHERE e.id = :episodeId
+        """,
+    )
+    suspend fun getWithProgress(episodeId: String): EpisodeWithProgress?
+
     /** 插入或更新；不会删除旧行，所以已有的收听进度保留（见 [PodcastDao.upsert] 的说明）。 */
     @Upsert
     suspend fun upsertAll(episodes: List<EpisodeEntity>)
```

`PROGRESS_COLUMNS` 和 `observeByPodcast` 共用（第 4 周周二），进度列的别名不用再写一遍。

### 3.2 `PodcastRepositoryImpl.getEpisode`

**文件**：`app/src/main/java/com/echopod/data/podcast/PodcastRepositoryImpl.kt`（修改）

```diff
@@ -13,6 +13,7 @@
 import com.echopod.data.podcast.remote.FeedRemoteDataSource
 import com.echopod.data.podcast.remote.toParsedFeed
 import com.echopod.domain.podcast.model.Episode
+import com.echopod.domain.podcast.model.EpisodeWithPodcast
 import com.echopod.domain.podcast.model.FeedPreview
 import com.echopod.domain.podcast.model.Podcast
 import com.echopod.domain.podcast.repository.EpisodeRepository
@@ -57,6 +58,12 @@
         return episodeDao.observeByPodcast(podcastId).map { list ->
             list.map(EpisodeWithProgress::toDomain)
         }
+    }
+
+    override suspend fun getEpisode(episodeId: String): EpisodeWithPodcast? {
+        val episode = episodeDao.getWithProgress(episodeId) ?: return null
+        val podcast = podcastDao.getById(episode.episode.podcastId) ?: return null
+        return EpisodeWithPodcast(episode.toDomain(), podcast.toDomain())
     }
 
     override suspend fun fetchFeed(feedUrl: String): DataResult<FeedPreview> {
```

不看节目是否还在订阅：从"继续收听"、历史里播放已取消订阅节目的单集也应该能播。

### 3.3 `FakePodcastRepository.getEpisode`

**文件**：`app/src/main/java/com/echopod/data/podcast/FakePodcastRepository.kt`（修改）

```diff
@@ -3,6 +3,7 @@
 import com.echopod.core.common.result.DataError
 import com.echopod.core.common.result.DataResult
 import com.echopod.domain.podcast.model.Episode
+import com.echopod.domain.podcast.model.EpisodeWithPodcast
 import com.echopod.domain.podcast.model.FeedPreview
 import com.echopod.domain.podcast.model.Podcast
 import com.echopod.domain.podcast.repository.EpisodeRepository
@@ -103,4 +104,9 @@
             episodes.filter { it.podcastId == podcastId }.sortedByDescending { it.publishedAt }
         }
 
+    override suspend fun getEpisode(episodeId: String): EpisodeWithPodcast? {
+        val episode = episodeState.value.find { it.id == episodeId } ?: return null
+        val podcast = podcastState.value.find { it.id == episode.podcastId } ?: return null
+        return EpisodeWithPodcast(episode, podcast)
+    }
 }
```

---

## Step 4：播放器 —— `PlayerController` 与 `MediaControllerPlayer`

### 4.1 接口与状态

**文件**：`app/src/main/java/com/echopod/data/playback/player/PlayerController.kt`（新建）

```kotlin
package com.echopod.data.playback.player

import kotlinx.coroutines.flow.StateFlow

/**
 * 播放器的最小接口：`Media3PlaybackRepository` 只依赖它，不直接碰 Media3 的 `Player`。
 *
 * 真实实现是 [MediaControllerPlayer]（连接 PlaybackService）；JVM 单测用一个内存里的假实现，
 * 不需要 Looper、Service 和音频文件（路线图阶段 4"测试"：抽出 PlayerController 接口来测）。
 */
interface PlayerController {
    /** 播放器当前状态。播放中位置每秒更新一次。 */
    val state: StateFlow<PlayerState>

    /** 换成 [media]，定位到 [startPositionMs]；[playWhenReady] 为 true 时缓冲好就开始播放。 */
    suspend fun setMedia(media: PlayerMedia, startPositionMs: Long, playWhenReady: Boolean)

    suspend fun play()

    suspend fun pause()

    suspend fun seekTo(positionMs: Long)
}

/**
 * 播放器里的一集。和 Media3 `MediaItem` 一一对应（见 `PlayerMediaMapping.kt`）：
 * [episodeId] 是 `mediaId`，标题、节目名、封面写进 `MediaMetadata`，通知栏和锁屏也读它们。
 *
 * @param durationMs RSS 里的时长，播放器读到真实时长之前先用它；未知时为 0。
 */
data class PlayerMedia(
    val episodeId: String,
    val podcastId: String,
    val title: String,
    val podcastTitle: String,
    val artworkUrl: String?,
    val audioUrl: String,
    val durationMs: Long,
)

/**
 * @param media 当前单集；播放器里没有内容时为 null。
 * @param playWhenReady 用户要求的状态（按了播放）。缓冲中 [isPlaying] 为 false，但 [playWhenReady] 为 true。
 * @param isPlaying 真的在出声。
 * @param isEnded 播到了结尾。
 */
data class PlayerState(
    val media: PlayerMedia? = null,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val speed: Float = 1f,
    val playWhenReady: Boolean = false,
    val isPlaying: Boolean = false,
    val isEnded: Boolean = false,
)
```

### 4.2 `PlayerMedia` ↔ `MediaItem`

**文件**：`app/src/main/java/com/echopod/data/playback/player/PlayerMediaMapping.kt`（新建）

```kotlin
package com.echopod.data.playback.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

private const val EXTRA_PODCAST_ID = "com.echopod.podcastId"
private const val EXTRA_DURATION_MS = "com.echopod.durationMs"

/**
 * 转成 Media3 的 `MediaItem`。标题、节目名、封面放进 `MediaMetadata`：系统通知栏、锁屏、蓝牙车机都显示它们。
 * 节目 ID 和 RSS 时长放进 `extras`，[toPlayerMedia] 读回来。
 */
internal fun PlayerMedia.toMediaItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(episodeId)
        .setUri(audioUrl)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(podcastTitle)
                .setArtworkUri(artworkUrl?.let(Uri::parse))
                .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
                .setExtras(
                    Bundle().apply {
                        putString(EXTRA_PODCAST_ID, podcastId)
                        putLong(EXTRA_DURATION_MS, durationMs)
                    },
                )
                .build(),
        )
        .build()

/**
 * 从 `MediaController.currentMediaItem` 读回。控制器拿到的 `MediaItem` 可能没有音频地址
 * （`localConfiguration` 只在同进程传递时保留），这时 [PlayerMedia.audioUrl] 为空字符串，状态里不需要它。
 */
internal fun MediaItem.toPlayerMedia(): PlayerMedia {
    val extras = mediaMetadata.extras
    return PlayerMedia(
        episodeId = mediaId,
        podcastId = extras?.getString(EXTRA_PODCAST_ID).orEmpty(),
        title = mediaMetadata.title?.toString().orEmpty(),
        podcastTitle = mediaMetadata.artist?.toString().orEmpty(),
        artworkUrl = mediaMetadata.artworkUri?.toString(),
        audioUrl = localConfiguration?.uri?.toString().orEmpty(),
        durationMs = extras?.getLong(EXTRA_DURATION_MS) ?: 0L,
    )
}
```

### 4.3 `MediaControllerPlayer`

**文件**：`app/src/main/java/com/echopod/data/playback/player/MediaControllerPlayer.kt`（新建）

```kotlin
package com.echopod.data.playback.player

import android.content.ComponentName
import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.echopod.data.playback.service.PlaybackService
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 用 [MediaController] 连接 [PlaybackService] 的播放器，和系统通知栏、蓝牙用的是同一个会话。
 *
 * - **线程**：`MediaController` 只能在主线程用，所有方法都先切到 `Dispatchers.Main.immediate`；
 * - **连接**：第一次调用时才连接（`buildAsync`），连上后一直保持（单例，进程内只有一个）；服务被系统杀掉、
 *   连接断开时清空状态，下次调用重新连接；
 * - **状态**：`Player.Listener.onEvents` 有任何变化就整体重算一次 [PlayerState]；播放中另起一个协程每秒补一次位置
 *   （位置变化不会触发回调）。
 */
@Singleton
class MediaControllerPlayer @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : PlayerController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var positionJob: Job? = null

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish(player)
    }

    override suspend fun setMedia(media: PlayerMedia, startPositionMs: Long, playWhenReady: Boolean) =
        withController {
            setMediaItem(media.toMediaItem(), startPositionMs)
            prepare()
            this.playWhenReady = playWhenReady
        }

    override suspend fun play() = withController {
        if (playbackState == Player.STATE_IDLE) prepare()
        play()
    }

    override suspend fun pause() = withController { pause() }

    override suspend fun seekTo(positionMs: Long) = withController {
        seekTo(positionMs)
        publish(this)          // 暂停时拖动进度也要马上反映出来，不等下一次回调
    }

    /**
     * 断开连接（主线程调用）。App 里不调用（单例活到进程结束）；设备测试结束时调用，
     * 让服务在没有控制器、也没在播放时自己停掉，不影响后面的测试。
     */
    @VisibleForTesting
    fun release() {
        positionJob?.cancel()
        controllerFuture?.let(MediaController::releaseFuture)
        controllerFuture = null
        _state.value = PlayerState()
    }

    private suspend fun withController(block: MediaController.() -> Unit) =
        withContext(Dispatchers.Main.immediate) { controller().block() }

    /** 主线程调用。连接中再次调用会等同一个 future，不会重复连接。 */
    private suspend fun controller(): MediaController {
        val future = controllerFuture ?: connect().also { controllerFuture = it }
        return future.await()
    }

    private fun connect(): ListenableFuture<MediaController> {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token)
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    controllerFuture = null
                    positionJob?.cancel()
                    _state.value = PlayerState()
                }
            })
            .buildAsync()
        future.addListener(
            {
                val controller = runCatching { future.get() }.getOrNull() ?: return@addListener
                controller.addListener(playerListener)
                publish(controller)   // 服务里可能已经有内容（Activity 重建后重新连上）
            },
            ContextCompat.getMainExecutor(context),
        )
        return future
    }

    private fun publish(player: Player) {
        val item = player.currentMediaItem
        _state.value = if (item == null) {
            PlayerState()
        } else {
            val media = item.toPlayerMedia()
            PlayerState(
                media = media,
                positionMs = player.currentPosition.coerceAtLeast(0),
                durationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: media.durationMs,
                speed = player.playbackParameters.speed,
                playWhenReady = player.playWhenReady,
                isPlaying = player.isPlaying,
                isEnded = player.playbackState == Player.STATE_ENDED,
            )
        }
        updatePositionTicker(player)
    }

    private fun updatePositionTicker(player: Player) {
        if (player.isPlaying) {
            if (positionJob?.isActive == true) return
            positionJob = scope.launch {
                while (isActive) {
                    delay(POSITION_UPDATE_MS)
                    publish(player)
                }
            }
        } else {
            positionJob?.cancel()
            positionJob = null
        }
    }

    private suspend fun <T> ListenableFuture<T>.await(): T =
        if (isDone) get() else suspendCancellableCoroutine { cont ->
            addListener(
                { cont.resumeWith(runCatching { get() }) },
                ContextCompat.getMainExecutor(context),
            )
        }

    private companion object {
        /** 位置刷新间隔：迷你播放器的进度线、全屏播放器的时间每秒走一格。 */
        const val POSITION_UPDATE_MS = 1_000L
    }
}
```

**几个容易出错的地方：**

- `ListenableFuture.await()` 自己写了一个：项目没有 `kotlinx-coroutines-guava`，为一个扩展函数引入一个库不划算（AGENTS.md：不引入不需要的第三方库）。回调放在主线程执行器上，和 `MediaController` 要求的线程一致。
- `play()` 在 `STATE_IDLE` 时先 `prepare()`：播放器被 `stop()` 过（测试清理、系统回收后重连）时直接 `play()` 没有声音。
- `seekTo` 之后马上 `publish`：暂停时拖动进度不会触发任何回调，界面要马上看到新位置。
- `release()` 只给设备测试用（`@VisibleForTesting`）；App 里控制器活到进程结束。

---

## Step 5：仓库 —— `Media3PlaybackRepository` 替换 Fake

### 5.1 `Media3PlaybackRepository`

**文件**：`app/src/main/java/com/echopod/data/playback/Media3PlaybackRepository.kt`（新建）

```kotlin
package com.echopod.data.playback

import com.echopod.data.playback.player.PlayerController
import com.echopod.data.playback.player.PlayerMedia
import com.echopod.data.playback.player.PlayerState
import com.echopod.domain.playback.model.NowPlaying
import com.echopod.domain.playback.repository.PlaybackRepository
import com.echopod.domain.podcast.model.EpisodeWithPodcast
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 真实播放：把 [PlayerController] 的状态翻译成 domain 的 [NowPlaying]，把 domain 的操作翻译成播放器调用。
 *
 * 播放器是唯一的数据源：这里不另存"当前单集"，Activity 重建、从通知栏切歌后读到的都是播放器里的真实内容。
 */
@Singleton
class Media3PlaybackRepository @Inject constructor(
    private val player: PlayerController,
) : PlaybackRepository {

    override val nowPlaying: Flow<NowPlaying?> =
        player.state.map { it.toNowPlaying() }.distinctUntilChanged()

    override suspend fun play(item: EpisodeWithPodcast, startPositionMs: Long) {
        player.setMedia(item.toPlayerMedia(), startPositionMs, playWhenReady = true)
    }

    override suspend fun togglePlayPause() {
        val state = player.state.value
        when {
            state.media == null -> Unit
            state.isEnded -> {
                player.seekTo(0)
                player.play()
            }
            // 用 playWhenReady 而不是 isPlaying 判断：缓冲中按钮显示的是"暂停"，按下应该暂停
            state.playWhenReady -> player.pause()
            else -> player.play()
        }
    }

    private suspend fun seekTo(positionMs: Long) {
        val state = player.state.value
        if (state.media == null) return
        val max = if (state.durationMs > 0) state.durationMs else Long.MAX_VALUE
        player.seekTo(positionMs.coerceIn(0, max))
    }

    override suspend fun seekBy(seconds: Int) {
        seekTo(player.state.value.positionMs + seconds * 1_000L)
    }
}

private const val TAG = "Media3PlaybackRepo"

internal fun EpisodeWithPodcast.toPlayerMedia(): PlayerMedia = PlayerMedia(
    episodeId = episode.id,
    podcastId = podcast.id,
    title = episode.title,
    podcastTitle = podcast.title,
    artworkUrl = podcast.artworkUrl,
    audioUrl = episode.audioUrl,
    durationMs = episode.durationMs,
)

internal fun PlayerState.toNowPlaying(): NowPlaying? {
    val media = media ?: return null
    return NowPlaying(
        episodeId = media.episodeId,
        podcastId = media.podcastId,
        episodeTitle = media.title,
        podcastTitle = media.podcastTitle,
        artworkUrl = media.artworkUrl,
        positionMs = positionMs,
        durationMs = durationMs,
        speed = speed,
        isPlaying = playWhenReady && !isEnded,
    )
}
```

`seekTo` 今天是私有的（快退 / 快进用），周三全屏播放器拖动进度时改成接口方法。

### 5.2 `PlaybackModule`

**文件**：`app/src/main/java/com/echopod/di/PlaybackModule.kt`（修改）

```diff
@@ -1,6 +1,8 @@
 package com.echopod.di
 
-import com.echopod.data.playback.FakePlaybackRepository
+import com.echopod.data.playback.Media3PlaybackRepository
+import com.echopod.data.playback.player.MediaControllerPlayer
+import com.echopod.data.playback.player.PlayerController
 import com.echopod.domain.playback.repository.PlaybackRepository
 import dagger.Binds
 import dagger.Module
@@ -11,7 +13,12 @@
 @Module
 @InstallIn(SingletonComponent::class)
 abstract class PlaybackModule {
+    /** 第 5 周起换成真实播放（第 4 周是 FakePlaybackRepository，只留给单测和外壳 UI 测试用）。 */
     @Binds
     @Singleton
-    abstract fun bindPlaybackRepository(impl: FakePlaybackRepository): PlaybackRepository
+    abstract fun bindPlaybackRepository(impl: Media3PlaybackRepository): PlaybackRepository
+
+    @Binds
+    @Singleton
+    abstract fun bindPlayerController(impl: MediaControllerPlayer): PlayerController
 }
```

### 5.3 `FakePlaybackRepository`

**文件**：`app/src/main/java/com/echopod/data/playback/FakePlaybackRepository.kt`（改写）

```kotlin
package com.echopod.data.playback

import com.echopod.domain.playback.model.NowPlaying
import com.echopod.domain.playback.repository.PlaybackRepository
import com.echopod.domain.podcast.model.EpisodeWithPodcast
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 内存里的播放状态，不出声。第 5 周起 App 用 [Media3PlaybackRepository]，这个类只给单测和外壳 UI 测试用
 * （测试宿主不经过 Hilt，也不连接播放服务）。
 *
 * @param initial 初始的正在播放；默认是设计稿里的"夜航电台"，传 null 表示什么都没播。
 */
class FakePlaybackRepository(initial: NowPlaying? = SampleNowPlaying) : PlaybackRepository {

    private val _nowPlaying = MutableStateFlow(initial)

    override val nowPlaying: Flow<NowPlaying?> = _nowPlaying.asStateFlow()

    override suspend fun play(item: EpisodeWithPodcast, startPositionMs: Long) {
        _nowPlaying.value = NowPlaying(
            episodeId = item.episode.id,
            podcastId = item.podcast.id,
            episodeTitle = item.episode.title,
            podcastTitle = item.podcast.title,
            artworkUrl = item.podcast.artworkUrl,
            positionMs = startPositionMs,
            durationMs = item.episode.durationMs,
            speed = _nowPlaying.value?.speed ?: 1f,
            isPlaying = true,
        )
    }

    override suspend fun togglePlayPause() {
        _nowPlaying.update { it?.copy(isPlaying = !it.isPlaying) }
    }

    private fun seekTo(positionMs: Long) {
        _nowPlaying.update { it?.copy(positionMs = positionMs.coerceIn(0, it.durationMs)) }
    }

    override suspend fun seekBy(seconds: Int) {
        val current = _nowPlaying.value ?: return
        seekTo(current.positionMs + seconds * 1_000L)
    }

    companion object {
        /** 设计稿 01-首页 的迷你播放器：40 分钟的一集听到第 17 分钟，1.2 倍速。 */
        val SampleNowPlaying = NowPlaying(
            episodeId = "sample-night-87",
            podcastId = "sample-night",
            episodeTitle = "在深夜写代码的人，都在想些什么",
            podcastTitle = "夜航电台",
            artworkUrl = null,
            positionMs = 17 * 60_000L,
            durationMs = 40 * 60_000L,
            speed = 1.2f,
            isPlaying = true,
        )
    }
}
```

### 5.4 迷你播放器显示封面

**文件**：`app/src/main/java/com/echopod/presentation/shell/MiniPlayer.kt`（修改）

```diff
@@ -121,7 +121,11 @@
                 verticalAlignment = Alignment.CenterVertically,
                 horizontalArrangement = Arrangement.spacedBy(style.spacing),
             ) {
-                PodcastCover(title = nowPlaying.podcastTitle, modifier = Modifier.size(style.coverSize))
+                PodcastCover(
+                    title = nowPlaying.podcastTitle,
+                    artworkUrl = nowPlaying.artworkUrl,
+                    modifier = Modifier.size(style.coverSize),
+                )
                 Column(Modifier.weight(1f)) {
                     Text(
                         text = nowPlaying.episodeTitle,
@@ -234,11 +238,14 @@
 // ---- 预览：与 01-首页.png / 14-首页-深色.png / 02-首页-竖向.png 对比 ----
 
 private val PreviewNowPlaying = NowPlaying(
+    episodeId = "preview",
+    podcastId = "preview",
     episodeTitle = "在深夜写代码的人，都在想些什么",
     podcastTitle = "夜航电台",
+    artworkUrl = null,
+    positionMs = 38 * 60_000L,
+    durationMs = 61 * 60_000L,
     speed = 1.2f,
-    progress = 0.62f,
-    remainingMinutes = 23,
     isPlaying = true,
 )
 
```

到这里 `assembleDebug` 能编过，App 里的迷你播放器已经读真实播放器（没有播放内容时不显示）。

---

## Step 6：外壳 —— 播放入口与通知权限

### 6.1 `MainShellUiState`

**文件**：`app/src/main/java/com/echopod/presentation/shell/MainShellUiState.kt`（修改）

```diff
@@ -11,11 +11,13 @@
  *
  * @property isImportSheetVisible 导入弹窗是否显示（保存在 SavedStateHandle，折叠/展开、进程回收后仍在）。
  * @property nowPlaying 正在播放的单集；null 表示没有播放内容，不显示迷你播放器。
+ * @property notificationPermissionAsked 是否已经问过通知权限（存在设置里），问过就不再弹。
  */
 @Immutable
 data class MainShellUiState(
     val isImportSheetVisible: Boolean = false,
     val nowPlaying: NowPlaying? = null,
+    val notificationPermissionAsked: Boolean = false,
 )
 
 /** 外壳可接收的用户事件，统一通过 [MainShellViewModel.onEvent] 分发。 */
@@ -34,4 +36,13 @@
 
     /** 迷你播放器：快进 30 秒。 */
     data object SeekForward : MainShellEvent
+
+    /**
+     * 播放某一集：节目详情、首页、订阅页里所有播放入口都汇到外壳（见 EchoPodApp 的 onPlayEpisode）。
+     * 正在播的就是这一集时为播放 / 暂停切换。
+     */
+    data class PlayEpisode(val episodeId: String) : MainShellEvent
+
+    /** 通知权限对话框已经弹过（不管结果），记下来以后不再弹。 */
+    data object NotificationPermissionAsked : MainShellEvent
 }
```

### 6.2 `MainShellViewModel`

**文件**：`app/src/main/java/com/echopod/presentation/shell/MainShellViewModel.kt`（修改）

```kotlin
package com.echopod.presentation.shell

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
import com.echopod.domain.playback.usecase.PlayEpisodeUseCase
import com.echopod.domain.playback.usecase.SeekPlaybackUseCase
import com.echopod.domain.playback.usecase.TogglePlaybackUseCase
import com.echopod.domain.settings.usecase.NotificationPermissionAskedUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 应用外壳的 ViewModel（作用域为 Activity，由 EchoPodApp 中的 hiltViewModel() 获取）。
 *
 * - 导入弹窗是否显示：存在 [SavedStateHandle]，Activity 重建、进程回收后都能恢复；
 * - 正在播放：来自 domain 层的 [ObserveNowPlayingUseCase]；
 * - 通知权限问过没有：来自设置（[NotificationPermissionAskedUseCase]）。
 *
 * 播放入口分散在首页、节目详情、订阅页，都通过 [MainShellEvent.PlayEpisode] 汇到这里，页面自己不碰播放 UseCase。
 *
 * 单测不需要 Hilt，直接手动构造：`MainShellViewModel(SavedStateHandle(), ...)`。
 */
@HiltViewModel
class MainShellViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    observeNowPlaying: ObserveNowPlayingUseCase,
    private val togglePlayback: TogglePlaybackUseCase,
    private val seekPlayback: SeekPlaybackUseCase,
    private val playEpisode: PlayEpisodeUseCase,
    private val notificationPermissionAsked: NotificationPermissionAskedUseCase,
) : ViewModel() {

    val uiState: StateFlow<MainShellUiState> =
        combine(
            savedStateHandle.getStateFlow(KEY_IMPORT_VISIBLE, false),
            observeNowPlaying(),
            notificationPermissionAsked(),
        ) { isImportVisible, nowPlaying, permissionAsked ->
            MainShellUiState(
                isImportSheetVisible = isImportVisible,
                nowPlaying = nowPlaying,
                notificationPermissionAsked = permissionAsked,
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            // 初始值直接读 SavedStateHandle：进程重建后第一帧就恢复弹窗，避免先隐藏再闪现
            MainShellUiState(isImportSheetVisible = savedStateHandle[KEY_IMPORT_VISIBLE] ?: false),
        )

    fun onEvent(event: MainShellEvent) {
        when (event) {
            MainShellEvent.ImportClicked -> savedStateHandle[KEY_IMPORT_VISIBLE] = true
            MainShellEvent.ImportDismissed -> savedStateHandle[KEY_IMPORT_VISIBLE] = false
            MainShellEvent.TogglePlayback -> viewModelScope.launch { togglePlayback() }
            MainShellEvent.SeekBack -> viewModelScope.launch { seekPlayback(-15) }
            MainShellEvent.SeekForward -> viewModelScope.launch { seekPlayback(30) }
            is MainShellEvent.PlayEpisode -> viewModelScope.launch { playEpisode(event.episodeId) }
            MainShellEvent.NotificationPermissionAsked ->
                viewModelScope.launch { notificationPermissionAsked.markAsked() }
        }
    }

    private companion object {
        const val KEY_IMPORT_VISIBLE = "import_visible"
    }
}
```

### 6.3 `EchoPodApp`：先问权限，再播放

**文件**：`app/src/main/java/com/echopod/presentation/shell/EchoPodApp.kt`（修改）

```diff
@@ -70,6 +70,15 @@
     val selectedIndex = destinations.indexOf(appState.currentTopLevelDestination)
     // 两个导入入口（Compact 首页按钮、Rail FAB）发同一个事件
     val onImportClick = { viewModel.onEvent(MainShellEvent.ImportClicked) }
+    // 所有播放入口：第一次播放前请求通知权限（Android 13+，只问一次），再交给 ViewModel 播放
+    val requestNotificationPermission = rememberNotificationPermissionRequester(
+        alreadyAsked = uiState.notificationPermissionAsked,
+        onAsked = { viewModel.onEvent(MainShellEvent.NotificationPermissionAsked) },
+    )
+    val onPlayEpisode = { episodeId: String ->
+        requestNotificationPermission()
+        viewModel.onEvent(MainShellEvent.PlayEpisode(episodeId))
+    }
     // 订阅页 Compact 在页内显示单栏详情（不是 NavHost 二级页），由订阅页报告，旋转后由它重新报告
     var subscriptionDetailVisible by rememberSaveable { mutableStateOf(false) }
 
@@ -125,6 +134,7 @@
             podcastDetailViewModel = podcastDetailViewModel,
             subscriptionsViewModel = subscriptionsViewModel,
             onSubscriptionDetailVisibleChange = { subscriptionDetailVisible = it },
+            onPlayEpisode = onPlayEpisode,
             // Expanded：迷你播放器不由外壳悬浮，交给页面放在详情栏底部
             paneMiniPlayer = uiState.nowPlaying?.let { nowPlaying ->
                 { modifier ->
```

`rememberNotificationPermissionRequester` 是第 4 周周五写好的：Android 12 及以下、已经授权、问过一次，这三种情况都不弹；弹过之后不管结果都回调 `onAsked`。权限对话框是异步的，`PlayEpisode` 不等它：用户还在看对话框时已经开始播放，拒绝了也照常播放，只是没有通知栏控制。

### 6.4 NavHost 和三个页面把播放交给外壳

**文件**：`app/src/main/java/com/echopod/presentation/navigation/EchoPodNavHost.kt`（修改）

```diff
@@ -56,6 +56,7 @@
  * @param homeViewModel 获取首页 ViewModel 的工厂函数；默认在首页目的地内通过 `hiltViewModel()` 获取，UI 测试中可替换为手动构造的实例。
  * @param podcastDetailViewModel 获取节目详情 ViewModel，UI 测试可替换为手动构造的实例。
  * @param paneMiniPlayer Expanded 下放在页面详情栏底部的迷你播放器（外壳不悬浮）；没有在播时为 null。
+ * @param onPlayEpisode 各页面的播放入口，由外壳统一处理（通知权限 + PlayEpisodeUseCase）。
  */
 @Composable
 fun EchoPodNavHost(
@@ -67,6 +68,7 @@
     subscriptionsViewModel: @Composable () -> SubscriptionsViewModel = { hiltViewModel() },
     onSubscriptionDetailVisibleChange: (Boolean) -> Unit = {},
     paneMiniPlayer: (@Composable (Modifier) -> Unit)? = null,
+    onPlayEpisode: (String) -> Unit = {},
     modifier: Modifier = Modifier,
 ) {
     val layout = appState.navigationLayout
@@ -101,6 +103,7 @@
                 onOpenDiscover = { appState.navigateToTopLevel(TopLevelDestination.DISCOVER) },
                 horizontalPadding = horizontalPadding,
                 onOpenPodcast = appState::navigateToPodcast,
+                onPlayEpisode = onPlayEpisode,
                 podcastDetailViewModel = podcastDetailViewModel,
                 // Expanded：外壳不悬浮迷你播放器，首页右栏底部要给 Pane 样式留位置
                 bottomExtraPadding = if (layout == NavigationLayout.ExpandedRail && paneMiniPlayer != null) {
@@ -121,6 +124,7 @@
             PodcastDetailRoute(
                 viewModel = podcastDetailViewModel(podcastId),
                 onBack = { appState.popBackStackFrom(entry) },
+                onPlayEpisode = onPlayEpisode,
                 horizontalPadding = horizontalPadding,
                 // Expanded 没有悬浮迷你播放器（它在首页右栏里），不需要留白
                 bottomExtraPadding = if (layout == NavigationLayout.ExpandedRail) 0.dp else bottomExtraPadding,
@@ -137,6 +141,7 @@
                 onImportClick = onImportClick,
                 onDetailVisibleChange = onSubscriptionDetailVisibleChange,
                 podcastDetailViewModel = podcastDetailViewModel,
+                onPlayEpisode = onPlayEpisode,
                 horizontalPadding = horizontalPadding,
                 // 和首页一样：Expanded 的迷你播放器停靠在右栏底部，右栏留出它的高度
                 bottomExtraPadding = if (layout == NavigationLayout.ExpandedRail && paneMiniPlayer != null) {
```

**文件**：`app/src/main/java/com/echopod/presentation/feature/home/HomeRoute.kt`（修改）

```diff
@@ -21,6 +21,7 @@
  * @param onOpenSubscriptions "我的订阅 · 全部 N"：切到订阅 Tab。
  * @param onOpenDiscover 页头搜索按钮：切到发现 Tab（设计稿搜索按钮链接到发现页，搜索框在那里）。
  * @param onOpenPodcast Compact / Medium 点订阅时打开节目详情页。
+ * @param onPlayEpisode 播放某一集（交给外壳）：最新更新的行 / 播放键、继续收听的播放键。
  * @param podcastDetailViewModel Expanded 右栏的节目详情 ViewModel，作用域是首页返回栈条目。
  * @param bookHinge 书本模式的铰链位
  */
@@ -32,6 +33,7 @@
     onOpenSubscriptions: () -> Unit,
     onOpenDiscover: () -> Unit,
     onOpenPodcast: (String) -> Unit,
+    onPlayEpisode: (String) -> Unit,
     podcastDetailViewModel: @Composable (String) -> PodcastDetailViewModel,
     horizontalPadding: Dp,
     bottomExtraPadding: Dp,
@@ -50,12 +52,14 @@
                 HomeEvent.Refresh, HomeEvent.PodcastPaneClosed -> viewModel.onEvent(event)
                 is HomeEvent.PodcastClicked ->
                     if (layout == NavigationLayout.ExpandedRail) viewModel.onEvent(event) else onOpenPodcast(event.podcastId)
-                // 单集详情与播放（第 5–6 周）、下载（第 8 周）的目标页还不存在
-                is HomeEvent.EpisodeClicked,
+                // 继续收听的播放键：正在播的就是这一集时是暂停 / 继续（PlayEpisodeUseCase 处理）
+                is HomeEvent.TogglePlayClicked -> onPlayEpisode(event.episodeId)
+                is HomeEvent.PlayEpisodeClicked -> onPlayEpisode(event.episodeId)
+                // TODO(第 6 周)：打开单集详情。在那之前点单集直接播放（Compact 的行上没有播放键）
+                is HomeEvent.EpisodeClicked -> onPlayEpisode(event.episodeId)
+                // 单集详情（第 6 周）、下载（第 8 周）的目标页还不存在
                 is HomeEvent.DownloadClicked,
-                is HomeEvent.ContinueListeningClicked,
-                is HomeEvent.TogglePlayClicked,
-                is HomeEvent.PlayEpisodeClicked -> Unit
+                is HomeEvent.ContinueListeningClicked -> Unit
                 HomeEvent.AllSubscriptionsClicked -> onOpenSubscriptions()
                 HomeEvent.ImportClicked -> onImportClick()
                 HomeEvent.SearchClicked -> onOpenDiscover()
@@ -68,6 +72,7 @@
             PodcastDetailPane(
                 viewModel = podcastDetailViewModel(podcastId),
                 onClose = { viewModel.onEvent(HomeEvent.PodcastPaneClosed) },
+                onPlayEpisode = onPlayEpisode,
                 bottomPadding = bottomPadding,
             )
         }
```

**文件**：`app/src/main/java/com/echopod/presentation/feature/podcast/PodcastDetailRoute.kt`（修改）

```diff
@@ -22,6 +22,7 @@
 fun PodcastDetailRoute(
     viewModel: PodcastDetailViewModel,
     onBack: () -> Unit,
+    onPlayEpisode: (String) -> Unit,
     horizontalPadding: Dp,
     bottomExtraPadding: Dp,
     modifier: Modifier = Modifier,
@@ -32,7 +33,7 @@
     }
     PodcastDetailContent(
         state = state,
-        onEvent = rememberHostEventHandler(state, viewModel, onBack),
+        onEvent = rememberHostEventHandler(state, viewModel, onBack, onPlayEpisode),
         modifier = modifier
             .fillMaxSize()
             .background(EchoPodTheme.colors.background),
@@ -47,6 +48,7 @@
  * 嵌在栏里的节目详情
  *
  * @param onClose 关闭按钮、取消订阅完成后：宿主回到列表 / "最新更新"。
+ * @param onPlayEpisode 播放某一集，交给外壳（第一次播放前请求通知权限）。
  * @param markViewed 是否标记"已查看"。订阅页 Medium / Expanded 没有点选、只是默认显示第一个节目时传 false；
  *   之后用户点了它，参数变成 true 再标记。
  */
@@ -54,6 +56,7 @@
 fun PodcastDetailPane(
     viewModel: PodcastDetailViewModel,
     onClose: () -> Unit,
+    onPlayEpisode: (String) -> Unit,
     modifier: Modifier = Modifier,
     navigation: PodcastDetailNavigation = PodcastDetailNavigation.Close,
     bottomPadding: Dp = 0.dp,
@@ -65,7 +68,7 @@
     }
     PodcastDetailContent(
         state = state,
-        onEvent = rememberHostEventHandler(state, viewModel, onClose),
+        onEvent = rememberHostEventHandler(state, viewModel, onClose, onPlayEpisode),
         modifier = modifier,
         style = PodcastDetailStyle.Pane,
         navigation = navigation,
@@ -74,16 +77,22 @@
     )
 }
 
-/** 详情页和右栏共用事件处理。取消订阅写库完成后关闭，播放和单集详情在第 5–6 周接入。 */
+/**
+ * 详情页和右栏共用事件处理。取消订阅写库完成后关闭。
+ *
+ * 播放：三个入口都交给外壳。点单集行本该打开单集详情（第 6 周），在那之前也直接播放这一集。
+ */
 @Composable
 private fun rememberHostEventHandler(
     state: PodcastDetailUiState,
     viewModel: PodcastDetailViewModel,
     onClose: () -> Unit,
+    onPlayEpisode: (String) -> Unit,
 ): (PodcastDetailEvent) -> Unit {
     val context = LocalContext.current
     val shareTitle = stringResource(R.string.podcast_share_title)
     val currentOnClose by rememberUpdatedState(onClose)
+    val currentOnPlayEpisode by rememberUpdatedState(onPlayEpisode)
     val header by rememberUpdatedState(state.header)
 
     LaunchedEffect(state.isClosed) {
@@ -93,9 +102,10 @@
         when (event) {
             PodcastDetailEvent.BackClicked -> currentOnClose()
             PodcastDetailEvent.ShareClicked -> header?.let { context.shareFeed(it, shareTitle) }
-            is PodcastDetailEvent.PlayLatestClicked,
-            is PodcastDetailEvent.EpisodeClicked,
-            is PodcastDetailEvent.PlayEpisodeClicked -> Unit
+            is PodcastDetailEvent.PlayLatestClicked -> currentOnPlayEpisode(event.episodeId)
+            is PodcastDetailEvent.PlayEpisodeClicked -> currentOnPlayEpisode(event.episodeId)
+            // TODO(第 6 周)：打开单集详情
+            is PodcastDetailEvent.EpisodeClicked -> currentOnPlayEpisode(event.episodeId)
             else -> viewModel.onEvent(event)
         }
     }
```

**文件**：`app/src/main/java/com/echopod/presentation/feature/subscriptions/SubscriptionsRoute.kt`（修改）

```diff
@@ -21,6 +21,7 @@
  * 这时通过 [onDetailVisibleChange] 让外壳隐藏底部栏；离开订阅页（切 Tab）时报告 false。
  *
  * @param podcastDetailViewModel 详情用的 ViewModel，和首页同一个工厂（参数是节目 id）。
+ * @param onPlayEpisode 详情里的播放入口，交给外壳。
  * @param bottomExtraPadding 网格 / Medium 卡片的底部留白：迷你播放器 + Compact 底部导航栏。
  * @param detailBottomExtraPadding Compact 单栏详情的底部留白：导航栏已隐藏，只有迷你播放器。
  */
@@ -31,6 +32,7 @@
     onImportClick: () -> Unit,
     onDetailVisibleChange: (Boolean) -> Unit,
     podcastDetailViewModel: @Composable (String) -> PodcastDetailViewModel,
+    onPlayEpisode: (String) -> Unit,
     horizontalPadding: Dp,
     bottomExtraPadding: Dp,
     modifier: Modifier = Modifier,
@@ -58,6 +60,7 @@
             PodcastDetailRoute(
                 viewModel = podcastDetailViewModel(podcastId),
                 onBack = { viewModel.onEvent(SubscriptionsEvent.DetailClosed) },
+                onPlayEpisode = onPlayEpisode,
                 horizontalPadding = horizontalPadding,
                 bottomExtraPadding = bottomExtraPadding,
             )
@@ -67,6 +70,7 @@
                 viewModel = podcastDetailViewModel(podcastId),
                 // 取消订阅完成：清掉选中，卡片 / 右栏自动换成列表第一个
                 onClose = { viewModel.onEvent(SubscriptionsEvent.DetailClosed) },
+                onPlayEpisode = onPlayEpisode,
                 modifier = paneModifier,
                 navigation = PodcastDetailNavigation.None,
                 bottomPadding = bottomPadding,
```

`onPlayEpisode` 在 `EchoPodNavHost` 上默认 `{}`：已有的 UI 测试（只测导航）不用改。

---

## Step 7：测试

### 7.1 JVM（7 个）

**文件**：`app/src/test/java/com/echopod/data/playback/player/FakePlayerController.kt`（新建）

```kotlin
package com.echopod.data.playback.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * 内存里的播放器：方法调用直接改状态，记下调用顺序。
 *
 * 和真实播放器的差别：[play] 后立刻 `isPlaying = true`（没有缓冲）。要测缓冲中的状态，直接改 [state]。
 */
class FakePlayerController : PlayerController {
    override val state = MutableStateFlow(PlayerState())

    /** 调用记录，例如 `"seekTo:0"`、`"play"`。 */
    val calls = mutableListOf<String>()

    override suspend fun setMedia(media: PlayerMedia, startPositionMs: Long, playWhenReady: Boolean) {
        calls += "setMedia:${media.episodeId}@$startPositionMs"
        state.value = PlayerState(
            media = media,
            positionMs = startPositionMs,
            durationMs = media.durationMs,
            speed = state.value.speed,
            playWhenReady = playWhenReady,
            isPlaying = playWhenReady,
        )
    }

    override suspend fun play() {
        calls += "play"
        state.update { it.copy(playWhenReady = true, isPlaying = true, isEnded = false) }
    }

    override suspend fun pause() {
        calls += "pause"
        state.update { it.copy(playWhenReady = false, isPlaying = false) }
    }

    override suspend fun seekTo(positionMs: Long) {
        calls += "seekTo:$positionMs"
        state.update { it.copy(positionMs = positionMs, isEnded = false) }
    }
}
```

**文件**：`app/src/test/java/com/echopod/data/playback/Media3PlaybackRepositoryTest.kt`（新建，4 个）

```kotlin
package com.echopod.data.playback

import com.echopod.data.playback.player.FakePlayerController
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.EpisodeWithPodcast
import com.echopod.domain.podcast.model.Podcast
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * 播放仓库的翻译规则：播放器状态 → NowPlaying，domain 操作 → 播放器调用。
 * 播放器用内存里的假实现。
 */
class Media3PlaybackRepositoryTest {

    private val player = FakePlayerController()

    private val item = EpisodeWithPodcast(
        episode = Episode(
            id = "e1", podcastId = "p1", title = "在深夜写代码的人", publishedAt = Instant.EPOCH,
            durationMs = 40 * MINUTE, audioUrl = "https://example.com/e1.mp3",
        ),
        podcast = Podcast(
            id = "p1", feedUrl = "https://example.com/feed.xml", title = "夜航电台", author = "阿哲",
            artworkUrl = "https://example.com/cover.jpg", lastUpdatedAt = Instant.EPOCH,
        ),
    )

    private fun repository() = Media3PlaybackRepository(player)

    @Test
    fun emptyPlayer_nowPlayingIsNull_andControlsDoNothing() = runTest {
        val repository = repository()
        assertNull(repository.nowPlaying.first())

        repository.togglePlayPause()
        repository.seekBy(30)

        assertTrue(player.calls.isEmpty())
    }

    @Test
    fun play_loadsEpisode_andMapsStateToNowPlaying() = runTest {
        val repository = repository()
        repository.play(item, startPositionMs = 17 * MINUTE)

        assertEquals(listOf("setMedia:e1@${17 * MINUTE}"), player.calls)
        val nowPlaying = repository.nowPlaying.first()!!
        assertEquals("e1", nowPlaying.episodeId)
        assertEquals("夜航电台", nowPlaying.podcastTitle)
        assertEquals("https://example.com/cover.jpg", nowPlaying.artworkUrl)
        assertEquals(17f / 40f, nowPlaying.progress, 1e-4f)
        assertEquals(23, nowPlaying.remainingMinutes)
        assertTrue(nowPlaying.isPlaying)
    }

    @Test
    fun toggle_usesPlayWhenReady_andRestartsWhenEnded() = runTest {
        val repository = repository()
        repository.play(item, 0)
        player.state.update { it.copy(isPlaying = false) }   // 缓冲中：没出声，但按钮显示"暂停"
        assertTrue(repository.nowPlaying.first()!!.isPlaying)

        repository.togglePlayPause()
        assertFalse(repository.nowPlaying.first()!!.isPlaying)

        player.state.update { it.copy(positionMs = 40 * MINUTE, isEnded = true) }
        player.calls.clear()
        repository.togglePlayPause()
        assertEquals(listOf("seekTo:0", "play"), player.calls)
    }

    @Test
    fun seekBy_isRelative_andClampedToDuration() = runTest {
        val repository = repository()
        repository.play(item, startPositionMs = 10_000)

        repository.seekBy(-15)
        assertEquals(0L, repository.nowPlaying.first()!!.positionMs)

        repository.seekBy(30)
        assertEquals(30_000L, repository.nowPlaying.first()!!.positionMs)

        repository.seekBy(60 * 60)
        assertEquals(40 * MINUTE, repository.nowPlaying.first()!!.positionMs)
    }

    private companion object {
        const val MINUTE = 60_000L
    }
}
```

**文件**：`app/src/test/java/com/echopod/domain/playback/usecase/PlaybackUseCasesTest.kt`（改写：原来 4 个按旧 `NowPlaying` 写的测试合并成 2 个，新增 3 个，共 5 个）

```kotlin
package com.echopod.domain.playback.usecase

import com.echopod.data.playback.FakePlaybackRepository
import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.domain.playback.model.PlaybackProgress
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.Podcast
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** 播放相关 UseCase 的单测：Fake 播放仓库 + Fake 节目仓库，不需要 Hilt。 */
class PlaybackUseCasesTest {

    private val podcast = Podcast(
        id = "p1", feedUrl = "https://example.com/feed.xml", title = "夜航电台", author = "阿哲",
        artworkUrl = "https://example.com/cover.jpg", lastUpdatedAt = T0,
    )

    private fun episode(id: String, progress: PlaybackProgress? = null) = Episode(
        id = id, podcastId = "p1", title = "第 $id 期", publishedAt = T0, durationMs = 40 * MINUTE,
        audioUrl = "https://example.com/$id.mp3", progress = progress,
    )

    private val episodes = FakePodcastRepository(
        podcasts = listOf(podcast),
        episodes = listOf(
            episode("new"),
            episode("half", PlaybackProgress("half", 17 * MINUTE, isCompleted = false, lastPlayedAt = T0)),
            episode("done", PlaybackProgress("done", 39 * MINUTE, isCompleted = true, lastPlayedAt = T0)),
        ),
    )
    private val playback = FakePlaybackRepository(initial = null)
    private val playEpisode = PlayEpisodeUseCase(episodes, playback)

    @Test
    fun observeNowPlaying_emitsRepositoryValue() = runTest {
        val nowPlaying = ObserveNowPlayingUseCase(FakePlaybackRepository())().first()!!

        assertEquals("夜航电台", nowPlaying.podcastTitle)
        assertEquals(17f / 40f, nowPlaying.progress, 1e-4f)
        assertEquals(23, nowPlaying.remainingMinutes)
    }

    @Test
    fun toggleAndSeek_updateNowPlaying_seekClampsToDuration() = runTest {
        val repository = FakePlaybackRepository()

        TogglePlaybackUseCase(repository)()
        assertFalse(repository.nowPlaying.first()!!.isPlaying)

        SeekPlaybackUseCase(repository)(10 * 60 * 60)
        assertEquals(1f, repository.nowPlaying.first()!!.progress, 0f)
        SeekPlaybackUseCase(repository)(-10 * 60 * 60)
        assertEquals(0L, repository.nowPlaying.first()!!.positionMs)
    }

    @Test
    fun playEpisode_resumesFromSavedPosition_orStartsOverWhenCompleted() = runTest {
        assertTrue(playEpisode("half"))
        assertEquals(17 * MINUTE, playback.nowPlaying.first()!!.positionMs)

        playEpisode("done")
        assertEquals(0L, playback.nowPlaying.first()!!.positionMs)

        playEpisode("new")
        val nowPlaying = playback.nowPlaying.first()!!
        assertEquals("new", nowPlaying.episodeId)
        assertEquals(0L, nowPlaying.positionMs)
        assertEquals("https://example.com/cover.jpg", nowPlaying.artworkUrl)
    }

    @Test
    fun playEpisode_sameEpisode_togglesWithoutReloading() = runTest {
        playEpisode("half")
        SeekPlaybackUseCase(playback)(60)           // 播放器位置已经离开存档位置

        playEpisode("half")

        val nowPlaying = playback.nowPlaying.first()!!
        assertFalse(nowPlaying.isPlaying)
        assertEquals(18 * MINUTE, nowPlaying.positionMs)   // 没有跳回 17 分
    }

    @Test
    fun playEpisode_unknownEpisode_doesNothing() = runTest {
        assertFalse(playEpisode("missing"))
        assertNull(playback.nowPlaying.first())
    }

    private companion object {
        const val MINUTE = 60_000L
        val T0: Instant = Instant.parse("2026-12-28T00:00:00Z")
    }
}
```

**文件**：`app/src/test/java/com/echopod/presentation/shell/MainShellViewModelTest.kt`（修改，+2）

```diff
@@ -2,9 +2,14 @@
 
 import androidx.lifecycle.SavedStateHandle
 import com.echopod.data.playback.FakePlaybackRepository
+import com.echopod.data.podcast.FakePodcastRepository
+import com.echopod.data.podcast.SampleLibrary
+import com.echopod.data.settings.FakeSettingsRepository
 import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
+import com.echopod.domain.playback.usecase.PlayEpisodeUseCase
 import com.echopod.domain.playback.usecase.SeekPlaybackUseCase
 import com.echopod.domain.playback.usecase.TogglePlaybackUseCase
+import com.echopod.domain.settings.usecase.NotificationPermissionAskedUseCase
 import kotlinx.coroutines.Dispatchers
 import kotlinx.coroutines.ExperimentalCoroutinesApi
 import kotlinx.coroutines.flow.first
@@ -29,6 +34,9 @@
 class MainShellViewModelTest {
 
     private lateinit var repository: FakePlaybackRepository
+    private val library = SampleLibrary(java.time.Instant.parse("2026-12-28T00:00:00Z"))
+    private val settings = FakeSettingsRepository()
+    private val podcasts = FakePodcastRepository(library)
 
     @Before
     fun setUp() {
@@ -47,6 +55,8 @@
             observeNowPlaying = ObserveNowPlayingUseCase(repository),
             togglePlayback = TogglePlaybackUseCase(repository),
             seekPlayback = SeekPlaybackUseCase(repository),
+            playEpisode = PlayEpisodeUseCase(podcasts, repository),
+            notificationPermissionAsked = NotificationPermissionAskedUseCase(settings),
         )
 
     @Test
@@ -103,4 +113,30 @@
         assertTrue(viewModel.uiState.value.nowPlaying!!.progress > afterBack)
 
     }
+
+    @Test
+    fun playEpisode_replacesNowPlaying() = runTest {
+        val viewModel = createViewModel()
+        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
+        val episode = library.episodes.first()
+
+        viewModel.onEvent(MainShellEvent.PlayEpisode(episode.id))
+
+        val nowPlaying = viewModel.uiState.value.nowPlaying!!
+        assertEquals(episode.id, nowPlaying.episodeId)
+        assertEquals(episode.title, nowPlaying.episodeTitle)
+        assertTrue(nowPlaying.isPlaying)
+    }
+
+    @Test
+    fun notificationPermissionAsked_isReadFromSettings_andPersisted() = runTest {
+        val viewModel = createViewModel()
+        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
+        assertFalse(viewModel.uiState.value.notificationPermissionAsked)
+
+        viewModel.onEvent(MainShellEvent.NotificationPermissionAsked)
+
+        assertTrue(viewModel.uiState.value.notificationPermissionAsked)
+        assertTrue(settings.settings.first().notificationPermissionAsked)
+    }
 }
```

### 7.2 设备（3 个）

两个设备测试都要一段本地音频，把第 4 周 `PlaybackServiceTest` 里的静音 WAV 生成函数挪到共用的 `testing` 包。

**文件**：`app/src/androidTest/java/com/echopod/testing/SilentWav.kt`（新建）

```kotlin
package com.echopod.testing

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 写一个 8 kHz、单声道、16 位 PCM 的静音 WAV：44 字节文件头 + 全 0 采样。
 * 播放相关的设备测试共用，仓库里不放音频文件（第 4 周周五决定 8）。
 */
fun writeSilentWav(file: File, seconds: Int): File {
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
```

**文件**：`app/src/androidTest/java/com/echopod/data/playback/service/PlaybackServiceTest.kt`（修改：改用共用函数）

```diff
@@ -10,6 +10,7 @@
 import androidx.test.core.app.ApplicationProvider
 import androidx.test.ext.junit.runners.AndroidJUnit4
 import androidx.test.platform.app.InstrumentationRegistry
+import com.echopod.testing.writeSilentWav
 import org.junit.After
 import org.junit.Assert.assertEquals
 import org.junit.Assert.assertFalse
@@ -18,8 +19,6 @@
 import org.junit.Test
 import org.junit.runner.RunWith
 import java.io.File
-import java.nio.ByteBuffer
-import java.nio.ByteOrder
 import java.util.concurrent.CountDownLatch
 import java.util.concurrent.TimeUnit
 
@@ -85,21 +84,4 @@
     }
 
     private fun onMain(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)
-
-    /** 8 kHz、单声道、16 位 PCM 的静音 WAV：44 字节文件头 + 全 0 采样。 */
-    private fun writeSilentWav(file: File, seconds: Int): File {
-        val sampleRate = 8_000
-        val dataSize = sampleRate * 2 * seconds
-        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
-            put("RIFF".toByteArray()); putInt(36 + dataSize); put("WAVE".toByteArray())
-            put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1)   // PCM、单声道
-            putInt(sampleRate); putInt(sampleRate * 2); putShort(2); putShort(16)
-            put("data".toByteArray()); putInt(dataSize)
-        }
-        file.outputStream().use {
-            it.write(header.array())
-            it.write(ByteArray(dataSize))
-        }
-        return file
-    }
 }
```

**文件**：`app/src/androidTest/java/com/echopod/testing/PlaybackServiceCleaner.kt`（新建）

```kotlin
package com.echopod.testing

import android.content.ComponentName
import android.content.Context
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.platform.app.InstrumentationRegistry
import com.echopod.data.playback.service.PlaybackService
import java.util.concurrent.TimeUnit

/**
 * 把播放服务里的内容清空：停止并移除所有单集，再断开。
 *
 * 播放服务在整个测试进程里只有一个，`release()` 只是断开连接，服务里的单集还在；
 * 不清空的话，后面期待"空播放器"的测试（PlaybackServiceTest）会因为测试顺序而失败。
 */
fun clearPlaybackService(context: Context) {
    val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
    val controller = MediaController.Builder(context, token).buildAsync().get(10, TimeUnit.SECONDS)
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
        controller.stop()
        controller.clearMediaItems()
        controller.release()
    }
}
```

**文件**：`app/src/androidTest/java/com/echopod/data/playback/player/MediaControllerPlayerTest.kt`（新建，2 个）

```kotlin
package com.echopod.data.playback.player

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.echopod.testing.clearPlaybackService
import com.echopod.testing.writeSilentWav
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 真实的 [MediaControllerPlayer] 连真实的 PlaybackService：仓库在 App 里就是这样用它的。
 *
 * 用 `runBlocking` 而不是 `runTest`：要等真实的播放器回调（主线程），不能用虚拟时间。
 */
@RunWith(AndroidJUnit4::class)
class MediaControllerPlayerTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val player = MediaControllerPlayer(context)
    private val media = PlayerMedia(
        episodeId = "e1",
        podcastId = "p1",
        title = "静音测试",
        podcastTitle = "测试电台",
        artworkUrl = null,
        audioUrl = Uri.fromFile(writeSilentWav(File(context.cacheDir, "player-test.wav"), seconds = 5)).toString(),
        durationMs = 0,
    )

    /** 断开并清空服务：服务在测试进程里只有一个，留着单集会影响后面的测试。 */
    @After
    fun tearDown() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync { player.release() }
        clearPlaybackService(context)
    }

    @Test
    fun setMedia_playsAndPublishesMetadataAndDuration() = runBlocking {
        player.setMedia(media, startPositionMs = 0, playWhenReady = true)

        val playing = withTimeout(10_000) { player.state.first { it.isPlaying } }
        assertEquals("e1", playing.media?.episodeId)
        assertEquals("p1", playing.media?.podcastId)      // extras 经过会话传回来了
        assertEquals("测试电台", playing.media?.podcastTitle)
        assertEquals(5_000L, playing.durationMs)            // 播放器读到的真实时长，而不是 RSS 的 0
    }

    @Test
    fun pauseAndSeek_whilePaused_updateStateImmediately() = runBlocking {
        player.setMedia(media, startPositionMs = 0, playWhenReady = true)
        withTimeout(10_000) { player.state.first { it.isPlaying } }

        player.pause()
        val paused = withTimeout(5_000) { player.state.first { !it.playWhenReady } }
        assertFalse(paused.isPlaying)

        player.seekTo(3_000)
        assertTrue(player.state.value.positionMs >= 3_000)
    }
}
```

**文件**：`app/src/androidTest/java/com/echopod/data/podcast/PodcastRepositoryImplTest.kt`（修改，+1）

```diff
@@ -156,6 +156,21 @@
         Assert.assertEquals(2, repository.observeSubscriptions().first().single().episodeCount)
     }
 
+    @Test
+    fun getEpisode_returnsEpisodeWithProgressAndPodcast_orNull() = runTest {
+        val preview = repository.fetchFeed(FEED_URL).success()
+        repository.subscribe(preview)
+        val episodeId = preview.episodes.first().id
+        db.playbackProgressDao().upsert(PlaybackProgressEntity(episodeId, 60_000, false, 1))
+
+        val item = repository.getEpisode(episodeId)!!
+
+        Assert.assertEquals(episodeId, item.episode.id)
+        Assert.assertEquals(60_000L, item.episode.progress?.positionMs)
+        Assert.assertEquals("城市漫游者", item.podcast.title)
+        Assert.assertNull(repository.getEpisode("missing"))
+    }
+
     private fun DataResult<FeedPreview>.success(): FeedPreview = (this as DataResult.Success).data
 
     private class FakeFeedRemoteDataSource : FeedRemoteDataSource {
```

**文件**：`app/src/androidTest/java/com/echopod/testing/ComposeTestUtils.kt`（修改：示例数据换成新字段）

```diff
@@ -28,10 +28,13 @@
 
 /** 与设计稿一致的示例播放数据，组件测试与外壳测试共用。 */
 val SampleNowPlaying = NowPlaying(
+    episodeId = "sample-night-87",
+    podcastId = "sample-night",
     episodeTitle = "在深夜写代码的人，都在想些什么",
     podcastTitle = "夜航电台",
+    artworkUrl = null,
+    positionMs = 23 * 60_000L,
+    durationMs = 46 * 60_000L,
     speed = 1.2f,
-    progress = 0.5f,
-    remainingMinutes = 23,
     isPlaying = true,
 )
```

**文件**：`app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt`（修改：外壳 ViewModel 的新参数）

```diff
@@ -22,7 +22,9 @@
 import com.echopod.core.designsystem.theme.EchoPodTheme
 import com.echopod.data.playback.FakePlaybackRepository
 import com.echopod.data.podcast.FakePodcastRepository
+import com.echopod.data.settings.FakeSettingsRepository
 import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
+import com.echopod.domain.playback.usecase.PlayEpisodeUseCase
 import com.echopod.domain.playback.usecase.SeekPlaybackUseCase
 import com.echopod.domain.playback.usecase.TogglePlaybackUseCase
 import com.echopod.domain.podcast.usecase.MarkPodcastViewedUseCase
@@ -35,6 +37,7 @@
 import com.echopod.domain.podcast.usecase.RefreshSubscriptionsUseCase
 import com.echopod.domain.podcast.usecase.SubscribeUseCase
 import com.echopod.domain.podcast.usecase.UnsubscribeUseCase
+import com.echopod.domain.settings.usecase.NotificationPermissionAskedUseCase
 import com.echopod.presentation.feature.common.TopLevelListTag
 import com.echopod.presentation.feature.home.HomeLatestPaneTag
 import com.echopod.presentation.feature.home.HomeViewModel
@@ -68,6 +71,7 @@
 
     /** 首页和节目详情共用一个样本仓库：在详情里取消订阅，首页能看到变化。 */
     private val podcastRepository = FakePodcastRepository()
+    private val playbackRepository = FakePlaybackRepository()
 
     /** 首页 ViewModel：样本数据 + 系统时钟，同样不经过 Hilt。 */
     private fun createHomeViewModel(): HomeViewModel {
@@ -118,12 +122,15 @@
 
     /** 不经过 Hilt，手动组装 Fake 仓库 → UseCase → ViewModel。 */
     private fun createViewModel(): MainShellViewModel {
-        val repository = FakePlaybackRepository()
+        val repository = playbackRepository
+        val settings = FakeSettingsRepository()
         return MainShellViewModel(
             savedStateHandle = SavedStateHandle(),
             observeNowPlaying = ObserveNowPlayingUseCase(repository),
             togglePlayback = TogglePlaybackUseCase(repository),
             seekPlayback = SeekPlaybackUseCase(repository),
+            playEpisode = PlayEpisodeUseCase(podcastRepository, repository),
+            notificationPermissionAsked = NotificationPermissionAskedUseCase(settings),
         )
     }
 
```

播放仓库提到类的字段（`playbackRepository`）：周二首页 ViewModel 也要读同一个正在播放。

---

## Step 8：验证

### 8.1 自动化

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest          # 128
./gradlew :app:lintDebug
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest   # 107
```

### 8.2 手动检查（模拟器）

| # | 操作 | 预期 |
|---|---|---|
| 1 | 全新安装后打开 App | 没有迷你播放器（播放器里没有内容；周二起会恢复上次听的单集） |
| 2 | 进入任意节目详情，点"播放最新一集" | Android 13+ 弹通知权限；不管选什么都开始播放，迷你播放器出现，封面是节目封面，进度每秒走 |
| 3 | 再点另一集的播放键 | 换成这一集；没有再弹权限 |
| 4 | 点迷你播放器的快退 / 快进 | 位置前后跳 15 / 30 秒 |
| 5 | 按 Home 键、锁屏 | 继续出声；通知栏、锁屏有媒体卡片，能暂停 / 继续 |
| 6 | 回到 App | 迷你播放器状态和通知栏一致 |
| 7 | 首页"继续收听"卡片的播放键 | 播放这一集（从存档位置）；正在播的就是它时为暂停 |

---

## 测试数量变化

| 日期 | JVM 单测 | 设备测试 | 本日新增 |
|---|---|---|---|
| 第 4 周结束 | 121 | 104 | — |
| 周一 | 128 | 107 | JVM 7（仓库 4、UseCase +1、外壳 +2）、设备 3（播放器 2、仓库 1） |

---

## 提交顺序一览

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `feat(playback):Media3 播放仓库替换 Fake 实现` | Step 1、Step 3、Step 4、Step 5 | `assembleDebug` 通过；App 里迷你播放器读真实播放器 |
| 2 | `feat(shell):播放入口接入外壳与通知权限` | Step 2、Step 6 | `assembleDebug` 通过；节目详情能播放 |
| 3 | `test(playback):播放仓库、播放器与播放入口测试` | Step 7 | 单测 128、设备测试 107 |

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| 音频地址是 `http://`，Android 9+ 默认禁止明文流量，ExoPlayer 报错没有声音 | 试写时种子节目都是 `https`。真实导入的节目遇到时第 6 周起在播放出错时给提示（`Player.Listener.onPlayerError`）；是否放开明文流量单独评估 |
| 服务被系统回收后控制器断开 | `onDisconnected` 清空状态、下次调用重新连接；周二的冷启动恢复会把上次的单集重新载入 |
| 荣耀实体机的后台限制（"应用启动管理"）比模拟器严格，锁屏后可能被停 | 第 4 周已记录；在实体机上手动验证时先关掉该 App 的自动管理 |

---

## 下一步（本文档之外）

周二：播放进度写库（定期 + 暂停 / 换集），冷启动恢复上次的单集和位置，首页"继续收听"显示真实进度。见 [week-05-playback-tuesday.md](week-05-playback-tuesday.md)。
