package com.muvocal.desktop.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.muvocal.app.lyrics.LyricLine
import com.muvocal.app.playback.PlaybackUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.awt.GraphicsEnvironment
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

private const val SCREENSAVER_STYLE_CLASSIC = "classic"
private const val SCREENSAVER_STYLE_RHYTHM = "rhythm"

/**
 * Windows 全屏屏保窗口：支持「黑胶经典」与「律动歌词」两种场景。
 * - 播放中空闲达到设定时间自动触发，也可在设置/托盘/全屏播放页手动启动；
 * - 移动鼠标、点击或按任意键退出；
 * - 屏保显示期间隐藏桌面歌词，避免窗口层级冲突。
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DesktopScreensaverWindow(viewModel: DesktopAppViewModel) {
    val state by viewModel.state.collectAsState()
    val bounds = remember {
        runCatching {
            GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration.bounds
        }.getOrElse {
            java.awt.Rectangle(0, 0, 1920, 1080)
        }
    }
    // AWT 逻辑坐标与 Compose dp 一一对应（高 DPI 下由 Compose 统一乘以缩放系数），直接使用屏幕完整边界覆盖任务栏
    val windowState = rememberWindowState(
        width = bounds.width.dp,
        height = bounds.height.dp,
        position = WindowPosition.Absolute(bounds.x.dp, bounds.y.dp),
    )
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // 进入屏保后的短暂保护期，避免窗口刚显示时的合成鼠标事件导致立即退出
        delay(700)
        armed = true
    }

    Window(
        onCloseRequest = { viewModel.dismissScreensaver() },
        state = windowState,
        title = "MuVocal 屏保",
        icon = painterResource("images/logo.png"),
        undecorated = true,
        resizable = false,
        alwaysOnTop = true,
        onPreviewKeyEvent = {
            if (armed) viewModel.dismissScreensaver()
            true
        },
    ) {
        LaunchedEffect(Unit) {
            runCatching {
                window.toFront()
                window.requestFocus()
            }
        }
        MuVocalTheme(darkTheme = true) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF05070C))
                    .onPointerEvent(PointerEventType.Move) {
                        if (armed) viewModel.dismissScreensaver()
                    }
                    .onPointerEvent(PointerEventType.Press) {
                        if (armed) viewModel.dismissScreensaver()
                    }
                    .onPointerEvent(PointerEventType.Scroll) {
                        if (armed) viewModel.dismissScreensaver()
                    },
            ) {
                val stable by rememberStablePlayback()
                val positionState = rememberPositionMs()
                val song = stable.currentSong
                val accent = MaterialTheme.colorScheme.primary
                if (song == null) {
                    ScreensaverIdleClock(accent)
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val screenWidth = maxWidth
                        val screenHeight = maxHeight
                        if (state.desktopScreensaverStyle == SCREENSAVER_STYLE_RHYTHM) {
                            RhythmScreensaverScene(
                                playback = stable,
                                positionState = positionState,
                                accentColor = accent,
                                screenWidth = screenWidth,
                                screenHeight = screenHeight,
                            )
                        } else {
                            ClassicVinylScreensaverScene(
                                playback = stable,
                                positionState = positionState,
                                accentColor = accent,
                                lyricStyle = state.lyricHighlightStyle,
                                screenWidth = screenWidth,
                                screenHeight = screenHeight,
                            )
                        }
                    }
                }
                Text(
                    text = "移动鼠标或按任意键退出",
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.34f),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
                )
            }
        }
    }
}

/** 未播放歌曲时的时钟屏保。 */
@Composable
private fun ScreensaverIdleClock(accentColor: Color) {
    val nowText by produceState(initialValue = formatNow()) {
        while (true) {
            value = formatNow()
            delay(1000)
        }
    }
    val time = nowText.substringBefore('|')
    val date = nowText.substringAfter('|')
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    listOf(accentColor.copy(alpha = 0.20f), Color(0xFF05070C)),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource("images/logo.png"),
                contentDescription = null,
                modifier = Modifier.size(76.dp).clip(RoundedCornerShape(20.dp)),
            )
            Spacer(Modifier.height(26.dp))
            Text(
                text = time,
                fontSize = 120.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                style = LocalTextStyle.current.copy(shadow = Shadow(color = accentColor, blurRadius = 36f)),
            )
            Spacer(Modifier.height(8.dp))
            Text(text = date, fontSize = 24.sp, color = Color.White.copy(alpha = 0.66f))
            Spacer(Modifier.height(20.dp))
            Text(text = "未在播放", fontSize = 16.sp, color = Color.White.copy(alpha = 0.42f))
        }
    }
}

private fun formatNow(): String {
    val now = Date()
    val time = SimpleDateFormat("HH:mm", Locale.CHINA).format(now)
    val date = SimpleDateFormat("yyyy年M月d日 EEEE", Locale.CHINA).format(now)
    return "$time|$date"
}

/**
 * 黑胶经典：旋转黑胶唱片（带纹理与中心孔）+ 歌名歌手 + 主题色区分已播/未播歌词。
 */
@Composable
private fun ClassicVinylScreensaverScene(
    playback: PlaybackUiState,
    positionState: State<Long>,
    accentColor: Color,
    lyricStyle: String,
    screenWidth: Dp,
    screenHeight: Dp,
) {
    val song = playback.currentSong ?: return
    val coverState = rememberImageBitmap(song.coverUrl)
    val coverBitmap = coverState.value

    val infiniteTransition = rememberInfiniteTransition(label = "vinyl_screensaver_bg")
    val glowShift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(animation = tween(18_000, easing = LinearEasing)),
        label = "glow_shift",
    )
    val ringPulse by infiniteTransition.animateFloat(
        initialValue = 0.18f,
        targetValue = 0.46f,
        animationSpec = infiniteRepeatable(
            animation = tween(3_600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ring_pulse",
    )

    // 唱片旋转角：仅在播放时前进，暂停时定格
    var rotation by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(song.id, playback.isPlaying) {
        var lastNanos = 0L
        while (isActive) {
            val now = System.nanoTime()
            if (lastNanos != 0L && playback.isPlaying) {
                val dt = (now - lastNanos) / 1_000_000_000f
                rotation = (rotation + dt * 12.8f) % 360f
            }
            lastNanos = now
            delay(33)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF07090F),
                        Color(0xFF0D1220),
                        lerpColor(Color(0xFF07090F), accentColor, 0.28f),
                    ),
                    start = Offset.Zero,
                    end = Offset(screenWidth.value * 1.4f, screenHeight.value * 1.1f),
                ),
            ),
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    val shift = glowShift
                    translationX = -80.dp.toPx() + sin(shift * 2 * PI).toFloat() * 60.dp.toPx()
                    translationY = -120.dp.toPx() + shift * 60.dp.toPx()
                }
                .size(720.dp)
                .background(
                    Brush.radialGradient(listOf(accentColor.copy(alpha = 0.20f), Color.Transparent)),
                    CircleShape,
                ),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .graphicsLayer {
                    val shift = glowShift
                    translationX = 80.dp.toPx() - kotlin.math.cos(shift * 2 * PI).toFloat() * 50.dp.toPx()
                    translationY = 120.dp.toPx()
                }
                .size(820.dp)
                .background(
                    Brush.radialGradient(listOf(accentColor.copy(alpha = 0.14f), Color.Transparent)),
                    CircleShape,
                ),
        )

        val discDiameter = min(screenWidth.value * 0.27f, screenHeight.value * 0.52f).coerceIn(220f, 460f).dp
        val lyricsMaxHeight = (screenHeight * 0.68f).coerceAtMost(560.dp)

        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 34.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 左侧：黑胶唱片 + 歌名 + 进度
            Column(
                modifier = Modifier.weight(0.40f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(discDiameter + 56.dp)) {
                    Box(
                        modifier = Modifier
                            .size(discDiameter + 42.dp)
                            .graphicsLayer { alpha = (ringPulse / 0.46f).coerceIn(0f, 1f) }
                            .border(1.5.dp, accentColor.copy(alpha = 0.44f), CircleShape),
                    )
                    Box(
                        modifier = Modifier
                            .size(discDiameter + 20.dp)
                            .border(3.dp, accentColor.copy(alpha = 0.20f), CircleShape)
                            .background(accentColor.copy(alpha = 0.08f), CircleShape),
                    )
                    // 黑胶盘体与纹理
                    Canvas(modifier = Modifier.size(discDiameter)) {
                        val radius = size.minDimension / 2f
                        drawCircle(color = Color(0xFF0A0C11), radius = radius)
                        val grooveFractions = listOf(0.97f, 0.92f, 0.87f, 0.82f, 0.77f, 0.72f)
                        grooveFractions.forEachIndexed { index, f ->
                            drawCircle(
                                color = Color.White.copy(alpha = if (index % 2 == 0) 0.075f else 0.045f),
                                radius = radius * f,
                                style = Stroke(width = 1.2.dp.toPx()),
                            )
                        }
                        drawArc(
                            color = Color.White.copy(alpha = 0.07f),
                            startAngle = -50f,
                            sweepAngle = 70f,
                            useCenter = false,
                            topLeft = Offset(radius * 0.08f, radius * 0.08f),
                            size = Size(radius * 1.84f, radius * 1.84f),
                            style = Stroke(width = radius * 0.16f),
                        )
                    }
                    // 随唱片旋转的圆形封面与中心孔
                    val coverDiameter = discDiameter * 0.62f
                    Box(
                        modifier = Modifier
                            .size(coverDiameter)
                            .clip(CircleShape)
                            .graphicsLayer { rotationZ = rotation }
                            .background(
                                Brush.linearGradient(
                                    listOf(accentColor.copy(alpha = 0.55f), Color(0xFF161A26)),
                                ),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (coverBitmap != null) {
                            Image(
                                bitmap = coverBitmap,
                                contentDescription = song.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.fillMaxSize(0.42f),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF0B0E16))
                                .border(3.dp, accentColor.copy(alpha = 0.9f), CircleShape),
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    text = song.name,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = song.artist,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Medium,
                    color = lerpColor(accentColor, Color.White, 0.45f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))
                ScreensaverProgressLine(accentColor)
            }

            // 右侧：歌词（已播完主题色 / 当前逐字主题色 / 未播中性白）
            Column(
                modifier = Modifier.weight(0.60f).fillMaxHeight().padding(start = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier.size(9.dp).clip(CircleShape).background(accentColor),
                    )
                    Text(
                        text = if (playback.isPlaying) "正在播放" else "已暂停",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                    if (!playback.quality.isNullOrBlank()) {
                        Text(
                            text = "· ${playback.quality}",
                            fontSize = 17.sp,
                            color = accentColor,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (song.album.isNotBlank()) {
                        Text(
                            text = "· ${song.album}",
                            fontSize = 17.sp,
                            color = Color.White.copy(alpha = 0.42f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val lyricLines = playback.lyric?.lines.orEmpty()
                if (lyricLines.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = song.name,
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.85f),
                            style = LocalTextStyle.current.copy(shadow = Shadow(color = accentColor, blurRadius = 32f)),
                        )
                    }
                } else {
                    val listState = rememberLazyListState()
                    val currentIndex = playback.currentLineIndex
                    LaunchedEffect(currentIndex, lyricLines.size) {
                        if (currentIndex in lyricLines.indices) {
                            runCatching { listState.animateScrollToItem((currentIndex - 1).coerceAtLeast(0)) }
                        }
                    }
                    LazyColumn(
                        state = listState,
                        userScrollEnabled = false,
                        modifier = Modifier.fillMaxWidth().height(lyricsMaxHeight),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        itemsIndexed(lyricLines, key = { index, line -> "$index-${line.startMs}" }) { index, line ->
                            val active = index == currentIndex
                            val past = index < currentIndex
                            if (active) {
                                ScreensaverKaraokeLine(
                                    line = line,
                                    positionState = positionState,
                                    offsetMs = playback.lyricOffsetMs,
                                    accentColor = accentColor,
                                    highlightStyle = lyricStyle,
                                    fontSize = 44.sp,
                                    lineHeight = 58.sp,
                                )
                            } else {
                                val distance = abs(index - currentIndex)
                                val lineColor = if (past) {
                                    accentColor.copy(alpha = 0.62f)
                                } else {
                                    Color.White.copy(
                                        alpha = when {
                                            distance <= 1 -> 0.58f
                                            distance == 2 -> 0.34f
                                            else -> 0.20f
                                        },
                                    )
                                }
                                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp)) {
                                    Text(
                                        text = line.text,
                                        fontSize = 29.sp,
                                        lineHeight = 40.sp,
                                        color = lineColor,
                                    )
                                    if (!line.translation.isNullOrBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = line.translation.orEmpty(),
                                            fontSize = 19.sp,
                                            color = lineColor.copy(alpha = lineColor.alpha * 0.78f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 律动歌词：居中大号卡拉 OK 歌词随节拍律动，主题色标记已唱部分，背景光晕与均衡器频谱同步呼吸。
 */
@Composable
private fun RhythmScreensaverScene(
    playback: PlaybackUiState,
    positionState: State<Long>,
    accentColor: Color,
    screenWidth: Dp,
    screenHeight: Dp,
) {
    val song = playback.currentSong ?: return
    val lyricLines = playback.lyric?.lines.orEmpty()
    val currentIndex = playback.currentLineIndex
    val activeLine = lyricLines.getOrNull(currentIndex)
    val prevLine = lyricLines.getOrNull(currentIndex - 1)
    val nextLine = lyricLines.getOrNull(currentIndex + 1)

    val beatTransition = rememberInfiniteTransition(label = "rhythm_beat")
    val beat by beatTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 620, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "rhythm_beat_value",
    )
    val beatFactor = if (playback.isPlaying) beat else 0.15f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF060811),
                        lerpColor(Color(0xFF0B1020), accentColor, 0.34f),
                        Color(0xFF05070E),
                    ),
                    start = Offset.Zero,
                    end = Offset(screenWidth.value * 2f, screenHeight.value * 2f),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        // 节拍光环
        Box(
            modifier = Modifier
                .size(min(screenWidth.value * 0.56f, screenHeight.value * 0.56f).dp)
                .graphicsLayer {
                    val pulse = 0.92f + beatFactor * 0.14f
                    scaleX = pulse
                    scaleY = pulse
                    alpha = 0.35f + beatFactor * 0.35f
                }
                .background(
                    Brush.radialGradient(listOf(accentColor.copy(alpha = 0.34f), Color.Transparent)),
                    CircleShape,
                ),
        )

        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 44.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "${song.name} · ${song.artist}",
                fontSize = 22.sp,
                color = Color.White.copy(alpha = 0.62f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(24.dp))
            if (activeLine != null) {
                if (prevLine != null) {
                    // 上一行（已播放完）使用主题色标记
                    Text(
                        text = prevLine.text,
                        fontSize = 30.sp,
                        color = accentColor.copy(alpha = 0.60f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(14.dp))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = 1f + beatFactor * 0.028f
                            scaleY = 1f + beatFactor * 0.028f
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    ScreensaverKaraokeLine(
                        line = activeLine,
                        positionState = positionState,
                        offsetMs = playback.lyricOffsetMs,
                        accentColor = accentColor,
                        highlightStyle = LyricHighlightStyles.GRADIENT,
                        fontSize = 58.sp,
                        lineHeight = 74.sp,
                    )
                }
                if (nextLine != null) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = nextLine.text,
                        fontSize = 30.sp,
                        color = Color.White.copy(alpha = 0.30f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                Box(
                    modifier = Modifier.graphicsLayer {
                        scaleX = 1f + beatFactor * 0.03f
                        scaleY = 1f + beatFactor * 0.03f
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = song.name,
                        fontSize = 46.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        style = LocalTextStyle.current.copy(shadow = Shadow(color = accentColor, blurRadius = 36f)),
                    )
                }
            }
            Spacer(Modifier.height(30.dp))
            RhythmEqualizerBars(
                accentColor = accentColor,
                isPlaying = playback.isPlaying,
                modifier = Modifier.width(min(screenWidth.value * 0.48f, 560f).dp).height(68.dp),
            )
            Spacer(Modifier.height(18.dp))
            ScreensaverProgressLine(accentColor, modifier = Modifier.width(min(screenWidth.value * 0.48f, 560f).dp))
        }
    }
}

@Composable
private fun ScreensaverKaraokeLine(
    line: LyricLine,
    positionState: State<Long>,
    offsetMs: Long,
    accentColor: Color,
    highlightStyle: String,
    fontSize: TextUnit,
    lineHeight: TextUnit,
) {
    val position = positionState.value + offsetMs
    val annotated = buildLineProgressAnnotatedString(
        lineText = line.text,
        lineStartMs = line.startMs,
        lineEndMs = line.endMs,
        words = line.words,
        positionMs = position,
        sungColor = accentColor,
        pendingColor = Color.White.copy(alpha = 0.42f),
        sheenColor = lerpColor(accentColor, Color.White, 0.5f),
    )
    when (highlightStyle) {
        LyricHighlightStyles.PILL -> {
            val shape = RoundedCornerShape(22.dp)
            Column(
                modifier = Modifier
                    .clip(shape)
                    .background(accentColor.copy(alpha = 0.16f))
                    .border(1.5.dp, accentColor.copy(alpha = 0.48f), shape)
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = annotated,
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold,
                    lineHeight = lineHeight,
                    textAlign = TextAlign.Center,
                )
                if (!line.translation.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = line.translation.orEmpty(),
                        fontSize = 20.sp,
                        color = Color.White.copy(alpha = 0.80f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        LyricHighlightStyles.GLOW -> {
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = annotated,
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold,
                    lineHeight = lineHeight,
                    textAlign = TextAlign.Center,
                    style = LocalTextStyle.current.copy(shadow = Shadow(color = accentColor, blurRadius = 36f)),
                )
                if (!line.translation.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = line.translation.orEmpty(),
                        fontSize = 20.sp,
                        color = Color.White.copy(alpha = 0.78f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        else -> {
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = annotated,
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold,
                    lineHeight = lineHeight,
                    textAlign = TextAlign.Center,
                )
                if (!line.translation.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = line.translation.orEmpty(),
                        fontSize = 20.sp,
                        color = Color.White.copy(alpha = 0.78f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun RhythmEqualizerBars(
    accentColor: Color,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "rhythm_bars")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(animation = tween(durationMillis = 1_100, easing = LinearEasing)),
        label = "rhythm_bars_phase",
    )
    Canvas(modifier = modifier) {
        val barCount = 24
        val slot = size.width / barCount
        val barWidth = slot * 0.52f
        val p = phase
        for (i in 0 until barCount) {
            val wave1 = sin(p * 2.0 * PI + i * 0.62).toFloat()
            val wave2 = sin(p * 4.0 * PI + i * 1.31).toFloat()
            val energy = if (isPlaying) {
                (0.28f + abs(wave1) * 0.45f + abs(wave2) * 0.27f).coerceIn(0.08f, 1f)
            } else {
                0.14f
            }
            val barHeight = size.height * energy
            val left = i * slot + (slot - barWidth) / 2f
            drawRoundRect(
                color = accentColor.copy(alpha = 0.32f + energy * 0.58f),
                topLeft = Offset(left, (size.height - barHeight) / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

@Composable
private fun ScreensaverProgressLine(
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val position by rememberPositionMs()
    val duration by rememberDurationMs()
    val fraction = if (duration > 0L) (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f
    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.16f)),
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(fraction).height(4.dp).clip(RoundedCornerShape(50)).background(accentColor),
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = formatScreensaverTime(position), fontSize = 11.5.sp, color = Color.White.copy(alpha = 0.48f))
            Text(text = formatScreensaverTime(duration), fontSize = 11.5.sp, color = Color.White.copy(alpha = 0.48f))
        }
    }
}

private fun formatScreensaverTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}
