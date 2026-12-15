# EchoPod 编码步骤：第 2 周周一 · 首页数据层 —— domain 模型、仓库接口、Fake 数据、首页 UseCase

> 架构：Clean Architecture + MVVM ｜ 本日只写纯 Kotlin（domain）+ 内存 Fake（data）+ Hilt 绑定，**不写 UI**
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 2 周周一 · 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 2 前半（§3.4 domain 核心模型）· 为阶段 5 首页（周二至周五）提供数据
>
> 前置文档：[week-01-designsystem-friday.md](../week-01/week-01-designsystem-friday.md)（首页三件套组件已完成）
>
> **验证情况**：2026-11-30 在项目副本中按本文代码完整试写了一遍（你的工作区没有改动）：`assembleDebug` 通过（含 Hilt 绑定），`testDebugUnitTest` 共 31 个通过（原有 22 个 + 本文新增 9 个）；`domain` 包内没有 `android.*` / `androidx.*` import。

---

## 0. 现状与目标

**已完成：** 外壳与导航（M0）；`MiniPlayer` + 播放链路（`domain/playback`、`FakePlaybackRepository`、`PlaybackModule`）；阶段 1 组件库（`PodcastGridItem`、`EpisodeListItem`、`ContinueListeningCard` 等）。首页目前还是 `TopLevelPlaceholder`。

**本日要做：** 首页三个区块需要的数据，从模型到 UseCase 一次打通，周二的 `HomeViewModel` 直接注入 UseCase。

| 首页区块 | 需要的数据 | UseCase |
|---|---|---|
| **我的订阅**（最重要） | 已订阅节目，最近更新的在前；更新圆点 | `ObserveSubscriptionsUseCase` |
| 最新更新 | 已订阅节目的最新单集 + 所属节目名 + 收听进度 | `ObserveLatestEpisodesUseCase` |
| 继续收听 | 最近收听且未听完的一集 + 所属节目 + 进度 | `ObserveContinueListeningUseCase` |
| 页头"N 个节目有更新" | 由订阅列表的 `hasNewEpisodes` 计数 | 周二在 ViewModel 里算，不单独建 UseCase |

1. domain 模型：`Podcast`、`Episode`、`PlaybackProgress`、`EpisodeWithPodcast`（Step 1）。
2. 仓库接口：`PodcastRepository`、`EpisodeRepository`（Step 2）。
3. 三个首页 UseCase（Step 3）。
4. 样本数据 `SampleLibrary` + `FakePodcastRepository`（Step 4）。
5. Hilt 绑定 `PodcastModule`（Step 5）。
6. JVM 单测：UseCase 规则 6 个 + 样本数据与设计稿对照 3 个（Step 6）。

**不做：** Room、RSS、网络（第 3 周）；`Chapter`、`QueueItem` 等其他模型（用到的阶段再加）；首页 UI（周二起）；订阅页需要的未听数、刷新失败状态（第 4 周）。

**完成标准：**

1. `./gradlew :app:assembleDebug` 通过（Hilt 能生成 `PodcastModule` 的绑定）。
2. `./gradlew :app:testDebugUnitTest` 通过，新增 `HomeUseCasesTest` 6 个、`SampleLibraryTest` 3 个。
3. `domain/` 下没有 Android / Compose import。

### 设计决定（与路线图 §3.4、排期的差异）

| # | 路线图 / 排期写法 | 本文写法 | 原因 |
|---|---|---|---|
| 1 | `PlaybackProgress` 是独立模型 | 独立模型放在 `domain/playback/model`，同时作为 `Episode.progress` 字段**一起读出** | 首页每条单集都要显示进度 / 已播放，仓库读取时一起带出来，页面不用再按 ID 查第二次；第 3 周 Room 用一次 JOIN 实现 |
| 2 | `Episode.duration`、`publishedAt` 未定类型 | 时间用 `java.time.Instant`，时长用 `durationMs: Long` | `java.time` 是 JDK 标准库（minSdk 26 原生支持），不违反 domain"纯 Kotlin"的约束；毫秒和 Media3、Room 的存储方式一致 |
| 3 | `Episode` 含 `showNotesHtml` | 暂不加 | 只有阶段 6 单集详情用到，按"只加用到的字段"原则届时再加 |
| 4 | 排期写 `FakePodcastRepository` | 一个类同时实现 `PodcastRepository` 和 `EpisodeRepository` | 两个接口共享同一份内存数据（单集要按"节目是否订阅"过滤），拆成两个 Fake 反而要互相引用 |
| 5 | "设计稿里的 12 个订阅" | 9 个来自设计稿 + **3 个补的**（周末厨房、深夜书房、旧物志） | 设计稿订阅页只露出 9 个节目名，但标题写"12 个节目"；补齐后首页 Medium 5 列网格能排满两行多 |
| 6 | — | 样本数据的时间**相对当前时间**生成 | 设计稿的"今天"是 11月24日；用相对时间，任何一天打开 App 都显示"2 小时前""昨天"，和设计稿一致 |
| 7 | — | 三个 UseCase 都返回 `Flow`，排序 / 过滤规则写在 UseCase 里 | 规则（最新在前、跳过已退订、取最近未听完）是业务逻辑，放 domain 才能用 JVM 单测覆盖；仓库只负责"取数据" |
| 8 | — | `Podcast` 暂不加未听数、刷新失败字段 | 首页"我的订阅"只显示更新圆点；未听数徽标和"刷新失败 · 显示缓存"在第 4 周订阅页再加 |

---

## 0.1 文件位置一览（新建 / 修改哪些文件、放在哪个包）

源码根目录：`app/src/main/java/com/echopod/`（包名前缀 `com.echopod`）；测试根目录：`app/src/test/java/com/echopod/`。

```text
app/src/
├── main/java/com/echopod/
│   ├── domain/
│   │   ├── playback/model/
│   │   │   └── PlaybackProgress.kt          # 新建（Step 1）
│   │   └── podcast/                          # 新建整个包
│   │       ├── model/
│   │       │   ├── Podcast.kt                # 新建（Step 1）
│   │       │   ├── Episode.kt                # 新建（Step 1）
│   │       │   └── EpisodeWithPodcast.kt     # 新建（Step 1）
│   │       ├── repository/
│   │       │   ├── PodcastRepository.kt      # 新建（Step 2）
│   │       │   └── EpisodeRepository.kt      # 新建（Step 2）
│   │       └── usecase/
│   │           ├── ObserveSubscriptionsUseCase.kt      # 新建（Step 3）
│   │           ├── ObserveLatestEpisodesUseCase.kt     # 新建（Step 3）
│   │           └── ObserveContinueListeningUseCase.kt  # 新建（Step 3）
│   ├── data/podcast/                         # 新建包
│   │   ├── SampleLibrary.kt                  # 新建：设计稿样本数据（Step 4）
│   │   └── FakePodcastRepository.kt          # 新建：内存仓库（Step 4）
│   └── di/
│       └── PodcastModule.kt                  # 新建：Hilt 绑定（Step 5）
└── test/java/com/echopod/
    ├── domain/podcast/usecase/
    │   └── HomeUseCasesTest.kt               # 新建：UseCase 规则（Step 6）
    └── data/podcast/
        └── SampleLibraryTest.kt              # 新建：样本数据对照设计稿（Step 6）
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `PlaybackProgress.kt` | `app/src/main/java/com/echopod/domain/playback/model/PlaybackProgress.kt` | `com.echopod.domain.playback.model` | 新建 | Step 1 |
| `Podcast.kt` | `app/src/main/java/com/echopod/domain/podcast/model/Podcast.kt` | `com.echopod.domain.podcast.model` | 新建 | Step 1 |
| `Episode.kt` | `app/src/main/java/com/echopod/domain/podcast/model/Episode.kt` | `com.echopod.domain.podcast.model` | 新建 | Step 1 |
| `EpisodeWithPodcast.kt` | `app/src/main/java/com/echopod/domain/podcast/model/EpisodeWithPodcast.kt` | `com.echopod.domain.podcast.model` | 新建 | Step 1 |
| `PodcastRepository.kt` | `app/src/main/java/com/echopod/domain/podcast/repository/PodcastRepository.kt` | `com.echopod.domain.podcast.repository` | 新建 | Step 2 |
| `EpisodeRepository.kt` | `app/src/main/java/com/echopod/domain/podcast/repository/EpisodeRepository.kt` | `com.echopod.domain.podcast.repository` | 新建 | Step 2 |
| `ObserveSubscriptionsUseCase.kt` | `app/src/main/java/com/echopod/domain/podcast/usecase/ObserveSubscriptionsUseCase.kt` | `com.echopod.domain.podcast.usecase` | 新建 | Step 3 |
| `ObserveLatestEpisodesUseCase.kt` | `app/src/main/java/com/echopod/domain/podcast/usecase/ObserveLatestEpisodesUseCase.kt` | `com.echopod.domain.podcast.usecase` | 新建 | Step 3 |
| `ObserveContinueListeningUseCase.kt` | `app/src/main/java/com/echopod/domain/podcast/usecase/ObserveContinueListeningUseCase.kt` | `com.echopod.domain.podcast.usecase` | 新建 | Step 3 |
| `**SampleLibrary.kt` | `app/src/main/java/com/echopod/data/podcast/SampleLibrary.kt` | `com.echopod.data.podcast` | 新建 | Step 4 |
| `FakePodcastRepository.kt` | `app/src/main/java/com/echopod/data/podcast/FakePodcastRepository.kt` | `com.echopod.data.podcast` | 新建 | Step 4 |
| `PodcastModule.kt` | `app/src/main/java/com/echopod/di/PodcastModule.kt` | `com.echopod.di` | 新建 | Step 5 |
| `HomeUseCasesTest.kt` | `app/src/test/java/com/echopod/domain/podcast/usecase/HomeUseCasesTest.kt` | `com.echopod.domain.podcast.usecase` | 新建 | Step 6 |
| `SampleLibraryTest.kt` | `app/src/test/java/com/echopod/data/podcast/SampleLibraryTest.kt` | `com.echopod.data.podcast` | 新建 | Step 6 |

**为什么这样放：**

- **按功能分包**（路线图 §3.1 `domain/<feature>/`）：节目与单集是同一个功能"podcast"，放 `domain/podcast`；收听进度是播放的概念（阶段 4 由播放服务写入），放已有的 `domain/playback/model`，和 `NowPlaying` 在一起。
- **`EpisodeWithPodcast` 在 domain 而不是 presentation**：它是 UseCase 的返回值（"单集 + 所属节目"是业务上的组合），不是界面状态；周二 ViewModel 再把它映射成组件用的 `EpisodeListItemState`。
- **`SampleLibrary` 放 `main` 源集而不是 `test`**：Fake 仓库在 App 运行时要用（周二到周五的首页显示的就是它），单测也复用它；第 3 周它改作 Debug 种子数据。
- **`FakePodcastRepository` 在 `data/podcast`**：和已有的 `data/playback/FakePlaybackRepository` 同样的位置规则——data 层放仓库实现，不管是 Fake 还是真实的。
- **两个测试的包名**：`HomeUseCasesTest` 测 UseCase，和 UseCase 同包；`SampleLibraryTest` 测样本数据，和 `SampleLibrary` 同包。

---

## Step 0：开工前

1. 周五的改动（`ContinueListeningCard`、`DesignSystemGallery`、组件测试、路线图 / 排期）先提交。
2. 确认起点：`./gradlew :app:testDebugUnitTest` 22 个通过。
3. 对照设计稿确认样本数据：[01-首页.png](../../EchoPod-设计稿/PNG/01-手机/01-首页.png)（我的订阅前 4 个、最新更新前 2 条、继续收听）、[04-订阅.png](../../EchoPod-设计稿/PNG/01-手机/04-订阅.png)（12 个节目 · 9 个可见）、[03-首页-横向.png](../../EchoPod-设计稿/PNG/02-折叠屏/03-首页-横向.png)（订阅 8 个、更新 4 条）。

---

## Step 1：domain 模型

### 1.1 `PlaybackProgress`

> **文件**：新建 `app/src/main/java/com/echopod/domain/playback/model/PlaybackProgress.kt`，`package com.echopod.domain.playback.model`

```kotlin
package com.echopod.domain.playback.model

import java.time.Instant

/**
 * 一集的收听进度。
 *
 * @param positionMs 上次停在的位置（毫秒）。
 * @param isCompleted 已听完（阶段 4：进度超过约 95% 时标记）。
 * @param lastPlayedAt 最近一次收听的时间，用于"继续收听"和播放历史排序。
 */
data class PlaybackProgress(
    val episodeId: String,
    val positionMs: Long,
    val isCompleted: Boolean,
    val lastPlayedAt: Instant,
)
```

### 1.2 `Podcast`

> **文件**：新建 `app/src/main/java/com/echopod/domain/podcast/model/Podcast.kt`，`package com.echopod.domain.podcast.model`

```kotlin
package com.echopod.domain.podcast.model

import java.time.Instant

/**
 * 一个播客节目（来自 RSS 的 channel）。
 *
 * @param id 节目 ID；第 3 周接入 RSS 后由 feedUrl 生成，现在由 Fake 数据指定。
 * @param lastUpdatedAt 最新一集的发布时间，首页"我的订阅"按它排序。
 * @param hasNewEpisodes 有未看过的新单集，显示更新圆点；进入节目详情后清除（阶段 10）。
 */
data class Podcast(
    val id: String,
    val feedUrl: String,
    val title: String,
    val author: String,
    val description: String = "",
    val artworkUrl: String? = null,
    val category: String? = null,
    val episodeCount: Int = 0,
    val lastUpdatedAt: Instant,
    val isSubscribed: Boolean = true,
    val hasNewEpisodes: Boolean = false,
)
```

### 1.3 `Episode`

> **文件**：新建 `app/src/main/java/com/echopod/domain/podcast/model/Episode.kt`，`package com.echopod.domain.podcast.model`

```kotlin
package com.echopod.domain.podcast.model

import com.echopod.domain.playback.model.PlaybackProgress
import java.time.Instant

/**
 * 一集（来自 RSS 的 item）。
 *
 * @param id RSS 的 guid；缺 guid 时用音频地址（第 3 周 RSS 解析器负责）。
 * @param durationMs 时长（毫秒）；RSS 没给时为 0。
 * @param number 期数（`itunes:episode`），没有时为 null。
 * @param progress 收听进度，没听过为 null。仓库读取时把进度一起带出来，页面不用再单独查。
 */
data class Episode(
    val id: String,
    val podcastId: String,
    val title: String,
    val publishedAt: Instant,
    val durationMs: Long,
    val audioUrl: String,
    val summary: String = "",
    val number: Int? = null,
    val sizeBytes: Long? = null,
    val progress: PlaybackProgress? = null,
)
```

### 1.4 `EpisodeWithPodcast`

> **文件**：新建 `app/src/main/java/com/echopod/domain/podcast/model/EpisodeWithPodcast.kt`，`package com.echopod.domain.podcast.model`

```kotlin
package com.echopod.domain.podcast.model

/** 单集 + 所属节目：首页"最新更新"和"继续收听"都需要节目名（封面、来源行）。 */
data class EpisodeWithPodcast(
    val episode: Episode,
    val podcast: Podcast,
)
```

**说明：**

- 模型都是不可变 `data class`，没有 `@Immutable` 等 Compose 注解（domain 不能依赖 Compose）。周二 `HomeUiState` 用的是组件自己的状态类（`EpisodeListItemState` 等），不会把这些模型直接传给 Composable。
- 有默认值的字段（`description`、`summary`、`number`…）放在参数列表后面，样本数据和测试只写关心的字段。
- `Podcast.id` 现在是 Fake 数据里的短字符串（如 `coffee-code`）；第 3 周 RSS 导入时决定正式规则（例如 feedUrl 的哈希），domain 不关心 ID 怎么来。

---

## Step 2：仓库接口

### 2.1 `PodcastRepository`

> **文件**：新建 `app/src/main/java/com/echopod/domain/podcast/repository/PodcastRepository.kt`，`package com.echopod.domain.podcast.repository`

```kotlin
package com.echopod.domain.podcast.repository

import com.echopod.domain.podcast.model.Podcast
import kotlinx.coroutines.flow.Flow

interface PodcastRepository {
    /** 所有已订阅的节目；订阅、退订、刷新后重新发射。顺序不做保证，由 UseCase 排序。 */
    fun observeSubscriptions(): Flow<List<Podcast>>
}
```

### 2.2 `EpisodeRepository`

> **文件**：新建 `app/src/main/java/com/echopod/domain/podcast/repository/EpisodeRepository.kt`，`package com.echopod.domain.podcast.repository`

```kotlin
package com.echopod.domain.podcast.repository

import com.echopod.domain.podcast.model.Episode
import kotlinx.coroutines.flow.Flow

interface EpisodeRepository {
    /** 已订阅节目的单集，按发布时间从新到旧，最多 [limit] 条；带收听进度。 */
    fun observeLatestEpisodes(limit: Int): Flow<List<Episode>>

    /** 有收听记录的单集（含已听完），按最近收听时间从新到旧，最多 [limit] 条；带收听进度。 */
    fun observeRecentlyPlayed(limit: Int): Flow<List<Episode>>
}
```

**说明：**

- **只定义首页用到的方法**。订阅、退订、按节目查单集等方法到第 3、4 周用到时再加，接口不提前设计。
- **`limit` 由调用方传入**：第 3 周 Room 实现时直接变成 SQL 的 `LIMIT`，不会把全部单集读进内存再截取。
- **全部返回 `Flow`**（路线图 §3.5"离线优先"）：数据变化时（订阅、刷新、收听进度更新）首页自动刷新，ViewModel 不用手动重新加载。

---

## Step 3：首页 UseCase

### 3.1 `ObserveSubscriptionsUseCase`（我的订阅）

> **文件**：新建 `app/src/main/java/com/echopod/domain/podcast/usecase/ObserveSubscriptionsUseCase.kt`，`package com.echopod.domain.podcast.usecase`

```kotlin
package com.echopod.domain.podcast.usecase

import com.echopod.domain.podcast.model.Podcast
import com.echopod.domain.podcast.repository.PodcastRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** 首页"我的订阅"：已订阅节目，最近有更新的排在前面。 */
class ObserveSubscriptionsUseCase @Inject constructor(
    private val podcasts: PodcastRepository,
) {
    operator fun invoke(): Flow<List<Podcast>> =
        podcasts.observeSubscriptions().map { list ->
            list.sortedWith(compareByDescending<Podcast> { it.lastUpdatedAt }.thenBy { it.title })
        }
}
```

- 排序规则：最新一集的发布时间倒序；时间相同按标题，保证顺序稳定（否则 `LazyRow` 里的项可能在重组时跳动）。

### 3.2 `ObserveLatestEpisodesUseCase`（最新更新）

> **文件**：新建 `app/src/main/java/com/echopod/domain/podcast/usecase/ObserveLatestEpisodesUseCase.kt`，`package com.echopod.domain.podcast.usecase`

```kotlin
package com.echopod.domain.podcast.usecase

import com.echopod.domain.podcast.model.EpisodeWithPodcast
import com.echopod.domain.podcast.repository.EpisodeRepository
import com.echopod.domain.podcast.repository.PodcastRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

/**
 * 首页"最新更新"：已订阅节目的最新单集，附带所属节目。
 *
 * 找不到所属节目（例如刚退订）的单集会被丢弃，避免页面显示没有封面和节目名的条目。
 */
class ObserveLatestEpisodesUseCase @Inject constructor(
    private val podcasts: PodcastRepository,
    private val episodes: EpisodeRepository,
) {
    operator fun invoke(limit: Int = DEFAULT_LIMIT): Flow<List<EpisodeWithPodcast>> =
        combine(
            podcasts.observeSubscriptions(),
            episodes.observeLatestEpisodes(limit),
        ) { subscribed, latest ->
            val byId = subscribed.associateBy { it.id }
            latest.mapNotNull { episode ->
                byId[episode.podcastId]?.let { EpisodeWithPodcast(episode, it) }
            }
        }

    companion object {
        const val DEFAULT_LIMIT = 20
    }
}
```

- 默认 20 条：Compact 首页一屏约 5 条，Medium 两列约 8 条；更多的内容在节目详情里看。

### 3.3 `ObserveContinueListeningUseCase`（继续收听）

> **文件**：新建 `app/src/main/java/com/echopod/domain/podcast/usecase/ObserveContinueListeningUseCase.kt`，`package com.echopod.domain.podcast.usecase`

```kotlin
package com.echopod.domain.podcast.usecase

import com.echopod.domain.podcast.model.EpisodeWithPodcast
import com.echopod.domain.podcast.repository.EpisodeRepository
import com.echopod.domain.podcast.repository.PodcastRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

/**
 * 首页"继续收听"：最近收听、还没听完的一集；没有时为 null（首页隐藏卡片）。
 *
 * 规则：有进度、`positionMs > 0`、未听完、所属节目仍在订阅中；取最近收听的一条。
 */
class ObserveContinueListeningUseCase @Inject constructor(
    private val podcasts: PodcastRepository,
    private val episodes: EpisodeRepository,
) {
    operator fun invoke(): Flow<EpisodeWithPodcast?> =
        combine(
            podcasts.observeSubscriptions(),
            episodes.observeRecentlyPlayed(RECENT_LIMIT),
        ) { subscribed, recent ->
            val byId = subscribed.associateBy { it.id }
            recent
                .asSequence()
                .filter { episode ->
                    val progress = episode.progress
                    progress != null && !progress.isCompleted && progress.positionMs > 0
                }
                .sortedByDescending { it.progress!!.lastPlayedAt }
                .firstNotNullOfOrNull { episode ->
                    byId[episode.podcastId]?.let { EpisodeWithPodcast(episode, it) }
                }
        }

    private companion object {
        /** 只看最近 10 条收听记录：更早的未听完单集不再算"继续收听"。 */
        const val RECENT_LIMIT = 10
    }
}
```

**说明：**

- **`combine` 而不是 `flatMapLatest`**：两个数据源互不依赖，`combine` 任何一边变化都会重新计算，且不需要 `@OptIn(ExperimentalCoroutinesApi::class)`。
- **`@Inject constructor`**：和已有的 `ObserveNowPlayingUseCase` 一样，用 `javax.inject.Inject`（纯 Java 注解，不是 Android 依赖），Hilt 能直接注入到周二的 `HomeViewModel`。
- **"继续收听"规则**写成 KDoc 并由单测锁定：位置为 0 的不算（只是点开过），已听完的不算，已退订节目的不算。

---

## Step 4：样本数据 + Fake 仓库

### 4.1 `SampleLibrary`

> **文件**：新建 `app/src/main/java/com/echopod/data/podcast/SampleLibrary.kt`，`package com.echopod.data.podcast`

| 区块 | 样本内容 | 设计稿来源 |
|---|---|---|
| 我的订阅 | 12 个节目；代码与咖啡、夜航电台、城市漫游者有更新（"3 个节目有更新"） | Main.dc.html、Subscriptions.dc.html、FoldHome*.dc.html |
| 最新更新 | Compose 重组优化（2 小时前 · 48 分钟）、第 88 期（昨天 · 52 分钟）、东京下町（昨天 · 1 小时 12 分）、慢下来（3 天前）、细胞里的快递系统（4 天前）… | Main.dc.html、FoldHome*.dc.html |
| 继续收听 | 夜航电台 · 第 87 期《在深夜写代码的人，都在想些什么》，38:12 / 61:05，剩余 23 分钟 | Main.dc.html（与迷你播放器的 `FakePlaybackRepository` 一致） |
| 其他进度 | #141 听到一半、#139 已听完、细胞里的快递系统听了 70% | PodcastDetail.dc.html、DesignLanguage.dc.html |

```kotlin
package com.echopod.data.podcast

import com.echopod.domain.playback.model.PlaybackProgress
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.Podcast
import java.time.Duration
import java.time.Instant

/**
 * 首页开发用的样本数据，取自设计稿（Main.dc.html、Subscriptions.dc.html、FoldHome*.dc.html、PodcastDetail.dc.html）。
 *
 * 时间都相对 [now] 计算（设计稿的"今天"是 11月24日），所以任何一天打开 App，"2 小时前""昨天"都和设计稿一致。
 * 设计稿只露出 9 个节目名；标题栏写"12 个节目"，最后 3 个（周末厨房、深夜书房、旧物志）是补的。
 * 主播名除"阿哲 & 小林""独立开发者周刊""猫叔"外也是补的。
 *
 * 第 3 周接入 Room 后，这份数据改作 Debug 种子数据。
 */
class SampleLibrary(now: Instant) {

    val podcasts: List<Podcast> = listOf(
        podcast("coffee-code", "代码与咖啡", "阿哲 & 小林", "科技", 142, now - hours(2), hasNew = true),
        podcast("night-radio", "夜航电台", "阿岚", "文化", 88, now - days(1), hasNew = true),
        podcast("city-walker", "城市漫游者", "小满", "旅行", 64, now - days(1) - hours(3), hasNew = true),
        podcast("slow-beat", "慢半拍", "林间", "生活", 37, now - days(3)),
        podcast("micro-cosmos", "微观宇宙", "周博士", "科学", 52, now - days(4)),
        podcast("business-talk", "闲谈商业", "老陈", "商业", 120, now - days(6)),
        podcast("paper-echo", "纸上回声", "书影", "读书", 45, now - days(9)),
        podcast("beyond-code", "代码之外", "独立开发者周刊", "科技", 86, now - days(12)),
        podcast("coding-cat", "写代码的猫", "猫叔", "科技", 31, now - days(15)),
        podcast("weekend-kitchen", "周末厨房", "阿杏", "美食", 22, now - days(20)),
        podcast("night-study", "深夜书房", "南风", "读书", 58, now - days(26)),
        podcast("old-things", "旧物志", "木子", "生活", 19, now - days(40)),
    )

    val episodes: List<Episode> = listOf(
        episode("coffee-code", 142, "Compose 重组优化：我们踩过的五个坑", now - hours(2), minutes(48)),
        episode(
            "coffee-code", 141, "Media3 后台播放，比想象中复杂", now - days(7), minutes(50),
            playedTo = minutes(29), playedAt = now - days(2),
        ),
        episode("coffee-code", 140, "独立开发者的第一年", now - days(14), minutes(56)),
        episode(
            "coffee-code", 139, "Room 迁移踩坑实录", now - days(21), minutes(45),
            playedTo = minutes(45), playedAt = now - days(10), completed = true,
        ),
        episode("night-radio", 88, "第 88 期：凌晨三点的发布清单", now - days(1), minutes(52)),
        episode(
            "night-radio", 87, "在深夜写代码的人，都在想些什么", now - days(8), minutes(61) + seconds(5),
            playedTo = minutes(38) + seconds(12), playedAt = now - hours(1),
        ),
        episode("city-walker", 31, "东京下町散步指南：从谷中到根津", now - days(1) - hours(3), minutes(72)),
        episode("slow-beat", 12, "慢下来，是一种能力吗？", now - days(3), minutes(42)),
        episode(
            "micro-cosmos", 20, "细胞里的快递系统", now - days(4), minutes(38),
            playedTo = minutes(26), playedAt = now - days(3),
        ),
    )

    private fun podcast(
        id: String,
        title: String,
        author: String,
        category: String,
        episodeCount: Int,
        lastUpdatedAt: Instant,
        hasNew: Boolean = false,
    ) = Podcast(
        id = id,
        feedUrl = "https://example.com/feeds/$id.xml",
        title = title,
        author = author,
        category = category,
        episodeCount = episodeCount,
        lastUpdatedAt = lastUpdatedAt,
        hasNewEpisodes = hasNew,
    )

    /** [playedAt] 不为 null 时生成收听进度：停在 [playedTo]，[completed] 表示已听完。 */
    private fun episode(
        podcastId: String,
        number: Int,
        title: String,
        publishedAt: Instant,
        durationMs: Long,
        playedTo: Long = 0,
        playedAt: Instant? = null,
        completed: Boolean = false,
    ): Episode {
        val id = "$podcastId-$number"
        return Episode(
            id = id,
            podcastId = podcastId,
            title = title,
            publishedAt = publishedAt,
            durationMs = durationMs,
            audioUrl = "https://example.com/audio/$id.mp3",
            number = number,
            progress = playedAt?.let { PlaybackProgress(id, playedTo, completed, it) },
        )
    }

    private fun hours(n: Long) = Duration.ofHours(n)
    private fun days(n: Long) = Duration.ofDays(n)
    private fun minutes(n: Long) = Duration.ofMinutes(n).toMillis()
    private fun seconds(n: Long) = Duration.ofSeconds(n).toMillis()
}
```

### 4.2 `FakePodcastRepository`

> **文件**：新建 `app/src/main/java/com/echopod/data/podcast/FakePodcastRepository.kt`，`package com.echopod.data.podcast`

```kotlin
package com.echopod.data.podcast

import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.Podcast
import com.echopod.domain.podcast.repository.EpisodeRepository
import com.echopod.domain.podcast.repository.PodcastRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 内存里的节目与单集，同时实现 [PodcastRepository] 和 [EpisodeRepository]，供首页开发使用。
 *
 * 第 3 周换成 Room + RSS 的真实实现时，只改 `PodcastModule` 的两行 `@Binds`，首页代码不动。
 * 单测里用主构造函数传入自定义数据。
 */
@Singleton
class FakePodcastRepository(
    podcasts: List<Podcast>,
    episodes: List<Episode>,
) : PodcastRepository, EpisodeRepository {

    constructor(library: SampleLibrary) : this(library.podcasts, library.episodes)

    @Inject
    constructor() : this(SampleLibrary(Instant.now()))

    private val podcastState = MutableStateFlow(podcasts)
    private val episodeState = MutableStateFlow(episodes)

    override fun observeSubscriptions(): Flow<List<Podcast>> =
        podcastState.map { list -> list.filter { it.isSubscribed } }

    override fun observeLatestEpisodes(limit: Int): Flow<List<Episode>> =
        combine(podcastState, episodeState) { podcasts, episodes ->
            val subscribedIds = podcasts.filter { it.isSubscribed }.mapTo(HashSet()) { it.id }
            episodes
                .filter { it.podcastId in subscribedIds }
                .sortedByDescending { it.publishedAt }
                .take(limit)
        }

    override fun observeRecentlyPlayed(limit: Int): Flow<List<Episode>> =
        episodeState.map { episodes ->
            episodes
                .filter { it.progress != null }
                .sortedByDescending { it.progress!!.lastPlayedAt }
                .take(limit)
        }
}
```

**说明：**

- **三个构造函数**：主构造函数（任意数据，单测用）→ `SampleLibrary`（样本数据）→ 无参 `@Inject`（App 运行时用当前时间生成样本）。Dagger 允许 `@Inject` 标在次构造函数上。
- **`MutableStateFlow` 存数据**：现在没有修改方法，但第 3 周之前如果想在首页演示"订阅后列表变化"，加一个修改 `podcastState` 的方法即可，`Flow` 会自动通知首页。
- **Fake 也遵守接口约定**：`observeLatestEpisodes` 只返回已订阅节目的单集、按时间倒序、截取 `limit`；`observeRecentlyPlayed` 包含已听完的单集——过滤"未听完"是 UseCase 的规则，不是仓库的。

---

## Step 5：Hilt 绑定

> **文件**：新建 `app/src/main/java/com/echopod/di/PodcastModule.kt`，`package com.echopod.di`

```kotlin
package com.echopod.di

import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.domain.podcast.repository.EpisodeRepository
import com.echopod.domain.podcast.repository.PodcastRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 节目与单集仓库的绑定。两个接口绑到同一个 [FakePodcastRepository] 单例（类上有 `@Singleton`）。
 * 第 3 周把右边换成 Room 实现。
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class PodcastModule {
    @Binds
    @Singleton
    abstract fun bindPodcastRepository(impl: FakePodcastRepository): PodcastRepository

    @Binds
    @Singleton
    abstract fun bindEpisodeRepository(impl: FakePodcastRepository): EpisodeRepository
}
```

- 和已有的 `PlaybackModule` 写法一致。两个 `@Binds` 指向同一个类，因为 `FakePodcastRepository` 上有 `@Singleton`，两个接口拿到的是**同一个实例**（数据一致）。
- 今天还没有任何类注入这两个接口，Hilt 照样会生成绑定；`assembleDebug` 通过即说明绑定正确。周二 `HomeViewModel` 注入 UseCase 时就会用到。

---

## Step 6：JVM 单测

### 6.1 `HomeUseCasesTest`（UseCase 规则）

> **文件**：新建 `app/src/test/java/com/echopod/domain/podcast/usecase/HomeUseCasesTest.kt`，`package com.echopod.domain.podcast.usecase`

| 测试 | 规则 |
|---|---|
| `subscriptions_newestFirst_andOnlySubscribed` | 最近更新的在前；已退订的不出现 |
| `latestEpisodes_newestFirst_withPodcast_andLimit` | 单集按发布时间倒序、带上所属节目、遵守 `limit` |
| `latestEpisodes_skipUnsubscribedPodcasts` | 已退订节目的单集不出现 |
| `continueListening_picksMostRecentUnfinished` | 跳过已听完和位置为 0 的，取最近收听的 |
| `continueListening_skipsUnsubscribedPodcast` | 已退订节目的单集不算 |
| `continueListening_nullWhenNothingInProgress` | 没有可继续的单集时返回 null |

```kotlin
package com.echopod.domain.podcast.usecase

import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.domain.playback.model.PlaybackProgress
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.Podcast
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant

/** 首页三个 UseCase 的规则单测：用 Fake 仓库 + 每个测试自己的小数据，不依赖样本数据。 */
class HomeUseCasesTest {

    private val now = Instant.parse("2026-11-24T02:00:00Z")

    @Test
    fun subscriptions_newestFirst_andOnlySubscribed() = runTest {
        val repo = FakePodcastRepository(
            podcasts = listOf(
                podcast("old", updatedDaysAgo = 9),
                podcast("new", updatedDaysAgo = 1),
                podcast("gone", updatedDaysAgo = 0, subscribed = false),
                podcast("mid", updatedDaysAgo = 3),
            ),
            episodes = emptyList(),
        )

        val ids = ObserveSubscriptionsUseCase(repo)().first().map { it.id }

        assertEquals(listOf("new", "mid", "old"), ids)
    }

    @Test
    fun latestEpisodes_newestFirst_withPodcast_andLimit() = runTest {
        val repo = FakePodcastRepository(
            podcasts = listOf(podcast("a"), podcast("b")),
            episodes = listOf(
                episode("a-1", "a", publishedDaysAgo = 5),
                episode("b-1", "b", publishedDaysAgo = 1),
                episode("a-2", "a", publishedDaysAgo = 2),
            ),
        )

        val latest = ObserveLatestEpisodesUseCase(repo, repo)(limit = 2).first()

        assertEquals(listOf("b-1", "a-2"), latest.map { it.episode.id })
        assertEquals(listOf("b", "a"), latest.map { it.podcast.id })
    }

    @Test
    fun latestEpisodes_skipUnsubscribedPodcasts() = runTest {
        val repo = FakePodcastRepository(
            podcasts = listOf(podcast("a"), podcast("gone", subscribed = false)),
            episodes = listOf(
                episode("a-1", "a", publishedDaysAgo = 3),
                episode("gone-1", "gone", publishedDaysAgo = 1),
            ),
        )

        val latest = ObserveLatestEpisodesUseCase(repo, repo)().first()

        assertEquals(listOf("a-1"), latest.map { it.episode.id })
    }

    @Test
    fun continueListening_picksMostRecentUnfinished() = runTest {
        val repo = FakePodcastRepository(
            podcasts = listOf(podcast("a"), podcast("b")),
            episodes = listOf(
                episode("a-1", "a", playedHoursAgo = 5, positionMs = 60_000),
                episode("b-1", "b", playedHoursAgo = 1, positionMs = 60_000, completed = true),
                episode("b-2", "b", playedHoursAgo = 2, positionMs = 60_000),
                episode("a-2", "a", playedHoursAgo = 0, positionMs = 0),
            ),
        )

        val result = ObserveContinueListeningUseCase(repo, repo)().first()

        // b-1 已听完、a-2 还没开始听，都跳过；剩下的里 b-2 最近听过
        assertEquals("b-2", result?.episode?.id)
        assertEquals("b", result?.podcast?.id)
    }

    @Test
    fun continueListening_skipsUnsubscribedPodcast() = runTest {
        val repo = FakePodcastRepository(
            podcasts = listOf(podcast("a"), podcast("gone", subscribed = false)),
            episodes = listOf(
                episode("gone-1", "gone", playedHoursAgo = 1, positionMs = 60_000),
                episode("a-1", "a", playedHoursAgo = 3, positionMs = 60_000),
            ),
        )

        assertEquals("a-1", ObserveContinueListeningUseCase(repo, repo)().first()?.episode?.id)
    }

    @Test
    fun continueListening_nullWhenNothingInProgress() = runTest {
        val repo = FakePodcastRepository(
            podcasts = listOf(podcast("a")),
            episodes = listOf(
                episode("a-1", "a"),
                episode("a-2", "a", playedHoursAgo = 1, positionMs = 60_000, completed = true),
            ),
        )

        assertNull(ObserveContinueListeningUseCase(repo, repo)().first())
    }

    private fun podcast(id: String, updatedDaysAgo: Long = 0, subscribed: Boolean = true) = Podcast(
        id = id,
        feedUrl = "https://example.com/$id.xml",
        title = id,
        author = "author",
        lastUpdatedAt = now - Duration.ofDays(updatedDaysAgo),
        isSubscribed = subscribed,
    )

    private fun episode(
        id: String,
        podcastId: String,
        publishedDaysAgo: Long = 0,
        playedHoursAgo: Long? = null,
        positionMs: Long = 0,
        completed: Boolean = false,
    ) = Episode(
        id = id,
        podcastId = podcastId,
        title = id,
        publishedAt = now - Duration.ofDays(publishedDaysAgo),
        durationMs = 3_600_000,
        audioUrl = "https://example.com/$id.mp3",
        progress = playedHoursAgo?.let {
            PlaybackProgress(id, positionMs, completed, now - Duration.ofHours(it))
        },
    )
}
```

- 每个测试只造自己需要的两三条数据，规则一眼能看懂；不依赖样本数据，样本以后改了也不会让规则测试失败。
- 固定 `now`，不用 `Instant.now()`，测试结果不随运行时间变化。

### 6.2 `SampleLibraryTest`（样本数据对照设计稿）

> **文件**：新建 `app/src/test/java/com/echopod/data/podcast/SampleLibraryTest.kt`，`package com.echopod.data.podcast`

```kotlin
package com.echopod.data.podcast

import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
import com.echopod.domain.podcast.usecase.ObserveLatestEpisodesUseCase
import com.echopod.domain.podcast.usecase.ObserveSubscriptionsUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant

/** 样本数据要和设计稿首页对得上：第 2 周的首页 UI 测试和预览都依赖它。 */
class SampleLibraryTest {

    private val repo = FakePodcastRepository(SampleLibrary(Instant.parse("2026-11-24T02:00:00Z")))

    @Test
    fun subscriptions_match_design() = runTest {
        val subscriptions = ObserveSubscriptionsUseCase(repo)().first()

        assertEquals(12, subscriptions.size)                               // "12 个节目"
        assertEquals(3, subscriptions.count { it.hasNewEpisodes })         // "3 个节目有更新"
        assertEquals("代码与咖啡", subscriptions.first().title)
    }

    @Test
    fun latestEpisodes_startWithDesignOrder() = runTest {
        val titles = ObserveLatestEpisodesUseCase(repo, repo)().first().take(3).map { it.episode.title }

        assertEquals(
            listOf("Compose 重组优化：我们踩过的五个坑", "第 88 期：凌晨三点的发布清单", "东京下町散步指南：从谷中到根津"),
            titles,
        )
    }

    @Test
    fun continueListening_isNightRadio87_with23MinutesLeft() = runTest {
        val item = ObserveContinueListeningUseCase(repo, repo)().first()!!
        val progress = item.episode.progress!!
        val remaining = Duration.ofMillis(item.episode.durationMs - progress.positionMs)

        assertEquals("夜航电台", item.podcast.title)
        assertEquals(87, item.episode.number)
        assertEquals(23, Math.round(remaining.seconds / 60.0).toInt())   // "剩余 23 分钟"
    }
}
```

- 这三个断言就是周二到周五首页要显示的内容（"12 个节目""3 个节目有更新"、最新更新前三条、继续收听"剩余 23 分钟"）。以后改样本数据时，这个测试会提醒首页预览和 UI 测试可能需要一起改。
- 用 `Duration.seconds`（`getSeconds()`），不用 `toSeconds()`：后者在 Android 上需要 API 31，虽然这里是 JVM 测试，也避免被复制到 App 代码里。

---

## Step 7：验证

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
grep -rn "^import android\|^import androidx" app/src/main/java/com/echopod/domain
```

预期：构建通过；单测共 31 个通过（原有 22 + `HomeUseCasesTest` 6 + `SampleLibraryTest` 3）；第三条命令没有输出。

本日没有 UI 改动，不需要跑 `connectedDebugAndroidTest`。

---

## 提交顺序一览

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `feat(domain): add podcast, episode and playback progress models` | `PlaybackProgress.kt`、`Podcast.kt`、`Episode.kt`、`EpisodeWithPodcast.kt`、`PodcastRepository.kt`、`EpisodeRepository.kt` | `assembleDebug` 通过 |
| 2 | `feat(domain): add home use cases` | 三个 UseCase、`HomeUseCasesTest.kt` | `HomeUseCasesTest` 6 个通过 |
| 3 | `feat(data): add sample library and fake podcast repository` | `SampleLibrary.kt`、`FakePodcastRepository.kt`、`PodcastModule.kt`、`SampleLibraryTest.kt` | `SampleLibraryTest` 3 个通过；`assembleDebug` 通过 |

> 第 2 个提交的 `HomeUseCasesTest` 用到 `FakePodcastRepository`（第 3 个提交才加）。如果要求每个提交都能单独跑测试，把第 2、3 个提交的顺序对调：先加 Fake 与样本，再加 UseCase 与测试。

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| 第 3 周 Room 实现时发现接口不好实现（例如 `observeLatestEpisodes` 需要跨表 JOIN） | 接口方法本来就是按一条 SQL 查询设计的（节目表 JOIN 单集表 LEFT JOIN 进度表 + `ORDER BY` + `LIMIT`）；真要改接口，只影响三个 UseCase 和 Fake，首页不受影响 |
| 样本数据的相对时间在跨天时"昨天"变"2 天前" | 只在 App 启动时生成一次（`Instant.now()`），一次运行内不变；测试用固定时间 |
| `Instant` 在 Compose 预览里拿不到当前时间以外的值 | 周二写预览时用 `SampleLibrary(固定时间)` 构造 `HomeUiState`，和 `SampleLibraryTest` 一样 |
| 补的 3 个节目和主播名与设计不符 | 只影响 Fake 数据；第 3 周导入真实 RSS 后不再使用 |

---

## 下一步（本文档之外）

按 [development-schedule.md](../development-schedule.md) **第 2 周周二**（见 [week-02-home-tuesday.md](week-02-home-tuesday.md)）：`HomeViewModel` + `HomeUiState`（把 `Podcast` / `EpisodeWithPodcast` 映射成组件状态，含 `EpisodeStatus` 优先级、相对时间与时长）+ 单测；`HomeRoute` / `HomeScreen` 替换首页的 `TopLevelPlaceholder`，并完成 Compact 首页（页头搜索 / 导入、三个区块、无订阅时的导入引导）与 Compact UI 测试。
