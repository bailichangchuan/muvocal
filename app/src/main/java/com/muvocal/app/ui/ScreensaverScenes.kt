package com.muvocal.app.ui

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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.muvocal.app.R
import com.muvocal.app.lyrics.LyricLine
import com.muvocal.app.playback.PlaybackUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/**
 * 屏保场景：黑胶经典 / 音乐壁纸 / 律动歌词 / 留声机。
 */
object ScreensaverScenes {
    const val CLASSIC = "classic"
    const val WALLPAPER = "wallpaper"
    const val RHYTHM = "rhythm"
    const val GRAMOPHONE = "gramophone"

    val ALL = listOf(CLASSIC, WALLPAPER, RHYTHM, GRAMOPHONE)

    fun normalize(value: String?): String = if (value != null && value in ALL) value else CLASSIC

    fun label(value: String?): String = when (normalize(value)) {
        WALLPAPER -> "音乐壁纸"
        RHYTHM -> "律动歌词"
        GRAMOPHONE -> "留声机"
        else -> "黑胶经典"
    }

    fun next(value: String?): String {
        val current = normalize(value)
        return ALL[(ALL.indexOf(current) + 1) % ALL.size]
    }
}

/**
 * 对播放进度做平滑插值，仅更新内部 State，不触发场景整体重组。
 */
@Composable
internal fun rememberSmoothPositionState(positionState: State<Long>): State<Long> {
    val smooth = remember { mutableLongStateOf(positionState.value) }
    LaunchedEffect(positionState) {
        snapshotFlow { positionState.value }.collectLatest { target ->
            if (abs(target - smooth.longValue) > 2000L) {
                smooth.longValue = target
            } else {
                repeat(6) {
                    smooth.longValue += ((target - smooth.longValue) * 0.45f).toLong()
                    delay(20)
                }
                smooth.longValue = target
            }
        }
    }
    return smooth
}

/**
 * 屏保通用卡拉 OK 歌词文本：只有该文本自身订阅平滑进度。
 */
internal fun screensaverLengthScale(text: String): Float = when {
    text.length >= 44 -> 0.74f
    text.length >= 32 -> 0.84f
    text.length >= 22 -> 0.92f
    else -> 1f
}

@Composable
internal fun ScreensaverKaraokeText(
    line: LyricLine,
    smoothPositionState: State<Long>,
    lyricOffsetMs: Long,
    accentColor: Color,
    fontSize: TextUnit = 36.sp,
    lineHeight: TextUnit = 50.sp,
    centered: Boolean = false,
    pendingAlpha: Float = 0.32f,
) {
    val lyricPosition = smoothPositionState.value + lyricOffsetMs
    // 长句按字数等比收敛字号与行高，减少换行层数并保证整句完整显示
    val lengthScale = screensaverLengthScale(line.text)
    val effectiveFontSize = fontSize * lengthScale
    val effectiveLineHeight = lineHeight * lengthScale
    val karaoke = remember(
        line.text,
        line.words,
        line.startMs,
        line.endMs,
        lyricPosition,
        accentColor,
        pendingAlpha,
    ) {
        buildLineProgressAnnotatedString(
            lineText = line.text,
            lineStartMs = line.startMs,
            lineEndMs = line.endMs,
            words = line.words,
            positionMs = lyricPosition,
            sungColor = Color.White,
            pendingColor = Color.White.copy(alpha = pendingAlpha),
            sheenColor = accentColor,
        )
    }
    Text(
        text = karaoke,
        fontSize = effectiveFontSize,
        fontWeight = FontWeight.Bold,
        lineHeight = effectiveLineHeight,
        softWrap = true,
        maxLines = Int.MAX_VALUE,
        overflow = TextOverflow.Clip,
        textAlign = if (centered) TextAlign.Center else TextAlign.Start,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * 音乐壁纸：全屏虚化封面 + 悬浮封面卡片 + 歌名渐入 + 当前歌词。
 */
@Composable
internal fun MusicWallpaperScene(
    playback: PlaybackUiState,
    positionState: State<Long>,
    accentColor: Color,
    screenWidth: Dp,
    screenHeight: Dp,
) {
    val song = playback.currentSong ?: return
    val coverSize = min(screenWidth.value * 0.28f, screenHeight.value * 0.30f).coerceIn(120f, 240f).dp
    val lyricLines = playback.lyric?.lines.orEmpty()

    Box(modifier = Modifier.fillMaxSize()) {
        if (!song.coverUrl.isNullOrBlank()) {
            AsyncImage(
                model = song.coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.22f
                        scaleY = 1.22f
                        alpha = 0.72f
                    }
                    .blur(32.dp),
            )
        }
        // 深色渐变遮罩，保证文字可读
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xB805070C),
                            Color(0x990A0D16),
                            Color(0xF205070C),
                        ),
                    ),
                ),
        )
        // 主题色氛围光
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(0.78f)
                .fillMaxHeight(0.46f)
                .background(
                    Brush.radialGradient(
                        listOf(accentColor.copy(alpha = 0.26f), Color.Transparent),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(start = 36.dp, end = 36.dp, top = 20.dp, bottom = 116.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(coverSize + 44.dp)
                        .background(
                            Brush.radialGradient(
                                listOf(accentColor.copy(alpha = 0.36f), Color.Transparent),
                            ),
                            CircleShape,
                        ),
                )
                Box(
                    modifier = Modifier
                        .size(coverSize)
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color(0xFF141824)),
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
                            modifier = Modifier
                                .fillMaxSize(0.40f)
                                .align(Alignment.Center),
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            TvLetterRevealText(
                text = song.name,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                accentColor = accentColor,
                maxLines = 1,
            )
            Spacer(Modifier.height(6.dp))
            TvLetterRevealText(
                text = song.artist,
                fontSize = 19.sp,
                fontWeight = FontWeight.Medium,
                color = lerpColor(accentColor, Color.White, 0.5f),
                accentColor = accentColor,
                maxLines = 1,
                cycleOffsetMs = 1_200L,
            )
            Spacer(Modifier.height(14.dp))
            if (lyricLines.isNotEmpty()) {
                // 音乐壁纸专属卡拉 OK：无底块，左右两端交错双行字幕
                WallpaperAlternatingKtvSubtitle(
                    lines = lyricLines,
                    currentIndex = playback.currentLineIndex,
                    positionState = positionState,
                    lyricOffsetMs = playback.lyricOffsetMs,
                    accentColor = accentColor,
                    fontSize = 32.sp,
                    modifier = Modifier.fillMaxWidth(0.94f),
                )
            } else {
                Text(
                    text = song.name,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                    style = LocalTextStyle.current.copy(
                        shadow = Shadow(color = accentColor, blurRadius = 30f),
                    ),
                )
            }
        }
    }
}

/**
 * 律动歌词：居中大号卡拉 OK 歌词随节拍律动，背景光晕与均衡器频谱同步呼吸。
 */
@Composable
internal fun RhythmLyricScene(
    playback: PlaybackUiState,
    positionState: State<Long>,
    accentColor: Color,
    screenWidth: Dp,
    screenHeight: Dp,
) {
    val song = playback.currentSong ?: return
    val smoothPos = rememberSmoothPositionState(positionState)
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
        // 节拍光环：动画值只在 graphicsLayer 读取，避免整页重组
        Box(
            modifier = Modifier
                .size(min(screenWidth.value * 0.56f, screenHeight.value * 0.56f).dp)
                .graphicsLayer {
                    val pulse = 0.92f + beat * 0.14f
                    scaleX = pulse
                    scaleY = pulse
                    alpha = 0.35f + beat * 0.35f
                }
                .background(
                    Brush.radialGradient(
                        listOf(accentColor.copy(alpha = 0.34f), Color.Transparent),
                    ),
                    CircleShape,
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(start = 36.dp, end = 36.dp, top = 24.dp, bottom = 116.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "${song.name} · ${song.artist}",
                fontSize = 17.sp,
                color = Color.White.copy(alpha = 0.62f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(16.dp))
            if (activeLine != null) {
                if (prevLine != null) {
                    Text(
                        text = prevLine.text,
                        fontSize = 20.sp,
                        lineHeight = 28.sp,
                        color = Color.White.copy(alpha = 0.38f),
                        softWrap = true,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(0.90f),
                    )
                    Spacer(Modifier.height(10.dp))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = 1f + beat * 0.028f
                            scaleY = 1f + beat * 0.028f
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    ScreensaverKaraokeText(
                        line = activeLine,
                        smoothPositionState = smoothPos,
                        lyricOffsetMs = playback.lyricOffsetMs,
                        accentColor = accentColor,
                        fontSize = 40.sp,
                        lineHeight = 54.sp,
                        centered = true,
                    )
                }
                if (!activeLine.translation.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = activeLine.translation.orEmpty(),
                        fontSize = 20.sp,
                        lineHeight = 28.sp,
                        color = Color.White.copy(alpha = 0.72f),
                        softWrap = true,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(0.90f),
                    )
                }
                if (nextLine != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = nextLine.text,
                        fontSize = 20.sp,
                        lineHeight = 28.sp,
                        color = Color.White.copy(alpha = 0.32f),
                        softWrap = true,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(0.90f),
                    )
                }
            } else {
                Box(
                    modifier = Modifier.graphicsLayer {
                        scaleX = 1f + beat * 0.03f
                        scaleY = 1f + beat * 0.03f
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = song.name,
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        style = LocalTextStyle.current.copy(
                            shadow = Shadow(color = accentColor, blurRadius = 36f),
                        ),
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            RhythmEqualizerBars(
                accentColor = accentColor,
                isPlaying = playback.isPlaying,
                modifier = Modifier
                    .width(min(screenWidth.value * 0.46f, 340f).dp)
                    .height(44.dp),
            )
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
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_100, easing = LinearEasing),
        ),
        label = "rhythm_bars_phase",
    )
    Canvas(modifier = modifier) {
        val barCount = 24
        val slot = size.width / barCount
        val barWidth = slot * 0.52f
        val p = phase
        for (i in 0 until barCount) {
            val wave1 = sin(p * 2.0 * Math.PI + i * 0.62).toFloat()
            val wave2 = sin(p * 4.0 * Math.PI + i * 1.31).toFloat()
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

/**
 * 留声机：真实留声机图片 + 暖色氛围光 + 歌名/歌手/歌词（不强制展示歌曲封面）。
 */
@Composable
internal fun GramophoneScene(
    playback: PlaybackUiState,
    positionState: State<Long>,
    accentColor: Color,
    screenWidth: Dp,
    screenHeight: Dp,
) {
    val song = playback.currentSong ?: return
    val smoothPos = rememberSmoothPositionState(positionState)
    val lyricLines = playback.lyric?.lines.orEmpty()
    val activeLine = lyricLines.getOrNull(playback.currentLineIndex)
    val brass = lerpColor(Color(0xFFE0A85C), accentColor, 0.25f)

    val transition = rememberInfiniteTransition(label = "gramophone")
    val kenBurns by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.055f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9_000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "gramophone_zoom",
    )
    val glowPulse by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "gramophone_glow",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFF140E09),
                        Color(0xFF241710),
                        lerpColor(Color(0xFF1A110B), accentColor, 0.16f),
                    ),
                    start = Offset.Zero,
                    end = Offset(screenWidth.value * 2f, screenHeight.value * 2f),
                ),
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(start = 36.dp, end = 36.dp, top = 24.dp, bottom = 116.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
        Box(
            modifier = Modifier
                .weight(0.46f)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            val imageSize = min(screenWidth.value * 0.38f, screenHeight.value * 0.68f)
                .coerceIn(160f, 480f)
                .dp
            Box(
                modifier = Modifier
                    .size(imageSize)
                    .clip(RoundedCornerShape(32.dp))
                    .border(1.5.dp, brass.copy(alpha = 0.55f), RoundedCornerShape(32.dp)),
            ) {
                // 真实留声机图片素材：缓慢推拉 + 暖色呼吸光，不再用图形拼接，也不强制展示歌曲封面
                Image(
                    painter = painterResource(R.drawable.gramophone_hero),
                    contentDescription = "留声机",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val zoom = kenBurns
                            scaleX = zoom
                            scaleY = zoom
                        },
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.Transparent,
                                    Color(0x66000000),
                                ),
                            ),
                        ),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = glowPulse * 0.55f }
                        .background(
                            Brush.radialGradient(
                                colors = listOf(accentColor.copy(alpha = 0.22f), Color.Transparent),
                            ),
                        ),
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(0.54f)
                .fillMaxHeight()
                .padding(start = 26.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "留声机",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = brass.copy(alpha = 0.9f),
            )
            Spacer(Modifier.height(10.dp))
            TvLetterRevealText(
                text = song.name,
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFFFF2DC),
                accentColor = brass,
                maxLines = 2,
            )
            Spacer(Modifier.height(8.dp))
            TvLetterRevealText(
                text = song.artist,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFFE8C9A0),
                accentColor = brass,
                maxLines = 1,
                cycleOffsetMs = 1_400L,
            )
            Spacer(Modifier.height(22.dp))
            if (activeLine != null) {
                ScreensaverKaraokeText(
                    line = activeLine,
                    smoothPositionState = smoothPos,
                    lyricOffsetMs = playback.lyricOffsetMs,
                    accentColor = brass,
                    fontSize = 32.sp,
                    lineHeight = 44.sp,
                )
                if (!activeLine.translation.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = activeLine.translation.orEmpty(),
                        fontSize = 19.sp,
                        lineHeight = 26.sp,
                        color = Color(0xFFFFE6C4).copy(alpha = 0.75f),
                        softWrap = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Text(
                    text = song.name,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFFFF2DC),
                    style = LocalTextStyle.current.copy(
                        shadow = Shadow(color = brass, blurRadius = 28f),
                    ),
                )
            }
        }
    }
}
}

/**
 * 计算左右交错字幕两个槽位各自显示的歌词下标（-1 表示该槽留空）。
 * 规则：当前句所在槽位保持不变，另一个槽位显示当前句的下一句，形成单句向前滚动。
 */
internal fun ktvSlotIndices(currentIndex: Int, lineCount: Int): Pair<Int, Int> {
    if (lineCount <= 0) return Pair(-1, -1)
    val cur = currentIndex.coerceIn(0, lineCount - 1)
    val next = if (cur + 1 < lineCount) cur + 1 else -1
    return if (cur % 2 == 0) Pair(cur, next) else Pair(next, cur)
}

/**
 * 音乐壁纸专属卡拉 OK 双行交错字幕（无背景底块）：
 * - 第一行靠屏幕左端展示，第二行靠屏幕右端展示。
 * - 左侧播放完成后进入右侧：右侧当前句保持不切换，左侧替换为右侧歌词的下一句；进入左侧时同理右侧替换为左侧的下一句。
 * - 每行按各自时间戳与播放进度逐字从左到右依次高亮（未唱白色黑边 → 唱到主题色黑边）。
 */
@Composable
internal fun WallpaperAlternatingKtvSubtitle(
    lines: List<LyricLine>,
    currentIndex: Int,
    positionState: State<Long>,
    lyricOffsetMs: Long,
    accentColor: Color,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 32.sp,
) {
    if (lines.isEmpty()) return
    val smoothPosition = rememberSmoothPositionState(positionState)
    val (leftIdx, rightIdx) = ktvSlotIndices(currentIndex, lines.size)
    val leftLine = if (leftIdx >= 0) lines[leftIdx] else null
    val rightLine = if (rightIdx >= 0) lines[rightIdx] else null

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 44.dp),
        ) {
            OutlinedKtvLineText(
                line = leftLine,
                nextLineStartMs = if (leftIdx >= 0) lines.getOrNull(leftIdx + 1)?.startMs else null,
                smoothPositionState = smoothPosition,
                lyricOffsetMs = lyricOffsetMs,
                accentColor = accentColor,
                fontSize = fontSize,
                textAlign = TextAlign.Left,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 44.dp),
        ) {
            OutlinedKtvLineText(
                line = rightLine,
                nextLineStartMs = if (rightIdx >= 0) lines.getOrNull(rightIdx + 1)?.startMs else null,
                smoothPositionState = smoothPosition,
                lyricOffsetMs = lyricOffsetMs,
                accentColor = accentColor,
                fontSize = fontSize,
                textAlign = TextAlign.Right,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun OutlinedKtvLineText(
    line: LyricLine?,
    nextLineStartMs: Long?,
    smoothPositionState: State<Long>,
    lyricOffsetMs: Long,
    accentColor: Color,
    fontSize: TextUnit,
    textAlign: TextAlign,
    modifier: Modifier = Modifier,
) {
    val lyricPosition = smoothPositionState.value + lyricOffsetMs
    val lineText = line?.text.orEmpty()
    val scale = screensaverLengthScale(lineText)
    val effectiveSize = fontSize * scale
    val effectiveLineHeight = (fontSize.value * scale * 1.35f).sp
    val strokePx = with(LocalDensity.current) { 2.2.dp.toPx() }
    val lineStartMs = line?.startMs ?: 0L
    val lineEndMs = line?.endMs ?: 0L
    val effectiveEndMs = (nextLineStartMs ?: lineEndMs).let { end ->
        if (end > lineStartMs) end else lineEndMs
    }.coerceAtLeast(lineStartMs + 600L)
    val sungColor = accentColor
    val pendingColor = Color.White
    val text: AnnotatedString = remember(
        lineText,
        line?.words,
        lineStartMs,
        effectiveEndMs,
        lyricPosition,
        sungColor,
    ) {
        buildKtvWipeAnnotatedString(
            lineText = lineText,
            lineStartMs = lineStartMs,
            lineEndMs = effectiveEndMs,
            words = line?.words.orEmpty(),
            positionMs = lyricPosition,
            sungColor = sungColor,
            pendingColor = pendingColor,
        )
    }
    val outlineStyle = remember(strokePx) {
        TextStyle(drawStyle = Stroke(width = strokePx, join = StrokeJoin.Round))
    }
    Box(modifier = modifier) {
        Text(
            text = lineText,
            fontSize = effectiveSize,
            fontWeight = FontWeight.Bold,
            lineHeight = effectiveLineHeight,
            color = Color(0xEB000000),
            textAlign = textAlign,
            softWrap = true,
            maxLines = 2,
            overflow = TextOverflow.Clip,
            style = outlineStyle,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = text,
            fontSize = effectiveSize,
            fontWeight = FontWeight.Bold,
            lineHeight = effectiveLineHeight,
            textAlign = textAlign,
            softWrap = true,
            maxLines = 2,
            overflow = TextOverflow.Clip,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

