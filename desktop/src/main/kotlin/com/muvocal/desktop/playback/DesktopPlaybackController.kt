package com.muvocal.desktop.playback

import com.muvocal.app.data.AppSettings
import com.muvocal.app.data.AudioCacheManager
import com.muvocal.app.data.AudioUrlVerifier
import com.muvocal.app.data.CachePolicy
import com.muvocal.app.data.CachedAudioItem
import com.muvocal.app.data.KugouException
import com.muvocal.app.data.KugouRepository
import com.muvocal.app.data.ListeningHistoryStore
import com.muvocal.app.data.ListeningTracker
import com.muvocal.app.data.MvLog
import com.muvocal.app.data.ResolvedAudio
import com.muvocal.app.data.SessionExpiredException
import com.muvocal.app.data.Song
import com.muvocal.app.lyrics.ChineseScriptConverter
import com.muvocal.app.lyrics.LyricDoc
import com.muvocal.desktop.data.AudioFileProbe
import com.muvocal.desktop.data.DesktopLocalMusicScanner
import com.muvocal.desktop.data.DesktopPaths
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit

/**
 * 桌面端播放调度器：对应 Android 版 PlaybackService 的核心流程（取流/缓存/错歌校验/歌词/切歌/进度同步），
 * 去掉了前台服务、通知栏、MediaSession、小组件等 Android 系统能力。
 */
class DesktopPlaybackController(
    private val repository: KugouRepository,
    private val cacheManager: AudioCacheManager,
    private val localScanner: DesktopLocalMusicScanner,
    private val engine: DesktopAudioEngine,
    private val settings: AppSettings,
    private val scope: CoroutineScope,
    private val listeningHistory: ListeningHistoryStore? = null,
) : DesktopPlaybackBackend {

    private val listeningTracker: ListeningTracker? = listeningHistory?.let { ListeningTracker(it) }
    private var lastTickerWasPlaying = false

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private var queue: List<Song> = emptyList()
    private var currentIndex = -1
    private var currentSong: Song? = null
    private var lyricDoc: LyricDoc? = null
    private var rawLyricDoc: LyricDoc? = null
    private var currentLineIndex = -2
    private var currentLineText: String? = null
    private var currentQuality: String? = null
    private var currentFromCache = false
    private var loadJob: Job? = null
    private var tempFile: File? = null
    private var cachedItemForCurrent: CachedAudioItem? = null
    private var urlRefreshRetries = 0
    private val triedUrlsForCurrent = LinkedHashSet<String>()
    @Volatile private var engineActive = false
    private var sessionToken = 0L

    init {
        scope.launch { tickerLoop() }
    }

    override fun onPlay() {
        queue = PlaybackCoordinator.pendingQueue
        currentIndex = PlaybackCoordinator.pendingIndex
        if (queue.isNotEmpty() && currentIndex in queue.indices) {
            startPlayback(currentIndex)
        } else {
            PlaybackCoordinator.update { it.copy(isLoading = false) }
        }
    }

    override fun onSyncQueue() {
        val state = PlaybackCoordinator.state.value
        if (state.queue.isNotEmpty() && state.index in state.queue.indices) {
            queue = state.queue
            currentIndex = state.index
            currentSong = state.currentSong
        }
    }

    override fun onToggle() {
        if (currentSong == null) return
        if (!engineActive) {
            startPlayback(currentIndex)
            return
        }
        engine.toggle()
        val playing = engine.isPlaying.value
        PlaybackCoordinator.update { it.copy(isPlaying = playing) }
    }

    override fun onNext() {
        syncQueueIfNeeded()
        if (queue.isEmpty() || currentIndex !in queue.indices) return
        playNext(manual = true)
    }

    override fun onPrevious() {
        syncQueueIfNeeded()
        if (queue.isEmpty() || currentIndex !in queue.indices) return
        playPrevious()
    }

    override fun onSeek(positionMs: Long) {
        if (!engineActive) return
        val safe = positionMs.coerceAtLeast(0L)
        engine.seekTo(safe)
        PlaybackCoordinator.update { it.copy(positionMs = safe) }
    }

    override fun onStop() {
        stopPlayback()
    }

    override fun onRefreshMetadata() = Unit

    override fun onApplyPlaybackOptions() {
        applyPlaybackOptions()
    }

    private fun syncQueueIfNeeded() {
        if (currentSong != null && queue.isNotEmpty()) return
        val state = PlaybackCoordinator.state.value
        if (state.queue.isNotEmpty() && state.currentSong != null && state.index in state.queue.indices) {
            queue = state.queue
            currentIndex = state.index
            currentSong = state.currentSong
        }
    }

    private fun applyPlaybackOptions() {
        val state = PlaybackCoordinator.state.value
        engine.setSpeed(state.playbackSpeed)
        engine.setEqualizerEnabled(settings.eqEnabled)
        engine.setVolume(engine.volumeState.value)
        applyLyricScriptMode()
    }

    private fun applyLyricScriptMode() {
        val source = rawLyricDoc ?: return
        val mode = PlaybackCoordinator.state.value.lyricScriptMode
        val converted = ChineseScriptConverter.convertDoc(source, mode)
        lyricDoc = converted
        val position = if (engineActive) engine.positionMs else PlaybackCoordinator.state.value.positionMs
        val offset = PlaybackCoordinator.state.value.lyricOffsetMs
        val lineIndex = converted.lineIndexAt(position + offset)
        currentLineIndex = lineIndex
        currentLineText = converted.lines.getOrNull(lineIndex)?.text?.takeIf { it.isNotBlank() }
        PlaybackCoordinator.update {
            it.copy(lyric = converted, currentLine = currentLineText, currentLineIndex = lineIndex)
        }
    }

    private fun startPlayback(index: Int) {
        urlRefreshRetries = 0
        triedUrlsForCurrent.clear()
        queue.getOrNull(index)?.let { listeningTracker?.onSongStarted(it, it.durationMs) }
        startPlaybackInternal(index, forceNetwork = false)
    }

    private fun startPlaybackInternal(index: Int, forceNetwork: Boolean) {
        val song = queue.getOrNull(index) ?: return
        loadJob?.cancel()
        deleteTempFile()
        engine.stop()
        engineActive = false
        val token = ++sessionToken
        currentIndex = index
        currentSong = song
        lyricDoc = null
        rawLyricDoc = null
        currentLineIndex = -2
        currentLineText = null
        currentQuality = null
        currentFromCache = false
        cachedItemForCurrent = null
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
                fromCache = false,
            )
        }

        loadJob = scope.launch {
            val localPath = song.localPath
            var fromCache = false
            val quality: String
            val playFile: File
            try {
                if (song.isLocal && !localPath.isNullOrBlank()) {
                    val file = File(localPath)
                    if (!file.isFile || file.length() <= 0L) throw IOException("本地文件不存在：${file.absolutePath}")
                    quality = "local"
                    playFile = file
                } else {
                    val cached = if (forceNetwork) null else cacheManager.find(song)
                    val cachedFile = cached?.let { cacheManager.fileFor(it.fileName) }
                    if (cached != null && cachedFile != null && cachedFile.isFile && cachedFile.length() > 0L) {
                        fromCache = true
                        cachedItemForCurrent = cached
                        cacheManager.markUsed(cached)
                        quality = cached.quality
                        playFile = cachedFile
                    } else {
                        val resolved = resolveFreshUrl(song, excludeTried = true)
                        triedUrlsForCurrent.add(resolved.url)
                        quality = resolved.quality
                        if (cacheManager.state.value.autoCacheEnabled) {
                            val item = cacheManager.cacheAndAwait(song, resolved.url, quality)
                            val file = item?.let { cacheManager.fileFor(it.fileName) }
                            if (item == null || file == null || !file.isFile || file.length() <= 0L) {
                                throw IOException("音频下载失败，请检查网络后重试")
                            }
                            cachedItemForCurrent = item
                            playFile = file
                        } else {
                            val file = downloadToTemp(song, resolved)
                            tempFile = file
                            playFile = file
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (token != sessionToken) return@launch
                MvLog.w(TAG, "start playback failed: ${e.javaClass.simpleName} ${e.message}")
                val message = e.message ?: "播放失败"
                if (e is SessionExpiredException) {
                    PlaybackCoordinator.markSessionExpired(message)
                } else {
                    PlaybackCoordinator.update { it.copy(isLoading = false, isPlaying = false, error = message) }
                }
                return@launch
            }
            if (token != sessionToken || currentSong?.id != song.id) return@launch

            // 播放前音频时长强校验，拦截错配音源/剪辑版/试听片段，避免串歌被听见。
            val probed = AudioFileProbe.probe(playFile)
            val actualMs = probed.durationMs
            val expectedMs = if (song.isLocal) 0L else song.durationMs
            if (expectedMs > 0L && actualMs > 0L && !AudioUrlVerifier.isPlayerDurationCompatible(expectedMs, actualMs)) {
                handleWrongAudio(song, token, fromCache)
                return@launch
            }

            engine.setSpeed(PlaybackCoordinator.state.value.playbackSpeed)
            engine.setEqualizerEnabled(settings.eqEnabled)

            currentQuality = quality
            currentFromCache = fromCache
            val durationForUi = when {
                actualMs > 0L -> actualMs
                song.durationMs > 0L -> song.durationMs
                else -> 0L
            }
            engineActive = true
            engine.setSpeed(PlaybackCoordinator.state.value.playbackSpeed)
            engine.setEqualizerEnabled(settings.eqEnabled)
            engine.play(
                file = playFile,
                startPositionMs = 0L,
                durationHintMs = durationForUi,
                listener = object : DesktopAudioEngine.Listener {
                    override fun onStarted(durationMs: Long) {
                        if (token != sessionToken) return
                        PlaybackCoordinator.update {
                            it.copy(
                                isLoading = false,
                                isPlaying = true,
                                quality = qualityLabel(currentQuality, fromCache),
                                fromCache = fromCache,
                                durationMs = if (durationMs > 0L) durationMs else it.durationMs,
                                error = null,
                            )
                        }
                    }

                    override fun onCompleted() {
                        if (token != sessionToken) return
                        engineActive = false
                        if (PlaybackCoordinator.state.value.repeatMode == "one") {
                            startPlayback(currentIndex)
                        } else {
                            playNext(manual = false)
                        }
                    }

                    override fun onError(message: String) {
                        if (token != sessionToken) return
                        engineActive = false
                        if (tryRecoverNetworkPlayback(song, fromCache)) return
                        PlaybackCoordinator.update {
                            it.copy(isLoading = false, isPlaying = false, error = "播放失败：$message")
                        }
                    }
                },
            )
            PlaybackCoordinator.update {
                it.copy(
                    isLoading = false,
                    isPlaying = true,
                    quality = qualityLabel(quality, fromCache),
                    fromCache = fromCache,
                    durationMs = if (durationForUi > 0L) durationForUi else it.durationMs,
                    error = null,
                )
            }

            val lyric = if (song.isLocal) {
                withContext(Dispatchers.IO) {
                    runCatching { localScanner.loadSidecarLyric(song) }.getOrNull()
                }
            } else {
                withContext(Dispatchers.IO) {
                    runCatching { repository.getLyric(song) }.getOrNull()
                }
            }
            if (token != sessionToken || currentSong?.id != song.id) return@launch
            rawLyricDoc = lyric
            val mode = PlaybackCoordinator.state.value.lyricScriptMode
            val convertedLyric = lyric?.let { ChineseScriptConverter.convertDoc(it, mode) }
            lyricDoc = convertedLyric
            currentLineIndex = -2
            currentLineText = null
            PlaybackCoordinator.update { it.copy(lyric = convertedLyric) }
        }
    }

    private fun handleWrongAudio(song: Song, token: Long, fromCache: Boolean) {
        if (token != sessionToken) return
        when {
            fromCache && cachedItemForCurrent != null && urlRefreshRetries < 2 -> {
                urlRefreshRetries++
                MvLog.w(TAG, "wrong audio in cache, purge and refetch: ${song.name}")
                cacheManager.delete(cachedItemForCurrent!!.cacheKey)
                cachedItemForCurrent = null
                startPlaybackInternal(currentIndex, forceNetwork = true)
            }
            urlRefreshRetries < 2 -> {
                urlRefreshRetries++
                PlaybackCoordinator.update {
                    it.copy(isLoading = true, error = "检测到音源与曲目版本不一致，正在自动切换正确音源…")
                }
                startPlaybackInternal(currentIndex, forceNetwork = true)
            }
            else -> {
                PlaybackCoordinator.update {
                    it.copy(
                        isLoading = false,
                        isPlaying = false,
                        error = "音频与歌曲信息不一致，已停止防止串歌，请换版本或重新扫码登录",
                    )
                }
            }
        }
    }

    private fun tryRecoverNetworkPlayback(song: Song, fromCache: Boolean): Boolean {
        if (song.isLocal || fromCache) return false
        if (urlRefreshRetries >= 2 || currentIndex < 0) return false
        urlRefreshRetries++
        PlaybackCoordinator.update {
            it.copy(isLoading = true, error = "播放失败，正在重新获取播放地址…")
        }
        startPlaybackInternal(currentIndex, forceNetwork = true)
        return true
    }

    private suspend fun resolveFreshUrl(song: Song, excludeTried: Boolean): ResolvedAudio {
        val preferred = PlaybackCoordinator.state.value.preferredQuality
        val excluded = if (excludeTried) triedUrlsForCurrent.toSet() else emptySet()
        return try {
            repository.resolveUrl(song, preferred, excludedUrls = excluded)
        } catch (e: KugouException) {
            // 候选链接已全部试过一遍时，重新拉一遍新签名链接（CDN 签名参数随时间变化）。
            if (excluded.isNotEmpty()) repository.resolveUrl(song, preferred, excludedUrls = emptySet()) else throw e
        }
    }

    private suspend fun downloadToTemp(song: Song, resolved: ResolvedAudio): File = withContext(Dispatchers.IO) {
        val dir = DesktopPaths.playbackTempDir
        dir.mkdirs()
        val ext = CachePolicy.extensionFor(resolved.url, resolved.quality)
        val target = File(dir, "play_${song.id.hashCode().toUInt()}.$ext")
        val part = File(dir, "${target.name}.part")
        try {
            runInterruptible(Dispatchers.IO) {
                http.newCall(Request.Builder().url(resolved.url).build()).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                    val body = response.body ?: throw IOException("Missing response body")
                    var written = 0L
                    BufferedOutputStream(FileOutputStream(part), 32 * 1024).use { sink ->
                        body.byteStream().use { input ->
                            val buffer = ByteArray(32 * 1024)
                            while (true) {
                                if (Thread.currentThread().isInterrupted) {
                                    throw InterruptedIOException("Download cancelled")
                                }
                                val n = input.read(buffer)
                                if (n < 0) break
                                sink.write(buffer, 0, n)
                                written += n
                            }
                        }
                    }
                    if (written < 4 * 1024) throw IOException("Downloaded too small: $written")
                }
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            target
        } catch (e: Throwable) {
            part.delete()
            throw e
        }
    }

    private fun deleteTempFile() {
        runCatching { tempFile?.delete() }
        tempFile = null
    }

    private fun playNext(manual: Boolean) {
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
                engine.pause()
                PlaybackCoordinator.update { it.copy(isPlaying = false) }
            }
            else -> {
                if (engineActive) {
                    engine.seekTo(0L)
                    PlaybackCoordinator.update { it.copy(positionMs = 0L) }
                } else {
                    startPlayback(currentIndex)
                }
            }
        }
    }

    private fun playPrevious() {
        if (queue.isEmpty() || currentIndex < 0) return
        if (engineActive && engine.positionMs > 3000L) {
            engine.seekTo(0L)
            PlaybackCoordinator.update { it.copy(positionMs = 0L) }
            return
        }
        val state = PlaybackCoordinator.state.value
        when {
            currentIndex > 0 -> startPlayback(currentIndex - 1)
            state.shuffleEnabled && queue.size > 1 -> {
                val others = queue.indices.filter { it != currentIndex }
                startPlayback(others.random())
            }
            engineActive -> engine.seekTo(0L)
            else -> startPlayback(currentIndex)
        }
    }

    private fun stopPlayback() {
        listeningTracker?.finish()
        lastTickerWasPlaying = false
        sessionToken++
        loadJob?.cancel()
        engine.stop()
        engineActive = false
        deleteTempFile()
        currentSong = null
        currentIndex = -1
        lyricDoc = null
        rawLyricDoc = null
        currentFromCache = false
        currentLineText = null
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
    }

    private suspend fun tickerLoop() {
        while (scope.isActive) {
            delay(150)
            val state = PlaybackCoordinator.state.value
            val song = currentSong ?: continue
            if (state.sleepTimerEndMs > 0L && System.currentTimeMillis() >= state.sleepTimerEndMs) {
                PlaybackCoordinator.setSleepTimer(0L)
                engine.pause()
                PlaybackCoordinator.update { it.copy(isPlaying = false) }
            }
            engine.setSpeed(state.playbackSpeed)
            engine.setEqualizerEnabled(settings.eqEnabled)
            val position = if (engineActive) engine.positionMs.coerceAtLeast(0L) else state.positionMs
            val lyric = lyricDoc
            val lineIndex = lyric?.lineIndexAt(position + state.lyricOffsetMs) ?: -1
            val lineText = lyric?.lines?.getOrNull(lineIndex)?.text?.takeIf { it.isNotBlank() }
            if (lineIndex != currentLineIndex || lineText != currentLineText) {
                currentLineIndex = lineIndex
                currentLineText = lineText
            }
            val duration = when {
                engineActive && engine.durationMs > 0L -> engine.durationMs
                song.durationMs > 0L -> song.durationMs
                else -> state.durationMs
            }
            val playing = if (engineActive) engine.isPlaying.value else false
            listeningTracker?.onPlaybackPosition(position, duration, playing)
            if (lastTickerWasPlaying && !playing) listeningTracker?.flush()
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

    private companion object {
        const val TAG = "DesktopPlayback"
    }
}
