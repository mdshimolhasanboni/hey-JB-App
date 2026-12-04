package com.heyjb.assistant.wakeword

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.heyjb.assistant.data.repository.WakePhraseRepository
import com.heyjb.assistant.database.entity.WakePhraseEntity
import com.heyjb.assistant.domain.model.AppLanguage
import com.heyjb.assistant.speech.SpeechRecognizerManager
import com.heyjb.assistant.utils.LanguageUtils
import com.heyjb.assistant.utils.PermissionUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

object DeactivationCommandMatcher {

    private val exactOrSubstringPhrases = listOf(
        "jb তোমার কাজ শেষ",
        "তোমার কাজ শেষ",
        "কাজ শেষ",
        "এখন ঘুমাও",
        "ঘুমাও",
        "বন্ধ হও",
        "নিষ্ক্রিয় হও",
        "চুপ কর",
        "that's enough",
        "thats enough",
        "go to sleep",
        "stop listening",
        "deactivate yourself",
        "deactivate",
        "sleep now",
        "turn off",
        "you can sleep",
        "goodbye jb"
    )

    fun isDeactivationCommand(spokenText: String): Boolean {
        val normalized = LanguageUtils.normalizeForMatch(spokenText)
        if (normalized.isBlank()) return false
        return exactOrSubstringPhrases.any { phrase ->
            val normPhrase = LanguageUtils.normalizeForMatch(phrase)
            normalized == normPhrase ||
                (normalized.split(" ").size <= 6 && normalized.contains(normPhrase))
        }
    }
}

data class WakeEngineStatus(
    val isRunning: Boolean = false,
    val isAvailable: Boolean = true,
    val statusNote: String = "Standby inactive"
)

/**
 * Supported foreground-only wake-phrase detection engine.
 * Monitors microphone RMS energy in RAM (discarding samples immediately without recording files)
 * and runs a short SpeechRecognizer check when voice energy crosses threshold.
 */
class WakeWordEngine(
    private val context: Context,
    private val wakePhraseRepository: WakePhraseRepository,
    private val speechRecognizerManager: SpeechRecognizerManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null

    @Volatile
    private var isCheckingSpeech = false

    private val _status = MutableStateFlow(WakeEngineStatus())
    val status: StateFlow<WakeEngineStatus> = _status.asStateFlow()

    fun startStandby(
        language: AppLanguage,
        onWakePhraseDetected: (WakePhraseEntity) -> Unit
    ) {
        if (monitorJob?.isActive == true) return

        if (!PermissionUtils.hasMicrophone(context)) {
            _status.value = WakeEngineStatus(
                isRunning = false,
                isAvailable = false,
                statusNote = "Microphone permission needed for wake-phrase detection."
            )
            return
        }
        if (!speechRecognizerManager.isRecognitionAvailable()) {
            _status.value = WakeEngineStatus(
                isRunning = false,
                isAvailable = false,
                statusNote = "Speech recognition service unavailable on device. Use manual Activate button."
            )
            return
        }

        monitorJob = scope.launch {
            runVadLoop(language, onWakePhraseDetected)
        }
    }

    fun stopStandby() {
        monitorJob?.cancel()
        monitorJob = null
        isCheckingSpeech = false
        _status.value = _status.value.copy(
            isRunning = false,
            statusNote = "Wake detection stopped"
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun runVadLoop(
        language: AppLanguage,
        onWakePhraseDetected: (WakePhraseEntity) -> Unit
    ) {
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            _status.value = WakeEngineStatus(
                isRunning = false,
                isAvailable = false,
                statusNote = "Audio hardware unavailable for standby wake detection. Use manual Activate."
            )
            return
        }

        var audioRecord: AudioRecord? = null
        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
            if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
                _status.value = WakeEngineStatus(
                    isRunning = false,
                    isAvailable = false,
                    statusNote = "Could not initialize microphone in standby. Use manual Activate."
                )
                return
            }

            audioRecord.startRecording()
            _status.value = WakeEngineStatus(
                isRunning = true,
                isAvailable = true,
                statusNote = "Foreground wake standby active"
            )

            val buffer = ShortArray(minBuf / 2)
            var lastTriggerMs = 0L

            while (coroutineContextSafe(monitorJob)) {
                if (isCheckingSpeech) {
                    delay(150)
                    continue
                }
                val read = audioRecord.read(buffer, 0, buffer.size)
                if (read > 0) {
                    val rms = computeRms(buffer, read)
                    val now = System.currentTimeMillis()
                    if (rms > 1100.0 && now - lastTriggerMs > 2800L) {
                        lastTriggerMs = now
                        isCheckingSpeech = true
                        runCatching { audioRecord.stop() }
                        runWakeCheckBurst(language, onWakePhraseDetected)
                        delay(400)
                        if (coroutineContextSafe(monitorJob)) {
                            runCatching { audioRecord.startRecording() }
                        }
                    }
                } else {
                    delay(80)
                }
            }
        } catch (_: SecurityException) {
            _status.value = WakeEngineStatus(
                isRunning = false,
                isAvailable = false,
                statusNote = "Android OS restricted background microphone access. Tap Activate manually."
            )
        } catch (e: Exception) {
            _status.value = WakeEngineStatus(
                isRunning = false,
                isAvailable = false,
                statusNote = "Wake standby paused: ${e.localizedMessage ?: "Audio error"}"
            )
        } finally {
            runCatching { audioRecord?.stop() }
            runCatching { audioRecord?.release() }
        }
    }

    private suspend fun runWakeCheckBurst(
        language: AppLanguage,
        onWakePhraseDetected: (WakePhraseEntity) -> Unit
    ) {
        var finished = false
        speechRecognizerManager.startListening(
            language = language,
            preferShortCommand = true,
            onFinalResult = { text ->
                scope.launch {
                    val matched = wakePhraseRepository.matchWakePhrase(text)
                    if (matched != null) {
                        stopStandby()
                        onWakePhraseDetected(matched)
                    }
                    isCheckingSpeech = false
                    finished = true
                }
            },
            onError = {
                isCheckingSpeech = false
                finished = true
            }
        )
        // Safety timeout so VAD loop never stalls
        var waited = 0
        while (!finished && waited < 4500 && isCheckingSpeech) {
            delay(150)
            waited += 150
        }
        if (isCheckingSpeech) {
            speechRecognizerManager.cancel()
            isCheckingSpeech = false
        }
    }

    private fun computeRms(samples: ShortArray, count: Int): Double {
        var sum = 0.0
        for (i in 0 until count) {
            val s = samples[i].toDouble()
            sum += s * s
        }
        return sqrt(sum / count.coerceAtLeast(1))
    }

    private fun coroutineContextSafe(job: Job?): Boolean = job?.isActive == true
}
