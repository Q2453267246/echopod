# EchoPod 编码步骤：第 3 周周三 · 数据层 —— 网络下载、离线优先仓库与设置存储

> 架构：Clean Architecture + MVVM ｜ 本日把首页的数据源从 Fake 换成 **Room + 网络**，UI 代码不改
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 3 周周三 · 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 2 后半第 3、5 步（DataStore、仓库实现）· 整体计划 [week-03-plan.md](week-03-plan.md)
>
> 前置文档：[week-03-data-monday.md](week-03-data-monday.md)（Room）、[week-03-data-tuesday.md](week-03-data-tuesday.md)（RSS 解析）
>
> **验证情况**：2026-12-08 在临时 worktree（基于提交 `4cb5558` + 周一、周二代码）里按本文代码完整试写了一遍，你的工作区没有改动。
> - `assembleDebug` 通过。
> - `testDebugUnitTest` 共 **76** 个通过（周二 69 + 本文 7）。
> - 设备测试：本文新增的 `PodcastRepositoryImplTest` **5** 个在 `emulator-5554` 上通过（`com.echopod.data` 包共 15 个）。
> - 人工检查：装机后首页是空状态；执行 Debug 种子命令后，首页实时出现 3 个节目、"继续收听"和"最新更新"；杀进程重开数据还在（Step 8 的截图）。
> - 2026-12-09 补充：种子逻辑从接收器拆成 `DebugSeeder`，并新增 `DebugSeederTest` 3 个（Step 6.3、7.4）。在你的工作区验证：单测 76 个通过；完整 `connectedDebugAndroidTest` 63 个通过（缺第 2 周那 1 个）；装机后发广播，日志为"已写入 3 个样本节目"。

---

## 0. 现状与目标

**已完成：** Room 表和 DAO（周一）；RSS 解析与映射（周二）。首页仍然由 `FakePodcastRepository` 提供数据。

**本日要做：**

1. 结果类型 `DataResult` / `DataError`，domain 新增 `FeedPreview`，`PodcastRepository` 加 `fetchFeed` / `subscribe`（Step 1）。
2. 设置：domain `AppSettings` + `SettingsRepository`，data 用 DataStore Preferences 实现（Step 2）。
3. `FeedRemoteDataSource`：OkHttp 下载 + 边下边解析 + 错误映射（Step 3）。
4. `PodcastRepositoryImpl`：离线优先，页面只观察 Room；订阅在一个事务里写节目和单集（Step 4）。
5. Hilt：调度器、OkHttp、DataStore 模块；`PodcastModule` 绑定换成真实实现；清单加 `INTERNET`（Step 5）。
6. Debug 种子数据：一条 `adb` 命令把 3 个样本节目写进数据库（Step 6）。
7. 测试：JVM 7 个、设备 8 个（Step 7）。

**不做：** 导入页（周四、周五）；刷新订阅（第 4 周周一手动刷新，后台定时刷新在阶段 10）；设置页 UI（第 8–9 周）；首页真实封面（第 4 周周二，周五只给导入预览卡片接 Coil）。

**完成标准：**

1. 单测 76 个；设备测试 `com.echopod.data` 包 15 个、`DebugSeederTest` 3 个通过。
2. 首次安装打开首页是空状态（"还没有订阅"），不再出现 Fake 数据。
3. 执行种子命令后首页不用重启就出现内容；杀进程重开仍在。

### 设计决定

| # | 决定 | 原因 |
|---|---|---|
| 1 | `DataResult` / `DataError` 放 `core/common/result`，**纯 Kotlin** | domain 的仓库接口要用它，所以不能放 data；`core/common` 只放纯 Kotlin 的跨层类型，domain 引用它不违反"domain 不依赖 Android"。不用 `kotlin.Result`：它的失败是任意 `Throwable`，页面没法穷举文案 |
| 2 | 预览和订阅分开：`fetchFeed` **不写库**，`subscribe` 才写 | 对应设计稿的导入流程"先看预览卡片，再点订阅"。用户取消时数据库里不留垃圾 |
| 3 | 只用 OkHttp，**不引入 Retrofit** | 只有"GET 一个 XML"这一种请求，Retrofit 的接口声明、转换器都用不上；直接拿 `byteStream()` 交给解析器，边下边解析 |
| 4 | 错误映射集中在数据源：地址不合法 → `InvalidUrl`；`IOException` → `Network`；非 2xx → `Http(code)`；`RssParseException` → `NotAFeed` | 仓库和页面只看 `DataError`，不接触 OkHttp 的异常类型；周四按类型给文案 |
| 5 | `PodcastRepositoryImpl` 同时实现 `PodcastRepository` 和 `EpisodeRepository` | 和第 2 周的 `FakePodcastRepository` 一样，Hilt 只换实现类，首页 ViewModel、UseCase 一行不改 |
| 6 | 写库用 `database.withTransaction` | 节目和单集一起提交，首页的 `Flow` 只发射一次，不会闪一下"有节目、0 集" |
| 7 | 重复订阅保留收听进度 | 周一已用 `@Upsert`（不会先删后插、触发级联删除）；本文用测试 `subscribeAgain_keepsProgress` 锁住这个行为 |
| 8 | `FakePodcastRepository` **保留**，补上两个新方法 | `HomeViewModelTest`、`HomeUseCasesTest` 和 `EchoPodAppTest` 还在用它（Compose 预览走 `HomeSampleState` → `SampleLibrary`，不经过 Fake）；`fetchFeed` 只认识样本里的地址，其余返回 `NotAFeed` |
| 9 | IO 调度器用 `@IoDispatcher` 注入 | 单测里换成 `StandardTestDispatcher(testScheduler)`，和 `runTest` 共用一个调度器（否则报 "Detected use of different schedulers"） |
| 10 | 仓库测试放 **androidTest**（内存 Room + 假数据源）；数据源测试放 **JVM**（OkHttp 拦截器返回构造好的响应） | Room 需要 Android 运行时，项目没有 Robolectric；拦截器足够覆盖错误映射，不用为此引入 MockWebServer |
| 11 | 设置用 **DataStore Preferences**，不用 Proto DataStore | 十个平铺的字段，Preferences 足够；Proto 需要 protobuf 插件和 `.proto` 文件。键名写死在 `Keys` 里，发布后不能改 |
| 12 | `AppSettings` 默认值取自设计稿 `13-设置.png` | 跟随系统主题、封面取色开、1.0x、快进 30 / 快退 15 秒、自动播放下一集、拔耳机暂停、仅 Wi-Fi 下载、每 6 小时刷新、不自动下载 |
| 13 | User-Agent 写 `EchoPod/<版本> (Android)`，不带任何用户信息；超时 15 / 30 秒；10 MB HTTP 缓存 | 部分托管平台拒绝没有 UA 的请求；缓存让同一 feed 的重复预览走 304 |
| 14 | Debug 种子用**只在 debug 源集里的 `BroadcastReceiver`**，`adb shell am broadcast -n` 显式触发 | Release 包里没有这个类；显式组件广播不受 Android 8 隐式广播限制。种子节目的 `feedUrl` 用不存在的域名 `seed.echopod.debug`，不会和真实订阅冲突 |
| 15 | 种子逻辑放在普通类 **`DebugSeeder`**，接收器只负责 `goAsync()` 和切到 IO 线程；时间取自注入的 `Clock` | 接收器的依赖由 Hilt 从 App 的真实单例注入，直接测它就得真发广播、写设备上 App 的真实数据库。拆开后测试用内存 Room 直接调用 `seed()`，固定时钟让进度时间可断言 |

---

## 0.1 文件位置一览（新建 / 修改哪些文件、放在哪个包）

```text
app/src/
├── main/
│   ├── AndroidManifest.xml                                   # 修改：INTERNET（Step 5）
│   └── java/com/echopod/
│       ├── core/common/result/DataResult.kt                  # 新建（Step 1）
│       ├── domain/
│       │   ├── podcast/model/FeedPreview.kt                  # 新建（Step 1）
│       │   ├── podcast/repository/PodcastRepository.kt      # 修改：fetchFeed、subscribe（Step 1）
│       │   └── settings/                                     # 新建包
│       │       ├── model/AppSettings.kt                      # 新建（Step 2）
│       │       └── repository/SettingsRepository.kt          # 新建（Step 2）
│       ├── data/
│       │   ├── settings/SettingsRepositoryImpl.kt            # 新建（Step 2）
│       │   └── podcast/
│       │       ├── remote/FeedRemoteDataSource.kt            # 新建（Step 3）
│       │       ├── PodcastRepositoryImpl.kt                  # 新建（Step 4）
│       │       └── FakePodcastRepository.kt                  # 修改：补两个方法（Step 4）
│       └── di/
│           ├── DispatchersModule.kt                          # 新建（Step 5）
│           ├── NetworkModule.kt                              # 新建（Step 5）
│           ├── SettingsModule.kt                             # 新建（Step 5）
│           └── PodcastModule.kt                              # 修改：换成真实实现（Step 5）
├── debug/                                                    # 新建源集
│   ├── AndroidManifest.xml                                   # 新建（Step 6）
│   ├── assets/seed/*.xml                                     # 新建：复制 3 份样本（Step 6）
│   └── java/com/echopod/debug/
│       ├── DebugSeeder.kt                                    # 新建（Step 6）
│       └── DebugSeedReceiver.kt                              # 新建（Step 6）
├── test/java/com/echopod/data/
│   ├── podcast/remote/OkHttpFeedRemoteDataSourceTest.kt      # 新建（Step 7）
│   └── settings/SettingsRepositoryImplTest.kt                # 新建（Step 7）
└── androidTest/java/com/echopod/
    ├── data/podcast/PodcastRepositoryImplTest.kt             # 新建（Step 7）
    └── debug/DebugSeederTest.kt                              # 新建（Step 7）
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `DataResult.kt` | `app/src/main/java/com/echopod/core/common/result/DataResult.kt` | `com.echopod.core.common.result` | 新建 | Step 1 |
| `FeedPreview.kt` | `app/src/main/java/com/echopod/domain/podcast/model/FeedPreview.kt` | `com.echopod.domain.podcast.model` | 新建 | Step 1 |
| `PodcastRepository.kt` | `app/src/main/java/com/echopod/domain/podcast/repository/PodcastRepository.kt` | `com.echopod.domain.podcast.repository` | 修改 | Step 1 |
| `AppSettings.kt` | `app/src/main/java/com/echopod/domain/settings/model/AppSettings.kt` | `com.echopod.domain.settings.model` | 新建 | Step 2 |
| `SettingsRepository.kt` | `app/src/main/java/com/echopod/domain/settings/repository/SettingsRepository.kt` | `com.echopod.domain.settings.repository` | 新建 | Step 2 |
| `SettingsRepositoryImpl.kt` | `app/src/main/java/com/echopod/data/settings/SettingsRepositoryImpl.kt` | `com.echopod.data.settings` | 新建 | Step 2 |
| `FeedRemoteDataSource.kt` | `app/src/main/java/com/echopod/data/podcast/remote/FeedRemoteDataSource.kt` | `com.echopod.data.podcast.remote` | 新建 | Step 3 |
| `PodcastRepositoryImpl.kt` | `app/src/main/java/com/echopod/data/podcast/PodcastRepositoryImpl.kt` | `com.echopod.data.podcast` | 新建 | Step 4 |
| `FakePodcastRepository.kt` | `app/src/main/java/com/echopod/data/podcast/FakePodcastRepository.kt` | `com.echopod.data.podcast` | 修改 | Step 4 |
| `DispatchersModule.kt` | `app/src/main/java/com/echopod/di/DispatchersModule.kt` | `com.echopod.di` | 新建 | Step 5 |
| `NetworkModule.kt` | `app/src/main/java/com/echopod/di/NetworkModule.kt` | `com.echopod.di` | 新建 | Step 5 |
| `SettingsModule.kt` | `app/src/main/java/com/echopod/di/SettingsModule.kt` | `com.echopod.di` | 新建 | Step 5 |
| `PodcastModule.kt` | `app/src/main/java/com/echopod/di/PodcastModule.kt` | `com.echopod.di` | 修改 | Step 5 |
| `AndroidManifest.xml`（main） | `app/src/main/AndroidManifest.xml` | —（清单） | 修改 | Step 5 |
| `AndroidManifest.xml`（debug） | `app/src/debug/AndroidManifest.xml` | —（清单，只合并进 debug） | 新建 | Step 6 |
| 种子样本 ×3 | `app/src/debug/assets/seed/{chinese_indie,hosted_english,podcasting20_chapters}.xml` | —（资源） | 新建（复制） | Step 6 |
| `DebugSeeder.kt` | `app/src/debug/java/com/echopod/debug/DebugSeeder.kt` | `com.echopod.debug` | 新建 | Step 6 |
| `DebugSeedReceiver.kt` | `app/src/debug/java/com/echopod/debug/DebugSeedReceiver.kt` | `com.echopod.debug` | 新建 | Step 6 |
| `OkHttpFeedRemoteDataSourceTest.kt` | `app/src/test/java/com/echopod/data/podcast/remote/OkHttpFeedRemoteDataSourceTest.kt` | `com.echopod.data.podcast.remote` | 新建 | Step 7 |
| `SettingsRepositoryImplTest.kt` | `app/src/test/java/com/echopod/data/settings/SettingsRepositoryImplTest.kt` | `com.echopod.data.settings` | 新建 | Step 7 |
| `PodcastRepositoryImplTest.kt` | `app/src/androidTest/java/com/echopod/data/podcast/PodcastRepositoryImplTest.kt` | `com.echopod.data.podcast` | 新建 | Step 7 |
| `DebugSeederTest.kt` | `app/src/androidTest/java/com/echopod/debug/DebugSeederTest.kt` | `com.echopod.debug` | 新建 | Step 7 |

**为什么这样放：**

- **`core/common/result/`**：跨 domain、data、presentation 三层的纯 Kotlin 类型（设计决定 1）。周四的 `UiMessage` 放平行的 `core/common/message/`。
- **`domain/settings/`、`data/settings/`**：设置是独立的功能，不属于 podcast；按路线图 §3.1 `domain/<feature>/`、`data/<feature>/` 平行建包。
- **`PodcastRepositoryImpl` 放 `data/podcast/` 根目录**：它组合 `local/`（DAO）和 `remote/`（数据源），和第 2 周的 `FakePodcastRepository` 同级。
- **`FeedRemoteDataSource` 放 `data/podcast/remote/`**：和周二的 `RssFeedMapper` 同包；接口和 OkHttp 实现放同一个文件，因为目前只有这一个实现。
- **`di/`**：Hilt 模块统一放这里（第 2 周已有 `PodcastModule`，周一加了 `DatabaseModule`）。`@IoDispatcher` 注解和它的模块放同一个文件。
- **`src/debug/`**：Android 的 debug 源集，只参与 debug 构建；`com.echopod.debug` 包名表明它不属于任何正式分层。
- **测试**：与被测类同包；仓库测试因为要真实 Room 放 androidTest（设计决定 10）。`DebugSeederTest` 也放 androidTest：它要读 App 里的 `assets/seed/`，而 `connectedDebugAndroidTest` 编译时能看到 debug 源集里的类。

---

## Step 0：开工前

1. 周一、周二的提交已完成，单测 69 个通过。
2. 模拟器能联网（Step 8 不需要，周五需要）。

---

## Step 1：结果类型、预览模型、仓库接口

### 1.1 `DataResult` / `DataError`

**文件**：`core/common/result/DataResult.kt`（包 `com.echopod.core.common.result`）。

```kotlin
package com.echopod.core.common.result

/**
 * 可能失败的数据操作的结果（网络请求、解析）。纯 Kotlin，domain 层可以直接用。
 *
 * 不用 `kotlin.Result`：它的失败是任意 `Throwable`，调用方要猜类型；这里失败只有 [DataError] 几种，`when` 能穷举。
 */
sealed interface DataResult<out T> {
    data class Success<T>(val data: T) : DataResult<T>
    data class Failure(val error: DataError) : DataResult<Nothing>
}

/** 数据层能报告的错误。页面按类型给出文案（`UiMessage`，周四），不显示异常信息。 */
sealed interface DataError {
    /** 断网、超时、DNS 失败等。 */
    data object Network : DataError

    /** 服务器返回非 2xx。 */
    data class Http(val code: Int) : DataError

    /** 拿到了内容，但不是 RSS（网页、格式错误、被截断）。 */
    data object NotAFeed : DataError

    /** 地址格式不对，无法发起请求。 */
    data object InvalidUrl : DataError
}
```

### 1.2 `FeedPreview`

**文件**：`domain/podcast/model/FeedPreview.kt`（包 `com.echopod.domain.podcast.model`）。

```kotlin
package com.echopod.domain.podcast.model

/**
 * 导入时的预览：拉取、解析了 feed，但**还没有写入数据库**。用户点"订阅"后才交给仓库保存。
 *
 * @param podcast 节目信息，`isSubscribed` 为 false。
 * @param episodes 可播放的单集，按发布时间从新到旧；数量就是预览卡片的"可导入单集"。
 * @param isAlreadySubscribed 这个地址已经订阅过：预览卡片显示"已在订阅中"，不能重复订阅。
 */
data class FeedPreview(
    val podcast: Podcast,
    val episodes: List<Episode>,
    val isAlreadySubscribed: Boolean,
)
```

### 1.3 `PodcastRepository`

**文件**：`domain/podcast/repository/PodcastRepository.kt`（包 `com.echopod.domain.podcast.repository`）。在第 2 周的接口上加两个方法：

```kotlin
package com.echopod.domain.podcast.repository

import com.echopod.core.common.result.DataResult
import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.model.Podcast
import kotlinx.coroutines.flow.Flow

interface PodcastRepository {
    /** 所有已订阅的节目；订阅、退订、刷新后重新发射。顺序不做保证，由 UseCase 排序。 */
    fun observeSubscriptions(): Flow<List<Podcast>>

    /** 拉取并解析 [feedUrl]，**不写库**。[feedUrl] 应该已经规范化（`FeedUrl.normalize`）。 */
    suspend fun fetchFeed(feedUrl: String): DataResult<FeedPreview>

    /** 把预览的节目和单集写入数据库并标记为已订阅；已有的收听进度保留。 */
    suspend fun subscribe(preview: FeedPreview)
}
```

加完后 `FakePodcastRepository` 会编译失败，Step 4.2 补上。

---

## Step 2：设置

### 2.1 `AppSettings`

**文件**：`domain/settings/model/AppSettings.kt`（包 `com.echopod.domain.settings.model`）。

```kotlin
package com.echopod.domain.settings.model

/**
 * 用户设置。默认值来自设计稿 [13-设置.png]（跟随系统、1.0x、快进 30 秒 / 快退 15 秒、每 6 小时刷新等）。
 *
 * 本周只建好存取，设置页在第 8–9 周（阶段 12）。
 */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val dynamicCoverColor: Boolean = true,
    val defaultSpeed: Float = 1.0f,
    val skipForwardSeconds: Int = 30,
    val skipBackSeconds: Int = 15,
    val autoPlayNext: Boolean = true,
    val pauseOnHeadsetUnplug: Boolean = true,
    val wifiOnlyDownload: Boolean = true,
    val refreshIntervalHours: Int = 6,
    val autoDownloadNew: Boolean = false,
)

enum class ThemeMode { System, Light, Dark }
```

### 2.2 `SettingsRepository`

**文件**：`domain/settings/repository/SettingsRepository.kt`（包 `com.echopod.domain.settings.repository`）。

只有一个 `update(transform)` 而不是每个字段一个 setter：设置页改任何一项都是同一个调用，读—改—写在 DataStore 的一次 `edit` 里完成，不会两次修改互相覆盖。

```kotlin
package com.echopod.domain.settings.repository

import com.echopod.domain.settings.model.AppSettings
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    /** 当前设置；没有存过的项取 [AppSettings] 的默认值。 */
    val settings: Flow<AppSettings>

    /** 原子地读取—修改—写回。 */
    suspend fun update(transform: (AppSettings) -> AppSettings)
}
```

### 2.3 `SettingsRepositoryImpl`

**文件**：`data/settings/SettingsRepositoryImpl.kt`（包 `com.echopod.data.settings`）。

`themeMode` 存枚举名；读到不认识的名字（以后删了某个选项）时回到默认值，而不是崩溃。

```kotlin
package com.echopod.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.echopod.domain.settings.model.AppSettings
import com.echopod.domain.settings.model.ThemeMode
import com.echopod.domain.settings.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** DataStore Preferences 实现。每个字段一个键；没存过的键取 [AppSettings] 的默认值。 */
@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = dataStore.data.map { it.toSettings() }

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { prefs -> prefs.write(transform(prefs.toSettings())) }
    }

    private fun Preferences.toSettings(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            themeMode = this[Keys.themeMode]?.let { name -> ThemeMode.entries.find { it.name == name } }
                ?: defaults.themeMode,
            dynamicCoverColor = this[Keys.dynamicCoverColor] ?: defaults.dynamicCoverColor,
            defaultSpeed = this[Keys.defaultSpeed] ?: defaults.defaultSpeed,
            skipForwardSeconds = this[Keys.skipForwardSeconds] ?: defaults.skipForwardSeconds,
            skipBackSeconds = this[Keys.skipBackSeconds] ?: defaults.skipBackSeconds,
            autoPlayNext = this[Keys.autoPlayNext] ?: defaults.autoPlayNext,
            pauseOnHeadsetUnplug = this[Keys.pauseOnHeadsetUnplug] ?: defaults.pauseOnHeadsetUnplug,
            wifiOnlyDownload = this[Keys.wifiOnlyDownload] ?: defaults.wifiOnlyDownload,
            refreshIntervalHours = this[Keys.refreshIntervalHours] ?: defaults.refreshIntervalHours,
            autoDownloadNew = this[Keys.autoDownloadNew] ?: defaults.autoDownloadNew,
        )
    }

    private fun MutablePreferences.write(settings: AppSettings) {
        this[Keys.themeMode] = settings.themeMode.name
        this[Keys.dynamicCoverColor] = settings.dynamicCoverColor
        this[Keys.defaultSpeed] = settings.defaultSpeed
        this[Keys.skipForwardSeconds] = settings.skipForwardSeconds
        this[Keys.skipBackSeconds] = settings.skipBackSeconds
        this[Keys.autoPlayNext] = settings.autoPlayNext
        this[Keys.pauseOnHeadsetUnplug] = settings.pauseOnHeadsetUnplug
        this[Keys.wifiOnlyDownload] = settings.wifiOnlyDownload
        this[Keys.refreshIntervalHours] = settings.refreshIntervalHours
        this[Keys.autoDownloadNew] = settings.autoDownloadNew
    }

    /** 键名一旦发布就不能改（改了等于丢掉用户的设置）。 */
    private object Keys {
        val themeMode = stringPreferencesKey("theme_mode")
        val dynamicCoverColor = booleanPreferencesKey("dynamic_cover_color")
        val defaultSpeed = floatPreferencesKey("default_speed")
        val skipForwardSeconds = intPreferencesKey("skip_forward_seconds")
        val skipBackSeconds = intPreferencesKey("skip_back_seconds")
        val autoPlayNext = booleanPreferencesKey("auto_play_next")
        val pauseOnHeadsetUnplug = booleanPreferencesKey("pause_on_headset_unplug")
        val wifiOnlyDownload = booleanPreferencesKey("wifi_only_download")
        val refreshIntervalHours = intPreferencesKey("refresh_interval_hours")
        val autoDownloadNew = booleanPreferencesKey("auto_download_new")
    }
}
```

---

## Step 3：下载 feed

**文件**：`data/podcast/remote/FeedRemoteDataSource.kt`（包 `com.echopod.data.podcast.remote`）。

`RssParser` 周二已有 `@Inject constructor()`（用 `Xml::newPullParser`），这里直接注入。

```kotlin
package com.echopod.data.podcast.remote

import com.echopod.core.common.result.DataError
import com.echopod.core.common.result.DataResult
import com.echopod.data.podcast.remote.rss.RssFeed
import com.echopod.data.podcast.remote.rss.RssParseException
import com.echopod.data.podcast.remote.rss.RssParser
import com.echopod.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject

/** 下载并解析一个 feed。抽成接口，仓库测试里用 Fake 代替网络。 */
interface FeedRemoteDataSource {
    suspend fun fetch(feedUrl: String): DataResult<RssFeed>
}

/**
 * OkHttp 实现：在 IO 线程同步请求，边下载边解析（不把整个 XML 读进内存）。
 *
 * 错误映射：地址无法解析 → [DataError.InvalidUrl]；IO 异常（断网、超时）→ [DataError.Network]；
 * 非 2xx → [DataError.Http]；不是 RSS → [DataError.NotAFeed]。
 */
class OkHttpFeedRemoteDataSource @Inject constructor(
    private val client: OkHttpClient,
    private val parser: RssParser,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : FeedRemoteDataSource {

    override suspend fun fetch(feedUrl: String): DataResult<RssFeed> = withContext(ioDispatcher) {
        val url = feedUrl.toHttpUrlOrNull() ?: return@withContext DataResult.Failure(DataError.InvalidUrl)
        val request = Request.Builder().url(url).build()
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    DataResult.Failure(DataError.Http(response.code))
                } else {
                    DataResult.Success(parser.parse(response.body.byteStream()))
                }
            }
        } catch (e: RssParseException) {
            DataResult.Failure(DataError.NotAFeed)
        } catch (e: IOException) {
            DataResult.Failure(DataError.Network)
        }
    }
}
```

---

## Step 4：仓库

### 4.1 `PodcastRepositoryImpl`

**文件**：`data/podcast/PodcastRepositoryImpl.kt`（包 `com.echopod.data.podcast`）。

数据流：

```text
fetchFeed ──▶ remote.fetch ──▶ toParsedFeed ──▶ 查库判断是否已订阅 ──▶ FeedPreview（不写库）
subscribe ──▶ withTransaction { upsert 节目; upsertAll 单集 } ──▶ Room 通知 ──▶ 首页 Flow 重新发射
```

`fetchFeed` 的 `feedUrl` 由调用方规范化（周四 `PreviewFeedUseCase` 里调用 `FeedUrl.normalize`），仓库不再处理。

```kotlin
package com.echopod.data.podcast

import androidx.room.withTransaction
import com.echopod.core.common.result.DataResult
import com.echopod.data.local.EchoPodDatabase
import com.echopod.data.podcast.local.EpisodeDao
import com.echopod.data.podcast.local.EpisodeWithProgress
import com.echopod.data.podcast.local.PodcastDao
import com.echopod.data.podcast.local.PodcastWithEpisodeCount
import com.echopod.data.podcast.local.toDomain
import com.echopod.data.podcast.local.toEntity
import com.echopod.data.podcast.remote.FeedRemoteDataSource
import com.echopod.data.podcast.remote.toParsedFeed
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.model.Podcast
import com.echopod.domain.podcast.repository.EpisodeRepository
import com.echopod.domain.podcast.repository.PodcastRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 离线优先的节目仓库（路线图 §3.5）：页面只观察数据库；网络结果先写库，数据库再通知页面。
 *
 * 同时实现 [PodcastRepository] 和 [EpisodeRepository]，和 `FakePodcastRepository` 一样，Hilt 绑定只换实现类。
 */
@Singleton
class PodcastRepositoryImpl @Inject constructor(
    private val database: EchoPodDatabase,
    private val podcastDao: PodcastDao,
    private val episodeDao: EpisodeDao,
    private val remote: FeedRemoteDataSource,
) : PodcastRepository, EpisodeRepository {

    override fun observeSubscriptions(): Flow<List<Podcast>> =
        podcastDao.observeSubscribed().map { list -> list.map(PodcastWithEpisodeCount::toDomain) }

    override fun observeLatestEpisodes(limit: Int): Flow<List<Episode>> =
        episodeDao.observeLatest(limit).map { list -> list.map(EpisodeWithProgress::toDomain) }

    override fun observeRecentlyPlayed(limit: Int): Flow<List<Episode>> =
        episodeDao.observeRecentlyPlayed(limit).map { list -> list.map(EpisodeWithProgress::toDomain) }

    override suspend fun fetchFeed(feedUrl: String): DataResult<FeedPreview> =
        when (val result = remote.fetch(feedUrl)) {
            is DataResult.Failure -> result
            is DataResult.Success -> {
                val parsed = result.data.toParsedFeed(feedUrl)
                val existing = podcastDao.getById(parsed.podcast.id)
                DataResult.Success(
                    FeedPreview(
                        podcast = parsed.podcast,
                        episodes = parsed.episodes,
                        isAlreadySubscribed = existing?.isSubscribed == true,
                    ),
                )
            }
        }

    override suspend fun subscribe(preview: FeedPreview) {
        upsertFeed(preview.podcast.copy(isSubscribed = true), preview.episodes)
    }

    /**
     * 在一个事务里写节目和单集：首页的 `Flow` 只在事务提交后发射一次，不会看到"有节目没单集"的中间状态。
     * 第 4 周刷新订阅时复用。
     */
    private suspend fun upsertFeed(podcast: Podcast, episodes: List<Episode>) {
        database.withTransaction {
            podcastDao.upsert(podcast.toEntity())
            episodeDao.upsertAll(episodes.map(Episode::toEntity))
        }
    }
}
```

### 4.2 `FakePodcastRepository`

**文件**：`data/podcast/FakePodcastRepository.kt`（包 `com.echopod.data.podcast`）。修改类注释，并在类末尾补两个方法（前面的代码不变）：

```kotlin
/**
 * 内存里的节目与单集，同时实现 [PodcastRepository] 和 [EpisodeRepository]。
 *
 * 第 3 周周三起 App 改用 `PodcastRepositoryImpl`；这个类留给预览和测试使用。
 */
```

```kotlin
    /** 只认识样本里已有节目的地址；其他地址当作"不是 RSS"。 */
    override suspend fun fetchFeed(feedUrl: String): DataResult<FeedPreview> {
        val podcast = podcastState.value.find { it.feedUrl == feedUrl }
            ?: return DataResult.Failure(DataError.NotAFeed)
        return DataResult.Success(
            FeedPreview(
                podcast = podcast,
                episodes = episodeState.value.filter { it.podcastId == podcast.id },
                isAlreadySubscribed = podcast.isSubscribed,
            ),
        )
    }

    override suspend fun subscribe(preview: FeedPreview) {
        val podcast = preview.podcast.copy(isSubscribed = true)
        podcastState.update { list -> list.filterNot { it.id == podcast.id } + podcast }
        episodeState.update { list ->
            val known = list.mapTo(HashSet()) { it.id }
            list + preview.episodes.filterNot { it.id in known }
        }
    }
```

新增 import：

```kotlin
import com.echopod.core.common.result.DataError
import com.echopod.core.common.result.DataResult
import com.echopod.domain.podcast.model.FeedPreview
import kotlinx.coroutines.flow.update
```

---

## Step 5：依赖注入与权限

### 5.1 `DispatchersModule`

**文件**：`di/DispatchersModule.kt`（包 `com.echopod.di`）。

```kotlin
package com.echopod.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Qualifier

/** IO 线程调度器。需要切线程的类注入它，单测里换成测试调度器。 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

@Module
@InstallIn(SingletonComponent::class)
object DispatchersModule {
    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO
}
```

### 5.2 `NetworkModule`

**文件**：`di/NetworkModule.kt`（包 `com.echopod.di`）。

```kotlin
package com.echopod.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.Cache
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    /**
     * 全 App 共用一个 [OkHttpClient]（连接池、缓存共享）；周五 Coil 加载封面也用它。
     *
     * User-Agent 只写通用的客户端名和版本，不带任何用户信息。
     */
    @Provides
    @Singleton
    fun provideOkHttpClient(@ApplicationContext context: Context): OkHttpClient {
        val versionName = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "dev"
        val userAgent = "EchoPod/$versionName (Android)"
        return OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .cache(Cache(File(context.cacheDir, "http"), HTTP_CACHE_BYTES))
            .addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build())
            }
            .build()
    }

    private const val HTTP_CACHE_BYTES = 10L * 1024 * 1024
}
```

### 5.3 `SettingsModule`

**文件**：`di/SettingsModule.kt`（包 `com.echopod.di`）。`@Binds` 必须在抽象类里，`@Provides` 放进 `companion object`。

```kotlin
package com.echopod.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.echopod.data.settings.SettingsRepositoryImpl
import com.echopod.domain.settings.repository.SettingsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class SettingsModule {

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    companion object {
        /** 同一个文件只能有一个 DataStore 实例，所以必须是单例。 */
        @Provides
        @Singleton
        fun provideSettingsDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
            PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }
    }
}
```

### 5.4 `PodcastModule`

**文件**：`di/PodcastModule.kt`（包 `com.echopod.di`）。两个仓库绑定从 `FakePodcastRepository` 换成 `PodcastRepositoryImpl`，再加数据源绑定：

```kotlin
package com.echopod.di

import com.echopod.data.podcast.PodcastRepositoryImpl
import com.echopod.data.podcast.remote.FeedRemoteDataSource
import com.echopod.data.podcast.remote.OkHttpFeedRemoteDataSource
import com.echopod.domain.podcast.repository.EpisodeRepository
import com.echopod.domain.podcast.repository.PodcastRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class PodcastModule {

    @Binds
    @Singleton
    abstract fun bindPodcastRepository(impl: PodcastRepositoryImpl): PodcastRepository

    @Binds
    @Singleton
    abstract fun bindEpisodeRepository(impl: PodcastRepositoryImpl): EpisodeRepository

    @Binds
    abstract fun bindFeedRemoteDataSource(impl: OkHttpFeedRemoteDataSource): FeedRemoteDataSource
}
```

换完后首页 ViewModel、UseCase 不用改：它们只依赖接口。

### 5.5 `INTERNET` 权限

**文件**：`app/src/main/AndroidManifest.xml`（清单，没有包名）。在 `<application>` 前加：

```xml
    <!-- 下载 RSS 和封面 -->
    <uses-permission android:name="android.permission.INTERNET" />
```

`INTERNET` 是普通权限，安装时自动授予，不需要运行时申请。

---

## Step 6：Debug 种子数据

换成真实仓库后，新装的 App 首页是空的；在导入页完成（周五）之前，用种子数据看首页效果。

### 6.1 复制样本

```sh
mkdir -p app/src/debug/assets/seed
cp app/src/test/resources/rss/{chinese_indie,hosted_english,podcasting20_chapters}.xml app/src/debug/assets/seed/
```

`edge_cases.xml` 不复制：它故意包含无法播放的单集，放进首页没有意义。

### 6.2 debug 清单

**文件**：`app/src/debug/AndroidManifest.xml`（清单，没有包名；构建时与 main 清单合并）。

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- 只合并进 debug 构建：Release 包里没有这个接收器。 -->
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <application>
        <!-- adb shell am broadcast -n com.echopod/.debug.DebugSeedReceiver -->
        <receiver
            android:name=".debug.DebugSeedReceiver"
            android:exported="true"
            tools:ignore="ExportedReceiver"
            xmlns:tools="http://schemas.android.com/tools" />
    </application>
</manifest>
```

### 6.3 `DebugSeeder`

**文件**：`app/src/debug/java/com/echopod/debug/DebugSeeder.kt`（包 `com.echopod.debug`）。

- 走 `repository.subscribe`，和真实订阅同一条路径，顺便验证仓库。
- 给第一个节目（按文件名排序是 `chinese_indie.xml`）的最新一集写三分之一的进度，"继续收听"就有内容。
- 时间从注入的 `Clock` 取（第 2 周 `TimeModule` 已提供），测试里换成固定时钟。
- 单独成类是为了能测（设计决定 15）。

```kotlin
package com.echopod.debug

import android.content.res.AssetManager
import com.echopod.data.playback.local.PlaybackProgressDao
import com.echopod.data.playback.local.PlaybackProgressEntity
import com.echopod.data.podcast.remote.rss.RssParser
import com.echopod.data.podcast.remote.toParsedFeed
import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.repository.PodcastRepository
import java.time.Clock
import javax.inject.Inject

/**
 * 把 `src/debug/assets/seed/` 里的样本 feed（和 `test/resources/rss/` 同一批）订阅进数据库，
 * 并给第一个节目最新一集写一条收听进度，让"继续收听"也有内容。
 *
 * 从 [DebugSeedReceiver] 里抽出来，测试可以直接调用，不用发广播。
 * 重复执行是幂等的：地址固定 → 节目、单集 id 固定，写入都是 upsert。
 */
class DebugSeeder @Inject constructor(
    private val parser: RssParser,
    private val repository: PodcastRepository,
    private val progressDao: PlaybackProgressDao,
    private val clock: Clock,
) {

    /** @return 写入的节目数。 */
    suspend fun seed(assets: AssetManager): Int {
        val files = assets.list(SEED_DIR).orEmpty().sorted()
        files.forEachIndexed { index, file ->
            val parsed = assets.open("$SEED_DIR/$file").use(parser::parse)
                .toParsedFeed(seedFeedUrl(file))
            repository.subscribe(FeedPreview(parsed.podcast, parsed.episodes, isAlreadySubscribed = false))
            if (index == 0) {
                val episode = parsed.episodes.first()
                progressDao.upsert(
                    PlaybackProgressEntity(
                        episodeId = episode.id,
                        positionMs = episode.durationMs / 3,
                        isCompleted = false,
                        lastPlayedAt = clock.millis(),
                    ),
                )
            }
        }
        return files.size
    }

    companion object {
        const val SEED_DIR = "seed"

        /** 样本的订阅地址。`.debug` 不是真实域名，不会和用户导入的节目撞 id。 */
        fun seedFeedUrl(file: String): String = "https://seed.echopod.debug/$file"
    }
}
```

### 6.4 `DebugSeedReceiver`

**文件**：`app/src/debug/java/com/echopod/debug/DebugSeedReceiver.kt`（包 `com.echopod.debug`）。

- `@AndroidEntryPoint` 让接收器也能注入 `DebugSeeder`。
- `goAsync()` 让 `onReceive` 返回后系统仍认为广播在处理中，协程写完库再调用 `finish()`；`finish()` 放在 `finally` 里，失败也会回执，否则会等到超时按 ANR 处理。
- `scope` 放在 `companion object`：接收器实例在 `onReceive` 返回后就被丢弃，协程不能依赖它。

````kotlin
package com.echopod.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Debug 种子数据：没有网络时也能看到首页有内容。
 *
 * ```sh
 * adb shell am broadcast -n com.echopod/.debug.DebugSeedReceiver
 * ```
 *
 * 写什么由 [DebugSeeder] 决定；这里只负责 [goAsync] 和切到 IO 线程。
 */
@AndroidEntryPoint
class DebugSeedReceiver : BroadcastReceiver() {

    @Inject lateinit var seeder: DebugSeeder

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        scope.launch {
            try {
                val count = seeder.seed(context.assets)
                Log.i(TAG, "已写入 $count 个样本节目")
            } catch (e: Exception) {
                Log.e(TAG, "种子数据写入失败", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "DebugSeed"
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
````

---

## Step 7：测试

### 7.1 `OkHttpFeedRemoteDataSourceTest`（JVM，5 个）

**文件**：`app/src/test/java/com/echopod/data/podcast/remote/OkHttpFeedRemoteDataSourceTest.kt`（包 `com.echopod.data.podcast.remote`）。

拦截器不调用 `chain.proceed`，直接返回构造的响应，所以不会真的联网。调度器必须在 `TestScope` 里用 `testScheduler` 创建（设计决定 9）。

```kotlin
package com.echopod.data.podcast.remote

import com.echopod.core.common.result.DataError
import com.echopod.core.common.result.DataResult
import com.echopod.data.podcast.remote.rss.RssParser
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import org.kxml2.io.KXmlParser
import java.io.IOException

/**
 * 不发真实请求：用 OkHttp 拦截器直接返回构造好的响应，覆盖错误映射。
 * 这样不需要 MockWebServer。
 */
class OkHttpFeedRemoteDataSourceTest {

    private fun TestScope.dataSource(respond: (Interceptor.Chain) -> Response): OkHttpFeedRemoteDataSource {
        val client = OkHttpClient.Builder().addInterceptor(Interceptor { respond(it) }).build()
        return OkHttpFeedRemoteDataSource(client, RssParser { KXmlParser() }, StandardTestDispatcher(testScheduler))
    }

    private fun Interceptor.Chain.respond(code: Int, body: String): Response =
        Response.Builder()
            .request(request())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("test")
            .body(body.toResponseBody("application/rss+xml".toMediaType()))
            .build()

    private val rss = """<rss version="2.0"><channel><title>节目</title></channel></rss>"""

    @Test
    fun success_parsesFeed() = runTest {
        val source = dataSource { it.respond(200, rss) }

        val result = source.fetch("https://example.com/feed.xml")

        assertEquals("节目", (result as DataResult.Success).data.title)
    }

    @Test
    fun httpError_mapsToHttp() = runTest {
        val result = dataSource { it.respond(404, "not found") }.fetch("https://example.com/feed.xml")

        assertEquals(DataResult.Failure(DataError.Http(404)), result)
    }

    @Test
    fun htmlPage_mapsToNotAFeed() = runTest {
        val result = dataSource { it.respond(200, "<!DOCTYPE html><html><body>主页</body></html>") }
            .fetch("https://example.com/")

        assertEquals(DataResult.Failure(DataError.NotAFeed), result)
    }

    @Test
    fun ioException_mapsToNetwork() = runTest {
        val result = dataSource { throw IOException("offline") }.fetch("https://example.com/feed.xml")

        assertEquals(DataResult.Failure(DataError.Network), result)
    }

    @Test
    fun malformedUrl_mapsToInvalidUrl() = runTest {
        val result = dataSource { error("不应该发请求") }.fetch("not a url")

        assertEquals(DataResult.Failure(DataError.InvalidUrl), result)
    }
}
```

### 7.2 `SettingsRepositoryImplTest`（JVM，2 个）

**文件**：`app/src/test/java/com/echopod/data/settings/SettingsRepositoryImplTest.kt`（包 `com.echopod.data.settings`）。

`datastore-preferences` 的核心是纯 JVM 的，用临时文件就能在单测里跑；`scope = backgroundScope` 让 DataStore 的协程随测试结束。

```kotlin
package com.echopod.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.echopod.domain.settings.model.AppSettings
import com.echopod.domain.settings.model.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SettingsRepositoryImplTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun TestScope.repository(file: File = tmp.newFile("settings.preferences_pb").also { it.delete() }) =
        SettingsRepositoryImpl(PreferenceDataStoreFactory.create(scope = backgroundScope) { file })

    @Test
    fun empty_returnsDesignDefaults() = runTest {
        val settings = repository().settings.first()

        assertEquals(AppSettings(), settings)
        assertEquals(30, settings.skipForwardSeconds)
        assertEquals(15, settings.skipBackSeconds)
        assertEquals(6, settings.refreshIntervalHours)
    }

    @Test
    fun update_persistsChangedFields() = runTest {
        val repository = repository()

        repository.update { it.copy(themeMode = ThemeMode.Dark, defaultSpeed = 1.5f) }

        val settings = repository.settings.first()
        assertEquals(ThemeMode.Dark, settings.themeMode)
        assertEquals(1.5f, settings.defaultSpeed)
        assertEquals(AppSettings().skipForwardSeconds, settings.skipForwardSeconds)
    }
}
```

### 7.3 `PodcastRepositoryImplTest`（设备，5 个）

**文件**：`app/src/androidTest/java/com/echopod/data/podcast/PodcastRepositoryImplTest.kt`（包 `com.echopod.data.podcast`）。

```kotlin
package com.echopod.data.podcast

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.echopod.core.common.result.DataError
import com.echopod.core.common.result.DataResult
import com.echopod.data.local.EchoPodDatabase
import com.echopod.data.playback.local.PlaybackProgressEntity
import com.echopod.data.podcast.remote.FeedRemoteDataSource
import com.echopod.data.podcast.remote.rss.RssFeed
import com.echopod.data.podcast.remote.rss.RssItem
import com.echopod.domain.podcast.model.FeedPreview
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/** 真实 Room（内存）+ 假网络，覆盖"预览不写库、订阅写库、重复订阅保留进度"。 */
@RunWith(AndroidJUnit4::class)
class PodcastRepositoryImplTest {

    private lateinit var db: EchoPodDatabase
    private lateinit var remote: FakeFeedRemoteDataSource
    private lateinit var repository: PodcastRepositoryImpl

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, EchoPodDatabase::class.java).build()
        remote = FakeFeedRemoteDataSource()
        repository = PodcastRepositoryImpl(db, db.podcastDao(), db.episodeDao(), remote)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun fetchFeed_doesNotWriteDatabase() = runTest {
        val preview = repository.fetchFeed(FEED_URL).success()

        assertEquals(2, preview.episodes.size)
        assertFalse(preview.isAlreadySubscribed)
        assertTrue(repository.observeSubscriptions().first().isEmpty())
    }

    @Test
    fun subscribe_showsUpInSubscriptionsAndLatest() = runTest {
        repository.subscribe(repository.fetchFeed(FEED_URL).success())

        val podcast = repository.observeSubscriptions().first().single()
        assertEquals("城市漫游者", podcast.title)
        assertTrue(podcast.isSubscribed)
        assertEquals(2, podcast.episodeCount)
        assertEquals(listOf("第 2 集", "第 1 集"), repository.observeLatestEpisodes(10).first().map { it.title })
    }

    @Test
    fun fetchFeed_afterSubscribe_marksAlreadySubscribed() = runTest {
        repository.subscribe(repository.fetchFeed(FEED_URL).success())

        assertTrue(repository.fetchFeed(FEED_URL).success().isAlreadySubscribed)
    }

    @Test
    fun subscribeAgain_keepsProgress() = runTest {
        val preview = repository.fetchFeed(FEED_URL).success()
        repository.subscribe(preview)
        val episodeId = preview.episodes.first().id
        db.playbackProgressDao().upsert(PlaybackProgressEntity(episodeId, 60_000, false, 1))

        repository.subscribe(repository.fetchFeed(FEED_URL).success())

        val recent = repository.observeRecentlyPlayed(10).first().single()
        assertEquals(60_000L, recent.progress?.positionMs)
    }

    @Test
    fun fetchFeed_failure_passesThrough() = runTest {
        remote.result = DataResult.Failure(DataError.Http(404))

        assertEquals(DataResult.Failure(DataError.Http(404)), repository.fetchFeed(FEED_URL))
    }

    private fun DataResult<FeedPreview>.success(): FeedPreview = (this as DataResult.Success).data

    private class FakeFeedRemoteDataSource : FeedRemoteDataSource {
        var result: DataResult<RssFeed> = DataResult.Success(
            RssFeed(
                title = "城市漫游者",
                author = "阿岚",
                description = "",
                artworkUrl = null,
                category = "文化",
                items = listOf(item("1", "2026-11-23T12:00:00Z"), item("2", "2026-12-07T12:00:00Z")),
            ),
        )

        override suspend fun fetch(feedUrl: String): DataResult<RssFeed> = result

        private fun item(n: String, publishedAt: String) = RssItem(
            guid = n,
            title = "第 $n 集",
            publishedAt = Instant.parse(publishedAt),
            durationMs = 60_000,
            enclosureUrl = "https://example.com/$n.mp3",
            enclosureLength = null,
            number = n.toInt(),
            summary = "",
            showNotesHtml = null,
            chaptersUrl = null,
        )
    }

    private companion object {
        const val FEED_URL = "https://citywalker.example.com/feed.xml"
    }
}
```

### 7.4 `DebugSeederTest`（设备，3 个）

**文件**：`app/src/androidTest/java/com/echopod/debug/DebugSeederTest.kt`（包 `com.echopod.debug`）。

用 App 里真实的 `assets/seed/` 样本 + 内存 Room 调用 `DebugSeeder.seed()`，不发广播、不碰设备上 App 的数据库。数据源换成一调用就失败的 `NoNetwork`，保证种子不联网。覆盖：每份样本都变成已订阅节目；"继续收听"是第一份样本最新一集、三分之一进度、时间等于固定时钟；执行两次结果不变。

```kotlin
package com.echopod.debug

import android.content.res.AssetManager
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.echopod.core.common.result.DataResult
import com.echopod.data.local.EchoPodDatabase
import com.echopod.data.podcast.PodcastRepositoryImpl
import com.echopod.data.podcast.remote.FeedRemoteDataSource
import com.echopod.data.podcast.remote.rss.RssFeed
import com.echopod.data.podcast.remote.rss.RssParser
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/**
 * 用 App 里真实的 `assets/seed/` 样本 + 内存 Room 跑 [DebugSeeder]。
 * 不发广播、不碰设备上 App 的真实数据库。
 */
@RunWith(AndroidJUnit4::class)
class DebugSeederTest {

    private lateinit var db: EchoPodDatabase
    private lateinit var repository: PodcastRepositoryImpl
    private lateinit var seeder: DebugSeeder
    private lateinit var assets: AssetManager
    private lateinit var seedFiles: List<String>

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assets = context.assets
        seedFiles = assets.list(DebugSeeder.SEED_DIR).orEmpty().sorted()
        db = Room.inMemoryDatabaseBuilder(context, EchoPodDatabase::class.java).build()
        repository = PodcastRepositoryImpl(db, db.podcastDao(), db.episodeDao(), NoNetwork)
        seeder = DebugSeeder(
            parser = RssParser(),
            repository = repository,
            progressDao = db.playbackProgressDao(),
            clock = Clock.fixed(NOW, ZoneOffset.UTC),
        )
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun seed_subscribesEverySampleFeed() = runTest {
        assertTrue("assets/seed/ 下应该有样本", seedFiles.isNotEmpty())

        val count = seeder.seed(assets)

        val podcasts = repository.observeSubscriptions().first()
        assertEquals(seedFiles.size, count)
        assertEquals(seedFiles.map(DebugSeeder::seedFeedUrl).toSet(), podcasts.map { it.feedUrl }.toSet())
        assertTrue(podcasts.all { it.isSubscribed && it.episodeCount > 0 })
    }

    @Test
    fun seed_writesProgressForNewestEpisodeOfFirstFeed() = runTest {
        seeder.seed(assets)

        val firstPodcast = repository.observeSubscriptions().first()
            .single { it.feedUrl == DebugSeeder.seedFeedUrl(seedFiles.first()) }
        val newestOfFirst = repository.observeLatestEpisodes(Int.MAX_VALUE).first()
            .first { it.podcastId == firstPodcast.id }
        val recent = repository.observeRecentlyPlayed(10).first().single()
        val progress = requireNotNull(recent.progress)

        assertEquals(newestOfFirst.id, recent.id)
        assertEquals(recent.durationMs / 3, progress.positionMs)
        assertEquals(NOW, progress.lastPlayedAt)
    }

    @Test
    fun seed_twice_isIdempotent() = runTest {
        seeder.seed(assets)
        val podcastsOnce = repository.observeSubscriptions().first().map { it.id }.toSet()
        val episodesOnce = repository.observeLatestEpisodes(Int.MAX_VALUE).first().map { it.id }

        seeder.seed(assets)

        assertEquals(podcastsOnce, repository.observeSubscriptions().first().map { it.id }.toSet())
        assertEquals(episodesOnce, repository.observeLatestEpisodes(Int.MAX_VALUE).first().map { it.id })
        assertEquals(1, repository.observeRecentlyPlayed(10).first().size)
    }

    /** 种子只读本地 assets，走到网络就是 bug。 */
    private object NoNetwork : FeedRemoteDataSource {
        override suspend fun fetch(feedUrl: String): DataResult<RssFeed> =
            error("DebugSeeder 不应该联网：$feedUrl")
    }

    private companion object {
        val NOW: Instant = Instant.parse("2026-12-09T08:00:00Z")
    }
}
```

---

## Step 8：验证

### 8.1 自动化

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=com.echopod.data
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.echopod.debug.DebugSeederTest
```

预期：

- 单测 **76** 个通过（69 + `OkHttpFeedRemoteDataSourceTest` 5 + `SettingsRepositoryImplTest` 2）；
- `com.echopod.data` 包设备测试 **15** 个通过（10 + 5），`DebugSeederTest` **3** 个通过；完整 `connectedDebugAndroidTest` 应为 **64** 个（少第 2 周那 1 个时是 63，2026-12-09 在你的工作区实测）。

### 8.2 人工检查：空状态 → 种子数据

```sh
adb shell pm clear com.echopod
./gradlew :app:installDebug
adb shell am start -n com.echopod/.MainActivity
```

1. 首页显示空状态"还没有订阅"（第 2 周已实现），**不再出现 Fake 节目**。

   ![周三：真实仓库，数据库为空](../assets/week-03-data-wednesday-empty.png)

2. App 保持打开，执行：

   ```sh
   adb shell am broadcast -n com.echopod/.debug.DebugSeedReceiver
   adb logcat -d -s DebugSeed
   ```

   日志里有"已写入 3 个样本节目"。首页**不需要重启**就出现"继续收听"（城市漫游者第 58 期，剩余 41 分）、"我的订阅"3 个和"最新更新"列表，说明 Room 的 `Flow` 通知到了页面。

   ![周三：种子数据写入后](../assets/week-03-data-wednesday-seeded.png)

3. `adb shell am force-stop com.echopod` 后重新打开，内容还在。
4. 再执行一次种子命令，首页不出现重复节目（`@Upsert` + 固定 id）。

截图里底部迷你播放器的"夜航电台"来自第 2 周的 Fake 播放状态，播放器接入真实数据在阶段 3（第 4–5 周）。

---

## 提交顺序一览

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `feat(domain): feed preview, data result and settings contracts` | `DataResult.kt`、`FeedPreview.kt`、`PodcastRepository.kt`、`AppSettings.kt`、`SettingsRepository.kt`、`FakePodcastRepository.kt` | 编译通过，单测 69 |
| 2 | `feat(data): okhttp feed source and settings datastore` | `FeedRemoteDataSource.kt`、`SettingsRepositoryImpl.kt`、`DispatchersModule.kt`、`NetworkModule.kt`、`SettingsModule.kt`、`AndroidManifest.xml`、两个 JVM 测试 | 单测 76 |
| 3 | `feat(data): offline-first podcast repository replaces fake` | `PodcastRepositoryImpl.kt`、`PodcastModule.kt`、`PodcastRepositoryImplTest.kt` | 设备测试 15；首页空状态 |
| 4 | `chore(debug): seed receiver with sample feeds` | `src/debug/` 下全部文件、`DebugSeederTest.kt` | `DebugSeederTest` 3；种子命令后首页有内容 |

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| 换成真实仓库后，第 2 周依赖 Fake 数据的设备测试失败 | 试写时全部通过：`EchoPodAppTest` 手动组装 `FakePodcastRepository` → UseCase → ViewModel，不经过 Hilt；其他首页测试直接传 UiState |
| feed 很大，主线程卡顿 | 下载和解析都在 `@IoDispatcher` 上；数据源是 `withContext(ioDispatcher)` 包起来的 |
| 某些托管平台对没有 UA 或 UA 异常的请求返回 403 | 统一 UA；遇到 `Http(403)` 时周四的错误文案会显示状态码，方便定位 |
| HTTP 缓存导致预览拿到旧内容 | OkHttp 遵守服务器的缓存头，过期会重新验证；第 4 周的"刷新"需要时加 `CacheControl.FORCE_NETWORK` |
| 种子接收器被其他 App 调用 | 只存在于 debug 包；release 构建里没有这个组件 |

---

## 下一步（本文档之外）

[week-03-import-thursday.md](week-03-import-thursday.md)：导入流程的 domain 与 ViewModel —— 地址规范化、更新频率推断、`PreviewFeedUseCase` / `SubscribeUseCase`、`ImportViewModel` 状态机。
