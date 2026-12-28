# 第 5 周周一 · 开发思路：真实播放

> 本文只讲**思路**：要做成什么样、为什么这样拆、关键处怎么写（伪代码）。逐行代码、完整文件和测试代码见步骤文档 [week-05-playback-monday.md](week-05-playback-monday.md)。
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 5 周周一 · 整体计划 [week-05-plan.md](week-05-plan.md) §1.3 决定 1–3 · 前置：第 4 周周五（`PlaybackService`、通知权限请求函数，已提交）

---

## 1. 一句话目标

点任何一个播放按钮都**真的出声**：用连接 `PlaybackService` 的真实仓库换掉 `FakePlaybackRepository`，迷你播放器跟着真实进度走，切后台、锁屏继续播放。

今天只管"能播"。不记进度（周二）、没有全屏播放器（周三）、不能调倍速（周四）。

---

## 2. 设计稿

今天**没有新界面**。唯一的外观变化是迷你播放器的封面从首字占位变成节目真实封面，尺寸和排版不动（[01-首页.png](../../EchoPod-设计稿/PNG/01-手机/01-首页.png) 底部）。通知栏、锁屏的媒体控件由系统画，我们只提供标题、节目名和封面。

---

## 3. 起点：现在的代码长什么样

| 位置 | 现状 | 今天之后 |
|---|---|---|
| `PlaybackService` | 能被 `MediaController` 连上并播放，没有任何界面连它 | **不动**，由新的 `MediaControllerPlayer` 连接 |
| `PlaybackModule` | 绑定 `FakePlaybackRepository` | 绑定 `Media3PlaybackRepository`，并新增 `PlayerController` 的绑定 |
| `NowPlaying` | 标题、节目名，以及 Fake 编出来的 `progress`、`remainingMinutes` | 存单集 ID、位置、时长；比例和剩余分钟改成计算属性 |
| `PlaybackRepository` | `nowPlaying`、`togglePlayPause`、`seekBy` | 加 `play(item, startPositionMs)` |
| 首页、节目详情的播放事件 | `HomeRoute`、`PodcastDetailRoute` 里都是 `-> Unit` | 全部调用外壳给的 `onPlayEpisode(episodeId)` |
| `rememberNotificationPermissionRequester` | 写好、测好，没人调用 | 外壳在播放前调用 |

---

## 4. 整体结构

```text
首页 / 节目详情 / 订阅页                      presentation
      │ onPlayEpisode(episodeId)
      ▼
EchoPodApp ── 先请求通知权限（只问一次，不等结果）
      │ MainShellEvent.PlayEpisode
      ▼
MainShellViewModel
      ▼
PlayEpisodeUseCase ── 决定：切换播放 / 暂停，还是换集、从哪里开始      domain
      ▼
PlaybackRepository（接口）
      ▲ 实现
Media3PlaybackRepository ── 只做翻译                              data
      ▼
PlayerController（接口）◀── JVM 单测换成 FakePlayerController
      ▲ 实现
MediaControllerPlayer ── 主线程、连接、每秒刷新位置
      ▼ 会话
PlaybackService（ExoPlayer + MediaSession）◀── 通知栏 / 锁屏 / 蓝牙
```

操作从上往下走，状态从下往上流：播放器状态 → `NowPlaying` → 迷你播放器。

---

## 5. 核心思路

### 5.1 为什么在仓库和 Media3 之间再隔一层

`MediaController` 要主线程 Looper，还要连一个真实的 Service，JVM 单测里跑不起来。隔一层之后，两类容易错的东西可以分开测：

| 层 | 负责 | 怎么测 |
|---|---|---|
| `MediaControllerPlayer` | 线程、连接、回调 | 设备测试，连真实服务 |
| `Media3PlaybackRepository` | 规则：状态怎么翻译、播完再按播放怎么办、跳转不越界 | JVM 单测，用内存里的假播放器 |

`PlayerController` 只有 5 个成员：`state`、`setMedia`、`play`、`pause`、`seekTo`。后面几天要用什么再加，今天不预留。

### 5.2 播放器是唯一的数据源

仓库**不保存**"当前是哪一集"，每次都从播放器状态翻译：

```kotlin
// 伪代码
val nowPlaying = player.state.map { it.toNowPlaying() }.distinctUntilChanged()
```

用户会从通知栏、耳机、蓝牙操作，这些都不经过我们的仓库。如果自己再存一份，两份迟早对不上。

代价是需要的字段必须能从播放器读回来，所以标题、节目名、封面写进 `MediaMetadata`（通知栏也读它），节目 ID 和 RSS 时长写进它的 `extras`。音频地址读不回来（跨进程时会丢），状态里也用不到。

### 5.3 `MediaControllerPlayer` 的三件事

```kotlin
// 伪代码
@Singleton class MediaControllerPlayer : PlayerController {
    // ① 线程：所有操作切到主线程
    suspend fun withController(block) = withContext(Main.immediate) { controller().block() }

    // ② 连接：第一次用到时才连；连接中再调用，等的是同一个 future
    suspend fun controller() = (controllerFuture ?: connect().also { controllerFuture = it }).await()
    onDisconnected { controllerFuture = null; state = 空 }        // 下次调用重新连

    // ③ 状态：有任何事件就整体重算；播放中另起协程每秒补一次位置
    onEvents { publish(player) }
    while (isPlaying) { delay(1_000); publish(player) }
}
```

| 容易漏掉的地方 | 漏掉的后果 |
|---|---|
| 位置变化**不会**触发回调，要自己每秒读 | 迷你播放器的进度线不动 |
| `play()` 遇到 `STATE_IDLE` 要先 `prepare()` | 按了播放没有声音 |
| `seekTo` 之后主动刷新一次状态 | 暂停时快进，界面没反应 |
| 连上后马上刷新一次状态 | 服务里已经有内容时，界面显示为空 |

### 5.4 "在播"看用户意图，不看有没有出声

播放器有两个相近的值：`playWhenReady`（用户按了播放）和 `isPlaying`（真的在出声）。网络缓冲时前者是 true、后者是 false。

- 按钮和"播放 / 暂停"切换用 `playWhenReady && !isEnded`：按下播放后按钮马上变成"暂停"，用户不会以为没按到又按一次。
- 每秒刷新位置用 `isPlaying`：没出声时位置不会变。

### 5.5 点播放时到底做什么

```kotlin
// 伪代码：PlayEpisodeUseCase
if (正在播的就是这一集)  → togglePlayPause()          // 不重新载入，不跳回存档位置
else {
    item  = episodes.getEpisode(id) ?: return false   // 单集已不存在
    start = if (没听过 || 已听完) 0 else 存档位置
    playback.play(item, start)
}
```

首页、节目详情、订阅页都走这一个 UseCase，行为自然一致。取单集时**不看节目是否还在订阅**：取消订阅后，从历史里也应该能播。

### 5.6 播放入口为什么都汇到外壳

第一次播放前要请求通知权限，这件事只该在一个地方做。所以页面只把 `onPlayEpisode(episodeId)` 往上交：

```kotlin
// 伪代码：EchoPodApp
val onPlayEpisode = { id -> requestNotificationPermission(); viewModel.onEvent(PlayEpisode(id)) }
```

- **不等权限结果**：拒绝也能播，只是通知栏没有控制。
- "问过没有"存进设置（`notificationPermissionAsked`），杀进程后也不会再弹。
- 单集详情第 6 周才有，在那之前**点单集行直接播放**。Compact 首页的行上没有单独的播放键，不这样接就没有入口。

---

## 6. 测试思路

| 测试 | 类型 | 验证 |
|---|---|---|
| `Media3PlaybackRepositoryTest`（4 个） | JVM | 空播放器时操作无效；状态翻译正确；播完再按从头开始；跳转限制在时长内 |
| `PlaybackUseCasesTest`（净增 1 个） | JVM | 从存档位置接着播、听完的从头播；同一集只切换；单集不存在时不动 |
| `MainShellViewModelTest`（+2） | JVM | `PlayEpisode` 换掉正在播的；"问过权限"能读能写 |
| `MediaControllerPlayerTest`（2 个） | 设备 | 真的播放并读到标题、时长；暂停中跳转立刻反映 |
| `PodcastRepositoryImplTest`（+1） | 设备 | `getEpisode` 带进度和节目，不存在时为 null |

**设备测试共用一个播放服务**：断开控制器不会清掉服务里的单集，会影响后面的测试。所以每个用到服务的测试结束时都调用 `clearPlaybackService`（停止、清空、断开）。

预期数量：单测 121 → **128**，设备测试 104 → **107**。

---

## 7. 手动验证：先准备一个真节目

Debug 种子数据的音频地址是假的，**放不出声音**。先在模拟器里导入一个真实的 HTTPS 播客，再检查：

1. 节目详情点"播放最新一集"：弹通知权限，有声音，迷你播放器出现真实封面。
2. 点另一集：换过去，不再弹权限。
3. 按 Home、锁屏：继续出声，通知栏能暂停，回到 App 后状态一致。

第 4 周周五留下的"通知栏、锁屏控制"也在这里补验。设备测试只在模拟器上跑，它结束时会卸载 App、清空数据。

---

## 8. 实施顺序（对应 3 个提交）

| # | 做什么 | 提交 | 做完能验证什么 |
|---|---|---|---|
| 1 | domain 接口与 UseCase、按 ID 取单集、播放器、仓库替换（Step 1、3、4、5） | `feat(playback):Media3 播放仓库替换 Fake 实现` | `assembleDebug` 通过。播放器是空的，所以看不到迷你播放器，这是正常的 |
| 2 | 设置字段、外壳播放入口、三个页面接线（Step 2、6） | `feat(shell):播放入口接入外壳与通知权限` | 第 7 节的手动检查 |
| 3 | 测试（Step 7） | `test(playback):播放仓库、播放器与播放入口测试` | 单测 128、设备测试 107 |

提交 1、2 只保证 App 能编过：`NowPlaying` 和 `MainShellViewModel` 的构造参数变了，测试代码要到提交 3 才编得过。想让每个提交都是绿的，就把对应的测试修改并进各自的提交。

---

## 9. 风险

| 风险 | 应对 |
|---|---|
| 音频地址是 `http://`，Android 9 起默认禁止，没有声音也没有提示 | 今天不处理；第 6 周起在 `onPlayerError` 里给出提示，是否放开明文流量单独评估 |
| 首次连接服务失败时，失败的 `controllerFuture` 一直留着：之后每次播放都会抛异常，不会重连（已用测试复现） | [周五](week-05-playback-friday.md) Step 2 修复；想今天就写对，直接用那里的 `controller()` |
| 服务被系统回收 | `onDisconnected` 清空状态，下次操作重新连接 |
| 荣耀实体机后台限制更严，锁屏后可能停 | 验收以模拟器为准；实体机上先关掉该 App 的自动管理 |

---

## 10. 下一步（周二）

播放位置写进数据库，杀进程后恢复上次那一集，首页"继续收听"显示真实进度。见 [week-05-playback-tuesday-overview.md](week-05-playback-tuesday-overview.md)。
