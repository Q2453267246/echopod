# 第 5 周周三 · 开发思路：全屏播放器

> 本文只讲**思路**：要做成什么样、为什么这样拆、关键处怎么写（伪代码）。逐行代码、完整文件和测试代码见步骤文档 [week-05-playback-wednesday.md](week-05-playback-wednesday.md)。
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 5 周周三 · 整体计划 [week-05-plan.md](week-05-plan.md) §1.3 决定 5、6 · 前置：周二（进度记忆，见 [开发思路](week-05-playback-tuesday-overview.md)）
>
> ⚠️ 步骤文档的覆盖层有**两个已复现的问题**（返回键、点击穿透），原因见 [5.2](#52-返回键谁后注册谁优先) 和 [5.3](#53-挡住下面的页面)。修复代码和测试在 [周五](week-05-playback-friday.md) Step 1；也可以今天直接按改好的写。

---

## 1. 一句话目标

点迷你播放器，全屏播放器从底部滑上来盖住整个 App：能**拖动进度、快退快进、换前后一集、下拉跟手收起**；收起后下面的页面原样不动；旋转、折叠 / 展开时它还开着，播放不中断。

---

## 2. 设计稿

[08-全屏播放器.png](../../EchoPod-设计稿/PNG/01-手机/08-全屏播放器.png)，尺寸以 `Player.dc.html` 为准。

![08-全屏播放器](../../EchoPod-设计稿/PNG/01-手机/08-全屏播放器.png)

### 拆解设计稿

```text
┌──────────────────────────────┐
│  ⌄       正在播放         ⋮  │  ⋮ 不画
│          夜航电台             │  设计稿是"来自 播放队列"
│     ┌──────────────────┐     │
│     │   封面 ≤ 288dp    │     │
│     └──────────────────┘     │
│  在深夜写代码的人……        ♡  │  ♡ 不画
│  夜航电台 · 第 87 期           │
│  ━━━━━━━━━━●──────────       │  轨道 4dp，圆点 16dp
│  38:12              -22:53   │  等宽数字
│   ⏮   ↺15   (⏸)   ↻30   ⏭   │  48 / 56 / 76 / 56 / 48dp
│  1.2x  ☾   ⤓   ≡   ▤          │  前两个周四做，后三个不画
│  [ 接下来  慢下来……      › ]  │  不画
└──────────────────────────────┘
```

和设计稿有意不同的地方：

| 设计稿 | 今天 | 原因 |
|---|---|---|
| 深蓝渐变背景、白色播放键 | `container` 背景、`inkButton` 播放键 | 深蓝是从封面取的色，取色在阶段 15 |
| "来自 播放队列" | 节目名 | 队列第 6 周才有 |
| 收藏、下载、队列、简介、更多、"接下来" | 不画 | 不放点了没反应的按钮（计划 §1.3 决定 6） |

---

## 3. 起点：现在的代码长什么样

| 位置 | 现状 | 今天之后 |
|---|---|---|
| `EchoPodApp` | 最外层是 `EchoPodAppShell`，迷你播放器 `onClick` 是 `TODO(全屏播放器)` | 外面包一层 `Box`，外壳上面叠播放器 |
| `Media3PlaybackRepository.seekTo` | 私有，只给快退 / 快进用 | 变成接口方法 |
| `MainShellUiState` | 导入弹窗、`nowPlaying`、权限问过没有 | 加 `isPlayerExpanded`、`playingContext` |
| 上一集 / 下一集 | 不存在 | 新建 `ObservePlayingContextUseCase` |

---

## 4. 整体结构

```text
EchoPodApp
└── Box
    ├── EchoPodAppShell（导航栏 + NavHost + 迷你播放器）
    │        点迷你播放器 → PlayerOpened → SavedStateHandle["player_expanded"] = true
    └── FullPlayerOverlay（最上层）
             AnimatedVisibility（300ms 从底部滑入）
             └── FullPlayer（无状态）── PlayerEvent ──▶ MainShellEvent ──▶ MainShellViewModel
```

`FullPlayer` 没有自己的 ViewModel。它和迷你播放器显示的是同一份播放状态，再建一个 ViewModel 只会多一份要同步的状态。

---

## 5. 核心思路

### 5.1 为什么是覆盖层，不是导航目的地

| | NavHost 目的地 | 外壳级覆盖层（采用） |
|---|---|---|
| 下面的页面 | 会离开，回来时要恢复 | 一直在原地，滚动位置天然不变 |
| 导航栏 | 要单独隐藏 | 直接盖住 |
| 从哪里打开 | 每个 Tab 都要能导航过去 | 只有一个开关 |

开关放在 `SavedStateHandle`，旋转、折叠不丢。显示条件是 `isPlayerExpanded && nowPlaying != null`：没有内容时，即使开关是 true 也不显示。

收起动画期间如果播放器已经空了，继续画最后一次的内容，和迷你播放器的做法一样。

### 5.2 返回键：谁后注册，谁优先

系统把返回键交给**最后注册的、可用的**那个 `BackHandler`。步骤文档写的是：

```kotlin
BackHandler(enabled = shown) { onEvent(PlayerEvent.Close) }   // 应用启动时就注册了，只是 enabled = false
```

订阅页 Compact 也有自己的 `BackHandler`（收起单栏详情，`SubscriptionsCompact.kt`），它在用户切到订阅 Tab 时才注册，比播放器**更晚**。于是在"订阅页 → 打开一个节目 → 打开播放器 → 返回"时，会先关掉下面的节目详情，播放器还开着。

改法是显示时才放进组合，这样打开播放器的那一刻才注册，总是最后一个：

```kotlin
if (shown) BackHandler { onEvent(PlayerEvent.Close) }
```

这个问题已经在模拟器上用测试复现。步骤文档的测试只覆盖了从首页打开的情况，从订阅页详情打开的测试在 [周五](week-05-playback-friday.md) Step 1.3。

### 5.3 挡住下面的页面

Compose 里，上层如果在某个位置没有处理触摸的节点，触摸会交给**下面的兄弟节点**。画了背景色并不能挡住点击。

- 今天的排版整页可滚动，滚动区域会挡住触摸，只有系统栏等边缘可能漏过去。
- 周四的 Expanded 排版在两栏之间和四周有空隙，点那里会点到下面的首页（已在模拟器上用测试复现）。

所以在 `FullPlayer` 最外层加一个空的触摸处理，Material 3 的 `Surface` 也是这样做的：

```kotlin
Modifier.fillMaxSize().background(colors.container).pointerInput(Unit) {}
```

位置要在 `windowInsetsPadding` **之前**，这样系统栏区域也挡得住。

读屏是另一个问题：覆盖层打开时，TalkBack 仍可能读到下面页面的内容。今天手动确认一次，要处理的话放到第 9 周的无障碍检查。

### 5.4 进度条：拖动时不跟播放器抢

播放中位置每秒更新一次。如果进度条直接显示它，手指拖到一半会被拉回去。所以拖动期间显示手指的位置，松手才跳转：

```kotlin
// 伪代码
var dragging by remember { mutableStateOf<Float?>(null) }
shown = dragging ?: positionMs
Slider(shown,
    onValueChange = { dragging = it },                               // 只改显示
    onValueChangeFinished = { onSeekTo(dragging); dragging = null })  // 松手才跳
```

- 时长未知时不能拖。
- 设计稿的轨道比 M3 默认细，要自定义 `thumb` 和 `track`（实验 API）。
- 圆点看上去 16dp，但 thumb 本身要做成 **48dp 高**：`Slider` 按 thumb 的尺寸算触控区，在外面加 `height(48.dp)` 不起作用。

### 5.5 上一集 / 下一集：先按发布时间

第 6 周才有队列。在那之前按同一节目的发布时间：**上一集 = 早一期，下一集 = 晚一期**，到头时按钮变灰。换集走周一的 `PlayEpisodeUseCase`，听过一半的会接着听。

```kotlin
// 伪代码：ObservePlayingContextUseCase
nowPlaying.map { 节目 ID, 单集 ID }.distinctUntilChanged()   // 只在换集时重查，不是每秒
    .flatMapLatest { observeEpisodes(节目 ID) → 按时间排序 → 找前后一期 }
    .map { 去掉进度 }.distinctUntilChanged()                // 每 10 秒写一次进度时不重新发射
```

两次去重各挡一种多余的更新。第 6 周改按队列时，只改这个 UseCase，界面不动。

### 5.6 下拉时，内容和播放器谁先动

外壳用 `PlayerDismissGesture` 接住 `FullPlayer` 的竖向滚动余量。下拉时内容先滚回顶部，剩下的距离才移动整页。反向上推时先让整页复位，然后再滚内容。横向拖动进度条照常跳转。

整页已经下移后，松手看两个条件。快速下甩（≥ 1000dp/s）直接收起，快速上推（≥ 1000dp/s）取消收起。速度较慢时，下拉达到播放器高度的 25% 就收起，否则用 300ms 回弹。

下拉位移只保留在界面里。决定收起后发 `PlayerEvent.Close`，沿用按钮的关闭路径。退出动画从手指松开的位置继续走完剩下的距离，用时 300ms。完整代码、位移公式和算例见[步骤文档 §3.3–3.4](week-05-playback-wednesday.md#34-下拉跟手收起)。

---

## 6. 测试思路

| 测试 | 类型 | 验证 |
|---|---|---|
| `ObservePlayingContextUseCase`（2 个） | JVM | 前后一期正确，两端为 null；位置变化、写进度都不会重新发射 |
| `MainShellViewModelTest`（+1） | JVM | 打开状态在重建后还在；能换到前后一集 |
| `FullPlayerTest`（4 个） | 设备 | 标题、来源、时间；按钮可用性与事件；控件触控区 ≥ 48dp、进度拖动松手才跳转 |
| `EchoPodAppTest`（+3） | 设备 | 点迷你播放器打开，系统返回收起，仍在首页。验证跟手、短拉回弹、长拉收起和快速下甩 |

迷你播放器和"继续收听"卡片的标题相同，按文字会找到两个节点，要用点击标签"打开播放器"定位。

按原周二基线推算，单测 137 → **140**，设备测试 107 → **114**。

---

## 7. 手动验证（浅色、深色各一遍）

1. 三种断点下点迷你播放器都能打开，盖住导航栏。今天 Medium、Expanded 也是手机排版，周四再换。
2. 拖动进度停住不松手：时间跟着手指，不会跳回；松手后从这里播放。
3. 连点下一集到最新一期：按钮变灰。
4. 返回键：在首页打开播放器，先收起播放器，再按才退出。从订阅页的节目详情打开时不对，[周五](week-05-playback-friday.md)修。
5. 点封面、标题等空白处：下面的页面没有反应。
6. 旋转、折叠 / 展开：播放器还开着，声音不断。
7. 下拉封面后停住，确认整页跟手。短拉回弹，长拉或快速下甩收起，快速上推取消。横屏下确认内容先滚回顶部。

---

## 8. 实施顺序（对应 3 个提交）

| # | 做什么 | 提交 | 做完能验证什么 |
|---|---|---|---|
| 1 | `seekTo`、`PlayingContext`（Step 1） | `feat(playback):拖动进度与前后一期` | `assembleDebug` 通过 |
| 2 | 播放器界面、覆盖层（Step 2、3） | `feat(player):全屏播放器` | 第 7 节的手动检查 |
| 3 | 测试（Step 4） | `test(player):全屏播放器测试` | 新增 3 个单测、7 个设备测试通过 |

---

## 9. 风险

| 风险 | 应对 |
|---|---|
| 自定义 `Slider` 用的是实验 API，升级后可能改签名 | 只有 `PlayerSeekBar` 一处用到 |
| 横屏手机、分屏时高度不够 | 整页可滚动，下面的按钮滚下去就能点到 |
| 用户以为"下一集"是队列里的下一个 | 第 6 周改按队列 |

---

## 10. 下一步（周四）

倍速、定时关闭，Medium / Expanded 的播放器排版，以及 M3 验收。见 [week-05-playback-thursday-overview.md](week-05-playback-thursday-overview.md)。
