package com.muvocal.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.muvocal.app.lyrics.LyricLine
import com.muvocal.app.playback.PlaybackCoordinator
import com.muvocal.app.playback.PlaybackUiState
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/**
 * 墨水屏静态屏保：纯黑底纯白字，仅显示当前歌曲与当前歌词/译文，无动画、无渐变。
 * 轻触屏幕或按任意遥控器键退出。
 */
@Composable
private fun EinkStaticScreensaver(onDismiss: () -> Unit) {
    val playback by rememberStablePlayback()
    val song = playback.currentSong ?: return
    BackHandler { onDismiss() }
    DisposableEffect(Unit) {
        val previousForceLight = forceLightSystemBars
        forceLightSystemBars = true
        tvScreensaverVisibleForRemote = true
        tvScreensaverControlsAction = null
        onDispose {
            forceLightSystemBars = previousForceLight
            tvScreensaverVisibleForRemote = false
            tvScreensaverControlsAction = null
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    onDismiss()
                    true
                } else {
                    false
                }
            }
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .safeDrawingPadding()
                .padding(horizontal = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "MuVocal",
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.72f),
                letterSpacing = 2.sp,
            )
            Spacer(Modifier.height(26.dp))
            Text(
                text = song.name,
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = song.artist,
                fontSize = 18.sp,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(38.dp))
            val activeLine = playback.lyric?.lines?.getOrNull(playback.currentLineIndex)
            Text(
                text = activeLine?.text ?: "暂无歌词",
                fontSize = 24.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
                textAlign = TextAlign.Center,
                lineHeight = 34.sp,
            )
            val translation = activeLine?.translation
            if (!translation.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = translation,
                    fontSize = 18.sp,
                    color = Color.White.copy(alpha = 0.86f),
                    textAlign = TextAlign.Center,
                    lineHeight = 26.sp,
                )
            }
            Spacer(Modifier.height(38.dp))
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "退出屏保",
                tint = Color.White.copy(alpha = 0.62f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * 音乐屏保（手机 / 平板 / 电视通用）：
 * 支持黑胶经典、音乐壁纸、律动歌词、留声机四种场景。
 * 遥控器：左右切歌、OK 暂停/继续、上下切换场景、返回退出；触屏：点击画面显示/隐藏控制栏。
 */
@Composable
fun TvScreensaverScreen(
    accentColor: Color,
    initialHighlightStyle: String,
    initialScene: String = ScreensaverScenes.CLASSIC,
    onDismiss: () -> Unit,
    onSceneChange: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    // 墨水屏模式使用静态黑白屏保，不运行任何旋转/律动/推拉动画
    if (LocalEinkMode.current) {
        EinkStaticScreensaver(onDismiss = onDismiss)
        return
    }
    val playback by rememberStablePlayback()
    val positionState = rememberPositionMs()
    val song = playback.currentSong ?: return
    var style by remember {
        mutableStateOf(
            if (initialHighlightStyle in LyricHighlightStyles.ALL) initialHighlightStyle else LyricHighlightStyles.GRADIENT,
        )
    }
    var scene by remember { mutableStateOf(ScreensaverScenes.normalize(initialScene)) }
    var controlsVisible by remember { mutableStateOf(true) }
    var controlsTick by remember { mutableIntStateOf(0) }

    fun showControls() {
        controlsVisible = true
        controlsTick++
    }

    fun switchScene() {
        val next = ScreensaverScenes.next(scene)
        scene = next
        onSceneChange?.invoke(next)
        showControls()
    }

    LaunchedEffect(controlsTick) {
        if (!controlsVisible) return@LaunchedEffect
        delay(5_000L)
        controlsVisible = false
    }

    BackHandler { onDismiss() }

    val focusRequester = remember { FocusRequester() }
    val rootView = LocalView.current
    var rootHasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        repeat(30) {
            if (rootHasFocus) return@LaunchedEffect
            runCatching {
                rootView.isFocusableInTouchMode = true
                rootView.requestFocus()
                focusRequester.requestFocus()
            }
            delay(80)
        }
    }

    DisposableEffect(Unit) {
        val previousForceLight = forceLightSystemBars
        forceLightSystemBars = true
        tvScreensaverVisibleForRemote = true
        tvScreensaverControlsAction = { showControls() }
        onDispose {
            forceLightSystemBars = previousForceLight
            tvScreensaverVisibleForRemote = false
            tvScreensaverControlsAction = null
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF07090F))
            .onFocusEvent { focusState -> rootHasFocus = focusState.hasFocus }
            .focusRequester(focusRequester)
            .onPreviewKeyEvent { event ->
                val handledKey = event.key == Key.DirectionLeft || event.key == Key.DirectionRight ||
                    event.key == Key.DirectionUp || event.key == Key.DirectionDown ||
                    event.key == Key.DirectionCenter || event.key == Key.Enter ||
                    event.key == Key.Spacebar || event.key == Key.Back || event.key == Key.Escape
                if (!handledKey) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.DirectionLeft -> PlaybackCoordinator.previous(context)
                        Key.DirectionRight -> PlaybackCoordinator.next(context)
                        Key.DirectionCenter, Key.Enter, Key.Spacebar -> PlaybackCoordinator.toggle(context)
                        Key.DirectionUp, Key.DirectionDown -> switchScene()
                        Key.Back, Key.Escape -> onDismiss()
                        else -> Unit
                    }
                    showControls()
                }
                true
            }
            .focusable()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        controlsVisible = !controlsVisible
                        if (controlsVisible) controlsTick++
                    },
                )
            },
    ) {
        // 场景背景延伸到状态栏/小白条后方；各场景仅对前景歌词与封面应用安全区，
        // 避免背景在安全区边缘断开形成黑色横条。
        Box(modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val screenWidth = maxWidth
                val screenHeight = maxHeight
                when (scene) {
            ScreensaverScenes.WALLPAPER -> MusicWallpaperScene(
                playback = playback,
                positionState = positionState,
                accentColor = accentColor,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
            )
            ScreensaverScenes.RHYTHM -> RhythmLyricScene(
                playback = playback,
                positionState = positionState,
                accentColor = accentColor,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
            )
            ScreensaverScenes.GRAMOPHONE -> GramophoneScene(
                playback = playback,
                positionState = positionState,
                accentColor = accentColor,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
            )
            else -> ClassicVinylScene(
                playback = playback,
                positionState = positionState,
                accentColor = accentColor,
                style = style,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
            )
                }
            }
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(animationSpec = tween(260)),
            exit = fadeOut(animationSpec = tween(520)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
            ScreensaverControlBar(
                accentColor = accentColor,
                scene = scene,
                playback = playback,
                positionState = positionState,
                onPrevious = {
                    PlaybackCoordinator.previous(context)
                    showControls()
                },
                onTogglePlay = {
                    PlaybackCoordinator.toggle(context)
                    showControls()
                },
                onNext = {
                    PlaybackCoordinator.next(context)
                    showControls()
                },
                onSwitchScene = { switchScene() },
                onDismiss = onDismiss,
            )
        }
    }
}

/**
 * 黑胶经典场景：旋转圆形黑胶封面 + 字母渐入 + 多种歌词高亮。
 */
@Composable
private fun ClassicVinylScene(
    playback: PlaybackUiState,
    positionState: State<Long>,
    accentColor: Color,
    style: String,
    screenWidth: Dp,
    screenHeight: Dp,
) {
    val song = playback.currentSong ?: return
    val smoothPosState = rememberSmoothPositionState(positionState)

    val infiniteTransition = rememberInfiniteTransition(label = "screensaver_bg")
    val glowShift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(animation = tween(18_000, easing = LinearEasing)),
        label = "glow_shift",
    )
    val ringPulse by infiniteTransition.animateFloat(
        initialValue = 0.16f,
        targetValue = 0.44f,
        animationSpec = infiniteRepeatable(
            animation = tween(3_600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ring_pulse",
    )
    val coverRotation by rememberInfiniteTransition(label = "vinyl").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(animation = tween(28_000, easing = LinearEasing)),
        label = "vinyl_rotation",
    )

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
                    end = Offset(1400f, 900f),
                ),
            ),
    ) {
        // 氛围光晕背景：动画值只在 graphicsLayer 内读取，避免每帧重组整页
        Box(
            modifier = Modifier
                .graphicsLayer {
                    val shift = glowShift
                    translationX = -80.dp.toPx() + sin(shift * 2 * Math.PI).toFloat() * 60.dp.toPx()
                    translationY = -120.dp.toPx() + shift * 60.dp.toPx()
                }
                .size(720.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(accentColor.copy(alpha = 0.20f), Color.Transparent),
                    ),
                    CircleShape,
                ),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .graphicsLayer {
                    val shift = glowShift
                    translationX = 80.dp.toPx() - kotlin.math.cos(shift * 2 * Math.PI).toFloat() * 50.dp.toPx()
                    translationY = 120.dp.toPx()
                }
                .size(820.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(accentColor.copy(alpha = 0.14f), Color.Transparent),
                    ),
                    CircleShape,
                ),
        )

        val coverDiameter = min(screenWidth.value * 0.24f, screenHeight.value * 0.44f).coerceIn(150f, 290f).dp

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 48.dp, end = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 左侧：圆形黑胶封面 + 渐入文字（保留安全区，避免系统栏遮挡）
            Column(
                modifier = Modifier
                    .weight(0.36f)
                    .fillMaxHeight()
                    .safeDrawingPadding()
                    .padding(top = 24.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(coverDiameter + 56.dp)) {
                    Box(
                        modifier = Modifier
                            .size(coverDiameter + 40.dp)
                            .graphicsLayer { alpha = (ringPulse / 0.44f).coerceIn(0f, 1f) }
                            .border(1.5.dp, accentColor.copy(alpha = 0.44f), CircleShape),
                    )
                    Box(
                        modifier = Modifier
                            .size(coverDiameter + 20.dp)
                            .border(3.dp, accentColor.copy(alpha = 0.20f), CircleShape)
                            .background(accentColor.copy(alpha = 0.08f), CircleShape),
                    )
                    Box(
                        modifier = Modifier
                            .size(coverDiameter)
                            .clip(CircleShape),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { rotationZ = coverRotation }
                                .background(
                                    Brush.linearGradient(
                                        listOf(accentColor.copy(alpha = 0.55f), Color(0xFF161A26)),
                                    ),
                                ),
                        ) {
                            if (!song.coverUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = song.coverUrl,
                                    contentDescription = song.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.MusicNote,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.fillMaxSize(0.42f).align(Alignment.Center),
                                )
                            }
                        }
                        // 黑胶中心孔
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF0B0E16))
                                .border(3.dp, accentColor.copy(alpha = 0.9f), CircleShape),
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
                TvLetterRevealText(
                    text = song.name,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    accentColor = accentColor,
                    maxLines = 2,
                )
                Spacer(Modifier.height(8.dp))
                TvLetterRevealText(
                    text = song.artist,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = lerpColor(accentColor, Color.White, 0.45f),
                    accentColor = accentColor,
                    maxLines = 2,
                    cycleOffsetMs = 1_600L,
                )
            }

            // 右侧：整行窗口展示歌词，占满整个屏幕高度，不为底部控制栏预留空间
            Column(
                modifier = Modifier
                    .weight(0.64f)
                    .fillMaxHeight()
                    .padding(start = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Top),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(accentColor),
                    )
                    Text(
                        text = if (playback.isPlaying) "正在播放" else "已暂停",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                    if (!playback.quality.isNullOrBlank()) {
                        Text(
                            text = "· ${playback.quality}",
                            fontSize = 15.sp,
                            color = accentColor,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                val lyricLines = playback.lyric?.lines.orEmpty()
                if (lyricLines.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = song.name,
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.85f),
                            style = LocalTextStyle.current.copy(
                                shadow = Shadow(color = accentColor, blurRadius = 32f),
                            ),
                        )
                    }
                } else {
                    val activeIndex = playback.currentLineIndex.coerceIn(0, lyricLines.lastIndex)
                    WholeLyricsWindow(
                        lines = lyricLines,
                        currentIndex = activeIndex,
                        spacing = 10.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) { index, line, active ->
                        val distance = abs(index - activeIndex)
                        val scale = screensaverLengthScale(line.text)
                        val inactiveColor = Color.White.copy(
                            alpha = when {
                                distance <= 1 -> 0.62f
                                distance == 2 -> 0.46f
                                else -> 0.32f
                            },
                        )
                        val lineShape = RoundedCornerShape(22.dp)
                        when {
                            active && style == LyricHighlightStyles.PILL -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(lineShape)
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(
                                                    accentColor.copy(alpha = 0.42f),
                                                    accentColor.copy(alpha = 0.16f),
                                                ),
                                            ),
                                        )
                                        .border(1.5.dp, accentColor.copy(alpha = 0.55f), lineShape)
                                        .padding(horizontal = 20.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = line.text,
                                        fontSize = 30.sp * scale,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        lineHeight = 42.sp * scale,
                                        softWrap = true,
                                    )
                                    if (!line.translation.isNullOrBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = line.translation.orEmpty(),
                                            fontSize = 19.sp,
                                            lineHeight = 26.sp,
                                            color = Color.White.copy(alpha = 0.80f),
                                            softWrap = true,
                                        )
                                    }
                                }
                            }
                            active && style == LyricHighlightStyles.GLOW -> {
                                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp)) {
                                    Text(
                                        text = line.text,
                                        fontSize = 32.sp * scale,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        lineHeight = 44.sp * scale,
                                        softWrap = true,
                                        style = LocalTextStyle.current.copy(
                                            shadow = Shadow(
                                                color = accentColor,
                                                offset = Offset.Zero,
                                                blurRadius = 34f,
                                            ),
                                        ),
                                    )
                                    if (!line.translation.isNullOrBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = line.translation.orEmpty(),
                                            fontSize = 19.sp,
                                            lineHeight = 26.sp,
                                            color = Color.White.copy(alpha = 0.78f),
                                            softWrap = true,
                                        )
                                    }
                                }
                            }
                            active -> {
                                ScreensaverKaraokeLine(
                                    line = line,
                                    smoothPositionState = smoothPosState,
                                    lyricOffsetMs = playback.lyricOffsetMs,
                                    accentColor = accentColor,
                                )
                            }
                            else -> {
                                Text(
                                    text = line.text,
                                    fontSize = 20.sp * scale,
                                    fontWeight = FontWeight.Normal,
                                    color = inactiveColor,
                                    lineHeight = 27.sp * scale,
                                    softWrap = true,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 屏保控制栏：上一首 / 暂停播放 / 下一首、场景切换、退出、进度与遥控器提示。
 */
@Composable
private fun ScreensaverControlBar(
    accentColor: Color,
    scene: String,
    playback: PlaybackUiState,
    positionState: State<Long>,
    onPrevious: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onSwitchScene: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = Color(0xD90B0E16),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f))
                        .clickable(onClick = onSwitchScene)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Wallpaper,
                        contentDescription = "切换屏保样式",
                        tint = accentColor,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = ScreensaverScenes.label(scene),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
                Spacer(Modifier.weight(1f))
                ScreensaverCircleButton(
                    icon = Icons.Default.SkipPrevious,
                    description = "上一首",
                    onClick = onPrevious,
                )
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                        .clickable(onClick = onTogglePlay),
                    contentAlignment = Alignment.Center,
                ) {
                    if (playback.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                    } else {
                        Icon(
                            imageVector = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (playback.isPlaying) "暂停" else "播放",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
                ScreensaverCircleButton(
                    icon = Icons.Default.SkipNext,
                    description = "下一首",
                    onClick = onNext,
                )
                Spacer(Modifier.weight(1f))
                ScreensaverCircleButton(
                    icon = Icons.Default.Close,
                    description = "退出屏保",
                    onClick = onDismiss,
                )
            }
            Spacer(Modifier.height(10.dp))
            ScreensaverProgressLine(
                positionState = positionState,
                durationMs = playback.durationMs,
                accentColor = accentColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
            )
        }
    }
}

@Composable
private fun ScreensaverCircleButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = Color.White,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun ScreensaverProgressLine(
    positionState: State<Long>,
    durationMs: Long,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val duration = durationMs.coerceAtLeast(1L)
    Canvas(modifier = modifier) {
        val radius = size.height / 2f
        drawRoundRect(
            color = Color.White.copy(alpha = 0.18f),
            size = size,
            cornerRadius = CornerRadius(radius, radius),
        )
        val fraction = (positionState.value.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        if (fraction > 0f) {
            drawRoundRect(
                color = accentColor,
                size = Size(size.width * fraction, size.height),
                cornerRadius = CornerRadius(radius, radius),
            )
        }
    }
}

/**
 * 在固定高度内按实测行高贪心填充尽可能多的完整歌词行：
 * 以当前句为中心向上下两侧平衡扩展，某侧到达边界或放不下时自动向另一侧补足，绝不放置半行。
 */
@Composable
private fun WholeLyricsWindow(
    lines: List<LyricLine>,
    currentIndex: Int,
    spacing: Dp,
    modifier: Modifier = Modifier,
    content: @Composable (index: Int, line: LyricLine, active: Boolean) -> Unit,
) {
    if (lines.isEmpty()) return
    SubcomposeLayout(modifier = modifier.clipToBounds()) { constraints ->
        val maxW = constraints.maxWidth
        val maxH = constraints.maxHeight
        val gapPx = spacing.roundToPx()
        val active = currentIndex.coerceIn(0, lines.lastIndex)
        val itemConstraints = Constraints(maxWidth = maxW)
        val measuredCache = HashMap<Int, Placeable>()

        fun measureAt(index: Int): Placeable = measuredCache.getOrPut(index) {
            subcompose(index) { content(index, lines[index], index == active) }
                .first()
                .measure(itemConstraints)
        }

        val activeMeasured = measureAt(active)
        val above = ArrayList<Placeable>()
        val below = ArrayList<Placeable>()
        var nextAbove = active - 1
        var nextBelow = active + 1
        var usedHeight = activeMeasured.height
        var count = 1

        while (count < 80) {
            val aboveM = if (nextAbove >= 0) measureAt(nextAbove) else null
            val belowM = if (nextBelow <= lines.lastIndex) measureAt(nextBelow) else null
            val extraGap = gapPx
            val canAbove = aboveM != null && usedHeight + extraGap + aboveM.height <= maxH
            val canBelow = belowM != null && usedHeight + extraGap + belowM.height <= maxH
            if (!canAbove && !canBelow) break
            val chooseAbove = when {
                !canBelow -> true
                !canAbove -> false
                else -> above.size <= below.size
            }
            if (chooseAbove) {
                usedHeight += extraGap + aboveM!!.height
                above.add(aboveM)
                nextAbove--
            } else {
                usedHeight += extraGap + belowM!!.height
                below.add(belowM)
                nextBelow++
            }
            count++
        }

        val aboveHeightPx = above.sumOf { it.height } + gapPx * above.size
        val layoutHeight = maxH
        // 当前播放句中心锚定在歌词区域顶端向下 1/3 处；上方超出部分允许负偏移并由 clipToBounds 裁剪
        val topY = layoutHeight / 3 - aboveHeightPx - activeMeasured.height / 2

        val ordered = ArrayList<Placeable>()
        for (i in above.size - 1 downTo 0) ordered.add(above[i])
        ordered.add(activeMeasured)
        ordered.addAll(below)
        var endY = topY + ordered.sumOf { it.height } + gapPx * (ordered.size - 1).coerceAtLeast(0)
        // 上方负偏移后若底部出现空缺，继续向下补足歌词行直至铺满底部
        var extraCount = 0
        while (endY < layoutHeight && nextBelow <= lines.lastIndex && extraCount < 40) {
            val nextM = measureAt(nextBelow)
            nextBelow++
            extraCount++
            ordered.add(nextM)
            endY += nextM.height + gapPx
        }

        layout(maxW, layoutHeight) {
            var y = topY
            ordered.forEach { measurable ->
                measurable.place(x = 0, y = y)
                y += measurable.height + gapPx
            }
        }
    }
}

@Composable
private fun ScreensaverKaraokeLine(
    line: LyricLine,
    smoothPositionState: State<Long>,
    lyricOffsetMs: Long,
    accentColor: Color,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp)) {
        ScreensaverKaraokeText(
            line = line,
            smoothPositionState = smoothPositionState,
            lyricOffsetMs = lyricOffsetMs,
            accentColor = accentColor,
            fontSize = 32.sp,
            lineHeight = 44.sp,
        )
        if (!line.translation.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = line.translation.orEmpty(),
                fontSize = 19.sp,
                lineHeight = 26.sp,
                color = Color.White.copy(alpha = 0.72f),
                softWrap = true,
            )
        }
    }
}

/**
 * 字母 / 汉字逐个渐入文字：揭示 → 停留 → 淡出循环，支持多行自动换行。
 */
@Composable
fun TvLetterRevealText(
    text: String,
    fontSize: TextUnit,
    fontWeight: FontWeight,
    color: Color,
    accentColor: Color,
    maxLines: Int = 1,
    cycleOffsetMs: Long = 0L,
) {
    val cycleLength = 15_000L
    val revealDuration = (text.length.coerceAtLeast(1) * 95L + 500L).coerceAtMost(4_200L)
    val holdEndMs = revealDuration + 9_000L

    var elapsedMs by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(text) {
        val start = System.currentTimeMillis()
        while (true) {
            elapsedMs = ((System.currentTimeMillis() - start) % cycleLength).toFloat()
            delay(45)
        }
    }

    val localMs = ((elapsedMs.toLong() - cycleOffsetMs) % cycleLength + cycleLength) % cycleLength
    val revealProgress = (localMs / revealDuration.toFloat()).coerceIn(0f, 1f)
    val fadeFactor = when {
        localMs < holdEndMs -> 1f
        else -> (1f - (localMs - holdEndMs) / 1_400f).coerceIn(0f, 1f)
    }
    val effectiveElapsed = localMs

    val animatedText: AnnotatedString = remember(text, effectiveElapsed.toInt(), color, accentColor, maxLines) {
        buildAnnotatedString {
            val total = text.length.coerceAtLeast(1)
            for (index in text.indices) {
                val charLocal = ((revealProgress * (total + 3f)) - index).coerceIn(0f, 1f)
                val smooth = charLocal * charLocal * (3f - 2f * charLocal)
                val alpha = (smooth * fadeFactor).coerceIn(0f, 1f)
                val baseColor = if (charLocal in 0.05f..0.95f) {
                    lerpColor(accentColor, color, smooth)
                } else {
                    color
                }
                withStyle(SpanStyle(color = baseColor.copy(alpha = baseColor.alpha * alpha))) {
                    append(text[index])
                }
            }
        }
    }

    Text(
        text = animatedText,
        fontSize = fontSize,
        fontWeight = fontWeight,
        maxLines = maxLines,
        textAlign = TextAlign.Center,
        lineHeight = (fontSize.value * 1.25f).sp,
        modifier = Modifier.fillMaxWidth(),
    )
}
