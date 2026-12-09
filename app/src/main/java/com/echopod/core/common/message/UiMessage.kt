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
    val formatArgs: List<Any> = emptyList()
)