package com.echopod.presentation.feature.importing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echopod.R
import com.echopod.core.common.message.UiMessage
import com.echopod.core.common.time.RelativeTime
import com.echopod.core.designsystem.component.ButtonVariant
import com.echopod.core.designsystem.component.EchoPodButton
import com.echopod.core.designsystem.component.InlineBanner
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.domain.podcast.model.UpdateFrequency

/**
 * 导入页（无状态）。按 [layout] 画成 Compact 全屏页或 Medium / Expanded 居中对话框的内容。
 *
 * 本周只有"RSS 地址"分段可用；设计稿里的"批量导入"提示条属于第 7 周，不画。
 *
 * @param onPasteClick 读剪贴板由 Route 做（需要 Clipboard），这里只通知点击。
 */
@Composable
fun ImportScreen(
    state: ImportUiState,
    layout: ImportLayout,
    onEvent: (ImportEvent) -> Unit,
    onPasteClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (layout) {
        ImportLayout.FullScreen -> ImportFullScreen(state, onEvent, onPasteClick, onDismiss, modifier)
        ImportLayout.Dialog, ImportLayout.WideDialog ->
            ImportDialogContent(state, wide = layout == ImportLayout.WideDialog, onEvent, onPasteClick, onDismiss, modifier)
    }
}

/** Compact：全屏页面，内容可滚动，订阅按钮贴底（随键盘上移）。 */
@Composable
private fun ImportFullScreen(
    state: ImportUiState,
    onEvent: (ImportEvent) -> Unit,
    onPasteClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    Column(
        modifier
            .fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 关闭按钮在标题左侧；48dp 按钮左移 12dp，让图标和下方内容左对齐（设计稿 margin: 0 -12px）
            Row(Modifier.offset(x = (-12).dp), verticalAlignment = Alignment.CenterVertically) {
                CloseButton(onDismiss)
                Text(
                    text = stringResource(R.string.action_import_podcast),
                    style = MaterialTheme.typography.headlineSmall.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                )
            }
            ImportSegmentedControl(state.segment, onSelect = { onEvent(ImportEvent.SegmentSelected(it)) })
            ImportUrlField(
                value = state.input,
                onValueChange = { onEvent(ImportEvent.InputChanged(it)) },
                onGo = { onEvent(ImportEvent.PreviewRequested) },
                onPasteClick = onPasteClick,
                fieldHeight = 56.dp,
            )
            when (val phase = state.phase) {
                ImportPhase.Loading -> ImportLoadingRow(Modifier.padding(horizontal = 4.dp))
                is ImportPhase.Error -> ErrorBanner(phase.message)
                is ImportPhase.Preview -> {
                    ImportChecks(phase.card.episodeCount, gap = 8.dp, modifier = Modifier.padding(horizontal = 4.dp))
                    ImportPreviewCardView(phase.card, PreviewCardSize.Large, Modifier.fillMaxWidth())
                }
                ImportPhase.Idle, ImportPhase.Subscribed -> Unit
            }
        }
        PrimaryActionButton(
            state = state,
            onEvent = onEvent,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp)
                .height(52.dp),
        )
    }
}

/**
 * Medium / Expanded：居中对话框（圆角 28、内边距 24、元素间距 16）。
 *
 * - Medium（宽 560）：输入框整行；下面左侧检查项（170dp），右侧预览卡片。
 * - Expanded（宽 640）：左侧输入框 + 检查项，右侧预览卡片（250dp）。
 */
@Composable
private fun ImportDialogContent(
    state: ImportUiState,
    wide: Boolean,
    onEvent: (ImportEvent) -> Unit,
    onPasteClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    val preview = state.phase as? ImportPhase.Preview
    Column(
        modifier
            .widthIn(max = if (wide) 640.dp else 560.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.action_import_podcast),
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            // 设计稿 margin-right: -8px：图标和内容右边缘对齐
            CloseButton(onDismiss, Modifier.offset(x = 8.dp))
        }
        ImportSegmentedControl(state.segment, onSelect = { onEvent(ImportEvent.SegmentSelected(it)) })

        val field = @Composable { m: Modifier ->
            ImportUrlField(
                value = state.input,
                onValueChange = { onEvent(ImportEvent.InputChanged(it)) },
                onGo = { onEvent(ImportEvent.PreviewRequested) },
                onPasteClick = onPasteClick,
                fieldHeight = 52.dp,
                modifier = m,
            )
        }
        if (wide) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    field(Modifier)
                    if (preview != null) ImportChecks(preview.card.episodeCount, gap = 12.dp)
                    if (state.phase == ImportPhase.Loading) ImportLoadingRow()
                }
                if (preview != null) {
                    ImportPreviewCardView(preview.card, PreviewCardSize.Small, Modifier.width(250.dp))
                }
            }
        } else {
            field(Modifier)
            if (preview != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    ImportChecks(preview.card.episodeCount, gap = 12.dp, modifier = Modifier.width(170.dp).padding(top = 4.dp))
                    ImportPreviewCardView(preview.card, PreviewCardSize.Small, Modifier.weight(1f))
                }
            }
            if (state.phase == ImportPhase.Loading) ImportLoadingRow()
        }
        (state.phase as? ImportPhase.Error)?.let { ErrorBanner(it.message) }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            EchoPodButton(
                text = stringResource(R.string.action_cancel),
                onClick = onDismiss,
                variant = ButtonVariant.Text,
            )
            PrimaryActionButton(state, onEvent)
        }
    }
}

/**
 * 主按钮随阶段变化：预览 → 正在获取… → 订阅「名称」/ 已在订阅中 → 正在订阅…；出错时为"重试"。
 */
@Composable
private fun PrimaryActionButton(state: ImportUiState, onEvent: (ImportEvent) -> Unit, modifier: Modifier = Modifier) {
    val (text, event) = when (val phase = state.phase) {
        ImportPhase.Idle -> stringResource(R.string.import_action_preview) to
                ImportEvent.PreviewRequested.takeIf { state.canPreview }
        ImportPhase.Loading -> stringResource(R.string.import_action_loading) to null
        is ImportPhase.Preview -> when {
            phase.card.isAlreadySubscribed -> stringResource(R.string.import_card_badge_subscribed) to null
            phase.isSubscribing -> stringResource(R.string.import_action_subscribing) to null
            else -> stringResource(R.string.import_action_subscribe, phase.card.title) to ImportEvent.Subscribe
        }
        is ImportPhase.Error -> stringResource(R.string.import_action_retry) to ImportEvent.Retry
        ImportPhase.Subscribed -> stringResource(R.string.action_subscribed) to null
    }
    EchoPodButton(
        text = text,
        onClick = { event?.let(onEvent) },
        enabled = event != null,
        modifier = modifier,
    )
}

@Composable
private fun ErrorBanner(message: UiMessage) {
    InlineBanner(
        title = stringResource(R.string.import_error_title),
        message = stringResource(message.textRes, *message.formatArgs.toTypedArray()),
    )
}

@Composable
private fun CloseButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(
            painter = painterResource(R.drawable.ic_close),
            contentDescription = stringResource(R.string.action_close),
            tint = EchoPodTheme.colors.textPrimary,
        )
    }
}

// ---- 预览 ----

internal val SamplePreviewCard = ImportPreviewCard(
    title = "城市漫游者",
    author = "阿岚",
    category = "文化",
    artworkUrl = null,
    episodeCount = 58,
    lastUpdated = RelativeTime.Yesterday,
    updateFrequency = UpdateFrequency.Biweekly,
    isAlreadySubscribed = false,
)

private val SampleState = ImportUiState(
    input = "https://citywalker.example.com/feed.xml",
    phase = ImportPhase.Preview(SamplePreviewCard),
)

@Preview(name = "Import · Compact", widthDp = 390, heightDp = 844)
@Composable
private fun ImportCompactPreview() {
    EchoPodTheme(darkTheme = false) { ImportScreen(SampleState, ImportLayout.FullScreen, {}, {}, {}) }
}

@Preview(name = "Import · Compact · Dark", widthDp = 390, heightDp = 844)
@Composable
private fun ImportCompactDarkPreview() {
    EchoPodTheme(darkTheme = true) { ImportScreen(SampleState, ImportLayout.FullScreen, {}, {}, {}) }
}

@Preview(name = "Import · Medium dialog", widthDp = 704, heightDp = 840)
@Composable
private fun ImportDialogPreview() {
    EchoPodTheme(darkTheme = false) { ImportScreen(SampleState, ImportLayout.Dialog, {}, {}, {}, Modifier.padding(72.dp)) }
}

@Preview(name = "Import · Expanded dialog · Error", widthDp = 840, heightDp = 704)
@Composable
private fun ImportWideDialogErrorPreview() {
    val state = SampleState.copy(phase = ImportPhase.Error(UiMessage(R.string.import_error_not_a_feed)))
    EchoPodTheme(darkTheme = false) { ImportScreen(state, ImportLayout.WideDialog, {}, {}, {}, Modifier.padding(68.dp)) }
}