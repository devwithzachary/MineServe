package com.devwithzachary.mineserve.designsystem.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class MineServeSharedComponentsTest {

    @Test
    fun `generateMacroId produces 8 lowercase hex characters`() {
        val hexRegex = Regex("^[0-9a-f]{8}$")
        val first = generateMacroId(Random(1))
        val second = generateMacroId(Random(2))

        assertTrue(hexRegex.matches(first))
        assertTrue(hexRegex.matches(second))
        assertNotEquals(first, second)
    }

    @Test
    fun `resolveWhatsNewIcon maps known keys and falls back to Terminal`() {
        assertEquals(Icons.Rounded.Palette, resolveWhatsNewIcon("palette"))
        assertEquals(Icons.Rounded.Security, resolveWhatsNewIcon("security"))
        assertEquals(Icons.Rounded.Dns, resolveWhatsNewIcon("web"))
        assertEquals(Icons.Rounded.Extension, resolveWhatsNewIcon("mods"))
        assertEquals(Icons.Rounded.Cloud, resolveWhatsNewIcon("cloud"))
        assertEquals(Icons.Rounded.Public, resolveWhatsNewIcon("map"))
        assertEquals(Icons.Rounded.Computer, resolveWhatsNewIcon("desktop"))
        assertEquals(Icons.Rounded.Terminal, resolveWhatsNewIcon("unknown_key"))
    }
}
