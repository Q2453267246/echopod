# EchoPod 编码步骤：第 4 周周二 · 节目详情 —— `PodcastRoute`、辅助注入的 `PodcastDetailViewModel` 与首页接入

> 架构：Clean Architecture + MVVM ｜ 新页面：节目详情（单独页面 + 栏内嵌入两种外观）
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 4 周周二 · 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 5 第 1 项（节目详情）· 整体计划 [week-04-plan.md](week-04-plan.md)
>
> 前置文档：[week-04-refresh-monday.md](week-04-refresh-monday.md)（`lastViewedAt`、未听数、`PodcastDao` 的统计子查询）
>
> **验证情况**：2026-12-10 在临时 worktree 里接着周一的代码按本文完整试写了一遍，你的工作区没有改动。
> - `assembleDebug` 通过；`lintDebug` 0 个错误。
> - `testDebugUnitTest` 共 **111** 个通过（周一 100 + 本文 11）。
> - `connectedDebugAndroidTest` 在 `Pixel_10_Pro_Fold` 模拟器上 **86** 个通过（周一 77 + 本文 9）。
> - 模拟器上三种宽度都走了一遍（截图见 Step 9）。
> - 试写时 lint 报了 2 个错误：第一版用 `NavController.currentBackStack` 遍历返回栈，它是受限 API（`RestrictedApi`）。改成只看 `previousBackStackEntry`，见 Step 6.2。

---

## 0. 现状与目标

**已完成（周一）：** 数据库里有 `lastViewedAt`、`lastRefreshFailed`；`Podcast.unplayedCount` 由子查询算出；刷新发现新单集时置 `hasNewEpisodes`。首页的"我的订阅"点了没反应（`HomeRoute` 里是空操作），Expanded 右栏只有"最新更新"。

**本日要做：**

1. domain：`EpisodeFilter`；四个 UseCase：观察节目、观察单集、标记已查看、取消订阅（Step 1）。
2. data：DAO 三个查询、仓库实现和假仓库（Step 2）。
3. 节目详情的状态、映射、ViewModel（辅助注入 `podcastId`）（Step 3、4）。
4. 无状态的 `PodcastDetailContent`（单独页面 / 栏内两种外观），以及两个宿主 `PodcastDetailRoute`、`PodcastDetailPane`（Step 5）。
5. 导航：`PodcastRoute(podcastId)`、300ms 推入动画、二级页隐藏底部栏（Step 6）。
6. 首页接入：Compact / Medium 进入详情页，Expanded 右栏换成详情；订阅网格显示真实封面（Step 7）。
7. 测试：JVM 11 个、设备 9 个（Step 8）。

**不做：** 节目详情右上角"更多"、节目内搜索、排序（设计稿有，计划 §3.5 放在取舍清单最后）；"已下载"Chip（第 8 周有下载后再加）；播放按钮和单集点击（第 5–6 周）；订阅页（周三、周四）。

**完成标准：**

1. 单测 111 个、设备测试 86 个通过，lint 0 个错误。
2. 首页三种断点都能进入节目详情并返回；进入后该节目在首页的更新圆点消失，详情里新单集的圆点仍在。
3. 真实封面在首页和详情页都能显示，断网时回退到首字占位。

### 设计决定

| # | 决定 | 原因 |
|---|---|---|
| 1 | **`MarkPodcastViewedUseCase` 返回"新单集 id"**，ViewModel 存进 `SavedStateHandle`，这次浏览期间照常显示圆点 | 打开详情就要把 `lastViewedAt` 记为现在（首页圆点立刻消失），但标记之后数据库就分不出哪几集是新的了。新单集 = 未听完的单集里按发布时间最新的 `unplayedCount` 集，正好等于"上次查看之后发布、没听完"，不用把 `lastViewedAt` 放进 domain |
| 2 | 新单集 id 在 `SavedStateHandle` 里不为 null，就说明标记过了，**进程重建后不再标记** | 重建时再标记一次，算出来的新单集是空的，圆点会丢 |
| 3 | `ObserveEpisodesUseCase` **不带筛选参数**，返回节目的全部单集；"全部 / 未播放"在映射里用 `EpisodeFilter.matches` 过滤 | 更新频率（最近 10 期的间隔）和"播放最新一集"都不能受筛选影响；筛选规则仍写在 domain 的 `EpisodeFilter` 里。计划里写的是 `(podcastId, filter)`，试写时发现两处都要全量数据才改 |
| 4 | `observePodcast` 只返回**已订阅**的节目，取消订阅后发射 null | 从旧链接进入已取消订阅的节目时显示"找不到这个节目"（计划 §2 周二）；单集查询不看订阅状态，重新订阅前数据都在 |
| 5 | 取消订阅：**写库完成后**才把 `isClosed` 置为 true，宿主看到后关闭页面；关闭期间继续显示最后一次的节目 | 先关页面再写库的话，页面出栈时 ViewModel 被清除，`viewModelScope` 里的写操作会被取消。写完后节目查询发射 null，不保留旧值就会在退出动画里闪一下"找不到" |
| 6 | 一个无状态的 `PodcastDetailContent`，两种外观 `PodcastDetailStyle.Page` / `Pane`；两个宿主：`PodcastDetailRoute`（NavHost 目的地）、`PodcastDetailPane`（嵌在栏里） | 计划决定 6：四个入口共用。Page 对应 PodcastDetail.dc.html（116 封面、顶栏、两行简介）；Pane 对应 FoldListDetail.dc.html 的详情栏（88 封面横排、一行简介、"播放最新一集"在前） |
| 7 | 页面函数叫 `PodcastDetailRoute`，不叫计划里的 `PodcastRoute` | `PodcastRoute` 是 navigation 包里的路由类。首页的 `HomeRoute` 也重名，但它是 `object`；`PodcastRoute` 是有构造函数的 `data class`，NavHost 里同时用到构造路由和调用页面，同名很容易看错 |
| 8 | ViewModel 获取方式写成可替换的函数参数 `podcastDetailViewModel: @Composable (String) -> PodcastDetailViewModel`，默认值 `defaultPodcastDetailViewModel` 用 `hiltViewModel<VM, Factory>(key = "podcast:$id") { it.create(id) }` | 和 `homeViewModel` 一样，UI 测试不启动 Hilt；`key` 让首页 Expanded 右栏里不同节目各有一个实例 |
| 9 | 首页 Expanded 的选中节目存在 `HomeViewModel` 的 `SavedStateHandle` 里；Compact / Medium 点击走 NavHost | 计划决定 9。折叠后 Compact 不读这个值（首页没有"折叠后保持详情"的要求），再展开右栏还是那个节目 |
| 10 | 二级页隐藏 Compact 底部栏：外壳加 `showNavigationBar` 参数；隐藏时内容区**不消费**导航栏 insets，详情页列表末尾自己放一个 `windowInsetsBottomHeight` 占位 | 计划决定 7。消费关系不改的话，详情页底部会被手势条压住；Rail 形态不受影响 |
| 11 | 底部栏的显示 / 隐藏**不做动画** | 详情页本身有 300ms 推入动画，底部栏同时滑出会让首页在退场时也跳一下；直接切换反而更稳。观感不好再改 |
| 12 | 当前 Tab 的判断：当前页是一级页就是它，否则取 `previousBackStackEntry` 那一页 | `currentBackStack` 是受限 API。本周二级页只有一层；第 6 周"节目详情 → 单集详情"出现两层时改成每个 Tab 一个嵌套导航图 |
| 13 | 在二级页上点**当前所属的** Tab（Rail 一直可见）：`popBackStack` 回到这个 Tab 的一级页；点**别的** Tab 照旧走多返回栈 | 试写确认：首页 → 详情 → 订阅 → 首页，回来时仍是详情（保存的返回栈恢复）；这时再点首页回到首页 |
| 14 | 设计稿简介末尾的"展开"放到简介下一行；只有真的被截断才显示 | 接在第二行末尾需要自己量文字，收益小；单独一行时触控区能做到 48dp |
| 15 | 单集行写在 feature/podcast 里（`PodcastEpisodeRow`），不复用 designsystem 的 `EpisodeListItem` | 设计稿的详情单集行没有封面、元信息在标题上面、正在听时播放键是实心的，和通用条目差别太大；周三、周四的订阅页详情也用这一个 |
| 16 | `inProgressFraction`、`remainingMs` 从首页映射挪到 `feature/common/EpisodeProgress.kt` | 首页和节目详情用同一套"正在听 / 剩余 N 分"规则，不跨 feature 互相 import |

---

## 0.1 文件位置一览

```text
app/src/
├── main/
│   ├── java/com/echopod/
│   │   ├── domain/podcast/model/EpisodeFilter.kt                       # 新建（Step 1）
│   │   ├── domain/podcast/repository/PodcastRepository.kt              # 修改（Step 1）
│   │   ├── domain/podcast/repository/EpisodeRepository.kt              # 修改（Step 1）
│   │   ├── domain/podcast/usecase/ObservePodcastUseCase.kt             # 新建（Step 1）
│   │   ├── domain/podcast/usecase/ObserveEpisodesUseCase.kt            # 新建（Step 1）
│   │   ├── domain/podcast/usecase/MarkPodcastViewedUseCase.kt          # 新建（Step 1）
│   │   ├── domain/podcast/usecase/UnsubscribeUseCase.kt                # 新建（Step 1）
│   │   ├── data/podcast/local/PodcastDao.kt                            # 修改（Step 2）
│   │   ├── data/podcast/local/EpisodeDao.kt                            # 修改（Step 2）
│   │   ├── data/podcast/PodcastRepositoryImpl.kt                       # 修改（Step 2）
│   │   ├── data/podcast/FakePodcastRepository.kt                       # 修改（Step 2）
│   │   ├── data/podcast/SampleLibrary.kt                               # 修改（Step 2）
│   │   ├── presentation/feature/common/EpisodeProgress.kt              # 新建（Step 3）
│   │   ├── presentation/feature/home/HomeUiStateMapper.kt              # 修改（Step 3、Step 7）
│   │   ├── presentation/feature/podcast/PodcastDetailUiState.kt        # 新建（Step 3）
│   │   ├── presentation/feature/podcast/PodcastDetailUiStateMapper.kt  # 新建（Step 3）
│   │   ├── presentation/feature/podcast/PodcastDetailViewModel.kt      # 新建（Step 4）
│   │   ├── presentation/feature/podcast/PodcastDetailContent.kt        # 新建（Step 5）
│   │   ├── presentation/feature/podcast/PodcastDetailRoute.kt          # 新建（Step 5）
│   │   ├── presentation/navigation/TopLevelDestination.kt              # 修改（Step 6）
│   │   ├── presentation/navigation/EchoPodAppState.kt                  # 修改（Step 6）
│   │   ├── presentation/navigation/EchoPodNavHost.kt                   # 修改（Step 6）
│   │   ├── presentation/shell/EchoPodAppShell.kt                       # 修改（Step 6）
│   │   ├── presentation/shell/EchoPodApp.kt                            # 修改（Step 6）
│   │   ├── core/designsystem/component/PodcastGridItem.kt              # 修改（Step 7）
│   │   ├── presentation/feature/home/HomeUiState.kt                    # 修改（Step 7）
│   │   ├── presentation/feature/home/HomeViewModel.kt                  # 修改（Step 7）
│   │   ├── presentation/feature/home/HomeRoute.kt                      # 修改（Step 7）
│   │   ├── presentation/feature/home/HomeScreen.kt                     # 修改（Step 7）
│   │   ├── presentation/feature/home/HomeWideComponents.kt             # 修改（Step 7）
│   │   └── presentation/feature/home/HomeTwoPane.kt                    # 修改（Step 7）
│   └── res/values/strings.xml                                          # 修改：24 条（Step 5）
├── test/java/com/echopod/
│   ├── domain/podcast/usecase/PodcastDetailUseCasesTest.kt             # 新建（Step 8）
│   ├── domain/podcast/usecase/RefreshSubscriptionsUseCaseTest.kt       # 修改：假仓库补方法（Step 8）
│   ├── presentation/feature/podcast/PodcastDetailViewModelTest.kt      # 新建（Step 8）
│   ├── presentation/feature/home/HomeViewModelTest.kt                  # 修改（Step 8）
│   └── presentation/feature/importing/ImportViewModelTest.kt           # 修改：假仓库补方法（Step 8）
└── androidTest/java/com/echopod/
    ├── data/podcast/local/PodcastDaoTest.kt                            # 修改（Step 8）
    ├── data/podcast/local/EpisodeDaoTest.kt                            # 修改（Step 8）
    ├── presentation/feature/podcast/PodcastDetailScreenTest.kt         # 新建（Step 8）
    └── presentation/shell/EchoPodAppTest.kt                            # 修改（Step 8）
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `EpisodeFilter.kt` | `app/src/main/java/com/echopod/domain/podcast/model/EpisodeFilter.kt` | `com.echopod.domain.podcast.model` | 新建 | Step 1 |
| `PodcastRepository.kt` / `EpisodeRepository.kt` | `app/src/main/java/com/echopod/domain/podcast/repository/` | `com.echopod.domain.podcast.repository` | 修改 | Step 1 |
| `ObservePodcastUseCase.kt` / `ObserveEpisodesUseCase.kt` / `MarkPodcastViewedUseCase.kt` / `UnsubscribeUseCase.kt` | `app/src/main/java/com/echopod/domain/podcast/usecase/` | `com.echopod.domain.podcast.usecase` | 新建 | Step 1 |
| `PodcastDao.kt` / `EpisodeDao.kt` | `app/src/main/java/com/echopod/data/podcast/local/` | `com.echopod.data.podcast.local` | 修改 | Step 2 |
| `PodcastRepositoryImpl.kt` / `FakePodcastRepository.kt` / `SampleLibrary.kt` | `app/src/main/java/com/echopod/data/podcast/` | `com.echopod.data.podcast` | 修改 | Step 2 |
| `EpisodeProgress.kt` | `app/src/main/java/com/echopod/presentation/feature/common/EpisodeProgress.kt` | `com.echopod.presentation.feature.common` | 新建 | Step 3 |
| `PodcastDetailUiState.kt` / `PodcastDetailUiStateMapper.kt` | `app/src/main/java/com/echopod/presentation/feature/podcast/` | `com.echopod.presentation.feature.podcast` | 新建 | Step 3 |
| `PodcastDetailViewModel.kt` | 同上 | `com.echopod.presentation.feature.podcast` | 新建 | Step 4 |
| `PodcastDetailContent.kt` / `PodcastDetailRoute.kt` | 同上 | `com.echopod.presentation.feature.podcast` | 新建 | Step 5 |
| `strings.xml` | `app/src/main/res/values/strings.xml` | —（资源） | 修改 | Step 5 |
| `TopLevelDestination.kt` / `EchoPodAppState.kt` / `EchoPodNavHost.kt` | `app/src/main/java/com/echopod/presentation/navigation/` | `com.echopod.presentation.navigation` | 修改 | Step 6 |
| `EchoPodAppShell.kt` / `EchoPodApp.kt` | `app/src/main/java/com/echopod/presentation/shell/` | `com.echopod.presentation.shell` | 修改 | Step 6 |
| `PodcastGridItem.kt` | `app/src/main/java/com/echopod/core/designsystem/component/PodcastGridItem.kt` | `com.echopod.core.designsystem.component` | 修改 | Step 7 |
| `HomeUiState.kt` / `HomeUiStateMapper.kt` / `HomeViewModel.kt` / `HomeRoute.kt` / `HomeScreen.kt` / `HomeWideComponents.kt` / `HomeTwoPane.kt` | `app/src/main/java/com/echopod/presentation/feature/home/` | `com.echopod.presentation.feature.home` | 修改 | Step 7 |
| `PodcastDetailUseCasesTest.kt` | `app/src/test/java/com/echopod/domain/podcast/usecase/PodcastDetailUseCasesTest.kt` | `com.echopod.domain.podcast.usecase` | 新建 | Step 8 |
| `RefreshSubscriptionsUseCaseTest.kt` | `app/src/test/java/com/echopod/domain/podcast/usecase/RefreshSubscriptionsUseCaseTest.kt` | `com.echopod.domain.podcast.usecase` | 修改 | Step 8 |
| `PodcastDetailViewModelTest.kt` | `app/src/test/java/com/echopod/presentation/feature/podcast/PodcastDetailViewModelTest.kt` | `com.echopod.presentation.feature.podcast` | 新建 | Step 8 |
| `HomeViewModelTest.kt` | `app/src/test/java/com/echopod/presentation/feature/home/HomeViewModelTest.kt` | `com.echopod.presentation.feature.home` | 修改 | Step 8 |
| `ImportViewModelTest.kt` | `app/src/test/java/com/echopod/presentation/feature/importing/ImportViewModelTest.kt` | `com.echopod.presentation.feature.importing` | 修改 | Step 8 |
| `PodcastDaoTest.kt` / `EpisodeDaoTest.kt` | `app/src/androidTest/java/com/echopod/data/podcast/local/` | `com.echopod.data.podcast.local` | 修改 | Step 8 |
| `PodcastDetailScreenTest.kt` | `app/src/androidTest/java/com/echopod/presentation/feature/podcast/PodcastDetailScreenTest.kt` | `com.echopod.presentation.feature.podcast` | 新建 | Step 8 |
| `EchoPodAppTest.kt` | `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt` | `com.echopod.presentation.shell` | 修改 | Step 8 |

**为什么这样放：**

- **四个 UseCase 和 `EpisodeFilter` 在 `domain/podcast/`**：纯 Kotlin（协程 + `java.time.Clock`），"新单集""未播放"的规则写在 domain，JVM 单测直接测。
- **`presentation/feature/podcast/` 是新的 feature 包**：和 `home`、`importing` 平级。页面、栏内嵌入、ViewModel 都在这里，周三、周四的订阅页只 import `PodcastDetailPane` 和 `defaultPodcastDetailViewModel`。
- **`EpisodeProgress.kt` 在 `feature/common/`**：两个 feature 共用的显示规则，和 `TimeText.kt` 放在一起；它依赖 domain 的 `Episode`，所以不进 `core`。
- **`PodcastRoute` 路由类在 `navigation/TopLevelDestination.kt`**：和四个一级路由放一起，一眼能看到整个导航图有哪些目的地。
- **`PodcastGridItem` 的改动在 designsystem**：组件参数变化，按计划单独提交。

---

## Step 0：开工前

1. 周一的代码已合入，单测 100、设备测试 77 通过。
2. 对照设计稿：[06-节目详情.png](../../EchoPod-设计稿/PNG/01-手机/06-节目详情.png)、[15-节目详情-深色.png](../../EchoPod-设计稿/PNG/01-手机/15-节目详情-深色.png)；间距以 `PodcastDetail.dc.html` 为准；栏内外观看 `FoldListDetail.dc.html` 的"节目详情"区块。

---

## Step 1：domain

### 1.1 `EpisodeFilter`

**文件**：`domain/podcast/model/EpisodeFilter.kt`（包 `com.echopod.domain.podcast.model`）。

```kotlin
package com.echopod.domain.podcast.model

/**
 * 节目详情的单集筛选（"全部 / 未播放"两个 Chip）。
 *
 * "已下载""已收藏"依赖的功能还没做（第 8 周、第 9 周），到时在这里加。
 */
enum class EpisodeFilter {
    /** 全部单集。 */
    All,

    /** 没听完的单集：没有进度，或有进度但未听完。和 [Podcast.unplayedCount] 不同，不看发布时间。 */
    Unplayed;

    fun matches(episode: Episode): Boolean = when (this) {
        All -> true
        Unplayed -> episode.progress?.isCompleted != true
    }
}
```

### 1.2 仓库接口

**文件**：`domain/podcast/repository/PodcastRepository.kt`。import 加 `java.time.Instant`；`observeSubscriptions` 后面加：

```kotlin
    /** 一个**已订阅**的节目（带单集数、未听数）；不存在或已取消订阅时发射 `null`。 */
    fun observePodcast(podcastId: String): Flow<Podcast?>
```

`refresh` 后面加：

```kotlin
    /** 打开节目详情：把"上次查看"记为 [at]，清除更新圆点。之前发布的单集不再算"未听"。 */
    suspend fun markViewed(podcastId: String, at: Instant)

    /** 取消订阅：只改订阅状态，单集和收听进度保留。 */
    suspend fun unsubscribe(podcastId: String)
```

**文件**：`domain/podcast/repository/EpisodeRepository.kt`。末尾加：

```kotlin
    /** 一个节目的全部单集（不管是否订阅），按发布时间从新到旧；带收听进度。 */
    fun observeEpisodes(podcastId: String): Flow<List<Episode>>
```

### 1.3 四个 UseCase

**文件**：`domain/podcast/usecase/ObservePodcastUseCase.kt`

```kotlin
package com.echopod.domain.podcast.usecase

import com.echopod.domain.podcast.model.Podcast
import com.echopod.domain.podcast.repository.PodcastRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/** 观察一个**已订阅**的节目（带单集数、未听数）；不存在或已取消订阅时发射 `null`。 */
class ObservePodcastUseCase @Inject constructor(
    private val repository: PodcastRepository,
) {
    operator fun invoke(podcastId: String): Flow<Podcast?> = repository.observePodcast(podcastId)
}
```

**文件**：`domain/podcast/usecase/ObserveEpisodesUseCase.kt`

```kotlin
package com.echopod.domain.podcast.usecase

import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.EpisodeFilter
import com.echopod.domain.podcast.repository.EpisodeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** 一个节目的单集（带收听进度），按 [filter] 过滤，按发布时间从新到旧。 */
class ObserveEpisodesUseCase @Inject constructor(
    private val repository: EpisodeRepository,
) {
    operator fun invoke(podcastId: String, filter: EpisodeFilter = EpisodeFilter.All): Flow<List<Episode>> =
        repository.observeEpisodes(podcastId).map { episodes ->
            episodes
                .filter(filter::matches)
                .sortedByDescending { it.publishedAt }
        }
}
```

计划里这个 UseCase 带 `filter` 参数，试写时去掉了（设计决定 3）。这里仍然排一次序：仓库的假实现不保证顺序。

**文件**：`domain/podcast/usecase/MarkPodcastViewedUseCase.kt`

```kotlin
package com.echopod.domain.podcast.usecase

import com.echopod.domain.podcast.repository.EpisodeRepository
import com.echopod.domain.podcast.repository.PodcastRepository
import kotlinx.coroutines.flow.first
import java.time.Clock
import javax.inject.Inject

/**
 * 打开节目详情时调用：把"上次查看"记为现在、清除更新圆点（未听数随之归零）。
 *
 * 标记之前先算出哪些是"新单集"并返回：标记之后数据库里就分不出来了，
 * 节目详情要在这次浏览期间继续给它们显示圆点。
 *
 * 新单集 = 未听完的单集里，按发布时间最新的 [com.echopod.domain.podcast.model.Podcast.unplayedCount] 集。
 * 未听数的定义是"上次查看之后发布、没听完"，所以这正好是那几集，不需要把"上次查看时间"放进 domain。
 *
 * @return 新单集的 id；节目不存在时为空。
 */
class MarkPodcastViewedUseCase @Inject constructor(
    private val podcastRepository: PodcastRepository,
    private val episodeRepository: EpisodeRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(podcastId: String): Set<String> {
        val podcast = podcastRepository.observePodcast(podcastId).first() ?: return emptySet()
        val newIds = if (podcast.unplayedCount == 0) {
            emptySet()
        } else {
            episodeRepository.observeEpisodes(podcastId).first()
                .filter { it.progress?.isCompleted != true }
                .sortedByDescending { it.publishedAt }
                .take(podcast.unplayedCount)
                .mapTo(LinkedHashSet()) { it.id }
        }
        podcastRepository.markViewed(podcastId, clock.instant())
        return newIds
    }
}
```

**文件**：`domain/podcast/usecase/UnsubscribeUseCase.kt`

```kotlin
package com.echopod.domain.podcast.usecase

import com.echopod.domain.podcast.repository.PodcastRepository
import javax.inject.Inject

/** 取消订阅：只把节目标记为未订阅，单集和收听进度都保留，重新订阅时进度还在。 */
class UnsubscribeUseCase @Inject constructor(
    private val repository: PodcastRepository,
) {
    suspend operator fun invoke(podcastId: String) = repository.unsubscribe(podcastId)
}
```

---

## Step 2：data

### 2.1 `PodcastDao`

**文件**：`data/podcast/local/PodcastDao.kt`。`observeSubscribed` 后面加按 id 观察（复用周一的 `EPISODE_COUNT`、`UNPLAYED_COUNT`），`setRefreshFailed` 后面加 `markViewed`：

```kotlin
    /** 一个已订阅的节目，统计规则同 [observeSubscribed]；不存在或已取消订阅时发射 null。 */
    @Query(
        """
        SELECT p.*, $EPISODE_COUNT, $UNPLAYED_COUNT
        FROM podcasts p
        WHERE p.id = :id AND p.isSubscribed = 1
        """,
    )
    fun observeSubscribedById(id: String): Flow<PodcastWithEpisodeCount?>
```

```kotlin
    /** 打开节目详情：记下查看时间（epoch 毫秒），清除更新圆点。 */
    @Query("UPDATE podcasts SET lastViewedAt = :viewedAt, hasNewEpisodes = 0 WHERE id = :id")
    suspend fun markViewed(id: String, viewedAt: Long)
```

### 2.2 `EpisodeDao`

**文件**：`data/podcast/local/EpisodeDao.kt`。`getIds` 上方加：

```kotlin
    /** 某个节目的全部单集，按发布时间从新到旧；带收听进度。 */
    @Query(
        """
        SELECT e.*, $PROGRESS_COLUMNS
        FROM episodes e
        LEFT JOIN playback_progress pp ON pp.episodeId = e.id
        WHERE e.podcastId = :podcastId
        ORDER BY e.publishedAt DESC
        """,
    )
    fun observeByPodcast(podcastId: String): Flow<List<EpisodeWithProgress>>
```

### 2.3 `PodcastRepositoryImpl`

**文件**：`data/podcast/PodcastRepositoryImpl.kt`。import 加 `java.time.Instant`；`observeSubscriptions` 后面加两个观察方法，`upsertFeed` 前面加两个写方法：

```kotlin
    override fun observePodcast(podcastId: String): Flow<Podcast?> {
        return podcastDao.observeSubscribedById(podcastId).map { it?.toDomain() }
    }

    override fun observeEpisodes(podcastId: String): Flow<List<Episode>> {
        return episodeDao.observeByPodcast(podcastId).map { list -> list.map(EpisodeWithProgress::toDomain) }
    }
```

```kotlin
    override suspend fun markViewed(podcastId: String, at: Instant) {
        podcastDao.markViewed(podcastId, at.toEpochMilli())
    }

    override suspend fun unsubscribe(podcastId: String) {
        podcastDao.setSubscribed(podcastId, false)
    }
```

`setSubscribed` 是第 3 周就有的 DAO 方法，取消订阅不删任何行（计划决定 13）。

### 2.4 `FakePodcastRepository` 与样本

**文件**：`data/podcast/FakePodcastRepository.kt`。`fetchFeed` 前面加 `observePodcast`，`observeLatestEpisodes` 前面加其余三个：

```kotlin
    override fun observePodcast(podcastId: String): Flow<Podcast?> =
        podcastState.map { list -> list.find { it.id == podcastId && it.isSubscribed } }
```

```kotlin
    /** 只清圆点；样本没有"上次查看时间"，未听数一起清零。 */
    override suspend fun markViewed(podcastId: String, at: Instant) {
        podcastState.update { list ->
            list.map { if (it.id == podcastId) it.copy(hasNewEpisodes = false, unplayedCount = 0) else it }
        }
    }

    override suspend fun unsubscribe(podcastId: String) {
        podcastState.update { list ->
            list.map { if (it.id == podcastId) it.copy(isSubscribed = false) else it }
        }
    }

    override fun observeEpisodes(podcastId: String): Flow<List<Episode>> =
        episodeState.map { episodes ->
            episodes.filter { it.podcastId == podcastId }.sortedByDescending { it.publishedAt }
        }
```

**文件**：`data/podcast/SampleLibrary.kt`。`podcast(...)` 工厂里 `hasNewEpisodes = hasNew,` 后面加一行，让假仓库里也有"新单集"可测：

```kotlin
        // 有更新的三个节目各有一集新单集（样本里它们最新的一集都没听过）
        unplayedCount = if (hasNew) 1 else 0,
```

---

## Step 3：界面状态与映射

### 3.1 `EpisodeProgress.kt`（从首页挪过来）

**文件**：`presentation/feature/common/EpisodeProgress.kt`（包 `com.echopod.presentation.feature.common`）。

```kotlin
package com.echopod.presentation.feature.common

import com.echopod.domain.podcast.model.Episode

/**
 * 单集收听进度的显示规则，首页"最新更新"、节目详情共用。
 * 第 2 周写在首页映射里，第 4 周节目详情也要用，挪到这里。
 */

/** 正在听的进度 0f..1f：有进度、未听完、位置 > 0、时长已知；否则 null（不显示进度条）。 */
internal fun Episode.inProgressFraction(): Float? {
    val p = progress ?: return null
    if (p.isCompleted || p.positionMs <= 0 || durationMs <= 0) return null
    return (p.positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
}

/** 剩余时长（毫秒）：时长减去已听位置，不小于 0。 */
internal fun Episode.remainingMs(): Long =
    (durationMs - (progress?.positionMs ?: 0)).coerceAtLeast(0)
```

**文件**：`presentation/feature/home/HomeUiStateMapper.kt`。删掉文件末尾的 `inProgressFraction`、`remainingMs` 两个函数和 `import com.echopod.domain.podcast.model.Episode`，加：

```kotlin
import com.echopod.presentation.feature.common.inProgressFraction
import com.echopod.presentation.feature.common.remainingMs
```

### 3.2 `PodcastDetailUiState`

**文件**：`presentation/feature/podcast/PodcastDetailUiState.kt`（包 `com.echopod.presentation.feature.podcast`）。

```kotlin
package com.echopod.presentation.feature.podcast

import androidx.compose.runtime.Immutable
import com.echopod.core.common.time.RelativeTime
import com.echopod.domain.podcast.model.EpisodeFilter
import com.echopod.domain.podcast.model.UpdateFrequency

/**
 * 节目详情的界面状态。和首页一样只放算好的值，文字由 [PodcastDetailContent] 用字符串资源拼。
 *
 * @param header 节目信息；加载完但节目不存在（或已取消订阅）时为 null，见 [isNotFound]。
 * @param episodes 按 [filter] 过滤后的单集，按发布时间从新到旧。
 * @param latestEpisodeId "播放最新一集"播哪一集（不受筛选影响）；没有单集时为 null，按钮不可点。
 * @param isClosed 取消订阅已完成，页面应该关闭（单独页面返回上一页、栏内回到列表）。
 */
@Immutable
data class PodcastDetailUiState(
    val isLoading: Boolean = true,
    val header: PodcastHeader? = null,
    val filter: EpisodeFilter = EpisodeFilter.All,
    val episodes: List<PodcastEpisodeItem> = emptyList(),
    val latestEpisodeId: String? = null,
    val isDescriptionExpanded: Boolean = false,
    val isUnsubscribeDialogVisible: Boolean = false,
    val isClosed: Boolean = false,
) {
    val isNotFound: Boolean get() = !isLoading && header == null
}

/**
 * 头部："代码与咖啡 / 阿哲 & 小林 / 科技 · 142 集 · 每周更新" + 简介。
 *
 * @param updateFrequency 由最近 10 期的发布间隔推算（[UpdateFrequency.from]），和导入预览一致。
 */
@Immutable
data class PodcastHeader(
    val podcastId: String,
    val title: String,
    val author: String,
    val category: String?,
    val artworkUrl: String?,
    val feedUrl: String,
    val description: String,
    val episodeCount: Int,
    val updateFrequency: UpdateFrequency,
)

/**
 * 单集列表的一行。规则和首页"最新更新"一致：
 * 正在听（有进度、未听完）显示"剩余 N 分"和进度条，听完显示"已播放"，其余显示时长。
 *
 * @param isNew 这次打开详情之前就算"新"的单集（元信息前的更新圆点），见 MarkPodcastViewedUseCase。
 */
@Immutable
data class PodcastEpisodeItem(
    val episodeId: String,
    val title: String,
    val published: RelativeTime,
    val durationMinutes: Int,
    val remainingMinutes: Int?,
    val listenProgress: Float?,
    val isPlayed: Boolean,
    val isNew: Boolean,
)

/** 节目详情的用户操作。 */
sealed interface PodcastDetailEvent {

    // ---- 由 ViewModel 处理 ----

    data class FilterSelected(val filter: EpisodeFilter) : PodcastDetailEvent

    /** 简介"展开 / 收起"。 */
    data object DescriptionToggled : PodcastDetailEvent

    /** 点"已订阅"：弹出取消订阅确认框。 */
    data object SubscribedClicked : PodcastDetailEvent

    data object UnsubscribeConfirmed : PodcastDetailEvent

    data object UnsubscribeDismissed : PodcastDetailEvent

    // ---- 由 PodcastRoute / 宿主栏处理 ----

    /** 返回（单独页面）或关闭（栏内）。 */
    data object BackClicked : PodcastDetailEvent

    /** 分享：系统分享面板，内容是 RSS 地址。 */
    data object ShareClicked : PodcastDetailEvent

    // ---- 播放与单集详情：第 5–6 周接入，现在宿主不处理 ----

    data class PlayLatestClicked(val episodeId: String) : PodcastDetailEvent

    data class EpisodeClicked(val episodeId: String) : PodcastDetailEvent

    data class PlayEpisodeClicked(val episodeId: String) : PodcastDetailEvent
}
```

### 3.3 映射

**文件**：`presentation/feature/podcast/PodcastDetailUiStateMapper.kt`

```kotlin
package com.echopod.presentation.feature.podcast

import com.echopod.core.common.time.relativeTimeOf
import com.echopod.core.common.time.roundedMinutes
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.EpisodeFilter
import com.echopod.domain.podcast.model.Podcast
import com.echopod.domain.podcast.model.UpdateFrequency
import com.echopod.presentation.feature.common.inProgressFraction
import com.echopod.presentation.feature.common.remainingMs
import java.time.Instant
import java.time.ZoneId

/**
 * domain → 节目详情界面状态。纯函数，[now]、[zone] 由调用方传入。
 *
 * @param episodes 节目的**全部**单集（从新到旧）：更新频率和"播放最新一集"不受筛选影响，所以筛选在这里做。
 * @param newEpisodeIds 这次打开详情之前就算"新"的单集；还没算出来时为空。
 */
internal fun buildPodcastDetailUiState(
    podcast: Podcast?,
    episodes: List<Episode>,
    filter: EpisodeFilter,
    isDescriptionExpanded: Boolean,
    newEpisodeIds: Set<String>,
    isUnsubscribeDialogVisible: Boolean,
    isClosed: Boolean,
    now: Instant,
    zone: ZoneId,
): PodcastDetailUiState = PodcastDetailUiState(
    isLoading = false,
    header = podcast?.let {
        PodcastHeader(
            podcastId = it.id,
            title = it.title,
            author = it.author,
            category = it.category,
            artworkUrl = it.artworkUrl,
            feedUrl = it.feedUrl,
            description = it.description,
            episodeCount = it.episodeCount,
            updateFrequency = UpdateFrequency.from(episodes.map(Episode::publishedAt)),
        )
    },
    filter = filter,
    episodes = episodes
        .filter(filter::matches)
        .map { it.toItem(it.id in newEpisodeIds, now, zone) },
    latestEpisodeId = episodes.firstOrNull()?.id,
    isDescriptionExpanded = isDescriptionExpanded,
    isUnsubscribeDialogVisible = isUnsubscribeDialogVisible,
    isClosed = isClosed,
)

private fun Episode.toItem(isNew: Boolean, now: Instant, zone: ZoneId): PodcastEpisodeItem {
    val inProgress = inProgressFraction()
    return PodcastEpisodeItem(
        episodeId = id,
        title = title,
        published = relativeTimeOf(publishedAt, now, zone),
        durationMinutes = roundedMinutes(durationMs),
        remainingMinutes = inProgress?.let { roundedMinutes(remainingMs()) },
        listenProgress = inProgress,
        isPlayed = progress?.isCompleted == true,
        isNew = isNew,
    )
}
```

---

## Step 4：`PodcastDetailViewModel`

**文件**：`presentation/feature/podcast/PodcastDetailViewModel.kt`

```kotlin
package com.echopod.presentation.feature.podcast

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.echopod.domain.podcast.model.EpisodeFilter
import com.echopod.domain.podcast.model.Podcast
import com.echopod.domain.podcast.usecase.MarkPodcastViewedUseCase
import com.echopod.domain.podcast.usecase.ObserveEpisodesUseCase
import com.echopod.domain.podcast.usecase.ObservePodcastUseCase
import com.echopod.domain.podcast.usecase.UnsubscribeUseCase
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock

/**
 * 节目详情 ViewModel。四个地方共用（week-04-plan §1.3 决定 6）：NavHost 的 `PodcastRoute`、首页 Expanded 右栏、
 * 订阅页 Medium 内嵌详情、订阅页 Expanded 详情栏。
 *
 * [podcastId] 用 Hilt 辅助注入传入，而不是从 [SavedStateHandle] 读路由参数：栏里嵌入时没有路由。
 * 获取方式见 [PodcastDetailViewModel.Factory]。
 *
 * [SavedStateHandle] 保存三样东西：筛选、简介是否展开、本次的新单集 id。
 * 新单集 id 存起来还有一个作用：它不为 null 说明已经标记过"已查看"，进程被杀后重建不会再标记一次（那时已经算不出新单集了）。
 */
@HiltViewModel(assistedFactory = PodcastDetailViewModel.Factory::class)
class PodcastDetailViewModel @AssistedInject constructor(
    @Assisted private val podcastId: String,
    private val savedStateHandle: SavedStateHandle,
    observePodcast: ObservePodcastUseCase,
    observeEpisodes: ObserveEpisodesUseCase,
    private val markPodcastViewed: MarkPodcastViewedUseCase,
    private val unsubscribe: UnsubscribeUseCase,
    private val clock: Clock,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(podcastId: String): PodcastDetailViewModel
    }

    private val filter = savedStateHandle.getStateFlow(KEY_FILTER, EpisodeFilter.All)
    private val descriptionExpanded = savedStateHandle.getStateFlow(KEY_DESCRIPTION_EXPANDED, false)
    private val newEpisodeIds = savedStateHandle.getStateFlow<ArrayList<String>?>(KEY_NEW_EPISODE_IDS, null)

    /** 不需要跨进程保存的：确认框（重建后不再弹出）、是否正在关闭。 */
    private val transient = MutableStateFlow(Transient())

    /** 取消订阅后节目查询会发射 null；关闭动画期间继续显示最后一次的节目，不闪出"找不到节目"。 */
    private var lastPodcast: Podcast? = null

    val uiState: StateFlow<PodcastDetailUiState> =
        combine(
            observePodcast(podcastId),
            observeEpisodes(podcastId),
            combine(filter, descriptionExpanded, ::Pair),
            newEpisodeIds,
            transient,
        ) { podcast, episodes, (filter, expanded), newIds, transient ->
            if (podcast != null) lastPodcast = podcast
            buildPodcastDetailUiState(
                podcast = podcast ?: lastPodcast.takeIf { transient.isClosing },
                episodes = episodes,
                filter = filter,
                isDescriptionExpanded = expanded,
                newEpisodeIds = newIds.orEmpty().toSet(),
                isUnsubscribeDialogVisible = transient.isDialogVisible,
                isClosed = transient.isClosed,
                now = clock.instant(),
                zone = clock.zone,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = PodcastDetailUiState(),
        )

    init {
        if (newEpisodeIds.value == null) {
            viewModelScope.launch {
                savedStateHandle[KEY_NEW_EPISODE_IDS] = ArrayList(markPodcastViewed(podcastId))
            }
        }
    }

    fun onEvent(event: PodcastDetailEvent) {
        when (event) {
            is PodcastDetailEvent.FilterSelected -> savedStateHandle[KEY_FILTER] = event.filter
            PodcastDetailEvent.DescriptionToggled ->
                savedStateHandle[KEY_DESCRIPTION_EXPANDED] = !descriptionExpanded.value
            PodcastDetailEvent.SubscribedClicked -> transient.update { it.copy(isDialogVisible = true) }
            PodcastDetailEvent.UnsubscribeDismissed -> transient.update { it.copy(isDialogVisible = false) }
            PodcastDetailEvent.UnsubscribeConfirmed -> confirmUnsubscribe()
            // 导航、分享、播放由宿主处理
            else -> Unit
        }
    }

    /**
     * 写库完成后才把 [PodcastDetailUiState.isClosed] 置为 true，由宿主关闭页面。
     * 不能先关页面再写：页面出栈时 ViewModel 被清除，viewModelScope 里的写操作会被取消。
     */
    private fun confirmUnsubscribe() {
        if (transient.value.isClosing) return
        transient.update { it.copy(isDialogVisible = false, isClosing = true) }
        viewModelScope.launch {
            unsubscribe(podcastId)
            transient.update { it.copy(isClosed = true) }
        }
    }

    private data class Transient(
        val isDialogVisible: Boolean = false,
        val isClosing: Boolean = false,
        val isClosed: Boolean = false,
    )

    private companion object {
        const val KEY_FILTER = "filter"
        const val KEY_DESCRIPTION_EXPANDED = "descriptionExpanded"
        const val KEY_NEW_EPISODE_IDS = "newEpisodeIds"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
```

说明：

- `@HiltViewModel(assistedFactory = …)` + `@AssistedInject` + `@AssistedFactory`：Hilt 2.57 支持；不用改 `di/` 里的任何模块。
- `EpisodeFilter` 是 enum（`Serializable`），`ArrayList<String>` 也能放进 Bundle，`SavedStateHandle` 直接存。
- 首页 Expanded 右栏里，同一个节目只会创建一个实例（`key` 相同），所以"已查看"只在第一次选中时标记一次。

---

## Step 5：`PodcastDetailContent` 与两个宿主

### 5.1 文案

**文件**：`app/src/main/res/values/strings.xml`，文件末尾 `</resources>` 前：

```xml
    <!-- 节目详情（第 4 周） -->
    <string name="action_back">返回</string>
    <string name="action_share">分享</string>
    <string name="player_replay">重新播放</string>
    <string name="podcast_episode_count">%1$d 集</string>
    <string name="podcast_frequency_daily">每天更新</string>
    <string name="podcast_frequency_weekly">每周更新</string>
    <string name="podcast_frequency_biweekly">双周更新</string>
    <string name="podcast_frequency_monthly">每月更新</string>
    <string name="podcast_frequency_irregular">不定期更新</string>
    <string name="podcast_description_expand">展开</string>
    <string name="podcast_description_collapse">收起</string>
    <string name="podcast_play_latest">播放最新一集</string>
    <string name="podcast_filter_all">全部</string>
    <string name="podcast_filter_unplayed">未播放</string>
    <string name="podcast_episode_meta">%1$s · %2$s</string>
    <string name="podcast_episode_played">已播放</string>
    <string name="podcast_episodes_empty">还没有单集</string>
    <string name="podcast_episodes_all_played">这个节目的单集都听完了</string>
    <string name="podcast_share_title">分享节目</string>
    <string name="podcast_not_found_title">找不到这个节目</string>
    <string name="podcast_not_found_message">它可能已经取消订阅了。</string>
    <string name="podcast_unsubscribe_title">取消订阅「%1$s」？</string>
    <string name="podcast_unsubscribe_message">单集和收听进度会保留，重新订阅后可以接着听。</string>
    <string name="podcast_unsubscribe_confirm">取消订阅</string>
```

设计稿写"每周三更新"，现在只算得出频率、算不出星期几，所以写"每周更新"。`player_resume`（继续播放）第 2 周已经有了。

### 5.2 `PodcastDetailContent`

**文件**：`presentation/feature/podcast/PodcastDetailContent.kt`

```kotlin
package com.echopod.presentation.feature.podcast

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echopod.R
import com.echopod.core.designsystem.component.ButtonVariant
import com.echopod.core.designsystem.component.EchoPodButton
import com.echopod.core.designsystem.component.EchoPodProgressBar
import com.echopod.core.designsystem.component.FilterChipItem
import com.echopod.core.designsystem.component.FilterChipRow
import com.echopod.core.designsystem.component.PodcastCover
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.domain.podcast.model.EpisodeFilter
import com.echopod.domain.podcast.model.UpdateFrequency
import com.echopod.presentation.feature.common.durationText
import com.echopod.presentation.feature.common.relativeTimeText

/** UI 测试定位单集列表。 */
internal const val PodcastEpisodeListTag = "podcast_episode_list"

/**
 * 两种外观：
 * - [Page]：单独页面（Compact / Medium 的 NavHost 目的地），对应 PodcastDetail.dc.html：
 *   顶栏（返回、分享）、116 大封面 + 标题、两行简介可展开、"已订阅 / 播放最新一集"。
 * - [Pane]：嵌在栏里（首页 Expanded 右栏、订阅页），对应 FoldListDetail.dc.html 的详情栏：
 *   没有顶栏，88 封面横排小头部、简介一行，"播放最新一集"在前、分享按钮在按钮行右侧。
 */
enum class PodcastDetailStyle { Page, Pane }

/** 左上角（[PodcastDetailStyle.Page]）或头部右上角（[PodcastDetailStyle.Pane]）的导航按钮。 */
enum class PodcastDetailNavigation { Back, Close, None }

private val SectionGap = 14.dp
private val PageCoverSize = 116.dp
private val PaneCoverSize = 88.dp
private val CoverRadius = 14.dp
private val EpisodeTitleLineHeight = 21.sp     // 15 × 1.4
private val DescriptionLineHeight = 22.sp      // 14 × 1.6
private val ProgressWidth = 140.dp
private val PaneTop = 20.dp

/**
 * 节目详情内容（无状态）。四个入口共用，外层只负责背景、insets 和事件去向（见 PodcastDetailRoute.kt）。
 *
 * 加载中什么都不画（和首页一样，避免闪一下"找不到"）；[PodcastDetailUiState.isNotFound] 时显示空状态。
 *
 * @param horizontalPadding 页边距：Compact 16、Medium 24、栏内 20。
 * @param bottomPadding 列表底部额外留白（迷你播放器）；系统导航栏由列表最后的 inset 占位处理。
 */
@Composable
fun PodcastDetailContent(
    state: PodcastDetailUiState,
    onEvent: (PodcastDetailEvent) -> Unit,
    modifier: Modifier = Modifier,
    style: PodcastDetailStyle = PodcastDetailStyle.Page,
    navigation: PodcastDetailNavigation = PodcastDetailNavigation.Back,
    horizontalPadding: Dp = 16.dp,
    bottomPadding: Dp = 0.dp,
    listState: LazyListState = rememberLazyListState(),
) {
    Column(modifier) {
        if (style == PodcastDetailStyle.Page) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            PageTopBar(
                navigation = navigation,
                showShare = state.header != null,
                onEvent = onEvent,
                // 图标按钮 48 宽、图标 24：左右各收进 12，图标和内容左边缘对齐
                modifier = Modifier.padding(horizontal = horizontalPadding - 12.dp, vertical = 4.dp),
            )
        }
        val header = state.header
        when {
            state.isNotFound -> PodcastNotFound(
                showBack = navigation != PodcastDetailNavigation.None,
                onBack = { onEvent(PodcastDetailEvent.BackClicked) },
                modifier = Modifier.fillMaxSize(),
            )

            header != null -> LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(PodcastEpisodeListTag),
                contentPadding = PaddingValues(
                    start = horizontalPadding,
                    top = if (style == PodcastDetailStyle.Pane) PaneTop else 8.dp,
                    end = horizontalPadding,
                    bottom = 16.dp + bottomPadding,
                ),
            ) {
                item(key = "header") {
                    if (style == PodcastDetailStyle.Page) {
                        PageHeader(header, state.isDescriptionExpanded, onEvent)
                    } else {
                        PaneHeader(header, navigation, onEvent)
                    }
                }
                item(key = "actions") {
                    ActionRow(style, state.latestEpisodeId, onEvent, Modifier.padding(top = SectionGap))
                }
                item(key = "filters") {
                    FilterChipRow(
                        items = listOf(
                            FilterChipItem(stringResource(R.string.podcast_filter_all)),
                            FilterChipItem(stringResource(R.string.podcast_filter_unplayed)),
                        ),
                        selectedIndex = state.filter.ordinal,
                        onSelect = { onEvent(PodcastDetailEvent.FilterSelected(EpisodeFilter.entries[it])) },
                        modifier = Modifier.padding(top = SectionGap + 6.dp, bottom = 6.dp),
                        contentPadding = PaddingValues(0.dp),
                    )
                }
                if (state.episodes.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            text = stringResource(
                                if (state.filter == EpisodeFilter.Unplayed) R.string.podcast_episodes_all_played
                                else R.string.podcast_episodes_empty,
                            ),
                            modifier = Modifier.padding(vertical = 24.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = EchoPodTheme.colors.textSecondary,
                        )
                    }
                }
                itemsIndexed(state.episodes, key = { _, it -> it.episodeId }) { index, episode ->
                    PodcastEpisodeRow(
                        item = episode,
                        onClick = { onEvent(PodcastDetailEvent.EpisodeClicked(episode.episodeId)) },
                        onPlay = { onEvent(PodcastDetailEvent.PlayEpisodeClicked(episode.episodeId)) },
                        showDivider = index < state.episodes.lastIndex,
                    )
                }
                // 系统导航栏：外壳已经消费时（Compact 有底部栏、Expanded 纸面）为 0
                item(key = "nav-bar") { Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars)) }
            }
        }
    }

    val dialogTitle = state.header?.title
    if (state.isUnsubscribeDialogVisible && dialogTitle != null) {
        UnsubscribeDialog(title = dialogTitle, onEvent = onEvent)
    }
}

@Composable
private fun PageTopBar(
    navigation: PodcastDetailNavigation,
    showShare: Boolean,
    onEvent: (PodcastDetailEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (navigation != PodcastDetailNavigation.None) {
            NavigationButton(navigation, onClick = { onEvent(PodcastDetailEvent.BackClicked) })
        }
        Spacer(Modifier.weight(1f))
        if (showShare) ShareButton(onClick = { onEvent(PodcastDetailEvent.ShareClicked) })
    }
}

@Composable
private fun NavigationButton(navigation: PodcastDetailNavigation, onClick: () -> Unit) {
    val close = navigation == PodcastDetailNavigation.Close
    IconButton(onClick = onClick) {
        Icon(
            painter = painterResource(if (close) R.drawable.ic_close else R.drawable.ic_back),
            contentDescription = stringResource(if (close) R.string.action_close else R.string.action_back),
            tint = EchoPodTheme.colors.textPrimary,
        )
    }
}

@Composable
private fun ShareButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            painter = painterResource(R.drawable.ic_share),
            contentDescription = stringResource(R.string.action_share),
            modifier = Modifier.size(22.dp),
            tint = EchoPodTheme.colors.textPrimary,
        )
    }
}

/** 116 封面 + 标题 / 主播 / "科技 · 142 集 · 每周更新"，下面是两行简介和"展开"。 */
@Composable
private fun PageHeader(
    header: PodcastHeader,
    isDescriptionExpanded: Boolean,
    onEvent: (PodcastDetailEvent) -> Unit,
) {
    val colors = EchoPodTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(SectionGap)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Bottom) {
            PodcastCover(
                title = header.title,
                artworkUrl = header.artworkUrl,
                cornerRadius = CoverRadius,
                modifier = Modifier.size(PageCoverSize),
            )
            Column(Modifier.padding(bottom = 4.dp)) {
                Text(
                    text = header.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (header.author.isNotBlank()) {
                    Text(
                        text = header.author,
                        modifier = Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.sp, lineHeight = 20.sp),
                        color = colors.textBody,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = listOfNotNull(
                        header.category,
                        stringResource(R.string.podcast_episode_count, header.episodeCount),
                        frequencyText(header.updateFrequency),
                    ).joinToString(" · "),
                    modifier = Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }
        if (header.description.isNotBlank()) {
            ExpandableDescription(header.description, isDescriptionExpanded) {
                onEvent(PodcastDetailEvent.DescriptionToggled)
            }
        }
    }
}

/**
 * 简介：收起时最多两行。只有真的被截断（或已展开）才显示"展开 / 收起"。
 *
 * 设计稿的"展开"接在第二行末尾；这里放在简介下面一行，文字和触控区（48dp 高）都不和正文挤在一起。
 */
@Composable
private fun ExpandableDescription(text: String, expanded: Boolean, onToggle: () -> Unit) {
    val colors = EchoPodTheme.colors
    var overflowed by remember(text) { mutableStateOf(false) }
    Column {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.sp, lineHeight = DescriptionLineHeight),
            color = colors.textBody,
            maxLines = if (expanded) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflowed = it.hasVisualOverflow },
        )
        if (overflowed || expanded) {
            Text(
                text = stringResource(if (expanded) R.string.podcast_description_collapse else R.string.podcast_description_expand),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(role = Role.Button, onClick = onToggle),
                style = MaterialTheme.typography.titleSmall,
                color = colors.brand,
            )
        }
    }
}

/** 88 封面 + 标题 / "主播 · 分类 · N 集" / 一行简介；有关闭按钮时放在右上角。 */
@Composable
private fun PaneHeader(
    header: PodcastHeader,
    navigation: PodcastDetailNavigation,
    onEvent: (PodcastDetailEvent) -> Unit,
) {
    val colors = EchoPodTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        PodcastCover(
            title = header.title,
            artworkUrl = header.artworkUrl,
            cornerRadius = CoverRadius,
            modifier = Modifier.size(PaneCoverSize),
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = header.title,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(
                    header.author.takeIf { it.isNotBlank() },
                    header.category,
                    stringResource(R.string.podcast_episode_count, header.episodeCount),
                ).joinToString(" · "),
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textBody,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (header.description.isNotBlank()) {
                Text(
                    text = header.description,
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (navigation != PodcastDetailNavigation.None) {
            NavigationButton(navigation, onClick = { onEvent(PodcastDetailEvent.BackClicked) })
        }
    }
}

/** Page："已订阅"+"播放最新一集"（撑满）；Pane："播放最新一集"+"已订阅"，右侧分享。 */
@Composable
private fun ActionRow(
    style: PodcastDetailStyle,
    latestEpisodeId: String?,
    onEvent: (PodcastDetailEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val subscribed: @Composable () -> Unit = {
        EchoPodButton(
            text = stringResource(R.string.action_subscribed),
            onClick = { onEvent(PodcastDetailEvent.SubscribedClicked) },
            variant = ButtonVariant.Tonal,
            leadingIcon = R.drawable.ic_check,
        )
    }
    val playLatest: @Composable (Modifier) -> Unit = { buttonModifier ->
        EchoPodButton(
            text = stringResource(R.string.podcast_play_latest),
            onClick = { latestEpisodeId?.let { onEvent(PodcastDetailEvent.PlayLatestClicked(it)) } },
            modifier = buttonModifier,
            leadingIcon = R.drawable.ic_play,
            enabled = latestEpisodeId != null,
        )
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (style == PodcastDetailStyle.Page) {
            subscribed()
            playLatest(Modifier.weight(1f))
        } else {
            playLatest(Modifier)
            subscribed()
            Spacer(Modifier.weight(1f))
            ShareButton(onClick = { onEvent(PodcastDetailEvent.ShareClicked) })
        }
    }
}

/**
 * 单集一行（PodcastDetail.dc.html）：元信息在上（新单集圆点 / "剩余 N 分" / "已播放"），标题在下，
 * 正在听时再加一条 140 宽的进度条；右侧 48 圆形播放键，正在听时实心雾青。
 *
 * 和 [com.echopod.core.designsystem.component.EpisodeListItem] 不同：没有封面（整页都是同一个节目），元信息和标题的上下顺序相反，
 * 所以单独写在节目详情里，不放进 designsystem。
 */
@Composable
internal fun PodcastEpisodeRow(
    item: PodcastEpisodeItem,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    showDivider: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    val inProgress = item.remainingMinutes != null
    Column(modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.isNew) {
                        Box(
                            Modifier
                                .size(7.dp)
                                .background(colors.updateDot, CircleShape),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = episodeMetaText(item),
                        style = if (inProgress) {
                            MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                        } else {
                            MaterialTheme.typography.bodySmall
                        },
                        color = if (inProgress) colors.brand else colors.textSecondary,
                        maxLines = 1,
                    )
                }
                Text(
                    text = item.title,
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = if (item.isPlayed) FontWeight.Medium else FontWeight.SemiBold,
                        lineHeight = EpisodeTitleLineHeight,
                    ),
                    color = if (item.isPlayed) colors.textSecondary else colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                item.listenProgress?.let { progress ->
                    EchoPodProgressBar(
                        progress = progress,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .width(ProgressWidth),
                        height = 3.dp,
                    )
                }
            }
            EpisodeRowPlayButton(inProgress = inProgress, played = item.isPlayed, onClick = onPlay)
        }
        if (showDivider) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.divider),
            )
        }
    }
}

/** "2 小时前 · 48 分钟""11月17日 · 剩余 21 分""11月3日 · 已播放"。时长未知（0）时只显示时间。 */
@Composable
private fun episodeMetaText(item: PodcastEpisodeItem): String {
    val published = relativeTimeText(item.published)
    val second = when {
        item.remainingMinutes != null -> stringResource(R.string.home_episode_remaining, item.remainingMinutes)
        item.isPlayed -> stringResource(R.string.podcast_episode_played)
        item.durationMinutes > 0 -> durationText(item.durationMinutes)
        else -> return published
    }
    return stringResource(R.string.podcast_episode_meta, published, second)
}

@Composable
private fun EpisodeRowPlayButton(inProgress: Boolean, played: Boolean, onClick: () -> Unit) {
    val colors = EchoPodTheme.colors
    val shape = Modifier
        .size(48.dp)
        .then(
            if (inProgress) Modifier.background(colors.brand, CircleShape)
            else Modifier.border(1.5.dp, colors.outline, CircleShape),
        )
    IconButton(onClick = onClick, modifier = shape) {
        Icon(
            painter = painterResource(R.drawable.ic_play),
            contentDescription = stringResource(
                when {
                    inProgress -> R.string.player_resume
                    played -> R.string.player_replay
                    else -> R.string.player_play
                },
            ),
            modifier = Modifier.size(18.dp),
            tint = when {
                inProgress -> colors.onBrand
                played -> colors.textSecondary
                else -> colors.textPrimary
            },
        )
    }
}

@Composable
private fun frequencyText(frequency: UpdateFrequency): String = stringResource(
    when (frequency) {
        UpdateFrequency.Daily -> R.string.podcast_frequency_daily
        UpdateFrequency.Weekly -> R.string.podcast_frequency_weekly
        UpdateFrequency.Biweekly -> R.string.podcast_frequency_biweekly
        UpdateFrequency.Monthly -> R.string.podcast_frequency_monthly
        UpdateFrequency.Irregular -> R.string.podcast_frequency_irregular
    },
)

@Composable
private fun PodcastNotFound(showBack: Boolean, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.podcast_not_found_title),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
        )
        Text(
            text = stringResource(R.string.podcast_not_found_message),
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        if (showBack) {
            EchoPodButton(
                text = stringResource(R.string.action_back),
                onClick = onBack,
                modifier = Modifier.padding(top = 16.dp),
                variant = ButtonVariant.Text,
            )
        }
    }
}

/** 取消订阅确认框。颜色全部从令牌传入，不用 M3 默认的 surfaceContainerHigh / primary。 */
@Composable
private fun UnsubscribeDialog(title: String, onEvent: (PodcastDetailEvent) -> Unit) {
    val colors = EchoPodTheme.colors
    val dismiss = { onEvent(PodcastDetailEvent.UnsubscribeDismissed) }
    AlertDialog(
        onDismissRequest = dismiss,
        confirmButton = {
            EchoPodButton(
                text = stringResource(R.string.podcast_unsubscribe_confirm),
                onClick = { onEvent(PodcastDetailEvent.UnsubscribeConfirmed) },
                variant = ButtonVariant.Text,
            )
        },
        dismissButton = {
            EchoPodButton(text = stringResource(R.string.action_cancel), onClick = dismiss, variant = ButtonVariant.Text)
        },
        title = { Text(stringResource(R.string.podcast_unsubscribe_title, title)) },
        text = { Text(stringResource(R.string.podcast_unsubscribe_message)) },
        shape = RoundedCornerShape(24.dp),
        containerColor = colors.card,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
    )
}
```

和设计稿的对照与取舍：

| 设计稿 | 实现 |
|---|---|
| 顶栏返回、分享、更多 | 返回、分享；"更多"没有菜单项，不画 |
| 116 封面 + 22 Bold 标题 / 14 主播 / 12 元信息 | 一致；封面圆角 14，传入 `artworkUrl` |
| 简介两行，"展开"接在第二行末尾 | 两行，"展开 / 收起"在下一行（设计决定 14） |
| "已订阅"（brandContainer）+"播放最新一集"（brand，撑满） | 一致，用 `EchoPodButton` 的 `Tonal` / `Brand` |
| 全部 / 未播放 / 已下载 + 搜索 + 排序 | 全部 / 未播放（计划决定 10、11） |
| 单集行：元信息在上、标题在下、48 圆形播放键，正在听时实心 | 一致；行间 1dp `divider` |
| 栏内（FoldListDetail）：88 封面横排、按钮高 44 | 88 封面横排；按钮保持 48 高（触控区规范） |

### 5.3 两个宿主

**文件**：`presentation/feature/podcast/PodcastDetailRoute.kt`

```kotlin
package com.echopod.presentation.feature.podcast

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme

/**
 * 节目详情的单独页面（NavHost 目的地 `PodcastRoute`，Compact / Medium 从首页进入）。
 *
 * 函数不叫 `PodcastRoute`：那是 navigation 包里的路由类名，同名时 NavHost 里构造路由和调用页面容易混。
 *
 * @param onBack 返回上一页：顶栏返回键、找不到节目时的"返回"、取消订阅完成后。
 */
@Composable
fun PodcastDetailRoute(
    viewModel: PodcastDetailViewModel,
    onBack: () -> Unit,
    horizontalPadding: Dp,
    bottomExtraPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PodcastDetailContent(
        state = state,
        onEvent = rememberHostEventHandler(state, viewModel, onBack),
        modifier = modifier
            .fillMaxSize()
            .background(EchoPodTheme.colors.background),
        style = PodcastDetailStyle.Page,
        navigation = PodcastDetailNavigation.Back,
        horizontalPadding = horizontalPadding,
        bottomPadding = bottomExtraPadding,
    )
}

/**
 * 嵌在栏里的节目详情（首页 Expanded 右栏；周三、周四的订阅页也用）。背景、分隔线、迷你播放器由宿主栏负责。
 *
 * @param onClose 关闭按钮、取消订阅完成后：宿主回到列表 / "最新更新"。
 */
@Composable
fun PodcastDetailPane(
    viewModel: PodcastDetailViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    navigation: PodcastDetailNavigation = PodcastDetailNavigation.Close,
    bottomPadding: Dp = 0.dp,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PodcastDetailContent(
        state = state,
        onEvent = rememberHostEventHandler(state, viewModel, onClose),
        modifier = modifier,
        style = PodcastDetailStyle.Pane,
        navigation = navigation,
        horizontalPadding = 20.dp,
        bottomPadding = bottomPadding,
    )
}

/**
 * 两种宿主共用的事件分发：返回 / 关闭、分享在这里处理，播放和单集详情（第 5–6 周）暂不处理，其余交给 ViewModel。
 * 取消订阅写库完成（[PodcastDetailUiState.isClosed]）后调用 [onClose]。
 */
@Composable
private fun rememberHostEventHandler(
    state: PodcastDetailUiState,
    viewModel: PodcastDetailViewModel,
    onClose: () -> Unit,
): (PodcastDetailEvent) -> Unit {
    val context = LocalContext.current
    val shareTitle = stringResource(R.string.podcast_share_title)
    val currentOnClose by rememberUpdatedState(onClose)
    val header by rememberUpdatedState(state.header)

    LaunchedEffect(state.isClosed) {
        if (state.isClosed) currentOnClose()
    }
    return { event ->
        when (event) {
            PodcastDetailEvent.BackClicked -> currentOnClose()
            PodcastDetailEvent.ShareClicked -> header?.let { context.shareFeed(it, shareTitle) }
            is PodcastDetailEvent.PlayLatestClicked,
            is PodcastDetailEvent.EpisodeClicked,
            is PodcastDetailEvent.PlayEpisodeClicked -> Unit
            else -> viewModel.onEvent(event)
        }
    }
}

/** 系统分享面板：节目名 + RSS 地址（别人可以直接导入）。 */
private fun Context.shareFeed(header: PodcastHeader, chooserTitle: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, header.title)
        putExtra(Intent.EXTRA_TEXT, "${header.title}\n${header.feedUrl}")
    }
    startActivity(Intent.createChooser(send, chooserTitle))
}
```

---

## Step 6：导航与外壳

### 6.1 路由

**文件**：`presentation/navigation/TopLevelDestination.kt`。四个一级路由后面、`enum class TopLevelDestination` 前面加：

```kotlin
// ---- 二级页面 ----

/**
 * 节目详情。首页 Compact / Medium 点订阅进入；首页 Expanded 在右栏打开，不走路由（week-04-plan §1.3 决定 9）。
 * 不嵌在任何一级页面的导航图下，所以显示时 [EchoPodAppState.isTopLevelDestination] 为 false，Compact 隐藏底部栏。
 */
@Serializable
data class PodcastRoute(val podcastId: String)
```

### 6.2 `EchoPodAppState`

**文件**：`presentation/navigation/EchoPodAppState.kt`。完整内容：

```kotlin
package com.echopod.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.echopod.core.adaptive.NavigationLayout
import com.echopod.core.adaptive.rememberNavigationLayout

/**
 * 应用外壳的「导航 UI 逻辑」状态持有者。
 *
 * 为什么不是 ViewModel：这里只有纯 UI 逻辑（当前在哪个 Tab、怎么切 Tab、用哪种导航形态），
 * 没有业务数据。NavController 本身就是导航状态的唯一真相，并且会随 rememberSaveable
 * 在配置变更（折叠/展开、旋转）后自动恢复；在 ViewModel 里再存一份当前 Tab 反而会产生
 * 两个数据源、出现不一致。业务相关的外壳状态（导入弹窗、迷你播放器）交给 MainShellViewModel（Step 7）。
 *
 * @property navController 应用唯一的 NavController。
 * @property navigationLayout 当前窗口宽度对应的导航形态（底部栏 / Medium Rail / Expanded Rail）。
 */
@Stable
class EchoPodAppState(
    val navController: NavHostController,
    val navigationLayout: NavigationLayout,
) {

    /** 一级页面列表，顺序即导航项显示顺序。 */
    val topLevelDestinations: List<TopLevelDestination> = TopLevelDestination.entries

    /**
     * 当前所属的一级页面；返回栈尚未建立时为 null。
     *
     * 在二级页（节目详情，不嵌在任何一级页面的导航图下）时取它下面那一页：从首页打开节目详情，"首页"仍保持选中。
     *
     * 只往下看一层：`NavController.currentBackStack` 是受限 API（lint RestrictedApi 报错），不能遍历整个返回栈。
     * 本周二级页只有一层；第 6 周"节目详情 → 单集详情"出现两层时，改成每个 Tab 一个嵌套导航图，用 hierarchy 判断。
     */
    val currentTopLevelDestination: TopLevelDestination?
        @Composable get() {
            val backStackEntry by navController.currentBackStackEntryAsState()
            backStackEntry ?: return null
            return currentTopLevelDestinationNow()
        }

    /** 当前是否在一级页面。二级页（节目详情等）为 false，Compact 隐藏底部导航栏（路线图 §3.2）。返回栈尚未建立时为 true。 */
    val isTopLevelDestination: Boolean
        @Composable get() {
            val backStackEntry by navController.currentBackStackEntryAsState()
            val destination = backStackEntry?.destination ?: return true
            return destination.isTopLevel()
        }

    /** 打开节目详情（单独页面）。 */
    fun navigateToPodcast(podcastId: String) {
        navController.navigate(PodcastRoute(podcastId))
    }

    /**
     * 关闭 [entry] 对应的页面。只有它还在栈顶时才出栈：连点返回、取消订阅完成后的自动返回撞在一起时，
     * 不会把下面的首页也弹掉。
     */
    fun popBackStackFrom(entry: NavBackStackEntry) {
        if (navController.currentBackStackEntry?.id == entry.id) navController.popBackStack()
    }

    /**
     * 切换到指定一级页面，使用官方「多返回栈」配置：
     * - popUpTo(起始页) + saveState：离开当前 Tab 时保存它的返回栈与页面状态（含滚动位置）；
     * - launchSingleTop：重复点击同一个 Tab 不会叠加多个相同页面；
     * - restoreState：回到某个 Tab 时恢复之前保存的状态。
     */
    fun navigateToTopLevel(destination: TopLevelDestination) {
        // 在二级页上点当前所属的 Tab（Rail 一直可见）：回到这个 Tab 的一级页面
        val current = currentTopLevelDestinationNow()
        val onSecondary = navController.currentDestination?.isTopLevel() == false
        if (onSecondary && current == destination) {
            navController.popBackStack(destination.route, inclusive = false)
            return
        }
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }
}

/** 当前页所属的一级页面：当前页本身，或（在二级页时）它下面那一页。 */
private fun EchoPodAppState.currentTopLevelDestinationNow(): TopLevelDestination? =
    navController.currentDestination?.topLevel()
        ?: navController.previousBackStackEntry?.destination?.topLevel()

private fun NavDestination.topLevel(): TopLevelDestination? =
    TopLevelDestination.entries.firstOrNull { topLevel -> hierarchy.any { it.hasRoute(topLevel.route::class) } }

private fun NavDestination.isTopLevel(): Boolean = topLevel() != null

/**
 * 创建并记住 [EchoPodAppState]。
 *
 * navigationLayout 随窗口宽度变化时会生成新的 EchoPodAppState，但 navController
 * 是同一个实例，因此导航返回栈与各 Tab 的状态不受影响。
 */
@Composable
fun rememberEchoPodAppState(
    navController: NavHostController = rememberNavController(),
    navigationLayout: NavigationLayout = rememberNavigationLayout(),
): EchoPodAppState = remember(navController, navigationLayout) {
    EchoPodAppState(navController, navigationLayout)
}
```

试写时第一版用 `navController.currentBackStack`（`StateFlow<List<NavBackStackEntry>>`）从栈顶往下找一级页面。它能编译，但 `lintDebug` 报 `RestrictedApi` 错误：这个属性只允许 Navigation 库内部用。现在的写法只用公开 API，代价是只能往下看一层（设计决定 12）。

### 6.3 `EchoPodNavHost`

**文件**：`presentation/navigation/EchoPodNavHost.kt`。

1. import 加：

   ```kotlin
   import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
   import androidx.navigation.toRoute
   import com.echopod.presentation.feature.podcast.PodcastDetailRoute
   import com.echopod.presentation.feature.podcast.PodcastDetailViewModel
   ```

2. `TopLevelFadeMillis` 后面加动画时长和默认的 ViewModel 获取方式：

   ```kotlin
   /** Quiet Paper 动效规范：页面切换 300ms。二级页从右侧推入、返回时向右退出。 */
   private const val PageSlideMillis = 300

   /**
    * 获取节目详情 ViewModel 的默认方式：Hilt 辅助注入，[podcastId] 作为参数。
    * `key` 让同一个宿主（例如首页 Expanded 右栏）里不同节目各有自己的实例。
    */
   val defaultPodcastDetailViewModel: @Composable (String) -> PodcastDetailViewModel = { podcastId ->
       hiltViewModel<PodcastDetailViewModel, PodcastDetailViewModel.Factory>(key = "podcast:$podcastId") { factory ->
           factory.create(podcastId)
       }
   }
   ```

3. `EchoPodNavHost` 加参数（KDoc 同步加一行 `@param podcastDetailViewModel 获取节目详情 ViewModel；UI 测试里替换为手动构造的实例。`）：

   ```kotlin
       paneMiniPlayer: (@Composable (Modifier) -> Unit)? = null,
       podcastDetailViewModel: @Composable (String) -> PodcastDetailViewModel = defaultPodcastDetailViewModel,
       modifier: Modifier = Modifier,
   ```

4. 首页目的地多传两个参数：

   ```kotlin
                   onOpenDiscover = { appState.navigateToTopLevel(TopLevelDestination.DISCOVER) },
                   onOpenPodcast = appState::navigateToPodcast,
                   podcastDetailViewModel = podcastDetailViewModel,
   ```

5. `composable<DiscoverRoute>` 前面注册节目详情：

   ```kotlin
           composable<PodcastRoute>(
               enterTransition = { slideIntoContainer(SlideDirection.Start, tween(PageSlideMillis)) },
               popExitTransition = { slideOutOfContainer(SlideDirection.End, tween(PageSlideMillis)) },
           ) { entry ->
               val podcastId = entry.toRoute<PodcastRoute>().podcastId
               PodcastDetailRoute(
                   viewModel = podcastDetailViewModel(podcastId),
                   onBack = { appState.popBackStackFrom(entry) },
                   horizontalPadding = horizontalPadding,
                   // Expanded 没有悬浮迷你播放器（它在首页右栏里），不需要留白
                   bottomExtraPadding = if (layout == NavigationLayout.ExpandedRail) 0.dp else bottomExtraPadding,
               )
           }
   ```

   只覆盖进入和返回退出两个方向：首页退场、返回时首页入场仍用 NavHost 默认的 200ms 淡入淡出。

### 6.4 外壳隐藏底部栏

**文件**：`presentation/shell/EchoPodAppShell.kt`。

1. KDoc 的 `@param onImportClick` 后面加：

   ```kotlin
    * @param showNavigationBar 是否显示底部导航栏（只影响 BottomBar 形态）：二级页面隐藏（路线图 §3.2）。
    *   隐藏时内容区不再消费导航栏 insets，页面自己在底部避开手势条。
   ```

2. 参数（`modifier` 后面）：`showNavigationBar: Boolean = true,`

3. `Column` 里：

   ```kotlin
           Column(Modifier.weight(1f)) {
               val bottomBarVisible = navigationLayout == NavigationLayout.BottomBar && showNavigationBar
               Box(Modifier.weight(1f).then(contentAreaModifier(navigationLayout, bottomBarVisible))) {
                   content()                         // ← NavHost 始终在同一个调用位置
                   miniPlayer(navigationLayout)      // Compact/Medium 下悬浮在内容底部
               }
               if (bottomBarVisible) {
                   EchoPodNavigationBar(items, selectedIndex, onItemClick)
               }
           }
   ```

4. `contentAreaModifier` 多一个参数，BottomBar 分支：

   ```kotlin
   private fun contentAreaModifier(navigationLayout: NavigationLayout, bottomBarVisible: Boolean): Modifier = when (navigationLayout) {
       // 底部手势条已由 EchoPodNavigationBar 处理；二级页隐藏底部栏时由页面自己处理
       NavigationLayout.BottomBar ->
           if (bottomBarVisible) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier
   ```

   `content()` 仍在同一个调用位置，底部栏隐藏 / 显示不会重建 NavHost。迷你播放器用的 `MiniPlayerInsets` 会自动加上手势条高度（之前被消费所以是 0）。

### 6.5 `EchoPodApp`

**文件**：`presentation/shell/EchoPodApp.kt`。

1. import 加 `com.echopod.presentation.feature.podcast.PodcastDetailViewModel`、`com.echopod.presentation.navigation.defaultPodcastDetailViewModel`；KDoc 加一句"[podcastDetailViewModel] 在节目详情页或首页 Expanded 右栏里调用，参数是节目 id。"
2. 参数：

   ```kotlin
       importViewModel: @Composable () -> ImportViewModel = { hiltViewModel() },
       podcastDetailViewModel: @Composable (String) -> PodcastDetailViewModel = defaultPodcastDetailViewModel,
   ```

3. `EchoPodAppShell(...)` 里 `onImportClick` 后面加 `showNavigationBar = appState.isTopLevelDestination,`；`EchoPodNavHost(...)` 里 `homeViewModel` 后面加 `podcastDetailViewModel = podcastDetailViewModel,`。

---

## Step 7：首页接入

### 7.1 `PodcastGridItem` 显示封面图

**文件**：`core/designsystem/component/PodcastGridItem.kt`。KDoc 加 `@param artworkUrl 封面图地址，传给 [PodcastCover]；为 null 或加载失败时显示占位封面。`；参数末尾加 `artworkUrl: String? = null,`；`PodcastCover(...)` 里加 `artworkUrl = artworkUrl,`。

### 7.2 状态与事件

**文件**：`presentation/feature/home/HomeUiState.kt`。

1. `HomeUiState` 加字段（KDoc 加 `@param selectedPodcastId Expanded 右栏正在显示的节目详情；null 时右栏显示"最新更新"。Compact / Medium 不用。`）：

   ```kotlin
       val refreshMessage: UiMessage? = null,
       val selectedPodcastId: String? = null,
   ```

2. `HomeSubscription` 加 `val artworkUrl: String? = null,`。

3. `PodcastClicked` 的 KDoc 和新事件：

   ```kotlin
       /**
        * 点"我的订阅"里的某个节目：Compact / Medium 由 HomeRoute 打开节目详情页；
        * Expanded 由 [HomeViewModel] 记下选中的节目，右栏换成节目详情。
        */
       data class PodcastClicked(val podcastId: String) : HomeEvent

       /** Expanded 右栏节目详情的关闭按钮（或在详情里取消订阅后）：右栏回到"最新更新"。 */
       data object PodcastPaneClosed : HomeEvent
   ```

**文件**：`presentation/feature/home/HomeUiStateMapper.kt`：

```kotlin
        subscriptions = subscriptions.map { HomeSubscription(it.id, it.title, it.hasNewEpisodes, it.artworkUrl) },
```

**文件**：`HomeScreen.kt`（Compact 横排）、`HomeWideComponents.kt`（`SubscriptionGrid`）：两处 `PodcastGridItem(...)` 都加 `artworkUrl = podcast.artworkUrl,`。

### 7.3 `HomeViewModel`

**文件**：`presentation/feature/home/HomeViewModel.kt`。

1. 类 KDoc 里"不需要 SavedStateHandle"那句换成：

   ```kotlin
    * [savedStateHandle] 只存 Expanded 右栏选中的节目（第 4 周）：折叠再展开、进程重建后右栏还是那个节目。
    * 滚动位置由 `rememberLazyListState` 保存。
   ```

2. 构造参数末尾加 `private val savedStateHandle: SavedStateHandle,`（import `androidx.lifecycle.SavedStateHandle`）。`@HiltViewModel` 会自动提供，不用改 Hilt 模块。

3. `combine` 加第五个流：

   ```kotlin
               refresh,
               savedStateHandle.getStateFlow<String?>(KEY_SELECTED_PODCAST, null),
           ) { subscriptions, latest, continueListening, refresh, selectedPodcastId ->
               buildHomeUiState(subscriptions, latest, continueListening, clock.instant(), clock.zone).copy(
                   isRefreshing = refresh.isRefreshing,
                   refreshMessage = refresh.message,
                   selectedPodcastId = selectedPodcastId,
               )
   ```

4. `onEvent`：

   ```kotlin
       /** 首页 ViewModel 只处理刷新和 Expanded 右栏的选中；其余事件由 HomeRoute 转给外层。 */
       fun onEvent(event: HomeEvent) {
           when (event) {
               HomeEvent.Refresh -> refresh()
               HomeEvent.RefreshMessageShown -> refresh.update { it.copy(message = null) }
               is HomeEvent.PodcastClicked -> savedStateHandle[KEY_SELECTED_PODCAST] = event.podcastId
               HomeEvent.PodcastPaneClosed -> savedStateHandle[KEY_SELECTED_PODCAST] = null
               else -> Unit
           }
       }
   ```

5. `companion object` 加 `const val KEY_SELECTED_PODCAST = "selectedPodcastId"`。

### 7.4 `HomeRoute`

**文件**：`presentation/feature/home/HomeRoute.kt`。

1. import 加 `com.echopod.presentation.feature.podcast.PodcastDetailPane`、`com.echopod.presentation.feature.podcast.PodcastDetailViewModel`；KDoc 加：

   ```kotlin
    * @param onOpenPodcast Compact / Medium 点订阅：打开节目详情页。Expanded 不调用，改在右栏打开。
    * @param podcastDetailViewModel Expanded 右栏的节目详情 ViewModel（作用域是首页的返回栈条目）。
   ```

2. 参数（`onOpenDiscover` 后面）：

   ```kotlin
       onOpenPodcast: (String) -> Unit,
       podcastDetailViewModel: @Composable (String) -> PodcastDetailViewModel,
   ```

3. `when` 里：

   ```kotlin
                   HomeEvent.Refresh, HomeEvent.RefreshMessageShown, HomeEvent.PodcastPaneClosed -> viewModel.onEvent(event)
                   is HomeEvent.PodcastClicked ->
                       if (layout == NavigationLayout.ExpandedRail) viewModel.onEvent(event) else onOpenPodcast(event.podcastId)
                   // 单集详情与播放（第 5–6 周）、下载（第 8 周）的目标页还不存在
                   is HomeEvent.EpisodeClicked,
                   is HomeEvent.DownloadClicked,
                   is HomeEvent.ContinueListeningClicked,
                   is HomeEvent.TogglePlayClicked,
                   is HomeEvent.PlayEpisodeClicked -> Unit
   ```

4. `HomeScreen(...)` 末尾传右栏插槽：

   ```kotlin
           bookHinge = bookHinge,
           podcastPane = { podcastId, bottomPadding ->
               PodcastDetailPane(
                   viewModel = podcastDetailViewModel(podcastId),
                   onClose = { viewModel.onEvent(HomeEvent.PodcastPaneClosed) },
                   bottomPadding = bottomPadding,
               )
           },
   ```

   `HomeScreen` 保持无状态：它只拿到一个插槽，不知道 ViewModel 的存在，`HomeScreenTest` 不用改。

### 7.5 `HomeScreen` / `HomeTwoPane`

**文件**：`presentation/feature/home/HomeScreen.kt`。参数末尾加 `podcastPane: (@Composable (podcastId: String, bottomPadding: Dp) -> Unit)? = null,`，原样传给 `HomeTwoPane(... podcastPane = podcastPane)`。

**文件**：`presentation/feature/home/HomeTwoPane.kt`。

1. import 加 `androidx.compose.animation.Crossfade`、`androidx.compose.animation.core.tween`；常量加：

   ```kotlin
   /** 右栏在"最新更新"和节目详情之间切换：页面切换 300ms。 */
   private const val PaneSwitchMillis = 300
   ```

2. `HomeTwoPane` 参数末尾加同样的 `podcastPane`；KDoc 加一句"点左栏的订阅时右栏换成节目详情（[podcastPane]，第 4 周），关闭后回到"最新更新"。"。

3. 原来调用 `LatestEpisodesPane(...)` 的地方换成：

   ```kotlin
               DetailPaneSurface(
                   miniPlayer = paneMiniPlayer,
                   modifier = Modifier
                       .weight(1f)
                       .fillMaxHeight(),
               ) {
                   val selected = state.selectedPodcastId.takeIf { podcastPane != null }
                   Crossfade(targetState = selected, animationSpec = tween(PaneSwitchMillis), label = "homePane") { podcastId ->
                       if (podcastId != null && podcastPane != null) {
                           podcastPane(podcastId, PaneMiniPlayerMargin + paneBottomPadding)
                       } else {
                           LatestEpisodesList(
                               state = state,
                               paneState = paneState,
                               onEvent = onEvent,
                               bottomPadding = paneBottomPadding,
                           )
                       }
                   }
               }
   ```

4. 原 `LatestEpisodesPane` 拆成两个函数：外壳（`card` 底、分隔线、迷你播放器）和列表本身。`LatestEpisodesList` 的 `LazyColumn` 内容和原来完全一样：

   ```kotlin
   /**
    * 右栏的外壳：`card` 底、左侧 1dp `outline` 分隔线，底部 [miniPlayer] 悬浮在内容上。
    * 内容是"最新更新"或节目详情，两者都要自己在底部留出迷你播放器的高度。
    */
   @Composable
   private fun DetailPaneSurface(
       miniPlayer: (@Composable (Modifier) -> Unit)?,
       modifier: Modifier = Modifier,
       content: @Composable () -> Unit,
   ) {
       val colors = EchoPodTheme.colors
       Box(
           modifier
               .background(colors.card)
               .drawBehind {
                   val x = 0.5.dp.toPx()
                   drawLine(
                       colors.outline,
                       Offset(x, 0f),
                       Offset(x, size.height),
                       strokeWidth = 1.dp.toPx()
                   )
               },
       ) {
           content()
           miniPlayer?.invoke(
               Modifier
                   .align(Alignment.BottomCenter)
                   .padding(PaneMiniPlayerMargin),
           )
       }
   }

   /** 右栏"最新更新"：标题右侧"3 集未听"+ 单集列表（新单集圆点、描边播放键、行间分隔线），底部留出 [bottomPadding]。 */
   @Composable
   private fun LatestEpisodesList(
       state: HomeUiState,
       paneState: LazyListState,
       onEvent: (HomeEvent) -> Unit,
       bottomPadding: Dp,
   ) {
       val colors = EchoPodTheme.colors
       LazyColumn(
           state = paneState,
           // …原 LatestEpisodesPane 里 LazyColumn 的参数和内容，不变…
       )
   }
   ```

   `paneState` 仍在 `HomeScreen` 里创建：打开详情再关闭，"最新更新"的滚动位置还在。

---

## Step 8：测试

### 8.1 JVM（11 个）

**`PodcastDetailUseCasesTest`（新建，4 个）**：`app/src/test/java/com/echopod/domain/podcast/usecase/PodcastDetailUseCasesTest.kt`

```kotlin
package com.echopod.domain.podcast.usecase

import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.data.podcast.SampleLibrary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/**
 * 节目详情的四个 UseCase，各一个测试。样本里"代码与咖啡"有 4 集：
 * #142（新单集，没听过）、#141（听到一半）、#140、#139（已听完）。
 */
class PodcastDetailUseCasesTest {

    private val now = Instant.parse("2026-11-24T02:00:00Z")
    private val repo = FakePodcastRepository(SampleLibrary(now))

    @Test
    fun observePodcast_unsubscribedOrUnknown_emitsNull() = runTest {
        val observe = ObservePodcastUseCase(repo)

        assertEquals("代码与咖啡", observe("coffee-code").first()?.title)
        assertNull(observe("no-such-podcast").first())
    }

    @Test
    fun observeEpisodes_onlyThisPodcast_newestFirst() = runTest {
        val episodes = ObserveEpisodesUseCase(repo)("coffee-code").first()

        assertEquals(listOf(142, 141, 140, 139), episodes.map { it.number })
    }

    @Test
    fun markViewed_returnsNewEpisodes_thenClearsDot() = runTest {
        val markViewed = MarkPodcastViewedUseCase(repo, repo, Clock.fixed(now, ZoneOffset.UTC))

        val newIds = markViewed("coffee-code")

        assertEquals(setOf("coffee-code-142"), newIds)
        val podcast = repo.observePodcast("coffee-code").first()!!
        assertFalse(podcast.hasNewEpisodes)
        assertEquals(0, podcast.unplayedCount)
        // 第二次打开：已经没有新单集
        assertTrue(markViewed("coffee-code").isEmpty())
    }

    @Test
    fun unsubscribe_removesFromSubscriptions_keepsEpisodes() = runTest {
        UnsubscribeUseCase(repo)("coffee-code")

        assertTrue(repo.observeSubscriptions().first().none { it.id == "coffee-code" })
        assertEquals(4, repo.observeEpisodes("coffee-code").first().size)
    }
}
```

**`PodcastDetailViewModelTest`（新建，6 个）**：`app/src/test/java/com/echopod/presentation/feature/podcast/PodcastDetailViewModelTest.kt`

```kotlin
package com.echopod.presentation.feature.podcast

import androidx.lifecycle.SavedStateHandle
import com.echopod.core.common.time.RelativeTime
import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.data.podcast.SampleLibrary
import com.echopod.domain.podcast.model.EpisodeFilter
import com.echopod.domain.podcast.model.UpdateFrequency
import com.echopod.domain.podcast.usecase.MarkPodcastViewedUseCase
import com.echopod.domain.podcast.usecase.ObserveEpisodesUseCase
import com.echopod.domain.podcast.usecase.ObservePodcastUseCase
import com.echopod.domain.podcast.usecase.UnsubscribeUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/**
 * 节目详情 ViewModel：样本"代码与咖啡"（#142 新单集、#141 听到一半、#140、#139 已听完）+ 固定时钟。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PodcastDetailViewModelTest {

    private val now = Instant.parse("2026-11-24T02:00:00Z")
    private val clock = Clock.fixed(now, ZoneId.of("Asia/Shanghai"))
    private val repo = FakePodcastRepository(SampleLibrary(now))

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        podcastId: String = "coffee-code",
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
    ) = PodcastDetailViewModel(
        podcastId = podcastId,
        savedStateHandle = savedStateHandle,
        observePodcast = ObservePodcastUseCase(repo),
        observeEpisodes = ObserveEpisodesUseCase(repo),
        markPodcastViewed = MarkPodcastViewedUseCase(repo, repo, clock),
        unsubscribe = UnsubscribeUseCase(repo),
        clock = clock,
    )

    private fun TestScope.collect(viewModel: PodcastDetailViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    @Test
    fun initialState_headerAndEpisodes_newDotKept_podcastMarkedViewed() = runTest {
        val viewModel = createViewModel()
        collect(viewModel)

        val state = viewModel.uiState.value
        val header = state.header!!
        assertEquals("代码与咖啡", header.title)
        assertEquals("科技", header.category)
        assertEquals(142, header.episodeCount)
        assertEquals(UpdateFrequency.Weekly, header.updateFrequency)
        assertEquals("coffee-code-142", state.latestEpisodeId)

        val (e142, e141, _, e139) = state.episodes
        assertTrue(e142.isNew)
        assertEquals(RelativeTime.HoursAgo(2), e142.published)
        assertEquals(21, e141.remainingMinutes)
        assertFalse(e141.isNew)
        assertTrue(e139.isPlayed)
        // 已经记为"已查看"：首页的更新圆点会消失，但这次浏览里 #142 的圆点还在
        assertFalse(repo.observePodcast("coffee-code").first()!!.hasNewEpisodes)
    }

    @Test
    fun filterUnplayed_hidesPlayedEpisodes_latestUnchanged() = runTest {
        val viewModel = createViewModel()
        collect(viewModel)

        viewModel.onEvent(PodcastDetailEvent.FilterSelected(EpisodeFilter.Unplayed))

        val state = viewModel.uiState.value
        assertEquals(EpisodeFilter.Unplayed, state.filter)
        assertEquals(listOf("coffee-code-142", "coffee-code-141", "coffee-code-140"), state.episodes.map { it.episodeId })
        assertEquals("coffee-code-142", state.latestEpisodeId)
    }

    @Test
    fun descriptionToggled_expandsAndCollapses() = runTest {
        val viewModel = createViewModel()
        collect(viewModel)

        viewModel.onEvent(PodcastDetailEvent.DescriptionToggled)
        assertTrue(viewModel.uiState.value.isDescriptionExpanded)

        viewModel.onEvent(PodcastDetailEvent.DescriptionToggled)
        assertFalse(viewModel.uiState.value.isDescriptionExpanded)
    }

    @Test
    fun unsubscribe_confirmFlow_closesWithoutShowingNotFound() = runTest {
        val viewModel = createViewModel()
        collect(viewModel)

        viewModel.onEvent(PodcastDetailEvent.SubscribedClicked)
        assertTrue(viewModel.uiState.value.isUnsubscribeDialogVisible)
        viewModel.onEvent(PodcastDetailEvent.UnsubscribeDismissed)
        assertFalse(viewModel.uiState.value.isUnsubscribeDialogVisible)
        assertTrue(repo.observeSubscriptions().first().any { it.id == "coffee-code" })

        viewModel.onEvent(PodcastDetailEvent.SubscribedClicked)
        viewModel.onEvent(PodcastDetailEvent.UnsubscribeConfirmed)

        val state = viewModel.uiState.value
        assertTrue(state.isClosed)
        assertFalse(state.isUnsubscribeDialogVisible)
        assertFalse(state.isNotFound)   // 关闭动画期间仍显示节目
        assertTrue(repo.observeSubscriptions().first().none { it.id == "coffee-code" })
    }

    @Test
    fun unknownPodcast_isNotFound() = runTest {
        val viewModel = createViewModel(podcastId = "no-such-podcast")
        collect(viewModel)

        val state = viewModel.uiState.value
        assertTrue(state.isNotFound)
        assertNull(state.latestEpisodeId)
    }

    @Test
    fun recreatedFromSavedState_restoresFilterAndDots_withoutMarkingAgain() = runTest {
        val savedState = SavedStateHandle(
            mapOf("filter" to EpisodeFilter.Unplayed, "newEpisodeIds" to arrayListOf("coffee-code-142")),
        )
        val viewModel = createViewModel(savedStateHandle = savedState)
        collect(viewModel)

        val state = viewModel.uiState.value
        assertEquals(EpisodeFilter.Unplayed, state.filter)
        assertTrue(state.episodes.first().isNew)
        // 新单集 id 已经在 SavedStateHandle 里，说明之前标记过，这次不再标记
        assertTrue(repo.observePodcast("coffee-code").first()!!.hasNewEpisodes)
    }
}
```

辅助注入的 ViewModel 在测试里直接调构造函数，`@Assisted` 参数就是普通参数。

**`HomeViewModelTest`（修改，+1 个）**：`createViewModel` 加参数 `savedStateHandle: SavedStateHandle = SavedStateHandle(),` 并传给构造函数（import `androidx.lifecycle.SavedStateHandle`），类末尾加：

```kotlin
    @Test
    fun podcastClicked_selectsPaneAndSurvivesRecreation_closeClears() = runTest {
        val savedState = SavedStateHandle()
        val viewModel = createViewModel(savedStateHandle = savedState)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.onEvent(HomeEvent.PodcastClicked("night-radio"))
        assertEquals("night-radio", viewModel.uiState.value.selectedPodcastId)

        // 进程重建：同一个 SavedStateHandle 交给新的 ViewModel，右栏还是这个节目
        val recreated = createViewModel(savedStateHandle = savedState)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { recreated.uiState.collect {} }
        assertEquals("night-radio", recreated.uiState.value.selectedPodcastId)

        recreated.onEvent(HomeEvent.PodcastPaneClosed)
        assertNull(recreated.uiState.value.selectedPodcastId)
    }
```

**两个手写的假仓库（数量不变）**：接口多了三个方法，`RefreshSubscriptionsUseCaseTest.FakeRepository` 和 `ImportViewModelTest.ControllableRepository` 都要补上（import 已有）：

```kotlin
        // RefreshSubscriptionsUseCaseTest
        override fun observePodcast(podcastId: String): Flow<Podcast?> = error("不应该调用")
        override suspend fun markViewed(podcastId: String, at: Instant) = error("不应该调用")
        override suspend fun unsubscribe(podcastId: String) = error("不应该调用")

        // ImportViewModelTest
        override fun observePodcast(podcastId: String): Flow<Podcast?> = emptyFlow()
        override suspend fun markViewed(podcastId: String, at: Instant) = error("导入不打开详情")
        override suspend fun unsubscribe(podcastId: String) = error("导入不取消订阅")
```

`HomeViewModelTest`、`ImportUseCasesTest` 用的是 `object : PodcastRepository by repo`，委托会自动带上新方法，不用改。

### 8.2 设备（9 个）

**`PodcastDaoTest`（+2 个）**：import 加 `PlaybackProgressEntity`、`assertFalse`、`assertNull`，`setSubscribed_false_hidesPodcast` 前面加：

```kotlin
    @Test
    fun observeSubscribedById_unsubscribedOrUnknown_emitsNull() = runTest {
        podcastDao.upsert(podcast("a", subscribed = true))
        assertEquals("a", podcastDao.observeSubscribedById("a").first()?.podcast?.id)

        podcastDao.setSubscribed("a", subscribed = false)

        assertNull(podcastDao.observeSubscribedById("a").first())
        assertNull(podcastDao.observeSubscribedById("x").first())
    }

    @Test
    fun markViewed_clearsDotAndUnplayedCount() = runTest {
        podcastDao.upsert(podcast("a", subscribed = true).copy(hasNewEpisodes = true))
        db.episodeDao().upsertAll(listOf(episode("a1", "a", 10), episode("a2", "a", 20), episode("a3", "a", 30)))
        // 听完的不算未听
        db.playbackProgressDao().upsert(PlaybackProgressEntity("a3", 60_000, isCompleted = true, lastPlayedAt = 1))
        assertEquals(2, podcastDao.observeSubscribedById("a").first()!!.unplayedCount)

        podcastDao.markViewed("a", viewedAt = 15)

        val viewed = podcastDao.observeSubscribedById("a").first()!!
        assertFalse(viewed.podcast.hasNewEpisodes)
        assertEquals(15L, viewed.podcast.lastViewedAt)
        assertEquals(1, viewed.unplayedCount)    // 只剩 15 之后发布、没听完的 a2
    }
```

**`EpisodeDaoTest`（+1 个）**：`deletePodcast_cascadesToEpisodesAndProgress` 前面加：

```kotlin
    @Test
    fun observeByPodcast_thisPodcastOnly_newestFirst_withProgress_evenIfUnsubscribed() = runTest {
        podcastDao.upsert(podcast("a", subscribed = false))
        podcastDao.upsert(podcast("b", subscribed = true))
        episodeDao.upsertAll(listOf(episode("a1", "a", 1), episode("a2", "a", 2), episode("b1", "b", 3)))
        db.playbackProgressDao().upsert(progress("a1", lastPlayedAt = 10))

        val episodes = episodeDao.observeByPodcast("a").first()

        assertEquals(listOf("a2", "a1"), episodes.map { it.episode.id })
        assertEquals(30_000L, episodes.last().progress?.positionMs)
        assertNull(episodes.first().progress)
    }
```

**`PodcastDetailScreenTest`（新建，5 个）**：`app/src/androidTest/java/com/echopod/presentation/feature/podcast/PodcastDetailScreenTest.kt`

```kotlin
package com.echopod.presentation.feature.podcast

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.echopod.R
import com.echopod.core.common.time.RelativeTime
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.domain.podcast.model.EpisodeFilter
import com.echopod.domain.podcast.model.UpdateFrequency
import com.echopod.testing.str
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 节目详情（无状态）：直接传状态，和设计稿 06-节目详情 的四集对照。 */
@RunWith(AndroidJUnit4::class)
class PodcastDetailScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val events = mutableListOf<PodcastDetailEvent>()

    private val sample = PodcastDetailUiState(
        isLoading = false,
        header = PodcastHeader(
            podcastId = "coffee-code",
            title = "代码与咖啡",
            author = "阿哲 & 小林",
            category = "科技",
            artworkUrl = null,
            feedUrl = "https://example.com/feed.xml",
            description = "两个 Android 工程师边喝咖啡边聊技术、职业与独立开发。不追热点，只聊真正踩过的坑。".repeat(3),
            episodeCount = 142,
            updateFrequency = UpdateFrequency.Weekly,
        ),
        episodes = listOf(
            item("e142", "#142 Compose 重组优化：我们踩过的五个坑", RelativeTime.HoursAgo(2), isNew = true),
            item("e141", "#141 Media3 后台播放，比想象中复杂", RelativeTime.Date(11, 17), remaining = 21),
            item("e139", "#139 Room 迁移踩坑实录", RelativeTime.Date(11, 3), played = true),
        ),
        latestEpisodeId = "e142",
    )

    private fun item(
        id: String,
        title: String,
        published: RelativeTime,
        isNew: Boolean = false,
        remaining: Int? = null,
        played: Boolean = false,
    ) = PodcastEpisodeItem(
        episodeId = id,
        title = title,
        published = published,
        durationMinutes = 48,
        remainingMinutes = remaining,
        listenProgress = remaining?.let { 0.58f },
        isPlayed = played,
        isNew = isNew,
    )

    private fun setScreen(state: PodcastDetailUiState = sample, style: PodcastDetailStyle = PodcastDetailStyle.Page) {
        rule.setContent {
            EchoPodTheme {
                PodcastDetailContent(state = state, onEvent = { events += it }, style = style)
            }
        }
    }

    @Test
    fun page_headerMetaAndEpisodeStates() {
        setScreen()

        rule.onNodeWithText("代码与咖啡").assertIsDisplayed()
        rule.onNodeWithText("科技 · 142 集 · ${str(R.string.podcast_frequency_weekly)}").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.podcast_episode_meta, str(R.string.time_hours_ago, 2), str(R.string.duration_minutes, 48)))
            .assertIsDisplayed()
        rule.onNodeWithText(
            str(R.string.podcast_episode_meta, str(R.string.time_month_day, 11, 17), str(R.string.home_episode_remaining, 21)),
        ).assertIsDisplayed()
        rule.onNodeWithText(
            str(R.string.podcast_episode_meta, str(R.string.time_month_day, 11, 3), str(R.string.podcast_episode_played)),
        ).assertIsDisplayed()

        rule.onNodeWithText(str(R.string.podcast_play_latest)).performClick()
        assertEquals(listOf<PodcastDetailEvent>(PodcastDetailEvent.PlayLatestClicked("e142")), events)
    }

    @Test
    fun filterChip_sendsFilterSelected() {
        setScreen()

        rule.onNodeWithText(str(R.string.podcast_filter_all)).assertIsSelected()
        rule.onNodeWithText(str(R.string.podcast_filter_unplayed)).performClick()

        assertEquals(listOf<PodcastDetailEvent>(PodcastDetailEvent.FilterSelected(EpisodeFilter.Unplayed)), events)
    }

    @Test
    fun longDescription_showsExpand_expandedShowsCollapse() {
        setScreen()
        rule.onNodeWithText(str(R.string.podcast_description_expand)).performClick()
        assertEquals(listOf<PodcastDetailEvent>(PodcastDetailEvent.DescriptionToggled), events)
    }

    @Test
    fun subscribed_opensDialog_confirmSendsEvent() {
        setScreen(sample.copy(isUnsubscribeDialogVisible = true))

        rule.onNodeWithText(str(R.string.podcast_unsubscribe_title, "代码与咖啡")).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.podcast_unsubscribe_confirm)).performClick()

        assertEquals(listOf<PodcastDetailEvent>(PodcastDetailEvent.UnsubscribeConfirmed), events)
    }

    @Test
    fun touchTargets_atLeast48dp() {
        setScreen()

        rule.onNodeWithContentDescription(str(R.string.action_back)).assertTouchWidthIsEqualTo(48.dp)
        rule.onNodeWithContentDescription(str(R.string.action_share)).assertTouchHeightIsEqualTo(48.dp)
        rule.onNodeWithText(str(R.string.podcast_filter_unplayed)).assertTouchHeightIsEqualTo(48.dp)
        rule.onNodeWithText(str(R.string.podcast_description_expand)).assertTouchHeightIsEqualTo(48.dp)
        rule.onAllNodesWithContentDescription(str(R.string.player_play)).onFirst().assertTouchHeightIsEqualTo(48.dp)
        rule.onNodeWithContentDescription(str(R.string.player_resume)).assertTouchWidthIsEqualTo(48.dp)
    }
}
```

计划写的是 4 个，试写时把"取消订阅确认框"单独成了一个测试，所以是 5 个。

**`EchoPodAppTest`（修改，+1 个）**：

1. 首页和节目详情共用一个样本仓库，`createHomeViewModel` 改用它并传 `SavedStateHandle()`；新增节目详情 ViewModel 的工厂：

   ```kotlin
       /** 首页和节目详情共用一个样本仓库：在详情里取消订阅，首页能看到变化。 */
       private val podcastRepository = FakePodcastRepository()

       /** 首页 ViewModel：样本数据 + 系统时钟，同样不经过 Hilt。 */
       private fun createHomeViewModel(): HomeViewModel {
           val repository = podcastRepository
           return HomeViewModel(
               observeSubscriptions = ObserveSubscriptionsUseCase(repository),
               observeLatestEpisodes = ObserveLatestEpisodesUseCase(repository, repository),
               observeContinueListening = ObserveContinueListeningUseCase(repository, repository),
               refreshSubscriptions = RefreshSubscriptionsUseCase(repository),
               clock = Clock.systemDefaultZone(),
               savedStateHandle = SavedStateHandle(),
           )
       }

       /** 节目详情 ViewModel：同样不经过 Hilt，辅助注入的 podcastId 直接传给构造函数。 */
       private fun createPodcastDetailViewModel(podcastId: String): PodcastDetailViewModel {
           val repository = podcastRepository
           val clock = Clock.systemDefaultZone()
           return PodcastDetailViewModel(
               podcastId = podcastId,
               savedStateHandle = SavedStateHandle(),
               observePodcast = ObservePodcastUseCase(repository),
               observeEpisodes = ObserveEpisodesUseCase(repository),
               markPodcastViewed = MarkPodcastViewedUseCase(repository, repository, clock),
               unsubscribe = UnsubscribeUseCase(repository),
               clock = clock,
           )
       }
   ```

2. `TestApp` 里传入：

   ```kotlin
                   importViewModel = { viewModel { createImportViewModel() } },
                   podcastDetailViewModel = { id -> viewModel(key = "podcast:$id") { createPodcastDetailViewModel(id) } },
   ```

3. 类末尾加测试：

   ```kotlin
       @Test
       fun compact_openPodcast_hidesBottomBar_backRestoresIt() {
           setApp()

           rule.onNodeWithText("代码与咖啡").performClick()

           rule.onNodeWithText(str(R.string.podcast_play_latest)).assertIsDisplayed()
           rule.onNavItem(home).assertDoesNotExist()   // 二级页隐藏底部导航栏

           rule.onNodeWithContentDescription(str(R.string.action_back)).performClick()

           rule.onNavItem(home).assertIsSelected()
           rule.onNodeWithText(str(R.string.podcast_play_latest)).assertDoesNotExist()
       }
   ```

4. import 加 `MarkPodcastViewedUseCase`、`ObserveEpisodesUseCase`、`ObservePodcastUseCase`、`UnsubscribeUseCase`、`PodcastDetailViewModel`。

---

## Step 9：验证

### 9.1 自动化

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
./gradlew :app:lintDebug
```

预期：单测 **111**；设备测试 **86**（补上第 2 周遗留的 1 个时为 87）；lint 0 个错误。

### 9.2 人工检查（`Pixel_10_Pro_Fold` 模拟器）

先按周一 8.2 写入种子、`trim-latest`、下拉刷新，让三个节目都有新单集。

| # | 宽度 | 操作 | 预期 |
|---|---|---|---|
| 1 | Compact（`wm size 1080x2424`） | 点"我的订阅"里有圆点的节目 | 从右侧推入详情；底部栏消失；最新一集前有橙色圆点；迷你播放器在手势条上方 |
| 2 | Compact | 返回 | 底部栏回来，"首页"选中；这个节目的圆点消失，页头"N 个节目有更新"减 1；列表滚动位置还在 |
| 3 | Compact | 在详情里点"未播放" | 已听完的单集消失；"播放最新一集"仍可点 |
| 4 | Compact | 点"已订阅"→ 取消 →再点"已订阅"→"取消订阅" | 第一次对话框关闭、什么都不变；第二次返回首页，节目从"我的订阅"消失；退出动画里没有闪"找不到这个节目" |
| 5 | Compact | 点分享 | 系统分享面板，文字是节目名 + RSS 地址 |
| 6 | Medium（`wm size 1600x2152`） | 进入详情 → 点 Rail"订阅"→ 点 Rail"首页" | 回到首页时仍是详情页（多返回栈恢复）；再点一次"首页"回到首页 |
| 7 | Expanded（`wm size reset`） | 点左栏的订阅 | 右栏淡入节目详情（88 封面横排、右上角关闭）；左栏这个节目的圆点消失 |
| 8 | Expanded | 点右栏的关闭 | 右栏回到"最新更新"，滚动位置不变 |
| 9 | Expanded → Compact | 右栏开着详情时折叠 | Compact 首页正常；展开回来右栏仍是那个节目 |
| 10 | 深色模式 | 重复第 1、7 步 | 颜色都来自令牌，没有 M3 默认的紫色 |
| 11 | 断网 | 打开一个导入的真实节目 | 封面回退到首字占位，页面其余正常 |

试写截图：

![周二：Compact 节目详情（第 1 步）](../assets/week-04-podcast-tuesday-compact.png)

![周二：Expanded 首页右栏的节目详情（第 7 步）](../assets/week-04-podcast-tuesday-expanded.png)

种子节目的 feed 只有两三集，所以元信息显示"不定期更新"（少于 3 期算不出频率）；真实节目会显示"每周更新"等。

---

## 提交顺序一览

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `feat(domain):节目详情 UseCase` | Step 1、Step 2 的文件 | 编译通过（两个手写假仓库要一起补方法，可放进这个提交） |
| 2 | `feat(designsystem):订阅网格项支持封面图` | `PodcastGridItem.kt` | 编译通过，外观不变 |
| 3 | `feat(podcast):节目详情页` | Step 3–6 的文件、`strings.xml` | 编译通过；还没有入口 |
| 4 | `feat(home):首页进入节目详情` | Step 7 的首页文件 | 9.2 全部 |
| 5 | `test(podcast):节目详情测试` | Step 8 的文件 | 单测 111、设备测试 86 |

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| 首页 Expanded 右栏每选一个节目就多一个 ViewModel，留在首页的返回栈条目里 | 一个 ViewModel 只有几个 Flow，几十个节目也没问题；首页条目销毁时一起清除 |
| 第 6 周出现两层二级页时，Tab 高亮只看下面一层 | 设计决定 12：届时改成每个 Tab 一个嵌套导航图 |
| 新单集按"未听完的最新 N 集"推算，有两集发布时间完全相同时可能选错 | 只影响圆点显示在哪一集；RSS 的发布时间精确到秒，实际很少碰到 |
| 单集很多（几百集）时 `LazyColumn` 首屏慢 | 计划 §1.4 不引入 Paging；第 7 周用真实大 feed 实测再说 |

---

## 下一步（本文档之外）

周三：订阅页 Compact / Medium，替换 `TopLevelPlaceholder`；Medium 的内嵌详情直接用本日的 `PodcastDetailPane`。见 [week-04-subscriptions-wednesday.md](week-04-subscriptions-wednesday.md)。
