# 第 5 周开发计划（2026-12-28 周一 → 12-31 周四）· 播放完成 → **M3 能听**

> 所属排期：[development-schedule.md](../development-schedule.md) 第 5 周 · 路线图：[development-roadmap.md](../development-roadmap.md) 阶段 4（真实播放）全部
> 约束：[AGENTS.md](../../AGENTS.md)。`domain/` 不引入 Android 依赖；颜色只从 `EchoPodTheme.colors` 读取、文字样式只从 `EchoPodTheme.typography` 读取；每个页面都是 `XxxRoute` + 无状态 `XxxScreen` + `ViewModel` + 不可变 `UiState`。
>
> 本文是**整体计划**，每天的步骤文档（带完整代码、文件位置一览和验证结果）：
> 周一 [week-05-playback-monday.md](week-05-playback-monday.md) · 周二 [week-05-playback-tuesday.md](week-05-playback-tuesday.md) · 周三 [week-05-playback-wednesday.md](week-05-playback-wednesday.md) · 周四 [week-05-playback-thursday.md](week-05-playback-thursday.md) · 周五（稳定日）[week-05-playback-friday.md](week-05-playback-friday.md)
>
> 只讲思路的版本（为什么这样拆、关键处的伪代码、手动验证），动手前先看：[周一](week-05-playback-monday-overview.md) · [周二](week-05-playback-tuesday-overview.md) · [周三](week-05-playback-wednesday-overview.md) · [周四](week-05-playback-thursday-overview.md) · [周五](week-05-playback-friday-overview.md)
>
> 第 5 周只有 4 个工作日（12/31 周四是 M3 检查点）；周五 01/01 是元旦，不算人日，周五文档只收尾前四天的已知问题，休息的话放到第 6 周周五的缓冲。日期按排期写；2026-12-17 写本文时第 4 周已经完成（`play_service` 分支），可以提前开工，每天的内容和顺序不变。
>
> **2026-12-17 试写**：四天的步骤文档都在临时 worktree 上按代码试写，每天结束时的代码单独编译、跑过测试，周四结束时四个 Gradle 检查全部通过，并在模拟器上用真实播客做了 M3 验收（结果和发现的问题见周四 Step 7）。和排期、路线图原文不一致的地方汇总在 [§4](#4-和排期路线图不一致的地方)。

---

## 0. 本周目标

| 目标 | 交付物 | 哪天 |
|---|---|---|
| 真实播放（阶段 4 第 2、4、5 项） | `Media3PlaybackRepository` 替换 Fake（只改 `PlaybackModule`）；`PlayerController` 抽象 + `MediaControllerPlayer`；`PlayEpisodeUseCase`；节目详情、首页、订阅页的播放入口汇到外壳，第一次播放前请求通知权限 | 周一 |
| 进度记忆（阶段 4 第 3 项） | `PlaybackProgressTracker`（10 秒 / 暂停 / 换集 / 播完写库，≥95% 记为听完）；冷启动恢复"继续收听"那一集（不自动播放）；首页显示正在播放 | 周二 |
| 全屏播放器（阶段 4 第 6 项、路线图 §3.2） | 外壳级覆盖层（300ms 上滑、`BackHandler` 收起）：封面、拖动进度、±15/30、上一集 / 下一集 | 周三 |
| 倍速、定时、大屏排版（阶段 4 第 6、7 项） | 倍速循环切换并记住；定时 15 / 30 / 60 分钟、本集结束；Medium 单栏放大、Expanded 左控制右页签 | 周四 |
| **M3 能听** | 锁屏 / 切后台持续播放；通知栏可控；折叠 / 展开 / 旋转不中断；杀进程后恢复进度；首页"继续收听"是真实进度 | 周四 |

**本周可演示**（排期原文）：锁屏 / 切后台 / 折叠展开时播放不中断；杀进程后恢复进度；首页"继续收听"显示真实进度。

**本周不做**：

| 不做 | 放到 |
|---|---|
| 单集详情（点单集行先直接播放，代码里留 `TODO(第 6 周)`） | 第 6 周（阶段 6） |
| 播放队列；上一集 / 下一集按队列；"接下来"条；"队列"页签内容 | 第 6 周（阶段 7） |
| 章节（"章节"页签先显示空状态） | 第 6 周（阶段 6） |
| 收藏、下载按钮 | 第 8 周（阶段 11、12） |
| 封面取色背景（播放器先用 `container` 令牌） | 阶段 15 |
| 半折叠桌面 / 书本模式播放器 | 阶段 13 |
| 快退 / 快进秒数读设置（设置里已有字段） | 第 8–9 周设置页 |

---

## 1. 开工前

### 1.1 第 4 周收尾

| # | 事项 | 状态（2026-12-17） |
|---|---|---|
| 1 | `play_service` 分支（Media3 依赖、`PlaybackService`、通知权限请求、服务测试、第 4 周文档）合入 `main` | ❌ 5 个提交还在分支上 |
| 2 | 第 4 周验收（[week-04-plan.md](../week-04/week-04-plan.md) §2 周五最后一小时）；更新 [development-schedule.md](../development-schedule.md) §7 第 4 周一行 | ❌ 进度表第 4 周一行还是空的 |
| 3 | 基线：JVM 单测 **121**、设备测试 **104**（按 `@Test` 数；[week-04-plan.md](../week-04/week-04-plan.md) §3 写的是 100，以仓库为准） | ✅ |

### 1.2 现状

| 项 | 状态 | 对本周的影响 |
|---|---|---|
| `PlaybackService` | `MediaSessionService` + ExoPlayer，能被 `MediaController` 连上；没有任何界面连它 | 周一 `MediaControllerPlayer` 连它 |
| `PlaybackModule` | 绑定 `FakePlaybackRepository`（`@Singleton`） | 周一改绑 `Media3PlaybackRepository`，Fake 留给测试 |
| `NowPlaying` | 只有标题、节目名、`progress`、`remainingMinutes`（Fake 编的） | 周一改成单集 ID、位置、时长，比例和剩余分钟改为计算属性 |
| `PlaybackRepository` | `nowPlaying`、`togglePlayPause`、`seekBy` | 周一 `play`，周二 `restore`，周三 `seekTo`，周四倍速、定时 |
| `playback_progress` 表 | 第 3 周就有，只有种子数据写 | 周二起播放时写 |
| `AppSettings` | 已有 `defaultSpeed`、`skipForwardSeconds`、`skipBackSeconds` | 周一加 `notificationPermissionAsked`；周四倍速记进 `defaultSpeed` |
| 播放入口 | 节目详情"播放最新一集"、单集播放键，首页"最新更新"播放键、"继续收听"播放键都是空操作 | 周一全部接到外壳 |
| 迷你播放器 | 点击是 `TODO(全屏播放器)` | 周三打开全屏播放器 |
| `rememberNotificationPermissionRequester` | 第 4 周写好、测好，没有调用 | 周一在外壳的播放入口调用 |

### 1.3 本周统一的设计决定（每天的步骤文档里再细化）

| # | 决定 | 原因 |
|---|---|---|
| 1 | **`PlayerController` 接口**隔开 Media3：仓库只依赖它，JVM 单测用内存假实现 | 路线图阶段 4"测试"的要求；`MediaController` 要主线程 Looper 和服务，JVM 测不了 |
| 2 | **播放器是唯一的数据源**：仓库不另存当前单集，`nowPlaying`、进度写库、定时都从播放器状态来 | 通知栏、蓝牙、Activity 重建后读到的都是服务里的真实内容 |
| 3 | **所有播放入口汇到外壳**：页面只交出 `onPlayEpisode(episodeId)`，外壳先请求通知权限，再交给 `MainShellViewModel` | 权限只在一个地方问；页面 ViewModel 不依赖播放 |
| 4 | **应用级协程作用域**（`@ApplicationScope`）：进度写库、定时关闭在这里跑 | 界面关掉、只剩通知栏在播时也要继续 |
| 5 | **全屏播放器是外壳级覆盖层**，打开状态存 `SavedStateHandle`；没有自己的 ViewModel，状态和事件都走外壳 | 路线图 §3.2；迷你播放器和全屏播放器是同一份播放状态 |
| 6 | **不画点了没反应的按钮**：收藏、下载、队列、"接下来"、"更多"都不画；页签例外（路线图要求先画空状态） | 和第 4 周筛选 Chip 的做法一致 |
| 7 | **播放器排版和导航一样只看窗口宽度**：`NavigationLayout` → `PlayerLayout` | AGENTS.md §4；折叠 / 展开时两者同时切换 |

### 1.4 本周新增依赖

**没有。** Media3 1.9.4 第 4 周已经引入；`ListenableFuture` 转协程自己写了一个 `await()`（十几行），不引入 `kotlinx-coroutines-guava`。

---

## 2. 每天的安排

### 周一 12/28 · 真实播放 → [week-05-playback-monday.md](week-05-playback-monday.md)

| 层 | 文件 | 内容 |
|---|---|---|
| domain | `NowPlaying`、`PlaybackRepository`、`EpisodeRepository`、`PlayEpisodeUseCase`、`NotificationPermissionAskedUseCase`、`AppSettings` | 新字段；`play`；`getEpisode`；同一集切换播放 / 暂停、换集从存档位置接着播；"问过通知权限" |
| data | `PlayerController`、`PlayerMediaMapping`、`MediaControllerPlayer`、`Media3PlaybackRepository`、`PlaybackModule`、`EpisodeDao.getWithProgress` 等 | 播放器抽象与实现；只改一处绑定 |
| presentation | `MainShellViewModel`、`EchoPodApp`、`EchoPodNavHost`、三个页面的 Route、`MiniPlayer` | 播放入口汇到外壳；迷你播放器显示真实封面 |

**测试**：JVM +7（仓库 4、UseCase +1、外壳 +2）；设备 +3（`MediaControllerPlayerTest` 2、`PodcastRepositoryImplTest` +1）。

**提交**：`feat(playback):Media3 播放仓库替换 Fake 实现` → `feat(shell):播放入口接入外壳与通知权限` → `test(playback):播放仓库、播放器与播放入口测试`

**当天完成标准**：节目详情点播放有声音，迷你播放器跟着走；切后台、锁屏继续播放。

---

### 周二 12/29 · 进度记忆 → [week-05-playback-tuesday.md](week-05-playback-tuesday.md)

| 层 | 文件 | 内容 |
|---|---|---|
| domain | `PlaybackProgress.COMPLETED_RATIO`、`PlaybackRepository.restore`、`EpisodeRepository.saveProgress`、`RestoreLastPlayedUseCase` | 95% 算听完；冷启动恢复"继续收听"那一集 |
| data | `PlaybackProgressTracker`、`Media3PlaybackRepository`、`PlayerController.loadIfEmpty`、`DispatchersModule` | 写库规则；在应用级作用域收集；只载入不缓冲 |
| presentation | `MainShellViewModel`（创建时恢复）、首页 4 个文件 | "最新更新"的"播放中"、"继续收听"卡片的按钮 |

**测试**：JVM +9（写库规则 4、仓库 +2、恢复 +1、外壳 +1、首页 +1）；设备不变（改构造参数）。

**提交**：`feat(playback):播放进度写库与冷启动恢复` → `feat(home):首页显示正在播放的单集` → `test(playback):进度写库、冷启动恢复与首页播放状态测试`

**当天完成标准**：杀进程重开，迷你播放器停在杀进程前 10 秒以内的位置，不自动播放；首页"继续收听"进度一致。

---

### 周三 12/30 · 全屏播放器 → [week-05-playback-wednesday.md](week-05-playback-wednesday.md)

**对照设计稿**：[08-全屏播放器.png](../../EchoPod-设计稿/PNG/01-手机/08-全屏播放器.png)、`Player.dc.html`。

| 层 | 文件 | 内容 |
|---|---|---|
| domain | `PlaybackRepository.seekTo`、`PlayingContext`、`ObservePlayingContextUseCase` | 拖动进度；正在播的单集详情和前后一期（同一节目按发布时间） |
| presentation | `feature/player/`（`PlayerEvent`、`PlayerControls`、`FullPlayer`）、外壳 3 个文件、`strings.xml` | 覆盖层、进度条、五个控制按钮 |

**测试**：JVM +3；设备 +4（`FullPlayerTest` 3、`EchoPodAppTest` +1）。

**提交**：`feat(playback):拖动进度与前后一期` → `feat(player):全屏播放器` → `test(player):全屏播放器测试`

**当天完成标准**：三种断点下点迷你播放器都能打开；系统返回收起；旋转 / 折叠后播放器还开着。

---

### 周四 12/31 · 倍速、定时、大屏排版 → [week-05-playback-thursday.md](week-05-playback-thursday.md) → **M3 验收**

**对照设计稿**：[10-播放器-竖向.png](../../EchoPod-设计稿/PNG/02-折叠屏/10-播放器-竖向.png)、[05-展开-横向播放器双栏.png](../../EchoPod-设计稿/PNG/02-折叠屏/05-展开-横向播放器双栏.png)。

| 层 | 文件 | 内容 |
|---|---|---|
| domain | `PlaybackSpeed`、`SleepTimer`、`SetPlaybackSpeedUseCase`、`SleepTimerUseCase` | 倍速循环、记进设置；定时选项和状态 |
| data | `PlayerController.setSpeed`、`Media3PlaybackRepository` | 设倍速；在应用级作用域计时 |
| presentation | `PlayerActions`、`PlayerInfoCard`、`FullPlayer`（三种排版）、外壳 3 个文件 | 倍速 / 定时按钮、页签卡片、`PlayerLayout` |

**测试**：JVM +7；设备 +3。

**提交**：`feat(playback):倍速与定时关闭` → `feat(player):倍速、定时按钮与大屏播放器排版` → `test(player):倍速、定时与大屏排版测试`

**当天完成标准**：M3 验收（周四文档 Step 7）全部通过；四个 Gradle 检查通过；更新 [development-schedule.md](../development-schedule.md) §7。

---

### 周五 01/01（元旦，可选）· M3 稳定日 → [week-05-playback-friday.md](week-05-playback-friday.md)

| 层 | 文件 | 内容 |
|---|---|---|
| data | `MediaControllerPlayer`、`Media3PlaybackRepository`、`PlaybackProgressTracker` | 连接失败不崩溃、能重连；短暂重播不丢"听完"（新的一集仍马上写库） |
| presentation | `EchoPodApp`、`FullPlayer`、首页 3 个文件 | 返回键先收起播放器；空白处不穿透；"最新更新"的播放按钮 |
| core | `EpisodePlayButton` | 显示暂停 |

**测试**：JVM +2；设备 +4。

**提交**：`fix(player):返回键先收起播放器、空白处不穿透` → `fix(playback):播放服务连接失败后可重连` → `fix(playback):短暂重播不覆盖已听完状态` → `fix(home):最新更新播放中的单集显示暂停`

**当天完成标准**：五个问题都有测试守着；M3 回归通过；四个 Gradle 检查通过。

---

## 3. 整体视图

### 3.1 依赖关系

```text
周一 播放器抽象 + 真实播放 + 播放入口
   │
   ├─→ 周二 进度写库（收集播放器状态）+ 冷启动恢复（loadIfEmpty）
   │        │
   │        └─→ 周四 倍速记忆（恢复时设倍速，restore 返回是否载入）
   │
   └─→ 周三 全屏播放器（seekTo、前后一期）
            │
            └─→ 周四 倍速 / 定时按钮、Medium / Expanded 排版
                     │
                     └─→ 周五 修复遗留问题 + M3 回归
```

四天严格按顺序：每天都改同一组文件（`PlaybackRepository`、`Media3PlaybackRepository`、外壳），不适合并行。

### 3.2 文件位置一览

```text
app/src/
├── main/java/com/echopod/
│   ├── domain/playback/
│   │   ├── model/          # 周一 NowPlaying；周二 PlaybackProgress；周三 PlayingContext；周四 PlaybackSpeed、SleepTimer
│   │   ├── repository/     # 每天都加方法
│   │   └── usecase/        # 周一 PlayEpisode；周二 RestoreLastPlayed；周三 ObservePlayingContext；周四 SetPlaybackSpeed、SleepTimer
│   ├── domain/settings/usecase/NotificationPermissionAskedUseCase.kt   # 周一
│   ├── data/playback/
│   │   ├── player/         # 周一 PlayerController、PlayerMediaMapping、MediaControllerPlayer
│   │   ├── Media3PlaybackRepository.kt    # 周一新建，之后每天改
│   │   └── PlaybackProgressTracker.kt     # 周二
│   ├── di/                 # 周一 PlaybackModule；周二 ApplicationScope
│   └── presentation/
│       ├── shell/          # 每天：播放入口、恢复、覆盖层、倍速 / 定时事件
│       ├── feature/home/   # 周一播放入口；周二"播放中"
│       └── feature/player/ # 周三、周四：全屏播放器（新包）
├── test/java/com/echopod/data/playback/   # 周一 FakePlayerController、仓库测试；周二写库规则测试
└── androidTest/java/com/echopod/
    ├── data/playback/player/              # 周一 MediaControllerPlayerTest
    ├── presentation/feature/player/       # 周三、周四 FullPlayerTest
    └── testing/                           # 周一 SilentWav、PlaybackServiceCleaner
```

### 3.3 测试数量

起点：JVM 单测 **121**、设备测试 **104**。下表是试写实测值。

| 天 | JVM 单测新增 | 设备测试新增 | 累计（单测 / 设备） |
|---|---:|---:|---|
| 周一 | 7 | 3 | 128 / 107 |
| 周二 | 9 | 0 | 137 / 107 |
| 周三 | 3 | 4 | 140 / 111 |
| 周四 | 7 | 3 | 147 / 114 |
| 周五 | 2 | 4 | 149 / 118 |

### 3.4 风险与应对

| 风险 | 概率 | 应对 |
|---|---|---|
| `MediaController` 线程、连接时序出错（只能在主线程用，连接是异步的） | 中 | 所有调用切到 `Dispatchers.Main.immediate`；连接用同一个 future，不会重复连；`MediaControllerPlayerTest` 连真实服务测 |
| 设备测试共用一个播放服务，测试之间互相影响 | 中（试写时出现了） | 每个用到服务的测试结束时 `clearPlaybackService`（周一设计决定 12） |
| 进度写库太频繁 / 太稀疏 | 低 | 10 秒一次加暂停、换集、播完时写；规则单独成类，JVM 测四种情况 |
| 荣耀实体机后台限制比模拟器严格 | 中 | 验收在模拟器上做；实体机的差异记进周四文档，第 6 周五缓冲处理 |
| M3 不稳定 | 中 | 排期 §5：第 6 周先补阶段 4，占用第 6 周五的缓冲 |
| 试写验收时出现过一次：已听完的单集被写回"位置 0、没听完"，之后没能复现 | 低（只见过一次） | 详情和建议见[周四](week-05-playback-thursday.md) Step 7 的问题 1；[周五](week-05-playback-friday.md)在写库前加保护并补单测 |

### 3.5 落后时的取舍顺序（本周内）

按从上到下依次推迟，**不压缩测试，也不砍三种断点**：

1. 定时关闭的"本集结束"（先只做 15 / 30 / 60 分钟）。
2. Medium / Expanded 页签卡片（先只有简介，不画页签）。
3. 首页"最新更新"的"播放中"状态。
4. 倍速记忆（先只改当前播放器，不写设置）。

### 3.6 衔接第 6 周

- **单集详情**：`HomeRoute`、`PodcastDetailRoute` 里 `EpisodeClicked` 的 `TODO(第 6 周)` 改为打开单集详情。
- **播放队列**：`PlayingContext` 的上一集 / 下一集改按队列，界面不用改；"队列"页签和 Compact 的"接下来"条接队列；"本集结束"定时在自动播下一集前停（周四已经按"换集就停"写好）。
- **章节**：Medium / Expanded 的"章节"页签填内容。

---

## 4. 和排期、路线图不一致的地方

| 出处 | 原文 | 实际 | 文档 |
|---|---|---|---|
| 路线图阶段 4 第 2 项 | 暴露 `positionFlow`（播放时按固定间隔更新） | 位置放在 `NowPlaying.positionMs` 里，播放中每秒更新；不单独开一个流 | [周一](week-05-playback-monday.md) 决定 3、8 |
| 路线图阶段 4 第 4 项 | `SetSpeedUseCase`、`ObservePlaybackPositionUseCase` | `SetPlaybackSpeedUseCase`（周四，同时写设置）；没有单独的位置 UseCase（同上） | [周四](week-05-playback-thursday.md) 决定 2 |
| 路线图阶段 4 第 6 项 | 收藏、下载、队列、简介入口、"接下来"条 | 不画（计划 §1.3 决定 6）；Medium / Expanded 的页签里有"简介" | 周三 决定 5、6；周四 决定 12 |
| 排期周一 | 节目详情 / 首页最新更新点击播放 | 另外接了首页"继续收听"播放键和订阅页里的节目详情；点单集行在第 6 周前也直接播放 | 周一 决定 10、13 |
| 设计稿 08 | 上一集 / 下一集指播放队列；顶部"来自 播放队列" | 按同一节目的发布时间；顶部显示节目名 | 周三 决定 5、7 |
| 设计稿 10 | Medium 控制按钮整屏居中 | 在倍速 / 定时右侧的剩余宽度里居中 | 周四 决定 10 |
| 第 4 周周五 决定 7 | "问过通知权限"由调用方记住 | 记在设置里（`AppSettings.notificationPermissionAsked`） | 周一 决定 11 |
