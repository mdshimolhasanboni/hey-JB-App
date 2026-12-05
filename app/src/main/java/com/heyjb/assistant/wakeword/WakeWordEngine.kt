package com.heyjb.assistant.wakeword

import android.content.Context
import android.speech.SpeechRecognizer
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
import kotlinx.coroutines.launch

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
    val statusNote: String = "Wake standby off"
)

/**
 * Supported foreground/in-app wake-phrase standby engine.
 * Directly listens with SpeechRecognizer partial+final hypotheses while INACTIVE
 * (avoiding AudioRecord/SpeechRecognizer hardware lock conflicts so the start of
 * wake phrases like "Hey JB" is never clipped), and immediately discards any
 * non-matching speech in RAM without displaying, saving, or executing commands.
 */
class WakeWordEngine(
    private val context: Context,
    private val wakePhraseRepository: WakePhraseRepository,
    private val speechRecognizerManager: SpeechRecognizerManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var standbyJob: Job? = null

    @Volatile
    private var isStandbyActive = false

    @Volatile
    private var wakeMatchedThisCycle = false

    private val _status = MutableStateFlow(WakeEngineStatus())
    val status: StateFlow<WakeEngineStatus> = _status.asStateFlow()

    fun startStandby(
        language: AppLanguage,
        onWakePhraseDetected: (WakePhraseEntity) -> Unit
    ) {
        if (isStandbyActive) return

        if (!PermissionUtils.hasMicrophone(context)) {
            _status.value = WakeEngineStatus(
                isRunning = false,
                isAvailable = false,
                statusNote = "Microphone permission needed for wake standby."
            )
            return
        }
        if (!speechRecognizerManager.isRecognitionAvailable()) {
            _status.value = WakeEngineStatus(
                isRunning = false,
                isAvailable = false,
                statusNote = "Speech recognition unavailable on this device. Tap Activate manually."
            )
            return
        }

        isStandbyActive = true
        standbyJob?.cancel()
        standbyJob = scope.launch {
            runStandbyLoop(language, onWakePhraseDetected)
        }
    }

    fun stopStandby() {
        isStandbyActive = false
        standbyJob?.cancel()
        standbyJob = null
        speechRecognizerManager.cancel()
        _status.value = _status.value.copy(
            isRunning = false,
            statusNote = "Wake standby off"
        )
    }

    private suspend fun runStandbyLoop(
        language: AppLanguage,
        onWakePhraseDetected: (WakePhraseEntity) -> Unit
    ) {
        _status.value = WakeEngineStatus(
            isRunning = true,
            isAvailable = true,
            statusNote = "Wake standby listening — say \"Hey JB\", \"আত্তা\", \"Besty\"..."
        )

        var cycleIndex = 0
        var consecutiveHardErrors = 0

        while (isStandbyActive) {
            wakeMatchedThisCycle = false
            var cycleCompleted = false
            var lastErrorCode = 0

            // In AUTO_MIXED, alternate bn-BD (handles Bengali + many English words) and en-US
            // every other cycle? Actually bn-BD handles most, and alternating guarantees crisp
            // recognition for both pure English ("Wake up JB") and pure Bengali ("নাইমা", "আত্তা").
            val localeTag = when (language) {
                AppLanguage.BENGALI -> "bn-BD"
                AppLanguage.ENGLISH -> "en-US"
                AppLanguage.AUTO_MIXED -> if (cycleIndex % 3 == 2) "en-US" else "bn-BD"
            }
            cycleIndex++

            speechRecognizerManager.startListening(
                language = language,
                overrideLocaleTag = localeTag,
                preferShortCommand = true,
                onPartialHypotheses = { partials ->
                    if (!isStandbyActive || wakeMatchedThisCycle) return@startListening
                    scope.launch {
                        val matched = wakePhraseRepository.matchWakePhraseFromHypotheses(partials)
                        if (matched != null && isStandbyActive && !wakeMatchedThisCycle) {
                            wakeMatchedThisCycle = true
                            stopStandby()
                            onWakePhraseDetected(matched)
                            cycleCompleted = true
                        }
                    }
                },
                onFinalHypotheses = { finals ->
                    if (!isStandbyActive || wakeMatchedThisCycle) {
                        cycleCompleted = true
                        return@startListening
                    }
                    scope.launch {
                        val matched = wakePhraseRepository.matchWakePhraseFromHypotheses(finals)
                        if (matched != null && isStandbyActive && !wakeMatchedThisCycle) {
                            wakeMatchedThisCycle = true
                            stopStandby()
                            onWakePhraseDetected(matched)
                        }
                        consecutiveHardErrors = 0
                        cycleCompleted = true
                    }
                },
                onError = { code, msg ->
                    lastErrorCode = code
                    if (code == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        _status.value = WakeEngineStatus(
                            isRunning = false,
                            isAvailable = false,
                            statusNote = msg
                        )
                        isStandbyActive = false
                    }
                    cycleCompleted = true
                }
            )

            // Wait up to 9s per listening cycle
            var waited = 0
            while (isStandbyActive && !cycleCompleted && waited < 9000) {
                delay(120)
                waited += 120
            }

            if (!isStandbyActive || wakeMatchedThisCycle) break

            if (!cycleCompleted) {
                speechRecognizerManager.cancel()
            }

            val backoffMs = when (lastErrorCode) {
                0, SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    consecutiveHardErrors = 0
                    350L
                }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    consecutiveHardErrors++
                    1200L
                }
                else -> {
                    consecutiveHardErrors++
                    (1000L * consecutiveHardErrors.coerceAtMost(4))
                }
            }

            if (consecutiveHardErrors >= 6) {
                _status.value = WakeEngineStatus(
                    isRunning = false,
                    isAvailable = false,
                    statusNote = "Android paused speech standby ($lastErrorCode). Tap Activate or restart standby."
                )
                isStandbyActive = false
                break
            }

            delay(backoffMs)
        }
    }
}
