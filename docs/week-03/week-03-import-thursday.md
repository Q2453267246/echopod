# EchoPod 编码步骤：第 3 周周四 · 导入 —— 地址规范化、UseCase 与 ImportViewModel

> 架构：Clean Architecture + MVVM ｜ 本日只写导入功能的 domain 和 ViewModel，**不写 Composable**（周五）
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 3 周周四 · 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 2 收尾（导入 RSS 的逻辑部分）· 整体计划 [week-03-plan.md](week-03-plan.md)
>
> 前置文档：[week-03-data-wednesday.md](week-03-data-wednesday.md)（`fetchFeed` / `subscribe`、`DataResult`）
>
> **验证情况**：2026-12-08 在临时 worktree（基于提交 `4cb5558` + 周一至周三代码）里按本文代码完整试写了一遍，你的工作区没有改动。
> - `assembleDebug` 通过。
> - `testDebugUnitTest` 共 **93** 个通过（周三 76 + 本文 17）。
> - 本日没有设备测试改动；试写时第一版 `FeedUrl` 把 `mailto:x@y.com` 当成了主机名，已修正（设计决定 2）。

---

## 0. 现状与目标

**已完成：** `PodcastRepository.fetchFeed` / `subscribe`、`DataResult` / `DataError`（周三）。外壳里的"导入"按钮仍然打开第 1 周的占位对话框。

**本日要做：**

1. domain：`FeedUrl.normalize`（用户粘贴的各种写法 → 可请求的 https 地址）、`UpdateFrequency`（从发布时间推断"每周 / 双周…"）（Step 1）。
2. domain：`PreviewFeedUseCase`、`SubscribeUseCase`（Step 2）。
3. `core/common/message/UiMessage`：页面消息 = 文案资源 + 参数（Step 3）。
4. presentation：`ImportUiState`、`ImportEvent`、状态映射、`ImportViewModel` 状态机；4 条错误文案（Step 4–5）。
5. 测试：JVM 17 个（Step 6）。

**不做：** 导入对话框的 Composable、接入外壳（周五）；小宇宙链接和 OPML 导入（第 7 周，本周分段控件里显示但不可选）。

**完成标准：**

1. 单测 93 个通过。
2. `domain/` 下新文件没有 `android.*` / `androidx.*` import。
3. ViewModel 测试覆盖：加载 → 预览、失败 → 重试、非法地址不发请求、新请求取消旧请求、改输入回到 Idle、订阅、已订阅不能重复订阅、不可用分段被忽略、SavedState 恢复与关闭清空。

### 设计决定

| # | 决定 | 原因 |
|---|---|---|
| 1 | 规范化规则：去首尾空白；`feed:https://…` 去前缀；`feed://` `itpc://` `pcast://` `podcast://` → `https://`；`http://` → `https://`；没写协议的补 `https://` | 这些是用户从网页、其他播客 App 复制时常见的写法。统一成 https 是因为 Android 9 起默认禁止明文 HTTP（第 3 周计划设计决定 7）；同一节目的不同写法得到同一个地址，节目 id 也就相同 |
| 2 | 其他协议（`mailto:`、`ftp://`、`javascript:`）返回 null；正则 `^[a-zA-Z][a-zA-Z0-9+.-]*:(?!\d)` 排除"冒号后是数字"的端口写法 | 试写第一版只检查 `://`，`mailto:x@y.com` 被补成 `https://mailto:x@y.com`、主机名 `y.com`，能通过校验；加了这条正则后 `example.com:8080/feed` 仍然合法 |
| 3 | 主机名必须含 `.` | 挡住 `abc`、`localhost` 这类输入，在发请求前就给出"地址格式不对" |
| 4 | 更新频率取最近 10 期间隔的**中位数**：≤2 天每天、≤10 天每周、≤20 天双周、≤40 天每月，否则不定期；少于 3 期为不定期 | 中位数不受偶尔停更、加更影响；只看最近 10 期是因为节目早期的节奏可能和现在不同；阈值给每档留了余量（周更节目偶尔晚两天仍算每周） |
| 5 | `PreviewFeedUseCase` 地址不合法时**直接返回 `InvalidUrl`，不调用仓库** | 不发注定失败的请求；错误类型和网络错误区分开，文案更准确 |
| 6 | `SubscribeUseCase` 对已订阅的预览什么都不做 | UI 已经禁用按钮，UseCase 再挡一次，保证不重复写库 |
| 7 | `UiMessage(@StringRes textRes, formatArgs)` 放 `core/common/message` | ViewModel 只决定"显示哪条"，不拿 `Context` 拼字符串，单测里直接比较资源 id。它引用 `androidx.annotation.StringRes`（只是注解），所以不放 domain；导入页是第一个使用者，后续页面共用 |
| 8 | `ImportViewModel` 作用域是 **Activity**，关闭对话框时发 `Dismissed` 清空 | 对话框挂在外壳上，不在 NavHost 的某个目的地里；不清空的话下次打开还会看到上次的预览 |
| 9 | `SavedStateHandle` 只存分段和输入，**不存预览** | 折叠 / 展开、旋转时 ViewModel 本来就不重建，预览自然保留；进程被回收后 `FeedPreview`（可能几百集）不适合放进 Bundle，恢复输入、回到 Idle，用户再点一次预览即可 |
| 10 | 新的预览请求取消还没返回的旧请求；预览后修改输入回到 Idle | 只显示最后一次输入的结果；避免"输入框里是 A，预览卡片是 B，点订阅订了 B" |
| 11 | 正在订阅时修改输入**不打断订阅** | 写库已经开始，取消会留下"用户以为没订阅、其实订了一半"的状态；订阅完成后对话框直接关闭 |
| 12 | 粘贴由 Composable 读剪贴板，发 `Pasted(text)` | ViewModel 不碰 `Context` / 剪贴板服务，可以在 JVM 单测里测；粘贴后立即预览，少点一次 |
| 13 | 分段用 `enum ImportSegment(isAvailable)`，三段都显示，不可用的点了无效 | 设计稿有三段；本周只做 RSS，界面先占好位置，第 7 周把 `isAvailable` 改成 true |
| 14 | 卡片的"最近更新"复用第 2 周的 `RelativeTime`；时间来自注入的 `Clock`（第 2 周 `TimeModule`） | 和首页"昨天 / 11月20日"规则一致；测试里用 `Clock.fixed` |

---

## 0.1 文件位置一览（新建 / 修改哪些文件、放在哪个包）

```text
app/src/
├── main/
│   ├── java/com/echopod/
│   │   ├── domain/podcast/
│   │   │   ├── model/FeedUrl.kt                              # 新建（Step 1）
│   │   │   ├── model/UpdateFrequency.kt                      # 新建（Step 1）
│   │   │   ├── usecase/PreviewFeedUseCase.kt                 # 新建（Step 2）
│   │   │   └── usecase/SubscribeUseCase.kt                   # 新建（Step 2）
│   │   ├── core/common/message/UiMessage.kt                  # 新建（Step 3）
│   │   └── presentation/feature/importing/                   # 新建包
│   │       ├── ImportUiState.kt                              # 新建（Step 4）
│   │       ├── ImportEvent.kt                                # 新建（Step 4）
│   │       ├── ImportUiStateMapper.kt                        # 新建（Step 4）
│   │       └── ImportViewModel.kt                            # 新建（Step 5）
│   └── res/values/strings.xml                                # 修改：4 条错误文案（Step 4）
└── test/java/com/echopod/
    ├── domain/podcast/
    │   ├── model/FeedUrlTest.kt                              # 新建（Step 6）
    │   ├── model/UpdateFrequencyTest.kt                      # 新建（Step 6）
    │   └── usecase/ImportUseCasesTest.kt                     # 新建（Step 6）
    └── presentation/feature/importing/ImportViewModelTest.kt # 新建（Step 6）
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `FeedUrl.kt` | `app/src/main/java/com/echopod/domain/podcast/model/FeedUrl.kt` | `com.echopod.domain.podcast.model` | 新建 | Step 1 |
| `UpdateFrequency.kt` | `app/src/main/java/com/echopod/domain/podcast/model/UpdateFrequency.kt` | `com.echopod.domain.podcast.model` | 新建 | Step 1 |
| `PreviewFeedUseCase.kt` | `app/src/main/java/com/echopod/domain/podcast/usecase/PreviewFeedUseCase.kt` | `com.echopod.domain.podcast.usecase` | 新建 | Step 2 |
| `SubscribeUseCase.kt` | `app/src/main/java/com/echopod/domain/podcast/usecase/SubscribeUseCase.kt` | `com.echopod.domain.podcast.usecase` | 新建 | Step 2 |
| `UiMessage.kt` | `app/src/main/java/com/echopod/core/common/message/UiMessage.kt` | `com.echopod.core.common.message` | 新建 | Step 3 |
| `ImportUiState.kt` | `app/src/main/java/com/echopod/presentation/feature/importing/ImportUiState.kt` | `com.echopod.presentation.feature.importing` | 新建 | Step 4 |
| `ImportEvent.kt` | `app/src/main/java/com/echopod/presentation/feature/importing/ImportEvent.kt` | `com.echopod.presentation.feature.importing` | 新建 | Step 4 |
| `ImportUiStateMapper.kt` | `app/src/main/java/com/echopod/presentation/feature/importing/ImportUiStateMapper.kt` | `com.echopod.presentation.feature.importing` | 新建 | Step 4 |
| `strings.xml` | `app/src/main/res/values/strings.xml` | —（资源） | 修改 | Step 4 |
| `ImportViewModel.kt` | `app/src/main/java/com/echopod/presentation/feature/importing/ImportViewModel.kt` | `com.echopod.presentation.feature.importing` | 新建 | Step 5 |
| `FeedUrlTest.kt` | `app/src/test/java/com/echopod/domain/podcast/model/FeedUrlTest.kt` | `com.echopod.domain.podcast.model` | 新建 | Step 6 |
| `UpdateFrequencyTest.kt` | `app/src/test/java/com/echopod/domain/podcast/model/UpdateFrequencyTest.kt` | `com.echopod.domain.podcast.model` | 新建 | Step 6 |
| `ImportUseCasesTest.kt` | `app/src/test/java/com/echopod/domain/podcast/usecase/ImportUseCasesTest.kt` | `com.echopod.domain.podcast.usecase` | 新建 | Step 6 |
| `ImportViewModelTest.kt` | `app/src/test/java/com/echopod/presentation/feature/importing/ImportViewModelTest.kt` | `com.echopod.presentation.feature.importing` | 新建 | Step 6 |

**为什么这样放：**

- **`FeedUrl`、`UpdateFrequency` 在 `domain/podcast/model/`**：纯规则，只用 `java.net` / `java.time`，和 `Podcast`、`Episode` 一样属于节目领域。
- **UseCase 在 `domain/podcast/usecase/`**：第 2 周首页的 `ObserveSubscriptionsUseCase` 等已在这里。
- **`UiMessage` 在 `core/common/message/`**：跨页面的展示类型，和周三的 `core/common/result/` 平行（设计决定 7）。
- **`presentation/feature/importing/`**：路线图 §3.1 的 `presentation/feature/<name>/`。包名用 `importing` 而不是 `import`：`import` 是 Kotlin 关键字，做包名每次引用都要加反引号。
- **测试**：与被测类同包。`ImportUseCasesTest` 一个文件测两个 UseCase，因为它们共用同一个假仓库。

---

## Step 0：开工前

1. 周一至周三的提交已完成，单测 76 个通过。
2. 确认第 2 周的 `core/common/time/RelativeTime.kt`（`relativeTimeOf`）和 `di/TimeModule.kt`（提供 `Clock`）存在，本日直接复用。

---

## Step 1：地址规范化与更新频率

### 1.1 `FeedUrl`

**文件**：`domain/podcast/model/FeedUrl.kt`（包 `com.echopod.domain.podcast.model`）。

```kotlin
package com.echopod.domain.podcast.model

import java.net.URI
import java.net.URISyntaxException

/** 把用户粘贴的地址整理成可以请求的 feed 地址。 */
object FeedUrl {

    /** 播客 App 常用的订阅协议，等同于 https。 */
    private val PODCAST_SCHEMES = listOf("feed://", "itpc://", "pcast://", "podcast://")

    /** 以"协议名:"开头（`mailto:`、`ftp://`、`javascript:`）；冒号后是数字的是端口（`example.com:8080`），不算。 */
    private val OTHER_SCHEME = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:(?!\\d)")

    /**
     * 规则：
     * - 去掉首尾空白；中间有空白的不是地址；
     * - `feed:https://…` → `https://…`；`feed://`、`itpc://`、`pcast://`、`podcast://` → `https://`；
     * - `http://` → `https://`（不开明文 HTTP，见第 3 周计划设计决定 7）；
     * - 没有协议的补 `https://`；
     * - 其他协议（`ftp:`、`mailto:`、`javascript:` 等）、没有主机名、主机名不含 `.` 的返回 null。
     *
     * 同一个节目的不同写法规范化后相同，所以节目 id（由地址生成）也相同。
     */
    fun normalize(input: String): String? {
        var url = input.trim()
        if (url.isEmpty() || url.any(Char::isWhitespace)) return null

        val lower = url.lowercase()
        url = when {
            lower.startsWith("feed:http://") || lower.startsWith("feed:https://") -> url.substringAfter(':')
            else -> PODCAST_SCHEMES.firstOrNull { lower.startsWith(it) }
                ?.let { "https://" + url.substring(it.length) }
                ?: url
        }
        url = when {
            url.lowercase().startsWith("https://") -> url
            url.lowercase().startsWith("http://") -> "https://" + url.substring("http://".length)
            OTHER_SCHEME.containsMatchIn(url) -> return null
            else -> "https://$url"
        }

        val host = try {
            URI(url).host
        } catch (e: URISyntaxException) {
            null
        }
        if (host.isNullOrEmpty() || '.' !in host) return null
        return "https://" + url.substring("https://".length)
    }
}
```

### 1.2 `UpdateFrequency`

**文件**：`domain/podcast/model/UpdateFrequency.kt`（包 `com.echopod.domain.podcast.model`）。

```kotlin
package com.echopod.domain.podcast.model

import java.time.Duration
import java.time.Instant

/** 节目的更新频率，导入预览卡片的第三格（"双周"）。 */
enum class UpdateFrequency {
    Daily,
    Weekly,
    Biweekly,
    Monthly,
    Irregular;

    companion object {
        /** 只看最近这么多期：节目早年的节奏可能和现在不一样。 */
        private const val SAMPLE_SIZE = 10

        /**
         * 取最近 [SAMPLE_SIZE] 期相邻发布时间间隔的**中位数**（不受个别停更、加更影响）：
         * ≤ 2 天每天，≤ 10 天每周，≤ 20 天双周，≤ 40 天每月，更长为不定期。
         * 少于 3 期（只有 1 个间隔）也算不定期。发布时间为 [Instant.EPOCH]（解析失败）的不参与计算。
         */
        fun from(publishedAt: List<Instant>): UpdateFrequency {
            val recent = publishedAt
                .filter { it != Instant.EPOCH }
                .sortedDescending()
                .take(SAMPLE_SIZE)
            if (recent.size < 3) return Irregular

            val gapsInHours = recent.zipWithNext { newer, older -> Duration.between(older, newer).toHours() }.sorted()
            val medianDays = gapsInHours[gapsInHours.size / 2] / 24.0
            return when {
                medianDays <= 2 -> Daily
                medianDays <= 10 -> Weekly
                medianDays <= 20 -> Biweekly
                medianDays <= 40 -> Monthly
                else -> Irregular
            }
        }
    }
}
```

---

## Step 2：UseCase

**文件**：`domain/podcast/usecase/PreviewFeedUseCase.kt`、`SubscribeUseCase.kt`（包 `com.echopod.domain.podcast.usecase`）。

```kotlin
package com.echopod.domain.podcast.usecase

import com.echopod.core.common.result.DataError
import com.echopod.core.common.result.DataResult
import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.model.FeedUrl
import com.echopod.domain.podcast.repository.PodcastRepository
import javax.inject.Inject

/** 导入第一步：规范化地址 → 拉取并解析，不写库。地址不合法时不发请求。 */
class PreviewFeedUseCase @Inject constructor(
    private val repository: PodcastRepository,
) {
    suspend operator fun invoke(input: String): DataResult<FeedPreview> {
        val url = FeedUrl.normalize(input) ?: return DataResult.Failure(DataError.InvalidUrl)
        return repository.fetchFeed(url)
    }
}
```

```kotlin
package com.echopod.domain.podcast.usecase

import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.repository.PodcastRepository
import javax.inject.Inject

/** 导入第二步：订阅预览的节目。已经订阅过的不重复写。 */
class SubscribeUseCase @Inject constructor(
    private val repository: PodcastRepository,
) {
    suspend operator fun invoke(preview: FeedPreview) {
        if (preview.isAlreadySubscribed) return
        repository.subscribe(preview)
    }
}
```

---

## Step 3：`UiMessage`

**文件**：`core/common/message/UiMessage.kt`（包 `com.echopod.core.common.message`）。

```kotlin
package com.echopod.core.common.message

import androidx.annotation.StringRes

/**
 * 页面上显示给用户的一条消息（错误提示等）：文案资源 + 格式化参数（路线图 §3.5）。
 *
 * ViewModel 只决定"显示哪条"，不拼文字、不持有 Context；Composable 用 `stringResource` 取文案。
 * 是否能重试由各页面的 UiState 决定（例如导入页的"重试"按钮），这里不放回调，保证 UiState 可以比较相等。
 */
data class UiMessage(
    @StringRes val textRes: Int,
    val formatArgs: List<Any> = emptyList(),
)
```

Composable 里这样取文案（周五用到）：

```kotlin
stringResource(message.textRes, *message.formatArgs.toTypedArray())
```

---

## Step 4：状态、事件、映射、文案

### 4.1 `ImportUiState`

**文件**：`presentation/feature/importing/ImportUiState.kt`（包 `com.echopod.presentation.feature.importing`）。

状态机：

```text
          InputChanged / Pasted                 Subscribe
 Idle ───────────────▶ Loading ──成功──▶ Preview ─────────▶ Preview(isSubscribing) ──▶ Subscribed
  ▲   PreviewRequested    │                 │
  │                       └──失败──▶ Error ─┤ Retry → Loading
  └──────────── InputChanged（不在订阅中）────┘
```

```kotlin
package com.echopod.presentation.feature.importing

import com.echopod.core.common.message.UiMessage
import com.echopod.core.common.time.RelativeTime
import com.echopod.domain.podcast.model.UpdateFrequency

/**
 * 导入对话框的状态。
 *
 * @param segment 当前分段；本周只有 [ImportSegment.RssUrl] 可用。
 * @param input 输入框文字；和 [segment] 一起存在 SavedStateHandle，进程被回收后恢复。
 * @param phase 预览 / 订阅进行到哪一步。
 */
data class ImportUiState(
    val segment: ImportSegment = ImportSegment.RssUrl,
    val input: String = "",
    val phase: ImportPhase = ImportPhase.Idle,
) {
    /** "预览"可点：有输入，且不在加载中。 */
    val canPreview: Boolean get() = input.isNotBlank() && phase !is ImportPhase.Loading

    /** "订阅"可点：已有预览、还没订阅过、不在订阅中。 */
    val canSubscribe: Boolean
        get() = phase is ImportPhase.Preview && !phase.card.isAlreadySubscribed && !phase.isSubscribing
}

/** 导入方式（设计稿的三段分段控件）。 */
enum class ImportSegment(val isAvailable: Boolean) {
    /** 第 7 周（阶段 9）。 */
    XiaoyuzhouLink(isAvailable = false),
    RssUrl(isAvailable = true),

    /** 第 7 周（阶段 9）。 */
    OpmlFile(isAvailable = false),
}

sealed interface ImportPhase {
    /** 还没预览，或预览后又改了输入。 */
    data object Idle : ImportPhase

    /** 正在拉取、解析 feed。 */
    data object Loading : ImportPhase

    /** 预览成功；[isSubscribing] 为 true 时正在写库，按钮显示进行中。 */
    data class Preview(val card: ImportPreviewCard, val isSubscribing: Boolean = false) : ImportPhase

    /** 预览失败；对话框显示错误和"重试"。 */
    data class Error(val message: UiMessage) : ImportPhase

    /** 订阅完成；Route 收到后关闭对话框。 */
    data object Subscribed : ImportPhase
}

/**
 * 预览卡片的展示数据（设计稿：封面、名称、"主播 · 分类"、三格统计）。
 *
 * @param lastUpdated 最近一集的发布时间，按首页同样的规则显示（"昨天""11月20日"）。
 */
data class ImportPreviewCard(
    val title: String,
    val author: String,
    val category: String?,
    val artworkUrl: String?,
    val episodeCount: Int,
    val lastUpdated: RelativeTime,
    val updateFrequency: UpdateFrequency,
    val isAlreadySubscribed: Boolean,
)
```

### 4.2 `ImportEvent`

**文件**：`presentation/feature/importing/ImportEvent.kt`（包 `com.echopod.presentation.feature.importing`）。

```kotlin
package com.echopod.presentation.feature.importing

sealed interface ImportEvent {
    data class SegmentSelected(val segment: ImportSegment) : ImportEvent
    data class InputChanged(val text: String) : ImportEvent

    /** 点"粘贴"：填入剪贴板文字并立即预览。剪贴板由 Composable 读取，ViewModel 不碰 Context。 */
    data class Pasted(val text: String) : ImportEvent

    /** 键盘"完成"或"预览"按钮。 */
    data object PreviewRequested : ImportEvent
    data object Retry : ImportEvent
    data object Subscribe : ImportEvent

    /** 对话框关闭（关闭按钮、返回键、点外面、订阅完成）：清空状态，下次打开从头开始。 */
    data object Dismissed : ImportEvent
}
```

### 4.3 映射

**文件**：`presentation/feature/importing/ImportUiStateMapper.kt`（包 `com.echopod.presentation.feature.importing`）。

```kotlin
package com.echopod.presentation.feature.importing

import com.echopod.R
import com.echopod.core.common.message.UiMessage
import com.echopod.core.common.result.DataError
import com.echopod.core.common.time.relativeTimeOf
import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.model.UpdateFrequency
import java.time.Instant
import java.time.ZoneId

internal fun FeedPreview.toCard(now: Instant, zone: ZoneId): ImportPreviewCard = ImportPreviewCard(
    title = podcast.title,
    author = podcast.author,
    category = podcast.category,
    artworkUrl = podcast.artworkUrl,
    episodeCount = episodes.size,
    lastUpdated = relativeTimeOf(podcast.lastUpdatedAt, now, zone),
    updateFrequency = UpdateFrequency.from(episodes.map { it.publishedAt }),
    isAlreadySubscribed = isAlreadySubscribed,
)

/** 错误类型 → 文案。只说用户能做什么，不显示异常信息。 */
internal fun DataError.toUiMessage(): UiMessage = when (this) {
    DataError.InvalidUrl -> UiMessage(R.string.import_error_invalid_url)
    DataError.Network -> UiMessage(R.string.import_error_network)
    is DataError.Http -> UiMessage(R.string.import_error_http, listOf(code))
    DataError.NotAFeed -> UiMessage(R.string.import_error_not_a_feed)
}
```

### 4.4 错误文案

**文件**：`app/src/main/res/values/strings.xml`（资源，没有包名）。在文件末尾 `</resources>` 前加：

```xml
    <!-- 导入：错误提示（第 3 周周四） -->
    <string name="import_error_invalid_url">地址格式不对，请检查后再试。</string>
    <string name="import_error_network">网络连接失败，请检查网络后重试。</string>
    <string name="import_error_http">服务器返回错误（%1$d），请确认地址是否正确。</string>
    <string name="import_error_not_a_feed">这个地址不是 RSS 订阅源。可以在节目主页找“RSS”或“订阅”链接。</string>
```

注意最后一条用的是**中文引号** `“ ”`：Android 资源里的 ASCII 双引号 `"` 会被当成引用符号去掉，显示出来变成"找RSS或订阅链接"。

---

## Step 5：`ImportViewModel`

**文件**：`presentation/feature/importing/ImportViewModel.kt`（包 `com.echopod.presentation.feature.importing`）。

```kotlin
package com.echopod.presentation.feature.importing

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.echopod.core.common.result.DataResult
import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.usecase.PreviewFeedUseCase
import com.echopod.domain.podcast.usecase.SubscribeUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import javax.inject.Inject

/**
 * 导入对话框的状态机：Idle → Loading → Preview / Error → Subscribed。
 *
 * - 新的预览请求会取消还没返回的旧请求，只显示最后一次的结果；
 * - 预览后修改输入，回到 Idle，避免订阅的节目和输入框里的地址对不上；
 * - 分段和输入存在 [SavedStateHandle]：折叠 / 展开时 ViewModel 不重建，预览也保留；进程被回收后只恢复输入，回到 Idle。
 *
 * 作用域是 Activity（对话框在外壳里，不在 NavHost 里），所以关闭时要发 [ImportEvent.Dismissed] 清空状态。
 */
@HiltViewModel
class ImportViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val previewFeed: PreviewFeedUseCase,
    private val subscribe: SubscribeUseCase,
    private val clock: Clock,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ImportUiState(
            segment = savedStateHandle.get<String>(KEY_SEGMENT)
                ?.let { name -> ImportSegment.entries.find { it.name == name } }
                ?: ImportSegment.RssUrl,
            input = savedStateHandle[KEY_INPUT] ?: "",
        ),
    )
    val uiState: StateFlow<ImportUiState> = _uiState.asStateFlow()

    /** 当前预览对应的 domain 数据；订阅时交给 UseCase。 */
    private var preview: FeedPreview? = null
    private var job: Job? = null

    fun onEvent(event: ImportEvent) {
        when (event) {
            is ImportEvent.SegmentSelected -> selectSegment(event.segment)
            is ImportEvent.InputChanged -> changeInput(event.text)
            is ImportEvent.Pasted -> {
                changeInput(event.text.trim())
                requestPreview()
            }
            ImportEvent.PreviewRequested, ImportEvent.Retry -> requestPreview()
            ImportEvent.Subscribe -> subscribePreview()
            ImportEvent.Dismissed -> reset()
        }
    }

    private fun selectSegment(segment: ImportSegment) {
        if (!segment.isAvailable) return
        savedStateHandle[KEY_SEGMENT] = segment.name
        _uiState.update { it.copy(segment = segment) }
    }

    private fun changeInput(text: String) {
        savedStateHandle[KEY_INPUT] = text
        val phase = _uiState.value.phase
        if (phase is ImportPhase.Preview && phase.isSubscribing) {
            // 正在写库时不打断订阅，只更新输入
            _uiState.update { it.copy(input = text) }
            return
        }
        cancelAndClearPreview()
        _uiState.update { it.copy(input = text, phase = ImportPhase.Idle) }
    }

    private fun requestPreview() {
        val input = _uiState.value.input
        if (input.isBlank()) return
        cancelAndClearPreview()
        _uiState.update { it.copy(phase = ImportPhase.Loading) }
        job = viewModelScope.launch {
            val phase = when (val result = previewFeed(input)) {
                is DataResult.Success -> {
                    preview = result.data
                    ImportPhase.Preview(result.data.toCard(clock.instant(), clock.zone))
                }
                is DataResult.Failure -> ImportPhase.Error(result.error.toUiMessage())
            }
            _uiState.update { it.copy(phase = phase) }
        }
    }

    private fun subscribePreview() {
        val state = _uiState.value
        val target = preview
        if (!state.canSubscribe || target == null) return
        val phase = state.phase as ImportPhase.Preview
        _uiState.update { it.copy(phase = phase.copy(isSubscribing = true)) }
        job = viewModelScope.launch {
            subscribe(target)
            _uiState.update { it.copy(phase = ImportPhase.Subscribed) }
        }
    }

    private fun reset() {
        cancelAndClearPreview()
        savedStateHandle.remove<String>(KEY_SEGMENT)
        savedStateHandle.remove<String>(KEY_INPUT)
        _uiState.value = ImportUiState()
    }

    private fun cancelAndClearPreview() {
        job?.cancel()
        job = null
        preview = null
    }

    private companion object {
        const val KEY_SEGMENT = "import_segment"
        const val KEY_INPUT = "import_input"
    }
}
```

`Clock` 由第 2 周的 `TimeModule` 提供，Hilt 不需要新模块。本日 ViewModel 还没有被任何界面使用，周五接入。

---

## Step 6：测试

### 6.1 `FeedUrlTest`（2 个）

**文件**：`app/src/test/java/com/echopod/domain/podcast/model/FeedUrlTest.kt`（包 `com.echopod.domain.podcast.model`）。

```kotlin
package com.echopod.domain.podcast.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedUrlTest {

    @Test
    fun normalizes_commonInputs() {
        val cases = mapOf(
            "https://example.com/feed.xml" to "https://example.com/feed.xml",
            "  https://example.com/feed.xml\n" to "https://example.com/feed.xml",
            "http://example.com/feed.xml" to "https://example.com/feed.xml",
            "HTTPS://Example.com/Feed.xml" to "https://Example.com/Feed.xml",
            "example.com/feed.xml" to "https://example.com/feed.xml",
            "example.com:8080/feed" to "https://example.com:8080/feed",
            "feed://example.com/feed.xml" to "https://example.com/feed.xml",
            "feed:https://example.com/feed.xml" to "https://example.com/feed.xml",
            "itpc://example.com/feed.xml" to "https://example.com/feed.xml",
            "podcast://example.com/feed.xml" to "https://example.com/feed.xml",
            "https://example.com/feed?format=rss&id=1" to "https://example.com/feed?format=rss&id=1",
        )
        cases.forEach { (input, expected) -> assertEquals("输入：$input", expected, FeedUrl.normalize(input)) }
    }

    @Test
    fun rejects_nonUrls() {
        listOf(
            "", "   ", "城市漫游者", "https://", "https://localhost/feed", "example com/feed",
            "ftp://example.com/feed.xml", "mailto:someone@example.com", "javascript:alert(1)",
        ).forEach { assertNull("输入：$it", FeedUrl.normalize(it)) }
    }
}
```

### 6.2 `UpdateFrequencyTest`（3 个）

**文件**：`app/src/test/java/com/echopod/domain/podcast/model/UpdateFrequencyTest.kt`（包 `com.echopod.domain.podcast.model`）。

```kotlin
package com.echopod.domain.podcast.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant

class UpdateFrequencyTest {

    private val start = Instant.parse("2026-12-07T12:00:00Z")

    /** 从 [start] 往前，每隔 [gapsInDays] 天一期。 */
    private fun dates(vararg gapsInDays: Long): List<Instant> =
        gapsInDays.runningFold(start) { time, gap -> time - Duration.ofDays(gap) }

    @Test
    fun medianGap_decidesFrequency() {
        assertEquals(UpdateFrequency.Daily, UpdateFrequency.from(dates(1, 1, 1, 1)))
        assertEquals(UpdateFrequency.Weekly, UpdateFrequency.from(dates(7, 7, 7)))
        assertEquals(UpdateFrequency.Biweekly, UpdateFrequency.from(dates(14, 14, 14, 14)))
        assertEquals(UpdateFrequency.Monthly, UpdateFrequency.from(dates(30, 31, 28)))
        assertEquals(UpdateFrequency.Irregular, UpdateFrequency.from(dates(60, 90, 45)))
    }

    @Test
    fun outliers_doNotChangeMedian() {
        // 双周更新，中间停更过一次两个月、加更过一次
        assertEquals(UpdateFrequency.Biweekly, UpdateFrequency.from(dates(14, 14, 60, 14, 2, 14)))
    }

    @Test
    fun tooFewOrUnknownDates_isIrregular() {
        assertEquals(UpdateFrequency.Irregular, UpdateFrequency.from(emptyList()))
        assertEquals(UpdateFrequency.Irregular, UpdateFrequency.from(dates(7)))
        // 解析失败的发布时间（EPOCH）不参与计算
        assertEquals(UpdateFrequency.Irregular, UpdateFrequency.from(dates(7) + Instant.EPOCH))
    }
}
```

### 6.3 `ImportUseCasesTest`（3 个）

**文件**：`app/src/test/java/com/echopod/domain/podcast/usecase/ImportUseCasesTest.kt`（包 `com.echopod.domain.podcast.usecase`）。

```kotlin
package com.echopod.domain.podcast.usecase

import com.echopod.core.common.result.DataError
import com.echopod.core.common.result.DataResult
import com.echopod.data.podcast.FakePodcastRepository
import com.echopod.data.podcast.SampleLibrary
import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.repository.PodcastRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ImportUseCasesTest {

    private val library = SampleLibrary(Instant.parse("2026-12-07T12:00:00Z"))

    @Test
    fun preview_invalidInput_failsWithoutRequest() = runTest {
        var requested = false
        val repository = object : PodcastRepository by FakePodcastRepository(library) {
            override suspend fun fetchFeed(feedUrl: String): DataResult<FeedPreview> {
                requested = true
                error("不应该发请求")
            }
        }

        val result = PreviewFeedUseCase(repository)("不是地址")

        assertEquals(DataResult.Failure(DataError.InvalidUrl), result)
        assertTrue(!requested)
    }

    @Test
    fun preview_normalizesBeforeFetching() = runTest {
        var requestedUrl: String? = null
        val repository = object : PodcastRepository by FakePodcastRepository(library) {
            override suspend fun fetchFeed(feedUrl: String): DataResult<FeedPreview> {
                requestedUrl = feedUrl
                return DataResult.Failure(DataError.Network)
            }
        }

        PreviewFeedUseCase(repository)("  feed://example.com/feed.xml ")

        assertEquals("https://example.com/feed.xml", requestedUrl)
    }

    @Test
    fun subscribe_writesNewPodcast_skipsAlreadySubscribed() = runTest {
        val repository = FakePodcastRepository(emptyList(), emptyList())
        val podcast = library.podcasts.first().copy(isSubscribed = false)
        val subscribe = SubscribeUseCase(repository)

        subscribe(FeedPreview(podcast, emptyList(), isAlreadySubscribed = true))
        assertTrue(repository.observeSubscriptions().first().isEmpty())

        subscribe(FeedPreview(podcast, emptyList(), isAlreadySubscribed = false))
        assertEquals(listOf(podcast.id), repository.observeSubscriptions().first().map { it.id })
    }
}
```

### 6.4 `ImportViewModelTest`（9 个）

**文件**：`app/src/test/java/com/echopod/presentation/feature/importing/ImportViewModelTest.kt`（包 `com.echopod.presentation.feature.importing`）。

`ControllableRepository` 用 `CompletableDeferred` 控制每次 `fetchFeed` 何时返回，这样能在 Loading 状态停住，也能验证"旧请求晚到时被丢弃"。

```kotlin
package com.echopod.presentation.feature.importing

import androidx.lifecycle.SavedStateHandle
import com.echopod.R
import com.echopod.core.common.result.DataError
import com.echopod.core.common.result.DataResult
import com.echopod.core.common.time.RelativeTime
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.FeedPreview
import com.echopod.domain.podcast.model.Podcast
import com.echopod.domain.podcast.model.UpdateFrequency
import com.echopod.domain.podcast.repository.PodcastRepository
import com.echopod.domain.podcast.usecase.PreviewFeedUseCase
import com.echopod.domain.podcast.usecase.SubscribeUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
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
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class ImportViewModelTest {

    private val now = Instant.parse("2026-12-08T04:00:00Z")
    private val clock = Clock.fixed(now, ZoneId.of("Asia/Shanghai"))
    private lateinit var repository: ControllableRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        repository = ControllableRepository()
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun createViewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()) = ImportViewModel(
        savedStateHandle,
        PreviewFeedUseCase(repository),
        SubscribeUseCase(repository),
        clock,
    )

    @Test
    fun preview_loadingThenPreviewCard() = runTest {
        val viewModel = createViewModel()
        viewModel.onEvent(ImportEvent.InputChanged("citywalker.example.com/feed.xml"))

        viewModel.onEvent(ImportEvent.PreviewRequested)
        assertEquals(ImportPhase.Loading, viewModel.uiState.value.phase)

        repository.respond(DataResult.Success(preview()))
        val card = (viewModel.uiState.value.phase as ImportPhase.Preview).card
        assertEquals("城市漫游者", card.title)
        assertEquals(3, card.episodeCount)
        assertEquals(RelativeTime.Yesterday, card.lastUpdated)
        assertEquals(UpdateFrequency.Biweekly, card.updateFrequency)
        assertTrue(viewModel.uiState.value.canSubscribe)
        assertEquals("https://citywalker.example.com/feed.xml", repository.requestedUrls.single())
    }

    @Test
    fun preview_failure_showsMessage_retryRequestsAgain() = runTest {
        val viewModel = createViewModel()
        viewModel.onEvent(ImportEvent.Pasted("https://example.com/feed.xml"))
        repository.respond(DataResult.Failure(DataError.Http(404)))

        val error = viewModel.uiState.value.phase as ImportPhase.Error
        assertEquals(R.string.import_error_http, error.message.textRes)
        assertEquals(listOf(404), error.message.formatArgs)

        viewModel.onEvent(ImportEvent.Retry)
        assertEquals(ImportPhase.Loading, viewModel.uiState.value.phase)
        assertEquals(2, repository.requestedUrls.size)
    }

    @Test
    fun invalidInput_showsInvalidUrlWithoutRequest() = runTest {
        val viewModel = createViewModel()

        viewModel.onEvent(ImportEvent.Pasted("城市漫游者"))

        val error = viewModel.uiState.value.phase as ImportPhase.Error
        assertEquals(R.string.import_error_invalid_url, error.message.textRes)
        assertTrue(repository.requestedUrls.isEmpty())
    }

    @Test
    fun newRequest_cancelsOldOne_onlyLatestResultShown() = runTest {
        val viewModel = createViewModel()
        viewModel.onEvent(ImportEvent.Pasted("https://a.example.com/feed.xml"))
        val first = repository.pending!!

        viewModel.onEvent(ImportEvent.Pasted("https://b.example.com/feed.xml"))
        // 旧请求晚到：已被取消，结果不显示
        first.complete(DataResult.Success(preview(title = "旧节目")))
        assertEquals(ImportPhase.Loading, viewModel.uiState.value.phase)

        repository.respond(DataResult.Success(preview(title = "新节目")))
        assertEquals("新节目", (viewModel.uiState.value.phase as ImportPhase.Preview).card.title)
    }

    @Test
    fun editingInput_afterPreview_backToIdle() = runTest {
        val viewModel = createViewModel()
        viewModel.onEvent(ImportEvent.Pasted("https://example.com/feed.xml"))
        repository.respond(DataResult.Success(preview()))

        viewModel.onEvent(ImportEvent.InputChanged("https://example.com/other.xml"))

        assertEquals(ImportPhase.Idle, viewModel.uiState.value.phase)
        assertFalse(viewModel.uiState.value.canSubscribe)
    }

    @Test
    fun subscribe_writesThenSubscribed() = runTest {
        val viewModel = createViewModel()
        viewModel.onEvent(ImportEvent.Pasted("https://example.com/feed.xml"))
        repository.respond(DataResult.Success(preview()))

        viewModel.onEvent(ImportEvent.Subscribe)

        assertEquals(ImportPhase.Subscribed, viewModel.uiState.value.phase)
        assertEquals("城市漫游者", repository.subscribed.single().podcast.title)
    }

    @Test
    fun alreadySubscribed_cannotSubscribeAgain() = runTest {
        val viewModel = createViewModel()
        viewModel.onEvent(ImportEvent.Pasted("https://example.com/feed.xml"))
        repository.respond(DataResult.Success(preview(isAlreadySubscribed = true)))

        assertFalse(viewModel.uiState.value.canSubscribe)
        viewModel.onEvent(ImportEvent.Subscribe)

        assertTrue(viewModel.uiState.value.phase is ImportPhase.Preview)
        assertTrue(repository.subscribed.isEmpty())
    }

    @Test
    fun unavailableSegment_ignored() = runTest {
        val viewModel = createViewModel()

        viewModel.onEvent(ImportEvent.SegmentSelected(ImportSegment.OpmlFile))

        assertEquals(ImportSegment.RssUrl, viewModel.uiState.value.segment)
    }

    @Test
    fun inputRestoredFromSavedState_dismissClearsIt() = runTest {
        val saved = SavedStateHandle()
        createViewModel(saved).onEvent(ImportEvent.InputChanged("https://example.com/feed.xml"))

        // 进程被回收后重建：恢复输入，回到 Idle
        val restored = createViewModel(saved)
        assertEquals("https://example.com/feed.xml", restored.uiState.value.input)
        assertEquals(ImportPhase.Idle, restored.uiState.value.phase)

        restored.onEvent(ImportEvent.Dismissed)
        assertEquals(ImportUiState(), restored.uiState.value)
        assertNull(saved.get<String>("import_input"))
    }

    private fun preview(title: String = "城市漫游者", isAlreadySubscribed: Boolean = false): FeedPreview {
        val latest = now - Duration.ofDays(1)
        val podcast = Podcast(
            id = "p",
            feedUrl = "https://example.com/feed.xml",
            title = title,
            author = "阿岚",
            category = "文化",
            lastUpdatedAt = latest,
            isSubscribed = false,
        )
        val episodes = (0..2).map { i ->
            Episode(
                id = "e$i",
                podcastId = "p",
                title = "第 ${58 - i} 期",
                publishedAt = latest - Duration.ofDays(14L * i),
                durationMs = 3_600_000,
                audioUrl = "https://example.com/$i.mp3",
            )
        }
        return FeedPreview(podcast, episodes, isAlreadySubscribed)
    }

    /** 预览请求挂起，直到测试调用 [respond]；用来覆盖加载中、取消、晚到的结果。 */
    private class ControllableRepository : PodcastRepository {
        val requestedUrls = mutableListOf<String>()
        val subscribed = mutableListOf<FeedPreview>()
        var pending: CompletableDeferred<DataResult<FeedPreview>>? = null

        fun respond(result: DataResult<FeedPreview>) {
            pending!!.complete(result)
        }

        override fun observeSubscriptions(): Flow<List<Podcast>> = emptyFlow()

        override suspend fun fetchFeed(feedUrl: String): DataResult<FeedPreview> {
            requestedUrls += feedUrl
            val deferred = CompletableDeferred<DataResult<FeedPreview>>()
            pending = deferred
            return deferred.await()
        }

        override suspend fun subscribe(preview: FeedPreview) {
            subscribed += preview
        }
    }
}
```

---

## Step 7：验证

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
grep -rn "import android\|import androidx" app/src/main/java/com/echopod/domain/
```

预期：

- 单测 **93** 个通过（76 + `FeedUrlTest` 2 + `UpdateFrequencyTest` 3 + `ImportUseCasesTest` 3 + `ImportViewModelTest` 9）；
- `grep` 没有输出；
- 设备测试数量不变（64，含周三后补的 `DebugSeederTest` 3 个；少第 2 周那 1 个时是 63）。

---

## 提交顺序一览

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `feat(domain): feed url normalization, update frequency and import use cases` | `FeedUrl.kt`、`UpdateFrequency.kt`、两个 UseCase、三个 domain 测试 | 单测 84 |
| 2 | `feat(import): import view model state machine` | `UiMessage.kt`、`importing/` 下 4 个文件、`strings.xml`、`ImportViewModelTest.kt` | 单测 93 |

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| 某些 feed 只能用 http 访问，强制 https 后失败 | 绝大多数托管平台都支持 https；遇到时显示网络错误。真有需要再按域名放行明文，并在第 3 周计划里记录 |
| 用户粘贴的是节目主页而不是 RSS 地址 | 返回 `NotAFeed`，文案提示去主页找"RSS"链接；第 7 周的小宇宙链接解析会覆盖最常见的情况 |
| 更新频率在节目刚开播时不准 | 少于 3 期显示"不定期"，不硬猜 |
| ViewModel 作用域是 Activity，状态在对话框关闭后残留 | 所有关闭路径（关闭按钮、返回键、点外面、订阅完成）都发 `Dismissed`，周五的 `ImportRoute` 统一处理；测试 `inputRestoredFromSavedState_dismissClearsIt` 覆盖 |

---

## 下一步（本文档之外）

[week-03-import-friday.md](week-03-import-friday.md)：导入对话框的三种断点布局、Coil 封面、接入外壳，M2 验收。
