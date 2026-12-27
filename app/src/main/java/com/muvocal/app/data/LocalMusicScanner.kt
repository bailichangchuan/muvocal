package com.muvocal.app.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import com.muvocal.app.lyrics.LyricDoc
import java.io.ByteArrayOutputStream
import java.io.File

class LocalMusicScanner(private val context: Context) {

    fun scan(): List<Song> {
        val songs = ArrayList<Song>()
        return try {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                PROJECTION,
                SELECTION,
                null,
                "${MediaStore.Audio.Media.ARTIST} ASC, ${MediaStore.Audio.Media.TITLE} ASC",
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durationIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val displayIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idIdx)
                    val displayName = cursor.getString(displayIdx)?.trim().orEmpty()
                    val mimeType = cursor.getString(mimeIdx)
                    if (!isSupportedAudio(displayName, mimeType)) continue

                    val title = cursor.getString(titleIdx)?.trim().orEmpty()
                    val fallbackName = stripExtension(displayName)
                    val name = when {
                        title.isNotEmpty() -> title
                        fallbackName.isNotBlank() -> fallbackName
                        else -> "未知歌曲"
                    }

                    val rawArtist = cursor.getString(artistIdx)?.trim().orEmpty()
                    val artist = if (rawArtist.isEmpty() || rawArtist.equals("<unknown>", ignoreCase = true)) {
                        "未知歌手"
                    } else {
                        rawArtist
                    }
                    val album = cursor.getString(albumIdx)?.trim().orEmpty().ifEmpty { "未知专辑" }
                    val localUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        mediaId,
                    ).toString()

                    songs.add(
                        Song(
                            id = "local_$mediaId",
                            name = name,
                            artist = artist,
                            album = album,
                            hash = "",
                            durationMs = cursor.getLong(durationIdx),
                            localUri = localUri,
                            localFileName = displayName.ifBlank { null },
                        ),
                    )
                }
            }
            songs.distinctBy { it.localUri }.sortedWith(
                compareBy<Song, String>(String.CASE_INSENSITIVE_ORDER) { it.artist }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
            )
        } catch (e: Exception) {
            Log.e(TAG, "scan failed: ${e.javaClass.simpleName} ${e.message}", e)
            emptyList()
        }
    }

    fun saveLyricTree(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_TREE_URI, uri.toString()).apply()
    }

    fun clearLyricTree() {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().remove(KEY_TREE_URI).apply()
    }

    fun hasLyricTree(): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_TREE_URI, null) != null

    fun loadSidecarLyric(song: Song): LyricDoc? {
        // 兼容可直接读取绝对路径的旧设备/环境。
        song.localPath?.takeIf { it.isNotBlank() }?.let { path ->
            val stem = stripPathExtension(path)
            for (suffix in SIDECAR_SUFFIXES) {
                parseLyricFile(File(stem + suffix), suffix.substring(1).lowercase())?.let { return it }
            }
        }
        return loadTreeLyric(song)
    }

    private fun loadTreeLyric(song: Song): LyricDoc? = runCatching {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_TREE_URI, null) ?: return null
        val treeUri = Uri.parse(raw)
        val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val targetStems = listOfNotNull(
            song.localFileName?.let { stripExtension(it).lowercase() }?.takeIf { it.isNotEmpty() },
            song.name.lowercase().takeIf { it.isNotEmpty() },
        )
        if (targetStems.isEmpty()) return null

        val candidates = ArrayList<Triple<String, Int, Uri>>()
        context.contentResolver.query(
            childrenUri,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val docId = cursor.getString(0) ?: continue
                val fileName = cursor.getString(1) ?: continue
                val dot = fileName.lastIndexOf('.')
                if (dot <= 0) continue
                val ext = fileName.substring(dot + 1).lowercase()
                val extOrder = when (ext) {
                    "lrc" -> 0
                    "yrc" -> 1
                    "ttml" -> 2
                    "srt" -> 3
                    "ass" -> 4
                    else -> continue
                }
                val stem = fileName.substring(0, dot).lowercase()
                if (stem in targetStems) {
                    val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    candidates.add(Triple(stem, extOrder, uri))
                }
            }
        }
        val ordered = candidates.sortedWith(compareBy<Triple<String, Int, Uri>> { targetStems.indexOf(it.first) }.thenBy { it.second })
        val extNames = listOf("lrc", "yrc", "ttml", "srt", "ass")
        for (candidate in ordered) {
            val resolvedExt = extNames.getOrElse(candidate.second) { "lrc" }
            context.contentResolver.openInputStream(candidate.third)?.use { input ->
                val bytes = readStreamLimited(input) ?: return@use
                parseLyricText(resolvedExt, String(bytes, Charsets.UTF_8))?.let { return it }
            }
        }
        null
    }.onFailure { Log.w(TAG, "tree lyric failed: ${it.message}") }.getOrNull()

    fun parseLyricText(ext: String, text: String): LyricDoc? = parseSidecarLyricText(ext, text)

    private fun parseLyricFile(file: File, ext: String): LyricDoc? = runCatching {
        if (!file.isFile || !file.canRead() || file.length() > MAX_LRC_BYTES) return null
        val text = file.readText(Charsets.UTF_8)
        parseLyricText(ext, text)
    }.getOrNull()

    private fun readStreamLimited(input: java.io.InputStream): ByteArray? {
        input.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                total += count
                if (total > MAX_LRC_BYTES) return null
                output.write(buffer, 0, count)
            }
            return output.toByteArray()
        }
    }

    private fun isSupportedAudio(fileName: String?, mimeType: String?): Boolean {
        val name = fileName?.trim().orEmpty()
        if (name.isNotBlank()) {
            val lower = name.lowercase()
            if (ENCRYPTED_MARKERS.any { lower.endsWith(it) || lower.contains("$it.") }) return false
            val extension = lower.substringAfterLast('.', "")
            if (extension in SUPPORTED_EXTENSIONS) return true
            return extension.isBlank() && mimeType?.startsWith("audio/", ignoreCase = true) == true
        }
        return mimeType?.startsWith("audio/", ignoreCase = true) == true
    }

    private fun stripExtension(name: String): String {
        val dotIndex = name.lastIndexOf('.')
        return if (dotIndex > 0) name.substring(0, dotIndex) else name
    }

    private fun stripPathExtension(path: String): String {
        val slashIndex = maxOf(path.lastIndexOf('/'), path.lastIndexOf('\\'))
        val dotIndex = path.lastIndexOf('.')
        return if (dotIndex > slashIndex + 1) path.substring(0, dotIndex) else path
    }

    companion object {
        private const val TAG = "LocalMusicScanner"
        private const val PREFS_NAME = "muvocal_local_lyric_tree"
        private const val KEY_TREE_URI = "tree_uri"
        private const val MAX_LRC_BYTES = 2 * 1024 * 1024
        private val SIDECAR_SUFFIXES = listOf(
            ".lrc", ".LRC", ".yrc", ".YRC", ".ttml", ".TTML", ".srt", ".SRT", ".ass", ".ASS",
        )
        private val SUPPORTED_EXTENSIONS = setOf(
            "mp3", "flac", "m4a", "ogg", "opus", "wav", "aac", "wma", "mp4",
        )
        private val ENCRYPTED_MARKERS = setOf(".mgg", ".mgg0", ".mgg1", ".mgg2", ".mflac", ".kwm", ".ncm", ".kgm", ".kgma", ".qmc")
        private val PROJECTION = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
        )
        private val SELECTION =
            "(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} > 10000)"
    }
}

