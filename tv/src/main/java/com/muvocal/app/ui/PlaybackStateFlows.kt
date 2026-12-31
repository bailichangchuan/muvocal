package com.muvocal.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muvocal.app.data.Song
import com.muvocal.app.playback.PlaybackCoordinator
import com.muvocal.app.playback.PlaybackUiState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * 播放状态拆分订阅工具：避免 150ms 一次的高频 positionMs 更新导致整页或整棵界面树反复重组。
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

/** 仅忽略 positionMs 的播放状态，适用于底部播放条、设置页等不需要逐帧进度的界面。 */
@Composable
internal fun rememberStablePlayback(): State<PlaybackUiState> {
    val initial = remember { PlaybackCoordinator.state.value.withoutPosition() }
    return remember {
        PlaybackCoordinator.state.map { it.withoutPosition() }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = initial)
}

/** 进一步忽略歌词行与加载态等低频字段，专供设置页使用。 */
@Composable
internal fun rememberSettingsPlayback(): State<PlaybackUiState> {
    val initial = remember { PlaybackCoordinator.state.value.withoutFrequentFields() }
    return remember {
        PlaybackCoordinator.state.map { it.withoutFrequentFields() }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = initial)
}

@Composable
internal fun rememberCurrentSong(): State<Song?> {
    val initial = remember { PlaybackCoordinator.state.value.currentSong }
    return remember {
        PlaybackCoordinator.state.map { it.currentSong }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = initial)
}

@Composable
internal fun rememberCurrentSongId(): State<String?> {
    val initial = remember { PlaybackCoordinator.state.value.currentSong?.id }
    return remember {
        PlaybackCoordinator.state.map { it.currentSong?.id }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = initial)
}

@Composable
internal fun rememberIsPlaying(): State<Boolean> {
    val initial = remember { PlaybackCoordinator.state.value.isPlaying }
    return remember {
        PlaybackCoordinator.state.map { it.isPlaying }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = initial)
}

/** 仅订阅总时长，供墨水屏进度条使用，避免把高频进度带入整页重组。 */
@Composable
internal fun rememberDurationMs(): State<Long> {
    val initial = remember { PlaybackCoordinator.state.value.durationMs }
    return remember {
        PlaybackCoordinator.state.map { it.durationMs }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = initial)
}

@Composable
internal fun rememberPositionMs(): State<Long> {
    // 墨水屏模式将进度刷新降为 1 秒一次，减少无意义的屏幕刷新与残影
    val eink = LocalEinkMode.current
    val initial = remember(eink) {
        val pos = PlaybackCoordinator.state.value.positionMs
        if (eink) pos / 1000L * 1000L else pos
    }
    return remember(eink) {
        PlaybackCoordinator.state.map { state ->
            if (eink) (state.positionMs / 1000L) * 1000L else state.positionMs
        }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = initial)
}
