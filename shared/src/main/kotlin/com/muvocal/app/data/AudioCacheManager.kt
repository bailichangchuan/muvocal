package com.muvocal.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class CachedAudioItem(
    val cacheKey: String,
    val song: Song,
    val quality: String,
    val fileName: String,
    val sizeBytes: Long,
    val createdAtMs: Long,
    val lastUsedAtMs: Long,
)

const val CACHE_STORAGE_INTERNAL = "internal"

/** 缓存大小设置范围（MB），供设置界面展示与输入校验使用。 */
const val AUDIO_CACHE_MIN_MB = 100
const val AUDIO_CACHE_MAX_MB = 10240

/** 缓存可选的存储位置：内部存储或外置储存卡（应用专属外部目录，无需额外权限）。 */
data class CacheStorageOption(
    val id: String,
    val label: String,
    val path: String,
    val isExternal: Boolean,
)

data class AudioCacheState(
    val items: List<CachedAudioItem> = emptyList(),
    val totalBytes: Long = 0L,
    val maxBytes: Long = 500L * 1024 * 1024,
    val autoCacheEnabled: Boolean = true,
    val downloadingIds: Set<String> = emptySet(),
    val storageId: String = CACHE_STORAGE_INTERNAL,
    val storagePath: String = "",
    val storages: List<CacheStorageOption> = emptyList(),
)

/** 外置缓存目录提供项：Android 为 SD 卡应用专属目录，桌面端为用户自定义文件夹。 */
data class ExternalStorageDir(val label: String, val dir: File)

class AudioCacheManager(
    internalDir: File,
    private val prefs: KeyValueStore,
    private val internalLabel: String = "内部存储",
    private val externalDirsProvider: () -> List<ExternalStorageDir> = { emptyList() },
) {

    private val internalCacheDir = File(internalDir, CACHE_DIR_NAME)
    @Volatile
    private var cacheDir: File = internalCacheDir
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 以 song.id 为键跟踪下载任务，保证同歌同时只有一个任务。 */
    private val downloads = ConcurrentHashMap<String, Job>()
    private val lock = Any()

    private val _state = MutableStateFlow(
        AudioCacheState(
            maxBytes = prefs.getInt(KEY_MAX_CACHE_MB, DEFAULT_MAX_MB)
                .coerceIn(MIN_CACHE_MB, MAX_CACHE_MB).toLong() * BYTES_PER_MB,
            autoCacheEnabled = prefs.getBoolean(KEY_AUTO_CACHE, true),
        ),
    )

    val state: StateFlow<AudioCacheState> = _state.asStateFlow()

    init {
        // 启动时恢复上次选择的缓存位置并同步扫描一次，保证构造完成后 find/refresh 立即可用。
        cacheDir = resolveConfiguredCacheDir()
        refreshInternal()
    }

    fun refresh() {
        refreshInternal()
    }

    /** 当前缓存目录中的实际文件路径，供播放服务读取缓存音频。 */
    fun fileFor(fileName: String): File {
        val candidate = File(fileName)
        return if (candidate.isAbsolute) candidate else File(cacheDir, fileName)
    }

    /** 切换缓存存储位置：内部存储或外置储存卡；已有缓存会迁移到新位置，失败时回退重新缓存。 */
    fun setStorageLocation(id: String) {
        val option = buildStorageOptions().firstOrNull { it.id == id } ?: return
        val newDir = if (option.id == CACHE_STORAGE_INTERNAL) {
            internalCacheDir
        } else {
            File(option.id, CACHE_DIR_NAME)
        }
        if (newDir.absolutePath == cacheDir.absolutePath) return
        val oldDir = cacheDir
        prefs.putString(KEY_STORAGE_LOCATION, option.id)
        cacheDir = newDir
        val jobsToCancel: List<Job>
        synchronized(lock) {
            jobsToCancel = downloads.values.toList()
            downloads.clear()
            publishStateLocked(emptyList())
            _state.value = _state.value.copy(
                storageId = option.id,
                storagePath = newDir.absolutePath,
                storages = buildStorageOptions(),
            )
        }
        jobsToCancel.forEach { it.cancel() }
        scope.launch(Dispatchers.IO) {
            runCatching {
                newDir.mkdirs()
                oldDir.listFiles()?.forEach { file ->
                    if (!file.isFile) return@forEach
                    if (file.name.endsWith(PART_SUFFIX)) {
                        file.delete()
                        return@forEach
                    }
                    val target = File(newDir, file.name)
                    if (target.exists()) {
                        file.delete()
                    } else if (!file.renameTo(target)) {
                        runCatching {
                            file.copyTo(target, overwrite = true)
                            file.delete()
                        }
                    }
                }
                oldDir.delete()
            }
            refreshInternal()
        }
    }

    private fun resolveConfiguredCacheDir(): File {
        val saved = prefs.getString(KEY_STORAGE_LOCATION, CACHE_STORAGE_INTERNAL).orEmpty()
        if (saved.isNotBlank() && saved != CACHE_STORAGE_INTERNAL) {
            val externalDirs = externalStorageDirs()
            val matched = externalDirs.firstOrNull { it.dir.absolutePath == saved }
            if (matched != null) return File(matched.dir, CACHE_DIR_NAME)
            // 储存卡已被移除或路径失效，回退到内部存储。
            prefs.putString(KEY_STORAGE_LOCATION, CACHE_STORAGE_INTERNAL)
        }
        return internalCacheDir
    }

    private fun externalStorageDirs(): List<ExternalStorageDir> = runCatching {
        externalDirsProvider()
    }.getOrDefault(emptyList())

    private fun buildStorageOptions(): List<CacheStorageOption> {
        val options = ArrayList<CacheStorageOption>()
        options += CacheStorageOption(
            id = CACHE_STORAGE_INTERNAL,
            label = internalLabel,
            path = internalCacheDir.absolutePath,
            isExternal = false,
        )
        externalStorageDirs().forEach { external ->
            options += CacheStorageOption(
                id = external.dir.absolutePath,
                label = external.label,
                path = File(external.dir, CACHE_DIR_NAME).absolutePath,
                isExternal = true,
            )
        }
        return options
    }

    private fun storageIdFor(dir: File): String =
        if (dir.absolutePath == internalCacheDir.absolutePath) {
            CACHE_STORAGE_INTERNAL
        } else {
            dir.parentFile?.absolutePath ?: CACHE_STORAGE_INTERNAL
        }

    /**
     * 严格按音频文件 hash 集合交集匹配，绝不按歌名+歌手跨版本匹配（避免《冬眠》等同名多版本串歌）。
     */
    fun find(song: Song): CachedAudioItem? = synchronized(lock) {
        val wanted = audioHashesOf(song)
        if (wanted.isEmpty()) return@synchronized null
        _state.value.items.asSequence()
            .filter { cached ->
                val file = File(cacheDir, cached.fileName)
                val hasHashOverlap = (wanted intersect audioHashesOf(cached.song)).isNotEmpty()
                hasHashOverlap && file.isFile && file.length() >= MIN_VALID_AUDIO_BYTES
            }
            .minByOrNull { bestQualityRank(it.quality) }
    }

    fun cache(song: Song, url: String, quality: String) {
        if (song.id.isBlank() || url.isBlank()) return
        val cacheKey = cacheKeyFor(song)
        val job: Job? = synchronized(lock) {
            val alreadyCached = _state.value.items.any {
                it.cacheKey == cacheKey && File(cacheDir, it.fileName).isFile
            }
            when {
                downloads.containsKey(song.id) -> null
                alreadyCached -> null
                else -> {
                    // 状态里残留但磁盘文件已丢失的旧记录先清掉，允许重新下载。
                    if (_state.value.items.any { it.cacheKey == cacheKey }) {
                        val cleaned = _state.value.items.filterNot { it.cacheKey == cacheKey }
                        File(cacheDir, "$cacheKey$JSON_SUFFIX").delete()
                        publishStateLocked(cleaned)
                    }
                    lateinit var created: Job
                    created = scope.launch(start = CoroutineStart.LAZY) {
                        downloadAndStore(song, url, quality, cacheKey, created)
                    }
                    downloads[song.id] = created
                    created.invokeOnCompletion { _ ->
                        synchronized(lock) {
                            // 仅移除自身，避免误删同 song.id 后续新建的任务。
                            if (downloads.remove(song.id, created)) {
                                publishStateLocked(_state.value.items)
                            }
                        }
                    }
                    publishStateLocked(_state.value.items)
                    created
                }
            }
        }
        job?.start()
    }

    /**
     * 启动缓存并在下载结束后返回缓存项（成功或失败都返回，失败返回 null）。
     * 供桌面端「取流后先落盘再解码播放」使用。
     */
    suspend fun cacheAndAwait(song: Song, url: String, quality: String): CachedAudioItem? {
        if (song.id.isBlank() || url.isBlank()) return null
        val cacheKey = cacheKeyFor(song)
        cache(song, url, quality)
        state.first { snapshot ->
            snapshot.items.any { it.cacheKey == cacheKey } || song.id !in snapshot.downloadingIds
        }
        return find(song)
    }

    fun markUsed(item: CachedAudioItem) {
        synchronized(lock) {
            val now = System.currentTimeMillis()
            val updated = _state.value.items.mapNotNull { existing ->
                if (existing.cacheKey != item.cacheKey) return@mapNotNull existing
                if (!File(cacheDir, existing.fileName).isFile) {
                    File(cacheDir, "${existing.cacheKey}$JSON_SUFFIX").delete()
                    return@mapNotNull null
                }
                val next = existing.copy(lastUsedAtMs = now)
                runCatching { writeMetadataLocked(next) }
                next
            }
            publishStateLocked(updated)
        }
    }

    fun delete(cacheKey: String) {
        if (!isSafeKey(cacheKey)) return
        val songIdToCancel: String? = synchronized(lock) {
            val songId = _state.value.items.firstOrNull { it.cacheKey == cacheKey }?.song?.id
            val remaining = _state.value.items.filterNot { it.cacheKey == cacheKey }
            File(cacheDir, "$cacheKey$JSON_SUFFIX").delete()
            cacheDir.listFiles()?.forEach { file ->
                if (
                    file.isFile &&
                    file.name.startsWith("$cacheKey.") &&
                    !file.name.endsWith(JSON_SUFFIX) &&
                    !file.name.endsWith(PART_SUFFIX)
                ) {
                    file.delete()
                }
            }
            publishStateLocked(remaining)
            songId
        }
        if (songIdToCancel != null) {
            downloads[songIdToCancel]?.cancel()
        }
    }

    fun clearAll() {
        val jobsToCancel: List<Job> = synchronized(lock) {
            val snapshot = downloads.values.toList()
            downloads.clear()
            cacheDir.listFiles()?.forEach { file ->
                if (file.isFile) file.delete()
            }
            publishStateLocked(emptyList())
            snapshot
        }
        // 不在持锁状态下 cancel，避免回调同步执行时发生锁竞争。
        jobsToCancel.forEach { it.cancel() }
    }

    fun setAutoCacheEnabled(enabled: Boolean) {
        prefs.putBoolean(KEY_AUTO_CACHE, enabled)
        synchronized(lock) {
            _state.value = _state.value.copy(autoCacheEnabled = enabled)
        }
    }

    fun setMaxSizeMb(mb: Int) {
        val safeMb = mb.coerceIn(MIN_CACHE_MB, MAX_CACHE_MB)
        prefs.putInt(KEY_MAX_CACHE_MB, safeMb)
        synchronized(lock) {
            _state.value = _state.value.copy(maxBytes = safeMb.toLong() * BYTES_PER_MB)
            publishStateLocked(evictIfNeededLocked(_state.value.items))
        }
    }

    private fun refreshInternal() {
        synchronized(lock) {
            try {
                if (!cacheDir.exists()) cacheDir.mkdirs()
                val files = cacheDir.listFiles()?.filter { it.isFile }.orEmpty()
                val jsonFiles = files.filter { it.name.endsWith(JSON_SUFFIX) }
                // 清理上次进程退出遗留的陈旧 .part 文件（10 分钟以上的未完成下载）。
                val staleCutoff = System.currentTimeMillis() - 10 * 60_000L
                files.filter { it.name.endsWith(PART_SUFFIX) && it.lastModified() < staleCutoff }
                    .forEach { it.delete() }
                val audioFiles = files.filter {
                    !it.name.endsWith(JSON_SUFFIX) && !it.name.endsWith(PART_SUFFIX)
                }
                val claimedAudio = HashSet<String>()
                val rebuilt = ArrayList<CachedAudioItem>()

                for (jsonFile in jsonFiles) {
                    val key = jsonFile.name.removeSuffix(JSON_SUFFIX)
                    val parsed = runCatching {
                        parseItem(JSONObject(jsonFile.readText(Charsets.UTF_8)), key)
                    }.getOrNull()
                    val candidates = audioFiles.filter { it.name.startsWith("$key.") }
                    val chosen = if (parsed != null) {
                        candidates.firstOrNull { it.name == parsed.fileName } ?: candidates.firstOrNull()
                    } else {
                        null
                    }
                    if (parsed == null || chosen == null) {
                        // 孤立或损坏的元数据直接删除，对应残留音频随后按孤立文件清理。
                        jsonFile.delete()
                        continue
                    }
                    claimedAudio.add(chosen.name)
                    rebuilt.add(
                        parsed.copy(
                            fileName = chosen.name,
                            sizeBytes = chosen.length(),
                        ),
                    )
                }

                // 非 .part 音频若没有对应的有效 .json，则视为孤立文件清理。
                audioFiles.forEach { audio ->
                    if (audio.name !in claimedAudio) audio.delete()
                }

                rebuilt.sortByDescending { it.lastUsedAtMs }
                publishStateLocked(evictIfNeededLocked(rebuilt))
                _state.value = _state.value.copy(
                    storageId = storageIdFor(cacheDir),
                    storagePath = cacheDir.absolutePath,
                    storages = buildStorageOptions(),
                )
            } catch (_: Exception) {
                // 目录读取异常时保持现有内存状态，不影响播放流程。
            }
        }
    }

    private suspend fun downloadAndStore(
        song: Song,
        url: String,
        quality: String,
        cacheKey: String,
        job: Job,
    ) {
        val dir = cacheDir
        val partFile = File(dir, "$cacheKey$PART_SUFFIX")
        var committed = false
        try {
            // 在锁内确认任务归属后再创建/截断 .part，避免与 clearAll 或后续新任务交叉写同一临时文件。
            val output = synchronized(lock) {
                if (!job.isActive || downloads[song.id] !== job) {
                    null
                } else {
                    dir.mkdirs()
                    partFile.delete()
                    FileOutputStream(partFile)
                }
            } ?: throw CancellationException("Download superseded")

            val targetFile = File(dir, "$cacheKey.${resolveExtension(url, quality)}")

            output.use { sink ->
                runInterruptible(Dispatchers.IO) {
                    http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                        if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                        val body = response.body ?: throw IOException("Missing response body")
                        var written = 0L
                        val buffered = BufferedOutputStream(sink, BUFFER_SIZE)
                        body.byteStream().use { input ->
                            val buffer = ByteArray(BUFFER_SIZE)
                            while (true) {
                                if (Thread.currentThread().isInterrupted) {
                                    throw InterruptedIOException("Download cancelled")
                                }
                                val count = input.read(buffer)
                                if (count < 0) break
                                buffered.write(buffer, 0, count)
                                written += count
                            }
                        }
                        buffered.flush()
                        if (written < MIN_VALID_AUDIO_BYTES) throw IOException("Downloaded too small: $written")
                    }
                }
            }

            job.ensureActive()

            synchronized(lock) {
                if (job.isActive && downloads[song.id] === job) {
                    // 清理同 key 其他历史后缀残留，避免同一首歌存在多个音频文件。
                    dir.listFiles()?.forEach { file ->
                        if (
                            file.isFile &&
                            file.name.startsWith("$cacheKey.") &&
                            file != partFile &&
                            file.name != targetFile.name
                        ) {
                            file.delete()
                        }
                    }
                    if (targetFile.exists()) targetFile.delete()
                    if (!partFile.renameTo(targetFile)) {
                        throw IOException("renameTo failed")
                    }
                    committed = true
                    val now = System.currentTimeMillis()
                    val item = CachedAudioItem(
                        cacheKey = cacheKey,
                        song = song,
                        quality = quality,
                        fileName = targetFile.name,
                        sizeBytes = targetFile.length(),
                        createdAtMs = now,
                        lastUsedAtMs = now, // 刚下载完成视为刚使用，避免立即被 LRU 淘汰。
                    )
                    try {
                        writeMetadataLocked(item)
                    } catch (e: Exception) {
                        targetFile.delete()
                        committed = false
                        throw e
                    }
                    val merged = _state.value.items.filterNot { it.cacheKey == cacheKey } + item
                    publishStateLocked(evictIfNeededLocked(merged))
                }
            }
        } catch (_: CancellationException) {
            // 协程取消：response/output 已由 use 关闭，下方 finally 清理 .part。
        } catch (_: Exception) {
            // 下载或落盘失败不保留半成品，也不污染已缓存状态。
        } finally {
            synchronized(lock) {
                val replacedByNewJob = downloads[song.id]?.let { it !== job } == true
                if (!committed && !replacedByNewJob) partFile.delete()
            }
        }
    }

    /** 需在持锁状态下调用。 */
    private fun publishStateLocked(items: List<CachedAudioItem>) {
        _state.value = _state.value.copy(
            items = items,
            totalBytes = items.sumOf { it.sizeBytes },
            downloadingIds = downloads.keys.toSet(),
        )
    }

    /** 需在持锁状态下调用；按 lastUsedAtMs 升序淘汰非下载项，最多删到剩余列表为空。 */
    private fun evictIfNeededLocked(items: List<CachedAudioItem>): List<CachedAudioItem> {
        val downloadingIds = _state.value.downloadingIds
        val candidates = items.map {
            CachePolicy.Candidate(
                key = it.cacheKey,
                lastUsedAtMs = it.lastUsedAtMs,
                sizeBytes = it.sizeBytes,
                protected = it.song.id in downloadingIds,
            )
        }
        val removedKeys = CachePolicy.selectLruEvictions(candidates, _state.value.maxBytes).toHashSet()
        if (removedKeys.isEmpty()) return items
        items.filter { it.cacheKey in removedKeys }.forEach { item ->
            File(cacheDir, item.fileName).delete()
            File(cacheDir, "${item.cacheKey}$JSON_SUFFIX").delete()
        }
        return items.filterNot { it.cacheKey in removedKeys }
    }

    private fun writeMetadataLocked(item: CachedAudioItem) {
        val song = item.song
        val json = JSONObject()
            .put("cacheKey", item.cacheKey)
            .put("quality", item.quality)
            .put("fileName", item.fileName)
            .put("sizeBytes", item.sizeBytes)
            .put("createdAtMs", item.createdAtMs)
            .put("lastUsedAtMs", item.lastUsedAtMs)
            .put("id", song.id)
            .put("name", song.name)
            .put("artist", song.artist)
            .put("album", song.album)
            .put("hash", song.hash)
            .put("sqHash", song.sqHash)
            .put("hqHash", song.hqHash)
            .put("albumId", song.albumId)
            .put("albumAudioId", song.albumAudioId)
            .put("durationMs", song.durationMs)
            .put("coverUrl", song.coverUrl)
        File(cacheDir, "${item.cacheKey}$JSON_SUFFIX").writeText(json.toString(), Charsets.UTF_8)
    }

    private fun parseItem(json: JSONObject, cacheKey: String): CachedAudioItem? {
        val id = json.optString("id", "")
        if (id.isBlank()) return null
        val now = System.currentTimeMillis()
        val createdAt = json.optLong("createdAtMs", now)
        return CachedAudioItem(
            cacheKey = cacheKey,
            song = Song(
                id = id,
                name = json.optString("name", ""),
                artist = json.optString("artist", ""),
                album = json.optString("album", ""),
                hash = json.optString("hash", ""),
                sqHash = json.optNullableString("sqHash"),
                hqHash = json.optNullableString("hqHash"),
                albumId = json.optString("albumId", "0"),
                albumAudioId = json.optString("albumAudioId", "0"),
                durationMs = json.optLong("durationMs", 0L),
                coverUrl = json.optNullableString("coverUrl"),
            ),
            quality = json.optString("quality", ""),
            fileName = json.optString("fileName", ""),
            sizeBytes = json.optLong("sizeBytes", 0L),
            createdAtMs = createdAt,
            lastUsedAtMs = json.optLong("lastUsedAtMs", createdAt),
        )
    }

    private fun JSONObject.optNullableString(name: String): String? {
        if (isNull(name)) return null
        return optString(name, "").ifEmpty { null }
    }

    private fun resolveExtension(url: String, quality: String): String =
        CachePolicy.extensionFor(url, quality)

    private fun cacheKeyFor(song: Song): String {
        val identity = song.hash.takeIf { it.isNotBlank() }?.lowercase()
            ?: song.id.ifBlank { "${song.name}|${song.artist}" }.lowercase()
        val digest = MessageDigest.getInstance("SHA-256").digest(identity.toByteArray(Charsets.UTF_8))
        val builder = StringBuilder(24)
        for (i in 0 until 12) {
            val value = digest[i].toInt() and 0xFF
            builder.append(HEX[value ushr 4]).append(HEX[value and 0x0F])
        }
        return builder.toString()
    }

    private fun qualityOrder(quality: String): Int = CachePolicy.qualityOrder(quality)

    private fun bestQualityRank(quality: String): Int = when (quality.lowercase()) {
        "flac" -> 0
        "320" -> 1
        else -> 2
    }

    private fun isSafeKey(cacheKey: String): Boolean =
        cacheKey.isNotBlank() && '/' !in cacheKey && '\\' !in cacheKey

    private companion object {
        const val MIN_VALID_AUDIO_BYTES = 32L * 1024L

        fun audioHashesOf(song: Song): Set<String> = buildSet {
            song.hash.trim().takeIf { it.length >= 16 }?.let { add(it.lowercase()) }
            song.sqHash?.trim()?.takeIf { it.length >= 16 }?.let { add(it.lowercase()) }
            song.hqHash?.trim()?.takeIf { it.length >= 16 }?.let { add(it.lowercase()) }
        }

        const val PREFS_NAME = "muvocal_cache_prefs"
        const val KEY_AUTO_CACHE = "auto_cache"
        const val KEY_MAX_CACHE_MB = "max_cache_mb"
        const val KEY_STORAGE_LOCATION = "storage_location"
        const val CACHE_DIR_NAME = "audio_cache"
        const val DEFAULT_MAX_MB = 500
        const val MIN_CACHE_MB = 100
        const val MAX_CACHE_MB = 10240
        const val BYTES_PER_MB = 1024L * 1024L
        const val JSON_SUFFIX = ".json"
        const val PART_SUFFIX = ".part"
        const val BUFFER_SIZE = 32 * 1024
        val HEX = "0123456789abcdef".toCharArray()
    }
}
