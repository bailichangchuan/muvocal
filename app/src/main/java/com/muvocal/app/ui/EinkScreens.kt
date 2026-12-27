package com.muvocal.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.muvocal.app.AppContainer
import com.muvocal.app.R
import com.muvocal.app.data.CachedAudioItem
import com.muvocal.app.data.Playlist
import com.muvocal.app.data.Song
import com.muvocal.app.lyrics.LyricLine
import com.muvocal.app.playback.PlaybackCoordinator
import com.muvocal.app.playback.PlaybackUiState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.abs

/**
 * 墨水屏专用主界面：
 * - 类似电视模式的「左侧导航 + 右侧内容 + 底部播放条」布局；
 * - 歌单、歌曲列表、播放队列、歌词、设置全部采用整页翻页，不使用滚动；
 * - 全程纯黑白高对比，无动画、无渐变、无阴影、无封面图，避免残影与频繁刷新。
 */

private val THUMB_INSET = 10.dp

private sealed interface EinkRoute {
    data object Main : EinkRoute
    data class PlaylistDetail(val playlist: Playlist) : EinkRoute
    data object Player : EinkRoute
    data object CacheList : EinkRoute
}

@Composable
fun EinkHomeScreen(
    state: AppUiState,
    viewModel: AppViewModel,
    context: Context,
) {
    val playback by rememberStablePlayback()
    var route by remember { mutableStateOf<EinkRoute>(EinkRoute.Main) }

    // 墨水屏界面自带播放与歌词页，关闭旧的全屏播放器覆盖层
    LaunchedEffect(Unit) {
        if (viewModel.state.value.showFullPlayer) viewModel.setFullPlayer(false)
    }

    BackHandler(enabled = route != EinkRoute.Main) {
        when (route) {
            is EinkRoute.PlaylistDetail -> {
                viewModel.closePlaylist()
                route = EinkRoute.Main
            }
            EinkRoute.Player, EinkRoute.CacheList -> route = EinkRoute.Main
            EinkRoute.Main -> Unit
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        if (state.sessionExpired) {
            SessionExpiredBanner(
                onReauth = viewModel::startReauth,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp),
            )
        }
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            EinkNavRail(
                selected = resolveHyperNav(state),
                onSelect = { destination ->
                    if (route is EinkRoute.PlaylistDetail) viewModel.closePlaylist()
                    route = EinkRoute.Main
                    selectHyperNav(viewModel, destination)
                },
            )
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                when (val current = route) {
                    EinkRoute.Main -> EinkMainContent(
                        state = state,
                        viewModel = viewModel,
                        playback = playback,
                        onOpenPlaylist = { playlist ->
                            viewModel.selectPlaylist(playlist)
                            route = EinkRoute.PlaylistDetail(playlist)
                        },
                        onOpenCacheList = { route = EinkRoute.CacheList },
                    )
                    is EinkRoute.PlaylistDetail -> EinkPlaylistDetailPage(
                        state = state,
                        viewModel = viewModel,
                        playlist = current.playlist,
                        currentSongId = playback.currentSong?.id,
                        onBack = {
                            viewModel.closePlaylist()
                            route = EinkRoute.Main
                        },
                    )
                    EinkRoute.Player -> EinkPlayerPage(
                        playback = playback,
                        context = context,
                        onBack = { route = EinkRoute.Main },
                    )
                    EinkRoute.CacheList -> EinkCacheListPage(
                        viewModel = viewModel,
                        currentSongId = playback.currentSong?.id,
                        onBack = { route = EinkRoute.Main },
                    )
                }
            }
        }
        if (route != EinkRoute.Player) {
            HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.outlineVariant)
            EinkBottomBar(
                playback = playback,
                context = context,
                onOpenPlayer = { if (playback.currentSong != null) route = EinkRoute.Player },
            )
        }
    }
}

@Composable
private fun EinkNavRail(
    selected: HyperNavDestination,
    onSelect: (HyperNavDestination) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .width(112.dp)
            .fillMaxHeight()
            .background(colors.surface)
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.onSurface),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = "MuVocal",
                colorFilter = ColorFilter.tint(colors.surface),
                modifier = Modifier.requiredSize(58.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        HyperNavDestination.entries.forEach { destination ->
            val active = selected == destination
            val bg = if (active) colors.onSurface else Color.Transparent
            val fg = if (active) colors.surface else colors.onSurface
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(bg)
                    .border(
                        width = if (active) 2.dp else 1.dp,
                        color = if (active) colors.onSurface else colors.outlineVariant,
                        shape = RoundedCornerShape(8.dp),
                    )
                    .clickable { onSelect(destination) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = hyperNavIcon(destination),
                    contentDescription = destination.label,
                    tint = fg,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = destination.label,
                    color = fg,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun EinkMainContent(
    state: AppUiState,
    viewModel: AppViewModel,
    playback: PlaybackUiState,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenCacheList: () -> Unit,
) {
    when (resolveHyperNav(state)) {
        HyperNavDestination.PLAYLISTS -> EinkPlaylistsPage(
            state = state,
            viewModel = viewModel,
            onOpenPlaylist = onOpenPlaylist,
        )
        HyperNavDestination.SEARCH -> EinkSearchPage(
            state = state,
            viewModel = viewModel,
            currentSongId = playback.currentSong?.id,
        )
        HyperNavDestination.HISTORY -> EinkHistoryPage(
            state = state,
            viewModel = viewModel,
            currentSongId = playback.currentSong?.id,
        )
        HyperNavDestination.LOCAL -> EinkLocalPage(
            state = state,
            viewModel = viewModel,
            currentSongId = playback.currentSong?.id,
        )
        HyperNavDestination.SETTINGS -> EinkSettingsPage(
            state = state,
            viewModel = viewModel,
            playback = playback,
            onOpenCacheList = onOpenCacheList,
        )
    }
}

@Composable
private fun EinkPlaylistsPage(
    state: AppUiState,
    viewModel: AppViewModel,
    onOpenPlaylist: (Playlist) -> Unit,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            modifier = Modifier.navigationBarsPadding().imePadding(),
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = { Text("新建歌单", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    singleLine = true,
                    label = { Text("歌单名称") },
                    colors = hyperTextFieldColors(),
                )
            },
            confirmButton = {
                EinkTextButton(
                    text = "创建",
                    primary = true,
                    enabled = newPlaylistName.isNotBlank() && !state.playlistMutationBusy,
                    onClick = {
                        viewModel.createPlaylist(newPlaylistName)
                        showCreateDialog = false
                    },
                )
            },
            dismissButton = {
                EinkTextButton(
                    text = "取消",
                    onClick = { showCreateDialog = false },
                )
            },
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        EinkPageHeader(
            title = "歌单",
            subtitle = "${state.playlists.size} 个歌单",
        ) {
            EinkTextButton(
                text = "刷新",
                enabled = !state.loadingLibrary,
                onClick = { viewModel.loadLibrary() },
            )
            Spacer(Modifier.width(10.dp))
            EinkTextButton(
                text = "新建歌单",
                primary = true,
                enabled = !state.playlistMutationBusy,
                onClick = {
                    newPlaylistName = ""
                    showCreateDialog = true
                },
            )
        }
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val available = (maxHeight - 68.dp).coerceAtLeast(72.dp)
            val perPage = (available.value / 72f).toInt().coerceIn(2, 10)
            val totalPages = if (state.playlists.isEmpty()) 1 else (state.playlists.size + perPage - 1) / perPage
            var page by remember(state.playlists) { mutableIntStateOf(0) }
            val safePage = page.coerceIn(0, totalPages - 1)
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds()
                        .padding(horizontal = 28.dp),
                ) {
                    when {
                        state.loadingLibrary && state.playlists.isEmpty() -> EinkCenterHint("正在加载歌单…")
                        state.playlists.isEmpty() -> EinkCenterHint(
                            state.libraryError ?: "暂无歌单",
                        )
                        else -> {
                            val from = safePage * perPage
                            val items = state.playlists.subList(
                                from,
                                (from + perPage).coerceAtMost(state.playlists.size),
                            )
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items.forEachIndexed { offset, playlist ->
                                    EinkPlaylistRow(
                                        index = from + offset,
                                        playlist = playlist,
                                        onClick = { onOpenPlaylist(playlist) },
                                    )
                                }
                            }
                        }
                    }
                }
                EinkPager(
                    page = safePage,
                    totalPages = totalPages,
                    onPageChange = { page = it.coerceIn(0, totalPages - 1) },
                )
            }
        }
    }
}

@Composable
private fun EinkPlaylistRow(
    index: Int,
    playlist: Playlist,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.surface)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = (index + 1).toString().padStart(2, '0'),
            fontSize = 15.sp,
            color = colors.onSurfaceVariant,
            modifier = Modifier.width(44.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (playlist.songCount > 0) "${playlist.songCount} 首歌曲" else "歌单",
                fontSize = 12.5.sp,
                color = colors.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Text(
            text = "打开 ›",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = colors.onSurface,
        )
    }
}

@Composable
private fun EinkPlaylistDetailPage(
    state: AppUiState,
    viewModel: AppViewModel,
    playlist: Playlist,
    currentSongId: String?,
    onBack: () -> Unit,
) {
    val tracks = state.playlistTracks
    Column(modifier = Modifier.fillMaxSize()) {
        EinkPageHeader(
            title = playlist.name,
            subtitle = when {
                state.loadingTracks -> "加载中…"
                else -> "${tracks.size} 首歌曲"
            },
        ) {
            EinkTextButton(text = "返回", onClick = onBack)
            Spacer(Modifier.width(10.dp))
            EinkTextButton(
                text = "播放全部",
                primary = true,
                enabled = tracks.isNotEmpty(),
                onClick = { viewModel.play(tracks, 0) },
            )
        }
        EinkSongListPager(
            songs = tracks,
            currentSongId = currentSongId,
            loading = state.loadingTracks,
            loadingText = "正在加载歌单歌曲…",
            emptyText = "暂无可播放歌曲",
            errorText = state.libraryError,
            onPlay = { index -> viewModel.play(tracks, index) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun EinkHistoryPage(
    state: AppUiState,
    viewModel: AppViewModel,
    currentSongId: String?,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        EinkPageHeader(
            title = "最近播放",
            subtitle = "${state.history.size} 首歌曲",
        ) {
            EinkTextButton(
                text = "刷新",
                enabled = !state.loadingLibrary,
                onClick = { viewModel.loadLibrary() },
            )
            Spacer(Modifier.width(10.dp))
            EinkTextButton(
                text = "播放全部",
                primary = true,
                enabled = state.history.isNotEmpty(),
                onClick = { viewModel.play(state.history, 0) },
            )
        }
        EinkSongListPager(
            songs = state.history,
            currentSongId = currentSongId,
            loading = state.loadingLibrary,
            loadingText = "正在加载最近播放…",
            emptyText = "暂无最近播放记录",
            errorText = state.libraryError,
            onPlay = { index -> viewModel.play(state.history, index) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun EinkSearchPage(
    state: AppUiState,
    viewModel: AppViewModel,
    currentSongId: String?,
) {
    var query by remember { mutableStateOf(state.searchQuery) }
    val focusManager = LocalFocusManager.current
    Column(modifier = Modifier.fillMaxSize()) {
        EinkPageHeader(
            title = "搜索",
            subtitle = when {
                state.searching -> "搜索中…"
                state.searchTotal > 0 -> "共 ${state.searchTotal} 首结果"
                else -> "搜索歌曲、歌手"
            },
        ) {
            if (state.searchHasMore) {
                EinkTextButton(
                    text = if (state.searchLoadingMore) "加载中…" else "加载更多",
                    enabled = !state.searchLoadingMore,
                    onClick = { viewModel.loadMoreSearch() },
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    viewModel.setSearchQuery(it)
                },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("搜索关键词") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        focusManager.clearFocus()
                        viewModel.search()
                    },
                ),
                colors = hyperTextFieldColors(),
            )
            Spacer(Modifier.width(12.dp))
            EinkTextButton(
                text = "搜索",
                primary = true,
                enabled = !state.searching && query.isNotBlank(),
                onClick = {
                    focusManager.clearFocus()
                    viewModel.search()
                },
            )
        }
        EinkSongListPager(
            songs = state.searchResults,
            currentSongId = currentSongId,
            loading = state.searching,
            loadingText = "正在搜索…",
            emptyText = if (state.searchQuery.isBlank()) "搜索歌曲、歌手" else "无搜索结果",
            errorText = state.searchError,
            onPlay = { index -> viewModel.play(state.searchResults, index) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun EinkLocalPage(
    state: AppUiState,
    viewModel: AppViewModel,
    currentSongId: String?,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val permission = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { allowed ->
        granted = allowed
        if (allowed) viewModel.scanLocal()
    }
    val scanner = AppContainer.localScanner
    var lyricTreeReady by remember { mutableStateOf(scanner.hasLyricTree()) }
    val lyricTreeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            scanner.saveLyricTree(uri)
            lyricTreeReady = true
            viewModel.scanLocal()
        }
    }
    LaunchedEffect(granted) {
        if (granted && !state.localScanned) viewModel.scanLocal()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        EinkPageHeader(
            title = "本地音乐",
            subtitle = when {
                !granted -> "未授权读取音频"
                else -> "${state.localSongs.size} 首本地音频${if (state.loadingLocal) " · 扫描中…" else ""}"
            },
        ) {
            EinkTextButton(
                text = if (lyricTreeReady) "歌词目录已关联" else "关联歌词目录",
                enabled = granted,
                onClick = { lyricTreeLauncher.launch(null) },
            )
            Spacer(Modifier.width(10.dp))
            if (granted) {
                EinkTextButton(
                    text = "重新扫描",
                    enabled = !state.loadingLocal,
                    onClick = { viewModel.scanLocal() },
                )
            } else {
                EinkTextButton(
                    text = "授权并扫描",
                    primary = true,
                    onClick = { permissionLauncher.launch(permission) },
                )
            }
        }
        if (granted) {
            EinkSongListPager(
                songs = state.localSongs,
                currentSongId = currentSongId,
                loading = state.loadingLocal,
                loadingText = "正在扫描本地音频…",
                emptyText = "未发现本机音频文件",
                errorText = state.libraryError,
                onPlay = { index -> viewModel.play(state.localSongs, index) },
                modifier = Modifier.weight(1f),
            )
        } else {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                EinkCenterHint("授权后可离线播放本机音频文件")
            }
        }
    }
}

@Composable
private fun EinkSongListPager(
    songs: List<Song>,
    currentSongId: String?,
    loading: Boolean,
    loadingText: String,
    emptyText: String,
    errorText: String?,
    onPlay: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val available = (maxHeight - 68.dp).coerceAtLeast(72.dp)
        val perPage = (available.value / 72f).toInt().coerceIn(2, 10)
        val totalPages = if (songs.isEmpty()) 1 else (songs.size + perPage - 1) / perPage
        var page by remember(songs) { mutableIntStateOf(0) }
        val safePage = page.coerceIn(0, totalPages - 1)
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .padding(horizontal = 28.dp),
            ) {
                when {
                    loading && songs.isEmpty() -> EinkCenterHint(loadingText)
                    songs.isEmpty() -> EinkCenterHint(errorText ?: emptyText)
                    else -> {
                        val from = safePage * perPage
                        val items = songs.subList(from, (from + perPage).coerceAtMost(songs.size))
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items.forEachIndexed { offset, song ->
                                val index = from + offset
                                EinkSongRow(
                                    index = index,
                                    song = song,
                                    isCurrent = currentSongId != null && song.id == currentSongId,
                                    onClick = { onPlay(index) },
                                )
                            }
                        }
                    }
                }
            }
            EinkPager(
                page = safePage,
                totalPages = totalPages,
                onPageChange = { page = it.coerceIn(0, totalPages - 1) },
            )
        }
    }
}

@Composable
private fun EinkSongRow(
    index: Int,
    song: Song,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val bg = if (isCurrent) colors.onSurface else colors.surface
    val fg = if (isCurrent) colors.surface else colors.onSurface
    val sub = if (isCurrent) colors.surface else colors.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, if (isCurrent) colors.onSurface else colors.outlineVariant, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = (index + 1).toString().padStart(2, '0'),
            fontSize = 15.sp,
            color = sub,
            modifier = Modifier.width(44.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.name,
                fontSize = 17.sp,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artist.ifBlank { "未知歌手" },
                fontSize = 12.5.sp,
                color = sub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isCurrent) {
            Text(
                text = "播放中",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = fg,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        if (song.durationMs > 0) {
            Text(
                text = hyperFormatDuration(song.durationMs),
                fontSize = 13.sp,
                color = sub,
            )
        }
    }
}

@Composable
private fun EinkPlayerPage(
    playback: PlaybackUiState,
    context: Context,
    onBack: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    val song = playback.currentSong
    val mediaDurationMs by rememberDurationMs()
    val durationMs = if (mediaDurationMs > 0L) mediaDurationMs else (song?.durationMs ?: 0L)
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 28.dp, end = 28.dp, top = 20.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EinkTextButton(text = "返回", onClick = onBack)
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song?.name ?: "未在播放",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when {
                        tab == 1 && playback.queue.isNotEmpty() ->
                            "队列 ${playback.queue.size} 首 · 第 ${playback.index + 1} 首"
                        song == null -> "从歌单中选择歌曲开始播放"
                        else -> {
                            val status = when {
                                playback.isLoading -> "正在加载"
                                playback.isPlaying -> "正在播放"
                                else -> "已暂停"
                            }
                            "$status · ${song.artist.ifBlank { "未知歌手" }}"
                        }
                    },
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            EinkSegmentedOption(
                text = "歌词",
                selected = tab == 0,
                onClick = { tab = 0 },
            )
            Spacer(Modifier.width(8.dp))
            EinkSegmentedOption(
                text = "队列",
                selected = tab == 1,
                onClick = { tab = 1 },
            )
        }
        if (tab == 0) {
            EinkLyricsPager(playback = playback, modifier = Modifier.weight(1f))
        } else {
            EinkQueuePager(playback = playback, context = context, modifier = Modifier.weight(1f))
        }
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        EinkProgressBar(
            durationMs = durationMs,
            modifier = Modifier.padding(horizontal = 28.dp, vertical = 6.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            EinkIconButton(
                icon = Icons.Default.Shuffle,
                description = "随机播放",
                onClick = { PlaybackCoordinator.toggleShuffle(context) },
                primary = playback.shuffleEnabled,
            )
            Spacer(Modifier.width(12.dp))
            EinkIconButton(
                icon = Icons.Default.SkipPrevious,
                description = "上一首",
                onClick = { PlaybackCoordinator.previous(context) },
            )
            Spacer(Modifier.width(12.dp))
            EinkIconButton(
                icon = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                description = if (playback.isPlaying) "暂停" else "播放",
                onClick = { PlaybackCoordinator.toggle(context) },
                primary = true,
                size = 64.dp,
            )
            Spacer(Modifier.width(12.dp))
            EinkIconButton(
                icon = Icons.Default.SkipNext,
                description = "下一首",
                onClick = { PlaybackCoordinator.next(context) },
            )
            Spacer(Modifier.width(12.dp))
            EinkIconButton(
                icon = if (playback.repeatMode == "one") Icons.Default.RepeatOne else Icons.Default.Repeat,
                description = "循环模式：${einkRepeatLabel(playback.repeatMode)}",
                onClick = { PlaybackCoordinator.cycleRepeatMode(context) },
                primary = playback.repeatMode != "off",
            )
        }
    }
}

@Composable
private fun EinkProgressBar(
    durationMs: Long,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val positionMs by rememberPositionMs()
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val safeDuration = durationMs.coerceAtLeast(1L)
    val fraction = (dragFraction ?: (positionMs.toFloat() / safeDuration)).coerceIn(0f, 1f)
    val shownPosition = if (dragFraction != null) {
        (fraction * safeDuration).toLong()
    } else {
        positionMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = hyperFormatDuration(shownPosition),
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = colors.onSurface,
            modifier = Modifier.width(64.dp),
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(40.dp)
                .pointerInput(safeDuration) {
                    detectTapGestures { offset ->
                        if (durationMs <= 0L) return@detectTapGestures
                        val inset = THUMB_INSET.toPx()
                        val usable = (size.width - inset * 2f).coerceAtLeast(1f)
                        val f = ((offset.x - inset) / usable).coerceIn(0f, 1f)
                        PlaybackCoordinator.seekTo(context, (f * safeDuration).toLong())
                    }
                }
                .pointerInput(safeDuration) {
                    fun fractionAt(x: Float): Float {
                        val inset = THUMB_INSET.toPx()
                        val usable = (size.width - inset * 2f).coerceAtLeast(1f)
                        return ((x - inset) / usable).coerceIn(0f, 1f)
                    }
                    detectDragGestures(
                        onDragStart = { offset -> dragFraction = fractionAt(offset.x) },
                        onDrag = { change, _ -> dragFraction = fractionAt(change.position.x) },
                        onDragEnd = {
                            dragFraction?.let { f ->
                                PlaybackCoordinator.seekTo(context, (f * safeDuration).toLong())
                            }
                            dragFraction = null
                        },
                        onDragCancel = { dragFraction = null },
                    )
                },
        ) {
            val centerY = size.height / 2f
            val inset = THUMB_INSET.toPx()
            val startX = inset
            val endX = size.width - inset
            val usable = (endX - startX).coerceAtLeast(1f)
            val trackStroke = 4.dp.toPx()
            val thumbRadius = 9.dp.toPx()
            val thumbX = startX + usable * fraction
            // 简洁原生风格：细轨道 + 实心进度 + 圆形滑块
            drawLine(
                color = colors.onSurfaceVariant,
                start = Offset(startX, centerY),
                end = Offset(endX, centerY),
                strokeWidth = trackStroke,
                cap = StrokeCap.Round,
            )
            if (fraction > 0f) {
                drawLine(
                    color = colors.onSurface,
                    start = Offset(startX, centerY),
                    end = Offset(thumbX, centerY),
                    strokeWidth = trackStroke,
                    cap = StrokeCap.Round,
                )
            }
            drawCircle(
                color = colors.background,
                radius = thumbRadius,
                center = Offset(thumbX, centerY),
            )
            drawCircle(
                color = colors.onSurface,
                radius = thumbRadius,
                center = Offset(thumbX, centerY),
                style = Stroke(width = 2.dp.toPx()),
            )
        }
        Text(
            text = hyperFormatDuration(durationMs.coerceAtLeast(0L)),
            fontSize = 15.sp,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.width(64.dp),
        )
    }
}

@Composable
private fun EinkLyricsPager(
    playback: PlaybackUiState,
    modifier: Modifier = Modifier,
) {
    val lines = playback.lyric?.lines.orEmpty()
    val currentLineIndex = playback.currentLineIndex
    var manualPage by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(currentLineIndex) { manualPage = null }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val available = (maxHeight - 68.dp).coerceAtLeast(120.dp)
        val perPage = (available.value / 104f).toInt().coerceIn(2, 6)
        val totalPages = if (lines.isEmpty()) 1 else (lines.size + perPage - 1) / perPage
        val currentPage = if (currentLineIndex >= 0) {
            (currentLineIndex / perPage).coerceIn(0, totalPages - 1)
        } else {
            0
        }
        val safePage = (manualPage ?: currentPage).coerceIn(0, totalPages - 1)
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .padding(horizontal = 28.dp),
            ) {
                if (lines.isEmpty()) {
                    EinkCenterHint(if (playback.isLoading) "歌词加载中…" else "暂无歌词")
                } else {
                    val from = safePage * perPage
                    val items = lines.subList(from, (from + perPage).coerceAtMost(lines.size))
                    val rowHeight = available / perPage
                    Column(modifier = Modifier.fillMaxSize()) {
                        items.forEachIndexed { offset, line ->
                            val globalIndex = from + offset
                            EinkLyricLineRow(
                                line = line,
                                isCurrent = globalIndex == currentLineIndex,
                                height = rowHeight,
                            )
                        }
                    }
                }
            }
            EinkPager(
                page = safePage,
                totalPages = totalPages,
                onPageChange = { manualPage = it.coerceIn(0, totalPages - 1) },
            ) {
                if (manualPage != null && safePage != currentPage) {
                    EinkTextButton(
                        text = "回到当前行",
                        primary = true,
                        onClick = { manualPage = null },
                    )
                    Spacer(Modifier.width(10.dp))
                }
            }
        }
    }
}

@Composable
private fun EinkLyricLineRow(
    line: LyricLine,
    isCurrent: Boolean,
    height: Dp,
) {
    val colors = MaterialTheme.colorScheme
    // 墨水屏歌词不使用胶囊/底色块标记：以字体加粗、放大与行首三角标识当前进度
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = if (isCurrent) "▶ ${line.text.ifBlank { "♪" }}" else line.text.ifBlank { "♪" },
            fontSize = if (isCurrent) 23.sp else 20.sp,
            lineHeight = if (isCurrent) 30.sp else 26.sp,
            fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Normal,
            color = colors.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val translation = line.translation
        if (!translation.isNullOrBlank()) {
            Text(
                text = translation,
                fontSize = if (isCurrent) 15.sp else 14.sp,
                lineHeight = 19.sp,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                color = if (isCurrent) colors.onSurface else colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EinkQueuePager(
    playback: PlaybackUiState,
    context: Context,
    modifier: Modifier = Modifier,
) {
    val queue = playback.queue
    EinkSongListPager(
        songs = queue,
        currentSongId = playback.currentSong?.id,
        loading = false,
        loadingText = "",
        emptyText = "播放队列为空",
        errorText = null,
        onPlay = { index ->
            if (index == playback.index) {
                PlaybackCoordinator.toggle(context)
            } else {
                PlaybackCoordinator.play(context, queue, index)
            }
        },
        modifier = modifier,
    )
}

private data class EinkSettingEntry(
    val title: String,
    val summary: String = "",
    val progress: Float? = null,
    val control: @Composable () -> Unit,
)

@Composable
private fun EinkSettingsPage(
    state: AppUiState,
    viewModel: AppViewModel,
    playback: PlaybackUiState,
    onOpenCacheList: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val cacheManager = AppContainer.cacheManager
    val cacheState by cacheManager.state.collectAsStateWithLifecycle()
    var page by remember { mutableIntStateOf(0) }
    var confirmLogout by remember { mutableStateOf(false) }
    var showClearCacheDialog by remember { mutableStateOf(false) }
    var showCustomCacheDialog by remember { mutableStateOf(false) }
    var customCacheInput by remember { mutableStateOf("") }
    val colors = MaterialTheme.colorScheme
    val cacheRatio = if (cacheState.maxBytes > 0L) {
        (cacheState.totalBytes.toFloat() / cacheState.maxBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val currentMaxMb = (cacheState.maxBytes / (1024L * 1024L)).toInt()

    LaunchedEffect(Unit) {
        cacheManager.refresh()
        viewModel.refreshLyricCacheStats()
    }

    if (showClearCacheDialog) {
        AlertDialog(
            onDismissRequest = { showClearCacheDialog = false },
            modifier = Modifier.navigationBarsPadding().imePadding(),
            containerColor = colors.surface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurfaceVariant,
            title = { Text("清空音频缓存？", fontWeight = FontWeight.Bold) },
            text = { Text("将删除本机全部已缓存的歌曲音频，不影响歌单与本地音乐。") },
            confirmButton = {
                EinkTextButton(
                    text = "清空",
                    primary = true,
                    onClick = {
                        cacheManager.clearAll()
                        showClearCacheDialog = false
                    },
                )
            },
            dismissButton = {
                EinkTextButton(
                    text = "取消",
                    onClick = { showClearCacheDialog = false },
                )
            },
        )
    }

    if (showCustomCacheDialog) {
        AlertDialog(
            onDismissRequest = { showCustomCacheDialog = false },
            modifier = Modifier.navigationBarsPadding().imePadding(),
            containerColor = colors.surface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurfaceVariant,
            title = { Text("自定义缓存上限", fontWeight = FontWeight.Bold) },
            text = {
                Column {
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
                EinkTextButton(
                    text = "确定",
                    primary = true,
                    enabled = customCacheInput.toIntOrNull() != null,
                    onClick = {
                        customCacheInput.toIntOrNull()?.let { cacheManager.setMaxSizeMb(it) }
                        showCustomCacheDialog = false
                    },
                )
            },
            dismissButton = {
                EinkTextButton(
                    text = "取消",
                    onClick = { showCustomCacheDialog = false },
                )
            },
        )
    }

    val entries = listOf(
        EinkSettingEntry(
            title = "外观模式",
            control = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("system" to "系统", "light" to "浅色", "dark" to "深色").forEach { (mode, label) ->
                        EinkSegmentedOption(
                            text = label,
                            selected = state.darkModeMode == mode,
                            onClick = { viewModel.setDarkModeMode(mode) },
                        )
                    }
                }
            },
        ),
        EinkSettingEntry(
            title = "墨水屏模式",
            control = {
                EinkTextButton(
                    text = if (state.einkModeEnabled) "关闭墨水屏模式" else "开启墨水屏模式",
                    primary = state.einkModeEnabled,
                    onClick = { viewModel.setEinkModeEnabled(!state.einkModeEnabled) },
                )
            },
        ),
        EinkSettingEntry(
            title = "歌词字号",
            control = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.85f to "小", 1.0f to "标准", 1.2f to "大", 1.4f to "特大").forEach { (scale, label) ->
                        EinkSegmentedOption(
                            text = label,
                            selected = abs(state.lyricFontScale - scale) < 0.05f,
                            onClick = { viewModel.setLyricFontScale(scale) },
                        )
                    }
                }
            },
        ),
        EinkSettingEntry(
            title = "随机播放",
            control = {
                EinkTextButton(
                    text = if (playback.shuffleEnabled) "已开启" else "已关闭",
                    primary = playback.shuffleEnabled,
                    onClick = { PlaybackCoordinator.toggleShuffle(context) },
                )
            },
        ),
        EinkSettingEntry(
            title = "循环模式",
            control = {
                EinkTextButton(
                    text = einkRepeatLabel(playback.repeatMode),
                    onClick = { PlaybackCoordinator.cycleRepeatMode(context) },
                )
            },
        ),
        EinkSettingEntry(
            title = "静态屏保",
            control = {
                EinkTextButton(
                    text = "进入屏保",
                    onClick = { viewModel.setScreensaverVisible(true) },
                )
            },
        ),
        EinkSettingEntry(
            title = "自动缓存歌曲",
            control = {
                EinkTextButton(
                    text = if (cacheState.autoCacheEnabled) "已开启" else "已关闭",
                    primary = cacheState.autoCacheEnabled,
                    onClick = { cacheManager.setAutoCacheEnabled(!cacheState.autoCacheEnabled) },
                )
            },
        ),
        EinkSettingEntry(
            title = "缓存空间上限",
            control = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("200 MB" to 200, "500 MB" to 500, "1 GB" to 1024).forEach { (label, mb) ->
                        EinkSegmentedOption(
                            text = label,
                            selected = currentMaxMb == mb,
                            onClick = { cacheManager.setMaxSizeMb(mb) },
                        )
                    }
                }
            },
        ),
        EinkSettingEntry(
            title = "自定义缓存上限",
            summary = "当前 ${currentMaxMb} MB",
            control = {
                EinkTextButton(
                    text = "自定义",
                    onClick = {
                        customCacheInput = currentMaxMb.toString()
                        showCustomCacheDialog = true
                    },
                )
            },
        ),
        EinkSettingEntry(
            title = "缓存存储位置",
            summary = if (cacheState.storages.size <= 1) {
                "仅内部存储"
            } else {
                cacheState.storages.firstOrNull { it.id == cacheState.storageId }?.label
                    ?: "内部存储"
            },
            control = {
                if (cacheState.storages.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        cacheState.storages.forEach { option ->
                            EinkSegmentedOption(
                                text = option.label,
                                selected = cacheState.storageId == option.id,
                                onClick = { cacheManager.setStorageLocation(option.id) },
                            )
                        }
                    }
                } else {
                    Text(
                        text = "仅内部存储",
                        fontSize = 13.sp,
                        color = colors.onSurfaceVariant,
                    )
                }
            },
        ),
        EinkSettingEntry(
            title = "缓存占用",
            summary = "已缓存 ${cacheState.items.size} 首 · ${hyperFormatSize(cacheState.totalBytes)} / ${hyperFormatSize(cacheState.maxBytes)}（${(cacheRatio * 100).toInt()}%）",
            progress = cacheRatio,
            control = {
                EinkTextButton(
                    text = "清空",
                    primary = cacheState.totalBytes > 0L,
                    enabled = cacheState.totalBytes > 0L,
                    onClick = { showClearCacheDialog = true },
                )
            },
        ),
        EinkSettingEntry(
            title = "已缓存歌曲",
            summary = "共 ${cacheState.items.size} 首",
            control = {
                EinkTextButton(
                    text = "查看",
                    onClick = onOpenCacheList,
                )
            },
        ),
        EinkSettingEntry(
            title = "歌词缓存",
            summary = "已缓存 ${state.lyricCacheCount} 条 · ${hyperFormatSize(state.lyricCacheBytes)}",
            control = {
                EinkTextButton(
                    text = "清空",
                    onClick = { viewModel.clearLyricCache() },
                )
            },
        ),
        EinkSettingEntry(
            title = "刷新歌单",
            control = {
                EinkTextButton(
                    text = if (state.loadingLibrary) "刷新中…" else "刷新",
                    enabled = !state.loadingLibrary,
                    onClick = { viewModel.loadLibrary() },
                )
            },
        ),
        EinkSettingEntry(
            title = "退出登录",
            control = {
                EinkTextButton(
                    text = if (confirmLogout) "再点一次确认退出" else "退出登录",
                    primary = confirmLogout,
                    onClick = {
                        if (confirmLogout) {
                            viewModel.logout()
                        } else {
                            confirmLogout = true
                        }
                    },
                )
            },
        ),
    )

    Column(modifier = Modifier.fillMaxSize()) {
        EinkPageHeader(
            title = "设置",
            subtitle = "",
        ) {}
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val available = (maxHeight - 68.dp).coerceAtLeast(140.dp)
            val perPage = (available.value / 140f).toInt().coerceIn(1, 4)
            val totalPages = (entries.size + perPage - 1) / perPage
            val safePage = page.coerceIn(0, totalPages - 1)
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds()
                        .padding(horizontal = 28.dp),
                ) {
                    val from = safePage * perPage
                    val items = entries.subList(from, (from + perPage).coerceAtMost(entries.size))
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items.forEach { entry ->
                            EinkSettingRow(entry = entry)
                        }
                    }
                }
                EinkPager(
                    page = safePage,
                    totalPages = totalPages,
                    onPageChange = { page = it.coerceIn(0, totalPages - 1) },
                )
            }
        }
    }
}

@Composable
private fun EinkSettingRow(entry: EinkSettingEntry) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(colors.surface)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(8.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = entry.title,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.summary.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = entry.summary,
                    fontSize = 12.5.sp,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (entry.progress != null) {
                Spacer(Modifier.height(6.dp))
                EinkUsageBar(fraction = entry.progress)
            }
        }
        entry.control()
    }
}

@Composable
private fun EinkUsageBar(fraction: Float) {
    val colors = MaterialTheme.colorScheme
    val safe = fraction.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(12.dp)
            .background(colors.background)
            .border(1.dp, colors.onSurface, RectangleShape),
    ) {
        if (safe > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(safe)
                    .fillMaxHeight()
                    .background(colors.onSurface),
            )
        }
    }
}

@Composable
private fun EinkCacheListPage(
    viewModel: AppViewModel,
    currentSongId: String?,
    onBack: () -> Unit,
) {
    val cacheManager = AppContainer.cacheManager
    val cacheState by cacheManager.state.collectAsStateWithLifecycle()
    val items = remember(cacheState.items) {
        cacheState.items.sortedByDescending { it.lastUsedAtMs }
    }
    val queue = remember(items) { items.map { it.song } }
    Column(modifier = Modifier.fillMaxSize()) {
        EinkPageHeader(
            title = "已缓存歌曲",
            subtitle = "${items.size} 首 · ${hyperFormatSize(cacheState.totalBytes)} / ${hyperFormatSize(cacheState.maxBytes)}",
        ) {
            EinkTextButton(text = "返回", onClick = onBack)
        }
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val available = (maxHeight - 68.dp).coerceAtLeast(72.dp)
            val perPage = (available.value / 72f).toInt().coerceIn(2, 10)
            val totalPages = if (items.isEmpty()) 1 else (items.size + perPage - 1) / perPage
            var page by remember(items) { mutableIntStateOf(0) }
            val safePage = page.coerceIn(0, totalPages - 1)
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds()
                        .padding(horizontal = 28.dp),
                ) {
                    if (items.isEmpty()) {
                        EinkCenterHint("暂无缓存")
                    } else {
                        val from = safePage * perPage
                        val slice = items.subList(from, (from + perPage).coerceAtMost(items.size))
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            slice.forEachIndexed { offset, item ->
                                val index = from + offset
                                EinkCachedSongRow(
                                    index = index,
                                    item = item,
                                    isCurrent = currentSongId != null && item.song.id == currentSongId,
                                    onPlay = { viewModel.play(queue, index) },
                                    onDelete = { cacheManager.delete(item.cacheKey) },
                                )
                            }
                        }
                    }
                }
                EinkPager(
                    page = safePage,
                    totalPages = totalPages,
                    onPageChange = { page = it.coerceIn(0, totalPages - 1) },
                )
            }
        }
    }
}

@Composable
private fun EinkCachedSongRow(
    index: Int,
    item: CachedAudioItem,
    isCurrent: Boolean,
    onPlay: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val bg = if (isCurrent) colors.onSurface else colors.surface
    val fg = if (isCurrent) colors.surface else colors.onSurface
    val sub = if (isCurrent) colors.surface else colors.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, if (isCurrent) colors.onSurface else colors.outlineVariant, RoundedCornerShape(8.dp))
            .clickable(onClick = onPlay)
            .padding(start = 16.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = (index + 1).toString().padStart(2, '0'),
            fontSize = 15.sp,
            color = sub,
            modifier = Modifier.width(44.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.song.name,
                fontSize = 17.sp,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${item.song.artist.ifBlank { "未知歌手" }} · ${item.quality} · ${hyperFormatSize(item.sizeBytes)}",
                fontSize = 12.5.sp,
                color = sub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        EinkTextButton(
            text = "删除",
            onClick = onDelete,
        )
    }
}

private fun einkRepeatLabel(mode: String): String = when (mode) {
    "one" -> "单曲循环"
    "all" -> "列表循环"
    else -> "顺序播放"
}

@Composable
private fun EinkBottomBar(
    playback: PlaybackUiState,
    context: Context,
    onOpenPlayer: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val song = playback.currentSong
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(84.dp)
            .background(colors.surface)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (song == null) {
            Text(
                text = "未在播放",
                fontSize = 16.sp,
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenPlayer)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Text(
                    text = song.name,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = song.artist.ifBlank { "未知歌手" },
                    fontSize = 13.sp,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            EinkIconButton(
                icon = Icons.Default.SkipPrevious,
                description = "上一首",
                onClick = { PlaybackCoordinator.previous(context) },
            )
            Spacer(Modifier.width(10.dp))
            EinkIconButton(
                icon = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                description = if (playback.isPlaying) "暂停" else "播放",
                onClick = { PlaybackCoordinator.toggle(context) },
                primary = true,
            )
            Spacer(Modifier.width(10.dp))
            EinkIconButton(
                icon = Icons.Default.SkipNext,
                description = "下一首",
                onClick = { PlaybackCoordinator.next(context) },
            )
            Spacer(Modifier.width(10.dp))
            EinkIconButton(
                icon = Icons.Default.QueueMusic,
                description = "歌词与队列",
                onClick = onOpenPlayer,
            )
        }
    }
}

@Composable
private fun EinkPageHeader(
    title: String,
    subtitle: String,
    actions: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 28.dp, end = 28.dp, top = 20.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 13.5.sp,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions()
    }
}

@Composable
private fun EinkPager(
    page: Int,
    totalPages: Int,
    onPageChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    extra: @Composable RowScope.() -> Unit = {},
) {
    val maxPage = (totalPages - 1).coerceAtLeast(0)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .padding(horizontal = 28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EinkTextButton(
            text = "‹ 上一页",
            enabled = page > 0,
            onClick = { onPageChange(page - 1) },
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = "第 ${page + 1} / ${totalPages.coerceAtLeast(1)} 页",
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        extra()
        Spacer(Modifier.width(12.dp))
        EinkTextButton(
            text = "下一页 ›",
            enabled = page < maxPage,
            onClick = { onPageChange(page + 1) },
        )
    }
}

@Composable
private fun EinkTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val bg = when {
        !enabled -> colors.surfaceVariant
        primary -> colors.onSurface
        else -> colors.surface
    }
    val fg = when {
        !enabled -> colors.onSurfaceVariant
        primary -> colors.surface
        else -> colors.onSurface
    }
    val borderColor = if (enabled) colors.onSurface else colors.outlineVariant
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(bg)
            .border(if (primary) 2.dp else 1.dp, borderColor, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 15.sp,
            fontWeight = if (primary) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun EinkSegmentedOption(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val bg = if (selected) colors.onSurface else colors.surface
    val fg = if (selected) colors.surface else colors.onSurface
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, if (selected) colors.onSurface else colors.outlineVariant, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun EinkIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    primary: Boolean = false,
    size: Dp = 48.dp,
) {
    val colors = MaterialTheme.colorScheme
    val bg = if (primary) colors.onSurface else colors.surface
    val fg = if (primary) colors.surface else colors.onSurface
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(bg)
            .border(2.dp, colors.onSurface, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = fg,
            modifier = Modifier.size(size * 0.5f),
        )
    }
}

@Composable
private fun EinkCenterHint(text: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 17.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
