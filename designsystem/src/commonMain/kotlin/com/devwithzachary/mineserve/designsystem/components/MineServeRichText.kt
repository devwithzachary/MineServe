package com.devwithzachary.mineserve.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MineServeRichText(
    rawText: String,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
    maxBlocks: Int = 50,
    imageSlot: (@Composable (imageUrl: String, alt: String, linkUrl: String?) -> Unit)? = null
) {
    val blocks = remember(rawText, maxBlocks) { parseRichText(rawText, maxBlocks) }
    val colorScheme = MaterialTheme.colorScheme
    val monoFont = LocalMineServeMonoFontFamily.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is RichTextBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.titleMedium
                        2 -> MaterialTheme.typography.titleSmall
                        else -> MaterialTheme.typography.labelLarge
                    }
                    Text(
                        text = buildRichAnnotatedString(block.spans, monoFont, onOpenUrl),
                        style = style,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface
                    )
                }
                is RichTextBlock.Paragraph -> {
                    Text(
                        text = buildRichAnnotatedString(block.spans, monoFont, onOpenUrl),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
                is RichTextBlock.BulletItem -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "-",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.primary
                        )
                        Text(
                            text = buildRichAnnotatedString(block.spans, monoFont, onOpenUrl),
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is RichTextBlock.Quote -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(20.dp)
                                .background(colorScheme.primary.copy(alpha = 0.7f))
                        )
                        Text(
                            text = buildRichAnnotatedString(block.spans, monoFont, onOpenUrl),
                            style = MaterialTheme.typography.bodySmall,
                            fontStyle = FontStyle.Italic,
                            color = colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is RichTextBlock.CodeBlock -> {
                    Surface(
                        shape = ShapeDefaults.Small,
                        color = colorScheme.surfaceContainerLowest,
                        border = null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = block.code,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
                            color = colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                is RichTextBlock.ImageBanner -> {
                    if (imageSlot != null) {
                        imageSlot(block.imageUrl, block.alt, block.linkUrl)
                    } else if (block.alt.isNotBlank()) {
                        Text(
                            text = block.alt,
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                }
                is RichTextBlock.LinkBadges -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        block.badges.forEach { badge ->
                            AssistChip(
                                onClick = { onOpenUrl(badge.url) },
                                label = { Text(badge.label, style = MaterialTheme.typography.labelSmall) },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = colorScheme.secondaryContainer,
                                    labelColor = colorScheme.onSecondaryContainer
                                ),
                                border = null,
                                modifier = Modifier.height(28.dp)
                            )
                        }
                    }
                }
                RichTextBlock.Divider -> {
                    HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
            }
        }
    }
}

@Composable
private fun buildRichAnnotatedString(
    spans: List<RichTextSpan>,
    monoFont: FontFamily,
    onOpenUrl: (String) -> Unit
): AnnotatedString {
    val colorScheme = MaterialTheme.colorScheme
    return buildAnnotatedString {
        spans.forEach { span ->
            val link = span.linkUrl
            if (link != null) {
                pushLink(
                    LinkAnnotation.Clickable(
                        tag = link,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = colorScheme.primary,
                                textDecoration = TextDecoration.Underline,
                                fontWeight = if (span.bold) FontWeight.Bold else FontWeight.Medium
                            )
                        ),
                        linkInteractionListener = { onOpenUrl(link) }
                    )
                )
                append(span.text)
                pop()
            } else {
                val style = when {
                    span.code -> SpanStyle(
                        fontFamily = monoFont,
                        background = colorScheme.surfaceContainerHighest,
                        color = colorScheme.onSurface
                    )
                    span.bold -> SpanStyle(fontWeight = FontWeight.Bold, color = colorScheme.onSurface)
                    span.italic -> SpanStyle(fontStyle = FontStyle.Italic)
                    else -> null
                }
                if (style != null) {
                    pushStyle(style)
                    append(span.text)
                    pop()
                } else {
                    append(span.text)
                }
            }
        }
    }
}
