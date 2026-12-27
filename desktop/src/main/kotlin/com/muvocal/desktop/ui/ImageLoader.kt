package com.muvocal.desktop.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jetbrains.skia.Image
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * 桌面端封面/二维码图片加载：OkHttp 拉取 + Skia 解码 + 内存 LRU，替代 Android 端 Coil。
 */
object ImageLoader {
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private const val MAX_ENTRIES = 64
    private val cache = object : LinkedHashMap<String, ImageBitmap?>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap?>?): Boolean =
            size > MAX_ENTRIES
    }
    private val accentCache = object : LinkedHashMap<String, Color?>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Color?>?): Boolean =
            size > 48
    }
    private val failedUrls = HashSet<String>()

    fun cached(url: String?): ImageBitmap? {
        if (url.isNullOrBlank()) return null
        return synchronized(cache) { cache[url] }
    }

    fun decode(bytes: ByteArray): ImageBitmap? = runCatching {
        Image.makeFromEncoded(bytes).toComposeImageBitmap()
    }.getOrNull()

    fun decodeDataUrl(dataUrl: String): ImageBitmap? {
        val base64 = dataUrl.substringAfter(',', "")
        if (base64.isBlank()) return null
        return runCatching { decode(Base64.getDecoder().decode(base64)) }.getOrNull()
    }

    suspend fun load(url: String?): ImageBitmap? {
        if (url.isNullOrBlank()) return null
        synchronized(cache) { cache[url]?.let { return it } }
        if (synchronized(failedUrls) { url in failedUrls }) return null
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder().url(url).header("User-Agent", "MuVocal/1.0").build()
                http.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val bytes = response.body?.bytes() ?: return@use null
                    decode(bytes)
                }
            }.getOrNull()
        }
        synchronized(cache) { cache[url] = bitmap }
        if (bitmap == null) synchronized(failedUrls) { failedUrls.add(url) }
        return bitmap
    }

    /** 从封面位图提取主题强调色（复用 Android 版色相分桶算法）。 */
    suspend fun extractAccent(url: String?): Color? {
        if (url.isNullOrBlank()) return null
        synchronized(accentCache) { accentCache[url]?.let { return it } }
        val bitmap = load(url)
        val color = if (bitmap == null) null else withContext(Dispatchers.Default) {
            runCatching {
                val pixels = bitmap.toPixelMap()
                val stepX = (pixels.width / 64).coerceAtLeast(1)
                val stepY = (pixels.height / 64).coerceAtLeast(1)
                val hsvList = ArrayList<FloatArray>(4096)
                var y = 0
                while (y < pixels.height) {
                    var x = 0
                    while (x < pixels.width) {
                        val c = pixels[x, y]
                        if (c.alpha >= 0.63f) hsvList.add(colorToHsv(c))
                        x += stepX
                    }
                    y += stepY
                }
                val dominant = selectDominantAccentHsv(hsvList) ?: return@runCatching null
                hsvToColor(dominant[0], dominant[1], dominant[2])
            }.getOrNull()
        }
        synchronized(accentCache) { accentCache[url] = color }
        return color
    }
}

@Composable
fun rememberImageBitmap(url: String?): State<ImageBitmap?> {
    val state = remember(url) { mutableStateOf<ImageBitmap?>(ImageLoader.cached(url)) }
    LaunchedEffect(url) {
        if (state.value == null) {
            state.value = ImageLoader.load(url)
        }
    }
    return state
}
