package com.example.audio

import android.content.Context
import android.content.res.Resources
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

enum class AlarmSoundType(val displayName: String, val description: String) {
    CLASSIC("经典晨钟", "清脆明亮的双音闹钟"),
    CHIME("温润风铃", "柔和空灵的五声和弦"),
    PULSE("电子脉冲", "高节奏感精准提示音"),
    GENTLE("清晨木琴", "渐进式温暖唤醒音效")
}

enum class ReminderAudioMode(val label: String) {
    SOUND_ONLY("铃声"),
    VOICE_ONLY("语音"),
    ALTERNATING("铃声语音交替"),
    NONE("关闭");

    companion object {
        fun fromString(raw: String?, fallbackSpeak: Boolean = false): ReminderAudioMode {
            return entries.firstOrNull { it.name == raw }
                ?: if (fallbackSpeak) ALTERNATING else SOUND_ONLY
        }
    }
}

enum class MetronomeSoundType(val displayName: String) {
    WOODBLOCK("木鱼"),
    MECHANICAL("机械"),
    SYNTH("电子"),
    DRUM("鼓点"),
    COWBELL("牛铃"),
    RIMSHOT("边击"),
    BELL("清铃"),
    KALIMBA("拇指琴")
}

data class SystemAudioEntry(
    val title: String,
    val uriString: String,
    val group: String
)

data class TtsVoiceOption(
    val name: String,
    val label: String,
    val localeLabel: String
)

object SystemRingtoneHelper {
    fun listGroupedRingtones(context: Context): Map<String, List<SystemAudioEntry>> {
        val groups = linkedMapOf<String, MutableList<SystemAudioEntry>>()
        val types = listOf(
            RingtoneManager.TYPE_ALARM to "系统闹钟铃声",
            RingtoneManager.TYPE_NOTIFICATION to "系统提示音效",
            RingtoneManager.TYPE_RINGTONE to "系统来电铃声"
        )
        types.forEach { (type, groupName) ->
            runCatching {
                val manager = RingtoneManager(context).apply { setType(type) }
                val cursor = manager.cursor
                val list = mutableListOf<SystemAudioEntry>()
                while (cursor != null && cursor.moveToNext() && list.size < 18) {
                    val title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX) ?: continue
                    val uri = manager.getRingtoneUri(cursor.position)?.toString() ?: continue
                    list.add(SystemAudioEntry(title = title, uriString = uri, group = groupName))
                }
                if (list.isNotEmpty()) {
                    groups[groupName] = list
                }
            }
        }
        return groups
    }
}

object AppMuteState {
    @Volatile
    var isMuted: Boolean = false
}

object ToneSynthesizer {
    private const val SAMPLE_RATE = 22050

    fun createPcmTone(
        freqHz: Double,
        durationMs: Int,
        volume: Double = 0.75,
        decayRate: Double = 6.0,
        secondHarmonicWeight: Double = 0.15,
        sweepEndFreqHz: Double? = null
    ): ShortArray {
        val count = (SAMPLE_RATE * durationMs / 1000.0).toInt().coerceAtLeast(1)
        val samples = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val progress = i.toDouble() / count
            val currentFreq = if (sweepEndFreqHz != null) {
                freqHz + (sweepEndFreqHz - freqHz) * progress
            } else {
                freqHz
            }
            phase += 2.0 * PI * currentFreq / SAMPLE_RATE
            val attack = (i / (SAMPLE_RATE * 0.003)).coerceAtMost(1.0)
            val env = attack * exp(-decayRate * progress)
            val wave = sin(phase) + secondHarmonicWeight * sin(2.0 * phase)
            val v = (wave * env * volume * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            samples[i] = v.toShort()
        }
        return samples
    }

    fun playPcmOnce(samples: ShortArray, usage: Int = AudioAttributes.USAGE_ALARM) {
        if (AppMuteState.isMuted) return
        val attrs = AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val format = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val bufferBytes = samples.size * 2
        val track = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufferBytes)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(samples, 0, samples.size)
        track.play()
        val durationMs = (samples.size * 1000L) / SAMPLE_RATE + 60L
        Thread {
            try {
                Thread.sleep(durationMs)
                track.stop()
            } catch (_: Throwable) {
            } finally {
                track.release()
            }
        }.start()
    }

    fun createAlarmPattern(soundType: AlarmSoundType): List<Pair<ShortArray, Long>> {
        return when (soundType) {
            AlarmSoundType.CLASSIC -> listOf(
                createPcmTone(880.0, 140, 0.8, 3.5) to 180L,
                createPcmTone(1174.66, 140, 0.85, 3.5) to 180L,
                createPcmTone(880.0, 140, 0.8, 3.5) to 180L,
                createPcmTone(1174.66, 260, 0.9, 2.8) to 460L
            )
            AlarmSoundType.CHIME -> listOf(
                createPcmTone(523.25, 320, 0.65, 4.5, 0.25) to 220L,
                createPcmTone(659.25, 320, 0.65, 4.5, 0.25) to 220L,
                createPcmTone(783.99, 360, 0.7, 4.2, 0.25) to 240L,
                createPcmTone(1046.50, 480, 0.75, 3.5, 0.2) to 520L
            )
            AlarmSoundType.PULSE -> listOf(
                createPcmTone(1320.0, 90, 0.85, 2.0, 0.05) to 130L,
                createPcmTone(1320.0, 90, 0.85, 2.0, 0.05) to 130L,
                createPcmTone(1760.0, 160, 0.9, 2.5, 0.05) to 380L
            )
            AlarmSoundType.GENTLE -> listOf(
                createPcmTone(440.0, 260, 0.55, 5.5, 0.1) to 260L,
                createPcmTone(554.37, 260, 0.60, 5.5, 0.1) to 260L,
                createPcmTone(659.25, 360, 0.65, 4.5, 0.1) to 480L
            )
        }
    }

    private val wheelTickSamples: ShortArray by lazy {
        createPcmTone(
            freqHz = 1480.0,
            durationMs = 11,
            volume = 0.28,
            decayRate = 18.0,
            secondHarmonicWeight = 0.22,
            sweepEndFreqHz = 820.0
        )
    }
    private val lastTickMs = java.util.concurrent.atomic.AtomicLong(0L)

    fun playWheelTick() {
        if (AppMuteState.isMuted) return
        val now = android.os.SystemClock.elapsedRealtime()
        val prev = lastTickMs.get()
        if (now - prev < 28L) return
        if (lastTickMs.compareAndSet(prev, now)) {
            runCatching {
                playPcmOnce(wheelTickSamples, AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            }
        }
    }

    fun buildMetronomeBeat(soundType: MetronomeSoundType, accented: Boolean): ShortArray {
        return when (soundType) {
            MetronomeSoundType.WOODBLOCK -> if (accented) {
                createPcmTone(1080.0, 65, 0.92, 9.0, 0.35)
            } else {
                createPcmTone(760.0, 55, 0.72, 10.0, 0.3)
            }
            MetronomeSoundType.MECHANICAL -> if (accented) {
                createPcmTone(1900.0, 28, 0.95, 14.0, 0.45)
            } else {
                createPcmTone(1350.0, 22, 0.75, 15.0, 0.35)
            }
            MetronomeSoundType.SYNTH -> if (accented) {
                createPcmTone(1318.5, 70, 0.88, 7.0, 0.12)
            } else {
                createPcmTone(880.0, 60, 0.65, 8.0, 0.08)
            }
            MetronomeSoundType.DRUM -> if (accented) {
                createPcmTone(240.0, 95, 0.95, 6.5, 0.25, sweepEndFreqHz = 85.0)
            } else {
                createPcmTone(640.0, 45, 0.72, 11.0, 0.3, sweepEndFreqHz = 420.0)
            }
            MetronomeSoundType.COWBELL -> if (accented) {
                createPcmTone(840.0, 85, 0.90, 6.0, 0.48)
            } else {
                createPcmTone(560.0, 70, 0.72, 7.5, 0.45)
            }
            MetronomeSoundType.RIMSHOT -> if (accented) {
                createPcmTone(1650.0, 32, 0.92, 13.0, 0.55, sweepEndFreqHz = 950.0)
            } else {
                createPcmTone(1120.0, 26, 0.70, 14.0, 0.40, sweepEndFreqHz = 720.0)
            }
            MetronomeSoundType.BELL -> if (accented) {
                createPcmTone(1567.98, 120, 0.85, 5.5, 0.25)
            } else {
                createPcmTone(1046.50, 95, 0.68, 6.5, 0.2)
            }
            MetronomeSoundType.KALIMBA -> if (accented) {
                createPcmTone(783.99, 110, 0.88, 5.2, 0.18)
            } else {
                createPcmTone(523.25, 90, 0.70, 6.0, 0.15)
            }
        }
    }
}

data class MetronomeUriClipPair(
    val accented: ShortArray,
    val normal: ShortArray
)

object MetronomeAudioClipDecoder {
    private const val TARGET_SAMPLE_RATE = 22050
    private const val TARGET_DURATION_MS = 180
    private val clipCache = ConcurrentHashMap<String, MetronomeUriClipPair>()
    private val failedUris = ConcurrentHashMap.newKeySet<String>()
    @Volatile
    private var fallbackPlayer: MediaPlayer? = null
    private val fallbackHandler = Handler(Looper.getMainLooper())
    private var fallbackStopRunnable: Runnable? = null

    fun getCachedPair(uriString: String?): MetronomeUriClipPair? {
        if (uriString.isNullOrBlank()) return null
        return clipCache[uriString]
    }

    fun preloadClipPair(context: Context, uriString: String): MetronomeUriClipPair? {
        if (uriString.isBlank()) return null
        clipCache[uriString]?.let { return it }
        if (uriString in failedUris) return null
        val decoded = decodeFirstSnippet(context, uriString)
        if (decoded == null || decoded.isEmpty()) {
            failedUris.add(uriString)
            return null
        }
        val accented = scaleAndFadeTail(decoded, gain = 0.96f)
        val normal = scaleAndFadeTail(decoded, gain = 0.46f)
        return MetronomeUriClipPair(accented = accented, normal = normal).also {
            clipCache[uriString] = it
        }
    }

    fun playShortUriFallback(context: Context, uriString: String, accented: Boolean) {
        if (AppMuteState.isMuted) return
        fallbackHandler.post {
            fallbackStopRunnable?.let { fallbackHandler.removeCallbacks(it) }
            runCatching {
                fallbackPlayer?.let {
                    if (it.isPlaying) it.stop()
                    it.release()
                }
            }
            fallbackPlayer = null
            runCatching {
                val vol = if (accented) 1.0f else 0.45f
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(context, Uri.parse(uriString))
                    setVolume(vol, vol)
                    prepare()
                    start()
                }
                fallbackPlayer = player
                val stopTask = Runnable {
                    runCatching {
                        if (player.isPlaying) player.stop()
                        player.release()
                    }
                    if (fallbackPlayer === player) fallbackPlayer = null
                }
                fallbackStopRunnable = stopTask
                fallbackHandler.postDelayed(stopTask, 210L)
            }
        }
    }

    private fun scaleAndFadeTail(src: ShortArray, gain: Float): ShortArray {
        val out = ShortArray(src.size)
        val fadeSamples = (TARGET_SAMPLE_RATE * 20 / 1000).coerceAtMost(src.size / 3).coerceAtLeast(1)
        val fadeStart = src.size - fadeSamples
        for (i in src.indices) {
            val env = if (i >= fadeStart) {
                ((src.size - i).toFloat() / fadeSamples.toFloat()).coerceIn(0f, 1f)
            } else 1f
            out[i] = (src[i] * gain * env).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return out
    }

    private fun decodeFirstSnippet(context: Context, uriString: String): ShortArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(context, Uri.parse(uriString), null)
            var audioTrackIdx = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIdx = i
                    inputFormat = fmt
                    break
                }
            }
            if (audioTrackIdx < 0 || inputFormat == null) return null
            extractor.selectTrack(audioTrackIdx)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return null
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            var sourceSampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44100
            var sourceChannels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else 1

            val targetSourceSamples = (sourceSampleRate * TARGET_DURATION_MS / 1000).coerceAtLeast(256)
            val monoBuffer = ArrayList<Short>(targetSourceSamples)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var loops = 0

            while (!outputDone && monoBuffer.size < targetSourceSamples && loops < 120) {
                loops++
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(8000L)
                    if (inIdx >= 0) {
                        val buf = codec.getInputBuffer(inIdx)
                        if (buf != null) {
                            val sampleSize = extractor.readSampleData(buf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 8000L)
                when {
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val chunk = ShortArray(shortBuf.remaining())
                            shortBuf.get(chunk)
                            var i = 0
                            while (i + sourceChannels - 1 < chunk.size && monoBuffer.size < targetSourceSamples) {
                                var sum = 0
                                for (c in 0 until sourceChannels) {
                                    sum += chunk[i + c]
                                }
                                monoBuffer.add((sum / sourceChannels).toShort())
                                i += sourceChannels
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sourceSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            sourceChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                    }
                }
            }
            if (monoBuffer.isEmpty()) return null
            var firstNonSilent = 0
            val silenceThreshold = 320
            while (firstNonSilent < monoBuffer.size - 64 && abs(monoBuffer[firstNonSilent].toInt()) < silenceThreshold) {
                firstNonSilent++
            }
            val trimmedSize = monoBuffer.size - firstNonSilent
            if (trimmedSize < 64) return null
            val trimmed = ShortArray(trimmedSize) { idx -> monoBuffer[firstNonSilent + idx] }
            val resampled = resampleLinear(trimmed, sourceSampleRate, TARGET_SAMPLE_RATE)
            val targetLen = (TARGET_SAMPLE_RATE * TARGET_DURATION_MS / 1000).coerceAtMost(resampled.size)
            val sliced = resampled.copyOf(targetLen)
            val peak = sliced.maxOfOrNull { abs(it.toInt()) } ?: 0
            if (peak < 100) return null
            val normFactor = (Short.MAX_VALUE * 0.88f) / peak.toFloat()
            ShortArray(sliced.size) { idx ->
                (sliced[idx] * normFactor).roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun resampleLinear(input: ShortArray, fromRate: Int, toRate: Int): ShortArray {
        if (input.isEmpty() || fromRate <= 0 || fromRate == toRate) return input
        val outLen = ((input.size.toLong() * toRate) / fromRate).toInt().coerceAtLeast(1)
        val ratio = fromRate.toDouble() / toRate.toDouble()
        return ShortArray(outLen) { i ->
            val pos = i * ratio
            val idx = pos.toInt().coerceIn(0, input.lastIndex)
            val next = (idx + 1).coerceAtMost(input.lastIndex)
            val frac = pos - idx
            val sample = input[idx] * (1.0 - frac) + input[next] * frac
            sample.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }
}

class VoiceAlertPlayer(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsInitStarted = false
    private var isReady = false
    private val readyDeferred = CompletableDeferred<Boolean>()
    private val pendingUtterances = mutableMapOf<String, CompletableDeferred<Unit>>()
    private var preferredVoiceName: String = ""
    private var activeMediaPlayer: MediaPlayer? = null
    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    init {
        mainHandler.postDelayed({ ensureTtsInitialized() }, 350L)
    }

    private fun ensureTtsInitialized() {
        if (ttsInitStarted) return
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { ensureTtsInitialized() }
            return
        }
        if (ttsInitStarted) return
        ttsInitStarted = true
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val sysLocale = Resources.getSystem().configuration.locales[0] ?: Locale.getDefault()
                val res = tts?.setLanguage(sysLocale)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.setLanguage(Locale.SIMPLIFIED_CHINESE)
                }
                tts?.setSpeechRate(1.0f)
                if (preferredVoiceName.isNotBlank()) {
                    applyVoiceInternal(preferredVoiceName)
                }
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        utteranceId?.let { pendingUtterances.remove(it)?.complete(Unit) }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        utteranceId?.let { pendingUtterances.remove(it)?.complete(Unit) }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        utteranceId?.let { pendingUtterances.remove(it)?.complete(Unit) }
                    }
                })
                isReady = true
                readyDeferred.complete(true)
            } else {
                isReady = false
                readyDeferred.complete(false)
            }
        }
    }

    fun isTtsAvailable(): Boolean = isReady

    fun setVoiceByName(voiceName: String) {
        preferredVoiceName = voiceName
        if (isReady && voiceName.isNotBlank()) {
            applyVoiceInternal(voiceName)
        }
    }

    private fun applyVoiceInternal(voiceName: String) {
        runCatching {
            val match = tts?.voices?.firstOrNull { it.name == voiceName }
            if (match != null) {
                tts?.voice = match
            }
        }
    }

    fun getAvailableVoices(): List<TtsVoiceOption> {
        ensureTtsInitialized()
        val rawVoices: Set<Voice> = runCatching { tts?.voices }.getOrNull() ?: return emptyList()
        val sysLocale = Resources.getSystem().configuration.locales[0] ?: Locale.getDefault()
        val sysLang = sysLocale.language.ifBlank { Locale.getDefault().language }.ifBlank { "zh" }
        val sorted = rawVoices
            .filter { !it.isNetworkConnectionRequired && it.locale.language.equals(sysLang, ignoreCase = true) }
            .sortedWith(
                compareByDescending<Voice> { it.quality }
                    .thenBy { it.name }
            )
            .take(18)

        return sorted.mapIndexed { idx, v ->
            val langTag = v.locale.displayName.ifBlank { v.locale.toLanguageTag() }
            val qualityLabel = if (v.quality >= Voice.QUALITY_HIGH) "高清" else "标准"
            val shortName = v.name.substringAfterLast("-").take(14)
            TtsVoiceOption(
                name = v.name,
                label = "音色 ${idx + 1} ($qualityLabel · $shortName)",
                localeLabel = langTag
            )
        }
    }

    suspend fun speakAndWait(
        text: String,
        timeoutMs: Long = 10000L,
        usage: Int = AudioAttributes.USAGE_ALARM
    ) {
        if (AppMuteState.isMuted) return
        ensureTtsInitialized()
        val available = withTimeoutOrNull(2500L) { readyDeferred.await() } ?: isReady
        if (!available || text.isBlank()) return
        val id = UUID.randomUUID().toString()
        val done = CompletableDeferred<Unit>()
        pendingUtterances[id] = done
        val attrs = AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        tts?.setAudioAttributes(attrs)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        withTimeoutOrNull(timeoutMs) { done.await() }
        pendingUtterances.remove(id)
    }

    suspend fun speakSegmentsWithPause(
        segments: List<String>,
        pauseMs: Long = 520L,
        usage: Int = AudioAttributes.USAGE_MEDIA
    ) {
        if (AppMuteState.isMuted) return
        val cleanSegments = segments.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanSegments.isEmpty()) return
        ensureTtsInitialized()
        val available = withTimeoutOrNull(2500L) { readyDeferred.await() } ?: isReady
        if (!available) return

        _isSpeaking.value = true
        try {
            cleanSegments.forEachIndexed { idx, segment ->
                if (!currentCoroutineContext().isActive) return
                speakAndWait(segment, timeoutMs = 15000L, usage = usage)
                if (!currentCoroutineContext().isActive) return
                if (idx < cleanSegments.lastIndex && pauseMs > 0L) {
                    delay(pauseMs)
                }
            }
        } finally {
            _isSpeaking.value = false
        }
    }

    fun startReminderPlayback(
        scope: CoroutineScope,
        soundType: AlarmSoundType,
        soundUri: String?,
        voiceText: String?,
        audioMode: ReminderAudioMode,
        repeatCount: Int,
        usage: Int,
        onCompleted: () -> Unit = {}
    ): Job {
        val pattern = ToneSynthesizer.createAlarmPattern(soundType)
        val maxCycles = if (repeatCount <= 0) Int.MAX_VALUE else repeatCount
        val maxDurationMs = if (usage == AudioAttributes.USAGE_ALARM) 180_000L else 60_000L

        return scope.launch(Dispatchers.Default) {
            if (AppMuteState.isMuted || audioMode == ReminderAudioMode.NONE) {
                delay(1500L)
                if (isActive) onCompleted()
                return@launch
            }
            val startTime = System.currentTimeMillis()
            var cycle = 0
            while (isActive && cycle < maxCycles && System.currentTimeMillis() - startTime < maxDurationMs) {
                val playSound = audioMode == ReminderAudioMode.SOUND_ONLY || audioMode == ReminderAudioMode.ALTERNATING
                val playVoice = (audioMode == ReminderAudioMode.VOICE_ONLY || audioMode == ReminderAudioMode.ALTERNATING) &&
                    !voiceText.isNullOrBlank()

                if (playSound) {
                    if (!soundUri.isNullOrBlank()) {
                        val playedUri = playUriSnippet(soundUri, durationMs = 3200L, usage = usage)
                        if (!playedUri) {
                            playPatternOnce(pattern, usage) { isActive }
                        }
                    } else {
                        playPatternOnce(pattern, usage) { isActive }
                    }
                }

                if (!isActive) break

                if (playVoice && voiceText != null) {
                    if (playSound) delay(220L)
                    if (!isActive) break
                    speakAndWait(voiceText, usage = usage)
                }

                cycle++
                if (cycle < maxCycles && isActive) {
                    delay(450L)
                }
            }
            if (isActive) {
                onCompleted()
            }
        }
    }

    private suspend fun playPatternOnce(
        pattern: List<Pair<ShortArray, Long>>,
        usage: Int,
        isStillActive: () -> Boolean
    ) {
        for ((samples, stepDelay) in pattern) {
            if (!isStillActive()) return
            ToneSynthesizer.playPcmOnce(samples, usage)
            delay(stepDelay)
        }
    }

    suspend fun playSnippetOnce(
        soundType: AlarmSoundType,
        soundUri: String?,
        usage: Int = AudioAttributes.USAGE_NOTIFICATION
    ) {
        if (AppMuteState.isMuted) return
        if (!soundUri.isNullOrBlank()) {
            val ok = playUriSnippet(soundUri, durationMs = 2800L, usage = usage)
            if (ok) return
        }
        val pattern = ToneSynthesizer.createAlarmPattern(soundType)
        for ((samples, stepDelay) in pattern) {
            ToneSynthesizer.playPcmOnce(samples, usage)
            delay(stepDelay)
        }
    }

    private suspend fun playUriSnippet(
        uriStr: String,
        durationMs: Long,
        usage: Int = AudioAttributes.USAGE_ALARM
    ): Boolean {
        return try {
            stopActiveMediaPlayer()
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(usage)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(appContext, Uri.parse(uriStr))
                isLooping = true
                prepare()
                start()
            }
            activeMediaPlayer = player
            delay(durationMs)
            stopActiveMediaPlayer()
            true
        } catch (_: Throwable) {
            stopActiveMediaPlayer()
            false
        }
    }

    private fun stopActiveMediaPlayer() {
        runCatching {
            activeMediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        activeMediaPlayer = null
    }

    fun stopSpeaking() {
        _isSpeaking.value = false
        stopActiveMediaPlayer()
        runCatching { tts?.stop() }
        pendingUtterances.values.forEach { it.complete(Unit) }
        pendingUtterances.clear()
    }

    fun release() {
        stopSpeaking()
        runCatching { tts?.shutdown() }
        tts = null
    }
}

