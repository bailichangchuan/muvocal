package com.muvocal.app.ui

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings as AndroidSettings
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.muvocal.app.AppContainer
import com.muvocal.app.AppIconManager
import com.muvocal.app.data.Playlist
import com.muvocal.app.data.QrLoginInfo
import com.muvocal.app.data.Song
import com.muvocal.app.data.UpdateInfo
import com.muvocal.app.lyrics.LyricDoc
import com.muvocal.app.lyrics.LyricLine
import com.muvocal.app.lyrics.LyricWord
import com.muvocal.app.playback.PlaybackCoordinator
import com.muvocal.app.playback.PlaybackUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt


@Composable
private fun TvActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(50)
    val bg = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant
        primary -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val fg = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
        primary -> if (LocalEinkMode.current) MaterialTheme.colorScheme.primary else HyperBlue
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = modifier
            .background(bg, shape)
            .then(
                Modifier.tvFocusable(
                    shape = shape,
                    onClick = if (enabled) onClick else ({}),
                ),
            )
            .padding(horizontal = 28.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = fg)
    }
}

@Composable
internal fun TvLoginScreen(
    state: AppUiState,
    onRefresh: () -> Unit,
    onCancelReauth: (() -> Unit)?,
) {
    val primaryFocusRequester = remember { FocusRequester() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var captureBusy by remember { mutableStateOf(false) }
    val loginNotStarted = state.qrInfo == null && !state.qrLoading && state.qrStatusText.isBlank()
    LaunchedEffect(Unit) {
        repeat(15) {
            kotlinx.coroutines.delay(80)
            val ok = runCatching {
                primaryFocusRequester.requestFocus()
            }.isSuccess
            if (ok) return@LaunchedEffect
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        val qrFrameSize = (maxHeight - 118.dp).coerceIn(180.dp, 272.dp)
        val cardWidth = (maxWidth * 0.40f).coerceIn(280.dp, 410.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1100.dp)
                .padding(horizontal = 48.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(56.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (LocalEinkMode.current) MaterialTheme.colorScheme.primary else XiaomiOrange,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = if (LocalEinkMode.current) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                Color.White
                            },
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Text(
                        "MuVocal",
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    when {
                        state.sessionExpired -> "登录已过期"
                        loginNotStarted -> "酷狗概念版登录"
                        else -> "扫码登录"
                    },
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (state.sessionExpired) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (LocalEinkMode.current) {
                            MaterialTheme.colorScheme.surface
                        } else {
                            XiaomiOrange.copy(alpha = 0.12f)
                        },
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (LocalEinkMode.current) {
                                MaterialTheme.colorScheme.outlineVariant
                            } else {
                                XiaomiOrange.copy(alpha = 0.3f)
                            },
                        ),
                    ) {
                        Text(
                            "登录已过期",
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                TvActionButton(
                    text = if (loginNotStarted) {
                        if (state.loggedIn) "生成登录二维码" else "开启酷狗概念版登录"
                    } else if (state.qrInfo == null && !state.qrLoading) {
                        "重新生成二维码"
                    } else {
                        "刷新二维码"
                    },
                    onClick = onRefresh,
                    icon = if (loginNotStarted) Icons.Default.Login else Icons.Default.Refresh,
                    primary = true,
                    enabled = !state.qrLoading,
                    modifier = Modifier.focusRequester(primaryFocusRequester),
                )
                TvActionButton(
                    text = if (captureBusy) "正在截屏并保存…" else "截屏并打开酷狗扫一扫",
                    onClick = {
                        val info = state.qrInfo
                        if (info != null && !captureBusy) {
                            captureBusy = true
                            scope.launch {
                                val saved = saveQrScreenshotToGallery(context, info)
                                captureBusy = false
                                if (saved == null) {
                                    Toast.makeText(
                                        context,
                                        "保存登录二维码失败，请重试",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                } else {
                                    val opened = openKugouConceptScan(context)
                                    val tip = if (opened) {
                                        "二维码已保存到相册，已打开酷狗概念版，请在「扫一扫」右上角从相册选择"
                                    } else {
                                        "二维码已保存到相册，但未安装酷狗概念版"
                                    }
                                    Toast.makeText(context, tip, Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    },
                    icon = Icons.Default.PhotoCamera,
                    enabled = state.qrInfo != null && !captureBusy,
                )
                if (onCancelReauth != null) {
                    TvActionButton(
                        text = when {
                            !state.loggedIn -> "返回本地音乐"
                            state.sessionExpired -> "稍后再登录，先听本地音乐"
                            else -> "取消重新登录"
                        },
                        onClick = onCancelReauth,
                    )
                }
            }

            val statusText = state.qrStatusText.takeIf { it.isNotBlank() }
                ?: if (loginNotStarted) "未开启登录" else "扫码登录"
            val isExpiredStatus = statusText.contains("过期") || statusText.contains("失效")
            val isErrorStatus = statusText.contains("失败")

            HyperCard(
                onClick = onRefresh,
                modifier = Modifier.width(cardWidth),
                cornerRadius = 28.dp,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.size(qrFrameSize),
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            val currentQr = state.qrInfo
                            when {
                                currentQr != null -> {
                                    QrImage(currentQr, crisp = true)
                                    if ((isExpiredStatus || isErrorStatus) && !state.qrLoading) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.White.copy(alpha = 0.88f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Icon(
                                                    Icons.Default.Refresh,
                                                    contentDescription = null,
                                                    tint = if (LocalEinkMode.current) {
                                                        MaterialTheme.colorScheme.onSurface
                                                    } else {
                                                        XiaomiOrange
                                                    },
                                                    modifier = Modifier.size(40.dp),
                                                )
                                                Text(
                                                    if (isExpiredStatus) "二维码已过期" else "需要刷新",
                                                    fontSize = 18.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF333333),
                                                )
                                            }
                                        }
                                    }
                                }
                                state.qrLoading -> Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(40.dp),
                                        color = if (LocalEinkMode.current) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            HyperBlue
                                        },
                                    )
                                    Text(
                                        "正在生成二维码…",
                                        fontSize = 14.sp,
                                        color = Color(0xFF666666),
                                    )
                                }
                                else -> Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(44.dp),
                                        tint = if (LocalEinkMode.current) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            XiaomiOrange
                                        },
                                    )
                                    Text(
                                        if (loginNotStarted) "未开启登录" else "生成失败，按 OK 重试",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color(0xFF555555),
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = statusText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = when {
                            isExpiredStatus || isErrorStatus -> {
                                if (LocalEinkMode.current) MaterialTheme.colorScheme.onSurface else XiaomiOrange
                            }
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun QrImage(info: QrLoginInfo, crisp: Boolean = false) {
    if (info.imageDataUrl.startsWith("http", ignoreCase = true)) {
        coil.compose.AsyncImage(
            model = info.imageDataUrl,
            contentDescription = "酷狗登录二维码",
            filterQuality = androidx.compose.ui.graphics.FilterQuality.None,
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
        )
        return
    }
    val bitmap = remember(info.key, info.imageDataUrl) { decodeQrBitmap(info.imageDataUrl) }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "酷狗登录二维码",
            filterQuality = if (crisp) {
                androidx.compose.ui.graphics.FilterQuality.None
            } else {
                androidx.compose.ui.graphics.FilterQuality.Low
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
                .clip(RoundedCornerShape(8.dp)),
        )
    } else {
        Text("二维码图片解码失败", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
    }
}

private fun decodeQrBitmap(dataUrl: String): ImageBitmap? {
    return try {
        val base64 = dataUrl.substringAfter("base64,", dataUrl)
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (e: Exception) {
        null
    }
}

private const val KUGOU_LITE_PACKAGE = "com.kugou.android.lite"

/**
 * 自动截屏：把当前登录二维码加上白色留白边距后保存为 PNG 到相册 Pictures/MuVocal。
 * 返回保存后的相册路径；失败返回 null。
 */
private suspend fun saveQrScreenshotToGallery(context: Context, info: QrLoginInfo): String? =
    withContext(Dispatchers.IO) {
        try {
            val raw = loadQrBitmap(info) ?: return@withContext null
            val bitmap = padQrBitmap(raw)
            val fileName = "MuVocal_登录二维码_${
                SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            }.png"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/MuVocal")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext null
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: return@withContext null
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "${Environment.DIRECTORY_PICTURES}/MuVocal/$fileName"
        } catch (e: Exception) {
            null
        }
    }

private fun loadQrBitmap(info: QrLoginInfo): Bitmap? {
    val data = info.imageDataUrl
    if (data.startsWith("http", ignoreCase = true)) {
        return try {
            URL(data).openStream().use { BitmapFactory.decodeStream(it) }
        } catch (e: Exception) {
            null
        }
    }
    return try {
        val base64 = data.substringAfter("base64,", data)
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (e: Exception) {
        null
    }
}

private fun padQrBitmap(source: Bitmap): Bitmap {
    val side = max(source.width, source.height)
    val margin = (side * 0.14f).toInt().coerceAtLeast(24)
    val outSize = side + margin * 2
    val output = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    canvas.drawColor(android.graphics.Color.WHITE)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val left = (outSize - source.width) / 2f
    val top = (outSize - source.height) / 2f
    canvas.drawBitmap(source, left, top, paint)
    return output
}

/**
 * 跳转到酷狗概念版扫一扫：优先尝试扫一扫深链，失败则打开酷狗概念版主页，
 * 由用户在酷狗「扫一扫」右上角从相册选择刚保存的二维码。
 */
private fun openKugouConceptScan(context: Context): Boolean {
    val pm = context.packageManager
    val deepLink = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("kugouyouth://youth.kugou.com?action=start_scan"),
    ).setPackage(KUGOU_LITE_PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (deepLink.resolveActivity(pm) != null) {
        try {
            context.startActivity(deepLink)
            return true
        } catch (_: Exception) {
            // 忽略，继续回退到启动主页
        }
    }
    val launch = pm.getLaunchIntentForPackage(KUGOU_LITE_PACKAGE) ?: return false
    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        context.startActivity(launch)
        true
    } catch (e: Exception) {
        false
    }
}

internal class SongActions(
    val openSong: (Song) -> Unit,
    val openAddSongs: (List<Song>) -> Unit,
)

@Composable
internal fun rememberSongActions(
    state: AppUiState,
    viewModel: AppViewModel,
    currentPlaylist: Playlist? = null,
    tvFocus: Boolean = false,
): SongActions {
    var actionSong by remember { mutableStateOf<Song?>(null) }
    var pickerSongs by remember { mutableStateOf<List<Song>?>(null) }

    val currentActionSong = actionSong
    if (currentActionSong != null) {
        AlertDialog(
            onDismissRequest = { actionSong = null },
            modifier = Modifier.navigationBarsPadding().imePadding(),
            title = {
                Text(
                    currentActionSong.name,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        currentActionSong.artist,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    SongDialogActionRow(
                        icon = Icons.Default.PlaylistAdd,
                        label = "添加到歌单",
                        accent = HyperBlue,
                        tvFocus = tvFocus,
                        onClick = {
                            pickerSongs = listOf(currentActionSong)
                            actionSong = null
                        },
                    )
                    if (currentPlaylist != null) {
                        SongDialogActionRow(
                            icon = Icons.Default.Delete,
                            label = "从此歌单移除",
                            accent = XiaomiOrange,
                            tvFocus = tvFocus,
                            onClick = {
                                viewModel.removeSongsFromPlaylist(
                                    currentPlaylist,
                                    listOf(currentActionSong),
                                )
                                actionSong = null
                            },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { actionSong = null }) { Text("取消") }
            },
        )
    }

    val songsToPick = pickerSongs
    if (songsToPick != null) {
        val candidates = if (currentPlaylist == null) {
            state.playlists
        } else {
            state.playlists.filterNot { it.id == currentPlaylist.id }
        }
        AlertDialog(
            onDismissRequest = { pickerSongs = null },
            modifier = Modifier.navigationBarsPadding().imePadding(),
            title = {
                Text(
                    "添加到歌单",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Column {
                    Text(
                        if (songsToPick.size == 1) {
                            songsToPick.first().name
                        } else {
                            "共 ${songsToPick.size} 首歌曲"
                        },
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(10.dp))
                    when {
                        state.playlistMutationBusy -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(vertical = 12.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = HyperBlue,
                                )
                                Text("正在处理…", fontSize = 13.sp)
                            }
                        }
                        candidates.isEmpty() -> {
                            Text(
                                "暂无可添加的歌单",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        }
                        else -> LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 340.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(candidates, key = { it.id + "_" + it.listId }) { target ->
                                val shape = RoundedCornerShape(14.dp)
                                val itemModifier = if (tvFocus) {
                                    Modifier.tvFocusable(
                                        shape = shape,
                                        onClick = {
                                            viewModel.addSongsToPlaylist(target, songsToPick)
                                            pickerSongs = null
                                        },
                                    )
                                } else {
                                    Modifier
                                        .clip(shape)
                                        .clickable {
                                            viewModel.addSongsToPlaylist(target, songsToPick)
                                            pickerSongs = null
                                        }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(itemModifier)
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    HyperCover(
                                        url = target.coverUrl,
                                        modifier = Modifier.size(42.dp),
                                        cornerRadius = 10.dp,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            target.name,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            if (target.songCount > 0) "${target.songCount} 首" else "歌单",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Icon(
                                        Icons.Default.Add,
                                        contentDescription = null,
                                        tint = HyperBlue,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickerSongs = null }) { Text("取消") }
            },
        )
    }

    return remember(currentPlaylist) {
        SongActions(
            openSong = { song -> actionSong = song },
            openAddSongs = { songs -> if (songs.isNotEmpty()) pickerSongs = songs },
        )
    }
}

@Composable
private fun SongDialogActionRow(
    icon: ImageVector,
    label: String,
    accent: Color,
    tvFocus: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    val modifier = if (tvFocus) {
        Modifier.tvFocusable(shape = shape, onClick = onClick)
    } else {
        Modifier
            .clip(shape)
            .clickable(onClick = onClick)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            label,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
internal fun CreatePlaylistDialog(
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    tvFocus: Boolean = false,
) {
    var name by remember { mutableStateOf("") }
    val canSubmit = name.isNotBlank() && !busy

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.navigationBarsPadding().imePadding(),
        title = { Text("新建歌单", fontWeight = FontWeight.SemiBold) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("歌单名称") },
                shape = RoundedCornerShape(14.dp),
                colors = hyperTextFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = { if (canSubmit) onConfirm(name.trim()) },
                ),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (canSubmit) onConfirm(name.trim()) },
                enabled = canSubmit,
            ) {
                Text("创建", color = if (canSubmit) HyperBlue else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun EmptyHint(text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}

/**
 * 歌手展示条目：点击后直接以该歌手名进入搜索。
 */
@Composable
internal fun ArtistSearchEntry(
    artist: String,
    fontSize: TextUnit,
    tvFocus: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val keyword = artist.trim()
    val shape = RoundedCornerShape(50)
    val interactionModifier = if (tvFocus) {
        Modifier.tvFocusable(
            shape = shape,
            onClick = if (keyword.isNotEmpty()) onClick else null,
        )
    } else {
        Modifier
            .clip(shape)
            .clickable(enabled = keyword.isNotEmpty(), onClick = onClick)
    }
    Row(
        modifier = modifier
            .then(interactionModifier)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = artist,
            fontSize = fontSize,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (keyword.isNotEmpty()) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "搜索歌手",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
internal fun LyricsView(
    lyric: LyricDoc?,
    currentLineIndex: Int,
    loading: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    activeFontSize: TextUnit = 17.sp,
    inactiveFontSize: TextUnit = 14.sp,
    positionMs: Long = 0L,
    lyricOffsetMs: Long = 0L,
    translationFontSize: TextUnit = 16.sp,
    tvFocus: Boolean = false,
    highlightStyle: String? = null,
    fontScale: Float? = null,
    compactSpacing: Boolean = false,
    focusTick: Int = 0,
    positionState: State<Long>? = null,
    showTranslation: Boolean = true,
    showAllTranslations: Boolean = false,
    scrollAnchorLines: Int = 2,
) {
    val context = LocalContext.current
    val eink = LocalEinkMode.current
    val appearanceRevision by com.muvocal.app.data.AppearanceRuntime.revision.collectAsState()
    val settings = remember { com.muvocal.app.data.AppSettings(context) }
    // 墨水屏模式强制纯色静态高亮，关闭逐字扫色/发光/胶囊动画
    val effectiveStyle = remember(highlightStyle, appearanceRevision, eink) {
        if (eink) "plain" else highlightStyle ?: settings.lyricHighlightStyle
    }
    val effectiveScale = remember(fontScale, appearanceRevision) {
        (fontScale ?: settings.lyricFontScale).coerceIn(0.8f, 1.5f)
    }
    val scaledActiveSize = (activeFontSize.value * effectiveScale).coerceIn(10f, 64f).sp
    val scaledInactiveSize = (inactiveFontSize.value * effectiveScale).coerceIn(9f, 48f).sp
    val scaledTranslationSize = (translationFontSize.value * effectiveScale).coerceIn(9f, 40f).sp

    val lines = lyric?.lines.orEmpty()
    val listState = rememberLazyListState()
    var listHasFocus by remember { mutableStateOf(false) }
    val lineFocusRequester = remember { FocusRequester() }
    var focusTargetLine by remember { androidx.compose.runtime.mutableIntStateOf(-1) }
    var focusedLineIndex by remember { androidx.compose.runtime.mutableIntStateOf(-1) }
    LaunchedEffect(listHasFocus, currentLineIndex, lyric, eink) {
        if (tvFocus && listHasFocus) return@LaunchedEffect
        if (currentLineIndex in lines.indices) {
            val target = (currentLineIndex - scrollAnchorLines).coerceAtLeast(0)
            // 墨水屏模式直接定位，不做滚动动画
            if (eink) listState.scrollToItem(target) else listState.animateScrollToItem(target)
        }
    }
    LaunchedEffect(focusTick) {
        if (focusTick > 0 && lines.isNotEmpty()) {
            val target = if (currentLineIndex in lines.indices) currentLineIndex else 0
            focusTargetLine = target
            runCatching { listState.scrollToItem((target - 2).coerceAtLeast(0)) }
            repeat(20) {
                if (focusedLineIndex == target) return@LaunchedEffect
                runCatching { lineFocusRequester.requestFocus() }
                kotlinx.coroutines.delay(60)
            }
        }
    }

    val smoothPositionState = remember { androidx.compose.runtime.mutableLongStateOf(positionMs) }
    LaunchedEffect(positionState, positionMs, currentLineIndex, lyric, eink) {
        if (eink) {
            smoothPositionState.longValue = positionMs
            return@LaunchedEffect
        }
        if (positionState != null) return@LaunchedEffect
        val target = positionMs
        val current = smoothPositionState.longValue
        if (kotlin.math.abs(target - current) > 2000L) {
            smoothPositionState.longValue = target
        } else {
            repeat(7) {
                smoothPositionState.longValue += (target - smoothPositionState.longValue) / 3
                kotlinx.coroutines.delay(20)
            }
            smoothPositionState.longValue = target
        }
    }
    LaunchedEffect(positionState, eink) {
        val source = positionState ?: return@LaunchedEffect
        if (eink) {
            snapshotFlow { source.value }.collect { smoothPositionState.longValue = it }
            return@LaunchedEffect
        }
        snapshotFlow { source.value }.collectLatest { target ->
            val current = smoothPositionState.longValue
            if (kotlin.math.abs(target - current) > 2000L) {
                smoothPositionState.longValue = target
            } else {
                repeat(7) {
                    smoothPositionState.longValue += (target - smoothPositionState.longValue) / 3
                    kotlinx.coroutines.delay(20)
                }
                smoothPositionState.longValue = target
            }
        }
    }

    if (lines.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = if (loading) "歌词加载中…" else "暂无歌词",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
        }
        return
    }

    val sungColor = MaterialTheme.colorScheme.primary
    val darkBackground = MaterialTheme.colorScheme.background.red < 0.3f
    val brightSungColor = if (darkBackground) lerpColor(sungColor, Color.White, 0.22f) else sungColor
    val unsungActiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.42f)
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)

    LazyColumn(
        state = listState,
        modifier = modifier.then(
            if (tvFocus) Modifier.onFocusEvent { focusState -> listHasFocus = focusState.hasFocus } else Modifier,
        ),
        contentPadding = PaddingValues(vertical = if (compactSpacing) 4.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(
            when {
                compactSpacing -> 5.dp
                tvFocus -> 10.dp
                else -> 5.dp
            },
        ),
    ) {
        itemsIndexed(lines, key = { index, line -> "$index-${line.startMs}" }) { index, line ->
            val active = index == currentLineIndex
            val itemShape = RoundedCornerShape(if (tvFocus) 16.dp else 14.dp)
            val pillBg by androidx.compose.animation.animateColorAsState(
                targetValue = if (active && effectiveStyle == LyricHighlightStyles.PILL) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f)
                } else {
                    Color.Transparent
                },
                animationSpec = if (eink) snap() else tween(durationMillis = 280),
                label = "lyric_pill_bg",
            )
            val baseItemModifier = Modifier.fillMaxWidth()
            val lineModifier = if (tvFocus) {
                baseItemModifier
                    .background(color = pillBg, shape = itemShape)
                    .then(
                        if (index == focusTargetLine) Modifier.focusRequester(lineFocusRequester) else Modifier,
                    )
                    .onFocusChanged { focusState ->
                        if (focusState.isFocused) {
                            focusedLineIndex = index
                        } else if (focusedLineIndex == index) {
                            focusedLineIndex = -1
                        }
                    }
                    .tvFocusable(shape = itemShape, onClick = { onSeek(line.startMs) })
                    .padding(horizontal = 14.dp, vertical = if (compactSpacing) 7.dp else 10.dp)
            } else {
                baseItemModifier
                    .clip(itemShape)
                    .background(color = pillBg)
                    .clickable { onSeek(line.startMs) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            }

            val lineShadow = if (active && effectiveStyle == LyricHighlightStyles.GLOW) {
                androidx.compose.ui.graphics.Shadow(
                    color = sungColor.copy(alpha = if (darkBackground) 0.65f else 0.38f),
                    offset = androidx.compose.ui.geometry.Offset.Zero,
                    blurRadius = if (tvFocus) 26f else 16f,
                )
            } else {
                null
            }

            Column(modifier = lineModifier) {
                when {
                    active && effectiveStyle == LyricHighlightStyles.GRADIENT -> {
                        ActiveKaraokeLineText(
                            line = line,
                            positionState = smoothPositionState,
                            lyricOffsetMs = lyricOffsetMs,
                            fontSize = scaledActiveSize,
                            sungColor = brightSungColor,
                            pendingColor = unsungActiveColor,
                        )
                    }
                    else -> {
                        val targetActiveColor = when (effectiveStyle) {
                            LyricHighlightStyles.GLOW -> lerpColor(brightSungColor, Color.White, if (darkBackground) 0.2f else 0f)
                            else -> brightSungColor
                        }
                        // 已播放完的歌词使用主题色，与尚未唱到的歌词区分
                        val pastColor = sungColor
                        val animColor by androidx.compose.animation.animateColorAsState(
                            targetValue = when {
                                active -> targetActiveColor
                                index < currentLineIndex -> pastColor
                                else -> inactiveColor
                            },
                            animationSpec = if (eink) snap() else tween(durationMillis = 280),
                            label = "lyric_line_color",
                        )
                        val animSize by animateFloatAsState(
                            targetValue = if (active) scaledActiveSize.value else scaledInactiveSize.value,
                            animationSpec = if (eink) snap() else tween(durationMillis = 280),
                            label = "lyric_line_size",
                        )
                        Text(
                            text = line.text,
                            fontSize = animSize.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            color = animColor,
                            lineHeight = (animSize * 1.35f).sp,
                            style = androidx.compose.material3.LocalTextStyle.current.copy(
                                shadow = lineShadow,
                            ),
                        )
                    }
                }

                val hasTranslation = !line.translation.isNullOrBlank()
                if (eink) {
                    // 墨水屏模式不做译文展开/收起动画，直接静态显示
                    if (active && showTranslation && hasTranslation) {
                        Column {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = line.translation.orEmpty(),
                                fontSize = scaledTranslationSize,
                                fontWeight = FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = (scaledTranslationSize.value * 1.4f).sp,
                            )
                        }
                    }
                } else {
                    AnimatedVisibility(
                        visible = active && showTranslation && hasTranslation,
                        enter = fadeIn(animationSpec = tween(durationMillis = 220)) +
                            expandVertically(animationSpec = tween(durationMillis = 260)),
                        exit = fadeOut(animationSpec = tween(durationMillis = 160)) +
                            shrinkVertically(animationSpec = tween(durationMillis = 200)),
                    ) {
                        Column {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = line.translation.orEmpty(),
                                fontSize = scaledTranslationSize,
                                fontWeight = FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = (scaledTranslationSize.value * 1.4f).sp,
                            )
                        }
                    }
                }
                if (!active && showAllTranslations && showTranslation && hasTranslation) {
                    val translationColor = if (index < currentLineIndex) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                    }
                    Column {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = line.translation.orEmpty(),
                            fontSize = scaledTranslationSize,
                            fontWeight = FontWeight.Normal,
                            color = translationColor,
                            lineHeight = (scaledTranslationSize.value * 1.4f).sp,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 仅当前演唱行读取平滑后的进度，避免整份歌词列表随播放进度高频重组。
 */
@Composable
private fun ActiveKaraokeLineText(
    line: LyricLine,
    positionState: State<Long>,
    lyricOffsetMs: Long,
    fontSize: TextUnit,
    sungColor: Color,
    pendingColor: Color,
) {
    val lyricPosition = positionState.value + lyricOffsetMs
    val karaokeText: AnnotatedString = remember(
        line.text,
        line.words,
        line.startMs,
        line.endMs,
        lyricPosition,
        sungColor,
        pendingColor,
    ) {
        buildLineProgressAnnotatedString(
            lineText = line.text,
            lineStartMs = line.startMs,
            lineEndMs = line.endMs,
            words = line.words,
            positionMs = lyricPosition,
            sungColor = sungColor,
            pendingColor = pendingColor,
        )
    }
    Text(
        text = karaokeText,
        fontSize = fontSize,
        fontWeight = FontWeight.Bold,
        lineHeight = (fontSize.value * 1.32f).sp,
    )
}



val LocalHomeBottomInset = compositionLocalOf { 0.dp }

@Composable
internal fun SearchLoadMoreFooter(
    loadingMore: Boolean,
    hasMore: Boolean,
    error: String?,
    tvFocus: Boolean,
    onLoadMore: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            loadingMore -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "加载中…",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            hasMore -> {
                HyperPillButton(
                    text = "加载更多",
                    onClick = onLoadMore,
                    tvFocus = tvFocus,
                )
            }
            error != null -> HyperPillButton(
                text = "重试",
                onClick = onLoadMore,
                tvFocus = tvFocus,
            )
            else -> Text(
                text = "已全部加载",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

