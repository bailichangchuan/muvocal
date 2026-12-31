package com.muvocal.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muvocal.app.data.AUDIO_CACHE_MAX_MB
import com.muvocal.app.data.AUDIO_CACHE_MIN_MB
import com.muvocal.app.data.ListeningPeriodStats
import com.muvocal.app.data.ListeningRecord
import com.muvocal.app.data.ListeningStatPeriod
import com.muvocal.app.data.ListeningStats
import com.muvocal.app.data.ListeningWeekHeat
import com.muvocal.desktop.DesktopAppContainer
import com.muvocal.desktop.DesktopLifecycle
import com.muvocal.desktop.Uninstaller
import com.muvocal.desktop.data.DesktopAppInfo
import com.muvocal.desktop.data.DesktopPaths
import com.muvocal.desktop.playback.PlaybackCoordinator
import java.io.File
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val CACHE_SIZE_PRESETS_MB = listOf(500, 1024, 2048, 4096)
private val SPEED_PRESETS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

@Composable
fun SettingsScreen(viewModel: DesktopAppViewModel, state: AppUiState) {
    val cacheManager = DesktopAppContainer.cacheManager
    val cacheState by cacheManager.state.collectAsState()
    val playback by rememberSettingsPlayback()
    val scrollState = rememberScrollState()
    var showCustomCacheDialog by remember { mutableStateOf(false) }
    var showUninstallDialog by remember { mutableStateOf(false) }
    var uninstallTarget by remember { mutableStateOf<Uninstaller.InstalledProduct?>(null) }
    var uninstallError by remember { mutableStateOf<String?>(null) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    val historyStore = DesktopAppContainer.listeningHistory
    var showListeningHistory by remember { mutableStateOf(false) }
    var historyRecords by remember { mutableStateOf(emptyList<ListeningRecord>()) }
    var historyCount by remember { mutableStateOf(historyStore.records().size) }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 24.dp, vertical = 22.dp),
    ) {
        Text("设置", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(14.dp))

        // 账号与登录（默认不要求登录，需在此手动开启）
        HyperSectionTitle("账号与登录")
        Spacer(Modifier.height(8.dp))
        HyperCard(cornerRadius = 24.dp, contentPadding = PaddingValues(4.dp)) {
            val liteAccount = DesktopAppContainer.session.tokenAppId == "3116"
            val loginSwitchOn = state.loggedIn || state.kugouLoginEnabled
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HyperSettingRow(
                    icon = Icons.Default.Person,
                    iconBg = HyperBlue.copy(alpha = 0.12f),
                    iconTint = HyperBlue,
                    title = "酷狗账号登录",
                    summary = when {
                        state.loggedIn -> "${if (liteAccount) "酷狗概念版" else "酷狗音乐"} · ID ${DesktopAppContainer.session.userId}"
                        state.kugouLoginEnabled -> "未登录"
                        else -> "免登录"
                    },
                    trailing = {
                        HyperPillSwitch(
                            checked = loginSwitchOn,
                            onCheckedChange = { enabled ->
                                if (!enabled && state.loggedIn) {
                                    showLogoutConfirm = true
                                } else {
                                    viewModel.setKugouLoginEnabled(enabled)
                                }
                            },
                        )
                    },
                )
                if (!state.loggedIn) {
                    SettingBlock(title = "登录平台") {
                        HyperSegmentedControl(
                            options = listOf("酷狗音乐" to "standard", "酷狗概念版" to "lite"),
                            selected = if (state.liteLoginEnabled) "lite" else "standard",
                            onSelect = { viewModel.setLiteLoginEnabled(it == "lite") },
                        )
                    }
                    Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HyperPillButton(
                            text = "扫码登录",
                            icon = Icons.Default.Person,
                            primary = true,
                            onClick = { viewModel.openLoginPage() },
                        )
                        if (state.kugouLoginEnabled) {
                            HyperPillButton(
                                text = "关闭登录",
                                danger = true,
                                onClick = { viewModel.setKugouLoginEnabled(false) },
                            )
                        }
                    }
                } else {
                    Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HyperPillButton(text = "重新登录", icon = Icons.Default.Refresh, onClick = { viewModel.startReauth() })
                        HyperPillButton(text = "退出登录", icon = Icons.Default.ExitToApp, danger = true, onClick = { showLogoutConfirm = true })
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))

        // 播放与音质
        HyperSectionTitle("播放与音质")
        Spacer(Modifier.height(8.dp))
        HyperCard(cornerRadius = 24.dp, contentPadding = PaddingValues(4.dp)) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingBlock(title = "在线播放音质") {
                    HyperSegmentedControl(
                        options = listOf("无损 FLAC" to "flac", "高品 320K" to "320", "标准 128K" to "128"),
                        selected = playback.preferredQuality,
                        onSelect = { viewModel.setPreferredQuality(it as String) },
                    )
                }
                SettingBlock(title = "播放倍速") {
                    HyperSegmentedControl(
                        options = SPEED_PRESETS.map { speed -> "${formatSpeedLabel(speed)}" to speed },
                        selected = SPEED_PRESETS.firstOrNull { kotlin.math.abs(it - playback.playbackSpeed) < 0.01f } ?: 1.0f,
                        onSelect = { viewModel.setSpeedPreset(it as Float) },
                    )
                }
                SettingBlock(title = "循环模式") {
                    HyperSegmentedControl(
                        options = listOf("顺序播放" to "off", "单曲循环" to "one", "列表循环" to "all"),
                        selected = playback.repeatMode,
                        onSelect = { viewModel.setRepeatMode(it as String) },
                    )
                }
                HyperSettingRow(
                    icon = Icons.Default.Speed,
                    iconBg = HyperTeal.copy(alpha = 0.12f),
                    iconTint = HyperTeal,
                    title = "随机播放",
                    trailing = { HyperPillSwitch(checked = playback.shuffleEnabled, onCheckedChange = { viewModel.setShuffleEnabled(it) }) },
                )
                HyperSettingRow(
                    icon = Icons.Default.GraphicEq,
                    iconBg = HyperPurple.copy(alpha = 0.12f),
                    iconTint = HyperPurple,
                    title = "均衡器增强",
                    trailing = { HyperPillSwitch(checked = state.eqEnabled, onCheckedChange = { viewModel.setEqEnabled(it) }) },
                )
                SettingBlock(title = "睡眠定时", summary = sleepTimerSummary(playback.sleepTimerEndMs)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HyperPillButton(text = "关闭", primary = playback.sleepTimerEndMs == 0L, onClick = { viewModel.setSleepTimerMinutes(0) })
                        listOf(15, 30, 60, 90).forEach { minutes ->
                            HyperPillButton(text = "$minutes 分钟", onClick = { viewModel.setSleepTimerMinutes(minutes) })
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))

        // 听歌记录
        HyperSectionTitle("听歌记录")
        Spacer(Modifier.height(8.dp))
        HyperCard(cornerRadius = 24.dp, contentPadding = PaddingValues(4.dp)) {
            HyperSettingRow(
                icon = Icons.Default.History,
                iconBg = HyperPurple.copy(alpha = 0.12f),
                iconTint = HyperPurple,
                title = "听歌记录",
                summary = if (historyCount > 0) {
                    "已记录 $historyCount 条 · 查看播放时间与顺序"
                } else {
                    "暂无听歌记录，播放歌曲后自动记录"
                },
                onClick = {
                    historyRecords = historyStore.records()
                    historyCount = historyRecords.size
                    showListeningHistory = true
                },
            )
        }
        Spacer(Modifier.height(18.dp))

        // 外观与歌词
        HyperSectionTitle("外观与歌词")
        Spacer(Modifier.height(8.dp))
        HyperCard(cornerRadius = 24.dp, contentPadding = PaddingValues(4.dp)) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingBlock(title = "深浅色模式") {
                    HyperSegmentedControl(
                        options = listOf("跟随系统" to "system", "浅色" to "light", "深色" to "dark"),
                        selected = state.darkModeMode,
                        onSelect = { viewModel.setDarkModeMode(it as String) },
                    )
                }
                SettingBlock(title = "主题色") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        THEME_COLOR_PRESETS.forEach { (mode, label, color) ->
                            val selected = state.themeColorMode == mode
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { viewModel.setThemeColorMode(mode) }) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(color ?: HyperBlue)
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                                            shape = CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (mode == "cover") {
                                        Icon(Icons.Default.ColorLens, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(label, fontSize = 10.5.sp, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                SettingBlock(title = "歌词高亮样式") {
                    HyperSegmentedControl(
                        options = LyricHighlightStyles.ALL.map { LyricHighlightStyles.label(it) to it },
                        selected = state.lyricHighlightStyle,
                        onSelect = { viewModel.setLyricHighlightStyle(it as String) },
                    )
                }
                SettingBlock(title = "歌词字号") {
                    HyperSegmentedControl(
                        options = listOf("小" to 0.85f, "标准" to 1.0f, "大" to 1.15f, "特大" to 1.3f),
                        selected = listOf(0.85f, 1.0f, 1.15f, 1.3f).minByOrNull { kotlin.math.abs(it - state.lyricFontScale) },
                        onSelect = { viewModel.setLyricFontScale(it as Float) },
                    )
                }
                SettingBlock(title = "歌词繁简转换") {
                    HyperSegmentedControl(
                        options = listOf("原文" to "original", "简体" to "simplified", "繁体" to "traditional"),
                        selected = playback.lyricScriptMode,
                        onSelect = { viewModel.setLyricScriptMode(it as String) },
                    )
                }
                SettingBlock(title = "歌词偏移", summary = "${playback.lyricOffsetMs} ms") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        HyperPillButton(text = "-500", onClick = { viewModel.setLyricOffsetMs(playback.lyricOffsetMs - 500) })
                        HyperPillButton(text = "-100", onClick = { viewModel.setLyricOffsetMs(playback.lyricOffsetMs - 100) })
                        HyperPillButton(text = "归零", onClick = { viewModel.setLyricOffsetMs(0) })
                        HyperPillButton(text = "+100", onClick = { viewModel.setLyricOffsetMs(playback.lyricOffsetMs + 100) })
                        HyperPillButton(text = "+500", onClick = { viewModel.setLyricOffsetMs(playback.lyricOffsetMs + 500) })
                    }
                }
                HyperSettingRow(
                    icon = Icons.Default.Subtitles,
                    iconBg = HyperBlue.copy(alpha = 0.12f),
                    iconTint = HyperBlue,
                    title = "桌面歌词悬浮窗",
                    trailing = { HyperPillSwitch(checked = state.desktopLyricsEnabled, onCheckedChange = { viewModel.setDesktopLyricsEnabled(it) }) },
                )
                HyperSettingRow(
                    icon = Icons.Default.Lock,
                    iconBg = HyperBlue.copy(alpha = 0.12f),
                    iconTint = HyperBlue,
                    title = "桌面歌词锁定（鼠标穿透）",
                    trailing = { HyperPillSwitch(checked = state.desktopLyricsLocked, onCheckedChange = { viewModel.setDesktopLyricsLocked(it) }) },
                )
                SettingBlock(title = "桌面歌词字号", summary = "${(state.desktopLyricsFontScale * 100).roundToInt()}%") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        HyperPillButton(text = "A−", onClick = { viewModel.setDesktopLyricsFontScale(state.desktopLyricsFontScale - 0.1f) })
                        HyperPillButton(text = "A+", onClick = { viewModel.setDesktopLyricsFontScale(state.desktopLyricsFontScale + 0.1f) })
                        HyperPillButton(text = "重置", onClick = { viewModel.setDesktopLyricsFontScale(1.0f) })
                    }
                }
                SettingBlock(title = "桌面歌词不透明度", summary = "${(state.desktopLyricsOpacity * 100).roundToInt()}%") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf(0.5f, 0.65f, 0.8f, 0.9f, 1.0f).forEach { value ->
                            HyperPillButton(
                                text = "${(value * 100).roundToInt()}%",
                                primary = kotlin.math.abs(state.desktopLyricsOpacity - value) < 0.03f,
                                onClick = { viewModel.setDesktopLyricsOpacity(value) },
                            )
                        }
                    }
                }
                SettingBlock(title = "桌面歌词显示内容") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        HyperPillButton(
                            text = "译文",
                            primary = state.desktopLyricsShowTranslation,
                            onClick = { viewModel.setDesktopLyricsShowTranslation(!state.desktopLyricsShowTranslation) },
                        )
                        HyperPillButton(
                            text = "下一行",
                            primary = state.desktopLyricsShowNextLine,
                            onClick = { viewModel.setDesktopLyricsShowNextLine(!state.desktopLyricsShowNextLine) },
                        )
                        HyperPillButton(
                            text = "总在最前",
                            primary = state.desktopLyricsAlwaysOnTop,
                            onClick = { viewModel.setDesktopLyricsAlwaysOnTop(!state.desktopLyricsAlwaysOnTop) },
                        )
                        HyperPillButton(text = "重置位置", onClick = { viewModel.resetDesktopLyricsPosition() })
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))

        // 系统集成（Windows）
        HyperSectionTitle("系统集成（Windows）")
        Spacer(Modifier.height(8.dp))
        HyperCard(cornerRadius = 24.dp, contentPadding = PaddingValues(4.dp)) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HyperSettingRow(
                    icon = Icons.Default.Keyboard,
                    iconBg = HyperBlue.copy(alpha = 0.12f),
                    iconTint = HyperBlue,
                    title = "Windows 媒体控制与全局快捷键",
                    trailing = { HyperPillSwitch(checked = state.desktopMediaControlsEnabled, onCheckedChange = { viewModel.setDesktopMediaControlsEnabled(it) }) },
                )
            }
        }
        Spacer(Modifier.height(18.dp))

        // 屏幕保护
        HyperSectionTitle("屏幕保护")
        Spacer(Modifier.height(8.dp))
        HyperCard(cornerRadius = 24.dp, contentPadding = PaddingValues(4.dp)) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HyperSettingRow(
                    icon = Icons.Default.Slideshow,
                    iconBg = HyperPurple.copy(alpha = 0.12f),
                    iconTint = HyperPurple,
                    title = "自动启动屏保",
                    trailing = { HyperPillSwitch(checked = state.desktopScreensaverEnabled, onCheckedChange = { viewModel.setDesktopScreensaverEnabled(it) }) },
                )
                SettingBlock(title = "屏保样式") {
                    HyperSegmentedControl(
                        options = listOf("黑胶经典" to "classic", "律动歌词" to "rhythm"),
                        selected = state.desktopScreensaverStyle,
                        onSelect = { viewModel.setDesktopScreensaverStyle(it as String) },
                    )
                }
                SettingBlock(title = "触发时间") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf(1, 3, 5, 10).forEach { minutes ->
                            HyperPillButton(
                                text = "$minutes 分钟",
                                primary = state.desktopScreensaverIdleMinutes == minutes,
                                onClick = { viewModel.setDesktopScreensaverIdleMinutes(minutes) },
                            )
                        }
                    }
                }
                Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HyperPillButton(
                        text = "立即启动屏保",
                        icon = Icons.Default.Slideshow,
                        primary = true,
                        onClick = { viewModel.startScreensaver() },
                    )
                }
            }
        }
        Spacer(Modifier.height(18.dp))

        // 缓存管理
        HyperSectionTitle("缓存管理")
        Spacer(Modifier.height(8.dp))
        HyperCard(cornerRadius = 24.dp, contentPadding = PaddingValues(4.dp)) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HyperSettingRow(
                    icon = Icons.Default.Storage,
                    iconBg = HyperGreen.copy(alpha = 0.12f),
                    iconTint = HyperGreen,
                    title = "自动缓存音频",
                    trailing = { HyperPillSwitch(checked = cacheState.autoCacheEnabled, onCheckedChange = { cacheManager.setAutoCacheEnabled(it) }) },
                )
                SettingBlock(title = "缓存上限", summary = "${hyperFormatSize(cacheState.totalBytes)} / ${hyperFormatSize(cacheState.maxBytes)}") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CACHE_SIZE_PRESETS_MB.forEach { mb ->
                            HyperPillButton(
                                text = if (mb >= 1024) "${mb / 1024} GB" else "$mb MB",
                                primary = cacheState.maxBytes == mb * 1024L * 1024L,
                                onClick = { cacheManager.setMaxSizeMb(mb) },
                            )
                        }
                        HyperPillButton(text = "自定义", onClick = { showCustomCacheDialog = true })
                    }
                }
                SettingBlock(
                    title = "缓存存储位置",
                    summary = cacheState.storagePath.ifBlank { cacheState.storages.firstOrNull()?.path.orEmpty() },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val storageOptions = cacheState.storages
                        if (storageOptions.size > 1) {
                            HyperSegmentedControl(
                                options = storageOptions.map { it.label to it.id },
                                selected = cacheState.storageId,
                                onSelect = { cacheManager.setStorageLocation(it as String) },
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HyperPillButton(
                                text = if (state.customCacheDir.isBlank()) "选择自定义文件夹…" else "更改自定义文件夹…",
                                icon = Icons.Default.FolderOpen,
                                onClick = {
                                    val dir = FileDialogs.pickDirectory(
                                        "选择音频缓存文件夹",
                                        state.customCacheDir.takeIf { it.isNotBlank() }?.let { File(it) } ?: DesktopPaths.dataRoot,
                                    )
                                    if (dir != null) viewModel.setCustomCacheDir(dir.absolutePath)
                                },
                            )
                            if (state.customCacheDir.isNotBlank()) {
                                HyperPillButton(text = "恢复默认位置", danger = true, onClick = { viewModel.setCustomCacheDir(null) })
                            }
                        }
                    }
                }
                SettingBlock(title = "缓存明细", summary = "${cacheState.items.size} 首 · ${hyperFormatSize(cacheState.totalBytes)}" + if (cacheState.downloadingIds.isNotEmpty()) " · ↓ ${cacheState.downloadingIds.size}" else "") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HyperPillButton(text = "清空音频缓存", icon = Icons.Default.Delete, danger = true, onClick = { cacheManager.clearAll() })
                        HyperPillButton(text = "清空歌词缓存", icon = Icons.Default.Delete, danger = true, onClick = { viewModel.clearLyricCache() })
                    }
                }
                Text(
                    text = "歌词 ${state.lyricCacheCount} · ${hyperFormatSize(state.lyricCacheBytes)}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, bottom = 6.dp),
                )
            }
        }
        Spacer(Modifier.height(18.dp))

        // 本地音乐
        HyperSectionTitle("本地音乐")
        Spacer(Modifier.height(8.dp))
        HyperCard(cornerRadius = 24.dp, contentPadding = PaddingValues(4.dp)) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = state.localFolders.joinToString("\n").ifBlank { DesktopPaths.defaultMusicDir },
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HyperPillButton(
                        text = "添加音乐文件夹…",
                        icon = Icons.Default.FolderOpen,
                        onClick = {
                            val dir = FileDialogs.pickDirectory("选择音乐文件夹", DesktopPaths.dataRoot)
                            if (dir != null) viewModel.setLocalFolders((state.localFolders + dir.absolutePath).joinToString(";"))
                        },
                    )
                    HyperPillButton(text = "重新扫描", icon = Icons.Default.Refresh, onClick = { viewModel.scanLocal() })
                    if (state.localFolders.isNotEmpty()) {
                        HyperPillButton(text = "恢复默认目录", danger = true, onClick = { viewModel.setLocalFolders("") })
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))

        // 备份与恢复
        HyperSectionTitle("备份与恢复")
        Spacer(Modifier.height(8.dp))
        HyperCard(cornerRadius = 24.dp, contentPadding = PaddingValues(4.dp)) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HyperPillButton(
                        text = "导出设置备份…",
                        icon = Icons.Default.Backup,
                        primary = true,
                        enabled = !state.settingsBackupBusy,
                        onClick = {
                            val file = FileDialogs.saveFile("导出 MuVocal 设置备份", "muvocal-settings.json", "json")
                            if (file != null) viewModel.exportSettings(file)
                        },
                    )
                    HyperPillButton(
                        text = "导入设置备份…",
                        icon = Icons.Default.Refresh,
                        enabled = !state.settingsBackupBusy,
                        onClick = {
                            val file = FileDialogs.pickFile("选择 MuVocal 设置备份", listOf("json"))
                            if (file != null) viewModel.importSettings(file)
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(18.dp))

        // 关于
        HyperSectionTitle("关于")
        Spacer(Modifier.height(8.dp))
        HyperCard(cornerRadius = 24.dp, contentPadding = PaddingValues(4.dp)) {
            val updateInfo = state.updateInfo
            HyperSettingRow(
                icon = Icons.Default.SystemUpdate,
                iconBg = HyperBlue.copy(alpha = 0.12f),
                iconTint = HyperBlue,
                title = "检查更新",
                summary = when {
                    state.updateChecking -> "正在检查 GitHub 最新版本…"
                    updateInfo != null -> "发现新版本 v${updateInfo.latestVersion}（当前 v${updateInfo.currentVersion}）"
                    state.updateFeedback != null -> state.updateFeedback
                    else -> "从 GitHub Releases 获取最新版本"
                },
                trailing = {
                    HyperPillButton(
                        text = if (state.updateChecking) "检查中…" else "检查更新",
                        primary = updateInfo != null,
                        enabled = !state.updateChecking,
                        onClick = {
                            if (updateInfo != null) viewModel.showUpdateDialog()
                            else viewModel.checkUpdate(manual = true)
                        },
                    )
                },
                showDivider = true,
            )
            HyperSettingRow(
                icon = Icons.Default.Info,
                iconBg = HyperBlue.copy(alpha = 0.12f),
                iconTint = HyperBlue,
                title = "MuVocal Windows 桌面版",
                summary = "v${DesktopAppInfo.VERSION}\n${DesktopPaths.installDir.absolutePath}\n${DesktopPaths.dataRoot.absolutePath}",
                showDivider = true,
            )
            HyperSettingRow(
                icon = Icons.Default.Settings,
                iconBg = MaterialTheme.colorScheme.surfaceVariant,
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                title = "酷狗身份模式",
                trailing = { HyperPillSwitch(checked = state.useStandardIdentity, onCheckedChange = { viewModel.setUseStandardIdentity(it) }) },
            )
            HyperSettingRow(
                icon = Icons.Default.Delete,
                iconBg = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                iconTint = MaterialTheme.colorScheme.error,
                title = "卸载 MuVocal",
                trailing = {
                    HyperPillButton(
                        text = "卸载…",
                        danger = true,
                        onClick = {
                            uninstallTarget = Uninstaller.findInstalledProduct()
                            uninstallError = null
                            showUninstallDialog = true
                        },
                    )
                },
            )
        }
        Spacer(Modifier.height(24.dp))
    }
        if (showListeningHistory) {
            ListeningHistoryOverlay(
                records = historyRecords,
                onClose = { showListeningHistory = false },
                onClear = {
                    historyStore.clear()
                    historyRecords = emptyList()
                    historyCount = 0
                },
            )
        }
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            shape = RoundedCornerShape(26.dp),
            title = { Text("关闭登录并退出账号", fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    text = "退出后回到免登录模式。",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutConfirm = false
                    viewModel.logout()
                }) {
                    Text("退出登录", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) { Text("取消") }
            },
        )
    }

    if (showUninstallDialog) {
        val target = uninstallTarget
        AlertDialog(
            onDismissRequest = { showUninstallDialog = false },
            shape = RoundedCornerShape(26.dp),
            title = { Text("卸载 MuVocal", fontWeight = FontWeight.SemiBold) },
            text = {
                Column {
                    if (target == null) {
                        Text(
                            text = "未检测到已安装版本\n${DesktopPaths.installDir.absolutePath}",
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = target.installLocation?.takeIf { it.isNotBlank() } ?: DesktopPaths.installDir.absolutePath,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "将移除程序与 data 目录（配置、缓存、歌词、歌曲）。",
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val error = uninstallError
                    if (!error.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text("启动卸载失败：$error", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                if (target != null) {
                    TextButton(onClick = {
                        when (val result = Uninstaller.launchUninstall()) {
                            is Uninstaller.UninstallResult.Launched -> {
                                showUninstallDialog = false
                                DesktopLifecycle.exitApplication?.invoke()
                            }
                            is Uninstaller.UninstallResult.NotInstalled -> uninstallError = "系统中未找到已安装的 MuVocal"
                            is Uninstaller.UninstallResult.Failed -> uninstallError = result.reason
                        }
                    }) {
                        Text("卸载并退出", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showUninstallDialog = false }) {
                    Text(if (target == null) "关闭" else "取消")
                }
            },
        )
    }

    if (showCustomCacheDialog) {
        CustomCacheSizeDialog(
            currentMb = (cacheState.maxBytes / (1024L * 1024L)).toInt(),
            onConfirm = { mb ->
                cacheManager.setMaxSizeMb(mb)
                showCustomCacheDialog = false
            },
            onDismiss = { showCustomCacheDialog = false },
        )
    }
}

@Composable
private fun ListeningHistoryOverlay(
    records: List<ListeningRecord>,
    onClose: () -> Unit,
    onClear: () -> Unit,
) {
    val timeFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA) }
    var confirmClear by remember { mutableStateOf(false) }
    var selectedPeriod by remember { mutableStateOf(ListeningStatPeriod.WEEK) }
    val today = remember { LocalDate.now() }
    val zone = remember { ZoneId.systemDefault() }
    val heatmap = remember(records, today) { ListeningStats.weeklyHeatmap(records, today, 12, zone) }
    val periodStats = remember(records, selectedPeriod, today) {
        ListeningStats.periodStats(records, selectedPeriod, today, zone, maxSongs = 8)
    }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "听歌记录",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = if (records.isEmpty()) "暂无记录" else "共 ${records.size} 条 · 最新记录在前",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HyperPillButton(
                    text = "清空记录",
                    icon = Icons.Default.Delete,
                    danger = true,
                    enabled = records.isNotEmpty(),
                    onClick = { confirmClear = true },
                )
                Spacer(Modifier.width(8.dp))
                HyperPillButton(text = "返回", primary = true, onClick = onClose)
            }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "weekly_heat") {
                    WeeklyHeatCard(weeks = heatmap)
                }
                item(key = "period_stats") {
                    PeriodStatsCard(
                        stats = periodStats,
                        selectedPeriod = selectedPeriod,
                        onSelectPeriod = { selectedPeriod = it },
                    )
                }
                item(key = "records_title") {
                    Text(
                        text = if (records.isEmpty()) "播放记录" else "播放记录（${records.size}）",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 2.dp, top = 2.dp),
                    )
                }
                if (records.isEmpty()) {
                    item(key = "empty_records") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "暂无听歌记录",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    items(records, key = { it.sequence }) { record ->
                        ListeningHistoryRow(record, timeFormat.format(Date(record.playedAtMs)))
                    }
                }
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            shape = RoundedCornerShape(26.dp),
            title = { Text("清空听歌记录？", fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    text = "将删除本机全部听歌记录，不影响最近播放与歌单。",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClear()
                }) {
                    Text("清空", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun ListeningHistoryRow(record: ListeningRecord, timeText: String) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "#${record.sequence}",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBlue,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = record.song.name,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = record.song.artist.ifBlank { "未知歌手" },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = timeText,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (record.qualifiesAsPlay) {
                    Text(
                        text = "完整",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = HyperGreen,
                    )
                }
                Text(
                    text = if (record.listenedMs > 0L) {
                        "已听 ${ListeningStats.formatDuration(record.listenedMs)}"
                    } else {
                        "未记录时长"
                    },
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun WeeklyHeatCard(
    weeks: List<ListeningWeekHeat>,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.dp)
    val maxMs = weeks.flatMap { it.days }.maxOfOrNull { it.listenedMs } ?: 0L
    val totalMs = weeks.sumOf { it.totalListenedMs }
    val currentWeek = weeks.lastOrNull()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "听歌热度",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "最近 12 周 · 每列一周（周一至周日）",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "近 12 周 ${ListeningStats.formatDuration(totalMs)}",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf("一", "", "三", "", "五", "", "日").forEach { label ->
                    Box(
                        modifier = Modifier.size(18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (label.isNotEmpty()) {
                            Text(
                                text = label,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            weeks.forEach { week ->
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    week.days.forEach { day ->
                        val level = heatLevel(day.listenedMs, maxMs)
                        val color = when (level) {
                            0 -> MaterialTheme.colorScheme.surfaceVariant
                            1 -> HyperBlue.copy(alpha = 0.25f)
                            2 -> HyperBlue.copy(alpha = 0.45f)
                            3 -> HyperBlue.copy(alpha = 0.70f)
                            else -> HyperBlue
                        }
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(color),
                        )
                    }
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "少",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            for (level in 0..4) {
                val color = when (level) {
                    0 -> MaterialTheme.colorScheme.surfaceVariant
                    1 -> HyperBlue.copy(alpha = 0.25f)
                    2 -> HyperBlue.copy(alpha = 0.45f)
                    3 -> HyperBlue.copy(alpha = 0.70f)
                    else -> HyperBlue
                }
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(color),
                )
            }
            Text(
                text = "多",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            if (currentWeek != null) {
                Text(
                    text = "本周 ${ListeningStats.formatDuration(currentWeek.totalListenedMs)} · 完整 ${currentWeek.playCount} 次",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun heatLevel(listenedMs: Long, maxMs: Long): Int {
    if (listenedMs <= 0L) return 0
    if (maxMs <= 0L) return 1
    val ratio = listenedMs.toFloat() / maxMs.toFloat()
    return when {
        ratio >= 0.75f -> 4
        ratio >= 0.5f -> 3
        ratio >= 0.25f -> 2
        else -> 1
    }
}

@Composable
private fun PeriodStatsCard(
    stats: ListeningPeriodStats,
    selectedPeriod: ListeningStatPeriod,
    onSelectPeriod: (ListeningStatPeriod) -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "听歌统计",
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        HyperSegmentedControl(
            options = listOf(
                "本周" to ListeningStatPeriod.WEEK,
                "本月" to ListeningStatPeriod.MONTH,
                "本年" to ListeningStatPeriod.YEAR,
            ),
            selected = selectedPeriod,
            onSelect = { onSelectPeriod(it as ListeningStatPeriod) },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HistoryStatTile(
                label = "听歌时长",
                value = ListeningStats.formatDuration(stats.totalListenedMs),
                modifier = Modifier.weight(1f),
            )
            HistoryStatTile(
                label = "完整播放",
                value = "${stats.qualifyingPlayCount} 次",
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            text = "统计区间 ${stats.startDate} 至 ${stats.endDate} · 播放次数按完整时长的 95% 计入",
            fontSize = 11.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "偏好歌曲",
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (stats.preferredSongs.isEmpty()) {
            Text(
                text = "该周期暂无听完 95% 的歌曲",
                fontSize = 12.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            stats.preferredSongs.forEachIndexed { index, item ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${index + 1}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = HyperBlue,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.song.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = item.song.artist.ifBlank { "未知歌手" },
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${item.playCount} 次 · ${ListeningStats.formatDuration(item.listenedMs)}",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun SettingBlock(
    title: String,
    summary: String? = null,
    content: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)) {
        Text(title, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
        if (!summary.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(summary, fontSize = 11.5.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        content()
    }
}

private fun formatSpeedLabel(speed: Float): String = if (speed % 1f == 0f) "${speed}x" else "${speed}x"

private fun sleepTimerSummary(endMs: Long): String {
    if (endMs <= 0L) return "关闭"
    val remainMin = ((endMs - System.currentTimeMillis()) / 60000L).coerceAtLeast(0L)
    return "$remainMin 分钟"
}

@Composable
private fun CustomCacheSizeDialog(
    currentMb: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by remember { mutableStateOf(currentMb.toString()) }
    val parsed = input.trim().toIntOrNull()
    val valid = parsed != null && parsed in AUDIO_CACHE_MIN_MB..AUDIO_CACHE_MAX_MB
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(26.dp),
        title = { Text("自定义缓存上限", fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                OutlinedTextField(
                    value = input,
                    onValueChange = { value -> input = value.filter { it.isDigit() }.take(5) },
                    singleLine = true,
                    isError = input.isNotEmpty() && !valid,
                    shape = RoundedCornerShape(14.dp),
                    colors = hyperTextFieldColors(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    placeholder = { Text("${AUDIO_CACHE_MIN_MB}–${AUDIO_CACHE_MAX_MB}", fontSize = 14.sp) },
                    suffix = { Text("MB", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (input.isNotEmpty() && !valid) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "${AUDIO_CACHE_MIN_MB}–${AUDIO_CACHE_MAX_MB}",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (valid && parsed != null) onConfirm(parsed) }, enabled = valid) {
                Text("确定", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
