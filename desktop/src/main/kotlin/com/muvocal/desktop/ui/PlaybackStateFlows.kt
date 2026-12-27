package com.muvocal.desktop.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import com.muvocal.app.data.Song
import com.muvocal.app.playback.PlaybackUiState
import com.muvocal.desktop.playback.PlaybackCoordinator
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * 播放状态拆分订阅：避免高频 positionMs 导致整页重组（与 Android 版 PlaybackStateFlows 对齐）。
 */
private fun PlaybackUiState.withoutPosition(): PlaybackUiState = copy(positionMs = 0L)

private fun PlaybackUiState.withoutFrequentFields(): PlaybackUiState = copy(
    positionMs = 0L,
    durationMs = 0L,
    currentLine = null,
    currentLineIndex = -1,
    lyric = null,
    isLoading = false,
    error = null,
)

@Composable
internal fun rememberStablePlayback(): State<PlaybackUiState> {
    val flow = remember { PlaybackCoordinator.state.map { it.withoutPosition() }.distinctUntilChanged() }
    return flow.collectAsState(initial = PlaybackCoordinator.state.value.withoutPosition())
}

@Composable
internal fun rememberSettingsPlayback(): State<PlaybackUiState> {
    val flow = remember { PlaybackCoordinator.state.map { it.withoutFrequentFields() }.distinctUntilChanged() }
    return flow.collectAsState(initial = PlaybackCoordinator.state.value.withoutFrequentFields())
}

@Composable
internal fun rememberCurrentSong(): State<Song?> {
    val flow = remember { PlaybackCoordinator.state.map { it.currentSong }.distinctUntilChanged() }
    return flow.collectAsState(initial = PlaybackCoordinator.state.value.currentSong)
}

@Composable
internal fun rememberCurrentSongId(): State<String?> {
    val flow = remember { PlaybackCoordinator.state.map { it.currentSong?.id }.distinctUntilChanged() }
    return flow.collectAsState(initial = PlaybackCoordinator.state.value.currentSong?.id)
}

@Composable
internal fun rememberIsPlaying(): State<Boolean> {
    val flow = remember { PlaybackCoordinator.state.map { it.isPlaying }.distinctUntilChanged() }
    return flow.collectAsState(initial = PlaybackCoordinator.state.value.isPlaying)
}

@Composable
internal fun rememberPositionMs(): State<Long> {
    val flow = remember { PlaybackCoordinator.state.map { it.positionMs }.distinctUntilChanged() }
    return flow.collectAsState(initial = PlaybackCoordinator.state.value.positionMs)
}

@Composable
internal fun rememberDurationMs(): State<Long> {
    val flow = remember { PlaybackCoordinator.state.map { it.durationMs }.distinctUntilChanged() }
    return flow.collectAsState(initial = PlaybackCoordinator.state.value.durationMs)
}
