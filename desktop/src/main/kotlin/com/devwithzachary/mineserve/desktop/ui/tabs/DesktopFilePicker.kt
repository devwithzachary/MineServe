package com.devwithzachary.mineserve.desktop.ui.tabs

import com.devwithzachary.mineserve.desktop.DesktopPlatform
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.util.concurrent.TimeUnit
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.filechooser.FileNameExtensionFilter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class LinuxNativePickerKind {
    KDIALOG,
    ZENITY
}

private sealed class NativePickerOutcome {
    data class Selected(val file: File) : NativePickerOutcome()
    data object Cancelled : NativePickerOutcome()
    data object Unavailable : NativePickerOutcome()
}

internal suspend fun pickDesktopFileAsync(
    title: String,
    allowedExtensions: List<String> = emptyList(),
    enforceExtension: Boolean = false
): File? {
    val normalizedExts = normalizeExtensions(allowedExtensions)
    val picked = if (DesktopPlatform.isLinux) {
        withContext(Dispatchers.IO) {
            pickLinuxNative(
                title = title,
                isSave = false,
                defaultFileName = "",
                extensions = normalizedExts
            )
        }
    } else {
        pickAwtDialogOnEdt(title = title, isSave = false, defaultFileName = "")
    }
    if (picked == null || !picked.exists()) return null
    if (enforceExtension && normalizedExts.isNotEmpty()) {
        val matches = normalizedExts.any { ext -> picked.name.endsWith(ext, ignoreCase = true) }
        if (!matches) return null
    }
    return picked
}

internal suspend fun pickDesktopSaveFileAsync(
    title: String,
    defaultFileName: String,
    extensionSuffix: String = ""
): File? {
    val normalizedExts = normalizeExtensions(listOfNotNull(extensionSuffix.takeIf { it.isNotBlank() }))
    val picked = if (DesktopPlatform.isLinux) {
        withContext(Dispatchers.IO) {
            pickLinuxNative(
                title = title,
                isSave = true,
                defaultFileName = defaultFileName,
                extensions = normalizedExts
            )
        }
    } else {
        pickAwtDialogOnEdt(title = title, isSave = true, defaultFileName = defaultFileName)
    } ?: return null

    if (extensionSuffix.isNotBlank() && !picked.name.endsWith(extensionSuffix, ignoreCase = true)) {
        return File(picked.parentFile, "${picked.name}$extensionSuffix")
    }
    return picked
}

internal fun preferredLinuxPickers(xdgCurrentDesktop: String?): List<LinuxNativePickerKind> {
    val isKde = xdgCurrentDesktop.orEmpty().contains("KDE", ignoreCase = true)
    return if (isKde) {
        listOf(LinuxNativePickerKind.KDIALOG, LinuxNativePickerKind.ZENITY)
    } else {
        listOf(LinuxNativePickerKind.ZENITY, LinuxNativePickerKind.KDIALOG)
    }
}

internal fun buildKdialogCommand(
    executable: String,
    title: String,
    isSave: Boolean,
    startDir: String,
    defaultFileName: String,
    extensions: List<String>
): List<String> {
    val normalized = normalizeExtensions(extensions)
    val cmd = mutableListOf(executable, "--title", title)
    if (isSave) {
        val target = if (defaultFileName.isNotBlank()) joinPosixPath(startDir, defaultFileName) else startDir
        cmd.addAll(listOf("--getsavefilename", target))
    } else {
        cmd.addAll(listOf("--getopenfilename", startDir))
    }
    if (normalized.isNotEmpty()) {
        cmd.add(normalized.joinToString(" ") { "*$it" })
    }
    return cmd
}

internal fun buildZenityCommand(
    executable: String,
    title: String,
    isSave: Boolean,
    startDir: String,
    defaultFileName: String,
    extensions: List<String>
): List<String> {
    val normalized = normalizeExtensions(extensions)
    val cmd = mutableListOf(executable, "--file-selection", "--title=$title")
    if (isSave) {
        cmd.add("--save")
        val target = if (defaultFileName.isNotBlank()) joinPosixPath(startDir, defaultFileName) else startDir
        cmd.add("--filename=$target")
    } else if (startDir.isNotBlank()) {
        cmd.add("--filename=${startDir.trimEnd('/')}/")
    }
    if (normalized.isNotEmpty()) {
        val patterns = normalized.joinToString(" ") { "*$it" }
        cmd.add("--file-filter=Supported files | $patterns")
        cmd.add("--file-filter=All files | *")
    }
    return cmd
}

private fun joinPosixPath(startDir: String, fileName: String): String {
    val cleanFile = fileName.trimStart('/')
    if (startDir.isBlank()) return cleanFile
    return "${startDir.trimEnd('/')}/$cleanFile"
}

private fun normalizeExtensions(extensions: List<String>): List<String> {
    return extensions
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map { if (it.startsWith(".")) it else ".$it" }
        .distinct()
}

private fun defaultStartDir(): String {
    val home = System.getProperty("user.home").orEmpty()
    return File(home.ifBlank { "." }).takeIf { it.isDirectory }?.absolutePath ?: "."
}

private fun findExecutableInPath(name: String): String? {
    val pathEnv = System.getenv("PATH").orEmpty()
    if (pathEnv.isBlank()) return null
    for (dir in pathEnv.split(File.pathSeparatorChar)) {
        if (dir.isBlank()) continue
        val candidate = File(dir, name)
        if (candidate.isFile && candidate.canExecute()) {
            return candidate.absolutePath
        }
    }
    return null
}

private fun pickLinuxNative(
    title: String,
    isSave: Boolean,
    defaultFileName: String,
    extensions: List<String>
): File? {
    val startDir = defaultStartDir()
    val order = preferredLinuxPickers(System.getenv("XDG_CURRENT_DESKTOP"))
    for (kind in order) {
        val outcome = when (kind) {
            LinuxNativePickerKind.KDIALOG -> {
                val exe = findExecutableInPath("kdialog") ?: continue
                runNativePickerCommand(
                    buildKdialogCommand(exe, title, isSave, startDir, defaultFileName, extensions)
                )
            }
            LinuxNativePickerKind.ZENITY -> {
                val exe = findExecutableInPath("zenity") ?: continue
                runNativePickerCommand(
                    buildZenityCommand(exe, title, isSave, startDir, defaultFileName, extensions)
                )
            }
        }
        when (outcome) {
            is NativePickerOutcome.Selected -> return outcome.file
            NativePickerOutcome.Cancelled -> return null
            NativePickerOutcome.Unavailable -> continue
        }
    }
    return pickSwingFallbackBlocking(title, isSave, startDir, defaultFileName, extensions)
}

private fun runNativePickerCommand(command: List<String>): NativePickerOutcome {
    return try {
        val proc = ProcessBuilder(command)
            .redirectErrorStream(true)
            .start()
        val output = proc.inputStream.bufferedReader(Charsets.UTF_8).readText()
        if (!proc.waitFor(10, TimeUnit.MINUTES)) {
            proc.destroyForcibly()
            return NativePickerOutcome.Unavailable
        }
        when (proc.exitValue()) {
            0 -> {
                val selected = output.lineSequence()
                    .map { it.trim() }
                    .lastOrNull { it.isNotEmpty() && (it.startsWith("/") || File(it).isAbsolute) }
                    ?: return NativePickerOutcome.Cancelled
                NativePickerOutcome.Selected(File(selected))
            }
            1 -> NativePickerOutcome.Cancelled
            else -> NativePickerOutcome.Unavailable
        }
    } catch (_: Exception) {
        // Fall back to next Linux picker or Swing JFileChooser if native dialog binary fails.
        NativePickerOutcome.Unavailable
    }
}

private fun pickSwingFallbackBlocking(
    title: String,
    isSave: Boolean,
    startDir: String,
    defaultFileName: String,
    extensions: List<String>
): File? {
    var result: File? = null
    val task = Runnable {
        val chooser = JFileChooser(File(startDir)).apply {
            dialogTitle = title
            if (extensions.isNotEmpty()) {
                val rawExts = extensions.map { it.removePrefix(".") }.toTypedArray()
                fileFilter = FileNameExtensionFilter("Supported (${extensions.joinToString(", ")})", *rawExts)
            }
            if (isSave && defaultFileName.isNotBlank()) {
                selectedFile = File(startDir, defaultFileName)
            }
        }
        val status = if (isSave) chooser.showSaveDialog(null) else chooser.showOpenDialog(null)
        if (status == JFileChooser.APPROVE_OPTION) {
            result = chooser.selectedFile
        }
    }
    if (SwingUtilities.isEventDispatchThread()) {
        task.run()
    } else {
        SwingUtilities.invokeAndWait(task)
    }
    return result
}

private suspend fun pickAwtDialogOnEdt(
    title: String,
    isSave: Boolean,
    defaultFileName: String
): File? {
    val deferred = CompletableDeferred<File?>()
    SwingUtilities.invokeLater {
        try {
            val mode = if (isSave) FileDialog.SAVE else FileDialog.LOAD
            val dialog = FileDialog(null as Frame?, title, mode)
            if (isSave && defaultFileName.isNotBlank()) {
                dialog.file = defaultFileName
            }
            dialog.isVisible = true
            val dir = dialog.directory
            val file = dialog.file
            deferred.complete(if (dir != null && file != null) File(dir, file) else null)
        } catch (_: Exception) {
            deferred.complete(null)
        }
    }
    return deferred.await()
}
