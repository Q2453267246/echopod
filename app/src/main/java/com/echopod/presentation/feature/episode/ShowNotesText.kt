package com.echopod.presentation.feature.episode

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.presentation.feature.common.rememberTimeLinkedText

/** "本期提到"最多列几个链接。 */
private const val MaxMentionedLinks = 10

/**
 * Show Notes 正文，时间轴可以点；下面是"本期提到"卡片（没有链接时不显示）。
 *
 * @param durationMs 单集时长，超过它的时间不可点。
 * @param onTimeClick 点正文里的时间，参数是位置（毫秒）。
 */
@Composable
internal fun ShowNotes(
    html: String,
    durationMs: Long,
    onTimeClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EchoPodTheme.colors
    val uriHandler = LocalUriHandler.current
    val linkStyles = remember(colors.brand) {
        TextLinkStyles(SpanStyle(color = colors.brand, textDecoration = TextDecoration.Underline))
    }
    val listener = remember(uriHandler) { openLinkListener(uriHandler) }
    val text = remember(html, linkStyles, listener) {
        AnnotatedString.fromHtml(
            htmlString = prepareShowNotesHtml(html),
            linkStyles = linkStyles,
            linkInteractionListener = listener,
        ).withoutTrailingBreaks()
    }
    val mentioned = remember(text) { text.mentionedLinks() }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = rememberTimeLinkedText(text, durationMs, onTimeClick),
            style = EchoPodTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
            color = colors.textPrimary,
        )
        if (mentioned.isNotEmpty()) MentionedLinks(mentioned, linkStyles, listener)
    }
}

@Composable
private fun MentionedLinks(
    links: List<MentionedLink>,
    linkStyles: TextLinkStyles,
    listener: LinkInteractionListener,
) {
    val colors = EchoPodTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.card)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.episode_mentioned),
            style = EchoPodTheme.typography.titleSmall.copy(fontSize = 12.sp),
            color = colors.textSecondary,
        )
        Text(
            text = buildAnnotatedString {
                links.forEachIndexed { index, link ->
                    if (index > 0) append(" · ")
                    withLink(LinkAnnotation.Url(link.url, linkStyles, listener)) { append(link.label) }
                }
            },
            style = EchoPodTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
            color = colors.textSecondary,
        )
    }
}

/** `fromHtml` 在最后一段后面也留换行，会在卡片上方多出一行空白。 */
private fun AnnotatedString.withoutTrailingBreaks(): AnnotatedString = subSequence(0, text.trimEnd().length)

private data class MentionedLink(val label: String, val url: String)

/** 正文里能打开的链接，按地址去重。图片链接去掉图片后没有文字，跳过。 */
private fun AnnotatedString.mentionedLinks(): List<MentionedLink> =
    getLinkAnnotations(0, length)
        .mapNotNull { range ->
            val url = (range.item as? LinkAnnotation.Url)?.url?.takeIf(::isOpenableLink) ?: return@mapNotNull null
            val label = text.substring(range.start, range.end).trim()
            if (label.isEmpty()) null else MentionedLink(label, url)
        }
        .distinctBy { it.url }
        .take(MaxMentionedLinks)

private fun openLinkListener(uriHandler: UriHandler) = LinkInteractionListener { link ->
    val url = (link as? LinkAnnotation.Url)?.url
    // 手机上没有能打开它的 App 时 openUri 会抛异常
    if (url != null && isOpenableLink(url)) runCatching { uriHandler.openUri(url) }
}
