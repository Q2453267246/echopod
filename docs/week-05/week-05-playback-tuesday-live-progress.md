# EchoPod 编码步骤：第 5 周周二补充 · "继续收听"卡片的播放时间每秒走

> 前置文档：[week-05-playback-tuesday.md](week-05-playback-tuesday.md)（代码已提交到 `cd55e70`）
>
> 改动范围：2 个主代码文件 + 1 个测试文件。和周三、周四的内容无关，什么时候做都行。
>
> **验证情况**：2026-12-23 在 `cd55e70` 的临时副本里按本文完整做了一遍，你的工作区没有改动。
> - `assembleDebug` 通过；`testDebugUnitTest` 共 **139** 个通过（周二 137 + 本文 2）。
> - 只加测试、不改 `HomeViewModel` 时，第一个新测试失败，说明它能抓到这个问题。
> - 模拟器上 `EchoPodAppTest` 12 个通过；其余设备测试没有重跑。
> - 模拟器播放真实节目：窄屏卡片的时间每 2 秒采样一次，依次是 0:24、0:26、0:28……0:38；暂停后停在 0:41 不动。

---

## 0. 问题与目标

**现象**：播放时，首页"继续收听"卡片的时间（`17:05 / 40:00`）和进度条约 10 秒才跳一次，而迷你播放器的进度每秒都在走。

**原因**：两处读的数据不一样。

```text
播放器 PlayerState（每秒更新）
  ├─→ NowPlaying ─────────────→ 迷你播放器            每秒走
  └─→ PlaybackProgressTracker ─→ 数据库（约 10 秒写一次）
                                   └─→ "继续收听"卡片   10 秒跳一次
```

写库 10 秒一次没有问题，它是为了杀进程后能恢复。问题在于卡片把它当成了实时进度来显示。周二文档的决定 10 认为"约 10 秒变一次"够用，本文改掉这一条。

**目标**：

1. 卡片这一集就是播放器里这一集时，时间、进度条、剩余分钟跟着播放器走；快进快退后马上跟上。
2. 卡片是别的单集时，仍显示数据库里的进度。
3. 写库频率不变；"最新更新""我的订阅"不会每秒重算。

**不做**：节目详情、"最新更新"列表里的"剩余 N 分"。它们只精确到分钟，10 秒更新一次看不出来。

> 三种布局显示的内容不同：只有 Compact 的卡片有 `17:05 / 40:00`；Medium、Expanded 的卡片只有进度条和"剩余 N 分"，变化要细看进度条。

### 设计决定

| # | 决定 | 原因 |
|---|---|---|
| 1 | **不改写库间隔**，只换卡片的数据来源 | 改成每秒写库也能让卡片每秒走，但每次写库都会触发所有带进度的查询，整个首页每秒重算一遍 |
| 2 | **分两层合并**：先算整页内容 `content`，再用播放器位置替换卡片 | `content` 只在数据库、刷新状态、"在播哪一集"变化时重算；每秒那一次只复制一个卡片对象 |
| 3 | 保留 `playing` 的 `distinctUntilChanged` | 列表仍然只关心"哪一集、在不在播"，去掉它就又变成整页每秒重算 |
| 4 | 替换写成纯函数 `withLivePosition`，放在 `HomeUiStateMapper.kt` | 和 `buildHomeUiState` 一样是"数据 → 界面状态"的规则 |
| 5 | 时长也用播放器的 | 和迷你播放器一致；RSS 写的时长常和真实音频差几秒到几十秒 |
| 6 | 剩余分钟继续用 `roundedMinutes` | 和卡片原来的算法一致，开始播放时数字不会因为换了算法而跳 |

---

## 0.1 文件位置一览

| 文件 | 完整路径 | package | 操作 | 步骤 |
|---|---|---|---|---|
| `HomeUiStateMapper.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeUiStateMapper.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 1 |
| `HomeViewModel.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeViewModel.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 2 |
| `HomeViewModelTest.kt` | `app/src/test/java/com/echopod/presentation/feature/home/HomeViewModelTest.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 3 |

`HomeUiState`、`HomeScreen` 和卡片组件都不用改：字段没变，只是值更新得更勤。

---

## Step 1：`withLivePosition` —— 用播放器位置替换卡片

**文件**：`app/src/main/java/com/echopod/presentation/feature/home/HomeUiStateMapper.kt`（修改）

```diff
@@ -3,6 +3,7 @@ package com.echopod.presentation.feature.home
 import com.echopod.core.common.time.relativeTimeOf
 import com.echopod.core.common.time.roundedMinutes
 import com.echopod.core.designsystem.component.EpisodeStatus
+import com.echopod.domain.playback.model.NowPlaying
 import com.echopod.domain.playback.model.PlaybackProgress
 import com.echopod.domain.podcast.model.EpisodeWithPodcast
 import com.echopod.domain.podcast.model.Podcast
@@ -44,6 +45,30 @@ internal fun buildHomeUiState(
     )
 }
 
+/**
+ * "继续收听"卡片就是播放器里这一集时，时间、进度条、剩余分钟换成播放器的实时位置（播放中每秒更新）。
+ *
+ * 数据库里的进度约 10 秒才写一次，只够恢复用，直接拿来显示会 10 秒跳一次。
+ * 卡片是别的单集、或播放器里没有内容时原样返回，继续显示数据库里的进度。
+ *
+ * 只换 [HomeUiState.continueListening]，其余字段还是原来的对象，列表不用重算。
+ */
+internal fun HomeUiState.withLivePosition(nowPlaying: NowPlaying?): HomeUiState {
+    val card = continueListening ?: return this
+    if (nowPlaying?.episodeId != card.episodeId) return this
+    // 播放器和 RSS 都没给出时长时 nowPlaying.durationMs 为 0，沿用卡片原来的
+    val durationMs = if (nowPlaying.durationMs > 0) nowPlaying.durationMs else card.durationMs
+    val positionMs = nowPlaying.positionMs
+    return copy(
+        continueListening = card.copy(
+            progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
+            positionMs = positionMs,
+            durationMs = durationMs,
+            remainingMinutes = roundedMinutes(durationMs - positionMs),
+        ),
+    )
+}
+
 private fun EpisodeWithPodcast.toHomeEpisode(
     now: Instant,
     zone: ZoneId,
```

- `nowPlaying?.episodeId != card.episodeId` 一行挡住两种情况：播放器里没有内容（`null`）、播的是别的单集。
- `copy` 只换 `continueListening`，`latestEpisodes`、`subscriptions` 还是原来的对象，对应的列表项参数没变。
- 暂停时也会替换：播放器停在哪里，卡片就显示哪里，暂停后快进也能马上看到。

---

## Step 2：`HomeViewModel` 分两层合并

**文件**：`app/src/main/java/com/echopod/presentation/feature/home/HomeViewModel.kt`（修改）

先加一个 import：

```kotlin
import kotlinx.coroutines.flow.Flow
```

再把类里从 `private val playing` 到 `uiState` 结束（`onEvent` 之前）的部分整段换成：

```kotlin
    private val nowPlaying = observeNowPlaying()

    /** 列表只关心"哪一集、在不在播"，去掉每秒都变的位置，整页不用每秒重算。 */
    private val playing = nowPlaying.map { it?.let { nowPlaying ->
        PlayingEpisode(nowPlaying.episodeId,nowPlaying.isPlaying)
    } }.distinctUntilChanged()

    /** 刷新状态单独放：它不来自数据库，和三个数据流合并后一起进 [uiState]。 */
    private val refresh = MutableStateFlow(RefreshState())

    /** 除卡片实时位置以外的整页内容：数据库、刷新状态、"在播哪一集"变化时才重算。 */
    private val content: Flow<HomeUiState> =
        combine(
            observeSubscriptions(),
            observeLatestEpisodes(),
            observeContinueListening(),
            combine(refresh,playing,::Pair),
            savedStateHandle.getStateFlow<String?>(KEY_SELECTED_PODCAST, null)
        ) { subscriptions, latest, continueListening, (refresh,playing),selectedPodcastId ->
            buildHomeUiState(subscriptions, latest, continueListening, clock.instant(), clock.zone,playing)
                .copy(isRefreshing = refresh.isRefreshing, refreshMessage = refresh.message, selectedPodcastId = selectedPodcastId)
        }

    /** 播放中每秒更新一次，但每次只换"继续收听"卡片（见 [withLivePosition]）。 */
    val uiState: StateFlow<HomeUiState> =
        combine(content, nowPlaying) { state, nowPlaying -> state.withLivePosition(nowPlaying) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = HomeUiState(),
            )
```

- 原来的 `uiState` 改名为私有的 `content`，去掉 `stateIn`；里面的合并逻辑一行不改。
- `stateIn` 挪到新的 `uiState` 上，参数和原来一样。
- `Flow` 的 import 是 `kotlinx.coroutines.flow.Flow`，别选成 `java.util.concurrent.Flow`。

改完后的数据流：

```text
数据库、刷新、选中节目 ─┐
nowPlaying → playing ──┴→ content（偶尔变）─┐
nowPlaying（每秒变）────────────────────────┴→ withLivePosition → uiState
```

---

## Step 3：测试（+2）

**文件**：`app/src/test/java/com/echopod/presentation/feature/home/HomeViewModelTest.kt`（修改）

```diff
@@ -29,6 +29,7 @@ import org.junit.After
 import org.junit.Assert.assertEquals
 import org.junit.Assert.assertFalse
 import org.junit.Assert.assertNull
+import org.junit.Assert.assertSame
 import org.junit.Assert.assertTrue
 import org.junit.Before
 import org.junit.Test
@@ -135,6 +136,43 @@ class HomeViewModelTest {
         assertFalse(viewModel.uiState.value.continueListening!!.isPlaying)
     }
 
+    @Test
+    fun continueCard_followsPlayerPosition_withoutRebuildingLists() = runTest {
+        val repo = FakePodcastRepository(SampleLibrary(now))
+        val playback = FakePlaybackRepository(initial = null)
+        val viewModel = createViewModel(repo = repo, playback = playback)
+        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
+        val saved = viewModel.uiState.value.continueListening!!
+
+        playback.play(repo.getEpisode(saved.episodeId)!!, saved.positionMs)
+        val before = viewModel.uiState.value
+        playback.seekBy(1)                                       // 播放器走了 1 秒，没有写库
+
+        val after = viewModel.uiState.value
+        assertEquals(saved.positionMs + 1_000, after.continueListening!!.positionMs)
+        assertSame(before.latestEpisodes, after.latestEpisodes)  // 列表是同一个对象，没有重算
+        assertSame(before.subscriptions, after.subscriptions)
+
+        playback.seekBy(10 * 60)
+        val card = viewModel.uiState.value.continueListening!!
+        assertEquals(13, card.remainingMinutes)                  // 61:05 - 48:13
+        assertEquals(card.positionMs.toFloat() / card.durationMs, card.progress, 0.001f)
+    }
+
+    @Test
+    fun continueCard_otherEpisodePlaying_keepsSavedProgress() = runTest {
+        val repo = FakePodcastRepository(SampleLibrary(now))
+        val playback = FakePlaybackRepository(initial = null)
+        val viewModel = createViewModel(repo = repo, playback = playback)
+        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
+        val saved = viewModel.uiState.value.continueListening!!
+        val other = viewModel.uiState.value.latestEpisodes.first { it.episodeId != saved.episodeId }
+
+        playback.play(repo.getEpisode(other.episodeId)!!, 5_000)
+
+        assertEquals(saved, viewModel.uiState.value.continueListening)
+    }
+
     @Test
     fun latestEpisodes_timeDurationAndStatus() = runTest {
         val viewModel = createViewModel()
```

| 测试 | 验证什么 |
|---|---|
| `continueCard_followsPlayerPosition_withoutRebuildingLists` | 播放器走 1 秒，卡片也走 1 秒（没有写库）；两个列表是同一个对象，没有重算 |
| `continueCard_otherEpisodePlaying_keepsSavedProgress` | 播别的单集时，卡片保持原来的进度 |

`FakePlaybackRepository` 不写库，所以卡片能动，就说明位置来自播放器。

---

## Step 4：验证

### 4.1 自动化

```bash
./gradlew :app:assembleDebug
```

```bash
./gradlew :app:testDebugUnitTest
```

单测应为 139 个。

### 4.2 手动检查

窄屏（或折叠屏合上）时看得最清楚：

| # | 操作 | 预期 |
|---|---|---|
| 1 | 播放一集，停在首页看"继续收听"卡片 | 时间每秒走一格 |
| 2 | 点卡片上的暂停 | 时间停住，和按下时的位置一致 |
| 3 | 换到 Medium 宽度，点迷你播放器的快进 30 秒 | 卡片的进度条马上跟着往前 |
| 4 | 播 30 秒以上后杀掉进程，再打开 | 卡片和迷你播放器停在同一位置，最多早约 10 秒 |

---

## 提交

| 提交 | 包含的文件 | 可验证点 |
|---|---|---|
| `fix(home):继续收听卡片跟随播放器位置每秒更新` | Step 1–3 | 单测 139 |

---

## 对后面文档的影响

- **单测数量**：周三到周五文档里写的单测总数，都要在原数字上加 2（例如周五结束时 149 → 151）。
- **周五 Step 4** 也改 `HomeUiStateMapper.kt` 和 `HomeViewModelTest.kt`，但位置不同，两边的 diff 不冲突；行号会往后移，按上下文找位置即可。
- **周五 Step 3 的保护**只针对已听完的单集：重听时前 10 秒卡片仍是原来那一集，之后才换成它。播放没听过、没听完的单集，卡片仍是一出声就换。
