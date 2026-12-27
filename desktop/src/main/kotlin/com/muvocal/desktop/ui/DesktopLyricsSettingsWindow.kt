package com.muvocal.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.muvocal.desktop.playback.PlaybackCoordinator
import kotlin.math.roundToInt

/**
 * 桌面歌词设置窗口：由桌面歌词窗右上角「设置」按钮打开，可实时调整字号、不透明度、显示内容、
 * 高亮样式、繁简转换、歌词偏移、锁定穿透与窗口位置。
 */
@Composable
fun DesktopLyricsSettingsWindow(viewModel: DesktopAppViewModel) {
    val state by viewModel.state.collectAsState()
    val playback by PlaybackCoordinator.state.collectAsState()
    val windowState = rememberWindowState(
        width = 460.dp,
        height = 680.dp,
        position = WindowPosition(Alignment.Center),
    )

    Window(
        onCloseRequest = { viewModel.closeDesktopLyricsSettings() },
        state = windowState,
        title = "桌面歌词设置",
        icon = painterResource("images/logo.png"),
        resizable = false,
        alwaysOnTop = true,
    ) {
        MuVocalTheme(darkTheme = true) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "桌面歌词设置",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )

                // 字号
                var fontScale by remember { mutableStateOf(state.desktopLyricsFontScale) }
                LaunchedEffect(state.desktopLyricsFontScale) { fontScale = state.desktopLyricsFontScale }
                SettingsCard(
                    title = "字号",
                    subtitle = "${(fontScale * 100).roundToInt()}%",
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HyperPillButton(text = "A−", onClick = { viewModel.setDesktopLyricsFontScale(state.desktopLyricsFontScale - 0.1f) })
                        Slider(
                            value = fontScale,
                            onValueChange = { fontScale = it },
                            onValueChangeFinished = { viewModel.setDesktopLyricsFontScale(fontScale) },
                            valueRange = 0.6f..2.0f,
                            steps = 13,
                            modifier = Modifier.weight(1f),
                        )
                        HyperPillButton(text = "A+", onClick = { viewModel.setDesktopLyricsFontScale(state.desktopLyricsFontScale + 0.1f) })
                    }
                }

                // 不透明度
                var opacity by remember { mutableStateOf(state.desktopLyricsOpacity) }
                LaunchedEffect(state.desktopLyricsOpacity) { opacity = state.desktopLyricsOpacity }
                SettingsCard(
                    title = "不透明度",
                    subtitle = "${(opacity * 100).roundToInt()}%",
                ) {
                    Slider(
                        value = opacity,
                        onValueChange = { opacity = it },
                        onValueChangeFinished = { viewModel.setDesktopLyricsOpacity(opacity) },
                        valueRange = 0.25f..1.0f,
                        steps = 14,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // 显示内容与窗口行为
                SettingsCard(title = "显示内容与窗口行为") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        CompactSwitchRow(
                            label = "显示译文",
                            checked = state.desktopLyricsShowTranslation,
                            onCheckedChange = { viewModel.setDesktopLyricsShowTranslation(it) },
                        )
                        CompactSwitchRow(
                            label = "显示下一行",
                            checked = state.desktopLyricsShowNextLine,
                            onCheckedChange = { viewModel.setDesktopLyricsShowNextLine(it) },
                        )
                        CompactSwitchRow(
                            label = "总在最前",
                            checked = state.desktopLyricsAlwaysOnTop,
                            onCheckedChange = { viewModel.setDesktopLyricsAlwaysOnTop(it) },
                        )
                        CompactSwitchRow(
                            label = "锁定（鼠标穿透）",
                            checked = state.desktopLyricsLocked,
                            onCheckedChange = { viewModel.setDesktopLyricsLocked(it) },
                        )
                    }
                }

                // 高亮样式
                SettingsCard(title = "歌词高亮样式") {
                    HyperSegmentedControl(
                        options = LyricHighlightStyles.ALL.map { LyricHighlightStyles.label(it) to it },
                        selected = state.lyricHighlightStyle,
                        onSelect = { viewModel.setLyricHighlightStyle(it as String) },
                    )
                }

                // 繁简转换
                SettingsCard(title = "歌词繁简转换") {
                    HyperSegmentedControl(
                        options = listOf("原文" to "original", "简体" to "simplified", "繁体" to "traditional"),
                        selected = playback.lyricScriptMode,
                        onSelect = { viewModel.setLyricScriptMode(it as String) },
                    )
                }

                // 歌词偏移
                SettingsCard(title = "歌词偏移", subtitle = "${playback.lyricOffsetMs} ms") {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        HyperPillButton(text = "-500", onClick = { viewModel.setLyricOffsetMs(playback.lyricOffsetMs - 500) })
                        HyperPillButton(text = "-100", onClick = { viewModel.setLyricOffsetMs(playback.lyricOffsetMs - 100) })
                        HyperPillButton(text = "归零", onClick = { viewModel.setLyricOffsetMs(0) })
                        HyperPillButton(text = "+100", onClick = { viewModel.setLyricOffsetMs(playback.lyricOffsetMs + 100) })
                        HyperPillButton(text = "+500", onClick = { viewModel.setLyricOffsetMs(playback.lyricOffsetMs + 500) })
                    }
                }

                // 操作
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    HyperPillButton(text = "重置位置", onClick = { viewModel.resetDesktopLyricsPosition() })
                    HyperPillButton(text = "关闭桌面歌词", danger = true, onClick = { viewModel.setDesktopLyricsEnabled(false) })
                    HyperPillButton(text = "完成", primary = true, onClick = { viewModel.closeDesktopLyricsSettings() })
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    subtitle: String? = null,
    content: @Composable () -> Unit,
) {
    HyperCard(cornerRadius = 20.dp, contentPadding = PaddingValues(14.dp)) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(2.dp))
            content()
        }
    }
}

@Composable
private fun CompactSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
        HyperPillSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
