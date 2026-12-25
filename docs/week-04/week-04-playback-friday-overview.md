# 第 4 周周五 · 开发思路：播放服务开工 + 第 4 周验收

> 本文只讲**思路**：要做成什么样、为什么这样拆、关键处怎么写（伪代码）。逐行代码、完整文件和测试代码见步骤文档 [week-04-playback-friday.md](week-04-playback-friday.md)。
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 4 周周五 · 整体计划 [week-04-plan.md](week-04-plan.md) §1.3 决定 14 · 前置：周四（订阅页 Expanded，已提交，自动化验收已通过）

---

## 1. 一句话目标

把 Media3 后台播放服务**搭好、验证能连上并出声**，但**不接界面**：迷你播放器继续用 Fake 数据，第 5 周周一只改一处绑定就能切到真实播放。然后给第 4 周整周做验收。

为什么周五只搭服务、不接界面：播放是两个月里风险最高的阶段（排期 §2.2）。前台服务、通知权限、`MediaController` 连接这几样最容易出问题，先单独跑通，第 5 周接界面时出了问题就能分清是服务的问题还是界面的问题。

---

## 2. 设计稿

今天**没有界面改动**。下面两张是第 5 周接入后的样子，只作背景参考：服务要支撑的就是这些控制。

- [08-全屏播放器.png](../../EchoPod-设计稿/PNG/01-手机/08-全屏播放器.png)：播放 / 暂停、±15 / 30、倍速、定时关闭（第 5 周周三、周四）
- [05-展开-横向播放器双栏.png](../../EchoPod-设计稿/PNG/02-折叠屏/05-展开-横向播放器双栏.png)：Expanded 播放器

系统媒体通知、锁屏控制的外观由系统决定，不在设计稿里。

---

## 3. 起点：现在的代码长什么样

| 位置 | 现状 | 今天之后 |
|---|---|---|
| `domain/playback/repository/PlaybackRepository` | `nowPlaying: Flow`、`togglePlayPause()`、`seekBy()` | **不动** |
| `data/playback/FakePlaybackRepository` | 由 `PlaybackModule` 绑定，播放 / 暂停只改内存状态 | **不动**，第 5 周周一才换 |
| `data/playback/service/` | 不存在 | 新建 `PlaybackService` |
| `AndroidManifest.xml` | 只有 `INTERNET` 权限和 `MainActivity` | 加前台服务、通知权限和服务声明 |
| 依赖 | 没有 Media3 | `media3-exoplayer`、`media3-session` 1.9.4 |

---

## 4. 整体结构

```text
          今天搭好                                      第 5 周接上
┌─────────────────────────────┐          ┌──────────────────────────────────┐
│ PlaybackService              │          │ Media3PlaybackRepository          │
│ (MediaSessionService)        │◀─────────│   持有 MediaController             │
│   ExoPlayer + MediaSession   │ 会话连接   │   实现 domain 的 PlaybackRepository │
└─────────────────────────────┘          └──────────────────────────────────┘
        ▲            ▲                                  ▲
        │            │                                  │ PlaybackModule 只改这一处绑定
  系统通知栏 / 锁屏   蓝牙 / 耳机按键               迷你播放器、全屏播放器（presentation）

  今天的验证方式：PlaybackServiceTest 直接用 MediaController 连服务（和第 5 周仓库的连法一样）
```

所有控制方（界面、通知栏、锁屏、蓝牙）都通过 **MediaSession** 控制同一个播放器，谁都不直接碰 ExoPlayer。

---

## 5. 核心思路

### 5.1 依赖版本：用能编过的最高版本

按计划 §1.4 的规则，"以最新稳定版为准，要求更高 compileSdk 时用能编过的最高版本"：

| 版本 | 结果 |
|---|---|
| 1.11.1（最新） / 1.10.1 | 要求 compileSdk ≥ 36，编不过 |
| **1.9.4** | 能编过，也不会顶高 `androidx.core` 等已有依赖 |

试版本的方法（以后升级照做）：改版本号后先跑 `checkDebugAarMetadata`，几秒就知道是否要求更高的 compileSdk；再跑 `dependencies` 看有没有顶高已有依赖。

compileSdk 升到 36 要另外评估，和同样要求 36 的 OkHttp 5.4 一起处理，不在本周做。

### 5.2 `PlaybackService`：尽量交给 Media3 自己管

`MediaSessionService` 会**自己**处理三件最麻烦的事：开始播放时 `startForeground`、显示媒体通知、暂停一段时间后退出前台。所以服务本身很薄：

```kotlin
// 伪代码
class PlaybackService : MediaSessionService() {
    onCreate {
        player = ExoPlayer.Builder(this)
            .setAudioAttributes(USAGE_MEDIA + CONTENT_TYPE_SPEECH, handleAudioFocus = true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        mediaSession = MediaSession.Builder(this, player).setSessionActivity(点通知回到 App).build()
    }
    onGetSession(controller) = mediaSession
    onTaskRemoved { if (没在播放) stopSelf() }
    onDestroy { player.release(); mediaSession.release() }
}
```

每个选择的理由：

| 选择 | 理由 |
|---|---|
| 放在 `data/playback/service/` | 播放器是"播放"这项数据的来源；界面只通过会话 / 仓库接口和它打交道。第 5 周的 `Media3PlaybackRepository` 也放在 `data/playback/` |
| `CONTENT_TYPE_SPEECH` | 播客是人声，系统遇到导航播报、通话时会按人声处理 |
| `handleAudioFocus = true` | 来电、别的 App 开始播放时，由 ExoPlayer 自己暂停或压低音量，不用手写焦点逻辑 |
| `setHandleAudioBecomingNoisy(true)` | 拔耳机、断开蓝牙时暂停，不会突然外放 |
| 点通知回 App 用 `getLaunchIntentForPackage` | 如果写 `MainActivity::class`，data 层就依赖了界面层的具体类 |
| `onTaskRemoved`：在播就继续，不在播就停 | 用户划掉 App 时还在听，应该继续；没在听就别在后台空占一个服务。直接看 `Player` 状态判断，不依赖 Media3 各版本默认行为的差异 |
| 今天不加 `@AndroidEntryPoint` | 今天没有要注入的东西；第 5 周要注入仓库时再加 |

### 5.3 Manifest：三个权限 + 一个服务声明

| 声明 | 不声明会怎样 |
|---|---|
| `FOREGROUND_SERVICE` | 不能启动任何前台服务 |
| `FOREGROUND_SERVICE_MEDIA_PLAYBACK` + `foregroundServiceType="mediaPlayback"` | Android 14 起 `startForeground` 直接抛 `MissingForegroundServiceTypeException`（我们的 `targetSdk` 是 35） |
| `POST_NOTIFICATIONS` | Android 13 起不能申请通知权限，媒体通知不会出现在通知栏。播放本身不受影响 |
| 服务 `exported="true"` + `MediaSessionService` intent-filter | 系统媒体控制、蓝牙、Android Auto 在别的进程，连不进来 |

`exported="true"` 会让 lint 报 `ExportedService` 警告。媒体服务必须对外开放，不能靠加权限挡住；第 5 周在 `onConnect` 里限制可用的命令（见风险表）。

### 5.4 通知权限：今天只写好，不调用

难点不在"怎么请求"，而在"**只问一次**"：用户拒绝后不能反复弹窗，所以要跨进程记住"问过没有"。存储属于 data 层（DataStore 设置），界面层不应该直接读写，所以拆成两部分：

```kotlin
// 1. 判断规则：纯函数，JVM 单测直接测
fun shouldRequestNotificationPermission(sdkInt, granted, alreadyAsked) =
    sdkInt >= 33 && !granted && !alreadyAsked

// 2. Compose 入口：不自己存"问过没有"，由调用方传入 / 记录
@Composable
fun rememberNotificationPermissionRequester(alreadyAsked: Boolean, onAsked: () -> Unit): () -> Unit
    // 返回一个函数，调用时：算出 granted → 满足规则就 onAsked() + launcher.launch(POST_NOTIFICATIONS)
    // 请求结果不用处理：拒绝也能播放
```

第 5 周的接法（示意）：`MainShellViewModel` 从设置里读出 `notificationPermissionAsked` 传进来，`onAsked` 发事件写回设置；第一次播放前调用返回的函数。

lint 会在 `POST_NOTIFICATIONS` 上报 `InlinedApi`：它看不出 API 判断写在纯函数里。这个常量只是字符串，编译时内联，在 API 26 上不会崩。

### 5.5 测试：连真实服务，不用 sleep，不往仓库放音频

| 测试 | 类型 | 验证 |
|---|---|---|
| `NotificationPermissionTest` | JVM 1 个 | API 33 以上、未授权、没问过才请求；12L 及以下、已授权、问过都不请求 |
| `PlaybackServiceTest.controllerConnects_toEmptyPlayer` | 设备 | `MediaController` 能连上清单里声明的真实服务 |
| `PlaybackServiceTest.playAndPause_localWav` | 设备 | 能播放、能暂停一段本地音频 |

设备测试的三个做法：

```kotlin
// 伪代码
@Before connect():  token = SessionToken(context, ComponentName(context, PlaybackService::class))
                    controller = MediaController.Builder(context, token).buildAsync().get()
@Test play/pause:   wav = writeSilentWav(cacheDir, 3 秒)          // 44 字节文件头 + 全 0 采样
                    onMain { controller.setMediaItem(wav); prepare(); play() }
                    latch.await(onIsPlayingChanged == true)       // 等事件，不 sleep
                    onMain { pause() }; latch.await(isPlaying == false)
@After release():   onMain { controller.stop(); controller.release() }  // 断开后服务自己停
```

- **音频现场生成**：静音 WAV 只要写 44 字节的文件头，比加测试资源简单，也不用联网。
- **所有 `MediaController` 调用放主线程**：它只能在创建时绑定的 Looper 线程上用，测试线程没有 Looper。
- **只在模拟器上跑**（`ANDROID_SERIAL=emulator-5554`）：`connectedDebugAndroidTest` 跑完会卸载 App、清空数据，别在荣耀实体机上跑。

预期数量：单测 120 → **121**；设备测试 102 → **104**。步骤文档写的是 100，是按周四预期的 98 算的，实际基数是 102。

---

## 6. 今天验证不了的事（留给第 5 周周一）

| 想验证 | 为什么今天做不了 | 第 5 周怎么验 |
|---|---|---|
| 通知栏出现媒体通知、锁屏时用通知按钮暂停 | 测试音频只播不到 1 秒；模拟器没授予通知权限，而权限请求今天不调用 | 接入界面和权限请求后，用真实节目手动验证 |
| 暂停多久后退出前台 | 测试音频太短 | 用几十分钟的真实节目观察（Media3 默认约 10 分钟） |
| 从通知栏 / 蓝牙在后台恢复播放 | 没有界面入口 | 由系统通过会话调用，Media3 会处理；**不要**自己在后台 `startForegroundService`，Android 12 起会抛 `ForegroundServiceStartNotAllowedException` |

今天的手动检查只确认一件事：其他功能不受影响。首页、订阅页、节目详情照常，迷你播放器点播放 / 暂停仍然只改 Fake 状态。

---

## 7. 第 4 周验收（Step 7）

对照排期"本周可演示"：首页 → 节目详情；订阅页三种断点（含双栏）；下拉刷新拉到新单集。

| # | 项目 | 注意 |
|---|---|---|
| 1 | 首页（三种断点）→ 节目详情 → 返回，滚动位置和 Tab 不变 | — |
| 2 | `trim-latest` 后刷新：首页"N 个节目有更新"、更新圆点、订阅页"有更新 N"和未听数都出现；进入节目详情后清零 | — |
| 3 | 断网刷新：首页显示一次“刷新失败”短时 Toast，订阅页对应节目显示"刷新失败 · 显示缓存" | 种子节目断网也能刷新成功，看不到失败状态，要用**真实导入**的节目验证 |
| 4 | 订阅页三种断点、浅 / 深色对照设计稿，差异已记录 | — |
| 5 | 周四 8.2 的折叠 / 展开变化全部通过 | 就是你正在走的那一遍 |
| 6 | 取消订阅后节目从首页、订阅页消失；重新导入同一地址，旧进度还在 | — |
| 7 | 四个 Gradle 检查全部通过；更新排期 §7 进度表 | 进度表第 4 周那一行目前是空的 |

---

## 8. 实施顺序（对应 4 个提交）

| # | 做什么 | 提交 | 做完能验证什么 |
|---|---|---|---|
| 1 | Media3 依赖 | `build:引入 Media3` | `assembleDebug` 通过 |
| 2 | `PlaybackService` + Manifest | `feat(playback):添加 MediaSessionService 播放服务` | `assembleDebug`、`lintDebug` 通过（多 1 个 `ExportedService` 警告） |
| 3 | 通知权限请求 + JVM 测试 | `feat(shell):通知权限请求` | 单测 121（多 1 个 `InlinedApi` 警告） |
| 4 | 播放服务设备测试 | `test(playback):播放服务连接与播放测试` | 设备测试 104 |

服务和 Manifest 放在同一个提交里：只有服务类、没有清单声明时，服务根本启动不了。

---

## 9. 风险

| 风险 | 应对 |
|---|---|
| 停在 Media3 1.9.x，拿不到后续版本的修复 | 记进升级清单：compileSdk 升到 36 时和 OkHttp 5.4 一起升 |
| 服务是 exported 的，其他 App 也能连上来控制播放 | 媒体 App 的标准做法；第 5 周在 `MediaSession.Callback.onConnect` 里按需限制可用命令 |
| 通知权限只问一次，用户拒绝后再也看不到媒体通知 | 第 9 周设置页加"通知"一项，跳转系统设置 |
| 测试中服务没停干净，影响后面的测试 | `@After` 里 `stop()` + `release()`：没有控制器、也没在播放时，服务会自己停掉 |

---

## 10. 下一步（第 5 周周一）

`Media3PlaybackRepository` 持有 `MediaController`，实现 `PlaybackRepository`，替换 `PlaybackModule` 里的 Fake 绑定；节目详情、首页"最新更新"点击开始真正播放；第一次播放前调用通知权限请求；补上第 6 节留下的手动验证。
