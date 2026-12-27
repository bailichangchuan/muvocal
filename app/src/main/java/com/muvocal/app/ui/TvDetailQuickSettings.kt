package com.muvocal.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * TV 歌曲详情页快捷设置面板：歌词样式/字号、深浅色、封面主题色、占满高度、屏保一键直达。
 */
@Composable
fun TvDetailQuickSettings(
    state: AppUiState,
    viewModel: AppViewModel,
    onClose: () -> Unit,
    onStartScreensaver: () -> Unit,
    onOpenFullSettings: () -> Unit,
) {
    val cardFocusRequester = remember { FocusRequester() }
    var cardHasFocus by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        repeat(30) {
            if (cardHasFocus) return@LaunchedEffect
            runCatching { cardFocusRequester.requestFocus() }
            delay(70)
        }
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f))
                .pointerInput(Unit) { detectTapGestures { onClose() } },
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth(0.80f)
                .widthIn(max = 700.dp)
                .heightIn(max = maxHeight * 0.94f),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = androidx.compose.foundation.BorderStroke(
                1.5.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.38f),
            ),
        ) {
            Column(
                modifier = Modifier
                    .onFocusEvent { focusState -> cardHasFocus = focusState.hasFocus }
                    .focusRequester(cardFocusRequester)
                    .focusGroup()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 26.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "页面快捷设置",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.background)
                            .tvFocusable(shape = CircleShape, onClick = onClose),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "关闭快捷设置",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                QuickSettingSectionLabel("歌词高亮样式")
                HyperSegmentedControl(
                    options = listOf(
                        "渐变扫色" to LyricHighlightStyles.GRADIENT,
                        "柔光胶囊" to LyricHighlightStyles.PILL,
                        "霓虹发光" to LyricHighlightStyles.GLOW,
                    ),
                    selected = state.lyricHighlightStyle,
                    onSelect = { viewModel.setLyricHighlightStyle(it as String) },
                    tvFocus = true,
                )

                QuickSettingSectionLabel("外观模式")
                HyperSegmentedControl(
                    options = listOf(
                        "跟随系统" to "system",
                        "浅色模式" to "light",
                        "深色模式" to "dark",
                    ),
                    selected = state.darkModeMode,
                    onSelect = { viewModel.setDarkModeMode(it as String) },
                    tvFocus = true,
                )

                QuickSettingSectionLabel("主题色")
                val swatchRows = THEME_COLOR_PRESETS.chunked(4)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    swatchRows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowItems.forEach { (key, label, color) ->
                                ThemeSwatchChip(
                                    label = label,
                                    swatchColor = color,
                                    selected = state.themeColorMode == key,
                                    onClick = { viewModel.setThemeColorMode(key) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(4 - rowItems.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }

                QuickSettingSectionLabel("歌词字号")
                HyperSegmentedControl(
                    options = listOf(
                        "紧凑 85%" to 0.85f,
                        "标准 100%" to 1.0f,
                        "大号 120%" to 1.2f,
                        "超大 140%" to 1.4f,
                    ),
                    selected = state.lyricFontScale,
                    onSelect = { viewModel.setLyricFontScale(it as Float) },
                    tvFocus = true,
                )

                QuickSettingSectionLabel("歌词与队列面板高度")
                HyperSegmentedControl(
                    options = listOf(
                        "占满页面" to true,
                        "宽松边距" to false,
                    ),
                    selected = state.tvFullHeightPanel,
                    onSelect = { viewModel.setTvFullHeightPanel(it as Boolean) },
                    tvFocus = true,
                )

                QuickSettingSectionLabel("屏保样式")
                HyperSegmentedControl(
                    options = listOf(
                        "黑胶" to ScreensaverScenes.CLASSIC,
                        "壁纸" to ScreensaverScenes.WALLPAPER,
                        "律动" to ScreensaverScenes.RHYTHM,
                        "留声机" to ScreensaverScenes.GRAMOPHONE,
                    ),
                    selected = state.screensaverScene,
                    onSelect = { viewModel.setScreensaverScene(it as String) },
                    tvFocus = true,
                )

                QuickSettingSectionLabel("空闲自动进入屏保")
                HyperSegmentedControl(
                    options = listOf(
                        "关闭" to 0,
                        "3 分钟" to 3,
                        "5 分钟" to 5,
                        "10 分钟" to 10,
                    ),
                    selected = state.tvScreensaverTimeoutMin,
                    onSelect = { viewModel.setTvScreensaverTimeoutMin(it as Int) },
                    tvFocus = true,
                )

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HyperPillButton(
                        text = "立即进入屏保",
                        icon = Icons.Default.PlayCircle,
                        primary = true,
                        tvFocus = true,
                        onClick = onStartScreensaver,
                        modifier = Modifier.weight(1f),
                    )
                    HyperPillButton(
                        text = "完整设置页",
                        icon = Icons.Default.Settings,
                        tvFocus = true,
                        onClick = onOpenFullSettings,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickSettingSectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp, start = 2.dp),
    )
}

@Composable
fun ThemeSwatchChip(
    label: String,
    swatchColor: Color?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tvFocus: Boolean = true,
) {
    val shape = RoundedCornerShape(50)
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background
    val dotBrush: Brush = if (swatchColor != null) {
        Brush.linearGradient(listOf(swatchColor, swatchColor))
    } else {
        Brush.linearGradient(listOf(HyperBlue, HyperPink, XiaomiOrange, HyperGreen))
    }

    val interactionMod = if (tvFocus) {
        Modifier.tvFocusable(shape = shape, onClick = onClick)
    } else {
        Modifier.clickable(onClick = onClick)
    }
    Row(
        modifier = modifier
            .background(bg, shape)
            .then(interactionMod)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = shape,
            )
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(dotBrush),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}
