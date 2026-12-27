package com.muvocal.desktop.playback

import com.muvocal.app.data.MvLog
import com.muvocal.desktop.data.DesktopPaths
import com.muvocal.desktop.ui.DesktopAppViewModel
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities

/**
 * Windows 系统媒体集成：
 * 1) 系统媒体控制（SMTC）：通过随应用打包的 C# 辅助进程 SmtcHelper.exe 接入 Windows 媒体浮层 / 快速设置 / 媒体键；
 * 2) 全局快捷键（JNA RegisterHotKey）：Ctrl+Alt+Space 播放/暂停、Ctrl+Alt+←/→ 上/下一首、Ctrl+Alt+L 锁定桌面歌词、Ctrl+Alt+T 显示/隐藏桌面歌词；
 * 3) 若 SMTC 不可用，则自动注册媒体键（播放/暂停、上一首、下一首、停止）作为兜底。
 */
object MediaControls {
    private const val HOTKEY_PLAY = 1
    private const val HOTKEY_NEXT = 2
    private const val HOTKEY_PREV = 3
    private const val HOTKEY_LOCK_LYRICS = 4
    private const val HOTKEY_TOGGLE_LYRICS = 5
    private const val HOTKEY_MEDIA_PLAY = 11
    private const val HOTKEY_MEDIA_NEXT = 12
    private const val HOTKEY_MEDIA_PREV = 13
    private const val HOTKEY_MEDIA_STOP = 14

    private const val VK_SPACE = 0x20
    private const val VK_LEFT = 0x25
    private const val VK_RIGHT = 0x27
    private const val VK_L = 0x4C
    private const val VK_T = 0x54
    private const val VK_MEDIA_NEXT_TRACK = 0xB0
    private const val VK_MEDIA_PREV_TRACK = 0xB1
    private const val VK_MEDIA_STOP = 0xB2
    private const val VK_MEDIA_PLAY_PAUSE = 0xB3

    private var viewModel: DesktopAppViewModel? = null
    private var scope: CoroutineScope? = null
    private var enabled = true
    private var observeJob: Job? = null

    private var helperProcess: Process? = null
    @Volatile
    private var helperReady = false
    private val helperOutputLock = Any()
    private var helperWriter: BufferedWriter? = null
    private var lastSentKey: String? = null
    private var lastSentAt = 0L

    private val hotkeysRunning = AtomicBoolean(false)
    @Volatile
    private var hotkeyThread: Thread? = null
    private var mediaFallbackRegistered = false

    fun init(vm: DesktopAppViewModel, appScope: CoroutineScope) {
        viewModel = vm
        scope = appScope
        enabled = vm.state.value.desktopMediaControlsEnabled
        if (enabled) start()
    }

    fun setEnabled(newEnabled: Boolean) {
        if (enabled == newEnabled) return
        enabled = newEnabled
        if (newEnabled) start() else stop()
    }

    fun stop() {
        stopHelper()
        stopHotkeys()
        observeJob?.cancel()
        observeJob = null
    }

    private fun start() {
        if (!isWindows()) return
        observeJob?.cancel()
        observeJob = scope?.launch {
            PlaybackCoordinator.state.collectLatest { playback ->
                pushPlaybackState(playback)
            }
        }
        startHelperAsync()
        startHotkeys()
    }

    private fun isWindows(): Boolean =
        System.getProperty("os.name").orEmpty().lowercase().contains("win")

    // ---------------- SMTC 辅助进程 ----------------

    private fun startHelperAsync() {
        stopHelper()
        val exe = extractHelper() ?: run {
            MvLog.w("MediaControls", "SmtcHelper.exe 资源不存在，系统媒体控制不可用，将回退到媒体键热键")
            return
        }
        try {
            val process = ProcessBuilder(listOf(exe.absolutePath))
                .redirectErrorStream(true)
                .start()
            helperProcess = process
            helperWriter = BufferedWriter(OutputStreamWriter(process.outputStream, StandardCharsets.UTF_8))
            Thread({ readHelperOutput(process) }, "muvocal-smtc-reader").apply {
                isDaemon = true
                start()
            }
        } catch (t: Throwable) {
            MvLog.w("MediaControls", "启动 SMTC 辅助进程失败", t)
            stopHelper()
        }
    }

    private fun extractHelper(): File? {
        val resource = "native/SmtcHelper.exe"
        val stream = MediaControls::class.java.classLoader?.getResourceAsStream(resource) ?: return null
        return try {
            val target = File(DesktopPaths.nativeDir, "SmtcHelper.exe")
            stream.use { input ->
                val bytes = input.readBytes()
                if (!target.exists() || target.length() != bytes.size.toLong()) {
                    target.writeBytes(bytes)
                }
            }
            target
        } catch (t: Throwable) {
            MvLog.w("MediaControls", "释放 SMTC 辅助进程失败", t)
            null
        }
    }

    private fun readHelperOutput(process: Process) {
        try {
            BufferedReader(InputStreamReader(process.inputStream, StandardCharsets.UTF_8)).use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isBlank() || line.startsWith("STEP|")) continue
                    when {
                        line == "READY" -> {
                            helperReady = true
                            MvLog.i("MediaControls", "Windows 系统媒体控制（SMTC）已就绪")
                        }
                        line.startsWith("ERROR|") -> {
                            MvLog.w("MediaControls", "SMTC 辅助进程错误: ${line.removePrefix("ERROR|")}")
                        }
                        line.startsWith("BTN|") -> handleButton(line.removePrefix("BTN|"))
                        line.startsWith("SEEK|") -> {
                            val ms = line.removePrefix("SEEK|").toLongOrNull()
                            if (ms != null && ms >= 0) onSwing { PlaybackCoordinator.seekTo(ms) }
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            MvLog.w("MediaControls", "读取 SMTC 输出失败", t)
        } finally {
            helperReady = false
        }
    }

    private fun handleButton(button: String) {
        onSwing {
            val playing = PlaybackCoordinator.state.value.isPlaying
            when (button.uppercase()) {
                "PLAY" -> if (!playing) PlaybackCoordinator.toggle()
                "PAUSE" -> if (playing) PlaybackCoordinator.toggle()
                "TOGGLE" -> PlaybackCoordinator.toggle()
                "NEXT" -> PlaybackCoordinator.next()
                "PREV", "PREVIOUS" -> PlaybackCoordinator.previous()
                "STOP" -> PlaybackCoordinator.stop()
            }
        }
    }

    private fun pushPlaybackState(state: com.muvocal.app.playback.PlaybackUiState) {
        val writer = helperWriter ?: return
        val song = state.currentSong
        val status = when {
            song == null -> "stopped"
            state.isPlaying -> "playing"
            else -> "paused"
        }
        val title = escapeField(song?.name.orEmpty())
        val artist = escapeField(song?.artist.orEmpty())
        val album = escapeField(song?.album.orEmpty())
        val duration = state.durationMs.coerceAtLeast(0L)
        val position = state.positionMs.coerceIn(0L, if (duration > 0) duration else Long.MAX_VALUE)
        val key = "$status|$title|$artist|$album|$duration"
        val now = System.currentTimeMillis()
        if (key == lastSentKey && now - lastSentAt < 900L) return
        lastSentKey = key
        lastSentAt = now
        val line = "STATE|$status|$title|$artist|$album|$position|$duration"
        synchronized(helperOutputLock) {
            try {
                writer.write(line)
                writer.newLine()
                writer.flush()
            } catch (t: Throwable) {
                MvLog.w("MediaControls", "写入 SMTC 状态失败", t)
            }
        }
    }

    private fun escapeField(value: String): String =
        value.replace("%", "%25").replace("|", "%7C").replace("\r", " ").replace("\n", " ")

    private fun stopHelper() {
        helperReady = false
        lastSentKey = null
        val process = helperProcess
        helperProcess = null
        val writer = helperWriter
        helperWriter = null
        if (writer != null) {
            runCatching {
                synchronized(helperOutputLock) {
                    writer.write("QUIT")
                    writer.newLine()
                    writer.flush()
                }
            }
        }
        if (process != null) {
            runCatching { process.destroy() }
            Thread {
                if (!runCatching { process.waitFor(800, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrDefault(false)) {
                    runCatching { process.destroyForcibly() }
                }
            }.apply {
                isDaemon = true
                start()
            }
        }
    }

    // ---------------- 全局快捷键 / 媒体键 ----------------

    private fun startHotkeys() {
        if (!isWindows() || hotkeysRunning.getAndSet(true)) return
        val thread = Thread({ hotkeyLoop() }, "muvocal-global-hotkeys").apply {
            isDaemon = true
            start()
        }
        hotkeyThread = thread
    }

    private fun stopHotkeys() {
        if (!hotkeysRunning.compareAndSet(true, false)) return
        val thread = hotkeyThread
        hotkeyThread = null
        val user32 = User32.INSTANCE
        val ids = buildList {
            add(HOTKEY_PLAY)
            add(HOTKEY_NEXT)
            add(HOTKEY_PREV)
            add(HOTKEY_LOCK_LYRICS)
            add(HOTKEY_TOGGLE_LYRICS)
            add(HOTKEY_MEDIA_PLAY)
            add(HOTKEY_MEDIA_NEXT)
            add(HOTKEY_MEDIA_PREV)
            add(HOTKEY_MEDIA_STOP)
        }
        ids.forEach { runCatching { user32.UnregisterHotKey(null, it) } }
        mediaFallbackRegistered = false
        val tid = thread?.id
        if (tid != null) {
            runCatching {
                user32.PostThreadMessage(tid.toInt(), 0x0012 /* WM_QUIT */, WinDef.WPARAM(0L), WinDef.LPARAM(0L))
            }
        }
    }

    private fun hotkeyLoop() {
        val user32 = User32.INSTANCE
        val mods = WinUser.MOD_CONTROL or WinUser.MOD_ALT or WinUser.MOD_NOREPEAT
        user32.RegisterHotKey(null, HOTKEY_PLAY, mods, VK_SPACE)
        user32.RegisterHotKey(null, HOTKEY_NEXT, mods, VK_RIGHT)
        user32.RegisterHotKey(null, HOTKEY_PREV, mods, VK_LEFT)
        user32.RegisterHotKey(null, HOTKEY_LOCK_LYRICS, mods, VK_L)
        user32.RegisterHotKey(null, HOTKEY_TOGGLE_LYRICS, mods, VK_T)

        // 等待 SMTC 就绪：若 2.5 秒内未就绪，则注册媒体键作为兜底。
        Thread {
            try {
                Thread.sleep(2500)
                if (hotkeysRunning.get() && enabled && !helperReady) {
                    registerMediaKeyFallback(user32)
                }
            } catch (_: InterruptedException) {
            }
        }.apply {
            isDaemon = true
            start()
        }

        val msg = WinUser.MSG()
        while (hotkeysRunning.get()) {
            val ret = user32.GetMessage(msg, null, 0, 0)
            if (ret <= 0) break
            if (msg.message == WinUser.WM_HOTKEY) {
                val id = msg.wParam.toInt()
                dispatchHotkey(id)
            }
        }
    }

    private fun registerMediaKeyFallback(user32: User32) {
        if (mediaFallbackRegistered) return
        mediaFallbackRegistered = true
        val mods = WinUser.MOD_NOREPEAT
        user32.RegisterHotKey(null, HOTKEY_MEDIA_PLAY, mods, VK_MEDIA_PLAY_PAUSE)
        user32.RegisterHotKey(null, HOTKEY_MEDIA_NEXT, mods, VK_MEDIA_NEXT_TRACK)
        user32.RegisterHotKey(null, HOTKEY_MEDIA_PREV, mods, VK_MEDIA_PREV_TRACK)
        user32.RegisterHotKey(null, HOTKEY_MEDIA_STOP, mods, VK_MEDIA_STOP)
    }

    private fun dispatchHotkey(id: Int) {
        val vm = viewModel
        when (id) {
            HOTKEY_PLAY, HOTKEY_MEDIA_PLAY -> onSwing { PlaybackCoordinator.toggle() }
            HOTKEY_NEXT, HOTKEY_MEDIA_NEXT -> onSwing { PlaybackCoordinator.next() }
            HOTKEY_PREV, HOTKEY_MEDIA_PREV -> onSwing { PlaybackCoordinator.previous() }
            HOTKEY_MEDIA_STOP -> onSwing { PlaybackCoordinator.stop() }
            HOTKEY_LOCK_LYRICS -> onSwing { vm?.toggleDesktopLyricsLock() }
            HOTKEY_TOGGLE_LYRICS -> onSwing {
                val current = vm?.state?.value ?: return@onSwing
                vm?.setDesktopLyricsEnabled(!current.desktopLyricsEnabled)
            }
        }
    }

    private fun onSwing(action: () -> Unit) {
        if (SwingUtilities.isEventDispatchThread()) {
            runCatching(action)
        } else {
            SwingUtilities.invokeLater { runCatching(action) }
        }
    }
}
