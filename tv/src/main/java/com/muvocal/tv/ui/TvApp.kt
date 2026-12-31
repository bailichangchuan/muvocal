package com.muvocal.tv.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.muvocal.app.data.UpdateInfo
import com.muvocal.app.ui.AppViewModel
import com.muvocal.app.ui.LibraryTab
import com.muvocal.app.ui.LocalEinkMode
import com.muvocal.app.ui.MainTab
import com.muvocal.app.ui.MuVocalTheme
import com.muvocal.app.ui.TvFullPlayerScreen
import com.muvocal.app.ui.TvLoginScreen
import com.muvocal.app.ui.TvMainScreen
import com.muvocal.app.ui.TvScreensaverScreen
import com.muvocal.app.ui.detailQuickSettingsOpenForRemote
import com.muvocal.app.ui.fullPlayerVisibleForRemote
import com.muvocal.app.ui.lastUserActivityAtMs
import com.muvocal.app.ui.rememberCurrentSong
import com.muvocal.app.ui.rememberIsPlaying
import com.muvocal.app.ui.tvFullPlayerMenuAction
import com.muvocal.app.ui.tvMenuKeyAction
import com.muvocal.app.ui.tvModeEnabledForRemote
import com.muvocal.app.ui.tvScreensaverControlsAction
import com.muvocal.app.ui.tvScreensaverDismissAction
import com.muvocal.app.ui.tvScreensaverVisibleForRemote
import com.muvocal.app.ui.tvMainPageFocusRequester
import com.muvocal.app.ui.tvRemoteEntryFocusRequester
import com.muvocal.app.ui.tvRemoteOpenAction
import com.muvocal.app.ui.tvSettingsFocusRequester
import com.muvocal.app.ui.tvSettingsKeyAction
import com.muvocal.tv.remote.RemoteControlServer
import com.muvocal.tv.remote.RemoteControlBridge
import kotlinx.coroutines.delay

/**
 * 独立电视端应用根界面：只包含电视大屏交互（D-pad 焦点、屏保、全屏歌词、手机遥控），
 * 不包含手机/平板/墨水屏布局。
 */
@Composable
fun TvApp(
    bridge: RemoteControlBridge,
    viewModel: AppViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val currentSong by rememberCurrentSong()
    val isPlaying by rememberIsPlaying()
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val remoteVisible by bridge.remoteVisible.collectAsStateWithLifecycle()
    val serverState by RemoteControlServer.state.collectAsStateWithLifecycle()
    var welcomeLoginDismissed by remember { mutableStateOf(false) }
    var wasRemoteVisible by remember { mutableStateOf(false) }
    val showLogin = state.reauthMode || (!state.loggedIn && !welcomeLoginDismissed)

    LaunchedEffect(remoteVisible) {
        if (remoteVisible) {
            wasRemoteVisible = true
        } else if (wasRemoteVisible) {
            wasRemoteVisible = false
            delay(40)
            val pageRestored = tvMainPageFocusRequester?.let { runCatching { it.requestFocus() }.isSuccess } == true
            if (!pageRestored) {
                val settingsRestored = tvSettingsFocusRequester?.let { runCatching { it.requestFocus() }.isSuccess } == true
                if (!settingsRestored) {
                    tvRemoteEntryFocusRequester?.let { runCatching { it.requestFocus() } }
                }
            }
        }
    }

    val fullPlayerOpen = state.showFullPlayer && currentSong != null && !showLogin
    var wasFullPlayerOpen by remember { mutableStateOf(false) }
    LaunchedEffect(fullPlayerOpen) {
        if (fullPlayerOpen) {
            wasFullPlayerOpen = true
        } else if (wasFullPlayerOpen) {
            wasFullPlayerOpen = false
            delay(40)
            val pageRestored = tvMainPageFocusRequester?.let { runCatching { it.requestFocus() }.isSuccess } == true
            if (!pageRestored) {
                tvRemoteEntryFocusRequester?.let { runCatching { it.requestFocus() } }
            }
        }
    }

    BackHandler(enabled = showLogin) {
        if (state.reauthMode) viewModel.cancelReauth() else welcomeLoginDismissed = true
    }
    BackHandler(
        enabled = !showLogin && !remoteVisible && !state.screensaverVisible &&
            !(state.showFullPlayer && currentSong != null) &&
            (state.tab != MainTab.LIBRARY || state.libraryTab != LibraryTab.PLAYLISTS),
    ) {
        if (state.tab != MainTab.LIBRARY) {
            viewModel.setTab(MainTab.LIBRARY)
        } else {
            viewModel.openPlaylists()
        }
    }
    LaunchedEffect(showLogin, state.loggedIn, state.qrInfo, state.qrLoading, state.qrStatusText) {
        if (showLogin && !state.loggedIn && !state.reauthMode &&
            state.qrInfo == null && !state.qrLoading && state.qrStatusText.isBlank()
        ) {
            viewModel.startQrLogin()
        }
    }
    LaunchedEffect(state.loggedIn) {
        if (state.loggedIn) welcomeLoginDismissed = false
    }

    LaunchedEffect(state.infoMessage) {
        val message = state.infoMessage
        if (!message.isNullOrBlank()) {
            viewModel.clearInfoMessage()
            snackbarHostState.showSnackbar(message = message, duration = SnackbarDuration.Short)
        }
    }
    LaunchedEffect(state.message) {
        val message = state.message
        if (!message.isNullOrBlank()) {
            viewModel.dismissMessage()
            snackbarHostState.showSnackbar(message = message, duration = SnackbarDuration.Short)
        }
    }

    DisposableEffect(viewModel, bridge) {
        tvModeEnabledForRemote = true
        tvMenuKeyAction = action@{
            val currentState = viewModel.state.value
            if (currentState.screensaverVisible) {
                viewModel.setScreensaverVisible(false)
                return@action true
            }
            if (bridge.remoteVisible.value) {
                bridge.setRemoteVisible(false)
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
            if (bridge.remoteVisible.value) {
                bridge.setRemoteVisible(false)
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
        tvRemoteOpenAction = {
            bridge.setRemoteVisible(true)
        }
        onDispose {
            tvMenuKeyAction = null
            tvSettingsKeyAction = null
            tvScreensaverDismissAction = null
            tvRemoteOpenAction = null
            tvModeEnabledForRemote = false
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
        showLogin,
    ) {
        if (showLogin || !state.loggedIn || state.reauthMode || currentSong == null ||
            !isPlaying || state.tvScreensaverTimeoutMin <= 0 || state.screensaverVisible
        ) {
            return@LaunchedEffect
        }
        lastUserActivityAtMs = System.currentTimeMillis()
        val timeoutMs = state.tvScreensaverTimeoutMin * 60_000L
        while (true) {
            delay(5_000L)
            if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                lastUserActivityAtMs = System.currentTimeMillis()
                continue
            }
            if (detailQuickSettingsOpenForRemote || bridge.remoteVisible.value) {
                lastUserActivityAtMs = System.currentTimeMillis()
                continue
            }
            if (System.currentTimeMillis() - lastUserActivityAtMs >= timeoutMs) {
                viewModel.setScreensaverVisible(true)
                break
            }
        }
    }

    val darkTheme = state.darkModeMode != "light"
    MuVocalTheme(darkTheme = darkTheme) {
        CompositionLocalProvider(LocalEinkMode provides false) {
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
                                awaitPointerEvent(PointerEventPass.Initial)
                                lastUserActivityAtMs = System.currentTimeMillis()
                            }
                        }
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .focusProperties {
                            canFocus = !(remoteVisible || (state.showFullPlayer && currentSong != null))
                        },
                ) {
                    when {
                        showLogin -> {
                            TvLoginScreen(
                                state = state,
                                onRefresh = { viewModel.startQrLogin() },
                                onCancelReauth = if (state.reauthMode) {
                                    { viewModel.cancelReauth() }
                                } else {
                                    { welcomeLoginDismissed = true }
                                },
                            )
                        }
                        else -> {
                            TvMainScreen(
                                state = state,
                                viewModel = viewModel,
                                onOpenRemote = { bridge.setRemoteVisible(true) },
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = state.showFullPlayer && currentSong != null && !showLogin,
                    enter = slideInVertically(
                        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                    ) { height -> height } + fadeIn(animationSpec = tween(durationMillis = 220)),
                    exit = slideOutVertically(
                        animationSpec = tween(durationMillis = 260, easing = FastOutLinearInEasing),
                    ) { height -> height * 2 / 3 } + fadeOut(animationSpec = tween(durationMillis = 200)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    BackHandler { viewModel.setFullPlayer(false) }
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        TvFullPlayerScreen(
                            onBack = { viewModel.setFullPlayer(false) },
                            viewModel = viewModel,
                        )
                    }
                }

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 100.dp),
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
                    visible = state.screensaverVisible && currentSong != null && !showLogin,
                    enter = fadeIn(animationSpec = tween(durationMillis = 750)),
                    exit = fadeOut(animationSpec = tween(durationMillis = 420)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    CompositionLocalProvider(LocalEinkMode provides false) {
                        TvScreensaverScreen(
                            accentColor = MaterialTheme.colorScheme.primary,
                            initialHighlightStyle = state.lyricHighlightStyle,
                            initialScene = state.screensaverScene,
                            onDismiss = { viewModel.setScreensaverVisible(false) },
                            onSceneChange = viewModel::setScreensaverScene,
                        )
                    }
                }

                if (remoteVisible) {
                    TvRemoteControlOverlay(
                        serverState = serverState,
                        onDismiss = { bridge.setRemoteVisible(false) },
                    )
                }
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
