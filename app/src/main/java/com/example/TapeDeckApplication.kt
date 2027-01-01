package com.example

import android.app.Application
import com.example.data.SettingsRepository
import com.example.data.TapeRepository
import com.example.data.db.TapeDatabase
import com.example.playback.PlaybackController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TapeDeckApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: TapeDatabase by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        TapeDatabase.getInstance(this)
    }

    val repository: TapeRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        TapeRepository(this, database.tapeDao())
    }

    val settingsRepository: SettingsRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        SettingsRepository(this)
    }

    val playbackController: PlaybackController by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        PlaybackController(this, repository)
    }

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            settingsRepository
            repository.ensureSeeded()
        }
    }
}
