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
import com.muvocal.app.R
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
fun MuVocalApp(viewModel: AppViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val currentSong by rememberCurrentSong()
    val isPlaying by rememberIsPlaying()
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val snackbarHostState = remember { SnackbarHostState() }
    val tvMode = isTvDevice(context) || state.tvModeManual
    // 电视模式不使用墨水屏界面，避免历史墨水屏设置影响电视端
    val eink = LocalEinkMode.current && !tvMode

    LaunchedEffect(tvMode) {
        tvModeEnabledForRemote = tvMode
    }

    // 非全屏时兜底复位遥控器全屏标记
    LaunchedEffect(state.showFullPlayer, currentSong) {
        if (!state.showFullPlayer || currentSong == null) {
            fullPlayerVisibleForRemote = false
        }
    }

    LaunchedEffect(state.infoMessage) {
        val message = state.infoMessage
        if (!message.isNullOrBlank()) {
            viewModel.clearInfoMessage()
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short,
            )
        }
    }

    LaunchedEffect(state.message) {
        val message = state.message
        if (!message.isNullOrBlank()) {
            viewModel.dismissMessage()
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short,
            )
        }
    }

    DisposableEffect(viewModel) {
        tvMenuKeyAction = action@{
            val currentState = viewModel.state.value
            if (currentState.screensaverVisible) {
                viewModel.setScreensaverVisible(false)
                return@action true
            }
            if (fullPlayerVisibleForRemote) {
                tvFullPlayerMenuAction?.invoke()
                return@action true
            }
            if (!currentState.reauthMode) {
                viewModel.setTab(MainTab.SETTINGS)
            }
            true
        }
        tvSettingsKeyAction = settingsAction@{
            if (viewModel.state.value.screensaverVisible) {
                viewModel.setScreensaverVisible(false)
            }
            viewModel.setFullPlayer(false)
            if (!viewModel.state.value.reauthMode) {
                viewModel.setTab(MainTab.SETTINGS)
            }
            true
        }
        tvScreensaverDismissAction = {
            viewModel.setScreensaverVisible(false)
        }
        onDispose {
            tvMenuKeyAction = null
            tvSettingsKeyAction = null
            tvScreensaverDismissAction = null
            tvScreensaverVisibleForRemote = false
        }
    }

    LaunchedEffect(state.screensaverVisible, currentSong != null) {
        tvScreensaverVisibleForRemote = state.screensaverVisible && currentSong != null
        if (!tvScreensaverVisibleForRemote) {
            lastUserActivityAtMs = System.currentTimeMillis()
        }
    }

    LaunchedEffect(
        state.loggedIn,
        state.reauthMode,
        currentSong?.id,
        isPlaying,
        state.tvScreensaverTimeoutMin,
        state.screensaverVisible,
        eink,
    ) {
        // 墨水屏模式不自动进入屏保，避免持续的动画刷新；仍可手动进入静态屏保
        if (eink || !state.loggedIn || state.reauthMode || currentSong == null ||
            !isPlaying || state.tvScreensaverTimeoutMin <= 0 || state.screensaverVisible
        ) {
            return@LaunchedEffect
        }
        lastUserActivityAtMs = System.currentTimeMillis()
        val timeoutMs = state.tvScreensaverTimeoutMin * 60_000L
        while (true) {
            kotlinx.coroutines.delay(5_000L)
            if (detailQuickSettingsOpenForRemote) {
                lastUserActivityAtMs = System.currentTimeMillis()
                continue
            }
            if (System.currentTimeMillis() - lastUserActivityAtMs >= timeoutMs) {
                viewModel.setScreensaverVisible(true)
                break
            }
        }
    }

    // 普通安卓 CompactHome 的底部导航栏自己消费小白条 Insets，避免父级提前消费后
    // 滚动内容无法正确避让；其他页面继续整体使用安全区。
    val compactHomeLayout = !state.reauthMode && !eink && !tvMode &&
        configuration.screenWidthDp < 840
    val homeInsetsModifier = if (compactHomeLayout) {
        Modifier.windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        )
    } else {
        Modifier.safeDrawingPadding()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown) {
                    lastUserActivityAtMs = System.currentTimeMillis()
                }
                false
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        lastUserActivityAtMs = System.currentTimeMillis()
                    }
                }
            },
    ) {
        @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(homeInsetsModifier)
                .focusProperties {
                    canFocus = !(state.showFullPlayer && currentSong != null)
                },
        ) {
            when {
                state.reauthMode -> {
                    LoginScreen(
                        state = state,
                        onRefresh = { viewModel.startQrLogin() },
                        onCancelReauth = if (state.reauthMode) viewModel::cancelReauth else null,
                        tvMode = tvMode,
                    )
                }

                eink -> {
                    EinkHomeScreen(
                        state = state,
                        viewModel = viewModel,
                        context = context,
                    )
                }

                tvMode -> {
                    CompositionLocalProvider(LocalEinkMode provides false) {
                        TvMainScreen(
                            state = state,
                            viewModel = viewModel,
                        )
                    }
                }

                else -> {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        if (maxWidth >= 840.dp) {
                            WideHome(
                                state = state,
                                viewModel = viewModel,
                            )
                        } else {
                            CompactHome(
                                state = state,
                                viewModel = viewModel,
                                context = context,
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = state.showFullPlayer && currentSong != null && !eink,
            enter = if (eink) {
                EnterTransition.None
            } else {
                slideInVertically(
                    animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
                ) { height -> height } + fadeIn(animationSpec = tween(durationMillis = 260))
            },
            exit = if (eink) {
                ExitTransition.None
            } else {
                slideOutVertically(
                    animationSpec = tween(durationMillis = 300, easing = FastOutLinearInEasing),
                ) { height -> height * 2 / 3 } + fadeOut(animationSpec = tween(durationMillis = 220))
            },
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
        ) {
            BackHandler { viewModel.setFullPlayer(false) }
            androidx.compose.material3.Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                if (tvMode) {
                    CompositionLocalProvider(LocalEinkMode provides false) {
                        TvFullPlayerScreen(
                            onBack = { viewModel.setFullPlayer(false) },
                            viewModel = viewModel,
                        )
                    }
                } else {
                    FullPlayerScreen(
                        onBack = { viewModel.setFullPlayer(false) },
                        onOpenScreensaver = { viewModel.setScreensaverVisible(true) },
                        context = context,
                        playerStyle = state.playerStyle,
                        onSearchArtist = { artist ->
                            val keyword = artist.trim()
                            if (keyword.isNotEmpty()) {
                                viewModel.setSearchQuery(keyword)
                                viewModel.search()
                                viewModel.setFullPlayer(false)
                                viewModel.setTab(MainTab.SEARCH)
                            }
                        },
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = when {
                        state.showFullPlayer && currentSong != null -> 24.dp
                        tvMode -> 100.dp
                        currentSong != null -> 150.dp
                        else -> 92.dp
                    },
                ),
        )

        val updateInfo = state.updateInfo
        if (state.updateDialogVisible && updateInfo != null) {
            val uriHandler = LocalUriHandler.current
            UpdateAvailableDialog(
                info = updateInfo,
                onUpdate = {
                    viewModel.dismissUpdateDialog()
                    runCatching { uriHandler.openUri(updateInfo.downloadUrl) }
                },
                onLater = { viewModel.dismissUpdateDialog() },
                onSkip = { viewModel.skipUpdateVersion() },
            )
        }

        AnimatedVisibility(
            visible = state.screensaverVisible && currentSong != null,
            enter = if (eink) EnterTransition.None else fadeIn(animationSpec = tween(durationMillis = 750)),
            exit = if (eink) ExitTransition.None else fadeOut(animationSpec = tween(durationMillis = 420)),
            modifier = Modifier.fillMaxSize(),
        ) {
            CompositionLocalProvider(LocalEinkMode provides eink) {
                TvScreensaverScreen(
                    accentColor = MaterialTheme.colorScheme.primary,
                    initialHighlightStyle = state.lyricHighlightStyle,
                    initialScene = state.screensaverScene,
                    onDismiss = { viewModel.setScreensaverVisible(false) },
                    onSceneChange = viewModel::setScreensaverScene,
                )
            }
        }
    }
}

@Composable
private fun UpdateAvailableDialog(
    info: UpdateInfo,
    onUpdate: () -> Unit,
    onLater: () -> Unit,
    onSkip: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onLater,
        modifier = Modifier.navigationBarsPadding().imePadding(),
        shape = RoundedCornerShape(26.dp),
        title = {
            Text(
                "发现新版本 v${info.latestVersion}",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "当前版本 v${info.currentVersion}，GitHub 最新版本 v${info.latestVersion}",
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (info.releaseNotes.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp),
                        ) {
                            Text(
                                info.releaseNotes,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onUpdate) {
                Text("前往下载", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onSkip) { Text("忽略此版本") }
                TextButton(onClick = onLater) { Text("稍后") }
            }
        },
    )
}

@Composable
private fun LoginScreen(
    state: AppUiState,
    onRefresh: () -> Unit,
    onCancelReauth: (() -> Unit)?,
    tvMode: Boolean,
) {
    if (onCancelReauth != null) {
        BackHandler { onCancelReauth() }
    }
    if (tvMode) {
        TvLoginScreen(
            state = state,
            onRefresh = onRefresh,
            onCancelReauth = onCancelReauth,
        )
        return
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val eink = LocalEinkMode.current
        val loginNotStarted = state.qrInfo == null && !state.qrLoading && state.qrStatusText.isBlank()
        var captureBusy by remember { mutableStateOf(false) }
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (eink) MaterialTheme.colorScheme.primary else XiaomiOrange),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = if (eink) MaterialTheme.colorScheme.onPrimary else Color.White,
                    modifier = Modifier.size(38.dp),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "MuVocal",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    when {
                        state.sessionExpired -> "登录已过期"
                        loginNotStarted -> "酷狗概念版登录"
                        else -> "扫码登录"
                    },
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (state.sessionExpired) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (eink) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        XiaomiOrange.copy(alpha = 0.10f)
                    },
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (eink) {
                            MaterialTheme.colorScheme.outlineVariant
                        } else {
                            XiaomiOrange.copy(alpha = 0.25f)
                        },
                    ),
                    modifier = Modifier.widthIn(max = 420.dp),
                ) {
                    Text(
                        "登录已过期",
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }

            HyperCard(
                modifier = Modifier.widthIn(max = 380.dp),
                cornerRadius = 28.dp,
                contentPadding = PaddingValues(28.dp),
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
                        modifier = Modifier.size(256.dp),
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            when {
                                state.qrLoading -> CircularProgressIndicator(
                                    modifier = Modifier.size(40.dp),
                                    color = if (eink) MaterialTheme.colorScheme.primary else HyperBlue,
                                )
                                state.qrInfo != null -> QrImage(state.qrInfo!!)
                                else -> Icon(
                                    imageVector = Icons.Default.MusicNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(64.dp),
                                    tint = if (eink) MaterialTheme.colorScheme.primary else HyperBlue,
                                )
                            }
                        }
                    }
                    Text(
                        text = state.qrStatusText.ifBlank {
                            if (loginNotStarted) "未开启登录" else "正在准备登录…"
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    HyperPillButton(
                        text = if (loginNotStarted) {
                            if (state.loggedIn) "生成登录二维码" else "开启酷狗概念版登录"
                        } else {
                            "刷新二维码"
                        },
                        onClick = onRefresh,
                        icon = if (loginNotStarted) Icons.Default.Login else Icons.Default.Refresh,
                        primary = true,
                        enabled = !state.qrLoading,
                        tvFocus = tvMode,
                    )
                    HyperPillButton(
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
                        tvFocus = tvMode,
                    )
                }
            }

            if (onCancelReauth != null) {
                HyperPillButton(
                    text = when {
                        !state.loggedIn -> "返回本地音乐"
                        state.sessionExpired -> "稍后再登录，先听本地音乐"
                        else -> "取消重新登录"
                    },
                    onClick = onCancelReauth,
                    tvFocus = tvMode,
                )
            }
        }
    }
}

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
private fun TvLoginScreen(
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

@Composable
private fun WideHome(
    state: AppUiState,
    viewModel: AppViewModel,
) {
    val playback by PlaybackCoordinator.state.collectAsStateWithLifecycle()
    // 导航栏顶部使用应用自身图标（与桌面图标同款底色 + N 形标志），不再用音符占位
    val logoBgColor = when (AppIconManager.resolveColorMode(state.iconBackgroundMode, state.themeColorMode)) {
        "purple" -> HyperPurple
        "orange" -> XiaomiOrange
        "green" -> HyperGreen
        "pink" -> HyperPink
        "teal" -> HyperTeal
        "dark" -> Color(0xFF16181D)
        else -> HyperBlue
    }
    Row(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .width(92.dp)
                .fillMaxHeight(),
            contentAlignment = Alignment.CenterStart,
        ) {
            LiquidGlassNavRail(
                selected = resolveHyperNav(state),
                onSelect = { destination -> selectHyperNav(viewModel, destination) },
                logoBgColor = logoBgColor,
                modifier = Modifier.padding(start = 12.dp),
            )
        }

        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            if (state.sessionExpired) {
                SessionExpiredBanner(
                    onReauth = viewModel::startReauth,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp),
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                MainContent(state = state, viewModel = viewModel)
            }
        }

        Surface(
            modifier = Modifier
                .width(380.dp)
                .fillMaxHeight(),
            color = MaterialTheme.colorScheme.background,
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant,
            ),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            if (playback.currentSong != null) {
                PlayerPanel(
                    playback = playback,
                    onOpenFull = { viewModel.setFullPlayer(true) },
                    onOpenScreensaver = { viewModel.setScreensaverVisible(true) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                )
            } else {
                EmptyPlayerPlaceholder(modifier = Modifier.fillMaxSize())
            }
        }
    }
}

/** 手机端首页悬浮导航/迷你播放器占用的底部高度，供各滚动列表预留内容内边距 */
val LocalHomeBottomInset = compositionLocalOf { 0.dp }

@Composable
private fun CompactHome(
    state: AppUiState,
    viewModel: AppViewModel,
    context: Context,
) {
    val playback by PlaybackCoordinator.state.collectAsStateWithLifecycle()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            // 底部区域显式消费系统导航区 Insets，避免滚动文字进入小白条区域；
            // 背景与 Scaffold/系统小白条区域保持一致，不再产生色块割裂。
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                playback.currentSong?.let { song ->
                    MiniPlayer(
                        song = song,
                        playback = playback,
                        onToggle = { PlaybackCoordinator.toggle(context) },
                        onNext = { PlaybackCoordinator.next(context) },
                        onOpen = { viewModel.setFullPlayer(true) },
                        onScreensaver = { viewModel.setScreensaverVisible(true) },
                    )
                }
                LiquidGlassBottomBar(
                    selected = resolveHyperNav(state),
                    onSelect = { destination -> selectHyperNav(viewModel, destination) },
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            if (state.sessionExpired) {
                SessionExpiredBanner(
                    onReauth = viewModel::startReauth,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                MainContent(state = state, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun MainContent(
    state: AppUiState,
    viewModel: AppViewModel,
) {
    when (state.tab) {
        MainTab.LIBRARY -> LibraryScreen(state = state, viewModel = viewModel)
        MainTab.SEARCH -> SearchScreen(state = state, viewModel = viewModel)
        MainTab.SETTINGS -> SettingsScreen(viewModel)
    }
}

@Composable
private fun LibraryScreen(
    state: AppUiState,
    viewModel: AppViewModel,
) {
    val playback by PlaybackCoordinator.state.collectAsStateWithLifecycle()
    val selected = state.selectedPlaylist
    if (selected != null && state.libraryTab == LibraryTab.PLAYLISTS) {
        PlaylistDetailScreen(state = state, playlist = selected, viewModel = viewModel)
        return
    }

    val localPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.playLocal(uri)
    }
    var showCreateDialog by remember { mutableStateOf(false) }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            busy = state.playlistMutationBusy,
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                viewModel.createPlaylist(name)
                showCreateDialog = false
            },
        )
    }

    val songActions = rememberSongActions(
        state = state,
        viewModel = viewModel,
        tvFocus = false,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.libraryTab.label,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = when (state.libraryTab) {
                        LibraryTab.PLAYLISTS -> "${state.playlists.size} 个歌单"
                        LibraryTab.HISTORY -> "${state.history.size} 首最近播放"
                        LibraryTab.LOCAL -> "${state.localSongs.size} 首本地音频"
                    },
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (state.loadingLibrary) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = HyperBlue,
                )
                Spacer(Modifier.width(8.dp))
            }

            when (state.libraryTab) {
                LibraryTab.PLAYLISTS -> {
                    IconButton(onClick = { viewModel.loadLibrary() }, enabled = !state.loadingLibrary) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "刷新歌单",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HyperPillButton(
                        text = "新建歌单",
                        onClick = { showCreateDialog = true },
                        icon = Icons.Default.Add,
                        primary = true,
                        enabled = !state.playlistMutationBusy,
                    )
                }
                LibraryTab.HISTORY -> {
                    IconButton(onClick = { viewModel.loadLibrary() }, enabled = !state.loadingLibrary) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "刷新",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (state.history.isNotEmpty()) {
                        HyperPillButton(
                            text = "播放全部",
                            onClick = { viewModel.play(state.history, 0) },
                            icon = Icons.Default.PlayArrow,
                            primary = true,
                        )
                    }
                }
                LibraryTab.LOCAL -> {
                    IconButton(onClick = { localPicker.launch(arrayOf("audio/*")) }) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "打开音频文件",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        state.libraryError?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.5.sp,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }

        when (state.libraryTab) {
            LibraryTab.PLAYLISTS -> {
                if (state.playlists.isEmpty() && !state.loadingLibrary) {
                    EmptyHint("暂无歌单")
                } else {
                    val bottomInset = LocalHomeBottomInset.current
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 8.dp + bottomInset),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(state.playlists, key = { it.id + "_" + it.listId }) { playlist ->
                            PlaylistRow(
                                playlist = playlist,
                                onClick = { viewModel.selectPlaylist(playlist) },
                            )
                        }
                    }
                }
            }
            LibraryTab.HISTORY -> {
                if (state.history.isEmpty() && !state.loadingLibrary) {
                    EmptyHint("暂无最近播放")
                } else {
                    SongList(
                        songs = state.history,
                        currentSongId = playback.currentSong?.id,
                        onPlay = { index -> viewModel.play(state.history, index) },
                        onMoreClick = songActions.openSong,
                    )
                }
            }
            LibraryTab.LOCAL -> LocalLibraryContent(
                state = state,
                viewModel = viewModel,
                songActions = songActions,
                currentSongId = playback.currentSong?.id,
            )
        }
    }
}

@Composable
private fun LocalLibraryContent(
    state: AppUiState,
    viewModel: AppViewModel,
    songActions: SongActions,
    currentSongId: String?,
) {
    val context = LocalContext.current
    val permission = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { allowed ->
        granted = allowed
        if (allowed) viewModel.scanLocal()
    }
    val scanner = AppContainer.localScanner
    var lyricTreeReady by remember { mutableStateOf(scanner.hasLyricTree()) }
    val lyricTreeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            scanner.saveLyricTree(uri)
            lyricTreeReady = true
            viewModel.scanLocal()
        }
    }
    LaunchedEffect(granted) {
        if (granted && !state.localScanned) viewModel.scanLocal()
    }

    Column(modifier = Modifier.fillMaxSize().padding(top = 6.dp)) {
        HyperCard(
            cornerRadius = 20.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (granted) {
                        "${state.localSongs.size} 首本地音频${if (state.loadingLocal) " · 扫描中…" else ""}"
                    } else {
                        "未授权读取音频"
                    },
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (granted) {
                    TextButton(onClick = { viewModel.scanLocal() }, enabled = !state.loadingLocal) {
                        Text("重新扫描", color = HyperBlue, fontSize = 13.sp)
                    }
                } else {
                    HyperPillButton(
                        text = "授权并扫描",
                        onClick = { permissionLauncher.launch(permission) },
                        primary = true,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (lyricTreeReady) "已关联歌词目录" else "未关联歌词目录",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                TextButton(onClick = { lyricTreeLauncher.launch(null) }) {
                    Text(if (lyricTreeReady) "更换目录" else "关联目录", color = HyperBlue, fontSize = 12.sp)
                }
                if (lyricTreeReady) {
                    TextButton(onClick = {
                        scanner.clearLyricTree()
                        lyricTreeReady = false
                    }) {
                        Text("清除", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        when {
            state.loadingLocal -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = HyperBlue)
            }
            !granted || state.localSongs.isEmpty() -> EmptyHint(
                if (!granted) "未授权读取音频" else "未发现本机音频文件",
            )
            else -> SongList(
                songs = state.localSongs,
                currentSongId = currentSongId,
                onPlay = { index -> viewModel.play(state.localSongs, index) },
                onMoreClick = songActions.openSong,
            )
        }
    }
}

@Composable
private fun PlaylistDetailScreen(
    state: AppUiState,
    playlist: Playlist,
    viewModel: AppViewModel,
) {
    val playback by PlaybackCoordinator.state.collectAsStateWithLifecycle()
    var filterQuery by remember(playlist.id) { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            busy = state.playlistMutationBusy,
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                viewModel.createPlaylist(name)
                showCreateDialog = false
            },
        )
    }

    val songActions = rememberSongActions(
        state = state,
        viewModel = viewModel,
        currentPlaylist = playlist,
        tvFocus = false,
    )

    val displayPairs = remember(state.playlistTracks, filterQuery) {
        state.playlistTracks.mapIndexed { index, song -> index to song }.filter { (_, song) ->
            filterQuery.isBlank() ||
                song.name.contains(filterQuery, ignoreCase = true) ||
                song.artist.contains(filterQuery, ignoreCase = true) ||
                song.album.contains(filterQuery, ignoreCase = true)
        }
    }
    val visibleSongs = remember(displayPairs) { displayPairs.map { it.second } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { viewModel.closePlaylist() }) {
                Icon(
                    Icons.Default.ArrowBack,
                    contentDescription = "返回歌单",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    playlist.name,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    if (filterQuery.isBlank()) "${state.playlistTracks.size} 首歌曲" else "筛选出 ${visibleSongs.size} / ${state.playlistTracks.size} 首",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.playlistTracks.isNotEmpty()) {
                HyperPillButton(
                    text = "播放全部",
                    onClick = {
                        if (filterQuery.isBlank()) {
                            viewModel.play(state.playlistTracks, 0)
                        } else if (visibleSongs.isNotEmpty()) {
                            viewModel.play(visibleSongs, 0)
                        }
                    },
                    icon = Icons.Default.PlayArrow,
                    primary = true,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = filterQuery,
                onValueChange = { filterQuery = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                placeholder = {
                    Text(
                        "筛选",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = HyperBlue,
                        modifier = Modifier.size(20.dp),
                    )
                },
                trailingIcon = {
                    if (filterQuery.isNotEmpty()) {
                        IconButton(onClick = { filterQuery = "" }) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "清空筛选",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
                colors = hyperTextFieldColors(),
            )
            HyperPillButton(
                text = "新建歌单",
                onClick = { showCreateDialog = true },
                icon = Icons.Default.Add,
                enabled = !state.playlistMutationBusy,
            )
        }

        Spacer(Modifier.height(6.dp))

        when {
            state.loadingTracks -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = HyperBlue)
            }
            else -> {
                state.libraryError?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
                when {
                    state.playlistTracks.isEmpty() -> EmptyHint("暂无可播放歌曲")
                    visibleSongs.isEmpty() -> EmptyHint("没有匹配的歌曲")
                    else -> SongList(
                        songs = visibleSongs,
                        currentSongId = playback.currentSong?.id,
                        onPlay = { visibleIndex ->
                            val originalIndex = displayPairs.getOrNull(visibleIndex)?.first ?: 0
                            viewModel.play(state.playlistTracks, originalIndex)
                        },
                        onMoreClick = songActions.openSong,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongList(
    songs: List<Song>,
    currentSongId: String?,
    onPlay: (Int) -> Unit,
    onMoreClick: ((Song) -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
    footer: (@Composable () -> Unit)? = null,
) {
    val bottomInset = LocalHomeBottomInset.current
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 8.dp + bottomInset),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(songs, key = { index, song -> "${song.id}-${song.hash}-$index" }) { index, song ->
            SongRow(
                song = song,
                isCurrent = song.id == currentSongId,
                onClick = { onPlay(index) },
                onMoreClick = onMoreClick,
            )
        }
        if (footer != null) {
            item(key = "song_list_footer") { footer() }
        }
    }
}

@Composable
private fun PlaylistRow(
    playlist: Playlist,
    onClick: () -> Unit,
) {
    HyperCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
        onClick = onClick,
        contentPadding = PaddingValues(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            HyperCover(
                url = playlist.coverUrl,
                modifier = Modifier.size(58.dp),
                cornerRadius = 14.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    playlist.name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (playlist.songCount > 0) "${playlist.songCount} 首" else "歌单",
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = HyperBlue,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongRow(
    song: Song,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onMoreClick: ((Song) -> Unit)?,
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (isCurrent) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    Color.Transparent
                },
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onMoreClick?.let { callback -> { callback(song) } },
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HyperCover(
            url = song.coverUrl,
            modifier = Modifier.size(48.dp),
            cornerRadius = 12.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    song.name,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isCurrent) HyperBlue else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (song.hasLossless) {
                    Spacer(Modifier.width(6.dp))
                    HyperBadge(
                        text = "SQ",
                        color = XiaomiOrange,
                        backgroundColor = XiaomiOrange.copy(alpha = 0.12f),
                    )
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = if (song.album.isNotBlank()) "${song.artist} · ${song.album}" else song.artist,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (song.durationMs > 0L) {
            Text(
                text = hyperFormatDuration(song.durationMs),
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onMoreClick != null) {
            IconButton(
                onClick = { onMoreClick(song) },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = "更多操作",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun SearchScreen(
    state: AppUiState,
    viewModel: AppViewModel,
) {
    val playback by PlaybackCoordinator.state.collectAsStateWithLifecycle()
    val songActions = rememberSongActions(
        state = state,
        viewModel = viewModel,
        tvFocus = false,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Text(
            "搜索",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::setSearchQuery,
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                placeholder = {
                    Text(
                        "搜索歌曲、歌手",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, tint = HyperBlue)
                },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(
                                Icons.Default.Clear,
                                contentDescription = "清空",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
                colors = hyperTextFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { viewModel.search() }),
            )
            HyperPillButton(
                text = "搜索",
                onClick = viewModel::search,
                primary = true,
                enabled = !state.searching,
            )
        }

        if (state.searching) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = HyperBlue)
            }
        } else {
            state.searchError?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            if (state.searchResults.isEmpty() && state.searchError == null) {
                EmptySearchPlaceholder()
            } else if (state.searchResults.isNotEmpty()) {
                val searchListState = rememberLazyListState()
                val nearListEnd by remember {
                    derivedStateOf {
                        val info = searchListState.layoutInfo
                        val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                        info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 4
                    }
                }
                LaunchedEffect(
                    nearListEnd,
                    state.searchHasMore,
                    state.searching,
                    state.searchLoadingMore,
                ) {
                    if (nearListEnd && state.searchHasMore && !state.searching && !state.searchLoadingMore) {
                        viewModel.loadMoreSearch()
                    }
                }
                SongList(
                    songs = state.searchResults,
                    currentSongId = playback.currentSong?.id,
                    onPlay = { index -> viewModel.play(state.searchResults, index) },
                    onMoreClick = songActions.openSong,
                    listState = searchListState,
                    footer = {
                        SearchLoadMoreFooter(
                            loadingMore = state.searchLoadingMore,
                            hasMore = state.searchHasMore,
                            error = state.searchError,
                            tvFocus = false,
                            onLoadMore = { viewModel.loadMoreSearch(force = true) },
                        )
                    },
                )
            }
        }
    }
}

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

@Composable
private fun EmptySearchPlaceholder() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = "搜索歌曲、歌手",
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
private fun EmptyPlayerPlaceholder(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Default.MusicNote,
            contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.outline,
        )
        Spacer(Modifier.height(12.dp))
        Text("选择一首歌开始播放", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MiniPlayer(
    song: Song,
    playback: PlaybackUiState,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onOpen: () -> Unit,
    onScreensaver: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(RoundedCornerShape(28.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .clickable(onClick = onOpen)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HyperCover(
                url = song.coverUrl,
                modifier = Modifier.size(44.dp),
                cornerRadius = 12.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playback.currentLine?.takeIf { it.isNotBlank() } ?: song.name,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${song.name} · ${song.artist}",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onScreensaver != null) {
                IconButton(onClick = onScreensaver, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Default.Wallpaper,
                        contentDescription = "进入屏保",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
            IconButton(onClick = onNext, modifier = Modifier.size(38.dp)) {
                Icon(
                    Icons.Default.SkipNext,
                    contentDescription = "下一首",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            IconButton(onClick = onToggle, modifier = Modifier.size(40.dp)) {
                val miniPlayerAccent = if (LocalEinkMode.current) {
                    MaterialTheme.colorScheme.primary
                } else {
                    HyperBlue
                }
                if (playback.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = miniPlayerAccent,
                    )
                } else {
                    Icon(
                        if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (playback.isPlaying) "暂停" else "播放",
                        tint = miniPlayerAccent,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FullPlayerScreen(
    onBack: () -> Unit,
    onOpenScreensaver: () -> Unit,
    context: Context,
    playerStyle: String = PlayerStyles.DEFAULT,
    onSearchArtist: (String) -> Unit = {},
) {
    val playback by PlaybackCoordinator.state.collectAsStateWithLifecycle()
    val song = playback.currentSong ?: return
    val positionState = rememberPositionMs()
    var showFullLyrics by remember { mutableStateOf(false) }
    val closeFullLyrics = remember { { showFullLyrics = false } }
    val resolvedPlayerStyle = PlayerStyles.normalize(playerStyle)

    BackHandler(enabled = showFullLyrics) { showFullLyrics = false }

    DisposableEffect(onBack) {
        fullPlayerVisibleForRemote = true
        fullPlayerCloseActionForRemote = onBack
        onDispose {
            fullPlayerVisibleForRemote = false
            if (fullPlayerCloseActionForRemote === onBack) {
                fullPlayerCloseActionForRemote = null
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val screenWidth = maxWidth
        val screenHeight = maxHeight
        val landscape = screenWidth > screenHeight
        if (resolvedPlayerStyle == PlayerStyles.IPOD) {
            IpodPlayerContent(
                playback = playback,
                positionState = positionState,
                context = context,
                onBack = onBack,
                onOpenFullLyrics = { showFullLyrics = true },
                modifier = Modifier.fillMaxSize(),
            )
        } else if (resolvedPlayerStyle == PlayerStyles.WALKMAN) {
            WalkmanPlayerContent(
                playback = playback,
                positionState = positionState,
                context = context,
                onOpenFullLyrics = { showFullLyrics = true },
                modifier = Modifier.fillMaxSize(),
            )
        } else if (landscape) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 36.dp, end = 28.dp, top = 20.dp, bottom = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.42f)
                        .fillMaxHeight()
                        .padding(top = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    val coverSize = minOf(screenWidth * 0.26f, screenHeight * 0.36f)
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        HyperCover(
                            url = song.coverUrl,
                            modifier = Modifier.size(coverSize),
                            cornerRadius = 28.dp,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = song.name,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    ArtistSearchEntry(
                        artist = song.artist,
                        fontSize = 15.sp,
                        onClick = { onSearchArtist(song.artist) },
                    )
                    QualityBadgeRow(playback = playback)
                    Spacer(Modifier.height(6.dp))
                    PlayerControls(
                        playback = playback,
                        context = context,
                        large = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.width(24.dp))
                LyricsQueueSurface(
                    playback = playback,
                    context = context,
                    activeFontSize = 24.sp,
                    inactiveFontSize = 17.sp,
                    corner = 26.dp,
                    modifier = Modifier
                        .weight(0.58f)
                        .fillMaxHeight(),
                    onOpenFullLyrics = { showFullLyrics = true },
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(24.dp))
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                    HyperCover(
                        url = song.coverUrl,
                        modifier = Modifier.size(156.dp),
                        cornerRadius = 26.dp,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = song.name,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(3.dp))
                ArtistSearchEntry(
                    artist = song.artist,
                    fontSize = 14.sp,
                    onClick = { onSearchArtist(song.artist) },
                )
                QualityBadgeRow(playback = playback)
                Spacer(Modifier.height(4.dp))
                PlayerControls(
                    playback = playback,
                    context = context,
                    large = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LyricsQueueSurface(
                    playback = playback,
                    context = context,
                    activeFontSize = 20.sp,
                    inactiveFontSize = 15.sp,
                    corner = 24.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(top = 4.dp),
                    onOpenFullLyrics = { showFullLyrics = true },
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 14.dp, top = 10.dp)
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.ArrowBack,
                contentDescription = "返回",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 14.dp, top = 10.dp)
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .clickable(onClick = onOpenScreensaver),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.Wallpaper,
                contentDescription = "进入屏保",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
        }

        if (showFullLyrics) {
            FullScreenLyricsOverlay(
                context = context,
                onClose = closeFullLyrics,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * 全屏歌词页：沉浸式大字歌词 + 逐字扫色 + 全曲译文显示开关 + 精简播放控制。
 * 独立订阅播放状态与进度，避免与详情页其它区域互相重组。
 */
@Composable
private fun FullScreenLyricsOverlay(
    context: Context,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val eink = LocalEinkMode.current
    val playback by rememberStablePlayback()
    val positionState = rememberPositionMs()
    val song = playback.currentSong ?: return
    val hasTranslation = remember(playback.lyric) {
        playback.lyric?.lines?.any { !it.translation.isNullOrBlank() } == true
    }
    var showTranslation by remember { mutableStateOf(true) }
    val interactionSource = remember { MutableInteractionSource() }
    val backgroundBrush = Brush.verticalGradient(
        listOf(
            MaterialTheme.colorScheme.background,
            lerpColor(
                MaterialTheme.colorScheme.background,
                MaterialTheme.colorScheme.primary,
                0.08f,
            ),
            MaterialTheme.colorScheme.background,
        ),
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (eink) {
                    Modifier.background(MaterialTheme.colorScheme.background)
                } else {
                    Modifier.background(backgroundBrush)
                },
            )
            // 拦截空白区域点击，避免穿透到下层详情页控件
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {},
            ),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 18.dp, top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.ArrowBack,
                        contentDescription = "退出全屏歌词",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.name,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = song.artist,
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (hasTranslation) {
                    LyricTogglePill(
                        text = if (showTranslation) "译文 开" else "译文 关",
                        selected = showTranslation,
                        onClick = { showTranslation = !showTranslation },
                        tvFocus = false,
                    )
                } else {
                    Text(
                        text = "暂无内置译文",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
            LyricsView(
                lyric = playback.lyric,
                currentLineIndex = playback.currentLineIndex,
                loading = playback.isLoading,
                onSeek = { ms -> PlaybackCoordinator.seekTo(context, ms) },
                activeFontSize = 26.sp,
                inactiveFontSize = 18.sp,
                positionState = positionState,
                lyricOffsetMs = playback.lyricOffsetMs,
                translationFontSize = 16.sp,
                showTranslation = showTranslation,
                showAllTranslations = true,
                scrollAnchorLines = 4,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { PlaybackCoordinator.previous(context) },
                    enabled = playback.hasPrevious,
                ) {
                    Icon(
                        Icons.Default.SkipPrevious,
                        contentDescription = "上一首",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Spacer(Modifier.width(18.dp))
                Surface(
                    shape = CircleShape,
                    color = if (eink) MaterialTheme.colorScheme.primary else HyperBlue,
                    modifier = Modifier.size(52.dp),
                ) {
                    val contentColor = if (eink) MaterialTheme.colorScheme.onPrimary else Color.White
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { PlaybackCoordinator.toggle(context) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (playback.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp,
                                color = contentColor,
                            )
                        } else {
                            Icon(
                                if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (playback.isPlaying) "暂停" else "播放",
                                tint = contentColor,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.width(18.dp))
                IconButton(
                    onClick = { PlaybackCoordinator.next(context) },
                    enabled = playback.hasNext,
                ) {
                    Icon(
                        Icons.Default.SkipNext,
                        contentDescription = "下一首",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        }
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
private fun QualityBadgeRow(playback: PlaybackUiState) {
    Row(
        modifier = Modifier.padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!playback.quality.isNullOrBlank()) {
            HyperBadge(
                text = playback.quality ?: "",
                color = HyperBlue,
                backgroundColor = MaterialTheme.colorScheme.primaryContainer,
            )
        }
        if (playback.fromCache) {
            HyperBadge(
                text = "已缓存",
                color = HyperGreen,
                backgroundColor = HyperGreen.copy(alpha = 0.12f),
            )
        }
    }
}

@Composable
internal fun LyricsQueueSurface(
    playback: PlaybackUiState,
    context: Context,
    activeFontSize: TextUnit,
    inactiveFontSize: TextUnit,
    corner: Dp,
    modifier: Modifier = Modifier,
    tvFocus: Boolean = false,
    onOpenFullLyrics: (() -> Unit)? = null,
) {
    var queueMode by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(corner),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LyricTogglePill(
                    text = "歌词",
                    selected = !queueMode,
                    onClick = { queueMode = false },
                    tvFocus = tvFocus,
                )
                LyricTogglePill(
                    text = "队列 ${playback.queue.size}",
                    selected = queueMode,
                    onClick = { queueMode = true },
                    tvFocus = tvFocus,
                )
                if (onOpenFullLyrics != null) {
                    Spacer(Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .clickable(onClick = onOpenFullLyrics),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.Fullscreen,
                            contentDescription = "全屏歌词",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            if (queueMode) {
                if (playback.queue.isEmpty()) {
                    EmptyHint("当前播放队列为空")
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        itemsIndexed(
                            playback.queue,
                            key = { idx, s -> "${s.id}-$idx" },
                        ) { idx, item ->
                            val current = idx == playback.index
                            val shape = RoundedCornerShape(14.dp)
                            val rowModifier = if (tvFocus) {
                                Modifier
                                    .background(
                                        if (current) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                        shape,
                                    )
                                    .tvFocusable(
                                        shape = shape,
                                        onClick = { PlaybackCoordinator.play(context, playback.queue, idx) },
                                    )
                            } else {
                                Modifier
                                    .clip(shape)
                                    .background(
                                        if (current) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                    )
                                    .clickable { PlaybackCoordinator.play(context, playback.queue, idx) }
                            }
                            Row(
                                modifier = rowModifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${idx + 1}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(28.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        item.name,
                                        fontSize = 15.sp,
                                        fontWeight = if (current) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        item.artist,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (current) {
                                    Text(
                                        "正在播放",
                                        fontSize = 12.sp,
                                        color = if (LocalEinkMode.current) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            HyperBlue
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                LyricsView(
                    lyric = playback.lyric,
                    currentLineIndex = playback.currentLineIndex,
                    loading = playback.isLoading,
                    onSeek = { ms -> PlaybackCoordinator.seekTo(context, ms) },
                    activeFontSize = activeFontSize,
                    inactiveFontSize = inactiveFontSize,
                    positionMs = playback.positionMs,
                    lyricOffsetMs = playback.lyricOffsetMs,
                    translationFontSize = if (activeFontSize.value >= 26f) 18.sp else 16.sp,
                    tvFocus = tvFocus,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun LyricTogglePill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    tvFocus: Boolean,
) {
    val eink = LocalEinkMode.current
    val shape = RoundedCornerShape(50)
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val innerModifier = if (tvFocus) {
        Modifier.tvFocusable(shape = shape, onClick = onClick)
    } else {
        Modifier.clickable(onClick = onClick)
    }
    Box(
        modifier = Modifier
            .background(bg, shape)
            .then(innerModifier)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) {
                if (eink) MaterialTheme.colorScheme.primary else HyperBlue
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
private fun PlayerControls(
    playback: PlaybackUiState,
    context: Context,
    modifier: Modifier = Modifier,
    large: Boolean = false,
) {
    val song = playback.currentSong ?: return
    val eink = LocalEinkMode.current
    val playButtonColor = if (eink) MaterialTheme.colorScheme.primary else HyperBlue
    val playContentColor = if (eink) MaterialTheme.colorScheme.onPrimary else Color.White
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        HyperTouchSeekBar(
            positionMs = playback.positionMs,
            durationMs = playback.durationMs,
            onSeek = { targetMs -> PlaybackCoordinator.seekTo(context, targetMs) },
            modifier = Modifier.fillMaxWidth(),
            large = large,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (large) 28.dp else 22.dp),
            modifier = Modifier.padding(vertical = 2.dp),
        ) {
            IconButton(
                onClick = { PlaybackCoordinator.previous(context) },
                enabled = playback.hasPrevious,
            ) {
                Icon(
                    Icons.Default.SkipPrevious,
                    contentDescription = "上一首",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = if (large) Modifier.size(32.dp) else Modifier,
                )
            }
            Surface(
                shape = CircleShape,
                color = playButtonColor,
                modifier = Modifier.size(if (large) 60.dp else 54.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { PlaybackCoordinator.toggle(context) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (playback.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 2.5.dp,
                            color = playContentColor,
                        )
                    } else {
                        Icon(
                            if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (playback.isPlaying) "暂停" else "播放",
                            modifier = Modifier.size(if (large) 38.dp else 32.dp),
                            tint = playContentColor,
                        )
                    }
                }
            }
            IconButton(
                onClick = { PlaybackCoordinator.next(context) },
                enabled = playback.hasNext,
            ) {
                Icon(
                    Icons.Default.SkipNext,
                    contentDescription = "下一首",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = if (large) Modifier.size(32.dp) else Modifier,
                )
            }
        }
        if (large) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { PlaybackCoordinator.cycleRepeatMode(context) }) {
                    Text(
                        when (playback.repeatMode) {
                            "one" -> "单曲循环"
                            "all" -> "列表循环"
                            else -> "顺序播放"
                        },
                        fontSize = 12.sp,
                        color = if (playback.repeatMode != "off") {
                            if (eink) MaterialTheme.colorScheme.primary else HyperBlue
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                TextButton(onClick = { PlaybackCoordinator.toggleShuffle(context) }) {
                    Text(
                        if (playback.shuffleEnabled) "随机：开" else "随机：关",
                        fontSize = 12.sp,
                        color = if (playback.shuffleEnabled) {
                            if (eink) MaterialTheme.colorScheme.primary else HyperBlue
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
        playback.error?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                fontSize = if (large) 12.sp else 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun PlayerPanel(
    playback: PlaybackUiState,
    modifier: Modifier = Modifier,
    onOpenFull: (() -> Unit)? = null,
    onOpenScreensaver: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val song = playback.currentSong
    if (song == null) {
        EmptyPlayerPlaceholder(modifier = modifier)
        return
    }
    Box(modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HyperCover(
                url = song.coverUrl,
                modifier = Modifier.size(156.dp),
                cornerRadius = 24.dp,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = playback.currentLine?.takeIf { it.isNotBlank() } ?: song.name,
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${song.name} · ${song.artist}",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            QualityBadgeRow(playback = playback)
            Spacer(Modifier.height(6.dp))
            PlayerControls(
                playback = playback,
                context = context,
                modifier = Modifier.fillMaxWidth(),
            )
            LyricsView(
                lyric = playback.lyric,
                currentLineIndex = playback.currentLineIndex,
                loading = playback.isLoading,
                onSeek = { ms -> PlaybackCoordinator.seekTo(context, ms) },
                positionMs = playback.positionMs,
                lyricOffsetMs = playback.lyricOffsetMs,
                activeFontSize = 16.sp,
                inactiveFontSize = 13.5.sp,
                translationFontSize = 13.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = 4.dp),
            )
        }
        if (onOpenFull != null || onOpenScreensaver != null) {
            Row(
                modifier = Modifier.align(Alignment.TopEnd),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val headerAccent = if (LocalEinkMode.current) {
                    MaterialTheme.colorScheme.primary
                } else {
                    HyperBlue
                }
                if (onOpenScreensaver != null) {
                    IconButton(onClick = onOpenScreensaver) {
                        Icon(
                            Icons.Default.Wallpaper,
                            contentDescription = "进入屏保",
                            tint = headerAccent,
                        )
                    }
                }
                if (onOpenFull != null) {
                    IconButton(onClick = onOpenFull) {
                        Icon(
                            Icons.Default.Fullscreen,
                            contentDescription = "全屏歌词",
                            tint = headerAccent,
                        )
                    }
                }
            }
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

