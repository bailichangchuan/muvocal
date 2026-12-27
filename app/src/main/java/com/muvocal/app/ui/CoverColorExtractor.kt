package com.muvocal.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.graphics.Color
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 专辑封面主色提取：复用 Coil 图片加载与缓存，内存中按封面 URL 缓存提取结果。
 */
object CoverColorExtractor {
    private const val MAX_CACHE_ENTRIES = 48
    private const val SAMPLE_SIZE = 64

    private val cache = object : LinkedHashMap<String, Int>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Int>): Boolean {
            return size > MAX_CACHE_ENTRIES
        }
    }

    suspend fun extract(context: Context, url: String?): Color? {
        if (url.isNullOrBlank()) return null
        val cached: Int?
        synchronized(cache) { cached = cache[url] }
        if (cached != null) return if (cached == 0) null else Color(cached)

        val argb = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .size(Size(SAMPLE_SIZE, SAMPLE_SIZE))
                    .allowHardware(false)
                    .build()
                val drawable = context.imageLoader.execute(request).drawable ?: return@runCatching 0
                val bitmap: Bitmap = if (drawable is BitmapDrawable && drawable.bitmap != null) {
                    val scaled = Bitmap.createScaledBitmap(drawable.bitmap, SAMPLE_SIZE, SAMPLE_SIZE, true)
                    scaled
                } else {
                    Bitmap.createBitmap(SAMPLE_SIZE, SAMPLE_SIZE, Bitmap.Config.ARGB_8888).also { out ->
                        val canvas = Canvas(out)
                        drawable.setBounds(0, 0, SAMPLE_SIZE, SAMPLE_SIZE)
                        drawable.draw(canvas)
                    }
                }
                val count = SAMPLE_SIZE * SAMPLE_SIZE
                val pixels = IntArray(count)
                bitmap.getPixels(pixels, 0, SAMPLE_SIZE, 0, 0, SAMPLE_SIZE, SAMPLE_SIZE)
                val hsvList = ArrayList<FloatArray>(count)
                for (pixel in pixels) {
                    val alpha = (pixel ushr 24) and 0xFF
                    if (alpha < 160) continue
                    hsvList.add(pixelToHsv(pixel))
                }
                val dominant = selectDominantAccentHsv(hsvList) ?: return@runCatching 0
                val c = hsvToColor(dominant[0], dominant[1], dominant[2])
                val colorInt = android.graphics.Color.argb(
                    255,
                    (c.red * 255f + 0.5f).toInt(),
                    (c.green * 255f + 0.5f).toInt(),
                    (c.blue * 255f + 0.5f).toInt(),
                )
                colorInt
            }.getOrDefault(0)
        }
        synchronized(cache) { cache[url] = argb }
        return if (argb == 0) null else Color(argb)
    }

    private fun pixelToHsv(pixel: Int): FloatArray {
        val r = ((pixel shr 16) and 0xFF) / 255f
        val g = ((pixel shr 8) and 0xFF) / 255f
        val b = (pixel and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        val hue = when {
            delta < 1e-5f -> 0f
            max == r -> 60f * (((g - b) / delta) % 6f)
            max == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { ((it % 360f) + 360f) % 360f }
        val sat = if (max < 1e-5f) 0f else delta / max
        return floatArrayOf(hue, sat, max)
    }
}
