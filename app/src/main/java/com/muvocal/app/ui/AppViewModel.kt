package com.muvocal.app.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.muvocal.app.AppContainer
import com.muvocal.app.AppIconManager
import com.muvocal.app.data.AppSettings
import com.muvocal.app.data.AppearanceRuntime
import com.muvocal.app.data.SEARCH_PAGE_SIZE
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
import com.muvocal.app.playback.PlaybackService
import com.muvocal.app.playback.PlaybackCoordinator
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val showFullPlayer: Boolean = false,
    val sessionExpired: Boolean = false,
    val reauthMode: Boolean = false,
    val infoMessage: String? = null,
    val playlistMutationBusy: Boolean = false,
    val tvModeManual: Boolean = false,
    val darkModeMode: String = "system",
    val einkModeEnabled: Boolean = false,
    val themeColorMode: String = "cover",
    val iconBackgroundMode: String = AppIconManager.MODE_THEME,
    val playerStyle: String = PlayerStyles.DEFAULT,
    val lyricHighlightStyle: String = "gradient",
    val lyricFontScale: Float = 1.0f,
    val tvFullHeightPanel: Boolean = true,
    val tvScreensaverTimeoutMin: Int = 5,
    val screensaverScene: String = "classic",
    val screensaverVisible: Boolean = false,
    val eqEnabled: Boolean = false,
    val useStandardIdentity: Boolean = true,
    val settingsBackupBusy: Boolean = false,
    val updateChecking: Boolean = false,
    val updateInfo: UpdateInfo? = null,
    val updateDialogVisible: Boolean = false,
    /** 最近一次检查更新的结果反馈（已是最新版本 / 检查失败原因），显示在设置页「检查更新」行。 */
    val updateFeedback: String? = null,
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val session = AppContainer.session
    private val repository = AppContainer.repository
    private val context = application.applicationContext

    private val _state = MutableStateFlow(
        AppUiState(
            loggedIn = session.isLoggedIn,
            libraryTab = if (session.isLoggedIn) LibraryTab.PLAYLISTS else LibraryTab.LOCAL,
        ),
    )
    val state: StateFlow<AppUiState> = _state.asStateFlow()

    private var qrJob: Job? = null
    private var searchJob: Job? = null
    private var searchPageIndex = 0
    private var searchKeyword = ""
    private val appSettings = AppSettings(context)

    init {
        val initialIconBackgroundMode = AppIconManager.normalize(appSettings.iconBackgroundMode)
        _state.update {
            it.copy(
                tvModeManual = appSettings.tvModeManual,
                darkModeMode = appSettings.darkModeMode,
                einkModeEnabled = appSettings.einkModeEnabled,
                themeColorMode = appSettings.themeColorMode,
                iconBackgroundMode = initialIconBackgroundMode,
                playerStyle = PlayerStyles.normalize(appSettings.playerStyle),
                lyricHighlightStyle = appSettings.lyricHighlightStyle,
                lyricFontScale = appSettings.lyricFontScale,
                tvFullHeightPanel = appSettings.tvFullHeightPanel,
                tvScreensaverTimeoutMin = appSettings.tvScreensaverTimeoutMin,
                screensaverScene = ScreensaverScenes.normalize(appSettings.screensaverScene),
                eqEnabled = appSettings.eqEnabled,
                useStandardIdentity = appSettings.useStandardIdentity,
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            AppIconManager.apply(context, initialIconBackgroundMode, appSettings.themeColorMode)
        }
        viewModelScope.launch {
            PlaybackCoordinator.state.collect { ps ->
                if (ps.sessionExpired != _state.value.sessionExpired) {
                    _state.update { it.copy(sessionExpired = ps.sessionExpired) }
                }
            }
        }
        viewModelScope.launch { runCatching { repository.warmUp() } }
        viewModelScope.launch { maybeAutoCheckUpdate() }
        if (session.isLoggedIn) {
            loadLibrary()
        }
    }

    private var qrAutoRefreshCount = 0

    fun startQrLogin(manual: Boolean = true) {
        if (manual) qrAutoRefreshCount = 0
        qrJob?.cancel()
        qrJob = viewModelScope.launch {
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
                        generated = repository.getQrLogin(useLiteApp = true)
                        break
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        lastError = e.message ?: "网络错误"
                        android.util.Log.w("AppViewModel", "getQrLogin attempt $attempt failed: $lastError")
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
                        qrStatusText = "请用酷狗概念版扫码登录",
                    )
                }
                var pollFailures = 0
                while (isActive) {
                    delay(2000)
                    val result = try {
                        repository.checkQrLogin(qr.key, useLiteApp = true)
                    } catch (e: kotlinx.coroutines.CancellationException) {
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
                            if (it.qrStatusText != "请用酷狗概念版扫码登录") {
                                it.copy(qrStatusText = "请用酷狗概念版扫码登录")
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
                            PlaybackCoordinator.clearSessionExpired(context)
                            PlaybackCoordinator.update { it.copy(error = null) }
                            _state.update {
                                it.copy(
                                    loggedIn = true,
                                    reauthMode = false,
                                    sessionExpired = false,
                                    libraryTab = LibraryTab.PLAYLISTS,
                                    qrStatusText = "登录成功",
                                    message = "登录成功，正在加载歌单…",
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
        viewModelScope.launch {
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
                // 用当前 token 成功拉到歌单即可证明登录有效，自动清除此前误报的 sessionExpired 状态。
                val tokenProvenValid = playlists.isSuccess
                if (authExpired) {
                    PlaybackCoordinator.markSessionExpired(context, "酷狗登录状态已失效，请重新扫码登录")
                } else if (tokenProvenValid) {
                    PlaybackCoordinator.clearSessionExpired(context)
                }
                _state.update {
                    it.copy(
                        loadingLibrary = false,
                        sessionExpired = authExpired || (it.sessionExpired && !tokenProvenValid),
                        playlists = playlists.getOrDefault(_state.value.playlists),
                        history = (PlaybackCoordinator.recentSongs(context) + history.getOrDefault(emptyList()))
                            .distinctBy { it.id }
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
        viewModelScope.launch {
            try {
                val tracks = repository.getPlaylistTracks(playlist)
                if (_state.value.selectedPlaylist?.id == playlist.id) {
                    _state.update {
                        it.copy(
                            loadingTracks = false,
                            playlistTracks = tracks,
                            libraryError = if (tracks.isEmpty()) "这个歌单没有可播放歌曲" else null,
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

    /** 单次状态更新完成导航切换，避免电视端连续多次重组。 */
    fun openPlaylists() {
        _state.update {
            it.copy(
                tab = MainTab.LIBRARY,
                libraryTab = LibraryTab.PLAYLISTS,
                selectedPlaylist = null,
                playlistTracks = emptyList(),
                libraryError = null,
            )
        }
    }

    /** 单次状态更新完成导航切换，避免电视端连续多次重组。 */
    fun selectLibraryTab(tab: LibraryTab) {
        _state.update {
            it.copy(
                tab = MainTab.LIBRARY,
                libraryTab = tab,
                selectedPlaylist = if (tab == LibraryTab.PLAYLISTS) it.selectedPlaylist else null,
            )
        }
    }

    fun setLibraryTab(tab: LibraryTab) {
        _state.update {
            it.copy(
                libraryTab = tab,
                selectedPlaylist = if (tab == LibraryTab.PLAYLISTS) it.selectedPlaylist else null,
            )
        }
    }

    fun scanLocal() {
        if (_state.value.loadingLocal) return
        viewModelScope.launch {
            _state.update { it.copy(loadingLocal = true) }
            val songs = withContext(Dispatchers.IO) {
                runCatching { AppContainer.localScanner.scan() }.getOrDefault(emptyList())
            }
            _state.update {
                it.copy(
                    localSongs = songs,
                    loadingLocal = false,
                    localScanned = true,
                    message = "本地曲库扫描完成：${songs.size} 首",
                )
            }
        }
    }

    fun refreshLyricCacheStats() {
        viewModelScope.launch(Dispatchers.IO) {
            val (count, bytes) = repository.lyricCacheInfo()
            _state.update { it.copy(lyricCacheCount = count, lyricCacheBytes = bytes) }
        }
    }

    fun clearLyricCache() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearLyricCache()
            refreshLyricCacheStats()
            _state.update { it.copy(message = "已清除歌词缓存") }
        }
    }

    fun setSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    fun search() {
        val keyword = _state.value.searchQuery.trim()
        if (keyword.isEmpty()) return
        searchJob?.cancel()
        searchKeyword = keyword
        searchPageIndex = 0
        searchJob = viewModelScope.launch {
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
                val page = repository.searchPage(
                    keyword = keyword,
                    page = 1,
                    pageSize = SEARCH_PAGE_SIZE,
                )
                searchPageIndex = 1
                val results = page.songs
                val hasMore = results.isNotEmpty() && (
                    if (page.total > 0) {
                        results.size < page.total
                    } else {
                        results.size >= SEARCH_PAGE_SIZE
                    }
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
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is SessionExpiredException) {
                    PlaybackCoordinator.markSessionExpired(context, e.message ?: "登录已失效")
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

    /**
     * 动态加载下一页搜索结果（歌手等关键词可一直翻页到全部歌曲加载完成）。
     * [force] 为 true 时用于加载失败后手动重试。
     */
    fun loadMoreSearch(force: Boolean = false) {
        val current = _state.value
        if (current.searching || current.searchLoadingMore) return
        if (!force && !current.searchHasMore) return
        val keyword = searchKeyword
        if (keyword.isBlank()) return
        val nextPage = searchPageIndex + 1
        searchJob = viewModelScope.launch {
            _state.update { it.copy(searchLoadingMore = true) }
            try {
                val page = repository.searchPage(
                    keyword = keyword,
                    page = nextPage,
                    pageSize = SEARCH_PAGE_SIZE,
                )
                if (searchKeyword != keyword) return@launch
                searchPageIndex = nextPage
                val existing = _state.value.searchResults
                val seen = existing.map { it.id }.toMutableSet()
                val newSongs = page.songs.filter { seen.add(it.id) }
                val merged = existing + newSongs
                val hasMore = page.songs.isNotEmpty() && newSongs.isNotEmpty() && (
                    if (page.total > 0) {
                        merged.size < page.total
                    } else {
                        page.songs.size >= SEARCH_PAGE_SIZE
                    }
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
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (searchKeyword != keyword) return@launch
                if (e is SessionExpiredException) {
                    PlaybackCoordinator.markSessionExpired(context, e.message ?: "登录已失效")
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
        val added = PlaybackCoordinator.enqueue(context, songs)
        val message = when {
            !hadCurrent -> "已开始播放并加入播放队列"
            added > 0 -> "已加入播放队列（$added 首）"
            else -> "所选歌曲已在播放队列中"
        }
        _state.update { it.copy(infoMessage = message) }
    }

    fun startReauth() {
        qrJob?.cancel()
        _state.update {
            it.copy(
                reauthMode = true,
                qrLoading = false,
                qrStatusText = "",
                qrInfo = null,
            )
        }
    }

    fun cancelReauth() {
        qrJob?.cancel()
        _state.update {
            it.copy(
                reauthMode = false,
                qrLoading = false,
                qrStatusText = "",
                qrInfo = null,
            )
        }
    }

    fun clearInfoMessage() {
        _state.update { it.copy(infoMessage = null) }
    }

    private fun currentVersionName(): String =
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().ifBlank { "0.0.0" }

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
        viewModelScope.launch { checkUpdateInternal(manual) }
    }

    private suspend fun checkUpdateInternal(manual: Boolean) {
        if (_state.value.updateChecking) return
        _state.update { it.copy(updateChecking = true, updateFeedback = null) }
        val result = runCatching {
            UpdateChecker(UpdatePlatform.ANDROID).check(currentVersionName())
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
                val feedback = "当前已是最新版本（v${result.latestVersion ?: currentVersionName()}）"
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

    private companion object {
        const val UPDATE_AUTO_CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L
    }

    fun setTvModeManual(enabled: Boolean) {
        appSettings.tvModeManual = enabled
        _state.update { it.copy(tvModeManual = enabled) }
    }

    fun setDarkModeMode(mode: String) {
        val normalized = if (mode in setOf("system", "light", "dark")) mode else "system"
        appSettings.darkModeMode = normalized
        _state.update { it.copy(darkModeMode = normalized) }
    }

    fun setEinkModeEnabled(enabled: Boolean) {
        appSettings.einkModeEnabled = enabled
        AppearanceRuntime.einkModeEnabled = enabled
        AppearanceRuntime.notifyChanged()
        _state.update {
            it.copy(
                einkModeEnabled = enabled,
                infoMessage = if (enabled) {
                    "已开启墨水屏模式"
                } else {
                    "已关闭墨水屏模式"
                },
            )
        }
    }

    fun setThemeColorMode(mode: String) {
        appSettings.themeColorMode = mode
        _state.update { it.copy(themeColorMode = mode) }
        // 图标背景色选择“跟随主题”时同步切换桌面图标
        if (_state.value.iconBackgroundMode == AppIconManager.MODE_THEME) {
            viewModelScope.launch(Dispatchers.IO) {
                AppIconManager.apply(context, AppIconManager.MODE_THEME, mode)
            }
        }
    }

    fun setIconBackgroundMode(mode: String) {
        val normalized = AppIconManager.normalize(mode)
        appSettings.iconBackgroundMode = normalized
        _state.update { it.copy(iconBackgroundMode = normalized) }
        viewModelScope.launch(Dispatchers.IO) {
            AppIconManager.apply(context, normalized, _state.value.themeColorMode)
            _state.update { it.copy(infoMessage = "桌面图标背景色已更新") }
        }
    }

    fun setPlayerStyle(style: String) {
        val safe = PlayerStyles.normalize(style)
        appSettings.playerStyle = safe
        _state.update { it.copy(playerStyle = safe) }
    }

    fun setLyricHighlightStyle(style: String) {
        appSettings.lyricHighlightStyle = style
        _state.update { it.copy(lyricHighlightStyle = style) }
    }

    fun setLyricFontScale(scale: Float) {
        val safe = scale.coerceIn(0.8f, 1.5f)
        appSettings.lyricFontScale = safe
        _state.update { it.copy(lyricFontScale = safe) }
    }

    fun setTvFullHeightPanel(enabled: Boolean) {
        appSettings.tvFullHeightPanel = enabled
        _state.update { it.copy(tvFullHeightPanel = enabled) }
    }

    fun setScreensaverScene(scene: String) {
        val safe = ScreensaverScenes.normalize(scene)
        appSettings.screensaverScene = safe
        _state.update { it.copy(screensaverScene = safe) }
    }

    fun setTvScreensaverTimeoutMin(minutes: Int) {
        val safe = minutes.coerceIn(0, 60)
        appSettings.tvScreensaverTimeoutMin = safe
        _state.update { it.copy(tvScreensaverTimeoutMin = safe) }
    }

    fun setScreensaverVisible(visible: Boolean) {
        lastUserActivityAtMs = System.currentTimeMillis()
        _state.update { it.copy(screensaverVisible = visible) }
    }

    fun setEqEnabled(enabled: Boolean) {
        appSettings.eqEnabled = enabled
        _state.update { it.copy(eqEnabled = enabled) }
        runCatching {
            context.startService(
                android.content.Intent(context, com.muvocal.app.playback.PlaybackService::class.java)
                    .setAction(com.muvocal.app.playback.PlaybackService.ACTION_APPLY_PLAYBACK_OPTIONS),
            )
        }
        _state.update { it.copy(infoMessage = if (enabled) "已开启均衡器音效" else "已关闭均衡器音效") }
    }

    fun setUseStandardIdentity(enabled: Boolean) {
        appSettings.useStandardIdentity = enabled
        _state.update { it.copy(useStandardIdentity = enabled) }
        loadLibrary()
    }

    fun createPlaylist(name: String) {
        val clean = name.trim()
        if (clean.isEmpty() || _state.value.playlistMutationBusy) return
        viewModelScope.launch {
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
                if (e is SessionExpiredException) PlaybackCoordinator.markSessionExpired(context, e.message.orEmpty())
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
            _state.update { it.copy(infoMessage = "该歌单缺少 listid，暂不支持直接写入") }
            return
        }
        viewModelScope.launch {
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
                if (e is SessionExpiredException) PlaybackCoordinator.markSessionExpired(context, e.message.orEmpty())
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
            _state.update { it.copy(infoMessage = "该歌单缺少 listid，无法从此歌单移除") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(playlistMutationBusy = true) }
            try {
                withContext(Dispatchers.IO) { repository.removeSongsFromPlaylist(listId, songs) }
                val removedIds = songs.map { it.id }.toSet()
                _state.update {
                    val nextTracks = it.playlistTracks.filterNot { s -> s.id in removedIds }
                    it.copy(
                        playlistTracks = nextTracks,
                        playlists = it.playlists.map { p ->
                            if (p.id == playlist.id) p.copy(songCount = (p.songCount - songs.size).coerceAtLeast(0)) else p
                        },
                        infoMessage = "已从「${playlist.name}」移除 ${songs.size} 首歌曲",
                    )
                }
            } catch (e: Exception) {
                if (e is SessionExpiredException) PlaybackCoordinator.markSessionExpired(context, e.message.orEmpty())
                _state.update { it.copy(infoMessage = e.message ?: "移除歌曲失败（可能非本人创建的歌单）") }
            } finally {
                _state.update { it.copy(playlistMutationBusy = false) }
            }
        }
    }

    fun play(songs: List<Song>, index: Int) {
        PlaybackCoordinator.play(context, songs, index)
    }

    fun playLocal(uri: Uri) {
        val rawName = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "本地音频"
        val name = rawName.substringBeforeLast('.').ifBlank { rawName }
        val song = Song(
            id = "local:$uri",
            name = name,
            artist = "本地文件",
            album = "本地音乐",
            hash = "",
            localUri = uri.toString(),
        )
        PlaybackCoordinator.play(context, listOf(song), 0)
    }

    fun setFullPlayer(show: Boolean) {
        _state.update { it.copy(showFullPlayer = show) }
    }

    fun setNotificationLyricEnabled(enabled: Boolean) {
        PlaybackCoordinator.setNotificationLyricEnabled(context, enabled)
    }

    private fun captureSettingsSnapshot(): SettingsSnapshot {
        val cache = AppContainer.cacheManager
        return SettingsSnapshot(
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
            autoCacheEnabled = cache.state.value.autoCacheEnabled,
            maxCacheMb = (cache.state.value.maxBytes / (1024L * 1024L)).toInt(),
        )
    }

    fun exportSettings(uri: Uri) {
        if (_state.value.settingsBackupBusy) return
        viewModelScope.launch {
            _state.update { it.copy(settingsBackupBusy = true) }
            try {
                val json = SettingsBackupCodec.encode(captureSettingsSnapshot(), System.currentTimeMillis())
                withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openOutputStream(uri, "wt")
                        ?: throw IllegalStateException("系统无法打开目标文件")
                    stream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                }
                _state.update { it.copy(infoMessage = "已导出设置备份文件") }
            } catch (e: Exception) {
                _state.update { it.copy(infoMessage = "导出备份失败：${e.message ?: "无法写入文件"}") }
            } finally {
                _state.update { it.copy(settingsBackupBusy = false) }
            }
        }
    }

    fun importSettings(uri: Uri) {
        if (_state.value.settingsBackupBusy) return
        viewModelScope.launch {
            _state.update { it.copy(settingsBackupBusy = true) }
            try {
                // 先完整读取与校验编解码，成功后再落盘，避免半途中断污染当前设置。
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val buffer = ByteArray(256 * 1024 + 1)
                        var total = 0
                        while (total < buffer.size) {
                            val n = input.read(buffer, total, buffer.size - total)
                            if (n < 0) break
                            total += n
                        }
                        if (total > 256 * 1024) throw IllegalArgumentException("备份文件过大，已拒绝导入")
                        String(buffer, 0, total, Charsets.UTF_8)
                    } ?: throw IllegalArgumentException("无法读取所选文件")
                }
                val snapshot = SettingsBackupCodec.decode(raw, captureSettingsSnapshot())
                applySettingsSnapshot(snapshot)
                _state.update {
                    it.copy(
                        tvModeManual = snapshot.tvModeManual,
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

        val cache = AppContainer.cacheManager
        cache.setAutoCacheEnabled(snapshot.autoCacheEnabled)
        cache.setMaxSizeMb(snapshot.maxCacheMb)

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
        runCatching {
            context.startService(
                android.content.Intent(context, PlaybackService::class.java)
                    .setAction(PlaybackService.ACTION_APPLY_PLAYBACK_OPTIONS),
            )
        }
        runCatching {
            context.startService(
                android.content.Intent(context, PlaybackService::class.java)
                    .setAction(PlaybackService.ACTION_REFRESH_METADATA),
            )
        }
    }

    fun logout() {
        qrJob?.cancel()
        PlaybackCoordinator.stop(context)
        session.logout()
        PlaybackCoordinator.clearSessionExpired(context)
        _state.value = AppUiState(
            loggedIn = false,
            libraryTab = LibraryTab.LOCAL,
            tvModeManual = appSettings.tvModeManual,
            eqEnabled = appSettings.eqEnabled,
            useStandardIdentity = appSettings.useStandardIdentity,
        )
    }

    fun dismissMessage() {
        _state.update { it.copy(message = null) }
    }
}
