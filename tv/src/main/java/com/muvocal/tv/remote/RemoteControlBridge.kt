package com.muvocal.tv.remote

import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import com.muvocal.app.playback.PlaybackCoordinator
import com.muvocal.app.ui.AppViewModel
import com.muvocal.app.ui.LibraryTab
import com.muvocal.app.ui.MainTab
import com.muvocal.app.ui.lastUserActivityAtMs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.Locale

/**
 * 局域网手机遥控与电视端之间的桥接层：把 HTTP 指令翻译为焦点按键、页面切换与播放控制。
 * 所有会触碰界面/Activity 的操作都切回主线程执行。
 */
class RemoteControlBridge(
    private val activity: ComponentActivity,
    private val viewModel: AppViewModel,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val appContext: Context get() = activity.applicationContext

    private val _remoteVisible = MutableStateFlow(false)
    val remoteVisible: StateFlow<Boolean> = _remoteVisible.asStateFlow()

    fun setRemoteVisible(visible: Boolean) {
        _remoteVisible.value = visible
    }

    fun stateJson(): String = runCatching {
        val ui = viewModel.state.value
        val pb = PlaybackCoordinator.state.value
        val song = pb.currentSong
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val volume = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        val maxVolume = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
        JSONObject()
            .put("app", "MuVocal TV")
            .put("loggedIn", ui.loggedIn)
            .put("reauthMode", ui.reauthMode)
            .put("sessionExpired", ui.sessionExpired)
            .put("tab", ui.tab.name)
            .put("libraryTab", ui.libraryTab.name)
            .put("playlist", ui.selectedPlaylist?.name ?: JSONObject.NULL)
            .put("fullPlayer", ui.showFullPlayer && song != null)
            .put("screensaver", ui.screensaverVisible && song != null)
            .put("remoteVisible", _remoteVisible.value)
            .put("searchQuery", ui.searchQuery)
            .put("playing", pb.isPlaying)
            .put("loading", pb.isLoading)
            .put(
                "song",
                song?.let {
                    JSONObject()
                        .put("id", it.id)
                        .put("name", it.name)
                        .put("artist", it.artist)
                        .put("album", it.album)
                        .put("coverUrl", it.coverUrl ?: "")
                } ?: JSONObject.NULL,
            )
            .put("positionMs", pb.positionMs)
            .put("durationMs", pb.durationMs)
            .put("quality", pb.quality ?: "")
            .put("fromCache", pb.fromCache)
            .put("repeatMode", pb.repeatMode)
            .put("shuffle", pb.shuffleEnabled)
            .put("volume", volume)
            .put("maxVolume", maxVolume)
            .put("queueSize", pb.queue.size)
            .put("queueIndex", pb.index)
            .put("error", pb.error ?: "")
            .put("searchResultsCount", ui.searchResults.size)
            .put("searching", ui.searching)
            .put("lanUrl", RemoteControlServer.lanUrl())
            .put("port", RemoteControlServer.port)
            .put("serverRunning", RemoteControlServer.isRunning)
            .toString()
    }.getOrElse { error ->
        JSONObject().put("error", error.message ?: "state error").toString()
    }

    /**
     * 执行一条遥控指令。返回给手机端的 JSON 结果。
     */
    fun execute(action: String, params: Map<String, String>): JSONObject {
        val normalized = action.trim().lowercase(Locale.ROOT)
        val remoteWasVisible = _remoteVisible.value
        if (normalized.isEmpty()) {
            return JSONObject().put("ok", false).put("error", "missing action")
        }
        if (normalized == "search") {
            val keyword = (params["q"] ?: params["query"] ?: params["keyword"] ?: params["value"]).orEmpty().trim()
            if (keyword.isEmpty()) {
                return JSONObject().put("ok", false).put("error", "请输入搜索关键词")
            }
            runOnMain {
                closeOverlaysForNavigation()
                viewModel.setSearchQuery(keyword)
                viewModel.search()
                viewModel.setTab(MainTab.SEARCH)
            }
            dismissRemoteOverlay(normalized, remoteWasVisible)
            return JSONObject().put("ok", true).put("action", normalized).put("keyword", keyword)
        }
        val handled = when (normalized) {
            "up" -> dispatchKey(KeyEvent.KEYCODE_DPAD_UP)
            "down" -> dispatchKey(KeyEvent.KEYCODE_DPAD_DOWN)
            "left" -> dispatchKey(KeyEvent.KEYCODE_DPAD_LEFT)
            "right" -> dispatchKey(KeyEvent.KEYCODE_DPAD_RIGHT)
            "ok", "center", "enter" -> dispatchKey(KeyEvent.KEYCODE_DPAD_CENTER)
            "back" -> {
                runOnMain {
                    if (_remoteVisible.value) {
                        _remoteVisible.value = false
                    } else if (!hideImeIfVisible()) {
                        runCatching { activity.onBackPressedDispatcher.onBackPressed() }
                    }
                }
                true
            }
            "menu" -> dispatchKey(KeyEvent.KEYCODE_MENU)
            "settings" -> dispatchKey(KeyEvent.KEYCODE_SETTINGS)
            "play_pause", "toggle" -> {
                runOnMain { PlaybackCoordinator.toggle(appContext) }
                true
            }
            "play" -> {
                runOnMain { if (!PlaybackCoordinator.state.value.isPlaying) PlaybackCoordinator.toggle(appContext) }
                true
            }
            "pause" -> {
                runOnMain { if (PlaybackCoordinator.state.value.isPlaying) PlaybackCoordinator.toggle(appContext) }
                true
            }
            "next" -> {
                runOnMain { PlaybackCoordinator.next(appContext) }
                true
            }
            "prev", "previous" -> {
                runOnMain { PlaybackCoordinator.previous(appContext) }
                true
            }
            "seek" -> {
                val raw = params["ms"] ?: params["positionMs"] ?: params["value"]
                val target = raw?.toLongOrNull()
                if (target == null) {
                    return JSONObject().put("ok", false).put("error", "invalid seek position")
                }
                runOnMain {
                    val duration = PlaybackCoordinator.state.value.durationMs
                    val safe = if (duration > 0L) target.coerceIn(0L, duration) else target.coerceAtLeast(0L)
                    PlaybackCoordinator.seekTo(appContext, safe)
                }
                true
            }
            "seek_forward" -> {
                runOnMain {
                    val state = PlaybackCoordinator.state.value
                    val target = state.positionMs + 15_000L
                    val safe = if (state.durationMs > 0L) target.coerceAtMost(state.durationMs) else target
                    PlaybackCoordinator.seekTo(appContext, safe)
                }
                true
            }
            "seek_back" -> {
                runOnMain {
                    val state = PlaybackCoordinator.state.value
                    PlaybackCoordinator.seekTo(appContext, (state.positionMs - 15_000L).coerceAtLeast(0L))
                }
                true
            }
            "volume_up" -> adjustVolume { it.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0) }
            "volume_down" -> adjustVolume { it.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0) }
            "volume_mute" -> adjustVolume { it.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0) }
            "volume_set" -> {
                val value = (params["value"] ?: params["volume"])?.toIntOrNull()
                    ?: return JSONObject().put("ok", false).put("error", "invalid volume")
                runOnMain {
                    val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                    val max = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
                    audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, value.coerceIn(0, max), 0)
                }
                true
            }
            "repeat" -> {
                runOnMain { PlaybackCoordinator.cycleRepeatMode(appContext) }
                true
            }
            "shuffle" -> {
                runOnMain { PlaybackCoordinator.toggleShuffle(appContext) }
                true
            }
            "screensaver" -> {
                runOnMain {
                    if (PlaybackCoordinator.state.value.currentSong != null) {
                        viewModel.setFullPlayer(false)
                        viewModel.setScreensaverVisible(true)
                    }
                }
                true
            }
            "dismiss_screensaver" -> {
                runOnMain { viewModel.setScreensaverVisible(false) }
                true
            }
            "open_player" -> {
                runOnMain {
                    if (PlaybackCoordinator.state.value.currentSong != null) {
                        viewModel.setScreensaverVisible(false)
                        viewModel.setFullPlayer(true)
                    }
                }
                true
            }
            "close_player" -> {
                runOnMain { viewModel.setFullPlayer(false) }
                true
            }
            "tab_library", "nav_playlists" -> {
                runOnMain {
                    closeOverlaysForNavigation()
                    viewModel.openPlaylists()
                }
                true
            }
            "nav_history" -> {
                runOnMain {
                    closeOverlaysForNavigation()
                    viewModel.selectLibraryTab(LibraryTab.HISTORY)
                }
                true
            }
            "nav_local" -> {
                runOnMain {
                    closeOverlaysForNavigation()
                    viewModel.selectLibraryTab(LibraryTab.LOCAL)
                }
                true
            }
            "tab_search", "nav_search" -> {
                runOnMain {
                    closeOverlaysForNavigation()
                    viewModel.setTab(MainTab.SEARCH)
                }
                true
            }
            "tab_settings", "nav_settings" -> {
                runOnMain {
                    closeOverlaysForNavigation()
                    viewModel.setTab(MainTab.SETTINGS)
                }
                true
            }
            "refresh_library" -> {
                runOnMain { viewModel.loadLibrary() }
                true
            }
            "show_remote", "open_remote" -> {
                runOnMain { _remoteVisible.value = true }
                return JSONObject().put("ok", true).put("action", normalized)
            }
            "hide_remote", "close_remote" -> {
                runOnMain { _remoteVisible.value = false }
                return JSONObject().put("ok", true).put("action", normalized)
            }
            else -> {
                return JSONObject().put("ok", false).put("error", "unknown action: $normalized")
            }
        }
        if (!handled) {
            return JSONObject().put("ok", false).put("error", "failed to handle action: $normalized")
        }
        dismissRemoteOverlay(normalized, remoteWasVisible)
        return JSONObject().put("ok", true).put("action", normalized)
    }

    private fun dismissRemoteOverlay(action: String, wasVisibleBefore: Boolean) {
        if (action == "show_remote" || action == "open_remote") return
        runOnMain {
            if (wasVisibleBefore && _remoteVisible.value) _remoteVisible.value = false
            lastUserActivityAtMs = System.currentTimeMillis()
        }
    }

    private fun closeOverlaysForNavigation() {
        viewModel.setFullPlayer(false)
        viewModel.setScreensaverVisible(false)
        _remoteVisible.value = false
    }

    private fun hideImeIfVisible(): Boolean {
        val decor = activity.window.decorView
        val insets = ViewCompat.getRootWindowInsets(decor)
        val imeVisible = insets?.isVisible(WindowInsetsCompat.Type.ime()) == true
        if (imeVisible) {
            WindowInsetsControllerCompat(activity.window, decor).hide(WindowInsetsCompat.Type.ime())
            return true
        }
        return false
    }

    private fun adjustVolume(block: (AudioManager) -> Unit): Boolean {
        runOnMain {
            val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (audioManager != null) block(audioManager)
        }
        return true
    }

    private fun dispatchKey(keyCode: Int): Boolean {
        runOnMain {
            val overlayWasVisible = _remoteVisible.value
            if (overlayWasVisible) _remoteVisible.value = false
            val send = {
                runCatching {
                    activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
                    activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
                }
            }
            if (overlayWasVisible) {
                mainHandler.postDelayed({ send() }, 260L)
            } else {
                send()
            }
        }
        return true
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}
