package com.muvocal.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 外观与屏保设置的轻量运行时快照：供主题（包裹在 ViewModel 之外）即时订阅变化。
 */
object AppearanceRuntime {
    @Volatile var darkModeMode: String = "system"
    @Volatile var einkModeEnabled: Boolean = false
    @Volatile var themeColorMode: String = "cover"
    @Volatile var lyricHighlightStyle: String = "gradient"
    @Volatile var lyricFontScale: Float = 1.0f
    @Volatile var tvFullHeightPanel: Boolean = true
    @Volatile var tvScreensaverTimeoutMin: Int = 5
    @Volatile var screensaverScene: String = "classic"

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    fun syncFrom(settings: AppSettings) {
        var changed = false
        fun update(current: String, next: String, set: (String) -> Unit) {
            if (current != next) { set(next); changed = true }
        }
        update(darkModeMode, settings.darkModeMode) { darkModeMode = it }
        if (einkModeEnabled != settings.einkModeEnabled) {
            einkModeEnabled = settings.einkModeEnabled
            changed = true
        }
        update(themeColorMode, settings.themeColorMode) { themeColorMode = it }
        update(lyricHighlightStyle, settings.lyricHighlightStyle) { lyricHighlightStyle = it }
        if (lyricFontScale != settings.lyricFontScale) { lyricFontScale = settings.lyricFontScale; changed = true }
        if (tvFullHeightPanel != settings.tvFullHeightPanel) { tvFullHeightPanel = settings.tvFullHeightPanel; changed = true }
        if (tvScreensaverTimeoutMin != settings.tvScreensaverTimeoutMin) {
            tvScreensaverTimeoutMin = settings.tvScreensaverTimeoutMin
            changed = true
        }
        if (screensaverScene != settings.screensaverScene) {
            screensaverScene = settings.screensaverScene
            changed = true
        }
        if (changed) _revision.value = _revision.value + 1
    }

    fun notifyChanged() {
        _revision.value = _revision.value + 1
    }
}

/**
 * 平台无关的应用设置：Android 端由 SharedPreferences 支撑，桌面端由 JSON 文件支撑。
 */
class AppSettings(
    private val store: KeyValueStore,
    private val defaultEinkDevice: Boolean = false,
    private val defaultLocalMusicFolders: String = "",
) {
    init {
        AppearanceRuntime.syncFrom(this)
    }

    var preferredQuality: String
        get() = store.getString(KEY_QUALITY, "flac") ?: "flac"
        set(value) = store.putString(KEY_QUALITY, value)

    var lyricOffsetMs: Long
        get() = store.getLong(KEY_LYRIC_OFFSET, 0L)
        set(value) = store.putLong(KEY_LYRIC_OFFSET, value)

    var notificationLyricEnabled: Boolean
        get() = store.getBoolean(KEY_NOTIFICATION_LYRIC, true)
        set(value) = store.putBoolean(KEY_NOTIFICATION_LYRIC, value)

    var bluetoothStandardMetadata: Boolean
        get() = store.getBoolean(KEY_BLUETOOTH_STANDARD, false)
        set(value) = store.putBoolean(KEY_BLUETOOTH_STANDARD, value)

    var floatingLyricsEnabled: Boolean
        get() = store.getBoolean(KEY_FLOATING_LYRICS, false)
        set(value) = store.putBoolean(KEY_FLOATING_LYRICS, value)

    var repeatMode: String
        get() = store.getString(KEY_REPEAT, "off") ?: "off"
        set(value) = store.putString(KEY_REPEAT, value)

    var shuffleEnabled: Boolean
        get() = store.getBoolean(KEY_SHUFFLE, false)
        set(value) = store.putBoolean(KEY_SHUFFLE, value)

    var playbackSpeed: Float
        get() = store.getFloat(KEY_SPEED, 1.0f)
        set(value) = store.putFloat(KEY_SPEED, value)

    var sleepTimerEndMs: Long
        get() = store.getLong(KEY_SLEEP_END, 0L)
        set(value) = store.putLong(KEY_SLEEP_END, value)

    var useStandardIdentity: Boolean
        get() = store.getBoolean(KEY_USE_STANDARD, true)
        set(value) = store.putBoolean(KEY_USE_STANDARD, value)

    var tvModeManual: Boolean
        get() = store.getBoolean(KEY_TV_MODE_MANUAL, false)
        set(value) = store.putBoolean(KEY_TV_MODE_MANUAL, value)

    var eqEnabled: Boolean
        get() = store.getBoolean(KEY_EQ_ENABLED, false)
        set(value) = store.putBoolean(KEY_EQ_ENABLED, value)

    var lyricScriptMode: String
        get() = store.getString(KEY_LYRIC_SCRIPT_MODE, "original") ?: "original"
        set(value) = store.putString(KEY_LYRIC_SCRIPT_MODE, value)

    var darkModeMode: String
        get() = store.getString(KEY_DARK_MODE_MODE, "system") ?: "system"
        set(value) {
            store.putString(KEY_DARK_MODE_MODE, value)
            AppearanceRuntime.darkModeMode = value
            AppearanceRuntime.notifyChanged()
        }

    var themeColorMode: String
        get() = store.getString(KEY_THEME_COLOR_MODE, "cover") ?: "cover"
        set(value) {
            store.putString(KEY_THEME_COLOR_MODE, value)
            AppearanceRuntime.themeColorMode = value
            AppearanceRuntime.notifyChanged()
        }

    var einkModeEnabled: Boolean
        get() = store.getBoolean(KEY_EINK_MODE_ENABLED, defaultEinkDevice)
        set(value) = store.putBoolean(KEY_EINK_MODE_ENABLED, value)

    var iconBackgroundMode: String
        get() = store.getString(KEY_ICON_BACKGROUND_MODE, "theme") ?: "theme"
        set(value) = store.putString(KEY_ICON_BACKGROUND_MODE, value)

    /** 全屏播放器样式：default / ipod / walkman */
    var playerStyle: String
        get() = store.getString(KEY_PLAYER_STYLE, "default") ?: "default"
        set(value) = store.putString(KEY_PLAYER_STYLE, value)

    var lyricHighlightStyle: String
        get() = store.getString(KEY_LYRIC_HIGHLIGHT_STYLE, "gradient") ?: "gradient"
        set(value) {
            store.putString(KEY_LYRIC_HIGHLIGHT_STYLE, value)
            AppearanceRuntime.lyricHighlightStyle = value
            AppearanceRuntime.notifyChanged()
        }

    var lyricFontScale: Float
        get() = store.getFloat(KEY_LYRIC_FONT_SCALE, 1.0f)
        set(value) {
            store.putFloat(KEY_LYRIC_FONT_SCALE, value)
            AppearanceRuntime.lyricFontScale = value
            AppearanceRuntime.notifyChanged()
        }

    var tvFullHeightPanel: Boolean
        get() = store.getBoolean(KEY_TV_FULL_HEIGHT_PANEL, true)
        set(value) {
            store.putBoolean(KEY_TV_FULL_HEIGHT_PANEL, value)
            AppearanceRuntime.tvFullHeightPanel = value
            AppearanceRuntime.notifyChanged()
        }

    var tvScreensaverTimeoutMin: Int
        get() = store.getInt(KEY_TV_SCREENSAVER_TIMEOUT, 5)
        set(value) {
            store.putInt(KEY_TV_SCREENSAVER_TIMEOUT, value)
            AppearanceRuntime.tvScreensaverTimeoutMin = value
            AppearanceRuntime.notifyChanged()
        }

    var screensaverScene: String
        get() = store.getString(KEY_SCREENSAVER_SCENE, "classic") ?: "classic"
        set(value) {
            store.putString(KEY_SCREENSAVER_SCENE, value)
            AppearanceRuntime.screensaverScene = value
            AppearanceRuntime.notifyChanged()
        }

    /** 本地音乐扫描目录（分号分隔），Android 端不使用，桌面端默认用户音乐目录。 */
    var localMusicFolders: String
        get() = store.getString(KEY_LOCAL_MUSIC_FOLDERS, defaultLocalMusicFolders) ?: defaultLocalMusicFolders
        set(value) = store.putString(KEY_LOCAL_MUSIC_FOLDERS, value)

    /** 桌面端自定义缓存文件夹（为空表示未启用自定义位置）。 */
    var customCacheDir: String
        get() = store.getString(KEY_CUSTOM_CACHE_DIR, "") ?: ""
        set(value) = store.putString(KEY_CUSTOM_CACHE_DIR, value)

    /** 桌面端桌面歌词开关。 */
    var desktopLyricsEnabled: Boolean
        get() = store.getBoolean(KEY_DESKTOP_LYRICS, false)
        set(value) = store.putBoolean(KEY_DESKTOP_LYRICS, value)

    /** 桌面歌词锁定：鼠标穿透，不拦截桌面点击。 */
    var desktopLyricsLocked: Boolean
        get() = store.getBoolean(KEY_DESKTOP_LYRICS_LOCKED, false)
        set(value) = store.putBoolean(KEY_DESKTOP_LYRICS_LOCKED, value)

    /** 桌面歌词独立字号缩放（0.6–2.0）。 */
    var desktopLyricsFontScale: Float
        get() = store.getFloat(KEY_DESKTOP_LYRICS_FONT_SCALE, 1.0f)
        set(value) = store.putFloat(KEY_DESKTOP_LYRICS_FONT_SCALE, value)

    /** 桌面歌词整体不透明度（0.25–1.0）。 */
    var desktopLyricsOpacity: Float
        get() = store.getFloat(KEY_DESKTOP_LYRICS_OPACITY, 0.9f)
        set(value) = store.putFloat(KEY_DESKTOP_LYRICS_OPACITY, value)

    /** 桌面歌词是否显示译文。 */
    var desktopLyricsShowTranslation: Boolean
        get() = store.getBoolean(KEY_DESKTOP_LYRICS_TRANSLATION, true)
        set(value) = store.putBoolean(KEY_DESKTOP_LYRICS_TRANSLATION, value)

    /** 桌面歌词是否显示下一行预告。 */
    var desktopLyricsShowNextLine: Boolean
        get() = store.getBoolean(KEY_DESKTOP_LYRICS_NEXT_LINE, true)
        set(value) = store.putBoolean(KEY_DESKTOP_LYRICS_NEXT_LINE, value)

    /** 桌面歌词是否总在最前。 */
    var desktopLyricsAlwaysOnTop: Boolean
        get() = store.getBoolean(KEY_DESKTOP_LYRICS_ON_TOP, true)
        set(value) = store.putBoolean(KEY_DESKTOP_LYRICS_ON_TOP, value)

    /** 桌面歌词悬浮窗位置（逻辑 dp，-1 表示未保存）。 */
    var desktopLyricsPosX: Int
        get() = store.getInt(KEY_DESKTOP_LYRICS_POS_X, -1)
        set(value) = store.putInt(KEY_DESKTOP_LYRICS_POS_X, value)

    var desktopLyricsPosY: Int
        get() = store.getInt(KEY_DESKTOP_LYRICS_POS_Y, -1)
        set(value) = store.putInt(KEY_DESKTOP_LYRICS_POS_Y, value)

    /** 桌面端系统集成：Windows 系统媒体控制（SMTC）与全局快捷键/媒体键。 */
    var desktopMediaControlsEnabled: Boolean
        get() = store.getBoolean(KEY_DESKTOP_MEDIA_CONTROLS, true)
        set(value) = store.putBoolean(KEY_DESKTOP_MEDIA_CONTROLS, value)

    /** 桌面端屏保：播放中空闲时自动进入全屏屏保。 */
    var desktopScreensaverEnabled: Boolean
        get() = store.getBoolean(KEY_DESKTOP_SCREENSAVER_ENABLED, true)
        set(value) = store.putBoolean(KEY_DESKTOP_SCREENSAVER_ENABLED, value)

    /** 桌面端屏保样式：classic 黑胶经典 / rhythm 律动歌词。 */
    var desktopScreensaverStyle: String
        get() = store.getString(KEY_DESKTOP_SCREENSAVER_STYLE, "classic") ?: "classic"
        set(value) = store.putString(KEY_DESKTOP_SCREENSAVER_STYLE, value)

    /** 桌面端屏保自动触发时间（分钟）。 */
    var desktopScreensaverIdleMinutes: Int
        get() = store.getInt(KEY_DESKTOP_SCREENSAVER_IDLE_MINUTES, 3)
        set(value) = store.putInt(KEY_DESKTOP_SCREENSAVER_IDLE_MINUTES, value)

    /** 桌面端酷狗账号登录功能开关：默认关闭（免登录直接使用），需在设置页手动开启。 */
    var kugouLoginEnabled: Boolean
        get() = store.getBoolean(KEY_KUGOU_LOGIN_ENABLED, false)
        set(value) = store.putBoolean(KEY_KUGOU_LOGIN_ENABLED, value)

    /** 桌面端登录平台偏好：false=酷狗音乐（标准），true=酷狗概念版。 */
    var kugouLiteLoginEnabled: Boolean
        get() = store.getBoolean(KEY_KUGOU_LITE_LOGIN_ENABLED, false)
        set(value) = store.putBoolean(KEY_KUGOU_LITE_LOGIN_ENABLED, value)

    /** 上次自动检查 GitHub 更新的时间（毫秒），用于限制自动检查频率。 */
    var lastUpdateCheckAt: Long
        get() = store.getLong(KEY_UPDATE_LAST_CHECK_AT, 0L)
        set(value) = store.putLong(KEY_UPDATE_LAST_CHECK_AT, value)

    /** 用户选择忽略的版本号：该版本不再自动弹窗提醒（手动检查仍会提示）。 */
    var skippedUpdateVersion: String
        get() = store.getString(KEY_UPDATE_SKIPPED_VERSION, "") ?: ""
        set(value) = store.putString(KEY_UPDATE_SKIPPED_VERSION, value)

    private companion object {
        const val KEY_QUALITY = "preferred_quality"
        const val KEY_LYRIC_OFFSET = "lyric_offset_ms"
        const val KEY_NOTIFICATION_LYRIC = "notification_lyric_enabled"
        const val KEY_BLUETOOTH_STANDARD = "bluetooth_standard_metadata"
        const val KEY_FLOATING_LYRICS = "floating_lyrics_enabled"
        const val KEY_REPEAT = "repeat_mode"
        const val KEY_SHUFFLE = "shuffle_enabled"
        const val KEY_SPEED = "playback_speed"
        const val KEY_SLEEP_END = "sleep_timer_end_ms"
        const val KEY_USE_STANDARD = "use_standard_identity"
        const val KEY_TV_MODE_MANUAL = "tv_mode_manual"
        const val KEY_EQ_ENABLED = "eq_enabled"
        const val KEY_LYRIC_SCRIPT_MODE = "lyric_script_mode"
        const val KEY_DARK_MODE_MODE = "dark_mode_mode"
        const val KEY_THEME_COLOR_MODE = "theme_color_mode"
        const val KEY_ICON_BACKGROUND_MODE = "icon_background_mode"
        const val KEY_EINK_MODE_ENABLED = "eink_mode_enabled"
        const val KEY_PLAYER_STYLE = "player_style"
        const val KEY_LYRIC_HIGHLIGHT_STYLE = "lyric_highlight_style"
        const val KEY_LYRIC_FONT_SCALE = "lyric_font_scale"
        const val KEY_TV_FULL_HEIGHT_PANEL = "tv_full_height_panel"
        const val KEY_TV_SCREENSAVER_TIMEOUT = "tv_screensaver_timeout_min"
        const val KEY_SCREENSAVER_SCENE = "screensaver_scene"
        const val KEY_LOCAL_MUSIC_FOLDERS = "local_music_folders"
        const val KEY_CUSTOM_CACHE_DIR = "custom_cache_dir"
        const val KEY_DESKTOP_LYRICS = "desktop_lyrics_enabled"
        const val KEY_DESKTOP_LYRICS_LOCKED = "desktop_lyrics_locked"
        const val KEY_DESKTOP_LYRICS_FONT_SCALE = "desktop_lyrics_font_scale"
        const val KEY_DESKTOP_LYRICS_OPACITY = "desktop_lyrics_opacity"
        const val KEY_DESKTOP_LYRICS_TRANSLATION = "desktop_lyrics_show_translation"
        const val KEY_DESKTOP_LYRICS_NEXT_LINE = "desktop_lyrics_show_next_line"
        const val KEY_DESKTOP_LYRICS_ON_TOP = "desktop_lyrics_always_on_top"
        const val KEY_DESKTOP_LYRICS_POS_X = "desktop_lyrics_pos_x"
        const val KEY_DESKTOP_LYRICS_POS_Y = "desktop_lyrics_pos_y"
        const val KEY_DESKTOP_MEDIA_CONTROLS = "desktop_media_controls_enabled"
        const val KEY_DESKTOP_SCREENSAVER_ENABLED = "desktop_screensaver_enabled"
        const val KEY_DESKTOP_SCREENSAVER_STYLE = "desktop_screensaver_style"
        const val KEY_DESKTOP_SCREENSAVER_IDLE_MINUTES = "desktop_screensaver_idle_minutes"
        const val KEY_KUGOU_LOGIN_ENABLED = "kugou_login_enabled"
        const val KEY_KUGOU_LITE_LOGIN_ENABLED = "kugou_lite_login_enabled"
        const val KEY_UPDATE_LAST_CHECK_AT = "update_last_check_at"
        const val KEY_UPDATE_SKIPPED_VERSION = "update_skipped_version"
    }
}
