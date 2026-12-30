package com.redplay.player

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.redplay.player.core.data.MediaLibraryScanner
import com.redplay.player.core.data.PrivateVaultManager
import com.redplay.player.core.data.SettingsRepository
import com.redplay.player.core.data.VideoStateStore
import com.redplay.player.downloader.YoutubeDlManager
import com.redplay.player.playback.RedPlayEngine

class RedPlayApp : Application() {
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var videoStateStore: VideoStateStore
        private set
    lateinit var mediaScanner: MediaLibraryScanner
        private set
    lateinit var vaultManager: PrivateVaultManager
        private set
    lateinit var redPlayEngine: RedPlayEngine
        private set
    lateinit var youtubeDlManager: YoutubeDlManager
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        videoStateStore = VideoStateStore(this)
        mediaScanner = MediaLibraryScanner(this)
        vaultManager = PrivateVaultManager(this)
        redPlayEngine = RedPlayEngine(this, settingsRepository, videoStateStore)
        youtubeDlManager = YoutubeDlManager(this)
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_PLAYBACK,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_PLAYBACK = "redplay_playback"
    }
}
