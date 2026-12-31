package com.muvocal.app

import android.content.Context
import com.muvocal.app.data.AudioCacheManager
import com.muvocal.app.data.KugouRepository
import com.muvocal.app.data.KugouSession
import com.muvocal.app.data.ListeningHistoryStore
import com.muvocal.app.data.LocalMusicScanner
import com.muvocal.app.data.SharedPreferencesKeyValueStore
import com.muvocal.app.playback.PlaybackCoordinator

object AppContainer {
    lateinit var session: KugouSession
        private set
    lateinit var repository: KugouRepository
        private set
    lateinit var cacheManager: AudioCacheManager
        private set
    lateinit var localScanner: LocalMusicScanner
        private set
    lateinit var listeningHistory: ListeningHistoryStore
        private set

    fun init(context: Context) {
        if (::session.isInitialized) return
        val appContext = context.applicationContext
        session = KugouSession(appContext)
        repository = KugouRepository(session, appContext.filesDir)
        cacheManager = AudioCacheManager(appContext)
        localScanner = LocalMusicScanner(appContext)
        listeningHistory = ListeningHistoryStore(
            SharedPreferencesKeyValueStore(
                appContext.getSharedPreferences("muvocal_listening_history", Context.MODE_PRIVATE),
            ),
        )
        PlaybackCoordinator.init(appContext)
    }
}
