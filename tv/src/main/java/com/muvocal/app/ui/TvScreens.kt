package com.muvocal.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed as lazyListItemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as lazyGridItemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muvocal.app.AppContainer
import com.muvocal.app.data.Playlist
import com.muvocal.app.data.Song
import com.muvocal.app.playback.PlaybackCoordinator
import com.muvocal.app.playback.PlaybackUiState
import kotlinx.coroutines.launch

/**
 * 小米电视 / 大屏遥控主界面：左侧固定导航栏 + 右侧宽屏内容区 + 底部悬浮播放条。
 */
@Composable
fun TvMainScreen(
    state: AppUiState,
    viewModel: AppViewModel,
    onOpenRemote: (() -> Unit)? = null,
) {
    val currentNav = resolveHyperNav(state)
    val currentSongId by rememberCurrentSongId()
    val navSelectedFocusRequester = remember { FocusRequester() }

    // 每个页面各自持有焦点请求器，供左侧导航栏右键显式进入当前页面
    val gridFocusRequester = remember { FocusRequester() }
    val searchFocusRequester = remember { FocusRequester() }
    val detailFocusRequester = remember { FocusRequester() }
    val historyFocusRequester = remember { FocusRequester() }
    val localFocusRequester = remember { FocusRequester() }
    val settingsFocusRequester = remember { FocusRequester() }
    val pageIdentity = TvPageIdentity(
        tab = state.tab,
        libraryTab = state.libraryTab,
        playlistId = state.selectedPlaylist?.id,
        playlistListId = state.selectedPlaylist?.listId,
    )
    val pageFocusRequester = when {
        state.tab == MainTab.SETTINGS -> settingsFocusRequester
        state.tab == MainTab.SEARCH -> searchFocusRequester
        state.libraryTab == LibraryTab.PLAYLISTS && state.selectedPlaylist != null -> detailFocusRequester
        state.libraryTab == LibraryTab.PLAYLISTS -> gridFocusRequester
        state.libraryTab == LibraryTab.HISTORY -> historyFocusRequester
        else -> localFocusRequester
    }

    DisposableEffect(pageFocusRequester) {
        tvMainPageFocusRequester = pageFocusRequester
        onDispose { if (tvMainPageFocusRequester === pageFocusRequester) tvMainPageFocusRequester = null }
    }

    var navHasFocus by remember { mutableStateOf(false) }
    var lastPageIdentity by remember { mutableStateOf<TvPageIdentity?>(null) }
    val scope = rememberCoroutineScope()

    fun requestPageFocus() {
        scope.launch {
            repeat(4) {
                if (runCatching { pageFocusRequester.requestFocus() }.isSuccess) return@launch
                kotlinx.coroutines.delay(16)
            }
        }
    }

    // 右侧页面切换（如进入/退出歌单详情、切换导航）后，若焦点原本在右侧则自动落回新页面
    LaunchedEffect(pageIdentity) {
        val previous = lastPageIdentity
        lastPageIdentity = pageIdentity
        if (previous != null && previous != pageIdentity && !navHasFocus) {
            repeat(4) {
                if (runCatching { pageFocusRequester.requestFocus() }.isSuccess) return@LaunchedEffect
                kotlinx.coroutines.delay(16)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .onFocusEvent { focusState -> navHasFocus = focusState.hasFocus }
                    .onPreviewKeyEvent { event ->
                        if (event.key == Key.DirectionRight && event.type == KeyEventType.KeyDown) {
                            requestPageFocus()
                            true
                        } else {
                            false
                        }
                    },
            ) {
                TvSideNavigation(
                    selected = currentNav,
                    onSelect = { destination ->
                        selectHyperNav(viewModel, destination)
                    },
                    selectedFocusRequester = navSelectedFocusRequester,
                    onOpenRemote = onOpenRemote,
                )
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )

            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                if (state.sessionExpired) {
                    SessionExpiredBanner(
                        onReauth = viewModel::startReauth,
                        tvFocus = true,
                        modifier = Modifier.padding(
                            start = 28.dp,
                            end = 28.dp,
                            top = 20.dp,
                        ),
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    // 电视端直接切换页面，避免整页淡入淡出造成切换延迟与重复组合
                    key(pageIdentity) {
                        when {
                            state.tab == MainTab.SETTINGS -> SettingsScreen(
                                viewModel = viewModel,
                                initialFocusRequester = settingsFocusRequester,
                            )
                            state.tab == MainTab.SEARCH -> TvSearchScreen(
                                state = state,
                                viewModel = viewModel,
                                currentSongId = currentSongId,
                                initialFocusRequester = searchFocusRequester,
                                onExitToNav = {
                                    runCatching { navSelectedFocusRequester.requestFocus() }
                                },
                            )
                            state.libraryTab == LibraryTab.PLAYLISTS && state.selectedPlaylist != null -> {
                                TvPlaylistDetailScreen(
                                    state = state,
                                    playlist = state.selectedPlaylist,
                                    viewModel = viewModel,
                                    currentSongId = currentSongId,
                                    initialFocusRequester = detailFocusRequester,
                                )
                            }
                            state.libraryTab == LibraryTab.PLAYLISTS -> TvPlaylistGridScreen(
                                state = state,
                                viewModel = viewModel,
                                initialFocusRequester = gridFocusRequester,
                            )
                            state.libraryTab == LibraryTab.HISTORY -> TvSongCollectionScreen(
                                title = "最近播放",
                                subtitle = "${state.history.size} 首歌曲",
                                songs = state.history,
                                state = state,
                                viewModel = viewModel,
                                currentSongId = currentSongId,
                                loading = state.loadingLibrary,
                                emptyText = "暂无最近播放记录",
                                initialFocusRequester = historyFocusRequester,
                            )
                            else -> TvLocalLibraryScreen(
                                state = state,
                                viewModel = viewModel,
                                currentSongId = currentSongId,
                                initialFocusRequester = localFocusRequester,
                            )
                        }
                    }
                }
            }
        }

        TvBottomPlayerBar(
            onOpenFull = { viewModel.setFullPlayer(true) },
        )
    }
}

private data class TvPageIdentity(
    val tab: MainTab,
    val libraryTab: LibraryTab,
    val playlistId: String?,
    val playlistListId: String?,
)

@Composable
private fun TvSideNavigation(
    selected: HyperNavDestination,
    onSelect: (HyperNavDestination) -> Unit,
    selectedFocusRequester: FocusRequester? = null,
    onOpenRemote: (() -> Unit)? = null,
) {
    val itemFocusRequesters = remember {
        HyperNavDestination.entries.map { FocusRequester() }
    }
    val selectedIndex = HyperNavDestination.entries.indexOf(selected)
    val initialFocusRequester = selectedFocusRequester ?: itemFocusRequesters[selectedIndex]
    val remoteFocusRequester = remember { FocusRequester() }
    DisposableEffect(Unit) {
        if (onOpenRemote != null) tvRemoteEntryFocusRequester = remoteFocusRequester
        onDispose {
            if (tvRemoteEntryFocusRequester === remoteFocusRequester) tvRemoteEntryFocusRequester = null
        }
    }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(30)
        runCatching { initialFocusRequester.requestFocus() }
    }

    Surface(
        modifier = Modifier
            .width(224.dp)
            .fillMaxHeight(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 24.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(XiaomiOrange),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        "MuVocal",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "TV · 大屏版",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(26.dp))

            HyperNavDestination.entries.forEachIndexed { index, destination ->
                val isSelected = destination == selected
                val itemShape = RoundedCornerShape(16.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .focusRequester(
                            if (isSelected && selectedFocusRequester != null) {
                                selectedFocusRequester
                            } else {
                                itemFocusRequesters[index]
                            },
                        )
                        .background(
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            } else {
                                Color.Transparent
                            },
                            shape = itemShape,
                        )
                        .tvFocusable(
                            shape = itemShape,
                            onClick = { onSelect(destination) },
                        )
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = hyperNavIcon(destination),
                        contentDescription = destination.label,
                        tint = if (isSelected) HyperBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = destination.label,
                        fontSize = 18.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) HyperBlue else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            if (onOpenRemote != null) {
                Spacer(Modifier.weight(1f))
                val remoteShape = RoundedCornerShape(16.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(remoteFocusRequester)
                        .background(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            remoteShape,
                        )
                        .tvFocusable(
                            shape = remoteShape,
                            onClick = onOpenRemote,
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.PhoneAndroid,
                        contentDescription = "手机遥控",
                        tint = HyperBlue,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(
                            text = "手机遥控",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "扫码 / 局域网遥控",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TvBottomPlayerBar(
    onOpenFull: () -> Unit,
) {
    val playback by rememberStablePlayback()
    val context = LocalContext.current
    val song = playback.currentSong

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        if (song == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "选择一首歌曲开始播放",
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .tvFocusable(
                            shape = RoundedCornerShape(16.dp),
                            onClick = onOpenFull,
                        )
                        .padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HyperCover(
                        url = song.coverUrl,
                        modifier = Modifier.size(54.dp),
                        cornerRadius = 12.dp,
                    )
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(
                            text = playback.currentLine?.takeIf { it.isNotBlank() } ?: song.name,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${song.name} · ${song.artist}",
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(Modifier.width(20.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TvIconButton(
                        icon = Icons.Default.SkipPrevious,
                        description = "上一首",
                        onClick = { PlaybackCoordinator.previous(context) },
                        size = 44.dp,
                        iconSize = 26.dp,
                    )
                    TvIconButton(
                        icon = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        description = if (playback.isPlaying) "暂停" else "播放",
                        onClick = { PlaybackCoordinator.toggle(context) },
                        size = 50.dp,
                        iconSize = 30.dp,
                        highlighted = true,
                    )
                    TvIconButton(
                        icon = Icons.Default.SkipNext,
                        description = "下一首",
                        onClick = { PlaybackCoordinator.next(context) },
                        size = 44.dp,
                        iconSize = 26.dp,
                    )
                }

                Spacer(Modifier.width(20.dp))

                if (!playback.quality.isNullOrBlank()) {
                    HyperBadge(
                        text = playback.quality ?: "",
                        color = HyperBlue,
                        backgroundColor = MaterialTheme.colorScheme.primaryContainer,
                    )
                    Spacer(Modifier.width(10.dp))
                }

                TvIconButton(
                    icon = Icons.Default.Fullscreen,
                    description = "全屏歌词",
                    onClick = onOpenFull,
                    size = 44.dp,
                    iconSize = 24.dp,
                )
            }
        }
    }
}

@Composable
private fun TvPlaylistGridScreen(
    state: AppUiState,
    viewModel: AppViewModel,
    initialFocusRequester: FocusRequester? = null,
) {
    var showCreateDialog by remember { mutableStateOf(false) }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            busy = state.playlistMutationBusy,
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                viewModel.createPlaylist(name)
                showCreateDialog = false
            },
            tvFocus = true,
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = if (maxWidth >= 1150.dp) 4 else 3
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 20.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item(
                key = "tv_playlist_header",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "歌单",
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "${state.playlists.size} 个歌单",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HyperPillButton(
                        text = "新建歌单",
                        onClick = { showCreateDialog = true },
                        icon = Icons.Default.Add,
                        primary = true,
                        enabled = !state.playlistMutationBusy,
                        tvFocus = true,
                        focusRequester = if (state.playlists.isEmpty()) initialFocusRequester else null,
                    )
                    Spacer(Modifier.width(12.dp))
                    HyperPillButton(
                        text = "刷新",
                        onClick = { viewModel.loadLibrary() },
                        icon = Icons.Default.Refresh,
                        enabled = !state.loadingLibrary,
                        tvFocus = true,
                    )
                }
            }

            state.libraryError?.let { error ->
                item(
                    key = "tv_playlist_error",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Text(
                            text = error,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }

            when {
                state.loadingLibrary && state.playlists.isEmpty() -> {
                    item(
                        key = "tv_playlist_loading",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        TvCenterBox { CircularProgressIndicator(color = HyperBlue) }
                    }
                }
                state.playlists.isEmpty() -> {
                    item(
                        key = "tv_playlist_empty",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        TvCenterBox {
                            Text(
                                "还没有歌单",
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                else -> {
                    lazyGridItemsIndexed(
                        items = state.playlists,
                        key = { _, playlist -> playlist.id + "_" + playlist.listId },
                    ) { index, playlist ->
                        TvPlaylistCard(
                            playlist = playlist,
                            onClick = { viewModel.selectPlaylist(playlist) },
                            focusRequester = if (index == 0) initialFocusRequester else null,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TvPlaylistCard(
    playlist: Playlist,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
) {
    HyperCard(
        onClick = onClick,
        cornerRadius = 26.dp,
        contentPadding = PaddingValues(14.dp),
        focusRequester = focusRequester,
    ) {
        Box {
            HyperCover(
                url = playlist.coverUrl,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
                cornerRadius = 18.dp,
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(HyperBlue),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = playlist.name,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (playlist.songCount > 0) "${playlist.songCount} 首" else "歌单",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TvPlaylistDetailScreen(
    state: AppUiState,
    playlist: Playlist,
    viewModel: AppViewModel,
    currentSongId: String?,
    initialFocusRequester: FocusRequester? = null,
) {
    BackHandler { viewModel.closePlaylist() }
    val songActions = rememberSongActions(
        state = state,
        viewModel = viewModel,
        currentPlaylist = playlist,
        tvFocus = true,
    )
    var backButtonFocused by remember { mutableStateOf(false) }

    // 歌曲加载完成后，若焦点仍停留在返回按钮，则自动落到首行歌曲
    LaunchedEffect(state.loadingTracks, state.playlistTracks.isNotEmpty()) {
        if (initialFocusRequester == null) return@LaunchedEffect
        if (state.loadingTracks || state.playlistTracks.isEmpty()) return@LaunchedEffect
        repeat(4) {
            if (!backButtonFocused) return@LaunchedEffect
            if (runCatching { initialFocusRequester.requestFocus() }.isSuccess) return@LaunchedEffect
            kotlinx.coroutines.delay(16)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TvIconButton(
                icon = Icons.Default.ArrowBack,
                description = "返回歌单列表",
                onClick = { viewModel.closePlaylist() },
                size = 48.dp,
                iconSize = 26.dp,
                modifier = Modifier
                    .onFocusChanged { focusState -> backButtonFocused = focusState.isFocused }
                    .then(
                        if (initialFocusRequester != null &&
                            (state.loadingTracks || state.playlistTracks.isEmpty())
                        ) {
                            Modifier.focusRequester(initialFocusRequester)
                        } else {
                            Modifier
                        },
                    ),
            )
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    playlist.name,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "${state.playlistTracks.size} 首歌曲",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HyperPillButton(
                text = "播放全部",
                onClick = { viewModel.play(state.playlistTracks, 0) },
                icon = Icons.Default.PlayArrow,
                primary = true,
                enabled = state.playlistTracks.isNotEmpty(),
                tvFocus = true,
            )
            Spacer(Modifier.width(12.dp))
            HyperPillButton(
                text = "收藏整单",
                onClick = { songActions.openAddSongs(state.playlistTracks) },
                icon = Icons.Default.PlaylistAdd,
                enabled = state.playlistTracks.isNotEmpty(),
                tvFocus = true,
            )
        }

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("#", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(36.dp))
            Spacer(Modifier.width(60.dp))
            Text("歌名 / 歌手", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text("时长", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(64.dp), textAlign = TextAlign.End)
            Spacer(Modifier.width(16.dp))
            Text("播放 / 队列 / 收藏 / 移除", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (state.loadingTracks) {
            TvCenterBox(modifier = Modifier.weight(1f)) {
                CircularProgressIndicator(color = HyperBlue)
            }
        } else {
            state.libraryError?.let { error ->
                Text(
                    text = error,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
            if (state.playlistTracks.isEmpty()) {
                TvCenterBox(modifier = Modifier.weight(1f)) {
                    Text(
                        "这个歌单暂无歌曲",
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    lazyListItemsIndexed(
                        items = state.playlistTracks,
                        key = { index, song -> "${song.id}-${song.hash}-$index" },
                    ) { index, song ->
                        TvPlaylistSongRow(
                            index = index,
                            song = song,
                            isCurrent = song.id == currentSongId,
                            onPlay = { viewModel.play(state.playlistTracks, index) },
                            onEnqueue = { viewModel.addToQueue(listOf(song)) },
                            onAddToPlaylist = { songActions.openAddSongs(listOf(song)) },
                            onRemove = {
                                viewModel.removeSongsFromPlaylist(playlist, listOf(song))
                            },
                            rowFocusRequester = if (index == 0) initialFocusRequester else null,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 电视歌曲行的焦点链：歌曲行获得焦点后按右键进入右侧操作按钮，
 * 按钮间用左右键切换，按左键（首个按钮）或上下键/返回键回到歌曲行。
 */
private class TvRowActionFocusState(
    actionCount: Int,
    val rowRequester: FocusRequester = FocusRequester(),
) {
    val actionRequesters = List(actionCount) { FocusRequester() }
    var rowFocused by mutableStateOf(false)
    var focusedAction by mutableIntStateOf(-1)

    fun onActionFocusChanged(index: Int, focused: Boolean) {
        if (focused) {
            focusedAction = index
        } else if (focusedAction == index) {
            focusedAction = -1
        }
    }

    fun handlePreviewKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        if (rowFocused) {
            if (event.key == Key.DirectionRight && actionRequesters.isNotEmpty()) {
                runCatching { actionRequesters.first().requestFocus() }
                return true
            }
            return false
        }
        val index = focusedAction
        if (index !in actionRequesters.indices) return false
        return when (event.key) {
            Key.DirectionLeft -> {
                if (index == 0) {
                    runCatching { rowRequester.requestFocus() }
                } else {
                    runCatching { actionRequesters[index - 1].requestFocus() }
                }
                true
            }
            Key.DirectionRight -> {
                if (index < actionRequesters.lastIndex) {
                    runCatching { actionRequesters[index + 1].requestFocus() }
                }
                true
            }
            Key.DirectionUp, Key.DirectionDown, Key.Back -> {
                runCatching { rowRequester.requestFocus() }
                true
            }
            else -> false
        }
    }

    fun rowModifier(): Modifier = Modifier
        .focusRequester(rowRequester)
        .onFocusChanged { rowFocused = it.isFocused }
        .onPreviewKeyEvent { handlePreviewKey(it) }

    fun actionModifier(index: Int): Modifier = Modifier
        .focusRequester(actionRequesters[index])
        .onPreviewKeyEvent { handlePreviewKey(it) }
        .onFocusChanged { onActionFocusChanged(index, it.isFocused) }
}

@Composable
private fun TvPlaylistSongRow(
    index: Int,
    song: Song,
    isCurrent: Boolean,
    onPlay: () -> Unit,
    onEnqueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onRemove: () -> Unit,
    rowFocusRequester: FocusRequester? = null,
) {
    val shape = RoundedCornerShape(18.dp)
    val rowFocus = remember(rowFocusRequester) {
        TvRowActionFocusState(4, rowFocusRequester ?: FocusRequester())
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isCurrent) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    Color.Transparent
                },
                shape,
            )
            .then(rowFocus.rowModifier())
            .tvFocusable(shape = shape, onClick = onPlay)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.width(36.dp), contentAlignment = Alignment.Center) {
            if (isCurrent) {
                Icon(
                    Icons.Default.MusicNote,
                    contentDescription = "正在播放",
                    tint = HyperBlue,
                    modifier = Modifier.size(22.dp),
                )
            } else {
                Text(
                    "${index + 1}",
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        HyperCover(
            url = song.coverUrl,
            modifier = Modifier.size(48.dp),
            cornerRadius = 10.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = song.name,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isCurrent) HyperBlue else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (song.hasLossless) {
                    Spacer(Modifier.width(8.dp))
                    HyperBadge("SQ", color = XiaomiOrange, backgroundColor = XiaomiOrange.copy(alpha = 0.12f))
                }
            }
            Text(
                text = if (song.album.isNotBlank()) "${song.artist} · ${song.album}" else song.artist,
                fontSize = 13.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = hyperFormatDuration(song.durationMs),
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(64.dp),
            textAlign = TextAlign.End,
        )
        Spacer(Modifier.width(16.dp))

        TvIconButton(
            icon = Icons.Default.PlayArrow,
            description = "播放",
            onClick = onPlay,
            size = 42.dp,
            iconSize = 24.dp,
            tint = HyperBlue,
            modifier = rowFocus.actionModifier(0),
        )
        Spacer(Modifier.width(6.dp))
        TvIconButton(
            icon = Icons.Default.QueueMusic,
            description = "加入播放队列",
            onClick = onEnqueue,
            size = 42.dp,
            iconSize = 24.dp,
            modifier = rowFocus.actionModifier(1),
        )
        Spacer(Modifier.width(6.dp))
        TvIconButton(
            icon = Icons.Default.PlaylistAdd,
            description = "收藏到其它歌单",
            onClick = onAddToPlaylist,
            size = 42.dp,
            iconSize = 24.dp,
            modifier = rowFocus.actionModifier(2),
        )
        Spacer(Modifier.width(6.dp))
        TvIconButton(
            icon = Icons.Default.Delete,
            description = "从此歌单删除",
            onClick = onRemove,
            size = 42.dp,
            iconSize = 22.dp,
            tint = XiaomiOrange,
            modifier = rowFocus.actionModifier(3),
        )
    }
}

@Composable
private fun TvSongCollectionScreen(
    title: String,
    subtitle: String,
    songs: List<Song>,
    state: AppUiState,
    viewModel: AppViewModel,
    currentSongId: String?,
    loading: Boolean,
    emptyText: String,
    initialFocusRequester: FocusRequester? = null,
) {
    val songActions = rememberSongActions(
        state = state,
        viewModel = viewModel,
        tvFocus = true,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    subtitle,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HyperPillButton(
                text = "播放全部",
                onClick = { viewModel.play(songs, 0) },
                icon = Icons.Default.PlayArrow,
                primary = true,
                enabled = songs.isNotEmpty(),
                tvFocus = true,
            )
            Spacer(Modifier.width(12.dp))
            // 无歌曲时把初始焦点挂在“刷新”按钮上
            HyperPillButton(
                text = "刷新",
                onClick = {
                    if (state.libraryTab == LibraryTab.LOCAL) viewModel.scanLocal() else viewModel.loadLibrary()
                },
                icon = Icons.Default.Refresh,
                tvFocus = true,
                focusRequester = if (songs.isEmpty()) initialFocusRequester else null,
            )
        }

        Spacer(Modifier.height(16.dp))

        when {
            loading -> TvCenterBox(modifier = Modifier.weight(1f)) {
                CircularProgressIndicator(color = HyperBlue)
            }
            songs.isEmpty() -> TvCenterBox(modifier = Modifier.weight(1f)) {
                Text(emptyText, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                lazyListItemsIndexed(
                    items = songs,
                    key = { index, song -> "${song.id}-${song.hash}-$index" },
                ) { index, song ->
                    TvSimpleSongRow(
                        index = index,
                        song = song,
                        isCurrent = song.id == currentSongId,
                        onPlay = { viewModel.play(songs, index) },
                        onEnqueue = { viewModel.addToQueue(listOf(song)) },
                        onMore = { songActions.openSong(song) },
                        rowFocusRequester = if (index == 0) initialFocusRequester else null,
                    )
                }
            }
        }
    }
}

@Composable
private fun TvSearchScreen(
    state: AppUiState,
    viewModel: AppViewModel,
    currentSongId: String?,
    initialFocusRequester: FocusRequester? = null,
    onExitToNav: () -> Unit = {},
) {
    val songActions = rememberSongActions(
        state = state,
        viewModel = viewModel,
        tvFocus = true,
    )
    val searchButtonFocusRequester = remember { FocusRequester() }
    val firstResultFocusRequester = remember { FocusRequester() }
    val searchListState = rememberLazyListState()
    val nearListEnd by remember {
        derivedStateOf {
            val info = searchListState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 4
        }
    }
    LaunchedEffect(state.searching) {
        if (state.searching) {
            runCatching { searchListState.scrollToItem(0) }
        }
    }
    LaunchedEffect(
        nearListEnd,
        state.searchHasMore,
        state.searching,
        state.searchLoadingMore,
    ) {
        if (nearListEnd && state.searchHasMore && !state.searching && !state.searchLoadingMore) {
            viewModel.loadMoreSearch()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 20.dp),
    ) {
        Text(
            "搜索",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::setSearchQuery,
                modifier = Modifier
                    .weight(1f)
                    .then(if (initialFocusRequester != null) Modifier.focusRequester(initialFocusRequester) else Modifier)
                    // 输入框默认会把方向键用于移动光标，这里拦截下/右键以便遥控器进入按钮与结果列表
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.DirectionDown -> {
                                val target = when {
                                    state.searchResults.isNotEmpty() -> firstResultFocusRequester
                                    !state.searching -> searchButtonFocusRequester
                                    else -> null
                                }
                                if (target != null) runCatching { target.requestFocus() }
                                true
                            }
                            Key.DirectionRight -> {
                                runCatching { searchButtonFocusRequester.requestFocus() }
                                true
                            }
                            Key.DirectionLeft -> {
                                // 输入框会吞掉左键用于移动光标，遥控器上改为回到左侧导航栏
                                onExitToNav()
                                true
                            }
                            else -> false
                        }
                    },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                placeholder = { Text("搜索歌曲、歌手", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, tint = HyperBlue)
                },
                colors = hyperTextFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { viewModel.search() }),
            )
            Spacer(Modifier.width(14.dp))
            Box(
                modifier = Modifier.onPreviewKeyEvent { event ->
                    if (event.key == Key.DirectionDown && event.type == KeyEventType.KeyDown &&
                        state.searchResults.isNotEmpty()
                    ) {
                        runCatching { firstResultFocusRequester.requestFocus() }
                        true
                    } else {
                        false
                    }
                },
            ) {
                HyperPillButton(
                    text = "搜索",
                    onClick = viewModel::search,
                    primary = true,
                    enabled = !state.searching,
                    tvFocus = true,
                    focusRequester = searchButtonFocusRequester,
                )
            }
        }

        state.searchError?.let { error ->
            Text(
                text = error,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        if (state.searchResults.isNotEmpty() && state.searchTotal > 0) {
            Text(
                text = "共 ${state.searchTotal} 首",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        Spacer(Modifier.height(12.dp))

        when {
            state.searching -> TvCenterBox(modifier = Modifier.weight(1f)) {
                CircularProgressIndicator(color = HyperBlue)
            }
            state.searchResults.isEmpty() -> TvCenterBox(modifier = Modifier.weight(1f)) {
                Text(
                    if (state.searchError != null) "无搜索结果" else "搜索歌曲、歌手",
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> LazyColumn(
                state = searchListState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                lazyListItemsIndexed(
                    items = state.searchResults,
                    key = { index, song -> "${song.id}-${song.hash}-$index" },
                ) { index, song ->
                    TvSimpleSongRow(
                        index = index,
                        song = song,
                        isCurrent = song.id == currentSongId,
                        onPlay = { viewModel.play(state.searchResults, index) },
                        onEnqueue = { viewModel.addToQueue(listOf(song)) },
                        onMore = { songActions.openSong(song) },
                        rowFocusRequester = if (index == 0) firstResultFocusRequester else null,
                    )
                }
                item(key = "tv_search_footer") {
                    SearchLoadMoreFooter(
                        loadingMore = state.searchLoadingMore,
                        hasMore = state.searchHasMore,
                        error = state.searchError,
                        tvFocus = true,
                        onLoadMore = { viewModel.loadMoreSearch(force = true) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TvLocalLibraryScreen(
    state: AppUiState,
    viewModel: AppViewModel,
    currentSongId: String?,
    initialFocusRequester: FocusRequester? = null,
) {
    val context = LocalContext.current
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
    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.playLocal(uri)
    }

    LaunchedEffect(granted) {
        if (granted && !state.localScanned) viewModel.scanLocal()
    }

    val songActions = rememberSongActions(
        state = state,
        viewModel = viewModel,
        tvFocus = true,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "本地音乐",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    if (granted) "${state.localSongs.size} 首本地音频" else "需要音频读取权限",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (granted) {
                HyperPillButton(
                    text = "重新扫描",
                    onClick = { viewModel.scanLocal() },
                    icon = Icons.Default.Refresh,
                    tvFocus = true,
                    focusRequester = if (state.localSongs.isEmpty()) initialFocusRequester else null,
                )
                Spacer(Modifier.width(10.dp))
            } else {
                HyperPillButton(
                    text = "授权并扫描",
                    onClick = { permissionLauncher.launch(permission) },
                    primary = true,
                    tvFocus = true,
                    focusRequester = if (state.localSongs.isEmpty()) initialFocusRequester else null,
                )
                Spacer(Modifier.width(10.dp))
            }
            HyperPillButton(
                text = if (lyricTreeReady) "歌词目录已关联" else "关联歌词目录",
                onClick = { lyricTreeLauncher.launch(null) },
                icon = if (lyricTreeReady) Icons.Default.CheckCircle else Icons.Default.Add,
                tvFocus = true,
            )
            Spacer(Modifier.width(10.dp))
            HyperPillButton(
                text = "打开文件",
                onClick = { filePicker.launch(arrayOf("audio/*")) },
                tvFocus = true,
            )
        }

        if (lyricTreeReady) {
            Spacer(Modifier.height(8.dp))
            HyperPillButton(
                text = "清除歌词目录关联",
                onClick = {
                    scanner.clearLyricTree()
                    lyricTreeReady = false
                },
                tvFocus = true,
            )
        }

        Spacer(Modifier.height(12.dp))

        when {
            state.loadingLocal -> TvCenterBox(modifier = Modifier.weight(1f)) {
                CircularProgressIndicator(color = HyperBlue)
            }
            !granted || state.localSongs.isEmpty() -> TvCenterBox(modifier = Modifier.weight(1f)) {
                Text(
                    if (!granted) "尚未授权音频读取权限" else "未发现本机音频",
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                lazyListItemsIndexed(
                    items = state.localSongs,
                    key = { index, song -> "${song.id}-${song.hash}-$index" },
                ) { index, song ->
                    TvSimpleSongRow(
                        index = index,
                        song = song,
                        isCurrent = song.id == currentSongId,
                        onPlay = { viewModel.play(state.localSongs, index) },
                        onEnqueue = { viewModel.addToQueue(listOf(song)) },
                        onMore = { songActions.openSong(song) },
                        rowFocusRequester = if (index == 0) initialFocusRequester else null,
                    )
                }
            }
        }
    }
}

@Composable
private fun TvSimpleSongRow(
    index: Int,
    song: Song,
    isCurrent: Boolean,
    onPlay: () -> Unit,
    onEnqueue: () -> Unit,
    onMore: () -> Unit,
    rowFocusRequester: FocusRequester? = null,
) {
    val shape = RoundedCornerShape(18.dp)
    val rowFocus = remember(rowFocusRequester) {
        TvRowActionFocusState(3, rowFocusRequester ?: FocusRequester())
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isCurrent) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    Color.Transparent
                },
                shape,
            )
            .then(rowFocus.rowModifier())
            .tvFocusable(shape = shape, onClick = onPlay)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.width(40.dp), contentAlignment = Alignment.Center) {
            if (isCurrent) {
                Icon(Icons.Default.MusicNote, contentDescription = null, tint = HyperBlue)
            } else {
                Text(
                    "${index + 1}",
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HyperCover(
            url = song.coverUrl,
            modifier = Modifier.size(48.dp),
            cornerRadius = 10.dp,
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                song.name,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isCurrent) HyperBlue else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${song.artist} · ${song.album}",
                fontSize = 13.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (song.hasLossless) {
            HyperBadge("SQ", color = XiaomiOrange, backgroundColor = XiaomiOrange.copy(alpha = 0.12f))
            Spacer(Modifier.width(10.dp))
        }
        Text(
            hyperFormatDuration(song.durationMs),
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(64.dp),
            textAlign = TextAlign.End,
        )
        Spacer(Modifier.width(14.dp))
        TvIconButton(
            icon = Icons.Default.PlayArrow,
            description = "播放",
            onClick = onPlay,
            size = 42.dp,
            iconSize = 24.dp,
            tint = HyperBlue,
            modifier = rowFocus.actionModifier(0),
        )
        Spacer(Modifier.width(8.dp))
        TvIconButton(
            icon = Icons.Default.QueueMusic,
            description = "加入播放队列",
            onClick = onEnqueue,
            size = 42.dp,
            iconSize = 24.dp,
            modifier = rowFocus.actionModifier(1),
        )
        Spacer(Modifier.width(8.dp))
        TvIconButton(
            icon = Icons.Default.PlaylistAdd,
            description = "添加到歌单",
            onClick = onMore,
            size = 42.dp,
            iconSize = 24.dp,
            modifier = rowFocus.actionModifier(2),
        )
    }
}

@Composable
private fun TvIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    size: Dp = 44.dp,
    iconSize: Dp = 24.dp,
    tint: Color? = null,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var isFocused by remember { mutableStateOf(false) }
    val eink = LocalEinkMode.current
    val container by animateColorAsState(
        targetValue = when {
            isFocused || highlighted -> MaterialTheme.colorScheme.primaryContainer
            else -> Color.Transparent
        },
        animationSpec = if (eink) snap() else tween(durationMillis = 180),
        label = "tv_icon_btn_bg",
    )
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(container)
            .onFocusChanged { isFocused = it.isFocused }
            .tvFocusable(shape = CircleShape, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint ?: if (highlighted || isFocused) HyperBlue else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun TvCenterBox(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 220.dp),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** 电视详情页左侧各行可聚焦控件，用于显式绑定同一行内左右键的顺序移动。 */
private enum class TvDetailLeftControl {
    BACK, ARTIST, SEEK, SHUFFLE, PREV, PLAY, NEXT, REPEAT, QUEUE, QUICK_SETTINGS,
}

/**
 * 电视全屏歌词页：左侧封面与播放控制，右侧大号歌词与队列切换。
 */
@Composable
fun TvFullPlayerScreen(
    onBack: () -> Unit,
    viewModel: AppViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playback by rememberStablePlayback()
    val positionState = rememberPositionMs()
    val song = playback.currentSong ?: return
    val fullHeight = state.tvFullHeightPanel
    val primaryColor = MaterialTheme.colorScheme.primary
    var queueMode by remember { mutableStateOf(false) }
    var seeking by remember { mutableStateOf(false) }
    var rightPaneFocused by remember { mutableStateOf(false) }
    var rootHasFocus by remember { mutableStateOf(false) }
    var playButtonFocused by remember { mutableStateOf(false) }
    var focusedLeftControl by remember { mutableStateOf(TvDetailLeftControl.PLAY) }
    var userKeyNavStarted by remember { mutableStateOf(false) }
    var quickSettingsOpen by remember { mutableStateOf(false) }
    val playFocusRequester = remember { FocusRequester() }
    val queueToggleFocusRequester = remember { FocusRequester() }
    val queueItemFocusRequester = remember { FocusRequester() }
    val quickSettingsFocusRequester = remember { FocusRequester() }
    val backFocusRequester = remember { FocusRequester() }
    val artistFocusRequester = remember { FocusRequester() }
    val seekFocusRequester = remember { FocusRequester() }
    val shuffleFocusRequester = remember { FocusRequester() }
    val prevFocusRequester = remember { FocusRequester() }
    val nextFocusRequester = remember { FocusRequester() }
    val repeatFocusRequester = remember { FocusRequester() }
    var focusQueueTick by remember { mutableIntStateOf(0) }
    var focusQueueButtonTick by remember { mutableIntStateOf(0) }
    var focusPlayTick by remember { mutableIntStateOf(0) }
    var focusLyricsTick by remember { mutableIntStateOf(0) }
    var focusQuickSettingsBtnTick by remember { mutableIntStateOf(0) }
    val queueListState = androidx.compose.foundation.lazy.rememberLazyListState(
        initialFirstVisibleItemIndex = playback.index.coerceAtLeast(0),
    )

    fun openQueueAndFocus() {
        queueMode = true
        focusQueueTick++
    }

    fun searchCurrentArtist() {
        val keyword = song.artist.trim()
        if (keyword.isEmpty()) return
        viewModel.setSearchQuery(keyword)
        viewModel.search()
        onBack()
        viewModel.setTab(MainTab.SEARCH)
    }

    fun requestLeftControl(control: TvDetailLeftControl) {
        val requester = when (control) {
            TvDetailLeftControl.BACK -> backFocusRequester
            TvDetailLeftControl.ARTIST -> artistFocusRequester
            TvDetailLeftControl.SEEK -> seekFocusRequester
            TvDetailLeftControl.SHUFFLE -> shuffleFocusRequester
            TvDetailLeftControl.PREV -> prevFocusRequester
            TvDetailLeftControl.PLAY -> playFocusRequester
            TvDetailLeftControl.NEXT -> nextFocusRequester
            TvDetailLeftControl.REPEAT -> repeatFocusRequester
            TvDetailLeftControl.QUEUE -> queueToggleFocusRequester
            TvDetailLeftControl.QUICK_SETTINGS -> quickSettingsFocusRequester
        }
        runCatching { requester.requestFocus() }
    }

    fun focusRightPane() {
        if (queueMode) focusQueueTick++ else focusLyricsTick++
    }

    DisposableEffect(onBack) {
        fullPlayerVisibleForRemote = true
        fullPlayerCloseActionForRemote = onBack
        onDispose {
            fullPlayerVisibleForRemote = false
            if (fullPlayerCloseActionForRemote === onBack) {
                fullPlayerCloseActionForRemote = null
            }
        }
    }

    val rootView = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(focusPlayTick) {
        repeat(8) {
            if (userKeyNavStarted && rootHasFocus) return@LaunchedEffect
            if (!rootView.hasFocus()) {
                runCatching {
                    rootView.isFocusableInTouchMode = true
                    rootView.requestFocus()
                }
            }
            runCatching { playFocusRequester.requestFocus() }
            if (playButtonFocused) {
                kotlinx.coroutines.delay(60)
                if (playButtonFocused || (userKeyNavStarted && rootHasFocus)) return@LaunchedEffect
            } else {
                kotlinx.coroutines.delay(30)
            }
        }
    }

    LaunchedEffect(focusQueueTick) {
        if (focusQueueTick > 0 && playback.queue.isNotEmpty()) {
            val anchor = playback.index.coerceIn(0, playback.queue.lastIndex)
            runCatching { queueListState.scrollToItem(anchor) }
            repeat(8) {
                val ok = runCatching { queueItemFocusRequester.requestFocus() }.isSuccess
                if (ok) return@LaunchedEffect
                kotlinx.coroutines.delay(20)
            }
        }
    }

    LaunchedEffect(focusQueueButtonTick) {
        if (focusQueueButtonTick > 0) {
            repeat(6) {
                val ok = runCatching { queueToggleFocusRequester.requestFocus() }.isSuccess
                if (ok) return@LaunchedEffect
                kotlinx.coroutines.delay(20)
            }
        }
    }

    LaunchedEffect(focusQuickSettingsBtnTick) {
        if (focusQuickSettingsBtnTick > 0) {
            repeat(6) {
                val ok = runCatching { quickSettingsFocusRequester.requestFocus() }.isSuccess
                if (ok) return@LaunchedEffect
                kotlinx.coroutines.delay(20)
            }
        }
    }

    LaunchedEffect(quickSettingsOpen) {
        detailQuickSettingsOpenForRemote = quickSettingsOpen
        if (!quickSettingsOpen) {
            lastUserActivityAtMs = System.currentTimeMillis()
        }
    }

    DisposableEffect(Unit) {
        tvFullPlayerMenuAction = {
            if (!quickSettingsOpen) {
                quickSettingsOpen = true
            } else {
                quickSettingsOpen = false
                focusQuickSettingsBtnTick++
            }
            true
        }
        onDispose {
            tvFullPlayerMenuAction = null
            detailQuickSettingsOpenForRemote = false
        }
    }

    BackHandler {
        when {
            quickSettingsOpen -> {
                quickSettingsOpen = false
                focusQuickSettingsBtnTick++
            }
            seeking -> Unit
            queueMode -> {
                queueMode = false
                focusQueueButtonTick++
            }
            rightPaneFocused -> focusPlayTick++
            else -> onBack()
        }
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .onFocusEvent { focusState -> rootHasFocus = focusState.hasFocus }
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Menu && event.type == KeyEventType.KeyDown) {
                    quickSettingsOpen = !quickSettingsOpen
                    if (!quickSettingsOpen) focusQuickSettingsBtnTick++
                    return@onPreviewKeyEvent true
                }
                if (quickSettingsOpen) return@onPreviewKeyEvent false
                val navKey = event.key == Key.DirectionUp || event.key == Key.DirectionDown ||
                    event.key == Key.DirectionLeft || event.key == Key.DirectionRight ||
                    event.key == Key.DirectionCenter || event.key == Key.Enter
                if (navKey && event.type == KeyEventType.KeyDown) userKeyNavStarted = true
                if (navKey && !rootHasFocus) {
                    if (event.type == KeyEventType.KeyDown) {
                        userKeyNavStarted = false
                        focusPlayTick++
                    }
                    true
                } else {
                    false
                }
            },
        color = MaterialTheme.colorScheme.background,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val coverSize = minOf(maxWidth * 0.19f, maxHeight * 0.27f).coerceIn(110.dp, 220.dp)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = if (fullHeight) 20.dp else 32.dp,
                        vertical = if (fullHeight) 6.dp else 16.dp,
                    ),
            ) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.40f)
                            .fillMaxHeight()
                            .onPreviewKeyEvent { event ->
                                if (seeking) return@onPreviewKeyEvent false
                                when (event.key) {
                                    Key.DirectionRight -> {
                                        if (event.type == KeyEventType.KeyDown) {
                                            when (focusedLeftControl) {
                                                TvDetailLeftControl.SHUFFLE -> requestLeftControl(TvDetailLeftControl.PREV)
                                                TvDetailLeftControl.PREV -> requestLeftControl(TvDetailLeftControl.PLAY)
                                                TvDetailLeftControl.PLAY -> requestLeftControl(TvDetailLeftControl.NEXT)
                                                TvDetailLeftControl.NEXT -> requestLeftControl(TvDetailLeftControl.REPEAT)
                                                TvDetailLeftControl.QUEUE -> requestLeftControl(TvDetailLeftControl.QUICK_SETTINGS)
                                                else -> focusRightPane()
                                            }
                                        }
                                        true
                                    }
                                    Key.DirectionLeft -> {
                                        if (event.type == KeyEventType.KeyDown) {
                                            when (focusedLeftControl) {
                                                TvDetailLeftControl.NEXT -> requestLeftControl(TvDetailLeftControl.PLAY)
                                                TvDetailLeftControl.PLAY -> requestLeftControl(TvDetailLeftControl.PREV)
                                                TvDetailLeftControl.PREV -> requestLeftControl(TvDetailLeftControl.SHUFFLE)
                                                TvDetailLeftControl.QUICK_SETTINGS -> requestLeftControl(TvDetailLeftControl.QUEUE)
                                                else -> Unit
                                            }
                                        }
                                        true
                                    }
                                    else -> false
                                }
                            }
                            .padding(end = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        HyperCover(
                            url = song.coverUrl,
                            modifier = Modifier
                                .size(coverSize)
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(28.dp),
                                ),
                            cornerRadius = 28.dp,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            song.name,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(3.dp))
                        ArtistSearchEntry(
                            artist = song.artist,
                            fontSize = 15.sp,
                            tvFocus = true,
                            modifier = Modifier
                                .focusRequester(artistFocusRequester)
                                .onFocusChanged { focusState ->
                                    if (focusState.isFocused) focusedLeftControl = TvDetailLeftControl.ARTIST
                                },
                            onClick = { searchCurrentArtist() },
                        )
                        if (!playback.quality.isNullOrBlank() || playback.fromCache) {
                            Row(
                                modifier = Modifier.padding(top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (!playback.quality.isNullOrBlank()) {
                                    HyperBadge(
                                        text = playback.quality ?: "",
                                        color = HyperBlue,
                                        backgroundColor = MaterialTheme.colorScheme.primaryContainer,
                                    )
                                }
                                if (playback.fromCache) {
                                    HyperBadge(
                                        text = "已缓存",
                                        color = HyperGreen,
                                        backgroundColor = HyperGreen.copy(alpha = 0.12f),
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        TvDetailSeekBar(
                            playback = playback,
                            positionState = positionState,
                            onSeek = { targetMs -> PlaybackCoordinator.seekTo(context, targetMs) },
                            onEditingChanged = { editing -> seeking = editing },
                            focusRequester = seekFocusRequester,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focusState ->
                                    if (focusState.isFocused) focusedLeftControl = TvDetailLeftControl.SEEK
                                },
                        )

                        Spacer(Modifier.height(6.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            TvIconButton(
                                icon = Icons.Default.Shuffle,
                                description = "随机播放",
                                onClick = { PlaybackCoordinator.toggleShuffle(context) },
                                size = 46.dp,
                                iconSize = 23.dp,
                                tint = if (playback.shuffleEnabled) HyperBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .focusRequester(shuffleFocusRequester)
                                    .onFocusChanged { focusState ->
                                        if (focusState.isFocused) focusedLeftControl = TvDetailLeftControl.SHUFFLE
                                    },
                            )
                            TvIconButton(
                                icon = Icons.Default.SkipPrevious,
                                description = "上一首",
                                onClick = { PlaybackCoordinator.previous(context) },
                                size = 50.dp,
                                iconSize = 30.dp,
                                modifier = Modifier
                                    .focusRequester(prevFocusRequester)
                                    .onFocusChanged { focusState ->
                                        if (focusState.isFocused) focusedLeftControl = TvDetailLeftControl.PREV
                                    },
                            )
                            Box(
                                modifier = Modifier.onFocusEvent { focusState ->
                                    playButtonFocused = focusState.hasFocus
                                    if (focusState.hasFocus) focusedLeftControl = TvDetailLeftControl.PLAY
                                },
                                contentAlignment = Alignment.Center,
                            ) {
                            Box(
                                modifier = Modifier
                                    .focusRequester(playFocusRequester)
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .tvFocusable(
                                        shape = CircleShape,
                                        onClick = { PlaybackCoordinator.toggle(context) },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (playback.isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(32.dp),
                                        strokeWidth = 3.dp,
                                        color = HyperBlue,
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = if (playback.isPlaying) "暂停" else "播放",
                                        tint = HyperBlue,
                                        modifier = Modifier.size(42.dp),
                                    )
                                }
                            }
                            }
                            TvIconButton(
                                icon = Icons.Default.SkipNext,
                                description = "下一首",
                                onClick = { PlaybackCoordinator.next(context) },
                                size = 50.dp,
                                iconSize = 30.dp,
                                modifier = Modifier
                                    .focusRequester(nextFocusRequester)
                                    .onFocusChanged { focusState ->
                                        if (focusState.isFocused) focusedLeftControl = TvDetailLeftControl.NEXT
                                    },
                            )
                            TvIconButton(
                                icon = if (playback.repeatMode == "one") Icons.Default.RepeatOne else Icons.Default.Repeat,
                                description = "循环模式",
                                onClick = { PlaybackCoordinator.cycleRepeatMode(context) },
                                size = 46.dp,
                                iconSize = 23.dp,
                                tint = if (playback.repeatMode != "off") primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .focusRequester(repeatFocusRequester)
                                    .onFocusChanged { focusState ->
                                        if (focusState.isFocused) focusedLeftControl = TvDetailLeftControl.REPEAT
                                    },
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        val queueBtnShape = RoundedCornerShape(50)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        ) {
                            Row(
                                modifier = Modifier
                                    .focusRequester(queueToggleFocusRequester)
                                    .onFocusChanged { focusState ->
                                        if (focusState.isFocused) focusedLeftControl = TvDetailLeftControl.QUEUE
                                    }
                                    .widthIn(min = 168.dp)
                                    .background(
                                        color = if (queueMode) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                        shape = queueBtnShape,
                                    )
                                    .tvFocusable(
                                        shape = queueBtnShape,
                                        onClick = {
                                            if (queueMode) {
                                                queueMode = false
                                            } else {
                                                openQueueAndFocus()
                                            }
                                        },
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (queueMode) HyperBlue.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant,
                                        shape = queueBtnShape,
                                    )
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.QueueMusic,
                                    contentDescription = "播放队列",
                                    tint = if (queueMode) HyperBlue else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(21.dp),
                                )
                                Text(
                                    text = if (queueMode) {
                                        "收起播放队列 (${playback.queue.size})"
                                    } else {
                                        "播放队列 (${playback.queue.size})"
                                    },
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (queueMode) HyperBlue else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .focusRequester(quickSettingsFocusRequester)
                                    .onFocusChanged { focusState ->
                                        if (focusState.isFocused) focusedLeftControl = TvDetailLeftControl.QUICK_SETTINGS
                                    }
                                    .background(
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = queueBtnShape,
                                    )
                                    .tvFocusable(
                                        shape = queueBtnShape,
                                        onClick = { quickSettingsOpen = true },
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                        shape = queueBtnShape,
                                    )
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = "页面快捷设置",
                                    tint = primaryColor,
                                    modifier = Modifier.size(19.dp),
                                )
                                Text(
                                    text = "快捷设置",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }

                        playback.error?.let {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = it,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    HyperCard(
                        modifier = Modifier
                            .weight(0.60f)
                            .fillMaxHeight()
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
                                    requestLeftControl(focusedLeftControl)
                                    true
                                } else {
                                    false
                                }
                            }
                            .onFocusEvent { focusState ->
                                rightPaneFocused = focusState.hasFocus
                            },
                        cornerRadius = if (fullHeight) 22.dp else 28.dp,
                        contentPadding = PaddingValues(
                            horizontal = if (fullHeight) 20.dp else 22.dp,
                            vertical = if (fullHeight) 10.dp else 18.dp,
                        ),
                    ) {
                        val eink = LocalEinkMode.current
                        AnimatedContent(
                            targetState = queueMode,
                            transitionSpec = {
                                if (eink) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else {
                                    (fadeIn(animationSpec = tween(durationMillis = 240)) +
                                        slideInHorizontally(
                                            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                                        ) { width -> if (targetState) width / 20 else -width / 20 }) togetherWith
                                        fadeOut(animationSpec = tween(durationMillis = 160))
                                }
                            },
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            label = "tv_queue_lyric_switch",
                        ) { isQueue ->
                            if (isQueue) {
                                if (playback.queue.isEmpty()) {
                                    TvCenterBox(modifier = Modifier.fillMaxSize()) {
                                        Text(
                                            "当前播放队列为空",
                                            fontSize = 18.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                } else {
                                    val anchorIndex = playback.index.coerceIn(0, playback.queue.lastIndex)
                                    LazyColumn(
                                        state = queueListState,
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        lazyListItemsIndexed(
                                            items = playback.queue,
                                            key = { idx, item -> "${item.id}-$idx" },
                                        ) { idx, item ->
                                            val current = idx == playback.index
                                            val shape = RoundedCornerShape(16.dp)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .then(
                                                        if (idx == anchorIndex) Modifier.focusRequester(queueItemFocusRequester) else Modifier,
                                                    )
                                                    .background(
                                                        if (current) {
                                                            MaterialTheme.colorScheme.primaryContainer
                                                        } else {
                                                            Color.Transparent
                                                        },
                                                        shape,
                                                    )
                                                    .tvFocusable(
                                                        shape = shape,
                                                        onClick = {
                                                            PlaybackCoordinator.play(
                                                                context,
                                                                playback.queue,
                                                                idx,
                                                            )
                                                        },
                                                    )
                                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    "${idx + 1}",
                                                    fontSize = 15.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.width(34.dp),
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        item.name,
                                                        fontSize = 20.sp,
                                                        fontWeight = if (current) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (current) primaryColor else MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        item.artist,
                                                        fontSize = 14.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                if (current) {
                                                    Text(
                                                        "正在播放",
                                                        fontSize = 14.sp,
                                                        color = HyperBlue,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                LyricsView(
                                    lyric = playback.lyric,
                                    currentLineIndex = playback.currentLineIndex,
                                    loading = playback.isLoading,
                                    onSeek = { ms -> PlaybackCoordinator.seekTo(context, ms) },
                                    activeFontSize = 34.sp,
                                    inactiveFontSize = 26.sp,
                                    lyricOffsetMs = playback.lyricOffsetMs,
                                    translationFontSize = 20.sp,
                                    tvFocus = true,
                                    highlightStyle = state.lyricHighlightStyle,
                                    fontScale = state.lyricFontScale,
                                    compactSpacing = fullHeight,
                                    focusTick = focusLyricsTick,
                                    positionState = positionState,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(
                        start = if (fullHeight) 20.dp else 32.dp,
                        top = if (fullHeight) 8.dp else 14.dp,
                    )
                    .size(if (fullHeight) 36.dp else 40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .focusRequester(backFocusRequester)
                    .onFocusChanged { focusState ->
                        if (focusState.isFocused) focusedLeftControl = TvDetailLeftControl.BACK
                    }
                    .tvFocusable(
                        shape = RoundedCornerShape(14.dp),
                        onClick = onBack,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.ArrowBack,
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }

            if (quickSettingsOpen) {
                TvDetailQuickSettings(
                    state = state,
                    viewModel = viewModel,
                    onClose = {
                        quickSettingsOpen = false
                        focusQuickSettingsBtnTick++
                    },
                    onStartScreensaver = {
                        quickSettingsOpen = false
                        viewModel.setScreensaverVisible(true)
                    },
                    onOpenFullSettings = {
                        quickSettingsOpen = false
                        onBack()
                        viewModel.setTab(MainTab.SETTINGS)
                    },
                )
            }
        }
    }
}

/**
 * 仅进度条自身订阅高频播放进度，避免整个详情页随 positionMs 重组。
 */
@Composable
private fun TvDetailSeekBar(
    playback: PlaybackUiState,
    positionState: State<Long>,
    onSeek: (Long) -> Unit,
    onEditingChanged: (Boolean) -> Unit,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    TvHyperSeekBar(
        positionMs = positionState.value,
        durationMs = playback.durationMs,
        onSeek = onSeek,
        onEditingChanged = onEditingChanged,
        focusRequester = focusRequester,
        modifier = modifier,
    )
}
