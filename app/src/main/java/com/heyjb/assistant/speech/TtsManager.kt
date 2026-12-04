package com.heyjb.assistant.speech

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.heyjb.assistant.domain.model.AppLanguage
import com.heyjb.assistant.domain.model.VoiceSettings
import com.heyjb.assistant.utils.LanguageUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

data class InstalledVoiceInfo(
    val name: String,
    val localeTag: String,
    val displayLabel: String,
    val likelyFemale: Boolean,
    val requiresNetwork: Boolean
)

class TtsManager(context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tts: TextToSpeech? = null
    private var isInitialized = false

    private val _isAvailable = MutableStateFlow(true)
    val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<InstalledVoiceInfo>>(emptyList())
    val availableVoices: StateFlow<List<InstalledVoiceInfo>> = _availableVoices.asStateFlow()

    private val _bengaliFemaleVoiceAvailable = MutableStateFlow(false)
    val bengaliFemaleVoiceAvailable: StateFlow<Boolean> = _bengaliFemaleVoiceAvailable.asStateFlow()

    private val _bengaliAnyVoiceAvailable = MutableStateFlow(false)
    val bengaliAnyVoiceAvailable: StateFlow<Boolean> = _bengaliAnyVoiceAvailable.asStateFlow()

    private var currentChunks: List<String> = emptyList()
    private var currentChunkIndex: Int = 0
    private var activeVoiceSettings: VoiceSettings = VoiceSettings()
    private var activeLanguage: AppLanguage = AppLanguage.AUTO_MIXED
    private var activeOnComplete: (() -> Unit)? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isInitialized = true
                _isAvailable.value = true
                refreshVoices()
                attachListener()
            } else {
                isInitialized = false
                _isAvailable.value = false
            }
        }
    }

    private fun attachListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _isSpeaking.value = true
                _isPaused.value = false
            }

            override fun onDone(utteranceId: String?) {
                scope.launch {
                    if (_isPaused.value) return@launch
                    currentChunkIndex++
                    if (currentChunkIndex < currentChunks.size) {
                        speakCurrentChunk()
                    } else {
                        _isSpeaking.value = false
                        val cb = activeOnComplete
                        activeOnComplete = null
                        cb?.invoke()
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                scope.launch {
                    _isSpeaking.value = false
                    _isPaused.value = false
                    val cb = activeOnComplete
                    activeOnComplete = null
                    cb?.invoke()
                }
            }
        })
    }

    fun refreshVoices() {
        val engine = tts ?: return
        val voices = runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        val mapped = voices
            .filter { it.locale != null }
            .sortedWith(
                compareBy<Voice>(
                    { !(it.locale.language == "bn" || it.locale.language == "en") },
                    { it.locale.toLanguageTag() },
                    { !isLikelyFemaleVoice(it) }
                )
            )
            .map { v ->
                val female = isLikelyFemaleVoice(v)
                val tag = v.locale.toLanguageTag()
                val label = buildString {
                    append(v.locale.displayName)
                    if (female) append(" • Female")
                    append(" (${v.name.takeLast(14)})")
                }
                InstalledVoiceInfo(
                    name = v.name,
                    localeTag = tag,
                    displayLabel = label,
                    likelyFemale = female,
                    requiresNetwork = v.isNetworkConnectionRequired
                )
            }
        _availableVoices.value = mapped
        _bengaliAnyVoiceAvailable.value = voices.any { it.locale?.language == "bn" }
        _bengaliFemaleVoiceAvailable.value = voices.any {
            it.locale?.language == "bn" && isLikelyFemaleVoice(it)
        }
    }

    fun speak(
        text: String,
        voiceSettings: VoiceSettings,
        language: AppLanguage,
        onComplete: (() -> Unit)? = null
    ) {
        if (!voiceSettings.spokenRepliesEnabled || !isInitialized || text.isBlank()) {
            onComplete?.invoke()
            return
        }

        val cleanText = text
            .replace(Regex("[*#`~]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleanText.isBlank()) {
            onComplete?.invoke()
            return
        }

        activeVoiceSettings = voiceSettings
        activeLanguage = language
        activeOnComplete = onComplete
        _isPaused.value = false

        currentChunks = cleanText
            .split(Regex("(?<=[.!?।\\n])\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf(cleanText) }
        currentChunkIndex = 0

        speakCurrentChunk()
    }

    private fun speakCurrentChunk() {
        val engine = tts ?: return
        if (!isInitialized || currentChunkIndex >= currentChunks.size) {
            _isSpeaking.value = false
            activeOnComplete?.invoke()
            activeOnComplete = null
            return
        }

        val chunk = currentChunks[currentChunkIndex]
        val targetLocale = LanguageUtils.resolveTtsLocale(chunk, activeLanguage)
        applyBestVoice(engine, targetLocale, activeVoiceSettings)
        engine.setSpeechRate(activeVoiceSettings.speechRate.coerceIn(0.5f, 2.0f))
        engine.setPitch(activeVoiceSettings.speechPitch.coerceIn(0.5f, 2.0f))

        val params = Bundle()
        engine.speak(chunk, TextToSpeech.QUEUE_FLUSH, params, "heyjb_${UUID.randomUUID()}")
    }

    private fun applyBestVoice(engine: TextToSpeech, targetLocale: Locale, settings: VoiceSettings) {
        val voices = runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())

        // 1. User manually picked a specific installed voice
        if (settings.selectedVoiceName.isNotBlank()) {
            val picked = voices.firstOrNull { it.name == settings.selectedVoiceName }
            if (picked != null && picked.locale.language == targetLocale.language) {
                engine.voice = picked
                return
            }
        }

        // 2. Auto-select female voice for the target language when preferred
        val langVoices = voices.filter { it.locale?.language == targetLocale.language }
        if (langVoices.isNotEmpty()) {
            val ranked = langVoices.sortedByDescending { scoreVoice(it, targetLocale, settings.preferFemaleVoice) }
            engine.voice = ranked.first()
            return
        }

        // 3. Fallback to language setting (or English if Bengali TTS pack is absent)
        val result = engine.setLanguage(targetLocale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            val englishVoices = voices.filter { it.locale?.language == "en" }
            if (englishVoices.isNotEmpty()) {
                engine.voice = englishVoices.maxByOrNull {
                    scoreVoice(it, Locale.US, settings.preferFemaleVoice)
                }
            } else {
                engine.setLanguage(Locale.US)
            }
        }
    }

    private fun scoreVoice(voice: Voice, targetLocale: Locale, preferFemale: Boolean): Int {
        var score = 0
        if (voice.locale?.country.equals(targetLocale.country, ignoreCase = true)) score += 20
        if (!voice.isNetworkConnectionRequired) score += 10
        val female = isLikelyFemaleVoice(voice)
        val male = isLikelyMaleVoice(voice)
        if (preferFemale) {
            if (female) score += 50
            if (male) score -= 40
        }
        return score
    }

    private fun isLikelyFemaleVoice(voice: Voice): Boolean {
        val name = voice.name.lowercase(Locale.ROOT)
        val features = voice.features?.joinToString(" ")?.lowercase(Locale.ROOT).orEmpty()
        return name.contains("female") ||
            features.contains("female") ||
            name.contains("-f-") ||
            name.contains("sfg") ||
            name.contains("tpf") ||
            name.contains("bnf") ||
            name.contains("x-ban") ||
            name.contains("wavenet-a") ||
            name.contains("wavenet-c") ||
            name.contains("wavenet-e") ||
            name.contains("wavenet-f")
    }

    private fun isLikelyMaleVoice(voice: Voice): Boolean {
        val name = voice.name.lowercase(Locale.ROOT)
        val features = voice.features?.joinToString(" ")?.lowercase(Locale.ROOT).orEmpty()
        return name.contains("male") && !name.contains("female") ||
            features.contains("male") && !features.contains("female") ||
            name.contains("-m-") ||
            name.contains("iom") ||
            name.contains("sfb")
    }

    fun pause() {
        if (_isSpeaking.value && !_isPaused.value) {
            _isPaused.value = true
            _isSpeaking.value = false
            tts?.stop()
        }
    }

    fun resume() {
        if (_isPaused.value && currentChunkIndex < currentChunks.size) {
            _isPaused.value = false
            speakCurrentChunk()
        }
    }

    fun stop() {
        _isPaused.value = false
        _isSpeaking.value = false
        currentChunks = emptyList()
        currentChunkIndex = 0
        activeOnComplete = null
        tts?.stop()
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
    }
}
