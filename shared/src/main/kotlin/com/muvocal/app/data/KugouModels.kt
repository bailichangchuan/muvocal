package com.muvocal.app.data

data class Song(
    val id: String,
    val name: String,
    val artist: String,
    val album: String,
    val hash: String,
    val hqHash: String? = null,
    val sqHash: String? = null,
    val albumId: String = "0",
    val albumAudioId: String = "0",
    val durationMs: Long = 0L,
    val coverUrl: String? = null,
    val localUri: String? = null,
    val localPath: String? = null,
    val localFileName: String? = null,
    val fileId: String? = null,
) {
    val isLocal: Boolean get() = !localUri.isNullOrBlank()

    val displayName: String
        get() = if (artist.isBlank()) name else "$artist - $name"

    val hasLossless: Boolean
        get() = !sqHash.isNullOrBlank()
}

data class Playlist(
    val id: String,
    val name: String,
    val coverUrl: String? = null,
    val songCount: Int = 0,
    val listId: String = "",
    val globalCollectionId: String = "",
    val userId: String = "",
    val special: Boolean = false,
)

data class QrLoginInfo(
    val key: String,
    val imageDataUrl: String,
)

enum class QrStatus {
    EXPIRED,
    WAITING,
    SCANNED,
    CONFIRMED,
    UNKNOWN,
}

data class QrCheckResult(
    val status: QrStatus,
    val token: String? = null,
    val userId: String? = null,
    val rawStatus: Int = -1,
)

data class ResolvedAudio(
    val url: String,
    val quality: String,
)

class KugouException(message: String, val code: Int? = null) : Exception(message)

class SessionExpiredException(message: String, val errorCode: Int = 20018) : Exception(message)
