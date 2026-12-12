package com.example.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.example.ChronosApplication
import com.example.MainActivity
import com.example.R
import com.example.alarm.AlarmRingActivity
import com.example.alarm.AlarmScheduler
import com.example.audio.AlarmSoundType
import com.example.audio.ReminderAudioMode
import com.example.audio.VoiceAlertPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class ActiveAlertState(
    val isRinging: Boolean = false,
    val title: String = "",
    val voiceText: String = "",
    val soundType: String = "CLASSIC",
    val soundUri: String? = null,
    val audioMode: String = "SOUND_ONLY",
    val repeatCount: Int = 0,
    val isAlarmClass: Boolean = true,
    val speakContent: Boolean = false,
    val vibrate: Boolean = true,
    val eventType: String = AlarmScheduler.TYPE_ALARM
)

class AlarmPlaybackService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var voiceAlertPlayer: VoiceAlertPlayer? = null
    private var playbackJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var currentState = ActiveAlertState()

    override fun onCreate() {
        super.onCreate()
        voiceAlertPlayer = VoiceAlertPlayer(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_ALARM -> {
                val title = intent.getStringExtra(AlarmScheduler.EXTRA_TITLE) ?: "天枢提醒"
                val voiceText = intent.getStringExtra(AlarmScheduler.EXTRA_VOICE_TEXT) ?: title
                val soundName = intent.getStringExtra(AlarmScheduler.EXTRA_SOUND_TYPE) ?: "CLASSIC"
                val soundUri = intent.getStringExtra(AlarmScheduler.EXTRA_SOUND_URI)
                val eventType = intent.getStringExtra(AlarmScheduler.EXTRA_EVENT_TYPE)
                    ?: AlarmScheduler.TYPE_ALARM
                val defaultAlarmClass = eventType == AlarmScheduler.TYPE_ALARM ||
                    eventType == AlarmScheduler.TYPE_SCHEDULE_EVENT ||
                    eventType == AlarmScheduler.TYPE_SNOOZE ||
                    eventType == AlarmScheduler.TYPE_COUNTDOWN
                val isAlarmClass = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_ALARM_CLASS, defaultAlarmClass)
                val speakContent = intent.getBooleanExtra(AlarmScheduler.EXTRA_SPEAK_CONTENT, false)
                val audioModeStr = intent.getStringExtra(AlarmScheduler.EXTRA_AUDIO_MODE)
                    ?: if (speakContent) ReminderAudioMode.ALTERNATING.name else ReminderAudioMode.SOUND_ONLY.name
                val audioMode = ReminderAudioMode.fromString(audioModeStr, speakContent)
                val repeatCount = intent.getIntExtra(
                    AlarmScheduler.EXTRA_REPEAT_COUNT,
                    if (isAlarmClass) 0 else 1
                )
                val vibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true)

                currentState = ActiveAlertState(
                    isRinging = isAlarmClass,
                    title = title,
                    voiceText = voiceText,
                    soundType = soundName,
                    soundUri = soundUri,
                    audioMode = audioMode.name,
                    repeatCount = repeatCount,
                    isAlarmClass = isAlarmClass,
                    speakContent = audioMode != ReminderAudioMode.SOUND_ONLY,
                    vibrate = vibrate,
                    eventType = eventType
                )
                _activeAlert.value = currentState

                acquireWakeLock()
                if (isAlarmClass) {
                    startForegroundWithFullScreenNotification(title, voiceText)
                    startAlertPlayback(
                        soundName = soundName,
                        soundUri = soundUri,
                        voiceText = voiceText,
                        audioMode = audioMode,
                        repeatCount = repeatCount,
                        vibrate = vibrate,
                        isAlarmClass = true
                    )
                    launchRingActivity(title, voiceText, audioMode != ReminderAudioMode.SOUND_ONLY)
                } else {
                    startForegroundWithNormalNotification(title, voiceText)
                    startAlertPlayback(
                        soundName = soundName,
                        soundUri = soundUri,
                        voiceText = voiceText,
                        audioMode = audioMode,
                        repeatCount = repeatCount,
                        vibrate = vibrate,
                        isAlarmClass = false
                    )
                }
            }

            ACTION_SNOOZE -> {
                if (currentState.isAlarmClass) {
                    AlarmScheduler.scheduleSnooze(
                        context = this,
                        title = currentState.title,
                        voiceText = currentState.voiceText,
                        soundType = currentState.soundType,
                        soundUri = currentState.soundUri,
                        audioMode = currentState.audioMode,
                        repeatCount = currentState.repeatCount,
                        vibrate = currentState.vibrate,
                        delayMinutes = 5
                    )
                }
                stopAlarmAndSelf(removeNotification = true)
            }

            ACTION_DISMISS -> {
                stopAlarmAndSelf(removeNotification = true)
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundWithFullScreenNotification(title: String, voiceText: String) {
        val fullScreenIntent = Intent(this, AlarmRingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AlarmScheduler.EXTRA_TITLE, title)
            putExtra(AlarmScheduler.EXTRA_VOICE_TEXT, voiceText)
        }
        val fullScreenPi = PendingIntent.getActivity(
            this,
            101,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissPi = PendingIntent.getService(
            this,
            102,
            Intent(this, AlarmPlaybackService::class.java).apply { action = ACTION_DISMISS },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozePi = PendingIntent.getService(
            this,
            103,
            Intent(this, AlarmPlaybackService::class.java).apply { action = ACTION_SNOOZE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, ChronosApplication.CHANNEL_ALARM)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(voiceText)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPi, true)
            .setContentIntent(fullScreenPi)
            .addAction(0, "稍后5分钟", snoozePi)
            .addAction(0, "关闭", dismissPi)
            .build()

        startForeground(NOTIFICATION_ID, notification)
    }

    private fun startForegroundWithNormalNotification(title: String, voiceText: String) {
        val openAppPi = PendingIntent.getActivity(
            this,
            104,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val dismissPi = PendingIntent.getService(
            this,
            105,
            Intent(this, AlarmPlaybackService::class.java).apply { action = ACTION_DISMISS },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, ChronosApplication.CHANNEL_NORMAL_REMINDER)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(voiceText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(openAppPi)
            .addAction(0, "关闭提醒", dismissPi)
            .build()

        startForeground(NORMAL_NOTIFICATION_ID, notification)
    }

    private fun launchRingActivity(title: String, voiceText: String, speakContent: Boolean) {
        val ringIntent = Intent(this, AlarmRingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AlarmScheduler.EXTRA_TITLE, title)
            putExtra(AlarmScheduler.EXTRA_VOICE_TEXT, voiceText)
            putExtra(AlarmScheduler.EXTRA_SPEAK_CONTENT, speakContent)
        }
        runCatching { startActivity(ringIntent) }
    }

    private fun startAlertPlayback(
        soundName: String,
        soundUri: String?,
        voiceText: String,
        audioMode: ReminderAudioMode,
        repeatCount: Int,
        vibrate: Boolean,
        isAlarmClass: Boolean
    ) {
        playbackJob?.cancel()
        val soundType = runCatching { AlarmSoundType.valueOf(soundName) }
            .getOrDefault(if (isAlarmClass) AlarmSoundType.CLASSIC else AlarmSoundType.CHIME)
        val usage = if (isAlarmClass) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION

        if (vibrate) {
            startVibration(continuous = isAlarmClass)
        }

        playbackJob = serviceScope.launch {
            val settings = (applicationContext as ChronosApplication).repository.settings.first()
            voiceAlertPlayer?.setVoiceByName(settings.ttsVoiceName)
            voiceAlertPlayer?.startReminderPlayback(
                scope = this,
                soundType = soundType,
                soundUri = soundUri,
                voiceText = voiceText,
                audioMode = audioMode,
                repeatCount = repeatCount,
                usage = usage,
                onCompleted = {
                    if (isAlarmClass) {
                        stopAlarmAndSelf(removeNotification = true)
                    } else {
                        // Detach foreground after playback cycles finish while leaving banner notification readable
                        stopVibration()
                        if (wakeLock?.isHeld == true) runCatching { wakeLock?.release() }
                        _activeAlert.value = ActiveAlertState(isRinging = false)
                        stopForeground(STOP_FOREGROUND_DETACH)
                        stopSelf()
                    }
                }
            )?.join()
        }
    }

    @Suppress("DEPRECATION")
    private fun startVibration(continuous: Boolean) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return

        val pattern = if (continuous) {
            longArrayOf(0L, 500L, 500L, 500L, 1200L)
        } else {
            longArrayOf(0L, 280L, 180L, 280L)
        }
        val repeatIdx = if (continuous) 0 else -1
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, repeatIdx))
        } else {
            vibrator.vibrate(pattern, repeatIdx)
        }
    }

    @Suppress("DEPRECATION")
    private fun stopVibration() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        runCatching { vibrator?.cancel() }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "ChronosClock:AlarmPlaybackWakeLock"
        )?.apply {
            acquire(180_000L)
        }
    }

    private fun stopAlarmAndSelf(removeNotification: Boolean = true) {
        playbackJob?.cancel()
        voiceAlertPlayer?.stopSpeaking()
        stopVibration()
        if (wakeLock?.isHeld == true) {
            runCatching { wakeLock?.release() }
        }
        _activeAlert.value = ActiveAlertState(isRinging = false)
        if (removeNotification) {
            getSystemService(NotificationManager::class.java)?.cancel(NORMAL_NOTIFICATION_ID)
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            stopForeground(STOP_FOREGROUND_DETACH)
        }
        stopSelf()
    }

    override fun onDestroy() {
        playbackJob?.cancel()
        voiceAlertPlayer?.release()
        stopVibration()
        if (wakeLock?.isHeld == true) {
            runCatching { wakeLock?.release() }
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START_ALARM = "com.example.action.START_ALARM"
        const val ACTION_DISMISS = "com.example.action.DISMISS_ALARM"
        const val ACTION_SNOOZE = "com.example.action.SNOOZE_ALARM"
        private const val NOTIFICATION_ID = 41001
        private const val NORMAL_NOTIFICATION_ID = 41005

        private val _activeAlert = MutableStateFlow(ActiveAlertState())
        val activeAlert: StateFlow<ActiveAlertState> = _activeAlert.asStateFlow()
    }
}

