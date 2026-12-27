package com.muvocal.desktop

import com.muvocal.app.data.MvLog
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg

/**
 * 应用自带卸载入口：在 Windows 注册表中定位本应用（MuVocal）的安装记录，
 * 调用系统自带卸载程序（MsiExec / 卸载命令行）完成卸载。
 */
object Uninstaller {
    data class InstalledProduct(
        val displayName: String,
        val productCode: String?,
        val uninstallString: String?,
        val installLocation: String?,
    )

    sealed interface UninstallResult {
        data class Launched(val productName: String) : UninstallResult
        data object NotInstalled : UninstallResult
        data class Failed(val reason: String) : UninstallResult
    }

    private val UNINSTALL_SUBKEYS = listOf(
        "Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall",
        "Software\\WOW6432Node\\Microsoft\\Windows\\CurrentVersion\\Uninstall",
    )
    private val GUID_REGEX = Regex("\\{[0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{12}\\}")

    private fun isWindows(): Boolean =
        System.getProperty("os.name").orEmpty().lowercase().contains("win")

    /** 查找当前已安装的 MuVocal（仅匹配本应用，避免误匹配名称相近的其他程序）。 */
    fun findInstalledProduct(): InstalledProduct? {
        if (!isWindows()) return null
        for (root in listOf(WinReg.HKEY_LOCAL_MACHINE, WinReg.HKEY_CURRENT_USER)) {
            for (base in UNINSTALL_SUBKEYS) {
                val keys = runCatching { Advapi32Util.registryGetKeys(root, base) }.getOrNull() ?: continue
                for (key in keys) {
                    val path = "$base\\$key"
                    val values = runCatching { Advapi32Util.registryGetValues(root, path) }.getOrNull() ?: continue
                    val display = (values["DisplayName"] as? String)?.trim().orEmpty()
                    if (!display.equals("MuVocal", ignoreCase = true)) continue
                    val uninstall = values["UninstallString"] as? String
                    val location = values["InstallLocation"] as? String
                    val code = GUID_REGEX.find(key)?.value?.uppercase()
                        ?: uninstall?.let { GUID_REGEX.find(it)?.value?.uppercase() }
                    return InstalledProduct(display, code, uninstall, location)
                }
            }
        }
        return null
    }

    /** 启动系统卸载程序（不阻塞等待）。 */
    fun launchUninstall(): UninstallResult {
        val product = findInstalledProduct() ?: return UninstallResult.NotInstalled
        return try {
            val code = product.productCode
            if (code != null) {
                // /passive：显示卸载进度窗口但不需要用户确认；/norestart 避免卸载后自动重启
                ProcessBuilder("msiexec.exe", "/x", code, "/passive", "/norestart").start()
            } else {
                val command = product.uninstallString?.takeIf { it.isNotBlank() }
                    ?: return UninstallResult.Failed("未找到系统卸载命令")
                ProcessBuilder(splitCommand(command)).start()
            }
            MvLog.i("Uninstaller", "已启动系统卸载程序：${product.displayName} ($code)")
            UninstallResult.Launched(product.displayName)
        } catch (t: Throwable) {
            MvLog.w("Uninstaller", "启动系统卸载程序失败", t)
            UninstallResult.Failed(t.message ?: "无法启动卸载程序")
        }
    }

    private fun splitCommand(command: String): List<String> {
        val result = ArrayList<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in command) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch.isWhitespace() && !inQuotes -> {
                    if (current.isNotEmpty()) {
                        result.add(current.toString())
                        current.clear()
                    }
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotEmpty()) result.add(current.toString())
        return result
    }
}
