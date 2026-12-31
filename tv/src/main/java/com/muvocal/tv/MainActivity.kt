package com.muvocal.tv

import android.content.pm.ActivityInfo
import android.graphics.Color
import android.media.AudioManager
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.muvocal.app.AppContainer
import com.muvocal.app.playback.PlaybackCoordinator
import com.muvocal.app.ui.AppViewModel
import com.muvocal.app.ui.fullPlayerVisibleForRemote
import com.muvocal.app.ui.lastUserActivityAtMs
import com.muvocal.app.ui.tvMenuKeyAction
import com.muvocal.app.ui.tvModeEnabledForRemote
import com.muvocal.app.ui.tvScreensaverControlsAction
import com.muvocal.app.ui.tvScreensaverDismissAction
import com.muvocal.app.ui.tvScreensaverVisibleForRemote
import com.muvocal.app.ui.tvSettingsKeyAction
import com.muvocal.tv.remote.RemoteControlBridge
import com.muvocal.tv.remote.RemoteControlServer
import com.muvocal.tv.ui.TvApp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 独立电视端入口：横屏沉浸式大屏界面 + 遥控器按键分发 + 局域网手机遥控服务。
 */
class MainActivity : ComponentActivity() {
    private lateinit var viewModel: AppViewModel
    private lateinit var remoteBridge: RemoteControlBridge

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppContainer.init(applicationContext)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        volumeControlStream = AudioManager.STREAM_MUSIC
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        window.isNavigationBarContrastEnforced = false
        window.isStatusBarContrastEnforced = false
        window.navigationBarDividerColor = Color.TRANSPARENT
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        // 电视端沉浸式全屏：隐藏系统状态栏与导航栏
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        viewModel = ViewModelProvider(this)[AppViewModel::class.java]
        remoteBridge = RemoteControlBridge(this, viewModel)
        RemoteControlServer.attachBridge(remoteBridge)
        RemoteControlServer.start(applicationContext)

        setContent {
            TvApp(bridge = remoteBridge, viewModel = viewModel)
        }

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

    override fun onResume() {
        super.onResume()
        lastUserActivityAtMs = System.currentTimeMillis()
    }

    override fun onPause() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onPause()
    }

    override fun onDestroy() {
        RemoteControlServer.stop()
        super.onDestroy()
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
                KeyEvent.KEYCODE_VOLUME_UP,
                KeyEvent.KEYCODE_VOLUME_DOWN,
                KeyEvent.KEYCODE_VOLUME_MUTE,
                -> {
                    if (initial) tvScreensaverDismissAction?.invoke()
                    super.onKeyDown(keyCode, event)
                }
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

        val playbackState = PlaybackCoordinator.state.value
        val initialPress = event == null || event.repeatCount == 0

        // 电视端始终接管媒体控制键与遥控器快捷键
        if (tvModeEnabledForRemote || fullPlayerVisibleForRemote) {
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

        return super.onKeyDown(keyCode, event)
    }
}
