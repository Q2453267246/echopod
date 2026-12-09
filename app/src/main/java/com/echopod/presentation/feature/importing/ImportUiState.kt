package com.echopod.presentation.feature.importing

import com.echopod.core.common.message.UiMessage
import com.echopod.core.common.time.RelativeTime
import com.echopod.domain.podcast.model.UpdateFrequency

data class ImportUiState(
    val segment: ImportSegment = ImportSegment.RssUrl,
    val input:String = "",
    val phase:ImportPhase = ImportPhase.Idle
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