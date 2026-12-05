package com.heyjb.assistant.phone

import com.heyjb.assistant.control.SystemControlAction
import com.heyjb.assistant.domain.model.MessagingPlatform
import com.heyjb.assistant.utils.LanguageUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    data class SystemAction(val action: SystemControlAction) : ParsedDeviceCommand()
    data class MakeCall(val target: String) : ParsedDeviceCommand()
    data class SetAlarm(val hour: Int, val minute: Int, val label: String) : ParsedDeviceCommand()
    data class SetTimer(val seconds: Int, val label: String) : ParsedDeviceCommand()
    data class InstantLocalReply(val replyText: String) : ParsedDeviceCommand()
    data class ProhibitedRequest(val reason: String) : ParsedDeviceCommand()
    data object None : ParsedDeviceCommand()
}

object PhoneCommandParser {

    private val prohibitedKeywords = listOf(
        "bkash", "বিকাশ", "nagad", "নগদ", "rocket", "রকেট",
        "bank transfer", "send money", "টাকা পাঠাও", "crypto", "bitcoin",
        "secretly record", "spy on", "গোপনে রেকর্ড", "গোপনে রেকর্ড", "লুকিয়ে ছবি", "লুকিয়ে ভিডিও"
    )

    private val politePrefixes = Regex(
        "^(?:please|hey|ok|okay|can you|could you|plz|দয়া করে|দয়া করে|একটু|ভাই|বন্ধু|jb)\\s+",
        RegexOption.IGNORE_CASE
    )

    fun parse(rawInput: String): ParsedDeviceCommand {
        var trimmed = rawInput.trim()
        repeat(2) {
            trimmed = trimmed.replace(politePrefixes, "").trim()
        }
        val norm = LanguageUtils.normalizeForMatch(trimmed)
        if (norm.isBlank()) return ParsedDeviceCommand.None

        // 1. Enforce prohibited financial & surveillance boundaries
        if (prohibitedKeywords.any { norm.contains(it) }) {
            return ParsedDeviceCommand.ProhibitedRequest(
                "For your safety, Hey JB does not perform banking, bKash/Nagad, money/crypto transfers, or hidden recording."
            )
        }

        // 2. Instant offline time/date replies in Bengali & English
        if (norm.contains("what time") || norm.contains("current time") ||
            norm.contains("কয়টা বাজে") || norm.contains("কয়টা বাজে") || norm.contains("সময় কত") || norm.contains("সময় কত")
        ) {
            val timeStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            val reply = if (norm.any { it in '\u0980'..'\u09FF' }) "এখন সময় $timeStr।" else "It is $timeStr."
            return ParsedDeviceCommand.InstantLocalReply(reply)
        }
        if (norm.contains("today s date") || norm.contains("what date") || norm.contains("what is the date") ||
            norm.contains("আজকের তারিখ") || norm.contains("আজ কি বার") || norm.contains("আজ কী বার")
        ) {
            val dateStr = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.getDefault()).format(Date())
            val reply = if (norm.any { it in '\u0980'..'\u09FF' }) "আজকের তারিখ $dateStr।" else "Today is $dateStr."
            return ParsedDeviceCommand.InstantLocalReply(reply)
        }

        // 3. Hardware, Accessibility & Device Admin System Actions
        parseSystemAction(norm)?.let { return ParsedDeviceCommand.SystemAction(it) }

        // 4. Alarm & Timer commands
        parseAlarmCommand(trimmed.lowercase(Locale.ROOT))?.let { return it }
        parseTimerCommand(norm)?.let { return it }

        // 5. Settings shortcuts (English, Bengali, Banglish)
        when {
            norm.contains("wifi") || norm.contains("wi fi") || norm.contains("ওয়াইফাই") || norm.contains("ওয়াইফাই") ->
                if (isSettingsOrToggleVerb(norm)) return ParsedDeviceCommand.OpenDeviceSettings(DeviceSettingTarget.WIFI)
            norm.contains("bluetooth") || norm.contains("ব্লুটুথ") ->
                if (isSettingsOrToggleVerb(norm)) return ParsedDeviceCommand.OpenDeviceSettings(DeviceSettingTarget.BLUETOOTH)
            norm.contains("mobile data") || norm.contains("মোবাইল ডাটা") || norm.contains("নেটওয়ার্ক সেটিং") ->
                return ParsedDeviceCommand.OpenDeviceSettings(DeviceSettingTarget.MOBILE_DATA)
            norm.contains("airplane") || norm.contains("flight mode") || norm.contains("এয়ারপ্লেন") ->
                return ParsedDeviceCommand.OpenDeviceSettings(DeviceSettingTarget.AIRPLANE_MODE)
            norm.contains("location") || norm.contains("gps") || norm.contains("লোকেশন") ->
                if (isSettingsOrToggleVerb(norm)) return ParsedDeviceCommand.OpenDeviceSettings(DeviceSettingTarget.LOCATION)
            norm.contains("display setting") || norm.contains("ডিসপ্লে") ->
                return ParsedDeviceCommand.OpenDeviceSettings(DeviceSettingTarget.DISPLAY)
            norm.contains("sound setting") || norm.contains("সাউন্ড সেটিং") ->
                return ParsedDeviceCommand.OpenDeviceSettings(DeviceSettingTarget.SOUND)
            norm.contains("notification setting") || norm.contains("নোটিফিকেশন সেটিং") ->
                if (isSettingsOrToggleVerb(norm)) return ParsedDeviceCommand.OpenDeviceSettings(DeviceSettingTarget.NOTIFICATIONS)
            norm.contains("battery setting") || norm.contains("battery saver") || norm.contains("ব্যাটারি") ->
                if (isSettingsOrToggleVerb(norm)) return ParsedDeviceCommand.OpenDeviceSettings(DeviceSettingTarget.BATTERY)
            norm.contains("app setting") || norm.contains("অ্যাপ সেটিং") ->
                return ParsedDeviceCommand.OpenDeviceSettings(DeviceSettingTarget.APP_SETTINGS)
            norm == "open settings" || norm == "settings" || norm == "সেটিংস" ||
                norm.contains("সেটিংস খোল") || norm.contains("সেটিং ওপেন") || norm.contains("settings kholo") || norm.contains("settings open") ->
                return ParsedDeviceCommand.OpenDeviceSettings(DeviceSettingTarget.MAIN_SETTINGS)
        }

        // 6. Camera actions (English, Bengali, Banglish)
        when {
            norm.contains("selfie") || norm.contains("front camera") || norm.contains("সেলফি") || norm.contains("সামনের ক্যামেরা") ->
                return ParsedDeviceCommand.OpenCamera(startFront = true, videoMode = false)
            norm.contains("record video") || norm.contains("start video") || norm.contains("video camera") ||
                norm.contains("ভিডিও কর") || norm.contains("ভিডিও চালু") || norm.contains("video koro") ->
                return ParsedDeviceCommand.OpenCamera(startFront = false, videoMode = true)
            norm.contains("open camera") || norm.contains("take a photo") || norm.contains("take photo") ||
                norm.contains("take a picture") || norm.contains("camera open") ||
                (norm.contains("ক্যামেরা") && isControlOrPhotoVerb(norm)) ||
                norm.contains("ছবি তোল") || norm.contains("ছবি তুল") || norm.contains("chobi tolo") ->
                return ParsedDeviceCommand.OpenCamera(startFront = false, videoMode = false)
        }

        // 7. Gallery / Photo picker
        if (norm.contains("open gallery") || norm.contains("pick photo") || norm.contains("select image") ||
            norm.contains("choose photo") || norm.contains("analyze photo") ||
            norm.contains("গ্যালারি") || norm.contains("ছবি বাছাই") || norm.contains("gallery open") || norm.contains("gallery kholo")
        ) {
            return ParsedDeviceCommand.OpenGallery
        }

        // 8. WhatsApp & Messenger message preparation
        val isWhatsApp = norm.contains("whatsapp") || norm.contains("হোয়াটসঅ্যাপ") || norm.contains("হোয়াটসঅ্যাপ")
        val isMessenger = norm.contains("messenger") || norm.contains("মেসেঞ্জার")
        if ((isWhatsApp || isMessenger) &&
            (norm.contains("message") || norm.contains("send") || norm.contains("write") ||
                norm.contains("msg") || norm.contains("মেসেজ") || norm.contains("পাঠা") || norm.contains("লিখ"))
        ) {
            val platform = if (isWhatsApp) MessagingPlatform.WHATSAPP else MessagingPlatform.MESSENGER
            val extracted = extractMessageFields(trimmed)
            return ParsedDeviceCommand.PrepareMessage(
                platform = platform,
                recipientQuery = extracted.first,
                messageBody = extracted.second
            )
        }

        // 9. Phone calls (English, Bengali, Banglish)
        parseCallCommand(trimmed)?.let { return it }

        // 10. Contact search (English, Bengali, Banglish)
        val contactMatchEn = Regex(
            "(?:find contact|search contact|show contact|search for my contacts|find|search|call number of)\\s+(.+)",
            RegexOption.IGNORE_CASE
        ).find(trimmed)
        if (norm.contains("contact") || norm.contains("কনট্যাক্ট") || norm.contains("কন্টাক্ট") ||
            norm.contains("নাম্বার") || norm.contains("খুঁজ") || norm.contains("খুজ") ||
            (norm.startsWith("find ") && !norm.contains("how to"))
        ) {
            val bnMatch = Regex("^(.+?)(?:কে|এর নাম্বার|এর নম্বর)?\\s*(?:খুঁজো|খুজো|খুঁজ|দেখাও|বের করো)").find(trimmed)
            val q = (contactMatchEn?.groupValues?.getOrNull(1) ?: bnMatch?.groupValues?.getOrNull(1)).orEmpty()
                .replace(Regex("^(named|called|for|my contacts|contact)\\s+", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s+(number|contact|কনট্যাক্ট|নাম্বার)$", RegexOption.IGNORE_CASE), "")
                .trim()
            return ParsedDeviceCommand.SearchContacts(q)
        }

        // 11. Launch installed app (flexible English, Bengali & Banglish patterns)
        val openEn = Regex("^(?:open|launch|start|run)\\s+(.+)$", RegexOption.IGNORE_CASE).find(trimmed)
        if (openEn != null) {
            val targetApp = openEn.groupValues[1].trim()
            if (targetApp.isNotBlank() && targetApp.split(" ").size <= 4) {
                return ParsedDeviceCommand.OpenApp(targetApp)
            }
        }
        val openSuffix = Regex("^(.+?)\\s+(?:খোলো|খোল|ওপেন করো|ওপেন কর|ওপেন|চালু করো|চালু কর|দেখাও|open koro|kholo|chalu koro|open)$", RegexOption.IGNORE_CASE).find(trimmed)
        if (openSuffix != null) {
            val targetApp = openSuffix.groupValues[1].trim()
            if (targetApp.isNotBlank() && targetApp.split(" ").size <= 4) {
                return ParsedDeviceCommand.OpenApp(targetApp)
            }
        }

        return ParsedDeviceCommand.None
    }

    private fun parseSystemAction(norm: String): SystemControlAction? {
        val isFlashlight = norm.contains("flashlight") || norm.contains("torch") ||
            norm.contains("ফ্ল্যাশলাইট") || norm.contains("টর্চ") || norm.contains("লাইট")
        if (isFlashlight) {
            return when {
                norm.contains("off") || norm.contains("বন্ধ") || norm.contains("নিভা") -> SystemControlAction.TORCH_OFF
                norm.contains("on") || norm.contains("চালু") || norm.contains("জ্বালা") || norm.contains("জ্বালো") || norm.contains("জালো") -> SystemControlAction.TORCH_ON
                else -> null
            }
        }

        return when {
            norm == "go back" || norm == "back" || norm == "back koro" || norm.contains("পেছনে যাও") || norm.contains("ব্যাক করো") ->
                SystemControlAction.GO_BACK
            norm == "go home" || norm == "home screen" || norm == "go to home" || norm.contains("হোমে যাও") || norm.contains("হোম স্ক্রিন") ->
                SystemControlAction.GO_HOME
            norm.contains("recent apps") || norm.contains("recents") || norm.contains("রিসেন্ট অ্যাপ") ->
                SystemControlAction.OPEN_RECENTS
            norm == "open notifications" || norm == "show notifications" || norm.contains("নোটিফিকেশন দেখাও") || norm.contains("নোটিফিকেশন নামাও") ->
                SystemControlAction.OPEN_NOTIFICATIONS
            norm.contains("quick settings") || norm.contains("কুইক সেটিংস") ->
                SystemControlAction.OPEN_QUICK_SETTINGS
            norm.contains("screenshot") || norm.contains("স্ক্রিনশট") ->
                SystemControlAction.TAKE_SCREENSHOT
            norm.contains("scroll down") || norm.contains("নিচে স্ক্রল") || norm.contains("নিচে যাও") ->
                SystemControlAction.SCROLL_DOWN
            norm.contains("scroll up") || norm.contains("উপরে স্ক্রল") || norm.contains("উপরে যাও") ->
                SystemControlAction.SCROLL_UP
            norm.contains("lock screen") || norm.contains("lock phone") || norm.contains("lock my phone") ||
                norm.contains("ফোন লক") || norm.contains("স্ক্রিন লক") || norm.contains("লক করো") ->
                SystemControlAction.LOCK_SCREEN
            norm.contains("power menu") || norm.contains("power dialog") || norm.contains("পাওয়ার মেনু") ->
                SystemControlAction.POWER_MENU
            norm.contains("volume up") || norm.contains("increase volume") || norm.contains("louder") ||
                norm.contains("ভলিউম বাড়া") || norm.contains("ভলিউম বাড়া") || norm.contains("সাউন্ড বাড়া") || norm.contains("সাউন্ড বাড়া") ->
                SystemControlAction.VOLUME_UP
            norm.contains("volume down") || norm.contains("decrease volume") || norm.contains("quieter") ||
                norm.contains("ভলিউম কমা") || norm.contains("সাউন্ড কমা") ->
                SystemControlAction.VOLUME_DOWN
            norm.contains("mute phone") || norm.contains("silent mode") || norm == "mute" ||
                norm.contains("সাইলেন্ট কর") || norm.contains("মিউট কর") ->
                SystemControlAction.MUTE_PHONE
            norm.contains("unmute") || norm.contains("normal mode") || norm.contains("সাইলেন্ট বন্ধ") || norm.contains("আনমিউট") ->
                SystemControlAction.UNMUTE_PHONE
            norm.contains("pause music") || norm.contains("play music") || norm.contains("pause song") ||
                norm.contains("play song") || norm.contains("গান বন্ধ") || norm.contains("গান চালাও") ->
                SystemControlAction.MEDIA_PLAY_PAUSE
            norm.contains("next song") || norm.contains("next track") || norm.contains("পরের গান") ->
                SystemControlAction.MEDIA_NEXT
            norm.contains("previous song") || norm.contains("previous track") || norm.contains("আগের গান") ->
                SystemControlAction.MEDIA_PREVIOUS
            norm.contains("auto brightness") || norm.contains("অটো ব্রাইটনেস") ->
                SystemControlAction.BRIGHTNESS_AUTO
            norm.contains("increase brightness") || norm.contains("brightness up") || norm.contains("ব্রাইটনেস বাড়া") || norm.contains("ব্রাইটনেস বাড়া") ->
                SystemControlAction.BRIGHTNESS_UP
            norm.contains("decrease brightness") || norm.contains("brightness down") || norm.contains("ব্রাইটনেস কমা") ->
                SystemControlAction.BRIGHTNESS_DOWN
            else -> null
        }
    }

    private fun parseCallCommand(trimmed: String): ParsedDeviceCommand.MakeCall? {
        val enCall = Regex("^(?:call|dial|phone)\\s+(.+)$", RegexOption.IGNORE_CASE).find(trimmed)
        if (enCall != null) {
            val target = enCall.groupValues[1].trim()
            if (target.isNotBlank() && !target.lowercase().contains("settings")) {
                return ParsedDeviceCommand.MakeCall(target)
            }
        }
        val bnCall = Regex("^(.+?)(?:কে|কে)?\\s*(?:কল করো|কল কর|ফোন করো|ফোন কর|ফোন দাও|কল দাও|call koro|phone dao)$", RegexOption.IGNORE_CASE)
            .find(trimmed)
        if (bnCall != null) {
            val target = bnCall.groupValues[1].trim()
            if (target.isNotBlank()) return ParsedDeviceCommand.MakeCall(target)
        }
        return null
    }

    private fun parseAlarmCommand(rawLower: String): ParsedDeviceCommand.SetAlarm? {
        if (!rawLower.contains("alarm") && !rawLower.contains("অ্যালার্ম") && !rawLower.contains("এলার্ম")) return null
        val match = Regex("(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm)?").find(rawLower) ?: return null
        var hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: 0
        val amPm = match.groupValues[3]
        if (amPm == "pm" && hour in 1..11) hour += 12
        if (amPm == "am" && hour == 12) hour = 0
        return ParsedDeviceCommand.SetAlarm(hour, minute, "Hey JB Alarm")
    }

    private fun parseTimerCommand(norm: String): ParsedDeviceCommand.SetTimer? {
        if (!norm.contains("timer") && !norm.contains("টাইমার")) return null
        val match = Regex("(\\d{1,3})\\s*(minute|minutes|min|second|seconds|sec|মিনিট|সেকেন্ড)").find(norm) ?: return null
        val value = match.groupValues[1].toIntOrNull() ?: return null
        val unit = match.groupValues[2]
        val seconds = if (unit.startsWith("sec") || unit.contains("সেকেন্ড")) value else value * 60
        return ParsedDeviceCommand.SetTimer(seconds, "Hey JB Timer")
    }

    private fun isSettingsOrToggleVerb(norm: String): Boolean {
        return norm.contains("open") || norm.contains("setting") || norm.contains("turn") ||
            norm.contains("enable") || norm.contains("disable") || norm.contains("on") || norm.contains("off") ||
            norm.contains("খোল") || norm.contains("সেটিং") || norm.contains("চালু") || norm.contains("বন্ধ") ||
            norm.contains("koro") || norm.contains("kholo")
    }

    private fun isControlOrPhotoVerb(norm: String): Boolean {
        return norm.contains("open") || norm.contains("kh") || norm.contains("খোল") ||
            norm.contains("ওপেন") || norm.contains("চালু") || norm.contains("তোল") || norm.contains("তুল")
    }

    private fun extractMessageFields(raw: String): Pair<String, String> {
        val enPattern = Regex(
            "(?:to|for)\\s+([\\p{L}0-9 ._-]+?)(?:\\s+(?:saying|that|message|:)\\s+(.+))?$",
            RegexOption.IGNORE_CASE
        ).find(raw)
        if (enPattern != null) {
            val recipient = enPattern.groupValues[1].trim()
            val body = enPattern.groupValues.getOrNull(2)?.trim().orEmpty()
            return recipient to body
        }
        val bnPattern = Regex(
            "([\\p{L}0-9 ._-]+?)(?:কে|কে)\\s*(?:মেসেজ|message)?\\s*(?:পাঠাও|দাও|লিখো)?\\s*(.+)?$",
            RegexOption.IGNORE_CASE
        ).find(raw)
        if (bnPattern != null) {
            val recipient = bnPattern.groupValues[1]
                .replace(Regex("(whatsapp|messenger|হোয়াটসঅ্যাপ|হোয়াটসঅ্যাপ|মেসেঞ্জার|এ|তে)", RegexOption.IGNORE_CASE), "")
                .trim()
            val body = bnPattern.groupValues.getOrNull(2)?.trim().orEmpty()
            if (recipient.isNotBlank()) return recipient to body
        }
        return "" to ""
    }
}
