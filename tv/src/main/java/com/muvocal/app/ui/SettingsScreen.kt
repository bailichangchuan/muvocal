package com.muvocal.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muvocal.app.AppContainer
import com.muvocal.app.data.ListeningPeriodStats
import com.muvocal.app.data.ListeningRecord
import com.muvocal.app.data.ListeningStatPeriod
import com.muvocal.app.data.ListeningStats
import com.muvocal.app.data.ListeningWeekHeat
import com.muvocal.app.playback.PlaybackCoordinator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

/**
 * HyperOS 风格设置页（手机、平板与电视大屏共用；电视模式下所有可交互项支持 D-pad 焦点框）。
 */
@Composable
fun SettingsScreen(
    viewModel: AppViewModel,
    initialFocusRequester: FocusRequester? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val session = AppContainer.session
    val cacheManager = AppContainer.cacheManager
    val cacheState by cacheManager.state.collectAsStateWithLifecycle()
    val playback by rememberSettingsPlayback()

    // 仅当电视模式变化时才重组设置页顶层，避免其它状态更新连带重建所有分区
    val tvMode = true
    // 电视模式不提供墨水屏入口，也不使用黑白高对比外观
    val einkActive = !tvMode && state.einkModeEnabled
    var showClearDialog by remember { mutableStateOf(false) }
    var showCustomCacheDialog by remember { mutableStateOf(false) }
    var customCacheInput by remember { mutableStateOf("") }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showCacheDetails by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    val historyStore = AppContainer.listeningHistory
    var showListeningHistory by remember { mutableStateOf(false) }
    var historyRecords by remember { mutableStateOf(emptyList<ListeningRecord>()) }
    var historyCount by remember { mutableStateOf(0) }

    val exportSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) viewModel.exportSettings(uri)
    }
    val importSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importSettings(uri)
    }

    LaunchedEffect(Unit) {
        cacheManager.refresh()
        viewModel.refreshLyricCacheStats()
        historyCount = historyStore.records().size
    }

    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(playback.sleepTimerEndMs) {
        while (playback.sleepTimerEndMs > System.currentTimeMillis()) {
            nowMs = System.currentTimeMillis()
            delay(15_000L)
        }
        nowMs = System.currentTimeMillis()
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            modifier = Modifier.navigationBarsPadding().imePadding(),
            title = { Text("清空音频缓存？") },
            text = { Text("将删除本机全部已缓存的歌曲音频，不影响歌单与本地音乐。") },
            confirmButton = {
                TextButton(onClick = {
                    cacheManager.clearAll()
                    showClearDialog = false
                }) {
                    Text("清空", color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("取消") }
            },
        )
    }

    if (showCustomCacheDialog) {
        AlertDialog(
            onDismissRequest = { showCustomCacheDialog = false },
            modifier = Modifier.navigationBarsPadding().imePadding(),
            title = { Text("自定义缓存上限") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = customCacheInput,
                        onValueChange = { input ->
                            customCacheInput = input.filter { it.isDigit() }.take(5)
                        },
                        singleLine = true,
                        label = { Text("上限（MB）") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = hyperTextFieldColors(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = customCacheInput.toIntOrNull() != null,
                    onClick = {
                        customCacheInput.toIntOrNull()?.let { cacheManager.setMaxSizeMb(it) }
                        showCustomCacheDialog = false
                    },
                ) {
                    Text("确定", color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomCacheDialog = false }) { Text("取消") }
            },
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            modifier = Modifier.navigationBarsPadding().imePadding(),
            title = { Text("从备份恢复设置？") },
            text = {
                Text("将覆盖当前播放与界面设置，不影响账号、歌单与缓存。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showImportDialog = false
                        importSettingsLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                ) {
                    Text("选择备份文件", color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("取消") }
            },
        )
    }

    if (showSleepDialog) {
        val sleepOptions = listOf(
            15L to "15 分钟",
            30L to "30 分钟",
            45L to "45 分钟",
            60L to "60 分钟",
            0L to "取消定时",
        )
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            modifier = Modifier.navigationBarsPadding().imePadding(),
            title = { Text("睡眠定时") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    sleepOptions.forEach { (minutes, label) ->
                        val selected = when {
                            minutes == 0L -> playback.sleepTimerEndMs <= nowMs
                            else -> playback.sleepTimerEndMs > nowMs &&
                                (playback.sleepTimerEndMs - nowMs) in (minutes * 60_000L - 60_000L)..(minutes * 60_000L + 5_000L)
                        }
                        val optionShape = RoundedCornerShape(14.dp)
                        val optionModifier = if (tvMode) {
                            Modifier.tvFocusable(
                                shape = optionShape,
                                onClick = {
                                    PlaybackCoordinator.setSleepTimer(context, minutes * 60_000L)
                                    showSleepDialog = false
                                },
                            )
                        } else {
                            Modifier
                                .clip(optionShape)
                                .clickable {
                                    PlaybackCoordinator.setSleepTimer(context, minutes * 60_000L)
                                    showSleepDialog = false
                                }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(optionModifier)
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = {
                                    PlaybackCoordinator.setSleepTimer(context, minutes * 60_000L)
                                    showSleepDialog = false
                                },
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(label, fontSize = 15.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepDialog = false }) { Text("关闭") }
            },
        )
    }

    if (showListeningHistory) {
        ListeningHistoryPage(
            records = historyRecords,
            tvMode = tvMode,
            onClose = { showListeningHistory = false },
            onClear = {
                historyStore.clear()
                historyRecords = emptyList()
                historyCount = 0
            },
        )
        return
    }

    val maxBytes = cacheState.maxBytes.coerceAtLeast(1L)
    val cacheRatio = (cacheState.totalBytes.toFloat() / maxBytes.toFloat()).coerceIn(0f, 1f)
    val currentMaxMb = (cacheState.maxBytes / (1024L * 1024L)).toInt()

    val nickname = if (state.loggedIn) {
        session.nickname.takeIf { it.isNotBlank() } ?: "酷狗用户"
    } else {
        "本地音乐"
    }
    val userIdText = session.userId.takeIf { it.isNotBlank() && it != "0" } ?: "--"

    val secHeader: @Composable (FocusRequester?) -> Unit = { _ ->
            SettingsWidthContainer {
                Column {
                    Text(
                        "设置",
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        // 1. 账号卡 + 歌单身份
    val secAccount: @Composable (FocusRequester?) -> Unit = { firstFocus ->
            SettingsWidthContainer {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HyperSectionTitle("账号")
                    HyperCard(contentPadding = PaddingValues(20.dp)) {
                        val eink = LocalEinkMode.current
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (eink) {
                                            Modifier.background(MaterialTheme.colorScheme.primary)
                                        } else {
                                            Modifier.background(
                                                Brush.linearGradient(
                                                    listOf(HyperBlue, Color(0xFF6FC0FF)),
                                                ),
                                            )
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    tint = if (eink) MaterialTheme.colorScheme.onPrimary else Color.White,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = nickname,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.size(4.dp))
                                if (state.loggedIn) {
                                    Text(
                                        text = "ID：$userIdText",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.size(8.dp))
                                when {
                                    state.sessionExpired -> HyperBadge(
                                        text = "登录已过期",
                                        color = Color(0xFFD9480F),
                                        backgroundColor = XiaomiOrange.copy(alpha = 0.14f),
                                    )
                                    state.loggedIn -> HyperBadge(
                                        text = "已登录",
                                        color = Color(0xFF248A3D),
                                        backgroundColor = HyperGreen.copy(alpha = 0.12f),
                                    )
                                    else -> HyperBadge(
                                        text = "未登录",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            HyperPillButton(
                                text = if (state.loggedIn) "重新扫码登录" else "酷狗概念版登录",
                                onClick = viewModel::startReauth,
                                primary = true,
                                tvFocus = tvMode,
                                focusRequester = firstFocus,
                                modifier = Modifier.weight(1f),
                            )
                            HyperPillButton(
                                text = "退出登录",
                                onClick = viewModel::logout,
                                danger = state.loggedIn,
                                enabled = state.loggedIn,
                                tvFocus = tvMode,
                                modifier = Modifier.weight(1f),
                            )
                        }

                    }

                    Spacer(Modifier.height(4.dp))
                    HyperCard(contentPadding = PaddingValues(0.dp)) {
                        HyperSettingRow(
                            icon = Icons.Default.ManageAccounts,
                            iconBg = HyperPurple,
                            iconTint = Color.White,
                            title = "标准版歌单接口",
                            trailing = {
                                HyperPillSwitch(
                                    checked = state.useStandardIdentity,
                                    onCheckedChange = viewModel::setUseStandardIdentity,
                                )
                            },
                            onClick = {
                                viewModel.setUseStandardIdentity(!state.useStandardIdentity)
                            },
                            tvFocus = tvMode,
                        )
                    }
                }
            }
        }

        // 2. 播放与音质卡
    val secPlayback: @Composable (FocusRequester?) -> Unit = { firstFocus ->
            SettingsWidthContainer {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HyperSectionTitle("播放与音质")
                    HyperCard(contentPadding = PaddingValues(0.dp)) {
                        HyperSettingRow(
                            icon = Icons.Default.MusicNote,
                            iconBg = HyperBlue,
                            iconTint = Color.White,
                            title = "偏好音质",
                            showDivider = false,
                        )
                        Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                            HyperSegmentedControl(
                                options = listOf(
                                    "无损 FLAC" to "flac",
                                    "320K 高品" to "320",
                                    "标准 128K" to "128",
                                ),
                                selected = playback.preferredQuality,
                                onSelect = { value ->
                                    PlaybackCoordinator.setPreferredQuality(context, value as String)
                                },
                                tvFocus = tvMode,
                                focusRequester = firstFocus,
                            )
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(start = 64.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )

                        HyperSettingRow(
                            icon = Icons.Default.Shuffle,
                            iconBg = HyperGreen,
                            iconTint = Color.White,
                            title = "随机播放",
                            trailing = {
                                HyperPillSwitch(
                                    checked = playback.shuffleEnabled,
                                    onCheckedChange = {
                                        PlaybackCoordinator.toggleShuffle(context)
                                    },
                                )
                            },
                            onClick = { PlaybackCoordinator.toggleShuffle(context) },
                            showDivider = true,
                            tvFocus = tvMode,
                        )

                        HyperSettingRow(
                            icon = Icons.Default.Repeat,
                            iconBg = HyperBlue,
                            iconTint = Color.White,
                            title = "循环模式",
                            showDivider = false,
                        )
                        Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                            HyperSegmentedControl(
                                options = listOf(
                                    "顺序播放" to "off",
                                    "单曲循环" to "one",
                                    "列表循环" to "all",
                                ),
                                selected = playback.repeatMode,
                                onSelect = { value ->
                                    applyRepeatMode(context, value as String)
                                },
                                tvFocus = tvMode,
                            )
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(start = 64.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )

                        HyperSettingRow(
                            icon = Icons.Default.Speed,
                            iconBg = HyperTeal,
                            iconTint = Color.White,
                            title = "播放倍速",
                            showDivider = false,
                        )
                        Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                            HyperSegmentedControl(
                                options = listOf(
                                    "0.8x" to 0.8f,
                                    "1.0x" to 1.0f,
                                    "1.2x" to 1.2f,
                                    "1.5x" to 1.5f,
                                ),
                                selected = playback.playbackSpeed,
                                onSelect = { value ->
                                    PlaybackCoordinator.setPlaybackSpeed(
                                        context,
                                        (value as Number).toFloat(),
                                    )
                                },
                                tvFocus = tvMode,
                            )
                        }

                        HyperSettingRow(
                            icon = Icons.Default.Bedtime,
                            iconBg = HyperPurple,
                            iconTint = Color.White,
                            title = "睡眠定时",
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (playback.sleepTimerEndMs > nowMs) {
                                            val remainMin = ((playback.sleepTimerEndMs - nowMs) / 60_000L) + 1L
                                            "剩余约 $remainMin 分钟"
                                        } else {
                                            "未开启"
                                        },
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            },
                            onClick = { showSleepDialog = true },
                            tvFocus = tvMode,
                        )
                    }
                }
            }
        }

        // 2.5 本地听歌记录入口
    val secListeningHistory: @Composable (FocusRequester?) -> Unit = { _ ->
            SettingsWidthContainer {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HyperSectionTitle("听歌记录")
                    HyperCard(contentPadding = PaddingValues(0.dp)) {
                        HyperSettingRow(
                            icon = Icons.Default.History,
                            iconBg = HyperPurple,
                            iconTint = Color.White,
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
                            tvFocus = tvMode,
                        )
                    }
                }
            }
        }

        // 3. 缓存管理卡（明细默认折叠）
    val secCache: @Composable (FocusRequester?) -> Unit = { firstFocus ->
            SettingsWidthContainer {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HyperSectionTitle("缓存管理")
                    HyperCard(contentPadding = PaddingValues(0.dp)) {
                        HyperSettingRow(
                            icon = Icons.Default.Storage,
                            iconBg = HyperTeal,
                            iconTint = Color.White,
                            title = "播放时自动缓存歌曲",
                            trailing = {
                                HyperPillSwitch(
                                    checked = cacheState.autoCacheEnabled,
                                    onCheckedChange = cacheManager::setAutoCacheEnabled,
                                )
                            },
                            onClick = {
                                cacheManager.setAutoCacheEnabled(!cacheState.autoCacheEnabled)
                            },
                            showDivider = true,
                            tvFocus = tvMode,
                            focusRequester = firstFocus,
                        )

                        HyperSettingRow(
                            icon = Icons.Default.Storage,
                            iconBg = HyperBlue,
                            iconTint = Color.White,
                            title = "缓存存储位置",
                            summary = if (cacheState.storages.size <= 1) {
                                "仅内部存储"
                            } else {
                                cacheState.storages.firstOrNull { it.id == cacheState.storageId }?.label
                                    ?: "内部存储"
                            },
                            showDivider = true,
                        )
                        Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                            if (cacheState.storages.size > 1) {
                                HyperSegmentedControl(
                                    options = cacheState.storages.map { it.label to it.id },
                                    selected = cacheState.storageId,
                                    onSelect = { value ->
                                        cacheManager.setStorageLocation(value as String)
                                    },
                                    tvFocus = tvMode,
                                )
                            } else {
                                Text(
                                    "仅内部存储",
                                    fontSize = 12.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        HyperSettingRow(
                            icon = Icons.Default.Storage,
                            iconBg = HyperBlue,
                            iconTint = Color.White,
                            title = "缓存上限",
                            showDivider = false,
                        )
                        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                            HyperSegmentedControl(
                                options = buildList {
                                    add("200 MB" to 200)
                                    add("500 MB" to 500)
                                    add("1 GB" to 1024)
                                    if (currentMaxMb != 200 && currentMaxMb != 500 && currentMaxMb != 1024) {
                                        add("$currentMaxMb MB" to currentMaxMb)
                                    }
                                },
                                selected = currentMaxMb,
                                onSelect = { value ->
                                    cacheManager.setMaxSizeMb((value as Number).toInt())
                                },
                                tvFocus = tvMode,
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "当前上限：${hyperFormatSize(cacheState.maxBytes)}（${currentMaxMb} MB）",
                                    fontSize = 12.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                HyperPillButton(
                                    text = "自定义",
                                    onClick = {
                                        customCacheInput = currentMaxMb.toString()
                                        showCustomCacheDialog = true
                                    },
                                    tvFocus = tvMode,
                                )
                            }
                        }

                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            val storageLabel = cacheState.storages
                                .firstOrNull { it.id == cacheState.storageId }?.label
                                ?: "内部存储"
                            Text(
                                "已缓存音频：${cacheState.items.size} 首 · ${hyperFormatSize(cacheState.totalBytes)}（上限 ${hyperFormatSize(cacheState.maxBytes)} · $storageLabel）",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (cacheState.downloadingIds.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "正在后台缓存 ${cacheState.downloadingIds.size} 首…",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { cacheRatio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50)),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f),
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "歌词缓存：${state.lyricCacheCount} 份 · ${hyperFormatSize(state.lyricCacheBytes)}",
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Spacer(Modifier.height(8.dp))
                        HyperSettingRow(
                            icon = Icons.Default.LibraryMusic,
                            iconBg = HyperPurple,
                            iconTint = Color.White,
                            title = "已缓存歌曲明细",
                            summary = "共 ${cacheState.items.size} 首",
                            trailing = {
                                HyperPillButton(
                                    text = if (showCacheDetails) "收起" else "展开",
                                    onClick = { showCacheDetails = !showCacheDetails },
                                    tvFocus = tvMode,
                                )
                            },
                            onClick = { showCacheDetails = !showCacheDetails },
                            tvFocus = tvMode,
                        )

                        if (showCacheDetails) {
                            if (cacheState.items.isEmpty()) {
                                Text(
                                    "暂无缓存",
                                    fontSize = 12.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                )
                            } else {
                                val visibleItems = cacheState.items
                                    .sortedByDescending { it.lastUsedAtMs }
                                    .take(30)
                                // 队列歌曲列表只构建一次，避免每行重复 map 造成 O(n²) 分配
                                val cachedQueue = visibleItems.map { it.song }
                                Column(
                                    modifier = Modifier.padding(
                                        horizontal = if (tvMode) 10.dp else 8.dp,
                                        vertical = 4.dp,
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    visibleItems.forEachIndexed { itemIndex, item ->
                                        val rowShape = RoundedCornerShape(14.dp)
                                        val itemModifier = if (tvMode) {
                                            Modifier.tvFocusable(
                                                shape = rowShape,
                                                onClick = {
                                                    viewModel.play(cachedQueue, itemIndex)
                                                },
                                            )
                                        } else {
                                            Modifier
                                                .clip(rowShape)
                                                .clickable { viewModel.play(cachedQueue, itemIndex) }
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .then(itemModifier)
                                                .padding(
                                                    horizontal = 10.dp,
                                                    vertical = 8.dp,
                                                ),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            HyperCover(
                                                url = item.song.coverUrl,
                                                modifier = Modifier.size(40.dp),
                                                cornerRadius = 10.dp,
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.song.name,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "${item.song.artist} · ${item.quality} · ${hyperFormatSize(item.sizeBytes)}",
                                                    fontSize = 11.5.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            IconButtonWithFocus(
                                                tvFocus = tvMode,
                                                onClick = { cacheManager.delete(item.cacheKey) },
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = "删除缓存",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        HyperSettingRow(
                            icon = Icons.Default.Delete,
                            iconBg = HyperAmber,
                            iconTint = Color.White,
                            title = "清除歌词缓存",
                            onClick = { viewModel.clearLyricCache() },
                            showDivider = true,
                            tvFocus = tvMode,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            HyperPillButton(
                                text = "清空音频缓存",
                                onClick = { showClearDialog = true },
                                danger = true,
                                icon = Icons.Default.Delete,
                                tvFocus = tvMode,
                            )
                        }
                    }
                }
            }
        }

        // 4. 音效增强卡（内置均衡器）
    val secEq: @Composable (FocusRequester?) -> Unit = { firstFocus ->
            SettingsWidthContainer {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HyperSectionTitle("音效增强")
                    HyperCard(contentPadding = PaddingValues(0.dp)) {
                        HyperSettingRow(
                            icon = Icons.Default.Equalizer,
                            iconBg = XiaomiOrange,
                            iconTint = Color.White,
                            title = "均衡器音效",
                            trailing = {
                                HyperPillSwitch(
                                    checked = state.eqEnabled,
                                    onCheckedChange = viewModel::setEqEnabled,
                                )
                            },
                            onClick = { viewModel.setEqEnabled(!state.eqEnabled) },
                            tvFocus = tvMode,
                            focusRequester = firstFocus,
                        )
                    }
                }
            }
        }

    val secAppearance: @Composable (FocusRequester?) -> Unit = { firstFocus ->
            SettingsWidthContainer {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HyperSectionTitle("外观与主题")
                    HyperCard(contentPadding = PaddingValues(0.dp)) {
                        HyperSettingRow(
                            icon = Icons.Default.DarkMode,
                            iconBg = HyperPurple,
                            iconTint = Color.White,
                            title = "外观模式",
                            showDivider = false,
                        )
                        Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                            HyperSegmentedControl(
                                options = listOf(
                                    "跟随系统" to "system",
                                    "浅色模式" to "light",
                                    "深色模式" to "dark",
                                ),
                                selected = state.darkModeMode,
                                onSelect = { viewModel.setDarkModeMode(it as String) },
                                tvFocus = tvMode,
                                focusRequester = firstFocus,
                            )
                        }

                        if (!tvMode) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 64.dp),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                            HyperSettingRow(
                                icon = Icons.Default.Contrast,
                                iconBg = Color(0xFF333333),
                                iconTint = Color.White,
                                title = "墨水屏模式",
                                trailing = {
                                    HyperPillSwitch(
                                        checked = state.einkModeEnabled,
                                        onCheckedChange = viewModel::setEinkModeEnabled,
                                    )
                                },
                                onClick = { viewModel.setEinkModeEnabled(!state.einkModeEnabled) },
                                showDivider = true,
                                tvFocus = tvMode,
                            )
                        }
                        if (!einkActive) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 64.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                        HyperSettingRow(
                            icon = Icons.Default.Palette,
                            iconBg = HyperPink,
                            iconTint = Color.White,
                            title = "主题色",
                            showDivider = false,
                        )
                        Column(
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            THEME_COLOR_PRESETS.chunked(4).forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    rowItems.forEach { (key, label, color) ->
                                        ThemeSwatchChip(
                                            label = label,
                                            swatchColor = color,
                                            selected = state.themeColorMode == key,
                                            onClick = { viewModel.setThemeColorMode(key) },
                                            modifier = Modifier.weight(1f),
                                            tvFocus = tvMode,
                                        )
                                    }
                                    repeat(4 - rowItems.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(start = 64.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                        HyperSettingRow(
                            icon = Icons.Default.Wallpaper,
                            iconBg = HyperPurple,
                            iconTint = Color.White,
                            title = "桌面图标背景色",
                            showDivider = false,
                        )
                        Column(
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ICON_BACKGROUND_PRESETS.chunked(4).forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    rowItems.forEach { (key, label, color) ->
                                        ThemeSwatchChip(
                                            label = label,
                                            swatchColor = color,
                                            selected = state.iconBackgroundMode == key,
                                            onClick = { viewModel.setIconBackgroundMode(key) },
                                            modifier = Modifier.weight(1f),
                                            tvFocus = tvMode,
                                        )
                                    }
                                    repeat(4 - rowItems.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(start = 64.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                        HyperSettingRow(
                            icon = Icons.Default.MusicNote,
                            iconBg = HyperBlue,
                            iconTint = Color.White,
                            title = "播放器样式",
                            showDivider = false,
                        )
                        Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                            HyperSegmentedControl(
                                options = listOf(
                                    "现代" to PlayerStyles.DEFAULT,
                                    "iPod 经典" to PlayerStyles.IPOD,
                                    "磁带机" to PlayerStyles.WALKMAN,
                                ),
                                selected = PlayerStyles.normalize(state.playerStyle),
                                onSelect = { viewModel.setPlayerStyle(it as String) },
                                tvFocus = tvMode,
                            )
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 64.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                        HyperSettingRow(
                            icon = Icons.Default.FormatSize,
                            iconBg = HyperBlue,
                            iconTint = Color.White,
                            title = "歌词高亮样式",
                            showDivider = false,
                        )
                        Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) {
                            HyperSegmentedControl(
                                options = listOf(
                                    "渐变扫色" to LyricHighlightStyles.GRADIENT,
                                    "柔光胶囊" to LyricHighlightStyles.PILL,
                                    "霓虹发光" to LyricHighlightStyles.GLOW,
                                ),
                                selected = state.lyricHighlightStyle,
                                onSelect = { viewModel.setLyricHighlightStyle(it as String) },
                                tvFocus = tvMode,
                            )
                        }
                        } else {
                            Text(
                                text = "仅黑白模式",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                            )
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 64.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                        HyperSettingRow(
                            title = "歌词字号比例",
                            showDivider = false,
                            tvFocus = false,
                            icon = null,
                            iconBg = Color.Transparent,
                            iconTint = Color.Transparent,
                        )
                        Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                            HyperSegmentedControl(
                                options = listOf(
                                    "85%" to 0.85f,
                                    "100%" to 1.0f,
                                    "120%" to 1.2f,
                                    "140%" to 1.4f,
                                ),
                                selected = state.lyricFontScale,
                                onSelect = { viewModel.setLyricFontScale(it as Float) },
                                tvFocus = tvMode,
                            )
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(start = 64.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                        HyperSettingRow(
                            icon = Icons.Default.Tv,
                            iconBg = HyperTeal,
                            iconTint = Color.White,
                            title = "音乐屏保",
                            showDivider = false,
                        )
                        Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) {
                            if (einkActive) {
                                Text(
                                    text = "静态黑白",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "屏保样式",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    HyperSegmentedControl(
                                        options = listOf(
                                            "黑胶" to ScreensaverScenes.CLASSIC,
                                            "壁纸" to ScreensaverScenes.WALLPAPER,
                                            "律动" to ScreensaverScenes.RHYTHM,
                                            "留声机" to ScreensaverScenes.GRAMOPHONE,
                                        ),
                                        selected = state.screensaverScene,
                                        onSelect = { viewModel.setScreensaverScene(it as String) },
                                        tvFocus = tvMode,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "空闲自动进入",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    HyperSegmentedControl(
                                        options = listOf(
                                            "关闭自动" to 0,
                                            "空闲 3 分钟" to 3,
                                            "空闲 5 分钟" to 5,
                                            "空闲 10 分钟" to 10,
                                        ),
                                        selected = state.tvScreensaverTimeoutMin,
                                        onSelect = { viewModel.setTvScreensaverTimeoutMin(it as Int) },
                                        tvFocus = tvMode,
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                        ) {
                            HyperPillButton(
                                text = "立即进入屏保",
                                onClick = { viewModel.setScreensaverVisible(true) },
                                primary = true,
                                tvFocus = tvMode,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
    }

        // 5. 歌词与媒体控制面板卡
    val secLyricPanel: @Composable (FocusRequester?) -> Unit = { _ ->
            SettingsWidthContainer {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HyperSectionTitle("歌词与显示")
                    HyperCard(contentPadding = PaddingValues(0.dp)) {
                        HyperSettingRow(
                            icon = Icons.Default.Notifications,
                            iconBg = HyperBlue,
                            iconTint = Color.White,
                            title = "通知栏 / 锁屏 / 超级岛歌词",
                            trailing = {
                                HyperPillSwitch(
                                    checked = playback.notificationLyricEnabled,
                                    onCheckedChange = viewModel::setNotificationLyricEnabled,
                                )
                            },
                            onClick = {
                                viewModel.setNotificationLyricEnabled(!playback.notificationLyricEnabled)
                            },
                            showDivider = true,
                            tvFocus = tvMode,
                        )
                        HyperSettingRow(
                            icon = Icons.Default.Bluetooth,
                            iconBg = HyperTeal,
                            iconTint = Color.White,
                            title = "蓝牙/车载标准歌名",
                            trailing = {
                                HyperPillSwitch(
                                    checked = playback.bluetoothStandardMetadata,
                                    onCheckedChange = {
                                        PlaybackCoordinator.setBluetoothStandardMetadata(context, it)
                                    },
                                )
                            },
                            onClick = {
                                PlaybackCoordinator.setBluetoothStandardMetadata(
                                    context,
                                    !playback.bluetoothStandardMetadata,
                                )
                            },
                            showDivider = true,
                            tvFocus = tvMode,
                        )
                        HyperSettingRow(
                            icon = Icons.Default.PictureInPictureAlt,
                            iconBg = HyperPurple,
                            iconTint = Color.White,
                            title = "悬浮歌词",
                            trailing = {
                                HyperPillSwitch(
                                    checked = playback.floatingLyricsEnabled,
                                    onCheckedChange = { enabled ->
                                        updateFloatingLyrics(context, enabled)
                                    },
                                )
                            },
                            onClick = {
                                updateFloatingLyrics(context, !playback.floatingLyricsEnabled)
                            },
                            showDivider = true,
                            tvFocus = tvMode,
                        )
                        HyperSettingRow(
                            icon = Icons.Default.Translate,
                            iconBg = HyperTeal,
                            iconTint = Color.White,
                            title = "歌词繁简转换",
                            showDivider = false,
                        )
                        Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                            HyperSegmentedControl(
                                options = listOf(
                                    "原文" to "original",
                                    "简体" to "simplified",
                                    "繁体" to "traditional",
                                ),
                                selected = playback.lyricScriptMode,
                                onSelect = { value ->
                                    PlaybackCoordinator.setLyricScriptMode(context, value as String)
                                },
                                tvFocus = tvMode,
                            )
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(start = 64.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )

                        HyperSettingRow(
                            icon = Icons.Default.Timer,
                            iconBg = HyperGreen,
                            iconTint = Color.White,
                            title = "歌词时间偏移",
                            summary = "${playback.lyricOffsetMs} ms",
                            showDivider = false,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            HyperPillButton(
                                text = "-200ms",
                                onClick = {
                                    PlaybackCoordinator.setLyricOffsetMs(
                                        context,
                                        playback.lyricOffsetMs - 200L,
                                    )
                                },
                                tvFocus = tvMode,
                                modifier = Modifier.weight(1f),
                            )
                            HyperPillButton(
                                text = "+200ms",
                                onClick = {
                                    PlaybackCoordinator.setLyricOffsetMs(
                                        context,
                                        playback.lyricOffsetMs + 200L,
                                    )
                                },
                                tvFocus = tvMode,
                                modifier = Modifier.weight(1f),
                            )
                            HyperPillButton(
                                text = "归零",
                                onClick = {
                                    PlaybackCoordinator.setLyricOffsetMs(context, 0L)
                                },
                                primary = playback.lyricOffsetMs != 0L,
                                tvFocus = tvMode,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // 6. 电视与遥控卡
    val secTvRemote: @Composable (FocusRequester?) -> Unit = { firstFocus ->
            SettingsWidthContainer {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HyperSectionTitle("电视与遥控")
                    HyperCard(contentPadding = PaddingValues(0.dp)) {
                        HyperSettingRow(
                            icon = Icons.Default.PhoneAndroid,
                            iconBg = HyperBlue,
                            iconTint = Color.White,
                            title = "手机遥控",
                            summary = "手机与电视连接同一 Wi-Fi，扫码或输入地址即可控制播放、音量、搜索与页面切换",
                            trailing = {
                                HyperBadge(
                                    text = "局域网",
                                    color = HyperBlue,
                                    backgroundColor = MaterialTheme.colorScheme.primaryContainer,
                                )
                            },
                            onClick = { tvRemoteOpenAction?.invoke() },
                            tvFocus = true,
                            focusRequester = firstFocus,
                        )
                    }
                }
            }
        }

        // 6.5 设置备份与恢复卡（M5）
    val secSettingsBackup: @Composable (FocusRequester?) -> Unit = { firstFocus ->
            SettingsWidthContainer {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HyperSectionTitle("备份与恢复")
                    HyperCard(contentPadding = PaddingValues(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            HyperPillButton(
                                text = "导出设置",
                                onClick = {
                                    val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.CHINA).format(Date())
                                    exportSettingsLauncher.launch("muvocal-backup-$stamp.json")
                                },
                                primary = true,
                                icon = Icons.Default.Download,
                                enabled = !state.settingsBackupBusy,
                                tvFocus = tvMode,
                                focusRequester = firstFocus,
                                modifier = Modifier.weight(1f),
                            )
                            HyperPillButton(
                                text = "导入设置",
                                onClick = { showImportDialog = true },
                                icon = Icons.Default.Upload,
                                enabled = !state.settingsBackupBusy,
                                tvFocus = tvMode,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // 7. 关于卡
    val secAbout: @Composable (FocusRequester?) -> Unit = { _ ->
            SettingsWidthContainer {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HyperSectionTitle("关于")
                    HyperCard(contentPadding = PaddingValues(0.dp)) {
                        val updateInfo = state.updateInfo
                        HyperSettingRow(
                            icon = Icons.Default.SystemUpdate,
                            iconBg = HyperBlue,
                            iconTint = Color.White,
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
                                    onClick = {
                                        if (updateInfo != null) viewModel.showUpdateDialog()
                                        else viewModel.checkUpdate(manual = true)
                                    },
                                    primary = updateInfo != null,
                                    enabled = !state.updateChecking,
                                    tvFocus = tvMode,
                                )
                            },
                            onClick = {
                                if (updateInfo != null) viewModel.showUpdateDialog()
                                else viewModel.checkUpdate(manual = true)
                            },
                            showDivider = true,
                            tvFocus = tvMode,
                        )
                        HyperSettingRow(
                            icon = Icons.Default.Info,
                            iconBg = HyperBlue,
                            iconTint = Color.White,
                            title = "MuVocal 版本",
                            trailing = {
                                val pkgContext = androidx.compose.ui.platform.LocalContext.current
                                val versionLabel = remember(pkgContext) {
                                    runCatching {
                                        pkgContext.packageManager.getPackageInfo(pkgContext.packageName, 0).versionName
                                    }.getOrNull().orEmpty()
                                }
                                Text(
                                    versionLabel,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
    }

    if (!tvMode) {
        val allSections = listOf(
            secHeader,
            secAppearance,
            secAccount,
            secPlayback,
            secListeningHistory,
            secCache,
            secEq,
            secLyricPanel,
            secTvRemote,
            secSettingsBackup,
            secAbout,
        )
        // 预组合的纵向滚动容器：进入设置页时一次性完成组合，快速滑动只做绘制/位移，
        // 不再像 LazyColumn 那样在滑动过程中逐帧组合整张超长卡片，从而消除掉帧。
        val bottomInset = LocalHomeBottomInset.current
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 18.dp + bottomInset),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            allSections.forEach { content -> content(null) }
        }
    } else {
        val allSections = listOf(
            "account" to secAccount,
            "playback" to secPlayback,
            "listening_history" to secListeningHistory,
            "cache" to secCache,
            "eq" to secEq,
            "appearance" to secAppearance,
            "lyric_panel" to secLyricPanel,
            "tv_remote" to secTvRemote,
            "settings_backup" to secSettingsBackup,
            "about" to secAbout,
        )
        TvSettingsContent(allSections, initialFocusRequester)
    }
}

private data class TvSettingCategory(
    val label: String,
    val columns: List<List<String>>,
)

private val TV_SETTING_CATEGORIES = listOf(
    TvSettingCategory("账号与关于", listOf(listOf("account"), listOf("about"))),
    TvSettingCategory("播放与音质", listOf(listOf("playback", "listening_history"))),
    TvSettingCategory("缓存管理", listOf(listOf("cache"))),
    TvSettingCategory("外观与歌词", listOf(listOf("appearance"), listOf("lyric_panel"))),
    TvSettingCategory("音效与电视", listOf(listOf("eq"), listOf("tv_remote"))),
    TvSettingCategory("备份与恢复", listOf(listOf("settings_backup"))),
)

@Composable
private fun TvSettingsContent(
    sections: List<Pair<String, @Composable (FocusRequester?) -> Unit>>,
    initialFocusRequester: FocusRequester? = null,
) {
    val sectionMap = remember(sections) { sections.toMap() }
    var selectedIndex by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val effectiveIndex = selectedIndex
    val firstCategoryFocus = remember { FocusRequester() }
    val primaryFocus = initialFocusRequester ?: firstCategoryFocus
    val selectedChipFocusRequester = remember { FocusRequester() }
    val contentFocusRequester = remember { FocusRequester() }
    DisposableEffect(Unit) {
        tvSettingsFocusRequester = contentFocusRequester
        onDispose { if (tvSettingsFocusRequester === contentFocusRequester) tvSettingsFocusRequester = null }
    }
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        if (initialFocusRequester != null) return@LaunchedEffect
        kotlinx.coroutines.delay(40)
        runCatching { primaryFocus.requestFocus() }
    }
    val enterContent = {
        scope.launch {
            if (runCatching { contentFocusRequester.requestFocus() }.isFailure) {
                kotlinx.coroutines.delay(16)
                if (runCatching { contentFocusRequester.requestFocus() }.isFailure) {
                    focusManager.moveFocus(FocusDirection.Right)
                }
            }
        }
        Unit
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(
            modifier = Modifier.width(156.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                "设置",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 14.dp, bottom = 8.dp),
            )
            TV_SETTING_CATEGORIES.forEachIndexed { index, category ->
                TvSettingCategoryChip(
                    label = category.label,
                    selected = effectiveIndex == index,
                    onSelect = { selectedIndex = index },
                    onEnterContent = enterContent,
                    modifier = when {
                        index == 0 -> Modifier.focusRequester(primaryFocus)
                        effectiveIndex == index -> Modifier.focusRequester(selectedChipFocusRequester)
                        else -> Modifier
                    },
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val category = TV_SETTING_CATEGORIES[effectiveIndex]
            key(effectiveIndex) {
                val scrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
                                val moved = focusManager.moveFocus(FocusDirection.Left)
                                if (!moved) {
                                    val chipFocus = if (effectiveIndex == 0) {
                                        primaryFocus
                                    } else {
                                        selectedChipFocusRequester
                                    }
                                    runCatching { chipFocus.requestFocus() }
                                }
                                true
                            } else {
                                false
                            }
                        }
                        .padding(start = 4.dp, end = 16.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val firstSectionKey = category.columns.firstOrNull()?.firstOrNull()
                    category.columns.flatten().forEach { sectionKey ->
                        sectionMap[sectionKey]?.invoke(
                            if (sectionKey == firstSectionKey) contentFocusRequester else null,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TvSettingCategoryChip(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
    onEnterContent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val eink = LocalEinkMode.current
    val shape = RoundedCornerShape(14.dp)
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        animationSpec = if (eink) snap() else tween(durationMillis = 120),
        label = "tv_setting_chip_bg",
    )
    Row(
        modifier = modifier
            .onFocusChanged { focusState ->
                if (focusState.isFocused) onSelect()
            }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight) {
                    onEnterContent()
                    true
                } else {
                    false
                }
            }
            .background(bg, shape)
            .tvFocusable(shape = shape, onClick = onSelect)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) {
                if (eink) MaterialTheme.colorScheme.primary else HyperBlue
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

@Composable
private fun ListeningHistoryPage(
    records: List<ListeningRecord>,
    tvMode: Boolean,
    onClose: () -> Unit,
    onClear: () -> Unit,
) {
    BackHandler { onClose() }
    val timeFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA) }
    var confirmClear by remember { mutableStateOf(false) }
    var selectedPeriod by remember { mutableStateOf(ListeningStatPeriod.WEEK) }
    val today = remember { LocalDate.now() }
    val zone = remember { ZoneId.systemDefault() }
    val heatmap = remember(records, today) { ListeningStats.weeklyHeatmap(records, today, 12, zone) }
    val periodStats = remember(records, selectedPeriod, today) {
        ListeningStats.periodStats(records, selectedPeriod, today, zone, maxSongs = 8)
    }
    val firstRowFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (tvMode) {
            delay(60)
            runCatching { firstRowFocus.requestFocus() }
        }
    }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 18.dp,
                    bottom = 18.dp + LocalHomeBottomInset.current,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().widthIn(max = 920.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "听歌记录",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (records.isEmpty()) "暂无记录" else "共 ${records.size} 条 · 最新记录在前",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HyperPillButton(
                    text = "清空记录",
                    icon = Icons.Default.Delete,
                    danger = true,
                    enabled = records.isNotEmpty(),
                    tvFocus = tvMode,
                    onClick = { confirmClear = true },
                )
                Spacer(Modifier.width(10.dp))
                HyperPillButton(
                    text = "返回",
                    primary = true,
                    tvFocus = tvMode,
                    onClick = onClose,
                )
            }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().widthIn(max = 920.dp).weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "weekly_heat") {
                    WeeklyHeatCard(
                        weeks = heatmap,
                        tvMode = tvMode,
                        modifier = if (tvMode) Modifier.focusRequester(firstRowFocus) else Modifier,
                    )
                }
                item(key = "period_stats") {
                    PeriodStatsCard(
                        stats = periodStats,
                        selectedPeriod = selectedPeriod,
                        onSelectPeriod = { selectedPeriod = it },
                        tvMode = tvMode,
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
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    items(records, key = { it.sequence }) { record ->
                        ListeningHistoryRow(
                            record = record,
                            timeText = timeFormat.format(Date(record.playedAtMs)),
                            tvMode = tvMode,
                        )
                    }
                }
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            modifier = Modifier.navigationBarsPadding().imePadding(),
            title = { Text("清空听歌记录？") },
            text = { Text("将删除本机全部听歌记录，不影响最近播放与歌单。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClear()
                }) {
                    Text("清空", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun ListeningHistoryRow(
    record: ListeningRecord,
    timeText: String,
    tvMode: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .then(if (tvMode) Modifier.tvFocusable(shape = shape) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "#${record.sequence}",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBlue,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = record.song.name,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = record.song.artist.ifBlank { "未知歌手" },
                fontSize = 12.5.sp,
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
    tvMode: Boolean,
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
            .then(if (tvMode) Modifier.tvFocusable(shape = shape) else Modifier)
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
                        modifier = Modifier.size(15.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (label.isNotEmpty()) {
                            Text(
                                text = label,
                                fontSize = 9.sp,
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
                                .size(15.dp)
                                .clip(RoundedCornerShape(3.dp))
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
                        .size(10.dp)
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
    tvMode: Boolean,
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
            tvFocus = tvMode,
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
private fun SettingsWidthContainer(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 920.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun IconButtonWithFocus(
    tvFocus: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    val modifier = if (tvFocus) {
        Modifier
            .size(40.dp)
            .tvFocusable(shape = shape, onClick = onClick)
    } else {
        Modifier
            .size(40.dp)
            .clip(shape)
            .clickable(onClick = onClick)
    }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        content()
    }
}

private fun applyRepeatMode(context: Context, target: String) {
    repeat(3) {
        if (PlaybackCoordinator.state.value.repeatMode != target) {
            PlaybackCoordinator.cycleRepeatMode(context)
        }
    }
}

private fun updateFloatingLyrics(context: Context, enabled: Boolean) {
    if (!enabled) {
        PlaybackCoordinator.setFloatingLyricsEnabled(context, false)
    } else if (AndroidSettings.canDrawOverlays(context)) {
        PlaybackCoordinator.setFloatingLyricsEnabled(context, true)
    } else {
        Toast.makeText(context, "请授予“显示在其他应用上层”权限后再开启", Toast.LENGTH_LONG).show()
        runCatching {
            context.startActivity(
                Intent(
                    AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}"),
                ),
            )
        }
    }
}
