package com.heyjb.assistant.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.heyjb.assistant.domain.model.AppLanguage
import com.heyjb.assistant.utils.LanguageUtils
import com.heyjb.assistant.utils.PermissionUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SpeechRecognitionState(
    val isAvailable: Boolean = true,
    val isListening: Boolean = false,
    val partialText: String = "",
    val rmsLevel: Float = 0f,
    val lastError: String? = null
)

class SpeechRecognizerManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var recognizer: SpeechRecognizer? = null

    private val _state = MutableStateFlow(
        SpeechRecognitionState(isAvailable = SpeechRecognizer.isRecognitionAvailable(context))
    )
    val state: StateFlow<SpeechRecognitionState> = _state.asStateFlow()

    fun isRecognitionAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(
        language: AppLanguage,
        overrideLocaleTag: String? = null,
        preferShortCommand: Boolean = false,
        onPartialHypotheses: ((List<String>) -> Unit)? = null,
        onFinalHypotheses: (List<String>) -> Unit,
        onError: (code: Int, message: String) -> Unit
    ) {
        scope.launch {
            if (!PermissionUtils.hasMicrophone(context)) {
                val msg = "Microphone permission is required for voice input."
                _state.value = _state.value.copy(isListening = false, lastError = msg)
                onError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS, msg)
                return@launch
            }
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                val msg = "Speech recognition service is unavailable on this device."
                _state.value = _state.value.copy(isAvailable = false, isListening = false, lastError = msg)
                onError(SpeechRecognizer.ERROR_CLIENT, msg)
                return@launch
            }

            destroyRecognizerInternal()
            val sr = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer = sr

            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.value = _state.value.copy(
                        isListening = true,
                        partialText = "",
                        lastError = null
                    )
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    _state.value = _state.value.copy(rmsLevel = normalized)
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    _state.value = _state.value.copy(isListening = false, rmsLevel = 0f)
                }

                override fun onError(error: Int) {
                    val msg = mapError(error)
                    _state.value = _state.value.copy(
                        isListening = false,
                        rmsLevel = 0f,
                        lastError = msg
                    )
                    onError(error, msg)
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.map { it.trim() }
                        ?.filter { it.isNotEmpty() }
                        .orEmpty()
                    val best = matches.firstOrNull().orEmpty()
                    _state.value = _state.value.copy(
                        isListening = false,
                        partialText = best,
                        rmsLevel = 0f,
                        lastError = null
                    )
                    if (matches.isNotEmpty()) {
                        onFinalHypotheses(matches)
                    } else {
                        onError(SpeechRecognizer.ERROR_NO_MATCH, "কিছু শুনতে পাইনি — আবার বলুন।")
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partials = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.map { it.trim() }
                        ?.filter { it.isNotEmpty() }
                        .orEmpty()
                    val best = partials.firstOrNull().orEmpty()
                    if (best.isNotBlank()) {
                        _state.value = _state.value.copy(partialText = best)
                        onPartialHypotheses?.invoke(partials)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val localeTag = overrideLocaleTag ?: LanguageUtils.resolveSpeechLocale(language)
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                if (preferShortCommand) {
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
                } else {
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
                }
            }

            runCatching {
                sr.startListening(intent)
            }.onFailure { err ->
                val msg = "Unable to start speech recognition: ${err.localizedMessage ?: "Error"}"
                _state.value = _state.value.copy(isListening = false, lastError = msg)
                onError(SpeechRecognizer.ERROR_CLIENT, msg)
            }
        }
    }

    fun stopListening() {
        scope.launch {
            runCatching { recognizer?.stopListening() }
            _state.value = _state.value.copy(isListening = false, rmsLevel = 0f)
        }
    }

    fun cancel() {
        scope.launch {
            destroyRecognizerInternal()
            _state.value = _state.value.copy(isListening = false, rmsLevel = 0f, partialText = "")
        }
    }

    private fun destroyRecognizerInternal() {
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
    }

    private fun mapError(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error. Check if another app is using the microphone."
        SpeechRecognizer.ERROR_CLIENT -> "Speech client stopped."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission was denied."
        SpeechRecognizer.ERROR_NETWORK -> "Speech recognition network error. Check connection or offline speech pack."
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech recognition timed out."
        SpeechRecognizer.ERROR_NO_MATCH -> "কিছু শুনতে বা বুঝতে পারিনি — আবার বলুন।"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy. Retrying shortly."
        SpeechRecognizer.ERROR_SERVER -> "Speech recognition server error."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "কোনো কথা শোনা যায়নি — আবার চেষ্টা করুন।"
        else -> "Speech recognition error (code $code)."
    }
}
