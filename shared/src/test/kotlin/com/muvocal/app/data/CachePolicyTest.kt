package com.muvocal.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CachePolicyTest {
    @Test
    fun flacAlwaysUsesFlacSuffix() {
        assertEquals("flac", CachePolicy.extensionFor("http://cdn.example/file.mflac?token=1", "flac"))
        assertEquals("mp3", CachePolicy.extensionFor("http://cdn.example/path?id=7", "320"))
        assertEquals("mp3", CachePolicy.extensionFor("http://cdn.example/a.verylongext", "128"))
    }

    @Test
    fun lruEvictsOldestButKeepsProtected() {
        val items = listOf(
            CachePolicy.Candidate("old", lastUsedAtMs = 1L, sizeBytes = 300L),
            CachePolicy.Candidate("protected", lastUsedAtMs = 2L, sizeBytes = 300L, protected = true),
            CachePolicy.Candidate("mid", lastUsedAtMs = 3L, sizeBytes = 300L),
            CachePolicy.Candidate("new", lastUsedAtMs = 4L, sizeBytes = 200L),
        )
        val removed = CachePolicy.selectLruEvictions(items, maxBytes = 600L)
        assertEquals(listOf("old", "mid"), removed)
    }

    @Test
    fun noEvictionWhenWithinLimit() {
        val items = listOf(CachePolicy.Candidate("a", 1L, 100L))
        assertEquals(emptyList<String>(), CachePolicy.selectLruEvictions(items, 500L))
    }
}
