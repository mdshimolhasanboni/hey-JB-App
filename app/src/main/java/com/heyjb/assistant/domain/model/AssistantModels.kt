package com.heyjb.assistant.domain.model

enum class AssistantVisualState {
    INACTIVE,
    IDLE,
    LISTENING,
    PROCESSING,
    SPEAKING,
    ERROR
}

enum class AssistantOperatingMode {
    INACTIVE,
    ACTIVE
}

enum class AppThemeMode(val label: String) {
    MIDNIGHT_NAVY("Midnight Navy"),
    OBSIDIAN_CYBER("Obsidian Black"),
    DEEP_AURORA("Deep Aurora")
}

enum class AiProviderType(
    val displayName: String,
    val defaultModel: String,
    val availableModels: List<String>,
    val defaultBaseUrl: String,
    val supportsVision: Boolean
) {
    GEMINI(
        displayName = "Google Gemini",
        defaultModel = "gemini-3.5-flash-lite",
        availableModels = listOf(
            "gemini-3.5-flash-lite",
            "gemini-3.6-flash",
            "gemini-3.8-flash"
        ),
        defaultBaseUrl = "https://generativelanguage.googleapis.com",
        supportsVision = true
    ),
    OPENAI(
        displayName = "OpenAI ChatGPT",
        defaultModel = "gpt-4o-mini",
        availableModels = listOf(
            "gpt-4o-mini",
            "gpt-4o",
            "gpt-4.1-mini"
        ),
        defaultBaseUrl = "https://api.openai.com/v1",
        supportsVision = true
    ),
    DEEPSEEK(
        displayName = "DeepSeek AI",
        defaultModel = "deepseek-chat",
        availableModels = listOf(
            "deepseek-chat",
            "deepseek-reasoner"
        ),
        defaultBaseUrl = "https://api.deepseek.com/v1",
        supportsVision = false
    ),
    CUSTOM_OPENAI(
        displayName = "Custom Compatible API",
        defaultModel = "llama-3.3-70b-versatile",
        availableModels = listOf(
            "llama-3.3-70b-versatile",
            "qwen-2.5-32b",
            "custom-model"
        ),
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        supportsVision = false
    )
}

enum class PersonalityPreset(
    val label: String,
    val systemPrompt: String
) {
    FRIENDLY(
        label = "Friendly",
        systemPrompt = "You are warm, friendly, helpful, and conversational. Understand Bengali, English, and Bangla-English mixed sentences naturally."
    ),
    PROFESSIONAL(
        label = "Professional",
        systemPrompt = "You are concise, polite, accurate, and executive-ready. Respect the user's time and respond clearly."
    ),
    SIMPLE(
        label = "Simple",
        systemPrompt = "Explain things in very simple, everyday words so anyone can understand immediately."
    ),
    DETAILED(
        label = "Detailed",
        systemPrompt = "Give thorough, well-structured, step-by-step explanations with helpful examples."
    ),
    CUSTOM(
        label = "Custom",
        systemPrompt = ""
    )
}

enum class AppLanguage(val label: String, val code: String) {
    AUTO_MIXED("Auto (বাংলা + English)", "auto"),
    BENGALI("বাংলা (Bengali)", "bn"),
    ENGLISH("English", "en")
}

enum class ResponseStyle(val label: String, val instruction: String) {
    SHORT("Short & Crisp", "Keep responses brief (1-3 sentences unless asked for more)."),
    BALANCED("Balanced", "Keep responses natural and moderately detailed."),
    DETAILED("Detailed", "Provide comprehensive explanations when helpful.")
}

enum class BubbleAppearance(val label: String) {
    ORB_GLOW("Neon Orb"),
    MINIMAL_RING("Minimal Pulse Ring"),
    COMPACT_PILL("Compact Pill")
}

enum class WakeEngineMode(val label: String, val description: String) {
    MANUAL_ONLY(
        "Manual Activation Only",
        "No background microphone access. Tap Activate or Microphone whenever you want Hey JB."
    ),
    VAD_FOREGROUND(
        "Foreground Wake Standby (VAD + SpeechRecognizer)",
        "Runs inside an explicit Android microphone foreground service with persistent notification. Detects speech energy and checks short bursts only for enabled wake phrases."
    )
}

data class VoiceSettings(
    val preferFemaleVoice: Boolean = true,
    val selectedVoiceName: String = "",
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 1.08f,
    val spokenRepliesEnabled: Boolean = true
)

data class BubbleSettings(
    val enabled: Boolean = true,
    val appearance: BubbleAppearance = BubbleAppearance.ORB_GLOW
)

data class ProviderCredentialStatus(
    val provider: AiProviderType,
    val hasApiKey: Boolean,
    val maskedKey: String,
    val selectedModel: String,
    val customBaseUrl: String
)

data class ContactSearchResult(
    val id: String,
    val displayName: String,
    val phoneNumber: String
)

enum class MessagingPlatform(val label: String) {
    WHATSAPP("WhatsApp"),
    MESSENGER("Messenger")
}

data class PendingMessageDraft(
    val platform: MessagingPlatform,
    val recipientName: String,
    val phoneNumber: String?,
    val messageBody: String
)

data class AssistantConfigSnapshot(
    val assistantName: String = "Hey JB",
    val themeMode: AppThemeMode = AppThemeMode.MIDNIGHT_NAVY,
    val language: AppLanguage = AppLanguage.AUTO_MIXED,
    val responseStyle: ResponseStyle = ResponseStyle.BALANCED,
    val personalityPreset: PersonalityPreset = PersonalityPreset.FRIENDLY,
    val customPersonalityInstruction: String = "",
    val activeProvider: AiProviderType = AiProviderType.GEMINI,
    val startActiveOnLaunch: Boolean = false,
    val wakeEngineMode: WakeEngineMode = WakeEngineMode.VAD_FOREGROUND,
    val voiceSettings: VoiceSettings = VoiceSettings(),
    val bubbleSettings: BubbleSettings = BubbleSettings()
)
