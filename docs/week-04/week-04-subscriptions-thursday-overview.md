# 第 4 周周四 · 开发思路：订阅页 Expanded 双栏

> 本文只讲**思路**：要做成什么样、为什么这样拆、关键处怎么写（伪代码）。逐行代码、完整文件和测试代码见步骤文档 [week-04-subscriptions-thursday.md](week-04-subscriptions-thursday.md)。
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 4 周周四 · 整体计划 [week-04-plan.md](week-04-plan.md) §1.3 决定 8、9 · 前置：周三（订阅页 Compact / Medium，已提交）

---

## 1. 一句话目标

订阅页在 Expanded（≥ 840dp，展开的折叠屏横向）下变成**左列表、右详情**两栏，迷你播放器停靠在右栏底部；在 Compact、Medium、Expanded 之间折叠 / 展开时，**选中的节目和筛选条件都不丢**。

---

## 2. 设计稿

### 2.1 Expanded 浅色

[03-展开-横向订阅双栏（Expanded）.png](../../EchoPod-设计稿/PNG/02-折叠屏/03-展开-横向订阅双栏（Expanded）.png)（[05-订阅-横向.png](../../EchoPod-设计稿/PNG/02-折叠屏/05-订阅-横向.png) 与它是同一张图）

![03-展开-横向订阅双栏（Expanded）](../../EchoPod-设计稿/PNG/02-折叠屏/03-展开-横向订阅双栏（Expanded）.png)

### 2.2 Expanded 深色

[27-订阅-深色-横向.png](../../EchoPod-设计稿/PNG/02-折叠屏/27-订阅-深色-横向.png)

![27-订阅-深色-横向](../../EchoPod-设计稿/PNG/02-折叠屏/27-订阅-深色-横向.png)

间距以 HTML 源文件 `FoldListDetail.dc.html`、`FoldListDetailDark.dc.html` 为准。

### 2.3 拆解设计稿

```text
┌──────┬──────────────────────────┬─────────────────────────────────────────┐
│ Rail │ 左栏 300dp（background）  │ 右栏 剩余宽度（card 底 + 左侧 1dp 分隔线）  │
│ 88dp │                          │                                         │
│  ＋  │ 订阅              ⇅      │ [封面] 代码与咖啡                          │
│      │ 12 个节目 · 7 集未听      │        阿哲 & 小林 · 科技 · 142 集          │
│ 首页 │ (全部)(有更新 4)(科技)    │ (▶ 播放最新)(已订阅)            🔍  ⋮     │
│ 发现 │ ┌──────────────────────┐ │ (全部)(未播放)(已下载)(已收藏)              │
│▶订阅 │ │▌码 代码与咖啡  ← 选中  │ │ ● 2 小时前 · 48 分钟                       │
│ 我的 │ │   3 集未听 · 2 小时前  │ │ #142 Compose 重组优化……            ( ▶ )   │
│      │ └──────────────────────┘ │ ───────────────────────────────────     │
│      │   夜 夜航电台             │ ……单集列表……                              │
│      │      1 集未听 · 昨天      │                                         │
│      │   ……                     │ ┌─────────────────────────────────────┐ │
│      │   微 微观宇宙  11月20日    │ │ 迷你播放器（Pane 样式，无快退 / 快进）  │ │
│      │                          │ └─────────────────────────────────────┘ │
└──────┴──────────────────────────┴─────────────────────────────────────────┘
```

| 区域 | 内容 | 实现来源 |
|---|---|---|
| 左栏页头 | "订阅" + "N 个节目 · M 集未听" + 排序 | **复用**周三的 `SubscriptionsHeader`、`SubscriptionFilterRow` |
| 左栏列表行 | 封面 48 + 标题 + "3 集未听 · 2 小时前"，选中时 `brandContainer` 底 | **新建** `PodcastListItem`（designsystem） |
| 右栏 | 节目详情（头部、按钮、筛选、单集列表） | **复用**周二的 `PodcastDetailPane` |
| 右栏外壳 | `card` 底、左侧分隔线、底部迷你播放器 | **挪用**首页的 `DetailPaneSurface` |

和设计稿有意不同的地方（沿用前几天的决定，不是今天新增）：

- 左栏页头多一个刷新按钮：三种形态共用一个页头。
- 右栏没有搜索和"更多"，只有分享：周二已定，本周不做。
- 右栏筛选只有"全部 / 未播放"：已下载、已收藏依赖的功能还没做，计划 §1.3 决定 10。

---

## 3. 起点：现在的代码长什么样

| 位置 | 现状 | 今天要改成 |
|---|---|---|
| `SubscriptionsScreen` | `if (layout == BottomBar) Compact else Medium`，Expanded 暂时也走 Medium 布局 | `when (layout)` 三个分支，Expanded 走新的 `SubscriptionsExpanded` |
| `SubscriptionsUiState` | 已有 `selectedPodcastId`（用户点选的）和 `paneSelectedPodcastId`（没点选时默认是列表第一个） | **不用改**，Expanded 直接读 |
| `PodcastDetailViewModel` | `init` 里一创建就标记"已查看" | 去掉 `init`，改成宿主调用 `markViewed()` |
| `DetailPaneSurface` | `HomeTwoPane.kt` 里的私有函数 | 挪到 `feature/common`，首页、订阅页共用 |
| 依赖 | 只有 `adaptive` 1.1.0（`currentWindowAdaptiveInfo`） | 加 `adaptive-layout`、`adaptive-navigation`，同为 1.1.0 |
| `EchoPodAppTest` | `expanded_miniPlayerOnlyInHomePane` 断言订阅页**没有**迷你播放器 | 订阅页有了右栏，迷你播放器停在右栏底部，测试改写 |

---

## 4. 核心思路

### 4.1 选中状态只有一个来源：ViewModel

三种形态展示的东西不一样，但"选了哪个节目、筛了哪个分类、怎么排序"是同一份数据，周三已经放进 `SubscriptionsViewModel` 的 `SavedStateHandle`：

```text
             SubscriptionsViewModel (SavedStateHandle)
             selectedPodcastId · filter · sort
                          │
                          ▼  uiState
     ┌────────────────────┼─────────────────────┐
     ▼                    ▼                     ▼
  Compact              Medium                Expanded（今天）
  网格；有选中时        横排封面 + 卡片详情      左列表 + 右详情
  整页显示单栏详情      卡片显示 paneSelected  右栏显示 paneSelected
```

`ListDetailPaneScaffold` 自带一个 navigator，它也能记"当前显示哪一栏、选了什么"。**今天不用它记选中**，只拿它生成布局值，不调用 `navigateTo`：

- 两栏同时显示时，"当前栏"这个概念没有意义；
- 折叠到 Compact 后，Compact 读的是 ViewModel。如果 navigator 也记一份，两份状态要同步，容易出错。

```kotlin
// 伪代码
val directive = calculatePaneScaffoldDirective(windowInfo)
    .copy(maxHorizontalPartitions = 2, horizontalPartitionSpacerSize = 0.dp)
val navigator = rememberListDetailPaneScaffoldNavigator<Nothing>(directive)   // 只用来出 scaffoldValue

ListDetailPaneScaffold(directive, navigator.scaffoldValue,
    listPane   = { AnimatedPane(preferredWidth = 300.dp) { 页头; 筛选; LazyColumn { PodcastListItem(...) } } },
    detailPane = { AnimatedPane { DetailPaneSurface(miniPlayer) {
                       Crossfade(state.paneSelectedPodcastId, 300ms) { id -> podcastPane(id, …) }
                   } } },
)
```

### 4.2 显示几栏由外壳决定，scaffold 不自己算

`SubscriptionsExpanded` 只会在外壳判定为 `NavigationLayout.ExpandedRail` 时调用，所以指令里写死 `maxHorizontalPartitions = 2`：

- 和首页、Rail 用同一个断点判断，不会出现"外壳说 Expanded、scaffold 自己算出一栏"的不一致（UI 测试里窗口大小和传入的 `layout` 可能对不上，就会出这个问题）；
- 栏间距设为 0：设计稿两栏紧挨，中间那条线是右栏自己画的 1dp 分隔线；
- 指令里的 `excludedBounds` 保留，书本模式下 scaffold 会自动避开铰链。

### 4.3 "已查看"改由宿主触发（顺带修周三的问题）

**问题**：Medium / Expanded 默认在右边显示列表第一个节目。周三截图时发现，只是切到订阅 Tab，就把这个节目的更新圆点和未听数清掉了，因为 `PodcastDetailViewModel` 一创建就标记"已查看"。默认排序下，第一个正好是最新更新的那个。

**思路**：ViewModel 不知道自己是被用户"点开"的还是"默认显示"的，只有宿主知道。所以把标记动作交给宿主：

```kotlin
// PodcastDetailViewModel：去掉 init 里的标记，换成一个可重复调用的方法
fun markViewed() {
    if (已经标记过 || 正在标记) return          // 进程重建后也不会再标记一次
    markViewedJob = launch { 保存新单集 id = markPodcastViewed(podcastId) }
}

// 宿主
PodcastDetailRoute  → LaunchedEffect(vm) { vm.markViewed() }      // 整页详情：一定是点进来的
PodcastDetailPane(markViewed: Boolean = true)                     // 首页右栏用默认值 true
订阅页 Medium / Expanded → markViewed = (id == state.selectedPodcastId)  // 只有点选过的才标记
```

`markViewed` 从 false 变成 true（用户点了默认显示的那个）时，`LaunchedEffect(vm, markViewed)` 重新执行并补上标记。ViewModel 实例不变，界面不闪。

代价：默认显示的节目，右栏单集上**没有**"新"圆点，用户点一下才出现。左栏同一行已经有圆点和"N 集未听"，可以接受。

### 4.4 能复用的都复用，只新建一个组件

| 东西 | 处理 | 理由 |
|---|---|---|
| `PodcastListItem` | **新建**，放 `core/designsystem/component` | 纯外观组件，参数只有字符串和布尔值，不认识 `SubscriptionItem`。没沿用 week-01 附录 A 的搜索结果行：那个有订阅按钮和关键词高亮，没有选中态，对不上 |
| `DetailPaneSurface` | 从首页**挪到** `feature/common` | 两处右栏外观完全一样。"迷你播放器停在右栏底部"是页面布局规则，不是设计系统组件，所以放 `feature/common`，不进 `core/designsystem` |
| `PodcastDetailPane` | 直接用，插槽多两个参数 | `podcastPane(id, markViewed, bottomPadding, modifier)` |
| `SubscriptionsHeader` / `SubscriptionFilterRow` | 直接用 | 周三已经抽成 `internal` |

`PodcastListItem` 的要点：

```kotlin
// 伪代码
Row(Modifier
        .clip(16.dp圆角)
        .background(animateColor(if (selected) brandContainer else brandContainer.copy(alpha = 0f), 200ms))
        .selectable(selected, role = Role.Tab, onClick)        // 读屏读"已选择"，测试用 assertIsSelected
        .semantics { if (hasUpdate) stateDescription = "有更新" }
        .padding(8.dp)) {                                      // 48 + 8×2 = 64，满足 48dp 触控区
    PodcastCover(48.dp, hasUpdate, dimmed = refreshFailed)
    Column { 标题 14 SemiBold; 副标题 12（失败时 warning 色，选中时 onBrandContainer）}
}
```

未选中的底色用"同色相、透明度 0"，不用 `Color.Transparent`：两种颜色之间插值时，不会先过渡到灰色。

### 4.5 迷你播放器停靠右栏底部

首页 Expanded 已经是这么做的：外壳在 Expanded 下不悬浮迷你播放器，而是通过 `paneMiniPlayer` 插槽交给页面，放进右栏底部。订阅页照抄：

```text
EchoPodNavHost
  composable<SubscriptionsRoute> {
      bottomExtraPadding = if (Expanded && 正在播放) MiniPlayerStyle.Pane.reservedHeight else 原值
      SubscriptionsRoute(…, paneMiniPlayer = paneMiniPlayer)
  }
SubscriptionsExpanded
  右栏内容底部留白 = PaneMiniPlayerMargin(12) + bottomExtraPadding    // 最后一集不被挡住
```

`EchoPodApp` 不用改，周二已经把 `paneMiniPlayer` 传给 NavHost 了。

### 4.6 折叠 / 展开的连续性

| 变化 | 应该看到的 | 靠什么保证 |
|---|---|---|
| Expanded 选中节目 + 筛选分类 → 折叠到 Compact | 直接显示该节目的单栏详情，底部栏隐藏；返回后是同一分类下的网格 | 选中、筛选都在 ViewModel；Compact 有选中就显示详情（周三已做） |
| Compact 选中 → 展开到 Medium / Expanded | 同一个节目高亮，右栏 / 卡片是它 | 同上 |
| Expanded 下切深色模式（Activity 重建） | 选中、筛选、排序都在 | `SavedStateHandle` |
| 在网格里滚动 → 展开 | 左栏不跳回顶部 | 三种形态**各自**一个滚动状态（网格、横排、竖排），都在分支之前创建 |

三种形态之间**不换算**滚动位置：网格一行 3 个、列表一行 1 个，换算要同步"第一个可见项"，收益小。同一种形态来回切换时位置还在，AGENTS.md §4 的要求已经满足。

---

## 5. 实施顺序（对应 6 个提交）

| # | 做什么 | 提交 | 做完能验证什么 |
|---|---|---|---|
| 1 | 4.3：`markViewed()` 交给宿主 | `fix(podcast):默认显示的节目不标记已查看` | 单测 120；首页进详情后圆点照样消失 |
| 2 | 加 `adaptive-layout`、`adaptive-navigation` 1.1.0 | `build:引入 material3 adaptive 布局库` | 编译通过 |
| 3 | `PodcastListItem` + 浅 / 深色预览 | `feat(designsystem):PodcastListItem` | 预览和设计稿左栏一致 |
| 4 | `DetailPaneSurface` 挪到 common | `refactor(home):右栏外壳挪到 common` | 首页 Expanded 外观不变 |
| 5 | `SubscriptionsExpanded` + 接入（Screen 三分支、Route、NavHost） | `feat(subscriptions):订阅页 Expanded 双栏` | 模拟器上走一遍 4.6 |
| 6 | 测试 | `test(subscriptions):三断点与折叠连续性测试` | 设备测试 98 |

提交 5 改了 `podcastPane` 插槽签名，`SubscriptionsScreenTest` 会编译不过，`expanded_miniPlayerOnlyInHomePane` 也会失败。想让每个提交都是绿的，就把这两处测试修改并进提交 5。

**为什么先 1 后 5**：先修"已查看"，再做 Expanded。否则一做出双栏，切到订阅 Tab 就会清掉第一个节目的圆点，没法判断双栏本身对不对。

---

## 6. 测试思路

| 测试 | 类型 | 验证 |
|---|---|---|
| `PodcastDetailViewModelTest.notMarkedViewed_untilHostAsks` | JVM | 创建不标记；调用 `markViewed()` 才标记；调两次只标记一次 |
| `PodcastListItemTest` | 设备 | 选中语义、"有更新"朗读、高度 ≥ 48dp、点击回调 |
| `SubscriptionsAdaptiveTest`（5 个） | 设备 | 用真实 ViewModel + 样本仓库，**直接切 `layout` 参数**模拟折叠 / 展开（和 `HomeAdaptiveTest` 同一个做法） |
| `EchoPodAppTest` 改写 1 个 | 设备 | 首页、订阅页右栏都有 Pane 迷你播放器，"我的"没有 |

`SubscriptionsAdaptiveTest` 里的详情插槽换成一行文字 `pane:<id>:viewed` / `pane:<id>:preview`，同时验证了 4.3 的"默认显示不标记"：

```kotlin
// 伪代码
podcastPane = { id, markViewed, _, m -> Text("pane:$id:${if (markViewed) "viewed" else "preview"}", m) }

expanded 默认      → 第一个高亮，显示 "pane:coffee-code:preview"
点"夜航电台"       → 显示 "pane:night-radio:viewed"
Expanded 选中 + 筛选 → layout = BottomBar → 显示整页详情 → 返回 → 网格仍是该分类
```

完成标准：单测 120、设备测试 98、lint 0 错误；模拟器上 4.6 的几种变化逐一通过，浅 / 深色和设计稿 03 / 27 对照一致。

---

## 7. 风险

| 风险 | 应对 |
|---|---|
| 书本模式没在真机验证：左栏固定 300dp，分隔线不一定落在铰链上 | 指令里 `excludedBounds` 会避开铰链；如果没对齐，改成和首页一样按 `bookHinge` 算左栏宽度 |
| `ListDetailPaneScaffold` 在 1.1.0 是实验 API（`@OptIn`），以后升级可能改签名 | 只有 `SubscriptionsExpanded.kt` 一个文件用到；升级时和 Compose BOM 一起升，单独提交 |
| 为什么不用 1.2 / 1.3 | 1.3.0 要求 compileSdk 37；1.2.0 会把 Compose UI 顶到 1.9，和 BOM 2025.05.01 不一致（周三 §8.3） |
| 订阅页每看一个节目就多一个 `PodcastDetailViewModel` | 同周三风险表，数量有限，暂不处理 |

---

## 8. 试写截图（12/10 在临时分支上按步骤文档跑出来的效果）

![Expanded 浅色：默认显示的节目保留了圆点和"1 集未听"](../assets/week-04-subscriptions-thursday-expanded.png)

![Expanded 深色](../assets/week-04-subscriptions-thursday-expanded-dark.png)

![从 Expanded 折叠到 Compact：直接显示选中节目的单栏详情](../assets/week-04-subscriptions-thursday-folded.png)
