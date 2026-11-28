package com.asasereader.mobile

import android.app.Application
import com.asasereader.mobile.data.local.ReadingHistoryStore
import com.asasereader.mobile.data.local.SettingsStore
import com.asasereader.mobile.data.local.ShelfRepository
import com.asasereader.mobile.data.remote.WebDavClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AsaseApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var shelfRepository: ShelfRepository
        private set
    lateinit var historyStore: ReadingHistoryStore
        private set
    lateinit var settingsStore: SettingsStore
        private set
    lateinit var webDavClient: WebDavClient
        private set

    override fun onCreate() {
        super.onCreate()
        shelfRepository = ShelfRepository(filesDir)
        historyStore = ReadingHistoryStore(filesDir)
        settingsStore = SettingsStore(this)
        webDavClient = WebDavClient()

        appScope.launch {
            val initialSettings = settingsStore.settingsFlow.first()
            shelfRepository.setSourceAndReload(
                initialSettings.shelfSource,
                initialSettings.localShelfPath
            )
            historyStore.load()
        }
    }
}
