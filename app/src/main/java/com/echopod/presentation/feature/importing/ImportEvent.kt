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