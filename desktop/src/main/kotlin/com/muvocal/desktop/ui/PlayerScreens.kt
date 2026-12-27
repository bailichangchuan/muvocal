package com.muvocal.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muvocal.desktop.DesktopAppContainer
import com.muvocal.desktop.playback.PlaybackCoordinator
import kotlin.math.roundToInt

private val SPEED_OPTIONS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

@Composable
fun PlayerPanel(
    viewModel: DesktopAppViewModel,
    appState: AppUiState,
    modifier: Modifier = Modifier,
) {
    val stable by rememberStablePlayback()
    val song = stable.currentSong
    val engine = DesktopAppContainer.engine
    val volume by engine.volumeState.collectAsState()

    Column(
        modifier = modifier.background(MaterialTheme.colorScheme.surface).padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (song == null) {
            Spacer(Modifier.weight(1f))
            Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                modifier = Modifier.size(76.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text("未在播放", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(18.dp))
            HyperPillButton(
                text = "打开本地音频文件",
                icon = Icons.Default.FolderOpen,
                primary = true,
                onClick = {
                    val file = FileDialogs.pickFile("选择音频文件", listOf("mp3", "flac", "wav", "aiff", "aif"))
                    if (file != null) viewModel.playLocalFile(file)
                },
            )
            Spacer(Modifier.weight(1f))
            return@Column
        }

        HyperCover(url = song.coverUrl, modifier = Modifier.size(246.dp), cornerRadius = 24.dp)
        Spacer(Modifier.height(14.dp))
        Text(
            text = song.name,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = "${song.artist} · ${song.album}",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (stable.isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                Text("加载中…", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.primary)
            } else {
                stable.quality?.let { HyperBadge(it, color = MaterialTheme.colorScheme.primary, backgroundColor = MaterialTheme.colorScheme.primaryContainer) }
                if (stable.fromCache) HyperBadge("已缓存", color = HyperGreen, backgroundColor = HyperGreen.copy(alpha = 0.12f))
                if (appState.eqEnabled) HyperBadge("均衡器", color = HyperPurple, backgroundColor = HyperPurple.copy(alpha = 0.12f))
            }
        }
        Spacer(Modifier.height(4.dp))
        SeekSection()
        PlayerControls(stable)
        Spacer(Modifier.height(2.dp))
        VolumeRow(volume) { engine.setVolume(it) }
        val error = stable.error
        if (!error.isNullOrBlank()) {
            Text(
                text = error,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(6.dp))
        LyricsView(
            lyric = stable.lyric,
            currentLineIndex = stable.currentLineIndex,
            positionMs = rememberPositionMs(),
            offsetMs = stable.lyricOffsetMs,
            highlightStyle = appState.lyricHighlightStyle,
            fontScale = appState.lyricFontScale,
            showTranslation = true,
            onSeek = { PlaybackCoordinator.seekTo(it) },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            compact = true,
            emptyHint = if (stable.isLoading) "加载中…" else "暂无歌词",
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HyperPillButton(
                text = "全屏歌词",
                icon = Icons.Default.Fullscreen,
                onClick = { viewModel.setFullPlayer(true) },
            )
            HyperPillButton(
                text = "桌面歌词",
                icon = Icons.Default.Subtitles,
                primary = appState.desktopLyricsEnabled,
                onClick = { viewModel.setDesktopLyricsEnabled(!appState.desktopLyricsEnabled) },
            )
            HyperPillButton(
                text = "本地文件",
                icon = Icons.Default.FolderOpen,
                onClick = {
                    val file = FileDialogs.pickFile("选择音频文件", listOf("mp3", "flac", "wav", "aiff", "aif"))
                    if (file != null) viewModel.playLocalFile(file)
                },
            )
        }
    }
}

@Composable
private fun SeekSection(modifier: Modifier = Modifier) {
    val position by rememberPositionMs()
    val duration by rememberDurationMs()
    HyperTouchSeekBar(
        positionMs = position,
        durationMs = duration,
        onSeek = { PlaybackCoordinator.seekTo(it) },
        modifier = modifier.fillMaxWidth(),
        large = true,
    )
}

@Composable
private fun PlayerControls(stable: com.muvocal.app.playback.PlaybackUiState) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth(),
    ) {
        IconButton(onClick = { PlaybackCoordinator.cycleRepeatMode() }) {
            Icon(
                imageVector = if (stable.repeatMode == "one") Icons.Default.RepeatOne else Icons.Default.Repeat,
                contentDescription = "切换循环模式",
                tint = if (stable.repeatMode != "off") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
        IconButton(onClick = { PlaybackCoordinator.toggleShuffle() }) {
            Icon(
                imageVector = Icons.Default.Shuffle,
                contentDescription = "随机播放",
                tint = if (stable.shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(4.dp))
        IconButton(onClick = { PlaybackCoordinator.previous() }, modifier = Modifier.size(44.dp)) {
            Icon(Icons.Default.SkipPrevious, contentDescription = "上一首", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .clickable { PlaybackCoordinator.toggle() },
            contentAlignment = Alignment.Center,
        ) {
            when {
                stable.isLoading -> CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.5.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                stable.isPlaying -> Icon(Icons.Default.Pause, contentDescription = "暂停", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(30.dp))
                else -> Icon(Icons.Default.PlayArrow, contentDescription = "播放", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(32.dp))
            }
        }
        Spacer(Modifier.width(8.dp))
        IconButton(onClick = { PlaybackCoordinator.next() }, modifier = Modifier.size(44.dp)) {
            Icon(Icons.Default.SkipNext, contentDescription = "下一首", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.width(4.dp))
        HyperPillButton(
            text = formatSpeed(stable.playbackSpeed),
            onClick = { PlaybackCoordinator.setPlaybackSpeed(nextSpeed(stable.playbackSpeed)) },
        )
    }
}

private fun formatSpeed(speed: Float): String {
    val text = if (speed % 1f == 0f) String.format("%.1fx", speed) else String.format("%.2fx", speed).replace("0x", "x").trimEnd('0')
    return text.ifEmpty { "${speed}x" }
}

private fun nextSpeed(current: Float): Float {
    val idx = SPEED_OPTIONS.indexOfFirst { kotlin.math.abs(it - current) < 0.01f }
    return SPEED_OPTIONS[(idx + 1) % SPEED_OPTIONS.size]
}

@Composable
private fun VolumeRow(volume: Float, onChange: (Float) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
    ) {
        Icon(
            imageVector = if (volume < 0.01f) Icons.Default.VolumeDown else Icons.Default.VolumeUp,
            contentDescription = "音量",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Slider(
            value = volume,
            onValueChange = onChange,
            valueRange = 0f..1f,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "${(volume * 100).roundToInt()}%",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(36.dp),
        )
    }
}

@Composable
fun FullPlayerOverlay(
    viewModel: DesktopAppViewModel,
    appState: AppUiState,
    onClose: () -> Unit,
) {
    var showTranslation by remember { mutableStateOf(true) }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 30.dp, vertical = 22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "返回", tint = MaterialTheme.colorScheme.onSurface)
                }
                Text("正在播放", fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.weight(1f))
                HyperPillButton(
                    text = "桌面歌词",
                    icon = Icons.Default.Subtitles,
                    primary = appState.desktopLyricsEnabled,
                    onClick = { viewModel.setDesktopLyricsEnabled(!appState.desktopLyricsEnabled) },
                )
                Spacer(Modifier.width(10.dp))
                HyperPillButton(
                    text = "屏保",
                    icon = Icons.Default.Slideshow,
                    onClick = { viewModel.startScreensaver() },
                )
                Spacer(Modifier.width(10.dp))
                HyperPillButton(text = "退出全屏", onClick = onClose)
            }
            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                FullPlayerLeftColumn(appState, modifier = Modifier.width(430.dp).fillMaxHeight())
                Spacer(Modifier.width(30.dp))
                val stable by rememberStablePlayback()
                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HyperSectionTitle(title = "歌词", modifier = Modifier.weight(1f))
                        HyperPillButton(
                            text = if (showTranslation) "译文 开" else "译文 关",
                            primary = showTranslation,
                            onClick = { showTranslation = !showTranslation },
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    val song = stable.currentSong
                    val hint = when {
                        song == null -> "未在播放"
                        stable.isLoading -> "加载中…"
                        else -> "暂无歌词"
                    }
                    LyricsView(
                        lyric = stable.lyric,
                        currentLineIndex = stable.currentLineIndex,
                        positionMs = rememberPositionMs(),
                        offsetMs = stable.lyricOffsetMs,
                        highlightStyle = appState.lyricHighlightStyle,
                        fontScale = appState.lyricFontScale * 1.1f,
                        showTranslation = showTranslation,
                        onSeek = { PlaybackCoordinator.seekTo(it) },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        compact = false,
                        emptyHint = hint,
                    )
                }
            }
        }
    }
}

@Composable
private fun FullPlayerLeftColumn(appState: AppUiState, modifier: Modifier = Modifier) {
    val stable by rememberStablePlayback()
    val song = stable.currentSong
    val engine = DesktopAppContainer.engine
    val volume by engine.volumeState.collectAsState()
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        HyperCover(url = song?.coverUrl, modifier = Modifier.size(320.dp), cornerRadius = 28.dp)
        Spacer(Modifier.height(18.dp))
        Text(
            text = song?.name ?: "未在播放",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = song?.let { "${it.artist} · ${it.album}" } ?: "",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (stable.isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                Text("加载中…", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
            } else {
                stable.quality?.let { HyperBadge(it, color = MaterialTheme.colorScheme.primary, backgroundColor = MaterialTheme.colorScheme.primaryContainer) }
                if (stable.fromCache) HyperBadge("已缓存", color = HyperGreen, backgroundColor = HyperGreen.copy(alpha = 0.12f))
                if (appState.eqEnabled) HyperBadge("均衡器", color = HyperPurple, backgroundColor = HyperPurple.copy(alpha = 0.12f))
            }
        }
        Spacer(Modifier.weight(1f))
        val error = stable.error
        if (!error.isNullOrBlank()) {
            Text(
                text = error,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        SeekSection(modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(4.dp))
        PlayerControls(stable)
        Spacer(Modifier.height(2.dp))
        VolumeRow(volume) { engine.setVolume(it) }
    }
}
