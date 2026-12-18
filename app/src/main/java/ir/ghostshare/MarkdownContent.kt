package ir.ghostshare

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private const val LRI = '\u2066'
private const val PDI = '\u2069'

private val HEADING_REGEX = Regex("""^(#{1,6})\s+(.+?)\s*#*\s*$""")
private val HR_REGEX = Regex("""^\s*(?:---+|\*\*\*+|___+)\s*$""")
private val TASK_REGEX = Regex("""^(\s*)[-*+]\s+\[([ xX])]\s+(.*)$""")
private val BULLET_REGEX = Regex("""^(\s*)[-*+]\s+(.*)$""")
private val ORDERED_REGEX = Regex("""^(\s*)(\d+)[.)]\s+(.*)$""")
private val TABLE_SEP_REGEX = Regex("""^\s*\|?\s*:?-{3,}:?\s*(?:\|\s*:?-{3,}:?\s*)*\|?\s*$""")
private val AUTO_URL_REGEX = Regex("""^https?://[^\s<>"']+""")
private val MENTION_REGEX = Regex("""^@([A-Za-z0-9](?:[A-Za-z0-9-]{0,37}[A-Za-z0-9])?)""")
private val LAT_TOKEN_IN_RTL_REGEX = Regex("""(?:/?[A-Za-z0-9][A-Za-z0-9._/+\- ]*[A-Za-z0-9/]|[A-Za-z][A-Za-z0-9._/\-]*)""")

internal sealed class MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock()
    data class Paragraph(val text: String) : MdBlock()
    data class BulletItem(val text: String, val indent: Int) : MdBlock()
    data class OrderedItem(val number: String, val text: String, val indent: Int) : MdBlock()
    data class TaskItem(val checked: Boolean, val text: String, val indent: Int) : MdBlock()
    data class Blockquote(val children: List<MdBlock>) : MdBlock()
    data class CodeBlock(val language: String, val code: String) : MdBlock()
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MdBlock()
    object HorizontalRule : MdBlock()
}

internal fun detectBlockIsRtl(text: String, fallbackRtl: Boolean): Boolean {
    var i = 0
    val n = text.length
    while (i < n) {
        val c = text[i]
        if (c == '[' && i + 1 < n) {
            i++
            continue
        }
        if (c == ']' && i + 1 < n && text[i + 1] == '(') {
            val close = text.indexOf(')', i + 2)
            if (close != -1) {
                i = close + 1
                continue
            }
        }
        if (isRtlChar(c)) return true
        if (isLatinChar(c)) return false
        i++
    }
    return fallbackRtl
}

private fun isRtlChar(c: Char): Boolean =
    (c in '\u0600'..'\u06FF') ||
        (c in '\u0750'..'\u077F') ||
        (c in '\u08A0'..'\u08FF') ||
        (c in '\uFB50'..'\uFDFF') ||
        (c in '\uFE70'..'\uFEFF')

private fun isLatinChar(c: Char): Boolean =
    (c in 'A'..'Z') || (c in 'a'..'z') || (c in '\u00C0'..'\u024F')

internal fun parseMarkdownBlocks(raw: String): List<MdBlock> {
    val normalized = raw.replace("\r\n", "\n").replace("\r", "\n")
    val lines = normalized.split('\n')
    val blocks = ArrayList<MdBlock>()
    var i = 0

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.isEmpty()) {
            i++
            continue
        }

        if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
            val fence = trimmed.substring(0, 3)
            val lang = trimmed.substring(3).trim()
            val codeLines = ArrayList<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith(fence)) {
                codeLines.add(lines[i])
                i++
            }
            if (i < lines.size) i++
            blocks.add(MdBlock.CodeBlock(lang, codeLines.joinToString("\n")))
            continue
        }

        if (HR_REGEX.matches(line)) {
            blocks.add(MdBlock.HorizontalRule)
            i++
            continue
        }

        val headingMatch = HEADING_REGEX.matchEntire(trimmed)
        if (headingMatch != null) {
            val level = headingMatch.groupValues[1].length
            val text = headingMatch.groupValues[2].trim()
            blocks.add(MdBlock.Heading(level, text))
            i++
            continue
        }

        if (trimmed.startsWith(">")) {
            val quoteLines = ArrayList<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                val stripped = lines[i].trim().removePrefix(">").let {
                    if (it.startsWith(" ")) it.substring(1) else it
                }
                quoteLines.add(stripped)
                i++
            }
            blocks.add(MdBlock.Blockquote(parseMarkdownBlocks(quoteLines.joinToString("\n"))))
            continue
        }

        if (line.contains('|') && i + 1 < lines.size && TABLE_SEP_REGEX.matches(lines[i + 1])) {
            val headers = splitTableRow(line)
            if (headers.isNotEmpty()) {
                i += 2
                val rows = ArrayList<List<String>>()
                while (i < lines.size && lines[i].trim().isNotEmpty() && lines[i].contains('|')) {
                    rows.add(splitTableRow(lines[i]))
                    i++
                }
                blocks.add(MdBlock.Table(headers, rows))
                continue
            }
        }

        val taskMatch = TASK_REGEX.matchEntire(line)
        if (taskMatch != null) {
            val indent = (taskMatch.groupValues[1].length / 2).coerceAtMost(4)
            val checked = taskMatch.groupValues[2].equals("x", ignoreCase = true)
            blocks.add(MdBlock.TaskItem(checked, taskMatch.groupValues[3].trim(), indent))
            i++
            continue
        }

        val bulletMatch = BULLET_REGEX.matchEntire(line)
        if (bulletMatch != null) {
            val indent = (bulletMatch.groupValues[1].length / 2).coerceAtMost(4)
            blocks.add(MdBlock.BulletItem(bulletMatch.groupValues[2].trim(), indent))
            i++
            continue
        }

        val orderedMatch = ORDERED_REGEX.matchEntire(line)
        if (orderedMatch != null) {
            val indent = (orderedMatch.groupValues[1].length / 2).coerceAtMost(4)
            blocks.add(MdBlock.OrderedItem(orderedMatch.groupValues[2], orderedMatch.groupValues[3].trim(), indent))
            i++
            continue
        }

        blocks.add(MdBlock.Paragraph(trimmed))
        i++
    }

    return blocks
}

private fun splitTableRow(line: String): List<String> {
    var s = line.trim()
    if (s.startsWith("|")) s = s.substring(1)
    if (s.endsWith("|")) s = s.substring(0, s.length - 1)
    if (s.isBlank()) return emptyList()
    return s.split('|').map { it.trim() }
}

private data class InlineStylePalette(
    val linkColor: Color,
    val codeBg: Color,
    val codeFg: Color
)

private fun buildInlineMarkdown(
    text: String,
    isRtlBlock: Boolean,
    palette: InlineStylePalette,
    onOpenUrl: (String) -> Unit
): AnnotatedString = buildAnnotatedString {
    appendInline(text, isRtlBlock, palette, onOpenUrl, insideLink = false)
}

private fun AnnotatedString.Builder.appendInline(
    text: String,
    isRtlBlock: Boolean,
    palette: InlineStylePalette,
    onOpenUrl: (String) -> Unit,
    insideLink: Boolean
) {
    var i = 0
    val n = text.length

    while (i < n) {
        val c = text[i]

        if (c == '\\' && i + 1 < n && text[i + 1] in "\\`*_{}[]()#+-.!~|") {
            append(text[i + 1])
            i += 2
            continue
        }

        if (c == '`') {
            var tickCount = 0
            while (i + tickCount < n && text[i + tickCount] == '`') tickCount++
            val delimiter = "`".repeat(tickCount)
            val end = text.indexOf(delimiter, i + tickCount)
            if (end != -1) {
                val codeText = text.substring(i + tickCount, end).trim()
                if (isRtlBlock) append(LRI)
                pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = palette.codeBg,
                        color = palette.codeFg
                    )
                )
                append(" $codeText ")
                pop()
                if (isRtlBlock) append(PDI)
                i = end + tickCount
                continue
            }
        }

        if (!insideLink && c == '[') {
            val linkParsed = parseMarkdownLink(text, i)
            if (linkParsed != null) {
                val (label, url, nextIndex) = linkParsed
                val labelIsLtr = !detectBlockIsRtl(label, fallbackRtl = false)
                if (isRtlBlock && labelIsLtr) append(LRI)
                val linkStyle = SpanStyle(
                    color = palette.linkColor,
                    textDecoration = TextDecoration.Underline,
                    fontWeight = FontWeight.Medium
                )
                pushLink(
                    LinkAnnotation.Url(
                        url = url,
                        styles = TextLinkStyles(style = linkStyle),
                        linkInteractionListener = { onOpenUrl(url) }
                    )
                )
                appendInline(label, isRtlBlock && !labelIsLtr, palette, onOpenUrl, insideLink = true)
                pop()
                if (isRtlBlock && labelIsLtr) append(PDI)
                i = nextIndex
                continue
            }
        }

        if ((text.startsWith("***", i) || text.startsWith("___", i)) && i + 3 < n) {
            val delim = text.substring(i, i + 3)
            val close = findClosingDelimiter(text, delim, i + 3)
            if (close != -1) {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic))
                appendInline(text.substring(i + 3, close), isRtlBlock, palette, onOpenUrl, insideLink)
                pop()
                i = close + 3
                continue
            }
        }

        if ((text.startsWith("**", i) || text.startsWith("__", i)) && i + 2 < n) {
            val delim = text.substring(i, i + 2)
            val validBoundary = delim == "**" || (i == 0 || !text[i - 1].isLetterOrDigit())
            if (validBoundary) {
                val close = findClosingDelimiter(text, delim, i + 2)
                if (close != -1 && (delim == "**" || close + 2 >= n || !text[close + 2].isLetterOrDigit())) {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    appendInline(text.substring(i + 2, close), isRtlBlock, palette, onOpenUrl, insideLink)
                    pop()
                    i = close + 2
                    continue
                }
            }
        }

        if (text.startsWith("~~", i) && i + 2 < n) {
            val close = findClosingDelimiter(text, "~~", i + 2)
            if (close != -1) {
                pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                appendInline(text.substring(i + 2, close), isRtlBlock, palette, onOpenUrl, insideLink)
                pop()
                i = close + 2
                continue
            }
        }

        if ((c == '*' || c == '_') && i + 1 < n && text[i + 1] != c && !text[i + 1].isWhitespace()) {
            val validStart = c == '*' || (i == 0 || !text[i - 1].isLetterOrDigit())
            if (validStart) {
                val close = findSingleDelimiter(text, c, i + 1)
                if (close != -1 && (c == '*' || close + 1 >= n || !text[close + 1].isLetterOrDigit())) {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    appendInline(text.substring(i + 1, close), isRtlBlock, palette, onOpenUrl, insideLink)
                    pop()
                    i = close + 1
                    continue
                }
            }
        }

        if (!insideLink && (text.startsWith("https://", i, ignoreCase = true) || text.startsWith("http://", i, ignoreCase = true))) {
            val match = AUTO_URL_REGEX.find(text.substring(i))
            if (match != null) {
                val rawUrl = trimTrailingUrlPunctuation(match.value)
                if (rawUrl.isNotEmpty()) {
                    if (isRtlBlock) append(LRI)
                    val linkStyle = SpanStyle(
                        color = palette.linkColor,
                        textDecoration = TextDecoration.Underline
                    )
                    pushLink(
                        LinkAnnotation.Url(
                            url = rawUrl,
                            styles = TextLinkStyles(style = linkStyle),
                            linkInteractionListener = { onOpenUrl(rawUrl) }
                        )
                    )
                    append(rawUrl)
                    pop()
                    if (isRtlBlock) append(PDI)
                    i += rawUrl.length
                    continue
                }
            }
        }

        if (!insideLink && c == '@' && (i == 0 || !isEmailPreChar(text[i - 1]))) {
            val match = MENTION_REGEX.find(text.substring(i))
            if (match != null) {
                val handle = match.value
                val username = match.groupValues[1]
                val profileUrl = "https://github.com/$username"
                if (isRtlBlock) append(LRI)
                val linkStyle = SpanStyle(
                    color = palette.linkColor,
                    textDecoration = TextDecoration.Underline,
                    fontWeight = FontWeight.Medium
                )
                pushLink(
                    LinkAnnotation.Url(
                        url = profileUrl,
                        styles = TextLinkStyles(style = linkStyle),
                        linkInteractionListener = { onOpenUrl(profileUrl) }
                    )
                )
                append(handle)
                pop()
                if (isRtlBlock) append(PDI)
                i += handle.length
                continue
            }
        }

        val nextSpecial = findNextSpecialIndex(text, i + 1)
        val plainSegment = text.substring(i, nextSpecial)
        if (isRtlBlock) {
            appendWithRtlIsolation(plainSegment)
        } else {
            append(plainSegment)
        }
        i = nextSpecial
    }
}

private fun AnnotatedString.Builder.appendWithRtlIsolation(segment: String) {
    if (!segment.any { isLatinChar(it) || it == '/' }) {
        append(segment)
        return
    }
    var last = 0
    for (match in LAT_TOKEN_IN_RTL_REGEX.findAll(segment)) {
        val value = match.value
        val trimmed = value.trimEnd()
        if (trimmed.isEmpty()) continue
        if (match.range.first > last) {
            append(segment.substring(last, match.range.first))
        }
        append(LRI)
        append(trimmed)
        append(PDI)
        val trailingSpaces = value.length - trimmed.length
        if (trailingSpaces > 0) {
            append(value.substring(trimmed.length))
        }
        last = match.range.last + 1
    }
    if (last < segment.length) {
        append(segment.substring(last))
    }
}

private fun findNextSpecialIndex(text: String, start: Int): Int {
    var i = start
    val n = text.length
    while (i < n) {
        val c = text[i]
        if (c == '\\' || c == '`' || c == '[' || c == '*' || c == '_' || c == '~' || c == '@') {
            return i
        }
        if ((c == 'h' || c == 'H') &&
            (text.startsWith("https://", i, ignoreCase = true) || text.startsWith("http://", i, ignoreCase = true))
        ) {
            return i
        }
        i++
    }
    return n
}

private fun parseMarkdownLink(text: String, start: Int): Triple<String, String, Int>? {
    var depth = 0
    var closeBracket = -1
    var i = start
    while (i < text.length) {
        when (text[i]) {
            '\\' -> i += 2
            '[' -> {
                depth++
                i++
            }
            ']' -> {
                depth--
                if (depth == 0) {
                    closeBracket = i
                    break
                }
                i++
            }
            else -> i++
        }
    }
    if (closeBracket == -1 || closeBracket + 1 >= text.length || text[closeBracket + 1] != '(') return null

    var parenDepth = 0
    var closeParen = -1
    var j = closeBracket + 1
    while (j < text.length) {
        when (text[j]) {
            '\\' -> j += 2
            '(' -> {
                parenDepth++
                j++
            }
            ')' -> {
                parenDepth--
                if (parenDepth == 0) {
                    closeParen = j
                    break
                }
                j++
            }
            else -> j++
        }
    }
    if (closeParen == -1) return null

    val label = text.substring(start + 1, closeBracket)
    var rawUrl = text.substring(closeBracket + 2, closeParen).trim()
    if (rawUrl.startsWith("<") && rawUrl.endsWith(">") && rawUrl.length > 2) {
        rawUrl = rawUrl.substring(1, rawUrl.length - 1).trim()
    } else {
        val spaceIdx = rawUrl.indexOf(' ')
        if (spaceIdx > 0) rawUrl = rawUrl.substring(0, spaceIdx)
    }
    if (!rawUrl.startsWith("http://", ignoreCase = true) && !rawUrl.startsWith("https://", ignoreCase = true)) {
        return null
    }
    return Triple(label, rawUrl, closeParen + 1)
}

private fun findClosingDelimiter(text: String, delim: String, start: Int): Int {
    var i = start
    val n = text.length
    while (i <= n - delim.length) {
        if (text[i] == '\\') {
            i += 2
            continue
        }
        if (text.startsWith(delim, i) && (i == start || !text[i - 1].isWhitespace())) {
            return i
        }
        i++
    }
    return -1
}

private fun findSingleDelimiter(text: String, delim: Char, start: Int): Int {
    var i = start
    val n = text.length
    while (i < n) {
        if (text[i] == '\\') {
            i += 2
            continue
        }
        if (text[i] == delim) {
            val prevIsDelim = i > start && text[i - 1] == delim
            val nextIsDelim = i + 1 < n && text[i + 1] == delim
            if (!prevIsDelim && !nextIsDelim && !text[i - 1].isWhitespace()) {
                return i
            }
        }
        i++
    }
    return -1
}

private fun trimTrailingUrlPunctuation(raw: String): String {
    var url = raw
    while (url.isNotEmpty()) {
        val last = url.last()
        val drop = when (last) {
            ')' -> url.count { it == ')' } > url.count { it == '(' }
            ']' -> url.count { it == ']' } > url.count { it == '[' }
            '}' -> url.count { it == '}' } > url.count { it == '{' }
            '.', ',', ';', ':', '!', '?', '،', '؛', '؟', '"', '\'' -> true
            else -> false
        }
        if (drop) url = url.dropLast(1) else break
    }
    return url
}

private fun isEmailPreChar(c: Char): Boolean =
    c.isLetterOrDigit() || c == '.' || c == '_' || c == '-'

@Composable
fun GitHubMarkdownContent(
    markdown: String,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val defaultRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val palette = InlineStylePalette(
        linkColor = MaterialTheme.colorScheme.primary,
        codeBg = MaterialTheme.colorScheme.surfaceContainerHighest,
        codeFg = MaterialTheme.colorScheme.onSurface
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            MarkdownBlockView(
                block = block,
                defaultRtl = defaultRtl,
                palette = palette,
                onOpenUrl = onOpenUrl
            )
        }
    }
}

@Composable
private fun MarkdownBlockView(
    block: MdBlock,
    defaultRtl: Boolean,
    palette: InlineStylePalette,
    onOpenUrl: (String) -> Unit
) {
    when (block) {
        is MdBlock.Heading -> {
            val isRtl = detectBlockIsRtl(block.text, defaultRtl)
            val baseStyle = when (block.level) {
                1 -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                2 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                3 -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                else -> MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
            }
            DirectionalBlock(isRtl = isRtl) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    MarkdownInlineText(
                        text = block.text,
                        isRtl = isRtl,
                        style = baseStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        palette = palette,
                        onOpenUrl = onOpenUrl
                    )
                    if (block.level <= 2) {
                        Spacer(Modifier.height(4.dp))
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                        )
                    }
                }
            }
        }

        is MdBlock.Paragraph -> {
            val isRtl = detectBlockIsRtl(block.text, defaultRtl)
            DirectionalBlock(isRtl = isRtl) {
                MarkdownInlineText(
                    text = block.text,
                    isRtl = isRtl,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    palette = palette,
                    onOpenUrl = onOpenUrl
                )
            }
        }

        is MdBlock.BulletItem -> {
            val isRtl = detectBlockIsRtl(block.text, defaultRtl)
            DirectionalBlock(isRtl = isRtl) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = (block.indent * 14).dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Bold,
                            textDirection = if (isRtl) TextDirection.Rtl else TextDirection.Ltr
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    MarkdownInlineText(
                        text = block.text,
                        isRtl = isRtl,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        palette = palette,
                        onOpenUrl = onOpenUrl,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        is MdBlock.OrderedItem -> {
            val isRtl = detectBlockIsRtl(block.text, defaultRtl)
            DirectionalBlock(isRtl = isRtl) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = (block.indent * 14).dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = "${block.number}.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            textDirection = TextDirection.Ltr
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    MarkdownInlineText(
                        text = block.text,
                        isRtl = isRtl,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        palette = palette,
                        onOpenUrl = onOpenUrl,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        is MdBlock.TaskItem -> {
            val isRtl = detectBlockIsRtl(block.text, defaultRtl)
            DirectionalBlock(isRtl = isRtl) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = (block.indent * 14).dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 2.dp, end = 8.dp)
                            .size(16.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (block.checked) MaterialTheme.colorScheme.primary
                                else Color.Transparent
                            )
                            .border(
                                width = 1.5.dp,
                                color = if (block.checked) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline,
                                shape = RoundedCornerShape(4.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (block.checked) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                    MarkdownInlineText(
                        text = block.text,
                        isRtl = isRtl,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        palette = palette,
                        onOpenUrl = onOpenUrl,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        is MdBlock.Blockquote -> {
            val firstText = extractFirstText(block.children)
            val isRtl = detectBlockIsRtl(firstText, defaultRtl)
            DirectionalBlock(isRtl = isRtl) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        block.children.forEach { child ->
                            MarkdownBlockView(
                                block = child,
                                defaultRtl = isRtl,
                                palette = palette,
                                onOpenUrl = onOpenUrl
                            )
                        }
                    }
                }
            }
        }

        is MdBlock.CodeBlock -> {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(10.dp)
                    ) {
                        Text(
                            text = block.code,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                textDirection = TextDirection.Ltr,
                                textAlign = TextAlign.Left
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        is MdBlock.Table -> {
            val tableIsRtl = detectBlockIsRtl(block.headers.joinToString(" "), defaultRtl)
            DirectionalBlock(isRtl = tableIsRtl) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(vertical = 6.dp, horizontal = 4.dp)
                        ) {
                            block.headers.forEach { cell ->
                                val cellRtl = detectBlockIsRtl(cell, tableIsRtl)
                                MarkdownInlineText(
                                    text = cell,
                                    isRtl = cellRtl,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    palette = palette,
                                    onOpenUrl = onOpenUrl,
                                    modifier = Modifier
                                        .widthIn(min = 84.dp, max = 180.dp)
                                        .padding(horizontal = 6.dp)
                                )
                            }
                        }
                        block.rows.forEachIndexed { idx, row ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }
                            Row(modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)) {
                                for (col in block.headers.indices) {
                                    val cell = row.getOrElse(col) { "" }
                                    val cellRtl = detectBlockIsRtl(cell, tableIsRtl)
                                    MarkdownInlineText(
                                        text = cell,
                                        isRtl = cellRtl,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        palette = palette,
                                        onOpenUrl = onOpenUrl,
                                        modifier = Modifier
                                            .widthIn(min = 84.dp, max = 180.dp)
                                            .padding(horizontal = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        MdBlock.HorizontalRule -> {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                modifier = Modifier.padding(vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun DirectionalBlock(
    isRtl: Boolean,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    ) {
        content()
    }
}

@Composable
private fun MarkdownInlineText(
    text: String,
    isRtl: Boolean,
    style: TextStyle,
    color: Color,
    palette: InlineStylePalette,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val annotated = remember(text, isRtl, palette) {
        buildInlineMarkdown(text, isRtl, palette, onOpenUrl)
    }
    Text(
        text = annotated,
        style = style.copy(
            textDirection = if (isRtl) TextDirection.Rtl else TextDirection.Ltr,
            textAlign = TextAlign.Start
        ),
        color = color,
        modifier = modifier.fillMaxWidth()
    )
}

private fun extractFirstText(blocks: List<MdBlock>): String {
    for (block in blocks) {
        when (block) {
            is MdBlock.Heading -> return block.text
            is MdBlock.Paragraph -> return block.text
            is MdBlock.BulletItem -> return block.text
            is MdBlock.OrderedItem -> return block.text
            is MdBlock.TaskItem -> return block.text
            is MdBlock.Blockquote -> {
                val nested = extractFirstText(block.children)
                if (nested.isNotEmpty()) return nested
            }
            is MdBlock.Table -> return block.headers.joinToString(" ")
            is MdBlock.CodeBlock -> return block.code
            MdBlock.HorizontalRule -> Unit
        }
    }
    return ""
}
