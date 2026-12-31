package com.muvocal.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muvocal.app.data.Song
import com.muvocal.app.playback.PlaybackCoordinator
import com.muvocal.app.playback.PlaybackUiState

/** 全屏播放器可选样式：现代（默认）、iPod 经典点击轮、Walkman 磁带机。 */
object PlayerStyles {
    const val DEFAULT = "default"
    const val IPOD = "ipod"
    const val WALKMAN = "walkman"

    fun normalize(style: String?): String = when (style) {
        IPOD, WALKMAN -> style
        else -> DEFAULT
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun formatPlayerTime(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}

private fun angleDegrees(offset: Offset, cx: Float, cy: Float): Float {
    return Math.toDegrees(kotlin.math.atan2((offset.y - cy).toDouble(), (offset.x - cx).toDouble())).toFloat()
}

// ============================ iPod 经典风格 ============================

@Composable
internal fun IpodPlayerContent(
    playback: PlaybackUiState,
    positionState: State<Long>,
    context: Context,
    onBack: () -> Unit,
    onOpenFullLyrics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val song = playback.currentSong ?: return
    val positionMs by positionState
    val durationMs = playback.durationMs.coerceAtLeast(0L)
    var scrubPositionMs by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(song.id) { scrubPositionMs = null }
    val effectivePositionMs = scrubPositionMs ?: positionMs
    val scrubbing = scrubPositionMs != null

    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val bodyTop = if (darkTheme) Color(0xFF2C2F36) else Color(0xFFF7F8FA)
    val bodyBottom = if (darkTheme) Color(0xFF17191E) else Color(0xFFD7DBE2)
    val bodyText = if (darkTheme) Color(0xFFF2F4F8) else Color(0xFF15171B)
    val wheelOuter = if (darkTheme) Color(0xFF3D414A) else Color(0xFFE7E9EE)
    val wheelInner = if (darkTheme) Color(0xFF23262C) else Color(0xFFFFFFFF)
    val wheelText = if (darkTheme) Color(0xFFD6DAE3) else Color(0xFF4A4F59)
    val screenBg = Color(0xFF0B0D11)
    val cardShape = RoundedCornerShape(44.dp)
    val cardBorder = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (darkTheme) 0.22f else 0.95f),
            Color.Black.copy(alpha = if (darkTheme) 0.30f else 0.12f),
        ),
    )

    val density = LocalDensity.current
    // 复古播放器为固定比例机身，忽略系统超大字体缩放，避免屏幕/磁带标签内容被裁切
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
        BoxWithConstraints(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            val landscape = maxWidth > maxHeight
            val pad = if (landscape) 20.dp else 16.dp
            val cardWidth = if (landscape) {
                minOf(maxWidth * 0.95f, 1280.dp)
            } else {
                minOf(maxWidth * 0.94f, 620.dp)
            }
            if (landscape) {
                val cardHeight = minOf(maxHeight * 0.90f, 700.dp)
                val innerHeight = (cardHeight - pad * 2).coerceAtLeast(200.dp)
                val wheelSize = minOf(innerHeight - 30.dp, cardWidth * 0.36f).coerceAtLeast(150.dp)
                Row(
                    modifier = Modifier
                        .width(cardWidth)
                        .height(cardHeight)
                        .clip(cardShape)
                        .background(Brush.verticalGradient(listOf(bodyTop, bodyBottom)))
                        .border(1.4.dp, cardBorder, cardShape)
                        .padding(horizontal = pad, vertical = pad),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    IpodScreen(
                        song = song,
                        playback = playback,
                        positionMs = effectivePositionMs,
                        durationMs = durationMs,
                        scrubbing = scrubbing,
                        background = screenBg,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        IpodClickWheel(
                            size = wheelSize,
                            outerColor = wheelOuter,
                            innerColor = wheelInner,
                            labelColor = wheelText,
                            isPlaying = playback.isPlaying,
                            isLoading = playback.isLoading,
                            positionMs = positionMs,
                            durationMs = durationMs,
                            onScrub = { target -> scrubPositionMs = target },
                            onScrubEnd = { target ->
                                scrubPositionMs = null
                                if (target != null) PlaybackCoordinator.seekTo(context, target)
                            },
                            onPlayPause = { PlaybackCoordinator.toggle(context) },
                            onPrevious = { PlaybackCoordinator.previous(context) },
                            onNext = { PlaybackCoordinator.next(context) },
                            onBack = onBack,
                            onLyrics = onOpenFullLyrics,
                        )
                        Spacer(Modifier.height(6.dp))
                        Icon(
                            imageVector = Icons.Default.RotateRight,
                            contentDescription = "转动转盘调节进度",
                            tint = bodyText.copy(alpha = 0.48f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            } else {
                val availHeight = (maxHeight - 16.dp).coerceAtLeast(300.dp)
                val innerWidth = cardWidth - pad * 2
                val screenHeight = (maxHeight * 0.37f).coerceIn(200.dp, 460.dp)
                val wheelSize = minOf(
                    innerWidth,
                    (availHeight - screenHeight - 130.dp).coerceAtLeast(180.dp),
                    470.dp,
                )
                Column(
                    modifier = Modifier
                        .width(cardWidth)
                        .clip(cardShape)
                        .background(Brush.verticalGradient(listOf(bodyTop, bodyBottom)))
                        .border(1.4.dp, cardBorder, cardShape)
                        .padding(horizontal = pad, vertical = pad),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    IpodScreen(
                        song = song,
                        playback = playback,
                        positionMs = effectivePositionMs,
                        durationMs = durationMs,
                        scrubbing = scrubbing,
                        background = screenBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(screenHeight),
                    )
                    Spacer(Modifier.height(18.dp))
                    IpodClickWheel(
                        size = wheelSize,
                        outerColor = wheelOuter,
                        innerColor = wheelInner,
                        labelColor = wheelText,
                        isPlaying = playback.isPlaying,
                        isLoading = playback.isLoading,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        onScrub = { target -> scrubPositionMs = target },
                        onScrubEnd = { target ->
                            scrubPositionMs = null
                            if (target != null) PlaybackCoordinator.seekTo(context, target)
                        },
                        onPlayPause = { PlaybackCoordinator.toggle(context) },
                        onPrevious = { PlaybackCoordinator.previous(context) },
                        onNext = { PlaybackCoordinator.next(context) },
                        onBack = onBack,
                        onLyrics = onOpenFullLyrics,
                    )
                    Spacer(Modifier.height(8.dp))
                    Icon(
                        imageVector = Icons.Default.RotateRight,
                        contentDescription = "转动转盘调节进度",
                        tint = bodyText.copy(alpha = 0.48f),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "MuVocal · iPod Classic",
                        fontSize = 11.sp,
                        letterSpacing = 1.sp,
                        color = bodyText.copy(alpha = 0.36f),
                    )
                }
            }
        }
    }
}

@Composable
private fun IpodScreen(
    song: Song,
    playback: PlaybackUiState,
    positionMs: Long,
    durationMs: Long,
    scrubbing: Boolean,
    background: Color,
    modifier: Modifier = Modifier,
) {
    val fraction = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val lyric = playback.currentLine?.takeIf { it.isNotBlank() }
    val screenShape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .clip(screenShape)
            .background(background)
            .border(1.dp, Color.White.copy(alpha = 0.14f), screenShape)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HyperCover(
                url = song.coverUrl,
                modifier = Modifier.size(84.dp),
                cornerRadius = 10.dp,
            )
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        scrubbing -> "SEEKING"
                        playback.isLoading -> "LOADING…"
                        playback.isPlaying -> "NOW PLAYING"
                        else -> "PAUSED"
                    },
                    fontSize = 11.sp,
                    letterSpacing = 1.4.sp,
                    color = if (scrubbing) Color(0xFF9EC5FF) else Color.White.copy(alpha = 0.52f),
                    maxLines = 1,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = song.name,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${song.artist} · ${song.album.ifBlank { "未知专辑" }}",
                    fontSize = 13.5.sp,
                    color = Color.White.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        IpodLyricsPanel(
            playback = playback,
            fallbackLine = lyric,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        )
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.18f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .background(Color.White),
            )
        }
        Spacer(Modifier.height(5.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatPlayerTime(positionMs),
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.72f),
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
            Text(
                text = "-${formatPlayerTime((durationMs - positionMs).coerceAtLeast(0L))}",
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.72f),
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun IpodLyricsPanel(
    playback: PlaybackUiState,
    fallbackLine: String?,
    modifier: Modifier = Modifier,
) {
    val lines = playback.lyric?.lines.orEmpty()
    val currentIndex = playback.currentLineIndex
    if (lines.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.CenterStart) {
            Text(
                text = fallbackLine ?: "暂无歌词",
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }
    BoxWithConstraints(modifier = modifier) {
        val visibleCount = (maxHeight / 34.dp).toInt().coerceIn(1, 9)
        val safeCurrent = if (currentIndex in lines.indices) currentIndex else 0
        val start = (safeCurrent - visibleCount / 2)
            .coerceIn(0, (lines.size - visibleCount).coerceAtLeast(0))
        val end = (start + visibleCount).coerceAtMost(lines.size)
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
        ) {
            for (i in start until end) {
                val line = lines[i]
                val isCurrent = i == currentIndex
                val isPast = i < currentIndex
                Text(
                    text = line.text.ifBlank { " " },
                    color = when {
                        isCurrent -> Color.White
                        isPast -> Color.White.copy(alpha = 0.50f)
                        else -> Color.White.copy(alpha = 0.30f)
                    },
                    fontSize = if (isCurrent) 17.sp else 14.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 20.sp,
                )
                if (isCurrent && !line.translation.isNullOrBlank()) {
                    Text(
                        text = line.translation.orEmpty(),
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 16.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun IpodClickWheel(
    size: Dp,
    outerColor: Color,
    innerColor: Color,
    labelColor: Color,
    isPlaying: Boolean,
    isLoading: Boolean,
    positionMs: Long,
    durationMs: Long,
    onScrub: (Long) -> Unit,
    onScrubEnd: (Long?) -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onLyrics: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val latestPosition by rememberUpdatedState(positionMs)
    val latestDuration by rememberUpdatedState(durationMs)
    val latestOnScrub by rememberUpdatedState(onScrub)
    val latestOnScrubEnd by rememberUpdatedState(onScrubEnd)
    Box(
        modifier = Modifier
            .size(size)
            .pointerInput(Unit) {
                val width = this.size.width.toFloat()
                val height = this.size.height.toFloat()
                val cx = width / 2f
                val cy = height / 2f
                var startPosition = 0L
                var lastAngle = 0f
                var accumulated = 0f
                detectDragGestures(
                    onDragStart = { offset ->
                        startPosition = latestPosition
                        lastAngle = angleDegrees(offset, cx, cy)
                        accumulated = 0f
                        latestOnScrub(startPosition)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val angle = angleDegrees(change.position, cx, cy)
                        var delta = angle - lastAngle
                        if (delta > 180f) delta -= 360f
                        if (delta < -180f) delta += 360f
                        lastAngle = angle
                        accumulated += delta
                        // 顺时针转动一整圈约前进 60 秒
                        val deltaMs = (accumulated / 360f * 60_000f).toLong()
                        val duration = latestDuration
                        var target = startPosition + deltaMs
                        target = if (duration > 0L) {
                            target.coerceIn(0L, duration)
                        } else {
                            target.coerceAtLeast(0L)
                        }
                        latestOnScrub(target)
                    },
                    onDragEnd = {
                        val duration = latestDuration
                        val deltaMs = (accumulated / 360f * 60_000f).toLong()
                        var target = startPosition + deltaMs
                        target = if (duration > 0L) {
                            target.coerceIn(0L, duration)
                        } else {
                            target.coerceAtLeast(0L)
                        }
                        latestOnScrubEnd(if (kotlin.math.abs(accumulated) >= 5f) target else null)
                    },
                    onDragCancel = {
                        latestOnScrubEnd(null)
                    },
                )
            }
            .pointerInput(Unit) {
                val width = this.size.width.toFloat()
                val height = this.size.height.toFloat()
                val cx = width / 2f
                val cy = height / 2f
                val outerRadius = minOf(width, height) / 2f
                val centerRadius = outerRadius * 0.40f
                detectTapGestures { offset ->
                    val dx = offset.x - cx
                    val dy = offset.y - cy
                    val dist = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    if (dist <= centerRadius) {
                        onPlayPause()
                    } else {
                        val angle = Math.toDegrees(kotlin.math.atan2(dy.toDouble(), dx.toDouble())).toFloat()
                        when {
                            angle >= -135f && angle < -45f -> onBack()
                            angle >= -45f && angle < 45f -> onNext()
                            angle >= 45f && angle < 135f -> onLyrics()
                            else -> onPrevious()
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = this.size.minDimension / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(outerColor, outerColor.copy(alpha = 0.82f)),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.16f),
                radius = radius,
                center = center,
                style = Stroke(width = 2.5.dp.toPx()),
            )
            drawCircle(color = innerColor, radius = radius * 0.40f, center = center)
            drawCircle(
                color = Color.Black.copy(alpha = 0.10f),
                radius = radius * 0.40f,
                center = center,
                style = Stroke(width = 2.dp.toPx()),
            )
            drawCircle(
                color = accent.copy(alpha = 0.22f),
                radius = radius * 0.40f - 4.dp.toPx(),
                center = center,
                style = Stroke(width = 1.5.dp.toPx()),
            )
        }
        Text(
            text = "MENU",
            color = labelColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = size * 0.075f),
        )
        Icon(
            imageVector = Icons.Default.SkipPrevious,
            contentDescription = "上一首",
            tint = labelColor,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = size * 0.10f)
                .size(size * 0.14f),
        )
        Icon(
            imageVector = Icons.Default.SkipNext,
            contentDescription = "下一首",
            tint = labelColor,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = size * 0.10f)
                .size(size * 0.14f),
        )
        Text(
            text = "歌词",
            color = labelColor,
            fontSize = 13.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = size * 0.08f),
        )
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(size * 0.18f),
                strokeWidth = 2.5.dp,
                color = accent,
            )
        } else {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = "播放/暂停",
                tint = labelColor,
                modifier = Modifier.size(size * 0.24f),
            )
        }
    }
}

// ============================ Walkman 磁带机风格 ============================

@Composable
internal fun WalkmanPlayerContent(
    playback: PlaybackUiState,
    positionState: State<Long>,
    context: Context,
    onOpenFullLyrics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val song = playback.currentSong ?: return
    val positionMs by positionState
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val bodyTop = if (darkTheme) Color(0xFF2E3138) else Color(0xFFF2F3F5)
    val bodyBottom = if (darkTheme) Color(0xFF17191D) else Color(0xFFC8CCD3)
    val bodyText = if (darkTheme) Color(0xFFEDEFF3) else Color(0xFF1A1C20)
    val keyTop = if (darkTheme) Color(0xFF3C4048) else Color(0xFFF8F9FB)
    val keyBottom = if (darkTheme) Color(0xFF25282E) else Color(0xFFDCE0E6)
    val walkmanOrange = Color(0xFFFF6A1A)
    val duration = playback.durationMs.coerceAtLeast(0L)
    val fraction = if (duration > 0L) (positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f

    // Walkman 界面永远横屏显示
    val activity = remember(context) { context.findActivity() }
    DisposableEffect(activity) {
        val previous = activity?.requestedOrientation
        if (activity != null) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        onDispose {
            if (activity != null && previous != null) {
                activity.requestedOrientation = previous
            }
        }
    }

    // 仅在播放时创建卷轴旋转动画，暂停时不驱动任何逐帧刷新
    val reelAngle = if (playback.isPlaying) {
        val infinite = rememberInfiniteTransition(label = "walkman_reels")
        val rotation by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "walkman_reel_angle",
        )
        rotation
    } else {
        0f
    }

    val cardShape = RoundedCornerShape(34.dp)
    val cardBorder = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (darkTheme) 0.26f else 0.95f),
            Color.Black.copy(alpha = if (darkTheme) 0.35f else 0.14f),
        ),
    )

    val density = LocalDensity.current
    // 磁带机为固定比例机身，忽略系统超大字体缩放，避免标签文字被裁切
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
        BoxWithConstraints(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            val cardWidth = minOf(maxWidth * 0.95f, 1180.dp)
            val cardHeight = minOf(maxHeight * 0.88f, 640.dp)
            Row(
                modifier = Modifier
                    .width(cardWidth)
                    .height(cardHeight)
                    .clip(cardShape)
                    .background(Brush.verticalGradient(listOf(bodyTop, bodyBottom)))
                    .border(1.4.dp, cardBorder, cardShape)
                    .padding(horizontal = 22.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                WalkmanCassette(
                    song = song,
                    reelAngle = reelAngle,
                    modifier = Modifier
                        .weight(1.15f)
                        .fillMaxHeight(),
                )
                Column(
                    modifier = Modifier
                        .weight(0.9f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    WalkmanBrandRow(playback = playback, bodyText = bodyText, accent = walkmanOrange)
                    WalkmanLyricsPanel(
                        playback = playback,
                        textColor = bodyText,
                        accent = walkmanOrange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                    WalkmanProgressRow(
                        positionMs = positionMs,
                        durationMs = duration,
                        fraction = fraction,
                        accent = walkmanOrange,
                        textColor = bodyText,
                    )
                    WalkmanTransportRow(
                        playback = playback,
                        context = context,
                        onOpenFullLyrics = onOpenFullLyrics,
                        keyTop = keyTop,
                        keyBottom = keyBottom,
                        bodyText = bodyText,
                        accent = walkmanOrange,
                    )
                }
            }
        }
    }
}

@Composable
private fun WalkmanBrandRow(
    playback: PlaybackUiState,
    bodyText: Color,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "WALKMAN",
                color = accent,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.8.sp,
                maxLines = 1,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "STEREO",
                color = bodyText.copy(alpha = 0.48f),
                fontSize = 10.sp,
                letterSpacing = 1.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(if (playback.isPlaying) accent else bodyText.copy(alpha = 0.28f)),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = when {
                    playback.isLoading -> "LOAD"
                    playback.isPlaying -> "PLAY"
                    else -> "PAUSE"
                },
                color = bodyText.copy(alpha = 0.66f),
                fontSize = 12.sp,
                letterSpacing = 1.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun WalkmanLyricsPanel(
    playback: PlaybackUiState,
    textColor: Color,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val lines = playback.lyric?.lines.orEmpty()
    val currentIndex = playback.currentLineIndex
    if (lines.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.CenterStart) {
            Text(
                text = playback.currentLine ?: "暂无歌词",
                color = textColor.copy(alpha = 0.55f),
                fontSize = 17.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }
    BoxWithConstraints(modifier = modifier) {
        val visibleCount = (maxHeight / 36.dp).toInt().coerceIn(1, 9)
        val safeCurrent = if (currentIndex in lines.indices) currentIndex else 0
        val start = (safeCurrent - visibleCount / 2)
            .coerceIn(0, (lines.size - visibleCount).coerceAtLeast(0))
        val end = (start + visibleCount).coerceAtMost(lines.size)
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
        ) {
            for (i in start until end) {
                val line = lines[i]
                val isCurrent = i == currentIndex
                val isPast = i < currentIndex
                Text(
                    text = line.text.ifBlank { " " },
                    color = when {
                        isCurrent -> accent
                        isPast -> textColor.copy(alpha = 0.62f)
                        else -> textColor.copy(alpha = 0.34f)
                    },
                    fontSize = if (isCurrent) 20.sp else 15.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 24.sp,
                )
                if (isCurrent && !line.translation.isNullOrBlank()) {
                    Text(
                        text = line.translation.orEmpty(),
                        color = textColor.copy(alpha = 0.52f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 18.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun WalkmanCassette(
    song: Song,
    reelAngle: Float,
    modifier: Modifier = Modifier,
) {
    val shell = Color(0xFF24272D)
    val labelColor = Color(0xFFF1EBDC)
    val labelText = Color(0xFF1D1F24)
    val accent = Color(0xFFFF6A1A)
    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF16181D), Color(0xFF07080A))))
            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(20.dp)),
    ) {
        val cardWidth = maxWidth
        val cardHeight = maxHeight
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // 磁带外壳
            drawRoundRect(
                color = shell,
                topLeft = Offset(8.dp.toPx(), 8.dp.toPx()),
                size = Size(w - 16.dp.toPx(), h - 16.dp.toPx()),
                cornerRadius = CornerRadius(16.dp.toPx()),
            )
            // 纸质标签
            val labelLeft = w * 0.13f
            val labelRight = w * 0.87f
            val labelTop = h * 0.08f
            val labelBottom = h * 0.54f
            drawRoundRect(
                color = labelColor,
                topLeft = Offset(labelLeft, labelTop),
                size = Size(labelRight - labelLeft, labelBottom - labelTop),
                cornerRadius = CornerRadius(8.dp.toPx()),
            )
            drawRect(
                color = accent,
                topLeft = Offset(labelLeft, labelTop),
                size = Size(7.dp.toPx(), labelBottom - labelTop),
            )
            // 双卷轴
            val reelY = h * 0.76f
            val reelRadius = h * 0.145f
            val centers = listOf(Offset(w * 0.32f, reelY), Offset(w * 0.68f, reelY))
            centers.forEach { center ->
                drawCircle(
                    color = Color(0xFF0B0C0F),
                    radius = reelRadius * 1.28f,
                    center = center,
                )
                drawCircle(color = Color(0xFFE9E4D8), radius = reelRadius, center = center)
                drawCircle(
                    color = Color(0xFF8E8A80),
                    radius = reelRadius * 0.82f,
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )
                rotate(degrees = reelAngle, pivot = center) {
                    repeat(6) { index ->
                        val rad = Math.toRadians((index * 60).toDouble())
                        val dx = kotlin.math.cos(rad).toFloat()
                        val dy = kotlin.math.sin(rad).toFloat()
                        drawLine(
                            color = Color(0xFF3A3C42),
                            start = center,
                            end = Offset(
                                center.x + dx * reelRadius * 0.78f,
                                center.y + dy * reelRadius * 0.78f,
                            ),
                            strokeWidth = 3.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
                drawCircle(color = Color(0xFF2A2C31), radius = reelRadius * 0.28f, center = center)
                drawCircle(color = Color(0xFFE9E4D8), radius = reelRadius * 0.12f, center = center)
            }
            // 磁带窗玻璃反光
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.12f),
                        Color.Transparent,
                        Color.White.copy(alpha = 0.05f),
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(w, h),
                ),
                size = Size(w, h),
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(
                    top = cardHeight * 0.125f,
                    start = cardWidth * 0.18f,
                    end = cardWidth * 0.15f,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "SIDE A",
                fontSize = 9.sp,
                letterSpacing = 1.4.sp,
                color = labelText.copy(alpha = 0.55f),
                maxLines = 1,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Start,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = song.name,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = labelText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text(
                text = song.artist,
                fontSize = 13.sp,
                color = labelText.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun WalkmanProgressRow(
    positionMs: Long,
    durationMs: Long,
    fraction: Float,
    accent: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(50))
                .background(textColor.copy(alpha = 0.18f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .background(accent),
            )
        }
        Spacer(Modifier.height(7.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatPlayerTime(positionMs),
                fontSize = 14.sp,
                color = textColor.copy(alpha = 0.78f),
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
            Text(
                text = "TAPE COUNTER",
                fontSize = 10.sp,
                letterSpacing = 1.2.sp,
                color = textColor.copy(alpha = 0.40f),
                maxLines = 1,
            )
            Text(
                text = formatPlayerTime(durationMs),
                fontSize = 14.sp,
                color = textColor.copy(alpha = 0.78f),
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun WalkmanTransportRow(
    playback: PlaybackUiState,
    context: Context,
    onOpenFullLyrics: () -> Unit,
    keyTop: Color,
    keyBottom: Color,
    bodyText: Color,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        WalkmanKey(
            modifier = Modifier.weight(1f),
            icon = Icons.Default.SkipPrevious,
            contentDescription = "上一首",
            onClick = { PlaybackCoordinator.previous(context) },
            keyTop = keyTop,
            keyBottom = keyBottom,
            tint = bodyText,
            accent = accent,
        )
        WalkmanKey(
            modifier = Modifier.weight(1.3f),
            icon = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
            contentDescription = "播放/暂停",
            onClick = { PlaybackCoordinator.toggle(context) },
            keyTop = keyTop,
            keyBottom = keyBottom,
            tint = bodyText,
            accent = accent,
            highlighted = true,
            loading = playback.isLoading,
        )
        WalkmanKey(
            modifier = Modifier.weight(1f),
            icon = Icons.Default.SkipNext,
            contentDescription = "下一首",
            onClick = { PlaybackCoordinator.next(context) },
            keyTop = keyTop,
            keyBottom = keyBottom,
            tint = bodyText,
            accent = accent,
        )
        WalkmanKey(
            modifier = Modifier.weight(1f),
            text = "歌词",
            contentDescription = "歌词",
            onClick = onOpenFullLyrics,
            keyTop = keyTop,
            keyBottom = keyBottom,
            tint = bodyText,
            accent = accent,
        )
    }
}

@Composable
private fun WalkmanKey(
    modifier: Modifier,
    keyTop: Color,
    keyBottom: Color,
    tint: Color,
    accent: Color,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    text: String? = null,
    contentDescription: String? = null,
    highlighted: Boolean = false,
    loading: Boolean = false,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .height(60.dp)
            .clip(shape)
            .background(
                if (highlighted) {
                    Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.78f)))
                } else {
                    Brush.verticalGradient(listOf(keyTop, keyBottom))
                },
            )
            .border(1.dp, Color.Black.copy(alpha = 0.16f), shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val contentTint = if (highlighted) Color.White else tint
        when {
            loading && highlighted -> CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.5.dp,
                color = Color.White,
            )
            icon != null -> Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = contentTint,
                modifier = Modifier.size(28.dp),
            )
            else -> Text(
                text = text.orEmpty(),
                color = contentTint,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
