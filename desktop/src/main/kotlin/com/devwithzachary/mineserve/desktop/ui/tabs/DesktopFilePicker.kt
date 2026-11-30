package com.devwithzachary.mineserve.desktop.ui.tabs

import java.awt.FileDialog
import java.awt.Frame
import java.io.File

internal fun pickDesktopFile(title: String, extensionSuffix: String): File? {
    val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD)
    dialog.isVisible = true
    val dir = dialog.directory ?: return null
    val file = dialog.file ?: return null
    val picked = File(dir, file)
    return if (picked.exists() && picked.name.endsWith(extensionSuffix, ignoreCase = true)) picked else null
}

internal fun pickDesktopSaveFile(title: String, defaultFileName: String, extensionSuffix: String = ""): File? {
    val dialog = FileDialog(null as Frame?, title, FileDialog.SAVE)
    dialog.file = defaultFileName
    dialog.isVisible = true
    val dir = dialog.directory ?: return null
    val selected = dialog.file ?: return null
    val finalName = if (extensionSuffix.isNotBlank() && !selected.endsWith(extensionSuffix, ignoreCase = true)) {
        "$selected$extensionSuffix"
    } else {
        selected
    }
    return File(dir, finalName)
}

