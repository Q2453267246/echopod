# 第 3 周开发计划（2026-12-14 周一 → 12-18 周五）· 数据层 + RSS 导入 → M2 能订阅

> 所属排期：[development-schedule.md](../development-schedule.md) 第 3 周 · 路线图：[development-roadmap.md](../development-roadmap.md) 阶段 2 后半 + 阶段 3 导入部分
> 约束：[AGENTS.md](../../AGENTS.md)。`domain/` 不引入 Android 依赖；颜色只从 `EchoPodTheme.colors` 读取。
>
> 本文是**整体计划**。每天的步骤文档（带完整代码和验证结果）已写好：
> [周一](week-03-data-monday.md) · [周二](week-03-data-tuesday.md) · [周三](week-03-data-wednesday.md) · [周四](week-03-import-thursday.md) · [周五](week-03-import-friday.md)
>
> 2026-12-08 在临时 worktree 里按五份文档把本周代码完整试写了一遍（你的工作区没有改动），结果见 §0.1；§1–§3 已按试写结果修订，和每天的文档以文档为准。

---

## 0. 本周目标

| 目标 | 交付物 | 里程碑 |
|---|---|---|
| 数据层（阶段 2 后半） | Room 数据库、RSS 解析器、OkHttp、真实 `PodcastRepositoryImpl`、DataStore 设置；首页从 Fake 换成真实仓库 | 周三 |
| 导入（阶段 3 导入部分） | `PreviewFeedUseCase`、`SubscribeUseCase`、`ImportViewModel`、导入对话框 v1（RSS 分段）、Coil 封面 | **M2 能订阅**（周五 12/18） |

**M2 验收标准**（路线图）：粘贴 RSS → 预览 → 订阅 → 首页"我的订阅"出现该节目（真实数据，离线可见）。

**本周可演示**：首页空状态 → 导入 → 粘贴真实 RSS → 预览 → 订阅 → 立刻出现在首页"我的订阅"和"最新更新"；杀进程、断网后仍在。

**本周不做**：

| 不做 | 放到 |
|---|---|
| 小宇宙链接、OPML、批量导入（设计稿里的"批量导入：成功 3 · 重复 1 · 失败 1"提示条） | 第 7 周（阶段 9） |
| 手动 / 下拉刷新、"N 个节目有更新"接真实数据 | 第 4 周周一 |
| 节目详情页、点击订阅项跳转 | 第 4 周周二 |
| 章节表（`ChapterEntity`），解析器只记录 `podcast:chapters` 链接 | 第 6 周（阶段 6） |
| 设置页 UI（本周只建 `SettingsRepository`，不接页面） | 第 8–9 周（阶段 12） |

### 0.1 试写结果与相对原计划的调整

试写结果：`assembleDebug`、`lintDebug`（0 错误）通过；JVM 单测 **93** 个、设备测试 **66** 个（加上第 2 周遗留的 1 个应为 67）在 `Pixel_10_Pro_Fold`（API 37）模拟器上全部通过；之后周三补了 `DebugSeederTest` 3 个，设备测试应为 **70** 个；用一个公开的真实 RSS（355 集）走完了 M2 验收流程。

| # | 调整 | 原因 / 所在文档 |
|---|---|---|
| 1 | 版本定为 Room 2.8.5、DataStore 1.3.0、**OkHttp 5.3.2**、**Coil 3.3.0**、kxml2 2.3.0 | OkHttp 5.4 起要求 compileSdk 36（5.5 要求 37）；Coil 3.4 起把 Compose 带到 1.9、kotlin-stdlib 带到 2.3（周一 Step 1） |
| 2 | 实体**不加** `showNotesHtml`、`chaptersUrl` 列；`PodcastDao` 用 `getById` 而不是 `getByFeedUrl`；新增 `PlaybackProgressDao`；映射文件名 `PodcastLocalMappers.kt` | 只加用到的字段，阶段 6 用 AutoMigration 加列；id 由地址生成，按 id 查就够；种子数据和测试要写进度（周一设计决定 2、9） |
| 3 | 样本 feed 按真实托管平台的格式**手写、内容虚构**，另加 `not_a_feed.html`；作者回退到 `itunes:owner/itunes:name`，不用 `managingEditor` | 真实节目内容有版权；`managingEditor` 是邮箱格式（周二设计决定 1、5） |
| 4 | kxml 对截断的 XML 不报错，解析器自己在读到文档结尾时抛 `RssParseException` | 下载中断时不能把半份 feed 当成功（周二设计决定 6） |
| 5 | `DataResult` / `DataError` 放 `core/common/result`；`UiMessage` 推到**周四**，放 `core/common/message`，不带重试回调 | 周三还没有页面用它；不带回调 UiState 才能比较相等（周三设计决定 1、周四设计决定 7） |
| 6 | 仓库测试放 **androidTest**（内存 Room + 假数据源）；数据源测试放 JVM，用 OkHttp 拦截器返回构造好的响应 | 项目没有 Robolectric，Fake DAO 测不到事务和 `@Upsert`；拦截器足以覆盖错误映射，不需要 MockWebServer（周三设计决定 10） |
| 7 | Debug 种子命令为 `adb shell am broadcast -n com.echopod/.debug.DebugSeedReceiver` | 显式组件广播，不需要自定义 action（周三 Step 6） |
| 8 | `FeedUrl` 增加"其他协议"判断（`mailto:` 等），端口写法仍然合法 | 试写第一版把 `mailto:x@y.com` 当成了主机名（周四设计决定 2） |
| 9 | 首页**本周不接真实封面**，`PodcastCover.artworkUrl` 只在导入预览卡片里用；首页在第 4 周周二和节目详情一起接 | 控制周五范围；M2 不依赖首页封面 |
| 10 | 导入页拆成 `ImportLayout` / `ImportComponents` / `ImportScreen` / `ImportRoute` 四个文件；分段和"粘贴"的触控区 48dp；主按钮文字随阶段变化（预览 / 正在获取… / 订阅「x」/ 已在订阅中 / 正在订阅… / 重试） | 周五设计决定 5、6 |
| 11 | Compact 全屏对话框手动设置系统栏图标颜色；错误文案用中文引号；Medium 检查项文案缩短为"解析到 N 集" | 试写时发现的三个显示问题（周五 Step 8） |

---

## 1. 开工前

### 1.1 第 2 周遗留（必须在 12/14 前完成）

第 2 周周五（[week-02-home-friday.md](../week-02/week-02-home-friday.md)）还差：

1. Step 3.2：`EchoPodAppTest.layoutSwitch_keepsTabAndPlaybackState`，并把 `HomeAdaptiveTest.kt` 一起提交（提交 3）。
2. Step 4 模拟器折叠检查、Step 5 浅 / 深色对照，以及差异表第 8 条（空状态文字最后一行只剩一个字）的结论。
3. Step 6 M1 验收清单打勾，提交 4 `docs: mark M1 home milestone`。

**原因**：周三要把首页从 Fake 换成真实仓库。M1 不先在 Fake 数据下验收，之后首页出了问题就分不清是 UI 还是数据层造成的。

### 1.2 现状（2026-12-08 确认）

| 项 | 状态 | 对本周的影响 |
|---|---|---|
| domain 模型 | `Podcast`、`Episode`、`EpisodeWithPodcast`、`PlaybackProgress` 已有 | 周一实体按这些字段建，不额外加列（§0.1 第 2 条） |
| 仓库接口 | `PodcastRepository.observeSubscriptions()`；`EpisodeRepository.observeLatestEpisodes(limit)` / `observeRecentlyPlayed(limit)` | 周三加预览、订阅两个写方法；`FakePodcastRepository` 同步实现 |
| DI | `PodcastModule` 把两个接口都绑到 `FakePodcastRepository` | 周三只改这里 |
| KSP | 已接入（`ksp = "2.2.21-2.0.5"`，Hilt 在用） | Room 直接用 KSP，不用 kapt |
| UI 测试数据 | `EchoPodAppTest`、`HomeViewModelTest` 直接构造 `FakePodcastRepository` / `SampleLibrary`，不经过 Hilt | 换 DI 绑定不影响已有测试；`FakePodcastRepository` 本周**保留在 main**（预览和测试都在用） |
| 网络权限 | `AndroidManifest.xml` 没有 `INTERNET` | 周三加 |
| 导入入口 | `ImportPlaceholderDialog`，由 `MainShellUiState.isImportSheetVisible` 控制 | 周五替换，开关逻辑不变 |
| 测试资源 / debug 源集 | `app/src/test/resources`、`app/src/debug` 都不存在 | 周二、周三新建 |

### 1.3 本周统一的设计决定（每天的步骤文档里再细化）

| # | 决定 | 原因 |
|---|---|---|
| 1 | `Podcast.id` = 规范化后的 `feedUrl` 取哈希；`Episode.id` = `podcastId` + guid 取哈希（没有 guid 时用 enclosure URL） | 同一地址重复导入得到同一个 id，天然去重。不同节目的 guid 可能撞车，加上 `podcastId` 后不会冲突。`Episode` 的 KDoc 已经写了 guid 回退规则 |
| 2 | 数据库是唯一数据源（路线图 §3.5）：预览**不写库**，点"订阅"才在一个事务里写节目和单集 | 预览后取消，不留下脏数据；订阅后首页的 `Flow` 自动发射，首页代码不用动 |
| 3 | `episodeCount` 不存列，由 DAO 查询 `COUNT` 得到 | 避免和单集表不一致 |
| 4 | 没有 `enclosure` 的 item 直接跳过 | 不能播放的单集显示在列表里没有意义；预览卡片的"可导入单集数"就是跳过之后的数量 |
| 5 | RSS 解析用 `XmlPullParser`；JVM 单测加 `testImplementation` kxml2，**不引入 Robolectric** | 路线图 §3.3 已定；kxml2 只是测试依赖，体积和启动成本都比 Robolectric 小 |
| 6 | DAO 和仓库测试放 `androidTest`（Room in-memory）；远程数据源的错误映射放 JVM（OkHttp 拦截器） | 不为 Room JVM 测试引入新库；事务和 `@Upsert` 只有真实 SQLite 才测得准（试写后修订，§0.1 第 6 条） |
| 7 | 不开明文 HTTP（`usesCleartextTraffic` 保持默认关闭）；用户输入 `http://` 时先换成 `https://` 再试，失败给出可读错误 | 目前主流托管平台都支持 HTTPS；开明文需要网络安全配置，等真遇到只有 http 的节目再定 |
| 8 | 导入功能的包名用 `importing`（`presentation/feature/importing/`） | `import` 是 Kotlin 关键字 |
| 9 | 导入对话框 v1 默认选中"RSS 地址"分段；"小宇宙链接""OPML 文件"可见但不可选，显示"即将支持" | 设计稿默认选中小宇宙，但本周只做 RSS，默认选一个不能用的分段没有意义；分段本身先画出来，第 7 周不用改布局 |
| 10 | User-Agent 用通用客户端名 `EchoPod/<versionName> (Android)`，不带任何用户信息 | 路线图阶段 2 第 3 步 |

### 1.4 本周新增依赖

版本**以接入当天的最新稳定版为准**，周一上午先验证和 `compileSdk 35`、AGP 8.13.2、KSP `2.2.21-2.0.5` 能一起编过，再写进 `libs.versions.toml`。试写验证后的版本：Room 2.8.5、OkHttp 5.3.2、DataStore 1.3.0、kxml2 2.3.0、Coil 3.3.0（§0.1 第 1 条）。

| 依赖 | 范围 | 哪天 | 用途 |
|---|---|---|---|
| `androidx.room:room-runtime` / `room-ktx` / `room-compiler`（KSP）+ Room Gradle 插件 | main | 周一 | 数据库；Gradle 插件用来配置 `schemaDirectory` |
| `com.squareup.okhttp3:okhttp` | main | 周一验证，周三使用 | 下载 RSS |
| `androidx.datastore:datastore-preferences` | main | 周一验证，周三使用 | 设置 |
| `net.sf.kxml:kxml2` | testImplementation | 周二 | JVM 单测里提供 `XmlPullParser` 实现 |
| `io.coil-kt.coil3:coil-compose` / `coil-network-okhttp` | main | 周五 | 封面图，复用同一个 `OkHttpClient` |
| `kotlinx-coroutines-test` | androidTestImplementation | 周一 | DAO / 仓库设备测试里的 `runTest`（JVM 测试已有） |
| `androidx.room:room-testing` | — | 不加 | 只在需要迁移测试时加；本周 schema 版本是 1 |

不引入 Retrofit（只下载整段 XML，OkHttp 够用）、MockWebServer（用 OkHttp 拦截器测错误映射）和 Robolectric。

---

## 2. 每天的安排

### 周一 12/14 · Room 数据库 → `week-03-data-monday.md`

**上午（约 2 小时）：依赖兼容性验证**

1. 把 §1.4 的 Room、OkHttp、DataStore 加进 `libs.versions.toml` 和 `app/build.gradle.kts`，配置 `room { schemaDirectory("$projectDir/schemas") }`。
2. 写一个最小的实体和 DAO，跑 `assembleDebug`，确认 KSP 能生成代码。
3. 如果最新版要求更高的 `compileSdk`：改用能编过的最高版本，在当天文档里记下原因。**本周不升级 compileSdk**；要升就单独一个提交，放到缓冲时间。

**下午：实体、DAO、映射**

| 文件 | 包 | 内容 |
|---|---|---|
| `EchoPodDatabase.kt` | `data.local` | `@Database(version = 1, exportSchema = true)` |
| `PodcastEntity.kt` | `data.podcast.local` | 主键 `id`；`feedUrl` 唯一索引；`isSubscribed`、`hasNewEpisodes`、`lastUpdatedAt` |
| `EpisodeEntity.kt` | `data.podcast.local` | 主键 `id`；外键 `podcastId`（级联删除）；`(podcastId, publishedAt)` 索引 |
| `PlaybackProgressEntity.kt`、`PlaybackProgressDao.kt` | `data.playback.local` | 主键 `episodeId`；DAO 本周只有 `upsert`（测试和种子数据用），播放写入在第 4–5 周 |
| `PodcastDao.kt` | `data.podcast.local` | `observeSubscribed()`（带单集数）、`getById()`、`upsert()`、`setSubscribed()` |
| `EpisodeDao.kt` | `data.podcast.local` | `observeLatest(limit)`（只含已订阅节目，`LEFT JOIN` 进度）、`observeRecentlyPlayed(limit)`、`upsertAll()` |
| `PodcastLocalMappers.kt` | `data.podcast.local` | Entity ↔ domain 双向映射 |
| `DatabaseModule.kt` | `di` | 提供数据库单例和 DAO |
| `app/schemas/…/1.json` | — | 生成后提交进仓库 |

**测试**

- `androidTest`：`PodcastDaoTest` 3 个、`EpisodeDaoTest` 5 个（in-memory）。覆盖：最新更新只含已订阅节目、按时间倒序、截断到 `limit`；单集带出进度；重复 upsert 不丢进度；删除节目时级联删除单集。
- JVM：映射往返测试 2 个。

**提交**：`build: add room, okhttp and datastore` → `feat(data): room schema for podcasts, episodes and progress` → `test(data): dao and mapper tests`

**当天完成标准**：`assembleDebug`、`testDebugUnitTest` 通过，DAO 测试在模拟器上通过；此时首页仍用 Fake 数据。

---

### 周二 12/15 · RSS 解析器 → `week-03-data-tuesday.md`

| 文件 | 包 | 内容 |
|---|---|---|
| `RssFeed.kt` | `data.podcast.remote.rss` | 解析结果 DTO：`RssFeed`、`RssItem`、`RssParseException`（只在 data 层用） |
| `RssParser.kt` | 同上 | 输入 `InputStream`，输出 `RssFeed`；处理命名空间 `itunes:`、`content:`、`podcast:` |
| `RssDateParser.kt` | 同上 | RFC 822 及常见变体：没有星期、单数字日期、`+0800` / `GMT` / `CST`、缺秒 |
| `ItunesDurationParser.kt` | 同上 | `3600`、`59:12`、`1:02:03`、空值、带小数 |
| `HtmlText.kt` | 同上 | `htmlToPlainText`：简介去标签、解码常见实体 |
| `RssFeedMapper.kt` | `data.podcast.remote` | `RssFeed` → domain `Podcast` + `List<Episode>`，按 §1.3 决定 1 生成 id，按决定 4 跳过没有 enclosure 的 item |

**解析规则**

| 字段 | 优先级 / 回退 |
|---|---|
| 节目封面 | `itunes:image@href` → `image/url` |
| 节目简介 | `itunes:summary` → `description` |
| 作者 | `itunes:author` → `itunes:owner/itunes:name` → 空（不用 `managingEditor`，它是邮箱格式） |
| 分类 | 第一个 `itunes:category@text` |
| 单集 id | `guid` → `enclosure@url` |
| 单集简介 / Show Notes | 简介取 `itunes:summary` → `description` 去标签；Show Notes 取 `content:encoded` → `description` 原样保留 HTML |
| 期数 | `itunes:episode`，不是数字时为 `null` |
| 章节 | 只记录 `podcast:chapters@url` |

**测试资源**：`app/src/test/resources/rss/` 放 4 份按真实托管平台格式**手写**的样本（内容虚构，避免版权问题）和 1 份 `not_a_feed.html`，每份 3–5 个 item。包括：

1. 一个中文独立播客（中文字符、CDATA）；
2. 一个大平台托管的英文 feed（完整 `itunes:` 字段）；
3. 一个带 `podcast:chapters` 的 feed；
4. 一个边界样本：缺 guid、缺时长、有一条没有 enclosure、日期格式不标准。

**测试**：JVM 18 个（`RssParserTest` 8、`RssDateParserTest` 4、`ItunesDurationParserTest` 2、`HtmlTextTest` 1、`RssFeedMapperTest` 3）；另有 `RssParserAndroidTest` 2 个，用 App 实际的 `Xml.newPullParser()` 再跑一遍。

**提交**：`feat(data): rss parser with sample feeds`

**当天完成标准**：所有样本都能解析，没有一个格式问题会抛异常（解析失败的字段取默认值，只有"不是 RSS"才算整体失败）。

---

### 周三 12/16 · 网络 + 真实仓库 + 设置 + 首页换数据 → `week-03-data-wednesday.md`

**上午：网络与仓库**

| 文件 | 包 | 内容 |
|---|---|---|
| `DataResult.kt` | `core.common.result` | `DataResult<T>`（`Success` / `Failure`）和 `DataError`：`Network`、`Http(code)`、`NotAFeed`、`InvalidUrl`（`UiMessage` 推到周四） |
| `DispatchersModule.kt` | `di` | `@IoDispatcher` 注入 |
| `NetworkModule.kt` | `di` | `OkHttpClient` 单例：连接 15s / 读取 30s 超时、User-Agent、10MB 磁盘缓存、跟随重定向 |
| `FeedRemoteDataSource.kt` | `data.podcast.remote` | 接口 + OkHttp 实现：下载并调用 `RssParser`，在 IO 线程执行 |
| `FeedPreview.kt` | `domain.podcast.model` | 预览结果：`Podcast` + `List<Episode>` + 是否已订阅 |
| `PodcastRepository.kt` | `domain.podcast.repository` | 新增 `suspend fun fetchFeed(url): DataResult<FeedPreview>`、`suspend fun subscribe(preview)` |
| `PodcastRepositoryImpl.kt` | `data.podcast` | 同时实现 `PodcastRepository`、`EpisodeRepository`；`subscribe` 在一个事务里写节目和单集，标记已订阅 |
| `FakePodcastRepository.kt` | `data.podcast` | 补上两个新方法（预览从 `SampleLibrary` 里找） |
| `AndroidManifest.xml` | — | 加 `INTERNET` 权限 |

把写库逻辑写成 `upsertFeed(podcast, episodes)` 一个私有函数，第 4 周周一的 `RefreshSubscriptionsUseCase` 会复用它。

**下午：设置、换绑定、种子数据**

| 文件 | 包 | 内容 |
|---|---|---|
| `AppSettings.kt`、`SettingsRepository.kt` | `domain.settings` | 按路线图 §3.4 的字段和默认值；本周只建，不接 UI |
| `SettingsRepositoryImpl.kt` | `data.settings` | DataStore Preferences 实现 |
| `PodcastModule.kt` | `di` | **改绑定**：`FakePodcastRepository` → `PodcastRepositoryImpl` |
| `DebugSeeder.kt` + `DebugSeedReceiver.kt` + `src/debug/AndroidManifest.xml` + `src/debug/assets/seed/*.xml` | `debug` 源集 | 没网时开发用。写库逻辑在 `DebugSeeder`，接收器只负责 `goAsync()`。`adb shell am broadcast -n com.echopod/.debug.DebugSeedReceiver` 把周二的样本 feed 写进数据库。只在 debug 构建里存在，界面不加任何入口 |

**测试**：JVM 7 个、设备 8 个。

- `OkHttpFeedRemoteDataSourceTest`（JVM 5）：成功、HTTP 错误、网页、IO 异常、非法地址分别映射到对应结果。
- `SettingsRepositoryImplTest`（JVM 2）：用临时文件建 DataStore，测默认值和写入后读出。
- `PodcastRepositoryImplTest`（androidTest 5，内存 Room + 假数据源）：预览不写库；订阅后出现在订阅和最新更新；已订阅的地址再次预览时标记为已订阅；重复订阅保留进度；失败原样传出。
- `DebugSeederTest`（androidTest 3，真实 `assets/seed/` + 内存 Room）：每份样本都变成已订阅节目；"继续收听"是第一份样本的最新一集；执行两次结果不变。

**手动检查**：装 debug 包后首页显示空状态（导入引导），说明换绑定生效；发种子广播后首页出现样本节目，杀进程重开仍在。

**提交**：`feat(domain): feed preview, data result and settings contracts` → `feat(data): okhttp feed source and settings datastore` → `feat(data): offline-first podcast repository replaces fake` → `chore(debug): seed receiver with sample feeds`

**当天完成标准**：首页使用真实仓库，空状态和种子数据都正常；第 2 周的首页 UI 测试全部仍然通过。

---

### 周四 12/17 · 导入的 UseCase 与状态机 → `week-03-import-thursday.md`

**domain**

| 文件 | 内容 |
|---|---|
| `FeedUrl.kt`（`domain.podcast.model`） | 纯函数规范化：去空格、补 `https://`、`http` 改 `https`、`feed://` / `itpc://` 转 `https://`；不合法返回 `null` |
| `UpdateFrequency.kt`（同上） | 由最近若干期的发布间隔中位数得出：每天 / 每周 / 双周 / 每月 / 不定期，对应预览卡片的"更新频率" |
| `PreviewFeedUseCase.kt` | 规范化 → 地址不合法直接返回 `InvalidUrl`，否则调 `repository.fetchFeed` |
| `SubscribeUseCase.kt` | 调 `repository.subscribe`；已订阅时不重复写 |

**presentation（`presentation/feature/importing/`）**

| 文件 | 内容 |
|---|---|
| `UiMessage.kt`（`core.common.message`） | 文案资源 ID + 格式化参数；`DataError` → `UiMessage` 的映射在 `ImportUiStateMapper.kt` |
| `ImportUiState.kt` | `segment`、`input`、`phase`：`Idle` / `Loading` / `Preview(card, isSubscribing)` / `Error(UiMessage)` / `Subscribed`；`ImportPreviewCard` 是预览卡片需要的展示数据（封面、名称、主播 · 分类、可导入单集数、最近更新、更新频率、是否已订阅） |
| `ImportEvent.kt` | 输入变化、粘贴、提交预览、订阅、重试、关闭 |
| `ImportViewModel.kt` | 状态机；`SavedStateHandle` 存 `segment` 和 `input`，折叠 / 展开时 ViewModel 不重建，预览结果保留；进程被回收后恢复输入框内容，回到 `Idle` |

**状态机规则**

- 预览请求进行中又提交新地址：取消旧请求，只保留最后一次的结果。
- 已经显示预览后又修改输入：回到 `Idle`，订阅按钮不可用，避免订阅的节目和输入框里的地址对不上。
- 订阅成功：进入 `Subscribed`，对话框由外壳关闭（发 `ImportDismissed`）。
- 预览结果显示已订阅：订阅按钮显示"已在订阅中"，不可点。

**测试**：JVM 17 个。`FeedUrlTest` 2（表格式参数）、`UpdateFrequencyTest` 3、`ImportUseCasesTest` 3、`ImportViewModelTest` 9（覆盖各状态转换、取消、修改输入、已订阅、错误后重试、不可用分段、`SavedStateHandle` 恢复）。

**提交**：`feat(domain): feed url normalization, update frequency and import use cases` → `feat(import): import view model state machine`

**当天完成标准**：状态机全部用单测覆盖；还没有 UI。

---

### 周五 12/18 · 导入对话框 v1 + Coil → M2 验收 → `week-03-import-friday.md`

**对照设计稿**：Compact 看 [10-小宇宙导入-预览.png](../../EchoPod-设计稿/PNG/01-手机/10-小宇宙导入-预览.png)，Medium 看 [22-导入对话框-竖向.png](../../EchoPod-设计稿/PNG/02-折叠屏/22-导入对话框-竖向.png)，Expanded 看 [23-导入对话框-横向.png](../../EchoPod-设计稿/PNG/02-折叠屏/23-导入对话框-横向.png)，间距以 `FoldImport.dc.html`、`FoldImportLandscape.dc.html` 为准。

**上午：对话框**

| 文件 | 内容 |
|---|---|
| `ImportLayout.kt` | `NavigationLayout` → 全屏 / 560dp 对话框 / 640dp 宽对话框 |
| `ImportComponents.kt` | 分段控件、地址输入框、检查项、预览卡片（只有导入页用，先放 feature 包；第 7 周如果别处也要用，再挪进 designsystem） |
| `ImportScreen.kt` | 无状态：标题"导入播客" + 关闭；三段分段控件；输入框（链接图标 + "粘贴"按钮）；检查项（地址有效 / 拉取成功 / 解析到 N 集）；预览卡片（封面、名称、"主播 · 分类"、三格统计）；底部"订阅「xxx」" |
| `ImportRoute.kt` | `hiltViewModel()` + `collectAsStateWithLifecycle()`；按 `NavigationLayout` 选择 Compact 全屏 / Medium、Expanded 居中对话框 |
| `EchoPodApp.kt` | `ImportPlaceholderDialog` 换成 `ImportRoute`，删除占位文件 |

布局差异：

- Compact：全屏 `Dialog`（`usePlatformDefaultWidth = false`），订阅按钮贴底，处理键盘和系统栏的 insets。
- Medium / Expanded：居中对话框，检查项在左、预览卡片在右，按钮行是"取消" + "订阅"。

**下午：Coil + 测试 + 验收**

- Coil 3：在 `Application` 里提供 `ImageLoader`，复用 `NetworkModule` 的 `OkHttpClient`。`PodcastCover` 有 `artworkUrl` 时加载网络图，加载中和失败时显示现有的占位封面（改 designsystem，单独提交）。本周只有导入预览卡片传 `artworkUrl`，首页第 4 周周二再接。
- UI 测试约 6 个：`ImportScreenTest` 覆盖三种断点的布局、加载中 / 错误 / 预览三种状态、关闭和粘贴按钮的 48dp 触控区；`EchoPodAppTest.importButton_opensAndClosesDialog` 按新标题更新断言。

**M2 验收（在 `Pixel_10_Pro_Fold` 模拟器上，用真实 RSS）**

- [ ] 首页空状态 → 点"导入"→ 粘贴 RSS → 预览卡片信息正确 → 订阅 → 对话框关闭，"我的订阅"和"最新更新"立即出现该节目。
- [ ] `adb shell am force-stop com.echopod` 后重开，节目仍在；开飞行模式后重开，仍在。
- [ ] 无效地址、不是 RSS 的网页、404、断网时各给出一条可读的错误，并且都能重试。
- [ ] 同一地址再导入一次，显示"已在订阅中"。
- [ ] 输入地址或显示预览时折叠 / 展开 / 旋转：输入内容和预览都在，对话框形态跟着断点变。
- [ ] 三种断点 × 浅 / 深色对照 10 / 22 / 23 号设计稿，差异记进当天文档。
- [ ] 封面：预览卡片显示真实封面，断网时回退到占位封面（首页封面第 4 周接）。
- [ ] `assembleDebug`、`testDebugUnitTest`、`connectedDebugAndroidTest`、`lintDebug` 通过。

**提交**：`feat(designsystem): load podcast artwork with coil` → `feat(import): adaptive import dialog for rss feeds` → `feat(shell): open import dialog from shell, remove placeholder` → `docs: mark M2 subscribe milestone`

---

## 3. 整体视图

### 3.1 依赖关系

```text
周一 Room 实体 / DAO ─┐
                      ├─→ 周三 PodcastRepositoryImpl ─→ 换 DI 绑定（首页变真实数据）
周二 RSS 解析器 ──────┘            │
                                   └─→ 周四 PreviewFeed / Subscribe UseCase + ImportViewModel
                                                     │
                                                     └─→ 周五 导入对话框 + Coil → M2
```

周一和周二互不依赖：如果周一卡在依赖兼容性上，可以先做周二的解析器（它只依赖 kxml2 测试库）。

### 3.2 文件位置一览

```text
app/
├── schemas/                                       # 周一：Room schema JSON（提交进仓库）
└── src/
    ├── main/java/com/echopod/
    │   ├── core/common/result/                     # 周三：DataResult、DataError
    │   ├── core/common/message/                    # 周四：UiMessage
    │   ├── domain/
    │   │   ├── podcast/model/                      # 周三 FeedPreview；周四 FeedUrl、UpdateFrequency
    │   │   ├── podcast/usecase/                    # 周四：PreviewFeedUseCase、SubscribeUseCase
    │   │   └── settings/                           # 周三：AppSettings、SettingsRepository
    │   ├── data/
    │   │   ├── local/EchoPodDatabase.kt            # 周一
    │   │   ├── podcast/local/                      # 周一：实体、DAO、映射
    │   │   ├── podcast/remote/                     # 周二：rss/；周三：FeedRemoteDataSource
    │   │   ├── podcast/PodcastRepositoryImpl.kt    # 周三
    │   │   ├── playback/local/                     # 周一：PlaybackProgressEntity、PlaybackProgressDao
    │   │   └── settings/SettingsRepositoryImpl.kt  # 周三
    │   ├── di/                                     # 周一 DatabaseModule；周三 NetworkModule、DispatchersModule、改 PodcastModule
    │   └── presentation/feature/importing/         # 周四 ViewModel；周五 Screen / Route
    ├── debug/                                      # 周三：DebugSeeder、DebugSeedReceiver + 样本 feed
    ├── test/resources/rss/                         # 周二：手写的 feed 样本
    ├── test/java/com/echopod/…                     # 每天的 JVM 单测
    └── androidTest/java/com/echopod/…              # 周一 DAO；周二解析器；周三仓库、种子；周五 ImportScreenTest
```

### 3.3 测试数量预估

起点按第 2 周完成时计算：JVM 单测 49 个、UI 测试 46 个。下表是**试写实测**的数量（androidTest 累计按补上第 2 周遗留的 1 个计算；试写环境少这 1 个）。周三的 `DebugSeederTest` 3 个是试写之后补的，已计入下表，在你的工作区实测通过（周三累计 63，补上第 2 周那 1 个即 64）。

| 天 | JVM 单测新增 | androidTest 新增 | 累计（单测 / androidTest） |
|---|---:|---:|---|
| 周一 | 2 | 8 | 51 / 54 |
| 周二 | 18 | 2 | 69 / 56 |
| 周三 | 7 | 8 | 76 / 64 |
| 周四 | 17 | 0 | 93 / 64 |
| 周五 | 0 | 6 | 93 / 70 |

### 3.4 风险与应对

| 风险 | 概率 | 应对 |
|---|---|---|
| 最新 Room / Coil 要求更高的 `compileSdk` 或 AGP | 中 | 周一上午先验证；用能编过的最高版本，升级 compileSdk 单独提交放到缓冲时间（路线图 §5） |
| 真实 RSS 格式五花八门（编码、日期、时长、HTML） | 高 | 解析器逐字段容错，只有"不是 RSS"才整体失败；样本专门挑格式差异大的 |
| 大 feed（上千集）解析和写库慢 | 中 | `XmlPullParser` 流式解析；一个事务批量写入；预览只统计数量，不把全部单集渲染出来 |
| 换绑定后首页从有数据变成空状态，误以为出了问题 | 低 | 这是预期行为；用 Debug 种子数据或直接导入一个节目验证 |
| 模拟器网络不稳定，影响 M2 验收 | 低 | 验收前先用种子数据检查一遍；网络问题本身也正好检查错误提示 |
| 导入对话框三种断点的布局比预想复杂 | 中 | 周五上午只做 Compact 和 Medium，Expanded 先复用 Medium 的居中对话框（设计稿 22 和 23 的结构相同，只是宽度不同） |

### 3.5 落后时的取舍顺序（本周内）

按从上到下依次推迟，**不压缩测试，也不砍三种断点**（[development-schedule.md](../development-schedule.md) §5）：

1. Debug 种子数据：推迟到第 4 周（有网就能开发）。
2. `SettingsRepository`：推迟到第 4 周（本周没有任何地方用它）。
3. Coil 真实封面：首页的封面已按计划放到第 4 周周二；如果还落后，预览卡片的封面也一起推迟（M2 不依赖真实封面）。
4. `UpdateFrequency`：预览卡片先只显示"可导入单集数"和"最近更新"两格。

### 3.6 衔接第 4 周

- 周一 `RefreshSubscriptionsUseCase` 复用周三的 `fetchFeed` 和 `upsertFeed`；刷新时用 `hasNewEpisodes` 标记更新圆点。
- 周二节目详情需要的 `ObservePodcastUseCase` / `ObserveEpisodesUseCase(podcastId, filter)`，可以直接在周一的 DAO 上加查询。
- 周五 Media3 播放会开始写 `PlaybackProgressEntity`，本周建表时字段要一次定好（路线图 §3.4）。
