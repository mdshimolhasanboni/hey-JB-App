package com.example

import android.app.Application
import android.content.Context
import com.heyjb.assistant.ai.AiProviderManager
import com.heyjb.assistant.contacts.ContactsManager
import com.heyjb.assistant.control.DeviceControlManager
import com.heyjb.assistant.data.preferences.AppPreferences
import com.heyjb.assistant.data.repository.SettingsRepository
import com.heyjb.assistant.data.repository.WakePhraseRepository
import com.heyjb.assistant.database.HeyJbDatabase
import com.heyjb.assistant.overlay.FloatingBubbleManager
import com.heyjb.assistant.phone.AppLauncher
import com.heyjb.assistant.phone.DeviceSettingsHelper
import com.heyjb.assistant.phone.MessagingHelper
import com.heyjb.assistant.security.CryptoManager
import com.heyjb.assistant.service.AssistantCoordinator
import com.heyjb.assistant.speech.SpeechRecognizerManager
import com.heyjb.assistant.speech.TtsManager
import com.heyjb.assistant.utils.NetworkMonitor
import com.heyjb.assistant.wakeword.WakeWordEngine
import com.heyjb.assistant.data.repository.ChatRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val cryptoManager = CryptoManager()
    val appPreferences = AppPreferences(appContext, cryptoManager)
    val database = HeyJbDatabase.getInstance(appContext)
    val dao = database.dao()
    val chatRepository = ChatRepository(dao, appPreferences)

    val wakePhraseRepository = WakePhraseRepository(dao)
    val settingsRepository = SettingsRepository(appPreferences)

    val networkMonitor = NetworkMonitor(appContext)
    val aiProviderManager = AiProviderManager(settingsRepository, networkMonitor)
    val speechRecognizerManager = SpeechRecognizerManager(appContext)
    val ttsManager = TtsManager(appContext)
    val wakeWordEngine = WakeWordEngine(appContext, wakePhraseRepository, speechRecognizerManager)
    val floatingBubbleManager = FloatingBubbleManager(appContext)

    val appLauncher = AppLauncher(appContext)
    val contactsManager = ContactsManager(appContext)
    val messagingHelper = MessagingHelper(appContext)
    val deviceSettingsHelper = DeviceSettingsHelper(appContext)
    val deviceControlManager = DeviceControlManager(appContext)

    val assistantCoordinator = AssistantCoordinator(
        context = appContext,
        wakePhraseRepository = wakePhraseRepository,
        settingsRepository = settingsRepository,
        aiProviderManager = aiProviderManager,
        speechRecognizerManager = speechRecognizerManager,
        ttsManager = ttsManager,
        wakeWordEngine = wakeWordEngine,
        floatingBubbleManager = floatingBubbleManager,
        appLauncher = appLauncher,
        contactsManager = contactsManager,
        messagingHelper = messagingHelper,
        deviceSettingsHelper = deviceSettingsHelper,
        deviceControlManager = deviceControlManager,
        networkMonitor = networkMonitor
    )
}

class HeyJbApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun onTerminate() {
        container.ttsManager.shutdown()
        super.onTerminate()
    }
}
