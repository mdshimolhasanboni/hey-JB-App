package com.heyjb.assistant.phone

import com.heyjb.assistant.domain.model.MessagingPlatform
import com.heyjb.assistant.utils.LanguageUtils

sealed class ParsedDeviceCommand {
    data class OpenApp(val appName: String) : ParsedDeviceCommand()
    data class SearchContacts(val query: String) : ParsedDeviceCommand()
    data class PrepareMessage(
        val platform: MessagingPlatform,
        val recipientQuery: String,
        val messageBody: String
    ) : ParsedDeviceCommand()
    data class OpenCamera(val startFront: Boolean = false, val videoMode: Boolean = false) : ParsedDeviceCommand()
    data object OpenGallery : ParsedDeviceCommand()
    data class OpenDeviceSettings(val target: DeviceSettingTarget) : ParsedDeviceCommand()
    data class ProhibitedRequest(val reason: String) : ParsedDeviceCommand()
    data object None : ParsedDeviceCommand()
}

object PhoneCommandParser {

    private val prohibitedKeywords = listOf(
        "bkash", "বিকাশ", "nagad", "নগদ", "rocket", "রকেট",
        "bank transfer", "send money", "টাকা পাঠাও", "crypto", "bitcoin",
        "secretly record", "spy on", "গোপনে রেকর্ড", "লুকিয়ে ছবি", "লুকিয়ে ভিডিও"
    )

    fun parse(rawInput: String): ParsedDeviceCommand {
        val trimmed = rawInput.trim()
        val norm = LanguageUtils.normalizeForMatch(trimmed)
        if (norm.isBlank()) return ParsedDeviceCommand.None

        // 1. Enforce prohibited financial & surveillance boundaries
        if (prohibitedKeywords.any { norm.contains(it) }) {
            return ParsedDeviceCommand.ProhibitedRequest(
                "For your safety, Hey JB does not perform banking, bKash/Nagad, money/crypto transfers, or hidden recording."
            )
        }

        // 2. Settings shortcuts (English & Bengali)
        when {
            norm.contains("wifi") || norm.contains("wi fi") || norm.contains("ওয়াইফাই") || norm.contains("ওয়াইফাই") ->
                if (isControlVerb(norm)) return ParsedDeviceCommand.OpenDeviceSettings(DeviceSettingTarget.WIFI)
            norm.contains("bluetooth") || norm.contains("ব্লুটুথ") ->
                if (isControlVerb(norm)) return ParsedDeviceCommand.OpenDeviceSettings(DeviceSettingTarget.BLUETOOTH)
            norm.contains("display setting") || norm.contains("brightness") || norm.contains("ডিসপ্লে সেটিং") ->
                return ParsedDeviceCommand.OpenDeviceSettings(DeviceSettingTarget.DISPLAY)
            norm.contains("sound setting") || norm.contains("volume setting") || norm.contains("সাউন্ড সেটিং") ->
                return ParsedDeviceCommand.OpenDeviceSettings(DeviceSettingTarget.SOUND)
            norm.contains("notification setting") || norm.contains("নোটিফিকেশন সেটিং") ->
                return ParsedDeviceCommand.OpenDeviceSettings(DeviceSettingTarget.NOTIFICATIONS)
            norm.contains("battery setting") || norm.contains("ব্যাটারি সেটিং") ->
                return ParsedDeviceCommand.OpenDeviceSettings(DeviceSettingTarget.BATTERY)
            norm.contains("app setting") || norm.contains("অ্যাপ সেটিং") ->
                return ParsedDeviceCommand.OpenDeviceSettings(DeviceSettingTarget.APP_SETTINGS)
            norm == "open settings" || norm == "settings" || norm == "সেটিংস খোলো" || norm == "সেটিংস ওপেন করো" ->
                return ParsedDeviceCommand.OpenDeviceSettings(DeviceSettingTarget.MAIN_SETTINGS)
        }

        // 3. Camera actions
        when {
            norm.contains("selfie") || norm.contains("front camera") || norm.contains("সেলফি") || norm.contains("সামনের ক্যামেরা") ->
                return ParsedDeviceCommand.OpenCamera(startFront = true, videoMode = false)
            norm.contains("record video") || norm.contains("start video") || norm.contains("ভিডিও কর") || norm.contains("ভিডিও চালু") ->
                return ParsedDeviceCommand.OpenCamera(startFront = false, videoMode = true)
            norm.contains("open camera") || norm.contains("take a photo") || norm.contains("take photo") ||
                norm.contains("ক্যামেরা খোল") || norm.contains("ছবি তোল") || norm.contains("ক্যামেরা চালু") ->
                return ParsedDeviceCommand.OpenCamera(startFront = false, videoMode = false)
        }

        // 4. Gallery / Photo picker
        if (norm.contains("open gallery") || norm.contains("pick photo") || norm.contains("select image") ||
            norm.contains("গ্যালারি খোল") || norm.contains("ছবি বাছাই") || norm.contains("গ্যালারি ওপেন")
        ) {
            return ParsedDeviceCommand.OpenGallery
        }

        // 5. WhatsApp & Messenger message preparation
        val isWhatsApp = norm.contains("whatsapp") || norm.contains("হোয়াটসঅ্যাপ") || norm.contains("হোয়াটসঅ্যাপ")
        val isMessenger = norm.contains("messenger") || norm.contains("মেসেঞ্জার")
        if ((isWhatsApp || isMessenger) &&
            (norm.contains("message") || norm.contains("send") || norm.contains("write") ||
                norm.contains("মেসেজ") || norm.contains("পাঠাও") || norm.contains("লিখ"))
        ) {
            val platform = if (isWhatsApp) MessagingPlatform.WHATSAPP else MessagingPlatform.MESSENGER
            val extracted = extractMessageFields(trimmed)
            return ParsedDeviceCommand.PrepareMessage(
                platform = platform,
                recipientQuery = extracted.first,
                messageBody = extracted.second
            )
        }

        // 6. Contact search
        val contactMatch = Regex(
            "(?:find contact|search contact|show contact|find|search for my contacts|কনট্যাক্ট খুঁজ|কন্টাক্ট দেখাও)\\s*(.+)?",
            RegexOption.IGNORE_CASE
        ).find(trimmed)
        if (norm.contains("contact") || norm.contains("কনট্যাক্ট") || norm.contains("কন্টাক্ট") ||
            norm.startsWith("find ") && !norm.contains("how to")
        ) {
            val q = contactMatch?.groupValues?.getOrNull(1)
                ?.replace(Regex("^(named|called|for|my contacts)\\s+", RegexOption.IGNORE_CASE), "")
                ?.trim()
                .orEmpty()
            return ParsedDeviceCommand.SearchContacts(q)
        }

        // 7. Launch installed app
        val openEn = Regex("^(?:open|launch|start)\\s+(.+)$", RegexOption.IGNORE_CASE).find(trimmed)
        if (openEn != null) {
            val targetApp = openEn.groupValues[1].trim()
            if (targetApp.isNotBlank() && targetApp.split(" ").size <= 4) {
                return ParsedDeviceCommand.OpenApp(targetApp)
            }
        }
        val openBn = Regex("^(.+?)\\s+(?:খোলো|খোল|ওপেন করো|ওপেন কর|চালু করো|চালু কর)$").find(trimmed)
        if (openBn != null) {
            val targetApp = openBn.groupValues[1].trim()
            if (targetApp.isNotBlank() && targetApp.split(" ").size <= 4) {
                return ParsedDeviceCommand.OpenApp(targetApp)
            }
        }

        return ParsedDeviceCommand.None
    }

    private fun isControlVerb(norm: String): Boolean {
        return norm.contains("open") || norm.contains("setting") || norm.contains("turn") ||
            norm.contains("enable") || norm.contains("disable") ||
            norm.contains("খোল") || norm.contains("সেটিং") || norm.contains("চালু") || norm.contains("বন্ধ")
    }

    private fun extractMessageFields(raw: String): Pair<String, String> {
        // Attempt to parse patterns like "send whatsapp message to Rahim saying Hello"
        val enPattern = Regex(
            "(?:to|for)\\s+([\\p{L}0-9 ._-]+?)(?:\\s+(?:saying|that|message|:)\\s+(.+))?$",
            RegexOption.IGNORE_CASE
        ).find(raw)
        if (enPattern != null) {
            val recipient = enPattern.groupValues[1].trim()
            val body = enPattern.groupValues.getOrNull(2)?.trim().orEmpty()
            return recipient to body
        }
        return "" to ""
    }
}
