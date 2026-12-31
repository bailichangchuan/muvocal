package com.muvocal.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningHistoryStoreTest {

    private class MemoryStore : KeyValueStore {
        private val map = HashMap<String, Any?>()
        override fun getString(key: String, defaultValue: String?): String? = map[key] as? String ?: defaultValue
        override fun getInt(key: String, defaultValue: Int): Int = map[key] as? Int ?: defaultValue
        override fun getLong(key: String, defaultValue: Long): Long = map[key] as? Long ?: defaultValue
        override fun getFloat(key: String, defaultValue: Float): Float = map[key] as? Float ?: defaultValue
        override fun getBoolean(key: String, defaultValue: Boolean): Boolean = map[key] as? Boolean ?: defaultValue
        override fun putString(key: String, value: String?) { map[key] = value }
        override fun putInt(key: String, value: Int) { map[key] = value }
        override fun putLong(key: String, value: Long) { map[key] = value }
        override fun putFloat(key: String, value: Float) { map[key] = value }
        override fun putBoolean(key: String, value: Boolean) { map[key] = value }
        override fun remove(key: String) { map.remove(key) }
    }

    private fun song(id: String, name: String = "歌曲$id") = Song(
        id = id,
        name = name,
        artist = "歌手$id",
        album = "专辑$id",
        hash = "hash$id",
        durationMs = 200_000L,
        coverUrl = "https://example.com/$id.jpg",
    )

    @Test
    fun record_keepsNewestFirstWithIncreasingSequenceAndTime() {
        val store = ListeningHistoryStore(MemoryStore())
        store.record(song("1"), playedAtMs = 1_000L)
        store.record(song("2"), playedAtMs = 2_000L)
        store.record(song("1"), playedAtMs = 3_000L)

        val records = store.records()
        assertEquals(listOf(3L, 2L, 1L), records.map { it.sequence })
        assertEquals(listOf("1", "2", "1"), records.map { it.song.id })
        assertEquals(listOf(3_000L, 2_000L, 1_000L), records.map { it.playedAtMs })
        assertEquals("歌手2", records[1].song.artist)
        assertEquals(200_000L, records[1].song.durationMs)
        assertEquals("https://example.com/2.jpg", records[1].song.coverUrl)
    }

    @Test
    fun record_dropsOldestBeyondCapacity() {
        val store = ListeningHistoryStore(MemoryStore(), maxRecords = 3)
        (1..5).forEach { store.record(song(it.toString()), playedAtMs = it * 1_000L) }

        val records = store.records()
        assertEquals(3, records.size)
        assertEquals(listOf("5", "4", "3"), records.map { it.song.id })
        assertEquals(listOf(5L, 4L, 3L), records.map { it.sequence })
    }

    @Test
    fun record_ignoresInvalidSongAndClearEmptiesRecords() {
        val store = ListeningHistoryStore(MemoryStore())
        store.record(Song(id = "", name = "无ID", artist = "", album = "", hash = ""))
        store.record(Song(id = "1", name = "", artist = "", album = "", hash = ""))
        assertTrue(store.records().isEmpty())

        store.record(song("1"), playedAtMs = 1_000L)
        assertEquals(1, store.records().size)
        store.clear()
        assertTrue(store.records().isEmpty())
    }
}
