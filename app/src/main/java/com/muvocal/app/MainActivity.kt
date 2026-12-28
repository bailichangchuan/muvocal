package com.muvocal.app

import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.muvocal.app.playback.PlaybackCoordinator
import com.muvocal.app.ui.MuVocalApp
import com.muvocal.app.ui.MuVocalTheme
import com.muvocal.app.ui.fullPlayerVisibleForRemote
import com.muvocal.app.ui.isTvDevice
import com.muvocal.app.ui.lastUserActivityAtMs
import com.muvocal.app.ui.tvMenuKeyAction
import com.muvocal.app.ui.tvModeEnabledForRemote
import com.muvocal.app.ui.tvScreensaverControlsAction
import com.muvocal.app.ui.tvScreensaverDismissAction
import com.muvocal.app.ui.tvScreensaverVisibleForRemote
import com.muvocal.app.ui.tvSettingsKeyAction
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppContainer.init(applicationContext)
        // 澎湃 OS / 手势导航适配：状态栏与小白条全透明，内容延伸至系统栏下方
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        // 关闭系统强制对比度遮罩，避免小白条底部出现半透明灰条
        window.isNavigationBarContrastEnforced = false
        window.isStatusBarContrastEnforced = false
        // 小白条分隔线保持透明，内容在刘海/挖孔区域也延伸显示
        window.navigationBarDividerColor = Color.TRANSPARENT
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode =
                android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        setContent {
            MuVocalTheme {
                MuVocalApp()
            }
        }

        // 仅在音乐正在播放时保持屏幕常亮，阻止电视系统画报/系统屏保切入；
        // 暂停或未播放时清除标志，交还给电视系统处理息屏与休眠。
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                PlaybackCoordinator.state
                    .map { it.isPlaying }
                    .distinctUntilChanged()
                    .collect { playing ->
                        if (playing) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    }
            }
        }
    }

    override fun onPause() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onPause()
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        lastUserActivityAtMs = System.currentTimeMillis()
        return super.onKeyUp(keyCode, event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        lastUserActivityAtMs = System.currentTimeMillis()
        val appContext = applicationContext

        if (tvScreensaverVisibleForRemote) {
            val initial = event == null || event.repeatCount == 0
            return when (keyCode) {
                // 音量键：正常调节音量并退出屏保
                KeyEvent.KEYCODE_VOLUME_UP,
                KeyEvent.KEYCODE_VOLUME_DOWN,
                KeyEvent.KEYCODE_VOLUME_MUTE,
                -> {
                    if (initial) tvScreensaverDismissAction?.invoke()
                    super.onKeyDown(keyCode, event)
                }
                // 方向键与确定键交给屏保内部处理（切歌/暂停/切换场景），未消费则兜底退出屏保
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER,
                -> {
                    val handled = super.onKeyDown(keyCode, event)
                    if (!handled && initial) {
                        tvScreensaverDismissAction?.invoke()
                    }
                    true
                }
                // 媒体控制键：保持屏保显示并控制播放
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                KeyEvent.KEYCODE_HEADSETHOOK,
                -> {
                    if (initial) {
                        PlaybackCoordinator.toggle(appContext)
                        tvScreensaverControlsAction?.invoke()
                    }
                    true
                }
                KeyEvent.KEYCODE_MEDIA_NEXT -> {
                    if (initial) {
                        PlaybackCoordinator.next(appContext)
                        tvScreensaverControlsAction?.invoke()
                    }
                    true
                }
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                    if (initial) {
                        PlaybackCoordinator.previous(appContext)
                        tvScreensaverControlsAction?.invoke()
                    }
                    true
                }
                KeyEvent.KEYCODE_MEDIA_PLAY -> {
                    if (initial && !PlaybackCoordinator.state.value.isPlaying) {
                        PlaybackCoordinator.toggle(appContext)
                        tvScreensaverControlsAction?.invoke()
                    }
                    true
                }
                KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                    if (initial && PlaybackCoordinator.state.value.isPlaying) {
                        PlaybackCoordinator.toggle(appContext)
                        tvScreensaverControlsAction?.invoke()
                    }
                    true
                }
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                    if (initial) {
                        val state = PlaybackCoordinator.state.value
                        val target = state.positionMs + 15_000L
                        val safeTarget = if (state.durationMs > 0L) target.coerceAtMost(state.durationMs) else target
                        PlaybackCoordinator.seekTo(appContext, safeTarget)
                        tvScreensaverControlsAction?.invoke()
                    }
                    true
                }
                KeyEvent.KEYCODE_MEDIA_REWIND -> {
                    if (initial) {
                        val state = PlaybackCoordinator.state.value
                        PlaybackCoordinator.seekTo(appContext, (state.positionMs - 15_000L).coerceAtLeast(0L))
                        tvScreensaverControlsAction?.invoke()
                    }
                    true
                }
                else -> {
                    if (initial) tvScreensaverDismissAction?.invoke()
                    true
                }
            }
        }

        val tvMode = isTvDevice(appContext) || tvModeEnabledForRemote
        val fullPlayerOpen = fullPlayerVisibleForRemote
        val playbackState = PlaybackCoordinator.state.value
        val initialPress = event == null || event.repeatCount == 0

        // 媒体控制键与遥控器快捷键：电视/遥控模式或全屏播放页打开时接管
        if (tvMode || fullPlayerOpen) {
            when (keyCode) {
                KeyEvent.KEYCODE_MENU -> {
                    if (initialPress) tvMenuKeyAction?.invoke()
                    return true
                }
                KeyEvent.KEYCODE_SETTINGS -> {
                    if (initialPress) tvSettingsKeyAction?.invoke()
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_NEXT -> {
                    if (initialPress) PlaybackCoordinator.next(appContext)
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                    if (initialPress) PlaybackCoordinator.previous(appContext)
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                    if (initialPress) PlaybackCoordinator.toggle(appContext)
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                    if (initialPress) {
                        val target = playbackState.positionMs + 15_000L
                        val safeTarget = if (playbackState.durationMs > 0L) {
                            target.coerceAtMost(playbackState.durationMs)
                        } else {
                            target
                        }
                        PlaybackCoordinator.seekTo(appContext, safeTarget)
                    }
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_REWIND -> {
                    if (initialPress) {
                        PlaybackCoordinator.seekTo(
                            appContext,
                            (playbackState.positionMs - 15_000L).coerceAtLeast(0L),
                        )
                    }
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_PLAY -> {
                    if (initialPress && !playbackState.isPlaying) {
                        PlaybackCoordinator.toggle(appContext)
                    }
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                    if (initialPress && playbackState.isPlaying) {
                        PlaybackCoordinator.toggle(appContext)
                    }
                    return true
                }
            }
        }

        // 方向键与返回键交给 Compose 焦点导航与页面分层 BackHandler 处理，避免全局劫持导致焦点卡死或误退出详情页。
        return super.onKeyDown(keyCode, event)
    }
}
