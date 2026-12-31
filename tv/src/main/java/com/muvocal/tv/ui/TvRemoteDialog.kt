package com.muvocal.tv.ui

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.muvocal.app.ui.HyperBlue
import com.muvocal.app.ui.HyperGreen
import com.muvocal.app.ui.HyperPillButton
import com.muvocal.tv.remote.RemoteControlServer
import com.muvocal.tv.remote.RemoteServerState
import kotlinx.coroutines.delay

/**
 * 电视端「手机遥控」页面：展示局域网地址与二维码，手机扫码即可打开遥控器网页。
 * 收到手机端任意指令后由 TvApp 自动关闭本页面。
 */
@Composable
fun TvRemoteControlOverlay(
    serverState: RemoteServerState,
    onDismiss: () -> Unit,
) {
    val url = serverState.lanUrl.ifBlank { RemoteControlServer.lanUrl() }
    val hasValidUrl = serverState.running && url.isNotBlank() && !url.contains("127.0.0.1")
    val qrBitmap = remember(url, serverState.running, hasValidUrl) {
        if (hasValidUrl) generateQrBitmap(url, 640) else null
    }
    val closeFocusRequester = remember { FocusRequester() }

    BackHandler { onDismiss() }
    LaunchedEffect(Unit) {
        repeat(12) {
            if (runCatching { closeFocusRequester.requestFocus() }.isSuccess) return@LaunchedEffect
            delay(40)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .onPreviewKeyEvent { event ->
                val nativeCode = event.nativeKeyEvent?.keyCode
                if (nativeCode == KeyEvent.KEYCODE_VOLUME_UP ||
                    nativeCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
                    nativeCode == KeyEvent.KEYCODE_VOLUME_MUTE
                ) {
                    return@onPreviewKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.Back, Key.DirectionCenter, Key.Enter, Key.Escape -> onDismiss()
                        else -> Unit
                    }
                }
                true
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 1040.dp)
                .fillMaxWidth(0.88f),
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.surface,
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant,
            ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 36.dp, vertical = 30.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(38.dp),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color.White,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.size(292.dp),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (qrBitmap != null) {
                                Image(
                                    bitmap = qrBitmap,
                                    contentDescription = "手机遥控二维码",
                                    filterQuality = FilterQuality.None,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(
                                    text = when {
                                        !serverState.running -> "局域网服务启动中…"
                                        !hasValidUrl -> "未检测到局域网地址，请检查电视 Wi-Fi"
                                        else -> "正在生成二维码…"
                                    },
                                    color = Color(0xFF555555),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .background(
                                    if (serverState.running) HyperGreen else MaterialTheme.colorScheme.error,
                                    RoundedCornerShape(50),
                                ),
                        )
                        Text(
                            text = when {
                                serverState.running && serverState.port > 0 -> "遥控服务运行中 · 端口 ${serverState.port}"
                                serverState.running -> "遥控服务启动中…"
                                else -> "遥控服务启动失败，请检查网络"
                            },
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "手机遥控",
                            fontSize = 32.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "手机与电视连接同一个 Wi-Fi 后，扫码或在浏览器输入下方地址",
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "遥控地址",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = when {
                                    hasValidUrl -> url
                                    serverState.running -> "未检测到局域网地址，请检查电视 Wi-Fi 连接"
                                    else -> "正在启动…"
                                },
                                fontSize = if (hasValidUrl) 24.sp else 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (hasValidUrl) HyperBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        RemoteTipRow(index = "1", text = "手机连接与电视相同的 Wi-Fi 网络")
                        RemoteTipRow(index = "2", text = "扫描左侧二维码，或在手机浏览器输入上方地址")
                        RemoteTipRow(index = "3", text = "可控制方向键 / 确定 / 返回、播放暂停、切歌、音量、搜索与页面切换")
                        RemoteTipRow(index = "4", text = "发送任意指令后，本页面会自动关闭并返回播放界面")
                    }

                    Spacer(Modifier.height(2.dp))

                    HyperPillButton(
                        text = "关闭",
                        onClick = onDismiss,
                        primary = true,
                        tvFocus = true,
                        focusRequester = closeFocusRequester,
                        modifier = Modifier.width(170.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RemoteTipRow(index: String, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .background(
                    MaterialTheme.colorScheme.primaryContainer,
                    RoundedCornerShape(50),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = index,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Text(
            text = text,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun generateQrBitmap(text: String, sizePx: Int): ImageBitmap? = runCatching {
    val hints = mapOf(
        EncodeHintType.CHARACTER_SET to "UTF-8",
        EncodeHintType.MARGIN to 1,
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
    )
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
    val width = matrix.width
    val height = matrix.height
    val pixels = IntArray(width * height)
    for (y in 0 until height) {
        for (x in 0 until width) {
            pixels[y * width + x] = if (matrix[x, y]) {
                android.graphics.Color.BLACK
            } else {
                android.graphics.Color.WHITE
            }
        }
    }
    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, width, 0, 0, width, height)
    }.asImageBitmap()
}.getOrNull()
