package com.adoktl.platform.desktop.ui

import com.adoktl.util.DebugLog
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import org.lwjgl.util.nfd.NFDFilterItem
import org.lwjgl.util.nfd.NativeFileDialog
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities

/**
 * Opens the modern OS-native file picker via LWJGL Native File Dialog Extended
 * (Windows IFileOpenDialog, Linux XDG Portal/GTK3), falling back to AWT
 * FileDialog without a FilenameFilter hook if NFD is unavailable.
 *
 * macOS is the exception: NFD creates NSOpenPanel on the calling thread, which is
 * not the AppKit main thread, and AppKit aborts the process with
 * NSInternalInconsistencyException. AWT FileDialog is dispatched to the main
 * thread by the JDK, so macOS always uses it.
 */
object NativeFilePicker {

    data class PickerLabels(
        val selectLevelTitle: String = "Select Level (.adofai / .zip / .ilytx)",
        val filterAll: String = "Charts & Packages (*.adofai, *.zip, *.ilytx)",
        val filterAdofai: String = "ADOFAI Chart (*.adofai)",
        val filterZip: String = "ZIP Archive (*.zip)",
        val filterIlytx: String = "Compressed Chart Package (*.ilytx)",
        val selectResourceTitle: String = "Select .adoktl.xz Resource File",
        val filterResource: String = "ADOKTL Resource Files (*.adoktl.xz)"
    )

    @Volatile
    var labels: PickerLabels = PickerLabels()

    private val picking = AtomicBoolean(false)

    @Volatile
    private var lastDirectory: String? = null

    private val isMac = System.getProperty("os.name")
        ?.contains("Mac", ignoreCase = true) == true

    fun pickAdofaiFile(
        onSelected: (File) -> Unit,
        onCancelled: () -> Unit = {}
    ) {
        if (!picking.compareAndSet(false, true)) return

        Thread({
            try {
                val chosen = if (isMac) {
                    openWithAwtFallback(lastDirectory)
                } else {
                    try {
                        openWithNfd(lastDirectory)
                    } catch (t: Throwable) {
                        DebugLog.log("NFD picker unavailable, falling back to AWT FileDialog: ${t.message}")
                        openWithAwtFallback(lastDirectory)
                    }
                }

                if (chosen != null) {
                    lastDirectory = chosen.parentFile?.absolutePath
                    SwingUtilities.invokeLater { onSelected(chosen) }
                } else {
                    SwingUtilities.invokeLater { onCancelled() }
                }
            } finally {
                picking.set(false)
            }
        }, "ADOKTL-FilePicker").apply {
            isDaemon = true
            start()
        }
    }

    fun pickResourcePackFile(
        onSelected: (File) -> Unit,
        onCancelled: () -> Unit = {}
    ) {
        if (!picking.compareAndSet(false, true)) return

        Thread({
            try {
                val chosen = if (isMac) {
                    openResourceWithAwtFallback(lastDirectory)
                } else {
                    try {
                        openResourceWithNfd(lastDirectory)
                    } catch (t: Throwable) {
                        DebugLog.log("NFD picker unavailable, falling back to AWT FileDialog: ${t.message}")
                        openResourceWithAwtFallback(lastDirectory)
                    }
                }

                if (chosen != null) {
                    lastDirectory = chosen.parentFile?.absolutePath
                    SwingUtilities.invokeLater { onSelected(chosen) }
                } else {
                    SwingUtilities.invokeLater { onCancelled() }
                }
            } finally {
                picking.set(false)
            }
        }, "ADOKTL-ResourcePicker").apply {
            isDaemon = true
            start()
        }
    }

    private fun openResourceWithNfd(defaultDir: String?): File? {
        if (NativeFileDialog.NFD_Init() != NativeFileDialog.NFD_OKAY) {
            error("NFD_Init failed: ${NativeFileDialog.NFD_GetError()}")
        }
        try {
            MemoryStack.stackPush().use { stack ->
                val filters = NFDFilterItem.malloc(1, stack)
                filters.get(0)
                    .name(stack.UTF8(labels.filterResource))
                    .spec(stack.UTF8("xz"))
                val outPath = stack.mallocPointer(1)
                val defaultPathBuf = defaultDir
                    ?.takeIf { File(it).isDirectory }
                    ?.let { stack.UTF8(it) }
                val res = NativeFileDialog.NFD_OpenDialog(outPath, filters, defaultPathBuf)
                return when (res) {
                    NativeFileDialog.NFD_OKAY -> {
                        val ptr = outPath.get(0)
                        val path = MemoryUtil.memUTF8(ptr)
                        NativeFileDialog.NFD_FreePath(ptr)
                        File(path)
                    }
                    NativeFileDialog.NFD_CANCEL -> null
                    else -> error("NFD_OpenDialog failed: ${NativeFileDialog.NFD_GetError()}")
                }
            }
        } finally {
            NativeFileDialog.NFD_Quit()
        }
    }

    private fun openResourceWithAwtFallback(defaultDir: String?): File? {
        val dialog = FileDialog(null as Frame?, labels.selectResourceTitle, FileDialog.LOAD)
        if (!defaultDir.isNullOrBlank() && File(defaultDir).isDirectory) {
            dialog.directory = defaultDir
        }
        dialog.isVisible = true
        val dir = dialog.directory ?: return null
        val file = dialog.file ?: return null
        return File(dir, file).takeIf { it.isFile }
    }

    private fun openWithNfd(defaultDir: String?): File? {
        if (NativeFileDialog.NFD_Init() != NativeFileDialog.NFD_OKAY) {
            error("NFD_Init failed: ${NativeFileDialog.NFD_GetError()}")
        }
        try {
            MemoryStack.stackPush().use { stack ->
                val filters = NFDFilterItem.malloc(4, stack)
                filters.get(0)
                    .name(stack.UTF8(labels.filterAll))
                    .spec(stack.UTF8("adofai,zip,ilytx"))
                filters.get(1)
                    .name(stack.UTF8(labels.filterAdofai))
                    .spec(stack.UTF8("adofai"))
                filters.get(2)
                    .name(stack.UTF8(labels.filterZip))
                    .spec(stack.UTF8("zip"))
                filters.get(3)
                    .name(stack.UTF8(labels.filterIlytx))
                    .spec(stack.UTF8("ilytx"))

                val outPath = stack.mallocPointer(1)
                val defaultPathBuf = defaultDir
                    ?.takeIf { File(it).isDirectory }
                    ?.let { stack.UTF8(it) }
                val res = NativeFileDialog.NFD_OpenDialog(outPath, filters, defaultPathBuf)
                return when (res) {
                    NativeFileDialog.NFD_OKAY -> {
                        val ptr = outPath.get(0)
                        val path = MemoryUtil.memUTF8(ptr)
                        NativeFileDialog.NFD_FreePath(ptr)
                        File(path)
                    }
                    NativeFileDialog.NFD_CANCEL -> null
                    else -> error("NFD_OpenDialog failed: ${NativeFileDialog.NFD_GetError()}")
                }
            }
        } finally {
            NativeFileDialog.NFD_Quit()
        }
    }

    private fun openWithAwtFallback(defaultDir: String?): File? {
        val dialog = FileDialog(null as Frame?, labels.selectLevelTitle, FileDialog.LOAD)
        if (!defaultDir.isNullOrBlank() && File(defaultDir).isDirectory) {
            dialog.directory = defaultDir
        }
        // macOS treats the wildcard string as a default file name, so only set it elsewhere.
        if (!isMac) {
            dialog.file = "*.adofai;*.zip;*.ilytx"
        }
        dialog.isVisible = true
        val fileName = dialog.file ?: return null
        val dir = dialog.directory ?: return File(fileName)
        return File(dir, fileName)
    }
}
