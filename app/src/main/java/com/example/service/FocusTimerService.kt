package com.example.service

import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.Process
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.ChronosApplication
import com.example.MainActivity
import com.example.R
import com.example.audio.AlarmSoundType
import com.example.audio.AppMuteState
import com.example.audio.ReminderAudioMode
import com.example.audio.VoiceAlertPlayer
import com.example.data.FocusSessionEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class PomodoroPhase(val label: String) {
    FOCUS("专注中"),
    SHORT_BREAK("短休息"),
    LONG_BREAK("长休息")
}

enum class PlanExecutionStage(val label: String) {
    IDLE("待执行"),
    FOCUS("专注中"),
    AWAITING_BREAK("专注完成 · 待休息"),
    SHORT_BREAK("短休息"),
    LONG_BREAK("长休息")
}

data class FocusTimerSnapshot(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val phase: PomodoroPhase = PomodoroPhase.FOCUS,
    val tag: String = "工作研发",
    val totalSeconds: Int = 25 * 60,
    val remainingSeconds: Int = 25 * 60,
    val completedPomodorosInCycle: Int = 0,
    val focusMinutesSetting: Int = 25,
    val shortBreakMinutesSetting: Int = 5,
    val longBreakMinutesSetting: Int = 15,
    val cyclesBeforeLongBreak: Int = 4,
    val soundType: String = "CHIME",
    val soundUri: String? = null,
    val soundName: String? = null,
    val audioMode: String = "SOUND_ONLY",
    val vibrate: Boolean = false,
    val repeatCount: Int = 1,
    val selfDisciplineMode: Boolean = false,
    val sessionStartedAtMillis: Long = 0L,
    val activePlanId: Long? = null,
    val activePlanTitle: String = "",
    val activePlanPhase: PomodoroPhase = PomodoroPhase.FOCUS,
    val activePlanStage: PlanExecutionStage = PlanExecutionStage.IDLE,
    val activePlanIsRunning: Boolean = false,
    val activePlanIsPaused: Boolean = false,
    val activePlanTotalSeconds: Int = 0,
    val activePlanRemainingSeconds: Int = 0,
    val activePlanFocusMinutes: Int = 25,
    val activePlanShortBreakMinutes: Int = 5,
    val activePlanLongBreakMinutes: Int = 15,
    val activePlanTotalRounds: Int = 1,
    val activePlanCurrentRound: Int = 1,
    val activePlanCompletedRounds: Int = 0,
    val activePlanSoundType: String = "CHIME",
    val activePlanSoundUri: String? = null,
    val activePlanSoundName: String? = null,
    val activePlanAudioMode: String = "SOUND_ONLY",
    val activePlanVibrate: Boolean = false,
    val activePlanRepeatCount: Int = 1,
    val activePlanSelfDisciplineMode: Boolean = false,
    val activePlanStartedAtMillis: Long = 0L
)

class FocusTimerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var timerJob: Job? = null
    private var voicePlayer: VoiceAlertPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastDisciplineAlertMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        voicePlayer = VoiceAlertPlayer(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val phaseName = intent.getStringExtra(EXTRA_PHASE) ?: PomodoroPhase.FOCUS.name
                val phase = runCatching { PomodoroPhase.valueOf(phaseName) }
                    .getOrDefault(PomodoroPhase.FOCUS)
                val tag = intent.getStringExtra(EXTRA_TAG) ?: _snapshot.value.tag
                val durationSec = intent.getIntExtra(EXTRA_DURATION_SEC, 25 * 60).coerceAtLeast(10)
                val planId = intent.getLongExtra(EXTRA_PLAN_ID, -1L).takeIf { it > 0L }

                val base = _snapshot.value
                _snapshot.value = if (planId != null) {
                    val stage = when (phase) {
                        PomodoroPhase.FOCUS -> PlanExecutionStage.FOCUS
                        PomodoroPhase.SHORT_BREAK -> PlanExecutionStage.SHORT_BREAK
                        PomodoroPhase.LONG_BREAK -> PlanExecutionStage.LONG_BREAK
                    }
                    base.copy(
                        activePlanId = planId,
                        activePlanTitle = tag,
                        activePlanPhase = phase,
                        activePlanStage = stage,
                        activePlanIsRunning = true,
                        activePlanIsPaused = false,
                        activePlanTotalSeconds = durationSec,
                        activePlanRemainingSeconds = durationSec,
                        activePlanFocusMinutes = intent.getIntExtra(EXTRA_FOCUS_MIN, 25),
                        activePlanShortBreakMinutes = intent.getIntExtra(EXTRA_SHORT_MIN, 5),
                        activePlanLongBreakMinutes = intent.getIntExtra(EXTRA_LONG_MIN, 15),
                        activePlanTotalRounds = intent.getIntExtra(EXTRA_PLAN_TOTAL_ROUNDS, 1).coerceAtLeast(1),
                        activePlanCurrentRound = 1,
                        activePlanCompletedRounds = intent.getIntExtra(EXTRA_PLAN_COMPLETED_ROUNDS, 0),
                        activePlanSoundType = intent.getStringExtra(EXTRA_SOUND_TYPE) ?: "CHIME",
                        activePlanSoundUri = intent.getStringExtra(EXTRA_SOUND_URI),
                        activePlanSoundName = intent.getStringExtra(EXTRA_SOUND_NAME),
                        activePlanAudioMode = intent.getStringExtra(EXTRA_AUDIO_MODE) ?: "SOUND_ONLY",
                        activePlanVibrate = intent.getBooleanExtra(EXTRA_VIBRATE, false),
                        activePlanRepeatCount = intent.getIntExtra(EXTRA_REPEAT_COUNT, 1),
                        activePlanSelfDisciplineMode = intent.getBooleanExtra(EXTRA_SELF_DISCIPLINE, false),
                        activePlanStartedAtMillis = System.currentTimeMillis()
                    )
                } else {
                    base.copy(
                        isRunning = true,
                        isPaused = false,
                        phase = phase,
                        tag = tag,
                        totalSeconds = durationSec,
                        remainingSeconds = durationSec,
                        sessionStartedAtMillis = System.currentTimeMillis()
                    )
                }
                startForeground(NOTIFICATION_ID, buildNotification(_snapshot.value))
                acquireWakeLock()
                startTicker()
            }

            ACTION_PAUSE -> {
                val cur = _snapshot.value
                if (cur.isRunning && !cur.isPaused) {
                    _snapshot.value = cur.copy(isPaused = true)
                    syncServiceIdleOrNotification()
                }
            }

            ACTION_RESUME -> {
                val cur = _snapshot.value
                if (cur.isRunning && cur.isPaused) {
                    _snapshot.value = cur.copy(isPaused = false)
                    startForeground(NOTIFICATION_ID, buildNotification(_snapshot.value))
                    acquireWakeLock()
                    startTicker()
                }
            }

            ACTION_STOP -> {
                val cur = _snapshot.value
                if (cur.isRunning && cur.phase == PomodoroPhase.FOCUS) {
                    val elapsed = (cur.totalSeconds - cur.remainingSeconds).coerceAtLeast(0)
                    if (elapsed >= 15) {
                        saveFocusRecord(cur, actualSeconds = elapsed, completed = false)
                    }
                }
                _snapshot.value = resetPomodoroFields(cur)
                syncServiceIdleOrNotification()
            }

            ACTION_PAUSE_PLAN -> {
                val cur = _snapshot.value
                if (cur.activePlanIsRunning && !cur.activePlanIsPaused && cur.activePlanStage != PlanExecutionStage.AWAITING_BREAK) {
                    _snapshot.value = cur.copy(activePlanIsPaused = true)
                    syncServiceIdleOrNotification()
                }
            }

            ACTION_RESUME_PLAN -> {
                val cur = _snapshot.value
                if (cur.activePlanIsRunning && cur.activePlanIsPaused && cur.activePlanStage != PlanExecutionStage.AWAITING_BREAK) {
                    _snapshot.value = cur.copy(activePlanIsPaused = false)
                    startForeground(NOTIFICATION_ID, buildNotification(_snapshot.value))
                    acquireWakeLock()
                    startTicker()
                }
            }

            ACTION_START_PLAN_BREAK -> {
                val cur = _snapshot.value
                if (cur.activePlanIsRunning && cur.activePlanStage == PlanExecutionStage.AWAITING_BREAK) {
                    val nextStage = if (cur.activePlanPhase == PomodoroPhase.LONG_BREAK) {
                        PlanExecutionStage.LONG_BREAK
                    } else {
                        PlanExecutionStage.SHORT_BREAK
                    }
                    _snapshot.value = cur.copy(
                        activePlanStage = nextStage,
                        activePlanIsPaused = false
                    )
                    startForeground(NOTIFICATION_ID, buildNotification(_snapshot.value))
                    acquireWakeLock()
                    startTicker()
                }
            }

            ACTION_SKIP_PLAN_STAGE -> {
                val cur = _snapshot.value
                if (cur.activePlanIsRunning) {
                    when (cur.activePlanStage) {
                        PlanExecutionStage.FOCUS -> onPlanTimerFinished(cur, isManualSkip = true)
                        PlanExecutionStage.AWAITING_BREAK,
                        PlanExecutionStage.SHORT_BREAK,
                        PlanExecutionStage.LONG_BREAK -> advancePlanAfterBreak(cur, announce = false)
                        PlanExecutionStage.IDLE -> Unit
                    }
                }
            }

            ACTION_STOP_PLAN -> {
                _snapshot.value = resetPlanFields(_snapshot.value)
                syncServiceIdleOrNotification()
            }
        }
        return START_NOT_STICKY
    }

    private fun startTicker() {
        timerJob?.cancel()
        timerJob = scope.launch {
            var tickCount = 0
            while (isActive) {
                val curBefore = _snapshot.value
                val planTicking = curBefore.activePlanIsRunning &&
                    !curBefore.activePlanIsPaused &&
                    curBefore.activePlanStage != PlanExecutionStage.AWAITING_BREAK
                val pomoTicking = curBefore.isRunning && !curBefore.isPaused
                if (!planTicking && !pomoTicking) break

                delay(1000L)
                var cur = _snapshot.value
                var finishedPlan: FocusTimerSnapshot? = null
                var finishedPomo: FocusTimerSnapshot? = null

                if (cur.activePlanIsRunning && !cur.activePlanIsPaused && cur.activePlanStage != PlanExecutionStage.AWAITING_BREAK) {
                    val nextPlanRemaining = (cur.activePlanRemainingSeconds - 1).coerceAtLeast(0)
                    cur = cur.copy(activePlanRemainingSeconds = nextPlanRemaining)
                    if (nextPlanRemaining == 0) {
                        finishedPlan = cur
                    }
                }

                if (cur.isRunning && !cur.isPaused) {
                    val nextPomoRemaining = (cur.remainingSeconds - 1).coerceAtLeast(0)
                    cur = cur.copy(remainingSeconds = nextPomoRemaining)
                    if (nextPomoRemaining == 0) {
                        finishedPomo = cur
                    }
                }

                _snapshot.value = cur
                updateNotification(cur)
                tickCount++
                if (tickCount % 3 == 0) {
                    if (cur.activePlanIsRunning && !cur.activePlanIsPaused && cur.activePlanSelfDisciplineMode && cur.activePlanStage == PlanExecutionStage.FOCUS) {
                        checkSelfDisciplineForegroundApp(cur.activePlanTitle.ifBlank { "周期计划" })
                    } else if (cur.isRunning && !cur.isPaused && cur.selfDisciplineMode && cur.phase == PomodoroPhase.FOCUS) {
                        checkSelfDisciplineForegroundApp(cur.tag)
                    }
                }

                if (finishedPomo != null) {
                    onTimerFinished(finishedPomo)
                }
                if (finishedPlan != null) {
                    onPlanTimerFinished(finishedPlan, isManualSkip = false)
                }
            }
        }
    }

    private fun checkSelfDisciplineForegroundApp(activeTag: String) {
        val now = System.currentTimeMillis()
        if (now - lastDisciplineAlertMs < 25_000L) return
        if (!hasUsageStatsPermission(this)) return
        val pm = getSystemService(PowerManager::class.java)
        if (pm != null && !pm.isInteractive) return

        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return
        val events = runCatching { usm.queryEvents(now - 60_000L, now) }.getOrNull() ?: return
        var latestPkg: String? = null
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val isResumed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            } else {
                @Suppress("DEPRECATION")
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            }
            if (isResumed && !event.packageName.isNullOrBlank()) {
                latestPkg = event.packageName
            }
        }
        val fgPkg = latestPkg ?: return
        if (fgPkg == packageName || fgPkg == "com.android.systemui") return

        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val launcherPkg = packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
        if (fgPkg == launcherPkg) return

        lastDisciplineAlertMs = now
        val safeTag = activeTag.ifBlank { "专注" }
        val msg = "自律模式提醒，您正在${safeTag}专注中，请放下手机回到专注"
        scope.launch {
            val app = applicationContext as ChronosApplication
            val settings = app.repository.settings.first()
            if (AppMuteState.isMuted || settings.appMuted) return@launch
            voicePlayer?.setVoiceByName(settings.ttsVoiceName)
            voicePlayer?.speakAndWait(msg)
        }
    }

    @Suppress("DEPRECATION")
    private fun triggerBriefVibration() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return
        val pattern = longArrayOf(0L, 280L, 180L, 280L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } else {
            vibrator.vibrate(pattern, -1)
        }
    }

    private fun playPlanReminderCue(planSnap: FocusTimerSnapshot, announcement: String) {
        scope.launch {
            val app = applicationContext as ChronosApplication
            val settings = app.repository.settings.first()
            if (AppMuteState.isMuted || settings.appMuted) return@launch
            if (planSnap.activePlanVibrate) {
                triggerBriefVibration()
            }
            postCompletionNotification("周期计划提示", announcement)
            voicePlayer?.setVoiceByName(settings.ttsVoiceName)
            val sound = runCatching { AlarmSoundType.valueOf(planSnap.activePlanSoundType) }
                .getOrDefault(AlarmSoundType.CHIME)
            val mode = ReminderAudioMode.fromString(planSnap.activePlanAudioMode, false)
            voicePlayer?.startReminderPlayback(
                scope = this,
                soundType = sound,
                soundUri = planSnap.activePlanSoundUri,
                voiceText = announcement,
                audioMode = mode,
                repeatCount = planSnap.activePlanRepeatCount,
                usage = AudioAttributes.USAGE_NOTIFICATION
            )?.join()
        }
    }

    private fun onPlanTimerFinished(finished: FocusTimerSnapshot, isManualSkip: Boolean) {
        val planId = finished.activePlanId
        val safeTitle = finished.activePlanTitle.ifBlank { "周期计划" }
        val totalRounds = finished.activePlanTotalRounds.coerceAtLeast(1)

        if (finished.activePlanStage == PlanExecutionStage.FOCUS) {
            if (!isManualSkip && planId != null) {
                val app = applicationContext as ChronosApplication
                val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                scope.launch(Dispatchers.IO) {
                    app.repository.recordPlanExecution(
                        com.example.data.PlanExecutionEntity(
                            planId = planId,
                            planTitle = safeTitle,
                            durationMinutes = (finished.activePlanTotalSeconds / 60).coerceAtLeast(1),
                            completed = true,
                            dateKey = dateKey
                        )
                    )
                    val task = app.repository.getTaskById(planId)
                    if (task != null) {
                        app.repository.updateTask(task.copy(completedRepeats = task.completedRepeats + 1))
                    }
                }
            }

            val isCycleEnd = finished.activePlanCurrentRound >= totalRounds
            val nextBreakPhase = if (isCycleEnd) PomodoroPhase.LONG_BREAK else PomodoroPhase.SHORT_BREAK
            val breakMinutes = if (nextBreakPhase == PomodoroPhase.LONG_BREAK) {
                finished.activePlanLongBreakMinutes.coerceAtLeast(1)
            } else {
                finished.activePlanShortBreakMinutes.coerceAtLeast(0)
            }
            val nextCompleted = if (isManualSkip) finished.activePlanCompletedRounds else finished.activePlanCompletedRounds + 1

            if (breakMinutes == 0 && !isCycleEnd) {
                advancePlanAfterBreak(
                    _snapshot.value.copy(activePlanCompletedRounds = nextCompleted),
                    announce = !isManualSkip
                )
                return
            }

            val breakLabel = if (nextBreakPhase == PomodoroPhase.LONG_BREAK) "长休息" else "短休息"
            val announcement = "${safeTitle}第${finished.activePlanCurrentRound}轮专注已完成，请点击开始${breakLabel}"
            if (!isManualSkip) {
                playPlanReminderCue(finished, announcement)
            }

            _snapshot.value = _snapshot.value.copy(
                activePlanStage = PlanExecutionStage.AWAITING_BREAK,
                activePlanPhase = nextBreakPhase,
                activePlanIsRunning = true,
                activePlanIsPaused = false,
                activePlanTotalSeconds = breakMinutes * 60,
                activePlanRemainingSeconds = breakMinutes * 60,
                activePlanCompletedRounds = nextCompleted,
                activePlanStartedAtMillis = 0L
            )
            syncServiceIdleOrNotification()
        } else if (finished.activePlanStage == PlanExecutionStage.SHORT_BREAK ||
            finished.activePlanStage == PlanExecutionStage.LONG_BREAK
        ) {
            advancePlanAfterBreak(finished, announce = !isManualSkip)
        }
    }

    private fun advancePlanAfterBreak(cur: FocusTimerSnapshot, announce: Boolean) {
        val safeTitle = cur.activePlanTitle.ifBlank { "周期计划" }
        val totalRounds = cur.activePlanTotalRounds.coerceAtLeast(1)
        if (cur.activePlanCurrentRound < totalRounds) {
            val nextRound = cur.activePlanCurrentRound + 1
            val nextFocusSec = cur.activePlanFocusMinutes.coerceAtLeast(1) * 60
            val announcement = "${safeTitle}休息时间结束，开始第${nextRound}轮专注"
            if (announce) {
                playPlanReminderCue(cur, announcement)
            }
            _snapshot.value = _snapshot.value.copy(
                activePlanStage = PlanExecutionStage.FOCUS,
                activePlanPhase = PomodoroPhase.FOCUS,
                activePlanIsRunning = true,
                activePlanIsPaused = false,
                activePlanCurrentRound = nextRound,
                activePlanTotalSeconds = nextFocusSec,
                activePlanRemainingSeconds = nextFocusSec,
                activePlanStartedAtMillis = System.currentTimeMillis()
            )
            startForeground(NOTIFICATION_ID, buildNotification(_snapshot.value))
            acquireWakeLock()
            startTicker()
        } else {
            val announcement = "${safeTitle}本周期全部${totalRounds}轮专注与休息已完成"
            if (announce) {
                playPlanReminderCue(cur, announcement)
            }
            _snapshot.value = resetPlanFields(_snapshot.value)
            syncServiceIdleOrNotification()
        }
    }

    private fun onTimerFinished(finished: FocusTimerSnapshot) {
        val nextCycleCount = if (finished.phase == PomodoroPhase.FOCUS) {
            saveFocusRecord(finished, actualSeconds = finished.totalSeconds, completed = true)
            finished.completedPomodorosInCycle + 1
        } else {
            finished.completedPomodorosInCycle
        }

        val cyclesTarget = finished.cyclesBeforeLongBreak.coerceAtLeast(1)
        val nextPhase = when (finished.phase) {
            PomodoroPhase.FOCUS -> if (nextCycleCount % cyclesTarget == 0) PomodoroPhase.LONG_BREAK else PomodoroPhase.SHORT_BREAK
            PomodoroPhase.SHORT_BREAK, PomodoroPhase.LONG_BREAK -> PomodoroPhase.FOCUS
        }
        val nextDurationSec = when (nextPhase) {
            PomodoroPhase.FOCUS -> finished.focusMinutesSetting * 60
            PomodoroPhase.SHORT_BREAK -> finished.shortBreakMinutesSetting * 60
            PomodoroPhase.LONG_BREAK -> finished.longBreakMinutesSetting * 60
        }

        val displayTag = finished.tag.ifBlank { "专注" }
        val announcement = when (finished.phase) {
            PomodoroPhase.FOCUS -> "${displayTag}番茄专注已完成，休息一下吧"
            PomodoroPhase.SHORT_BREAK, PomodoroPhase.LONG_BREAK -> "休息时间结束，准备开启下一轮专注"
        }

        scope.launch {
            val app = applicationContext as ChronosApplication
            val settings = app.repository.settings.first()
            if (AppMuteState.isMuted || settings.appMuted) return@launch
            if (finished.vibrate) {
                triggerBriefVibration()
            }
            postCompletionNotification("番茄钟提示", announcement)
            voicePlayer?.setVoiceByName(settings.ttsVoiceName)
            val sound = runCatching { AlarmSoundType.valueOf(finished.soundType) }
                .getOrDefault(AlarmSoundType.CHIME)
            val mode = ReminderAudioMode.fromString(finished.audioMode, false)
            voicePlayer?.startReminderPlayback(
                scope = this,
                soundType = sound,
                soundUri = finished.soundUri,
                voiceText = announcement,
                audioMode = mode,
                repeatCount = finished.repeatCount,
                usage = AudioAttributes.USAGE_NOTIFICATION
            )?.join()
        }

        _snapshot.value = _snapshot.value.copy(
            isRunning = false,
            isPaused = false,
            phase = nextPhase,
            totalSeconds = nextDurationSec,
            remainingSeconds = nextDurationSec,
            completedPomodorosInCycle = nextCycleCount,
            sessionStartedAtMillis = 0L
        )
        syncServiceIdleOrNotification()
    }

    private fun saveFocusRecord(snapshot: FocusTimerSnapshot, actualSeconds: Int, completed: Boolean) {
        val app = applicationContext as ChronosApplication
        val now = System.currentTimeMillis()
        val started = if (snapshot.sessionStartedAtMillis > 0L) snapshot.sessionStartedAtMillis else now - actualSeconds * 1000L
        val cal = Calendar.getInstance().apply { timeInMillis = started }
        val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(started))
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val safeTag = snapshot.tag.ifBlank { "专注" }
        scope.launch(Dispatchers.IO) {
            app.repository.recordFocusSession(
                FocusSessionEntity(
                    tag = safeTag,
                    plannedMinutes = (snapshot.totalSeconds / 60).coerceAtLeast(1),
                    actualSeconds = actualSeconds,
                    completed = completed,
                    startedAtMillis = started,
                    endedAtMillis = now,
                    dateKey = dateKey,
                    hourOfDay = hour
                )
            )
        }
    }

    private fun buildNotification(state: FocusTimerSnapshot): android.app.Notification {
        val openAppPi = PendingIntent.getActivity(
            this,
            200,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val isPlan = state.activePlanIsRunning
        if (isPlan) {
            val titleTag = state.activePlanTitle.ifBlank { "周期计划" }
            val roundSuffix = "第${state.activePlanCurrentRound}/${state.activePlanTotalRounds.coerceAtLeast(1)}轮"
            val stopPlanPi = PendingIntent.getService(
                this,
                212,
                Intent(this, FocusTimerService::class.java).apply { action = ACTION_STOP_PLAN },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            if (state.activePlanStage == PlanExecutionStage.AWAITING_BREAK) {
                val startBreakPi = PendingIntent.getService(
                    this,
                    213,
                    Intent(this, FocusTimerService::class.java).apply { action = ACTION_START_PLAN_BREAK },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val skipPi = PendingIntent.getService(
                    this,
                    214,
                    Intent(this, FocusTimerService::class.java).apply { action = ACTION_SKIP_PLAN_STAGE },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val breakMin = (state.activePlanRemainingSeconds / 60).coerceAtLeast(1)
                return NotificationCompat.Builder(this, ChronosApplication.CHANNEL_TIMER)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle("专注完成 · $titleTag ($roundSuffix)")
                    .setContentText("请点击「开始休息」（${state.activePlanPhase.label} ${breakMin}分钟）")
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setContentIntent(openAppPi)
                    .addAction(0, "开始休息", startBreakPi)
                    .addAction(0, "跳过休息", skipPi)
                    .addAction(0, "结束", stopPlanPi)
                    .build()
            }
            val remSec = state.activePlanRemainingSeconds
            val timeFormatted = String.format(Locale.US, "%02d:%02d", remSec / 60, remSec % 60)
            val togglePlanPi = PendingIntent.getService(
                this,
                211,
                Intent(this, FocusTimerService::class.java).apply {
                    action = if (state.activePlanIsPaused) ACTION_RESUME_PLAN else ACTION_PAUSE_PLAN
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            return NotificationCompat.Builder(this, ChronosApplication.CHANNEL_TIMER)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("${state.activePlanStage.label} · $titleTag ($roundSuffix)")
                .setContentText("剩余时间 $timeFormatted" + if (state.activePlanIsPaused) " (已暂停)" else "")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(openAppPi)
                .addAction(0, if (state.activePlanIsPaused) "继续" else "暂停", togglePlanPi)
                .addAction(0, "结束", stopPlanPi)
                .build()
        }

        val remSec = state.remainingSeconds
        val paused = state.isPaused
        val timeFormatted = String.format(Locale.US, "%02d:%02d", remSec / 60, remSec % 60)
        val togglePi = PendingIntent.getService(
            this,
            201,
            Intent(this, FocusTimerService::class.java).apply {
                action = if (paused) ACTION_RESUME else ACTION_PAUSE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPi = PendingIntent.getService(
            this,
            202,
            Intent(this, FocusTimerService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, ChronosApplication.CHANNEL_TIMER)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("${state.phase.label} · ${state.tag}")
            .setContentText("剩余时间 $timeFormatted" + if (paused) " (已暂停)" else "")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppPi)
            .addAction(0, if (paused) "继续" else "暂停", togglePi)
            .addAction(0, "结束", stopPi)
            .build()
    }

    private fun updateNotification(state: FocusTimerSnapshot) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(state))
    }

    private fun postCompletionNotification(title: String, message: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val openAppPi = PendingIntent.getActivity(
            this,
            203,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, ChronosApplication.CHANNEL_NORMAL_REMINDER)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openAppPi)
            .build()
        nm.notify(COMPLETION_NOTIFICATION_ID, notif)
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "ChronosClock:FocusTimerWakeLock"
        )?.apply { acquire(3 * 60 * 60 * 1000L) }
    }

    private fun resetPomodoroFields(cur: FocusTimerSnapshot): FocusTimerSnapshot {
        val defaultSec = when (cur.phase) {
            PomodoroPhase.FOCUS -> cur.focusMinutesSetting * 60
            PomodoroPhase.SHORT_BREAK -> cur.shortBreakMinutesSetting * 60
            PomodoroPhase.LONG_BREAK -> cur.longBreakMinutesSetting * 60
        }
        return cur.copy(
            isRunning = false,
            isPaused = false,
            totalSeconds = defaultSec,
            remainingSeconds = defaultSec,
            sessionStartedAtMillis = 0L
        )
    }

    private fun resetPlanFields(cur: FocusTimerSnapshot): FocusTimerSnapshot {
        return cur.copy(
            activePlanId = null,
            activePlanTitle = "",
            activePlanPhase = PomodoroPhase.FOCUS,
            activePlanStage = PlanExecutionStage.IDLE,
            activePlanIsRunning = false,
            activePlanIsPaused = false,
            activePlanTotalSeconds = 0,
            activePlanRemainingSeconds = 0,
            activePlanTotalRounds = 1,
            activePlanCurrentRound = 1,
            activePlanCompletedRounds = 0,
            activePlanStartedAtMillis = 0L
        )
    }

    private fun syncServiceIdleOrNotification() {
        val cur = _snapshot.value
        val anyActive = cur.isRunning || cur.activePlanIsRunning
        if (!anyActive) {
            timerJob?.cancel()
            if (wakeLock?.isHeld == true) {
                runCatching { wakeLock?.release() }
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        } else {
            val needTick = (cur.isRunning && !cur.isPaused) ||
                (cur.activePlanIsRunning && !cur.activePlanIsPaused && cur.activePlanStage != PlanExecutionStage.AWAITING_BREAK)
            if (!needTick) {
                timerJob?.cancel()
                if (wakeLock?.isHeld == true) {
                    runCatching { wakeLock?.release() }
                }
            }
            updateNotification(cur)
        }
    }

    override fun onDestroy() {
        timerJob?.cancel()
        voicePlayer?.release()
        if (wakeLock?.isHeld == true) {
            runCatching { wakeLock?.release() }
        }
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.example.focus.START"
        const val ACTION_PAUSE = "com.example.focus.PAUSE"
        const val ACTION_RESUME = "com.example.focus.RESUME"
        const val ACTION_STOP = "com.example.focus.STOP"
        const val ACTION_PAUSE_PLAN = "com.example.focus.PAUSE_PLAN"
        const val ACTION_RESUME_PLAN = "com.example.focus.RESUME_PLAN"
        const val ACTION_START_PLAN_BREAK = "com.example.focus.START_PLAN_BREAK"
        const val ACTION_SKIP_PLAN_STAGE = "com.example.focus.SKIP_PLAN_STAGE"
        const val ACTION_STOP_PLAN = "com.example.focus.STOP_PLAN"

        const val EXTRA_PHASE = "extra_phase"
        const val EXTRA_TAG = "extra_tag"
        const val EXTRA_DURATION_SEC = "extra_duration_sec"
        const val EXTRA_PLAN_ID = "extra_plan_id"
        const val EXTRA_FOCUS_MIN = "extra_focus_min"
        const val EXTRA_SHORT_MIN = "extra_short_min"
        const val EXTRA_LONG_MIN = "extra_long_min"
        const val EXTRA_CYCLES = "extra_cycles"
        const val EXTRA_SOUND_TYPE = "extra_sound_type"
        const val EXTRA_SOUND_URI = "extra_sound_uri"
        const val EXTRA_SOUND_NAME = "extra_sound_name"
        const val EXTRA_AUDIO_MODE = "extra_audio_mode"
        const val EXTRA_VIBRATE = "extra_vibrate"
        const val EXTRA_REPEAT_COUNT = "extra_repeat_count"
        const val EXTRA_SELF_DISCIPLINE = "extra_self_discipline"
        const val EXTRA_PLAN_TOTAL_ROUNDS = "extra_plan_total_rounds"
        const val EXTRA_PLAN_COMPLETED_ROUNDS = "extra_plan_completed_rounds"

        private const val NOTIFICATION_ID = 41002
        private const val COMPLETION_NOTIFICATION_ID = 41003

        private val _snapshot = MutableStateFlow(FocusTimerSnapshot())
        val snapshot: StateFlow<FocusTimerSnapshot> = _snapshot.asStateFlow()

        fun hasUsageStatsPermission(context: Context): Boolean {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            }
            return mode == AppOpsManager.MODE_ALLOWED
        }

        fun syncIdleSettings(
            focusMin: Int,
            shortMin: Int,
            longMin: Int,
            cycles: Int,
            soundType: String,
            soundUri: String?,
            soundName: String?,
            audioMode: String,
            vibrate: Boolean,
            repeatCount: Int,
            selfDisciplineMode: Boolean = _snapshot.value.selfDisciplineMode
        ) {
            val cur = _snapshot.value
            if (!cur.isRunning) {
                val targetSec = when (cur.phase) {
                    PomodoroPhase.FOCUS -> focusMin * 60
                    PomodoroPhase.SHORT_BREAK -> shortMin * 60
                    PomodoroPhase.LONG_BREAK -> longMin * 60
                }
                _snapshot.value = cur.copy(
                    focusMinutesSetting = focusMin,
                    shortBreakMinutesSetting = shortMin,
                    longBreakMinutesSetting = longMin,
                    cyclesBeforeLongBreak = cycles,
                    soundType = soundType,
                    soundUri = soundUri,
                    soundName = soundName,
                    audioMode = audioMode,
                    vibrate = vibrate,
                    repeatCount = repeatCount,
                    selfDisciplineMode = selfDisciplineMode,
                    totalSeconds = targetSec,
                    remainingSeconds = targetSec
                )
            } else {
                _snapshot.value = cur.copy(
                    focusMinutesSetting = focusMin,
                    shortBreakMinutesSetting = shortMin,
                    longBreakMinutesSetting = longMin,
                    cyclesBeforeLongBreak = cycles,
                    soundType = soundType,
                    soundUri = soundUri,
                    soundName = soundName,
                    audioMode = audioMode,
                    vibrate = vibrate,
                    repeatCount = repeatCount,
                    selfDisciplineMode = selfDisciplineMode
                )
            }
        }

        fun selectPhaseWhenIdle(phase: PomodoroPhase) {
            val cur = _snapshot.value
            if (cur.isRunning) return
            val sec = when (phase) {
                PomodoroPhase.FOCUS -> cur.focusMinutesSetting * 60
                PomodoroPhase.SHORT_BREAK -> cur.shortBreakMinutesSetting * 60
                PomodoroPhase.LONG_BREAK -> cur.longBreakMinutesSetting * 60
            }
            _snapshot.value = cur.copy(
                phase = phase,
                totalSeconds = sec,
                remainingSeconds = sec
            )
        }

        fun selectTag(tag: String) {
            _snapshot.value = _snapshot.value.copy(tag = tag)
        }

        fun start(context: Context, phase: PomodoroPhase, tag: String, durationSeconds: Int) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PHASE, phase.name)
                putExtra(EXTRA_TAG, tag)
                putExtra(EXTRA_DURATION_SEC, durationSeconds)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun startPlan(context: Context, task: com.example.data.RecurringTaskEntity, phase: PomodoroPhase = PomodoroPhase.FOCUS) {
            val focusMin = task.workMinutes.coerceAtLeast(1)
            val shortMin = task.breakMinutes.coerceAtLeast(1)
            val longMin = task.longBreakMinutes.coerceAtLeast(1)
            val durationSec = when (phase) {
                PomodoroPhase.FOCUS -> focusMin * 60
                PomodoroPhase.SHORT_BREAK -> shortMin * 60
                PomodoroPhase.LONG_BREAK -> longMin * 60
            }
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PHASE, phase.name)
                putExtra(EXTRA_TAG, task.title.ifBlank { "周期计划" })
                putExtra(EXTRA_DURATION_SEC, durationSec)
                putExtra(EXTRA_PLAN_ID, task.id)
                putExtra(EXTRA_FOCUS_MIN, focusMin)
                putExtra(EXTRA_SHORT_MIN, shortMin)
                putExtra(EXTRA_LONG_MIN, longMin)
                putExtra(EXTRA_CYCLES, task.rounds.coerceAtLeast(1))
                putExtra(EXTRA_SOUND_TYPE, task.soundType)
                putExtra(EXTRA_SOUND_URI, task.soundUri)
                putExtra(EXTRA_SOUND_NAME, task.soundDisplayName)
                putExtra(EXTRA_AUDIO_MODE, task.audioMode)
                putExtra(EXTRA_VIBRATE, task.vibrate)
                putExtra(EXTRA_REPEAT_COUNT, task.repeatCount)
                putExtra(EXTRA_SELF_DISCIPLINE, task.selfDisciplineMode)
                putExtra(EXTRA_PLAN_TOTAL_ROUNDS, task.rounds.coerceAtLeast(1))
                putExtra(EXTRA_PLAN_COMPLETED_ROUNDS, 0)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pause(context: Context) {
            context.startService(Intent(context, FocusTimerService::class.java).apply { action = ACTION_PAUSE })
        }

        fun resume(context: Context) {
            context.startService(Intent(context, FocusTimerService::class.java).apply { action = ACTION_RESUME })
        }

        fun stop(context: Context) {
            context.startService(Intent(context, FocusTimerService::class.java).apply { action = ACTION_STOP })
        }

        fun pausePlan(context: Context) {
            context.startService(Intent(context, FocusTimerService::class.java).apply { action = ACTION_PAUSE_PLAN })
        }

        fun resumePlan(context: Context) {
            context.startService(Intent(context, FocusTimerService::class.java).apply { action = ACTION_RESUME_PLAN })
        }

        fun startPlanBreak(context: Context) {
            context.startService(Intent(context, FocusTimerService::class.java).apply { action = ACTION_START_PLAN_BREAK })
        }

        fun skipPlanStage(context: Context) {
            context.startService(Intent(context, FocusTimerService::class.java).apply { action = ACTION_SKIP_PLAN_STAGE })
        }

        fun stopPlan(context: Context) {
            context.startService(Intent(context, FocusTimerService::class.java).apply { action = ACTION_STOP_PLAN })
        }
    }
}

