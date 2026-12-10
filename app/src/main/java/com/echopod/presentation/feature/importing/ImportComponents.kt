package com.echopod.presentation.feature.importing

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echopod.R
import com.echopod.core.designsystem.component.PodcastCover
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.core.designsystem.theme.tabularNumbers
import com.echopod.domain.podcast.model.UpdateFrequency
import com.echopod.presentation.feature.common.relativeTimeText

/**
 * 三段分段控件（小宇宙链接 / RSS 地址 / OPML 文件）。
 *
 * 设计稿每段视觉高 40（Compact）/ 38（对话框），外框内边距 4。这里每段的**点击区**是整行 48dp 高，
 * 选中的白色胶囊在里面缩进 4dp 绘制，视觉一样，触控区满足 48dp。
 * 不可用的分段（第 7 周才做）显示为灰色，读屏念"即将支持"。
 */
@Composable
internal fun ImportSegmentedControl(
    selected: ImportSegment,
    onSelect: (ImportSegment) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    val comingSoon = stringResource(R.string.import_segment_coming_soon)
    Row(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(colors.container)
            .padding(horizontal = 2.dp)
            .selectableGroup(),
    ) {
        ImportSegment.entries.forEach { segment ->
            val isSelected = segment == selected
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .selectable(
                        selected = isSelected,
                        enabled = segment.isAvailable,
                        role = Role.Tab,
                        onClick = { onSelect(segment) },
                    )
                    .then(if (segment.isAvailable) Modifier else Modifier.semantics { stateDescription = comingSoon })
                    .padding(horizontal = 2.dp, vertical = 4.dp)
                    .then(
                        if (isSelected) {
                            Modifier
                                .shadow(1.dp, RoundedCornerShape(20.dp), ambientColor = colors.shadow, spotColor = colors.shadow)
                                .background(colors.card, RoundedCornerShape(20.dp))
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(segment.labelRes),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = when {
                        isSelected -> colors.textPrimary
                        segment.isAvailable -> colors.textSecondary
                        else -> colors.textSecondary.copy(alpha = DisabledAlpha)
                    },
                )
            }
        }
    }
}

private val ImportSegment.labelRes: Int
    get() = when (this) {
        ImportSegment.XiaoyuzhouLink -> R.string.import_segment_xiaoyuzhou
        ImportSegment.RssUrl -> R.string.import_segment_rss
        ImportSegment.OpmlFile -> R.string.import_segment_opml
    }

/**
 * 地址输入框：标签 + 白底描边输入框（链接图标、输入、"粘贴"按钮）。
 *
 * 键盘的"前往"键触发预览。"粘贴"按钮视觉高 40，`minimumInteractiveComponentSize` 把触控区补到 48。
 */
@Composable
internal fun ImportUrlField(
    value: String,
    onValueChange: (String) -> Unit,
    onGo: () -> Unit,
    onPasteClick: () -> Unit,
    fieldHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    val label = stringResource(R.string.import_rss_label)
    val textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, color = colors.textPrimary)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textBody,
        )
        Row(
            Modifier
                .fillMaxWidth()
                .height(fieldHeight)
                .clip(RoundedCornerShape(16.dp))
                .background(colors.card)
                .border(1.5.dp, colors.outline, RoundedCornerShape(16.dp))
                .padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_link),
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp),
            )
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = label },
                singleLine = true,
                textStyle = textStyle,
                cursorBrush = SolidColor(colors.brand),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onGo() }),
                decorationBox = { inner ->
                    if (value.isEmpty()) {
                        Text(
                            text = stringResource(R.string.import_rss_placeholder),
                            style = textStyle,
                            color = colors.textSecondary,
                            maxLines = 1,
                        )
                    }
                    inner()
                },
            )
            Box(
                Modifier
                    .minimumInteractiveComponentSize()
                    .height(fieldHeight - 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.container)
                    .selectable(selected = false, role = Role.Button, onClick = onPasteClick)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.import_paste),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                )
            }
        }
    }
}

/** 加载中：小号转圈 + "正在获取订阅源…"。 */
@Composable
internal fun ImportLoadingRow(modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            color = colors.brand,
            trackColor = colors.container,
            strokeWidth = 2.dp,
        )
        Text(stringResource(R.string.import_loading), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
    }
}

/** 预览成功后的三条检查项（设计稿：雾青圆点 + 白色勾）。 */
@Composable
internal fun ImportChecks(episodeCount: Int, gap: Dp, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        CheckRow(stringResource(R.string.import_check_url))
        CheckRow(stringResource(R.string.import_check_fetched))
        CheckRow(stringResource(R.string.import_check_episodes, episodeCount))
    }
}

@Composable
private fun CheckRow(text: String) {
    val colors = EchoPodTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier
                .size(20.dp)
                .background(colors.brand, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = colors.onBrand,
                modifier = Modifier.size(14.dp),
            )
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
    }
}

/** 预览卡片两种尺寸：Compact 页面用大号，对话框用小号（数值来自 Import.dc.html / FoldImport.dc.html）。 */
internal enum class PreviewCardSize(
    val cover: Dp,
    val padding: Dp,
    val gap: Dp,
    val titleSize: Int,
    val subtitleSize: Int,
    val statValueSize: Int,
    val statLabelSize: Int,
    val badgeHeight: Dp,
) {
    Large(cover = 72.dp, padding = 16.dp, gap = 14.dp, titleSize = 17, subtitleSize = 13, statValueSize = 17, statLabelSize = 12, badgeHeight = 24.dp),
    Small(cover = 64.dp, padding = 14.dp, gap = 12.dp, titleSize = 16, subtitleSize = 12, statValueSize = 15, statLabelSize = 11, badgeHeight = 22.dp),
}

/** 预览卡片：封面、名称、"主播 · 分类"、状态标签、三格统计（可导入 / 最近更新 / 更新频率）。 */
@Composable
internal fun ImportPreviewCardView(card: ImportPreviewCard, size: PreviewCardSize, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(colors.card)
            .padding(size.padding),
        verticalArrangement = Arrangement.spacedBy(size.gap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(size.gap)) {
            PodcastCover(title = card.title, artworkUrl = card.artworkUrl, modifier = Modifier.size(size.cover))
            Column(Modifier.weight(1f)) {
                Text(
                    text = card.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = size.titleSize.sp, fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = when {
                    card.author.isEmpty() -> card.category.orEmpty()
                    card.category == null -> stringResource(R.string.import_card_author, card.author)
                    else -> stringResource(R.string.import_card_author_category, card.author, card.category)
                }
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = size.subtitleSize.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                PreviewBadge(card.isAlreadySubscribed, size.badgeHeight, Modifier.padding(top = 6.dp))
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.background)
                .padding(vertical = if (size == PreviewCardSize.Large) 10.dp else 8.dp),
        ) {
            val episodesLabel = if (size == PreviewCardSize.Large) R.string.import_stat_episodes else R.string.import_stat_episodes_short
            Stat(card.episodeCount.toString(), stringResource(episodesLabel), size, Modifier.weight(1f))
            Stat(relativeTimeText(card.lastUpdated), stringResource(R.string.import_stat_updated), size, Modifier.weight(1f))
            Stat(stringResource(card.updateFrequency.labelRes), stringResource(R.string.import_stat_frequency), size, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PreviewBadge(isAlreadySubscribed: Boolean, height: Dp, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    val (background, content) = if (isAlreadySubscribed) {
        colors.container to colors.textBody
    } else {
        colors.brandContainer to colors.onBrandContainer
    }
    Box(
        modifier
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(background)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(if (isAlreadySubscribed) R.string.import_card_badge_subscribed else R.string.import_card_badge_valid),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            color = content,
        )
    }
}

@Composable
private fun Stat(value: String, label: String, size: PreviewCardSize, modifier: Modifier = Modifier) {
    val colors = EchoPodTheme.colors
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = size.statValueSize.sp, fontWeight = FontWeight.Bold).tabularNumbers(),
            color = colors.textPrimary,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = size.statLabelSize.sp),
            color = colors.textSecondary,
            maxLines = 1,
        )
    }
}

private val UpdateFrequency.labelRes: Int
    get() = when (this) {
        UpdateFrequency.Daily -> R.string.import_frequency_daily
        UpdateFrequency.Weekly -> R.string.import_frequency_weekly
        UpdateFrequency.Biweekly -> R.string.import_frequency_biweekly
        UpdateFrequency.Monthly -> R.string.import_frequency_monthly
        UpdateFrequency.Irregular -> R.string.import_frequency_irregular
    }

private const val DisabledAlpha = 0.5f