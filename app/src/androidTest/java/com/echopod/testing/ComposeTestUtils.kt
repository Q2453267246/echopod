package com.echopod.testing


import androidx.annotation.StringRes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.hasText
import androidx.test.platform.app.InstrumentationRegistry
import com.echopod.domain.playback.model.NowPlaying

/**
 * 读取 App 的字符串资源。测试里不硬编码中文：文案改动时测试不用跟着改。
 */
fun str(@StringRes id: Int, vararg formatArgs: Any): String =
    InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *formatArgs)

/**
 * 定位导航项（底部导航栏 / Rail 中的 Tab）。
 *
 * 不能直接 onNodeWithText("订阅")：页面大标题也是"订阅"，会匹配到两个节点。
 * M3 的 NavigationBarItem / NavigationRailItem 都带 Role.Tab，并合并了子节点文字，用它区分。
 */
fun SemanticsNodeInteractionsProvider.onNavItem(label: String): SemanticsNodeInteraction =
    onNode(hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))

/** 与设计稿一致的示例播放数据，组件测试与外壳测试共用。 */
val SampleNowPlaying = NowPlaying(
    episodeId = "sample-night-87",
    podcastId = "sample-night",
    episodeTitle = "在深夜写代码的人，都在想些什么",
    podcastTitle = "夜航电台",
    artworkUrl = null,
    positionMs = 23 * 60_000L,
    durationMs = 46 * 60_000L,
    speed = 1.2f,
    isPlaying = true,
)