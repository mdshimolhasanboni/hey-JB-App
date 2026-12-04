package com.heyjb.assistant.phone

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import java.util.Locale

data class LaunchOutcome(
    val launched: Boolean,
    val appLabel: String,
    val message: String
)

class AppLauncher(private val context: Context) {

    private val knownAliases: Map<String, List<String>> = mapOf(
        "youtube" to listOf("com.google.android.youtube", "youtube", "ইউটিউব"),
        "facebook" to listOf("com.facebook.katana", "facebook", "ফেসবুক"),
        "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b", "whatsapp", "হোয়াটসঅ্যাপ", "হোয়াটসঅ্যাপ"),
        "messenger" to listOf("com.facebook.orca", "messenger", "মেসেঞ্জার"),
        "chrome" to listOf("com.android.chrome", "chrome", "ক্রোম", "browser"),
        "settings" to listOf("com.android.settings", "settings", "সেটিংস"),
        "gmail" to listOf("com.google.android.gm", "gmail", "জিমেইল"),
        "maps" to listOf("com.google.android.apps.maps", "maps", "ম্যাপস", "google maps"),
        "play store" to listOf("com.android.vending", "play store", "প্লে স্টোর"),
        "phone" to listOf("com.google.android.dialer", "phone", "dialer", "ফোন"),
        "messages" to listOf("com.google.android.apps.messaging", "messages", "sms", "মেসেজ"),
        "clock" to listOf("com.google.android.deskclock", "clock", "ঘড়ি", "alarm"),
        "calculator" to listOf("com.google.android.calculator", "calculator", "ক্যালকুলেটর")
    )

    fun launchAppByName(requestedName: String): LaunchOutcome {
        val cleanQuery = requestedName.trim().lowercase(Locale.ROOT)
        if (cleanQuery.isBlank()) {
            return LaunchOutcome(false, requestedName, "Please specify which app to open.")
        }

        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val installedApps: List<ResolveInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }

        // 1. Check known Bengali/English aliases & package IDs first
        val matchingAliasPackages = knownAliases.entries
            .firstOrNull { (key, aliases) ->
                cleanQuery == key || aliases.any { alias -> cleanQuery.contains(alias) }
            }?.value.orEmpty()

        val matchedInfo = installedApps.firstOrNull { info ->
            val pkg = info.activityInfo.packageName.lowercase(Locale.ROOT)
            val label = info.loadLabel(pm).toString().lowercase(Locale.ROOT)
            pkg in matchingAliasPackages ||
                label == cleanQuery ||
                label.contains(cleanQuery) ||
                cleanQuery.contains(label)
        }

        if (matchedInfo != null) {
            val pkg = matchedInfo.activityInfo.packageName
            val label = matchedInfo.loadLabel(pm).toString()
            val launchIntent = pm.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launchIntent != null) {
                return runCatching {
                    context.startActivity(launchIntent)
                    LaunchOutcome(true, label, "Opening $label.")
                }.getOrElse { err ->
                    LaunchOutcome(
                        false,
                        label,
                        "Could not open $label: ${err.localizedMessage ?: "Restricted by OS"}"
                    )
                }
            }
        }

        // Direct fallback for known package IDs queried directly
        for (pkgCandidate in matchingAliasPackages.filter { it.contains('.') }) {
            val directIntent = pm.getLaunchIntentForPackage(pkgCandidate)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (directIntent != null) {
                return runCatching {
                    context.startActivity(directIntent)
                    LaunchOutcome(true, requestedName, "Opening $requestedName.")
                }.getOrElse {
                    LaunchOutcome(false, requestedName, "Unable to launch $requestedName.")
                }
            }
        }

        return LaunchOutcome(
            launched = false,
            appLabel = requestedName,
            message = "\"$requestedName\" is not installed or is hidden on this device."
        )
    }
}
