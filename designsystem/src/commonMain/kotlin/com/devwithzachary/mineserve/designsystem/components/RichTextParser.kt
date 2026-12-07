package com.devwithzachary.mineserve.designsystem.components

data class RichTextSpan(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val code: Boolean = false,
    val linkUrl: String? = null
)

data class RichTextBadge(
    val label: String,
    val url: String
)

sealed interface RichTextBlock {
    data class Heading(val level: Int, val spans: List<RichTextSpan>) : RichTextBlock
    data class Paragraph(val spans: List<RichTextSpan>) : RichTextBlock
    data class BulletItem(val spans: List<RichTextSpan>) : RichTextBlock
    data class Quote(val spans: List<RichTextSpan>) : RichTextBlock
    data class CodeBlock(val code: String) : RichTextBlock
    data class ImageBanner(val imageUrl: String, val alt: String, val linkUrl: String? = null) : RichTextBlock
    data class LinkBadges(val badges: List<RichTextBadge>) : RichTextBlock
    data object Divider : RichTextBlock
}

private val SCRIPT_STYLE_COMMENT_REGEX =
    Regex("""(?is)<script\b[^>]*>.*?</script>|<style\b[^>]*>.*?</style>|<!--.*?-->""")
private val FENCED_CODE_REGEX = Regex("""(?s)```[^\n]*\n(.*?)```""")
private val HTML_PRE_REGEX = Regex("""(?is)<pre\b[^>]*>(.*?)</pre>""")
private val LINKED_IMG_HTML_REGEX =
    Regex("""(?is)<a\b[^>]*?\bhref\s*=\s*["']([^"']+)["'][^>]*>\s*<img\b([^>]*)>\s*</a>""")
private val STANDALONE_IMG_HTML_REGEX = Regex("""(?is)<img\b([^>]*)>""")
private val LINKED_IMG_MD_REGEX = Regex("""\[!\[([^]]*)]\(([^)\s]+)\)]\(([^)\s]+)\)""")
private val STANDALONE_IMG_MD_REGEX = Regex("""!\[([^]]*)]\(([^)\s]+)\)""")
private val HTML_ANCHOR_REGEX =
    Regex("""(?is)<a\b[^>]*?\bhref\s*=\s*["']([^"']+)["'][^>]*>(.*?)</a>""")
private val HTML_HEADING_OPEN_REGEX = Regex("""(?is)<h([1-6])\b[^>]*>""")
private val HTML_HEADING_CLOSE_REGEX = Regex("""(?is)</h[1-6]>""")
private val HTML_ATTR_SRC_REGEX = Regex("""(?is)\bsrc\s*=\s*["']([^"']+)["']""")
private val HTML_ATTR_ALT_REGEX = Regex("""(?is)\balt\s*=\s*["']([^"']*)["']""")
private val INLINE_BOLD_TAG_REGEX = Regex("""(?is)<(?:strong|b)\b[^>]*>(.*?)</(?:strong|b)>""")
private val INLINE_ITALIC_TAG_REGEX = Regex("""(?is)<(?:em|i)\b[^>]*>(.*?)</(?:em|i)>""")
private val INLINE_CODE_TAG_REGEX = Regex("""(?is)<code\b[^>]*>(.*?)</code>""")
private val HTML_LI_OPEN_REGEX = Regex("""(?is)<li\b[^>]*>""")
private val HTML_QUOTE_OPEN_REGEX = Regex("""(?is)<blockquote\b[^>]*>""")
private val HTML_BREAK_REGEX = Regex("""(?is)<br\s*/?>""")
private val HTML_HR_REGEX = Regex("""(?is)<hr\b[^>]*/?>""")
private val HTML_BLOCK_END_REGEX = Regex("""(?is)</(?:p|div|center|section|article|details|summary|ul|ol|li|blockquote|tr)>""")
private val HTML_ANY_TAG_REGEX = Regex("""(?s)<[^>]+>""")
private val NUMERIC_ENTITY_REGEX = Regex("""&#(x?[0-9a-fA-F]+);""")
private val MD_HEADING_REGEX = Regex("""^(#{1,4})\s+(.*)$""")
private val MD_BULLET_REGEX = Regex("""^(?:[-*+]\s+|\d+\.\s+)(.*)$""")
private val MD_HR_REGEX = Regex("""^(?:-{3,}|\*{3,}|_{3,})$""")
private val INLINE_TOKEN_REGEX =
    Regex("""`([^`\n]+)`|\[([^]\n]+)]\((https?://[^)\s]+)\)|\*\*([^*\n]+)\*\*|__([^_\n]+)__|\*([^*\n]+)\*""")

private const val MEDIA_TOKEN_PREFIX = "\u0000MSMEDIA:"
private const val CODE_TOKEN_PREFIX = "\u0000MSCODE:"

fun parseRichText(raw: String, maxBlocks: Int = 50): List<RichTextBlock> {
    if (raw.isBlank()) return emptyList()
    val mediaTokens = mutableListOf<RichTextBlock>()
    val codeTokens = mutableListOf<String>()

    var text = raw.replace("\r\n", "\n").replace('\r', '\n')
    text = SCRIPT_STYLE_COMMENT_REGEX.replace(text, "")

    text = FENCED_CODE_REGEX.replace(text) { m ->
        val idx = codeTokens.size
        codeTokens.add(m.groupValues[1].trim())
        "\n$CODE_TOKEN_PREFIX$idx\u0000\n"
    }
    text = HTML_PRE_REGEX.replace(text) { m ->
        val idx = codeTokens.size
        val clean = decodeHtmlEntities(HTML_ANY_TAG_REGEX.replace(m.groupValues[1], "")).trim()
        codeTokens.add(clean)
        "\n$CODE_TOKEN_PREFIX$idx\u0000\n"
    }

    text = LINKED_IMG_HTML_REGEX.replace(text) { m ->
        val href = sanitizeHttpUrl(decodeHtmlEntities(m.groupValues[1]))
        val attrs = m.groupValues[2]
        val src = sanitizeHttpUrl(decodeHtmlEntities(HTML_ATTR_SRC_REGEX.find(attrs)?.groupValues?.get(1).orEmpty()))
        val alt = decodeHtmlEntities(HTML_ATTR_ALT_REGEX.find(attrs)?.groupValues?.get(1).orEmpty()).trim()
        registerMediaToken(mediaTokens, src, alt, href)
    }
    text = LINKED_IMG_MD_REGEX.replace(text) { m ->
        val alt = decodeHtmlEntities(m.groupValues[1]).trim()
        val src = sanitizeHttpUrl(decodeHtmlEntities(m.groupValues[2]))
        val href = sanitizeHttpUrl(decodeHtmlEntities(m.groupValues[3]))
        registerMediaToken(mediaTokens, src, alt, href)
    }
    text = STANDALONE_IMG_HTML_REGEX.replace(text) { m ->
        val attrs = m.groupValues[1]
        val src = sanitizeHttpUrl(decodeHtmlEntities(HTML_ATTR_SRC_REGEX.find(attrs)?.groupValues?.get(1).orEmpty()))
        val alt = decodeHtmlEntities(HTML_ATTR_ALT_REGEX.find(attrs)?.groupValues?.get(1).orEmpty()).trim()
        registerMediaToken(mediaTokens, src, alt, linkUrl = null)
    }
    text = STANDALONE_IMG_MD_REGEX.replace(text) { m ->
        val alt = decodeHtmlEntities(m.groupValues[1]).trim()
        val src = sanitizeHttpUrl(decodeHtmlEntities(m.groupValues[2]))
        registerMediaToken(mediaTokens, src, alt, linkUrl = null)
    }

    text = HTML_ANCHOR_REGEX.replace(text) { m ->
        val href = sanitizeHttpUrl(decodeHtmlEntities(m.groupValues[1]))
        val label = decodeHtmlEntities(HTML_ANY_TAG_REGEX.replace(m.groupValues[2], "")).trim()
        when {
            href != null && label.isNotBlank() -> "[$label]($href)"
            label.isNotBlank() -> label
            else -> ""
        }
    }

    text = INLINE_CODE_TAG_REGEX.replace(text) { m -> "`${decodeHtmlEntities(m.groupValues[1]).trim()}`" }
    text = INLINE_BOLD_TAG_REGEX.replace(text) { m -> "**${m.groupValues[1].trim()}**" }
    text = INLINE_ITALIC_TAG_REGEX.replace(text) { m -> "*${m.groupValues[1].trim()}*" }
    text = HTML_HEADING_OPEN_REGEX.replace(text) { m ->
        val level = m.groupValues[1].toIntOrNull()?.coerceIn(1, 4) ?: 2
        "\n${"#".repeat(level)} "
    }
    text = HTML_HEADING_CLOSE_REGEX.replace(text, "\n")
    text = HTML_LI_OPEN_REGEX.replace(text, "\n- ")
    text = HTML_QUOTE_OPEN_REGEX.replace(text, "\n> ")
    text = HTML_HR_REGEX.replace(text, "\n---\n")
    text = HTML_BREAK_REGEX.replace(text, "\n")
    text = HTML_BLOCK_END_REGEX.replace(text, "\n")
    text = HTML_ANY_TAG_REGEX.replace(text, "")
    text = decodeHtmlEntities(text)

    val rawBlocks = mutableListOf<RichTextBlock>()
    val pendingParagraph = StringBuilder()

    fun flushParagraph() {
        val content = pendingParagraph.toString().trim()
        pendingParagraph.setLength(0)
        if (content.isNotBlank()) {
            val spans = parseInlineSpans(content)
            if (spans.isNotEmpty()) rawBlocks.add(RichTextBlock.Paragraph(spans))
        }
    }

    for (rawLine in text.lines()) {
        val line = rawLine.trim()
        if (line.isEmpty()) {
            flushParagraph()
            continue
        }
        if (line.startsWith(CODE_TOKEN_PREFIX) && line.endsWith("\u0000")) {
            flushParagraph()
            val idx = line.removePrefix(CODE_TOKEN_PREFIX).removeSuffix("\u0000").toIntOrNull()
            val code = idx?.let { codeTokens.getOrNull(it) }.orEmpty()
            if (code.isNotBlank()) rawBlocks.add(RichTextBlock.CodeBlock(code))
            continue
        }
        if (line.startsWith(MEDIA_TOKEN_PREFIX) && line.endsWith("\u0000")) {
            flushParagraph()
            val idx = line.removePrefix(MEDIA_TOKEN_PREFIX).removeSuffix("\u0000").toIntOrNull()
            idx?.let { mediaTokens.getOrNull(it) }?.let { rawBlocks.add(it) }
            continue
        }
        if (MD_HR_REGEX.matches(line)) {
            flushParagraph()
            rawBlocks.add(RichTextBlock.Divider)
            continue
        }
        MD_HEADING_REGEX.matchEntire(line)?.let { m ->
            flushParagraph()
            val level = m.groupValues[1].length.coerceIn(1, 4)
            val spans = parseInlineSpans(m.groupValues[2].trim())
            if (spans.isNotEmpty()) rawBlocks.add(RichTextBlock.Heading(level, spans))
            return@let
        }?.also { continue }

        if (line.startsWith(">")) {
            flushParagraph()
            val quoteText = line.removePrefix(">").trim()
            val spans = parseInlineSpans(quoteText)
            if (spans.isNotEmpty()) rawBlocks.add(RichTextBlock.Quote(spans))
            continue
        }

        MD_BULLET_REGEX.matchEntire(line)?.let { m ->
            flushParagraph()
            val spans = parseInlineSpans(m.groupValues[1].trim())
            if (spans.isNotEmpty()) rawBlocks.add(RichTextBlock.BulletItem(spans))
            return@let
        }?.also { continue }

        if (pendingParagraph.isNotEmpty()) pendingParagraph.append(' ')
        pendingParagraph.append(line)
    }
    flushParagraph()

    // Merge consecutive LinkBadges into a single FlowRow block
    val merged = mutableListOf<RichTextBlock>()
    for (block in rawBlocks) {
        val last = merged.lastOrNull()
        if (block is RichTextBlock.LinkBadges && last is RichTextBlock.LinkBadges) {
            merged[merged.lastIndex] = RichTextBlock.LinkBadges(last.badges + block.badges)
        } else {
            merged.add(block)
        }
        if (merged.size >= maxBlocks) break
    }
    return merged
}

private fun registerMediaToken(
    tokens: MutableList<RichTextBlock>,
    src: String?,
    alt: String,
    linkUrl: String?
): String {
    if (src == null) return ""
    val block = if (isLikelyBadgeImage(src)) {
        if (linkUrl == null) return ""
        val label = alt.ifBlank { deriveDomainLabel(linkUrl) }
        RichTextBlock.LinkBadges(listOf(RichTextBadge(label = label, url = linkUrl)))
    } else {
        RichTextBlock.ImageBanner(imageUrl = src, alt = alt, linkUrl = linkUrl)
    }
    val idx = tokens.size
    tokens.add(block)
    return "\n$MEDIA_TOKEN_PREFIX$idx\u0000\n"
}

private fun isLikelyBadgeImage(url: String): Boolean {
    val lower = url.lowercase()
    return lower.contains(".svg") ||
        lower.contains("wsrv.nl/") ||
        lower.contains("shields.io") ||
        lower.contains("badgen.net") ||
        lower.contains("devins-badges")
}

private fun deriveDomainLabel(url: String): String {
    val host = url.substringAfter("://").substringBefore('/').substringBefore('?').removePrefix("www.")
    return host.ifBlank { "Link" }
}

private fun sanitizeHttpUrl(url: String): String? {
    val clean = url.trim()
    return clean.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }
}

internal fun parseInlineSpans(input: String): List<RichTextSpan> {
    if (input.isBlank()) return emptyList()
    val spans = mutableListOf<RichTextSpan>()
    var cursor = 0
    for (m in INLINE_TOKEN_REGEX.findAll(input)) {
        if (m.range.first > cursor) {
            spans.add(RichTextSpan(text = input.substring(cursor, m.range.first)))
        }
        when {
            m.groupValues[1].isNotEmpty() -> spans.add(RichTextSpan(text = m.groupValues[1], code = true))
            m.groupValues[2].isNotEmpty() -> spans.add(
                RichTextSpan(text = m.groupValues[2], linkUrl = sanitizeHttpUrl(m.groupValues[3]))
            )
            m.groupValues[4].isNotEmpty() -> spans.add(RichTextSpan(text = m.groupValues[4], bold = true))
            m.groupValues[5].isNotEmpty() -> spans.add(RichTextSpan(text = m.groupValues[5], bold = true))
            m.groupValues[6].isNotEmpty() -> spans.add(RichTextSpan(text = m.groupValues[6], italic = true))
        }
        cursor = m.range.last + 1
    }
    if (cursor < input.length) {
        spans.add(RichTextSpan(text = input.substring(cursor)))
    }
    return spans
}

internal fun decodeHtmlEntities(input: String): String {
    if (!input.contains('&')) return input
    val named = input
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&nbsp;", " ")
    return NUMERIC_ENTITY_REGEX.replace(named) { m ->
        val raw = m.groupValues[1]
        val code = if (raw.startsWith("x", ignoreCase = true)) {
            raw.substring(1).toIntOrNull(16)
        } else {
            raw.toIntOrNull(10)
        }
        if (code != null && code in 32..0x10FFFF) {
            String(Character.toChars(code))
        } else {
            m.value
        }
    }
}
