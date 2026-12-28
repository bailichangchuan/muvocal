package com.muvocal.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muvocal.app.data.Playlist
import com.muvocal.app.data.Song
import com.muvocal.app.data.UpdateInfo
import com.muvocal.desktop.DesktopAppContainer
import com.muvocal.desktop.data.DesktopPaths

@Composable
fun MuVocalDesktopApp(viewModel: DesktopAppViewModel) {
    val state by viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        val message = state.message
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.dismissMessage()
        }
    }
    LaunchedEffect(state.infoMessage) {
        val info = state.infoMessage
        if (!info.isNullOrBlank()) {
            snackbarHostState.showSnackbar(info)
            viewModel.clearInfoMessage()
        }
    }

    MuVocalTheme {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            // 默认不要求登录：直接进入主界面免登录使用；仅在设置页手动开启登录后显示扫码登录页
            if (state.loginPageVisible) {
                LoginScreen(
                    qrInfo = state.qrInfo,
                    qrLoading = state.qrLoading,
                    qrStatusText = state.qrStatusText,
                    statusMessage = state.message,
                    onRefresh = {
                        if (state.reauthMode) viewModel.startReauth() else viewModel.startQrLogin()
                    },
                    onCancelReauth = if (state.loggedIn && state.reauthMode) {
                        { viewModel.cancelReauth() }
                    } else {
                        null
                    },
                    liteLoginEnabled = state.liteLoginEnabled,
                    onToggleLiteLogin = { viewModel.setLiteLoginEnabled(it) },
                    onCloseLoginPage = if (!state.loggedIn || !state.reauthMode) {
                        { viewModel.closeLoginPage() }
                    } else {
                        null
                    },
                )
            } else {
                MainShell(viewModel, state)
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
            )
            val updateInfo = state.updateInfo
            if (state.updateDialogVisible && updateInfo != null) {
                val uriHandler = LocalUriHandler.current
                DesktopUpdateDialog(
                    info = updateInfo,
                    onUpdate = {
                        viewModel.dismissUpdateDialog()
                        runCatching { uriHandler.openUri(updateInfo.downloadUrl) }
                    },
                    onLater = { viewModel.dismissUpdateDialog() },
                    onSkip = { viewModel.skipUpdateVersion() },
                )
            }
        }
    }
}

@Composable
private fun DesktopUpdateDialog(
    info: UpdateInfo,
    onUpdate: () -> Unit,
    onLater: () -> Unit,
    onSkip: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onLater,
        shape = RoundedCornerShape(26.dp),
        title = { Text("发现新版本 v${info.latestVersion}", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "当前版本 v${info.currentVersion}，GitHub 最新版本 v${info.latestVersion}",
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (info.releaseNotes.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp),
                        ) {
                            Text(
                                info.releaseNotes,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onUpdate) { Text("前往下载", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onSkip) { Text("忽略此版本") }
                TextButton(onClick = onLater) { Text("稍后") }
            }
        },
    )
}

@Composable
private fun MainShell(viewModel: DesktopAppViewModel, state: AppUiState) {
    Box(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .width(96.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                androidx.compose.foundation.Image(
                    painter = painterResource("images/logo.png"),
                    contentDescription = "MuVocal",
                    modifier = Modifier.size(52.dp).clip(RoundedCornerShape(15.dp)),
                )
                Spacer(Modifier.height(20.dp))
                NavRailItem("我的音乐", Icons.Default.LibraryMusic, state.tab == MainTab.LIBRARY) {
                    viewModel.setTab(MainTab.LIBRARY)
                }
                Spacer(Modifier.height(10.dp))
                NavRailItem("搜索", Icons.Default.Search, state.tab == MainTab.SEARCH) {
                    viewModel.setTab(MainTab.SEARCH)
                }
                Spacer(Modifier.height(10.dp))
                NavRailItem("设置", Icons.Default.Settings, state.tab == MainTab.SETTINGS) {
                    viewModel.setTab(MainTab.SETTINGS)
                }
                Spacer(Modifier.weight(1f))
                Text("Windows", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                when (state.tab) {
                    MainTab.LIBRARY -> LibraryScreen(viewModel, state)
                    MainTab.SEARCH -> SearchScreen(viewModel, state)
                    MainTab.SETTINGS -> SettingsScreen(viewModel, state)
                }
            }
            PlayerPanel(viewModel, state, modifier = Modifier.width(396.dp).fillMaxHeight())
        }
        if (state.showFullPlayer) {
            FullPlayerOverlay(viewModel, state, onClose = { viewModel.setFullPlayer(false) })
        }
    }
}

@Composable
private fun NavRailItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(76.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 11.5.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, color = tint)
    }
}

@Composable
private fun LibraryScreen(viewModel: DesktopAppViewModel, state: AppUiState) {
    var showCreateDialog by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("我的音乐", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.weight(1f))
            HyperPillButton(
                text = if (state.loadingLibrary) "加载中…" else "刷新歌单",
                icon = Icons.Default.Refresh,
                enabled = state.loggedIn && !state.loadingLibrary,
                onClick = { viewModel.loadLibrary() },
            )
        }
        Spacer(Modifier.height(12.dp))
        if (!state.loggedIn) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(
                    Icons.Default.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "未登录",
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                HyperPillButton(
                    text = "登录",
                    icon = Icons.Default.Person,
                    primary = true,
                    onClick = { viewModel.setTab(MainTab.SETTINGS) },
                )
            }
            Spacer(Modifier.height(10.dp))
        }
        if (state.loggedIn && state.sessionExpired) {
            SessionExpiredBanner(onReauth = { viewModel.startReauth() })
            Spacer(Modifier.height(10.dp))
        }
        HyperSegmentedControl(
            options = LibraryTab.values().map { it.label to it },
            selected = state.libraryTab,
            onSelect = { viewModel.setLibraryTab(it as LibraryTab) },
            modifier = Modifier.width(380.dp),
        )
        Spacer(Modifier.height(12.dp))
        val selected = state.selectedPlaylist
        when {
            state.libraryTab == LibraryTab.PLAYLISTS && selected != null -> {
                PlaylistDetailContent(viewModel, state, selected)
            }
            state.libraryTab == LibraryTab.PLAYLISTS -> {
                PlaylistsContent(viewModel, state, onCreate = { showCreateDialog = true })
            }
            state.libraryTab == LibraryTab.HISTORY -> {
                HistoryContent(viewModel, state)
            }
            else -> {
                LocalContent(viewModel, state)
            }
        }
        val error = state.libraryError
        if (!error.isNullOrBlank() && !state.sessionExpired) {
            Spacer(Modifier.height(8.dp))
            Text(text = error, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.error)
        }
    }
    if (showCreateDialog) {
        CreatePlaylistDialog(
            onConfirm = { name ->
                showCreateDialog = false
                viewModel.createPlaylist(name)
            },
            onDismiss = { showCreateDialog = false },
        )
    }
}

@Composable
private fun PlaylistsContent(viewModel: DesktopAppViewModel, state: AppUiState, onCreate: () -> Unit) {
    if (state.loadingLibrary && state.playlists.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(modifier = Modifier.size(34.dp), strokeWidth = 3.dp)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 12.dp),
    ) {
        item {
            HyperCard(onClick = onCreate, cornerRadius = 22.dp, contentPadding = PaddingValues(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.width(14.dp))
                    Text("新建歌单", fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        if (state.playlists.isEmpty()) {
            item {
                Text(
                    text = "暂无歌单",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
        }
        items(state.playlists, key = { it.id }) { playlist ->
            HyperCard(
                onClick = { viewModel.selectPlaylist(playlist) },
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.LibraryMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = playlist.name,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${playlist.songCount} 首" + if (playlist.special) " · 收藏歌单" else " · 自建歌单",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistDetailContent(viewModel: DesktopAppViewModel, state: AppUiState, playlist: Playlist) {
    var addTarget by remember { mutableStateOf<Song?>(null) }
    val tracks = state.playlistTracks
    val currentSongId by rememberCurrentSongId()
    Column(modifier = Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { viewModel.closePlaylist() }) {
                Icon(Icons.Default.ArrowBack, contentDescription = "返回歌单列表", tint = MaterialTheme.colorScheme.onBackground)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (state.loadingTracks) "加载中…" else "${tracks.size} 首",
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HyperPillButton(
                text = "播放全部",
                icon = Icons.Default.PlayArrow,
                primary = true,
                enabled = tracks.isNotEmpty(),
                onClick = { viewModel.play(tracks, 0) },
            )
            Spacer(Modifier.width(8.dp))
            HyperPillButton(
                text = "全部入队",
                icon = Icons.Default.QueueMusic,
                enabled = tracks.isNotEmpty(),
                onClick = { viewModel.addToQueue(tracks) },
            )
        }
        Spacer(Modifier.height(8.dp))
        if (state.loadingTracks) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                itemsIndexed(tracks, key = { _, song -> song.id }) { index, song ->
                    SongRow(
                        song = song,
                        index = index + 1,
                        isCurrent = currentSongId == song.id,
                        onPlay = { viewModel.play(tracks, index) },
                        onAddToQueue = { viewModel.addToQueue(listOf(song)) },
                        onAddToPlaylist = { addTarget = song },
                        onRemove = { viewModel.removeSongsFromPlaylist(playlist, listOf(song)) },
                    )
                }
            }
        }
    }
    addTarget?.let { song ->
        AddToPlaylistDialog(
            song = song,
            playlists = state.playlists,
            onAdd = { playlistTarget ->
                viewModel.addSongsToPlaylist(playlistTarget, listOf(song))
                addTarget = null
            },
            onDismiss = { addTarget = null },
        )
    }
}

@Composable
private fun HistoryContent(viewModel: DesktopAppViewModel, state: AppUiState) {
    val currentSongId by rememberCurrentSongId()
    var addTarget by remember { mutableStateOf<Song?>(null) }
    if (state.history.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("暂无记录", fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(bottom = 12.dp),
    ) {
        itemsIndexed(state.history, key = { _, song -> song.id }) { index, song ->
            SongRow(
                song = song,
                index = index + 1,
                isCurrent = currentSongId == song.id,
                onPlay = { viewModel.play(state.history, index) },
                onAddToQueue = { viewModel.addToQueue(listOf(song)) },
                onAddToPlaylist = { addTarget = song },
            )
        }
    }
    addTarget?.let { song ->
        AddToPlaylistDialog(
            song = song,
            playlists = state.playlists,
            onAdd = { playlistTarget ->
                viewModel.addSongsToPlaylist(playlistTarget, listOf(song))
                addTarget = null
            },
            onDismiss = { addTarget = null },
        )
    }
}

@Composable
private fun LocalContent(viewModel: DesktopAppViewModel, state: AppUiState) {
    val currentSongId by rememberCurrentSongId()
    val folders = state.localFolders
    Column(modifier = Modifier.fillMaxSize()) {
        HyperCard(cornerRadius = 22.dp, contentPadding = PaddingValues(14.dp)) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (folders.isEmpty()) "本地音乐文件夹" else "本地音乐文件夹（${folders.size}）",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = folders.joinToString("\n").ifBlank { DesktopPaths.defaultMusicDir },
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        HyperPillButton(
                            text = "添加文件夹",
                            icon = Icons.Default.FolderOpen,
                            onClick = {
                                val dir = FileDialogs.pickDirectory("选择音乐文件夹")
                                if (dir != null) {
                                    viewModel.setLocalFolders((folders + dir.absolutePath).joinToString(";"))
                                }
                            },
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (folders.isNotEmpty()) {
                                HyperPillButton(text = "重置目录", danger = true, onClick = { viewModel.setLocalFolders("") })
                            }
                            HyperPillButton(
                                text = if (state.loadingLocal) "扫描中…" else "重新扫描",
                                icon = Icons.Default.Refresh,
                                enabled = !state.loadingLocal,
                                onClick = { viewModel.scanLocal() },
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (state.loadingLocal) "扫描中…" else "共 ${state.localSongs.size} 首",
                fontSize = 12.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            HyperPillButton(
                text = "播放本地文件",
                icon = Icons.Default.PlayArrow,
                primary = true,
                onClick = {
                    val file = FileDialogs.pickFile("选择音频文件", listOf("mp3", "flac", "wav", "aiff", "aif"))
                    if (file != null) viewModel.playLocalFile(file)
                },
            )
        }
        Spacer(Modifier.height(6.dp))
        if (state.localSongs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (state.localScanned) "暂无本地音乐" else "扫描中…",
                    fontSize = 13.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                itemsIndexed(state.localSongs, key = { _, song -> song.id }) { index, song ->
                    SongRow(
                        song = song,
                        index = index + 1,
                        isCurrent = currentSongId == song.id,
                        onPlay = { viewModel.play(state.localSongs, index) },
                        onAddToQueue = { viewModel.addToQueue(listOf(song)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchScreen(viewModel: DesktopAppViewModel, state: AppUiState) {
    val currentSongId by rememberCurrentSongId()
    var addTarget by remember { mutableStateOf<Song?>(null) }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 22.dp)) {
        Text("搜索", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(12.dp))
        if (!state.loggedIn) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(46.dp),
                    )
                    Text("未登录", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HyperPillButton(
                        text = "登录",
                        icon = Icons.Default.Person,
                        primary = true,
                        onClick = { viewModel.setTab(MainTab.SETTINGS) },
                    )
                }
            }
            return
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { viewModel.setSearchQuery(it) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = hyperTextFieldColors(),
                placeholder = { Text("搜索", fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { viewModel.search() }),
            )
            Spacer(Modifier.width(10.dp))
            HyperPillButton(
                text = if (state.searching) "搜索中…" else "搜索",
                icon = Icons.Default.Search,
                primary = true,
                enabled = !state.searching && state.searchQuery.isNotBlank(),
                onClick = { viewModel.search() },
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = when {
                    state.searching -> "搜索中…"
                    state.searchResults.isNotEmpty() -> "共 ${if (state.searchTotal > 0) state.searchTotal else state.searchResults.size} 首"
                    else -> ""
                },
                fontSize = 12.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (state.searchResults.isNotEmpty()) {
                HyperPillButton(
                    text = "全部入队",
                    icon = Icons.Default.QueueMusic,
                    onClick = { viewModel.addToQueue(state.searchResults) },
                )
            }
        }
        val err = state.searchError
        if (!err.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(err, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(6.dp))
        if (state.searching) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(34.dp), strokeWidth = 3.dp)
            }
        } else if (state.searchResults.isNotEmpty()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                itemsIndexed(state.searchResults, key = { _, song -> song.id }) { index, song ->
                    SongRow(
                        song = song,
                        index = index + 1,
                        isCurrent = currentSongId == song.id,
                        onPlay = { viewModel.play(state.searchResults, index) },
                        onAddToQueue = { viewModel.addToQueue(listOf(song)) },
                        onAddToPlaylist = { addTarget = song },
                    )
                }
                if (state.searchHasMore || state.searchError != null) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                            HyperPillButton(
                                text = if (state.searchLoadingMore) "加载中…" else if (state.searchHasMore) "加载更多" else "重试加载更多",
                                icon = Icons.Default.Add,
                                enabled = !state.searchLoadingMore,
                                onClick = { viewModel.loadMoreSearch(force = true) },
                            )
                        }
                    }
                }
            }
        } else if (state.searchError.isNullOrBlank()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(42.dp),
                )
            }
        }
    }
    addTarget?.let { song ->
        AddToPlaylistDialog(
            song = song,
            playlists = state.playlists,
            onAdd = { playlistTarget ->
                viewModel.addSongsToPlaylist(playlistTarget, listOf(song))
                addTarget = null
            },
            onDismiss = { addTarget = null },
        )
    }
}

@Composable
fun SongRow(
    song: Song,
    index: Int?,
    isCurrent: Boolean,
    onPlay: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
) {
    val bg = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else Color.Transparent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onPlay)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.width(30.dp), contentAlignment = Alignment.Center) {
            if (isCurrent) {
                Icon(Icons.Default.MusicNote, contentDescription = "正在播放", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
            } else if (index != null) {
                Text(index.toString(), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.name,
                fontSize = 14.5.sp,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${song.artist} · ${song.album}",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (song.durationMs > 0L) {
            Text(
                text = hyperFormatDuration(song.durationMs),
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
        IconButton(onClick = onAddToQueue, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Default.QueueMusic, contentDescription = "加入播放队列", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
        }
        if (onAddToPlaylist != null) {
            IconButton(onClick = onAddToPlaylist, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.PlaylistAdd, contentDescription = "添加到歌单", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
            }
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "从歌单移除", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
private fun CreatePlaylistDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(26.dp),
        title = { Text("新建歌单", fontWeight = FontWeight.SemiBold) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = hyperTextFieldColors(),
                placeholder = { Text("歌单名称", fontSize = 14.sp) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text("创建", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun AddToPlaylistDialog(
    song: Song,
    playlists: List<Playlist>,
    onAdd: (Playlist) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(26.dp),
        title = { Text("添加到歌单", fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                Text(
                    text = song.name,
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                if (playlists.isEmpty()) {
                    Text("暂无歌单", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(playlists, key = { it.id }) { playlist ->
                            HyperCard(
                                onClick = { onAdd(playlist) },
                                cornerRadius = 16.dp,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.LibraryMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = playlist.name,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}
