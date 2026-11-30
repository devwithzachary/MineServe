package com.devwithzachary.mineserve.designsystem.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import com.devwithzachary.mineserve.designsystem.theme.MineServePalette

object CodeSyntaxHighlighter {
    val ColorKey = MineServePalette.SyntaxKey
    val ColorString = MineServePalette.SyntaxString
    val ColorNumberBool = MineServePalette.SyntaxNumberBool
    val ColorComment = MineServePalette.SyntaxComment
    val ColorHeader = MineServePalette.SyntaxHeader
    val ColorDelimiter = MineServePalette.SyntaxDelimiter
    val ColorDefault = MineServePalette.SyntaxDefault

    private val JSON_KEY_REGEX = Regex("\"([^\"]+)\"\\s*:")
    private val JSON_STRING_VAL_REGEX = Regex(":\\s*\"([^\"]*)\"")
    private val JSON_NUM_BOOL_REGEX = Regex(":\\s*(-?\\d+(\\.\\d+)?|true|false|null)")
    private val JSON_BRACKET_REGEX = Regex("[{}\\[\\],]")

    fun languageLabel(extension: String): String = when (extension.lowercase()) {
        "yml", "yaml" -> "YAML"
        "json", "mcmeta" -> "JSON"
        "properties", "cfg", "conf", "ini" -> "PROPERTIES"
        "toml" -> "TOML"
        else -> "TEXT"
    }

    fun highlight(text: String, extension: String): AnnotatedString {
        if (text.isEmpty()) return AnnotatedString("")
        return when (extension.lowercase()) {
            "yml", "yaml" -> highlightYaml(text)
            "json", "mcmeta" -> highlightJson(text)
            "properties", "cfg", "conf", "ini" -> highlightProperties(text)
            "toml" -> highlightToml(text)
            else -> highlightGeneric(text)
        }
    }

    fun findMatches(text: String, query: String): List<IntRange> {
        if (query.isBlank() || text.isEmpty()) return emptyList()
        val matches = mutableListOf<IntRange>()
        var index = text.indexOf(query, ignoreCase = true)
        while (index >= 0) {
            matches.add(index until (index + query.length))
            index = text.indexOf(query, index + query.length, ignoreCase = true)
        }
        return matches
    }

    fun highlightWithSearch(
        text: String,
        extension: String,
        searchQuery: String,
        currentMatchIndex: Int
    ): AnnotatedString {
        val base = highlight(text, extension)
        val matches = findMatches(text, searchQuery)
        if (matches.isEmpty()) return base
        return buildAnnotatedString {
            append(base)
            matches.forEachIndexed { idx, range ->
                val bg = if (idx == currentMatchIndex) {
                    MineServePalette.SyntaxMatchActiveBg
                } else {
                    MineServePalette.SyntaxMatchBg
                }
                addStyle(
                    SpanStyle(background = bg, color = MineServePalette.SyntaxMatchFg),
                    range.first,
                    range.last + 1
                )
            }
        }
    }

    fun replaceMatch(text: String, match: IntRange, replacement: String): String {
        if (match.first < 0 || match.last >= text.length || match.first > match.last) return text
        return text.replaceRange(match.first, match.last + 1, replacement)
    }

    fun replaceAll(text: String, query: String, replacement: String): Pair<String, Int> {
        val matches = findMatches(text, query)
        if (matches.isEmpty()) return text to 0
        val out = StringBuilder(text.length)
        var cursor = 0
        for (range in matches) {
            out.append(text, cursor, range.first)
            out.append(replacement)
            cursor = range.last + 1
        }
        out.append(text, cursor, text.length)
        return out.toString() to matches.size
    }

    private fun highlightYaml(text: String): AnnotatedString = buildAnnotatedString {
        append(text)
        var offset = 0
        for (line in text.lines()) {
            val trimmed = line.trimStart()
            if (trimmed.startsWith("#")) {
                addStyle(SpanStyle(color = ColorComment, fontStyle = FontStyle.Italic), offset, offset + line.length)
            } else {
                val hashIndex = line.indexOf('#')
                val activeLen = if (hashIndex >= 0) hashIndex else line.length
                if (hashIndex >= 0) {
                    addStyle(SpanStyle(color = ColorComment, fontStyle = FontStyle.Italic), offset + hashIndex, offset + line.length)
                }
                val colonIndex = line.indexOf(':')
                if (colonIndex in 0 until activeLen) {
                    val keyStart = line.indexOfFirst { !it.isWhitespace() && it != '-' }
                    if (keyStart in 0..colonIndex) {
                        addStyle(SpanStyle(color = ColorKey), offset + keyStart, offset + colonIndex)
                    }
                    addStyle(SpanStyle(color = ColorDelimiter), offset + colonIndex, offset + colonIndex + 1)
                    val valStart = colonIndex + 1
                    if (valStart < activeLen) {
                        val valueText = line.substring(valStart, activeLen).trim()
                        if (valueText.isNotBlank()) {
                            val idx = line.indexOf(valueText, valStart)
                            if (idx >= 0) {
                                val style = if (valueText.equals("true", true) || valueText.equals("false", true) || valueText.toDoubleOrNull() != null) {
                                    SpanStyle(color = ColorNumberBool)
                                } else {
                                    SpanStyle(color = ColorString)
                                }
                                addStyle(style, offset + idx, offset + idx + valueText.length)
                            }
                        }
                    }
                } else if (trimmed.startsWith("-")) {
                    val bulletIndex = line.indexOf('-')
                    if (bulletIndex >= 0) {
                        addStyle(SpanStyle(color = ColorDelimiter), offset + bulletIndex, offset + bulletIndex + 1)
                    }
                }
            }
            offset += line.length + 1
        }
    }

    private fun highlightJson(text: String): AnnotatedString = buildAnnotatedString {
        append(text)
        JSON_KEY_REGEX.findAll(text).forEach { m ->
            m.groups[1]?.range?.let { addStyle(SpanStyle(color = ColorKey), it.first, it.last + 1) }
        }
        JSON_STRING_VAL_REGEX.findAll(text).forEach { m ->
            m.groups[1]?.range?.let { addStyle(SpanStyle(color = ColorString), it.first, it.last + 1) }
        }
        JSON_NUM_BOOL_REGEX.findAll(text).forEach { m ->
            m.groups[1]?.range?.let { addStyle(SpanStyle(color = ColorNumberBool), it.first, it.last + 1) }
        }
        JSON_BRACKET_REGEX.findAll(text).forEach { m ->
            addStyle(SpanStyle(color = ColorDelimiter), m.range.first, m.range.last + 1)
        }
    }

    private fun highlightProperties(text: String): AnnotatedString = buildAnnotatedString {
        append(text)
        var offset = 0
        for (line in text.lines()) {
            val trimmed = line.trimStart()
            if (trimmed.startsWith("#") || trimmed.startsWith("!")) {
                addStyle(SpanStyle(color = ColorComment, fontStyle = FontStyle.Italic), offset, offset + line.length)
            } else {
                val eqIndex = line.indexOfAny(charArrayOf('=', ':'))
                if (eqIndex >= 0) {
                    highlightKeyEqualsValue(line, offset, eqIndex)
                }
            }
            offset += line.length + 1
        }
    }

    private fun highlightToml(text: String): AnnotatedString = buildAnnotatedString {
        append(text)
        var offset = 0
        for (line in text.lines()) {
            val trimmed = line.trimStart()
            if (trimmed.startsWith("#")) {
                addStyle(SpanStyle(color = ColorComment, fontStyle = FontStyle.Italic), offset, offset + line.length)
            } else if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                addStyle(SpanStyle(color = ColorHeader), offset, offset + line.length)
            } else {
                val eqIndex = line.indexOf('=')
                if (eqIndex >= 0) {
                    highlightKeyEqualsValue(line, offset, eqIndex)
                }
            }
            offset += line.length + 1
        }
    }

    private fun AnnotatedString.Builder.highlightKeyEqualsValue(line: String, offset: Int, eqIndex: Int) {
        val keyStart = line.indexOfFirst { !it.isWhitespace() }
        if (keyStart in 0..eqIndex) {
            addStyle(SpanStyle(color = ColorKey), offset + keyStart, offset + eqIndex)
        }
        addStyle(SpanStyle(color = ColorDelimiter), offset + eqIndex, offset + eqIndex + 1)
        val valStart = eqIndex + 1
        if (valStart < line.length) {
            val valueText = line.substring(valStart).trim()
            val idx = line.indexOf(valueText, valStart)
            if (idx >= 0 && valueText.isNotBlank()) {
                val style = if (valueText.equals("true", true) || valueText.equals("false", true) || valueText.toDoubleOrNull() != null) {
                    SpanStyle(color = ColorNumberBool)
                } else {
                    SpanStyle(color = ColorString)
                }
                addStyle(style, offset + idx, offset + idx + valueText.length)
            }
        }
    }

    private fun highlightGeneric(text: String): AnnotatedString = buildAnnotatedString {
        append(text)
        addStyle(SpanStyle(color = ColorDefault), 0, text.length)
    }
}
