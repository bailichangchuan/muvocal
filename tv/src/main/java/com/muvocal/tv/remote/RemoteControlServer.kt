package com.muvocal.tv.remote

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

data class RemoteServerState(
    val running: Boolean = false,
    val port: Int = 0,
    val lanUrl: String = "",
)

/**
 * 局域网手机遥控服务：参考 douyin-tv 的 ShareHub 思路，在电视端内置一个轻量 HTTP 服务，
 * 自动尝试 8899–8909 端口，手机浏览器访问首页即可获得遥控器界面，无需安装额外 App。
 */
object RemoteControlServer {
    private const val PORT_START = 8899
    private const val PORT_END = 8909
    private const val MAX_HEADER_BYTES = 16 * 1024
    private const val MAX_BODY_BYTES = 32 * 1024

    @Volatile
    var bridge: RemoteControlBridge? = null

    @Volatile
    var port: Int = 0
        private set

    @Volatile
    var isRunning: Boolean = false
        private set

    private val executor = Executors.newFixedThreadPool(4)

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var remoteHtml: String? = null

    private val _state = MutableStateFlow(RemoteServerState())
    val state: StateFlow<RemoteServerState> = _state.asStateFlow()

    fun attachBridge(bridge: RemoteControlBridge?) {
        this.bridge = bridge
    }

    @Synchronized
    fun start(context: Context) {
        appContext = context.applicationContext
        if (isRunning) {
            updateState()
            return
        }
        val thread = Thread({
            for (candidate in PORT_START..PORT_END) {
                try {
                    val socket = ServerSocket()
                    socket.reuseAddress = true
                    socket.bind(InetSocketAddress(candidate))
                    serverSocket = socket
                    port = candidate
                    isRunning = true
                    updateState()
                    acceptLoop(socket)
                    return@Thread
                } catch (_: Exception) {
                    runCatching { serverSocket?.close() }
                    serverSocket = null
                }
            }
            port = 0
            isRunning = false
            updateState()
        }, "muvocal-tv-remote")
        thread.isDaemon = true
        thread.start()
    }

    @Synchronized
    fun stop() {
        isRunning = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        port = 0
        bridge = null
        updateState()
    }

    private fun updateState() {
        _state.value = RemoteServerState(
            running = isRunning,
            port = port,
            lanUrl = lanUrl(),
        )
    }

    fun lanUrl(): String =
        if (isRunning && port > 0) "http://${lanIp()}:$port/" else ""

    fun lanIp(): String = runCatching {
        val candidates = ArrayList<Pair<Int, String>>()
        for (ni in Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!ni.isUp || ni.isLoopback) continue
            val name = ni.name.orEmpty().lowercase(Locale.ROOT)
            val score = when {
                name.startsWith("wlan") || name.contains("wifi") -> 0
                name.startsWith("eth") -> 1
                name.startsWith("ap") || name.contains("softap") -> 2
                name.startsWith("rmnet") || name.contains("cellular") -> 9
                else -> 5
            }
            for (address in Collections.list(ni.inetAddresses)) {
                if (address is Inet4Address && !address.isLoopbackAddress && address.isSiteLocalAddress) {
                    address.hostAddress?.let { candidates.add(score to it) }
                }
            }
        }
        candidates.sortedBy { it.first }.firstOrNull()?.second ?: "127.0.0.1"
    }.getOrDefault("127.0.0.1")

    private fun acceptLoop(socket: ServerSocket) {
        while (isRunning) {
            try {
                val client = socket.accept()
                try {
                    executor.execute { handleClient(client) }
                } catch (_: RejectedExecutionException) {
                    runCatching { client.close() }
                }
            } catch (_: Exception) {
                if (!isRunning) break
            }
        }
    }

    private fun handleClient(client: Socket) {
        try {
            client.soTimeout = 5000
            val input = client.getInputStream()
            val header = readHeader(input) ?: return
            val lines = header.split("\r\n")
            val requestParts = lines.firstOrNull().orEmpty().split(" ")
            if (requestParts.size < 2) return
            val method = requestParts[0].uppercase(Locale.ROOT)
            val target = requestParts[1]
            var contentLength = 0
            for (index in 1 until lines.size) {
                val line = lines[index]
                val colon = line.indexOf(':')
                if (colon <= 0) continue
                val name = line.substring(0, colon).trim().lowercase(Locale.ROOT)
                val value = line.substring(colon + 1).trim()
                if (name == "content-length") {
                    contentLength = value.toIntOrNull()?.coerceIn(0, MAX_BODY_BYTES) ?: 0
                }
            }
            val body = if (contentLength > 0) {
                String(readFully(input, contentLength), StandardCharsets.UTF_8)
            } else {
                ""
            }
            val queryIndex = target.indexOf('?')
            val path = if (queryIndex >= 0) target.substring(0, queryIndex) else target
            val query = if (queryIndex >= 0) target.substring(queryIndex + 1) else ""

            if (method == "OPTIONS") {
                respond(client, 204, "text/plain; charset=utf-8", "")
                return
            }

            when (path) {
                "/", "/index.html" -> {
                    respond(client, 200, "text/html; charset=utf-8", loadRemoteHtml())
                }
                "/favicon.ico" -> {
                    respond(client, 204, "text/plain; charset=utf-8", "")
                }
                "/api/state", "/api/status" -> {
                    val json = bridge?.stateJson() ?: fallbackStateJson()
                    respond(client, 200, "application/json; charset=utf-8", json)
                }
                "/api/command", "/api/remote" -> {
                    val params = parseParams(query, body)
                    val action = params["action"] ?: params["key"] ?: params["cmd"] ?: ""
                    val result = executeAction(action, params)
                    respond(client, 200, "application/json; charset=utf-8", result)
                }
                "/api/search" -> {
                    val params = parseParams(query, body)
                    val keyword = (params["q"] ?: params["query"] ?: params["keyword"] ?: "").trim()
                    val result = if (keyword.isEmpty()) {
                        JSONObject().put("ok", false).put("error", "请输入搜索关键词")
                    } else {
                        executeAction("search", mapOf("q" to keyword))
                    }
                    respond(client, 200, "application/json; charset=utf-8", result.toString())
                }
                else -> {
                    respond(
                        client,
                        404,
                        "application/json; charset=utf-8",
                        JSONObject().put("ok", false).put("error", "not found").toString(),
                    )
                }
            }
        } catch (_: Exception) {
            // 忽略单次请求异常，保持服务常驻
        } finally {
            runCatching { client.close() }
        }
    }

    private fun executeAction(action: String, params: Map<String, String>): String {
        val bridge = bridge
        if (bridge == null) {
            return JSONObject().put("ok", false).put("error", "电视端尚未就绪").toString()
        }
        return runCatching { bridge.execute(action, params).toString() }
            .getOrElse { JSONObject().put("ok", false).put("error", it.message ?: "执行失败").toString() }
    }

    private fun fallbackStateJson(): String = JSONObject()
        .put("app", "MuVocal TV")
        .put("serverRunning", isRunning)
        .put("port", port)
        .put("lanUrl", lanUrl())
        .put("playing", false)
        .toString()

    private fun readHeader(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        var trail = 0
        var count = 0
        while (count < MAX_HEADER_BYTES) {
            val c = input.read()
            if (c < 0) break
            out.write(c)
            count++
            trail = (trail shl 8) or (c and 0xff)
            if (trail == 0x0D0A0D0A || (trail and 0xFFFF) == 0x0A0A) break
        }
        if (out.size() == 0) return null
        return String(out.toByteArray(), StandardCharsets.ISO_8859_1)
    }

    private fun readFully(input: InputStream, length: Int): ByteArray {
        val buffer = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(buffer, read, length - read)
            if (n < 0) break
            read += n
        }
        return if (read == length) buffer else buffer.copyOf(read)
    }

    private fun parseParams(query: String, body: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        parseQueryInto(query, result)
        val trimmed = body.trim()
        if (trimmed.isNotEmpty()) {
            if (trimmed.startsWith("{")) {
                runCatching {
                    val obj = JSONObject(trimmed)
                    obj.keys().forEach { key ->
                        val value = obj.opt(key)
                        if (value != null && value != JSONObject.NULL) result[key] = value.toString()
                    }
                }
            } else {
                parseQueryInto(trimmed, result)
            }
        }
        return result
    }

    private fun parseQueryInto(query: String, out: MutableMap<String, String>) {
        if (query.isBlank()) return
        for (pair in query.split("&")) {
            if (pair.isEmpty()) continue
            val index = pair.indexOf('=')
            val key = urlDecode(if (index >= 0) pair.substring(0, index) else pair)
            val value = if (index >= 0) urlDecode(pair.substring(index + 1)) else ""
            if (key.isNotEmpty()) out[key] = value
        }
    }

    private fun urlDecode(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

    private fun respond(client: Socket, code: Int, contentType: String, body: String) {
        val data = body.toByteArray(StandardCharsets.UTF_8)
        val status = when (code) {
            200 -> "200 OK"
            204 -> "204 No Content"
            400 -> "400 Bad Request"
            404 -> "404 Not Found"
            405 -> "405 Method Not Allowed"
            else -> "$code OK"
        }
        val headers = buildString {
            append("HTTP/1.1 $status\r\n")
            if (code != 204) {
                append("Content-Type: $contentType\r\n")
                append("Content-Length: ${data.size}\r\n")
            }
            append("Connection: close\r\n")
            append("Cache-Control: no-store\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Content-Type\r\n")
            append("\r\n")
        }
        val output = client.getOutputStream()
        output.write(headers.toByteArray(StandardCharsets.ISO_8859_1))
        if (code != 204 && data.isNotEmpty()) output.write(data)
        output.flush()
    }

    private fun loadRemoteHtml(): String {
        remoteHtml?.let { return it }
        val html = runCatching {
            appContext?.assets?.open("remote.html")?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: FALLBACK_HTML
        remoteHtml = html
        return html
    }

    private val FALLBACK_HTML = """
        <!DOCTYPE html>
        <html lang="zh-CN"><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width,initial-scale=1">
        <title>MuVocal TV 遥控器</title></head>
        <body style="background:#0d0f14;color:#f5f6fa;font-family:sans-serif;padding:24px">
        <h2>MuVocal TV 遥控器</h2>
        <p>遥控页面资源加载失败，请重新打开电视端应用。</p>
        </body></html>
    """.trimIndent()
}
