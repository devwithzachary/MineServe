package com.devwithzachary.mineserve

import com.devwithzachary.mineserve.model.ConsoleMacro
import com.devwithzachary.mineserve.repository.ConsoleMacroStore
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ConsoleMacroStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun missingFileReturnsDefaults() {
        val store = ConsoleMacroStore(File(tempFolder.root, "macros.json"))
        assertEquals(ConsoleMacroStore.DEFAULT_MACROS, store.getMacros())
    }

    @Test
    fun saveMacrosPersistsSanitizesAndReloads() {
        val file = File(tempFolder.root, "macros.json")
        val writer = ConsoleMacroStore(file)
        val saved = writer.saveMacros(
            listOf(
                ConsoleMacro(id = "", label = "  Heal  ", command = "/effect give @a instant_health", autoExecute = true),
                ConsoleMacro(id = "bad", label = "   ", command = "/say empty", autoExecute = true)
            )
        )
        assertEquals(1, saved.size)
        assertEquals("Heal", saved[0].label)

        val reader = ConsoleMacroStore(file)
        assertEquals(saved, reader.getMacros())
    }

    @Test
    fun resetToDefaultsRestoresDefaultMacros() {
        val file = File(tempFolder.root, "macros.json")
        val store = ConsoleMacroStore(file)
        store.saveMacros(listOf(ConsoleMacro(id = "custom", label = "Ping", command = "/list", autoExecute = true)))
        val reset = store.resetToDefaults()
        assertEquals(ConsoleMacroStore.DEFAULT_MACROS, reset)
        assertEquals(ConsoleMacroStore.DEFAULT_MACROS, store.getMacros())
    }
}
