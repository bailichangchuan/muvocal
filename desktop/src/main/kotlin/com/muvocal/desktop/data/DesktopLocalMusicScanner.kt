package com.muvocal.desktop.data

import com.muvocal.app.data.Song
import com.muvocal.app.data.parseSidecarLyricText
import com.muvocal.app.lyrics.LyricDoc
import java.io.File

/**
 * Windows 本地音乐扫描：递归遍历用户配置的音乐文件夹，解析标签/时长并读取同目录同名歌词文件。
 */
class DesktopLocalMusicScanner(
    private val foldersProvider: () -> List<File>,
) {
    fun scan(): List<Song> {
        val songs = ArrayList<Song>()
        val seen = HashSet<String>()
        for (folder in foldersProvider()) {
            if (!folder.isDirectory) continue
            folder.walkTopDown()
                .maxDepth(12)
                .onEnter { dir -> !dir.name.startsWith(".") && dir.name !in IGNORED_DIRS }
                .forEach { file ->
                    if (!file.isFile || file.extension.lowercase() !in SUPPORTED_EXTENSIONS) return@forEach
                    val path = file.absolutePath
                    if (!seen.add(path)) return@forEach
                    val info = AudioFileProbe.probe(file)
                    val fallbackName = file.nameWithoutExtension.ifBlank { "未知歌曲" }
                    songs.add(
                        Song(
                            id = "local:$path",
                            name = info.title?.takeIf { it.isNotBlank() } ?: fallbackName,
                            artist = info.artist?.takeIf { it.isNotBlank() } ?: "未知歌手",
                            album = info.album?.takeIf { it.isNotBlank() } ?: "未知专辑",
                            hash = "",
                            durationMs = info.durationMs,
                            localUri = file.toURI().toString(),
                            localPath = path,
                            localFileName = file.name,
                        ),
                    )
                }
        }
        return songs.sortedWith(
            compareBy<Song, String>(String.CASE_INSENSITIVE_ORDER) { it.artist }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
        )
    }

    fun loadSidecarLyric(song: Song): LyricDoc? {
        val path = song.localPath?.takeIf { it.isNotBlank() } ?: return null
        val dot = path.lastIndexOf('.')
        val slash = maxOf(path.lastIndexOf('/'), path.lastIndexOf('\\'))
        val stem = if (dot > slash + 1) path.substring(0, dot) else path
        for (suffix in SIDECAR_SUFFIXES) {
            val file = File(stem + suffix)
            if (!file.isFile || file.length() > MAX_LYRIC_BYTES) continue
            val doc = runCatching {
                parseSidecarLyricText(suffix.substring(1).lowercase(), file.readText(Charsets.UTF_8))
            }.getOrNull()
            if (doc != null && doc.lines.isNotEmpty()) return doc
        }
        return null
    }

    companion object {
        private const val MAX_LYRIC_BYTES = 2L * 1024 * 1024
        private val SUPPORTED_EXTENSIONS = setOf("mp3", "flac", "wav", "aiff", "aif")
        private val IGNORED_DIRS = setOf("node_modules", "__MACOSX", "\$RECYCLE.BIN", "System Volume Information")
        private val SIDECAR_SUFFIXES = listOf(
            ".lrc", ".LRC", ".yrc", ".YRC", ".ttml", ".TTML", ".srt", ".SRT", ".ass", ".ASS",
        )
    }
}
