package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.ArabicNassTextStyle

@Composable
fun MarkdownArabicText(
    markdown: String,
    modifier: Modifier = Modifier
) {
    val blocks = remember(markdown) { parseBlocks(markdown) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is ContentBlock.Heading -> {
                    Text(
                        text = block.formatted,
                        style = when (block.level) {
                            1, 2 -> MaterialTheme.typography.titleLarge
                            else -> MaterialTheme.typography.titleMedium
                        }.copy(color = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }

                is ContentBlock.ArabicBlock -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                text = block.text,
                                style = ArabicNassTextStyle.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                textAlign = TextAlign.Right,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            )
                        }
                    }
                }

                is ContentBlock.BulletItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = block.marker,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        )
                        Text(
                            text = block.formatted,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is ContentBlock.Paragraph -> {
                    Text(
                        text = block.formatted,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

private sealed interface ContentBlock {
    data class Heading(val level: Int, val text: String, val formatted: AnnotatedString) : ContentBlock
    data class ArabicBlock(val text: String) : ContentBlock
    data class BulletItem(val marker: String, val text: String, val formatted: AnnotatedString) : ContentBlock
    data class Paragraph(val text: String, val formatted: AnnotatedString) : ContentBlock
}

private fun parseBlocks(raw: String): List<ContentBlock> {
    val lines = raw.lines()
    val blocks = mutableListOf<ContentBlock>()
    val paragraphBuffer = StringBuilder()

    fun flushParagraph() {
        val text = paragraphBuffer.toString().trim()
        if (text.isNotEmpty()) {
            if (isPredominantlyArabic(text)) {
                blocks.add(ContentBlock.ArabicBlock(text))
            } else {
                blocks.add(ContentBlock.Paragraph(text, parseInlineFormatting(text)))
            }
        }
        paragraphBuffer.clear()
    }

    for (rawLine in lines) {
        val line = rawLine.trim()
        if (line.isEmpty() || line == "---" || line == "***") {
            flushParagraph()
            continue
        }

        when {
            line.startsWith("### ") -> {
                flushParagraph()
                val body = line.removePrefix("### ").trim()
                blocks.add(ContentBlock.Heading(3, body, parseInlineFormatting(body)))
            }
            line.startsWith("## ") -> {
                flushParagraph()
                val body = line.removePrefix("## ").trim()
                blocks.add(ContentBlock.Heading(2, body, parseInlineFormatting(body)))
            }
            line.startsWith("# ") -> {
                flushParagraph()
                val body = line.removePrefix("# ").trim()
                blocks.add(ContentBlock.Heading(1, body, parseInlineFormatting(body)))
            }
            line.startsWith("- ") || line.startsWith("* ") -> {
                flushParagraph()
                val body = line.drop(2).trim()
                blocks.add(ContentBlock.BulletItem("•", body, parseInlineFormatting(body)))
            }
            isNumberedListItem(line) -> {
                flushParagraph()
                val idx = line.indexOf('.')
                val marker = line.substring(0, idx + 1)
                val body = line.substring(idx + 1).trim()
                blocks.add(ContentBlock.BulletItem(marker, body, parseInlineFormatting(body)))
            }
            line.startsWith(">") -> {
                flushParagraph()
                val quote = line.removePrefix(">").trim()
                if (isPredominantlyArabic(quote)) {
                    blocks.add(ContentBlock.ArabicBlock(quote))
                } else {
                    blocks.add(ContentBlock.Paragraph(quote, parseInlineFormatting(quote)))
                }
            }
            isPredominantlyArabic(line) && line.length > 8 -> {
                flushParagraph()
                blocks.add(ContentBlock.ArabicBlock(line))
            }
            else -> {
                if (paragraphBuffer.isNotEmpty()) paragraphBuffer.append('\n')
                paragraphBuffer.append(line)
            }
        }
    }
    flushParagraph()
    return blocks
}

private fun isNumberedListItem(line: String): Boolean {
    var i = 0
    while (i < line.length && line[i] in '0'..'9') i++
    return i > 0 && i < line.length && line[i] == '.' && (i + 1 < line.length && line[i + 1] == ' ')
}

private inline fun isArabicChar(ch: Char): Boolean {
    val code = ch.code
    return (code in 0x0600..0x06FF) ||
        (code in 0x0750..0x077F) ||
        (code in 0x08A0..0x08FF) ||
        (code in 0xFB50..0xFDFF) ||
        (code in 0xFE70..0xFEFF)
}

fun isPredominantlyArabic(text: String): Boolean {
    var arabicCount = 0
    var latinCount = 0
    for (i in 0 until text.length) {
        val ch = text[i]
        when {
            isArabicChar(ch) -> arabicCount++
            (ch in 'A'..'Z') || (ch in 'a'..'z') -> latinCount++
        }
    }
    return arabicCount >= 6 && arabicCount > latinCount * 2
}

private fun parseInlineFormatting(text: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append(text[i])
                    i++
                }
            }
            text[i] == '*' || text[i] == '_' -> {
                val marker = text[i]
                val end = text.indexOf(marker, i + 1)
                if (end > i + 1 && !text.substring(i + 1, end).contains('\n')) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, fontFamily = AmiriFontFamily)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }
            else -> {
                append(text[i])
                i++
            }
        }
    }
}
