# EchoPod 编码步骤：第 2 周周二 · 首页 ViewModel + Compact 首页 —— `HomeUiState`、`HomeViewModel`、`HomeRoute` / `HomeScreen`

> 架构：Clean Architecture + MVVM ｜ UI：Jetpack Compose + Material 3
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 2 周周二（原排期周三的"首页 Compact"也并入本日）· 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 5（首页部分）
>
> 前置文档：[week-02-home-monday.md](week-02-home-monday.md)（domain 模型、三个首页 UseCase、`FakePodcastRepository`）
>
> **验证情况**：2026-12-01 在项目副本中按本文代码完整试写了一遍（你的工作区只多了本文和一张截图）：`assembleDebug` 通过；`testDebugUnitTest` 共 **44** 个通过（周一结束时 31 个 + 本文 `RelativeTimeTest` 7 个 + `HomeViewModelTest` 6 个）；`connectedDebugAndroidTest` 在 `Pixel_10_Pro_Fold` 模拟器（API 37）上 **34** 个全部通过（原有 27 个，`EchoPodAppTest` 已改为验证首页页头；新增 `HomeScreenTest` 7 个）。真机效果见 Step 6 末尾截图。

---

## 0. 现状与目标

**已完成：** 首页三件套组件（第 1 周）；`domain/podcast` 模型、`PodcastRepository` / `EpisodeRepository`、三个首页 UseCase、`SampleLibrary` + `FakePodcastRepository` + `PodcastModule`（周一）。首页仍是 `TopLevelPlaceholder`。

**本日要做：** 把周一的数据接到首页上，并完成 Compact 首页（原排期周三的内容提前到今天）。

1. 时间计算的纯函数：相对时间档位、分钟取整、"38:12" 格式（Step 1）。
2. 文案 24 条 + 把档位转成文字的两个 Composable 函数（Step 2）。
3. `HomeUiState` + `HomeEvent`（Step 3）。
4. domain 模型 → 界面状态的映射纯函数（Step 4）。
5. `HomeViewModel` + 提供 `Clock` 的 `TimeModule` + 单测（Step 5）。
6. `HomeRoute`（有状态）+ `HomeScreen`（无状态，Compact 完整：页头搜索 / 导入、三个区块、无订阅时的导入引导，间距按设计稿）（Step 6）。
7. `EchoPodNavHost` / `EchoPodApp` 接入首页 ViewModel（Step 7）。
8. 更新 `EchoPodAppTest`（Step 8）。
9. Compact 首页 UI 测试 `HomeScreenTest`（Step 9）。

**不做（周三）：** Medium 5 列 / 2 列、常驻搜索框、Expanded 详情栏（周三、周四）。**不做（第 4 周起）：** 点击节目 / 单集 / 下载 / 继续播放的目标页，下拉刷新。

**完成标准：**

1. `assembleDebug`、`testDebugUnitTest` 通过（新增 13 个单测）。
2. `connectedDebugAndroidTest` 34 个全部通过（原有 27 + `HomeScreenTest` 7）。
3. 在模拟器上打开 App（Compact），首页与 [01-首页.png](../../EchoPod-设计稿/PNG/01-手机/01-首页.png) 一致：页头"12月X日 · 3 个节目有更新" + 搜索 + 导入、继续收听（夜航电台 · 第 87 期，剩余 23 分钟）、我的订阅（12 个，前三个有更新圆点）、最新更新。

### 设计决定

| # | 决定 | 原因 |
|---|---|---|
| 1 | `HomeUiState` 只放**算好的值**（相对时间档位、分钟数、进度），文字在 `HomeScreen` 里用字符串资源拼 | ViewModel 不依赖 `Context`，可以在 JVM 单测里断言"2 小时前""剩余 23 分钟"背后的数值；文案改动只动 `strings.xml` |
| 2 | 时间计算放 `core/common/time`（纯 Kotlin），转文字的 Composable 放 `presentation/feature/common` | 路线图 §3.1 `core/common` 放"时间格式化"；订阅页（第 4 周）、单集详情也会用到 |
| 3 | `HomeViewModel` 注入 `java.time.Clock`，新增 `di/TimeModule` 提供系统时钟 | 单测用 `Clock.fixed(...)`，结果不随运行时间变化；比在 ViewModel 里写 `Instant.now()` 好测 |
| 4 | `EchoPodNavHost` / `EchoPodApp` 新增参数 `homeViewModel: @Composable () -> HomeViewModel = { hiltViewModel() }` | `EchoPodAppTest` 用 `createComposeRule()`，宿主 Activity 不是 `@AndroidEntryPoint`，直接调 `hiltViewModel()` 会崩溃；传一个"取 ViewModel 的函数"，App 里走 Hilt，测试里手动构造。函数在首页目的地内调用，ViewModel 的作用域仍是首页的返回栈条目 |
| 5 | 首页事件 `HomeEvent` 由 `HomeRoute` 分发，ViewModel 暂不处理事件 | 目前的事件都是导航（导入、切到订阅 Tab、打开详情），导航属于 UI 层；节目详情、播放的目标还不存在，先忽略 |
| 6 | `EpisodeStatus` 现在只会是 `Played` 或 `None` | 优先级"播放中 › 已下载 › 下载中 › 已播放"里，前三个的数据要到阶段 4、11 才有；`episodeStatusOf` 留好位置，到时候加分支 |
| 7 | 继续收听卡片 `isPlaying` 固定为 false | 现在的 `NowPlaying` 没有单集 ID，无法判断"正在播放的是不是这一集"；阶段 4 给 `NowPlaying` 加 `episodeId` 后接上 |
| 8 | "最新更新"里正在听的单集，元信息末尾显示"剩余 12 分"而不是时长 | 设计语言页单集条目："微观宇宙 · 11月20日 · 剩余 12 分" |
| 9 | 相对时间规则：同一天 → "N 分钟前 / N 小时前"；前一天 → "昨天"；2–3 天 → "N 天前"；更早 → "11月20日"；不是今年 → 带年份 | 设计稿：慢半拍"3 天前"、微观宇宙"11月20日"（相差 4 天）；"昨天"按日历日判断，凌晨看到前一晚 23 点的更新也显示"昨天" |
| 10 | 有状态入口叫 `HomeRoute`，与导航路由对象 `HomeRoute` 同名 | 路线图 §3.1 约定 `XxxRoute` + `XxxScreen`。两者一个是函数、一个是 `@Serializable object`，在 `EchoPodNavHost` 里 `composable<HomeRoute>` 指路由，`HomeRoute(...)` 调用指函数，能正常编译；如果觉得容易混，可以把函数改名为 `HomeEntry` |
| 11 | 原排期周三的"首页 Compact"并入本日 | 组件第 1 周已就绪，拼装本身很快；ViewModel 和界面一起做完，当天就能在模拟器上看到完整的 Compact 首页 |
| 12 | 无订阅时显示导入引导：订阅图标 + "还没有订阅" + 说明 + 墨色"导入播客"按钮 | 设计稿没有这个状态，按 Quiet Paper 令牌和已有组件组合；Medium / Expanded 页头没有"导入"，引导里的按钮在这两种宽度下也能导入 |
| 13 | 页头搜索按钮切到"发现" Tab | 设计稿搜索按钮链接到 Discover.dc.html，搜索框在发现页；阶段 8 做完搜索后不用改首页 |
| 14 | 预览和 UI 测试共用 `sampleHomeUiState()`（`HomeSampleState.kt`） | 两处都需要"样本数据 + 固定时间"的状态；放 main 源集，`androidTest` 能访问 `internal` 函数（同一模块） |

---

## 0.1 文件位置一览（新建 / 修改哪些文件、放在哪个包）

源码根目录：`app/src/main/java/com/echopod/`；测试根目录：`app/src/test/java/com/echopod/`、`app/src/androidTest/java/com/echopod/`。

```text
app/src/
├── main/
│   ├── java/com/echopod/
│   │   ├── core/common/time/
│   │   │   └── RelativeTime.kt                 # 新建：时间档位、分钟取整、"38:12"（Step 1）
│   │   ├── di/
│   │   │   └── TimeModule.kt                   # 新建：提供 Clock（Step 5）
│   │   └── presentation/
│   │       ├── feature/common/
│   │       │   └── TimeText.kt                 # 新建：档位 → 文字（Step 2）
│   │       ├── feature/home/
│   │       │   ├── HomeUiState.kt              # 新建：界面状态 + 事件（Step 3）
│   │       │   ├── HomeUiStateMapper.kt        # 新建：模型 → 状态（Step 4）
│   │       │   ├── HomeViewModel.kt            # 新建（Step 5）
│   │       │   ├── HomeRoute.kt                # 新建：有状态入口（Step 6）
│   │       │   ├── HomeScreen.kt               # 重写：无状态 Compact 首页（Step 6）
│   │       │   └── HomeSampleState.kt          # 新建：预览 / UI 测试用的样本状态（Step 6）
│   │       ├── navigation/EchoPodNavHost.kt    # 修改：首页改用 HomeRoute（Step 7）
│   │       └── shell/EchoPodApp.kt             # 修改：透传 homeViewModel（Step 7）
│   └── res/values/strings.xml                  # 修改：新增 24 条（Step 2）
├── test/java/com/echopod/
│   ├── core/common/time/RelativeTimeTest.kt              # 新建（Step 1）
│   └── presentation/feature/home/HomeViewModelTest.kt    # 新建（Step 5）
└── androidTest/java/com/echopod/presentation/
    ├── shell/EchoPodAppTest.kt                 # 修改：手动构造 HomeViewModel，首页断言改为页头（Step 8）
    └── feature/home/HomeScreenTest.kt          # 新建：Compact 首页 UI 测试（Step 9）
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `RelativeTime.kt` | `app/src/main/java/com/echopod/core/common/time/RelativeTime.kt` | `com.echopod.core.common.time` | 新建 | Step 1 |
| `RelativeTimeTest.kt` | `app/src/test/java/com/echopod/core/common/time/RelativeTimeTest.kt` | `com.echopod.core.common.time` | 新建 | Step 1 |
| `strings.xml` | `app/src/main/res/values/strings.xml` | —（资源文件） | 修改 | Step 2 |
| `TimeText.kt` | `app/src/main/java/com/echopod/presentation/feature/common/TimeText.kt` | `com.echopod.presentation.feature.common` | 新建 | Step 2 |
| `HomeUiState.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeUiState.kt` | `com.echopod.presentation.feature.home` | 新建 | Step 3 |
| `HomeUiStateMapper.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeUiStateMapper.kt` | `com.echopod.presentation.feature.home` | 新建 | Step 4 |
| `HomeViewModel.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeViewModel.kt` | `com.echopod.presentation.feature.home` | 新建 | Step 5 |
| `TimeModule.kt` | `app/src/main/java/com/echopod/di/TimeModule.kt` | `com.echopod.di` | 新建 | Step 5 |
| `HomeViewModelTest.kt` | `app/src/test/java/com/echopod/presentation/feature/home/HomeViewModelTest.kt` | `com.echopod.presentation.feature.home` | 新建 | Step 5 |
| `HomeRoute.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeRoute.kt` | `com.echopod.presentation.feature.home` | 新建 | Step 6 |
| `HomeScreen.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeScreen.kt` | `com.echopod.presentation.feature.home` | 重写 | Step 6 |
| `HomeSampleState.kt` | `app/src/main/java/com/echopod/presentation/feature/home/HomeSampleState.kt` | `com.echopod.presentation.feature.home` | 新建 | Step 6 |
| `EchoPodNavHost.kt` | `app/src/main/java/com/echopod/presentation/navigation/EchoPodNavHost.kt` | `com.echopod.presentation.navigation` | 修改 | Step 7 |
| `EchoPodApp.kt` | `app/src/main/java/com/echopod/presentation/shell/EchoPodApp.kt` | `com.echopod.presentation.shell` | 修改 | Step 7 |
| `EchoPodAppTest.kt` | `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt` | `com.echopod.presentation.shell` | 修改 | Step 8 |
| `HomeScreenTest.kt` | `app/src/androidTest/java/com/echopod/presentation/feature/home/HomeScreenTest.kt` | `com.echopod.presentation.feature.home` | 新建 | Step 9 |

**为什么这样放：**

- **`presentation/feature/home`**：路线图 §3.1 `feature/<page>/` 下放 `XxxScreen`（无状态）+ `XxxRoute`（取 ViewModel）+ `XxxViewModel` + `XxxUiState`。映射函数是 `internal`，和 ViewModel 同包，单测也在同包。
- **`core/common/time` 与 `presentation/feature/common` 分开**：前者是纯 Kotlin（不依赖 `R`、Compose），JVM 单测直接测；后者要读字符串资源，只能在 presentation。
- **`TimeModule` 在 `di`**：和 `PlaybackModule`、`PodcastModule` 一样，Hilt 模块都放 `di`。
- **`HomeUiState` 引用 `EpisodeStatus`（designsystem 组件里的类型）**：presentation 依赖 designsystem 是允许的方向；这样映射函数直接产出组件需要的状态，不用再转一次。

---

## Step 0：开工前

1. **修正周一的三处拼写 / 不一致**（工作区里周一的代码已暂存，提交前改掉，以后改包名更麻烦）：

   | 现在 | 改成 | 说明 |
   |---|---|---|
   | `domain/podcast/respository/` | `domain/podcast/repository/` | 包名拼写；Android Studio 里对包右键 Refactor → Rename，会同时改所有 import |
   | `test/.../domain/podscast/usecase/` | `test/.../domain/podcast/usecase/` | 测试包名拼写；改完后 `HomeUseCasesTest` 和 UseCase 同包 |
   | `PodcastModule` 里 `import jakarta.inject.Singleton` | `import javax.inject.Singleton` | 其他模块和所有类都用 `javax.inject`；Hilt 2.57 两种都认，但混用容易让人以为作用域不同 |

2. 提交周一的改动（按 [week-02-home-monday.md](week-02-home-monday.md)"提交顺序一览"）。
3. 确认起点：`./gradlew :app:testDebugUnitTest` 31 个通过；`connectedDebugAndroidTest` 27 个通过。
4. 对照设计稿：[01-首页.png](../../EchoPod-设计稿/PNG/01-手机/01-首页.png)、[14-首页-深色.png](../../EchoPod-设计稿/PNG/01-手机/14-首页-深色.png)；尺寸以 `Main.dc.html` 为准。

---

## Step 1：时间计算纯函数

> **文件**：新建 `app/src/main/java/com/echopod/core/common/time/RelativeTime.kt`，`package com.echopod.core.common.time`

```kotlin
package com.echopod.core.common.time

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToLong

/**
 * 相对时间的"档位"，界面再按档位取文案（"2 小时前""昨天""11月20日"）。
 *
 * 只做计算、不拼文字：文字在 Composable 里用字符串资源拼，这里保持纯 Kotlin，可在 JVM 单测中验证。
 */
sealed interface RelativeTime {
    /** 1 分钟内，或时间在未来（时钟误差）。 */
    data object JustNow : RelativeTime
    data class MinutesAgo(val minutes: Int) : RelativeTime
    data class HoursAgo(val hours: Int) : RelativeTime

    /** 按日历算的前一天，不论相隔几小时。 */
    data object Yesterday : RelativeTime
    data class DaysAgo(val days: Int) : RelativeTime

    /** 更早：显示日期；不是今年时 [year] 不为 null。 */
    data class Date(val month: Int, val day: Int, val year: Int? = null) : RelativeTime
}

/** 2–3 天前显示"N 天前"，从第 4 天起显示日期（设计稿：慢半拍"3 天前"、微观宇宙"11月20日"）。 */
private const val MAX_DAYS_AGO = 3

/**
 * 计算 [time] 相对 [now] 的档位。今天 / 昨天按 [zone] 的日历日期判断。
 *
 * 用 `atZone(...).toLocalDate()` 而不是 `LocalDate.ofInstant`：后者在 Android 上需要 API 34。
 */
fun relativeTimeOf(time: Instant, now: Instant, zone: ZoneId): RelativeTime {
    if (!time.isBefore(now)) return RelativeTime.JustNow
    val elapsed = Duration.between(time, now)
    val date = time.atZone(zone).toLocalDate()
    val today = now.atZone(zone).toLocalDate()
    val days = ChronoUnit.DAYS.between(date, today)
    return when {
        days == 0L && elapsed.toMinutes() < 1 -> RelativeTime.JustNow
        days == 0L && elapsed.toHours() < 1 -> RelativeTime.MinutesAgo(elapsed.toMinutes().toInt())
        days == 0L -> RelativeTime.HoursAgo(elapsed.toHours().toInt())
        days == 1L -> RelativeTime.Yesterday
        days <= MAX_DAYS_AGO -> RelativeTime.DaysAgo(days.toInt())
        date.year == today.year -> RelativeTime.Date(date.monthValue, date.dayOfMonth)
        else -> RelativeTime.Date(date.monthValue, date.dayOfMonth, date.year)
    }
}

/** 毫秒 → 四舍五入的分钟数；大于 0 的时长至少算 1 分钟（"剩余 0 分钟"没有意义）。 */
fun roundedMinutes(ms: Long): Int = when {
    ms <= 0 -> 0
    else -> (ms / 60_000.0).roundToLong().coerceAtLeast(1).toInt()
}

/** 毫秒 → "38:12"、"61:05"：分钟不进位成小时，和设计稿"38:12 / 61:05"一致。 */
fun formatMinutesSeconds(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0) / 1000)
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}
```

**说明：**

- **`atZone(zone).toLocalDate()` 而不是 `LocalDate.ofInstant`**：后者是 Java 9 的 API，Android 上要 API 34 才有，minSdk 26 会在旧设备上崩溃。Lint 的 `NewApi` 检查能发现这类问题。
- **`roundedMinutes` 四舍五入**：61:05 − 38:12 = 22:53，显示"剩余 23 分钟"，和设计稿一致。
- **`formatMinutesSeconds` 的分钟不进位**：设计稿写的是"61:05"而不是"1:01:05"。

### 单测

> **文件**：新建 `app/src/test/java/com/echopod/core/common/time/RelativeTimeTest.kt`，`package com.echopod.core.common.time`

```kotlin
package com.echopod.core.common.time

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class RelativeTimeTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = Instant.parse("2026-11-24T02:00:00Z")   // 北京时间 11月24日 10:00

    private fun ago(duration: Duration) = relativeTimeOf(now - duration, now, zone)

    @Test
    fun sameDay_minutesAndHours() {
        assertEquals(RelativeTime.JustNow, ago(Duration.ofSeconds(30)))
        assertEquals(RelativeTime.MinutesAgo(5), ago(Duration.ofMinutes(5)))
        assertEquals(RelativeTime.HoursAgo(2), ago(Duration.ofHours(2)))
    }

    @Test
    fun yesterday_isByCalendarDay() {
        // 11月23日 23:00：只差 11 小时，但已经是"昨天"
        assertEquals(RelativeTime.Yesterday, ago(Duration.ofHours(11)))
        assertEquals(RelativeTime.Yesterday, ago(Duration.ofDays(1).plusHours(3)))
    }

    @Test
    fun twoToThreeDays_thenDate() {
        assertEquals(RelativeTime.DaysAgo(3), ago(Duration.ofDays(3)))
        assertEquals(RelativeTime.Date(month = 11, day = 20), ago(Duration.ofDays(4)))
    }

    @Test
    fun previousYear_includesYear() {
        assertEquals(RelativeTime.Date(month = 11, day = 24, year = 2025), ago(Duration.ofDays(365)))
    }

    @Test
    fun futureTime_isJustNow() {
        assertEquals(RelativeTime.JustNow, relativeTimeOf(now + Duration.ofMinutes(3), now, zone))
    }

    @Test
    fun roundedMinutes_roundsAndKeepsAtLeastOne() {
        assertEquals(0, roundedMinutes(0))
        assertEquals(1, roundedMinutes(10_000))                                   // 10 秒也算 1 分钟
        assertEquals(23, roundedMinutes(Duration.ofMinutes(22).plusSeconds(53).toMillis()))
    }

    @Test
    fun formatMinutesSeconds_doesNotCarryIntoHours() {
        assertEquals("38:12", formatMinutesSeconds(Duration.ofMinutes(38).plusSeconds(12).toMillis()))
        assertEquals("61:05", formatMinutesSeconds(Duration.ofMinutes(61).plusSeconds(5).toMillis()))
        assertEquals("0:00", formatMinutesSeconds(-1))
    }
}
```

---

## Step 2：文案 + 档位转文字

### 2.1 文案

> **文件**：修改 `app/src/main/res/values/strings.xml`（资源文件，无 `package`）

在 `</resources>` 前追加：

```xml
    <!-- 时间与时长（首页、订阅页通用） -->
    <string name="time_just_now">刚刚</string>
    <string name="time_minutes_ago">%1$d 分钟前</string>
    <string name="time_hours_ago">%1$d 小时前</string>
    <string name="time_yesterday">昨天</string>
    <string name="time_days_ago">%1$d 天前</string>
    <string name="time_month_day">%1$d月%2$d日</string>
    <string name="time_year_month_day">%1$d年%2$d月%3$d日</string>
    <string name="duration_minutes">%1$d 分钟</string>
    <string name="duration_hours">%1$d 小时</string>
    <string name="duration_hours_minutes">%1$d 小时 %2$d 分</string>

    <!-- 首页 -->
    <string name="home_subtitle_updates">%1$s · %2$d 个节目有更新</string>
    <string name="home_section_continue">继续收听</string>
    <string name="home_section_subscriptions">我的订阅</string>
    <string name="home_section_subscriptions_all">全部 %1$d</string>
    <string name="home_section_latest">最新更新</string>
    <string name="home_pull_to_refresh">下拉刷新</string>
    <string name="home_episode_meta">%1$s · %2$s · %3$s</string>
    <string name="home_episode_remaining">剩余 %1$d 分</string>
    <string name="home_continue_source">%1$s · 第 %2$d 期</string>
    <string name="home_continue_remaining">剩余 %1$d 分钟</string>
    <string name="home_continue_time">%1$s / %2$s</string>
    <string name="home_empty_title">还没有订阅</string>
    <string name="home_empty_message">粘贴 RSS 地址、小宇宙链接，或导入 OPML 文件，把喜欢的节目加进来。</string>
    <string name="action_search">搜索</string>
```

- 页头标题直接用已有的 `app_name`（"EchoPod"），空状态按钮用已有的 `action_import_podcast`（"导入播客"），不再加。
- `time_month_day` 页头日期和相对时间的"11月20日"共用。

### 2.2 `TimeText.kt`

> **文件**：新建 `app/src/main/java/com/echopod/presentation/feature/common/TimeText.kt`，`package com.echopod.presentation.feature.common`

```kotlin
package com.echopod.presentation.feature.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.echopod.R
import com.echopod.core.common.time.RelativeTime

/** "刚刚""5 分钟前""2 小时前""昨天""3 天前""11月20日""2025年11月20日"。 */
@Composable
fun relativeTimeText(time: RelativeTime): String = when (time) {
    RelativeTime.JustNow -> stringResource(R.string.time_just_now)
    is RelativeTime.MinutesAgo -> stringResource(R.string.time_minutes_ago, time.minutes)
    is RelativeTime.HoursAgo -> stringResource(R.string.time_hours_ago, time.hours)
    RelativeTime.Yesterday -> stringResource(R.string.time_yesterday)
    is RelativeTime.DaysAgo -> stringResource(R.string.time_days_ago, time.days)
    is RelativeTime.Date -> if (time.year == null) {
        stringResource(R.string.time_month_day, time.month, time.day)
    } else {
        stringResource(R.string.time_year_month_day, time.year, time.month, time.day)
    }
}

/** 单集时长："48 分钟""1 小时 12 分""2 小时"（设计稿 Main.dc.html 最新更新）。 */
@Composable
fun durationText(totalMinutes: Int): String {
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours == 0 -> stringResource(R.string.duration_minutes, minutes)
        minutes == 0 -> stringResource(R.string.duration_hours, hours)
        else -> stringResource(R.string.duration_hours_minutes, hours, minutes)
    }
}
```

---

## Step 3：`HomeUiState` + `HomeEvent`

> **文件**：新建 `app/src/main/java/com/echopod/presentation/feature/home/HomeUiState.kt`，`package com.echopod.presentation.feature.home`

```kotlin
package com.echopod.presentation.feature.home

import androidx.compose.runtime.Immutable
import com.echopod.core.common.time.RelativeTime
import com.echopod.core.designsystem.component.EpisodeStatus
import java.time.LocalDate

/**
 * 首页界面状态。只放"算好的值"，不放拼好的文字：
 * 文字需要字符串资源，由 [HomeScreen] 拼；这样 ViewModel 不依赖 Context，可以在 JVM 单测中验证。
 *
 * @param today 页头日期"11月24日"。
 * @param updatedPodcastCount 页头"N 个节目有更新"；为 0 时只显示日期。
 * @param continueListening 继续收听；null 时不显示这一区块。
 */
@Immutable
data class HomeUiState(
    val isLoading: Boolean = true,
    val today: LocalDate? = null,
    val updatedPodcastCount: Int = 0,
    val continueListening: HomeContinueListening? = null,
    val subscriptions: List<HomeSubscription> = emptyList(),
    val latestEpisodes: List<HomeEpisode> = emptyList(),
) {
    /** 加载完且没有任何订阅：显示导入引导。 */
    val isEmpty: Boolean get() = !isLoading && subscriptions.isEmpty()
}

/** "我的订阅"中的一项。 */
@Immutable
data class HomeSubscription(
    val podcastId: String,
    val title: String,
    val hasUpdate: Boolean,
)

/**
 * "最新更新"中的一集。
 *
 * @param remainingMinutes 正在听（有进度且未听完）时为剩余分钟数，元信息显示"剩余 12 分"；否则 null，显示时长。
 * @param listenProgress 收听进度 0f..1f，规则同 [remainingMinutes]。
 */
@Immutable
data class HomeEpisode(
    val episodeId: String,
    val title: String,
    val podcastTitle: String,
    val published: RelativeTime,
    val durationMinutes: Int,
    val remainingMinutes: Int?,
    val listenProgress: Float?,
    val status: EpisodeStatus,
)

/** "继续收听"卡片。 */
@Immutable
data class HomeContinueListening(
    val episodeId: String,
    val podcastTitle: String,
    val episodeNumber: Int?,
    val title: String,
    val progress: Float,
    val positionMs: Long,
    val durationMs: Long,
    val remainingMinutes: Int,
)

/** 首页的用户操作。导航类事件由 [HomeRoute] 转给外层，ViewModel 暂时不需要处理事件。 */
sealed interface HomeEvent {
    data object ImportClicked : HomeEvent
    data object SearchClicked : HomeEvent
    data object AllSubscriptionsClicked : HomeEvent
    data class PodcastClicked(val podcastId: String) : HomeEvent
    data class EpisodeClicked(val episodeId: String) : HomeEvent
    data class DownloadClicked(val episodeId: String) : HomeEvent
    data class ContinueListeningClicked(val episodeId: String) : HomeEvent
    data class TogglePlayClicked(val episodeId: String) : HomeEvent
}
```

**说明：**

- **`isLoading` 初始为 true**：ViewModel 的初始值是 `HomeUiState()`，数据到达前 `isEmpty` 为 false，空状态不会在启动时闪一下。
- **`@Immutable`**：`List` 字段会让 Compose 认为类不稳定；这些类创建后不再修改，标 `@Immutable` 让 Compose 跳过没有变化的重组。
- **`HomeEvent` 用 `sealed interface`**：`HomeRoute` 里的 `when` 必须处理所有事件，以后加事件时编译器会提醒。

---

## Step 4：模型 → 界面状态

> **文件**：新建 `app/src/main/java/com/echopod/presentation/feature/home/HomeUiStateMapper.kt`，`package com.echopod.presentation.feature.home`

```kotlin
package com.echopod.presentation.feature.home

import com.echopod.core.common.time.relativeTimeOf
import com.echopod.core.common.time.roundedMinutes
import com.echopod.core.designsystem.component.EpisodeStatus
import com.echopod.domain.playback.model.PlaybackProgress
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.EpisodeWithPodcast
import com.echopod.domain.podcast.model.Podcast
import java.time.Instant
import java.time.ZoneId

/**
 * domain 模型 → 首页界面状态。纯函数，[now] 与 [zone] 由调用方传入，方便单测固定时间。
 */
internal fun buildHomeUiState(
    subscriptions: List<Podcast>,
    latestEpisodes: List<EpisodeWithPodcast>,
    continueListening: EpisodeWithPodcast?,
    now: Instant,
    zone: ZoneId,
): HomeUiState = HomeUiState(
    isLoading = false,
    today = now.atZone(zone).toLocalDate(),
    updatedPodcastCount = subscriptions.count { it.hasNewEpisodes },
    continueListening = continueListening?.toContinueListening(),
    subscriptions = subscriptions.map { HomeSubscription(it.id, it.title, it.hasNewEpisodes) },
    latestEpisodes = latestEpisodes.map { it.toHomeEpisode(now, zone) },
)

private fun EpisodeWithPodcast.toHomeEpisode(now: Instant, zone: ZoneId): HomeEpisode {
    val inProgress = episode.inProgressFraction()
    return HomeEpisode(
        episodeId = episode.id,
        title = episode.title,
        podcastTitle = podcast.title,
        published = relativeTimeOf(episode.publishedAt, now, zone),
        durationMinutes = roundedMinutes(episode.durationMs),
        remainingMinutes = inProgress?.let { roundedMinutes(episode.remainingMs()) },
        listenProgress = inProgress,
        status = episodeStatusOf(episode.progress),
    )
}

private fun EpisodeWithPodcast.toContinueListening(): HomeContinueListening {
    val position = episode.progress?.positionMs ?: 0
    return HomeContinueListening(
        episodeId = episode.id,
        podcastTitle = podcast.title,
        episodeNumber = episode.number,
        title = episode.title,
        progress = episode.inProgressFraction() ?: 0f,
        positionMs = position,
        durationMs = episode.durationMs,
        remainingMinutes = roundedMinutes(episode.remainingMs()),
    )
}

/**
 * 单集在列表里显示哪个状态（优先级：播放中 › 已下载 › 下载中 › 已播放）。
 *
 * 现在只有收听进度这一个数据来源，所以只会得到 [EpisodeStatus.Played] 或 [EpisodeStatus.None]；
 * 阶段 4（播放中）、阶段 11（下载）再按优先级在这里加分支。
 */
internal fun episodeStatusOf(progress: PlaybackProgress?): EpisodeStatus = when {
    progress?.isCompleted == true -> EpisodeStatus.Played
    else -> EpisodeStatus.None
}

/** 正在听的进度 0f..1f：有进度、未听完、位置 > 0、时长已知；否则 null（不显示进度条）。 */
internal fun Episode.inProgressFraction(): Float? {
    val p = progress ?: return null
    if (p.isCompleted || p.positionMs <= 0 || durationMs <= 0) return null
    return (p.positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
}

private fun Episode.remainingMs(): Long =
    (durationMs - (progress?.positionMs ?: 0)).coerceAtLeast(0)
```

**说明：**

- **进度规则只有一处**：`inProgressFraction()` 决定"算不算正在听"；`listenProgress`（进度条）和 `remainingMinutes`（"剩余 12 分"）都从它来，不会出现有进度条却显示时长的情况。
- **听完的单集不显示进度条**，标题变灰（`EpisodeStatus.Played`），和设计稿节目详情"已播放"一致。

---

## Step 5：`HomeViewModel` + `TimeModule` + 单测

### 5.1 `HomeViewModel`

> **文件**：新建 `app/src/main/java/com/echopod/presentation/feature/home/HomeViewModel.kt`，`package com.echopod.presentation.feature.home`

```kotlin
package com.echopod.presentation.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
import com.echopod.domain.podcast.usecase.ObserveLatestEpisodesUseCase
import com.echopod.domain.podcast.usecase.ObserveSubscriptionsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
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
    private val clock: Clock,
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> =
        combine(
            observeSubscriptions(),
            observeLatestEpisodes(),
            observeContinueListening(),
        ) { subscriptions, latest, continueListening ->
            buildHomeUiState(subscriptions, latest, continueListening, clock.instant(), clock.zone)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = HomeUiState(),
        )

    private companion object {
        /** 与 MainShellViewModel 一致：旋转 / 折叠展开时 Activity 重建不超过 5 秒，期间不断开上游。 */
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
```

### 5.2 `TimeModule`

> **文件**：新建 `app/src/main/java/com/echopod/di/TimeModule.kt`，`package com.echopod.di`

```kotlin
package com.echopod.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock

/** 提供系统时钟。需要"现在几点"的类注入 [Clock]，单测里换成 `Clock.fixed(...)`。 */
@Module
@InstallIn(SingletonComponent::class)
object TimeModule {
    @Provides
    fun provideClock(): Clock = Clock.systemDefaultZone()
}
```

- 用 `object` + `@Provides`（不是 `@Binds`）：`Clock` 是 JDK 类，没有可注入的构造函数。
- 不加 `@Singleton`：`Clock.systemDefaultZone()` 每次调用都很便宜，而且这样能拿到用户修改后的时区。

### 5.3 单测

> **文件**：新建 `app/src/test/java/com/echopod/presentation/feature/home/HomeViewModelTest.kt`，`package com.echopod.presentation.feature.home`

| 测试 | 断言 |
|---|---|
| `initialState_isLoading` | 初始为加载中，不是空状态 |
| `header_dateAndUpdatedCount` | 日期 11月24日；3 个节目有更新 |
| `subscriptions_mapTitleAndUpdateDot` | 12 个；第一个是代码与咖啡、有更新圆点 |
| `continueListening_matchesDesign` | 夜航电台 · 第 87 期；剩余 23 分钟；进度 0.625 |
| `latestEpisodes_timeDurationAndStatus` | 第一条"2 小时前 · 48 分钟"；细胞里的快递系统"11月20日 · 剩余 12 分"；Room 迁移已播放、无进度条 |
| `noSubscriptions_isEmpty` | 没有订阅时 `isEmpty`，没有继续收听 |

```kotlin
package com.echopod.presentation.feature.home

import com.echopod.core.common.time.RelativeTime
import com.echopod.core.designsystem.component.EpisodeStatus
import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.data.podcast.SampleLibrary
import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
import com.echopod.domain.podcast.usecase.ObserveLatestEpisodesUseCase
import com.echopod.domain.podcast.usecase.ObserveSubscriptionsUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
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
import java.time.LocalDate
import java.time.ZoneId

/**
 * HomeViewModel 单测：样本数据 + 固定时钟（北京时间 11月24日 10:00，和设计稿的"今天"一致）。
 * uiState 使用 WhileSubscribed，测试里先启动一个收集者，状态才会更新。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val now = Instant.parse("2026-11-24T02:00:00Z")
    private val clock = Clock.fixed(now, ZoneId.of("Asia/Shanghai"))

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(repo: FakePodcastRepository = FakePodcastRepository(SampleLibrary(now))) =
        HomeViewModel(
            observeSubscriptions = ObserveSubscriptionsUseCase(repo),
            observeLatestEpisodes = ObserveLatestEpisodesUseCase(repo, repo),
            observeContinueListening = ObserveContinueListeningUseCase(repo, repo),
            clock = clock,
        )

    @Test
    fun initialState_isLoading() {
        val state = createViewModel().uiState.value

        assertTrue(state.isLoading)
        assertFalse(state.isEmpty)   // 加载中不显示空状态，避免闪一下"还没有订阅"
    }

    @Test
    fun header_dateAndUpdatedCount() = runTest {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val state = viewModel.uiState.value

        assertFalse(state.isLoading)
        assertEquals(LocalDate.of(2026, 11, 24), state.today)
        assertEquals(3, state.updatedPodcastCount)              // "3 个节目有更新"
    }

    @Test
    fun subscriptions_mapTitleAndUpdateDot() = runTest {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val subscriptions = viewModel.uiState.value.subscriptions

        assertEquals(12, subscriptions.size)
        assertEquals(HomeSubscription("coffee-code", "代码与咖啡", hasUpdate = true), subscriptions.first())
    }

    @Test
    fun continueListening_matchesDesign() = runTest {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val card = viewModel.uiState.value.continueListening!!

        assertEquals("夜航电台", card.podcastTitle)
        assertEquals(87, card.episodeNumber)
        assertEquals(23, card.remainingMinutes)                 // "剩余 23 分钟"
        assertEquals(0.625f, card.progress, 0.001f)             // 38:12 / 61:05
    }

    @Test
    fun latestEpisodes_timeDurationAndStatus() = runTest {
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val latest = viewModel.uiState.value.latestEpisodes

        val first = latest.first()
        assertEquals("Compose 重组优化：我们踩过的五个坑", first.title)
        assertEquals(RelativeTime.HoursAgo(2), first.published)  // "2 小时前"
        assertEquals(48, first.durationMinutes)                  // "48 分钟"
        assertNull(first.listenProgress)

        val listening = latest.first { it.title == "细胞里的快递系统" }
        assertEquals(RelativeTime.Date(11, 20), listening.published)
        assertEquals(12, listening.remainingMinutes)             // "剩余 12 分"
        assertEquals(26f / 38f, listening.listenProgress!!, 0.001f)

        val played = latest.first { it.title == "Room 迁移踩坑实录" }
        assertEquals(EpisodeStatus.Played, played.status)
        assertNull(played.listenProgress)                        // 听完的不显示进度条
    }

    @Test
    fun noSubscriptions_isEmpty() = runTest {
        val viewModel = createViewModel(FakePodcastRepository(podcasts = emptyList(), episodes = emptyList()))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val state = viewModel.uiState.value

        assertTrue(state.isEmpty)
        assertNull(state.continueListening)
        assertEquals(0, state.updatedPodcastCount)
    }
}
```

- 和已有的 `MainShellViewModelTest` 写法一致：`Dispatchers.setMain`、`WhileSubscribed` 需要先启动一个收集者。
- 断言的是数值（`HoursAgo(2)`、`remainingMinutes = 23`），对应的文字（"2 小时前"、"剩余 23 分钟"）由 Step 2 的资源拼出。

---

## Step 6：`HomeRoute` + `HomeScreen`

### 6.1 `HomeRoute`

> **文件**：新建 `app/src/main/java/com/echopod/presentation/feature/home/HomeRoute.kt`，`package com.echopod.presentation.feature.home`

```kotlin
package com.echopod.presentation.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * 首页的有状态入口：收集 [HomeViewModel] 的状态，把事件分给外层。
 *
 * ViewModel 由调用方（[com.echopod.presentation.navigation.EchoPodNavHost]）传入：
 * App 里用 `hiltViewModel()`，UI 测试里手动构造，测试不需要启动 Hilt。
 *
 * @param onOpenSubscriptions "我的订阅 · 全部 N"：切到订阅 Tab。
 * @param onOpenDiscover 页头搜索按钮：切到发现 Tab（设计稿搜索按钮链接到发现页，搜索框在那里）。
 */
@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    showImportButton: Boolean,
    onImportClick: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenDiscover: () -> Unit,
    horizontalPadding: Dp,
    bottomExtraPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(
        state = state,
        showImportButton = showImportButton,
        horizontalPadding = horizontalPadding,
        bottomExtraPadding = bottomExtraPadding,
        onEvent = { event ->
            when (event) {
                HomeEvent.ImportClicked -> onImportClick()
                HomeEvent.SearchClicked -> onOpenDiscover()
                HomeEvent.AllSubscriptionsClicked -> onOpenSubscriptions()
                // 节目详情（第 4 周）、单集详情与播放（第 5–6 周）、下载（第 8 周）的目标页还不存在
                is HomeEvent.PodcastClicked,
                is HomeEvent.EpisodeClicked,
                is HomeEvent.DownloadClicked,
                is HomeEvent.ContinueListeningClicked,
                is HomeEvent.TogglePlayClicked -> Unit
            }
        },
        modifier = modifier,
    )
}
```

### 6.2 `HomeScreen`

> **文件**：重写 `app/src/main/java/com/echopod/presentation/feature/home/HomeScreen.kt`，`package com.echopod.presentation.feature.home`（原来的占位版整个替换）

| 区块 | 规格（Main.dc.html） |
|---|---|
| 页面 | 上边距 20、左右 16（Medium / Expanded 24，由 NavHost 传入）；区块间距 24；区块标题与内容间距 12 |
| 页头 | 上边距 8；"EchoPod" 28 Bold（`headlineMedium`）；副标题 13 `textSecondary`，上边距 2；右侧搜索按钮（48 圆形 `container` 底、图标 22）+ Compact 的"导入"（Ink），间距 8 |
| 继续收听 | `SectionHeader` + `ContinueListeningCard`；没有可继续的单集时整块不显示 |
| 我的订阅 | `SectionHeader`（"全部 12 ›" → 切到订阅 Tab）+ `LazyRow`（每项宽 96、间距 12、首尾留页边距） |
| 最新更新 | `SectionHeader`（"下拉刷新"提示，下边距 8）+ `EpisodeListItem` × N（条目间距 4，加上条目自身上下 6），尾部"下载"按钮 |
| 无订阅 | 页头下只显示导入引导：订阅图标 48 `textSecondary`、上边距 64；"还没有订阅"（`titleMedium`）；说明（`bodyMedium` `textSecondary`，居中）；"导入播客"（Ink，上边距 20） |

```kotlin
package com.echopod.presentation.feature.home

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.common.time.formatMinutesSeconds
import com.echopod.core.designsystem.component.ButtonVariant
import com.echopod.core.designsystem.component.ContinueListeningCard
import com.echopod.core.designsystem.component.ContinueListeningState
import com.echopod.core.designsystem.component.EchoPodButton
import com.echopod.core.designsystem.component.EpisodeDownloadButton
import com.echopod.core.designsystem.component.EpisodeListItem
import com.echopod.core.designsystem.component.EpisodeListItemState
import com.echopod.core.designsystem.component.PodcastGridItem
import com.echopod.core.designsystem.component.SectionHeader
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.presentation.feature.common.durationText
import com.echopod.presentation.feature.common.relativeTimeText

/** UI 测试定位首页列表用的标签。 */
internal const val HomeListTag = "home_list"

private val SectionGap = 24.dp          // 区块之间（Main.dc.html：gap 24）
private val SectionHeaderGap = 12.dp    // 区块标题与内容之间（gap 12）
private val SubscriptionItemWidth = 96.dp
private val EpisodeGap = 4.dp           // 最新更新条目之间（gap 4，加上条目自身上下 6）
private val HeaderButtonGap = 8.dp      // 页头搜索与导入之间

/**
 * 首页（无状态），Compact 布局；Medium / Expanded 在周三、周四调整。
 *
 * 区块顺序与设计稿一致：页头 → 继续收听 → 我的订阅 → 最新更新；
 * 加载完且没有订阅时，页头下面只显示导入引导。
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    showImportButton: Boolean,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 16.dp,
    bottomExtraPadding: Dp = 0.dp,
) {
    LazyColumn(
        state = rememberLazyListState(),
        modifier = modifier
            .fillMaxSize()
            .testTag(HomeListTag),
        contentPadding = PaddingValues(top = 20.dp, bottom = 16.dp + bottomExtraPadding),
    ) {
        item(key = "top-inset") {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        }
        item(key = "header") {
            HomeHeader(state, showImportButton, onEvent, Modifier.padding(horizontal = horizontalPadding))
        }
        if (state.isEmpty) {
            item(key = "empty") {
                HomeEmptyState(
                    onImportClick = { onEvent(HomeEvent.ImportClicked) },
                    modifier = Modifier.padding(horizontal = horizontalPadding),
                )
            }
        }
        state.continueListening?.let { item ->
            item(key = "continue") {
                Column(
                    Modifier
                        .padding(horizontal = horizontalPadding)
                        .padding(top = SectionGap),
                    verticalArrangement = Arrangement.spacedBy(SectionHeaderGap),
                ) {
                    SectionHeader(title = stringResource(R.string.home_section_continue))
                    ContinueListeningCard(
                        state = item.toCardState(),
                        onOpen = { onEvent(HomeEvent.ContinueListeningClicked(item.episodeId)) },
                        onTogglePlay = { onEvent(HomeEvent.TogglePlayClicked(item.episodeId)) },
                    )
                }
            }
        }
        if (state.subscriptions.isNotEmpty()) {
            item(key = "subscriptions") {
                Column(
                    Modifier.padding(top = SectionGap),
                    verticalArrangement = Arrangement.spacedBy(SectionHeaderGap),
                ) {
                    SectionHeader(
                        title = stringResource(R.string.home_section_subscriptions),
                        actionLabel = stringResource(R.string.home_section_subscriptions_all, state.subscriptions.size),
                        onAction = { onEvent(HomeEvent.AllSubscriptionsClicked) },
                        modifier = Modifier.padding(horizontal = horizontalPadding),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = horizontalPadding),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(state.subscriptions, key = { it.podcastId }) { podcast ->
                            PodcastGridItem(
                                title = podcast.title,
                                onClick = { onEvent(HomeEvent.PodcastClicked(podcast.podcastId)) },
                                modifier = Modifier.width(SubscriptionItemWidth),
                                hasUpdate = podcast.hasUpdate,
                            )
                        }
                    }
                }
            }
        }
        if (state.latestEpisodes.isNotEmpty()) {
            item(key = "latest-header") {
                SectionHeader(
                    title = stringResource(R.string.home_section_latest),
                    hint = stringResource(R.string.home_pull_to_refresh),
                    modifier = Modifier
                        .padding(horizontal = horizontalPadding)
                        .padding(top = SectionGap, bottom = 8.dp),
                )
            }
            items(state.latestEpisodes, key = { it.episodeId }) { episode ->
                EpisodeListItem(
                    state = episode.toItemState(),
                    onClick = { onEvent(HomeEvent.EpisodeClicked(episode.episodeId)) },
                    modifier = Modifier
                        .padding(horizontal = horizontalPadding)
                        .padding(top = EpisodeGap),
                    trailing = {
                        EpisodeDownloadButton(onClick = { onEvent(HomeEvent.DownloadClicked(episode.episodeId)) })
                    },
                )
            }
        }
        item(key = "bottom-inset") {
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

/** 页头：EchoPod + "11月24日 · 3 个节目有更新"；右侧搜索按钮，Compact 再加"导入"。 */
@Composable
private fun HomeHeader(
    state: HomeUiState,
    showImportButton: Boolean,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary,
            )
            state.today?.let { today ->
                val date = stringResource(R.string.time_month_day, today.monthValue, today.dayOfMonth)
                Text(
                    text = if (state.updatedPodcastCount > 0) {
                        stringResource(R.string.home_subtitle_updates, date, state.updatedPodcastCount)
                    } else {
                        date
                    },
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(HeaderButtonGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SearchButton(onClick = { onEvent(HomeEvent.SearchClicked) })
            if (showImportButton) {
                EchoPodButton(
                    text = stringResource(R.string.action_import),
                    onClick = { onEvent(HomeEvent.ImportClicked) },
                    variant = ButtonVariant.Ink,
                    leadingIcon = R.drawable.ic_add,
                )
            }
        }
    }
}

/** 48dp 圆形搜索按钮：`container` 底、图标 22（Main.dc.html 页头）。 */
@Composable
private fun SearchButton(onClick: () -> Unit) {
    val colors = EchoPodTheme.colors
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(colors.container)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = stringResource(R.string.action_search),
            modifier = Modifier.size(22.dp),
            tint = colors.textPrimary,
        )
    }
}

/**
 * 没有订阅时的导入引导。设计稿没有这个状态，按 Quiet Paper 组合：
 * 订阅图标 48（`textSecondary`）+ 标题（`titleMedium`）+ 说明（`bodyMedium`）+ 墨色"导入播客"按钮。
 * Medium / Expanded 页头没有"导入"按钮，这里的按钮是首页唯一的导入入口（Rail 的 + 之外）。
 */
@Composable
private fun HomeEmptyState(onImportClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_nav_subscriptions),
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = colors.textSecondary,
        )
        Text(
            text = stringResource(R.string.home_empty_title),
            modifier = Modifier.padding(top = 16.dp),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
        )
        Text(
            text = stringResource(R.string.home_empty_message),
            modifier = Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        EchoPodButton(
            text = stringResource(R.string.action_import_podcast),
            onClick = onImportClick,
            modifier = Modifier.padding(top = 20.dp),
            variant = ButtonVariant.Ink,
            leadingIcon = R.drawable.ic_add,
        )
    }
}

@Composable
private fun HomeContinueListening.toCardState() = ContinueListeningState(
    podcastTitle = podcastTitle,
    source = episodeNumber?.let { stringResource(R.string.home_continue_source, podcastTitle, it) } ?: podcastTitle,
    title = title,
    remaining = stringResource(R.string.home_continue_remaining, remainingMinutes),
    progress = progress,
    time = stringResource(R.string.home_continue_time, formatMinutesSeconds(positionMs), formatMinutesSeconds(durationMs)),
    isPlaying = false, // 阶段 4 接入真实播放后，由"当前播放的是不是这一集"决定
)

@Composable
private fun HomeEpisode.toItemState() = EpisodeListItemState(
    title = title,
    podcastTitle = podcastTitle,
    meta = stringResource(
        R.string.home_episode_meta,
        podcastTitle,
        relativeTimeText(published),
        remainingMinutes?.let { stringResource(R.string.home_episode_remaining, it) } ?: durationText(durationMinutes),
    ),
    status = status,
    listenProgress = listenProgress,
)

// ---- 预览：与 01-首页.png、14-首页-深色.png 对比 ----

@Preview(name = "Home · Light", widthDp = 390, heightDp = 1400)
@Composable
private fun HomeScreenLightPreview() {
    EchoPodTheme(darkTheme = false) {
        HomeScreen(
            state = sampleHomeUiState(),
            showImportButton = true,
            onEvent = {},
            modifier = Modifier.background(EchoPodTheme.colors.background),
        )
    }
}

@Preview(name = "Home · Dark", widthDp = 390, heightDp = 1400)
@Composable
private fun HomeScreenDarkPreview() {
    EchoPodTheme(darkTheme = true) {
        HomeScreen(
            state = sampleHomeUiState(),
            showImportButton = true,
            onEvent = {},
            modifier = Modifier.background(EchoPodTheme.colors.background),
        )
    }
}

@Preview(name = "Home · Empty", widthDp = 390, heightDp = 700)
@Composable
private fun HomeScreenEmptyPreview() {
    EchoPodTheme(darkTheme = false) {
        HomeScreen(
            state = HomeUiState(isLoading = false, today = sampleHomeUiState().today),
            showImportButton = true,
            onEvent = {},
            modifier = Modifier.background(EchoPodTheme.colors.background),
        )
    }
}
```

**说明：**

- **整页一个 `LazyColumn`**，"最新更新"的每一集是独立的 `item`（`key = episodeId`）：最新更新可能有 20 条，用 `items` 才能按需组合；订阅行是一个 `item`，里面套 `LazyRow` 横向滑动。
- **`rememberLazyListState()`**：切 Tab、折叠 / 展开后回到首页，滚动位置保留（和 `TopLevelPlaceholder` 同样的机制）。
- **`HomeListTag`**：Step 9 的 UI 测试用它滚动列表。
- **搜索按钮用 `Box` + `clickable`**：设计稿是 48dp 实心圆，M3 `IconButton` 的可见区域只有 40dp（与继续收听卡片的播放键同理）。
- **加载中**：页头照常显示，三个区块和空状态都不显示，避免启动时闪一下"还没有订阅"。

### 6.3 `HomeSampleState.kt`

> **文件**：新建 `app/src/main/java/com/echopod/presentation/feature/home/HomeSampleState.kt`，`package com.echopod.presentation.feature.home`

```kotlin
package com.echopod.presentation.feature.home

import com.echopod.data.podcast.SampleLibrary
import com.echopod.domain.podcast.model.EpisodeWithPodcast
import java.time.Instant
import java.time.ZoneId

/**
 * 预览与 UI 测试共用的首页状态：样本数据 + 固定时间（设计稿的"今天"，北京时间 11月24日 10:00）。
 *
 * 只给 `@Preview` 和 `androidTest` 用；运行时首页的数据来自 [HomeViewModel]，不经过这里。
 * 这里按 UseCase 的规则手动排好序，避免预览里收集 Flow。
 */
internal fun sampleHomeUiState(
    now: Instant = Instant.parse("2026-11-24T02:00:00Z"),
    zone: ZoneId = ZoneId.of("Asia/Shanghai"),
): HomeUiState {
    val library = SampleLibrary(now)
    val podcasts = library.podcasts.associateBy { it.id }
    val latest = library.episodes
        .sortedByDescending { it.publishedAt }
        .map { EpisodeWithPodcast(it, podcasts.getValue(it.podcastId)) }
    return buildHomeUiState(
        subscriptions = library.podcasts.sortedByDescending { it.lastUpdatedAt },
        latestEpisodes = latest,
        continueListening = latest.first { it.episode.id == "night-radio-87" },
        now = now,
        zone = zone,
    )
}
```

- 只有 `HomeScreen.kt` 的预览和 `HomeScreenTest` 调用；它引用了 data 层的 `SampleLibrary`，运行时代码不经过这里。

**效果**（模拟器 Compact 宽度 412dp，浅色；封面颜色由标题哈希决定，与设计稿手选的颜色不同属于预期）：

<img src="../assets/week-02-home-tuesday-compact.png" width="320" alt="第 2 周周二首页骨架（Compact）">

---

## Step 7：导航接入首页 ViewModel

### 7.1 `EchoPodNavHost`

> **文件**：修改 `app/src/main/java/com/echopod/presentation/navigation/EchoPodNavHost.kt`，`package com.echopod.presentation.navigation`

1. import：删除 `com.echopod.presentation.feature.home.HomeScreen`，新增

   ```kotlin
   import androidx.hilt.navigation.compose.hiltViewModel
   import com.echopod.presentation.feature.home.HomeRoute
   import com.echopod.presentation.feature.home.HomeViewModel
   ```

2. 函数参数在 `hasMiniPlayer` 之后加一个（KDoc 里同时补一行 `@param homeViewModel`）：

   ```kotlin
       hasMiniPlayer: Boolean = false,
       homeViewModel: @Composable () -> HomeViewModel = { hiltViewModel() },
       modifier: Modifier = Modifier,
   ```

3. 首页目的地改为：

   ```kotlin
           composable<HomeRoute> {
               HomeRoute(
                   viewModel = homeViewModel(),
                   showImportButton = layout == NavigationLayout.BottomBar,
                   onImportClick = onImportClick,
                   onOpenSubscriptions = { appState.navigateToTopLevel(TopLevelDestination.SUBSCRIPTIONS) },
                   onOpenDiscover = { appState.navigateToTopLevel(TopLevelDestination.DISCOVER) },
                   horizontalPadding = horizontalPadding,
                   bottomExtraPadding = bottomExtraPadding,
               )
           }
   ```

- `homeViewModel()` 在 `composable<HomeRoute> { }` 里面调用，此时 `LocalViewModelStoreOwner` 是首页的返回栈条目，`hiltViewModel()` 创建的 ViewModel 跟随首页条目存活（切 Tab 时因为 `saveState` 不会销毁）。
- `TopLevelDestination` 与 `EchoPodNavHost` 同包，不用 import。

### 7.2 `EchoPodApp`

> **文件**：修改 `app/src/main/java/com/echopod/presentation/shell/EchoPodApp.kt`，`package com.echopod.presentation.shell`

1. 新增 `import com.echopod.presentation.feature.home.HomeViewModel`。
2. 参数与透传：

   ```kotlin
   fun EchoPodApp(
       appState: EchoPodAppState = rememberEchoPodAppState(),
       viewModel: MainShellViewModel = hiltViewModel(),
       homeViewModel: @Composable () -> HomeViewModel = { hiltViewModel() },
   ) {
       // …
           EchoPodNavHost(
               appState = appState,
               onImportClick = onImportClick,
               hasMiniPlayer = uiState.nowPlaying != null,
               homeViewModel = homeViewModel,
           )
   ```

3. KDoc 在"[viewModel] 在 NavHost 外获取…"一段后补一句：`[homeViewModel] 同理，但在 NavHost 的首页目的地里才调用，作用域是首页的返回栈条目。`

`MainActivity` 不用改：它调用 `EchoPodApp()`，默认参数就是 `hiltViewModel()`。

---

## Step 8：更新 `EchoPodAppTest`

> **文件**：修改 `app/src/androidTest/java/com/echopod/presentation/shell/EchoPodAppTest.kt`，`package com.echopod.presentation.shell`

首页不再是占位列表，"首页 · 第 1 项"不存在了；测试宿主也没有 Hilt，需要手动给首页 ViewModel。

1. 新增 import：

   ```kotlin
   import androidx.lifecycle.viewmodel.compose.viewModel
   import com.echopod.data.podcast.FakePodcastRepository
   import com.echopod.domain.podcast.usecase.ObserveContinueListeningUseCase
   import com.echopod.domain.podcast.usecase.ObserveLatestEpisodesUseCase
   import com.echopod.domain.podcast.usecase.ObserveSubscriptionsUseCase
   import com.echopod.presentation.feature.home.HomeViewModel
   import java.time.Clock
   ```

2. 在 `createViewModel()` 前加：

   ```kotlin
       /** 首页 ViewModel：样本数据 + 系统时钟，同样不经过 Hilt。 */
       private fun createHomeViewModel(): HomeViewModel {
           val repository = FakePodcastRepository()
           return HomeViewModel(
               observeSubscriptions = ObserveSubscriptionsUseCase(repository),
               observeLatestEpisodes = ObserveLatestEpisodesUseCase(repository, repository),
               observeContinueListening = ObserveContinueListeningUseCase(repository, repository),
               clock = Clock.systemDefaultZone(),
           )
       }
   ```

3. `TestApp` 里给 `EchoPodApp` 传入：

   ```kotlin
               EchoPodApp(
                   appState = rememberEchoPodAppState(navigationLayout = layout),
                   viewModel = viewModel,
                   homeViewModel = { viewModel { createHomeViewModel() } },
               )
   ```

   `viewModel { }`（lifecycle-viewmodel-compose）用当前的 `ViewModelStoreOwner`——也就是首页返回栈条目——创建并缓存 ViewModel，和 App 里 `hiltViewModel()` 的作用域一致。

4. `switchTabs_keepsScrollPosition` 里切回首页后的断言改为：

   ```kotlin
           rule.onNavItem(home).performClick()
           rule.onNodeWithText(str(R.string.app_name)).assertIsDisplayed()   // 首页页头"EchoPod"
   ```

其余 5 个测试不用改：`importButton_opensAndClosesDialog` 仍能在首页页头找到"导入"，`miniPlayer_togglesPlayback` 的播放器在外壳里。

---

## Step 9：Compact 首页 UI 测试

> **文件**：新建 `app/src/androidTest/java/com/echopod/presentation/feature/home/HomeScreenTest.kt`，`package com.echopod.presentation.feature.home`

| 测试 | 断言 |
|---|---|
| `header_showsDateAndUpdatedCount` | "EchoPod"、"11月24日 · 3 个节目有更新" |
| `sections_inDesignOrder` | 继续收听 → 我的订阅 → 最新更新，从上到下 |
| `latestEpisode_metaIsFormatted` | 第一条元信息"代码与咖啡 · 2 小时前 · 48 分钟" |
| `headerButtons_sendEvents_andMeetTouchTarget` | 搜索按钮 ≥ 48dp；搜索、导入、"全部 12"分别发出对应事件 |
| `medium_hidesHeaderImportButton` | `showImportButton = false` 时没有"导入"，仍有搜索 |
| `emptyState_showsImportGuide_andNoSections` | 无订阅：显示引导、不显示区块；点"导入播客"发出导入事件 |
| `loading_showsNeitherEmptyStateNorSections` | 加载中：只有页头 |

```kotlin
package com.echopod.presentation.feature.home

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.testing.str
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * 首页 Compact 的 UI 测试：直接给无状态的 [HomeScreen] 传样本状态，不经过 ViewModel 和导航。
 */
class HomeScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val events = mutableListOf<HomeEvent>()

    private fun setHome(state: HomeUiState = sampleHomeUiState(), showImportButton: Boolean = true) {
        rule.setContent {
            EchoPodTheme {
                HomeScreen(state = state, showImportButton = showImportButton, onEvent = { events += it })
            }
        }
    }

    @Test
    fun header_showsDateAndUpdatedCount() {
        setHome()

        rule.onNodeWithText(str(R.string.app_name)).assertIsDisplayed()
        val date = str(R.string.time_month_day, 11, 24)
        rule.onNodeWithText(str(R.string.home_subtitle_updates, date, 3)).assertIsDisplayed()
    }

    @Test
    fun sections_inDesignOrder() {
        setHome()

        val continueTop = rule.onNodeWithText(str(R.string.home_section_continue)).getUnclippedBoundsInRoot().top
        val subscriptionsTop = rule.onNodeWithText(str(R.string.home_section_subscriptions)).getUnclippedBoundsInRoot().top
        rule.onNodeWithTag(HomeListTag).performScrollToNode(hasText(str(R.string.home_section_latest)))
        val latestTop = rule.onNodeWithText(str(R.string.home_section_latest)).getUnclippedBoundsInRoot().top

        assertTrue(continueTop < subscriptionsTop)
        // 滚动后"最新更新"仍在"我的订阅"下面（滚动只会让两者一起上移）
        assertTrue(rule.onNodeWithText(str(R.string.home_section_subscriptions)).getUnclippedBoundsInRoot().top < latestTop)
    }

    @Test
    fun latestEpisode_metaIsFormatted() {
        setHome()
        val meta = str(
            R.string.home_episode_meta,
            "代码与咖啡",
            str(R.string.time_hours_ago, 2),
            str(R.string.duration_minutes, 48),
        )

        rule.onNodeWithTag(HomeListTag).performScrollToNode(hasText(meta))
        rule.onNodeWithText(meta).assertIsDisplayed()
    }

    @Test
    fun headerButtons_sendEvents_andMeetTouchTarget() {
        setHome()

        rule.onNodeWithContentDescription(str(R.string.action_search))
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        rule.onNodeWithText(str(R.string.action_import)).performClick()
        rule.onNodeWithText(str(R.string.home_section_subscriptions_all, 12)).performClick()

        assertEquals(
            listOf(HomeEvent.SearchClicked, HomeEvent.ImportClicked, HomeEvent.AllSubscriptionsClicked),
            events,
        )
    }

    @Test
    fun medium_hidesHeaderImportButton() {
        setHome(showImportButton = false)

        rule.onNodeWithText(str(R.string.action_import)).assertDoesNotExist()
        rule.onNodeWithContentDescription(str(R.string.action_search)).assertIsDisplayed()
    }

    @Test
    fun emptyState_showsImportGuide_andNoSections() {
        setHome(HomeUiState(isLoading = false))

        rule.onNodeWithText(str(R.string.home_empty_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.home_section_subscriptions)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.action_import_podcast)).performClick()

        assertEquals(listOf(HomeEvent.ImportClicked), events)
    }

    @Test
    fun loading_showsNeitherEmptyStateNorSections() {
        setHome(HomeUiState())

        rule.onNodeWithText(str(R.string.app_name)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.home_empty_title)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.home_section_continue)).assertDoesNotExist()
    }
}
```

- 直接测无状态的 `HomeScreen`：不需要 ViewModel、Hilt 和导航，事件收集到一个列表里断言。
- 文案都用 `str(R.string.xxx, …)` 拼出期望值，和 `HomeScreen` 用的是同一组资源；改文案时测试不用跟着改。

---

## Step 10：验证

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
```

预期：构建通过；JVM 单测 **44** 个通过；UI 测试 **34** 个通过。

**人工检查：**

- [x] 模拟器打开 App（折叠外屏 / Compact）：页头日期是今天、"3 个节目有更新"，右侧搜索 + 导入；继续收听"夜航电台 · 第 87 期 · 剩余 23 分钟 · 38:12 / 61:05"；我的订阅可以横滑，前三个有圆点；最新更新第一条"代码与咖啡 · 2 小时前 · 48 分钟"。
- [x] 点"全部 12 ›"切到订阅 Tab；点搜索切到发现 Tab；点"导入"弹出导入对话框。
- [x] 首页往下滚 → 切到订阅 → 切回首页：停在原来的位置。
- [x] 旋转 / 折叠展开：首页内容不闪成空白（`WhileSubscribed(5_000)`）。
- [x] 临时把 `FakePodcastRepository` 的 `@Inject constructor()` 改成传空列表，确认空状态显示正常，再改回来（或只看"Home · Empty"预览）。
- [x] Android Studio 打开 `HomeScreen.kt` 看浅 / 深色 / 空状态三个预览，和 [01-首页.png](../../EchoPod-设计稿/PNG/01-手机/01-首页.png)、[14-首页-深色.png](../../EchoPod-设计稿/PNG/01-手机/14-首页-深色.png) 对比。

> **12/07 验收记录**：在 `Pixel_10_Pro_Fold` 模拟器上完成（外屏 415dp 为 Compact，内屏 852dp 为 Expanded）。6 项全部通过。
>
> - 第 3 项：切 Tab 前后的截图逐像素一致。
> - 第 4 项：旋转过程中内容一直在，没有空白；展开再折叠、旋转再转回后，滚动位置都保留。
> - 第 6 项：对照的是模拟器上的真实运行画面（浅色、深色、空状态），没有打开 Android Studio 预览。
>
> 发现的差异记在 [week-02-home-friday.md](week-02-home-friday.md) Step 5 差异表第 7、8 条。

**验收对照：设计稿 ↔ 实际画面**

截图来自 `Pixel_10_Pro_Fold` 模拟器外屏（1080×2364，约 415dp 宽），12/07 截取。

| | 设计稿 | 实际画面 |
|---|---|---|
| 浅色 | ![01-首页](../../EchoPod-设计稿/PNG/01-手机/01-首页.png) | ![验收-浅色](../assets/week-02-home-tuesday-acceptance-light.png) |
| 深色 | ![14-首页-深色](../../EchoPod-设计稿/PNG/01-手机/14-首页-深色.png) | ![验收-深色](../assets/week-02-home-tuesday-acceptance-dark.png) |

- 浅色设计稿：[01-首页.png](../../EchoPod-设计稿/PNG/01-手机/01-首页.png)，尺寸见 [Main.dc.html](../../EchoPod-设计稿/源文件（Claude设计稿HTML）/Main.dc.html)。
- 深色设计稿：[14-首页-深色.png](../../EchoPod-设计稿/PNG/01-手机/14-首页-深色.png)，尺寸见 [HomeDark.dc.html](../../EchoPod-设计稿/源文件（Claude设计稿HTML）/HomeDark.dc.html)。
- 封面颜色和首字与设计稿不同，见周五差异表第 1、5 条，已接受。

**设计稿没有画的两种状态：**

| 空状态 | 滚动后（状态栏压住内容） |
|---|---|
| ![验收-空状态](../assets/week-02-home-tuesday-acceptance-empty.png) | ![验收-滚动后](../assets/week-02-home-tuesday-acceptance-scrolled.png) |

- 空状态以 Step 6.2 的说明为准，颜色和图标规范见 [01-设计语言-QuietPaper.png](../../EchoPod-设计稿/PNG/00-设计语言/01-设计语言-QuietPaper.png)。说明文字末行只剩"来。"，见周五差异表第 8 条。
- 滚动后状态栏的时间和图标压在继续收听卡片上，见周五差异表第 7 条。
- 空状态下仍显示迷你播放器，是因为播放用的 Fake 数据和订阅数据分开；接真实数据后不会出现。

---

## 提交顺序一览

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `feat(common): add relative time and duration helpers` | `RelativeTime.kt`、`RelativeTimeTest.kt` | `RelativeTimeTest` 7 个通过 |
| 2 | `feat(home): add home ui state and view model` | `strings.xml`、`TimeText.kt`、`HomeUiState.kt`、`HomeUiStateMapper.kt`、`HomeViewModel.kt`、`TimeModule.kt`、`HomeViewModelTest.kt` | `HomeViewModelTest` 6 个通过 |
| 3 | `feat(home): show compact home screen with sample data` | `HomeRoute.kt`、`HomeScreen.kt`、`HomeSampleState.kt`、`EchoPodNavHost.kt`、`EchoPodApp.kt`、`EchoPodAppTest.kt` | UI 测试 27 个通过；模拟器首页显示样本数据 |
| 4 | `test(home): add compact home screen UI tests` | `HomeScreenTest.kt` | UI 测试 34 个通过 |

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| 首页停留跨过午夜，"2 小时前""昨天"不会自动更新 | 状态只在数据变化时重新计算；第 4 周下拉刷新、阶段 10 后台刷新会触发重算。真要实时，可以在 ViewModel 里 `combine` 一个每分钟发射的时钟 Flow |
| `hiltViewModel()` 与 `viewModel { }` 的作用域不一致导致测试通过、App 出错 | 两者都在 `composable<HomeRoute> { }` 内调用，取的都是首页返回栈条目；Step 10 人工检查"切 Tab 后滚动位置保留"可以确认 |
| 函数 `HomeRoute` 与路由对象 `HomeRoute` 同名让人困惑 | 见设计决定第 10 条；想避免就把函数改名为 `HomeEntry`，只影响 `HomeRoute.kt` 和 `EchoPodNavHost.kt` 两处 |
| 样本数据的封面颜色和设计稿不同 | 封面配色按标题哈希选择（第 1 周周三的决定），设计稿里的颜色是手选的；第 3 周接入真实封面图后以图片为准 |

---

## 下一步（本文档之外）

按调整后的 [development-schedule.md](../development-schedule.md) **第 2 周周三**：首页 Medium——"我的订阅"改为 5 列网格、最新更新 2 列、页头常驻搜索框（替换搜索按钮）、没有"导入"按钮（用 Rail 的 +），对照 [02-首页-竖向.png](../../EchoPod-设计稿/PNG/02-折叠屏/02-首页-竖向.png)。`HomeScreen` 需要一个"当前宽度档位"参数，由 `EchoPodNavHost` 按 `NavigationLayout` 传入。文档名：`week-02-home-wednesday.md`。
