package com.muvocal.desktop

import com.muvocal.app.data.AppSettings
import com.muvocal.app.data.AudioCacheManager
import com.muvocal.app.data.ExternalStorageDir
import com.muvocal.app.data.KugouRepository
import com.muvocal.app.data.KugouSession
import com.muvocal.app.data.ListeningHistoryStore
import com.muvocal.desktop.data.DesktopLocalMusicScanner
import com.muvocal.desktop.data.DesktopPaths
import com.muvocal.desktop.data.DpapiTokenCipher
import com.muvocal.desktop.data.JsonKeyValueStore
import com.muvocal.desktop.playback.DesktopAudioEngine
import com.muvocal.desktop.playback.DesktopPlaybackController
import com.muvocal.desktop.playback.PlaybackCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/**
 * Windows 桌面端依赖装配：所有平台实现（JSON 存储、DPAPI、Java Sound 引擎）在此注入共享核心。
 */
object DesktopAppContainer {
    lateinit var settings: AppSettings
        private set
    lateinit var session: KugouSession
        private set
    lateinit var repository: KugouRepository
        private set
    lateinit var cacheManager: AudioCacheManager
        private set
    lateinit var localScanner: DesktopLocalMusicScanner
        private set
    lateinit var engine: DesktopAudioEngine
        private set
    lateinit var recentStore: JsonKeyValueStore
        private set
    lateinit var listeningHistory: ListeningHistoryStore
        private set
    lateinit var controller: DesktopPlaybackController
        private set
    val backgroundScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var initialized = false

    fun init() {
        if (initialized) return
        initialized = true
        settings = AppSettings(
            store = JsonKeyValueStore(DesktopPaths.settingsFile),
            defaultEinkDevice = false,
            defaultLocalMusicFolders = DesktopPaths.defaultMusicDir,
        )
        session = KugouSession(
            store = JsonKeyValueStore(DesktopPaths.sessionFile),
            tokenCipher = DpapiTokenCipher(),
        )
        repository = KugouRepository(session, DesktopPaths.repoDir)
        cacheManager = AudioCacheManager(
            internalDir = DesktopPaths.dataRoot,
            prefs = JsonKeyValueStore(DesktopPaths.cachePrefsFile),
            internalLabel = "应用数据目录",
            externalDirsProvider = {
                val custom = settings.customCacheDir.takeIf { it.isNotBlank() }?.let { File(it) }
                if (custom != null) listOf(ExternalStorageDir("自定义文件夹", custom)) else emptyList()
            },
        )
        localScanner = DesktopLocalMusicScanner { parseFolders(settings.localMusicFolders) }
        engine = DesktopAudioEngine()
        recentStore = JsonKeyValueStore(DesktopPaths.recentFile)
        listeningHistory = ListeningHistoryStore(
            JsonKeyValueStore(DesktopPaths.listeningHistoryFile),
        )
        controller = DesktopPlaybackController(
            repository = repository,
            cacheManager = cacheManager,
            localScanner = localScanner,
            engine = engine,
            settings = settings,
            scope = backgroundScope,
            listeningHistory = listeningHistory,
        )
        PlaybackCoordinator.init(settings, controller, recentStore)
    }

    fun parseFolders(raw: String): List<File> =
        raw.split(';', '\n').map { it.trim() }.filter { it.isNotEmpty() }.map { File(it) }

    fun localFolders(): List<File> = parseFolders(settings.localMusicFolders)
}
