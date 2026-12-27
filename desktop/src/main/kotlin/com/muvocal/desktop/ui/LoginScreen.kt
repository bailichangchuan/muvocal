package com.muvocal.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muvocal.app.data.QrLoginInfo
import com.muvocal.desktop.DesktopAppContainer

@Composable
fun LoginScreen(
    qrInfo: QrLoginInfo?,
    qrLoading: Boolean,
    qrStatusText: String,
    statusMessage: String?,
    onRefresh: () -> Unit,
    onCancelReauth: (() -> Unit)? = null,
    liteLoginEnabled: Boolean = false,
    onToggleLiteLogin: (Boolean) -> Unit = {},
    onCloseLoginPage: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        if (onCloseLoginPage != null) {
            Box(modifier = Modifier.align(Alignment.TopStart).padding(24.dp)) {
                HyperPillButton(
                    text = "暂不登录",
                    onClick = onCloseLoginPage,
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.width(520.dp),
        ) {
            Image(
                painter = painterResource("images/logo.png"),
                contentDescription = null,
                modifier = Modifier.size(84.dp).clip(RoundedCornerShape(22.dp)),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "MuVocal",
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (liteLoginEnabled) "酷狗概念版 · Windows 桌面版" else "酷狗音乐 · Windows 桌面版",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(26.dp))
            HyperCard(cornerRadius = 30.dp, contentPadding = androidx.compose.foundation.layout.PaddingValues(28.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "扫码登录",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "酷狗概念版",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        HyperPillSwitch(
                            checked = liteLoginEnabled,
                            onCheckedChange = onToggleLiteLogin,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Box(
                        modifier = Modifier
                            .size(236.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color.White),
                        contentAlignment = Alignment.Center,
                    ) {
                        val bitmap = rememberQrBitmap(qrInfo)
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = "酷狗登录二维码",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(212.dp),
                            )
                        } else if (qrLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(40.dp), strokeWidth = 3.dp)
                        } else {
                            Text(
                                text = "二维码失效",
                                fontSize = 13.sp,
                                color = Color(0xFF8A8F99),
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = qrStatusText.ifBlank { if (qrLoading) "正在生成二维码…" else "" },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                    )
                    if (!statusMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = statusMessage,
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (onCancelReauth != null) {
                            HyperPillButton(text = "取消", onClick = onCancelReauth)
                        }
                        HyperPillButton(
                            text = "刷新二维码",
                            onClick = onRefresh,
                            primary = true,
                            enabled = !qrLoading || qrInfo != null,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberQrBitmap(qrInfo: QrLoginInfo?): ImageBitmap? {
    val raw = qrInfo?.imageDataUrl
    val isHttp = !raw.isNullOrBlank() && (raw.startsWith("http://") || raw.startsWith("https://"))
    val remote = rememberImageBitmap(if (isHttp) raw else null)
    val local = remember(raw) {
        if (raw.isNullOrBlank() || isHttp) null else ImageLoader.decodeDataUrl(raw)
    }
    return if (isHttp) remote.value else local
}
