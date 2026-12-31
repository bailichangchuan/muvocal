package com.muvocal.desktop.data

import java.io.File

/**
 * Windows 桌面端路径布局：所有数据（配置、会话、缓存、歌词缓存、临时文件、默认歌曲目录）统一放在
 * 安装目录下的 data 子目录中，不写入 C 盘用户目录、不跨盘拆分。
 * - 安装目录：由 jpackage 启动器属性 jpackage.app-path 推导（即用户安装时选择的安装路径）；
 * - 用户显式指定：可通过环境变量 MUVOCAL_DATA_DIR 覆盖数据根目录；
 * - 开发模式（gradle :desktop:run 无 jpackage.app-path）：回退到当前工作目录下的 data 子目录。
 */
object DesktopPaths {
    /** 程序安装（或开发运行）目录。 */
    val installDir: File by lazy {
        val appPath = System.getProperty("jpackage.app-path")?.takeIf { it.isNotBlank() }
        if (appPath != null) {
            File(appPath).absoluteFile.parentFile ?: File(".").absoluteFile
        } else {
            File(System.getProperty("user.dir") ?: ".").absoluteFile
        }
    }

    /** 数据根目录：默认 <安装目录>/data；可用 MUVOCAL_DATA_DIR 环境变量显式指定。 */
    val dataRoot: File by lazy {
        val override = System.getenv("MUVOCAL_DATA_DIR")?.takeIf { it.isNotBlank() }
        val root = if (override != null) File(override) else File(installDir, "data")
        root.apply { mkdirs() }
    }

    val settingsFile: File get() = File(dataRoot, "settings.json")
    val sessionFile: File get() = File(dataRoot, "session.json")
    val cachePrefsFile: File get() = File(dataRoot, "cache_prefs.json")
    val recentFile: File get() = File(dataRoot, "recent.json")
    val listeningHistoryFile: File get() = File(dataRoot, "listening_history.json")
    val repoDir: File get() = File(dataRoot, "repo").apply { mkdirs() }
    val playbackTempDir: File get() = File(dataRoot, "playback_tmp").apply { mkdirs() }
    val audioCacheDir: File get() = File(dataRoot, "audio_cache").apply { mkdirs() }
    val nativeDir: File get() = File(dataRoot, "native").apply { mkdirs() }

    /** 默认歌曲目录：<数据目录>/music，同样位于安装路径内。 */
    val musicDir: File get() = File(dataRoot, "music").apply { mkdirs() }

    val defaultMusicDir: String
        get() = musicDir.absolutePath
}
