# EchoPod 编码步骤：第 3 周周二 · 数据层 —— RSS 解析器与 feed → domain 映射

> 架构：Clean Architecture + MVVM ｜ 本日只写 data 层的纯解析逻辑，**不联网、不写库、不改 UI**
>
> 所属排期：[development-schedule.md](../development-schedule.md) 第 3 周周二 · 路线图 [development-roadmap.md](../development-roadmap.md) 阶段 2 后半第 4 步（RSS 解析器）· 整体计划 [week-03-plan.md](week-03-plan.md)
>
> 前置文档：[week-03-data-monday.md](week-03-data-monday.md)（Room 实体与 DAO）
>
> **验证情况**：2026-12-08 在临时 worktree（基于提交 `4cb5558` + 周一代码）里按本文代码完整试写了一遍，你的工作区没有改动。
> - `assembleDebug` 通过。
> - `testDebugUnitTest` 共 **69** 个通过（周一 51 + 本文 18）。
> - 设备测试：本文新增的 `RssParserAndroidTest` **2** 个在 `emulator-5554` 上通过（`com.echopod.data` 包共 10 个）。
> - 试写时发现 kxml 遇到**被截断的 XML 不报错**，已在解析器里处理（设计决定 6）。

---

## 0. 现状与目标

**已完成：** Room 三张表、DAO、映射（周一）。

**本日要做：**

1. `RssParser`：用 `XmlPullParser` 流式解析播客 RSS，处理 `itunes:`、`content:`、`podcast:` 三个命名空间（Step 2）。
2. 容错小工具：`RssDateParser`（`pubDate` 的各种写法）、`ItunesDurationParser`（`itunes:duration`）、`htmlToPlainText`（简介去标签）（Step 3）。
3. `RssFeed.toParsedFeed()`：解析结果 → domain `Podcast` + `List<Episode>`，包括节目 / 单集 id 的生成规则（Step 4）。
4. 测试：4 份样本 feed + 1 个 HTML 页面放在 `test/resources/rss/`，JVM 单测 18 个；设备上用 Android 自带的解析器再跑 2 个（Step 5–6）。

**不做：** 下载 feed（周三 OkHttp）；写数据库（周三仓库）；章节内容（阶段 6，今天只记录 `podcast:chapters` 的链接）。

**完成标准：**

1. `./gradlew :app:testDebugUnitTest` 69 个通过。
2. 所有样本都能解析；只有"不是 RSS"（HTML、没有 `<channel>`、XML 损坏或截断）会抛 `RssParseException`。
3. `RssParserAndroidTest` 2 个在模拟器上通过。

### 设计决定

| # | 决定 | 原因 |
|---|---|---|
| 1 | 样本 feed **按真实托管平台的格式手写，内容虚构**，不下载真实节目的 feed | 真实 feed 的节目内容有版权；手写还能把边界情况（缺 guid、日期写错、没有音频）集中放进一份样本。四份样本分别仿照国内独立托管平台、海外大平台、Podcasting 2.0、边界情况。想用真实 feed 时，裁剪到 3–5 个 item 再放进来即可 |
| 2 | JVM 单测用 **kxml2**（`testImplementation`）提供解析器；App 里用 `android.util.Xml` | Android 自带的解析器就是 kxml，行为一致；JVM 单测里 `android.util.Xml` 只是桩，调用会报错。`RssParser` 接收一个"创建解析器"的函数，测试传 `KXmlParser()` |
| 3 | 另加一个 androidTest 用 App 实际的 `Xml.newPullParser()` 跑一遍 | JVM 单测覆盖不到平台解析器；两个测试足够确认命名空间、CDATA、截断的行为一致 |
| 4 | 解析结果先放 data 层 DTO `RssFeed` / `RssItem`，再映射成 domain | DTO 保留 domain 不需要的字段（`showNotesHtml`、`chaptersUrl`、`guid`），阶段 6 用；domain 模型不被 RSS 格式绑住 |
| 5 | 作者回退到 `itunes:owner/itunes:name`，**不用** `managingEditor` | `managingEditor` 按 RSS 规范是邮箱（`a@b.com (名字)`），显示出来不友好；`itunes:owner` 的名字是给人看的。计划里写的 `managingEditor` 以本文为准 |
| 6 | 元素还没闭合就读到文档结尾时，**抛 `RssParseException`** | kxml 对截断的输入不报错，直接返回 `END_DOCUMENT`。下载中断时会得到半份 feed，不能当成功——否则只导入了一半单集 |
| 7 | 星期**直接去掉不校验**；时区缩写按 RFC 822（`CST` 是美国中部时间） | 真实 feed 里星期写错很常见，`java.time` 严格校验会整条解析失败；`CST` 的歧义在 RFC 822 里有明确定义 |
| 8 | 没有 `<enclosure>` 的 item 跳过；id 重复的 item 只保留第一条；`pubDate` 解析失败的记为 `Instant.EPOCH` | 不能播放的单集没有意义；重复 guid 会让 `@Upsert` 互相覆盖；EPOCH 让它排在最后，而不是假装是最新一集 |
| 9 | 节目 id = `feedUrl` 的 SHA-256 前 32 位十六进制；单集 id = `podcastId|guid` 的 SHA-256 前 32 位 | 同一地址重复导入得到同一个 id（天然去重）；不同节目的 guid 撞车也不冲突；128 位足够避免碰撞 |
| 10 | 简介去 HTML 用自己写的 `htmlToPlainText`，不用 `android.text.Html` | 同设计决定 2，JVM 单测里不可用；简介只需要粗略纯文本 |

---

## 0.1 文件位置一览（新建 / 修改哪些文件、放在哪个包）

```text
（项目根）
├── gradle/libs.versions.toml                 # 修改：kxml2（Step 1）
└── app/
    ├── build.gradle.kts                      # 修改：testImplementation(libs.kxml2)（Step 1）
    └── src/
        ├── main/java/com/echopod/data/podcast/remote/      # 新建包
        │   ├── RssFeedMapper.kt                            # 新建：RssFeed → domain、FeedIds（Step 4）
        │   └── rss/                                        # 新建包
        │       ├── RssFeed.kt                              # 新建：DTO + RssParseException（Step 2）
        │       ├── RssParser.kt                            # 新建（Step 2）
        │       ├── RssDateParser.kt                        # 新建（Step 3）
        │       ├── ItunesDurationParser.kt                 # 新建（Step 3）
        │       └── HtmlText.kt                             # 新建（Step 3）
        ├── test/
        │   ├── resources/rss/                              # 新建目录：样本（Step 5）
        │   │   ├── chinese_indie.xml
        │   │   ├── hosted_english.xml
        │   │   ├── podcasting20_chapters.xml
        │   │   ├── edge_cases.xml
        │   │   └── not_a_feed.html
        │   └── java/com/echopod/data/podcast/remote/
        │       ├── RssFeedMapperTest.kt                    # 新建（Step 6）
        │       └── rss/
        │           ├── RssParserTest.kt                    # 新建（Step 6）
        │           ├── RssDateParserTest.kt                # 新建（Step 6）
        │           ├── ItunesDurationParserTest.kt         # 新建（Step 6）
        │           └── HtmlTextTest.kt                     # 新建（Step 6）
        └── androidTest/java/com/echopod/data/podcast/remote/rss/
            └── RssParserAndroidTest.kt                     # 新建（Step 6）
```

| 文件 | 完整路径 | `package` | 新建 / 修改 | 步骤 |
|---|---|---|---|---|
| `libs.versions.toml` | `gradle/libs.versions.toml` | —（版本目录） | 修改 | Step 1 |
| `build.gradle.kts`（app） | `app/build.gradle.kts` | —（构建脚本） | 修改 | Step 1 |
| `RssFeed.kt` | `app/src/main/java/com/echopod/data/podcast/remote/rss/RssFeed.kt` | `com.echopod.data.podcast.remote.rss` | 新建 | Step 2 |
| `RssParser.kt` | `app/src/main/java/com/echopod/data/podcast/remote/rss/RssParser.kt` | `com.echopod.data.podcast.remote.rss` | 新建 | Step 2 |
| `RssDateParser.kt` | `app/src/main/java/com/echopod/data/podcast/remote/rss/RssDateParser.kt` | `com.echopod.data.podcast.remote.rss` | 新建 | Step 3 |
| `ItunesDurationParser.kt` | `app/src/main/java/com/echopod/data/podcast/remote/rss/ItunesDurationParser.kt` | `com.echopod.data.podcast.remote.rss` | 新建 | Step 3 |
| `HtmlText.kt` | `app/src/main/java/com/echopod/data/podcast/remote/rss/HtmlText.kt` | `com.echopod.data.podcast.remote.rss` | 新建 | Step 3 |
| `RssFeedMapper.kt` | `app/src/main/java/com/echopod/data/podcast/remote/RssFeedMapper.kt` | `com.echopod.data.podcast.remote` | 新建 | Step 4 |
| 样本 ×5 | `app/src/test/resources/rss/*.xml`、`not_a_feed.html` | —（测试资源） | 新建 | Step 5 |
| `RssParserTest.kt` | `app/src/test/java/com/echopod/data/podcast/remote/rss/RssParserTest.kt` | `com.echopod.data.podcast.remote.rss` | 新建 | Step 6 |
| `RssDateParserTest.kt` | `app/src/test/java/com/echopod/data/podcast/remote/rss/RssDateParserTest.kt` | `com.echopod.data.podcast.remote.rss` | 新建 | Step 6 |
| `ItunesDurationParserTest.kt` | `app/src/test/java/com/echopod/data/podcast/remote/rss/ItunesDurationParserTest.kt` | `com.echopod.data.podcast.remote.rss` | 新建 | Step 6 |
| `HtmlTextTest.kt` | `app/src/test/java/com/echopod/data/podcast/remote/rss/HtmlTextTest.kt` | `com.echopod.data.podcast.remote.rss` | 新建 | Step 6 |
| `RssFeedMapperTest.kt` | `app/src/test/java/com/echopod/data/podcast/remote/RssFeedMapperTest.kt` | `com.echopod.data.podcast.remote` | 新建 | Step 6 |
| `RssParserAndroidTest.kt` | `app/src/androidTest/java/com/echopod/data/podcast/remote/rss/RssParserAndroidTest.kt` | `com.echopod.data.podcast.remote.rss` | 新建 | Step 6 |

**为什么这样放：**

- **`data/podcast/remote/`**（路线图 §3.1 的 `data/<feature>/remote/`）：从网络来的数据。周三的 `FeedRemoteDataSource` 也放这里。
- **`rss/` 子包**：解析器和它的 DTO、小工具只服务于 RSS 格式；第 7 周的 OPML 解析可以平行地放 `remote/opml/`。
- **`RssFeedMapper.kt` 在 `remote/` 而不在 `rss/`**：它连接 RSS 格式和 domain，周三的仓库直接用；`FeedIds` 和它放一起，因为 id 规则只在"从 feed 生成 domain"时用到。
- **样本放 `test/resources/rss/`**：JVM 单测用 `javaClass.getResourceAsStream("/rss/…")` 读取。周三的 Debug 种子数据会复制其中三份到 `src/debug/assets/seed/`。

---

## Step 0：开工前

1. 周一的三个提交已完成，单测 51 个通过。
2. 本日只跑 JVM 单测，最后跑一次 `com.echopod.data` 包的设备测试。

---

## Step 1：测试依赖 kxml2

**文件**：`gradle/libs.versions.toml`、`app/build.gradle.kts`（构建文件，没有包名）。

`[versions]` 加：

```toml
kxml2 = "2.3.0"               # 只用于 JVM 单测：提供 XmlPullParser 实现
```

`[libraries]` 加：

```toml
kxml2 = { module = "net.sf.kxml:kxml2", version.ref = "kxml2" }
```

`app/build.gradle.kts`：

```kotlin
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.kxml2)   // 新增
```

只是测试依赖，不进 APK。

---

## Step 2：DTO 与解析器

### 2.1 `RssFeed`

**文件**：`data/podcast/remote/rss/RssFeed.kt`（包 `com.echopod.data.podcast.remote.rss`）。

```kotlin
package com.echopod.data.podcast.remote.rss

import java.time.Instant

/**
 * RSS 解析结果，只在 data 层使用；由 [com.echopod.data.podcast.remote.toParsedFeed] 转成 domain 模型。
 *
 * 字段取值规则（回退顺序）见 [RssParser]。缺失的文本字段是空字符串，缺失的可选字段是 null。
 */
data class RssFeed(
    val title: String,
    val author: String,
    val description: String,
    val artworkUrl: String?,
    val category: String?,
    val items: List<RssItem>,
)

/**
 * 一个 `<item>`。
 *
 * @param publishedAt `pubDate` 解析失败或缺失时为 null。
 * @param durationMs `itunes:duration` 缺失或无法解析时为 0。
 * @param enclosureUrl 没有 `<enclosure>` 时为 null；这样的 item 不能播放，映射时跳过。
 * @param showNotesHtml `content:encoded`，没有时用 `description` 原文；保留 HTML，阶段 6 单集详情使用。
 * @param chaptersUrl `podcast:chapters` 的 url，阶段 6 章节使用。
 */
data class RssItem(
    val guid: String?,
    val title: String,
    val publishedAt: Instant?,
    val durationMs: Long,
    val enclosureUrl: String?,
    val enclosureLength: Long?,
    val number: Int?,
    val summary: String,
    val showNotesHtml: String?,
    val chaptersUrl: String?,
)

/** 输入不是 RSS（HTML 页面、Atom、XML 格式错误等）。 */
class RssParseException(message: String, cause: Throwable? = null) : Exception(message, cause)
```

### 2.2 `RssParser`

**文件**：`data/podcast/remote/rss/RssParser.kt`（包 `com.echopod.data.podcast.remote.rss`）。

结构：`parse` → `readRss` → `readChannel`（里面逐个 `readItem`）。文件末尾四个私有扩展函数是 `XmlPullParser` 的常用套路：

| 函数 | 作用 |
|---|---|
| `forEachChild` | 依次停在当前元素的每个直接子元素上；子元素必须在 block 里读完 |
| `readText` | 读当前元素的文本（CDATA 一起读出），停在它的结束标签 |
| `skip` | 跳过当前元素和所有子元素 |
| `attr` | 读属性，空字符串当作 null |

三个函数在读到文档结尾时都调用 `truncated()` 抛异常（设计决定 6）。

```kotlin
package com.echopod.data.podcast.remote.rss

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject

/**
 * 用 [XmlPullParser] 流式解析播客 RSS。
 *
 * 容错原则：只有"根元素不是 `<rss>` / 没有 `<channel>` / XML 本身损坏"才抛 [RssParseException]；
 * 单个字段缺失或格式不对时取默认值，不影响其他字段。
 *
 * | 字段 | 取值顺序 |
 * |---|---|
 * | 节目封面 | `itunes:image@href` → `image/url` |
 * | 节目简介 | `itunes:summary` → `description`（去 HTML 标签） |
 * | 作者 | `itunes:author` → `itunes:owner/itunes:name` → 空 |
 * | 分类 | 第一个 `itunes:category@text` |
 * | 单集简介 | `itunes:summary` → `description`（去 HTML 标签） |
 * | Show Notes | `content:encoded` → `description`（保留 HTML） |
 *
 * @param newParser 创建解析器。App 里用 `android.util.Xml`；JVM 单测里传 kxml2 的 `KXmlParser`。
 */
class RssParser(private val newParser: () -> XmlPullParser) {

    @Inject
    constructor() : this(Xml::newPullParser)

    /** 编码由 XML 声明决定（默认 UTF-8）。 */
    fun parse(input: InputStream): RssFeed = try {
        val parser = newParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setInput(input, null)
        }
        parser.nextTag()
        if (parser.name != "rss" || parser.namespace.isNotEmpty()) {
            throw RssParseException("根元素是 <${parser.name}>，不是 <rss>")
        }
        readRss(parser)
    } catch (e: XmlPullParserException) {
        throw RssParseException("XML 格式错误", e)
    } catch (e: IOException) {
        throw RssParseException("读取失败", e)
    }

    private fun readRss(parser: XmlPullParser): RssFeed {
        var feed: RssFeed? = null
        parser.forEachChild {
            if (parser.isTag(NS_NONE, "channel") && feed == null) feed = readChannel(parser) else parser.skip()
        }
        return feed ?: throw RssParseException("缺少 <channel>")
    }

    private fun readChannel(parser: XmlPullParser): RssFeed {
        var title = ""
        var itunesAuthor = ""
        var ownerName = ""
        var itunesSummary = ""
        var description = ""
        var itunesImage: String? = null
        var imageUrl: String? = null
        var category: String? = null
        val items = mutableListOf<RssItem>()

        parser.forEachChild {
            when {
                parser.isTag(NS_NONE, "title") -> title = parser.readText()
                parser.isTag(NS_NONE, "description") -> description = parser.readText()
                parser.isTag(NS_NONE, "image") -> imageUrl = readImageUrl(parser)
                parser.isTag(NS_NONE, "item") -> items += readItem(parser)
                parser.isTag(NS_ITUNES, "author") -> itunesAuthor = parser.readText()
                parser.isTag(NS_ITUNES, "summary") -> itunesSummary = parser.readText()
                parser.isTag(NS_ITUNES, "owner") -> ownerName = readOwnerName(parser)
                parser.isTag(NS_ITUNES, "image") -> {
                    itunesImage = parser.attr("href")
                    parser.skip()
                }
                parser.isTag(NS_ITUNES, "category") -> {
                    if (category == null) category = parser.attr("text")
                    parser.skip()
                }
                else -> parser.skip()
            }
        }

        return RssFeed(
            title = title,
            author = itunesAuthor.ifEmpty { ownerName },
            description = htmlToPlainText(itunesSummary.ifEmpty { description }),
            artworkUrl = itunesImage ?: imageUrl,
            category = category,
            items = items,
        )
    }

    private fun readItem(parser: XmlPullParser): RssItem {
        var guid: String? = null
        var title = ""
        var pubDate = ""
        var duration = ""
        var enclosureUrl: String? = null
        var enclosureLength: Long? = null
        var episode = ""
        var itunesSummary = ""
        var description = ""
        var contentEncoded = ""
        var chaptersUrl: String? = null

        parser.forEachChild {
            when {
                parser.isTag(NS_NONE, "guid") -> guid = parser.readText().ifEmpty { null }
                parser.isTag(NS_NONE, "title") -> title = parser.readText()
                parser.isTag(NS_NONE, "pubDate") -> pubDate = parser.readText()
                parser.isTag(NS_NONE, "description") -> description = parser.readText()
                parser.isTag(NS_NONE, "enclosure") -> {
                    enclosureUrl = parser.attr("url")
                    enclosureLength = parser.attr("length")?.toLongOrNull()?.takeIf { it > 0 }
                    parser.skip()
                }
                parser.isTag(NS_ITUNES, "duration") -> duration = parser.readText()
                parser.isTag(NS_ITUNES, "episode") -> episode = parser.readText()
                parser.isTag(NS_ITUNES, "summary") -> itunesSummary = parser.readText()
                parser.isTag(NS_CONTENT, "encoded") -> contentEncoded = parser.readText()
                parser.isTag(NS_PODCAST, "chapters") -> {
                    chaptersUrl = parser.attr("url")
                    parser.skip()
                }
                else -> parser.skip()
            }
        }

        return RssItem(
            guid = guid,
            title = title,
            publishedAt = RssDateParser.parse(pubDate),
            durationMs = ItunesDurationParser.parseMillis(duration),
            enclosureUrl = enclosureUrl,
            enclosureLength = enclosureLength,
            number = episode.toIntOrNull(),
            summary = htmlToPlainText(itunesSummary.ifEmpty { description }),
            showNotesHtml = contentEncoded.ifEmpty { description }.ifEmpty { null },
            chaptersUrl = chaptersUrl,
        )
    }

    /** `<image><url>…</url></image>` */
    private fun readImageUrl(parser: XmlPullParser): String? {
        var url: String? = null
        parser.forEachChild {
            if (parser.isTag(NS_NONE, "url")) url = parser.readText().ifEmpty { null } else parser.skip()
        }
        return url
    }

    /** `<itunes:owner><itunes:name>…</itunes:name></itunes:owner>` */
    private fun readOwnerName(parser: XmlPullParser): String {
        var name = ""
        parser.forEachChild {
            if (parser.isTag(NS_ITUNES, "name")) name = parser.readText() else parser.skip()
        }
        return name
    }

    private companion object {
        const val NS_NONE = ""
        const val NS_ITUNES = "http://www.itunes.com/dtds/podcast-1.0.dtd"
        const val NS_CONTENT = "http://purl.org/rss/1.0/modules/content/"
        const val NS_PODCAST = "https://podcastindex.org/namespace/1.0"
    }
}

// ---- XmlPullParser 小工具：调用时解析器都停在某个 START_TAG 上 ----

private fun XmlPullParser.isTag(namespace: String, name: String): Boolean =
    this.namespace == namespace && this.name == name

/** 属性值，去掉首尾空白；没有或为空时返回 null。 */
private fun XmlPullParser.attr(name: String): String? =
    getAttributeValue(null, name)?.trim()?.ifEmpty { null }

/** 依次停在当前元素的每个直接子元素上调用 [block]；[block] 必须把这个子元素读完（readText / skip / forEachChild）。 */
private inline fun XmlPullParser.forEachChild(block: () -> Unit) {
    val depth = depth
    while (true) {
        when (next()) {
            XmlPullParser.START_TAG -> block()
            XmlPullParser.END_TAG -> if (this.depth == depth) return
            XmlPullParser.END_DOCUMENT -> throw truncated()
        }
    }
}

/** 读当前元素的文本（CDATA 一并读出），读到它的结束标签为止；子元素里的文本忽略。 */
private fun XmlPullParser.readText(): String {
    val depth = depth
    val text = StringBuilder()
    while (true) {
        when (next()) {
            XmlPullParser.TEXT -> if (this.depth == depth) text.append(this.text)
            XmlPullParser.END_TAG -> if (this.depth == depth) return text.toString().trim()
            XmlPullParser.END_DOCUMENT -> throw truncated()
        }
    }
}

/** 跳过当前元素（含所有子元素）。 */
private fun XmlPullParser.skip() {
    val depth = depth
    while (true) {
        when (next()) {
            XmlPullParser.END_TAG -> if (this.depth == depth) return
            XmlPullParser.END_DOCUMENT -> throw truncated()
        }
    }
}

/** 元素还没闭合就到了文档结尾：下载被截断。kxml 在这种情况下不报错，需要自己判断。 */
private fun truncated() = RssParseException("XML 不完整")
```

---

## Step 3：容错小工具

**文件**：`RssDateParser.kt`、`ItunesDurationParser.kt`、`HtmlText.kt`，都在 `data/podcast/remote/rss/`（包 `com.echopod.data.podcast.remote.rss`）。

### 3.1 `RssDateParser`

先做三步规范化，再用一个宽松的格式解析：去掉开头的星期 → 时区缩写换成数字偏移 → `+08:00` 换成 `+0800`。格式 `d MMM yyyy H:mm[:ss] xx` 允许一位数日期和小时、秒可省略。都不行时再试 ISO 8601。

```kotlin
package com.echopod.data.podcast.remote.rss

import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DateTimeParseException
import java.util.Locale

/**
 * 解析 RSS `pubDate`。标准是 RFC 822，但真实 feed 的写法很多，这里兼容：
 *
 * - 星期缺失或写错（直接去掉星期，不校验）；
 * - 日期、小时是一位数；没有秒；
 * - 时区写成 `+0800`、`+08:00`、`GMT` / `UT` / `UTC` / `Z`，或美国时区缩写（`EST`、`PDT` 等，按 RFC 822 的含义）；
 * - 月份大小写不规范；
 * - 少数 feed 用 ISO 8601（`2026-12-07T20:00:00+08:00`）。
 *
 * 无法解析时返回 null。
 */
object RssDateParser {

    private val RFC_822: DateTimeFormatter = DateTimeFormatterBuilder()
        .parseCaseInsensitive()
        .appendPattern("d MMM yyyy H:mm[:ss] xx")
        .toFormatter(Locale.ENGLISH)

    private val LEADING_WEEKDAY = Regex("^[A-Za-z]+,?\\s+")
    private val COLON_OFFSET = Regex("([+-]\\d{2}):(\\d{2})$")

    /** RFC 822 的时区缩写；`CST` 按美国中部时间处理（RFC 822 的定义），不是中国标准时间。 */
    private val ZONE_OFFSETS = mapOf(
        "GMT" to "+0000", "UT" to "+0000", "UTC" to "+0000", "Z" to "+0000",
        "EST" to "-0500", "EDT" to "-0400",
        "CST" to "-0600", "CDT" to "-0500",
        "MST" to "-0700", "MDT" to "-0600",
        "PST" to "-0800", "PDT" to "-0700",
    )

    fun parse(text: String): Instant? {
        val raw = text.trim().replace(Regex("\\s+"), " ")
        if (raw.isEmpty()) return null
        return parseRfc822(raw) ?: parseIso8601(raw)
    }

    private fun parseRfc822(raw: String): Instant? {
        var value = raw.replace(LEADING_WEEKDAY, "")
        val zone = value.substringAfterLast(' ')
        ZONE_OFFSETS[zone.uppercase(Locale.ROOT)]?.let { value = value.dropLast(zone.length) + it }
        value = value.replace(COLON_OFFSET, "$1$2")
        return try {
            OffsetDateTime.parse(value, RFC_822).toInstant()
        } catch (e: DateTimeParseException) {
            null
        }
    }

    private fun parseIso8601(raw: String): Instant? = try {
        OffsetDateTime.parse(raw, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant()
    } catch (e: DateTimeParseException) {
        null
    }
}
```

### 3.2 `ItunesDurationParser`

```kotlin
package com.echopod.data.podcast.remote.rss

/**
 * 解析 `itunes:duration`，返回毫秒。支持：
 *
 * - 纯秒数：`3125`、`3125.6`（小数部分舍去）；
 * - `MM:SS`：`59:12`；
 * - `HH:MM:SS`：`1:02:03`、`01:02:03`。
 *
 * 空值或无法解析时返回 0（页面不显示时长）。
 */
object ItunesDurationParser {

    fun parseMillis(text: String): Long {
        val value = text.trim()
        if (value.isEmpty()) return 0
        val parts = value.split(':')
        if (parts.size > 3) return 0
        var seconds = 0L
        for ((index, part) in parts.withIndex()) {
            val isLast = index == parts.lastIndex
            val number = if (isLast) part.toDoubleOrNull()?.toLong() else part.toLongOrNull()
            if (number == null || number < 0) return 0
            seconds = seconds * 60 + number
        }
        return seconds * 1000
    }
}
```

### 3.3 `htmlToPlainText`

`&amp;` 最后解码：先解 `&amp;` 的话，原文的 `&amp;lt;`（表示字面的 `&lt;`）会被解成 `<`。

```kotlin
package com.echopod.data.podcast.remote.rss

private val BLOCK_TAG = Regex("(?i)<\\s*(br|/p|/div|/li|/h[1-6])\\b[^>]*>")
private val ANY_TAG = Regex("<[^>]*>")
private val NUMERIC_ENTITY = Regex("&#(x?)([0-9a-fA-F]+);")
private val SPACES = Regex("[ \\t\\u00A0]+")
private val BLANK_LINES = Regex("\\s*\\n\\s*")

private val NAMED_ENTITIES = mapOf(
    "&nbsp;" to " ", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"", "&apos;" to "'", "&amp;" to "&",
)

/**
 * 把 RSS 简介里的 HTML 转成纯文本：块级标签换行，其余标签去掉，常见实体解码，空白合并。
 *
 * 不用 `android.text.Html`：它在 JVM 单测里不可用，而简介只需要粗略的纯文本（列表、详情里显示两三行）。
 */
internal fun htmlToPlainText(html: String): String {
    if ('<' !in html && '&' !in html) return html.trim()
    var text = html.replace(BLOCK_TAG, "\n").replace(ANY_TAG, "")
    text = NUMERIC_ENTITY.replace(text) { match ->
        val radix = if (match.groupValues[1].isEmpty()) 10 else 16
        match.groupValues[2].toIntOrNull(radix)?.let { String(Character.toChars(it)) } ?: match.value
    }
    // &amp; 最后解码，避免 "&amp;lt;" 被解成 "<"
    NAMED_ENTITIES.forEach { (entity, char) -> text = text.replace(entity, char) }
    return text.replace(SPACES, " ").replace(BLANK_LINES, "\n").trim()
}
```

---

## Step 4：feed → domain

**文件**：`data/podcast/remote/RssFeedMapper.kt`（包 `com.echopod.data.podcast.remote`）。

`toParsedFeed(feedUrl)` 的 `feedUrl` 是**规范化后的订阅地址**（周四 `FeedUrl.normalize` 的结果），不是重定向后的最终地址：用户粘贴的地址才是"这个节目"的身份，托管平台换 CDN 不应该让它变成另一个节目。

```kotlin
package com.echopod.data.podcast.remote

import com.echopod.data.podcast.remote.rss.RssFeed
import com.echopod.domain.podcast.model.Episode
import com.echopod.domain.podcast.model.Podcast
import java.security.MessageDigest
import java.time.Instant

/** 一份 feed 转成的 domain 数据：节目 + 可播放的单集（按发布时间从新到旧）。 */
data class ParsedFeed(
    val podcast: Podcast,
    val episodes: List<Episode>,
)

/**
 * [RssFeed] → domain 模型。
 *
 * - `Podcast.id` 由 [feedUrl] 生成，同一地址重复导入得到同一个 id；
 * - `Episode.id` 由节目 id + guid 生成（没有 guid 时用 enclosure URL），不同节目的 guid 撞车也不冲突；
 * - 没有 enclosure 的 item 跳过；id 重复的 item 只保留第一条；
 * - `pubDate` 无法解析的单集，发布时间记为 [Instant.EPOCH]（排在最后）；
 * - 结果是"未订阅"状态，点订阅时由仓库改为已订阅。
 *
 * @param feedUrl 规范化后的订阅地址（周四 `FeedUrl.normalize` 的结果），不是重定向后的最终地址。
 */
fun RssFeed.toParsedFeed(feedUrl: String): ParsedFeed {
    val podcastId = FeedIds.podcastId(feedUrl)
    val episodes = items
        .mapNotNull { item ->
            val audioUrl = item.enclosureUrl ?: return@mapNotNull null
            Episode(
                id = FeedIds.episodeId(podcastId, item.guid ?: audioUrl),
                podcastId = podcastId,
                title = item.title,
                publishedAt = item.publishedAt ?: Instant.EPOCH,
                durationMs = item.durationMs,
                audioUrl = audioUrl,
                summary = item.summary,
                number = item.number,
                sizeBytes = item.enclosureLength,
            )
        }
        .distinctBy { it.id }
        .sortedByDescending { it.publishedAt }

    val podcast = Podcast(
        id = podcastId,
        feedUrl = feedUrl,
        title = title.ifEmpty { feedUrl },
        author = author,
        description = description,
        artworkUrl = artworkUrl,
        category = category,
        episodeCount = episodes.size,
        lastUpdatedAt = episodes.firstOrNull()?.publishedAt ?: Instant.EPOCH,
        isSubscribed = false,
        hasNewEpisodes = false,
    )
    return ParsedFeed(podcast, episodes)
}

/** 节目、单集 id：SHA-256 取前 32 个十六进制字符（128 位），足够避免碰撞，又不会太长。 */
internal object FeedIds {
    fun podcastId(feedUrl: String): String = sha256Hex(feedUrl)

    fun episodeId(podcastId: String, guidOrUrl: String): String = sha256Hex("$podcastId|$guidOrUrl")

    private fun sha256Hex(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(32)
}
```

---

## Step 5：样本 feed

**文件**：`app/src/test/resources/rss/` 下 5 个文件（测试资源，没有包名）。

| 样本 | 仿照 | 覆盖 |
|---|---|---|
| `chinese_indie.xml` | 国内独立托管平台 | 中文、CDATA、`content:encoded`、`H:MM:SS` 时长、`+0800`、嵌套 `itunes:category` |
| `hosted_english.xml` | 海外大平台 | 完整 `itunes:` 字段、秒数时长（含小数）、`GMT`、转义的 HTML、`image/url` 与 `itunes:image` 并存、`length="0"` |
| `podcasting20_chapters.xml` | Podcasting 2.0 | `podcast:chapters`、`podcast:transcript`（忽略）、写错的星期、`-0500`、ISO 8601 日期 |
| `edge_cases.xml` | — | 缺 guid、缺时长、没有 enclosure、guid 重复、`EST`、一位数小时、无法解析的日期 / 期数、作者只在 `itunes:owner` |
| `not_a_feed.html` | — | 用户粘贴了节目主页而不是 RSS 地址 |

内容全部虚构（文件开头的注释里也写明了）。

### 5.1 `chinese_indie.xml`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!-- 样本 1：中文独立播客。格式仿照国内独立托管平台：CDATA、content:encoded、HH:MM:SS 时长、+0800 时区。内容虚构。 -->
<rss version="2.0"
     xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd"
     xmlns:content="http://purl.org/rss/1.0/modules/content/"
     xmlns:atom="http://www.w3.org/2005/Atom">
  <channel>
    <title><![CDATA[城市漫游者]]></title>
    <link>https://citywalker.example.com</link>
    <atom:link href="https://citywalker.example.com/feed.xml" rel="self" type="application/rss+xml"/>
    <language>zh-cn</language>
    <description><![CDATA[<p>每两周一次，带你走进一座城市的<strong>街巷</strong>。</p>]]></description>
    <itunes:author>阿岚</itunes:author>
    <itunes:image href="https://citywalker.example.com/cover.jpg"/>
    <itunes:category text="Society &amp; Culture">
      <itunes:category text="Places &amp; Travel"/>
    </itunes:category>
    <itunes:category text="Arts"/>
    <item>
      <title><![CDATA[第 58 期：东京下町散步指南]]></title>
      <guid isPermaLink="false">citywalker-58</guid>
      <pubDate>Mon, 07 Dec 2026 20:00:00 +0800</pubDate>
      <enclosure url="https://cdn.example.com/citywalker/58.m4a" length="62914560" type="audio/x-m4a"/>
      <itunes:duration>1:02:03</itunes:duration>
      <itunes:episode>58</itunes:episode>
      <description><![CDATA[<p>从谷中走到根津，聊聊<b>下町</b>的日常。</p><p>本期时间轴见 Show Notes。</p>]]></description>
      <content:encoded><![CDATA[<p>00:00 开场</p><p>05:12 谷中银座</p><p>31:40 根津神社</p>]]></content:encoded>
    </item>
    <item>
      <title><![CDATA[第 57 期：在京都找一间咖啡馆]]></title>
      <guid isPermaLink="false">citywalker-57</guid>
      <pubDate>Mon, 23 Nov 2026 20:00:00 +0800</pubDate>
      <enclosure url="https://cdn.example.com/citywalker/57.m4a" length="48234496" type="audio/x-m4a"/>
      <itunes:duration>48:30</itunes:duration>
      <itunes:episode>57</itunes:episode>
      <description><![CDATA[京都的咖啡馆比想象中多。]]></description>
    </item>
    <item>
      <title><![CDATA[第 56 期：上海的弄堂]]></title>
      <guid isPermaLink="false">citywalker-56</guid>
      <pubDate>Mon, 09 Nov 2026 20:00:00 +0800</pubDate>
      <enclosure url="https://cdn.example.com/citywalker/56.m4a" length="40000000" type="audio/x-m4a"/>
      <itunes:duration>45:00</itunes:duration>
      <itunes:episode>56</itunes:episode>
      <description><![CDATA[石库门里的生活。]]></description>
    </item>
  </channel>
</rss>
```

### 5.2 `hosted_english.xml`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!-- 样本 2：大平台托管的英文 feed。格式仿照主流托管平台：完整 itunes 字段、秒数时长、GMT、转义的 HTML。内容虚构。 -->
<rss xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd" version="2.0">
  <channel>
    <title>Code &amp; Coffee</title>
    <description>&lt;p&gt;Weekly chats about &lt;b&gt;Android&lt;/b&gt; development.&lt;/p&gt;</description>
    <itunes:summary>Weekly chats about Android development, Kotlin and indie apps.</itunes:summary>
    <image>
      <url>https://img.example.com/code-coffee-small.png</url>
      <title>Code &amp; Coffee</title>
      <link>https://code-coffee.example.com</link>
    </image>
    <itunes:image href="https://img.example.com/code-coffee-3000.png"/>
    <itunes:owner>
      <itunes:name>Code Coffee Studio</itunes:name>
      <itunes:email>hello@code-coffee.example.com</itunes:email>
    </itunes:owner>
    <itunes:author>Alex &amp; Lin</itunes:author>
    <itunes:category text="Technology"/>
    <itunes:explicit>false</itunes:explicit>
    <item>
      <title>Compose recomposition: five traps</title>
      <description>&lt;p&gt;We talk about &lt;i&gt;stability&lt;/i&gt; &amp;amp; skipping.&lt;/p&gt;</description>
      <itunes:summary>Stability, skipping and remember.</itunes:summary>
      <guid isPermaLink="false">a1b2c3d4-0142</guid>
      <pubDate>Tue, 01 Dec 2026 08:00:00 GMT</pubDate>
      <enclosure url="https://media.example.com/code-coffee/142.mp3?source=feed" length="45000000" type="audio/mpeg"/>
      <itunes:duration>3125</itunes:duration>
      <itunes:episode>142</itunes:episode>
      <itunes:episodeType>full</itunes:episodeType>
    </item>
    <item>
      <title>Media3 in the background</title>
      <description>Foreground services, notifications and MediaSession.</description>
      <guid isPermaLink="false">a1b2c3d4-0141</guid>
      <pubDate>Tue, 24 Nov 2026 08:00:00 GMT</pubDate>
      <enclosure url="https://media.example.com/code-coffee/141.mp3" length="0" type="audio/mpeg"/>
      <itunes:duration>2999.7</itunes:duration>
      <itunes:episode>141</itunes:episode>
    </item>
  </channel>
</rss>
```

### 5.3 `podcasting20_chapters.xml`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!-- 样本 3：带 Podcasting 2.0 命名空间的 feed：podcast:chapters、ISO 8601 时间、写错的星期、-0500 时区。内容虚构。 -->
<rss version="2.0"
     xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd"
     xmlns:podcast="https://podcastindex.org/namespace/1.0">
  <channel>
    <title>Micro Cosmos</title>
    <description>Science in small pieces.</description>
    <itunes:author>Dr. Zhou</itunes:author>
    <itunes:category text="Science"/>
    <podcast:locked>no</podcast:locked>
    <item>
      <title>The delivery system inside a cell</title>
      <guid>https://microcosmos.example.com/ep/20</guid>
      <!-- 2026-12-02 实际是星期三，feed 写成了 Fri -->
      <pubDate>Fri, 02 Dec 2026 06:30:00 -0500</pubDate>
      <enclosure url="https://microcosmos.example.com/audio/20.mp3" length="36000000" type="audio/mpeg"/>
      <itunes:duration>00:38:10</itunes:duration>
      <podcast:chapters url="https://microcosmos.example.com/ep/20/chapters.json" type="application/json+chapters"/>
      <podcast:transcript url="https://microcosmos.example.com/ep/20/transcript.vtt" type="text/vtt"/>
    </item>
    <item>
      <title>Why leaves change colour</title>
      <guid>https://microcosmos.example.com/ep/19</guid>
      <pubDate>2026-11-18T09:00:00+08:00</pubDate>
      <enclosure url="https://microcosmos.example.com/audio/19.mp3" length="30000000" type="audio/mpeg"/>
      <itunes:duration>35:00</itunes:duration>
    </item>
  </channel>
</rss>
```

### 5.4 `edge_cases.xml`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!-- 样本 4：边界情况。缺 guid、缺时长、没有 enclosure、guid 重复、日期不标准 / 无法解析、作者只在 itunes:owner 里、没有封面。内容虚构。 -->
<rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
  <channel>
    <title>旧物志</title>
    <description>讲讲旧东西背后的故事 &amp; 人。</description>
    <itunes:owner>
      <itunes:name>木子</itunes:name>
    </itunes:owner>
    <item>
      <title>没有 guid 的一集</title>
      <pubDate>3 Dec 2026 9:05 EST</pubDate>
      <enclosure url="https://oldthings.example.com/a.mp3" type="audio/mpeg"/>
    </item>
    <item>
      <title>只有文字的公告（没有音频）</title>
      <guid>notice-1</guid>
      <pubDate>Wed, 02 Dec 2026 10:00:00 +0800</pubDate>
    </item>
    <item>
      <title>重复 guid · 第一条</title>
      <guid>dup</guid>
      <pubDate>Tue, 01 Dec 2026 10:00:00 +08:00</pubDate>
      <enclosure url="https://oldthings.example.com/b.mp3" type="audio/mpeg"/>
      <itunes:duration>not-a-duration</itunes:duration>
    </item>
    <item>
      <title>重复 guid · 第二条</title>
      <guid>dup</guid>
      <pubDate>Mon, 30 Nov 2026 10:00:00 +0800</pubDate>
      <enclosure url="https://oldthings.example.com/c.mp3" type="audio/mpeg"/>
    </item>
    <item>
      <title>日期写成了中文</title>
      <guid>bad-date</guid>
      <pubDate>2026年11月1日</pubDate>
      <enclosure url="https://oldthings.example.com/d.mp3" type="audio/mpeg"/>
      <itunes:episode>第一期</itunes:episode>
    </item>
  </channel>
</rss>
```

### 5.5 `not_a_feed.html`

```html
<!DOCTYPE html>
<html lang="zh-CN">
  <head><title>城市漫游者 - 播客主页</title></head>
  <body><p>这是节目主页，不是 RSS 地址。</p></body>
</html>
```

---

## Step 6：测试

### 6.1 `RssParserTest`（JVM，8 个）

**文件**：`app/src/test/java/com/echopod/data/podcast/remote/rss/RssParserTest.kt`（包 `com.echopod.data.podcast.remote.rss`）。

```kotlin
package com.echopod.data.podcast.remote.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.kxml2.io.KXmlParser
import java.time.Instant

class RssParserTest {

    // JVM 单测里没有 android.util.Xml，用 kxml2（Android 内置的也是 kxml）
    private val parser = RssParser { KXmlParser() }

    private fun parse(name: String): RssFeed =
        javaClass.getResourceAsStream("/rss/$name")!!.use(parser::parse)

    @Test
    fun chineseIndie_channel() {
        val feed = parse("chinese_indie.xml")

        assertEquals("城市漫游者", feed.title)
        assertEquals("阿岚", feed.author)
        assertEquals("每两周一次，带你走进一座城市的街巷。", feed.description)
        assertEquals("https://citywalker.example.com/cover.jpg", feed.artworkUrl)
        // 取第一个顶层分类，不取嵌套的子分类
        assertEquals("Society & Culture", feed.category)
    }

    @Test
    fun chineseIndie_items() {
        val items = parse("chinese_indie.xml").items

        assertEquals(3, items.size)
        val first = items.first()
        assertEquals("citywalker-58", first.guid)
        assertEquals("第 58 期：东京下町散步指南", first.title)
        assertEquals(Instant.parse("2026-12-07T12:00:00Z"), first.publishedAt)
        assertEquals((1 * 3600 + 2 * 60 + 3) * 1000L, first.durationMs)
        assertEquals(58, first.number)
        assertEquals(62_914_560L, first.enclosureLength)
        assertEquals("从谷中走到根津，聊聊下町的日常。\n本期时间轴见 Show Notes。", first.summary)
        assertEquals("<p>00:00 开场</p><p>05:12 谷中银座</p><p>31:40 根津神社</p>", first.showNotesHtml)
        // 没有 content:encoded 时 Show Notes 用 description 原文
        assertEquals("京都的咖啡馆比想象中多。", items[1].showNotesHtml)
    }

    @Test
    fun hostedEnglish_prefersItunesFields() {
        val feed = parse("hosted_english.xml")

        assertEquals("Code & Coffee", feed.title)
        assertEquals("Alex & Lin", feed.author)
        assertEquals("Weekly chats about Android development, Kotlin and indie apps.", feed.description)
        assertEquals("https://img.example.com/code-coffee-3000.png", feed.artworkUrl)

        val (first, second) = feed.items
        assertEquals("Stability, skipping and remember.", first.summary)
        assertEquals(3_125_000L, first.durationMs)
        assertEquals("https://media.example.com/code-coffee/142.mp3?source=feed", first.enclosureUrl)
        // 没有 itunes:summary 时用 description；length="0" 视为未知
        assertEquals("Foreground services, notifications and MediaSession.", second.summary)
        assertNull(second.enclosureLength)
        assertEquals(2_999_000L, second.durationMs)
    }

    @Test
    fun podcasting20_chaptersAndLenientDates() {
        val items = parse("podcasting20_chapters.xml").items

        assertEquals("https://microcosmos.example.com/ep/20/chapters.json", items[0].chaptersUrl)
        // 星期写错也照样解析
        assertEquals(Instant.parse("2026-12-02T11:30:00Z"), items[0].publishedAt)
        assertEquals(38 * 60 * 1000L + 10_000, items[0].durationMs)
        assertEquals(Instant.parse("2026-11-18T01:00:00Z"), items[1].publishedAt)
        assertNull(items[1].chaptersUrl)
    }

    @Test
    fun edgeCases_fallBackToDefaults() {
        val feed = parse("edge_cases.xml")

        assertEquals("木子", feed.author)
        assertEquals("讲讲旧东西背后的故事 & 人。", feed.description)
        assertNull(feed.artworkUrl)
        assertNull(feed.category)
        assertEquals(5, feed.items.size)

        val noGuid = feed.items[0]
        assertNull(noGuid.guid)
        assertEquals(Instant.parse("2026-12-03T14:05:00Z"), noGuid.publishedAt)
        assertEquals(0L, noGuid.durationMs)

        assertNull(feed.items[1].enclosureUrl)
        assertEquals(0L, feed.items[2].durationMs)
        assertEquals(Instant.parse("2026-12-01T02:00:00Z"), feed.items[2].publishedAt)
        assertNull(feed.items[4].publishedAt)
        assertNull(feed.items[4].number)
    }

    @Test(expected = RssParseException::class)
    fun htmlPage_throws() {
        parse("not_a_feed.html")
    }

    @Test(expected = RssParseException::class)
    fun rssWithoutChannel_throws() {
        parser.parse("<rss version=\"2.0\"><foo/></rss>".byteInputStream())
    }

    @Test(expected = RssParseException::class)
    fun brokenXml_throws() {
        parser.parse("<rss><channel><title>未闭合".byteInputStream())
    }
}
```

### 6.2 `RssDateParserTest`（JVM，4 个）

**文件**：`app/src/test/java/com/echopod/data/podcast/remote/rss/RssDateParserTest.kt`（包 `com.echopod.data.podcast.remote.rss`）。

```kotlin
package com.echopod.data.podcast.remote.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class RssDateParserTest {

    private fun assertParses(expected: String, vararg inputs: String) {
        inputs.forEach { input ->
            assertEquals("输入：$input", Instant.parse(expected), RssDateParser.parse(input))
        }
    }

    @Test
    fun rfc822_variants() {
        assertParses(
            "2026-12-07T12:00:00Z",
            "Mon, 07 Dec 2026 20:00:00 +0800",
            "07 Dec 2026 20:00:00 +0800", // 没有星期
            "Fri, 07 Dec 2026 20:00:00 +0800", // 星期写错
            "Mon, 7 Dec 2026 20:00:00 +0800", // 一位数日期
            "Mon, 07 DEC 2026 20:00:00 +0800", // 月份大写
            "Mon,  07 Dec 2026   20:00:00   +08:00", // 多余空格、带冒号的时区
            "Monday, 07 Dec 2026 20:00:00 +0800", // 星期全称
        )
        assertParses("2026-12-07T12:00:00Z", "Mon, 07 Dec 2026 12:00 GMT") // 没有秒
        assertParses("2026-12-07T09:05:00Z", "7 Dec 2026 9:05:00 +0000") // 一位数小时
    }

    @Test
    fun namedZones() {
        assertParses("2026-12-07T12:00:00Z", "Mon, 07 Dec 2026 12:00:00 GMT", "Mon, 07 Dec 2026 12:00:00 UT", "Mon, 07 Dec 2026 12:00:00 Z")
        assertParses("2026-12-07T17:00:00Z", "Mon, 07 Dec 2026 12:00:00 EST")
        assertParses("2026-12-07T20:00:00Z", "Mon, 07 Dec 2026 12:00:00 PST")
        assertParses("2026-12-07T18:00:00Z", "Mon, 07 Dec 2026 12:00:00 CST")
    }

    @Test
    fun iso8601() {
        assertParses("2026-11-18T01:00:00Z", "2026-11-18T09:00:00+08:00", "2026-11-18T01:00:00Z")
    }

    @Test
    fun unparseable_returnsNull() {
        listOf("", "   ", "2026年11月1日", "yesterday", "Mon, 32 Dec 2026 12:00:00 GMT", "Mon, 07 Dec 2026 12:00:00 XYZ")
            .forEach { assertNull("输入：$it", RssDateParser.parse(it)) }
    }
}
```

### 6.3 `ItunesDurationParserTest`（JVM，2 个）

**文件**：`app/src/test/java/com/echopod/data/podcast/remote/rss/ItunesDurationParserTest.kt`（包 `com.echopod.data.podcast.remote.rss`）。

```kotlin
package com.echopod.data.podcast.remote.rss

import org.junit.Assert.assertEquals
import org.junit.Test

class ItunesDurationParserTest {

    @Test
    fun supportedFormats() {
        val cases = mapOf(
            "3125" to 3_125_000L,
            "3125.6" to 3_125_000L,
            "59:12" to (59 * 60 + 12) * 1000L,
            "1:02:03" to (3600 + 2 * 60 + 3) * 1000L,
            "01:02:03" to (3600 + 2 * 60 + 3) * 1000L,
            " 45:00 " to 45 * 60 * 1000L,
            "0" to 0L,
        )
        cases.forEach { (input, expected) -> assertEquals("输入：$input", expected, ItunesDurationParser.parseMillis(input)) }
    }

    @Test
    fun invalid_returnsZero() {
        listOf("", "abc", "1:2:3:4", "-5", "12:ab", "1h20m")
            .forEach { assertEquals("输入：$it", 0L, ItunesDurationParser.parseMillis(it)) }
    }
}
```

### 6.4 `HtmlTextTest`（JVM，1 个）

**文件**：`app/src/test/java/com/echopod/data/podcast/remote/rss/HtmlTextTest.kt`（包 `com.echopod.data.podcast.remote.rss`）。

```kotlin
package com.echopod.data.podcast.remote.rss

import org.junit.Assert.assertEquals
import org.junit.Test

class HtmlTextTest {

    @Test
    fun stripsTags_decodesEntities_keepsParagraphs() {
        assertEquals(
            "第一段 & 加粗\n第二段 <原样>\n中文“引号”",
            htmlToPlainText("<p>第一段 &amp; <b>加粗</b></p><p>第二段&nbsp;&lt;原样&gt;</p><br/>中文&#8220;引号&#x201D;"),
        )
        assertEquals("&lt; 不被解两次", htmlToPlainText("&amp;lt; 不被解两次"))
        assertEquals("纯文本", htmlToPlainText("  纯文本  "))
    }
}
```

### 6.5 `RssFeedMapperTest`（JVM，3 个）

**文件**：`app/src/test/java/com/echopod/data/podcast/remote/RssFeedMapperTest.kt`（包 `com.echopod.data.podcast.remote`）。

```kotlin
package com.echopod.data.podcast.remote

import com.echopod.data.podcast.remote.rss.RssFeed
import com.echopod.data.podcast.remote.rss.RssParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.kxml2.io.KXmlParser
import java.time.Instant

class RssFeedMapperTest {

    private val parser = RssParser { KXmlParser() }

    private fun parse(name: String): RssFeed =
        javaClass.getResourceAsStream("/rss/$name")!!.use(parser::parse)

    @Test
    fun ids_areStable_andScopedByPodcast() {
        val feed = parse("chinese_indie.xml")

        val a = feed.toParsedFeed("https://citywalker.example.com/feed.xml")
        val again = feed.toParsedFeed("https://citywalker.example.com/feed.xml")
        val otherUrl = feed.toParsedFeed("https://mirror.example.com/feed.xml")

        assertEquals(a.podcast.id, again.podcast.id)
        assertEquals(a.episodes.map { it.id }, again.episodes.map { it.id })
        assertEquals(32, a.podcast.id.length)
        // 同样的 guid 在不同节目下是不同的单集 id
        assertNotEquals(a.episodes.first().id, otherUrl.episodes.first().id)
        assertEquals(a.podcast.id, a.episodes.first().podcastId)
    }

    @Test
    fun episodes_skipNoEnclosure_dedupe_sortNewestFirst() {
        val parsed = parse("edge_cases.xml").toParsedFeed("https://oldthings.example.com/feed.xml")

        // 5 个 item：1 个没有音频、1 个 guid 重复 → 3 集
        assertEquals(
            listOf("没有 guid 的一集", "重复 guid · 第一条", "日期写成了中文"),
            parsed.episodes.map { it.title },
        )
        // 日期无法解析 → EPOCH，排在最后
        assertEquals(Instant.EPOCH, parsed.episodes.last().publishedAt)
    }

    @Test
    fun podcast_summaryFields() {
        val parsed = parse("chinese_indie.xml").toParsedFeed("https://citywalker.example.com/feed.xml")

        with(parsed.podcast) {
            assertEquals("城市漫游者", title)
            assertEquals(3, episodeCount)
            assertEquals(Instant.parse("2026-12-07T12:00:00Z"), lastUpdatedAt)
            assertEquals("https://citywalker.example.com/feed.xml", feedUrl)
            assertFalse(isSubscribed)
        }
    }
}
```

### 6.6 `RssParserAndroidTest`（设备，2 个）

**文件**：`app/src/androidTest/java/com/echopod/data/podcast/remote/rss/RssParserAndroidTest.kt`（包 `com.echopod.data.podcast.remote.rss`）。

`test/resources` 在设备上读不到，所以样本直接写在字符串里。

```kotlin
package com.echopod.data.podcast.remote.rss

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * App 里 [RssParser] 用 `android.util.Xml` 创建解析器，JVM 单测用的是 kxml2。
 * 这里在设备上确认 Android 自带的解析器同样处理命名空间、CDATA 和截断。
 */
@RunWith(AndroidJUnit4::class)
class RssParserAndroidTest {

    private val parser = RssParser()

    @Test
    fun platformParser_handlesNamespacesAndCdata() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd"
                 xmlns:podcast="https://podcastindex.org/namespace/1.0">
              <channel>
                <title><![CDATA[城市漫游者]]></title>
                <itunes:author>阿岚</itunes:author>
                <itunes:image href="https://example.com/cover.jpg"/>
                <item>
                  <title>第 58 期</title>
                  <guid>58</guid>
                  <enclosure url="https://example.com/58.m4a" length="100" type="audio/x-m4a"/>
                  <itunes:duration>1:02:03</itunes:duration>
                  <podcast:chapters url="https://example.com/58.json" type="application/json+chapters"/>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val feed = parser.parse(xml.byteInputStream())

        assertEquals("城市漫游者", feed.title)
        assertEquals("阿岚", feed.author)
        assertEquals("https://example.com/cover.jpg", feed.artworkUrl)
        val item = feed.items.single()
        assertEquals(3_723_000L, item.durationMs)
        assertEquals("https://example.com/58.json", item.chaptersUrl)
    }

    @Test(expected = RssParseException::class)
    fun platformParser_truncatedXml_throws() {
        parser.parse("<rss><channel><title>未闭合".byteInputStream())
    }
}
```

---

## Step 7：验证

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=com.echopod.data
```

预期：

- 单测 **69** 个通过（51 + `RssParserTest` 8 + `RssDateParserTest` 4 + `ItunesDurationParserTest` 2 + `HtmlTextTest` 1 + `RssFeedMapperTest` 3）；
- `com.echopod.data` 包设备测试 **10** 个通过（周一 8 + 本文 2）；完整 `connectedDebugAndroidTest` 应为 **56** 个（试写环境少第 2 周那 1 个，是 55）。

试写时 `brokenXml_throws` 第一次失败：kxml 对截断的 XML 直接返回 `END_DOCUMENT`，没有异常。改成在 `forEachChild` / `readText` / `skip` 里读到 `END_DOCUMENT` 就抛 `RssParseException`（本文代码已是改好的版本）。

---

## 提交顺序一览

| # | 提交 | 包含的文件 | 可验证点 |
|---|---|---|---|
| 1 | `feat(data): rss parser with sample feeds` | `libs.versions.toml`、`app/build.gradle.kts`、`rss/` 下 5 个源文件、`RssFeedMapper.kt`、5 个样本、6 个测试 | 单测 69 通过；设备测试 10 通过 |

一天只有一个逻辑单元，一个提交即可；想拆的话按"解析器 + 样本 + 解析器测试"、"映射 + 映射测试"拆成两个。

---

## 风险与应对

| 风险 | 应对 |
|---|---|
| 真实 feed 遇到样本没覆盖的写法（新的日期格式、非 UTF-8 编码） | 字段级容错保证不会整体失败，最坏是某个字段取默认值；遇到一次就把该写法加进对应的表格式测试 |
| 非 UTF-8 编码（如 GBK）的老 feed | kxml 按 XML 声明的 `encoding` 解码，GBK 在 Android 上可用；样本暂未覆盖，遇到时加一份 |
| 超大 feed（上千集）占内存 | 解析是流式的；`RssItem` 只保留需要的字段。周三下载时边读边解析，不把整个 XML 读进内存 |
| 手写样本和真实 feed 有偏差 | 周五 M2 验收用真实 RSS 走一遍；试写时用一个真实的公开 feed 验证过，355 集全部解析成功 |

---

## 下一步（本文档之外）

[week-03-data-wednesday.md](week-03-data-wednesday.md)：OkHttp 下载 feed、`PodcastRepositoryImpl`（离线优先）、DataStore 设置；首页从 Fake 换成真实仓库；Debug 种子数据。
