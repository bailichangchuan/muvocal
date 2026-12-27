package com.muvocal.desktop.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.muvocal.desktop.playback.PlaybackCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.awt.GraphicsEnvironment
import kotlin.math.roundToInt

private const val LYRICS_WINDOW_TITLE = "MuVocal 桌面歌词"
private val LYRICS_WINDOW_WIDTH = 840.dp
private val LYRICS_WINDOW_HEIGHT = 212.dp

/**
 * 桌面歌词悬浮窗（Windows）：
 * - 鼠标穿透锁定（WS_EX_TRANSPARENT）、不抢焦点、不进任务栏（WS_EX_TOOLWINDOW/WS_EX_NOACTIVATE）；
 * - 右键切换控制面板、悬停显示右上角快捷按钮；
 * - 字号/透明度/译文/下一行/置顶独立调节，位置持久化并自动避免越界。
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class, FlowPreview::class)
@Composable
fun DesktopLyricsWindow(viewModel: DesktopAppViewModel) {
    val stable by rememberStablePlayback()
    val positionState = rememberPositionMs()
    val playback by PlaybackCoordinator.state.collectAsState()
    val appState by viewModel.state.collectAsState()

    val initialPosition = remember {
        val savedX = appState.desktopLyricsPosX
        val savedY = appState.desktopLyricsPosY
        if (savedX >= 0 && savedY >= 0) {
            WindowPosition.Absolute(savedX.dp, savedY.dp)
        } else {
            WindowPosition(Alignment.BottomCenter)
        }
    }
    val windowState = rememberWindowState(
        width = LYRICS_WINDOW_WIDTH,
        height = LYRICS_WINDOW_HEIGHT,
        position = initialPosition,
    )

    Window(
        onCloseRequest = { viewModel.setDesktopLyricsEnabled(false) },
        state = windowState,
        title = LYRICS_WINDOW_TITLE,
        icon = painterResource("images/logo.png"),
        undecorated = true,
        transparent = true,
        alwaysOnTop = appState.desktopLyricsAlwaysOnTop,
        resizable = false,
    ) {
        MuVocalTheme(darkTheme = true) {
            val locked = appState.desktopLyricsLocked
            var hwnd by remember { mutableStateOf(0L) }

            // 窗口句柄就绪后应用原生扩展样式（不抢焦点/不进任务栏/鼠标穿透）
            // 注意：等待窗口显示必须放到 IO 线程，避免阻塞 Swing 绘制线程导致窗口永远不可见
            LaunchedEffect(locked, appState.desktopLyricsAlwaysOnTop) {
                if (hwnd == 0L) {
                    hwnd = withContext(Dispatchers.IO) {
                        WindowsOverlay.waitForWindow(LYRICS_WINDOW_TITLE, 6000)
                    } ?: 0L
                }
                if (hwnd != 0L) WindowsOverlay.applyLyricsOverlay(hwnd, locked)
            }

            // 首次显示时把越界位置拉回可见区域
            LaunchedEffect(Unit) {
                val bounds = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
                val scale = runCatching { window.graphicsConfiguration.defaultTransform.scaleX }.getOrDefault(1.0)
                val position = windowState.position
                if (position.isSpecified) {
                    val widthDp = LYRICS_WINDOW_WIDTH.value
                    val heightDp = LYRICS_WINDOW_HEIGHT.value
                    val minX = (bounds.x / scale).toFloat()
                    val minY = (bounds.y / scale).toFloat()
                    val maxX = ((bounds.x + bounds.width) / scale).toFloat() - widthDp
                    val maxY = ((bounds.y + bounds.height) / scale).toFloat() - heightDp
                    val clampedX = position.x.value.coerceIn(minX, maxOf(minX, maxX))
                    val clampedY = position.y.value.coerceIn(minY, maxOf(minY, maxY))
                    if (clampedX != position.x.value || clampedY != position.y.value) {
                        windowState.position = WindowPosition.Absolute(clampedX.dp, clampedY.dp)
                    }
                }
            }

            // 拖动后去抖保存位置（逻辑 dp）
            LaunchedEffect(windowState) {
                snapshotFlow { windowState.position }
                    .map { it to it.isSpecified }
                    .distinctUntilChanged()
                    .debounce(600)
                    .collect { (position, specified) ->
                        if (specified) {
                            val x = position.x.value
                            val y = position.y.value
                            if (x.isFinite() && y.isFinite()) {
                                viewModel.setDesktopLyricsPosition(x.roundToInt(), y.roundToInt())
                            }
                        }
                    }
            }

            val interaction = remember { MutableInteractionSource() }
            val hovered by interaction.collectIsHoveredAsState()
            var showPanel by remember { mutableStateOf(false) }
            LaunchedEffect(locked) { if (locked) showPanel = false }
            LaunchedEffect(hovered) { if (!hovered) showPanel = false }

            val shape = RoundedCornerShape(24.dp)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = appState.desktopLyricsOpacity }
                    .clip(shape)
                    .background(Color(0xE614161A))
                    .border(1.dp, Color(0x2BFFFFFF), shape)
                    .hoverable(interaction)
                    .onPointerEvent(PointerEventType.Press) { event ->
                        if (event.buttons.isSecondaryPressed) showPanel = !showPanel
                    },
            ) {
                if (!showPanel) {
                    WindowDraggableArea {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(top = if (locked) 0.dp else 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            DesktopLyricsContent(
                                lyric = stable.lyric,
                                currentLineIndex = stable.currentLineIndex,
                                positionMs = positionState,
                                offsetMs = stable.lyricOffsetMs,
                                fontSize = (26f * appState.desktopLyricsFontScale).coerceIn(16f, 54f),
                                highlightStyle = appState.lyricHighlightStyle,
                                showTranslation = appState.desktopLyricsShowTranslation,
                                showNextLine = appState.desktopLyricsShowNextLine,
                            )
                        }
                    }
                } else {
                    DesktopLyricsControlPanel(
                        viewModel = viewModel,
                        state = appState,
                        isPlaying = playback.isPlaying,
                    )
                }
                // 非锁定状态下常驻显示控制按钮（切歌 / 播放暂停 / 设置 / 锁定穿透 / 关闭）；锁定后自动隐藏并鼠标穿透
                if (!locked) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 8.dp, end = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LyricsIconButton(Icons.Default.SkipPrevious, "上一首") { PlaybackCoordinator.previous() }
                        LyricsIconButton(
                            icon = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            description = "播放/暂停",
                        ) { PlaybackCoordinator.toggle() }
                        LyricsIconButton(Icons.Default.SkipNext, "下一首") { PlaybackCoordinator.next() }
                        LyricsIconButton(
                            icon = Icons.Default.Settings,
                            description = "桌面歌词设置",
                        ) { viewModel.openDesktopLyricsSettings() }
                        LyricsIconButton(Icons.Default.Lock, "锁定（鼠标穿透）") {
                            viewModel.setDesktopLyricsLocked(true)
                        }
                        LyricsIconButton(Icons.Default.Close, "关闭桌面歌词") {
                            viewModel.setDesktopLyricsEnabled(false)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsIconButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(Color(0x73101418))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = Color.White.copy(alpha = 0.92f),
            modifier = Modifier.size(17.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopLyricsControlPanel(
    viewModel: DesktopAppViewModel,
    state: AppUiState,
    isPlaying: Boolean,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "桌面歌词控制",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White.copy(alpha = 0.68f),
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PanelPill(if (isPlaying) "暂停" else "播放", primary = true) { PlaybackCoordinator.toggle() }
            PanelPill("上一首") { PlaybackCoordinator.previous() }
            PanelPill("下一首") { PlaybackCoordinator.next() }
            PanelPill("字号 −") { viewModel.setDesktopLyricsFontScale(state.desktopLyricsFontScale - 0.1f) }
            PanelPill("字号 +") { viewModel.setDesktopLyricsFontScale(state.desktopLyricsFontScale + 0.1f) }
            PanelPill("透明度 −") { viewModel.setDesktopLyricsOpacity(state.desktopLyricsOpacity - 0.05f) }
            PanelPill("透明度 +") { viewModel.setDesktopLyricsOpacity(state.desktopLyricsOpacity + 0.05f) }
            PanelPill(
                text = "译文",
                primary = state.desktopLyricsShowTranslation,
            ) { viewModel.setDesktopLyricsShowTranslation(!state.desktopLyricsShowTranslation) }
            PanelPill(
                text = "下一行",
                primary = state.desktopLyricsShowNextLine,
            ) { viewModel.setDesktopLyricsShowNextLine(!state.desktopLyricsShowNextLine) }
            PanelPill(
                text = "置顶",
                primary = state.desktopLyricsAlwaysOnTop,
            ) { viewModel.setDesktopLyricsAlwaysOnTop(!state.desktopLyricsAlwaysOnTop) }
            PanelPill("锁定穿透") { viewModel.setDesktopLyricsLocked(true) }
            PanelPill("重置位置") { viewModel.resetDesktopLyricsPosition() }
            PanelPill("关闭歌词", danger = true) { viewModel.setDesktopLyricsEnabled(false) }
        }
    }
}

@Composable
private fun PanelPill(
    text: String,
    primary: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val background = when {
        danger -> Color(0x33FF5A5A)
        primary -> MaterialTheme.colorScheme.primary
        else -> Color(0x24FFFFFF)
    }
    val foreground = when {
        danger -> Color(0xFFFF9A9A)
        primary -> MaterialTheme.colorScheme.onPrimary
        else -> Color.White.copy(alpha = 0.92f)
    }
    Surface(onClick = onClick, shape = RoundedCornerShape(50), color = background) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = foreground,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Suppress("unused")
private val LYRICS_HEIGHT_HINT: Dp = LYRICS_WINDOW_HEIGHT
