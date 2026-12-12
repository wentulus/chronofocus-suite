package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.audio.AppMuteState
import com.example.data.ChronosDatabase
import com.example.data.ChronosRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class ChronosApplication : Application() {

    lateinit var database: ChronosDatabase
        private set

    lateinit var repository: ChronosRepository
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        database = ChronosDatabase.getInstance(this)
        repository = ChronosRepository(database, this)
        appScope.launch {
            repository.settings
                .map { it.appMuted }
                .distinctUntilChanged()
                .collect { muted ->
                    AppMuteState.isMuted = muted
                }
        }
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return

            val alarmChannel = NotificationChannel(
                CHANNEL_ALARM,
                getString(R.string.channel_alarm_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.channel_alarm_desc)
                enableVibration(true)
                setSound(null, null) // Managed directly by AlarmPlaybackService + TTS
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            }

            val normalChannel = NotificationChannel(
                CHANNEL_NORMAL_REMINDER,
                getString(R.string.channel_normal_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.channel_normal_desc)
                enableVibration(true)
                setSound(null, null) // Managed directly by AlarmPlaybackService / VoiceAlertPlayer
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }

            val timerChannel = NotificationChannel(
                CHANNEL_TIMER,
                getString(R.string.channel_timer_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.channel_timer_desc)
                setSound(null, null)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }

            manager.createNotificationChannel(alarmChannel)
            manager.createNotificationChannel(normalChannel)
            manager.createNotificationChannel(timerChannel)
        }
    }

    companion object {
        const val CHANNEL_ALARM = "chronos_alarm_channel"
        const val CHANNEL_NORMAL_REMINDER = "chronos_normal_reminder_channel"
        const val CHANNEL_TIMER = "chronos_timer_channel"
    }
}
