package com.example.ui

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.example.alarm.AlarmScheduler
import com.example.audio.AlarmSoundType
import com.example.audio.AppMuteState
import com.example.audio.MetronomeAudioClipDecoder
import com.example.audio.MetronomeSoundType
import com.example.audio.ReminderAudioMode
import com.example.audio.ToneSynthesizer
import com.example.audio.VoiceAlertPlayer
import com.example.service.AlarmPlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal class ToolsTimerDelegate(
    private val context: Context,
    private val scope: CoroutineScope,
    private val voicePlayer: VoiceAlertPlayer
) {
    private val _stopwatchState = MutableStateFlow(StopwatchState())
    val stopwatchState: StateFlow<StopwatchState> = _stopwatchState.asStateFlow()

    private val _countdownState = MutableStateFlow(CountdownState())
    val countdownState: StateFlow<CountdownState> = _countdownState.asStateFlow()

    private val _metronomeState = MutableStateFlow(MetronomeState())
    val metronomeState: StateFlow<MetronomeState> = _metronomeState.asStateFlow()

    private var stopwatchJob: Job? = null
    private var stopwatchBaseElapsed = 0L
    private var stopwatchStartTime = 0L

    private var countdownJob: Job? = null
    private var countdownTargetElapsedMs = 0L

    private var metronomeJob: Job? = null
    private var metronomeCountdownJob: Job? = null
    private val tapTimestamps = ArrayDeque<Long>(6)

    fun syncCountdownOnForeground() {
        if (countdownTargetElapsedMs > 0L && _countdownState.value.isRunning && !_countdownState.value.isPaused) {
            val remainMs = countdownTargetElapsedMs - SystemClock.elapsedRealtime()
            if (remainMs <= -1500L) {
                countdownJob?.cancel()
                countdownTargetElapsedMs = 0L
                val cur = _countdownState.value
                _countdownState.value = cur.copy(
                    isRunning = false,
                    isPaused = false,
                    remainingSeconds = cur.totalSeconds
                )
            } else {
                val remainSec = ((remainMs + 999L) / 1000L).toInt().coerceAtLeast(1)
                _countdownState.value = _countdownState.value.copy(remainingSeconds = remainSec)
            }
        }
    }

    // --- Stopwatch ---
    fun toggleStopwatch() {
        val cur = _stopwatchState.value
        if (cur.isRunning) {
            stopwatchJob?.cancel()
            stopwatchBaseElapsed = cur.elapsedMillis
            _stopwatchState.value = cur.copy(isRunning = false)
        } else {
            stopwatchStartTime = SystemClock.elapsedRealtime()
            _stopwatchState.value = cur.copy(isRunning = true)
            stopwatchJob = scope.launch {
                while (isActive) {
                    val nowElapsed = stopwatchBaseElapsed + (SystemClock.elapsedRealtime() - stopwatchStartTime)
                    _stopwatchState.value = _stopwatchState.value.copy(elapsedMillis = nowElapsed)
                    delay(30L)
                }
            }
        }
    }

    fun resetStopwatch() {
        stopwatchJob?.cancel()
        stopwatchBaseElapsed = 0L
        stopwatchStartTime = 0L
        _stopwatchState.value = StopwatchState()
    }

    fun recordLap() {
        val cur = _stopwatchState.value
        if (!cur.isRunning && cur.elapsedMillis == 0L) return
        val prevTotal = cur.laps.firstOrNull()?.totalMillis ?: 0L
        val lapDelta = (cur.elapsedMillis - prevTotal).coerceAtLeast(0L)
        val newLap = LapRecord(
            index = cur.laps.size + 1,
            lapMillis = lapDelta,
            totalMillis = cur.elapsedMillis
        )
        _stopwatchState.value = cur.copy(laps = listOf(newLap) + cur.laps)
    }

    // --- Countdown ---
    fun setCountdownDuration(totalSeconds: Int, label: String? = null) {
        val cur = _countdownState.value
        if (cur.isRunning) return
        val safeSec = totalSeconds.coerceAtLeast(1)
        _countdownState.value = cur.copy(
            totalSeconds = safeSec,
            remainingSeconds = safeSec,
            label = label ?: cur.label
        )
    }

    fun updateCountdownReminderOptions(
        soundType: AlarmSoundType,
        soundUri: String?,
        soundDisplayName: String?,
        audioMode: ReminderAudioMode,
        vibrate: Boolean,
        repeatCount: Int
    ) {
        _countdownState.value = _countdownState.value.copy(
            soundType = soundType,
            soundUri = soundUri,
            soundDisplayName = soundDisplayName,
            audioMode = audioMode,
            vibrate = vibrate,
            repeatCount = repeatCount.coerceIn(0, 10)
        )
    }

    fun startOrResumeCountdown() {
        val cur = _countdownState.value
        if (cur.remainingSeconds <= 0) return
        countdownJob?.cancel()
        val durationMs = cur.remainingSeconds * 1000L
        countdownTargetElapsedMs = SystemClock.elapsedRealtime() + durationMs
        AlarmScheduler.scheduleCountdownAlarm(
            context = context,
            triggerAtMillis = System.currentTimeMillis() + durationMs,
            label = cur.label,
            soundType = cur.soundType.name,
            soundUri = cur.soundUri,
            audioMode = cur.audioMode.name,
            repeatCount = cur.repeatCount,
            vibrate = cur.vibrate
        )
        _countdownState.value = cur.copy(isRunning = true, isPaused = false)
        countdownJob = scope.launch {
            while (isActive && _countdownState.value.isRunning && !_countdownState.value.isPaused) {
                delay(500L)
                val s = _countdownState.value
                if (!s.isRunning || s.isPaused) break
                val remainMs = countdownTargetElapsedMs - SystemClock.elapsedRealtime()
                val next = ((remainMs + 999L) / 1000L).toInt().coerceAtLeast(0)
                if (next != s.remainingSeconds) {
                    _countdownState.value = s.copy(remainingSeconds = next)
                }
                if (remainMs <= 0L) {
                    countdownTargetElapsedMs = 0L
                    AlarmScheduler.cancelCountdownAlarm(context)
                    _countdownState.value = s.copy(
                        isRunning = false,
                        isPaused = false,
                        remainingSeconds = s.totalSeconds
                    )
                    val cleanLabel = s.label.trim()
                    val safeTitle = cleanLabel.ifBlank { "倒计时结束" }
                    val voice = if (cleanLabel.isBlank()) "倒计时已结束" else "${cleanLabel}倒计时时间到了"
                    if (!AppMuteState.isMuted) {
                        val alarmIntent = Intent(context, AlarmPlaybackService::class.java).apply {
                            action = AlarmPlaybackService.ACTION_START_ALARM
                            putExtra(AlarmScheduler.EXTRA_EVENT_TYPE, AlarmScheduler.TYPE_COUNTDOWN)
                            putExtra(AlarmScheduler.EXTRA_EVENT_ID, -2L)
                            putExtra(AlarmScheduler.EXTRA_TITLE, if (cleanLabel.isBlank()) safeTitle else "$cleanLabel · 倒计时结束")
                            putExtra(AlarmScheduler.EXTRA_VOICE_TEXT, voice)
                            putExtra(AlarmScheduler.EXTRA_SOUND_TYPE, s.soundType.name)
                            putExtra(AlarmScheduler.EXTRA_SOUND_URI, s.soundUri)
                            putExtra(AlarmScheduler.EXTRA_AUDIO_MODE, s.audioMode.name)
                            putExtra(AlarmScheduler.EXTRA_REPEAT_COUNT, s.repeatCount)
                            putExtra(AlarmScheduler.EXTRA_IS_ALARM_CLASS, true)
                            putExtra(AlarmScheduler.EXTRA_SPEAK_CONTENT, s.audioMode != ReminderAudioMode.SOUND_ONLY)
                            putExtra(AlarmScheduler.EXTRA_VIBRATE, s.vibrate)
                        }
                        ContextCompat.startForegroundService(context, alarmIntent)
                    }
                    break
                }
            }
        }
    }

    fun pauseCountdown() {
        countdownJob?.cancel()
        AlarmScheduler.cancelCountdownAlarm(context)
        val remainSec = if (countdownTargetElapsedMs > 0L) {
            ((countdownTargetElapsedMs - SystemClock.elapsedRealtime() + 999L) / 1000L).toInt().coerceAtLeast(1)
        } else {
            _countdownState.value.remainingSeconds
        }
        countdownTargetElapsedMs = 0L
        _countdownState.value = _countdownState.value.copy(
            isPaused = true,
            remainingSeconds = remainSec
        )
    }

    fun resetCountdown() {
        countdownJob?.cancel()
        AlarmScheduler.cancelCountdownAlarm(context)
        countdownTargetElapsedMs = 0L
        val cur = _countdownState.value
        _countdownState.value = cur.copy(
            isRunning = false,
            isPaused = false,
            remainingSeconds = cur.totalSeconds
        )
    }

    // --- Metronome ---
    fun setMetronomeBpm(bpm: Int) {
        _metronomeState.value = _metronomeState.value.copy(bpm = bpm.coerceIn(30, 240))
    }

    fun setMetronomeTimeSignature(beatsPerBar: Int, beatUnit: Int) {
        _metronomeState.value = _metronomeState.value.copy(
            beatsPerBar = beatsPerBar.coerceIn(1, 16),
            beatUnit = beatUnit,
            currentBeat = 0
        )
    }

    fun setMetronomeSound(sound: MetronomeSoundType, soundUri: String? = null, displayName: String? = null) {
        val cleanUri = soundUri?.takeIf { it.isNotBlank() }
        val cleanName = if (cleanUri != null) displayName?.takeIf { it.isNotBlank() } else null
        _metronomeState.value = _metronomeState.value.copy(
            soundType = sound,
            soundUri = cleanUri,
            soundDisplayName = cleanName
        )
        if (cleanUri != null) {
            scope.launch(Dispatchers.IO) {
                MetronomeAudioClipDecoder.preloadClipPair(context, cleanUri)
            }
        }
    }

    fun setMetronomeDuration(minutes: Int) {
        val clamped = minutes.coerceIn(0, 10)
        val remain = clamped * 60
        _metronomeState.value = _metronomeState.value.copy(
            durationMinutes = clamped,
            remainingSeconds = remain
        )
        metronomeCountdownJob?.cancel()
        if (_metronomeState.value.isPlaying && remain > 0) {
            metronomeCountdownJob = launchMetronomeCountdownJob()
        }
    }

    fun tapMetronomeTempo() {
        val now = SystemClock.elapsedRealtime()
        if (tapTimestamps.isNotEmpty() && now - tapTimestamps.last() > 2200L) {
            tapTimestamps.clear()
        }
        tapTimestamps.addLast(now)
        if (tapTimestamps.size > 5) tapTimestamps.removeFirst()
        if (tapTimestamps.size >= 2) {
            val intervals = tapTimestamps.zipWithNext { a, b -> b - a }
            val avgMs = intervals.average()
            if (avgMs > 0) {
                setMetronomeBpm((60_000.0 / avgMs).toInt().coerceIn(30, 240))
            }
        }
    }

    fun toggleMetronome() {
        if (_metronomeState.value.isPlaying) stopMetronome() else startMetronome()
    }

    private fun startMetronome() {
        metronomeJob?.cancel()
        metronomeCountdownJob?.cancel()
        val cur = _metronomeState.value
        val initialRemain = if (cur.durationMinutes > 0) cur.durationMinutes * 60 else 0
        _metronomeState.value = cur.copy(
            isPlaying = true,
            currentBeat = 0,
            remainingSeconds = initialRemain
        )

        metronomeJob = scope.launch(Dispatchers.Default) {
            val initialUri = cur.soundUri
            if (!initialUri.isNullOrBlank()) {
                MetronomeAudioClipDecoder.preloadClipPair(context, initialUri)
            }
            var beatIdx = 0
            var nextBeatNano = System.nanoTime()
            while (isActive && _metronomeState.value.isPlaying) {
                val state = _metronomeState.value
                val accented = (beatIdx % state.beatsPerBar) == 0
                val uriStr = state.soundUri
                if (!uriStr.isNullOrBlank()) {
                    val cachedPair = MetronomeAudioClipDecoder.getCachedPair(uriStr)
                    if (cachedPair != null) {
                        ToneSynthesizer.playPcmOnce(
                            if (accented) cachedPair.accented else cachedPair.normal,
                            AudioAttributes.USAGE_MEDIA
                        )
                    } else {
                        MetronomeAudioClipDecoder.playShortUriFallback(context, uriStr, accented)
                    }
                } else {
                    val samples = ToneSynthesizer.buildMetronomeBeat(state.soundType, accented)
                    ToneSynthesizer.playPcmOnce(samples, AudioAttributes.USAGE_MEDIA)
                }
                _metronomeState.value = state.copy(currentBeat = (beatIdx % state.beatsPerBar) + 1)

                beatIdx++
                val unitFactor = 4.0 / state.beatUnit.coerceAtLeast(2)
                val intervalNs = (60_000_000_000L * unitFactor / state.bpm.coerceIn(30, 240)).toLong()
                nextBeatNano += intervalNs
                val waitNs = nextBeatNano - System.nanoTime()
                if (waitNs > 0) {
                    delay(waitNs / 1_000_000L)
                } else {
                    nextBeatNano = System.nanoTime()
                }
            }
        }

        if (initialRemain > 0) {
            metronomeCountdownJob = launchMetronomeCountdownJob()
        }
    }

    private fun launchMetronomeCountdownJob(): Job = scope.launch {
        while (isActive && _metronomeState.value.isPlaying) {
            delay(1000L)
            val curState = _metronomeState.value
            if (!curState.isPlaying || curState.durationMinutes == 0) break
            val nextRem = (curState.remainingSeconds - 1).coerceAtLeast(0)
            _metronomeState.value = curState.copy(remainingSeconds = nextRem)
            if (nextRem == 0) {
                stopMetronome()
                voicePlayer.speakAndWait("节拍器定时已结束")
                break
            }
        }
    }

    fun stopMetronome() {
        metronomeJob?.cancel()
        metronomeCountdownJob?.cancel()
        val cur = _metronomeState.value
        _metronomeState.value = cur.copy(
            isPlaying = false,
            currentBeat = 0,
            remainingSeconds = cur.durationMinutes * 60
        )
    }

    fun clear() {
        stopMetronome()
        stopwatchJob?.cancel()
        countdownJob?.cancel()
    }
}
