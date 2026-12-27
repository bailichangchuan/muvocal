package com.muvocal.app.data

import kotlin.math.abs

/**
 * 音频流真实性与版本一致性校验（纯 JVM，供 Repository 与 PlaybackService 共用）。
 */
object AudioUrlVerifier {
    /** 接口层允许的最大时长偏差（ms）：不同封装封装时长四舍五入有 ±2s 误差，15s 足以拦截同名不同曲/剪辑版。 */
    const val URL_DURATION_TOLERANCE_MS = 15_000L

    /** 播放器解码完成后允许的最大时长偏差（ms）：超 3 秒以上的差值对长歌容限为 12 秒，以宽松者为准。 */
    fun durationMismatchTolerance(expectedMs: Long): Long = maxOf(12_000L, (expectedMs * 0.06).toLong())

    /**
     * 判断接口返回的 timeLength（秒）是否与曲目时长匹配。
     * expectedMs <= 0（未知时长）时返回 true。
     */
    fun isDurationCompatible(expectedMs: Long, returnedSec: Long, toleranceMs: Long = URL_DURATION_TOLERANCE_MS): Boolean {
        if (expectedMs <= 0L || returnedSec <= 0L) return true
        return abs(returnedSec * 1000L - expectedMs) <= toleranceMs
    }

    /**
     * 服务端下发文件哈希必须与请求的哈希一致（忽略大小写）；respHash 缺失时交由时长校验兜底。
     * 酷狗 /v5/url 在传入不匹配 album_audio_id 时会替换 hash 返回完全不相干的歌曲，必须拦截。
     */
    fun isHashMatch(requestedHash: String, respHash: String): Boolean {
        if (requestedHash.isBlank() || respHash.isBlank()) return true
        return requestedHash.equals(respHash.trim(), ignoreCase = true)
    }

    fun isPlayerDurationCompatible(expectedMs: Long, actualMs: Long): Boolean {
        if (expectedMs <= 0L || actualMs <= 0L) return true
        return abs(actualMs - expectedMs) <= durationMismatchTolerance(expectedMs)
    }

    /**
     * 试听片段判断：对非短曲（>60s），如果服务端只下发试听片段（is_free_part=1）则不应作为完整歌曲播放。
     */
    fun isUnwantedTrial(expectedMs: Long, isFreePart: Boolean): Boolean = isFreePart && expectedMs > 60_000L

    /**
     * 根据实际返回文件的格式和码率生成真实音质标识，而不是照搬请求参数（防止拿 128K MP3 标成无损 FLAC）。
     */
    fun normalizeActualQuality(extName: String?, bitRate: Long, requestedQuality: String): String {
        val ext = extName?.lowercase()?.trim().orEmpty()
        val bps = if (bitRate in 1..20_000) bitRate * 1000 else bitRate
        return when {
            ext == "flac" || ext == "ape" || ext == "wav" && bps >= 600_000 -> "flac"
            ext == "mp3" || ext == "m4a" || ext == "ogg" || ext == "opus" || ext.isBlank() -> {
                when {
                    bps >= 250_000 -> "320"
                    bps > 0L -> "128"
                    requestedQuality == "flac" && ext == "flac" -> "flac"
                    requestedQuality == "320" -> "320"
                    else -> "128"
                }
            }
            requestedQuality in listOf("flac", "320", "128") -> requestedQuality
            else -> "128"
        }
    }
}
