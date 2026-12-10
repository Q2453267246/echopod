# EchoPod 编码步骤：第 3 周周一 · 数据层 —— 依赖兼容性验证、Room 实体与 DAO

> 架构：Clean Architecture + MVVM ｜ 本日只写 data 层（Room）+ Hilt 模块，**不写 UI、不改首页**
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 3 周周一 · 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 2 后半第 2 步（Room）· 整体计划 [week-03-plan.md](week-03-plan.md)
>
> 前置文档：[week-02-home-monday.md](../week-02/week-02-home-monday.md)（domain 模型与仓库接口）、[week-02-home-friday.md](../week-02/week-02-home-friday.md)（M1 首页验收）
>
> **验证情况**：2026-12-08 在临时 worktree（基于提交 `4cb5558`）里按本文代码完整试写了一遍，你的工作区没有改动。
> - `assembleDebug` 通过；Room 编译期没有警告；`app/schemas/com.echopod.data.local.EchoPodDatabase/1.json` 自动生成。
> - `testDebugUnitTest` 共 **51** 个通过（原有 49 + 本文 2）。
> - `connectedDebugAndroidTest`：本文新增的 DAO 测试 **8** 个在 `emulator-5554`（`Pixel_10_Pro_Fold`，API 37）上全部通过。
> - 依赖验证的结果见 Step 1：**OkHttp 不能用最新版 5.5.1**，改用 5.3.2。

---

## 0. 现状与目标

**已完成：** 首页三种断点（Fake 数据，M1）；domain 模型 `Podcast`、`Episode`、`PlaybackProgress`、`EpisodeWithPodcast` 和仓库接口 `PodcastRepository`、`EpisodeRepository`（第 2 周周一）。

**本日要做：**

1. **上午：依赖兼容性验证**（Step 1）。本周要用的 Room、OkHttp、DataStore 一次加进来，确认它们能和 `compileSdk 35`、AGP 8.13.2、KSP `2.2.21-2.0.5` 一起编过。
2. **下午：Room**（Step 2–5）。三张表（节目、单集、收听进度）、两个 DAO 的查询正好对应首页的三个数据来源，再加实体 ↔ domain 的映射和 Hilt 模块。
3. **测试**（Step 6）：DAO 测试 8 个（androidTest，内存数据库），映射测试 2 个（JVM）。

**不做：** 网络、RSS（周二、周三）；把首页换成真实仓库（周三）；章节表 `ChapterEntity`（阶段 6）；写收听进度（第 4–5 周）。

**完成标准：**

1. `./gradlew :app:assembleDebug` 通过，`app/schemas/` 下生成 `1.json`。
2. `./gradlew :app:testDebugUnitTest` 51 个通过。
3. DAO 测试 8 个在模拟器上通过。
4. 首页仍然显示 Fake 数据（本日不改 DI 绑定）。

### 设计决定

| # | 决定 | 原因 |
|---|---|---|
| 1 | OkHttp 用 **5.3.2**，不用最新的 5.5.1 | 5.5.1 的 AAR 要求 `compileSdk 37`，5.4.0 起要求 36；本周不升级 compileSdk（[week-03-plan.md](week-03-plan.md) §1.4）。Room 2.8.5、DataStore 1.3.0 用最新版没有问题 |
| 2 | 实体字段和 domain 模型一一对应，**不提前加** `showNotesHtml`、`chaptersUrl` 列 | 和第 2 周周一设计决定 3 一致：只加用到的字段。阶段 6 加列时用 `exportSchema` 生成的 JSON 写迁移（发布前也可以用 `AutoMigration`） |
| 3 | 时间在库里存 **epoch 毫秒（`Long`）**，不写 `TypeConverter` | 只有三个时间字段，映射函数里 `Instant.ofEpochMilli` 一行搞定；SQL 里也能直接比较、排序 |
| 4 | 写入一律用 **`@Upsert`**，不用 `@Insert(onConflict = REPLACE)` | REPLACE 的实现是"先删再插"，会触发外键级联：重新写一次节目，它的单集和收听进度全被删掉。测试 `upsertPodcast_keepsEpisodes`、`upsertAll_again_keepsProgress` 专门盯这一点 |
| 5 | `episodeCount` 不存列，查询时用 `COUNT` 子查询 | 存列就要在每次增删单集时同步，容易不一致 |
| 6 | 单集表的索引是 `(podcastId, publishedAt)` 组合索引 | 外键列 `podcastId` 必须有索引（否则 Room 警告、级联删除全表扫描）；组合索引同时覆盖"某节目的单集按时间排序"（第 4 周节目详情） |
| 7 | 收听进度单独一张表，主键 `episodeId`，外键级联删除 | 没听过的单集没有这一行；首页用 `LEFT JOIN` 一次带出（第 2 周周一设计决定 1） |
| 8 | DAO 测试放 **androidTest**（内存 Room），不引入 Robolectric | 和计划设计决定 6 一致；真实 SQLite 才能验证 `@Upsert` 不触发级联 |
| 9 | 新增 `PlaybackProgressDao`，本周只有 `upsert` 一个方法 | DAO 测试和周三的 Debug 种子数据要写进度；第 4–5 周播放时在它上面加方法 |

---

## 0.1 文件位置一览（新建 / 修改哪些文件、放在哪个包）

源码根目录：`app/src/main/java/com/echopod/`（包名前缀 `com.echopod`）；JVM 测试根目录：`app/src/test/java/com/echopod/`；设备测试根目录：`app/src/androidTest/java/com/echopod/`。

```text
（项目根）
├── build.gradle.kts                          # 修改：声明 Room Gradle 插件（Step 1）
├── gradle/libs.versions.toml                 # 修改：Room、OkHttp、DataStore（Step 1）
└── app/
    ├── build.gradle.kts                      # 修改：依赖、room { schemaDirectory }（Step 1）
    ├── schemas/com.echopod.data.local.EchoPodDatabase/
    │   └── 1.json                            # 自动生成，提交进仓库（Step 4）
    └── src/
        ├── main/java/com/echopod/
        │   ├── data/
        │   │   ├── local/
        │   │   │   └── EchoPodDatabase.kt                # 新建（Step 4）
        │   │   ├── podcast/local/                        # 新建包
        │   │   │   ├── PodcastEntity.kt                  # 新建（Step 2）
        │   │   │   ├── EpisodeEntity.kt                  # 新建（Step 2）
        │   │   │   ├── PodcastDao.kt                     # 新建（Step 3）
        │   │   │   ├── EpisodeDao.kt                     # 新建（Step 3）
        │   │   │   └── PodcastLocalMappers.kt            # 新建（Step 5）
        │   │   └── playback/local/                       # 新建包
        │   │       ├── PlaybackProgressEntity.kt         # 新建（Step 2）
        │   │       └── PlaybackProgressDao.kt            # 新建（Step 3）
        │   └── di/
        │       └── DatabaseModule.kt                     # 新建（Step 4）
        ├── test/java/com/echopod/data/podcast/local/
        │   └── PodcastLocalMappersTest.kt                # 新建（Step 6）
        └── androidTest/java/com/echopod/data/podcast/local/
            ├── PodcastDaoTest.kt                         # 新建（Step 6）
            └── EpisodeDaoTest.kt                         # 新建（Step 6）
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `build.gradle.kts`（根） | `build.gradle.kts` | —（构建脚本） | 修改 | Step 1 |
| `libs.versions.toml` | `gradle/libs.versions.toml` | —（版本目录） | 修改 | Step 1 |
| `build.gradle.kts`（app） | `app/build.gradle.kts` | —（构建脚本） | 修改 | Step 1 |
| `PodcastEntity.kt` | `app/src/main/java/com/echopod/data/podcast/local/PodcastEntity.kt` | `com.echopod.data.podcast.local` | 新建 | Step 2 |
| `EpisodeEntity.kt` | `app/src/main/java/com/echopod/data/podcast/local/EpisodeEntity.kt` | `com.echopod.data.podcast.local` | 新建 | Step 2 |
| `PlaybackProgressEntity.kt` | `app/src/main/java/com/echopod/data/playback/local/PlaybackProgressEntity.kt` | `com.echopod.data.playback.local` | 新建 | Step 2 |
| `PodcastDao.kt` | `app/src/main/java/com/echopod/data/podcast/local/PodcastDao.kt` | `com.echopod.data.podcast.local` | 新建 | Step 3 |
| `EpisodeDao.kt` | `app/src/main/java/com/echopod/data/podcast/local/EpisodeDao.kt` | `com.echopod.data.podcast.local` | 新建 | Step 3 |
| `PlaybackProgressDao.kt` | `app/src/main/java/com/echopod/data/playback/local/PlaybackProgressDao.kt` | `com.echopod.data.playback.local` | 新建 | Step 3 |
| `EchoPodDatabase.kt` | `app/src/main/java/com/echopod/data/local/EchoPodDatabase.kt` | `com.echopod.data.local` | 新建 | Step 4 |
| `DatabaseModule.kt` | `app/src/main/java/com/echopod/di/DatabaseModule.kt` | `com.echopod.di` | 新建 | Step 4 |
| `1.json` | `app/schemas/com.echopod.data.local.EchoPodDatabase/1.json` | —（自动生成） | 新建 | Step 4 |
| `PodcastLocalMappers.kt` | `app/src/main/java/com/echopod/data/podcast/local/PodcastLocalMappers.kt` | `com.echopod.data.podcast.local` | 新建 | Step 5 |
| `PodcastLocalMappersTest.kt` | `app/src/test/java/com/echopod/data/podcast/local/PodcastLocalMappersTest.kt` | `com.echopod.data.podcast.local` | 新建 | Step 6 |
| `PodcastDaoTest.kt` | `app/src/androidTest/java/com/echopod/data/podcast/local/PodcastDaoTest.kt` | `com.echopod.data.podcast.local` | 新建 | Step 6 |
| `EpisodeDaoTest.kt` | `app/src/androidTest/java/com/echopod/data/podcast/local/EpisodeDaoTest.kt` | `com.echopod.data.podcast.local` | 新建 | Step 6 |

**为什么这样放：**

- **`data/<feature>/local/`**（路线图 §3.1）：节目和单集的表、DAO 放 `data/podcast/local`；收听进度是播放的概念（第 4 周播放服务写入），放 `data/playback/local`，和 domain 的 `domain/playback/model/PlaybackProgress` 对应。
- **`EchoPodDatabase` 在 `data/local`**：数据库横跨多个功能（节目、播放，以后还有下载、队列），不属于某一个功能包。
- **映射放 `data/podcast/local`**：实体是 data 层的内部类型，domain 不知道它们的存在；映射函数和实体放一起。
- **`DatabaseModule` 在 `di/`**：和已有的 `PodcastModule`、`PlaybackModule` 一样，Hilt 模块集中放。
- **DAO 测试放 `androidTest`、映射测试放 `test`**：DAO 需要真实 SQLite；映射是纯 Kotlin，JVM 上跑得快。测试和被测类同包。

---

## Step 0：开工前

1. 第 2 周的改动全部提交，M1 验收完成（[week-02-home-friday.md](../week-02/week-02-home-friday.md) Step 6）。
2. 确认起点：`./gradlew :app:testDebugUnitTest` 49 个通过；`connectedDebugAndroidTest` 46 个通过。
3. 模拟器 `emulator-5554` 开着（Step 6 跑 DAO 测试要用）。

---

## Step 1：依赖兼容性验证（上午）

**文件**：`gradle/libs.versions.toml`、根 `build.gradle.kts`、`app/build.gradle.kts`（构建文件，没有包名）。

### 1.1 先试最新版

接入当天先查最新稳定版（Google Maven / Maven Central 的 `maven-metadata.xml`），全部写进去跑一次 `assembleDebug`。2026-12-08 查到的版本：Room 2.8.5、DataStore 1.3.0、OkHttp 5.5.1。

`assembleDebug` 失败在 `checkDebugAarMetadata`：

```text
Dependency 'com.squareup.okhttp3:okhttp-android:5.5.1' requires libraries and applications that
depend on it to compile against version 37 or later of the Android APIs.
:app is currently compiled against android-35.
```

### 1.2 找能用的最高版本

逐个看 `okhttp-android` AAR 里的 `META-INF/com/android/build/gradle/aar-metadata.properties`：

| 版本 | `minCompileSdk` |
|---|---|
| 5.3.2 | 1（无要求） |
| 5.4.0 | 36 |
| 5.5.1 | 37 |

用 **5.3.2**。Room 2.8.5、DataStore 1.3.0 没有报 AAR 问题，保持最新版。

> 以后想升 OkHttp，需要先把 `compileSdk` 升到 36 / 37（单独一个提交，见路线图 §5"新版 AndroidX 库要求更高 compileSdk"）。

### 1.3 `gradle/libs.versions.toml`

`[versions]` 里，`hilt-navigation-compose` 下面加：

```toml
room = "2.8.5"                # Room Gradle 插件同版本，见 [plugins]
okhttp = "5.3.2"              # 5.4 起要求 compileSdk 36，5.5 要求 37
datastore = "1.3.0"
```

`[libraries]` 末尾加：

```toml
room-runtime = { module = "androidx.room:room-runtime", version.ref = "room" }
room-ktx = { module = "androidx.room:room-ktx", version.ref = "room" }
room-compiler = { module = "androidx.room:room-compiler", version.ref = "room" }
okhttp = { module = "com.squareup.okhttp3:okhttp", version.ref = "okhttp" }
datastore-preferences = { module = "androidx.datastore:datastore-preferences", version.ref = "datastore" }
```

`[plugins]` 末尾加：

```toml
room = { id = "androidx.room", version.ref = "room" }
```

### 1.4 根 `build.gradle.kts`

```kotlin
plugins {
    // ……原有插件……
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false   // 新增
}
```

### 1.5 `app/build.gradle.kts`

```kotlin
plugins {
    // ……原有插件……
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)   // 新增
}

android { /* 不变 */ }

// 新增：Room 把每个版本的 schema JSON 写到 app/schemas/，提交进仓库，以后写迁移用
room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    // ……原有依赖……
    implementation(libs.hilt.navigation.compose)
    implementation(libs.room.runtime)        // 新增
    implementation(libs.room.ktx)            // 新增：withTransaction（周三用）
    ksp(libs.room.compiler)                  // 新增：和 Hilt 一样用 KSP
    implementation(libs.okhttp)              // 新增：周三用，今天只验证能编过
    implementation(libs.datastore.preferences) // 新增：周三用

    // ……
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.kotlinx.coroutines.test)   // 新增：DAO 测试里用 runTest
}
```

KSP 已经为 Hilt 配好（`ksp = "2.2.21-2.0.5"`），Room 直接用，不需要 kapt。

### 1.6 验证

```sh
./gradlew :app:assembleDebug
```

通过即可。这一步单独提交（提交 1），出问题时容易回退。

---

## Step 2：实体（三张表）

**文件**：`data/podcast/local/PodcastEntity.kt`、`data/podcast/local/EpisodeEntity.kt`（包 `com.echopod.data.podcast.local`）；`data/playback/local/PlaybackProgressEntity.kt`（包 `com.echopod.data.playback.local`）。

### 2.1 `PodcastEntity`

`feedUrl` 加唯一索引：同一个地址不会存两份（`id` 本来就由地址生成，见周二 `FeedIds`，唯一索引是第二道保险）。

```kotlin
package com.echopod.data.podcast.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 表 `podcasts`：一个节目（RSS 的 `<channel>`）。字段和 domain [com.echopod.domain.podcast.model.Podcast] 一一对应，
 * 只有 `episodeCount` 不存，由 [PodcastDao.observeSubscribed] 查询时统计。
 *
 * @param lastUpdatedAt 最新一集的发布时间，epoch 毫秒。
 */
@Entity(
    tableName = "podcasts",
    indices = [Index(value = ["feedUrl"], unique = true)],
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
)
```

### 2.2 `EpisodeEntity`

```kotlin
package com.echopod.data.podcast.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 表 `episodes`：一期单集（RSS 的 `<item>`）。删除节目时级联删除它的单集。
 *
 * `(podcastId, publishedAt)` 索引同时服务两种查询：按节目取单集（第 4 周节目详情）、按发布时间排序（首页最新更新）。
 *
 * @param publishedAt 发布时间，epoch 毫秒。
 */
@Entity(
    tableName = "episodes",
    foreignKeys = [
        ForeignKey(
            entity = PodcastEntity::class,
            parentColumns = ["id"],
            childColumns = ["podcastId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["podcastId", "publishedAt"])],
)
data class EpisodeEntity(
    @PrimaryKey val id: String,
    val podcastId: String,
    val title: String,
    val summary: String,
    val publishedAt: Long,
    val durationMs: Long,
    val audioUrl: String,
    val number: Int?,
    val sizeBytes: Long?,
)
```

### 2.3 `PlaybackProgressEntity`

```kotlin
package com.echopod.data.playback.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import com.echopod.data.podcast.local.EpisodeEntity

/**
 * 表 `playback_progress`：一期单集的收听进度，没听过的单集没有这一行。删除单集时级联删除进度。
 *
 * 本周只读（首页"继续收听"、已听完变灰）；第 4–5 周 Media3 播放时写入。
 *
 * @param lastPlayedAt 最近一次收听的时间，epoch 毫秒。
 */
@Entity(
    tableName = "playback_progress",
    foreignKeys = [
        ForeignKey(
            entity = EpisodeEntity::class,
            parentColumns = ["id"],
            childColumns = ["episodeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PlaybackProgressEntity(
    @PrimaryKey val episodeId: String,
    val positionMs: Long,
    val isCompleted: Boolean,
    val lastPlayedAt: Long,
)
```

---

## Step 3：DAO

**文件**：`data/podcast/local/PodcastDao.kt`、`data/podcast/local/EpisodeDao.kt`（包 `com.echopod.data.podcast.local`）；`data/playback/local/PlaybackProgressDao.kt`（包 `com.echopod.data.playback.local`）。

DAO 的查询和仓库接口一一对应，周三的 `PodcastRepositoryImpl` 只做映射：

| 仓库方法（domain） | DAO 查询 |
|---|---|
| `PodcastRepository.observeSubscriptions()` | `PodcastDao.observeSubscribed()` |
| `EpisodeRepository.observeLatestEpisodes(limit)` | `EpisodeDao.observeLatest(limit)` |
| `EpisodeRepository.observeRecentlyPlayed(limit)` | `EpisodeDao.observeRecentlyPlayed(limit)` |

### 3.1 `PodcastDao`

```kotlin
package com.echopod.data.podcast.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** 节目 + 单集数（`COUNT` 子查询得到，不存列）。 */
data class PodcastWithEpisodeCount(
    @Embedded val podcast: PodcastEntity,
    val episodeCount: Int,
)

@Dao
interface PodcastDao {
    /** 所有已订阅的节目，带单集数；节目或单集变化时重新发射。 */
    @Query(
        """
        SELECT p.*, (SELECT COUNT(*) FROM episodes e WHERE e.podcastId = p.id) AS episodeCount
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
}
```

### 3.2 `EpisodeDao`

`EpisodeWithProgress` 用两个 `@Embedded`：进度表的列在 SQL 里加 `progress_` 前缀，对应 `@Embedded(prefix = "progress_")`；`LEFT JOIN` 没匹配到时这几列全是 NULL，Room 把 `progress` 设为 null。

`observeRecentlyPlayed` **不**过滤已退订的节目：这条规则在 `ObserveContinueListeningUseCase` 里（第 2 周周一），和 Fake 仓库的行为保持一致。

```kotlin
package com.echopod.data.podcast.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Query
import androidx.room.Upsert
import com.echopod.data.playback.local.PlaybackProgressEntity
import kotlinx.coroutines.flow.Flow

/** 单集 + 收听进度（`LEFT JOIN`，没听过时 [progress] 为 null）。 */
data class EpisodeWithProgress(
    @Embedded val episode: EpisodeEntity,
    @Embedded(prefix = "progress_") val progress: PlaybackProgressEntity?,
)

@Dao
interface EpisodeDao {
    /** 已订阅节目的单集，按发布时间从新到旧，最多 [limit] 条；带收听进度。 */
    @Query(
        """
        SELECT e.*, $PROGRESS_COLUMNS
        FROM episodes e
        INNER JOIN podcasts p ON p.id = e.podcastId
        LEFT JOIN playback_progress pp ON pp.episodeId = e.id
        WHERE p.isSubscribed = 1
        ORDER BY e.publishedAt DESC
        LIMIT :limit
        """,
    )
    fun observeLatest(limit: Int): Flow<List<EpisodeWithProgress>>

    /** 有收听记录的单集（含已听完、含已退订节目），按最近收听时间从新到旧，最多 [limit] 条。 */
    @Query(
        """
        SELECT e.*, $PROGRESS_COLUMNS
        FROM playback_progress pp
        INNER JOIN episodes e ON e.id = pp.episodeId
        ORDER BY pp.lastPlayedAt DESC
        LIMIT :limit
        """,
    )
    fun observeRecentlyPlayed(limit: Int): Flow<List<EpisodeWithProgress>>

    /** 插入或更新；不会删除旧行，所以已有的收听进度保留（见 [PodcastDao.upsert] 的说明）。 */
    @Upsert
    suspend fun upsertAll(episodes: List<EpisodeEntity>)

    private companion object {
        /** 进度表的列加上 `progress_` 前缀，对应 [EpisodeWithProgress.progress] 的 `@Embedded(prefix)`。 */
        const val PROGRESS_COLUMNS =
            "pp.episodeId AS progress_episodeId, pp.positionMs AS progress_positionMs, " +
                "pp.isCompleted AS progress_isCompleted, pp.lastPlayedAt AS progress_lastPlayedAt"
    }
}
```

### 3.3 `PlaybackProgressDao`

```kotlin
package com.echopod.data.playback.local

import androidx.room.Dao
import androidx.room.Upsert

@Dao
interface PlaybackProgressDao {
    /** 写入或更新一条进度。本周只有 DAO 测试和 Debug 种子数据调用；第 4–5 周播放时使用。 */
    @Upsert
    suspend fun upsert(progress: PlaybackProgressEntity)
}
```

---

## Step 4：数据库与 Hilt 模块

**文件**：`data/local/EchoPodDatabase.kt`（包 `com.echopod.data.local`）；`di/DatabaseModule.kt`（包 `com.echopod.di`）。

### 4.1 `EchoPodDatabase`

```kotlin
package com.echopod.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.echopod.data.playback.local.PlaybackProgressDao
import com.echopod.data.playback.local.PlaybackProgressEntity
import com.echopod.data.podcast.local.EpisodeDao
import com.echopod.data.podcast.local.EpisodeEntity
import com.echopod.data.podcast.local.PodcastDao
import com.echopod.data.podcast.local.PodcastEntity

/**
 * EchoPod 本地数据库，离线优先的唯一数据源（路线图 §3.5）。
 *
 * `exportSchema = true`：每个版本的 schema JSON 写到 `app/schemas/`，提交进仓库，以后加列时用它写迁移。
 */
@Database(
    entities = [PodcastEntity::class, EpisodeEntity::class, PlaybackProgressEntity::class],
    version = 1,
    exportSchema = true,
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

### 4.2 `DatabaseModule`

数据库是单例；DAO 不加 `@Singleton`，Room 内部已经缓存了实例。

```kotlin
package com.echopod.di

import android.content.Context
import androidx.room.Room
import com.echopod.data.local.EchoPodDatabase
import com.echopod.data.playback.local.PlaybackProgressDao
import com.echopod.data.podcast.local.EpisodeDao
import com.echopod.data.podcast.local.PodcastDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): EchoPodDatabase =
        Room.databaseBuilder(context, EchoPodDatabase::class.java, EchoPodDatabase.NAME).build()

    @Provides
    fun providePodcastDao(database: EchoPodDatabase): PodcastDao = database.podcastDao()

    @Provides
    fun provideEpisodeDao(database: EchoPodDatabase): EpisodeDao = database.episodeDao()

    @Provides
    fun providePlaybackProgressDao(database: EchoPodDatabase): PlaybackProgressDao = database.playbackProgressDao()
}
```

此时 Hilt 图里有了数据库，但还没有任何类注入它，App 行为不变。

### 4.3 schema JSON

`assembleDebug` 后生成 `app/schemas/com.echopod.data.local.EchoPodDatabase/1.json`，**提交进仓库**。以后改表结构时把 `version` 改成 2，Room 会生成 `2.json`，再按两份 JSON 写迁移。

---

## Step 5：实体 ↔ domain 映射

**文件**：`data/podcast/local/PodcastLocalMappers.kt`（包 `com.echopod.data.podcast.local`）。

写成顶层扩展函数，和周二的 `RssFeed.toParsedFeed()` 风格一致。`Episode.toEntity()` 不写进度：进度只由播放流程写入，刷新单集时不能把进度覆盖掉。

```kotlin
package com.echopod.data.podcast.local

import com.echopod.data.playback.local.PlaybackProgressEntity
import com.echopod.domain.playback.model.PlaybackProgress
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.Podcast
import java.time.Instant

// Room 实体 ↔ domain 模型。时间在库里存 epoch 毫秒，domain 里是 Instant。

fun PodcastWithEpisodeCount.toDomain(): Podcast = podcast.toDomain(episodeCount)

fun PodcastEntity.toDomain(episodeCount: Int = 0): Podcast = Podcast(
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
)

fun Podcast.toEntity(): PodcastEntity = PodcastEntity(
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
)

fun EpisodeWithProgress.toDomain(): Episode = episode.toDomain(progress?.toDomain())

fun EpisodeEntity.toDomain(progress: PlaybackProgress? = null): Episode = Episode(
    id = id,
    podcastId = podcastId,
    title = title,
    publishedAt = Instant.ofEpochMilli(publishedAt),
    durationMs = durationMs,
    audioUrl = audioUrl,
    summary = summary,
    number = number,
    sizeBytes = sizeBytes,
    progress = progress,
)

/** 不写进度：进度单独存在 `playback_progress` 表，由播放流程写入。 */
fun Episode.toEntity(): EpisodeEntity = EpisodeEntity(
    id = id,
    podcastId = podcastId,
    title = title,
    summary = summary,
    publishedAt = publishedAt.toEpochMilli(),
    durationMs = durationMs,
    audioUrl = audioUrl,
    number = number,
    sizeBytes = sizeBytes,
)

fun PlaybackProgressEntity.toDomain(): PlaybackProgress = PlaybackProgress(
    episodeId = episodeId,
    positionMs = positionMs,
    isCompleted = isCompleted,
    lastPlayedAt = Instant.ofEpochMilli(lastPlayedAt),
)
```

---

## Step 6：测试

### 6.1 `PodcastLocalMappersTest`（JVM，2 个）

**文件**：`app/src/test/java/com/echopod/data/podcast/local/PodcastLocalMappersTest.kt`（包 `com.echopod.data.podcast.local`）。

```kotlin
package com.echopod.data.podcast.local

import com.echopod.data.playback.local.PlaybackProgressEntity
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.Podcast
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class PodcastLocalMappersTest {

    @Test
    fun podcast_roundTrip_keepsAllStoredFields() {
        val podcast = Podcast(
            id = "p1",
            feedUrl = "https://example.com/feed.xml",
            title = "城市漫游者",
            author = "阿岚",
            description = "简介",
            artworkUrl = "https://example.com/cover.jpg",
            category = "文化",
            episodeCount = 58,
            lastUpdatedAt = Instant.ofEpochMilli(1_700_000_000_000),
            isSubscribed = true,
            hasNewEpisodes = true,
        )

        // episodeCount 不存列，由查询统计后传回来
        val restored = PodcastWithEpisodeCount(podcast.toEntity(), episodeCount = 58).toDomain()

        assertEquals(podcast, restored)
    }

    @Test
    fun episode_roundTrip_withProgress() {
        val episode = Episode(
            id = "e1",
            podcastId = "p1",
            title = "第 88 期",
            publishedAt = Instant.ofEpochMilli(1_700_000_000_000),
            durationMs = 3_600_000,
            audioUrl = "https://example.com/88.mp3",
            summary = "简介",
            number = 88,
            sizeBytes = 1024,
        )
        val progress = PlaybackProgressEntity(
            episodeId = "e1",
            positionMs = 1_000,
            isCompleted = false,
            lastPlayedAt = 1_700_000_100_000,
        )

        val restored = EpisodeWithProgress(episode.toEntity(), progress).toDomain()

        assertEquals(episode.copy(progress = progress.toDomain()), restored)
        assertEquals(Instant.ofEpochMilli(1_700_000_100_000), restored.progress?.lastPlayedAt)
    }
}
```

### 6.2 `PodcastDaoTest`（androidTest，3 个）

**文件**：`app/src/androidTest/java/com/echopod/data/podcast/local/PodcastDaoTest.kt`（包 `com.echopod.data.podcast.local`）。

文件末尾的 `podcast()`、`episode()` 是 `internal` 顶层函数，`EpisodeDaoTest` 也用。

```kotlin
package com.echopod.data.podcast.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.echopod.data.local.EchoPodDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PodcastDaoTest {
    private lateinit var db: EchoPodDatabase
    private lateinit var podcastDao: PodcastDao
    private lateinit var episodeDao: EpisodeDao

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, EchoPodDatabase::class.java).build()
        podcastDao = db.podcastDao()
        episodeDao = db.episodeDao()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun observeSubscribed_onlySubscribed_withEpisodeCount() = runTest {
        podcastDao.upsert(podcast("a", subscribed = true))
        podcastDao.upsert(podcast("b", subscribed = false))
        episodeDao.upsertAll(listOf(episode("a1", "a", 1), episode("a2", "a", 2), episode("b1", "b", 3)))

        val result = podcastDao.observeSubscribed().first()

        assertEquals(listOf("a"), result.map { it.podcast.id })
        assertEquals(2, result.single().episodeCount)
    }

    @Test
    fun upsertPodcast_keepsEpisodes() = runTest {
        podcastDao.upsert(podcast("a", subscribed = false))
        episodeDao.upsertAll(listOf(episode("a1", "a", 1)))

        // 订阅时会再写一次节目；如果用 REPLACE，这一步会级联删掉单集
        podcastDao.upsert(podcast("a", subscribed = true))

        assertEquals(1, podcastDao.observeSubscribed().first().single().episodeCount)
    }

    @Test
    fun setSubscribed_false_hidesPodcast() = runTest {
        podcastDao.upsert(podcast("a", subscribed = true))

        podcastDao.setSubscribed("a", subscribed = false)

        assertTrue(podcastDao.observeSubscribed().first().isEmpty())
    }
}

internal fun podcast(id: String, subscribed: Boolean) = PodcastEntity(
    id = id,
    feedUrl = "https://example.com/$id.xml",
    title = "节目 $id",
    author = "主播",
    description = "",
    artworkUrl = null,
    category = null,
    lastUpdatedAt = 0,
    isSubscribed = subscribed,
    hasNewEpisodes = false,
)

internal fun episode(id: String, podcastId: String, publishedAt: Long) = EpisodeEntity(
    id = id,
    podcastId = podcastId,
    title = "单集 $id",
    summary = "",
    publishedAt = publishedAt,
    durationMs = 60_000,
    audioUrl = "https://example.com/$id.mp3",
    number = null,
    sizeBytes = null,
)
```

### 6.3 `EpisodeDaoTest`（androidTest，5 个）

**文件**：`app/src/androidTest/java/com/echopod/data/podcast/local/EpisodeDaoTest.kt`（包 `com.echopod.data.podcast.local`）。

`deletePodcast_cascadesToEpisodesAndProgress` 直接执行 SQL 删除，因为本周没有删除节目的 DAO 方法（退订只是 `setSubscribed(false)`，保留数据）。

```kotlin
package com.echopod.data.podcast.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.echopod.data.local.EchoPodDatabase
import com.echopod.data.playback.local.PlaybackProgressEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EpisodeDaoTest {
    private lateinit var db: EchoPodDatabase
    private lateinit var podcastDao: PodcastDao
    private lateinit var episodeDao: EpisodeDao

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, EchoPodDatabase::class.java).build()
        podcastDao = db.podcastDao()
        episodeDao = db.episodeDao()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun observeLatest_subscribedOnly_newestFirst_limited() = runTest {
        podcastDao.upsert(podcast("a", subscribed = true))
        podcastDao.upsert(podcast("b", subscribed = false))
        episodeDao.upsertAll(
            listOf(episode("a1", "a", 1), episode("a2", "a", 2), episode("a3", "a", 3), episode("b9", "b", 9)),
        )

        val latest = episodeDao.observeLatest(limit = 2).first()

        assertEquals(listOf("a3", "a2"), latest.map { it.episode.id })
    }

    @Test
    fun observeLatest_joinsProgress() = runTest {
        podcastDao.upsert(podcast("a", subscribed = true))
        episodeDao.upsertAll(listOf(episode("a1", "a", 1), episode("a2", "a", 2)))
        db.playbackProgressDao().upsert(progress("a1", lastPlayedAt = 10))

        val latest = episodeDao.observeLatest(limit = 10).first().associateBy { it.episode.id }

        assertEquals(30_000L, latest.getValue("a1").progress?.positionMs)
        assertNull(latest.getValue("a2").progress)
    }

    @Test
    fun upsertAll_again_keepsProgress() = runTest {
        podcastDao.upsert(podcast("a", subscribed = true))
        episodeDao.upsertAll(listOf(episode("a1", "a", 1)))
        db.playbackProgressDao().upsert(progress("a1", lastPlayedAt = 10))

        // 刷新时同一集会再写一次（标题可能改了）
        episodeDao.upsertAll(listOf(episode("a1", "a", 1).copy(title = "新标题")))

        val recent = episodeDao.observeRecentlyPlayed(limit = 10).first().single()
        assertEquals("新标题", recent.episode.title)
        assertEquals(30_000L, recent.progress?.positionMs)
    }

    @Test
    fun observeRecentlyPlayed_newestPlayedFirst() = runTest {
        podcastDao.upsert(podcast("a", subscribed = true))
        episodeDao.upsertAll(listOf(episode("a1", "a", 1), episode("a2", "a", 2), episode("a3", "a", 3)))
        db.playbackProgressDao().upsert(progress("a1", lastPlayedAt = 20))
        db.playbackProgressDao().upsert(progress("a2", lastPlayedAt = 10))

        val recent = episodeDao.observeRecentlyPlayed(limit = 10).first()

        assertEquals(listOf("a1", "a2"), recent.map { it.episode.id })
    }

    @Test
    fun deletePodcast_cascadesToEpisodesAndProgress() = runTest {
        podcastDao.upsert(podcast("a", subscribed = true))
        episodeDao.upsertAll(listOf(episode("a1", "a", 1)))
        db.playbackProgressDao().upsert(progress("a1", lastPlayedAt = 10))

        db.openHelper.writableDatabase.execSQL("DELETE FROM podcasts WHERE id = 'a'")

        assertTrue(episodeDao.observeRecentlyPlayed(limit = 10).first().isEmpty())
        assertTrue(episodeDao.observeLatest(limit = 10).first().isEmpty())
    }

    private fun progress(episodeId: String, lastPlayedAt: Long) = PlaybackProgressEntity(
        episodeId = episodeId,
        positionMs = 30_000,
        isCompleted = false,
        lastPlayedAt = lastPlayedAt,
    )
}
```

---

## Step 7：验证

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=com.echopod.data
```

预期：

- 构建通过，`app/schemas/.../1.json` 生成；
- 单测 **51** 个通过（49 + `PodcastLocalMappersTest` 2）；
- 第三条命令只跑 `com.echopod.data` 包下的设备测试：**8** 个通过（`PodcastDaoTest` 3 + `EpisodeDaoTest` 5）。下班前再跑一次完整的 `connectedDebugAndroidTest`，应为 **54** 个（46 + 8）。

> 试写时的完整设备测试数是 53：试写基于的提交 `4cb5558` 还没有第 2 周周五的 `EchoPodAppTest.layoutSwitch_keepsTabAndPlaybackState`，少 1 个。

首页手动看一眼：仍是 Fake 数据，和上周一样。

---

## 提交顺序一览

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `build: add room, okhttp and datastore` | `libs.versions.toml`、根 / app `build.gradle.kts` | `assembleDebug` 通过 |
| 2 | `feat(data): room schema for podcasts, episodes and progress` | 三个实体、三个 DAO、`EchoPodDatabase.kt`、`DatabaseModule.kt`、`PodcastLocalMappers.kt`、`app/schemas/…/1.json` | `assembleDebug` 通过，schema 生成 |
| 3 | `test(data): dao and mapper tests` | `PodcastLocalMappersTest.kt`、`PodcastDaoTest.kt`、`EpisodeDaoTest.kt` | 单测 51、DAO 测试 8 通过 |

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| 以后升级 Room 遇到同样的 compileSdk 要求 | 和 OkHttp 一样先看 AAR 的 `minCompileSdk`；需要升 compileSdk 时单独提交，并跑完整测试 |
| 阶段 6 要加 `showNotesHtml`、`chaptersUrl` 列 | `version` 改 2，用 `@Database(autoMigrations = [AutoMigration(from = 1, to = 2)])`；加列属于 AutoMigration 能自动处理的情况 |
| `observeLatest` 在单集很多时变慢 | `(podcastId, publishedAt)` 索引 + `LIMIT`；首页只取 20 条。第 9 周性能检查时再看执行计划 |
| 有人顺手把 `@Upsert` 改回 `REPLACE` | 两个专门的测试（`upsertPodcast_keepsEpisodes`、`upsertAll_again_keepsProgress`）会失败 |

---

## 下一步（本文档之外）

[week-03-data-tuesday.md](week-03-data-tuesday.md)：RSS 解析器（`XmlPullParser`、日期 / 时长容错、样本 feed 单测），以及 `RssFeed` → domain 的映射（节目 / 单集 id 的生成规则）。
