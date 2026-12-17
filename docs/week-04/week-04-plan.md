# 第 4 周开发计划（2026-12-21 周一 → 12-25 周五）· 刷新 + 节目详情 + 订阅页 + 播放开工

> 所属排期：[development-schedule.md](../development-schedule.md) 第 4 周 · 路线图：[development-roadmap.md](../development-roadmap.md) 阶段 5 剩余部分（刷新、订阅页）+ 阶段 3 节目详情 + 阶段 4 开头
> 约束：[AGENTS.md](../../AGENTS.md)。`domain/` 不引入 Android 依赖；颜色只从 `EchoPodTheme.colors` 读取；每个页面都是 `XxxRoute` + 无状态 `XxxScreen` + `XxxViewModel` + 不可变 `XxxUiState`。
>
> 本文是**整体计划**。每天开工时再写当天的步骤文档（带完整代码、文件位置一览和验证结果）：
> 周一 `week-04-refresh-monday.md` · 周二 `week-04-podcast-tuesday.md` · 周三 `week-04-subscriptions-wednesday.md` · 周四 `week-04-subscriptions-thursday.md` · 周五 `week-04-playback-friday.md`
>
> 日期按排期写。2026-12-10 写本文时实际进度已到第 3 周周五（提前约一周），第 3 周收尾（§1.1）完成后就可以提前开工，每天的内容和顺序不变。
>
> **2026-12-10 修订**：五天的步骤文档都已在临时分支上按代码试写、跑通全部检查。试写中和本文不一致的地方以步骤文档为准，汇总在 [§4 试写后的修订](#4-试写后的修订2026-12-10)；§1.4 的版本和 §3.3 的测试数量已改成实测值。

---

## 0. 本周目标

| 目标 | 交付物 | 哪天 |
|---|---|---|
| 手动刷新（阶段 5 第 3 项） | `RefreshSubscriptionsUseCase`（限制并发、单个失败不影响其他）；首页下拉刷新；"N 个节目有更新"、更新圆点、未听数、"刷新失败"接真实数据 | 周一 |
| 节目详情（阶段 3 第 4、5 项） | `PodcastRoute(podcastId)`：头部、简介展开、已订阅 / 播放最新一集、筛选、单集列表；首页点进来；首页 Expanded 右栏显示节目详情；首页封面接 Coil | 周二 |
| 订阅页 Compact / Medium（阶段 5 第 2 项） | 统计行、筛选 Chip、排序、刷新；Compact 网格，Medium 横排封面 + 内嵌节目详情 | 周三 |
| 订阅页 Expanded | `ListDetailPaneScaffold`（订阅列表 → 节目详情），折叠 / 展开保留选中节目与筛选；三种断点 UI 测试 | 周四 |
| 播放开工（阶段 4 第 1 项） | Media3 依赖、`PlaybackService`（`MediaSessionService` + ExoPlayer）、前台服务类型、通知权限 | 周五 |

**本周可演示**（排期原文）：首页 → 节目详情；订阅页三种断点（含双栏）；下拉刷新拉到新单集。

**本周不做**：

| 不做 | 放到 |
|---|---|
| 点击单集、"播放最新一集"真正开始播放（本周只暴露事件） | 第 5 周周一（`Media3PlaybackRepository`） |
| 节目详情的"已下载"筛选、单集下载按钮 | 第 8 周（阶段 11） |
| "已收藏"筛选（Expanded 设计稿里有） | 第 8 周周四（阶段 12） |
| 节目内搜索单集（详情页右上的搜索图标）、订阅页搜索图标（Medium 设计稿） | 第 7 周（阶段 8 搜索）之后再评估 |
| 自定义分组（订阅页的"通勤""睡前""+"） | v1.1（排期 §6） |
| 后台定时刷新、ETag 增量、新单集通知 | 第 7 周周五（阶段 10） |
| 单集详情页（点击单集进入） | 第 6 周（阶段 6） |

---

## 1. 开工前

### 1.1 第 3 周收尾（必须在开工前完成）

| # | 事项 | 状态（2026-12-10） |
|---|---|---|
| 1 | `ImportScreenTest`（6 个）、`EchoPodAppTest` 改用导入对话框断言 | ✅ 已写，模拟器上全部通过（设备测试 69/69） |
| 2 | 第 2 周遗留：`EchoPodAppTest.layoutSwitch_keepsTabAndPlaybackState`（[week-02-home-friday.md](../week-02/week-02-home-friday.md) Step 3.2） | ❌ 未写；补上后设备测试应为 **70** |
| 3 | 周三 Step 8.2 种子数据人工检查；荣耀实体机关掉"应用启动管理"后重试种子广播 | ❌ |
| 4 | M2 人工验收（[week-03-plan.md](../week-03/week-03-plan.md) 周五 8 项，周五文档 Step 8.2 的 9 步） | ❌ |
| 5 | 提交第 3 周文档、截图和进度表 | ❌ |

**原因**：周一要改 `PodcastRepositoryImpl` 的写库逻辑、周四要改外壳的迷你播放器规则。导入流程先人工验收一遍，之后出了问题才分得清是不是本周改坏的。

### 1.2 现状（2026-12-10 确认）

| 项 | 状态 | 对本周的影响 |
|---|---|---|
| Room | `EchoPodDatabase` 版本 **1**，表 `podcasts` / `episodes` / `playback_progress`；`exportSchema = true` | 周一加列，升到版本 2（AutoMigration） |
| `PodcastRepositoryImpl.upsertFeed` | 一个事务里 `upsert` 节目 + 单集；注释写明"第 4 周刷新订阅时复用" | 周一刷新复用；**`upsert` 会整行覆盖 `hasNewEpisodes`，刷新前要先合并旧值**（§1.3 决定 2） |
| `PodcastDao` | `observeSubscribed()`（带单集数）、`getById`、`upsert`、`setSubscribed` | 周一加未听数和刷新失败；周二加 `observeById`、`markViewed` |
| `EpisodeDao` | `observeLatest(limit)`、`observeRecentlyPlayed(limit)`、`upsertAll` | 周二加 `observeByPodcast(podcastId)` |
| `Podcast` 模型 | 已有 `hasNewEpisodes`（KDoc：进入节目详情后清除） | 加 `unplayedCount`、`isRefreshFailed` 两个字段（路线图 §3.4：只加字段） |
| 首页 | `HomeEvent.PodcastClicked` 等事件在 `HomeRoute` 里是空操作；Expanded 右栏只显示"最新更新" | 周二接到节目详情 |
| `PodcastCover` | 已支持 `artworkUrl`；`PodcastGridItem` **还没有** `artworkUrl` 参数 | 周二给 `PodcastGridItem` 加参数，首页传入 |
| 导航 | NavHost 只有四个一级路由；底部栏一直显示 | 周二加 `PodcastRoute(podcastId)`，二级页隐藏底部栏（路线图 §3.2） |
| 订阅页 | `SubscriptionsScreen` 仍是 `TopLevelPlaceholder`（列表"订阅 · 第 n 项"） | 周三替换；`EchoPodAppTest` 里两个依赖占位列表的测试要一起改 |
| 外壳迷你播放器 | Expanded 下只在首页右栏底部显示；`expanded_miniPlayerOnlyInHomePane` 断言订阅页**没有**迷你播放器 | 周四订阅页有了详情栏，迷你播放器停靠在它底部，这个测试要改 |
| 依赖 | `material3-adaptive:adaptive` 1.1.0（只有 `currentWindowAdaptiveInfo`）；没有 `adaptive-layout` / `adaptive-navigation`、Media3、`room-testing` | 周一、周四、周五分别引入（§1.4） |
| 播放 | `FakePlaybackRepository` 由 `PlaybackModule` 绑定 | 本周**不换**，第 5 周周一只改这一处绑定 |

### 1.3 本周统一的设计决定（每天的步骤文档里再细化）

| # | 决定 | 原因 |
|---|---|---|
| 1 | **"未听"的定义**：发布时间晚于该节目 `lastViewedAt`、并且没有听完的单集。订阅时 `lastViewedAt` = 订阅时刻；打开节目详情时更新为当前时间，同时清除 `hasNewEpisodes` | 如果把所有没听过的单集都算"未听"，一个 355 集的节目订阅后就显示 355，没有意义。设计稿的"3 集未听"指的是新出的几集 |
| 2 | **刷新合并规则**：已存在的单集只更新元数据，不动进度；本次新出现的单集 id 数 > 0 时把 `hasNewEpisodes` 置为 true（旧值为 true 时保持 true）；feed 里消失的单集**不删除**；`isSubscribed`、`lastViewedAt` 保持原值 | 有人在听的单集被节目方下架时，进度和列表都不应该突然消失；`upsert` 整行覆盖会把旧的圆点状态和订阅时刻冲掉 |
| 3 | **刷新失败**：单个节目失败时只把它的 `lastRefreshFailed` 置为 true，缓存照常显示（订阅页"刷新失败 · 显示缓存"，路线图 §3.5）；下次成功时清掉。`RefreshSubscriptionsUseCase` 返回汇总 `RefreshSummary(updated, failed)` | 离线优先：失败不清缓存；汇总给 ViewModel 决定要不要显示提示 |
| 4 | **并发**：最多同时拉取 **4** 个 feed（`Semaphore(4)`），每个失败都被捕获，不取消其他请求；没有订阅时直接返回 | 订阅几十个节目时不会同时开几十个连接；一个节目超时不拖垮整次刷新 |
| 5 | **数据库升级**：版本 1 → 2，用 `@AutoMigration` 加 `lastViewedAt`（默认 0）、`lastRefreshFailed`（默认 0）两列；引入 `room-testing` 写一个迁移测试 | 第 3 周已经有人装了版本 1，不能用 `fallbackToDestructiveMigration` 清数据；第 3 周计划里写了"需要迁移测试时再加 room-testing" |
| 6 | **节目详情的 ViewModel**：`PodcastDetailViewModel` 用 Hilt 辅助注入（`@HiltViewModel(assistedFactory = …)`，参数是 `podcastId`），四个地方共用：NavHost 的 `PodcastRoute`、首页 Expanded 右栏、订阅页 Medium 内嵌卡片、订阅页 Expanded 详情栏。界面拆成无状态的 `PodcastDetailContent`，单独页面和栏内嵌入只是外层不同 | 栏里没有路由参数，不能从 `SavedStateHandle` 读 id；辅助注入一套代码覆盖所有入口。Hilt 2.57 / hilt-navigation-compose 1.2.0 已支持 |
| 7 | **二级页隐藏底部栏**：`EchoPodAppState` 增加 `isTopLevelDestination`；不在一级页时 Compact 不显示底部导航栏，Rail（Medium / Expanded）保留 | 路线图 §3.2；设计稿 06-节目详情 没有底部栏 |
| 8 | **订阅页的三种形态**：Compact 三列网格，点击后在订阅页内切到单栏详情（见第 9 条）；Medium 按设计稿 [04-订阅-竖向](../../EchoPod-设计稿/PNG/02-折叠屏/04-订阅-竖向.png) 做"顶部横排封面 + 下方内嵌所选节目详情"，**不是网格**；Expanded 用 `ListDetailPaneScaffold`。选中的节目和筛选条件放在 `SubscriptionsViewModel` 的 `SavedStateHandle` 里，三种形态共用 | 排期写的"Compact / Medium：网格"和设计稿不一致，以设计稿为准。选中状态放 ViewModel，折叠 / 展开时三种形态都能读到 |
| 9 | **折叠回 Compact 时**：Expanded 下有选中节目，折叠到 Compact 后显示该节目的详情（单栏），返回回到网格；在 Compact 下点网格项也走同一个选中状态，由订阅页自己切到详情，不另开 NavHost 路由；显示详情时通过 `onDetailVisibleChange` 告诉外壳隐藏底部栏 | 路线图阶段 5 验收："Expanded 双栏折叠后详情变为单栏当前页"。如果 Compact 走 NavHost 路由，折叠时就要在两套返回栈之间同步选中状态。首页的点击仍走 NavHost `PodcastRoute`（首页没有双栏选中状态要保留） |
| 10 | **筛选**：节目详情只做"全部 / 未播放"两个 Chip（已下载、已收藏所依赖的功能还没做，不画空 Chip）；订阅页做"全部 / 有更新 N / 各分类"，分类取已订阅节目的 `category` 去重，按节目数排序 | 不显示点了没结果的 Chip；分类来自 RSS `itunes:category`（路线图阶段 5 第 4 项） |
| 11 | **排序**：订阅页右上排序按钮弹出菜单"最近更新 / 名称"，存在 `SavedStateHandle`；节目详情右上的排序（`ic_filter_lines`）本周不做 | 设计稿两处都有，订阅页更常用；节目详情的排序放到 §3.5 取舍清单最后 |
| 12 | **下拉刷新**：用 Material 3 的 `PullToRefreshBox`，指示器颜色从令牌传入；首页、订阅页 Compact / Medium 支持下拉，订阅页另有刷新按钮。首页不加常驻提示条（设计稿没有）；**全部**失败（通常是断网）时用 `InlineBanner` 显示一次"网络不可用，显示的是缓存内容"，下次刷新或离开首页时消失 | 设计稿首页没有错误位置；部分失败已经在订阅页逐个节目显示了 |
| 13 | **取消订阅**：节目详情点"已订阅"弹确认对话框 → `UnsubscribeUseCase` 只把 `isSubscribed` 置为 false，单集和进度保留；从订阅页进入的详情在取消后返回列表 | 路线图阶段 3 第 1 项有 `UnsubscribeUseCase`；不删数据，重新订阅时进度还在 |
| 14 | **播放服务本周只建好、不接入界面**：`PlaybackService` 能被 `MediaController` 连上并播放；`FakePlaybackRepository` 继续给迷你播放器提供数据 | 排期第 5 周周一才换 `PlaybackModule`；周五只验证服务本身，风险最高的部分提前暴露 |

### 1.4 本周新增依赖

版本**以接入当天的最新稳定版为准**，先确认和 `compileSdk 35`、AGP 8.13.2、Kotlin 2.2.21 能一起编过再写进 `libs.versions.toml`；要求更高 `compileSdk` 时改用能编过的最高版本，在当天文档里记下原因（和第 3 周 OkHttp、Coil 的做法一样）。

| 依赖 | 范围 | 哪天 | 用途 |
|---|---|---|---|
| `androidx.room:room-testing` | androidTestImplementation | 周一 | `MigrationTestHelper` 验证 1 → 2 |
| `androidx.compose.material3.adaptive:adaptive-layout` / `adaptive-navigation` | main | 周四（周三下午先验证） | `ListDetailPaneScaffold`、`rememberListDetailPaneScaffoldNavigator`；和已有的 `adaptive` 同一版本号 |
| `androidx.media3:media3-exoplayer` / `media3-session` | main | 周五 | 播放器与 `MediaSessionService` |

不引入 Paging（单集列表用 `LazyColumn` 足够，355 集实测再说）、不引入 Accompanist、不引入 MockK（继续手写 Fake）。

**试写确定的版本：**

| 依赖 | 版本 | 为什么不是最新 |
|---|---|---|
| `room-testing` | 2.8.5（跟 `room`） | — |
| `adaptive` / `adaptive-layout` / `adaptive-navigation` | **1.1.0**（三个同版本，`adaptive` 原来就是 1.1.0） | 1.3.0 要求 `compileSdk 37` + AGP 9.1；1.2.0 能编过，但会把 Compose `ui` / `foundation` 从 1.8.2 顶到 1.9.0（和 BOM 2025.05.01 不一致） |
| `media3-exoplayer` / `media3-session` | **1.9.4** | 1.11.1、1.10.1 要求 `compileSdk 36`；1.9.4 不顶高任何已有依赖 |

`compileSdk` 升到 36 / 37 要单独评估（AGP 版本、OkHttp 5.4、Media3、adaptive 一起升），不在本周做。

---

## 2. 每天的安排

### 周一 12/21 · 手动刷新 → `week-04-refresh-monday.md`

**上午：数据层**

| 文件 | 包 | 内容 |
|---|---|---|
| `PodcastEntity.kt` | `data.podcast.local` | 加 `lastViewedAt: Long`、`lastRefreshFailed: Boolean`（`@ColumnInfo(defaultValue = "0")`） |
| `EchoPodDatabase.kt` | `data.local` | `version = 2`，`autoMigrations = [AutoMigration(from = 1, to = 2)]` |
| `app/schemas/…/2.json` | — | 生成后提交 |
| `PodcastDao.kt` | `data.podcast.local` | `observeSubscribed()` 多查一列 `unplayedCount`（按 §1.3 决定 1）；加 `getSubscribed()`（刷新用的一次性列表）、`setRefreshFailed(id, failed)` |
| `EpisodeDao.kt` | 同上 | 加 `getIds(podcastId)`（判断哪些是新单集） |
| `Podcast.kt` | `domain.podcast.model` | 加 `unplayedCount: Int = 0`、`isRefreshFailed: Boolean = false` |
| `RefreshSummary.kt` | `domain.podcast.model` | `updatedPodcastCount`、`newEpisodeCount`、`failedPodcastCount`、`allFailed` |
| `PodcastRepository.kt` | `domain.podcast.repository` | 加 `suspend fun subscribedFeeds(): List<Podcast>`、`suspend fun refresh(podcast: Podcast): DataResult<Int>`（返回新单集数） |
| `PodcastRepositoryImpl.kt` | `data.podcast` | `refresh`：`fetch` → 按 §1.3 决定 2 合并 → `upsertFeed`；失败时 `setRefreshFailed(true)`。`subscribe` 写入 `lastViewedAt = now` |
| `FakePodcastRepository.kt` | `data.podcast` | 实现两个新方法（返回固定结果，可配置某个节目失败） |

**下午：UseCase + 首页**

| 文件 | 包 | 内容 |
|---|---|---|
| `RefreshSubscriptionsUseCase.kt` | `domain.podcast.usecase` | `Semaphore(4)` + `coroutineScope { map { async } }`，每个节目单独捕获失败，汇总成 `RefreshSummary` |
| `HomeUiState.kt` / `HomeViewModel.kt` | `presentation.feature.home` | 加 `isRefreshing`、`refreshMessage: UiMessage?`；事件 `Refresh`、`RefreshMessageShown`；`updatedPodcastCount` 已经来自 `hasNewEpisodes`，不用改 |
| `HomeScreen.kt` / `HomeTwoPane.kt` | 同上 | 外层包 `PullToRefreshBox`（Expanded 包在左栏） |
| `strings.xml` | — | `refresh_all_failed` 等 |
| `debug/DebugSeeder.kt` | `com.echopod.debug`（debug 源集） | 新增 `trim-latest` 动作：删掉每个已订阅节目最新的一集，再下拉刷新就能看到"新单集"，没有真实更新也能演示 |

**测试**

- JVM：`RefreshSubscriptionsUseCaseTest` 4（全部成功、一个失败其余照常、同时进行的请求不超过 4、没有订阅时不发请求）；`HomeViewModelTest` +3（刷新中状态、全部失败出提示、提示显示后清除）。
- androidTest：`PodcastRepositoryImplTest` +4（新单集置圆点并计入未听、已有进度和订阅状态不变、失败保留缓存并标记、feed 里消失的单集不删除）；`MigrationTest` 1（版本 1 的数据升到 2 后还在，新列是默认值）；`HomeScreenTest` +1（下拉触发 `Refresh` 事件）。

**提交**：`feat(data):订阅刷新与数据库版本 2` → `feat(domain):添加刷新订阅 UseCase` → `feat(home):首页下拉刷新` → `test(refresh):添加刷新、迁移和首页下拉测试` → `chore(debug):种子数据支持删除最新一集`

**当天完成标准**：用种子数据 + `trim-latest` 在模拟器上下拉刷新，首页"N 个节目有更新"和更新圆点出现；断网下拉显示"网络不可用"提示，数据还在。

---

### 周二 12/22 · 节目详情 → `week-04-podcast-tuesday.md`

**对照设计稿**：[06-节目详情.png](../../EchoPod-设计稿/PNG/01-手机/06-节目详情.png)、[15-节目详情-深色.png](../../EchoPod-设计稿/PNG/01-手机/15-节目详情-深色.png)，间距以 `PodcastDetail.dc.html`、`PodcastDetailDark.dc.html` 为准。

**domain / data**

| 文件 | 包 | 内容 |
|---|---|---|
| `EpisodeFilter.kt` | `domain.podcast.model` | `All`、`Unplayed`（没有进度或未听完） |
| `ObservePodcastUseCase.kt` | `domain.podcast.usecase` | 按 id 观察节目（含未听数），不存在时发 `null` |
| `ObserveEpisodesUseCase.kt` | 同上 | `(podcastId, filter)` → 带进度的单集，按发布时间倒序 |
| `MarkPodcastViewedUseCase.kt` | 同上 | `lastViewedAt = now`，清 `hasNewEpisodes` |
| `UnsubscribeUseCase.kt` | 同上 | `setSubscribed(false)` |
| `PodcastDao` / `EpisodeDao` / 两个仓库 | `data.podcast…` | `observeById`、`markViewed`；`observeByPodcast(podcastId)`（`LEFT JOIN` 进度）；Fake 同步实现 |

**presentation（`presentation/feature/podcast/`）**

| 文件 | 内容 |
|---|---|
| `PodcastDetailUiState.kt` / `PodcastDetailEvent.kt` | 头部（标题、作者、"分类 · N 集 · 更新频率"、简介、是否展开）、`filter`、单集列表（复用首页的 `EpisodeListItemState` 映射规则：新单集圆点、正在听显示"剩余 N 分"和进度条、听完显示"已播放"）、`isSubscribed`、取消订阅确认框是否显示 |
| `PodcastDetailViewModel.kt` | 辅助注入 `podcastId`（§1.3 决定 6）；进入时调用 `MarkPodcastViewedUseCase`；`filter`、简介展开存 `SavedStateHandle`；更新频率用已有的 `UpdateFrequency.from` |
| `PodcastDetailContent.kt` | 无状态内容：头部 → 简介（2 行 + "展开"）→ "已订阅" / "播放最新一集"两个按钮 → 筛选 Chip → 单集列表。参数 `showBackButton`、`compactHeader`（栏内嵌入时用横排小头部，对应 Expanded 设计稿） |
| `PodcastRoute.kt` | NavHost 目的地：返回按钮、分享按钮（系统分享面板，分享 RSS 地址）、`PodcastDetailContent`；节目不存在（被取消订阅后从深链进入）时显示空状态并允许返回 |
| `navigation/TopLevelDestination.kt` | 加 `@Serializable data class PodcastRoute(val podcastId: String)`（放在一级路由旁边） |
| `navigation/EchoPodNavHost.kt` / `EchoPodAppState.kt` | 注册目的地，300ms 页面切换动画；`navigateToPodcast(id)`；`isTopLevelDestination`（§1.3 决定 7） |
| `shell/EchoPodAppShell.kt` | 不在一级页时 Compact 隐藏底部导航栏 |

**首页接入**

- `HomeRoute`：`PodcastClicked` → Compact / Medium 走 `navigateToPodcast`；Expanded 改为设置 `HomeViewModel` 里的 `selectedPodcastId`（存 `SavedStateHandle`），右栏换成 `PodcastDetailContent`，右栏左上角的关闭按钮回到"最新更新"。
- `PodcastGridItem`（`core.designsystem.component`）加 `artworkUrl` 参数并传给 `PodcastCover`；`HomeSubscription` 加 `artworkUrl`。designsystem 的改动单独提交。

**测试**

- JVM：四个 UseCase 各 1；`PodcastDetailViewModelTest` 6（初始状态与已查看标记、筛选、简介展开、取消订阅确认流程、节目不存在、`SavedStateHandle` 恢复筛选）；`HomeViewModelTest` +1（Expanded 选中节目）。
- androidTest：DAO +3（按节目查单集带进度、未播放筛选、`markViewed` 清圆点和未听数）；`PodcastDetailScreenTest` 4（头部与单集、筛选切换事件、简介展开、48dp 触控区）；`EchoPodAppTest` +1（首页点订阅 → 节目详情，底部栏隐藏 → 返回后底部栏恢复、首页滚动位置还在）。

**提交**：`feat(domain):节目详情 UseCase` → `feat(designsystem):订阅网格项支持封面图` → `feat(podcast):节目详情页` → `feat(home):首页进入节目详情` → `test(podcast):节目详情测试`

**当天完成标准**：首页（三种断点）都能进入节目详情并返回；进入后该节目的更新圆点消失；真实封面在首页和详情页都能显示，断网时回退到首字占位。

---

### 周三 12/23 · 订阅页 Compact / Medium → `week-04-subscriptions-wednesday.md`

**对照设计稿**：Compact [04-订阅.png](../../EchoPod-设计稿/PNG/01-手机/04-订阅.png)；Medium [04-订阅-竖向.png](../../EchoPod-设计稿/PNG/02-折叠屏/04-订阅-竖向.png)、[26-订阅-深色-竖向.png](../../EchoPod-设计稿/PNG/02-折叠屏/26-订阅-深色-竖向.png)；间距以 `Subscriptions.dc.html`、`FoldListDetailPortrait.dc.html` 为准。

**上午：状态与 ViewModel**

| 文件 | 包 | 内容 |
|---|---|---|
| `SubscriptionsUiState.kt` / `SubscriptionsEvent.kt` | `presentation.feature.subscriptions` | 统计（节目数、未听总数）、筛选 Chip 列表（全部 / 有更新 N / 分类）、当前筛选、排序、节目列表（标题、封面、副标题：相对时间 / "N 集未听 · 时间" / "刷新失败 · 显示缓存"、未听数、是否有更新）、`selectedPodcastId`、`isRefreshing` |
| `SubscriptionsUiStateMapper.kt` | 同上 | 纯函数：`List<Podcast>` + 筛选 + 排序 → UiState，JVM 可测 |
| `SubscriptionsViewModel.kt` | 同上 | 复用 `ObserveSubscriptionsUseCase`、`RefreshSubscriptionsUseCase`；筛选、排序、选中节目存 `SavedStateHandle`；所选节目被取消订阅或筛选掉时自动改选第一个（Medium / Expanded）或清空（Compact） |

**下午：界面**

| 文件 | 内容 |
|---|---|
| `SubscriptionsRoute.kt` | `hiltViewModel()`；按 `NavigationLayout` 选形态；把"正在显示详情"报告给外壳（§1.3 决定 9） |
| `SubscriptionsScreen.kt` | 替换占位。页头"订阅" + "N 个节目 · N 集未听" + 排序菜单 + 刷新按钮；`FilterChipRow`；`PullToRefreshBox` |
| `SubscriptionsCompact.kt` | 三列 `LazyVerticalGrid`（`PodcastGridItem`，副标题"刷新失败 · 显示缓存"用 `warning` 令牌色）；选中后单栏显示 `PodcastDetailContent`，`BackHandler` 回到网格 |
| `SubscriptionsMedium.kt` | 顶部横排封面（选中项描边 + 加粗标题，更新圆点在左上）；下方卡片内嵌 `PodcastDetailContent(compactHeader = true)`；卡片随页面整体滚动 |
| `navigation/EchoPodNavHost.kt` | `SubscriptionsRoute` 替换 `SubscriptionsScreen` 占位 |
| `strings.xml` | 统计、排序、"刷新失败 · 显示缓存"、空状态（没有订阅时复用首页的导入引导文案） |

同时把 `EchoPodAppTest` 中依赖"订阅 · 第 n 项"占位列表的两个测试（`switchTabs_keepsScrollPosition`、`stateRestoration_keepsTabAndScroll`）改到仍是占位的"我的"页，或改用订阅网格的真实节目名。

**测试**

- JVM：`SubscriptionsUiStateMapperTest` 4（统计、分类 Chip 去重排序、"有更新"筛选、两种排序）；`SubscriptionsViewModelTest` 4（选中与恢复、被取消订阅后改选、刷新、筛选后选中项不在列表里）。
- androidTest：`SubscriptionsScreenTest` 5（Compact：网格与统计、"刷新失败"副标题、点击后显示详情且返回回到网格；Medium：横排选中项与下方详情一致、48dp 触控区）。

**下午结束前**：在临时分支上加 `adaptive-layout` / `adaptive-navigation`，写一个最小的 `ListDetailPaneScaffold` 编译验证（同第 3 周周一上午的做法），确认版本后再进入周四。

**提交**：`feat(subscriptions):订阅页状态与 ViewModel` → `feat(subscriptions):订阅页 Compact 与 Medium` → `test(subscriptions):订阅页测试`

**当天完成标准**：订阅页 Compact、Medium 和设计稿一致（浅 / 深色）；下拉或点刷新能更新；`EchoPodAppTest` 全部通过。

---

### 周四 12/24 · 订阅页 Expanded 双栏 + 三断点测试 → `week-04-subscriptions-thursday.md`

**对照设计稿**：[03-展开-横向订阅双栏（Expanded）.png](../../EchoPod-设计稿/PNG/02-折叠屏/03-展开-横向订阅双栏（Expanded）.png)、[05-订阅-横向.png](../../EchoPod-设计稿/PNG/02-折叠屏/05-订阅-横向.png)、[27-订阅-深色-横向.png](../../EchoPod-设计稿/PNG/02-折叠屏/27-订阅-深色-横向.png)；间距以 `FoldListDetail.dc.html`、`FoldListDetailDark.dc.html` 为准。

| 文件 | 包 | 内容 |
|---|---|---|
| `libs.versions.toml` / `app/build.gradle.kts` | — | `adaptive-layout`、`adaptive-navigation`（周三验证过的版本） |
| `PodcastListItem.kt` | `core.designsystem.component` | 订阅列表行：封面 56dp、标题、副标题"N 集未听 · 时间"，选中态用 `brandContainer` 背景。代码以 [week-01-designsystem-friday.md](../week-01/week-01-designsystem-friday.md) 附录 A 为基础，**关键词高亮参数先不加**（第 7 周搜索结果再加） |
| `SubscriptionsExpanded.kt` | `presentation.feature.subscriptions` | `ListDetailPaneScaffold`：`directive` 用 `calculatePaneScaffoldDirective(currentWindowAdaptiveInfo())`（自动避开书本模式铰链）；左栏页头 + Chip + `PodcastListItem` 列表；右栏 `PodcastDetailContent(compactHeader = true)` + 底部 Pane 样式迷你播放器；没有选中时默认选第一个 |
| `EchoPodNavHost.kt` / `EchoPodApp.kt` | `presentation.navigation` / `.shell` | `paneMiniPlayer` 也传给订阅页（和首页同一个插槽） |
| `SubscriptionsRoute.kt` | `presentation.feature.subscriptions` | 选中状态仍以 ViewModel 为准；scaffold 的 navigator 只负责"当前显示哪一栏"，由选中状态驱动 |

**折叠 / 展开连续性**（本周重点，AGENTS.md §4）

| 变化 | 预期 |
|---|---|
| Expanded 选中第 3 个节目、筛选"科技" → 折叠到 Compact | 显示第 3 个节目的详情（单栏），底部栏隐藏；返回后是"科技"筛选下的网格 |
| Compact 在网格滚到底 → 展开到 Expanded | 左栏列表位置对应，右栏显示默认（第一个）或之前选中的节目 |
| Medium 选中某节目 → 旋转到 Expanded | 同一个节目在右栏，筛选不变 |
| 任意状态下 Activity 重建（深色切换） | 选中、筛选、排序、滚动位置都在 |

**测试**

- androidTest：`SubscriptionsAdaptiveTest` 5（Expanded 双栏都显示、点左栏切换右栏、`StateRestorationTester` 保留选中和筛选、Expanded → Compact 显示选中详情、Compact → Medium 选中项一致）；`EchoPodAppTest.expanded_miniPlayerOnlyInHomePane` 改为"首页和订阅页的详情栏底部都有 Pane 样式迷你播放器"；`PodcastListItemTest` 1（选中态语义 + 48dp）。

**下午：浅 / 深色对照**

三种断点 × 浅 / 深色截图对照 04 / 26 / 27 号和 03 / 05 号设计稿，差异记进当天文档（截图放 `docs/assets/week-04-subscriptions-thursday-*.png`）。

**提交**：`build:引入 material3 adaptive 布局库` → `feat(designsystem):PodcastListItem` → `feat(subscriptions):订阅页 Expanded 双栏` → `test(subscriptions):三断点与折叠连续性测试`

**当天完成标准**：上表四种变化在 `Pixel_10_Pro_Fold` 模拟器上逐一验证通过；书本模式下双栏分隔线对齐铰链。

---

### 周五 12/25 · 播放服务开工 → `week-04-playback-friday.md`

**上午：依赖与服务**

| 文件 | 包 | 内容 |
|---|---|---|
| `libs.versions.toml` / `app/build.gradle.kts` | — | `media3-exoplayer`、`media3-session`；先确认与 `compileSdk 35` 兼容（新版 Media3 可能要求更高 compileSdk，§3.4） |
| `PlaybackService.kt` | `data.playback.service` | `MediaSessionService`：`onCreate` 建 `ExoPlayer`（`AudioAttributes` 用 `USAGE_MEDIA` + `AUDIO_CONTENT_TYPE_SPEECH`，`handleAudioFocus = true`，`setHandleAudioBecomingNoisy(true)` 拔耳机暂停）和 `MediaSession`；`onTaskRemoved` 不在播放时停止服务；`onDestroy` 释放 |
| `AndroidManifest.xml` | — | `<service android:foregroundServiceType="mediaPlayback" android:exported="true">` + `MediaSessionService` intent-filter；权限 `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK`、`POST_NOTIFICATIONS` |
| `NotificationPermission.kt` | `presentation.shell` | `rememberNotificationPermissionRequester()`：Android 13+ 第一次播放前请求，拒绝后不再追问（播放照常，只是没有通知栏控制）；本周只写好，第 5 周周一在第一次播放时调用 |

**下午：验证**

- androidTest：`PlaybackServiceTest` 2（`MediaController` 能连上服务；设置一段**测试里现场生成的 WAV 文件**（几秒静音，写到 cache 目录，不往仓库放音频）后 `play()`，`isPlaying` 变为 true、暂停后变为 false）。
- 手动：服务要由 `MediaController` 连接才会开始播放，界面本周还没有入口，所以在 `PlaybackServiceTest` 运行时观察通知栏出现媒体通知，锁屏后用通知栏按钮暂停。
- 记录：Android 14+ 前台服务类型的限制、模拟器 API 37 上的行为，写进当天文档，给第 5 周用。

**提交**：`build:引入 Media3` → `feat(playback):添加 MediaSessionService 播放服务` → `test(playback):播放服务连接与播放测试`

**当天完成标准**：服务测试在模拟器上通过；App 其他功能不受影响（迷你播放器仍是 Fake 数据）；`assembleDebug`、`testDebugUnitTest`、`connectedDebugAndroidTest`、`lintDebug` 全部通过。

**周五最后一小时：第 4 周验收**

- [ ] 首页（三种断点）→ 节目详情 → 返回，首页滚动位置和 Tab 不变。
- [ ] 用种子数据 `trim-latest` 后下拉刷新：首页"N 个节目有更新"、更新圆点、订阅页"有更新 N"和未听数都出现；进入节目详情后该节目的圆点和未听数清零。
- [ ] 断网刷新：首页出现"网络不可用"提示，订阅页对应节目显示"刷新失败 · 显示缓存"，所有缓存仍可浏览。
- [ ] 订阅页三种断点和浅 / 深色对照设计稿，差异已记录。
- [ ] §2 周四的四种折叠 / 展开变化全部通过。
- [ ] 取消订阅后节目从首页、订阅页消失；重新导入同一地址，旧进度还在。
- [ ] 四个 Gradle 检查全部通过；更新 [development-schedule.md](../development-schedule.md) §7 进度表。

---

## 3. 整体视图

### 3.1 依赖关系

```text
周一 刷新（数据库 v2：lastViewedAt、lastRefreshFailed）
   │
   ├─→ 周二 节目详情（未听数、进入后清圆点）──┐
   │                                          ├─→ 周三 订阅页 Compact / Medium（内嵌节目详情）
   └─→ 周三 订阅页的"刷新失败""N 集未听" ─────┘            │
                                                           └─→ 周四 订阅页 Expanded（ListDetailPaneScaffold）

周五 播放服务 —— 和前四天互不依赖
```

周五和其他几天没有依赖：如果周二到周四的某一天超时，可以先做周五的播放服务（风险最高，越早暴露问题越好），再回头补订阅页。

### 3.2 文件位置一览

```text
app/
├── schemas/…/2.json                                   # 周一：数据库版本 2
└── src/
    ├── main/java/com/echopod/
    │   ├── core/designsystem/component/                # 周二 PodcastGridItem 加 artworkUrl；周四 PodcastListItem
    │   ├── domain/podcast/
    │   │   ├── model/                                  # 周一 RefreshSummary、Podcast 加字段；周二 EpisodeFilter
    │   │   ├── repository/                             # 周一 refresh / subscribedFeeds；周二 observeById 等
    │   │   └── usecase/                                # 周一 RefreshSubscriptions；周二 ObservePodcast / ObserveEpisodes / MarkPodcastViewed / Unsubscribe
    │   ├── data/
    │   │   ├── local/EchoPodDatabase.kt                # 周一：version 2 + AutoMigration
    │   │   ├── podcast/local/                          # 周一、周二：新列与查询
    │   │   ├── podcast/PodcastRepositoryImpl.kt        # 周一 refresh；周二详情查询
    │   │   └── playback/service/PlaybackService.kt     # 周五
    │   └── presentation/
    │       ├── navigation/                             # 周二 PodcastRoute、二级页隐藏底部栏
    │       ├── shell/                                  # 周二底部栏规则；周四 paneMiniPlayer 给订阅页；周五 NotificationPermission
    │       ├── feature/home/                           # 周一下拉刷新；周二进入节目详情、Expanded 右栏
    │       ├── feature/podcast/                        # 周二：节目详情（新包）
    │       └── feature/subscriptions/                  # 周三、周四：订阅页
    ├── debug/java/com/echopod/debug/                   # 周一：trim-latest
    ├── test/java/com/echopod/…                         # 每天的 JVM 单测
    └── androidTest/java/com/echopod/…                  # 周一迁移 / 仓库；周二详情；周三、周四订阅页；周五播放服务
```

节目详情单独一个包 `feature/podcast/`：它被首页、订阅页和 NavHost 三处使用，不属于其中任何一个。

### 3.3 测试数量预估

起点：JVM 单测 **93**、androidTest **69**（§1.1 第 2 项的 1 个还没补，补上后下表 androidTest 每行 +1）。下表是试写实测值，括号里是原来的预估。

| 天 | JVM 单测新增 | androidTest 新增 | 累计（单测 / androidTest） |
|---|---:|---:|---|
| 周一 | 7（7） | 8（6） | 100 / 77 |
| 周二 | 11（11） | 9（8） | 111 / 86 |
| 周三 | 8（8） | 6（5） | 119 / 92 |
| 周四 | 1（0） | 6（6） | 120 / 98 |
| 周五 | 1（0） | 2（2） | 121 / 100 |

### 3.4 风险与应对

| 风险 | 概率 | 应对 |
|---|---|---|
| 新版 Media3 / adaptive 库要求 `compileSdk 36` | 中 | 当天上午先验证，用能编过的最高版本；升级 compileSdk 单独提交，放到第 6 周周五缓冲（排期 §5） |
| `ListDetailPaneScaffold` 的 navigator 和 ViewModel 里的选中状态打架（两份"当前选中"） | 中 | 只认 ViewModel：navigator 只决定显示哪一栏，由选中状态驱动；周三下午先写最小原型验证 |
| 辅助注入的 ViewModel 在栏内切换节目时没有换实例（同一个 key） | 中 | `hiltViewModel(key = podcastId)`；测试覆盖"切换选中后右栏内容跟着变" |
| 大 feed 刷新慢，几十个订阅一次刷新超过十几秒 | 中 | 并发 4；首页下拉指示器在第一批结果写库后就可以看到变化；ETag 增量在第 7 周做 |
| 二级页隐藏底部栏影响第 2 周的外壳测试（滚动位置、Tab 保留） | 低 | 周二把 `EchoPodAppTest` 全部跑一遍再提交 |
| Android 14+ 前台服务类型、通知权限在模拟器和实体机（荣耀）上表现不一致 | 中 | 周五在模拟器上验收；实体机的差异记进文档，第 5 周周一处理 |

### 3.5 落后时的取舍顺序（本周内）

按从上到下依次推迟，**不压缩测试，也不砍三种断点**（[development-schedule.md](../development-schedule.md) §5）：

1. 订阅页排序菜单：先固定按"最近更新"排序。
2. 节目详情分享按钮。
3. 首页 Expanded 右栏显示节目详情：先保持"最新更新"，点击订阅改走 NavHost 全屏详情（Rail 仍在）。
4. 周五播放服务整体推迟到第 5 周周一上午（第 5 周只有 4 天，代价是第 5 周更紧，所以排在最后）。

### 3.6 衔接第 5 周

- 周一 `Media3PlaybackRepository` 只改 `PlaybackModule` 的绑定；节目详情的 `PlayLatestClicked`、单集行点击、首页最新更新点击从空操作改为调用 `PlayEpisodeUseCase`，第一次播放前调用周五的通知权限请求。
- 周二进度持久化写的是周一已有的 `playback_progress` 表；听完一集后节目详情的"未播放"筛选和订阅页未听数会自动更新（它们都是 `Flow`）。
- `NowPlaying` 需要的 `artworkUrl` 已经在 `Podcast` 里，迷你播放器接真数据时直接用 `PodcastCover(artworkUrl = …)`。

---

## 4. 试写后的修订（2026-12-10）

五天的步骤文档都在临时分支上按代码试写过，四个 Gradle 检查全部通过（最终 JVM 单测 121、androidTest 100，模拟器 `Pixel_10_Pro_Fold` API 37）。下面是和 §1–§3 不一致的地方，**以步骤文档为准**；原因在各文档的"设计决定"表里。

| 天 | 原计划 | 实际 | 文档 |
|---|---|---|---|
| 周一 | 仓库加 `subscribedFeeds()`、DAO 加 `getSubscribed()` | 用 `observeSubscriptions().first()` 取订阅列表，不加接口方法；`refresh(podcastId: String)` | [周一](week-04-refresh-monday.md) 决定 9 |
| 周一 | 事件 `RefreshMessageShown`；提示"下次刷新或离开首页时消失" | 不加这个事件；提示在**下次刷新开始时**清除 | 周一 决定 11 |
| 周一 | — | 新增：`EchoPodPullToRefreshBox`（designsystem，令牌色）；debug 源集的 `SeedFeedInterceptor`，种子节目刷新不走网络 | 周一 决定 12、14 |
| 周二 | `ObserveEpisodesUseCase(podcastId, filter)` | 不带筛选参数，筛选在映射里做（更新频率和"播放最新一集"要全量） | [周二](week-04-podcast-tuesday.md) 决定 3 |
| 周二 | `MarkPodcastViewedUseCase` 只清圆点 | 同时返回"新单集 id"，ViewModel 存起来，本次浏览期间圆点照常显示 | 周二 决定 1、2 |
| 周二 | 页面函数 `PodcastRoute` | `PodcastDetailRoute`（避开 navigation 里的路由类同名）；栏内宿主 `PodcastDetailPane`；外观 `PodcastDetailStyle.Page / Pane` 代替 `compactHeader` | 周二 决定 6、7 |
| 周二 | 当前 Tab 由返回栈判断 | 取 `previousBackStackEntry`（`currentBackStack` 是受限 API）；第 6 周出现两层二级页时改嵌套导航图 | 周二 决定 12 |
| 周三 | 选中节目被筛掉 / 取消订阅时改写成第一个或清空 | `SavedStateHandle` 里的原值不改，只在映射里过滤；拆成 `selectedPodcastId` 和 `paneSelectedPodcastId` 两个字段 | [周三](week-04-subscriptions-wednesday.md) 决定 1、2 |
| 周三 | `SubscriptionsEvent.kt` 单独文件；Medium 支持下拉刷新、卡片随页面整体滚动 | 事件和状态同一个文件；Medium 不做下拉刷新（用右上刷新按钮），卡片内部滚动，Chip 保留 | 周三 设计决定表 |
| 周三 | 空状态复用首页文案 | `HomeEmptyState` 挪到 `feature/common/NoSubscriptionsState.kt` | 周三 决定 13 |
| 周四 | 进入节目详情就标记已查看 | 改由宿主调用 `markViewed()`：Medium / Expanded 默认显示的第一个节目**不算**查看，点选后才算（修周三试写发现的问题） | [周四](week-04-subscriptions-thursday.md) |
| 周四 | `PodcastListItem` 以 week-01 附录 A 为基础，封面 56 | 按 FoldListDetail.dc.html 重写，封面 48，`Role.Tab` | 周四 决定 9 |
| 周四 | `directive` 直接用 `calculatePaneScaffoldDirective(...)` | 强制两栏：`.copy(maxHorizontalPartitions = 2, horizontalPartitionSpacerSize = 0.dp)`；navigator 只用来算 `scaffoldValue`，不调用 `navigateTo` | 周四 决定 5 |
| 周四 | "Compact 网格滚到底 → 展开后左栏列表位置对应" | 三种形态各自保留滚动位置，不互相换算；验收改为"不跳回顶部、选中项可见" | 周四 决定 6 |
| 周五 | `rememberNotificationPermissionRequester()` 自己记住"问过没有" | `rememberNotificationPermissionRequester(alreadyAsked, onAsked)`，由调用方记录（第 5 周存进设置，`MainShellViewModel` 读写）；判断规则抽成纯函数并加 1 个 JVM 测试 | [周五](week-04-playback-friday.md) 决定 7 |
| 周五 | 手动观察通知栏媒体通知、锁屏暂停 | 今天做不了（测试播放不到 1 秒、本周不请求通知权限），挪到第 5 周周一接入界面后 | 周五 6.3 |

**第 4 周验收（§2 周五最后一小时）的试写结果**见 [周五 Step 7](week-04-playback-friday.md#step-7第-4-周验收)：第 1、2、4、5、7 项通过；第 3 项"订阅页刷新失败"只有 UI 测试覆盖（种子节目断网也能刷新成功），第 6 项"重新导入后进度还在"由代码保证、未在模拟器上手动走一遍，合入后用真实 RSS 补测。
