package com.muvocal.desktop.ui

import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import javax.swing.JFileChooser

/** Windows 原生文件对话框封装：文件选择/保存用 AWT FileDialog，目录选择用 JFileChooser。 */
object FileDialogs {
    fun pickDirectory(title: String, startDir: File? = null): File? {
        val chooser = JFileChooser(startDir?.takeIf { it.isDirectory }).apply {
            fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
            dialogTitle = title
            isAcceptAllFileFilterUsed = false
        }
        return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
    }

    fun pickFile(title: String, extensions: List<String>): File? {
        val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD)
        dialog.file = extensions.joinToString(";") { "*.$it" }
        dialog.isVisible = true
        val name = dialog.file ?: return null
        return File(dialog.directory ?: "", name)
    }

    fun saveFile(title: String, defaultName: String, extension: String): File? {
        val dialog = FileDialog(null as Frame?, title, FileDialog.SAVE)
        dialog.file = defaultName
        dialog.isVisible = true
        val name = dialog.file ?: return null
        val fileName = if (name.endsWith(".$extension", ignoreCase = true)) name else "$name.$extension"
        return File(dialog.directory ?: "", fileName)
    }
}
