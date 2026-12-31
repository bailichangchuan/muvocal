package com.muvocal.app.data

import android.os.Build

/**
 * 墨水屏设备检测：按常见墨水屏品牌/型号关键字与系统特征自动识别。
 * 用户仍可在「设置 → 外观与主题 → 墨水屏模式」中手动开关覆盖。
 */
object EinkDetector {
    private val cached: Boolean by lazy { detect() }

    fun isEinkDevice(): Boolean = cached

    private fun detect(): Boolean {
        val fields = listOf(
            Build.MANUFACTURER,
            Build.BRAND,
            Build.MODEL,
            Build.DEVICE,
            Build.PRODUCT,
            Build.HARDWARE,
        ).joinToString(" ").lowercase()
        val keywords = listOf(
            "eink", "e-ink", "e_ink",
            "onyx", "boox", "kobo", "kindle", "remarkable",
            "ireader", "hanvon", "bigme", "dasung", "inkpad", "yotaphone",
        )
        if (keywords.any { fields.contains(it) }) return true
        val characteristics = runCatching {
            val cls = Class.forName("android.os.SystemProperties")
            cls.getMethod("get", String::class.java).invoke(null, "ro.build.characteristics") as? String
        }.getOrNull().orEmpty().lowercase()
        return characteristics.contains("eink") || characteristics.contains("e-ink")
    }
}
