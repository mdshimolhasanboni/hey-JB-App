package com.heyjb.assistant

import com.heyjb.assistant.database.DefaultWakePhrases
import com.heyjb.assistant.domain.model.AiProviderType
import com.heyjb.assistant.domain.model.MessagingPlatform
import com.heyjb.assistant.phone.DeviceSettingTarget
import com.heyjb.assistant.phone.ParsedDeviceCommand
import com.heyjb.assistant.phone.PhoneCommandParser
import com.heyjb.assistant.utils.DetectedTextLanguage
import com.heyjb.assistant.utils.LanguageUtils
import com.heyjb.assistant.wakeword.DeactivationCommandMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeyJbCoreUnitTest {

    @Test
    fun defaultWakePhrasesContainAllNineExpectedEntriesAndReplies() {
        val map = DefaultWakePhrases.entries.associate { it.phrase to it.reply }
        assertEquals(9, map.size)
        assertEquals("Hello boss, আমি আপনার জন্য কি করতে পারি?", map["Hey JB"])
        assertEquals("Hello boss, আমি আপনার জন্য কি করতে পারি?", map["Hello JB"])
        assertEquals("Hello boss, আমি আপনার জন্য কি করতে পারি?", map["Wake up JB"])
        assertEquals("বলো আত্তা আমি তোমার জন্য কি করতে পারি", map["আত্তা"])
        assertEquals("হ্যাঁ Besty বল, আমি তোর জন্য কি করতে পারি?", map["Besty"])
        assertEquals("হ্যাঁ বল কি করতে পারি?", map["নাইমা"])
        assertEquals("হ্যাঁ বস কি করতে পারি", map["assistant"])
        assertEquals("হ্যাঁ জামাই কি করতে পারি বলো?", map["বউ"])
        assertEquals("Hello Jan তোমার জন্য কি করতে পারি বলো", map["জান"])
    }

    @Test
    fun deactivationMatcherRecognizesBengaliAndEnglishCommands() {
        assertTrue(DeactivationCommandMatcher.isDeactivationCommand("JB, তোমার কাজ শেষ"))
        assertTrue(DeactivationCommandMatcher.isDeactivationCommand("এখন ঘুমাও"))
        assertTrue(DeactivationCommandMatcher.isDeactivationCommand("বন্ধ হও"))
        assertTrue(DeactivationCommandMatcher.isDeactivationCommand("নিষ্ক্রিয় হও"))
        assertTrue(DeactivationCommandMatcher.isDeactivationCommand("That's enough"))
        assertTrue(DeactivationCommandMatcher.isDeactivationCommand("Go to sleep"))
        assertTrue(DeactivationCommandMatcher.isDeactivationCommand("Stop listening"))
        assertTrue(DeactivationCommandMatcher.isDeactivationCommand("Deactivate yourself"))
        assertFalse(DeactivationCommandMatcher.isDeactivationCommand("What is the weather today?"))
    }

    @Test
    fun languageUtilsDetectsBengaliEnglishAndMixed() {
        assertEquals(DetectedTextLanguage.BENGALI, LanguageUtils.detectTextLanguage("কেমন আছো?"))
        assertEquals(DetectedTextLanguage.ENGLISH, LanguageUtils.detectTextLanguage("Open YouTube"))
        assertEquals(DetectedTextLanguage.MIXED, LanguageUtils.detectTextLanguage("Hello জান কেমন আছো"))
    }

    @Test
    fun phoneCommandParserHandlesDeviceActionsAndBlocksProhibitedRequests() {
        val yt = PhoneCommandParser.parse("Open YouTube")
        assertTrue(yt is ParsedDeviceCommand.OpenApp && yt.appName == "YouTube")

        val wifi = PhoneCommandParser.parse("Open Wi-Fi settings")
        assertTrue(wifi is ParsedDeviceCommand.OpenDeviceSettings && wifi.target == DeviceSettingTarget.WIFI)

        val wa = PhoneCommandParser.parse("Send WhatsApp message to Rahim saying I am coming")
        assertTrue(wa is ParsedDeviceCommand.PrepareMessage && wa.platform == MessagingPlatform.WHATSAPP)

        val bkash = PhoneCommandParser.parse("Send 500 taka via bKash")
        assertTrue(bkash is ParsedDeviceCommand.ProhibitedRequest)
    }

    @Test
    fun geminiProviderDefaultsToCurrentSupportedModel() {
        assertEquals("gemini-3.5-flash-lite", AiProviderType.GEMINI.defaultModel)
        assertTrue(AiProviderType.GEMINI.availableModels.contains("gemini-3.5-flash-lite"))
    }
}
