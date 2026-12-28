# 第 5 周周四 · 开发思路：倍速、定时关闭、大屏播放器 + M3 验收

> 本文只讲**思路**：要做成什么样、为什么这样拆、关键处怎么写（伪代码）。逐行代码、完整文件和测试代码见步骤文档 [week-05-playback-thursday.md](week-05-playback-thursday.md)。
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 5 周周四 · 整体计划 [week-05-plan.md](week-05-plan.md) §1.3 决定 4、7 · 前置：周三（全屏播放器，见 [开发思路](week-05-playback-wednesday-overview.md)）

---

## 1. 一句话目标

补齐播放器剩下的三件事：**倍速**（会记住）、**定时关闭**（界面关了也准时停）、**折叠屏展开后的两种排版**。然后做 **M3 能听**的整体验收。

---

## 2. 设计稿

### 2.1 Medium（600–839dp）

[10-播放器-竖向.png](../../EchoPod-设计稿/PNG/02-折叠屏/10-播放器-竖向.png)

![10-播放器-竖向](../../EchoPod-设计稿/PNG/02-折叠屏/10-播放器-竖向.png)

### 2.2 Expanded（≥ 840dp）

[05-展开-横向播放器双栏.png](../../EchoPod-设计稿/PNG/02-折叠屏/05-展开-横向播放器双栏.png)

![05-展开-横向播放器双栏](../../EchoPod-设计稿/PNG/02-折叠屏/05-展开-横向播放器双栏.png)

### 2.3 拆解：同一批零件，三种摆法

```text
Compact                 Medium                        Expanded
┌──────────────┐   ┌────────────────────────┐   ┌───────────────┬──────────────┐
│ 顶栏          │   │ 顶栏                    │   │ 顶栏           │ 页签卡片       │
│ 封面 ≤ 288    │   │ 封面 40% │ 标题          │   │ 封面 ≤ 240     │ 简介│章节│队列 │
│ 标题          │   │ 进度条                  │   │ 标题（居中）    │              │
│ 进度条        │   │ 倍速 定时 │ ↺ (⏸) ↻    │   │ 进度条         │ 内容在卡片里   │
│ ⏮ ↺ (⏸) ↻ ⏭ │   │ 页签卡片                │   │ ↺ (⏸) ↻       │ 滚动          │
│ 倍速  定时    │   │ （跟整页一起滚动）        │   │ 倍速  定时      │              │
└──────────────┘   └────────────────────────┘   └───────────────┴──────────────┘
```

| 零件 | 来源 |
|---|---|
| 顶栏、标题、进度条、控制按钮 | **复用**周三的，控制按钮用 `showEpisodeButtons = false` 隐藏上 / 下一集 |
| 倍速、定时按钮 `PlayerActions` | **新建**，两种外观：带小字（Compact）、圆角按钮（大屏） |
| 页签卡片 `PlayerInfoCard` | **新建**，只在大屏显示 |

和设计稿有意不同的地方：

- 颜色用令牌，收藏、下载、"更多"、章节进度和"接下来"不画，理由同周三。
- Medium 的控制按钮在倍速 / 定时**右边的剩余宽度**里居中，不是整屏居中。定时开着时左边的按钮会变宽，整屏居中会叠在一起。

---

## 3. 起点：现在的代码长什么样

| 位置 | 现状 | 今天之后 |
|---|---|---|
| `AppSettings.defaultSpeed` | 第 3 周就有，没人用 | 倍速记在这里 |
| `PlayerController` | 不能设倍速 | 加 `setSpeed` |
| `PlaybackRepository.restore` | 没有返回值 | 返回是否真的载入了 |
| `FullPlayer` | 只有手机排版 | 按 `PlayerLayout` 选三种之一 |
| 应用级作用域 | 周二建好，用来写进度 | 定时关闭也在这里计时 |

---

## 4. 整体结构

```text
FullPlayer ── CycleSpeed / SetSleepTimer ──▶ MainShellViewModel
                                                │
               ┌────────────────────────────────┴───────────┐
               ▼                                            ▼
     SetPlaybackSpeedUseCase                         SleepTimerUseCase
        │              │                                    │
        ▼              ▼                                    ▼
  播放器（立刻变）  设置（下次还用）              Media3PlaybackRepository
        ▲              │                          在应用级作用域里计时，到点 pause()
        └── 换集、冷启动恢复时，从设置读回来再设一次

窗口宽度 → NavigationLayout ─┬→ 导航栏 / Rail
                            └→ PlayerLayout → 三种排版
```

---

## 5. 核心思路

### 5.1 倍速：点一下换一档，两个地方都写

设计稿是一个按钮，所以不弹菜单，循环切换：1.0 → 1.2 → 1.5 → 1.8 → 2.0 → 0.8 → 1.0。从原速出发多半是往快调，0.8 放最后。

为什么既改播放器又写设置：播放服务被系统回收后，新建的 ExoPlayer 会回到 1.0 倍，只靠播放器记不住。

| 时机 | 做什么 |
|---|---|
| 点倍速按钮 | 改播放器 + 写设置 |
| 换一集 | 播放后按设置再设一次 |
| 冷启动恢复 | **真的载入了**才按设置设 |

最后一条就是 `restore` 要返回 `Boolean` 的原因：服务还在播、只是 Activity 重建时，不该动正在播的倍速。

### 5.2 定时关闭：在仓库里计时

计时放在 ViewModel 里的话，界面一关就跟着没了，而睡前听播客正是锁屏的时候。所以放在仓库，用周二的应用级作用域：

```kotlin
// 伪代码：Media3PlaybackRepository
fun setSleepTimer(option) {
    job?.cancel()                                        // 新的设置覆盖旧的
    when (option) {
        N 分钟   → 状态 = At(现在 + N 分钟); job = launch { delay(N 分钟); 停 }
        本集结束 → 状态 = EndOfEpisode;      job = launch { 等到 播完 || 换集; 停 }
        关闭     → 状态 = Off
    }
}
fun 停() { player.pause(); 状态 = Off }
```

| 决定 | 理由 |
|---|---|
| 暂停期间也在倒数 | "30 分钟后关"指的是那个时刻，多数播客 App 也这样 |
| 按钮显示"23:40 停"，不显示倒数 | 不用每秒重组，锁屏回来一眼能看懂 |
| "本集结束"把**换集**也算上 | 第 6 周会自动播下一集，到时不用再改 |
| 用 `delay` 计时 | 单测可以用虚拟时间快进，不用真等 |

### 5.3 三种排版：只看窗口宽度

外壳已经用窗口宽度算出 `NavigationLayout`，直接换算成 `PlayerLayout` 传给 `FullPlayer`，不再判断第二次。这样不会出现"导航是 Rail、播放器却是手机排版"，UI 测试也能直接指定排版。

```kotlin
// 伪代码：FullPlayer
var tab by rememberSaveable { mutableStateOf(Summary) }     // 放在 when 外面
Box(背景 + safeDrawing) {
    when (layout) { Compact → …; Medium → …(tab); Expanded → …(tab) }
}
```

选中的页签存在分支**外面**，折叠屏转一下从 Medium 到 Expanded，还是原来那个页签。

Expanded 两栏之间和四周有空隙，点那里会点到下面的页面，[周五](week-05-playback-friday.md) Step 1.2 加一层空的 `pointerInput` 挡住。如果周三已经加了，今天 Step 3.4 改写 `FullPlayer` 最外层时**别把它漏掉**。

### 5.4 页签先画三个，内容只有简介

"不画点了没反应的按钮"在这里例外：路线图要求先画出页签。章节、队列显示一句空状态，第 6 周只往里填内容，排版不动。

简介用 RSS 的纯文本 `summary`，不渲染 HTML；完整的节目笔记放在第 6 周的单集详情。

---

## 6. 测试思路

| 测试 | 类型 | 验证 |
|---|---|---|
| `Media3PlaybackRepositoryTest`（+3） | JVM | 倍速传给播放器、换集后保持；按分钟到点暂停，可以覆盖和取消；"本集结束"在播完或换集时停 |
| `PlaybackUseCasesTest`（+3） | JVM | 倍速写进设置、播放时读回；循环顺序；定时的设置与观察 |
| `MainShellViewModelTest`（+1） | JVM | 两个事件更新状态 |
| `FullPlayerTest`（+3） | 设备 | 按钮发出事件；定时开着时显示状态；切换排版后页签不变 |

倍速按钮整体是一个无障碍节点，测试要按内容描述"播放速度 1.2 倍，点按切换"找，按文字"1.2x"找不到。

预期数量：单测 140 → **147**，设备测试 111 → **114**。

---

## 7. M3 能听验收

用真实的 HTTPS 播客，在 `Pixel_10_Pro_Fold` 模拟器上做：

| # | 项目 | 怎么确认 |
|---|---|---|
| 1 | 切后台、息屏持续播放 | `adb shell dumpsys media_session` 里一直是 `PLAYING`，位置往前走 |
| 2 | 通知栏、锁屏、耳机按键可控 | 点通知栏的暂停；`adb shell input keyevent KEYCODE_MEDIA_PLAY_PAUSE` |
| 3 | 折叠 / 展开 / 旋转不中断 | 播放中各做一遍，位置连续、倍速不变 |
| 4 | 杀进程后恢复 | 停在约 10 秒以内的位置，不自动播放，倍速还在 |
| 5 | "继续收听"是真实进度 | 剩余分钟随播放减少，播完后消失 |
| 6 | 播完记为已播放 | 节目详情"未播放"筛选里不再有它 |
| 7 | 定时到点停 | 设 15 分钟后息屏等待 |
| 8 | 四个 Gradle 检查通过，更新排期 §7 进度表 | — |

这些试写时都通过了，详细结果和截图在步骤文档 Step 6.2、Step 7。返回键、点击穿透等已知问题在[周五](week-05-playback-friday.md)修复，修完再回归一遍。

模拟器只有 Compact 和 Expanded 两种宽度。看 Medium 用 `adb shell wm size 1700x2152`，**看完要执行 `adb shell wm size reset`**。

如果 M3 没有稳定，按排期第 6 周先补播放，占用周五的缓冲。

---

## 8. 实施顺序（对应 3 个提交）

| # | 做什么 | 提交 | 做完能验证什么 |
|---|---|---|---|
| 1 | 倍速、定时的模型、UseCase、仓库（Step 1、2） | `feat(playback):倍速与定时关闭` | `assembleDebug` 通过 |
| 2 | 按钮、页签卡片、三种排版、外壳接线（Step 3、4） | `feat(player):倍速、定时按钮与大屏播放器排版` | 三种宽度对照设计稿 |
| 3 | 测试（Step 5） | `test(player):倍速、定时与大屏排版测试` | 单测 147、设备测试 114 |

时间不够时，按计划 §3.5 的顺序推迟："本集结束"定时 → 页签卡片 → 倍速记忆。不砍测试，也不砍三种断点。

---

## 9. 风险与已知问题

| 项 | 处理 |
|---|---|
| 听完的单集被改回"没听完"（试写时出现过一次，来源没查到） | [周五](week-05-playback-friday.md) Step 3 在写库前加保护并补单测 |
| 外屏横放时宽 970dp、高只有 443dp，会走 Expanded，控制按钮要滚动才看得到 | 断点只看宽度，属于阶段 13 的范围 |
| RSS 写的时长和实际音频不同（插了广告） | 列表显示 RSS 的，播放器显示实际的；"听完"按实际时长算，不受影响 |
| 进程被杀后定时失效 | 播放也一起停了，不会一直响下去 |

---

## 10. 试写截图（12/17）

![Compact：倍速 1.2x、定时开着](../assets/week-05-playback-thursday-compact.png)

![Medium 浅色](../assets/week-05-playback-thursday-medium.png)

![Medium 深色](../assets/week-05-playback-thursday-medium-dark.png)

![Expanded："队列"页签的空状态](../assets/week-05-playback-thursday-expanded.png)

---

## 11. 下一步

**周五**：修复前四天留下的五个问题，再回归一遍 M3。见 [week-05-playback-friday-overview.md](week-05-playback-friday-overview.md)。

**第 6 周**：单集详情（点单集行不再直接播放）、章节、播放队列。播放器这边要接的是：上一集 / 下一集改按队列，"章节"和"队列"页签填内容。见 [development-schedule.md](../development-schedule.md) 第 6 周。
