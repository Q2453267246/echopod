# EchoPod 第 5 周周一工作速查：真实播放

> 对应排期：[development-schedule.md](../development-schedule.md)（12/28 周一）  
> 详细来源：[week-05-plan.md](week-05-plan.md) · [week-05-playback-monday-overview.md](week-05-playback-monday-overview.md) · [week-05-playback-monday.md](week-05-playback-monday.md)

---

## 1. 今日目标与边界

- **一句话目标**：让 App 内所有播放入口**真正出声**——用连接 `PlaybackService` 的 `Media3PlaybackRepository` 替换 `FakePlaybackRepository`，打通通知权限请求与真实封面迷你播放器，实现切后台与锁屏持续播放。
- **今日边界**：
  - ✅ **做**：真实音频播放、暂停/切集、迷你播放器显示真实封面与实时进度、首次播放前请求通知权限、切后台/锁屏/通知栏控制。
  - ❌ **不做**：播放进度写库与冷启动恢复（周二）、全屏播放器（周三）、倍速与定时关闭（周四）、新 UI 页面。

---

## 2. 整体调用与数据流

```mermaid
flowchart TD
    UI["首页 / 节目详情 / 订阅页 · 回调 onPlayEpisode"]
    Shell["EchoPodApp 外壳 · 首次播放前请求通知权限"]
    VM["MainShellViewModel"]
    UC["PlayEpisodeUseCase · 同集暂停 / 换集续播或从头播"]
    Repo["Media3PlaybackRepository · 实现 PlaybackRepository，只做状态翻译"]
    Ctrl["MediaControllerPlayer · 实现 PlayerController（主线程 / 懒连接 / 每秒轮询）"]
    Svc["PlaybackService · MediaSessionService + ExoPlayer"]
    Ext["通知栏 / 锁屏 / 蓝牙耳机"]

    UI --> Shell --> VM --> UC --> Repo --> Ctrl --> Svc
    Ext <--> Svc
    Svc -. "状态 → NowPlaying → MiniPlayer" .-> UI
```

---

## 3. 分层工作清单（对应 Step 1 – Step 6）

### 3.1 Domain 层（纯 Kotlin，无 Android 依赖）

| 模块 | 改动内容 |
|---|---|
| `NowPlaying` | 改为保存 `episodeId`、当前位置、总时长；进度比例与剩余分钟改为计算属性 |
| `PlaybackRepository` | 新增 `play(item, startPositionMs)` |
| `EpisodeRepository` | 新增 `getEpisode(id)`（不限制是否仍订阅，便于后续从历史播放） |
| `PlayEpisodeUseCase` | 统一播放策略：正在播同一集 → `togglePlayPause()`；换集 → 查单集，没听过/已听完从 `0` 播，否则从存档位置续播 |
| `AppSettings` & `NotificationPermissionAskedUseCase` | 新增 `notificationPermissionAsked` 标记与读写 UseCase，确保通知权限只弹窗一次 |

### 3.2 Data 层（Media3 连接与仓库替换）

| 模块 | 改动内容 |
|---|---|
| `EpisodeDao` / `PodcastRepositoryImpl` | 新增 `EpisodeDao.getWithProgress` 及 `getEpisode` 实现（同步补齐 `FakePodcastRepository`） |
| `PlayerController` | 抽象 5 个核心成员：`state`、`setMedia`、`play`、`pause`、`seekTo`，隔开 Media3 便于 JVM 单测 |
| `PlayerMediaMapping` | 将标题、节目名、封面写入 `MediaMetadata`（供通知栏/锁屏读取），将节目 ID、RSS 时长写入 `extras` |
| `MediaControllerPlayer` | ① 所有操作切到 `Dispatchers.Main.immediate`；② 懒连接并复用同一个 `ListenableFuture`，断连后清空状态以便重连；③ 事件回调重算状态，播放中另起协程每秒轮询刷新位置 |
| `Media3PlaybackRepository` & `PlaybackModule` | 以播放器为唯一数据源映射 `nowPlaying`；在 `PlaybackModule` 中将绑定从 `FakePlaybackRepository` 切换为 `Media3PlaybackRepository` |

### 3.3 Presentation 层（外壳汇流与 UI 接线）

| 模块 | 改动内容 |
|---|---|
| `MainShellUiState` / `MainShellViewModel` | 接入 `PlayEpisode` 事件与通知权限询问状态读写 |
| `EchoPodApp` | 统一提供 `onPlayEpisode(episodeId)`：若未问过权限先触发 `rememberNotificationPermissionRequester`（不阻塞播放），再发播放事件 |
| `EchoPodNavHost` & 三个页面 Route | 首页（最新更新、继续收听）、节目详情、订阅页全部改为调用 `onPlayEpisode(episodeId)`；单集详情未做前点单集行直接播放（留 `TODO(第 6 周)`） |
| `MiniPlayer` | 封面从首字占位改为展示真实节目封面（尺寸排版不变） |

---

## 4. 关键实现注意点

1. **播放器是唯一数据源**：仓库不额外缓存“当前单集”，防止用户通过通知栏或蓝牙切歌/暂停后状态与 App 不一致。
2. **区分 `playWhenReady` 与 `isPlaying`**：按钮展示和播放/暂停切换看 `playWhenReady && !isEnded`（缓冲时立即显示暂停键，避免用户重复点击）；每秒刷新进度条看 `isPlaying`。
3. **容易遗漏的 4 个刷新点**：位置变化不触发回调需每秒轮询；`STATE_IDLE` 时 `play()` 前需先 `prepare()`；`seekTo` 后手动刷新状态（保证暂停态快进生效）；首次连上服务后立即读取一次状态。
4. **连接失败防卡死（提前避坑）**：首次连接服务若失败，需清除失败的 `controllerFuture` 才能支持后续重试（详细修复方案见 [week-05-playback-friday.md](week-05-playback-friday.md) Step 2）。

---

## 5. 测试与验证计划（Step 7 – Step 8）

### 5.1 自动化测试（JVM `121 → 128`，设备 `104 → 107`）

- **JVM 单测（+7）**：
  - `Media3PlaybackRepositoryTest`（4）：空播放器操作无副作用、状态翻译、播完再播从头开始、跳转边界裁剪
  - `PlaybackUseCasesTest`（+1）：续播/从头播/同集切换/单集不存在
  - `MainShellViewModelTest`（+2）：`PlayEpisode` 切集、通知权限询问状态读写
- **设备测试（+3）**：
  - `MediaControllerPlayerTest`（2）：连接真实服务播放并读取标题/时长、暂停态跳转立即反映
  - `PodcastRepositoryImplTest`（+1）：`getEpisode` 带进度与节目信息，不存在返回 `null`
  - 注意：涉及播放服务的设备测试结束时必须调用 `clearPlaybackService` 清理状态，避免测试间串扰。

### 5.2 手动验收（模拟器）

> 提示：Debug 种子数据的音频 URL 为假地址，无法出声。验收前先导入一个**真实的 HTTPS 播客**。

- [ ] 节目详情点击“播放最新一集”：首次弹出通知权限，正常出声，迷你播放器显示真实封面且进度线前进。
- [ ] 点击另一单集：正常切换播放，不再重复弹通知权限。
- [ ] 按 Home 切后台及锁屏：继续播放；通知栏媒体卡片可控制暂停/播放；返回 App 状态一致。
- [ ] 执行 `./gradlew :app:assembleDebug`、`./gradlew :app:testDebugUnitTest`（及模拟器上的 `:app:connectedDebugAndroidTest`）。

---

## 6. 建议提交顺序

| 顺序 | 提交信息 | 覆盖步骤 |
|---|---|---|
| 1 | `feat(playback):Media3 播放仓库替换 Fake 实现` | Step 1、3、4、5 |
| 2 | `feat(shell):播放入口接入外壳与通知权限` | Step 2、6 |
| 3 | `test(playback):播放仓库、播放器与播放入口测试` | Step 7 |

> 注：如果希望每次提交都能直接通过全部测试，可将对应测试修改并入前两次提交。
