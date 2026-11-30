package com.devwithzachary.mineserve.engine

import androidx.compose.ui.graphics.Color

data class TerminalTheme(
    val name: String,
    val defaultFg: Color,
    val defaultBg: Color,
    val cursorColor: Color,
    val selectionColor: Color = Color(0x6610B981),
    val ansiColors: List<Color>
) {
    companion object {
        val OBSIDIAN = TerminalTheme(
            name = "Obsidian Dark",
            defaultFg = Color(0xFFE2E8F0),
            defaultBg = Color(0xFF0F172A),
            cursorColor = Color(0xFF10B981), // Emerald accent
            selectionColor = Color(0x6610B981),
            ansiColors = listOf(
                Color(0xFF0F172A), // 0: Black
                Color(0xFFEF4444), // 1: Red
                Color(0xFF10B981), // 2: Green
                Color(0xFFF59E0B), // 3: Yellow
                Color(0xFF3B82F6), // 4: Blue
                Color(0xFFA855F7), // 5: Magenta
                Color(0xFF06B6D4), // 6: Cyan
                Color(0xFFE2E8F0), // 7: White
                Color(0xFF64748B), // 8: Bright Black
                Color(0xFFF87171), // 9: Bright Red
                Color(0xFF34D399), // 10: Bright Green
                Color(0xFFFBBF24), // 11: Bright Yellow
                Color(0xFF60A5FA), // 12: Bright Blue
                Color(0xFFC084FC), // 13: Bright Magenta
                Color(0xFF22D3EE), // 14: Bright Cyan
                Color(0xFFFFFFFF)  // 15: Bright White
            )
        )

        val DRACULA = TerminalTheme(
            name = "Dracula",
            defaultFg = Color(0xFFF8F8F2),
            defaultBg = Color(0xFF282A36),
            cursorColor = Color(0xFF50FA7B),
            selectionColor = Color(0x66BD93F9),
            ansiColors = listOf(
                Color(0xFF21222C), Color(0xFFFF5555), Color(0xFF50FA7B), Color(0xFFF1FA8C),
                Color(0xFFBD93F9), Color(0xFFFF79C6), Color(0xFF8BE9FD), Color(0xFFF8F8F2),
                Color(0xFF6272A4), Color(0xFFFF6E6E), Color(0xFF69FF94), Color(0xFFFFFFA5),
                Color(0xFFD6ACFF), Color(0xFFFF92DF), Color(0xFFA4FFFF), Color(0xFFFFFFFF)
            )
        )
    }
}

data class TerminalChar(
    val ch: Char = ' ',
    val fgColor: Color = Color(0xFFE0E0E0),
    val bgColor: Color = Color.Transparent,
    val bold: Boolean = false,
    val underline: Boolean = false,
    val reverse: Boolean = false
)

class TerminalEmulator(
    var cols: Int = 80,
    var rows: Int = 24,
    val maxScrollback: Int = 2000
) {
    private var primaryGrid = Array(rows) { Array(cols) { TerminalChar() } }
    private var primaryWrapped = BooleanArray(rows)
    private var altGrid = Array(rows) { Array(cols) { TerminalChar() } }
    var grid = primaryGrid
        private set

    val scrollback = ArrayDeque<Array<TerminalChar>>()
    private val scrollbackWrapped = ArrayDeque<Boolean>()
    var scrollOffset = 0
        private set

    fun scrollUp(lines: Int = 1) {
        if (scrollback.isNotEmpty()) {
            scrollOffset = (scrollOffset + lines).coerceIn(0, scrollback.size)
        }
    }

    fun scrollDown(lines: Int = 1) {
        scrollOffset = (scrollOffset - lines).coerceIn(0, scrollback.size)
    }

    fun scrollToBottom() {
        scrollOffset = 0
    }

    @Synchronized
    fun clearConsoleBuffer() {
        scrollback.clear()
        scrollbackWrapped.clear()
        scrollOffset = 0
        for (r in 0 until rows) {
            primaryGrid[r] = Array(cols) { TerminalChar() }
            altGrid[r] = Array(cols) { TerminalChar() }
            primaryWrapped[r] = false
        }
        cursorX = 0
        cursorY = 0
    }

    @Synchronized
    fun getRecentLines(maxLines: Int = 100): List<String> {
        val logicalLines = mutableListOf<String>()
        val currentLine = StringBuilder()

        fun processRow(row: Array<TerminalChar>, isWrapped: Boolean) {
            if (isWrapped) {
                for (cell in row) {
                    currentLine.append(cell.ch)
                }
            } else {
                var end = row.size - 1
                while (end >= 0 && row[end].ch == ' ') {
                    end--
                }
                for (i in 0..end) {
                    currentLine.append(row[i].ch)
                }
                logicalLines.add(currentLine.toString())
                currentLine.setLength(0)
            }
        }

        for (i in 0 until scrollback.size) {
            val row = scrollback[i]
            val wrapped = if (i < scrollbackWrapped.size) scrollbackWrapped[i] else false
            processRow(row, wrapped)
        }
        for (r in 0 until primaryGrid.size) {
            val row = primaryGrid[r]
            val wrapped = if (r < primaryWrapped.size) primaryWrapped[r] else false
            processRow(row, wrapped)
        }
        if (currentLine.isNotEmpty()) {
            logicalLines.add(currentLine.toString().trimEnd())
        }

        while (logicalLines.isNotEmpty() && logicalLines.last().isBlank()) {
            logicalLines.removeAt(logicalLines.size - 1)
        }
        return if (logicalLines.size > maxLines) logicalLines.takeLast(maxLines) else logicalLines
    }

    fun getRenderRow(r: Int): Array<TerminalChar> {
        if (scrollOffset == 0 || scrollback.isEmpty()) {
            return if (r < grid.size) grid[r] else Array(cols) { TerminalChar() }
        }
        val totalHistory = scrollback.size
        val targetIndex = (totalHistory + r) - scrollOffset
        return when {
            targetIndex < 0 -> Array(cols) { TerminalChar() }
            targetIndex < totalHistory -> scrollback[targetIndex]
            else -> {
                val gridIndex = targetIndex - totalHistory
                if (gridIndex < grid.size) grid[gridIndex] else Array(cols) { TerminalChar() }
            }
        }
    }

    var cursorX = 0
        private set
    var cursorY = 0
        private set
    var cursorVisible = true
        private set
    var appCursorKeys = false
        private set

    private var savedCursorX = 0
    private var savedCursorY = 0

    var scrollTop = 0
        private set
    var scrollBottom = rows - 1
        private set

    var theme: TerminalTheme = TerminalTheme.OBSIDIAN
        private set

    private var currentFg: Color = theme.defaultFg
    private var currentBg: Color = Color.Transparent
    private var isBold = false
    private var isUnderline = false
    private var isReverse = false
    private var inAltBuffer = false

    private enum class State { NORMAL, ESCAPE, CSI, OSC, CHARSET }
    private var state = State.NORMAL
    private val csiParams = StringBuilder()
    private val ansiColors = Array(16) { i -> theme.ansiColors.getOrElse(i) { Color.White } }

    @Synchronized
    fun resize(newCols: Int, newRows: Int) {
        if (newCols <= 0 || newRows <= 0) return
        if (newCols == cols && newRows == rows) return

        // Find last active row in primaryGrid so trailing blank screen rows aren't turned into history
        var lastActiveGridRow = -1
        for (r in primaryGrid.indices.reversed()) {
            val hasContent = primaryWrapped.getOrElse(r) { false } ||
                primaryGrid[r].any { it.ch != ' ' || it.bgColor != Color.Transparent }
            if (hasContent || (r == cursorY && cursorX > 0)) {
                lastActiveGridRow = r
                break
            }
        }

        // Reconstruct logical lines of TerminalChar cells
        val logicalLines = ArrayList<ArrayList<TerminalChar>>()
        var currentLine = ArrayList<TerminalChar>()

        fun appendRowToLogical(row: Array<TerminalChar>, isWrapped: Boolean) {
            if (isWrapped) {
                currentLine.ensureCapacity(currentLine.size + row.size)
                for (cell in row) {
                    currentLine.add(cell)
                }
            } else {
                var end = row.size - 1
                while (end >= 0 && row[end].ch == ' ' && row[end].bgColor == Color.Transparent) {
                    end--
                }
                for (i in 0..end) {
                    currentLine.add(row[i])
                }
                logicalLines.add(currentLine)
                currentLine = ArrayList()
            }
        }

        for (i in 0 until scrollback.size) {
            val row = scrollback[i]
            val wrapped = if (i < scrollbackWrapped.size) scrollbackWrapped[i] else false
            appendRowToLogical(row, wrapped)
        }
        if (lastActiveGridRow >= 0) {
            for (r in 0..lastActiveGridRow) {
                val row = primaryGrid[r]
                val wrapped = if (r < primaryWrapped.size) primaryWrapped[r] else false
                appendRowToLogical(row, wrapped)
            }
        }
        if (currentLine.isNotEmpty()) {
            logicalLines.add(currentLine)
        }

        // Reflow logical lines into newCols
        val reflowedRows = ArrayList<Pair<Array<TerminalChar>, Boolean>>()
        for (line in logicalLines) {
            if (line.isEmpty()) {
                reflowedRows.add(Array(newCols) { TerminalChar() } to false)
            } else {
                var offset = 0
                while (offset < line.size) {
                    val end = (offset + newCols).coerceAtMost(line.size)
                    val isMore = end < line.size
                    val rowArr = Array(newCols) { idx ->
                        val srcIdx = offset + idx
                        if (srcIdx < end) line[srcIdx] else TerminalChar()
                    }
                    reflowedRows.add(rowArr to isMore)
                    offset += newCols
                }
            }
        }

        cols = newCols
        rows = newRows

        scrollback.clear()
        scrollbackWrapped.clear()
        primaryGrid = Array(rows) { Array(cols) { TerminalChar() } }
        primaryWrapped = BooleanArray(rows)

        if (reflowedRows.isEmpty()) {
            cursorX = 0
            cursorY = 0
        } else if (reflowedRows.size <= rows) {
            for (r in reflowedRows.indices) {
                primaryGrid[r] = reflowedRows[r].first
                primaryWrapped[r] = reflowedRows[r].second
            }
            val lastLineLen = logicalLines.lastOrNull()?.size ?: 0
            val rem = lastLineLen % cols
            if (lastLineLen > 0 && rem == 0) {
                if (reflowedRows.size < rows) {
                    cursorY = reflowedRows.size
                    cursorX = 0
                } else {
                    cursorY = rows - 1
                    cursorX = cols - 1
                }
            } else {
                cursorY = (reflowedRows.size - 1).coerceIn(0, rows - 1)
                cursorX = rem.coerceIn(0, cols - 1)
            }
        } else {
            val gridStart = reflowedRows.size - rows
            val sbStart = (gridStart - maxScrollback).coerceAtLeast(0)
            for (i in sbStart until gridStart) {
                scrollback.addLast(reflowedRows[i].first)
                scrollbackWrapped.addLast(reflowedRows[i].second)
            }
            for (r in 0 until rows) {
                val pair = reflowedRows[gridStart + r]
                primaryGrid[r] = pair.first
                primaryWrapped[r] = pair.second
            }
            val lastLineLen = logicalLines.lastOrNull()?.size ?: 0
            val rem = lastLineLen % cols
            cursorY = rows - 1
            cursorX = if (lastLineLen > 0 && rem == 0) (cols - 1) else rem.coerceIn(0, cols - 1)
        }

        altGrid = Array(rows) { Array(cols) { TerminalChar() } }
        grid = if (inAltBuffer) altGrid else primaryGrid

        scrollTop = 0
        scrollBottom = rows - 1
        scrollOffset = scrollOffset.coerceIn(0, scrollback.size)
    }

    @Synchronized
    fun appendBytes(buffer: ByteArray, length: Int) {
        val text = String(buffer, 0, length, Charsets.UTF_8)
        for (ch in text) {
            processChar(ch)
        }
    }

    private fun processChar(ch: Char) {
        when (state) {
            State.NORMAL -> {
                when (ch) {
                    '\u001B' -> state = State.ESCAPE
                    '\r' -> {
                        cursorX = 0
                        if (!inAltBuffer && cursorY in 0 until rows) {
                            primaryWrapped[cursorY] = false
                        }
                    }
                    '\n' -> {
                        if (!inAltBuffer && cursorY in 0 until rows) {
                            primaryWrapped[cursorY] = false
                        }
                        lineFeed()
                    }
                    '\b' -> if (cursorX > 0) cursorX--
                    '\t' -> cursorX = (((cursorX / 8) + 1) * 8).coerceAtMost(cols - 1)
                    '\u0007' -> {}
                    else -> {
                        if (ch >= ' ') {
                            if (cursorX >= cols) {
                                if (!inAltBuffer && cursorY in 0 until rows) {
                                    primaryWrapped[cursorY] = true
                                }
                                cursorX = 0
                                lineFeed()
                            }
                            if (cursorY < rows && cursorX < cols) {
                                grid[cursorY][cursorX] = TerminalChar(
                                    ch = ch,
                                    fgColor = currentFg,
                                    bgColor = currentBg,
                                    bold = isBold,
                                    underline = isUnderline,
                                    reverse = isReverse
                                )
                                cursorX++
                            }
                        }
                    }
                }
            }
            State.ESCAPE -> {
                when (ch) {
                    '[' -> {
                        csiParams.clear()
                        state = State.CSI
                    }
                    ']' -> state = State.OSC
                    '(' -> state = State.CHARSET
                    '7' -> { savedCursorX = cursorX; savedCursorY = cursorY; state = State.NORMAL }
                    '8' -> { cursorX = savedCursorX.coerceIn(0, cols - 1); cursorY = savedCursorY.coerceIn(0, rows - 1); state = State.NORMAL }
                    'M' -> { reverseIndex(); state = State.NORMAL }
                    '=' -> { appCursorKeys = true; state = State.NORMAL }
                    '>' -> { appCursorKeys = false; state = State.NORMAL }
                    else -> state = State.NORMAL
                }
            }
            State.CSI -> {
                if (ch in '0'..'9' || ch == ';' || ch == '?' || ch == '>') {
                    csiParams.append(ch)
                } else {
                    executeCsi(ch)
                    state = State.NORMAL
                }
            }
            State.OSC -> {
                if (ch == '\u0007' || ch == '\u001B') {
                    state = State.NORMAL
                }
            }
            State.CHARSET -> {
                state = State.NORMAL
            }
        }
    }

    private fun lineFeed() {
        if (cursorY == scrollBottom) {
            scrollUpGrid()
        } else if (cursorY < rows - 1) {
            cursorY++
        }
    }

    private fun reverseIndex() {
        if (cursorY == scrollTop) {
            scrollDownGrid()
        } else if (cursorY > 0) {
            cursorY--
        }
    }

    private fun scrollUpGrid() {
        if (scrollTop == 0 && scrollBottom == rows - 1) {
            if (!inAltBuffer) {
                scrollback.addLast(grid[0].copyOf())
                scrollbackWrapped.addLast(primaryWrapped[0])
                if (scrollback.size > maxScrollback) {
                    scrollback.removeFirst()
                    if (scrollbackWrapped.isNotEmpty()) {
                        scrollbackWrapped.removeFirst()
                    }
                }
            }
        }
        for (r in scrollTop until scrollBottom) {
            grid[r] = grid[r + 1]
            if (!inAltBuffer) {
                primaryWrapped[r] = primaryWrapped[r + 1]
            }
        }
        grid[scrollBottom] = Array(cols) { TerminalChar() }
        if (!inAltBuffer) {
            primaryWrapped[scrollBottom] = false
        }
    }

    private fun scrollDownGrid() {
        for (r in scrollBottom downTo scrollTop + 1) {
            grid[r] = grid[r - 1]
            if (!inAltBuffer) {
                primaryWrapped[r] = primaryWrapped[r - 1]
            }
        }
        grid[scrollTop] = Array(cols) { TerminalChar() }
        if (!inAltBuffer) {
            primaryWrapped[scrollTop] = false
        }
    }

    private fun executeCsi(command: Char) {
        val raw = csiParams.toString()
        val isPrivate = raw.startsWith("?")
        val paramStr = if (isPrivate) raw.substring(1) else raw
        val parts = paramStr.split(';').mapNotNull { it.toIntOrNull() }

        when (command) {
            'A' -> { val n = parts.getOrElse(0) { 1 }.coerceAtLeast(1); cursorY = (cursorY - n).coerceAtLeast(scrollTop) }
            'B' -> { val n = parts.getOrElse(0) { 1 }.coerceAtLeast(1); cursorY = (cursorY + n).coerceAtMost(scrollBottom) }
            'C' -> { val n = parts.getOrElse(0) { 1 }.coerceAtLeast(1); cursorX = (cursorX + n).coerceAtMost(cols - 1) }
            'D' -> { val n = parts.getOrElse(0) { 1 }.coerceAtLeast(1); cursorX = (cursorX - n).coerceAtLeast(0) }
            'H', 'f' -> {
                val row = parts.getOrElse(0) { 1 } - 1
                val col = parts.getOrElse(1) { 1 } - 1
                cursorY = row.coerceIn(0, rows - 1)
                cursorX = col.coerceIn(0, cols - 1)
            }
            'J' -> {
                val mode = parts.getOrElse(0) { 0 }
                when (mode) {
                    0 -> {
                        for (c in cursorX until cols) grid[cursorY][c] = TerminalChar()
                        if (!inAltBuffer && cursorY in 0 until rows) primaryWrapped[cursorY] = false
                        for (r in cursorY + 1 until rows) {
                            grid[r] = Array(cols) { TerminalChar() }
                            if (!inAltBuffer) primaryWrapped[r] = false
                        }
                    }
                    1 -> {
                        for (r in 0 until cursorY) {
                            grid[r] = Array(cols) { TerminalChar() }
                            if (!inAltBuffer) primaryWrapped[r] = false
                        }
                        for (c in 0..cursorX) grid[cursorY][c] = TerminalChar()
                    }
                    2, 3 -> {
                        for (r in 0 until rows) {
                            grid[r] = Array(cols) { TerminalChar() }
                            if (!inAltBuffer) primaryWrapped[r] = false
                        }
                        if (mode == 3) {
                            scrollback.clear()
                            scrollbackWrapped.clear()
                        }
                    }
                }
            }
            'K' -> {
                val mode = parts.getOrElse(0) { 0 }
                when (mode) {
                    0 -> {
                        for (c in cursorX until cols) grid[cursorY][c] = TerminalChar()
                        if (!inAltBuffer && cursorY in 0 until rows) primaryWrapped[cursorY] = false
                    }
                    1 -> for (c in 0..cursorX) grid[cursorY][c] = TerminalChar()
                    2 -> {
                        grid[cursorY] = Array(cols) { TerminalChar() }
                        if (!inAltBuffer && cursorY in 0 until rows) primaryWrapped[cursorY] = false
                    }
                }
            }
            'm' -> {
                if (parts.isEmpty()) resetSgr()
                else {
                    var idx = 0
                    while (idx < parts.size) {
                        when (val code = parts[idx]) {
                            0 -> resetSgr()
                            1 -> isBold = true
                            4 -> isUnderline = true
                            7 -> isReverse = true
                            22 -> isBold = false
                            24 -> isUnderline = false
                            27 -> isReverse = false
                            in 30..37 -> currentFg = ansiColors[code - 30]
                            39 -> currentFg = theme.defaultFg
                            in 40..47 -> currentBg = ansiColors[code - 40]
                            49 -> currentBg = Color.Transparent
                            in 90..97 -> currentFg = ansiColors[code - 90 + 8]
                            in 100..107 -> currentBg = ansiColors[code - 100 + 8]
                            38 -> {
                                if (idx + 2 < parts.size && parts[idx + 1] == 5) {
                                    val colorIdx = parts[idx + 2]
                                    currentFg = get256Color(colorIdx)
                                    idx += 2
                                } else if (idx + 4 < parts.size && parts[idx + 1] == 2) {
                                    currentFg = Color(parts[idx + 2], parts[idx + 3], parts[idx + 4])
                                    idx += 4
                                }
                            }
                            48 -> {
                                if (idx + 2 < parts.size && parts[idx + 1] == 5) {
                                    val colorIdx = parts[idx + 2]
                                    currentBg = get256Color(colorIdx)
                                    idx += 2
                                } else if (idx + 4 < parts.size && parts[idx + 1] == 2) {
                                    currentBg = Color(parts[idx + 2], parts[idx + 3], parts[idx + 4])
                                    idx += 4
                                }
                            }
                        }
                        idx++
                    }
                }
            }
            'r' -> {
                val top = parts.getOrElse(0) { 1 } - 1
                val bottom = parts.getOrElse(1) { rows } - 1
                scrollTop = top.coerceIn(0, rows - 1)
                scrollBottom = bottom.coerceIn(scrollTop, rows - 1)
                cursorX = 0
                cursorY = 0
            }
            'h' -> {
                if (isPrivate) {
                    when (parts.getOrElse(0) { 0 }) {
                        25 -> cursorVisible = true
                        1049 -> {
                            inAltBuffer = true
                            grid = altGrid
                            cursorX = 0; cursorY = 0
                        }
                    }
                }
            }
            'l' -> {
                if (isPrivate) {
                    when (parts.getOrElse(0) { 0 }) {
                        25 -> cursorVisible = false
                        1049 -> {
                            inAltBuffer = false
                            grid = primaryGrid
                        }
                    }
                }
            }
        }
    }

    private fun resetSgr() {
        currentFg = theme.defaultFg
        currentBg = Color.Transparent
        isBold = false
        isUnderline = false
        isReverse = false
    }

    private fun get256Color(index: Int): Color {
        if (index in 0..15) return ansiColors[index]
        if (index in 16..231) {
            val i = index - 16
            val r = (i / 36) * 51
            val g = ((i % 36) / 6) * 51
            val b = (i % 6) * 51
            return Color(r, g, b)
        }
        if (index in 232..255) {
            val v = (index - 232) * 10 + 8
            return Color(v, v, v)
        }
        return theme.defaultFg
    }

    fun getWordAt(row: Int, col: Int): Pair<Int, Int> {
        if (rows == 0 || cols == 0) return Pair(0, 0)
        val r = row.coerceIn(0, rows - 1)
        val c = col.coerceIn(0, cols - 1)
        val rowChars = getRenderRow(r)
        val ch = rowChars.getOrNull(c)?.ch ?: ' '

        fun isWordChar(char: Char): Boolean =
            char.isLetterOrDigit() || char == '_' || char == '-' || char == '.' || char == '/' ||
                    char == '~' || char == ':' || char == '@' || char == '$' || char == '[' || char == ']'

        if (ch == ' ') {
            return Pair(c, c)
        }

        val isWord = isWordChar(ch)
        var startC = c
        while (startC > 0) {
            val prevChar = rowChars.getOrNull(startC - 1)?.ch ?: ' '
            if (isWord && isWordChar(prevChar)) {
                startC--
            } else if (!isWord && prevChar != ' ' && !isWordChar(prevChar)) {
                startC--
            } else {
                break
            }
        }

        var endC = c
        while (endC < cols - 1) {
            val nextChar = rowChars.getOrNull(endC + 1)?.ch ?: ' '
            if (isWord && isWordChar(nextChar)) {
                endC++
            } else if (!isWord && nextChar != ' ' && !isWordChar(nextChar)) {
                endC++
            } else {
                break
            }
        }

        return Pair(startC, endC)
    }

    fun getSelectedText(startRow: Int, startCol: Int, endRow: Int, endCol: Int): String {
        if (rows == 0 || cols == 0) return ""
        val sR = startRow.coerceIn(0, rows - 1)
        val sC = startCol.coerceIn(0, cols - 1)
        val eR = endRow.coerceIn(0, rows - 1)
        val eC = endCol.coerceIn(0, cols - 1)

        val startLinear = sR * cols + sC
        val endLinear = eR * cols + eC
        val (fromR, fromC) = if (startLinear <= endLinear) Pair(sR, sC) else Pair(eR, eC)
        val (toR, toC) = if (startLinear <= endLinear) Pair(eR, eC) else Pair(sR, sC)

        val sb = StringBuilder()
        for (r in fromR..toR) {
            val rowChars = getRenderRow(r)
            val c1 = if (r == fromR) fromC else 0
            val c2 = if (r == toR) toC else cols - 1

            val lineChars = CharArray(maxOf(0, c2 - c1 + 1))
            for (c in c1..c2) {
                lineChars[c - c1] = rowChars.getOrNull(c)?.ch ?: ' '
            }
            val lineStr = String(lineChars)
            if (r < toR) {
                sb.append(lineStr.trimEnd()).append("\n")
            } else {
                sb.append(lineStr)
            }
        }
        return sb.toString()
    }
}
