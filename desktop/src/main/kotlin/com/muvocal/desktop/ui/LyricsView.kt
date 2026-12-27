package com.muvocal.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muvocal.app.lyrics.LyricDoc

/**
 * 歌词列表：仅当前行与逐字进度随 150ms 进度刷新，其余行保持稳定（对齐 Android 端渲染优化）。
 */
@Composable
fun LyricsView(
    lyric: LyricDoc?,
    currentLineIndex: Int,
    positionMs: State<Long>,
    offsetMs: Long,
    highlightStyle: String,
    fontScale: Float,
    showTranslation: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    emptyHint: String = "暂无歌词",
) {
    if (lyric == null || lyric.lines.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = emptyHint,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        return
    }
    val listState = rememberLazyListState()
    val baseFont = (if (compact) 15.sp else 22.sp) * fontScale
    val lineSpacing = if (compact) 12.dp else 22.dp

    LaunchedEffect(currentLineIndex, lyric) {
        if (currentLineIndex >= 0) {
            val target = (currentLineIndex - 2).coerceAtLeast(0)
            runCatching { listState.animateScrollToItem(target) }
        } else {
            runCatching { listState.scrollToItem(0) }
        }
    }

    val lines = lyric.lines
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = if (compact) 8.dp else 24.dp, horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(lineSpacing),
    ) {
        itemsIndexed(lines) { index, line ->
            val isCurrent = index == currentLineIndex
            val isPast = index < currentLineIndex
            val translationVisible = showTranslation && !line.translation.isNullOrBlank()
            val sung = MaterialTheme.colorScheme.primary
            val pending = MaterialTheme.colorScheme.onSurfaceVariant

            val lineClickModifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(enabled = line.startMs > 0L) {
                    onSeek((line.startMs - offsetMs).coerceAtLeast(0L))
                }

            if (isCurrent) {
                Column(
                    modifier = lineClickModifier.padding(
                        horizontal = if (highlightStyle == LyricHighlightStyles.PILL) 12.dp else 4.dp,
                        vertical = if (highlightStyle == LyricHighlightStyles.PILL) 8.dp else 2.dp,
                    ),
                    horizontalAlignment = if (compact) Alignment.Start else Alignment.CenterHorizontally,
                ) {
                    // 仅当前行订阅高频进度，逐字渐变成色。
                    val livePosition by positionMs
                    val adjusted = livePosition + offsetMs
                    if (highlightStyle == LyricHighlightStyles.PILL) {
                        val onPill = MaterialTheme.colorScheme.onPrimary
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = buildLineProgressAnnotatedString(
                                    lineText = line.text,
                                    lineStartMs = line.startMs,
                                    lineEndMs = line.endMs,
                                    words = line.words,
                                    positionMs = adjusted,
                                    sungColor = onPill,
                                    pendingColor = onPill.copy(alpha = 0.62f),
                                    sheenColor = onPill,
                                ),
                                fontSize = baseFont,
                                lineHeight = baseFont * 1.35f,
                                fontWeight = FontWeight.Bold,
                                textAlign = if (compact) TextAlign.Start else TextAlign.Center,
                            )
                        }
                    } else {
                        val glow = highlightStyle == LyricHighlightStyles.GLOW
                        Text(
                            text = buildLineProgressAnnotatedString(
                                lineText = line.text,
                                lineStartMs = line.startMs,
                                lineEndMs = line.endMs,
                                words = line.words,
                                positionMs = adjusted,
                                sungColor = sung,
                                pendingColor = pending.copy(alpha = 0.72f),
                            ),
                            fontSize = baseFont,
                            lineHeight = baseFont * 1.35f,
                            fontWeight = FontWeight.Bold,
                            textAlign = if (compact) TextAlign.Start else TextAlign.Center,
                            style = if (glow) {
                                TextStyle(shadow = Shadow(color = sung.copy(alpha = 0.65f), blurRadius = 18f))
                            } else {
                                TextStyle.Default
                            },
                        )
                    }
                    if (translationVisible) {
                        Text(
                            text = line.translation.orEmpty(),
                            fontSize = baseFont * 0.68f,
                            lineHeight = baseFont * 0.95f,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f),
                            fontWeight = FontWeight.Medium,
                            textAlign = if (compact) TextAlign.Start else TextAlign.Center,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            } else {
                Column(
                    modifier = lineClickModifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalAlignment = if (compact) Alignment.Start else Alignment.CenterHorizontally,
                ) {
                    // 已播放完的歌词行使用主题色标记，未播放的行保持中性灰，形成区分
                    Text(
                        text = line.text.ifBlank { "♪" },
                        fontSize = baseFont,
                        lineHeight = baseFont * 1.35f,
                        fontWeight = FontWeight.Medium,
                        color = if (isPast) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.74f)
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        },
                        textAlign = if (compact) TextAlign.Start else TextAlign.Center,
                    )
                    if (translationVisible) {
                        Text(
                            text = line.translation.orEmpty(),
                            fontSize = baseFont * 0.68f,
                            lineHeight = baseFont * 0.95f,
                            color = if (isPast) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.56f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                            },
                            textAlign = if (compact) TextAlign.Start else TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/** 桌面歌词悬浮窗使用的单行/双行歌词组件。 */
@Composable
fun DesktopLyricsContent(
    lyric: LyricDoc?,
    currentLineIndex: Int,
    positionMs: State<Long>,
    offsetMs: Long,
    fontSize: Float,
    highlightStyle: String,
    showTranslation: Boolean,
    showNextLine: Boolean = true,
) {
    val lines = lyric?.lines.orEmpty()
    val current = lines.getOrNull(currentLineIndex)
    val next = lines.getOrNull(currentLineIndex + 1)
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (current == null) {
            Text(
                text = "暂无歌词",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.6f),
            )
            return@Column
        }
        val livePosition by positionMs
        val adjusted = livePosition + offsetMs
        val sung = accentForLyricsWindow()
        val pending = Color.White.copy(alpha = 0.55f)
        Text(
            text = buildLineProgressAnnotatedString(
                lineText = current.text,
                lineStartMs = current.startMs,
                lineEndMs = current.endMs,
                words = current.words,
                positionMs = adjusted,
                sungColor = sung,
                pendingColor = pending,
            ),
            fontSize = fontSize.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            lineHeight = (fontSize * 1.3f).sp,
            style = if (highlightStyle == LyricHighlightStyles.GLOW) {
                TextStyle(shadow = Shadow(color = sung.copy(alpha = 0.7f), blurRadius = 22f))
            } else {
                TextStyle.Default
            },
        )
        if (showTranslation && !current.translation.isNullOrBlank()) {
            Text(
                text = current.translation.orEmpty(),
                fontSize = (fontSize * 0.62f).sp,
                color = Color.White.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (showNextLine && next != null && next.text.isNotBlank()) {
            Text(
                text = next.text,
                fontSize = (fontSize * 0.72f).sp,
                color = Color.White.copy(alpha = 0.62f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun accentForLyricsWindow(): Color = MaterialTheme.colorScheme.primary
