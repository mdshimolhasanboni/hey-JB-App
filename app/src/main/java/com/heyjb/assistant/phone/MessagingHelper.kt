package com.heyjb.assistant.phone

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.heyjb.assistant.domain.model.MessagingPlatform
import com.heyjb.assistant.domain.model.PendingMessageDraft
import java.net.URLEncoder

class MessagingHelper(private val context: Context) {

    fun isPackageInstalled(packageName: String): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            true
        }.getOrDefault(false)
    }

    /**
     * Launches WhatsApp or Messenger ONLY after the user has explicitly confirmed
     * the recipient and message in Hey JB's confirmation dialog.
     */
    fun launchPreparedMessage(draft: PendingMessageDraft): Pair<Boolean, String> {
        return when (draft.platform) {
            MessagingPlatform.WHATSAPP -> launchWhatsApp(draft)
            MessagingPlatform.MESSENGER -> launchMessenger(draft)
        }
    }

    private fun launchWhatsApp(draft: PendingMessageDraft): Pair<Boolean, String> {
        val whatsappPkg = when {
            isPackageInstalled("com.whatsapp") -> "com.whatsapp"
            isPackageInstalled("com.whatsapp.w4b") -> "com.whatsapp.w4b"
            else -> null
        }

        if (whatsappPkg == null) {
            return false to "WhatsApp is not installed on this device."
        }

        val digits = draft.phoneNumber?.replace(Regex("[^0-9+]"), "").orEmpty()
        if (digits.isNotBlank()) {
            val encodedText = URLEncoder.encode(draft.messageBody, "UTF-8")
            val waUri = Uri.parse("https://wa.me/${digits.removePrefix("+")}?text=$encodedText")
            val uriIntent = Intent(Intent.ACTION_VIEW, waUri).apply {
                setPackage(whatsappPkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = runCatching { context.startActivity(uriIntent) }.isSuccess
            if (started) {
                return true to "Prepared WhatsApp message for ${draft.recipientName}. Review and press Send inside WhatsApp."
            }
        }

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage(whatsappPkg)
            putExtra(Intent.EXTRA_TEXT, draft.messageBody)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(shareIntent)
            true to "Opened WhatsApp share sheet with your message. Choose ${draft.recipientName} to finish sending."
        }.getOrElse {
            false to "WhatsApp restricted direct message preparation on this device."
        }
    }

    private fun launchMessenger(draft: PendingMessageDraft): Pair<Boolean, String> {
        val messengerPkg = "com.facebook.orca"
        if (!isPackageInstalled(messengerPkg)) {
            return false to "Facebook Messenger is not installed on this device."
        }

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage(messengerPkg)
            putExtra(Intent.EXTRA_TEXT, draft.messageBody)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(shareIntent)
            true to "Opened Messenger with your prepared text. Note: Messenger requires you to select ${draft.recipientName} and tap Send manually."
        }.getOrElse {
            false to "Messenger blocked direct text sharing on this device."
        }
    }
}
