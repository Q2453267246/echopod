# EchoPod 编码步骤：第 4 周周一 · 刷新 —— 数据库版本 2、`RefreshSubscriptionsUseCase` 与首页下拉刷新

> 架构：Clean Architecture + MVVM ｜ 本日改 data / domain / 首页，**不新建页面**
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 4 周周一 · 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 5 第 3 项（手动刷新）· 整体计划 [week-04-plan.md](week-04-plan.md)
>
> 前置文档：[week-03-data-wednesday.md](../week-03/week-03-data-wednesday.md)（`PodcastRepositoryImpl.upsertFeed`、`DebugSeeder`）、[week-03-import-friday.md](../week-03/week-03-import-friday.md)
>
> **验证情况**：2026-12-10 在临时 worktree（基于提交 `cb528cc`）里按本文代码完整试写了一遍，你的工作区没有改动。
> - `assembleDebug` 通过；`app/schemas/…/2.json` 已生成，两个新列带默认值 `0`。
> - `testDebugUnitTest` 共 **100** 个通过（第 3 周 93 + 本文 7）。
> - `connectedDebugAndroidTest` 在 `Pixel_10_Pro_Fold`（API 37）模拟器上 **77** 个通过（第 3 周 69 + 本文 8；第 2 周遗留的 1 个补上后为 78）。
> - 模拟器上：写入种子 → `trim-latest` → 下拉刷新，页头出现"3 个节目有更新"、三个订阅都有更新圆点、被删的最新一集回来了（截图见 Step 8）。
> - 试写时 `pullDown_sendsRefresh` 第一版直接断言失败：`onRefresh` 在指示器松手后的动画协程里调用，要先 `waitForIdle()`（Step 7.3）。

---

## 0. 现状与目标

**已完成：** 订阅时 `PodcastRepositoryImpl.upsertFeed` 在一个事务里写节目和单集（第 3 周周三）；首页"N 个节目有更新"读的是 `Podcast.hasNewEpisodes`，但目前没有任何代码把它置为 true（种子数据和导入都是 false）。

**本日要做：**

1. 数据库升到版本 2：`podcasts` 加 `lastViewedAt`、`lastRefreshFailed`；DAO 多查一列未听数（Step 1）。
2. domain：`Podcast` 加 `unplayedCount`、`isRefreshFailed`；`RefreshSummary`；仓库接口加 `refresh(podcastId)`（Step 2）。
3. data：`PodcastRepositoryImpl.refresh` 按合并规则写库；订阅时记下 `lastViewedAt`（Step 3）。
4. domain：`RefreshSubscriptionsUseCase`（并发 4、单个失败不影响其他）（Step 4）。
5. 首页：`EchoPodPullToRefreshBox`、`HomeViewModel` 处理 `Refresh`、全部失败时的提示条（Step 5）。
6. debug：种子节目也能刷新（`SeedFeedInterceptor`），`trim-latest` 命令模拟"刚发了新一集"（Step 6）。
7. 测试：JVM 7 个、设备 8 个（Step 7）。

**不做：** 订阅页上的"刷新失败 · 显示缓存""N 集未听"（周三，数据今天已经准备好）；打开节目详情时清除圆点（周二）；后台定时刷新、ETag 增量（第 7 周周五）。

**完成标准：**

1. 单测 100 个、设备测试 77 个通过。
2. 已经装了第 3 周版本的 App 升级后订阅还在（迁移测试覆盖）。
3. 模拟器上按 Step 8 走一遍：刷新出新单集后，首页页头和更新圆点立即变化；断网下拉显示"网络不可用"提示，数据还在。

### 设计决定

| # | 决定 | 原因 |
|---|---|---|
| 1 | **"未听"= 发布时间晚于 `lastViewedAt`、并且没有听完**。订阅时 `lastViewedAt` = 订阅时刻；周二打开节目详情时更新为当前时间 | 把所有没听过的单集都算"未听"的话，355 集的节目一订阅就显示 355。设计稿的"3 集未听"指的是新出的几集 |
| 2 | 未听数、单集数都由 `observeSubscribed()` 的子查询算，**不存列** | 和第 3 周 `episodeCount` 的做法一样：听完一集、刷新出新单集时，`Flow` 自己重新发射，不会和单集表不一致 |
| 3 | **刷新合并**：节目元数据（标题、封面、简介…）用 feed 里的新值；`isSubscribed`、`lastViewedAt` 沿用旧值；`hasNewEpisodes` = 旧值 **或** 本次有新单集；`lastRefreshFailed` 清为 false | `@Upsert` 是整行覆盖：直接写 `parsed.podcast` 会把订阅状态、查看时间、还没被看到的圆点全部冲掉 |
| 4 | 新单集 = 本次 feed 里、数据库还没有的单集 id（`EpisodeDao.getIds`）；已有单集照常 upsert，**进度不动**；feed 里消失的单集**不删除** | 单集 id 由 guid 生成（第 3 周），同一集每次刷新 id 不变；进度在单独的表里，upsert 单集不会碰它。有人在听的一集被节目方下架时，进度和列表不应该突然消失 |
| 5 | **刷新失败**只把该节目的 `lastRefreshFailed` 置为 true，缓存照常显示，错误原样返回 | 离线优先（路线图 §3.5）；订阅页周三显示"刷新失败 · 显示缓存" |
| 6 | 数据库 1 → 2 用 `@AutoMigration`；新列 `@ColumnInfo(defaultValue = "0")` | 只加列，Room 能自动生成迁移 SQL；必须有默认值，旧行才有值可填。不用 `fallbackToDestructiveMigration`：第 3 周已经有人装了版本 1 |
| 7 | 引入 `room-testing` 写迁移测试 | 第 3 周计划里约好"需要迁移测试时再加"；AutoMigration 生成的 SQL 也要验证一次 |
| 8 | `RefreshSubscriptionsUseCase`：`Semaphore(4)` 限并发；每个节目的意外异常按 `DataError.Network` 计入失败；`CancellationException` 照常抛出 | 订阅几十个节目时不会同时开几十个连接；`coroutineScope` 里一个 `async` 抛异常会取消其他所有请求，所以要逐个捕获；取消必须传出去，否则用户离开页面后刷新还在跑 |
| 9 | 订阅列表用 `observeSubscriptions().first()` 取，不给仓库加"一次性列表"方法 | 少一个接口方法；Room 的 `Flow` 第一次发射就是当前数据 |
| 10 | 刷新状态（`isRefreshing`、`refreshMessage`）由 `HomeViewModel` 持有，和三个数据流 `combine` 后进 `HomeUiState`；刷新结果**不手动合并**进列表 | 数据库是唯一数据源：仓库写库后三个数据流自己重新发射，首页的列表代码不用动 |
| 11 | 只有**全部**失败（`RefreshSummary.allFailed`，通常是断网）时首页显示提示条"刷新失败 / 网络不可用，显示的是缓存内容。下拉可以重试。"，下次刷新开始时清除；部分失败首页不提示 | 设计稿首页没有错误位置；部分失败在订阅页按节目显示。没有订阅时不算"全部失败" |
| 12 | 下拉刷新用 Material 3 的 `PullToRefreshBox`，包成 `EchoPodPullToRefreshBox` 放 designsystem，指示器颜色从令牌传入（`card` 底、`brand` 圈） | AGENTS.md：M3 组件显式传令牌颜色；订阅页周三也用 |
| 13 | Compact / Medium 包住整个列表；Expanded 只包左栏 | Expanded 右栏是"最新更新"详情栏，左栏才是首页主体；两栏各自滚动，下拉手势只在左栏生效 |
| 14 | debug 构建里用 OkHttp 拦截器把 `https://seed.echopod.debug/<文件>` 映射到 `assets/seed/<文件>`；main 只声明一个空的拦截器集合（`@Multibinds`） | 种子节目的地址是假的，没有拦截器时刷新必然失败，没网的模拟器上就演示不了"刷新出新单集"。Release 包里集合为空 |
| 15 | `trim-latest` 用原始 SQL 写在 `DebugSeeder` 里，不给 DAO 加方法 | 只有 debug 用的操作不进 main 的接口；放在 `withTransaction` 里，事务结束时 Room 通知观察者，首页立刻变化 |

---

## 0.1 文件位置一览（新建 / 修改哪些文件、放在哪个包）

```text
gradle/libs.versions.toml                                          # 修改：room-testing（Step 7）
app/
├── build.gradle.kts                                               # 修改：androidTestImplementation room-testing（Step 7）
├── schemas/com.echopod.data.local.EchoPodDatabase/2.json          # 生成（Step 1）
└── src/
    ├── main/
    │   ├── java/com/echopod/
    │   │   ├── data/local/EchoPodDatabase.kt                      # 修改：version 2 + AutoMigration（Step 1）
    │   │   ├── data/podcast/local/PodcastEntity.kt                # 修改：两个新列（Step 1）
    │   │   ├── data/podcast/local/PodcastDao.kt                   # 修改：未听数、setRefreshFailed（Step 1）
    │   │   ├── data/podcast/local/EpisodeDao.kt                   # 修改：getIds（Step 1）
    │   │   ├── data/podcast/local/PodcastLocalMappers.kt          # 修改（Step 1）
    │   │   ├── domain/podcast/model/Podcast.kt                    # 修改：两个新字段（Step 2）
    │   │   ├── domain/podcast/model/RefreshSummary.kt             # 新建（Step 2）
    │   │   ├── domain/podcast/repository/PodcastRepository.kt     # 修改：refresh（Step 2）
    │   │   ├── data/podcast/PodcastRepositoryImpl.kt              # 修改：refresh、订阅写 lastViewedAt（Step 3）
    │   │   ├── data/podcast/FakePodcastRepository.kt              # 修改：refresh（Step 3）
    │   │   ├── domain/podcast/usecase/RefreshSubscriptionsUseCase.kt  # 新建（Step 4）
    │   │   ├── core/designsystem/component/EchoPodPullToRefresh.kt    # 新建（Step 5）
    │   │   ├── presentation/feature/home/HomeUiState.kt           # 修改（Step 5）
    │   │   ├── presentation/feature/home/HomeViewModel.kt         # 修改（Step 5）
    │   │   ├── presentation/feature/home/HomeRoute.kt             # 修改（Step 5）
    │   │   ├── presentation/feature/home/HomeScreen.kt            # 修改（Step 5）
    │   │   ├── presentation/feature/home/HomeTwoPane.kt           # 修改（Step 5）
    │   │   └── di/NetworkModule.kt                                # 修改：额外拦截器集合（Step 6）
    │   └── res/values/strings.xml                                 # 修改：2 条文案（Step 5）
    ├── debug/java/com/echopod/debug/
    │   ├── SeedFeedInterceptor.kt                                 # 新建（Step 6）
    │   ├── DebugNetworkModule.kt                                  # 新建（Step 6）
    │   ├── DebugSeeder.kt                                         # 修改：trimLatest（Step 6）
    │   └── DebugSeedReceiver.kt                                   # 修改：command 参数（Step 6）
    ├── test/java/com/echopod/
    │   ├── domain/podcast/usecase/RefreshSubscriptionsUseCaseTest.kt   # 新建（Step 7）
    │   ├── presentation/feature/home/HomeViewModelTest.kt              # 修改（Step 7）
    │   └── presentation/feature/importing/ImportViewModelTest.kt       # 修改：假仓库补 refresh（Step 7）
    └── androidTest/java/com/echopod/
        ├── data/local/EchoPodDatabaseMigrationTest.kt                  # 新建（Step 7）
        ├── data/podcast/PodcastRepositoryImplTest.kt                   # 修改（Step 7）
        ├── debug/DebugSeederTest.kt                                    # 修改（Step 7）
        ├── presentation/feature/home/HomeScreenTest.kt                 # 修改（Step 7）
        └── presentation/shell/EchoPodAppTest.kt                        # 修改：构造参数（Step 7）
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `EchoPodDatabase.kt` | `app/src/main/java/com/echopod/data/local/EchoPodDatabase.kt` | `com.echopod.data.local` | 修改 | Step 1 |
| `PodcastEntity.kt` | `app/src/main/java/com/echopod/data/podcast/local/PodcastEntity.kt` | `com.echopod.data.podcast.local` | 修改 | Step 1 |
| `PodcastDao.kt` | `app/src/main/java/com/echopod/data/podcast/local/PodcastDao.kt` | `com.echopod.data.podcast.local` | 修改 | Step 1 |
| `EpisodeDao.kt` | `app/src/main/java/com/echopod/data/podcast/local/EpisodeDao.kt` | `com.echopod.data.podcast.local` | 修改 | Step 1 |
| `PodcastLocalMappers.kt` | `app/src/main/java/com/echopod/data/podcast/local/PodcastLocalMappers.kt` | `com.echopod.data.podcast.local` | 修改 | Step 1 |
| `2.json` | `app/schemas/com.echopod.data.local.EchoPodDatabase/2.json` | —（Room 生成） | 新建 | Step 1 |
| `Podcast.kt` | `app/src/main/java/com/echopod/domain/podcast/model/Podcast.kt` | `com.echopod.domain.podcast.model` | 修改 | Step 2 |
| `RefreshSummary.kt` | `app/src/main/java/com/echopod/domain/podcast/model/RefreshSummary.kt` | `com.echopod.domain.podcast.model` | 新建 | Step 2 |
| `PodcastRepository.kt` | `app/src/main/java/com/echopod/domain/podcast/repository/PodcastRepository.kt` | `com.echopod.domain.podcast.repository` | 修改 | Step 2 |
| `PodcastRepositoryImpl.kt` | `app/src/main/java/com/echopod/data/podcast/PodcastRepositoryImpl.kt` | `com.echopod.data.podcast` | 修改 | Step 3 |
| `FakePodcastRepository.kt` | `app/src/main/java/com/echopod/data/podcast/FakePodcastRepository.kt` | `com.echopod.data.podcast` | 修改 | Step 3 |
| `RefreshSubscriptionsUseCase.kt` | `app/src/main/java/com/echopod/domain/podcast/usecase/RefreshSubscriptionsUseCase.kt` | `com.echopod.domain.podcast.usecase` | 新建 | Step 4 |
| `EchoPodPullToRefresh.kt` | `app/src/main/java/com/echopod/core/designsystem/component/EchoPodPullToRefresh.kt` | `com.echopod.core.designsystem.component` | 新建 | Step 5 |
| `HomeUiState.kt` / `HomeViewModel.kt` / `HomeRoute.kt` / `HomeScreen.kt` / `HomeTwoPane.kt` | `app/src/main/java/com/echopod/presentation/feature/home/` | `com.echopod.presentation.feature.home` | 修改 | Step 5 |
| `strings.xml` | `app/src/main/res/values/strings.xml` | —（资源） | 修改 | Step 5 |
| `NetworkModule.kt` | `app/src/main/java/com/echopod/di/NetworkModule.kt` | `com.echopod.di` | 修改 | Step 6 |
| `SeedFeedInterceptor.kt` | `app/src/debug/java/com/echopod/debug/SeedFeedInterceptor.kt` | `com.echopod.debug` | 新建 | Step 6 |
| `DebugNetworkModule.kt` | `app/src/debug/java/com/echopod/debug/DebugNetworkModule.kt` | `com.echopod.debug` | 新建 | Step 6 |
| `DebugSeeder.kt` / `DebugSeedReceiver.kt` | `app/src/debug/java/com/echopod/debug/` | `com.echopod.debug` | 修改 | Step 6 |
| `libs.versions.toml` | `gradle/libs.versions.toml` | —（构建） | 修改 | Step 7 |
| `build.gradle.kts` | `app/build.gradle.kts` | —（构建） | 修改 | Step 7 |
| `RefreshSubscriptionsUseCaseTest.kt` | `app/src/test/java/com/echopod/domain/podcast/usecase/RefreshSubscriptionsUseCaseTest.kt` | `com.echopod.domain.podcast.usecase` | 新建 | Step 7 |
| `HomeViewModelTest.kt` | `app/src/test/java/com/echopod/presentation/feature/home/HomeViewModelTest.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 7 |
| `ImportViewModelTest.kt` | `app/src/test/java/com/echopod/presentation/feature/importing/ImportViewModelTest.kt` | `com.echopod.presentation.feature.importing` | 修改 | Step 7 |
| `EchoPodDatabaseMigrationTest.kt` | `app/src/androidTest/java/com/echopod/data/local/EchoPodDatabaseMigrationTest.kt` | `com.echopod.data.local` | 新建 | Step 7 |
| `PodcastRepositoryImplTest.kt` | `app/src/androidTest/java/com/echopod/data/podcast/PodcastRepositoryImplTest.kt` | `com.echopod.data.podcast` | 修改 | Step 7 |
| `DebugSeederTest.kt` | `app/src/androidTest/java/com/echopod/debug/DebugSeederTest.kt` | `com.echopod.debug` | 修改 | Step 7 |
| `HomeScreenTest.kt` | `app/src/androidTest/java/com/echopod/presentation/feature/home/HomeScreenTest.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 7 |
| `EchoPodAppTest.kt` | `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt` | `com.echopod.presentation.shell` | 修改 | Step 7 |

**为什么这样放：**

- **`RefreshSummary` 在 `domain/podcast/model/`、`RefreshSubscriptionsUseCase` 在 `domain/podcast/usecase/`**：纯 Kotlin（协程 + `DataResult`），和第 3 周的 `FeedPreview`、`PreviewFeedUseCase` 平行。
- **`EchoPodPullToRefresh.kt` 在 `core/designsystem/component/`**：首页、订阅页（周三）共用，和 `InlineBanner` 等组件放一起；它负责把令牌颜色传给 M3。
- **拦截器集合声明在 `di/NetworkModule.kt`，实现在 `debug` 源集**：main 不引用任何 debug 类；debug 源集的 Hilt 模块只在 debug 构建里参与编译。
- **迁移测试在 `androidTest/…/data/local/`**：和被测的 `EchoPodDatabase` 同包；`MigrationTestHelper` 要真实 SQLite，只能在设备上跑。

---

## Step 0：开工前

1. 第 3 周收尾完成（[week-04-plan.md](week-04-plan.md) §1.1），单测 93、设备测试 69 / 70 通过。
2. 模拟器 `Pixel_10_Pro_Fold` 可用。本日会升级数据库版本，**先在模拟器上装一次第 3 周的包并导入 / 写入种子数据**，Step 8 用来验证升级后数据还在。

---

## Step 1：数据库版本 2

### 1.1 `PodcastEntity` 加两列

**文件**：`data/podcast/local/PodcastEntity.kt`（包 `com.echopod.data.podcast.local`）。

```kotlin
package com.echopod.data.podcast.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 表 `podcasts`：一个节目（RSS 的 `<channel>`）。字段和 domain [com.echopod.domain.podcast.model.Podcast] 一一对应，
 * 只有 `episodeCount` 不存，由 [PodcastDao.observeSubscribed] 查询时统计。
 *
 * @param lastUpdatedAt 最新一集的发布时间，epoch 毫秒。
 * @param lastViewedAt 上次打开节目详情（或订阅）的时间，epoch 毫秒；之后发布、没听完的单集算"未听"。版本 2 新增。
 * @param lastRefreshFailed 最近一次刷新失败（订阅页"刷新失败 · 显示缓存"）；下次刷新成功时清除。版本 2 新增。
 */
@Entity(
    tableName = "podcasts",
    indices = [Index(value = ["feedUrl"], unique = true)]
)
data class PodcastEntity(
    @PrimaryKey val id: String,
    val feedUrl: String,
    val title: String,
    val author: String,
    val description: String,
    val artworkUrl: String?,
    val category: String?,
    val lastUpdatedAt: Long,
    val isSubscribed: Boolean,
    val hasNewEpisodes: Boolean,
    // 版本 2 新增的列必须有默认值，AutoMigration 才能给已有的行补上
    @ColumnInfo(defaultValue = "0") val lastViewedAt: Long = 0,
    @ColumnInfo(defaultValue = "0") val lastRefreshFailed: Boolean = false,
)
```

### 1.2 `EchoPodDatabase` 升到 2

**文件**：`data/local/EchoPodDatabase.kt`（包 `com.echopod.data.local`）。

```kotlin
package com.echopod.data.local

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import com.echopod.data.playback.local.PlaybackProgressDao
import com.echopod.data.playback.local.PlaybackProgressEntity
import com.echopod.data.podcast.local.EpisodeDao
import com.echopod.data.podcast.local.EpisodeEntity
import com.echopod.data.podcast.local.PodcastDao
import com.echopod.data.podcast.local.PodcastEntity

/**
 * EchoPod 本地数据库
 *
 * `exportSchema = true`：每个版本的 schema JSON 写到 `app/schemas/`，提交进仓库，以后加列时用它写迁移。
 *
 * 版本历史：
 * - 1（第 3 周）：`podcasts`、`episodes`、`playback_progress`。
 * - 2（第 4 周）：`podcasts` 加 `lastViewedAt`、`lastRefreshFailed`，自动迁移。
 */
@Database(
    entities = [PodcastEntity::class, EpisodeEntity::class, PlaybackProgressEntity::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class EchoPodDatabase : RoomDatabase() {
    abstract fun podcastDao(): PodcastDao
    abstract fun episodeDao(): EpisodeDao
    abstract fun playbackProgressDao(): PlaybackProgressDao
    companion object {
        const val NAME = "echopod.db"
    }
}
```

编译后检查 `app/schemas/com.echopod.data.local.EchoPodDatabase/2.json` 已生成，`podcasts` 的最后两列 `defaultValue` 是 `"0"`。**`1.json` 不能删**：AutoMigration 靠它和 `2.json` 的差异生成 SQL。

### 1.3 `PodcastDao`：未听数、刷新失败

**文件**：`data/podcast/local/PodcastDao.kt`（包 `com.echopod.data.podcast.local`）。`import` 不变。

```kotlin
/**
 * 节目 + 统计（`COUNT` 子查询得到，不存列）。
 *
 * @param unplayedCount 未听数：[PodcastEntity.lastViewedAt] 之后发布、没听完的单集。
 */
data class PodcastWithEpisodeCount(
    @Embedded val podcast: PodcastEntity,
    val episodeCount: Int,
    val unplayedCount: Int = 0,
)

@Dao
interface PodcastDao {
    /** 所有已订阅的节目，带单集数和未听数；节目、单集或进度变化时重新发射。 */
    @Query(
        """
        SELECT p.*, $EPISODE_COUNT, $UNPLAYED_COUNT
        FROM podcasts p
        WHERE p.isSubscribed = 1
        """,
    )
    fun observeSubscribed(): Flow<List<PodcastWithEpisodeCount>>

    @Query("SELECT * FROM podcasts WHERE id = :id")
    suspend fun getById(id: String): PodcastEntity?

    /**
     * 插入或更新。用 `@Upsert` 而不是 `@Insert(onConflict = REPLACE)`：
     * REPLACE 会先删除旧行，触发外键级联，把这个节目的单集和进度一起删掉。
     */
    @Upsert
    suspend fun upsert(podcast: PodcastEntity)

    @Query("UPDATE podcasts SET isSubscribed = :subscribed WHERE id = :id")
    suspend fun setSubscribed(id: String, subscribed: Boolean)

    @Query("UPDATE podcasts SET lastRefreshFailed = :failed WHERE id = :id")
    suspend fun setRefreshFailed(id: String, failed: Boolean)

    companion object {
        const val EPISODE_COUNT = "(SELECT COUNT(*) FROM episodes e WHERE e.podcastId = p.id) AS episodeCount"

        /** 设计决定 1：发布时间晚于上次查看、并且没有听完。没有进度记录时 `pp.isCompleted` 为 NULL。 */
        const val UNPLAYED_COUNT = """(SELECT COUNT(*) FROM episodes e
            LEFT JOIN playback_progress pp ON pp.episodeId = e.id
            WHERE e.podcastId = p.id AND e.publishedAt > p.lastViewedAt
                AND (pp.isCompleted IS NULL OR pp.isCompleted = 0)) AS unplayedCount"""
    }
}
```

说明：

- 子查询写成 `companion object` 里的常量，周二按 id 观察单个节目的查询直接复用，两处统计规则不会走样。
- 查询涉及 `playback_progress`，Room 会把它加进这个 `Flow` 的观察表：周五之后听完一集，未听数自动减少。
- `PodcastWithEpisodeCount` 不改名：只多了一个字段，改名会牵动第 3 周的映射和测试。

### 1.4 `EpisodeDao.getIds`

**文件**：`data/podcast/local/EpisodeDao.kt`（包 `com.echopod.data.podcast.local`）。在 `upsertAll` 上方加：

```kotlin
    /** 某个节目已入库的单集 id；刷新时用来判断哪些是新单集。 */
    @Query("SELECT id FROM episodes WHERE podcastId = :podcastId")
    suspend fun getIds(podcastId: String): List<String>
```

### 1.5 映射

**文件**：`data/podcast/local/PodcastLocalMappers.kt`（包 `com.echopod.data.podcast.local`）。只改节目的三个函数，单集和进度的映射不变：

```kotlin
fun PodcastWithEpisodeCount.toDomain(): Podcast = podcast.toDomain(episodeCount, unplayedCount)

fun PodcastEntity.toDomain(episodeCount: Int = 0, unplayedCount: Int = 0): Podcast = Podcast(
    id = id,
    feedUrl = feedUrl,
    title = title,
    author = author,
    description = description,
    artworkUrl = artworkUrl,
    category = category,
    episodeCount = episodeCount,
    lastUpdatedAt = Instant.ofEpochMilli(lastUpdatedAt),
    isSubscribed = isSubscribed,
    hasNewEpisodes = hasNewEpisodes,
    unplayedCount = unplayedCount,
    isRefreshFailed = lastRefreshFailed,
)

/**
 * @param lastViewedAt domain 模型里没有这个字段（只有仓库关心），由调用方传入：订阅时是当前时间，刷新时沿用旧值。
 */
fun Podcast.toEntity(lastViewedAt: Long = 0): PodcastEntity = PodcastEntity(
    id = id,
    feedUrl = feedUrl,
    title = title,
    author = author,
    description = description,
    artworkUrl = artworkUrl,
    category = category,
    lastUpdatedAt = lastUpdatedAt.toEpochMilli(),
    isSubscribed = isSubscribed,
    hasNewEpisodes = hasNewEpisodes,
    lastViewedAt = lastViewedAt,
    lastRefreshFailed = isRefreshFailed,
)
```

`lastViewedAt` 不进 domain：页面只关心算好的"未听数"，"上次查看是什么时候"是仓库内部的记账。

---

## Step 2：domain

### 2.1 `Podcast` 加两个字段

**文件**：`domain/podcast/model/Podcast.kt`（包 `com.echopod.domain.podcast.model`）。KDoc 末尾和构造参数末尾：

```kotlin
 * @param hasNewEpisodes 是否有未看过的新单集，用于显示更新圆点；刷新发现新单集时置为 true，进入节目详情后清除。
 * @param unplayedCount 未听数：上次打开节目详情之后发布、还没听完的单集（订阅页"3 集未听"、封面右下角徽标）。
 * @param isRefreshFailed 最近一次刷新失败，界面显示的是缓存（订阅页"刷新失败 · 显示缓存"）。
 */
data class Podcast(
    // …前面的字段不变…
    val hasNewEpisodes: Boolean = false,
    val unplayedCount: Int = 0,
    val isRefreshFailed: Boolean = false,
)
```

两个字段都有默认值：`SampleLibrary`、导入预览、测试里构造 `Podcast` 的代码不用改（路线图 §3.4"只加字段"）。

### 2.2 `RefreshSummary`

**文件**：`domain/podcast/model/RefreshSummary.kt`（包 `com.echopod.domain.podcast.model`）。

```kotlin
package com.echopod.domain.podcast.model

/**
 * 一次"刷新全部订阅"的结果汇总。
 *
 * @param podcastCount 参与刷新的节目数。
 * @param updatedPodcastCount 有新单集的节目数。
 * @param newEpisodeCount 新单集总数。
 * @param failedPodcastCount 刷新失败的节目数（这些节目保留缓存）。
 */
data class RefreshSummary(
    val podcastCount: Int,
    val updatedPodcastCount: Int,
    val newEpisodeCount: Int,
    val failedPodcastCount: Int,
) {
    /** 有节目、并且全部失败：通常是断网，首页提示一次"显示的是缓存"。 */
    val allFailed: Boolean get() = podcastCount > 0 && failedPodcastCount == podcastCount
}
```

### 2.3 `PodcastRepository.refresh`

**文件**：`domain/podcast/repository/PodcastRepository.kt`（包 `com.echopod.domain.podcast.repository`）。在 `subscribe` 后面加：

```kotlin
    /**
     * 重新拉取节目 [podcastId] 的 feed 并写库：已有单集只更新元数据（进度不动），新单集置更新圆点，
     * feed 里消失的单集不删除。失败时保留缓存、标记"刷新失败"，并原样返回错误。
     *
     * @return 本次新出现的单集数。
     */
    suspend fun refresh(podcastId: String): DataResult<Int>
```

---

## Step 3：仓库实现

### 3.1 `PodcastRepositoryImpl`

**文件**：`data/podcast/PodcastRepositoryImpl.kt`（包 `com.echopod.data.podcast`）。

1. 构造参数加 `Clock`（第 2 周 `TimeModule` 已经提供，Hilt 不用改）：

   ```kotlin
   @Singleton
   class PodcastRepositoryImpl @Inject constructor(
       private val dataBase: EchoPodDatabase,
       private val podcastDao: PodcastDao,
       private val episodeDao: EpisodeDao,
       private val remote: FeedRemoteDataSource,
       private val clock: Clock,
   ) : PodcastRepository, EpisodeRepository {
   ```

2. `subscribe`、新增的 `refresh`、改了参数类型的 `upsertFeed`：

   ```kotlin
       override suspend fun subscribe(preview: FeedPreview) {
           // 订阅时刻之前发布的单集都不算"未听"（设计决定 1）
           upsertFeed(preview.podcast.copy(isSubscribed = true).toEntity(lastViewedAt = clock.millis()), preview.episodes)
       }

       override suspend fun refresh(podcastId: String): DataResult<Int> {
           val existing = podcastDao.getById(podcastId) ?: return DataResult.Success(0)
           return when (val result = remote.fetch(existing.feedUrl)) {
               is DataResult.Failure -> {
                   podcastDao.setRefreshFailed(podcastId, true)
                   result
               }
               is DataResult.Success -> {
                   val parsed = result.data.toParsedFeed(existing.feedUrl)
                   val knownIds = episodeDao.getIds(podcastId).toHashSet()
                   val newCount = parsed.episodes.count { it.id !in knownIds }
                   // 元数据用 feed 里的新值；订阅状态、查看时间沿用旧值，圆点只增不减（设计决定 2）
                   val podcast = parsed.podcast.toEntity().copy(
                       isSubscribed = existing.isSubscribed,
                       hasNewEpisodes = existing.hasNewEpisodes || newCount > 0,
                       lastViewedAt = existing.lastViewedAt,
                       lastRefreshFailed = false,
                   )
                   upsertFeed(podcast, parsed.episodes)
                   DataResult.Success(newCount)
               }
           }
       }

       /**
        * 在一个事务里写节目和单集：首页的 `Flow` 只在事务提交后发射一次，不会看到"有节目没单集"的中间状态。
        * 订阅和刷新共用。
        */
       private suspend fun upsertFeed(podcast: PodcastEntity, episodes: List<Episode>) {
           dataBase.withTransaction {
               podcastDao.upsert(podcast)
               episodeDao.upsertAll(episodes.map(Episode::toEntity))
           }
       }
   ```

3. import 加：

   ```kotlin
   import com.echopod.data.podcast.local.PodcastEntity
   import java.time.Clock
   ```

说明：

- 刷新用的地址是**数据库里存的** `existing.feedUrl`：它是导入时规范化过的地址，`toParsedFeed` 用它生成的节目 id 和原来一致，upsert 写回的是同一行。
- 节目已被删除（`getById` 为 null）时返回 `Success(0)`，不算失败：刷新开始后用户刚好取消订阅也不会报错。
- 第 3 周设计决定 4 的"写库逻辑写成 `upsertFeed` 一个私有函数"在这里兑现；参数从 `Podcast` 改成 `PodcastEntity`，因为两个调用方要写的 `lastViewedAt` 不同。

### 3.2 `FakePodcastRepository.refresh`

**文件**：`data/podcast/FakePodcastRepository.kt`（包 `com.echopod.data.podcast`）。在 `observeLatestEpisodes` 前面加：

```kotlin
    /** 不联网：总是成功、没有新单集。需要失败或新单集的测试用自己的假仓库。 */
    override suspend fun refresh(podcastId: String): DataResult<Int> = DataResult.Success(0)
```

---

## Step 4：`RefreshSubscriptionsUseCase`

**文件**：`domain/podcast/usecase/RefreshSubscriptionsUseCase.kt`（包 `com.echopod.domain.podcast.usecase`）。

```kotlin
package com.echopod.domain.podcast.usecase

import com.echopod.core.common.result.DataError
import com.echopod.core.common.result.DataResult
import com.echopod.domain.podcast.model.RefreshSummary
import com.echopod.domain.podcast.repository.PodcastRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import javax.inject.Inject

/**
 * 手动刷新全部订阅（首页、订阅页下拉 / 刷新按钮）。
 *
 * - 最多同时刷新 [MAX_CONCURRENT] 个节目，订阅很多时不会同时开几十个连接；
 * - 每个节目的失败单独记录，不影响其他节目（设计决定 4）：仓库返回的 [DataResult.Failure] 计入失败数，
 *   意外异常也按网络错误处理；只有取消会向上传播（用户离开页面时整次刷新一起停止）。
 */
class RefreshSubscriptionsUseCase @Inject constructor(
    private val repository: PodcastRepository,
) {

    suspend operator fun invoke(): RefreshSummary = coroutineScope {
        val podcasts = repository.observeSubscriptions().first()
        val semaphore = Semaphore(MAX_CONCURRENT)
        val results = podcasts.map { podcast ->
            async { semaphore.withPermit { refreshOne(podcast.id) } }
        }.awaitAll()
        val newCounts = results.filterIsInstance<DataResult.Success<Int>>().map { it.data }
        RefreshSummary(
            podcastCount = podcasts.size,
            updatedPodcastCount = newCounts.count { it > 0 },
            newEpisodeCount = newCounts.sum(),
            failedPodcastCount = results.count { it is DataResult.Failure },
        )
    }

    private suspend fun refreshOne(podcastId: String): DataResult<Int> =
        try {
            repository.refresh(podcastId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DataResult.Failure(DataError.Network)
        }

    companion object {
        const val MAX_CONCURRENT = 4
    }
}
```

`kotlinx.coroutines.sync.Semaphore` 是协程库自带的，不加依赖；`domain` 层只用了协程和 `core/common/result`，没有 Android import。

---

## Step 5：首页下拉刷新

### 5.1 `EchoPodPullToRefreshBox`

**文件**：`core/designsystem/component/EchoPodPullToRefresh.kt`（包 `com.echopod.core.designsystem.component`）。

```kotlin
package com.echopod.core.designsystem.component

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.echopod.core.designsystem.theme.EchoPodTheme

/**
 * 下拉刷新容器：Material 3 的 [PullToRefreshBox]，指示器颜色从 Quiet Paper 令牌传入（`card` 底、`brand` 圈），
 * 不用 M3 默认的 `surfaceContainerHigh` / `primary`。
 *
 * 首页、订阅页共用。[content] 里放可滚动的列表或网格；指示器在容器顶部居中。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EchoPodPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    val colors = EchoPodTheme.colors
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = state,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = state,
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = colors.card,
                color = colors.brand,
            )
        },
        content = content,
    )
}
```

Compose BOM `2025.05.01` 带的是 material3 **1.3.2**，`PullToRefreshBox` 在这个版本里仍标着 `@ExperimentalMaterial3Api`，所以只在这一个文件里 `OptIn`，页面代码不用管。

### 5.2 `HomeUiState` / `HomeEvent`

**文件**：`presentation/feature/home/HomeUiState.kt`（包 `com.echopod.presentation.feature.home`）。

1. KDoc 和字段：

   ```kotlin
    * @param continueListening 继续收听；null 时不显示这一区块。
    * @param isRefreshing 正在下拉刷新（显示刷新指示器）。
    * @param refreshMessage 刷新提示：全部失败（通常是断网）时为"网络不可用"，下次刷新开始时清除。
    */
   @Immutable
   data class HomeUiState(
       // …原有字段不变…
       val latestEpisodes: List<HomeEpisode> = emptyList(),
       val isRefreshing: Boolean = false,
       val refreshMessage: UiMessage? = null,
   ) {
   ```

2. `HomeEvent` 开头加：

   ```kotlin
   sealed interface HomeEvent {

       /** 下拉刷新：由 [HomeViewModel] 处理，其余事件都由 HomeRoute 转给外层。 */
       data object Refresh : HomeEvent
   ```

3. import 加 `com.echopod.core.common.message.UiMessage`。

### 5.3 `HomeViewModel`

**文件**：`presentation/feature/home/HomeViewModel.kt`（包 `com.echopod.presentation.feature.home`）。完整内容：

```kotlin
package com.echopod.presentation.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.echopod.R
import com.echopod.core.common.message.UiMessage
import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
import com.echopod.domain.podcast.usecase.ObserveLatestEpisodesUseCase
import com.echopod.domain.podcast.usecase.ObserveSubscriptionsUseCase
import com.echopod.domain.podcast.usecase.RefreshSubscriptionsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import javax.inject.Inject

/**
 * 首页 ViewModel：合并三个 UseCase，映射成 [HomeUiState]。
 *
 * 没有需要跨进程保存的输入（滚动位置由 `rememberLazyListState` 保存），所以不需要 SavedStateHandle。
 * [clock] 注入而不是直接 `Instant.now()`：单测里用固定时间，"2 小时前"等结果才稳定。
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    observeSubscriptions: ObserveSubscriptionsUseCase,
    observeLatestEpisodes: ObserveLatestEpisodesUseCase,
    observeContinueListening: ObserveContinueListeningUseCase,
    private val refreshSubscriptions: RefreshSubscriptionsUseCase,
    private val clock: Clock,
) : ViewModel() {

    /** 刷新状态单独放：它不来自数据库，和三个数据流合并后一起进 [uiState]。 */
    private val refresh = MutableStateFlow(RefreshState())

    val uiState: StateFlow<HomeUiState> =
        combine(
            observeSubscriptions(),
            observeLatestEpisodes(),
            observeContinueListening(),
            refresh,
        ) { subscriptions, latest, continueListening, refresh ->
            buildHomeUiState(subscriptions, latest, continueListening, clock.instant(), clock.zone)
                .copy(isRefreshing = refresh.isRefreshing, refreshMessage = refresh.message)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = HomeUiState(),
        )

    fun onEvent(event: HomeEvent) {
        if (event == HomeEvent.Refresh) refresh()
    }

    /**
     * 刷新结果不用手动合并进列表：仓库写库后，三个数据流自己会重新发射。
     * 正在刷新时再次下拉忽略，不重复发请求。
     */
    private fun refresh() {
        if (refresh.value.isRefreshing) return
        refresh.value = RefreshState(isRefreshing = true)
        viewModelScope.launch {
            val summary = refreshSubscriptions()
            refresh.update {
                RefreshState(message = if (summary.allFailed) UiMessage(R.string.home_refresh_all_failed) else null)
            }
        }
    }

    private data class RefreshState(val isRefreshing: Boolean = false, val message: UiMessage? = null)

    private companion object {
        /** 与 MainShellViewModel 一致：旋转 / 折叠展开时 Activity 重建不超过 5 秒，期间不断开上游。 */
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
```

刷新在 `viewModelScope` 里跑：切到别的 Tab 再回来（首页的返回栈条目还在），刷新不会中断；折叠 / 展开时 ViewModel 不重建，指示器状态也保留。

### 5.4 `HomeRoute`

**文件**：`presentation/feature/home/HomeRoute.kt`。`when` 里加一行，其余不变：

```kotlin
                HomeEvent.AllSubscriptionsClicked -> onOpenSubscriptions()
                HomeEvent.Refresh -> viewModel.onEvent(event)
```

### 5.5 `HomeScreen`：Compact / Medium

**文件**：`presentation/feature/home/HomeScreen.kt`（包 `com.echopod.presentation.feature.home`）。

1. `HomeSingleColumn` 里，`Scaffold` 的内容从直接放 `LazyColumn` 改为放进 `EchoPodPullToRefreshBox`。`innerPadding` 移到外层盒子上，`LazyColumn` 本身只保留 `fillMaxSize()` 和 `testTag`；列表的第一个 item 是提示条：

   ```kotlin
       ) { innerPadding ->
           EchoPodPullToRefreshBox(
               isRefreshing = state.isRefreshing,
               onRefresh = { onEvent(HomeEvent.Refresh) },
               modifier = Modifier
                   .padding(innerPadding)
                   .fillMaxSize(),
           ) {
               LazyColumn(
                   state = listState,
                   modifier = Modifier
                       .fillMaxSize()
                       .testTag(HomeListTag),
                   // 导航栏留白放在 contentPadding，不做成 item：加载中列表要保持为空。
                   // 否则唯一的 item 成为滚动锚点，数据到达后区块插在它前面，列表会直接停在最底部
                   contentPadding = PaddingValues(
                       bottom = 16.dp + bottomExtraPadding + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                   ),
               ) {
                   state.refreshMessage?.let { message ->
                       item(key = "refresh-message") {
                           HomeRefreshBanner(
                               message = message,
                               modifier = Modifier
                                   .padding(horizontal = horizontalPadding)
                                   .padding(top = 8.dp),
                           )
                       }
                   }
                   if (state.isEmpty) {
                       // …原有的各区块，整体缩进一层，内容不变…
                   }
               }
           }
       }
   }
   ```

   页头仍在 `Scaffold` 的 `topBar`：指示器从页头下方拉出来，不压在"EchoPod"标题上。

2. 在 `HomeEmptyState` 上方加提示条（Expanded 左栏共用，所以是 `internal`）：

   ```kotlin
   /** 刷新提示（全部失败时）。没有"重试"按钮：下拉就是重试。Expanded 左栏共用。 */
   @Composable
   internal fun HomeRefreshBanner(message: UiMessage, modifier: Modifier = Modifier) {
       InlineBanner(
           title = stringResource(R.string.home_refresh_failed_title),
           message = stringResource(message.textRes, *message.formatArgs.toTypedArray()),
           modifier = modifier,
       )
   }
   ```

3. import 加：

   ```kotlin
   import com.echopod.core.common.message.UiMessage
   import com.echopod.core.designsystem.component.EchoPodPullToRefreshBox
   import com.echopod.core.designsystem.component.InlineBanner
   ```

### 5.6 `HomeTwoPane`：Expanded 左栏

**文件**：`presentation/feature/home/HomeTwoPane.kt`。`HomeListPane` 做同样的改动（右栏 `LatestEpisodesPane` 不变）：

```kotlin
    ) { innerPadding ->
        EchoPodPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { onEvent(HomeEvent.Refresh) },
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(HomeListTag),
                // 上边距 = 搜索框与第一个区块的间距
                contentPadding = PaddingValues(
                    start = ListPaneHorizontal,
                    top = ListPaneGap,
                    end = ListPaneHorizontal,
                    bottom = ListPaneBottom,
                ),
                verticalArrangement = Arrangement.spacedBy(ListPaneGap),
            ) {
                state.refreshMessage?.let { message ->
                    item(key = "refresh-message") { HomeRefreshBanner(message) }
                }
                // …原有的空状态、继续收听、我的订阅，整体缩进一层…
            }
        }
    }
```

import 加 `com.echopod.core.designsystem.component.EchoPodPullToRefreshBox`。

### 5.7 文案

**文件**：`app/src/main/res/values/strings.xml`，接在 `home_new_episode_count` 后面：

```xml
    <string name="home_refresh_failed_title">刷新失败</string>
    <string name="home_refresh_all_failed">网络不可用，显示的是缓存内容。下拉可以重试。</string>
```

---

## Step 6：debug —— 种子节目也能刷新

### 6.1 main：额外拦截器集合

**文件**：`di/NetworkModule.kt`（包 `com.echopod.di`）。

1. `provideOkHttpClient` 多一个参数，构建时把集合里的拦截器加在 User-Agent 拦截器后面：

   ```kotlin
       @Provides
       @Singleton
       fun provideOkHttpClient(
           @ApplicationContext context: Context,
           extraInterceptors: Set<@JvmSuppressWildcards Interceptor>,
       ): OkHttpClient {
           val versionName =
               context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "dev"
           val userAgent = "EchoPod/$versionName(Android)"
           return OkHttpClient.Builder()
               .connectTimeout(15, TimeUnit.SECONDS)
               .readTimeout(30, TimeUnit.SECONDS)
               .cache(Cache(File(context.cacheDir, "http"), HTTP_CACHE_BYTES))
               .addInterceptor { chain ->
                   chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build())
               }
               .apply { extraInterceptors.forEach(::addInterceptor) }
               .build()
       }
   ```

2. 文件末尾加一个声明空集合的模块：

   ```kotlin
   /**
    * 额外的 OkHttp 拦截器。main 里是空集合；debug 源集的 `DebugNetworkModule` 往里加种子 feed 拦截器，
    * Release 包里没有任何额外拦截器。
    */
   @Module
   @InstallIn(SingletonComponent::class)
   interface NetworkInterceptorsModule {
       @Multibinds
       fun extraInterceptors(): Set<Interceptor>
   }
   ```

3. import 加 `dagger.multibindings.Multibinds`、`okhttp3.Interceptor`。

`@JvmSuppressWildcards` 不能省：Kotlin 的 `Set<Interceptor>` 编译成 `Set<? extends Interceptor>`，Dagger 会找不到绑定。

### 6.2 debug：`SeedFeedInterceptor`

**文件**：`app/src/debug/java/com/echopod/debug/SeedFeedInterceptor.kt`（包 `com.echopod.debug`）。

```kotlin
package com.echopod.debug

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException
import javax.inject.Inject

/**
 * 把种子节目的地址（`https://seed.echopod.debug/<文件名>`）映射到 `assets/seed/<文件名>`，不走网络。
 *
 * 种子节目订阅后也能下拉刷新：配合 [DebugSeeder.trimLatest]，没有网络、没有真实更新也能演示"刷新出新单集"。
 * 其他地址原样放行。只在 debug 构建里存在（见 [DebugNetworkModule]）。
 */
class SeedFeedInterceptor @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.host != DebugSeeder.SEED_HOST) return chain.proceed(request)

        val file = request.url.pathSegments.last()
        val bytes = try {
            context.assets.open("${DebugSeeder.SEED_DIR}/$file").use { it.readBytes() }
        } catch (e: IOException) {
            null
        }
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(if (bytes != null) 200 else 404)
            .message(if (bytes != null) "OK" else "Not Found")
            .body((bytes ?: ByteArray(0)).toResponseBody(RSS))
            .build()
    }

    private companion object {
        val RSS = "application/rss+xml; charset=utf-8".toMediaType()
    }
}
```

### 6.3 debug：`DebugNetworkModule`

**文件**：`app/src/debug/java/com/echopod/debug/DebugNetworkModule.kt`（包 `com.echopod.debug`）。

```kotlin
package com.echopod.debug

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import okhttp3.Interceptor

/** 只在 debug 构建里：把 [SeedFeedInterceptor] 加进 main 里 `NetworkInterceptorsModule` 声明的拦截器集合。 */
@Module
@InstallIn(SingletonComponent::class)
interface DebugNetworkModule {
    @Binds
    @IntoSet
    fun seedFeedInterceptor(interceptor: SeedFeedInterceptor): Interceptor
}
```

### 6.4 `DebugSeeder.trimLatest`

**文件**：`app/src/debug/java/com/echopod/debug/DebugSeeder.kt`（包 `com.echopod.debug`）。

1. 构造参数加数据库（在 `progressDao` 后面），类 KDoc 末尾加一句：

   ```kotlin
    * 第 4 周加了 [trimLatest]：配合 [SeedFeedInterceptor]，种子节目也能演示"下拉刷新出新单集"。
    */
   class DebugSeeder @Inject constructor(
       private val parser: RssParser,
       private val repository: PodcastRepository,
       private val progressDao: PlaybackProgressDao,
       private val database: EchoPodDatabase,
       private val clock: Clock,
   ) {
   ```

2. `seed` 后面加 `trimLatest`，`companion object` 抽出主机名：

   ```kotlin
       /**
        * 模拟"节目方刚发了新一集"：删掉每个已订阅节目最新的一集，并把"上次查看"退回到那一集发布之前、清掉更新圆点。
        * 之后下拉刷新，这一集作为新单集回来：更新圆点、"1 集未听"都会出现。
        *
        * 被删的单集如果有收听进度，进度随外键级联删除（种子数据里第一个节目的最新一集就是"继续收听"那一集）。
        * 用原始 SQL 而不是给 DAO 加方法：这是只有 debug 用的操作，不进 main 的接口。
        * 放在 [withTransaction] 里，事务结束时 Room 通知观察者，首页立刻刷新。
        *
        * @return 处理的节目数。
        */
       suspend fun trimLatest(): Int = database.withTransaction {
           val db = database.openHelper.writableDatabase
           db.execSQL(
               """
               UPDATE podcasts
               SET lastViewedAt = (SELECT MAX(e.publishedAt) - 1 FROM episodes e WHERE e.podcastId = podcasts.id),
                   hasNewEpisodes = 0
               WHERE isSubscribed = 1 AND EXISTS (SELECT 1 FROM episodes e WHERE e.podcastId = podcasts.id)
               """,
           )
           db.compileStatement(
               """
               DELETE FROM episodes WHERE id IN (
                   SELECT e.id FROM episodes e
                   INNER JOIN podcasts p ON p.id = e.podcastId
                   WHERE p.isSubscribed = 1
                     AND e.publishedAt = (SELECT MAX(x.publishedAt) FROM episodes x WHERE x.podcastId = e.podcastId)
               )
               """,
           ).executeUpdateDelete()
       }

       companion object {
           const val SEED_DIR = "seed"
           const val SEED_HOST = "seed.echopod.debug"

           /** 样本的订阅地址。`.debug` 不是真实域名，不会和用户导入的节目撞 id；debug 构建里由 [SeedFeedInterceptor] 应答。 */
           fun seedFeedUrl(file: String): String = "https://$SEED_HOST/$file"
       }
   ```

3. import 加 `androidx.room.withTransaction`、`com.echopod.data.local.EchoPodDatabase`。

`trimLatest` 对**所有**已订阅节目生效，包括真实导入的节目：真实节目刷新时走网络，同样会把删掉的一集拉回来。

### 6.5 `DebugSeedReceiver` 支持命令参数

**文件**：`app/src/debug/java/com/echopod/debug/DebugSeedReceiver.kt`（包 `com.echopod.debug`）。

1. KDoc 里的用法：

   ```kotlin
    * ```sh
    * # 写入样本节目
    * adb shell am broadcast -n com.echopod/.debug.DebugSeedReceiver
    * # 删掉每个已订阅节目最新的一集，之后下拉刷新可以看到"新单集"（第 4 周）
    * adb shell am broadcast -n com.echopod/.debug.DebugSeedReceiver --es command trim-latest
    * ```
   ```

2. `onReceive` 的 `try` 块按命令分支，日志文案改为"种子命令执行失败"：

   ```kotlin
               try {
                   when (intent.getStringExtra(EXTRA_COMMAND)) {
                       COMMAND_TRIM_LATEST -> Log.i(TAG, "已删除 ${seeder.trimLatest()} 个节目的最新一集")
                       else -> Log.i(TAG, "已写入 ${seeder.seed(context.assets)} 个样本节目")
                   }
               } catch (e: Exception) {
                   Log.e(TAG, "种子命令执行失败", e)
               } finally {
                   pending.finish()
               }
   ```

3. `companion object` 加：

   ```kotlin
           const val EXTRA_COMMAND = "command"
           const val COMMAND_TRIM_LATEST = "trim-latest"
   ```

---

## Step 7：测试

### 7.1 依赖

**文件**：`gradle/libs.versions.toml`，`[libraries]` 里接在 `room-compiler` 后面：

```toml
room-testing = { module = "androidx.room:room-testing", version.ref = "room" }
```

**文件**：`app/build.gradle.kts`，`dependencies` 里接在 `androidTestImplementation(libs.kotlinx.coroutines.test)` 后面：

```kotlin
    androidTestImplementation(libs.room.testing)              // MigrationTestHelper：数据库版本迁移测试
```

Room Gradle 插件已经把 `app/schemas/` 加进了 androidTest 的 assets，`MigrationTestHelper` 能直接读到 `1.json`、`2.json`，不用再配 `sourceSets`。

### 7.2 JVM（7 个）

**`RefreshSubscriptionsUseCaseTest`（新建，4 个）**：`app/src/test/java/com/echopod/domain/podcast/usecase/RefreshSubscriptionsUseCaseTest.kt`（包 `com.echopod.domain.podcast.usecase`）。

```kotlin
package com.echopod.domain.podcast.usecase

import com.echopod.core.common.result.DataError
import com.echopod.core.common.result.DataResult
import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.model.Podcast
import com.echopod.domain.podcast.model.RefreshSummary
import com.echopod.domain.podcast.repository.PodcastRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class RefreshSubscriptionsUseCaseTest {

    @Test
    fun allSucceed_sumsNewEpisodes() = runTest {
        val repo = FakeRepository(ids = listOf("a", "b", "c"), results = mapOf("a" to ok(2), "b" to ok(0), "c" to ok(1)))

        val summary = RefreshSubscriptionsUseCase(repo)()

        assertEquals(RefreshSummary(podcastCount = 3, updatedPodcastCount = 2, newEpisodeCount = 3, failedPodcastCount = 0), summary)
        assertFalse(summary.allFailed)
    }

    @Test
    fun oneFailsOrThrows_othersStillRefreshed() = runTest {
        val repo = FakeRepository(
            ids = listOf("a", "b", "c"),
            results = mapOf("a" to DataResult.Failure(DataError.Http(500)), "c" to ok(1)),
            throwFor = setOf("b"),
        )

        val summary = RefreshSubscriptionsUseCase(repo)()

        assertEquals(setOf("a", "b", "c"), repo.refreshed.toSet())
        assertEquals(2, summary.failedPodcastCount)
        assertEquals(1, summary.newEpisodeCount)
        assertFalse(summary.allFailed)
    }

    @Test
    fun atMostFourAtTheSameTime() = runTest {
        val repo = FakeRepository(ids = (1..10).map { "p$it" }, delayMs = 100)

        val summary = RefreshSubscriptionsUseCase(repo)()

        assertEquals(10, repo.refreshed.size)
        assertEquals(RefreshSubscriptionsUseCase.MAX_CONCURRENT, repo.maxInFlight)
        assertEquals(0, summary.failedPodcastCount)
    }

    @Test
    fun noSubscriptions_noRequests() = runTest {
        val repo = FakeRepository(ids = emptyList())

        val summary = RefreshSubscriptionsUseCase(repo)()

        assertTrue(repo.refreshed.isEmpty())
        assertFalse(summary.allFailed)   // 没有订阅不算"全部失败"，首页不提示断网
    }

    private fun ok(newEpisodes: Int) = DataResult.Success(newEpisodes)

    /**
     * 只实现刷新用到的两个方法。[delayMs] 模拟网络耗时，记录同时进行的最大请求数。
     * 没在 [results] 里的节目默认成功、没有新单集。
     */
    private class FakeRepository(
        private val ids: List<String>,
        private val results: Map<String, DataResult<Int>> = emptyMap(),
        private val throwFor: Set<String> = emptySet(),
        private val delayMs: Long = 0,
    ) : PodcastRepository {
        val refreshed = mutableListOf<String>()
        var maxInFlight = 0
        private var inFlight = 0

        override fun observeSubscriptions(): Flow<List<Podcast>> = flowOf(
            ids.map { Podcast(id = it, feedUrl = "https://example.com/$it.xml", title = it, author = "", lastUpdatedAt = Instant.EPOCH) },
        )

        override suspend fun refresh(podcastId: String): DataResult<Int> {
            refreshed += podcastId
            inFlight++
            maxInFlight = maxOf(maxInFlight, inFlight)
            try {
                delay(delayMs)
                if (podcastId in throwFor) throw IllegalStateException("解析器崩了")
                return results[podcastId] ?: DataResult.Success(0)
            } finally {
                inFlight--
            }
        }

        override suspend fun fetchFeed(feedUrl: String): DataResult<FeedPreview> = error("不应该调用")
        override suspend fun subscribe(preview: FeedPreview) = error("不应该调用")
    }
}
```

`runTest` 的虚拟时间让 `delay(100)` 立即完成，但协程仍按调度顺序交错执行，所以能测到"同时最多 4 个"。

**`HomeViewModelTest`（修改，+3 个）**：`app/src/test/java/com/echopod/presentation/feature/home/HomeViewModelTest.kt`。

1. `createViewModel` 加一个刷新用的仓库参数：

   ```kotlin
       /** @param refreshRepo 刷新用的仓库；默认就是 [repo]（总是成功、没有新单集），测试失败或"刷新中"时换掉。 */
       private fun createViewModel(
           repo: FakePodcastRepository = FakePodcastRepository(SampleLibrary(now)),
           refreshRepo: PodcastRepository = repo,
       ) =
           HomeViewModel(
               observeSubscriptions = ObserveSubscriptionsUseCase(repo),
               observeLatestEpisodes = ObserveLatestEpisodesUseCase(repo, repo),
               observeContinueListening = ObserveContinueListeningUseCase(repo, repo),
               refreshSubscriptions = RefreshSubscriptionsUseCase(refreshRepo),
               clock = clock,
           )
   ```

2. 类末尾加三个测试。`object : PodcastRepository by repo { … }` 只替换 `refresh`，其余方法委托给样本仓库：

   ```kotlin
       @Test
       fun refresh_showsIndicatorUntilDone() = runTest {
           val repo = FakePodcastRepository(SampleLibrary(now))
           val gate = CompletableDeferred<DataResult<Int>>()
           val viewModel = createViewModel(repo, refreshRepo = object : PodcastRepository by repo {
               override suspend fun refresh(podcastId: String) = gate.await()
           })
           backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

           viewModel.onEvent(HomeEvent.Refresh)
           assertTrue(viewModel.uiState.value.isRefreshing)

           gate.complete(DataResult.Success(0))
           assertFalse(viewModel.uiState.value.isRefreshing)
           assertNull(viewModel.uiState.value.refreshMessage)
       }

       @Test
       fun refresh_allFailed_showsOfflineMessage() = runTest {
           val repo = FakePodcastRepository(SampleLibrary(now))
           val viewModel = createViewModel(repo, refreshRepo = object : PodcastRepository by repo {
               override suspend fun refresh(podcastId: String) = DataResult.Failure(DataError.Network)
           })
           backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

           viewModel.onEvent(HomeEvent.Refresh)

           assertFalse(viewModel.uiState.value.isRefreshing)
           assertEquals(UiMessage(R.string.home_refresh_all_failed), viewModel.uiState.value.refreshMessage)
       }

       @Test
       fun refresh_messageClearedWhenNextRefreshStarts() = runTest {
           val repo = FakePodcastRepository(SampleLibrary(now))
           var fail = true
           val viewModel = createViewModel(repo, refreshRepo = object : PodcastRepository by repo {
               override suspend fun refresh(podcastId: String): DataResult<Int> =
                   if (fail) DataResult.Failure(DataError.Network) else DataResult.Success(0)
           })
           backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
           viewModel.onEvent(HomeEvent.Refresh)

           fail = false
           viewModel.onEvent(HomeEvent.Refresh)

           assertNull(viewModel.uiState.value.refreshMessage)
       }
   ```

3. import 加：

   ```kotlin
   import com.echopod.R
   import com.echopod.core.common.message.UiMessage
   import com.echopod.core.common.result.DataError
   import com.echopod.core.common.result.DataResult
   import com.echopod.domain.podcast.repository.PodcastRepository
   import com.echopod.domain.podcast.usecase.RefreshSubscriptionsUseCase
   import kotlinx.coroutines.CompletableDeferred
   ```

**`ImportViewModelTest`（修改，数量不变）**：类末尾的 `ControllableRepository` 实现了 `PodcastRepository`，接口多了方法就要补上：

```kotlin
        override suspend fun refresh(podcastId: String): DataResult<Int> = error("导入不刷新")
```

### 7.3 设备（8 个）

**`EchoPodDatabaseMigrationTest`（新建，1 个）**：`app/src/androidTest/java/com/echopod/data/local/EchoPodDatabaseMigrationTest.kt`（包 `com.echopod.data.local`）。

```kotlin
package com.echopod.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 数据库版本迁移。用 `app/schemas/` 里导出的各版本 schema 建库（Room Gradle 插件把它加进了 androidTest 的 assets），
 * 写入旧版本的数据，再迁移到新版本并校验表结构和数据。
 */
@RunWith(AndroidJUnit4::class)
class EchoPodDatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), EchoPodDatabase::class.java)

    @Test
    fun migrate1To2_keepsRows_andFillsNewColumnsWithDefaults() {
        helper.createDatabase(DB_NAME, 1).use { db ->
            db.execSQL(
                """
                INSERT INTO podcasts (id, feedUrl, title, author, description, artworkUrl, category,
                                      lastUpdatedAt, isSubscribed, hasNewEpisodes)
                VALUES ('p1', 'https://example.com/feed.xml', '城市漫游者', '阿岚', '', NULL, '文化', 1000, 1, 1)
                """,
            )
        }

        // validateDroppedTables = true：迁移后的表结构必须和版本 2 的 schema 完全一致
        helper.runMigrationsAndValidate(DB_NAME, 2, true).use { db ->
            db.query("SELECT title, hasNewEpisodes, lastViewedAt, lastRefreshFailed FROM podcasts WHERE id = 'p1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("城市漫游者", c.getString(0))
                assertEquals(1, c.getInt(1))
                assertEquals(0L, c.getLong(2))
                assertEquals(0, c.getInt(3))
            }
        }
    }

    private companion object {
        const val DB_NAME = "migration-test"
    }
}
```

**`PodcastRepositoryImplTest`（修改，+4 个）**：`app/src/androidTest/java/com/echopod/data/podcast/PodcastRepositoryImplTest.kt`。

1. 类 KDoc 和构造：

   ```kotlin
   /**
    * 真实 Room（内存）+ 假网络，覆盖"预览不写库、订阅写库、重复订阅保留进度"，以及第 4 周的刷新合并规则。
    *
    * 时钟固定在 [NOW]（12/08）：样本的两集（11/23、12/07）都在订阅之前发布，订阅后未听数为 0。
    */
   ```

   ```kotlin
           repository = PodcastRepositoryImpl(db, db.podcastDao(), db.episodeDao(), remote, Clock.fixed(NOW, ZoneOffset.UTC))
   ```

2. 在 `success()` 扩展函数前加四个测试：

   ```kotlin
       @Test
       fun refresh_newEpisode_setsDotAndUnplayedCount() = runTest {
           repository.subscribe(repository.fetchFeed(FEED_URL).success())
           val podcastId = repository.observeSubscriptions().first().single().id
           Assert.assertEquals(0, repository.observeSubscriptions().first().single().unplayedCount)

           remote.addItem("3", "2026-12-09T12:00:00Z")
           val result = repository.refresh(podcastId)

           val podcast = repository.observeSubscriptions().first().single()
           Assert.assertEquals(DataResult.Success(1), result)
           Assert.assertTrue(podcast.hasNewEpisodes)
           Assert.assertEquals(1, podcast.unplayedCount)
           Assert.assertEquals(3, podcast.episodeCount)
       }

       @Test
       fun refresh_keepsProgressSubscriptionAndExistingDot() = runTest {
           val preview = repository.fetchFeed(FEED_URL).success()
           repository.subscribe(preview)
           val podcastId = preview.podcast.id
           db.playbackProgressDao().upsert(PlaybackProgressEntity(preview.episodes.first().id, 60_000, false, 1))
           remote.addItem("3", "2026-12-09T12:00:00Z")
           repository.refresh(podcastId)

           // 第二次刷新没有新单集：圆点不会被清掉（只有打开节目详情才清）
           Assert.assertEquals(DataResult.Success(0), repository.refresh(podcastId))

           val podcast = repository.observeSubscriptions().first().single()
           Assert.assertTrue(podcast.isSubscribed)
           Assert.assertTrue(podcast.hasNewEpisodes)
           Assert.assertEquals(60_000L, repository.observeRecentlyPlayed(10).first().single().progress?.positionMs)
       }

       @Test
       fun refresh_failure_keepsCacheAndMarksFailed_untilNextSuccess() = runTest {
           repository.subscribe(repository.fetchFeed(FEED_URL).success())
           val podcastId = repository.observeSubscriptions().first().single().id
           val feed = remote.result

           remote.result = DataResult.Failure(DataError.Network)
           Assert.assertEquals(DataResult.Failure(DataError.Network), repository.refresh(podcastId))
           val failed = repository.observeSubscriptions().first().single()
           Assert.assertTrue(failed.isRefreshFailed)
           Assert.assertEquals(2, failed.episodeCount)

           remote.result = feed
           repository.refresh(podcastId)
           Assert.assertFalse(repository.observeSubscriptions().first().single().isRefreshFailed)
       }

       @Test
       fun refresh_episodeRemovedFromFeed_isKept() = runTest {
           repository.subscribe(repository.fetchFeed(FEED_URL).success())
           val podcastId = repository.observeSubscriptions().first().single().id

           remote.removeItem("1")
           repository.refresh(podcastId)

           Assert.assertEquals(2, repository.observeSubscriptions().first().single().episodeCount)
       }
   ```

3. `FakeFeedRemoteDataSource` 里 `fetch` 后面加两个模拟节目方操作的方法：

   ```kotlin
           /** 节目方发了新一集。 */
           fun addItem(n: String, publishedAt: String) {
               val feed = (result as DataResult.Success).data
               result = DataResult.Success(feed.copy(items = feed.items + item(n, publishedAt)))
           }

           /** 节目方下架了某一集。 */
           fun removeItem(n: String) {
               val feed = (result as DataResult.Success).data
               result = DataResult.Success(feed.copy(items = feed.items.filterNot { it.guid == n }))
           }
   ```

4. `companion object` 加 `val NOW: Instant = Instant.parse("2026-12-08T00:00:00Z")`；import 加 `java.time.Clock`、`java.time.ZoneOffset`。

**`DebugSeederTest`（修改，+1 个）**：`app/src/androidTest/java/com/echopod/debug/DebugSeederTest.kt`。

1. `setUp` 里两处构造：

   ```kotlin
           repository = PodcastRepositoryImpl(db, db.podcastDao(), db.episodeDao(), NoNetwork, clock)
           seeder = DebugSeeder(
               parser = RssParser(),
               repository = repository,
               progressDao = db.playbackProgressDao(),
               database = db,
               clock = clock,
           )
   ```

2. 在 `NoNetwork` 前面加测试和一个从 assets 读 feed 的假数据源：

   ```kotlin
       @Test
       fun trimLatest_thenRefresh_bringsBackOneNewEpisodePerPodcast() = runTest {
           seeder.seed(assets)
           val before = repository.observeSubscriptions().first().associateBy { it.id }

           val trimmed = seeder.trimLatest()
           // 刷新用另一个仓库实例：同一个数据库，但 feed 从 assets 读（debug 构建里由 SeedFeedInterceptor 做同样的事）
           val refresher = PodcastRepositoryImpl(db, db.podcastDao(), db.episodeDao(), AssetFeeds(assets), clock)
           val newCounts = before.keys.map { (refresher.refresh(it) as DataResult.Success).data }

           val after = repository.observeSubscriptions().first()
           assertEquals(seedFiles.size, trimmed)
           assertEquals(List(seedFiles.size) { 1 }, newCounts)
           assertTrue(after.all { it.hasNewEpisodes && it.unplayedCount == 1 })
           assertEquals(before.mapValues { it.value.episodeCount }, after.associate { it.id to it.episodeCount })
       }

       /** 按地址最后一段读 `assets/seed/` 里的样本，模拟 [SeedFeedInterceptor]。 */
       private class AssetFeeds(private val assets: AssetManager) : FeedRemoteDataSource {
           override suspend fun fetch(feedUrl: String): DataResult<RssFeed> {
               val file = feedUrl.substringAfterLast('/')
               return DataResult.Success(assets.open("${DebugSeeder.SEED_DIR}/$file").use(RssParser()::parse))
           }
       }
   ```

3. `companion object` 加 `val clock: Clock = Clock.fixed(NOW, ZoneOffset.UTC)`。

   原来的 `repository` 仍用 `NoNetwork`：种子写入走到网络就是 bug，这条保证不变。

**`HomeScreenTest`（修改，+2 个）**：`app/src/androidTest/java/com/echopod/presentation/feature/home/HomeScreenTest.kt`。类末尾：

```kotlin
    @Test
    fun pullDown_sendsRefresh() {
        setHome()

        rule.onNodeWithTag(HomeListTag).performTouchInput { swipeDown() }
        rule.waitForIdle()   // 松手后 onRefresh 在指示器的动画协程里调用

        assertTrue(HomeEvent.Refresh in events)
    }

    @Test
    fun refreshMessage_showsBannerAboveSections() {
        setHome(sample.copy(refreshMessage = UiMessage(R.string.home_refresh_all_failed)))

        rule.onNodeWithText(str(R.string.home_refresh_failed_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.home_refresh_all_failed)).assertIsDisplayed()
    }
```

import 加 `androidx.compose.ui.test.performTouchInput`、`androidx.compose.ui.test.swipeDown`、`com.echopod.core.common.message.UiMessage`。

**`EchoPodAppTest`（修改，数量不变）**：`createHomeViewModel` 多传一个参数，import 加 `com.echopod.domain.podcast.usecase.RefreshSubscriptionsUseCase`：

```kotlin
            observeContinueListening = ObserveContinueListeningUseCase(repository, repository),
            refreshSubscriptions = RefreshSubscriptionsUseCase(repository),
            clock = Clock.systemDefaultZone(),
```

---

## Step 8：验证

### 8.1 自动化

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
./gradlew :app:lintDebug
```

预期：单测 **100**；设备测试 **77**（补上第 2 周遗留的 1 个时为 78）；lint 0 个错误。

试写时整套设备测试第一次跑，`HomeScreenTest.medium_latestEpisodes_twoColumnCards` 偶发过一次 "No compose hierarchies found"（测试 Activity 还没起来），单独重跑该类两次都通过，和本日改动无关。再遇到时先重跑，连续失败再查。

### 8.2 人工检查（`Pixel_10_Pro_Fold` 模拟器）

```sh
./gradlew :app:installDebug
adb shell am broadcast -n com.echopod/.debug.DebugSeedReceiver
adb shell am broadcast -n com.echopod/.debug.DebugSeedReceiver --es command trim-latest
adb shell wm size 1080x2424      # 切到 Compact
```

| # | 操作 | 预期 |
|---|---|---|
| 1 | Step 0 装过第 3 周的包，直接装本日的包后打开 | 原有订阅都在（1 → 2 迁移生效），没有崩溃 |
| 2 | 写入种子 + `trim-latest` 后看首页 | 页头只有日期；订阅没有圆点；每个节目的最新一集不见了；"继续收听"消失（那一集的进度随之删除，见 6.4） |
| 3 | 在列表上下拉 | 指示器是 `card` 底、`brand` 色圈；松手后页头变"12月10日 · 3 个节目有更新"，三个订阅出现更新圆点，最新一集回来了 |
| 4 | 不再 `trim-latest`，再下拉一次 | 圆点仍在（没有新单集时不清圆点，周二打开节目详情才清） |
| 5 | 导入一个真实 RSS，开飞行模式后下拉 | 种子节目照常成功（不走网络），真实节目失败——不是"全部失败"，首页不提示 |
| 6 | 只保留真实节目（或不写种子数据，只导入真实节目），飞行模式下拉 | 列表顶部出现"刷新失败 / 网络不可用，显示的是缓存内容。下拉可以重试。"，数据都在；关掉飞行模式再下拉，提示消失 |
| 7 | 展开到 Expanded，在左栏下拉 | 只在左栏出现指示器；右栏"最新更新"随之变化 |
| 8 | 刷新进行中折叠 / 展开 | 指示器状态保留，刷新完成后正常收起 |

试写截图（第 2、3 步，Compact）：

![周一：trim-latest 之后、刷新之前](../assets/week-04-refresh-monday-before.png)

![周一：下拉刷新之后](../assets/week-04-refresh-monday-after.png)

验收完成后恢复模拟器：

```sh
adb shell wm size reset
```

---

## 提交顺序一览

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `feat(data):数据库版本 2 与订阅刷新` | Step 1、Step 2、Step 3 的文件，`2.json` | 编译通过；首页外观不变 |
| 2 | `feat(domain):添加刷新订阅 UseCase` | `RefreshSubscriptionsUseCase.kt` | 编译通过 |
| 3 | `feat(home):首页下拉刷新` | `EchoPodPullToRefresh.kt`、首页 5 个文件、`strings.xml` | 能下拉，种子节目刷新失败（拦截器还没加） |
| 4 | `chore(debug):种子节目支持刷新与删除最新一集` | `NetworkModule.kt`、debug 源集 4 个文件 | 8.2 第 2–4 步 |
| 5 | `test(refresh):添加刷新、迁移与首页下拉测试` | Step 7 的全部文件 | 单测 100、设备测试 77 |

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| 已安装用户的数据库升级失败 | AutoMigration + 迁移测试；8.2 第 1 步在真实升级路径上再验一次 |
| 大 feed（上千集）每次刷新都整批 upsert，慢 | 一个事务写入，Room 只在提交时通知一次；第 7 周加 ETag 后没变化的 feed 不再下载和写库 |
| 有的节目 guid 不稳定（每次请求都变），每次刷新都"全是新单集" | 新单集数会异常大、单集数翻倍。目前没遇到；遇到时改为 guid 缺失或变化时按音频地址去重，记进第 7 周增量刷新 |
| `trim-latest` 删掉了"继续收听"那一集的进度 | 只影响 debug 演示；要恢复就重新发一次种子广播 |

---

## 下一步（本文档之外）

周二：节目详情页 `PodcastRoute(podcastId)`。打开详情时更新 `lastViewedAt`、清除 `hasNewEpisodes`（本日的未听数和圆点随之清零）；首页封面接 `artworkUrl`。见 [week-04-podcast-tuesday.md](week-04-podcast-tuesday.md)。
