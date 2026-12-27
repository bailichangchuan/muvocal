package com.muvocal.desktop.data

import com.muvocal.desktop.TestAudioFactory
import com.muvocal.desktop.playback.PlaybackCoordinator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DesktopDataTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun jsonKeyValueStoreRoundTripAndPersist() {
        val file = File(temp.root, "settings.json")
        val store = JsonKeyValueStore(file)
        store.putString("name", "MuVocal")
        store.putInt("count", 3)
        store.putLong("big", 1_700_000_000_000L)
        store.putFloat("speed", 1.25f)
        store.putBoolean("flag", true)

        val reloaded = JsonKeyValueStore(file)
        assertEquals("MuVocal", reloaded.getString("name"))
        assertEquals(3, reloaded.getInt("count"))
        assertEquals(1_700_000_000_000L, reloaded.getLong("big"))
        assertEquals(1.25f, reloaded.getFloat("speed"), 0.0001f)
        assertTrue(reloaded.getBoolean("flag"))
        assertEquals("fallback", reloaded.getString("missing", "fallback"))

        reloaded.putString("name", null)
        assertEquals("", JsonKeyValueStore(file).getString("name", ""))
    }

    @Test
    fun dpapiTokenCipherEncryptsAndDecrypts() {
        val cipher = DpapiTokenCipher()
        val plain = "token-1234567890-abcdef"
        val encrypted = cipher.encrypt(plain)
        assertNotNull("Windows DPAPI 应可用", encrypted)
        assertNotEquals(plain, encrypted)
        assertEquals(plain, cipher.decrypt(encrypted!!))
        // 密文被篡改时不能还原出原文
        val tampered = encrypted.dropLast(4) + "AAAA"
        assertNotEquals(plain, cipher.decrypt(tampered))
    }

    @Test
    fun audioFileProbeReadsWavDuration() {
        val file = File(temp.root, "probe.wav")
        TestAudioFactory.writeWav(file, durationMs = 1200)
        val info = AudioFileProbe.probe(file)
        assertEquals(1200L, info.durationMs)
        // 非法文件不应崩溃
        val bad = File(temp.root, "bad.wav")
        bad.writeText("not audio")
        assertEquals(0L, AudioFileProbe.probe(bad).durationMs)
    }

    @Test
    fun localScannerFindsSongsAndSidecarLyric() {
        val dir = temp.newFolder("music")
        TestAudioFactory.writeWav(File(dir, "Hello World.wav"), durationMs = 2000)
        File(dir, "Hello World.lrc").writeText("[00:00.00]第一行歌词\n[00:01.50]Second line\n")
        File(dir, "readme.txt").writeText("ignored")

        val scanner = DesktopLocalMusicScanner { listOf(dir) }
        val songs = scanner.scan()
        assertEquals(1, songs.size)
        val song = songs.first()
        assertEquals("Hello World", song.name)
        assertEquals(2000L, song.durationMs)
        assertTrue(song.isLocal)
        assertEquals(File(dir, "Hello World.wav").absolutePath, song.localPath)

        val lyric = scanner.loadSidecarLyric(song)
        assertNotNull(lyric)
        assertEquals(2, lyric!!.lines.size)
        assertEquals("第一行歌词", lyric.lines.first().text)
    }

    @Test
    fun recentSongsPersistThroughCoordinatorStore() {
        val store = JsonKeyValueStore(File(temp.root, "recent.json"))
        val settings = com.muvocal.app.data.AppSettings(JsonKeyValueStore(File(temp.root, "settings.json")))
        // 使用无副作用的后端验证最近播放读写逻辑
        val backend = object : com.muvocal.desktop.playback.DesktopPlaybackBackend {
            override fun onPlay() = Unit
            override fun onSyncQueue() = Unit
            override fun onToggle() = Unit
            override fun onNext() = Unit
            override fun onPrevious() = Unit
            override fun onSeek(positionMs: Long) = Unit
            override fun onStop() = Unit
            override fun onRefreshMetadata() = Unit
            override fun onApplyPlaybackOptions() = Unit
        }
        PlaybackCoordinator.init(settings, backend, store)
        PlaybackCoordinator.play(
            listOf(
                com.muvocal.app.data.Song(id = "s1", name = "Song One", artist = "Artist", album = "Album", hash = "h1"),
            ),
            0,
        )
        val recent = PlaybackCoordinator.recentSongs()
        assertEquals(1, recent.size)
        assertEquals("Song One", recent.first().name)
        PlaybackCoordinator.stop()
    }
}
