# 第 5 周周二 · 开发思路：进度记忆

> 本文只讲**思路**：要做成什么样、为什么这样拆、关键处怎么写（伪代码）。逐行代码、完整文件和测试代码见步骤文档 [week-05-playback-tuesday.md](week-05-playback-tuesday.md)。
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 5 周周二 · 整体计划 [week-05-plan.md](week-05-plan.md) §1.3 决定 2、4 · 前置：周一（真实播放，见 [开发思路](week-05-playback-monday-overview.md)）

---

## 1. 一句话目标

**听到哪里，下次就从哪里接着听**：播放位置自动写进数据库；杀掉进程再打开，迷你播放器停在上次的单集和位置（不自动播放）；首页"继续收听"显示真实进度。

---

## 2. 设计稿

没有新界面，只是让首页已有的两处显示真实状态（[01-首页.png](../../EchoPod-设计稿/PNG/01-手机/01-首页.png)）：

| 位置 | 之前 | 今天之后 |
|---|---|---|
| "继续收听"卡片的按钮 | 永远是 ▶ | 正在播这一集时是 ⏸ |
| "最新更新"里正在播的那一行 | 没有标记 | 显示"播放中" |

---

## 3. 起点：现在的代码长什么样

| 位置 | 现状 | 今天之后 |
|---|---|---|
| `playback_progress` 表、`PlaybackProgressDao.upsert` | 第 3 周就有，只有种子数据在写 | 播放时写。**不改表，不需要数据库迁移** |
| `EpisodeRepository` | 能读进度，不能写 | 加 `saveProgress` |
| `PlaybackProgress.isCompleted` | 只是一个字段，没有判定标准 | 有了标准：达到 95% 或播到结尾 |
| `PlayerController` | 载入时总会 `prepare`（开始缓冲） | 加 `loadIfEmpty`：只载入，不缓冲 |
| 协程作用域 | 只有各 ViewModel 自己的 `viewModelScope` | 加应用级作用域 `@ApplicationScope` |

---

## 4. 整体结构

```text
        写：播放中一直在跑                              读：打开 App 时一次

PlayerController.state                          MainShellViewModel 创建
      │ 每次变化                                       │
      ▼                                               ▼
PlaybackProgressTracker                         RestoreLastPlayedUseCase
（纯逻辑：这次要不要写？）                           │ 取"继续收听"那一集
      │ 要写的进度                                     ▼
      ▼                                         PlaybackRepository.restore
EpisodeRepository.saveProgress                        │
      │                                               ▼
      ▼                                         PlayerController.loadIfEmpty
playback_progress 表 ─────────────────────────▶（播放器空着才载入，不播放）
      │ Room 自动通知
      ▼
首页"继续收听"、未听数、"已播放" 一起更新
```

写进度时不需要通知任何页面：各页面本来就在观察数据库。

---

## 5. 核心思路

### 5.1 "什么时候写"单独做成一个类

写库规则有好几条，组合起来容易错。所以 `PlaybackProgressTracker` 只做判断：输入一个播放器状态，输出要写的进度，不碰协程，也不碰数据库。

```kotlin
// 伪代码
fun onState(state, now): List<PlaybackProgress> {
    if (换集了) { 播过的话，写上一集最后的位置; 重新开始记 }
    if (state.isPlaying) played = true
    if (!played) return 空                       // 只载入、没播过：不写
    if (刚暂停 || 刚播完 || 和上次写入相差 ≥ 10 秒) 写当前位置
}
```

| 规则 | 理由 |
|---|---|
| 每 10 秒写一次 | 进程被杀最多丢约 10 秒；写一行很便宜，不用更省 |
| 暂停、播完、换集时马上写 | 多数人是先暂停再离开，这时一秒都不丢 |
| **真的播过才写** | 恢复时如果也写，`lastPlayedAt` 会变成"打开 App 的时间"，"继续收听"的排序就乱了 |
| 换集时返回**上一集**的进度 | 新状态到来时旧单集已经不在播放器里，只有这里还记得它最后的位置 |

### 5.2 在哪里跑：应用级作用域

界面关掉、只剩通知栏在播时也要写。`viewModelScope` 会随页面取消，所以由仓库在 `@ApplicationScope` 里收集，活到进程结束。仓库是单例，只会启动一次。

```kotlin
// 伪代码：Media3PlaybackRepository
init { scope.launch { player.state.collect { s ->
    tracker.onState(s, clock.instant()).forEach {
        try { episodes.saveProgress(it) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { Log.w(...) }          // 写失败只记日志
    }
} } }
```

`try / catch` 必须包住**单次写入**，不能包在整个 `collect` 外面。否则失败一次收集就停了，这个进程里之后都不再记进度，而且没有任何提示。

### 5.3 听完的标准：95%

片尾常有音乐或广告，很多人不会听到最后一秒。所以位置达到时长的 95%，或者播到结尾，都算听完。时长未知（0）时只认播到结尾。

标准放在 domain（`PlaybackProgress.COMPLETED_RATIO`），以后"标记为已播放"等功能用同一个数。

### 5.4 恢复：只摆好，不播放、不缓冲

恢复的就是首页"继续收听"那一集，直接用已有的 `ObserveContinueListeningUseCase`，迷你播放器和卡片不会各说各的。

| 做法 | 理由 |
|---|---|
| 只 `setMediaItem`，不 `prepare` | 打开 App 不应该就去下载音频。用户按播放时，周一写的 `play()` 发现是 `STATE_IDLE` 会先 `prepare` |
| 播放器里已有内容就什么都不做 | Activity 重建时会再恢复一次，不能把正在播的换掉、跳回存档位置 |
| "是否为空"由 `loadIfEmpty` 在**连上之后**判断 | 冷启动时还没连上，`state` 是空的，但服务里可能还有内容。先读 `state` 再决定就会判断错 |

### 5.5 首页只关心两件事

播放位置每秒都变。首页如果直接观察 `nowPlaying`，整页每秒都要重算。它其实只需要知道"哪一集、在不在播"：

```kotlin
// 伪代码：HomeViewModel
playing = observeNowPlaying().map { PlayingEpisode(it.episodeId, it.isPlaying) }.distinctUntilChanged()
```

卡片上的进度来自数据库，播放中约 10 秒更新一次。实际用起来像卡住了，之后改为跟随播放器每秒更新，列表仍不重算，见[补充文档](week-05-playback-tuesday-live-progress.md)。

两处的含义不同：列表的"播放中"表示"迷你播放器里是这一集"，暂停时也显示；卡片按钮表示"按下会发生什么"，暂停时就是 ▶。

---

## 6. 测试思路

| 测试 | 类型 | 验证 |
|---|---|---|
| `PlaybackProgressTrackerTest`（4 个） | JVM | 约 10 秒一次；暂停、换集马上写；95% 或播完记为听完；只载入不写 |
| `Media3PlaybackRepositoryTest`（+2） | JVM | 播放时真的写进仓库；恢复只在播放器空着时生效，而且不写进度 |
| 恢复 UseCase、外壳、首页（各 +1） | JVM | 恢复后是暂停状态、位置正确；首页两处显示正确 |

规则类的测试就是喂一串状态、看输出，不需要协程，也不用等时间。

设备测试数量不变，但仓库和 ViewModel 的构造参数变了，`PodcastRepositoryImplTest`、`DebugSeederTest`、`EchoPodAppTest` 要跟着改。

预期数量：单测 128 → **137**，设备测试仍为 **107**。

---

## 7. 手动验证

| 操作 | 应该看到 |
|---|---|
| 播 30 秒以上，`adb shell am force-stop com.echopod`，再打开 | 迷你播放器停在这一集，最多早约 10 秒；没有声音 |
| 按播放 | 从恢复的位置接着播 |
| 播放中旋转、折叠 / 展开 | 不中断，不跳回存档位置 |
| 快进到 95% 以后 | 变成"已播放"，从"继续收听"消失；再点播放从头开始 |

---

## 8. 实施顺序（对应 3 个提交）

| # | 做什么 | 提交 | 做完能验证什么 |
|---|---|---|---|
| 1 | 写库规则、应用级作用域、恢复（Step 1–5） | `feat(playback):播放进度写库与冷启动恢复` | 杀进程后能恢复 |
| 2 | 首页两处状态（Step 6） | `feat(home):首页显示正在播放的单集` | 首页"播放中"和暂停按钮 |
| 3 | 测试（Step 7） | `test(playback):进度写库、冷启动恢复与首页播放状态测试` | 单测 137 |

和周一一样，提交 1、2 改了构造参数，测试代码要到提交 3 才编得过。

---

## 9. 风险

| 风险 | 应对 |
|---|---|
| 已听完的单集被重新播放又马上暂停，"听完"被改回"没听完" | 试写时出现过一次，来源没查到（周四步骤文档 Step 7 问题 1）。[周五](week-05-playback-friday.md) Step 3 加保护：已听完的单集从头播，开头 10 秒以内不写进度 |
| 进程被杀时丢掉最后几秒 | 接受，最多约 10 秒 |
| "最新更新"那一行右侧的按钮在播放中仍是 ▶，按下会暂停 | 今天只改状态文字和卡片按钮；[周五](week-05-playback-friday.md) Step 4 改按钮 |

---

## 10. 下一步（周三）

全屏播放器：点迷你播放器从底部滑出，能拖动进度、换前后一集。见 [week-05-playback-wednesday-overview.md](week-05-playback-wednesday-overview.md)。
