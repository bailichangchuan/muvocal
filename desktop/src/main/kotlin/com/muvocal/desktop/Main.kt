package com.muvocal.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import com.muvocal.desktop.playback.MediaControls
import com.muvocal.desktop.playback.PlaybackCoordinator
import com.muvocal.desktop.ui.DesktopAppViewModel
import com.muvocal.desktop.ui.DesktopLyricsSettingsWindow
import com.muvocal.desktop.ui.DesktopLyricsWindow
import com.muvocal.desktop.ui.DesktopScreensaverWindow
import com.muvocal.desktop.ui.MuVocalDesktopApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.swing.Swing
import java.awt.Dimension

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    DesktopAppContainer.init()
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Swing)
    val viewModel = DesktopAppViewModel(appScope)
    MediaControls.init(viewModel, appScope)

    application {
        val appState by viewModel.state.collectAsState()
        val windowState = rememberWindowState(
            width = 1360.dp,
            height = 860.dp,
            position = WindowPosition(Alignment.Center),
        )
        val logo = painterResource("images/logo.png")
        val trayState = rememberTrayState()
        var mainWindow by remember { mutableStateOf<ComposeWindow?>(null) }

        fun shutdown() {
            runCatching { MediaControls.stop() }
            runCatching { DesktopAppContainer.controller.onStop() }
            runCatching { appScope.cancel() }
            runCatching { DesktopAppContainer.backgroundScope.cancel() }
            exitApplication()
        }
        // 供设置页「卸载 MuVocal」调用系统卸载程序后优雅退出
        DesktopLifecycle.exitApplication = { shutdown() }

        Window(
            onCloseRequest = { shutdown() },
            state = windowState,
            title = "MuVocal",
            icon = logo,
        ) {
            LaunchedEffect(Unit) {
                mainWindow = window
                window.minimumSize = Dimension(1024, 680)
            }
            MuVocalDesktopApp(viewModel)
        }

        if (appState.desktopLyricsEnabled && !appState.screensaverVisible) {
            DesktopLyricsWindow(viewModel)
        }

        if (appState.desktopLyricsEnabled && appState.desktopLyricsSettingsOpen && !appState.screensaverVisible) {
            DesktopLyricsSettingsWindow(viewModel)
        }

        if (appState.screensaverVisible) {
            DesktopScreensaverWindow(viewModel)
        }

        Tray(
            icon = rememberTrayPainter(logo),
            state = trayState,
            tooltip = "MuVocal",
            menu = {
                Item("显示主窗口", onClick = {
                    windowState.isMinimized = false
                    windowState.placement = WindowPlacement.Floating
                    runCatching {
                        mainWindow?.toFront()
                        mainWindow?.requestFocus()
                    }
                })
                Separator()
                Item("播放 / 暂停", onClick = { PlaybackCoordinator.toggle() })
                Item("上一首", onClick = { PlaybackCoordinator.previous() })
                Item("下一首", onClick = { PlaybackCoordinator.next() })
                Separator()
                Item(
                    text = if (appState.desktopLyricsLocked) "解锁桌面歌词" else "锁定桌面歌词",
                    enabled = appState.desktopLyricsEnabled,
                    onClick = { viewModel.toggleDesktopLyricsLock() },
                )
                Item(
                    text = if (appState.desktopLyricsEnabled) "隐藏桌面歌词" else "显示桌面歌词",
                    onClick = { viewModel.setDesktopLyricsEnabled(!appState.desktopLyricsEnabled) },
                )
                Separator()
                Item(
                    text = "启动屏幕保护",
                    enabled = !appState.screensaverVisible,
                    onClick = { viewModel.startScreensaver() },
                )
                Separator()
                Item("退出", onClick = { shutdown() })
            },
        )
    }
}

@Composable
private fun rememberTrayPainter(source: Painter): Painter = remember(source) {
    object : Painter() {
        override val intrinsicSize: Size = Size(32f, 32f)
        override fun DrawScope.onDraw() {
            with(source) { draw(size = this@onDraw.size) }
        }
    }
}
