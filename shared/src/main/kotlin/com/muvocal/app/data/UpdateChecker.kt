package com.muvocal.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 版本维护平台：版本号来源于 GitHub Releases 的 tag，约定格式为 `<前缀><语义化版本>`，
 * 例如 `android-v0.8.0`、`windows-v1.1.0`；对应安装包名以 [assetPrefix] 开头。
 */
enum class UpdatePlatform(val tagPrefix: String, val assetPrefix: String) {
    ANDROID("android-v", "MuVocal-android"),

    /** 电视精简版：与 Android 共用版本 tag，安装包以 MuVocal-tv 区分。 */
    TV("android-v", "MuVocal-tv"),
    WINDOWS("windows-v", "MuVocal-windows"),
}

data class UpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val releaseName: String,
    val releaseNotes: String,
    val releasePageUrl: String,
    val downloadUrl: String,
    val publishedAt: String,
)

sealed class UpdateCheckResult {
    /** 当前已是最新版本；[latestVersion] 为远端该平台最新版本（远端暂无发布时为 null）。 */
    data class UpToDate(val latestVersion: String?) : UpdateCheckResult()

    data class Available(val info: UpdateInfo) : UpdateCheckResult()

    data class Failed(val message: String) : UpdateCheckResult()
}

/** 语义化版本比较：支持 "0.8.0"、"v1.1.0"、"0.7.0-beta.1" 等形式。 */
object VersionCompare {
    fun normalize(raw: String): String =
        raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
            .trim()

    fun compare(a: String, b: String): Int {
        val pa = parseParts(a)
        val pb = parseParts(b)
        val size = maxOf(pa.size, pb.size)
        for (i in 0 until size) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return if (x > y) 1 else -1
        }
        return 0
    }

    fun isNewer(latest: String, current: String): Boolean = compare(latest, current) > 0

    private fun parseParts(raw: String): List<Int> =
        normalize(raw).split('.').map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
}

/**
 * 通过 GitHub Releases API 检查最新版本，不携带任何账号 Token。
 * 仅比较与当前平台前缀匹配的非草稿、非预发布 Release。
 */
class UpdateChecker(
    private val platform: UpdatePlatform,
    private val http: OkHttpClient = defaultClient(),
) {
    suspend fun check(currentVersion: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(RELEASES_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "MuVocal/${VersionCompare.normalize(currentVersion)}")
                .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val hint = when (response.code) {
                        403, 429 -> "请求过于频繁，请稍后再试"
                        else -> "HTTP ${response.code}"
                    }
                    return@withContext UpdateCheckResult.Failed("GitHub 接口请求失败（$hint）")
                }
                val body = response.body?.string().orEmpty()
                parseResult(body, currentVersion)
            }
        } catch (e: IOException) {
            UpdateCheckResult.Failed("网络连接失败，请检查网络后重试")
        } catch (e: Exception) {
            UpdateCheckResult.Failed("检查更新失败：${e.message ?: "未知错误"}")
        }
    }

    internal fun parseResult(body: String, currentVersion: String): UpdateCheckResult {
        val releases = runCatching { JSONArray(body) }.getOrElse {
            return UpdateCheckResult.Failed("版本信息解析失败")
        }
        var best: UpdateInfo? = null
        for (i in 0 until releases.length()) {
            val item = releases.optJSONObject(i) ?: continue
            if (item.optBoolean("draft", false) || item.optBoolean("prerelease", false)) continue
            val tag = item.optString("tag_name")
            if (!tag.startsWith(platform.tagPrefix)) continue
            val version = VersionCompare.normalize(tag.removePrefix(platform.tagPrefix))
            if (version.isEmpty()) continue
            val pageUrl = item.optString("html_url")
            var downloadUrl = pageUrl
            val assets = item.optJSONArray("assets")
            if (assets != null) {
                for (j in 0 until assets.length()) {
                    val asset = assets.optJSONObject(j) ?: continue
                    if (asset.optString("name").startsWith(platform.assetPrefix)) {
                        downloadUrl = asset.optString("browser_download_url").ifBlank { pageUrl }
                        break
                    }
                }
            }
            val info = UpdateInfo(
                currentVersion = VersionCompare.normalize(currentVersion),
                latestVersion = version,
                releaseName = item.optString("name").ifBlank { tag },
                releaseNotes = item.optString("body").trim(),
                releasePageUrl = pageUrl,
                downloadUrl = downloadUrl,
                publishedAt = item.optString("published_at"),
            )
            if (best == null || VersionCompare.isNewer(version, best.latestVersion)) best = info
        }
        val latest = best ?: return UpdateCheckResult.UpToDate(null)
        return if (VersionCompare.isNewer(latest.latestVersion, currentVersion)) {
            UpdateCheckResult.Available(latest)
        } else {
            UpdateCheckResult.UpToDate(latest.latestVersion)
        }
    }

    companion object {
        const val REPO_OWNER = "bailichangchuan"
        const val REPO_NAME = "muvocal"
        const val RELEASES_URL = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases?per_page=100"

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
