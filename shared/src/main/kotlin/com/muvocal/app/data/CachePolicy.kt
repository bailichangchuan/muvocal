package com.muvocal.app.data

import java.util.Locale

object CachePolicy {
    data class Candidate(
        val key: String,
        val lastUsedAtMs: Long,
        val sizeBytes: Long,
        val protected: Boolean = false,
    )

    fun extensionFor(url: String, quality: String): String {
        if (quality.equals("flac", ignoreCase = true)) return "flac"
        val clean = url.substringBefore('?').substringBefore('#')
        val segment = clean.substringAfterLast('/')
        val ext = segment.substringAfterLast('.', "")
        return if (ext.matches(Regex("[A-Za-z0-9]{2,5}"))) ext.lowercase(Locale.ROOT) else "mp3"
    }

    fun qualityOrder(quality: String): Int = when (quality.lowercase(Locale.ROOT)) {
        "flac" -> 0
        "320" -> 1
        "128" -> 2
        else -> 3
    }

    fun selectLruEvictions(candidates: List<Candidate>, maxBytes: Long): List<String> {
        var total = candidates.sumOf { it.sizeBytes }
        if (total <= maxBytes) return emptyList()
        val removed = ArrayList<String>()
        val ordered = candidates.filterNot { it.protected }.sortedBy { it.lastUsedAtMs }
        for (candidate in ordered) {
            if (total <= maxBytes) break
            removed.add(candidate.key)
            total -= candidate.sizeBytes
        }
        return removed
    }
}
