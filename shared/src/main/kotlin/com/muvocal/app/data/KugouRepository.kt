package com.muvocal.app.data

import com.muvocal.app.lyrics.KrcParser
import com.muvocal.app.lyrics.LrcParser
import com.muvocal.app.lyrics.LyricDoc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.zip.Inflater

data class SearchPageResult(
    val songs: List<Song>,
    val total: Int,
    val page: Int,
    val pageSize: Int,
)

const val SEARCH_PAGE_SIZE = 30

class KugouRepository(
    private val session: KugouSession,
    private val cacheDir: File? = null,
) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val dfidMutex = Mutex()

    private enum class SignType { ANDROID, WEB, NONE }

    private suspend fun ensureDfid() {
        if (session.dfid.isNotBlank()) return
        dfidMutex.withLock {
            if (session.dfid.isNotBlank()) return
            try {
                registerDevice()
            } catch (e: Exception) {
                MvLog.w(TAG, "register_dev failed: ${e.message}")
                session.dfid = KugouCrypto.randomDfid()
            }
        }
    }

    private suspend fun registerDevice() = withContext(Dispatchers.IO) {
        val dataMap = JSONObject().apply {
            put("availableRamSize", 4983533568L)
            put("availableRomSize", 48114719L)
            put("availableSDSize", 48114717L)
            put("basebandVer", "")
            put("batteryLevel", 100)
            put("batteryStatus", 3)
            put("brand", "Redmi")
            put("buildSerial", "unknown")
            put("device", "turner")
            put("imei", session.guid)
            put("imsi", "")
            put("manufacturer", "Xiaomi")
            put("uuid", session.guid)
            put("accelerometer", false)
            put("accelerometerValue", "")
            put("gravity", false)
            put("gravityValue", "")
            put("gyroscope", false)
            put("gyroscopeValue", "")
            put("light", false)
            put("lightValue", "")
            put("magnetic", false)
            put("magneticValue", "")
            put("orientation", false)
            put("orientationValue", "")
            put("pressure", false)
            put("pressureValue", "")
            put("step_counter", false)
            put("step_counterValue", "")
            put("temperature", false)
            put("temperatureValue", "")
        }
        val (aesKey, encryptedBody) = KugouCrypto.playlistAesEncrypt(dataMap.toString())
        val p = KugouCrypto.rsaEncryptLite(
            JSONObject().apply {
                put("aes", aesKey)
                put("uid", session.userId.toLongOrNull() ?: 0L)
                put("token", session.token)
            }.toString(),
        )
        val params = defaultParams(
            mapOf(
                "part" to "1",
                "platid" to "1",
                "p" to p,
            ),
            appId = KugouCrypto.LITE_APP_ID,
            clientVer = KugouCrypto.LITE_CLIENT_VER,
        )
        val signature = KugouCrypto.signAndroid(params, encryptedBody, lite = true)
        params["signature"] = signature
        val url = buildUrl("https://userservice.kugou.com/risk/v3/r_register_dev", params)
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("dfid", params["dfid"] ?: "-")
            .header("mid", session.mid)
            .header("clienttime", params["clienttime"] ?: "")
            .header("Content-Type", "application/x-www-form-urlencoded")
            .post(encryptedBody.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .build()
        http.newCall(request).execute().use { response ->
            val bytes = response.body?.bytes() ?: throw KugouException("设备注册响应为空")
            val base64 = Base64.getEncoder().encodeToString(bytes)
            val plain = try {
                KugouCrypto.playlistAesDecrypt(base64, aesKey)
            } catch (e: Exception) {
                String(bytes, Charsets.UTF_8)
            }
            val json = JSONObject(plain)
            val dfid = json.optJSONObject("data")?.optString("dfid").orEmpty()
            if (dfid.isNotBlank()) {
                session.dfid = dfid
                MvLog.d(TAG, "registered dfid=$dfid")
            } else {
                throw KugouException("设备注册失败：${plain.take(200)}")
            }
        }
    }

    private val tokenIsLite: Boolean
        get() = UrlResolutionPolicy.isLiteToken(session.tokenAppId)

    private fun sessionAppId(): String = UrlResolutionPolicy.appIdForToken(session.tokenAppId)
    private fun sessionClientVer(): String = UrlResolutionPolicy.clientVerForToken(session.tokenAppId)

    private fun defaultParams(
        extra: Map<String, String> = emptyMap(),
        appId: String = sessionAppId(),
        clientVer: String = sessionClientVer(),
        includeSession: Boolean = true,
    ): LinkedHashMap<String, String> {
        val params = linkedMapOf(
            "dfid" to session.dfid.ifBlank { "-" },
            "mid" to session.mid,
            "uuid" to "-",
            "appid" to appId,
            "clientver" to clientVer,
            "clienttime" to (System.currentTimeMillis() / 1000).toString(),
        )
        if (includeSession && session.token.isNotBlank()) {
            params["token"] = session.token
            if (session.userId.isNotBlank() && session.userId != "0") {
                params["userid"] = session.userId
            }
        }
        params.putAll(extra)
        return params
    }

    private fun buildUrl(base: String, params: Map<String, String>): String {
        val urlBuilder = base.toHttpUrl().newBuilder()
        params.forEach { (key, value) -> urlBuilder.addQueryParameter(key, value) }
        return urlBuilder.build().toString()
    }

    private suspend fun getJson(
        baseUrl: String,
        params: MutableMap<String, String>,
        headers: Map<String, String> = emptyMap(),
        signType: SignType = SignType.ANDROID,
        liteSign: Boolean = false,
    ): JSONObject = withContext(Dispatchers.IO) {
        if (signType != SignType.NONE) {
            val signature = when (signType) {
                SignType.WEB -> KugouCrypto.signWeb(params)
                SignType.ANDROID -> KugouCrypto.signAndroid(params, lite = liteSign)
                SignType.NONE -> ""
            }
            params["signature"] = signature
        }
        val url = buildUrl(baseUrl, params)
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("dfid", params["dfid"] ?: "-")
            .header("mid", params["mid"] ?: session.mid)
            .header("clienttime", params["clienttime"] ?: "")
            .header("kg-rc", "1")
            .header("kg-thash", "5d816a0")
            .header("kg-rec", "1")
            .header("kg-rf", "B9EDA08A64250DEFFBCADDEE00F8F25F")
        headers.forEach { (k, v) -> builder.header(k, v) }
        http.newCall(builder.get().build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw KugouException("HTTP ${response.code}: ${text.take(200)}")
            }
            try {
                JSONObject(text)
            } catch (e: Exception) {
                throw KugouException("响应不是 JSON：${text.take(200)}")
            }
        }
    }

    private suspend fun postJson(
        baseUrl: String,
        params: MutableMap<String, String>,
        body: JSONObject,
        headers: Map<String, String> = emptyMap(),
        signType: SignType = SignType.ANDROID,
        liteSign: Boolean = tokenIsLite,
    ): JSONObject = withContext(Dispatchers.IO) {
        val bodyText = body.toString()
        if (signType != SignType.NONE) {
            params["signature"] = KugouCrypto.signAndroid(params, bodyText, lite = liteSign)
        }
        val url = buildUrl(baseUrl, params)
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("dfid", params["dfid"] ?: "-")
            .header("mid", params["mid"] ?: session.mid)
            .header("clienttime", params["clienttime"] ?: "")
            .header("kg-rc", "1")
            .header("kg-thash", "5d816a0")
            .header("kg-rec", "1")
            .header("kg-rf", "B9EDA08A64250DEFFBCADDEE00F8F25F")
            .post(bodyText.toRequestBody("application/json; charset=utf-8".toMediaType()))
        headers.forEach { (k, v) -> builder.header(k, v) }
        http.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw KugouException("HTTP ${response.code}: ${text.take(200)}")
            }
            try {
                JSONObject(text)
            } catch (e: Exception) {
                throw KugouException("响应不是 JSON：${text.take(200)}")
            }
        }
    }

    suspend fun warmUp() {
        ensureDfid()
    }

    /**
     * 生成扫码登录二维码。
     * @param useLiteApp false=默认标准酷狗音乐（appid=1005，用酷狗音乐 App 扫码）；true=手动开启的酷狗概念版（appid=3116，用酷狗概念版 App 扫码）。
     * 扫码后签发的 token 归属对应 appid，后续请求按 token 平台选择签名与取流端点，避免跨平台 20018。
     */
    suspend fun getQrLogin(useLiteApp: Boolean = false): QrLoginInfo {
        ensureDfid()
        val targetAppId = if (useLiteApp) KugouCrypto.LITE_APP_ID else KugouCrypto.STANDARD_APP_ID
        val targetClientVer = if (useLiteApp) KugouCrypto.LITE_CLIENT_VER else KugouCrypto.STANDARD_CLIENT_VER
        val params = defaultParams(
            mapOf(
                "appid" to "1001",
                "type" to "1",
                "plat" to "4",
                "qrcode_txt" to "https://h5.kugou.com/apps/loginQRCode/html/index.html?appid=$targetAppId&",
                "srcappid" to KugouCrypto.SRC_APP_ID,
                "clientver" to targetClientVer,
            ),
            appId = targetAppId,
            clientVer = targetClientVer,
            includeSession = false,
        )
        val json = getJson(
            "https://login-user.kugou.com/v2/qrcode",
            params,
            signType = SignType.WEB,
        )
        val code = extractErrorCode(json)
        val data = json.optJSONObject("data")
        val key = data?.optString("qrcode").orEmpty().ifBlank { json.optString("qrcode") }
        val image = data?.optString("qrcode_img").orEmpty().ifBlank { json.optString("qrcode_img") }
        val apiError = sequenceOf(json.optString("error"), json.optString("errmsg"), json.optString("message"))
            .firstOrNull { !it.isNullOrBlank() }.orEmpty()
        if (code != 0 || json.optInt("status", 1) == 0 || key.isBlank() || image.isBlank()) {
            MvLog.w(TAG, "getQrLogin failed: code=$code status=${json.optInt("status", 1)} body=${json.toString().take(300)}")
            throw KugouException(
                when {
                    code != 0 -> friendlyUrlError(code, apiError, json.optInt("status", 1))
                    apiError.isNotBlank() -> apiError
                    else -> "二维码接口未返回有效数据"
                },
            )
        }
        return QrLoginInfo(key = key, imageDataUrl = image)
    }

    suspend fun checkQrLogin(key: String, useLiteApp: Boolean = false): QrCheckResult {
        ensureDfid()
        val targetAppId = if (useLiteApp) KugouCrypto.LITE_APP_ID else KugouCrypto.STANDARD_APP_ID
        val targetClientVer = if (useLiteApp) KugouCrypto.LITE_CLIENT_VER else KugouCrypto.STANDARD_CLIENT_VER
        val params = defaultParams(
            mapOf(
                "plat" to "4",
                "appid" to targetAppId,
                "clientver" to targetClientVer,
                "srcappid" to KugouCrypto.SRC_APP_ID,
                "qrcode" to key,
                "dev" to session.dev,
            ),
            appId = targetAppId,
            clientVer = targetClientVer,
            includeSession = false,
        )
        val json = getJson(
            "https://login-user.kugou.com/v2/get_userinfo_qrcode",
            params,
            signType = SignType.WEB,
        )
        val code = extractErrorCode(json)
        if (code != 0) {
            val apiError = sequenceOf(json.optString("error"), json.optString("errmsg"), json.optString("message"))
                .firstOrNull { !it.isNullOrBlank() }.orEmpty()
            MvLog.w(TAG, "checkQrLogin failed: code=$code body=${json.toString().take(300)}")
            throw KugouException(friendlyUrlError(code, apiError, json.optInt("status", 1)))
        }
        val data = json.optJSONObject("data")
        val raw = data?.optInt("status", -1) ?: -1
        val status = when (raw) {
            0 -> QrStatus.EXPIRED
            1 -> QrStatus.WAITING
            2 -> QrStatus.SCANNED
            4 -> QrStatus.CONFIRMED
            else -> QrStatus.UNKNOWN
        }
        val token = data?.optString("token")?.takeIf { it.isNotBlank() }
        val userId = data?.optString("userid")?.takeIf { it.isNotBlank() }
        if (status == QrStatus.CONFIRMED && token != null && userId != null) {
            session.saveLogin(token, userId, tokenAppId = targetAppId)
        }
        return QrCheckResult(status = status, token = token, userId = userId, rawStatus = raw)
    }

    suspend fun search(keyword: String, page: Int = 1): List<Song> =
        searchPage(keyword, page, SEARCH_PAGE_SIZE).songs

    suspend fun searchPage(
        keyword: String,
        page: Int = 1,
        pageSize: Int = SEARCH_PAGE_SIZE,
    ): SearchPageResult {
        ensureDfid()
        val params = defaultParams(
            mapOf(
                "keyword" to keyword,
                "page" to page.toString(),
                "pagesize" to pageSize.toString(),
                "platform" to "AndroidFilter",
                "iscorrection" to "1",
                "privilegefilter" to "0",
                "area_code" to "1",
                "dopicfull" to "1",
            ),
        )
        val json = getJson(
            "https://complexsearch.kugou.com/v2/search/song",
            params,
            headers = mapOf("x-router" to "complexsearch.kugou.com"),
            liteSign = tokenIsLite,
        )
        val data = json.optJSONObject("data")
        val lists = data?.optJSONArray("lists") ?: JSONArray()
        val result = ArrayList<Song>(lists.length())
        for (i in 0 until lists.length()) {
            parseSong(lists.optJSONObject(i))?.let { result.add(it) }
        }
        val total = data?.optInt("total", 0) ?: 0
        return SearchPageResult(
            songs = result,
            total = total,
            page = page,
            pageSize = pageSize,
        )
    }

    suspend fun getUserPlaylists(): List<Playlist> {
        if (!session.isLoggedIn) throw KugouException("尚未登录")
        ensureDfid()
        val params = defaultParams(
            mapOf(
                "plat" to "1",
                "userid" to session.userId,
                "token" to session.token,
            ),
        )
        val body = JSONObject().apply {
            put("userid", session.userId)
            put("token", session.token)
            put("total_ver", 979)
            put("type", 2)
            put("page", 1)
            put("pagesize", 50)
        }
        val json = postJson(
            "https://gateway.kugou.com/v7/get_all_list",
            params,
            body,
            headers = mapOf("x-router" to "cloudlist.service.kugou.com"),
        )
        val code = extractErrorCode(json)
        if (code in SESSION_ERROR_CODES) {
            throw SessionExpiredException("酷狗登录状态已失效（error_code=$code），请重新扫码登录", code)
        }
        val data = json.optJSONObject("data")
            ?: throw KugouException(friendlyUrlError(code, firstString(json, "error", "message"), json.optInt("status", 1)))
        val result = LinkedHashMap<String, Playlist>()
        collectPlaylists(data, result)
        return result.values.toList()
    }

    suspend fun getPlaylistTracks(playlist: Playlist): List<Song> {
        ensureDfid()
        val result = ArrayList<Song>()
        if (playlist.globalCollectionId.isNotBlank()) {
            try {
                val seen = HashSet<String>()
                var begin = 0
                val pageSize = 300
                var pageCount = 0
                while (pageCount < 4) {
                    val params = defaultParams(
                        mapOf(
                            "area_code" to "1",
                            "begin_idx" to begin.toString(),
                            "plat" to "1",
                            "type" to "1",
                            "mode" to "1",
                            "personal_switch" to "1",
                            "extend_fields" to "abtags,hot_cmt,popularization",
                            "pagesize" to pageSize.toString(),
                            "global_collection_id" to playlist.globalCollectionId,
                        ),
                    )
                    val json = getJson(
                        "https://gateway.kugou.com/pubsongs/v2/get_other_list_file_nofilt",
                        params,
                        liteSign = tokenIsLite,
                    )
                    val pageSongs = ArrayList<Song>()
                    collectSongs(json.optJSONObject("data") ?: json, pageSongs)
                    val fresh = pageSongs.filter { seen.add(it.id) }
                    if (fresh.isEmpty()) break
                    result.addAll(fresh)
                    if (pageSongs.size < pageSize) break
                    begin += pageSize
                    pageCount++
                }
            } catch (e: Exception) {
                MvLog.w(TAG, "pub playlist tracks failed: ${e.message}")
            }
        }
        if (result.isEmpty() && playlist.listId.isNotBlank()) {
            // v4 兜底按页拉取完整歌单，修复大歌单只拉到前 300 首的问题。
            val seen = HashSet<String>()
            for (page in 1..10) {
                val params = defaultParams()
                val body = JSONObject().apply {
                    put("listid", playlist.listId)
                    put("userid", session.userId)
                    put("type", 0)
                    put("page", page)
                    put("pagesize", 300)
                    put("area_code", 1)
                    put("allplatform", 1)
                    put("show_cover", 1)
                    put("token", session.token)
                }
                val json = postJson(
                    "https://gateway.kugou.com/v4/get_list_all_file_v3",
                    params,
                    body,
                    headers = mapOf("x-router" to "cloudlist.service.kugou.com"),
                )
                val pageSongs = ArrayList<Song>()
                collectSongs(json.optJSONObject("data") ?: json, pageSongs)
                val fresh = pageSongs.filter { seen.add(it.id) }
                if (fresh.isEmpty()) break
                result.addAll(fresh)
                if (pageSongs.size < 300) break
            }
        }
        return result.distinctBy { it.id }
    }

    /** 新建自建歌单（cloudlist /v5/add_list）。 */
    suspend fun createPlaylist(name: String, isPrivate: Boolean = false): Boolean {
        if (!session.isLoggedIn) throw KugouException("尚未登录")
        ensureDfid()
        val cleanName = name.trim().take(40)
        if (cleanName.isBlank()) throw KugouException("歌单名称不能为空")
        val clientTime = (System.currentTimeMillis() / 1000).toString()
        val params = defaultParams(
            mapOf("last_time" to clientTime, "last_area" to "gztx"),
        )
        val body = JSONObject().apply {
            put("userid", session.userId)
            put("token", session.token)
            put("total_ver", 0)
            put("name", cleanName)
            put("type", 0)
            put("source", 1)
            put("is_pri", if (isPrivate) 1 else 0)
            put("list_create_userid", session.userId)
            put("from_shupinmv", 0)
        }
        val json = postJson(
            "https://gateway.kugou.com/cloudlist.service/v5/add_list",
            params,
            body,
            headers = mapOf("x-router" to "cloudlist.service.kugou.com"),
        )
        return checkCloudlistResult(json, "新建歌单")
    }

    /** 向歌单添加一首或多首歌曲（cloudlist /v6/add_song）。 */
    suspend fun addSongsToPlaylist(listId: String, songs: List<Song>): Boolean {
        if (!session.isLoggedIn) throw KugouException("尚未登录")
        if (listId.isBlank() || songs.isEmpty()) throw KugouException("参数不完整，无法加入歌单")
        ensureDfid()
        val clientTime = (System.currentTimeMillis() / 1000).toString()
        val params = defaultParams(
            mapOf("last_time" to clientTime, "last_area" to "gztx"),
        )
        val data = JSONArray()
        songs.filter { it.hash.isNotBlank() && !it.isLocal }.take(200).forEach { song ->
            data.put(
                JSONObject().apply {
                    put("number", 1)
                    put("name", song.name)
                    put("hash", song.hash.lowercase())
                    put("size", 0)
                    put("sort", 0)
                    put("timelen", song.durationMs)
                    put("bitrate", 0)
                    put("album_id", song.albumId.toLongOrNull() ?: 0L)
                    put("mixsongid", song.id.toLongOrNull() ?: 0L)
                },
            )
        }
        if (data.length() == 0) throw KugouException("本地文件暂不支持直接上传到酷狗歌单")
        val body = JSONObject().apply {
            put("userid", session.userId)
            put("token", session.token)
            put("listid", listId)
            put("list_ver", 0)
            put("type", 0)
            put("slow_upload", 1)
            put("scene", "false;null")
            put("data", data)
        }
        val json = postJson(
            "https://gateway.kugou.com/cloudlist.service/v6/add_song",
            params,
            body,
            headers = mapOf("x-router" to "cloudlist.service.kugou.com"),
        )
        return checkCloudlistResult(json, "添加歌曲")
    }

    /** 从歌单移除歌曲（需要歌单内 fileid，cloudlist /v4/delete_songs）。 */
    suspend fun removeSongsFromPlaylist(listId: String, songs: List<Song>): Boolean {
        if (!session.isLoggedIn) throw KugouException("尚未登录")
        if (listId.isBlank() || songs.isEmpty()) throw KugouException("参数不完整，无法移除歌曲")
        ensureDfid()
        val fileIds = songs.mapNotNull { (it.fileId ?: it.id).toLongOrNull() }.distinct()
        if (fileIds.isEmpty()) throw KugouException("缺少歌单条目 fileid，无法定位删除项")
        val params = defaultParams()
        val data = JSONArray()
        fileIds.forEach { fid -> data.put(JSONObject().put("fileid", fid)) }
        val body = JSONObject().apply {
            put("listid", listId)
            put("userid", session.userId)
            put("data", data)
            put("type", 0)
            put("token", session.token)
            put("list_ver", 0)
        }
        val json = postJson(
            "https://cloudlist.service.kugou.com/v4/delete_songs",
            params,
            body,
            headers = mapOf("x-router" to "cloudlist.service.kugou.com"),
        )
        return checkCloudlistResult(json, "移除歌曲")
    }

    private fun checkCloudlistResult(json: JSONObject, action: String): Boolean {
        val code = extractErrorCode(json)
        val status = json.optInt("status", if (code == 0) 1 else 0)
        if (code == 20017 || code == 20018) {
            throw SessionExpiredException("酷狗登录状态已失效（error_code=$code），请重新扫码登录", code)
        }
        if (status != 1 && json.has("status")) {
            val err = firstString(json, "error", "message", "errmsg")
            throw KugouException("$action 失败：${friendlyUrlError(code, err, status)}")
        }
        return true
    }

    suspend fun getHistory(): List<Song> {
        if (!session.isLoggedIn) throw KugouException("尚未登录")
        ensureDfid()
        val params = defaultParams()
        val body = JSONObject().apply {
            put("token", session.token)
            put("userid", session.userId)
            put("source_classify", "app")
            put("to_subdivide_sr", 1)
        }
        val json = postJson(
            "https://gateway.kugou.com/playhistory/v1/get_songs",
            params,
            body,
        )
        val result = ArrayList<Song>()
        collectSongs(json.optJSONObject("data") ?: json, result)
        return result
    }

    suspend fun resolveUrl(
        song: Song,
        preferredQuality: String = "flac",
        excludedUrls: Set<String> = emptySet(),
    ): ResolvedAudio = withContext(Dispatchers.IO) {
        ensureDfid()
        val enriched = enrichSongHashes(song)
        val rawCandidates = buildList {
            if (!enriched.sqHash.isNullOrBlank()) add("flac" to enriched.sqHash!!)
            if (!enriched.hqHash.isNullOrBlank()) add("320" to enriched.hqHash!!)
            if (enriched.hash.isNotBlank()) add("128" to enriched.hash)
        }.distinctBy { it.first + ":" + it.second.lowercase() }
        val qualityRank = when (preferredQuality) {
            "320" -> listOf("320", "flac", "128")
            "128" -> listOf("128", "320", "flac")
            else -> listOf("flac", "320", "128")
        }
        val candidates = rawCandidates.sortedBy { qualityRank.indexOf(it.first).let { idx -> if (idx < 0) 99 else idx } }
        if (candidates.isEmpty()) throw KugouException("歌曲没有可用 hash")
        var lastError = "接口未下发可用音频地址"
        var authErrorCode = 0
        val expectedDurationMs = if (song.durationMs > 0L) song.durationMs else enriched.durationMs

        // 只使用与 token 所属 appid 一致的 /v5/url 平台：跨平台 appid 必返回 20018（平台不符），不能误判为登录过期。
        for (lite in UrlResolutionPolicy.urlPlatformsToTry(session.tokenAppId)) {
            for ((quality, hash) in candidates) {
                val attempt = requestAudioUrl(enriched, quality, hash, lite = lite)
                val valid = attempt.acceptIfUsable(enriched, song, hash, excludedUrls)
                if (valid != null) {
                    MvLog.d(TAG, "resolve ok ${if (lite) "lite" else "std"} q=${valid.quality} expectedQ=$quality timeLen=${attempt.timeLengthSec} respHash=${attempt.respHash.take(10)}")
                    return@withContext valid
                }
                if (attempt.isSessionError && authErrorCode == 0) authErrorCode = attempt.code
                lastError = when {
                    attempt.error.isNotBlank() -> attempt.error
                    !AudioUrlVerifier.isHashMatch(hash, attempt.respHash) ->
                        "接口返回了其他音频版本（已拦截防止串歌）"
                    AudioUrlVerifier.isUnwantedTrial(expectedDurationMs, attempt.isFreePart) ->
                        "仅获取到试听片段，需要会员或完整音源授权"
                    !AudioUrlVerifier.isDurationCompatible(expectedDurationMs, attempt.timeLengthSec) ->
                        "接口返回音源时长与歌曲不符（已拦截防止串歌）"
                    else -> "接口未下发可用音频地址"
                }
                // token 对所属平台明确失效（20017/20018）时换 hash 无意义，直接终止并上报会话失效
                if (attempt.isSessionError) break
            }
        }
        // 网页 play/songinfo 兜底（Web 签名；SSA 风控常见，失败时仅记日志，绝不覆盖 /v5/url 的真实失败原因）
        if (authErrorCode == 0) {
            val (_, bestHash) = candidates.first()
            val attempt = requestWebSongInfo(enriched, bestHash, "1014")
            val valid = attempt.acceptIfUsable(enriched, song, bestHash, excludedUrls)
            if (valid != null) {
                MvLog.d(TAG, "resolve ok web songinfo q=${valid.quality} timeLen=${attempt.timeLengthSec}")
                return@withContext valid
            }
            if (lastError.isBlank()) {
                lastError = UrlResolutionPolicy.mergeFallbackError(lastError, attempt.error)
            }
        }
        if (authErrorCode != 0) {
            throw SessionExpiredException(
                "酷狗登录状态已失效（error_code=$authErrorCode），请重新扫码登录",
                errorCode = authErrorCode,
            )
        }
        throw KugouException("获取播放地址失败：$lastError")
    }

    private data class UrlAttempt(
        val url: String?,
        val backupUrl: String? = null,
        val error: String = "",
        val code: Int = 0,
        val status: Int = 1,
        val respHash: String = "",
        val timeLengthSec: Long = 0L,
        val bitRate: Long = 0L,
        val extName: String = "",
        val isFreePart: Boolean = false,
        val isSessionError: Boolean = false,
        val actualQuality: String = "128",
    )

    private fun UrlAttempt.acceptIfUsable(
        enriched: Song,
        original: Song,
        requestedHash: String,
        excludedUrls: Set<String>,
    ): ResolvedAudio? {
        val candidateUrls = listOfNotNull(url, backupUrl).filter { it.startsWith("http") && it !in excludedUrls }
        val chosen = candidateUrls.firstOrNull() ?: return null
        val expectedDuration = if (original.durationMs > 0L) original.durationMs else enriched.durationMs
        if (!AudioUrlVerifier.isHashMatch(requestedHash, respHash)) {
            MvLog.w(TAG, "reject substituted hash: req=${requestedHash.take(10)} resp=${respHash.take(10)}")
            return null
        }
        if (AudioUrlVerifier.isUnwantedTrial(expectedDuration, isFreePart)) {
            MvLog.w(TAG, "reject trial fragment: expectedMs=$expectedDuration timeLenSec=$timeLengthSec")
            return null
        }
        if (!AudioUrlVerifier.isDurationCompatible(expectedDuration, timeLengthSec)) {
            MvLog.w(TAG, "reject duration mismatch: expectedMs=$expectedDuration returnedSec=$timeLengthSec respHash=${respHash.take(10)}")
            return null
        }
        return ResolvedAudio(url = chosen, quality = actualQuality)
    }

    private suspend fun requestAudioUrl(
        song: Song,
        quality: String,
        hash: String,
        lite: Boolean,
    ): UrlAttempt {
        // 只按精确 hash 请求：实测传入 album_audio_id 会让服务端优先下发该 ID 对应的不相干曲目（串歌）。
        return requestV5UrlRaw(song, quality, hash, lite = lite)
    }

    private suspend fun requestV5UrlRaw(
        song: Song,
        quality: String,
        hash: String,
        lite: Boolean,
    ): UrlAttempt {
        return try {
            val appId = if (lite) KugouCrypto.LITE_APP_ID else KugouCrypto.STANDARD_APP_ID
            val clientVer = if (lite) KugouCrypto.LITE_CLIENT_VER else KugouCrypto.STANDARD_CLIENT_VER
            val params = defaultParams(
                mapOf(
                    "album_id" to "0",
                    "area_code" to "1",
                    "hash" to hash.lowercase(),
                    "ssa_flag" to "is_fromtrack",
                    "version" to "11430",
                    "page_id" to if (lite) "967177915" else "151369488",
                    "quality" to quality,
                    "album_audio_id" to "0",
                    "behavior" to "play",
                    "pid" to if (lite) "411" else "2",
                    "cmd" to "26",
                    "pidversion" to "3001",
                    "IsFreePart" to "0",
                    "ppage_id" to if (lite) {
                        "356753938,823673182,967485191"
                    } else {
                        "463467626,350369493,788954147"
                    },
                    "cdnBackup" to "1",
                    "module" to "",
                    "clientver" to "11430",
                ),
                appId = appId,
                clientVer = clientVer,
            )
            params["key"] = KugouCrypto.signKey(
                hash.lowercase(),
                session.mid,
                session.userId,
                appId,
                lite = lite,
            )
            val json = getJson(
                "https://gateway.kugou.com/v5/url",
                params,
                headers = mapOf("x-router" to "trackercdn.kugou.com"),
                liteSign = lite,
            )
            parseUrlResponse(json, defaultQuality = quality, tag = if (lite) "v5-lite" else "v5-std")
        } catch (e: Exception) {
            val message = e.message ?: "网络错误"
            UrlAttempt(
                null,
                error = friendlyUrlError(0, message),
                code = if (message.contains("35104")) 35104 else 0,
            )
        }
    }

    private suspend fun requestWebSongInfo(song: Song, hash: String, webAppId: String): UrlAttempt {
        return try {
            val extra = linkedMapOf(
                "srcappid" to KugouCrypto.SRC_APP_ID,
                "clientver" to "20000",
                "appid" to webAppId,
                "platid" to "4",
                "hash" to hash.lowercase(),
            )
            if (song.albumId.isNotBlank() && song.albumId != "0") {
                extra["album_id"] = song.albumId
            }
            val webMid = session.mid.takeIf { it.length == 32 && it.all { c -> c.isDigit() || c in 'a'..'f' } } ?: KugouCrypto.md5(session.mid)
            extra["mid"] = webMid
            extra["uuid"] = webMid
            extra["dfid"] = "-"
            val params = defaultParams(
                extra = extra,
                appId = webAppId,
                clientVer = "20000",
                includeSession = session.token.isNotBlank(),
            )
            val json = getJson(
                "https://wwwapi.kugou.com/play/songinfo",
                params,
                headers = mapOf(
                    "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36",
                    "Referer" to "https://www.kugou.com/",
                ),
                signType = SignType.WEB,
            )
            parseUrlResponse(json, defaultQuality = "", tag = "web-songinfo", preferDataObject = true)
        } catch (e: Exception) {
            UrlAttempt(null, error = e.message ?: "网页兜底网络错误")
        }
    }

    private fun parseUrlResponse(
        json: JSONObject,
        defaultQuality: String,
        tag: String,
        preferDataObject: Boolean = false,
    ): UrlAttempt {
        val dataObj = json.optJSONObject("data")
        val code = extractErrorCode(json)
        val status = json.optInt("status", dataObj?.optInt("status", 1) ?: 1)
        val primaryKeys = arrayOf("url", "play_url")
        val backupKeys = arrayOf("backupUrl", "backup_url", "play_backup_url")
        val dataUrl = if (preferDataObject || json.opt("url") !is JSONArray && json.opt("play_url") == null) {
            dataObj?.let { firstHttpUrl(it, *primaryKeys) }
        } else null
        val url = (if (preferDataObject) dataUrl else null)
            ?: firstHttpUrl(json, *primaryKeys)
            ?: dataUrl
            ?: dataObj?.let { firstHttpUrl(it, *backupKeys) }
            ?: firstHttpUrl(json, *backupKeys)
        val backupUrl = if (preferDataObject) {
            dataObj?.let { firstHttpUrl(it, *backupKeys) }
        } else {
            firstHttpUrl(json, *backupKeys)
        }
        val apiError = firstString(json, "error", "message", "errmsg")
            .ifBlank { dataObj?.let { firstString(it, "error", "message", "errmsg") }.orEmpty() }
            .let { if (it.equals("null", ignoreCase = true)) "" else it }
        val timeLengthSec = readLongAny(json, dataObj, "timeLength", "timelen")
        val bitRate = readLongAny(json, dataObj, "bitRate", "bitrate")
        val extName = firstString(json, "extName", "format")
            .ifBlank { dataObj?.let { firstString(it, "extName", "format") }.orEmpty() }
        val respHash = firstString(json, "hash")
            .ifBlank { dataObj?.let { firstString(it, "hash") }.orEmpty() }
        val isFreePart = readIntAny(json, dataObj, "is_free_part", "IsFreePart", "isFreePart") == 1

        val isSessionErr = code == 20017 || code == 20018
        if (url.isNullOrBlank() || !url.startsWith("http") || code in SESSION_ERROR_CODES) {
            val msg = friendlyUrlError(code, apiError, status)
            MvLog.i(TAG, "$tag no-url code=$code status=$status err=$apiError msg=$msg")
            return UrlAttempt(
                url = null,
                error = msg,
                code = code,
                status = status,
                isSessionError = isSessionErr,
            )
        }
        val computedQuality = AudioUrlVerifier.normalizeActualQuality(extName, bitRate, defaultQuality)
        val previewUrl = url ?: ""
        val attempt = UrlAttempt(
            url = previewUrl,
            backupUrl = backupUrl?.takeIf { it.startsWith("http") && it != url },
            code = code,
            status = status,
            respHash = respHash,
            timeLengthSec = timeLengthSec,
            bitRate = bitRate,
            extName = extName,
            isFreePart = isFreePart,
            isSessionError = isSessionErr,
            actualQuality = computedQuality,
        )
        MvLog.d(TAG, "$tag ok defaultQ=$defaultQuality actualQ=$computedQuality ext=$extName br=$bitRate timeLen=${timeLengthSec}s freePart=$isFreePart hash=${respHash.take(10)}")
        return attempt
    }

    private fun extractErrorCode(json: JSONObject): Int {
        for (key in listOf("error_code", "errcode", "err_code", "errorCode")) {
            val value = json.opt(key)
            if (value is Number) return value.toInt()
            if (value is String && value.toIntOrNull() != null) return value.toInt()
        }
        val dataObj = json.optJSONObject("data")
        if (dataObj != null) {
            for (key in listOf("error_code", "errcode", "err_code", "errorCode")) {
                val value = dataObj.opt(key)
                if (value is Number && value.toInt() != 0) return value.toInt()
                if (value is String && value.toIntOrNull() != null) return value.toInt()
            }
        }
        return 0
    }

    private fun firstHttpUrl(obj: JSONObject, vararg keys: String): String? {
        for (key in keys) {
            when (val v = obj.opt(key)) {
                is JSONArray -> {
                    for (i in 0 until v.length()) {
                        val s = v.optString(i)
                        if (s.startsWith("http")) return s
                    }
                }
                is String -> if (v.startsWith("http")) return v
            }
        }
        return null
    }

    private fun readLongAny(root: JSONObject, nested: JSONObject?, vararg keys: String): Long {
        for (key in keys) {
            val v = root.opt(key) ?: nested?.opt(key)
            if (v is Number) return v.toLong()
            if (v is String) v.toDoubleOrNull()?.toLong()?.let { return it }
        }
        return 0L
    }

    private fun readIntAny(root: JSONObject, nested: JSONObject?, vararg keys: String): Int {
        for (key in keys) {
            val v = root.opt(key) ?: nested?.opt(key)
            if (v is Boolean) return if (v) 1 else 0
            if (v is Number) return v.toInt()
            if (v is String && v == "1") return 1
        }
        return 0
    }

    private fun friendlyUrlError(code: Int, apiError: String, status: Int = 1): String =
        UrlResolutionPolicy.friendlyUrlError(code, apiError, status)

    private suspend fun enrichSongHashes(song: Song): Song {
        if (!song.sqHash.isNullOrBlank() || !song.hqHash.isNullOrBlank()) return song
        if (song.hash.isBlank()) return song
        return try {
            val clientTime = System.currentTimeMillis()
            val params = defaultParams(
                appId = KugouCrypto.STANDARD_APP_ID,
                clientVer = KugouCrypto.STANDARD_CLIENT_VER,
            )
            val body = JSONObject().apply {
                put("appid", KugouCrypto.STANDARD_APP_ID)
                put("clienttime", clientTime)
                put("clientver", KugouCrypto.STANDARD_CLIENT_VER)
                put("data", JSONArray().put(JSONObject().apply {
                    put("hash", song.hash)
                    put("audio_id", 0)
                }))
                put("dfid", session.dfid.ifBlank { "-" })
                put("key", KugouCrypto.signParamsKey(clientTime.toString()))
                put("mid", session.mid)
                if (session.token.isNotBlank()) put("token", session.token)
                if (session.userId.isNotBlank() && session.userId != "0") put("userid", session.userId)
            }
            val json = postJson(
                "http://kmr.service.kugou.com/v1/audio/audio",
                params,
                body,
                liteSign = false,
                headers = mapOf("x-router" to "kmr.service.kugou.com"),
            )
            val info = json.optJSONArray("data")?.optJSONObject(0) ?: return song
            val sq = info.optString("hash_flac").takeIf { it.isNotBlank() }
            val hq = info.optString("hash_320").takeIf { it.isNotBlank() }
            val hash128 = info.optString("hash_128").ifBlank { info.optString("hash") }.takeIf { it.isNotBlank() }
            song.copy(
                sqHash = song.sqHash?.takeIf { it.isNotBlank() } ?: sq,
                hqHash = song.hqHash?.takeIf { it.isNotBlank() } ?: hq,
                hash = song.hash.ifBlank { hash128 ?: "" },
            )
        } catch (e: Exception) {
            MvLog.w(TAG, "audio info failed: ${e.message}")
            song
        }
    }

    suspend fun getLyric(song: Song): LyricDoc? {
        lyricCacheDir()?.let { dir ->
            val key = lyricCacheKey(song)
            val krcFile = File(dir, "$key.krc")
            val yrcFile = File(dir, "$key.yrc")
            val lrcFile = File(dir, "$key.lrc")
            runCatching {
                if (krcFile.exists() && krcFile.length() > 0L) {
                    val doc = KrcParser.parse(krcFile.readText(Charsets.UTF_8))
                    if (doc.lines.isNotEmpty()) return doc
                }
                if (yrcFile.exists() && yrcFile.length() > 0L) {
                    val doc = com.muvocal.app.lyrics.YrcParser.parse(yrcFile.readText(Charsets.UTF_8))
                    if (doc.lines.isNotEmpty()) return doc
                }
                if (lrcFile.exists() && lrcFile.length() > 0L) {
                    val doc = LrcParser.parse(lrcFile.readText(Charsets.UTF_8))
                    if (doc.lines.isNotEmpty()) return doc
                }
            }
        }
        ensureDfid()
        val searchParams = linkedMapOf(
            "album_audio_id" to "0",
            "appid" to KugouCrypto.STANDARD_APP_ID,
            "clientver" to KugouCrypto.STANDARD_CLIENT_VER,
            "duration" to "0",
            "hash" to song.hash,
            "keyword" to "${song.artist} - ${song.name}",
            "lrctxt" to "1",
            "man" to "no",
        )
        val searchJson = try {
            getJson(
                "https://lyrics.kugou.com/v1/search",
                searchParams,
                signType = SignType.ANDROID,
            )
        } catch (e: Exception) {
            MvLog.w(TAG, "lyric search failed: ${e.message}")
            return null
        }
        val candidates = searchJson.optJSONArray("candidates")
            ?: searchJson.optJSONArray("ugccandidates")
            ?: JSONArray()
        val candidate = candidates.optJSONObject(0) ?: return null
        val id = candidate.optString("id")
        val accessKey = candidate.optString("accesskey")
        if (id.isBlank() || accessKey.isBlank()) return null

        for (fmt in listOf("krc", "yrc", "lrc")) {
            val params = defaultParams(
                mapOf(
                    "ver" to "1",
                    "client" to "android",
                    "id" to id,
                    "accesskey" to accessKey,
                    "fmt" to fmt,
                    "charset" to "utf8",
                ),
                appId = KugouCrypto.STANDARD_APP_ID,
                clientVer = KugouCrypto.STANDARD_CLIENT_VER,
            )
            try {
                val json = getJson(
                    "https://lyrics.kugou.com/download",
                    params,
                    liteSign = false,
                )
                val content = json.optString("content")
                if (content.isBlank()) continue
                if (fmt == "krc" && json.optInt("contenttype", 0) == 0) {
                    val decoded = decodeKrc(content)
                    if (decoded.isNotBlank()) {
                        val doc = KrcParser.parse(decoded)
                        if (doc.lines.isNotEmpty()) {
                            saveLyricCache(song, "krc", decoded)
                            return doc
                        }
                    }
                } else {
                    val text = String(Base64.getMimeDecoder().decode(content), Charsets.UTF_8)
                    val doc = when (fmt) {
                        "yrc" -> com.muvocal.app.lyrics.YrcParser.parse(text)
                        else -> LrcParser.parse(text)
                    }
                    if (doc.lines.isNotEmpty()) {
                        saveLyricCache(song, fmt, text)
                        return doc
                    }
                }
            } catch (e: Exception) {
                MvLog.w(TAG, "lyric download $fmt failed: ${e.message}")
            }
        }
        return null
    }

    private fun lyricCacheDir(): File? = cacheDir?.let { File(it, "lyric_cache") }

    private fun lyricCacheKey(song: Song): String = (song.hash.ifBlank { song.id }).lowercase()

    private fun saveLyricCache(song: Song, ext: String, text: String) {
        val dir = lyricCacheDir() ?: return
        runCatching {
            dir.mkdirs()
            File(dir, "${lyricCacheKey(song)}.$ext").writeText(text, Charsets.UTF_8)
        }
    }

    fun lyricCacheInfo(): Pair<Int, Long> {
        val files = lyricCacheDir()?.listFiles {
            f -> f.isFile && (f.extension == "krc" || f.extension == "yrc" || f.extension == "lrc")
        } ?: return 0 to 0L
        return files.size to files.sumOf { it.length() }
    }

    fun clearLyricCache() {
        lyricCacheDir()?.listFiles()?.forEach { runCatching { it.delete() } }
    }

    private fun decodeKrc(base64: String): String {
        val bytes = Base64.getMimeDecoder().decode(base64)
        if (bytes.size <= 4) return ""
        val key = byteArrayOf(64, 71, 97, 119, 94, 50, 116, 71, 81, 54, 49, 45, 206.toByte(), 210.toByte(), 110, 105)
        val data = ByteArray(bytes.size - 4)
        for (i in data.indices) {
            data[i] = (bytes[i + 4].toInt() xor key[i % key.size].toInt()).toByte()
        }
        return try {
            val inflater = Inflater()
            inflater.setInput(data)
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count == 0 && inflater.needsInput()) break
                out.write(buffer, 0, count)
            }
            inflater.end()
            out.toString("UTF-8")
        } catch (e: Exception) {
            MvLog.w(TAG, "krc decode failed: ${e.message}")
            ""
        }
    }

    private fun collectSongs(node: Any?, out: MutableList<Song>) {
        when (node) {
            is JSONObject -> {
                if (looksLikeSong(node)) {
                    parseSong(node)?.let { song ->
                        if (out.none { it.id == song.id && it.hash == song.hash }) out.add(song)
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = node.opt(key)
                    if (value is JSONObject || value is JSONArray) {
                        collectSongs(value, out)
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectSongs(node.opt(i), out)
                }
            }
        }
    }

    private fun collectPlaylists(node: Any?, out: MutableMap<String, Playlist>) {
        when (node) {
            is JSONObject -> {
                if (looksLikePlaylist(node)) {
                    parsePlaylist(node)?.let { playlist ->
                        val key = playlist.globalCollectionId.ifBlank { playlist.listId.ifBlank { playlist.id } }
                        if (key.isNotBlank()) out.putIfAbsent(key, playlist)
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val value = node.opt(keys.next())
                    if (value is JSONObject || value is JSONArray) {
                        collectPlaylists(value, out)
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectPlaylists(node.opt(i), out)
                }
            }
        }
    }

    private fun looksLikeSong(obj: JSONObject): Boolean {
        val hasName = firstString(obj, "SongName", "songname", "song_name", "filename", "FileName", "name").isNotBlank()
        val hasHash = firstString(obj, "FileHash", "filehash", "hash", "HQFileHash", "SQFileHash").isNotBlank()
        return hasName && hasHash
    }

    private fun looksLikePlaylist(obj: JSONObject): Boolean {
        val hasName = firstString(obj, "listname", "list_name", "specialname", "name", "title").isNotBlank()
        val hasId = firstString(obj, "global_collection_id", "listid", "list_id", "id", "specialid").isNotBlank()
        return hasName && hasId && (obj.has("songcount") || obj.has("listid") || obj.has("global_collection_id") || obj.has("pic") || obj.has("listname"))
    }

    private fun parsePlaylist(obj: JSONObject): Playlist? {
        val name = firstString(obj, "listname", "list_name", "specialname", "name", "title")
        if (name.isBlank()) return null
        val listId = firstString(obj, "listid", "list_id", "specialid", "id")
        val globalId = firstString(obj, "global_collection_id", "global_collection_id_str")
        val cover = normalizeCover(firstString(obj, "pic", "img", "cover", "picurl", "cover_url"))
        val count = firstInt(obj, "songcount", "song_count", "count", "total")
        val userId = firstString(obj, "list_create_userid", "userid", "create_userid", "uid")
        return Playlist(
            id = globalId.ifBlank { listId }.ifBlank { name },
            name = name,
            coverUrl = cover,
            songCount = count,
            listId = listId,
            globalCollectionId = globalId.ifBlank { if (listId.startsWith("collection_") || listId.contains("_")) listId else "" },
            userId = userId,
            special = obj.optInt("list_type", 0) == 2 || name.contains("喜欢"),
        )
    }

    private fun parseSong(obj: JSONObject?): Song? {
        if (obj == null) return null
        var name = firstString(obj, "SongName", "songname", "song_name", "filename", "FileName", "name")
        if (name.isBlank()) return null
        val fileHash = firstString(obj, "FileHash", "filehash", "hash", "Hash")
        val sqHash = firstString(obj, "SQFileHash", "sqhash", "SQHash", "sq_hash").ifBlank { null }
        val hqHash = firstString(obj, "HQFileHash", "hqhash", "HQHash", "hq_hash").ifBlank { null }
        if (fileHash.isBlank() && sqHash == null && hqHash == null) return null
        var artist = firstString(obj, "SingerName", "singername", "singer_name", "author", "singername_list", "singer")
        if (artist.isBlank()) {
            val separator = name.indexOf(" - ")
            if (separator > 0) {
                artist = name.substring(0, separator).trim()
                name = name.substring(separator + 3).trim()
            }
        }
        if (artist.isBlank()) artist = "未知歌手"
        val album = firstString(obj, "AlbumName", "albumname", "album_name", "album").ifBlank { "未知专辑" }
        // MixSongID 是版本条目 ID；Audioid / album_audio_id 才是专辑音频 ID（两者不同，混传会导致 /v5/url 错配）。
        // 所有 ID 字段必须跳过 "0"/"-1"：否则多个条目共享 id="0" 会导致缓存键互相覆盖（串歌）与列表去重丢歌。
        val id = firstValidIdString(obj, "MixSongID", "mixsongid", "ID", "id", "songid").ifBlank { fileHash.ifBlank { "${name}_$artist" } }
        val fileId = firstValidIdString(obj, "fileid", "file_id", "FileID", "Fileid").ifBlank { null }
        val albumId = firstValidIdString(obj, "AlbumID", "album_id", "albumid").ifBlank { "0" }
        val albumAudioId = firstValidIdString(obj, "album_audio_id", "albumAudioId", "Audioid").ifBlank { "0" }
        val durationSec = firstLong(obj, "Duration", "duration", "timelength")
        val timelenMs = obj.optLong("timelen", 0L)
        val durationMs = when {
            timelenMs > 0L -> timelenMs
            durationSec > 10000 -> durationSec
            else -> durationSec * 1000
        }
        val coverRaw = firstString(obj, "Image", "AlbumImage", "img", "pic", "cover", "cover_url")
            .ifBlank {
                obj.optJSONObject("trans_param")?.optString("union_cover").orEmpty()
            }
        return Song(
            id = id,
            name = name,
            artist = artist,
            album = album,
            hash = fileHash.ifBlank { sqHash ?: hqHash ?: "" },
            hqHash = hqHash,
            sqHash = sqHash,
            albumId = albumId,
            albumAudioId = albumAudioId,
            durationMs = durationMs,
            coverUrl = normalizeCover(coverRaw),
            fileId = fileId,
        )
    }

    private fun normalizeCover(raw: String): String? {
        if (raw.isBlank()) return null
        return raw.replace("{size}", "480").replace("http://", "https://")
    }

    private fun firstValidIdString(obj: JSONObject, vararg keys: String): String {
        for (key in keys) {
            if (!obj.has(key) || obj.isNull(key)) continue
            val value = obj.opt(key)
            val s = when (value) {
                is String -> value.trim()
                is Number -> value.toString()
                else -> continue
            }
            if (s.isNotBlank() && s != "0" && s != "-1") return s
        }
        return ""
    }

    private fun firstString(obj: JSONObject, vararg keys: String): String {
        for (key in keys) {
            if (!obj.has(key) || obj.isNull(key)) continue
            val value = obj.opt(key)
            if (value is String && value.isNotBlank()) return value
            if (value is Number) return value.toString()
        }
        return ""
    }

    private fun firstInt(obj: JSONObject, vararg keys: String): Int {
        for (key in keys) {
            if (!obj.has(key) || obj.isNull(key)) continue
            val value = obj.opt(key)
            if (value is Number) return value.toInt()
            if (value is String) value.toIntOrNull()?.let { return it }
        }
        return 0
    }

    private fun firstLong(obj: JSONObject, vararg keys: String): Long {
        for (key in keys) {
            if (!obj.has(key) || obj.isNull(key)) continue
            val value = obj.opt(key)
            if (value is Number) return value.toLong()
            if (value is String) value.toLongOrNull()?.let { return it }
        }
        return 0L
    }

    private companion object {
        val SESSION_ERROR_CODES = setOf(20017, 20018)
        const val TAG = "KugouRepository"
        const val USER_AGENT = "Android15-1070-11083-46-0-DiscoveryDRADProtocol-wifi"
    }
}
