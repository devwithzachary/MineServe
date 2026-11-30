package com.devwithzachary.mineserve.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.devwithzachary.mineserve.designsystem.components.MinecraftConsoleFormatter
import com.devwithzachary.mineserve.designsystem.theme.MineServePalette
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MinecraftConsoleFormatterTest {

    @Test
    fun stripsSectionCodesAndAppliesColorsAndWeight() {
        val formatted = MinecraftConsoleFormatter.format("\u00A7a\u00A7lReady\u00A7r done")
        assertEquals("Ready done", formatted.text)
        assertTrue(formatted.spanStyles.any { it.item.color == MineServePalette.McGreen && it.item.fontWeight == FontWeight.Bold })
    }

    @Test
    fun parsesLegacyHexRgbSequences() {
        val formatted = MinecraftConsoleFormatter.format("\u00A7x\u00A71\u00A70\u00A7b\u00A79\u00A78\u00A71Hello")
        assertEquals("Hello", formatted.text)
        assertTrue(formatted.spanStyles.any { it.item.color == Color(0xFF10B981) })
    }

    @Test
    fun convertsAnsiSgrCodesWithoutLeavingEscapeSequences() {
        val formatted = MinecraftConsoleFormatter.format("\u001B[32mOK\u001B[0m")
        assertEquals("OK", formatted.text)
        assertFalse(formatted.text.contains('\u001B'))
        assertTrue(formatted.spanStyles.any { it.item.color == MineServePalette.McDarkGreen })
    }
}
