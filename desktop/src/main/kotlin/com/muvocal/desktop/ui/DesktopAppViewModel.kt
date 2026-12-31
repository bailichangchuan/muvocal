package com.muvocal.desktop.ui

import com.muvocal.app.data.AudioCacheManager
import com.muvocal.app.data.CACHE_STORAGE_INTERNAL
import com.muvocal.app.data.KugouException
import com.muvocal.app.data.Playlist
import com.muvocal.app.data.QrLoginInfo
import com.muvocal.app.data.QrStatus
import com.muvocal.app.data.SessionExpiredException
import com.muvocal.app.data.SettingsBackupCodec
import com.muvocal.app.data.SettingsSnapshot
import com.muvocal.app.data.Song
import com.muvocal.app.data.UpdateCheckResult
import com.muvocal.app.data.UpdateChecker
import com.muvocal.app.data.UpdateInfo
import com.muvocal.app.data.UpdatePlatform
import com.muvocal.app.data.parseSidecarLyricText
import com.muvocal.desktop.DesktopAppContainer
import com.muvocal.desktop.data.AudioFileProbe
import com.muvocal.desktop.data.DesktopAppInfo
import com.muvocal.desktop.data.DesktopPaths
import com.muvocal.desktop.playback.MediaControls
import com.muvocal.desktop.playback.PlaybackCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class MainTab(val label: String) {
    LIBRARY("我的音乐"),
    SEARCH("搜索"),
    SETTINGS("设置"),
}

enum class LibraryTab(val label: String) {
    PLAYLISTS("歌单"),
    HISTORY("最近播放"),
    LOCAL("本地音乐"),
}

data class AppUiState(
    val loggedIn: Boolean = false,
    val qrInfo: QrLoginInfo? = null,
    val qrLoading: Boolean = false,
    val qrStatusText: String = "",
    /** 是否手动开启酷狗概念版扫码登录（默认关闭，默认使用酷狗音乐标准登录）。 */
    val liteLoginEnabled: Boolean = false,
    /** 是否通过设置页手动开启酷狗账号登录功能（默认关闭＝免登录直接使用）。 */
    val kugouLoginEnabled: Boolean = false,
    /** 是否显示扫码登录页（由设置页手动开启登录后进入，临时 UI 状态）。 */
    val loginPageVisible: Boolean = false,
    val tab: MainTab = MainTab.LIBRARY,
    val libraryTab: LibraryTab = LibraryTab.PLAYLISTS,
    val playlists: List<Playlist> = emptyList(),
    val history: List<Song> = emptyList(),
    val localSongs: List<Song> = emptyList(),
    val loadingLocal: Boolean = false,
    val localScanned: Boolean = false,
    val lyricCacheCount: Int = 0,
    val lyricCacheBytes: Long = 0L,
    val selectedPlaylist: Playlist? = null,
    val playlistTracks: List<Song> = emptyList(),
    val loadingLibrary: Boolean = false,
    val loadingTracks: Boolean = false,
    val libraryError: String? = null,
    val searchQuery: String = "",
    val searchResults: List<Song> = emptyList(),
    val searching: Boolean = false,
    val searchLoadingMore: Boolean = false,
    val searchHasMore: Boolean = false,
    val searchTotal: Int = 0,
    val searchError: String? = null,
    val message: String? = null,
    val sessionExpired: Boolean = false,
    val reauthMode: Boolean = false,
    val infoMessage: String? = null,
    val playlistMutationBusy: Boolean = false,
    val darkModeMode: String = "system",
    val themeColorMode: String = "cover",
    val lyricHighlightStyle: String = "gradient",
    val lyricFontScale: Float = 1.0f,
    val eqEnabled: Boolean = false,
    val useStandardIdentity: Boolean = true,
    val settingsBackupBusy: Boolean = false,
    val desktopLyricsEnabled: Boolean = false,
    val desktopLyricsLocked: Boolean = false,
    val desktopLyricsFontScale: Float = 1.0f,
    val desktopLyricsOpacity: Float = 0.9f,
    val desktopLyricsShowTranslation: Boolean = true,
    val desktopLyricsShowNextLine: Boolean = true,
    val desktopLyricsAlwaysOnTop: Boolean = true,
    val desktopLyricsPosX: Int = -1,
    val desktopLyricsPosY: Int = -1,
    val desktopMediaControlsEnabled: Boolean = true,
    val desktopScreensaverEnabled: Boolean = true,
    val desktopScreensaverStyle: String = "classic",
    val desktopScreensaverIdleMinutes: Int = 3,
    /** 屏保全屏窗口是否正在显示（临时 UI 状态，不持久化）。 */
    val screensaverVisible: Boolean = false,
    /** 桌面歌词设置窗口是否打开（临时 UI 状态，不持久化）。 */
    val desktopLyricsSettingsOpen: Boolean = false,
    val localFoldersText: String = "",
    val customCacheDir: String = "",
    val showFullPlayer: Boolean = false,
    val updateChecking: Boolean = false,
    val updateInfo: UpdateInfo? = null,
    val updateDialogVisible: Boolean = false,
    /** 最近一次检查更新的结果反馈（已是最新版本 / 检查失败原因），显示在设置页「检查更新」行。 */
    val updateFeedback: String? = null,
) {
    val localFolders: List<String>
        get() = localFoldersText.split(';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
}

/**
 * Windows 桌面端状态持有者：对应 Android 版 AppViewModel，去掉 Activity/Application 依赖，
 * 由 Compose Desktop 作用域驱动。
 */
class DesktopAppViewModel(private val scope: CoroutineScope) {
    private val session = DesktopAppContainer.session
    private val repository = DesktopAppContainer.repository
    private val appSettings = DesktopAppContainer.settings
    private val cacheManager = DesktopAppContainer.cacheManager

    private val _state = MutableStateFlow(AppUiState(loggedIn = session.isLoggedIn))
    val state: StateFlow<AppUiState> = _state.asStateFlow()

    private var qrJob: Job? = null
    private var searchJob: Job? = null
    private var searchPageIndex = 0
    private var searchKeyword = ""
    private var qrAutoRefreshCount = 0

    init {
        _state.update {
            it.copy(
                darkModeMode = appSettings.darkModeMode,
                themeColorMode = appSettings.themeColorMode,
                lyricHighlightStyle = appSettings.lyricHighlightStyle,
                lyricFontScale = appSettings.lyricFontScale,
                eqEnabled = appSettings.eqEnabled,
                useStandardIdentity = appSettings.useStandardIdentity,
                desktopLyricsEnabled = appSettings.desktopLyricsEnabled,
                desktopLyricsLocked = appSettings.desktopLyricsLocked,
                desktopLyricsFontScale = appSettings.desktopLyricsFontScale,
                desktopLyricsOpacity = appSettings.desktopLyricsOpacity,
                desktopLyricsShowTranslation = appSettings.desktopLyricsShowTranslation,
                desktopLyricsShowNextLine = appSettings.desktopLyricsShowNextLine,
                desktopLyricsAlwaysOnTop = appSettings.desktopLyricsAlwaysOnTop,
                desktopLyricsPosX = appSettings.desktopLyricsPosX,
                desktopLyricsPosY = appSettings.desktopLyricsPosY,
                desktopMediaControlsEnabled = appSettings.desktopMediaControlsEnabled,
                desktopScreensaverEnabled = appSettings.desktopScreensaverEnabled,
                desktopScreensaverStyle = if (appSettings.desktopScreensaverStyle == "rhythm") "rhythm" else "classic",
                desktopScreensaverIdleMinutes = appSettings.desktopScreensaverIdleMinutes.coerceIn(1, 60),
                kugouLoginEnabled = appSettings.kugouLoginEnabled,
                liteLoginEnabled = appSettings.kugouLiteLoginEnabled,
                localFoldersText = appSettings.localMusicFolders,
                customCacheDir = appSettings.customCacheDir,
            )
        }
        scope.launch {
            PlaybackCoordinator.state.collect { ps ->
                if (ps.sessionExpired != _state.value.sessionExpired) {
                    _state.update { it.copy(sessionExpired = ps.sessionExpired) }
                }
            }
        }
        // 屏保空闲监测：播放中且系统无鼠标/键盘输入达到设定时间后自动进入全屏屏保
        scope.launch {
            while (isActive) {
                delay(1000)
                val st = _state.value
                if (st.desktopScreensaverEnabled && !st.screensaverVisible && !st.desktopLyricsSettingsOpen &&
                    PlaybackCoordinator.state.value.isPlaying
                ) {
                    val idleMs = WindowsOverlay.idleMillis()
                    if (idleMs >= st.desktopScreensaverIdleMinutes * 60_000L) {
                        _state.update { it.copy(screensaverVisible = true) }
                    }
                }
            }
        }
        scope.launch { runCatching { repository.warmUp() } }
        scope.launch { maybeAutoCheckUpdate() }
        refreshLyricCacheStats()
        if (session.isLoggedIn) {
            loadLibrary()
        }
        // 默认不要求登录：未登录时直接以免登录模式使用（本地音乐/歌词/桌面歌词/屏保均可用），登录需在设置页手动开启
        scanLocal(silent = true)
    }

    fun startQrLogin(manual: Boolean = true) {
        if (manual) qrAutoRefreshCount = 0
        qrJob?.cancel()
        val useLite = _state.value.liteLoginEnabled
        val scanApp = if (useLite) "酷狗概念版" else "酷狗音乐"
        val waitingText = "请用${scanApp}扫码登录"
        qrJob = scope.launch {
            var autoRenew = true
            while (isActive && autoRenew) {
                _state.update {
                    it.copy(
                        qrLoading = true,
                        qrStatusText = if (it.qrInfo == null) "正在生成二维码…" else it.qrStatusText,
                    )
                }
                var generated: QrLoginInfo? = null
                var lastError = "网络错误"
                for (attempt in 1..4) {
                    try {
                        generated = repository.getQrLogin(useLiteApp = useLite)
                        break
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        lastError = e.message ?: "网络错误"
                        if (attempt < 4) delay(800L * attempt)
                    }
                }
                val qr = generated
                if (qr == null || !isActive) {
                    _state.update {
                        it.copy(qrLoading = false, qrStatusText = "二维码生成失败：$lastError")
                    }
                    return@launch
                }
                _state.update {
                    it.copy(
                        qrLoading = false,
                        qrInfo = qr,
                        qrStatusText = waitingText,
                    )
                }
                var pollFailures = 0
                while (isActive) {
                    delay(2000)
                    val result = try {
                        repository.checkQrLogin(qr.key, useLiteApp = useLite)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        pollFailures++
                        if (pollFailures >= 3 && isActive) {
                            _state.update {
                                it.copy(qrStatusText = "检查登录状态失败：${e.message ?: "网络错误"}")
                            }
                        }
                        continue
                    }
                    pollFailures = 0
                    if (!isActive) return@launch
                    when (result.status) {
                        QrStatus.WAITING -> _state.update {
                            if (it.qrStatusText != waitingText) {
                                it.copy(qrStatusText = waitingText)
                            } else {
                                it
                            }
                        }
                        QrStatus.SCANNED -> _state.update { it.copy(qrStatusText = "已扫码，请在手机上确认登录") }
                        QrStatus.EXPIRED -> {
                            if (qrAutoRefreshCount < 4) {
                                qrAutoRefreshCount++
                                _state.update { it.copy(qrStatusText = "二维码已过期，正在自动刷新…") }
                                delay(800)
                            } else {
                                _state.update { it.copy(qrStatusText = "二维码已过期，请刷新") }
                                autoRenew = false
                            }
                            break
                        }
                        QrStatus.CONFIRMED -> {
                            PlaybackCoordinator.clearSessionExpired()
                            PlaybackCoordinator.update { it.copy(error = null) }
                            appSettings.kugouLoginEnabled = true
                            appSettings.kugouLiteLoginEnabled = useLite
                            _state.update {
                                it.copy(
                                    loggedIn = true,
                                    reauthMode = false,
                                    loginPageVisible = false,
                                    kugouLoginEnabled = true,
                                    sessionExpired = false,
                                    qrLoading = false,
                                    qrStatusText = "登录成功",
                                    message = "登录成功",
                                )
                            }
                            loadLibrary()
                            return@launch
                        }
                        QrStatus.UNKNOWN -> Unit
                    }
                }
            }
        }
    }

    fun loadLibrary() {
        if (!session.isLoggedIn) return
        scope.launch {
            _state.update { it.copy(loadingLibrary = true, libraryError = null) }
            try {
                val (playlists, history) = coroutineScope {
                    val p = async { runCatching { repository.getUserPlaylists() } }
                    val h = async { runCatching { repository.getHistory() } }
                    p.await() to h.await()
                }
                val playlistError = playlists.exceptionOrNull()?.message
                val historyError = history.exceptionOrNull()?.message
                val authExpired = playlists.exceptionOrNull() is SessionExpiredException ||
                    history.exceptionOrNull() is SessionExpiredException
                val tokenProvenValid = playlists.isSuccess
                if (authExpired) {
                    PlaybackCoordinator.markSessionExpired("酷狗登录状态已失效，请重新扫码登录")
                } else if (tokenProvenValid) {
                    PlaybackCoordinator.clearSessionExpired()
                }
                _state.update {
                    it.copy(
                        loadingLibrary = false,
                        sessionExpired = authExpired || (it.sessionExpired && !tokenProvenValid),
                        playlists = playlists.getOrDefault(it.playlists),
                        history = (PlaybackCoordinator.recentSongs() + history.getOrDefault(emptyList()))
                            .distinctBy { s -> s.id }
                            .take(100),
                        libraryError = when {
                            authExpired -> "登录已过期"
                            playlistError != null && historyError != null -> "加载失败：$playlistError"
                            playlistError != null -> "歌单加载失败：$playlistError"
                            historyError != null -> "最近播放加载失败：$historyError"
                            else -> null
                        },
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(loadingLibrary = false, libraryError = "加载失败：${e.message ?: "网络错误"}")
                }
            }
        }
    }

    fun selectPlaylist(playlist: Playlist) {
        _state.update {
            it.copy(
                selectedPlaylist = playlist,
                playlistTracks = emptyList(),
                loadingTracks = true,
                libraryError = null,
            )
        }
        scope.launch {
            try {
                val tracks = repository.getPlaylistTracks(playlist)
                if (_state.value.selectedPlaylist?.id == playlist.id) {
                    _state.update {
                        it.copy(
                            loadingTracks = false,
                            playlistTracks = tracks,
                            libraryError = if (tracks.isEmpty()) "暂无歌曲" else null,
                        )
                    }
                }
            } catch (e: Exception) {
                if (_state.value.selectedPlaylist?.id == playlist.id) {
                    _state.update {
                        it.copy(
                            loadingTracks = false,
                            libraryError = "加载歌单失败：${e.message ?: "网络错误"}",
                        )
                    }
                }
            }
        }
    }

    fun closePlaylist() {
        _state.update { it.copy(selectedPlaylist = null, playlistTracks = emptyList(), libraryError = null) }
    }

    fun setTab(tab: MainTab) {
        _state.update { it.copy(tab = tab) }
    }

    fun setLibraryTab(tab: LibraryTab) {
        _state.update {
            it.copy(
                libraryTab = tab,
                selectedPlaylist = if (tab == LibraryTab.PLAYLISTS) it.selectedPlaylist else null,
            )
        }
    }

    fun scanLocal(silent: Boolean = false) {
        if (_state.value.loadingLocal) return
        scope.launch {
            _state.update { it.copy(loadingLocal = true) }
            val songs = withContext(Dispatchers.IO) {
                runCatching { DesktopAppContainer.localScanner.scan() }.getOrDefault(emptyList())
            }
            _state.update {
                it.copy(
                    localSongs = songs,
                    loadingLocal = false,
                    localScanned = true,
                    message = if (silent) it.message else "本地 ${songs.size} 首",
                )
            }
        }
    }

    fun refreshLyricCacheStats() {
        scope.launch(Dispatchers.IO) {
            val (count, bytes) = repository.lyricCacheInfo()
            _state.update { it.copy(lyricCacheCount = count, lyricCacheBytes = bytes) }
        }
    }

    fun clearLyricCache() {
        scope.launch(Dispatchers.IO) {
            repository.clearLyricCache()
            val (count, bytes) = repository.lyricCacheInfo()
            _state.update { it.copy(lyricCacheCount = count, lyricCacheBytes = bytes, infoMessage = "已清除歌词缓存") }
        }
    }

    fun setSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    fun search() {
        if (!session.isLoggedIn) {
            _state.update {
                it.copy(searchError = "未登录")
            }
            return
        }
        val keyword = _state.value.searchQuery.trim()
        if (keyword.isEmpty()) return
        searchJob?.cancel()
        searchKeyword = keyword
        searchPageIndex = 0
        searchJob = scope.launch {
            _state.update {
                it.copy(
                    searching = true,
                    searchLoadingMore = false,
                    searchError = null,
                    searchResults = emptyList(),
                    searchHasMore = false,
                    searchTotal = 0,
                )
            }
            try {
                val page = repository.searchPage(keyword = keyword, page = 1, pageSize = SEARCH_PAGE_SIZE)
                searchPageIndex = 1
                val results = page.songs
                val hasMore = results.isNotEmpty() && (
                    if (page.total > 0) results.size < page.total else results.size >= SEARCH_PAGE_SIZE
                    )
                _state.update {
                    it.copy(
                        searching = false,
                        searchResults = results,
                        searchTotal = page.total,
                        searchHasMore = hasMore,
                        searchError = if (results.isEmpty()) "没有找到歌曲" else null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is SessionExpiredException) {
                    PlaybackCoordinator.markSessionExpired(e.message ?: "登录已失效")
                }
                _state.update {
                    it.copy(
                        searching = false,
                        searchResults = emptyList(),
                        searchHasMore = false,
                        searchError = if (e is SessionExpiredException) (e.message ?: "登录已失效") else "搜索失败：${e.message ?: "网络错误"}",
                    )
                }
            }
        }
    }

    fun loadMoreSearch(force: Boolean = false) {
        if (!session.isLoggedIn) return
        val current = _state.value
        if (current.searching || current.searchLoadingMore) return
        if (!force && !current.searchHasMore) return
        val keyword = searchKeyword
        if (keyword.isBlank()) return
        val nextPage = searchPageIndex + 1
        searchJob = scope.launch {
            _state.update { it.copy(searchLoadingMore = true) }
            try {
                val page = repository.searchPage(keyword = keyword, page = nextPage, pageSize = SEARCH_PAGE_SIZE)
                if (searchKeyword != keyword) return@launch
                searchPageIndex = nextPage
                val existing = _state.value.searchResults
                val seen = existing.map { it.id }.toMutableSet()
                val newSongs = page.songs.filter { seen.add(it.id) }
                val merged = existing + newSongs
                val hasMore = page.songs.isNotEmpty() && newSongs.isNotEmpty() && (
                    if (page.total > 0) merged.size < page.total else page.songs.size >= SEARCH_PAGE_SIZE
                    )
                _state.update {
                    it.copy(
                        searchLoadingMore = false,
                        searchResults = merged,
                        searchTotal = if (page.total > 0) page.total else it.searchTotal,
                        searchHasMore = hasMore,
                        searchError = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (searchKeyword != keyword) return@launch
                if (e is SessionExpiredException) {
                    PlaybackCoordinator.markSessionExpired(e.message ?: "登录已失效")
                }
                _state.update {
                    it.copy(
                        searchLoadingMore = false,
                        searchHasMore = false,
                        searchError = if (e is SessionExpiredException) (e.message ?: "登录已失效") else "加载更多失败：${e.message ?: "网络错误"}",
                    )
                }
            }
        }
    }

    fun addToQueue(songs: List<Song>) {
        if (songs.isEmpty()) return
        val hadCurrent = PlaybackCoordinator.state.value.currentSong != null
        val added = PlaybackCoordinator.enqueue(songs)
        val message = when {
            !hadCurrent -> "已开始播放并加入播放队列"
            added > 0 -> "已加入播放队列（$added 首）"
            else -> "所选歌曲已在播放队列中"
        }
        _state.update { it.copy(infoMessage = message) }
    }

    /** 设置页/登录页手动切换登录平台（酷狗音乐 / 酷狗概念版）；若登录页已打开则重新生成对应平台二维码。 */
    fun setLiteLoginEnabled(enabled: Boolean) {
        appSettings.kugouLiteLoginEnabled = enabled
        val st = _state.value
        if (st.liteLoginEnabled == enabled) return
        _state.update { it.copy(liteLoginEnabled = enabled) }
        if (st.loggedIn && !st.reauthMode) return
        if (!st.loginPageVisible && !st.reauthMode) return
        _state.update {
            it.copy(
                qrInfo = null,
                qrLoading = true,
                qrStatusText = if (enabled) "正在切换为酷狗概念版登录…" else "正在切换为酷狗音乐登录…",
            )
        }
        qrAutoRefreshCount = 0
        startQrLogin()
    }

    /** 设置页手动开启酷狗账号登录；开启后自动打开扫码登录页。 */
    fun setKugouLoginEnabled(enabled: Boolean) {
        if (enabled) {
            appSettings.kugouLoginEnabled = true
            _state.update { it.copy(kugouLoginEnabled = true) }
            openLoginPage()
        } else {
            appSettings.kugouLoginEnabled = false
            qrJob?.cancel()
            _state.update {
                it.copy(
                    kugouLoginEnabled = false,
                    loginPageVisible = false,
                    reauthMode = false,
                    qrInfo = null,
                    qrLoading = false,
                    qrStatusText = "",
                )
            }
        }
    }

    /** 手动打开酷狗扫码登录页（支持酷狗音乐 / 酷狗概念版）。 */
    fun openLoginPage() {
        val st = _state.value
        if (st.loggedIn) {
            startReauth()
            return
        }
        appSettings.kugouLoginEnabled = true
        qrJob?.cancel()
        _state.update {
            it.copy(
                kugouLoginEnabled = true,
                loginPageVisible = true,
                reauthMode = false,
                qrInfo = null,
                qrLoading = true,
                qrStatusText = "正在生成二维码…",
            )
        }
        qrAutoRefreshCount = 0
        startQrLogin()
    }

    /** 免登录模式：关闭登录页并直接使用应用。 */
    fun closeLoginPage() {
        qrJob?.cancel()
        appSettings.kugouLoginEnabled = false
        _state.update {
            it.copy(
                kugouLoginEnabled = false,
                loginPageVisible = false,
                reauthMode = false,
                qrInfo = null,
                qrLoading = false,
                qrStatusText = "",
            )
        }
    }

    fun startReauth() {
        qrJob?.cancel()
        // 重新登录沿用当前 token 所属平台：酷狗概念版 token 继续用概念版扫码，其余默认酷狗音乐
        val liteToken = session.tokenAppId == com.muvocal.app.data.KugouCrypto.LITE_APP_ID
        _state.update {
            it.copy(
                reauthMode = true,
                loginPageVisible = true,
                liteLoginEnabled = liteToken,
                qrStatusText = "正在生成重新登录二维码…",
                qrInfo = null,
                qrLoading = true,
            )
        }
        startQrLogin()
    }

    fun cancelReauth() {
        qrJob?.cancel()
        _state.update {
            it.copy(
                reauthMode = false,
                loginPageVisible = false,
                qrInfo = null,
                qrLoading = false,
            )
        }
    }

    fun clearInfoMessage() {
        _state.update { it.copy(infoMessage = null) }
    }

    /** 启动时自动检查更新：24 小时内最多自动检查一次，忽略过的版本不再自动弹窗。 */
    private suspend fun maybeAutoCheckUpdate() {
        val last = appSettings.lastUpdateCheckAt
        val now = System.currentTimeMillis()
        if (last in 1..now && now - last < UPDATE_AUTO_CHECK_INTERVAL_MS) return
        checkUpdateInternal(manual = false)
    }

    /** 检查 GitHub Releases 上的最新版本；[manual] 为 true 时总是提示结果并弹窗。 */
    fun checkUpdate(manual: Boolean = true) {
        if (_state.value.updateChecking) return
        scope.launch { checkUpdateInternal(manual) }
    }

    private suspend fun checkUpdateInternal(manual: Boolean) {
        if (_state.value.updateChecking) return
        _state.update { it.copy(updateChecking = true, updateFeedback = null) }
        val result = runCatching {
            UpdateChecker(UpdatePlatform.WINDOWS).check(DesktopAppInfo.VERSION)
        }.getOrElse { UpdateCheckResult.Failed(it.message ?: "未知错误") }
        appSettings.lastUpdateCheckAt = System.currentTimeMillis()
        when (result) {
            is UpdateCheckResult.Available -> {
                val showDialog = manual || appSettings.skippedUpdateVersion != result.info.latestVersion
                _state.update {
                    it.copy(
                        updateChecking = false,
                        updateInfo = result.info,
                        updateDialogVisible = showDialog,
                        updateFeedback = null,
                    )
                }
            }
            is UpdateCheckResult.UpToDate -> {
                val feedback = "当前已是最新版本（v${result.latestVersion ?: DesktopAppInfo.VERSION}）"
                _state.update {
                    it.copy(
                        updateChecking = false,
                        updateInfo = null,
                        updateDialogVisible = false,
                        updateFeedback = feedback,
                        infoMessage = if (manual) feedback else it.infoMessage,
                    )
                }
            }
            is UpdateCheckResult.Failed -> {
                val feedback = "检查更新失败：${result.message}"
                _state.update {
                    it.copy(
                        updateChecking = false,
                        updateFeedback = feedback,
                        infoMessage = if (manual) feedback else it.infoMessage,
                    )
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        _state.update { it.copy(updateDialogVisible = false) }
    }

    fun showUpdateDialog() {
        if (_state.value.updateInfo == null) return
        _state.update { it.copy(updateDialogVisible = true) }
    }

    fun skipUpdateVersion() {
        _state.value.updateInfo?.let { appSettings.skippedUpdateVersion = it.latestVersion }
        _state.update { it.copy(updateDialogVisible = false) }
    }

    fun dismissMessage() {
        _state.update { it.copy(message = null) }
    }

    fun setDarkModeMode(mode: String) {
        val normalized = if (mode in setOf("system", "light", "dark")) mode else "system"
        appSettings.darkModeMode = normalized
        _state.update { it.copy(darkModeMode = normalized) }
    }

    fun setThemeColorMode(mode: String) {
        val allowed = THEME_COLOR_PRESETS.map { it.first }.toSet()
        val normalized = if (mode in allowed) mode else "cover"
        appSettings.themeColorMode = normalized
        _state.update { it.copy(themeColorMode = normalized) }
    }

    fun setLyricHighlightStyle(style: String) {
        val normalized = if (style in LyricHighlightStyles.ALL) style else LyricHighlightStyles.GRADIENT
        appSettings.lyricHighlightStyle = normalized
        _state.update { it.copy(lyricHighlightStyle = normalized) }
    }

    fun setLyricFontScale(scale: Float) {
        val normalized = scale.coerceIn(0.8f, 1.5f)
        appSettings.lyricFontScale = normalized
        _state.update { it.copy(lyricFontScale = normalized) }
    }

    fun setEqEnabled(enabled: Boolean) {
        appSettings.eqEnabled = enabled
        DesktopAppContainer.engine.setEqualizerEnabled(enabled)
        _state.update { it.copy(eqEnabled = enabled) }
    }

    fun setUseStandardIdentity(enabled: Boolean) {
        appSettings.useStandardIdentity = enabled
        _state.update { it.copy(useStandardIdentity = enabled) }
    }

    fun setPreferredQuality(quality: String) {
        PlaybackCoordinator.setPreferredQuality(quality)
    }

    fun setLyricOffsetMs(offsetMs: Long) {
        PlaybackCoordinator.setLyricOffsetMs(offsetMs)
    }

    fun setLyricScriptMode(mode: String) {
        PlaybackCoordinator.setLyricScriptMode(mode)
    }

    fun setSpeedPreset(speed: Float) {
        PlaybackCoordinator.setPlaybackSpeed(speed)
    }

    fun setRepeatMode(mode: String) {
        PlaybackCoordinator.setRepeatMode(mode)
    }

    fun setShuffleEnabled(enabled: Boolean) {
        PlaybackCoordinator.setShuffleEnabled(enabled)
    }

    fun setSleepTimerMinutes(minutes: Int) {
        PlaybackCoordinator.setSleepTimer(if (minutes <= 0) 0L else minutes * 60_000L)
    }

    fun setDesktopLyricsEnabled(enabled: Boolean) {
        appSettings.desktopLyricsEnabled = enabled
        _state.update { it.copy(desktopLyricsEnabled = enabled, desktopLyricsSettingsOpen = if (enabled) it.desktopLyricsSettingsOpen else false) }
    }

    fun openDesktopLyricsSettings() {
        _state.update { it.copy(desktopLyricsSettingsOpen = true) }
    }

    fun closeDesktopLyricsSettings() {
        _state.update { it.copy(desktopLyricsSettingsOpen = false) }
    }

    fun setDesktopLyricsLocked(locked: Boolean) {
        appSettings.desktopLyricsLocked = locked
        _state.update { it.copy(desktopLyricsLocked = locked) }
    }

    fun toggleDesktopLyricsLock() {
        setDesktopLyricsLocked(!_state.value.desktopLyricsLocked)
    }

    fun setDesktopLyricsFontScale(scale: Float) {
        val normalized = scale.coerceIn(0.6f, 2.0f)
        appSettings.desktopLyricsFontScale = normalized
        _state.update { it.copy(desktopLyricsFontScale = normalized) }
    }

    fun setDesktopLyricsOpacity(opacity: Float) {
        val normalized = opacity.coerceIn(0.25f, 1.0f)
        appSettings.desktopLyricsOpacity = normalized
        _state.update { it.copy(desktopLyricsOpacity = normalized) }
    }

    fun setDesktopLyricsShowTranslation(show: Boolean) {
        appSettings.desktopLyricsShowTranslation = show
        _state.update { it.copy(desktopLyricsShowTranslation = show) }
    }

    fun setDesktopLyricsShowNextLine(show: Boolean) {
        appSettings.desktopLyricsShowNextLine = show
        _state.update { it.copy(desktopLyricsShowNextLine = show) }
    }

    fun setDesktopLyricsAlwaysOnTop(top: Boolean) {
        appSettings.desktopLyricsAlwaysOnTop = top
        _state.update { it.copy(desktopLyricsAlwaysOnTop = top) }
    }

    fun setDesktopLyricsPosition(x: Int, y: Int) {
        appSettings.desktopLyricsPosX = x
        appSettings.desktopLyricsPosY = y
        _state.update { it.copy(desktopLyricsPosX = x, desktopLyricsPosY = y) }
    }

    fun resetDesktopLyricsPosition() {
        appSettings.desktopLyricsPosX = -1
        appSettings.desktopLyricsPosY = -1
        _state.update { it.copy(desktopLyricsPosX = -1, desktopLyricsPosY = -1) }
    }

    fun setDesktopMediaControlsEnabled(enabled: Boolean) {
        appSettings.desktopMediaControlsEnabled = enabled
        _state.update { it.copy(desktopMediaControlsEnabled = enabled) }
        MediaControls.setEnabled(enabled)
    }

    fun setDesktopScreensaverEnabled(enabled: Boolean) {
        appSettings.desktopScreensaverEnabled = enabled
        _state.update { it.copy(desktopScreensaverEnabled = enabled) }
    }

    fun setDesktopScreensaverStyle(style: String) {
        val normalized = if (style == "rhythm") "rhythm" else "classic"
        appSettings.desktopScreensaverStyle = normalized
        _state.update { it.copy(desktopScreensaverStyle = normalized) }
    }

    fun setDesktopScreensaverIdleMinutes(minutes: Int) {
        val normalized = minutes.coerceIn(1, 60)
        appSettings.desktopScreensaverIdleMinutes = normalized
        _state.update { it.copy(desktopScreensaverIdleMinutes = normalized) }
    }

    fun startScreensaver() {
        _state.update { it.copy(screensaverVisible = true, desktopLyricsSettingsOpen = false) }
    }

    fun dismissScreensaver() {
        _state.update { it.copy(screensaverVisible = false) }
    }

    fun setFullPlayer(show: Boolean) {
        _state.update { it.copy(showFullPlayer = show) }
    }

    fun setLocalFolders(raw: String) {
        val normalized = raw.split(';', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(";")
        appSettings.localMusicFolders = normalized
        _state.update { it.copy(localFoldersText = normalized) }
        scanLocal()
    }

    fun setCustomCacheDir(dir: String?) {
        val normalized = dir?.trim().orEmpty()
        appSettings.customCacheDir = normalized
        cacheManager.refresh()
        if (normalized.isNotEmpty()) {
            runCatching { cacheManager.setStorageLocation(normalized) }
        } else {
            runCatching { cacheManager.setStorageLocation(CACHE_STORAGE_INTERNAL) }
        }
        _state.update { it.copy(customCacheDir = normalized) }
    }

    fun createPlaylist(name: String) {
        val clean = name.trim()
        if (clean.isEmpty() || _state.value.playlistMutationBusy) return
        scope.launch {
            _state.update { it.copy(playlistMutationBusy = true) }
            try {
                val created = withContext(Dispatchers.IO) { repository.createPlaylist(clean) }
                _state.update { st ->
                    val nextPlaylists = if (created != null && st.playlists.none { it.id == created.id }) {
                        st.playlists + created
                    } else {
                        st.playlists
                    }
                    st.copy(playlists = nextPlaylists, infoMessage = "已新建歌单「$clean」")
                }
                if (created == null) loadLibrary()
            } catch (e: Exception) {
                if (e is SessionExpiredException) PlaybackCoordinator.markSessionExpired(e.message.orEmpty())
                _state.update { it.copy(infoMessage = e.message ?: "新建歌单失败") }
            } finally {
                _state.update { it.copy(playlistMutationBusy = false) }
            }
        }
    }

    fun addSongsToPlaylist(playlist: Playlist, songs: List<Song>) {
        if (songs.isEmpty() || _state.value.playlistMutationBusy) return
        val listId = playlist.listId.trim()
        if (listId.isEmpty()) {
            _state.update { it.copy(infoMessage = "无法添加到该歌单") }
            return
        }
        scope.launch {
            _state.update { it.copy(playlistMutationBusy = true) }
            try {
                withContext(Dispatchers.IO) { repository.addSongsToPlaylist(listId, songs) }
                val addedCount = songs.count { it.hash.isNotBlank() && !it.isLocal }
                _state.update { st ->
                    st.copy(
                        playlists = st.playlists.map { p ->
                            if (p.id == playlist.id) p.copy(songCount = p.songCount + addedCount) else p
                        },
                        infoMessage = "已将 $addedCount 首歌曲加入「${playlist.name}」",
                    )
                }
            } catch (e: Exception) {
                if (e is SessionExpiredException) PlaybackCoordinator.markSessionExpired(e.message.orEmpty())
                _state.update { it.copy(infoMessage = e.message ?: "加入歌单失败") }
            } finally {
                _state.update { it.copy(playlistMutationBusy = false) }
            }
        }
    }

    fun removeSongsFromPlaylist(playlist: Playlist, songs: List<Song>) {
        if (songs.isEmpty() || _state.value.playlistMutationBusy) return
        val listId = playlist.listId.trim()
        if (listId.isEmpty()) {
            _state.update { it.copy(infoMessage = "无法移除") }
            return
        }
        scope.launch {
            _state.update { it.copy(playlistMutationBusy = true) }
            try {
                withContext(Dispatchers.IO) { repository.removeSongsFromPlaylist(listId, songs) }
                val removedIds = songs.map { it.id }.toSet()
                _state.update { st ->
                    val nextTracks = st.playlistTracks.filterNot { s -> s.id in removedIds }
                    st.copy(
                        playlistTracks = nextTracks,
                        playlists = st.playlists.map { p ->
                            if (p.id == playlist.id) p.copy(songCount = (p.songCount - songs.size).coerceAtLeast(0)) else p
                        },
                        infoMessage = "已从「${playlist.name}」移除 ${songs.size} 首歌曲",
                    )
                }
            } catch (e: Exception) {
                if (e is SessionExpiredException) PlaybackCoordinator.markSessionExpired(e.message.orEmpty())
                _state.update { it.copy(infoMessage = e.message ?: "移除失败") }
            } finally {
                _state.update { it.copy(playlistMutationBusy = false) }
            }
        }
    }

    fun play(songs: List<Song>, index: Int) {
        PlaybackCoordinator.play(songs, index)
    }

    fun playLocalFile(file: File) {
        val info = AudioFileProbe.probe(file)
        val song = Song(
            id = "local:${file.absolutePath}",
            name = info.title?.takeIf { it.isNotBlank() } ?: file.nameWithoutExtension.ifBlank { "本地音频" },
            artist = info.artist?.takeIf { it.isNotBlank() } ?: "本地文件",
            album = info.album?.takeIf { it.isNotBlank() } ?: "本地音乐",
            hash = "",
            durationMs = info.durationMs,
            localUri = file.toURI().toString(),
            localPath = file.absolutePath,
            localFileName = file.name,
        )
        PlaybackCoordinator.play(listOf(song), 0)
    }

    private fun captureSettingsSnapshot(): SettingsSnapshot = SettingsSnapshot(
        preferredQuality = appSettings.preferredQuality,
        lyricOffsetMs = appSettings.lyricOffsetMs,
        notificationLyricEnabled = appSettings.notificationLyricEnabled,
        bluetoothStandardMetadata = appSettings.bluetoothStandardMetadata,
        floatingLyricsEnabled = appSettings.floatingLyricsEnabled,
        repeatMode = appSettings.repeatMode,
        shuffleEnabled = appSettings.shuffleEnabled,
        playbackSpeed = appSettings.playbackSpeed,
        useStandardIdentity = appSettings.useStandardIdentity,
        tvModeManual = appSettings.tvModeManual,
        eqEnabled = appSettings.eqEnabled,
        lyricScriptMode = appSettings.lyricScriptMode,
        autoCacheEnabled = cacheManager.state.value.autoCacheEnabled,
        maxCacheMb = (cacheManager.state.value.maxBytes / (1024L * 1024L)).toInt(),
    )

    fun exportSettings(target: File) {
        if (_state.value.settingsBackupBusy) return
        scope.launch {
            _state.update { it.copy(settingsBackupBusy = true) }
            try {
                val json = SettingsBackupCodec.encode(captureSettingsSnapshot(), System.currentTimeMillis())
                withContext(Dispatchers.IO) { target.writeText(json, Charsets.UTF_8) }
                _state.update { it.copy(infoMessage = "已导出设置备份文件：${target.absolutePath}") }
            } catch (e: Exception) {
                _state.update { it.copy(infoMessage = "导出备份失败：${e.message ?: "无法写入文件"}") }
            } finally {
                _state.update { it.copy(settingsBackupBusy = false) }
            }
        }
    }

    fun importSettings(source: File) {
        if (_state.value.settingsBackupBusy) return
        scope.launch {
            _state.update { it.copy(settingsBackupBusy = true) }
            try {
                val raw = withContext(Dispatchers.IO) {
                    if (source.length() > MAX_BACKUP_BYTES) throw IllegalArgumentException("备份文件过大，已拒绝导入")
                    source.readText(Charsets.UTF_8)
                }
                val snapshot = SettingsBackupCodec.decode(raw, captureSettingsSnapshot())
                applySettingsSnapshot(snapshot)
                _state.update {
                    it.copy(
                        eqEnabled = snapshot.eqEnabled,
                        useStandardIdentity = snapshot.useStandardIdentity,
                        infoMessage = "已从备份恢复设置并立即生效",
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(infoMessage = "导入备份失败：${e.message ?: "文件格式不正确"}") }
            } finally {
                _state.update { it.copy(settingsBackupBusy = false) }
            }
        }
    }

    private fun applySettingsSnapshot(snapshot: SettingsSnapshot) {
        appSettings.preferredQuality = snapshot.preferredQuality
        appSettings.lyricOffsetMs = snapshot.lyricOffsetMs
        appSettings.notificationLyricEnabled = snapshot.notificationLyricEnabled
        appSettings.bluetoothStandardMetadata = snapshot.bluetoothStandardMetadata
        appSettings.floatingLyricsEnabled = snapshot.floatingLyricsEnabled
        appSettings.repeatMode = snapshot.repeatMode
        appSettings.shuffleEnabled = snapshot.shuffleEnabled
        appSettings.playbackSpeed = snapshot.playbackSpeed
        appSettings.useStandardIdentity = snapshot.useStandardIdentity
        appSettings.tvModeManual = snapshot.tvModeManual
        appSettings.eqEnabled = snapshot.eqEnabled
        appSettings.lyricScriptMode = snapshot.lyricScriptMode
        cacheManager.setAutoCacheEnabled(snapshot.autoCacheEnabled)
        cacheManager.setMaxSizeMb(snapshot.maxCacheMb)
        PlaybackCoordinator.update {
            it.copy(
                preferredQuality = snapshot.preferredQuality,
                lyricOffsetMs = snapshot.lyricOffsetMs,
                notificationLyricEnabled = snapshot.notificationLyricEnabled,
                bluetoothStandardMetadata = snapshot.bluetoothStandardMetadata,
                floatingLyricsEnabled = snapshot.floatingLyricsEnabled,
                repeatMode = snapshot.repeatMode,
                shuffleEnabled = snapshot.shuffleEnabled,
                playbackSpeed = snapshot.playbackSpeed,
                lyricScriptMode = snapshot.lyricScriptMode,
            )
        }
        PlaybackCoordinator.setLyricScriptMode(snapshot.lyricScriptMode)
        DesktopAppContainer.controller.onApplyPlaybackOptions()
    }

    fun logout() {
        qrJob?.cancel()
        PlaybackCoordinator.stop()
        session.logout()
        PlaybackCoordinator.clearSessionExpired()
        appSettings.kugouLoginEnabled = false
        _state.value = AppUiState(
            loggedIn = false,
            kugouLoginEnabled = false,
            loginPageVisible = false,
            liteLoginEnabled = appSettings.kugouLiteLoginEnabled,
            reauthMode = false,
            qrInfo = null,
            qrLoading = false,
            qrStatusText = "",
            eqEnabled = appSettings.eqEnabled,
            useStandardIdentity = appSettings.useStandardIdentity,
            darkModeMode = appSettings.darkModeMode,
            themeColorMode = appSettings.themeColorMode,
            lyricHighlightStyle = appSettings.lyricHighlightStyle,
            lyricFontScale = appSettings.lyricFontScale,
            desktopLyricsEnabled = appSettings.desktopLyricsEnabled,
            desktopLyricsLocked = appSettings.desktopLyricsLocked,
            desktopLyricsFontScale = appSettings.desktopLyricsFontScale,
            desktopLyricsOpacity = appSettings.desktopLyricsOpacity,
            desktopLyricsShowTranslation = appSettings.desktopLyricsShowTranslation,
            desktopLyricsShowNextLine = appSettings.desktopLyricsShowNextLine,
            desktopLyricsAlwaysOnTop = appSettings.desktopLyricsAlwaysOnTop,
            desktopLyricsPosX = appSettings.desktopLyricsPosX,
            desktopLyricsPosY = appSettings.desktopLyricsPosY,
            desktopMediaControlsEnabled = appSettings.desktopMediaControlsEnabled,
            desktopScreensaverEnabled = appSettings.desktopScreensaverEnabled,
            desktopScreensaverStyle = if (appSettings.desktopScreensaverStyle == "rhythm") "rhythm" else "classic",
            desktopScreensaverIdleMinutes = appSettings.desktopScreensaverIdleMinutes.coerceIn(1, 60),
            localFoldersText = appSettings.localMusicFolders,
            customCacheDir = appSettings.customCacheDir,
            localSongs = _state.value.localSongs,
            localScanned = _state.value.localScanned,
        )
    }

    fun currentDataRoot(): String = DesktopPaths.dataRoot.absolutePath

    companion object {
        private const val SEARCH_PAGE_SIZE = 20
        private const val MAX_BACKUP_BYTES = 256L * 1024
        private const val UPDATE_AUTO_CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L
    }
}
