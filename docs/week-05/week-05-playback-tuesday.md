# EchoPod 编码步骤：第 5 周周二 · 进度记忆 —— 播放进度写库、冷启动恢复与首页"继续收听"

> 架构：Clean Architecture + MVVM ｜ 新增：`PlaybackProgressTracker`（什么时候写库）、`RestoreLastPlayedUseCase`、应用级协程作用域
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 5 周周二 · 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 4 第 3 项 · 整体计划 [week-05-plan.md](week-05-plan.md)
>
> 前置文档：[week-05-playback-monday.md](week-05-playback-monday.md)
>
> **验证情况**：2026-12-17 在临时 worktree 里接着周一的代码按本文完整试写了一遍，你的工作区没有改动。周二结束时的代码单独编译、跑过测试。
> - `assembleDebug` 通过。
> - `testDebugUnitTest` 共 **137** 个通过（周一 128 + 本文 9）。
> - 设备测试本文不新增，仍是 **107** 个；改了 `PodcastRepositoryImpl` 的构造参数，`PodcastRepositoryImplTest`、`DebugSeederTest`、`EchoPodAppTest` 跟着改（Step 7.2）。

---

## 0. 现状与目标

**已完成（周一）：** 真实播放；所有播放入口汇到外壳；第一次播放前请求通知权限。但播放位置不写库：杀掉进程后迷你播放器消失，首页"继续收听"还是播放前的旧进度，听完的单集也不会变成"已播放"。

**本日要做：**

1. domain：听完的判定（95%）；`PlaybackRepository.restore`；`EpisodeRepository.saveProgress`；`RestoreLastPlayedUseCase`（Step 1）。
2. data：进度写进 `playback_progress` 表（Step 2）。
3. 播放器：只载入、不播放（Step 3）。
4. 写库规则 `PlaybackProgressTracker`，在应用级作用域里一直收集播放器状态（Step 4）。
5. 外壳创建时恢复上次听的单集（Step 5）。
6. 首页：正在播的单集在"最新更新"里显示"播放中"，"继续收听"卡片的按钮跟着变（Step 6）。
7. 测试：JVM 9 个（Step 7）。

**不做：** 全屏播放器（周三）；倍速的记忆（周四）；播放历史页（第 8 周"我的"）。

**完成标准：**

1. 播一集 30 秒以上，杀掉进程再打开：迷你播放器显示这一集，停在杀进程前 10 秒以内的位置，不自动播放；按播放从这里接着播。
2. 首页"继续收听"显示刚才那一集和真实进度；正在播放时卡片按钮是"暂停"。
3. 拖到最后（≥95%）或播完：这一集变成"已播放"，不再出现在"继续收听"；再点播放从头开始。
4. 四个 Gradle 检查全部通过。

### 设计决定

| # | 决定 | 原因 |
|---|---|---|
| 1 | **写库规则单独成类** `PlaybackProgressTracker`：输入一个播放器状态，输出要写的进度列表；不碰协程、不碰数据库 | 规则有五条，组合起来容易错；纯逻辑可以在 JVM 上直接喂状态序列测试 |
| 2 | **写的时机**：位置和上次写入的相差 ≥ **10 秒**、暂停（`playWhenReady` true → false）、播到结尾、换集（先写上一集最后的位置） | 路线图"定期 + 暂停 / 切集时写入"。10 秒一次，进程被杀最多丢 10 秒；写一行 Room 很便宜，不需要更省 |
| 3 | **真的播过才写**：只载入没播放的单集（冷启动恢复、换集还没出声）不写 | 恢复的位置本来就是存档；如果载入就写，`lastPlayedAt` 会变成"打开 App 的时间"，"继续收听"的排序就乱了 |
| 4 | **听完**：位置 ≥ 时长的 **95%** 或播到结尾；时长未知（0）时只认播到结尾。比例放在 domain 的 `PlaybackProgress.COMPLETED_RATIO` | 片尾常有几十秒音乐或广告，很多人不会听到最后一秒；放在 domain，以后"标记已播放"等功能用同一个标准 |
| 5 | **在应用级作用域里收集**：新增 `@ApplicationScope CoroutineScope`（`SupervisorJob + Dispatchers.Default`），`Media3PlaybackRepository` 创建时开始收集，活到进程结束 | 界面关掉、只剩通知栏在播时也要写；`viewModelScope` 会随页面取消。仓库是单例，只会启动一次收集 |
| 6 | 进度通过 `EpisodeRepository.saveProgress` 写，不新建进度仓库 | 进度已经是单集查询的一部分（`EpisodeWithProgress`），写也放同一个仓库；DAO `PlaybackProgressDao.upsert` 第 3 周就有 |
| 7 | **冷启动恢复的是"继续收听"那一集**（`ObserveContinueListeningUseCase` 的结果）：最近收听、没听完、节目还在订阅中 | 迷你播放器和首页卡片显示同一集，不会一个是 A 一个是 B；听完的不恢复 |
| 8 | **恢复只载入、不缓冲**：`PlayerController.loadIfEmpty` 只 `setMediaItem`，不 `prepare`；用户按播放时 `play()` 发现是 `STATE_IDLE` 再 `prepare`（周一 Step 4.3 已经这样写） | 打开 App 不应该就去下载音频（流量、电量）；也不会出现"打开 App 就有声音" |
| 9 | 恢复在 `MainShellViewModel` 创建时调用；播放器里已经有内容（服务还在播，只是 Activity 重建了）时什么都不做 | 外壳 ViewModel 作用域是 Activity，冷启动、旋转、折叠都会新建；只有播放器空着时才载入，不会把正在播的换掉 |
| 10 | **首页只关心"哪一集、在不在播"**：`HomeViewModel` 把 `nowPlaying` 映射成 `PlayingEpisode(episodeId, isPlaying)` 再 `distinctUntilChanged` | 位置每秒都变，整页重算没有必要；"继续收听"卡片的进度来自数据库，播放中约 10 秒变一次（之后改为每秒更新，见[补充文档](week-05-playback-tuesday-live-progress.md)） |
| 11 | "最新更新"里**当前单集**（暂停中也算）显示"播放中"状态；"继续收听"卡片只在真的在播时显示暂停按钮 | 列表的"播放中"标签告诉用户迷你播放器里是哪一集；卡片按钮表示按下会发生什么 |

---

## 0.1 文件位置一览

```text
app/src/
├── androidTest/java/com/echopod/
│   ├── data/podcast/
│   │   └── PodcastRepositoryImplTest.kt
│   ├── debug/
│   │   └── DebugSeederTest.kt
│   └── presentation/shell/
│       └── EchoPodAppTest.kt
├── main/java/com/echopod/
│   ├── data/
│   │   ├── playback/
│   │   │   ├── local/
│   │   │   │   ├── PlaybackProgressDao.kt
│   │   │   │   └── PlaybackProgressEntity.kt
│   │   │   ├── player/
│   │   │   │   ├── MediaControllerPlayer.kt
│   │   │   │   └── PlayerController.kt
│   │   │   ├── FakePlaybackRepository.kt
│   │   │   ├── Media3PlaybackRepository.kt
│   │   │   └── PlaybackProgressTracker.kt
│   │   └── podcast/
│   │       ├── local/
│   │       │   └── PodcastLocalMappers.kt
│   │       ├── FakePodcastRepository.kt
│   │       └── PodcastRepositoryImpl.kt
│   ├── di/
│   │   └── DispatchersModule.kt
│   ├── domain/
│   │   ├── playback/
│   │   │   ├── model/
│   │   │   │   └── PlaybackProgress.kt
│   │   │   ├── repository/
│   │   │   │   └── PlaybackRepository.kt
│   │   │   └── usecase/
│   │   │       └── RestoreLastPlayedUseCase.kt
│   │   └── podcast/repository/
│   │       └── EpisodeRepository.kt
│   └── presentation/
│       ├── feature/home/
│       │   ├── HomeScreen.kt
│       │   ├── HomeUiState.kt
│       │   ├── HomeUiStateMapper.kt
│       │   └── HomeViewModel.kt
│       └── shell/
│           └── MainShellViewModel.kt
└── test/java/com/echopod/
    ├── data/playback/
    │   ├── player/
    │   │   └── FakePlayerController.kt
    │   ├── Media3PlaybackRepositoryTest.kt
    │   └── PlaybackProgressTrackerTest.kt
    ├── domain/playback/usecase/
    │   └── PlaybackUseCasesTest.kt
    └── presentation/
        ├── feature/home/
        │   └── HomeViewModelTest.kt
        └── shell/
            └── MainShellViewModelTest.kt
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `PlaybackProgress.kt` | `app/src/main/java/com/echopod/domain/playback/model/PlaybackProgress.kt` | `com.echopod.domain.playback.model` | 修改 | Step 1 |
| `PlaybackRepository.kt` | `app/src/main/java/com/echopod/domain/playback/repository/PlaybackRepository.kt` | `com.echopod.domain.playback.repository` | 修改 | Step 1 |
| `EpisodeRepository.kt` | `app/src/main/java/com/echopod/domain/podcast/repository/EpisodeRepository.kt` | `com.echopod.domain.podcast.repository` | 修改 | Step 1 |
| `RestoreLastPlayedUseCase.kt` | `app/src/main/java/com/echopod/domain/playback/usecase/RestoreLastPlayedUseCase.kt` | `com.echopod.domain.playback.usecase` | 新建 | Step 1 |
| `PlayerController.kt` | `app/src/main/java/com/echopod/data/playback/player/PlayerController.kt` | `com.echopod.data.playback.player` | 修改 | Step 3 |
| `MediaControllerPlayer.kt` | `app/src/main/java/com/echopod/data/playback/player/MediaControllerPlayer.kt` | `com.echopod.data.playback.player` | 修改 | Step 3 |
| `Media3PlaybackRepository.kt` | `app/src/main/java/com/echopod/data/playback/Media3PlaybackRepository.kt` | `com.echopod.data.playback` | 修改 | Step 4 |
| `PlaybackProgressTracker.kt` | `app/src/main/java/com/echopod/data/playback/PlaybackProgressTracker.kt` | `com.echopod.data.playback` | 新建 | Step 4 |
| `FakePlaybackRepository.kt` | `app/src/main/java/com/echopod/data/playback/FakePlaybackRepository.kt` | `com.echopod.data.playback` | 修改 | Step 4 |
| `PlaybackProgressDao.kt` | `app/src/main/java/com/echopod/data/playback/local/PlaybackProgressDao.kt` | `com.echopod.data.playback.local` | 修改 | Step 2 |
| `PlaybackProgressEntity.kt` | `app/src/main/java/com/echopod/data/playback/local/PlaybackProgressEntity.kt` | `com.echopod.data.playback.local` | 修改 | Step 2 |
| `PodcastLocalMappers.kt` | `app/src/main/java/com/echopod/data/podcast/local/PodcastLocalMappers.kt` | `com.echopod.data.podcast.local` | 修改 | Step 2 |
| `DispatchersModule.kt` | `app/src/main/java/com/echopod/di/DispatchersModule.kt` | `com.echopod.di` | 修改 | Step 4 |
| `FakePodcastRepository.kt` | `app/src/main/java/com/echopod/data/podcast/FakePodcastRepository.kt` | `com.echopod.data.podcast` | 修改 | Step 2 |
| `PodcastRepositoryImpl.kt` | `app/src/main/java/com/echopod/data/podcast/PodcastRepositoryImpl.kt` | `com.echopod.data.podcast` | 修改 | Step 2 |
| `MainShellViewModel.kt` | `app/src/main/java/com/echopod/presentation/shell/MainShellViewModel.kt` | `com.echopod.presentation.shell` | 修改 | Step 5 |
| `HomeUiState.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeUiState.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 6 |
| `HomeUiStateMapper.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeUiStateMapper.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 6 |
| `HomeViewModel.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeViewModel.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 6 |
| `HomeScreen.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeScreen.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 6 |
| `PlaybackUseCasesTest.kt` | `app/src/test/java/com/echopod/domain/playback/usecase/PlaybackUseCasesTest.kt` | `com.echopod.domain.playback.usecase` | 修改 | Step 7 |
| `Media3PlaybackRepositoryTest.kt` | `app/src/test/java/com/echopod/data/playback/Media3PlaybackRepositoryTest.kt` | `com.echopod.data.playback` | 修改 | Step 7 |
| `FakePlayerController.kt` | `app/src/test/java/com/echopod/data/playback/player/FakePlayerController.kt` | `com.echopod.data.playback.player` | 修改 | Step 7 |
| `PlaybackProgressTrackerTest.kt` | `app/src/test/java/com/echopod/data/playback/PlaybackProgressTrackerTest.kt` | `com.echopod.data.playback` | 新建 | Step 7 |
| `MainShellViewModelTest.kt` | `app/src/test/java/com/echopod/presentation/shell/MainShellViewModelTest.kt` | `com.echopod.presentation.shell` | 修改 | Step 7 |
| `HomeViewModelTest.kt` | `app/src/test/java/com/echopod/presentation/feature/home/HomeViewModelTest.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 7 |
| `PodcastRepositoryImplTest.kt` | `app/src/androidTest/java/com/echopod/data/podcast/PodcastRepositoryImplTest.kt` | `com.echopod.data.podcast` | 修改 | Step 7 |
| `DebugSeederTest.kt` | `app/src/androidTest/java/com/echopod/debug/DebugSeederTest.kt` | `com.echopod.debug` | 修改 | Step 7 |
| `EchoPodAppTest.kt` | `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt` | `com.echopod.presentation.shell` | 修改 | Step 7 |

**为什么这样放：**

- **`PlaybackProgressTracker` 在 `data/playback/`**：它是 `Media3PlaybackRepository` 的内部规则（`internal`），输入是 data 层的 `PlayerState`。
- **`ApplicationScope` 在 `di/DispatchersModule.kt`**：和已有的 `@IoDispatcher` 一样是协程基础设施的限定符。
- **`RestoreLastPlayedUseCase` 在 `domain/playback/usecase/`**：它组合了"继续收听"查询和播放仓库，做的是播放这件事。

---

## Step 0：开工前

1. 周一的代码已合入：单测 128、设备测试 107 通过。
2. 模拟器上已经能播放（周一 Step 8.2）。

---

## Step 1：domain

### 1.1 听完的判定

**文件**：`app/src/main/java/com/echopod/domain/playback/model/PlaybackProgress.kt`（修改）

```diff
@@ -7,7 +7,7 @@
  *
  * @param episodeId 对应单集的 ID，关联 `Episode.id`。
  * @param positionMs 上次停在的播放位置（毫秒）。
- * @param isCompleted 是否已听完（阶段 4：进度超过约 95% 时标记）。
+ * @param isCompleted 是否已听完：播到结尾，或进度达到 [COMPLETED_RATIO]（见 [isCompleted]）。
  * @param lastPlayedAt 最近一次收听的时间，用于"继续收听"和播放历史排序。
  */
 data class PlaybackProgress(
@@ -15,4 +15,16 @@
     val positionMs: Long,
     val isCompleted: Boolean,
     val lastPlayedAt: Instant,
-)
+) {
+    companion object {
+        /**
+         * 听到 95% 就算听完：片尾常有几十秒的音乐或广告，很多人不会听到最后一秒。
+         * 听完的单集不再出现在"继续收听"，再点播放从头开始。
+         */
+        const val COMPLETED_RATIO = 0.95
+
+        /** 时长未知（0）时不算听完，只有播到结尾才算。 */
+        fun isCompleted(positionMs: Long, durationMs: Long): Boolean =
+            durationMs > 0 && positionMs >= durationMs * COMPLETED_RATIO
+    }
+}
```

### 1.2 `PlaybackRepository.restore`

**文件**：`app/src/main/java/com/echopod/domain/playback/repository/PlaybackRepository.kt`（修改）

```diff
@@ -16,6 +16,12 @@
     /** 换成 [item] 并从 [startPositionMs] 开始播放。从哪里开始由调用方决定（见 PlayEpisodeUseCase）。 */
     suspend fun play(item: EpisodeWithPodcast, startPositionMs: Long)
 
+    /**
+     * 冷启动恢复：把 [item] 载入播放器、停在 [startPositionMs]，**不播放**，也不预先缓冲。
+     * 播放器里已经有内容（服务还在播，只是 Activity 重建了）时什么都不做。
+     */
+    suspend fun restore(item: EpisodeWithPodcast, startPositionMs: Long)
+
     /** 播放 / 暂停当前单集；播完时从头再播；没有内容时什么都不做。 */
     suspend fun togglePlayPause()
 
```

### 1.3 `EpisodeRepository.saveProgress`

**文件**：`app/src/main/java/com/echopod/domain/podcast/repository/EpisodeRepository.kt`（修改）

```diff
@@ -1,5 +1,6 @@
 package com.echopod.domain.podcast.repository
 
+import com.echopod.domain.playback.model.PlaybackProgress
 import com.echopod.domain.podcast.model.Episode
 import com.echopod.domain.podcast.model.EpisodeWithPodcast
 import kotlinx.coroutines.flow.Flow
@@ -16,4 +17,7 @@
 
     /** 一集（带收听进度）和它所属的节目，播放前取一次；不存在时为 null。不论节目是否还在订阅中。 */
     suspend fun getEpisode(episodeId: String): EpisodeWithPodcast?
+
+    /** 写入或覆盖一集的收听进度。所有带进度的查询（继续收听、未听数、"已播放"）随之更新。 */
+    suspend fun saveProgress(progress: PlaybackProgress)
 }
```

### 1.4 `RestoreLastPlayedUseCase`

**文件**：`app/src/main/java/com/echopod/domain/playback/usecase/RestoreLastPlayedUseCase.kt`（新建）

```kotlin
package com.echopod.domain.playback.usecase

import com.echopod.domain.playback.repository.PlaybackRepository
import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * 打开 App 时恢复上次听的单集和位置，不自动播放（路线图阶段 4 第 3 项）。
 *
 * "上次听的"和首页"继续收听"是同一集（最近收听、没听完、节目还在订阅中）：迷你播放器和卡片显示的一致，
 * 听完的单集不恢复。播放器里已经有内容时由仓库忽略。
 */
class RestoreLastPlayedUseCase @Inject constructor(
    private val continueListening: ObserveContinueListeningUseCase,
    private val playback: PlaybackRepository,
) {
    suspend operator fun invoke() {
        val item = continueListening().first() ?: return
        playback.restore(item, item.episode.progress?.positionMs ?: 0L)
    }
}
```

---

## Step 2：data —— 进度写库

### 2.1 domain → 表

**文件**：`app/src/main/java/com/echopod/data/podcast/local/PodcastLocalMappers.kt`（修改）

```diff
@@ -68,6 +68,13 @@
     sizeBytes = sizeBytes,
 )
 
+fun PlaybackProgress.toEntity(): PlaybackProgressEntity = PlaybackProgressEntity(
+    episodeId = episodeId,
+    positionMs = positionMs,
+    isCompleted = isCompleted,
+    lastPlayedAt = lastPlayedAt.toEpochMilli(),
+)
+
 fun PlaybackProgressEntity.toDomain(): PlaybackProgress = PlaybackProgress(
     episodeId = episodeId,
     positionMs = positionMs,
```

**文件**：`app/src/main/java/com/echopod/data/playback/local/PlaybackProgressDao.kt`、`PlaybackProgressEntity.kt`（修改注释：第 3 周写的"本周只读"已经不对了）

```diff
@@ -5,7 +5,7 @@
 
 @Dao
 interface PlaybackProgressDao {
-    /** 写入或更新一条进度。本周只有 DAO 测试和 Debug 种子数据调用；第 4–5 周播放时使用。 */
+    /** 写入或更新一条进度：播放时由 `PodcastRepositoryImpl.saveProgress` 调用（第 5 周周二），另有 Debug 种子数据。 */
     @Upsert
     suspend fun upsert(progress: PlaybackProgressEntity)
 }
```

```diff
@@ -8,7 +8,7 @@
 /**
  * 表 `playback_progress`：一期单集的收听进度，没听过的单集没有这一行。删除单集时级联删除进度。
  *
- * 本周只读（首页"继续收听"、已听完变灰）；第 4–5 周 Media3 播放时写入。
+ * 首页"继续收听"、已听完变灰等查询读它；第 5 周起播放时写入（`PlaybackProgressTracker` 的规则）。
  *
  * @param lastPlayedAt 最近一次收听的时间，epoch 毫秒。
  */
```

### 2.2 两个节目仓库

**文件**：`app/src/main/java/com/echopod/data/podcast/PodcastRepositoryImpl.kt`（修改：构造函数多一个 `PlaybackProgressDao`，Hilt 已经能提供）

```diff
@@ -3,6 +3,7 @@
 import androidx.room.withTransaction
 import com.echopod.core.common.result.DataResult
 import com.echopod.data.local.EchoPodDatabase
+import com.echopod.data.playback.local.PlaybackProgressDao
 import com.echopod.data.podcast.local.EpisodeDao
 import com.echopod.data.podcast.local.EpisodeWithProgress
 import com.echopod.data.podcast.local.PodcastDao
@@ -12,6 +13,7 @@
 import com.echopod.data.podcast.local.toEntity
 import com.echopod.data.podcast.remote.FeedRemoteDataSource
 import com.echopod.data.podcast.remote.toParsedFeed
+import com.echopod.domain.playback.model.PlaybackProgress
 import com.echopod.domain.podcast.model.Episode
 import com.echopod.domain.podcast.model.EpisodeWithPodcast
 import com.echopod.domain.podcast.model.FeedPreview
@@ -30,6 +32,7 @@
     private val dataBase: EchoPodDatabase,
     private val podcastDao: PodcastDao,
     private val episodeDao: EpisodeDao,
+    private val progressDao: PlaybackProgressDao,
     private val remote: FeedRemoteDataSource,
     private val clock: Clock
 ) : PodcastRepository, EpisodeRepository {
@@ -64,6 +67,10 @@
         val episode = episodeDao.getWithProgress(episodeId) ?: return null
         val podcast = podcastDao.getById(episode.episode.podcastId) ?: return null
         return EpisodeWithPodcast(episode.toDomain(), podcast.toDomain())
+    }
+
+    override suspend fun saveProgress(progress: PlaybackProgress) {
+        progressDao.upsert(progress.toEntity())
     }
 
     override suspend fun fetchFeed(feedUrl: String): DataResult<FeedPreview> {
```

**文件**：`app/src/main/java/com/echopod/data/podcast/FakePodcastRepository.kt`（修改）

```diff
@@ -2,6 +2,7 @@
 
 import com.echopod.core.common.result.DataError
 import com.echopod.core.common.result.DataResult
+import com.echopod.domain.playback.model.PlaybackProgress
 import com.echopod.domain.podcast.model.Episode
 import com.echopod.domain.podcast.model.EpisodeWithPodcast
 import com.echopod.domain.podcast.model.FeedPreview
@@ -109,4 +110,10 @@
         val podcast = podcastState.value.find { it.id == episode.podcastId } ?: return null
         return EpisodeWithPodcast(episode, podcast)
     }
+
+    override suspend fun saveProgress(progress: PlaybackProgress) {
+        episodeState.update { list ->
+            list.map { if (it.id == progress.episodeId) it.copy(progress = progress) else it }
+        }
+    }
 }
```

写进 Fake 的单集列表后，"继续收听""未听数"这些由单集列表算出来的 Flow 会自动更新，和真实仓库一样。

---

## Step 3：播放器 —— 只载入、不播放

**文件**：`app/src/main/java/com/echopod/data/playback/player/PlayerController.kt`（修改）

```diff
@@ -14,6 +14,12 @@
 
     /** 换成 [media]，定位到 [startPositionMs]；[playWhenReady] 为 true 时缓冲好就开始播放。 */
     suspend fun setMedia(media: PlayerMedia, startPositionMs: Long, playWhenReady: Boolean)
+
+    /**
+     * 播放器里没有内容时载入 [media]、停在 [startPositionMs]，不播放、不缓冲（第一次 [play] 时才 prepare）。
+     * 已经有内容时什么都不做，返回 false。
+     */
+    suspend fun loadIfEmpty(media: PlayerMedia, startPositionMs: Long): Boolean
 
     suspend fun play()
 
```

**文件**：`app/src/main/java/com/echopod/data/playback/player/MediaControllerPlayer.kt`（修改）

```diff
@@ -56,6 +56,16 @@
             setMediaItem(media.toMediaItem(), startPositionMs)
             prepare()
             this.playWhenReady = playWhenReady
+        }
+
+    override suspend fun loadIfEmpty(media: PlayerMedia, startPositionMs: Long): Boolean =
+        withContext(Dispatchers.Main.immediate) {
+            val controller = controller()
+            if (controller.currentMediaItem != null) return@withContext false
+            // 不 prepare：冷启动时不去缓冲网络音频，用户按播放时 play() 再 prepare
+            controller.setMediaItem(media.toMediaItem(), startPositionMs)
+            publish(controller)
+            true
         }
 
     override suspend fun play() = withController {
```

`loadIfEmpty` 自己判断"是否为空"，不让调用方先读 `state` 再决定：冷启动时控制器还没连上，`state` 是空的，但服务里可能有内容（服务还活着）。只有连上之后在主线程读 `currentMediaItem` 才准。

---

## Step 4：写库规则与仓库

### 4.1 `PlaybackProgressTracker`

**文件**：`app/src/main/java/com/echopod/data/playback/PlaybackProgressTracker.kt`（新建）

```kotlin
package com.echopod.data.playback

import com.echopod.data.playback.player.PlayerState
import com.echopod.domain.playback.model.PlaybackProgress
import java.time.Instant
import kotlin.math.abs

/**
 * 决定什么时候把播放位置写进数据库。纯逻辑，不碰协程和数据库：每来一个播放器状态返回要写的进度，
 * 由 [Media3PlaybackRepository] 负责写（JVM 单测直接喂状态序列）。
 *
 * 规则（路线图阶段 4 第 3 项"定期 + 暂停 / 切集时写入"）：
 * 1. 这一集**真的播过**之后才写：冷启动恢复、只载入没播放的单集不写（位置本来就是存档里的）；
 * 2. 位置和上次写入的相差 [saveIntervalMs]（默认 10 秒）以上就写：播放中大约 10 秒一次，暂停时拖动、快进快退也会写；
 * 3. 暂停（`playWhenReady` 由 true 变 false）、播到结尾时马上写；
 * 4. 换集时先把上一集最后的位置写掉；
 * 5. 位置达到 95% 或播到结尾时记为听完（[PlaybackProgress.isCompleted]）。
 *
 * 进程被杀时最多丢 10 秒左右的进度。
 */
internal class PlaybackProgressTracker(private val saveIntervalMs: Long = DEFAULT_SAVE_INTERVAL_MS) {

    private var last: PlayerState? = null
    private var lastSavedPositionMs: Long? = null
    private var played = false

    fun onState(state: PlayerState, now: Instant): List<PlaybackProgress> {
        val saves = mutableListOf<PlaybackProgress>()
        val previous = last
        last = state

        val previousMedia = previous?.media
        val switched = previousMedia != null && previousMedia.episodeId != state.media?.episodeId
        if (switched) {
            if (played) saves += previous.toProgress(now)
            played = false
            lastSavedPositionMs = null
        }

        if (state.media == null) return saves
        if (state.isPlaying) played = true
        if (!played) return saves

        val sameEpisode = !switched && previousMedia != null
        val paused = sameEpisode && previous.playWhenReady && !state.playWhenReady
        val ended = state.isEnded && previous?.isEnded != true
        val moved = lastSavedPositionMs?.let { abs(state.positionMs - it) >= saveIntervalMs } ?: true
        if (paused || ended || moved) {
            saves += state.toProgress(now)
            lastSavedPositionMs = state.positionMs
        }
        return saves
    }

    private fun PlayerState.toProgress(now: Instant): PlaybackProgress {
        val episodeId = requireNotNull(media).episodeId
        return PlaybackProgress(
            episodeId = episodeId,
            positionMs = positionMs,
            isCompleted = isEnded || PlaybackProgress.isCompleted(positionMs, durationMs),
            lastPlayedAt = now,
        )
    }

    companion object {
        const val DEFAULT_SAVE_INTERVAL_MS = 10_000L
    }
}
```

### 4.2 应用级作用域

**文件**：`app/src/main/java/com/echopod/di/DispatchersModule.kt`（修改）

```diff
@@ -5,12 +5,23 @@
 import dagger.hilt.InstallIn
 import dagger.hilt.components.SingletonComponent
 import kotlinx.coroutines.CoroutineDispatcher
+import kotlinx.coroutines.CoroutineScope
 import kotlinx.coroutines.Dispatchers
+import kotlinx.coroutines.SupervisorJob
 import javax.inject.Qualifier
+import javax.inject.Singleton
 
 @Qualifier
 @Retention(AnnotationRetention.BINARY)
 annotation class IoDispatcher
+
+/**
+ * 应用级协程作用域：活到进程结束，不随页面取消。用于"界面关了也要继续"的工作，
+ * 例如播放进度写库（第 5 周周二）。`SupervisorJob`：一个任务失败不影响其他任务。
+ */
+@Qualifier
+@Retention(AnnotationRetention.BINARY)
+annotation class ApplicationScope
 
 
 @Module
@@ -19,4 +30,9 @@
     @Provides
     @IoDispatcher
     fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO
+
+    @Provides
+    @Singleton
+    @ApplicationScope
+    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
 }
```

### 4.3 `Media3PlaybackRepository`

**文件**：`app/src/main/java/com/echopod/data/playback/Media3PlaybackRepository.kt`（修改）

```diff
@@ -1,14 +1,21 @@
 package com.echopod.data.playback
 
+import android.util.Log
 import com.echopod.data.playback.player.PlayerController
 import com.echopod.data.playback.player.PlayerMedia
 import com.echopod.data.playback.player.PlayerState
+import com.echopod.di.ApplicationScope
 import com.echopod.domain.playback.model.NowPlaying
 import com.echopod.domain.playback.repository.PlaybackRepository
 import com.echopod.domain.podcast.model.EpisodeWithPodcast
+import com.echopod.domain.podcast.repository.EpisodeRepository
+import kotlinx.coroutines.CancellationException
+import kotlinx.coroutines.CoroutineScope
 import kotlinx.coroutines.flow.Flow
 import kotlinx.coroutines.flow.distinctUntilChanged
 import kotlinx.coroutines.flow.map
+import kotlinx.coroutines.launch
+import java.time.Clock
 import javax.inject.Inject
 import javax.inject.Singleton
 
@@ -16,17 +23,45 @@
  * 真实播放：把 [PlayerController] 的状态翻译成 domain 的 [NowPlaying]，把 domain 的操作翻译成播放器调用。
  *
  * 播放器是唯一的数据源：这里不另存"当前单集"，Activity 重建、从通知栏切歌后读到的都是播放器里的真实内容。
+ *
+ * 进度持久化：创建时在 [scope]（应用级，活到进程结束）里一直收集播放器状态，按 [PlaybackProgressTracker]
+ * 的规则写库。界面关掉、只剩通知栏在播时也照常写。
  */
 @Singleton
 class Media3PlaybackRepository @Inject constructor(
     private val player: PlayerController,
+    private val episodes: EpisodeRepository,
+    private val clock: Clock,
+    @ApplicationScope scope: CoroutineScope,
 ) : PlaybackRepository {
+
+    init {
+        val tracker = PlaybackProgressTracker()
+        scope.launch {
+            player.state.collect { state ->
+                tracker.onState(state, clock.instant()).forEach { progress ->
+                    // 一次写失败（磁盘满等）不能让收集停掉，否则之后整个进程都不再记进度
+                    try {
+                        episodes.saveProgress(progress)
+                    } catch (e: CancellationException) {
+                        throw e
+                    } catch (e: Exception) {
+                        Log.w(TAG, "saveProgress failed: ${progress.episodeId}", e)
+                    }
+                }
+            }
+        }
+    }
 
     override val nowPlaying: Flow<NowPlaying?> =
         player.state.map { it.toNowPlaying() }.distinctUntilChanged()
 
     override suspend fun play(item: EpisodeWithPodcast, startPositionMs: Long) {
         player.setMedia(item.toPlayerMedia(), startPositionMs, playWhenReady = true)
+    }
+
+    override suspend fun restore(item: EpisodeWithPodcast, startPositionMs: Long) {
+        player.loadIfEmpty(item.toPlayerMedia(), startPositionMs)
     }
 
     override suspend fun togglePlayPause() {
```

`Clock` 第 3 周起就由 Hilt 提供（`ImportViewModel` 在用），写库时间用它，单测可以固定。

### 4.4 `FakePlaybackRepository.restore`

**文件**：`app/src/main/java/com/echopod/data/playback/FakePlaybackRepository.kt`（修改）

```diff
@@ -34,6 +34,12 @@
         )
     }
 
+    override suspend fun restore(item: EpisodeWithPodcast, startPositionMs: Long) {
+        if (_nowPlaying.value != null) return
+        play(item, startPositionMs)
+        _nowPlaying.update { it?.copy(isPlaying = false) }
+    }
+
     override suspend fun togglePlayPause() {
         _nowPlaying.update { it?.copy(isPlaying = !it.isPlaying) }
     }
```

---

## Step 5：外壳创建时恢复

**文件**：`app/src/main/java/com/echopod/presentation/shell/MainShellViewModel.kt`（修改）

```diff
@@ -5,6 +5,7 @@
 import androidx.lifecycle.viewModelScope
 import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
 import com.echopod.domain.playback.usecase.PlayEpisodeUseCase
+import com.echopod.domain.playback.usecase.RestoreLastPlayedUseCase
 import com.echopod.domain.playback.usecase.SeekPlaybackUseCase
 import com.echopod.domain.playback.usecase.TogglePlaybackUseCase
 import com.echopod.domain.settings.usecase.NotificationPermissionAskedUseCase
@@ -25,6 +26,9 @@
  *
  * 播放入口分散在首页、节目详情、订阅页，都通过 [MainShellEvent.PlayEpisode] 汇到这里，页面自己不碰播放 UseCase。
  *
+ * 创建时恢复上次听的单集（[RestoreLastPlayedUseCase]，停在上次的位置、不播放），迷你播放器随之出现。
+ * Activity 重建时会再调用一次，播放器里已经有内容时由仓库忽略。
+ *
  * 单测不需要 Hilt，直接手动构造：`MainShellViewModel(SavedStateHandle(), ...)`。
  */
 @HiltViewModel
@@ -35,7 +39,12 @@
     private val seekPlayback: SeekPlaybackUseCase,
     private val playEpisode: PlayEpisodeUseCase,
     private val notificationPermissionAsked: NotificationPermissionAskedUseCase,
+    restoreLastPlayed: RestoreLastPlayedUseCase,
 ) : ViewModel() {
+
+    init {
+        viewModelScope.launch { restoreLastPlayed() }
+    }
 
     val uiState: StateFlow<MainShellUiState> =
         combine(
```

---

## Step 6：首页显示正在播放

### 6.1 状态

**文件**：`app/src/main/java/com/echopod/presentation/feature/home/HomeUiState.kt`（修改）

```diff
@@ -65,7 +65,7 @@
 )
 
 
-/** "继续收听"卡片。 */
+/** "继续收听"卡片。[isPlaying]：正在播的就是这一集（按钮显示暂停）。 */
 @Immutable
 data class HomeContinueListening(
     val episodeId: String,
@@ -76,6 +76,7 @@
     val positionMs: Long,
     val durationMs: Long,
     val remainingMinutes: Int,
+    val isPlaying: Boolean = false,
 )
 
 /** 首页的用户操作。导航类事件由 [HomeRoute] 转给外层，ViewModel 暂时不需要处理事件。 */
```

### 6.2 映射

**文件**：`app/src/main/java/com/echopod/presentation/feature/home/HomeUiStateMapper.kt`（修改）

```diff
@@ -11,8 +11,13 @@
 import java.time.Instant
 import java.time.ZoneId
 
+/** 正在播放的是哪一集、是否在播（首页只需要这两项）。 */
+internal data class PlayingEpisode(val episodeId: String, val isPlaying: Boolean)
+
 /**
  * domain 模型 → 首页界面状态。纯函数，[now] 与 [zone] 由调用方传入，方便单测固定时间。
+ *
+ * @param playing 正在播放的单集：最新更新里这一集显示"播放中"，继续收听卡片的按钮显示暂停。
  */
 internal fun buildHomeUiState(
     subscriptions: List<Podcast>,
@@ -20,20 +25,23 @@
     continueListening: EpisodeWithPodcast?,
     now: Instant,
     zone: ZoneId,
+    playing: PlayingEpisode? = null,
 ): HomeUiState {
-    val episodes = latestEpisodes.map { it.toHomeEpisode(now, zone) }
+    val episodes = latestEpisodes.map { it.toHomeEpisode(now, zone, playing) }
     return HomeUiState(
         isLoading = false,
         today = now.atZone(zone).toLocalDate(),
         updatedPodcastCount = subscriptions.count { it.hasNewEpisodes },
         newEpisodeCount = episodes.count { it.isNew },
-        continueListening = continueListening?.toContinueListening(),
+        continueListening = continueListening?.toContinueListening(
+            isPlaying = playing?.isPlaying == true && playing.episodeId == continueListening.episode.id,
+        ),
         subscriptions = subscriptions.map { HomeSubscription(it.id, it.title, it.hasNewEpisodes,it.artworkUrl) },
         latestEpisodes = episodes,
     )
 }
 
-private fun EpisodeWithPodcast.toHomeEpisode(now: Instant, zone: ZoneId): HomeEpisode {
+private fun EpisodeWithPodcast.toHomeEpisode(now: Instant, zone: ZoneId, playing: PlayingEpisode?): HomeEpisode {
     val inProgress = episode.inProgressFraction()
     return HomeEpisode(
         episodeId = episode.id,
@@ -43,7 +51,7 @@
         durationMinutes = roundedMinutes(episode.durationMs),
         remainingMinutes = inProgress?.let { roundedMinutes(episode.remainingMs()) },
         listenProgress = inProgress,
-        status = episodeStatusOf(episode.progress),
+        status = episodeStatusOf(episode.progress, isPlaying = playing?.episodeId == episode.id),
         isNew = isNewEpisode(),
     )
 }
@@ -58,7 +66,7 @@
             episode.progress == null &&
             !episode.publishedAt.isBefore(podcast.lastUpdatedAt)
 
-private fun EpisodeWithPodcast.toContinueListening(): HomeContinueListening {
+private fun EpisodeWithPodcast.toContinueListening(isPlaying: Boolean): HomeContinueListening {
     val position = episode.progress?.positionMs ?: 0
     return HomeContinueListening(
         episodeId = episode.id,
@@ -69,16 +77,17 @@
         positionMs = position,
         durationMs = episode.durationMs,
         remainingMinutes = roundedMinutes(episode.remainingMs()),
+        isPlaying = isPlaying,
     )
 }
 
 /**
  * 单集在列表里显示哪个状态（优先级：播放中 › 已下载 › 下载中 › 已播放）。
  *
- * 现在只有收听进度这一个数据来源，所以只会得到 [EpisodeStatus.Played] 或 [EpisodeStatus.None]；
- * 阶段 4（播放中）、阶段 11（下载）再按优先级在这里加分支。
+ * 播放中：播放器里当前的这一集（暂停中也算，它就是迷你播放器里那一集）。阶段 11（下载）再按优先级在这里加分支。
  */
-internal fun episodeStatusOf(progress: PlaybackProgress?): EpisodeStatus = when {
+internal fun episodeStatusOf(progress: PlaybackProgress?, isPlaying: Boolean = false): EpisodeStatus = when {
+    isPlaying -> EpisodeStatus.Playing
     progress?.isCompleted == true -> EpisodeStatus.Played
     else -> EpisodeStatus.None
 }
```

### 6.3 ViewModel

**文件**：`app/src/main/java/com/echopod/presentation/feature/home/HomeViewModel.kt`（修改）

```diff
@@ -5,6 +5,7 @@
 import androidx.lifecycle.viewModelScope
 import com.echopod.R
 import com.echopod.core.common.message.UiMessage
+import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
 import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
 import com.echopod.domain.podcast.usecase.ObserveLatestEpisodesUseCase
 import com.echopod.domain.podcast.usecase.ObserveSubscriptionsUseCase
@@ -14,6 +15,8 @@
 import kotlinx.coroutines.flow.SharingStarted
 import kotlinx.coroutines.flow.StateFlow
 import kotlinx.coroutines.flow.combine
+import kotlinx.coroutines.flow.distinctUntilChanged
+import kotlinx.coroutines.flow.map
 import kotlinx.coroutines.flow.stateIn
 import kotlinx.coroutines.flow.update
 import kotlinx.coroutines.launch
@@ -26,6 +29,9 @@
  * [savedStateHandle] 只存 Expanded 右栏选中的节目，折叠再展开、进程重建后右栏还是那个节目。
  * 滚动位置由 `rememberLazyListState` 保存。
  * [clock] 注入而不是直接 `Instant.now()`：单测里用固定时间，"2 小时前"等结果才稳定。
+ *
+ * 正在播放只取"哪一集、是否在播"（[PlayingEpisode]）：位置每秒都变，整页跟着重算没有必要；
+ * 继续收听卡片和列表里的进度来自数据库，播放中约 10 秒更新一次（第 5 周周二的写库规则）。
  */
 @HiltViewModel
 class HomeViewModel @Inject constructor(
@@ -34,8 +40,13 @@
     observeContinueListening: ObserveContinueListeningUseCase,
     private val refreshSubscriptions: RefreshSubscriptionsUseCase,
     private val clock: Clock,
-    private val savedStateHandle: SavedStateHandle
+    private val savedStateHandle: SavedStateHandle,
+    observeNowPlaying: ObserveNowPlayingUseCase,
 ) : ViewModel() {
+
+    private val playing = observeNowPlaying()
+        .map { it?.let { nowPlaying -> PlayingEpisode(nowPlaying.episodeId, nowPlaying.isPlaying) } }
+        .distinctUntilChanged()
 
     /** 刷新状态单独放：它不来自数据库，和三个数据流合并后一起进 [uiState]。 */
     private val refresh = MutableStateFlow(RefreshState())
@@ -45,10 +56,10 @@
             observeSubscriptions(),
             observeLatestEpisodes(),
             observeContinueListening(),
-            refresh,
+            combine(refresh, playing, ::Pair),
             savedStateHandle.getStateFlow<String?>(KEY_SELECTED_PODCAST, null)
-        ) { subscriptions, latest, continueListening, refresh,selectedPodcastId ->
-            buildHomeUiState(subscriptions, latest, continueListening, clock.instant(), clock.zone)
+        ) { subscriptions, latest, continueListening, (refresh, playing), selectedPodcastId ->
+            buildHomeUiState(subscriptions, latest, continueListening, clock.instant(), clock.zone, playing)
                 .copy(isRefreshing = refresh.isRefreshing, refreshMessage = refresh.message, selectedPodcastId = selectedPodcastId)
         }.stateIn(
             scope = viewModelScope,
```

`combine` 的类型安全重载最多 5 个流，刷新状态和正在播放先合成一个 `Pair`。

### 6.4 卡片按钮

**文件**：`app/src/main/java/com/echopod/presentation/feature/home/HomeScreen.kt`（修改）

```diff
@@ -447,7 +447,7 @@
             formatMinutesSeconds(positionMs),
             formatMinutesSeconds(durationMs)
         ),
-        isPlaying = false, // 阶段 4 接入真实播放后，由"当前播放的是不是这一集"决定
+        isPlaying = isPlaying,
     )
 
 /** @param showNewDot 只有 Expanded 详情栏显示新单集圆点（Compact 设计稿没有）。 */
```

---

## Step 7：测试

### 7.1 JVM（9 个）

**文件**：`app/src/test/java/com/echopod/data/playback/PlaybackProgressTrackerTest.kt`（新建，4 个）

```kotlin
package com.echopod.data.playback

import com.echopod.data.playback.player.PlayerMedia
import com.echopod.data.playback.player.PlayerState
import com.echopod.domain.playback.model.PlaybackProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** 进度写库规则：直接喂播放器状态序列，看每一步要写什么。 */
class PlaybackProgressTrackerTest {

    private val tracker = PlaybackProgressTracker()

    private fun media(id: String) = PlayerMedia(id, "p1", id, "节目", null, "", durationMs = 40 * MINUTE)

    private fun playing(id: String, positionMs: Long) =
        PlayerState(media(id), positionMs, 40 * MINUTE, playWhenReady = true, isPlaying = true)

    private fun feed(state: PlayerState) = tracker.onState(state, NOW)

    @Test
    fun whilePlaying_savesAboutEveryTenSeconds() {
        assertEquals(listOf(0L), feed(playing("a", 0)).map { it.positionMs })   // 开始播放先写一次
        assertTrue(feed(playing("a", 5_000)).isEmpty())
        assertTrue(feed(playing("a", 9_000)).isEmpty())
        assertEquals(listOf(10_000L), feed(playing("a", 10_000)).map { it.positionMs })
        assertTrue(feed(playing("a", 15_000)).isEmpty())
    }

    @Test
    fun pause_andSwitchEpisode_saveImmediately() {
        feed(playing("a", 0))
        val paused = feed(playing("a", 4_000).copy(playWhenReady = false, isPlaying = false))
        assertEquals(listOf(4_000L), paused.map { it.positionMs })

        feed(playing("a", 6_000))
        val switched = feed(playing("b", 0))
        assertEquals(listOf("a" to 6_000L, "b" to 0L), switched.map { it.episodeId to it.positionMs })
    }

    @Test
    fun ninetyFivePercentOrEnded_marksCompleted() {
        feed(playing("a", 0))
        assertFalse(feed(playing("a", 37 * MINUTE)).single().isCompleted)
        assertTrue(feed(playing("a", 38 * MINUTE)).single().isCompleted)      // 38 / 40 = 95%

        assertFalse(PlaybackProgress.isCompleted(positionMs = 60_000, durationMs = 0))  // 时长未知不算
        val ended = feed(playing("a", 38 * MINUTE + 1_000).copy(isPlaying = false, isEnded = true))
        assertTrue(ended.single().isCompleted)
    }

    @Test
    fun loadedButNeverPlayed_writesNothing() {
        val restored = PlayerState(media("a"), positionMs = 17 * MINUTE, durationMs = 40 * MINUTE)
        assertTrue(feed(restored).isEmpty())
        assertTrue(feed(restored.copy(positionMs = 30 * MINUTE)).isEmpty())   // 恢复后拖动、但没播
        assertTrue(feed(playing("b", 0)).map { it.episodeId } == listOf("b"))  // 换集也不写 a
    }

    private companion object {
        const val MINUTE = 60_000L
        val NOW: Instant = Instant.parse("2026-12-29T08:00:00Z")
    }
}
```

**文件**：`app/src/test/java/com/echopod/data/playback/player/FakePlayerController.kt`（修改）

```diff
@@ -26,6 +26,13 @@
         )
     }
 
+    override suspend fun loadIfEmpty(media: PlayerMedia, startPositionMs: Long): Boolean {
+        if (state.value.media != null) return false
+        calls += "load:${media.episodeId}@$startPositionMs"
+        state.value = PlayerState(media = media, positionMs = startPositionMs, durationMs = media.durationMs)
+        return true
+    }
+
     override suspend fun play() {
         calls += "play"
         state.update { it.copy(playWhenReady = true, isPlaying = true, isEnded = false) }
```

**文件**：`app/src/test/java/com/echopod/data/playback/Media3PlaybackRepositoryTest.kt`（修改，+2）

```diff
@@ -1,22 +1,27 @@
 package com.echopod.data.playback
 
 import com.echopod.data.playback.player.FakePlayerController
+import com.echopod.data.podcast.FakePodcastRepository
 import com.echopod.domain.podcast.model.Episode
 import com.echopod.domain.podcast.model.EpisodeWithPodcast
 import com.echopod.domain.podcast.model.Podcast
 import kotlinx.coroutines.flow.first
 import kotlinx.coroutines.flow.update
+import kotlinx.coroutines.test.TestScope
+import kotlinx.coroutines.test.UnconfinedTestDispatcher
 import kotlinx.coroutines.test.runTest
 import org.junit.Assert.assertEquals
 import org.junit.Assert.assertFalse
 import org.junit.Assert.assertNull
 import org.junit.Assert.assertTrue
 import org.junit.Test
+import java.time.Clock
 import java.time.Instant
+import java.time.ZoneOffset
 
 /**
- * 播放仓库的翻译规则：播放器状态 → NowPlaying，domain 操作 → 播放器调用。
- * 播放器用内存里的假实现。
+ * 播放仓库的翻译规则：播放器状态 → NowPlaying，domain 操作 → 播放器调用；以及进度写库（周二）。
+ * 播放器用内存里的假实现，写库用 Fake 节目仓库。
  */
 class Media3PlaybackRepositoryTest {
 
@@ -33,7 +38,15 @@
         ),
     )
 
-    private fun repository() = Media3PlaybackRepository(player)
+    private val episodes = FakePodcastRepository(listOf(item.podcast), listOf(item.episode))
+
+    /** 进度收集跑在 [TestScope.backgroundScope]，Unconfined：播放器状态一变就同步写库。 */
+    private fun TestScope.repository() = Media3PlaybackRepository(
+        player = player,
+        episodes = episodes,
+        clock = Clock.fixed(T1, ZoneOffset.UTC),
+        scope = kotlinx.coroutines.CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)),
+    )
 
     @Test
     fun emptyPlayer_nowPlayingIsNull_andControlsDoNothing() = runTest {
@@ -92,7 +105,38 @@
         assertEquals(40 * MINUTE, repository.nowPlaying.first()!!.positionMs)
     }
 
+    @Test
+    fun playing_writesProgress_pausingWritesImmediately() = runTest {
+        val repository = repository()
+        repository.play(item, startPositionMs = 0)
+        player.state.update { it.copy(positionMs = 10_000) }        // 播了 10 秒
+
+        assertEquals(10_000L, savedProgress()?.positionMs)
+
+        player.state.update { it.copy(positionMs = 14_000) }
+        repository.togglePlayPause()                                  // 暂停：不到 10 秒也马上写
+        assertEquals(14_000L, savedProgress()?.positionMs)
+        assertEquals(T1, savedProgress()?.lastPlayedAt)
+    }
+
+    @Test
+    fun restore_loadsPausedOnlyWhenPlayerEmpty_andDoesNotWriteProgress() = runTest {
+        val repository = repository()
+
+        repository.restore(item, startPositionMs = 17 * MINUTE)
+        val restored = repository.nowPlaying.first()!!
+        assertEquals(17 * MINUTE, restored.positionMs)
+        assertFalse(restored.isPlaying)
+        assertNull(savedProgress())                                   // 没播过，不写
+
+        repository.restore(item.copy(episode = item.episode.copy(id = "other")), 0)
+        assertEquals("e1", repository.nowPlaying.first()!!.episodeId) // 已经有内容，不替换
+    }
+
+    private suspend fun savedProgress() = episodes.getEpisode("e1")?.episode?.progress
+
     private companion object {
         const val MINUTE = 60_000L
+        val T1: Instant = Instant.parse("2026-12-29T08:00:00Z")
     }
 }
```

仓库的收集协程放在 `backgroundScope` 里（测试结束自动取消），加 `UnconfinedTestDispatcher`：播放器状态一变就同步写库，断言前不用 `advanceUntilIdle`。

**文件**：`app/src/test/java/com/echopod/domain/playback/usecase/PlaybackUseCasesTest.kt`（修改，+1）

```diff
@@ -2,6 +2,7 @@
 
 import com.echopod.data.playback.FakePlaybackRepository
 import com.echopod.data.podcast.FakePodcastRepository
+import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
 import com.echopod.domain.playback.model.PlaybackProgress
 import com.echopod.domain.podcast.model.Episode
 import com.echopod.domain.podcast.model.Podcast
@@ -93,6 +94,23 @@
         assertNull(playback.nowPlaying.first())
     }
 
+    @Test
+    fun restoreLastPlayed_loadsContinueListeningEpisodePaused_orNothing() = runTest {
+        val continueListening = ObserveContinueListeningUseCase(episodes, episodes)
+
+        RestoreLastPlayedUseCase(continueListening, playback)()
+
+        val restored = playback.nowPlaying.first()!!
+        assertEquals("half", restored.episodeId)            // 最近收听、没听完的那一集
+        assertEquals(17 * MINUTE, restored.positionMs)
+        assertFalse(restored.isPlaying)
+
+        val empty = FakePlaybackRepository(initial = null)
+        val nothing = FakePodcastRepository(podcasts = listOf(podcast), episodes = listOf(episode("new")))
+        RestoreLastPlayedUseCase(ObserveContinueListeningUseCase(nothing, nothing), empty)()
+        assertNull(empty.nowPlaying.first())
+    }
+
     private companion object {
         const val MINUTE = 60_000L
         val T0: Instant = Instant.parse("2026-12-28T00:00:00Z")
```

**文件**：`app/src/test/java/com/echopod/presentation/shell/MainShellViewModelTest.kt`（修改，+1）

```diff
@@ -7,8 +7,10 @@
 import com.echopod.data.settings.FakeSettingsRepository
 import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
 import com.echopod.domain.playback.usecase.PlayEpisodeUseCase
+import com.echopod.domain.playback.usecase.RestoreLastPlayedUseCase
 import com.echopod.domain.playback.usecase.SeekPlaybackUseCase
 import com.echopod.domain.playback.usecase.TogglePlaybackUseCase
+import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
 import com.echopod.domain.settings.usecase.NotificationPermissionAskedUseCase
 import kotlinx.coroutines.Dispatchers
 import kotlinx.coroutines.ExperimentalCoroutinesApi
@@ -57,6 +59,7 @@
             seekPlayback = SeekPlaybackUseCase(repository),
             playEpisode = PlayEpisodeUseCase(podcasts, repository),
             notificationPermissionAsked = NotificationPermissionAskedUseCase(settings),
+            restoreLastPlayed = RestoreLastPlayedUseCase(ObserveContinueListeningUseCase(podcasts, podcasts), repository),
         )
 
     @Test
@@ -139,4 +142,17 @@
         assertTrue(viewModel.uiState.value.notificationPermissionAsked)
         assertTrue(settings.settings.first().notificationPermissionAsked)
     }
+
+    @Test
+    fun created_restoresContinueListeningEpisode_pausedAtSavedPosition() = runTest {
+        repository = FakePlaybackRepository(initial = null)
+        val viewModel = createViewModel()
+        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
+
+        val restored = viewModel.uiState.value.nowPlaying!!
+        val expected = ObserveContinueListeningUseCase(podcasts, podcasts)().first()!!
+        assertEquals(expected.episode.id, restored.episodeId)
+        assertEquals(expected.episode.progress!!.positionMs, restored.positionMs)
+        assertFalse(restored.isPlaying)
+    }
 }
```

**文件**：`app/src/test/java/com/echopod/presentation/feature/home/HomeViewModelTest.kt`（修改，+1）

```diff
@@ -7,8 +7,11 @@
 import com.echopod.core.common.result.DataResult
 import com.echopod.core.common.time.RelativeTime
 import com.echopod.core.designsystem.component.EpisodeStatus
+import com.echopod.data.playback.FakePlaybackRepository
 import com.echopod.data.podcast.FakePodcastRepository
 import com.echopod.data.podcast.SampleLibrary
+import com.echopod.domain.playback.repository.PlaybackRepository
+import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
 import com.echopod.domain.podcast.repository.PodcastRepository
 import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
 import com.echopod.domain.podcast.usecase.ObserveLatestEpisodesUseCase
@@ -59,6 +62,7 @@
         repo: FakePodcastRepository = FakePodcastRepository(SampleLibrary(now)),
         refreshRepo: PodcastRepository = repo,
         savedStateHandle: SavedStateHandle = SavedStateHandle(),
+        playback: PlaybackRepository = FakePlaybackRepository(initial = null),
     ) =
         HomeViewModel(
             observeSubscriptions = ObserveSubscriptionsUseCase(repo),
@@ -67,6 +71,7 @@
             refreshSubscriptions = RefreshSubscriptionsUseCase(refreshRepo),
             clock = clock,
             savedStateHandle = savedStateHandle,
+            observeNowPlaying = ObserveNowPlayingUseCase(playback),
         )
 
     @Test
@@ -108,6 +113,26 @@
         assertEquals(87, card.episodeNumber)
         assertEquals(23, card.remainingMinutes)                 // "剩余 23 分钟"
         assertEquals(0.625f, card.progress, 0.001f)             // 38:12 / 61:05
+    }
+
+    @Test
+    fun nowPlaying_marksLatestEpisodePlaying_andContinueCardPlaying() = runTest {
+        val repo = FakePodcastRepository(SampleLibrary(now))
+        val playback = FakePlaybackRepository(initial = null)
+        val viewModel = createViewModel(repo = repo, playback = playback)
+        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
+        val listening = viewModel.uiState.value.latestEpisodes.first { it.title == "细胞里的快递系统" }
+
+        playback.play(repo.getEpisode(listening.episodeId)!!, 0)
+        var state = viewModel.uiState.value
+        assertEquals(EpisodeStatus.Playing, state.latestEpisodes.first { it.episodeId == listening.episodeId }.status)
+        assertFalse(state.continueListening!!.isPlaying)          // 卡片是另一集
+
+        playback.play(repo.getEpisode(state.continueListening!!.episodeId)!!, 0)
+        state = viewModel.uiState.value
+        assertTrue(state.continueListening!!.isPlaying)
+        playback.togglePlayPause()
+        assertFalse(viewModel.uiState.value.continueListening!!.isPlaying)
     }
 
     @Test
```

### 7.2 设备（不新增，改构造参数）

**文件**：`app/src/androidTest/java/com/echopod/data/podcast/PodcastRepositoryImplTest.kt`（修改）

```diff
@@ -39,7 +39,7 @@
         val context = InstrumentationRegistry.getInstrumentation().targetContext
         db = Room.inMemoryDatabaseBuilder(context, com.echopod.data.local.EchoPodDatabase::class.java).build()
         remote = FakeFeedRemoteDataSource()
-        repository = PodcastRepositoryImpl(db, db.podcastDao(), db.episodeDao(), remote, Clock.fixed(NOW, ZoneOffset.UTC))
+        repository = PodcastRepositoryImpl(db, db.podcastDao(), db.episodeDao(), db.playbackProgressDao(), remote, Clock.fixed(NOW, ZoneOffset.UTC))
     }
 
     @After
```

**文件**：`app/src/androidTest/java/com/echopod/debug/DebugSeederTest.kt`（修改）

```diff
@@ -41,7 +41,7 @@
         assets = context.assets
         seedFiles = assets.list(DebugSeeder.SEED_DIR).orEmpty().sorted()
         db = Room.inMemoryDatabaseBuilder(context, EchoPodDatabase::class.java).build()
-        repository = PodcastRepositoryImpl(db, db.podcastDao(), db.episodeDao(), NoNetwork, clock)
+        repository = PodcastRepositoryImpl(db, db.podcastDao(), db.episodeDao(), db.playbackProgressDao(), NoNetwork, clock)
         seeder = DebugSeeder(
             parser = RssParser(),
             repository = repository,
@@ -102,7 +102,7 @@
 
         val trimmed = seeder.trimLatest()
         // 刷新用另一个仓库实例：同一个数据库，但 feed 从 assets 读（debug 构建里由 SeedFeedInterceptor 做同样的事）
-        val refresher = PodcastRepositoryImpl(db, db.podcastDao(), db.episodeDao(), AssetFeeds(assets), clock)
+        val refresher = PodcastRepositoryImpl(db, db.podcastDao(), db.episodeDao(), db.playbackProgressDao(), AssetFeeds(assets), clock)
         val newCounts = before.keys.map { (refresher.refresh(it) as DataResult.Success).data }
 
         val after = repository.observeSubscriptions().first()
```

**文件**：`app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt`（修改）

```diff
@@ -25,6 +25,7 @@
 import com.echopod.data.settings.FakeSettingsRepository
 import com.echopod.domain.playback.usecase.ObserveNowPlayingUseCase
 import com.echopod.domain.playback.usecase.PlayEpisodeUseCase
+import com.echopod.domain.playback.usecase.RestoreLastPlayedUseCase
 import com.echopod.domain.playback.usecase.SeekPlaybackUseCase
 import com.echopod.domain.playback.usecase.TogglePlaybackUseCase
 import com.echopod.domain.podcast.usecase.MarkPodcastViewedUseCase
@@ -83,6 +84,7 @@
             refreshSubscriptions = RefreshSubscriptionsUseCase(repository),
             clock = Clock.systemDefaultZone(),
             savedStateHandle = SavedStateHandle(),
+            observeNowPlaying = ObserveNowPlayingUseCase(playbackRepository),
         )
     }
 
@@ -131,6 +133,10 @@
             seekPlayback = SeekPlaybackUseCase(repository),
             playEpisode = PlayEpisodeUseCase(podcastRepository, repository),
             notificationPermissionAsked = NotificationPermissionAskedUseCase(settings),
+            restoreLastPlayed = RestoreLastPlayedUseCase(
+                ObserveContinueListeningUseCase(podcastRepository, podcastRepository),
+                repository,
+            ),
         )
     }
 
```

外壳 UI 测试里的 `FakePlaybackRepository` 一开始就有内容（设计稿的"夜航电台"），恢复会被忽略，已有的断言不受影响。

---

## Step 8：验证

### 8.1 自动化

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest          # 137
./gradlew :app:lintDebug
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest   # 107
```

### 8.2 手动检查（模拟器）

| # | 操作 | 预期 |
|---|---|---|
| 1 | 播一集 30 秒以上，暂停 | 首页"继续收听"换成这一集，进度和迷你播放器一致 |
| 2 | 继续播放，`adb shell am force-stop com.echopod` 后重新打开 | 迷你播放器显示这一集，位置比杀进程前最多早 10 秒，按钮是"播放"；没有声音、没有缓冲转圈 |
| 3 | 按播放 | 从恢复的位置接着播 |
| 4 | 播放中旋转屏幕、折叠 / 展开 | 不中断，不跳回存档位置（恢复被忽略） |
| 5 | 快进到最后 1 分钟以内（≥95%） | 这一集在节目详情里变成"已播放"，"继续收听"换成下一个没听完的单集或消失 |
| 6 | 再点这一集播放 | 从头开始 |

---

## 测试数量变化

| 日期 | JVM 单测 | 设备测试 | 本日新增 |
|---|---|---|---|
| 周一 | 128 | 107 | — |
| 周二 | 137 | 107 | JVM 9（写库规则 4、仓库 +2、恢复 UseCase +1、外壳 +1、首页 +1） |

---

## 提交顺序一览

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `feat(playback):播放进度写库与冷启动恢复` | Step 1 – Step 5 | `assembleDebug` 通过；杀进程后能恢复 |
| 2 | `feat(home):首页显示正在播放的单集` | Step 6 | `assembleDebug` 通过 |
| 3 | `test(playback):进度写库、冷启动恢复与首页播放状态测试` | Step 7 | 单测 137、设备测试 107 |

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| 进程被杀时最后不到 10 秒的进度丢失 | 可以接受（设计决定 2）；暂停时马上写，绝大多数"听到一半关掉"的情况是先暂停 |
| 恢复时服务还没被系统回收（只是 Activity 销毁），`loadIfEmpty` 要等连接 | 连接在主线程异步进行，不阻塞界面；迷你播放器在连上后才出现，通常几十毫秒 |
| 写库抛异常（磁盘满等） | 试写时发现：异常会结束收集协程，之后整个进程都不再记进度。Step 4.3 里每次写单独 `try / catch`（取消异常照常抛出），失败只记一条日志 |

---

## 下一步（本文档之外）

周三：全屏播放器（外壳级覆盖层）：封面、拖动进度、快退快进、上一集 / 下一集。见 [week-05-playback-wednesday.md](week-05-playback-wednesday.md)。
