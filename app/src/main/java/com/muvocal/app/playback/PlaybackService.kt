package com.muvocal.app.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.muvocal.app.AppContainer
import com.muvocal.app.MainActivity
import com.muvocal.app.R
import com.muvocal.app.data.AppSettings
import com.muvocal.app.data.AudioUrlVerifier
import com.muvocal.app.data.CachedAudioItem
import com.muvocal.app.data.ListeningTracker
import com.muvocal.app.data.ResolvedAudio
import com.muvocal.app.data.SessionExpiredException
import com.muvocal.app.data.Song
import com.muvocal.app.lyrics.ChineseScriptConverter
import com.muvocal.app.lyrics.LyricDoc
import com.muvocal.app.widget.LyricWidgetProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var exoPlayer: ExoPlayer? = null
    private var queuePlayer: QueuePlayer? = null
    private var mediaSession: MediaSession? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var tickerJob: Job? = null
    private val serviceSettings by lazy { AppSettings(applicationContext) }
    private val listeningTracker by lazy { ListeningTracker(AppContainer.listeningHistory) }
    private var lastTickerWasPlaying = false

    private var queue: List<Song> = emptyList()
    private var currentIndex: Int = -1
    private var currentSong: Song? = null
    private var lyricDoc: LyricDoc? = null
    private var rawLyricDoc: LyricDoc? = null
    private var currentLineIndex: Int = -2
    private var currentLineText: String? = null
    private var currentQuality: String? = null
    private var currentFromCache: Boolean = false
    private var loadJob: Job? = null
    private var floatingOverlay: FloatingLyricsOverlay? = null
    private var lastBluetoothStandardApplied: Boolean? = null
    private var cachedItemForCurrent: CachedAudioItem? = null
    private var pendingExpectedDurationMs: Long = 0L
    private var durationVerifiedForCurrent: Boolean = true
    private var urlRefreshRetries: Int = 0
    private val triedUrlsForCurrent = LinkedHashSet<String>()
    private var equalizer: android.media.audiofx.Equalizer? = null
    private var attachedAudioSessionId: Int = 0

    override fun onCreate() {
        super.onCreate()
        AppContainer.init(applicationContext)
        createNotificationChannel()
        floatingOverlay = FloatingLyricsOverlay(applicationContext)

        val defaultProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(CHANNEL_ID)
            .setChannelName(R.string.media_channel_name)
            .build()
        setMediaNotificationProvider(defaultProvider)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        exoPlayer = player
        applyEqualizer()

        val forwarding = QueuePlayer(
            player = player,
            onNext = { playNext() },
            onPrevious = { playPrevious() },
            canNext = {
                queue.isNotEmpty() && (
                    currentIndex + 1 < queue.size ||
                        PlaybackCoordinator.state.value.repeatMode == "all" ||
                        PlaybackCoordinator.state.value.shuffleEnabled
                    )
            },
            canPrevious = { queue.isNotEmpty() && currentIndex >= 0 },
        )
        queuePlayer = forwarding

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                PlaybackCoordinator.update { it.copy(isPlaying = isPlaying) }
                pushWidgetState(isPlaying = isPlaying)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    verifyDecodedAudioDuration(player)
                } else if (playbackState == Player.STATE_ENDED) {
                    if (PlaybackCoordinator.state.value.repeatMode == "one") {
                        player.seekTo(0L)
                        player.play()
                    } else {
                        playNext(manual = false)
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e(TAG, "playback error code=${error.errorCode} ${error.errorCodeName}: ${error.message}", error)
                if (tryRecoverNetworkPlayback(error)) return
                PlaybackCoordinator.update {
                    it.copy(
                        isPlaying = false,
                        isLoading = false,
                        error = "播放失败（${error.errorCode}）：${friendlyPlayerError(error)}",
                    )
                }
            }
        })

        val session = MediaSession.Builder(this, forwarding)
            .setSessionActivity(buildSessionActivity())
            .build()
        mediaSession = session
        addSession(session)

        startTicker()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY -> {
                showForegroundNotification("MuVocal", "正在加载播放…")
                queue = PlaybackCoordinator.pendingQueue
                val index = PlaybackCoordinator.pendingIndex
                if (queue.isNotEmpty() && index in queue.indices) {
                    startPlayback(index)
                } else {
                    stopServiceSafely(startId)
                }
            }
            ACTION_SYNC_QUEUE -> {
                val state = PlaybackCoordinator.state.value
                if (state.queue.isNotEmpty() && state.index in state.queue.indices) {
                    queue = state.queue
                    currentIndex = state.index
                    currentSong = state.currentSong
                }
                finishNonPlaybackStart(startId)
            }
            ACTION_TOGGLE -> {
                syncQueueFromCoordinatorIfNeeded()
                if (currentSong == null && exoPlayer?.currentMediaItem == null) {
                    stopServiceSafely(startId)
                } else {
                    ensureForegroundForExternalAction()
                    togglePlayback()
                }
            }
            ACTION_NEXT -> {
                syncQueueFromCoordinatorIfNeeded()
                if (queue.isEmpty() || currentIndex !in queue.indices) {
                    stopServiceSafely(startId)
                } else {
                    ensureForegroundForExternalAction()
                    playNext(manual = true)
                }
            }
            ACTION_PREVIOUS -> {
                syncQueueFromCoordinatorIfNeeded()
                if (queue.isEmpty() || currentIndex !in queue.indices) {
                    stopServiceSafely(startId)
                } else {
                    ensureForegroundForExternalAction()
                    playPrevious()
                }
            }
            ACTION_REFRESH_METADATA -> {
                applyLyricScriptMode()
                applyMetadata()
                finishNonPlaybackStart(startId)
            }
            ACTION_APPLY_PLAYBACK_OPTIONS -> {
                val speed = PlaybackCoordinator.state.value.playbackSpeed
                exoPlayer?.setPlaybackSpeed(speed)
                applyEqualizer()
                applyLyricScriptMode()
                applyMetadata()
                finishNonPlaybackStart(startId)
            }
            ACTION_SEEK -> {
                val position = intent.getLongExtra(EXTRA_POSITION_MS, 0L)
                exoPlayer?.seekTo(position.coerceAtLeast(0L))
                PlaybackCoordinator.update { it.copy(positionMs = position.coerceAtLeast(0L)) }
                finishNonPlaybackStart(startId)
            }
            ACTION_STOP -> {
                stopPlayback()
                stopServiceSafely(startId)
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun syncQueueFromCoordinatorIfNeeded() {
        if (currentSong != null && queue.isNotEmpty()) return
        val state = PlaybackCoordinator.state.value
        if (state.queue.isNotEmpty() && state.currentSong != null && state.index in state.queue.indices) {
            queue = state.queue
            currentIndex = state.index
            currentSong = state.currentSong
        }
    }

    private fun ensureForegroundForExternalAction() {
        val song = currentSong
        showForegroundNotification(
            song?.name ?: getString(R.string.app_name),
            currentLineText ?: song?.artist.orEmpty(),
        )
    }

    private fun finishNonPlaybackStart(startId: Int) {
        if (exoPlayer?.currentMediaItem != null || currentSong != null) {
            ensureForegroundForExternalAction()
        } else {
            stopServiceSafely(startId)
        }
    }

    /**
     * startForegroundService() 启动的服务即使立即退出也必须先调用 startForeground，
     * 否则 Android 12+ / HyperOS 会抛 ForegroundServiceDidNotStartInTimeException 导致进程崩溃。
     */
    private fun stopServiceSafely(startId: Int) {
        runCatching { showForegroundNotification(getString(R.string.app_name), "") }
        stopForeground(Service.STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    private fun applyLyricScriptMode() {
        val source = rawLyricDoc ?: return
        val mode = PlaybackCoordinator.state.value.lyricScriptMode
        val converted = ChineseScriptConverter.convertDoc(source, mode)
        lyricDoc = converted
        val position = exoPlayer?.currentPosition?.coerceAtLeast(0L)
            ?: PlaybackCoordinator.state.value.positionMs
        val offset = PlaybackCoordinator.state.value.lyricOffsetMs
        val lineIndex = converted.lineIndexAt(position + offset)
        currentLineIndex = lineIndex
        currentLineText = converted.lines.getOrNull(lineIndex)?.text?.takeIf { it.isNotBlank() }
        PlaybackCoordinator.update {
            it.copy(lyric = converted, currentLine = currentLineText, currentLineIndex = lineIndex)
        }
    }

    private fun pushWidgetState(isPlaying: Boolean = exoPlayer?.isPlaying == true) {
        runCatching {
            LyricWidgetProvider.pushState(
                context = applicationContext,
                lyricLine = currentLineText,
                song = currentSong,
                isPlaying = isPlaying,
            )
        }.onFailure { Log.w(TAG, "widget update failed: ${it.message}") }
    }

    private fun showForegroundNotification(title: String, text: String) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_music_note)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .build()
        startForeground(NOTIFICATION_ID, notification)
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.media_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun startPlayback(index: Int) {
        urlRefreshRetries = 0
        triedUrlsForCurrent.clear()
        queue.getOrNull(index)?.let { listeningTracker.onSongStarted(it, it.durationMs) }
        startPlaybackInternal(index, fromRecovery = false, forceNetwork = false)
    }

    private fun startPlaybackInternal(index: Int, fromRecovery: Boolean, forceNetwork: Boolean) {
        val song = queue.getOrNull(index) ?: return
        loadJob?.cancel()
        queuePlayer?.setDynamicMetadata(null)
        exoPlayer?.let { player ->
            player.volume = 1f
            if (player.isPlaying) player.pause()
            player.stop()
            player.clearMediaItems()
        }
        currentIndex = index
        currentSong = song
        lyricDoc = null
        rawLyricDoc = null
        currentLineIndex = -2
        currentLineText = null
        currentQuality = null
        cachedItemForCurrent = null
        pendingExpectedDurationMs = if (song.isLocal) 0L else song.durationMs
        durationVerifiedForCurrent = song.isLocal || song.durationMs <= 0L
        PlaybackCoordinator.update {
            it.copy(
                queue = queue,
                index = index,
                currentSong = song,
                isLoading = true,
                isPlaying = false,
                positionMs = 0L,
                durationMs = song.durationMs,
                lyric = null,
                currentLine = null,
                currentLineIndex = -1,
                quality = null,
                error = null,
            )
        }

        loadJob = scope.launch {
            val repository = AppContainer.repository
            val cacheManager = AppContainer.cacheManager
            val localUri = song.localUri
            var fromCache = false
            val audio: ResolvedAudio = if (!localUri.isNullOrBlank()) {
                ResolvedAudio(url = localUri, quality = "local")
            } else {
                val cached = if (forceNetwork) null else cacheManager.find(song)
                val cachedFile = cached?.let { cacheManager.fileFor(it.fileName) }
                if (cached != null && cachedFile != null && cachedFile.isFile && cachedFile.length() > 0L) {
                    fromCache = true
                    cachedItemForCurrent = cached
                    cacheManager.markUsed(cached)
                    ResolvedAudio(url = Uri.fromFile(cachedFile).toString(), quality = cached.quality)
                } else {
                    try {
                        val resolved = resolveFreshUrl(repository, song, excludeTried = true)
                        triedUrlsForCurrent.add(resolved.url)
                        if (cacheManager.state.value.autoCacheEnabled) {
                            cacheManager.cache(song, resolved.url, resolved.quality)
                        }
                        resolved
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "start playback failed: ${e.javaClass.simpleName} ${e.message}")
                        if (currentSong?.id == song.id) {
                            val message = e.message ?: "播放失败"
                            if (e is SessionExpiredException) {
                                PlaybackCoordinator.markSessionExpired(applicationContext, message)
                            } else {
                                PlaybackCoordinator.update {
                                    it.copy(isLoading = false, isPlaying = false, error = message)
                                }
                            }
                            showForegroundNotification(song.name, message)
                        }
                        return@launch
                    }
                }
            }
            if (currentSong?.id != song.id) return@launch
            try {
                lyricDoc = null
                currentQuality = audio.quality
                currentFromCache = fromCache
                currentLineIndex = -2
                currentLineText = null

                val metadata = buildMetadata(song, null)
                val item = MediaItem.Builder()
                    .setUri(audio.url)
                    .setMediaId(song.id)
                    .setMediaMetadata(metadata)
                    .build()
                val player = exoPlayer ?: return@launch
                // 未核验真实时长前静音起播：宁可首帧延迟，也不让错曲音频被用户听见。
                player.volume = if (durationVerifiedForCurrent) 1f else 0f
                player.setMediaItem(item)
                player.setPlaybackSpeed(PlaybackCoordinator.state.value.playbackSpeed)
                player.prepare()
                player.play()
                PlaybackCoordinator.update {
                    it.copy(
                        isLoading = false,
                        lyric = null,
                        quality = qualityLabel(audio.quality, fromCache),
                        fromCache = fromCache,
                        durationMs = if (song.durationMs > 0) song.durationMs else it.durationMs,
                        error = null,
                    )
                }
                pushWidgetState(isPlaying = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "start playback failed: ${e.message}", e)
                PlaybackCoordinator.update {
                    it.copy(
                        isLoading = false,
                        isPlaying = false,
                        error = e.message ?: "播放失败",
                    )
                }
                showForegroundNotification(song.name, e.message ?: "播放失败")
                return@launch
            }

            val lyric = if (song.isLocal) {
                withContext(Dispatchers.IO) {
                    runCatching { AppContainer.localScanner.loadSidecarLyric(song) }.getOrNull()
                }
            } else {
                withContext(Dispatchers.IO) {
                    runCatching { repository.getLyric(song) }.getOrNull()
                }
            }
            if (currentSong?.id != song.id) return@launch
            rawLyricDoc = lyric
            val mode = PlaybackCoordinator.state.value.lyricScriptMode
            val convertedLyric = lyric?.let { ChineseScriptConverter.convertDoc(it, mode) }
            lyricDoc = convertedLyric
            currentLineIndex = -2
            currentLineText = null
            PlaybackCoordinator.update { it.copy(lyric = convertedLyric) }
        }
    }

    private suspend fun resolveFreshUrl(
        repository: com.muvocal.app.data.KugouRepository,
        song: Song,
        excludeTried: Boolean,
    ): ResolvedAudio {
        val preferred = PlaybackCoordinator.state.value.preferredQuality
        val excluded = if (excludeTried) triedUrlsForCurrent.toSet() else emptySet()
        return try {
            repository.resolveUrl(song, preferred, excludedUrls = excluded)
        } catch (e: com.muvocal.app.data.KugouException) {
            // 候选链接已全部试过一遍时，重新拉一遍新签名链接（CDN 签名参数随时间变化）。
            if (excluded.isNotEmpty()) repository.resolveUrl(song, preferred, excludedUrls = emptySet()) else throw e
        }
    }

    private fun verifyDecodedAudioDuration(player: ExoPlayer) {
        val song = currentSong ?: return
        if (song.isLocal || pendingExpectedDurationMs <= 0L) {
            durationVerifiedForCurrent = true
            player.volume = 1f
            return
        }
        val actual = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: return
        if (AudioUrlVerifier.isPlayerDurationCompatible(pendingExpectedDurationMs, actual)) {
            durationVerifiedForCurrent = true
            player.volume = 1f
            Log.d(TAG, "duration verified ok expected=${pendingExpectedDurationMs}ms actual=${actual}ms")
            return
        }
        durationVerifiedForCurrent = false
        player.volume = 1f
        player.pause()
        val expectedSec = pendingExpectedDurationMs / 1000
        val actualSec = actual / 1000
        Log.w(TAG, "wrong audio blocked: song=${song.name} expected=${expectedSec}s actual=${actualSec}s fromCache=$currentFromCache")
        when {
            currentFromCache && cachedItemForCurrent != null && urlRefreshRetries < 2 -> {
                urlRefreshRetries++
                AppContainer.cacheManager.delete(cachedItemForCurrent!!.cacheKey)
                cachedItemForCurrent = null
                startPlaybackInternal(currentIndex, fromRecovery = true, forceNetwork = true)
            }
            urlRefreshRetries < 2 -> {
                urlRefreshRetries++
                PlaybackCoordinator.update {
                    it.copy(isLoading = true, error = "检测到音源与曲目版本不一致，正在自动切换正确音源…")
                }
                startPlaybackInternal(currentIndex, fromRecovery = true, forceNetwork = true)
            }
            else -> {
                PlaybackCoordinator.update {
                    it.copy(
                        isLoading = false,
                        isPlaying = false,
                        error = "音频与歌曲信息不一致（期望 ${expectedSec}s，实际 ${actualSec}s），已停止防止串歌，请换版本或重新扫码",
                    )
                }
            }
        }
    }

    private fun tryRecoverNetworkPlayback(error: PlaybackException): Boolean {
        val song = currentSong ?: return false
        if (song.isLocal || currentFromCache) return false
        val recoverable = when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
            -> true
            else -> false
        }
        if (!recoverable || urlRefreshRetries >= 2 || currentIndex < 0) return false
        urlRefreshRetries++
        Log.w(TAG, "auto refresh CDN url (attempt $urlRefreshRetries) after error ${error.errorCode}")
        PlaybackCoordinator.update {
            it.copy(isLoading = true, error = "链接已失效，正在重新获取播放地址…")
        }
        startPlaybackInternal(currentIndex, fromRecovery = true, forceNetwork = true)
        return true
    }

    private fun friendlyPlayerError(error: PlaybackException): String = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "播放地址已过期或服务器拒绝访问"
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED -> "网络连接失败，请检查网络"
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "网络请求超时，请稍后重试"
        PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE -> "服务器返回的内容不是音频"
        PlaybackException.ERROR_CODE_DECODING_FAILED -> "音频解码失败，可能是特殊封装格式"
        else -> error.message ?: error.errorCodeName
    }

    private fun applyEqualizer() {
        runCatching {
            val settings = serviceSettings
            if (!settings.eqEnabled) {
                equalizer?.release()
                equalizer = null
                attachedAudioSessionId = 0
                return
            }
            val player = exoPlayer ?: return
            val sessionId = player.audioSessionId
            if (sessionId == 0) return
            if (equalizer != null && attachedAudioSessionId == sessionId) return
            equalizer?.release()
            val eq = android.media.audiofx.Equalizer(0, sessionId)
            val range = eq.bandLevelRange
            val bandCount = eq.numberOfBands.toInt()
            if (bandCount > 0) {
                for (band in 0 until bandCount) {
                    val b = band.toShort()
                    val gainMilliB = when (band) {
                        0 -> 1800
                        1 -> 900
                        bandCount - 1 -> 700
                        else -> 0
                    }.coerceIn(range[0].toInt(), range[1].toInt()).toShort()
                    eq.setBandLevel(b, gainMilliB)
                }
            }
            eq.enabled = true
            equalizer = eq
            attachedAudioSessionId = sessionId
        }.onFailure { Log.w(TAG, "equalizer unavailable: ${it.message}") }
    }

    private fun togglePlayback() {
        val player = exoPlayer ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.currentMediaItem == null && currentSong != null && currentIndex >= 0) {
                startPlayback(currentIndex)
            } else {
                if (player.playbackState == Player.STATE_ENDED) {
                    player.seekTo(0L)
                }
                player.play()
            }
        }
    }

    private fun playNext(manual: Boolean = true) {
        if (queue.isEmpty() || currentIndex < 0) return
        val state = PlaybackCoordinator.state.value
        if (state.shuffleEnabled && queue.size > 1) {
            val others = queue.indices.filter { it != currentIndex }
            startPlayback(others.random())
            return
        }
        val nextIndex = currentIndex + 1
        when {
            nextIndex in queue.indices -> startPlayback(nextIndex)
            state.repeatMode == "all" -> startPlayback(0)
            !manual -> {
                exoPlayer?.pause()
            }
            else -> exoPlayer?.seekTo(0L)
        }
    }

    private fun playPrevious() {
        if (queue.isEmpty() || currentIndex < 0) return
        val player = exoPlayer
        if (player != null && player.currentPosition > 3000L) {
            player.seekTo(0L)
            PlaybackCoordinator.update { it.copy(positionMs = 0L) }
        } else if (currentIndex > 0) {
            startPlayback(currentIndex - 1)
        } else if (PlaybackCoordinator.state.value.shuffleEnabled && queue.size > 1) {
            val others = queue.indices.filter { it != currentIndex }
            startPlayback(others.random())
        } else {
            exoPlayer?.seekTo(0L)
        }
    }

    private fun stopPlayback() {
        listeningTracker.finish()
        lastTickerWasPlaying = false
        loadJob?.cancel()
        queuePlayer?.setDynamicMetadata(null)
        exoPlayer?.pause()
        exoPlayer?.clearMediaItems()
        currentSong = null
        currentIndex = -1
        lyricDoc = null
        rawLyricDoc = null
        currentFromCache = false
        floatingOverlay?.hide()
        PlaybackCoordinator.update {
            it.copy(
                currentSong = null,
                isPlaying = false,
                isLoading = false,
                positionMs = 0L,
                currentLine = null,
                currentLineIndex = -1,
                fromCache = false,
            )
        }
        pushWidgetState(isPlaying = false)
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                delay(150)
                val player = exoPlayer ?: continue
                val song = currentSong ?: continue
                val state = PlaybackCoordinator.state.value
                if (state.sleepTimerEndMs > 0L && System.currentTimeMillis() >= state.sleepTimerEndMs) {
                    PlaybackCoordinator.setSleepTimer(this@PlaybackService, 0L)
                    player.pause()
                }
                if (abs(player.playbackParameters.speed - state.playbackSpeed) > 0.01f) {
                    player.setPlaybackSpeed(state.playbackSpeed)
                }
                val position = player.currentPosition.coerceAtLeast(0L)
                val lyric = lyricDoc
                val lineIndex = lyric?.lineIndexAt(position + state.lyricOffsetMs) ?: -1
                val lineText = lyric?.lines?.getOrNull(lineIndex)?.text?.takeIf { it.isNotBlank() }
                val bluetoothStandard = state.bluetoothStandardMetadata && isBluetoothConnected()
                if (lineIndex != currentLineIndex || lineText != currentLineText || lastBluetoothStandardApplied != bluetoothStandard) {
                    currentLineIndex = lineIndex
                    currentLineText = lineText
                    lastBluetoothStandardApplied = bluetoothStandard
                    applyMetadata()
                }
                if (state.floatingLyricsEnabled) {
                    floatingOverlay?.show(lineText ?: song.name)
                } else if (floatingOverlay?.isShowing() == true) {
                    floatingOverlay?.hide()
                }
                if (serviceSettings.eqEnabled && player.audioSessionId != attachedAudioSessionId) {
                    applyEqualizer()
                }
                val duration = when {
                    player.duration != C.TIME_UNSET && player.duration > 0 -> player.duration
                    song.durationMs > 0 -> song.durationMs
                    else -> 0L
                }
                val playing = player.isPlaying
                listeningTracker.onPlaybackPosition(position, duration, playing)
                if (lastTickerWasPlaying && !playing) listeningTracker.flush()
                lastTickerWasPlaying = playing
                PlaybackCoordinator.update {
                    it.copy(
                        currentSong = song,
                        isPlaying = playing,
                        positionMs = position,
                        durationMs = duration,
                        currentLine = lineText,
                        currentLineIndex = lineIndex,
                        lyric = lyric,
                        quality = it.quality ?: qualityLabel(currentQuality, currentFromCache),
                    )
                }
            }
        }
    }

    private fun applyMetadata() {
        val song = currentSong ?: return
        val state = PlaybackCoordinator.state.value
        val line = if (state.notificationLyricEnabled) currentLineText else null
        // 通过 MediaSession 包装层刷新会话元数据，不替换 MediaItem，避免重建音轨造成播放中断。
        queuePlayer?.setDynamicMetadata(buildMetadata(song, line))
        pushWidgetState()
    }

    private fun buildMetadata(song: Song, line: String?): MediaMetadata {
        val state = PlaybackCoordinator.state.value
        val standardMetadata = !state.notificationLyricEnabled ||
            (state.bluetoothStandardMetadata && isBluetoothConnected())
        val title: String
        val artistText: String
        val subtitleText: String?
        if (standardMetadata) {
            title = song.name
            artistText = song.artist
            subtitleText = song.album
        } else {
            title = line?.takeIf { it.isNotBlank() } ?: song.name
            artistText = if (song.artist.isBlank()) song.name else "${song.name} · ${song.artist}"
            subtitleText = artistText
        }
        val builder = MediaMetadata.Builder()
            .setTitle(title)
            .setDisplayTitle(title)
            .setArtist(artistText)
            .setSubtitle(subtitleText)
            .setAlbumTitle(song.album)
        song.coverUrl?.takeIf { it.isNotBlank() }?.let {
            builder.setArtworkUri(Uri.parse(it))
        }
        return builder.build()
    }

    private fun isBluetoothConnected(): Boolean = runCatching {
        val manager = getSystemService(AudioManager::class.java)
        manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        }
    }.getOrDefault(false)

    private fun qualityLabel(quality: String?, fromCache: Boolean = false): String? {
        val base = when (quality) {
            "flac" -> "无损 FLAC"
            "320" -> "高品 320K"
            "128" -> "标准 128K"
            "local" -> "本地文件"
            else -> quality
        }
        return if (fromCache && base != null) "$base · 缓存" else base
    }

    private fun buildSessionActivity(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    override fun onDestroy() {
        listeningTracker.finish()
        tickerJob?.cancel()
        loadJob?.cancel()
        floatingOverlay?.hide()
        floatingOverlay = null
        scope.cancel()
        equalizer?.release()
        equalizer = null
        mediaSession?.release()
        exoPlayer?.release()
        mediaSession = null
        exoPlayer = null
        queuePlayer = null
        PlaybackCoordinator.update { it.copy(isPlaying = false, isLoading = false) }
        pushWidgetState(isPlaying = false)
        super.onDestroy()
    }

    private class QueuePlayer(
        player: Player,
        private val onNext: () -> Unit,
        private val onPrevious: () -> Unit,
        private val canNext: () -> Boolean,
        private val canPrevious: () -> Boolean,
    ) : ForwardingPlayer(player) {
        private val listeners = LinkedHashSet<Player.Listener>()
        private var dynamicMetadata: MediaMetadata? = null

        override fun addListener(listener: Player.Listener) {
            super.addListener(listener)
            listeners.add(listener)
        }

        override fun removeListener(listener: Player.Listener) {
            super.removeListener(listener)
            listeners.remove(listener)
        }

        override fun getMediaMetadata(): MediaMetadata {
            return dynamicMetadata ?: super.getMediaMetadata()
        }

        fun setDynamicMetadata(metadata: MediaMetadata?) {
            dynamicMetadata = metadata
            val effective = metadata ?: super.getMediaMetadata()
            listeners.toList().forEach { listener ->
                listener.onMediaMetadataChanged(effective)
            }
        }

        override fun seekToNext() = onNext()
        override fun seekToNextMediaItem() = onNext()
        override fun seekToPrevious() = onPrevious()
        override fun seekToPreviousMediaItem() = onPrevious()

        override fun hasNextMediaItem(): Boolean = canNext()
        override fun hasPreviousMediaItem(): Boolean = canPrevious()
        @Deprecated("Deprecated in Media3")
        override fun hasNext(): Boolean = canNext()
        override fun hasNextWindow(): Boolean = canNext()

        override fun isCommandAvailable(command: Int): Boolean {
            if (command == Player.COMMAND_SEEK_TO_NEXT || command == Player.COMMAND_SEEK_TO_PREVIOUS ||
                command == Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM || command == Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
            ) {
                return true
            }
            return super.isCommandAvailable(command)
        }

        override fun getAvailableCommands(): Player.Commands {
            return Player.Commands.Builder()
                .addAll(super.getAvailableCommands())
                .add(Player.COMMAND_SEEK_TO_NEXT)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .build()
        }
    }

    companion object {
        const val ACTION_PLAY = "com.muvocal.app.playback.action.PLAY"
        const val ACTION_TOGGLE = "com.muvocal.app.playback.action.TOGGLE"
        const val ACTION_NEXT = "com.muvocal.app.playback.action.NEXT"
        const val ACTION_PREVIOUS = "com.muvocal.app.playback.action.PREVIOUS"
        const val ACTION_SEEK = "com.muvocal.app.playback.action.SEEK"
        const val ACTION_STOP = "com.muvocal.app.playback.action.STOP"
        const val ACTION_SYNC_QUEUE = "com.muvocal.app.playback.action.SYNC_QUEUE"
        const val ACTION_REFRESH_METADATA = "com.muvocal.app.playback.action.REFRESH_METADATA"
        const val ACTION_APPLY_PLAYBACK_OPTIONS = "com.muvocal.app.playback.action.APPLY_PLAYBACK_OPTIONS"
        const val EXTRA_POSITION_MS = "position_ms"
        const val CHANNEL_ID = "muvocal_playback"
        const val NOTIFICATION_ID = 1001
        private const val TAG = "MuVocalPlayback"
    }
}
