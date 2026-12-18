package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.data.local.AgentDatabase
import com.example.data.local.SettingsRepository
import com.example.data.remote.GeminiApiClient
import com.example.voice.VoiceController

class AgentApplication : Application() {

    lateinit var database: AgentDatabase
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var geminiApiClient: GeminiApiClient
        private set
    lateinit var voiceController: VoiceController
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannels()
        database = AgentDatabase.getInstance(this)
        settingsRepository = SettingsRepository(this)
        geminiApiClient = GeminiApiClient()
        voiceController = VoiceController(this)
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val channels = listOf(
                NotificationChannel(
                    CHANNEL_WAKE_WORD,
                    getString(R.string.channel_wake_word),
                    NotificationManager.IMPORTANCE_LOW
                ).apply { setShowBadge(false) },
                NotificationChannel(
                    CHANNEL_OVERLAY,
                    getString(R.string.channel_overlay),
                    NotificationManager.IMPORTANCE_LOW
                ).apply { setShowBadge(false) },
                NotificationChannel(
                    CHANNEL_SCREEN_SHARE,
                    getString(R.string.channel_screen_share),
                    NotificationManager.IMPORTANCE_LOW
                ).apply { setShowBadge(false) }
            )
            channels.forEach { nm.createNotificationChannel(it) }
        }
    }

    companion object {
        const val CHANNEL_WAKE_WORD = "agent_wake_word"
        const val CHANNEL_OVERLAY = "agent_overlay"
        const val CHANNEL_SCREEN_SHARE = "agent_screen_share"

        lateinit var instance: AgentApplication
            private set
    }
}
