package app.openrt.nativeapp

import app.openrt.nativeapp.ui.theme.Palette
import app.openrt.nativeapp.ui.theme.Serif

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private sealed class MdBlock {
    data class Paragraph(val text: String) : MdBlock()
    data class Heading(val level: Int, val text: String) : MdBlock()
    data class Code(val lang: String, val content: String) : MdBlock()
    data class Bullet(val marker: String, val text: String, val level: Int) : MdBlock()
    data class Quote(val text: String) : MdBlock()
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MdBlock()
    data object Rule : MdBlock()
}

@Composable
internal fun MarkdownText(text: String, onCopyCode: (String) -> Unit) {
    val blocks = remember(text) { parseMarkdownBlocks(text) }
    val cs = MaterialTheme.colorScheme
    val codeBg = cs.surfaceVariant.copy(alpha = 0.85f)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Code -> CodeBlockCard(block.lang, block.content, onCopyCode)
                is MdBlock.Heading -> {
                    val size = when (block.level) {
                        1 -> 20.sp
                        2 -> 18.sp
                        3 -> 16.5.sp
                        else -> 15.5.sp
                    }
                    Text(
                        text = parseInlineMarkdown(block.text, cs.primary, codeBg),
                        color = cs.onBackground,
                        fontFamily = Serif,
                        fontSize = size,
                        lineHeight = (size.value + 7f).sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                is MdBlock.Paragraph -> {
                    Text(
                        text = parseInlineMarkdown(block.text, cs.primary, codeBg),
                        color = cs.onBackground,
                        fontFamily = Serif,
                        fontSize = 16.sp,
                        lineHeight = 26.sp
                    )
                }
                is MdBlock.Bullet -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.level * 14).dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = block.marker,
                            color = cs.primary,
                            fontSize = 16.sp,
                            lineHeight = 26.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.widthIn(min = 18.dp).padding(end = 6.dp)
                        )
                        Text(
                            text = parseInlineMarkdown(block.text, cs.primary, codeBg),
                            color = cs.onBackground,
                            fontFamily = Serif,
                            fontSize = 16.sp,
                            lineHeight = 26.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is MdBlock.Quote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(cs.surfaceVariant.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .height(IntrinsicSize.Min)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .fillMaxHeight()
                                .background(cs.primary, RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp))
                        )
                        Text(
                            text = parseInlineMarkdown(block.text, cs.primary, codeBg),
                            color = cs.onSurfaceVariant,
                            fontFamily = Serif,
                            fontSize = 14.5.sp,
                            lineHeight = 22.sp,
                            fontStyle = FontStyle.Italic,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
                is MdBlock.Table -> MarkdownTableCard(block.headers, block.rows, codeBg)
                MdBlock.Rule -> HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = cs.outlineVariant.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
private fun CodeBlockCard(lang: String, code: String, onCopy: (String) -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Palette.CodeBg,
        border = null
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Palette.CodeHeader)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(lang, color = Palette.CodeMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = { onCopy(code) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Text("Copiar", color = Palette.BabyBlue, fontSize = 12.sp)
                }
            }
            Text(
                code,
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp),
                color = Palette.Sand,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                softWrap = false
            )
        }
    }
}

@Composable
private fun MarkdownTableCard(headers: List<String>, rows: List<List<String>>, codeBg: Color) {
    val cs = MaterialTheme.colorScheme
    val colCount = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)
    val colWidths: List<Dp> = remember(headers, rows, colCount) {
        List(colCount) { c ->
            val maxChars = maxOf(
                headers.getOrElse(c) { "" }.length,
                rows.maxOfOrNull { it.getOrElse(c) { "" }.length } ?: 0
            )
            // Keep columns consistently aligned across header and body rows.
            (maxChars * 8 + 32).coerceIn(96, 220).dp
        }
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cs.surface,
        border = null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            // Header row
            Row(
                modifier = Modifier.background(cs.surfaceVariant.copy(alpha = 0.8f))
            ) {
                for (c in 0 until colCount) {
                    val cellText = headers.getOrElse(c) { "" }
                    Text(
                        text = parseInlineMarkdown(cellText, cs.primary, codeBg),
                        color = cs.onBackground,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .width(colWidths[c])
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }
            rows.forEachIndexed { rIdx, row ->
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier.background(
                        if (rIdx % 2 == 1) cs.surfaceVariant.copy(alpha = 0.25f) else Color.Transparent
                    )
                ) {
                    for (c in 0 until colCount) {
                        val cellText = row.getOrElse(c) { "" }
                        Text(
                            text = parseInlineMarkdown(cellText, cs.primary, codeBg),
                            color = cs.onBackground,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            modifier = Modifier
                                .width(colWidths[c])
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun parseMarkdownBlocks(source: String): List<MdBlock> {
    val result = mutableListOf<MdBlock>()
    val lines = source.replace("\r\n", "\n").lines()
    var i = 0
    val paragraph = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraph.isNotEmpty()) {
            val joined = paragraph.joinToString("\n").trim()
            if (joined.isNotBlank()) result += MdBlock.Paragraph(joined)
            paragraph.clear()
        }
    }

    val headingRegex = Regex("^(#{1,6})\\s+(.+)$")
    val bulletRegex = Regex("^(\\s*)(?:[-*+•])\\s+(.+)$")
    val orderedRegex = Regex("^(\\s*)(\\d+[.)])\\s+(.+)$")
    val ruleRegex = Regex("^\\s*(?:[-*_]\\s*){3,}$")
    val separatorRegex = Regex("^\\s*\\|?\\s*:?-{2,}:?(?:\\s*\\|\\s*:?-{2,}:?)+\\s*\\|?\\s*$")

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        // Fenced code block
        if (trimmed.startsWith("```")) {
            flushParagraph()
            val lang = trimmed.removePrefix("```").trim().ifBlank { "código" }
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                codeLines += lines[i]
                i++
            }
            if (i < lines.size) i++ // consume closing fence
            result += MdBlock.Code(lang, codeLines.joinToString("\n").trimEnd())
            continue
        }

        // Blank line
        if (trimmed.isEmpty()) {
            flushParagraph()
            i++
            continue
        }

        // Markdown table: header line + separator line (e.g. | --- | --- |)
        if (trimmed.contains('|') && i + 1 < lines.size && separatorRegex.matches(lines[i + 1])) {
            flushParagraph()
            val headers = splitTableRow(line)
            val rows = mutableListOf<List<String>>()
            i += 2
            while (i < lines.size && lines[i].trim().contains('|') && lines[i].isNotBlank()) {
                rows += splitTableRow(lines[i])
                i++
            }
            result += MdBlock.Table(headers, rows)
            continue
        }

        // Horizontal rule
        if (ruleRegex.matches(line)) {
            flushParagraph()
            result += MdBlock.Rule
            i++
            continue
        }

        // Heading
        val headingMatch = headingRegex.matchEntire(trimmed)
        if (headingMatch != null) {
            flushParagraph()
            result += MdBlock.Heading(headingMatch.groupValues[1].length, headingMatch.groupValues[2].trim())
            i++
            continue
        }

        // Blockquote
        if (trimmed.startsWith(">")) {
            flushParagraph()
            val quoteLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                quoteLines += lines[i].trim().removePrefix(">").trim()
                i++
            }
            result += MdBlock.Quote(quoteLines.joinToString("\n"))
            continue
        }

        // Bullet list item (-, *, +, •)
        val bulletMatch = bulletRegex.matchEntire(line)
        if (bulletMatch != null) {
            flushParagraph()
            val indentLevel = (bulletMatch.groupValues[1].length / 2).coerceIn(0, 3)
            result += MdBlock.Bullet("•", bulletMatch.groupValues[2].trim(), indentLevel)
            i++
            continue
        }

        // Numbered list item (1., 2., 1))
        val orderedMatch = orderedRegex.matchEntire(line)
        if (orderedMatch != null) {
            flushParagraph()
            val indentLevel = (orderedMatch.groupValues[1].length / 2).coerceIn(0, 3)
            result += MdBlock.Bullet(orderedMatch.groupValues[2], orderedMatch.groupValues[3].trim(), indentLevel)
            i++
            continue
        }

        paragraph += line
        i++
    }
    flushParagraph()
    return result
}

private fun splitTableRow(row: String): List<String> {
    var trimmed = row.trim()
    if (trimmed.startsWith('|')) trimmed = trimmed.substring(1)
    if (trimmed.endsWith('|')) trimmed = trimmed.dropLast(1)
    return trimmed.split('|').map { it.trim() }
}

/**
 * Single-pass inline Markdown parser supporting:
 * ***bold+italic***, **bold**, __bold__, *italic*, _italic_, `code`, ~~strike~~, and [label](url).
 */
internal fun parseInlineMarkdown(
    source: String,
    primaryColor: Color,
    codeBgColor: Color
): AnnotatedString = buildAnnotatedString {
    var i = 0
    val n = source.length
    while (i < n) {
        // Inline code: `...`
        if (source[i] == '`') {
            val end = source.indexOf('`', i + 1)
            if (end > i + 1) {
                val codeText = source.substring(i + 1, end)
                pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.5.sp,
                        background = codeBgColor
                    )
                )
                append(" $codeText ")
                pop()
                i = end + 1
                continue
            }
        }

        // Markdown link: [label](url)
        if (source[i] == '[') {
            val closeBracket = source.indexOf(']', i + 1)
            if (closeBracket > i && closeBracket + 1 < n && source[closeBracket + 1] == '(') {
                val closeParen = source.indexOf(')', closeBracket + 2)
                if (closeParen > closeBracket + 2) {
                    val label = source.substring(i + 1, closeBracket)
                    val url = source.substring(closeBracket + 2, closeParen).trim()
                    val linkStyle = SpanStyle(color = primaryColor, textDecoration = TextDecoration.Underline)
                    val parsedUri = runCatching { Uri.parse(url) }.getOrNull()
                    val isSafeWebUrl = parsedUri != null &&
                        (parsedUri.scheme.equals("https", true) || parsedUri.scheme.equals("http", true)) &&
                        !parsedUri.host.isNullOrBlank() &&
                        parsedUri.userInfo.isNullOrBlank()
                    if (isSafeWebUrl) {
                        withLink(LinkAnnotation.Url(url, TextLinkStyles(style = linkStyle))) {
                            append(label)
                        }
                    } else {
                        pushStyle(linkStyle)
                        append(label)
                        pop()
                    }
                    i = closeParen + 1
                    continue
                }
            }
        }

        // Bold + italic: ***text***
        if (i + 2 < n && source.startsWith("***", i)) {
            val end = source.indexOf("***", i + 3)
            if (end > i + 3) {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic))
                append(parseInlineMarkdown(source.substring(i + 3, end), primaryColor, codeBgColor))
                pop()
                i = end + 3
                continue
            }
        }

        // Bold: **text** or __text__
        if (i + 1 < n && (source.startsWith("**", i) || source.startsWith("__", i))) {
            val marker = source.substring(i, i + 2)
            val end = source.indexOf(marker, i + 2)
            if (end > i + 2) {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                append(parseInlineMarkdown(source.substring(i + 2, end), primaryColor, codeBgColor))
                pop()
                i = end + 2
                continue
            }
        }

        // Strikethrough: ~~text~~
        if (i + 1 < n && source.startsWith("~~", i)) {
            val end = source.indexOf("~~", i + 2)
            if (end > i + 2) {
                pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                append(parseInlineMarkdown(source.substring(i + 2, end), primaryColor, codeBgColor))
                pop()
                i = end + 2
                continue
            }
        }

        // Italic: *text* (only when not followed immediately by whitespace)
        if (source[i] == '*' && i + 1 < n && !source[i + 1].isWhitespace()) {
            val end = source.indexOf('*', i + 1)
            if (end > i + 1 && !source[end - 1].isWhitespace()) {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                append(parseInlineMarkdown(source.substring(i + 1, end), primaryColor, codeBgColor))
                pop()
                i = end + 1
                continue
            }
        }

        // Italic: _text_ (respect word boundaries so snake_case is preserved)
        if (source[i] == '_' && i + 1 < n && !source[i + 1].isWhitespace() &&
            (i == 0 || !source[i - 1].isLetterOrDigit())
        ) {
            val end = source.indexOf('_', i + 1)
            if (end > i + 1 && !source[end - 1].isWhitespace() &&
                (end + 1 == n || !source[end + 1].isLetterOrDigit())
            ) {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                append(parseInlineMarkdown(source.substring(i + 1, end), primaryColor, codeBgColor))
                pop()
                i = end + 1
                continue
            }
        }

        append(source[i])
        i++
    }
}
