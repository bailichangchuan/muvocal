package com.muvocal.desktop.ui

import com.muvocal.app.data.MvLog
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.IntByReference

/**
 * Windows 原生窗口样式控制（JNA）：
 * - 按标题定位本进程创建的悬浮窗句柄；
 * - 为桌面歌词窗设置 WS_EX_TOOLWINDOW（不出现在任务栏/Alt+Tab）与 WS_EX_NOACTIVATE（不抢焦点）；
 * - 锁定（鼠标穿透）时追加 WS_EX_TRANSPARENT，让点击落到桌面其他窗口，不影响桌面正常使用。
 */
object WindowsOverlay {
    private const val WS_EX_TRANSPARENT = 0x20
    private const val WS_EX_TOOLWINDOW = 0x80
    private const val WS_EX_NOACTIVATE = 0x08000000
    private const val SWP_FLAGS = WinUser.SWP_NOMOVE or WinUser.SWP_NOSIZE or WinUser.SWP_NOZORDER or
        WinUser.SWP_FRAMECHANGED or WinUser.SWP_NOACTIVATE

    private fun currentPid(): Int = runCatching { ProcessHandle.current().pid().toInt() }.getOrDefault(-1)

    /** 在本进程的可见顶层窗口中按精确标题查找 HWND。 */
    fun findWindowByTitle(title: String): Long? {
        val pid = currentPid()
        if (pid < 0) return null
        var found: Long? = null
        runCatching {
            User32.INSTANCE.EnumWindows(WinUser.WNDENUMPROC { hwnd, _ ->
                if (found != null) return@WNDENUMPROC false
                val pidRef = IntByReference()
                User32.INSTANCE.GetWindowThreadProcessId(hwnd, pidRef)
                if (pidRef.value != pid) return@WNDENUMPROC true
                if (!User32.INSTANCE.IsWindowVisible(hwnd)) return@WNDENUMPROC true
                val len = User32.INSTANCE.GetWindowTextLength(hwnd)
                if (len <= 0) return@WNDENUMPROC true
                val buf = CharArray(len + 1)
                User32.INSTANCE.GetWindowText(hwnd, buf, buf.size)
                if (String(buf, 0, len) == title) {
                    found = Pointer.nativeValue(hwnd.pointer)
                    return@WNDENUMPROC false
                }
                true
            }, null)
        }.onFailure { MvLog.w("WindowsOverlay", "findWindowByTitle 失败", it) }
        return found
    }

    /** 等待窗口创建（窗口在首帧后才完全注册）。 */
    fun waitForWindow(title: String, timeoutMs: Long): Long? {
        val deadline = System.currentTimeMillis() + timeoutMs
        var hwnd = findWindowByTitle(title)
        while (hwnd == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(100)
            hwnd = findWindowByTitle(title)
        }
        MvLog.i("WindowsOverlay", "waitForWindow($title) -> ${hwnd?.let { "0x" + java.lang.Long.toHexString(it) } ?: "null"}")
        return hwnd
    }

    /** 应用悬浮窗扩展样式：永驻 TOOLWINDOW/NOACTIVATE，locked 时追加 TRANSPARENT 实现鼠标穿透。 */
    fun applyLyricsOverlay(hwndValue: Long, locked: Boolean) {
        if (hwndValue == 0L) return
        runCatching {
            val user32 = User32.INSTANCE
            val hwnd = WinDef.HWND(Pointer(hwndValue))
            val current = user32.GetWindowLongPtr(hwnd, WinUser.GWL_EXSTYLE).toLong()
            var target = current or WS_EX_TOOLWINDOW.toLong() or WS_EX_NOACTIVATE.toLong()
            target = if (locked) {
                target or WS_EX_TRANSPARENT.toLong()
            } else {
                target and WS_EX_TRANSPARENT.toLong().inv()
            }
            if (target != current) {
                user32.SetWindowLongPtr(hwnd, WinUser.GWL_EXSTYLE, Pointer(target))
            }
            user32.SetWindowPos(hwnd, null, 0, 0, 0, 0, SWP_FLAGS)
            val after = user32.GetWindowLongPtr(hwnd, WinUser.GWL_EXSTYLE).toLong()
            MvLog.i("WindowsOverlay", "applyLyricsOverlay locked=$locked exStyle=0x${java.lang.Long.toHexString(current)} -> 0x${java.lang.Long.toHexString(after)}")
        }.onFailure { MvLog.w("WindowsOverlay", "applyLyricsOverlay 失败", it) }
    }

    fun exStyle(hwndValue: Long): Long {
        if (hwndValue == 0L) return 0L
        return runCatching {
            User32.INSTANCE.GetWindowLongPtr(WinDef.HWND(Pointer(hwndValue)), WinUser.GWL_EXSTYLE).toLong()
        }.getOrDefault(0L)
    }

    // ---------------- 系统空闲时间（屏保自动触发） ----------------

    @Structure.FieldOrder("cbSize", "dwTime")
    open class LastInputInfo : Structure() {
        @JvmField
        var cbSize: Int = size()

        @JvmField
        var dwTime: Int = 0
    }

    private interface IdleUser32 : Library {
        fun GetLastInputInfo(plii: LastInputInfo): Boolean
    }

    private interface IdleKernel32 : Library {
        fun GetTickCount(): Int
    }

    private val idleUser32: IdleUser32? by lazy {
        runCatching { Native.load("user32", IdleUser32::class.java) }.getOrNull()
    }
    private val idleKernel32: IdleKernel32? by lazy {
        runCatching { Native.load("kernel32", IdleKernel32::class.java) }.getOrNull()
    }

    /** 返回系统级最后一次鼠标/键盘输入至今的毫秒数（非 Windows 或调用失败返回 0）。 */
    fun idleMillis(): Long {
        val api = idleUser32 ?: return 0L
        val kernel = idleKernel32 ?: return 0L
        return runCatching {
            val info = LastInputInfo()
            if (!api.GetLastInputInfo(info)) return 0L
            val elapsed = kernel.GetTickCount().toLong() - info.dwTime.toLong()
            elapsed and 0xFFFFFFFFL
        }.getOrDefault(0L)
    }
}
