package com.heyjb.assistant.phone

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

enum class DeviceSettingTarget(val label: String, val action: String, val manualNote: String? = null) {
    WIFI(
        label = "Wi-Fi Settings",
        action = Settings.ACTION_WIFI_SETTINGS,
        manualNote = "Android requires you to toggle Wi-Fi manually in the system panel."
    ),
    BLUETOOTH(
        label = "Bluetooth Settings",
        action = Settings.ACTION_BLUETOOTH_SETTINGS,
        manualNote = "Android requires manual confirmation to change Bluetooth state."
    ),
    DISPLAY(
        label = "Display Settings",
        action = Settings.ACTION_DISPLAY_SETTINGS
    ),
    SOUND(
        label = "Sound & Volume Settings",
        action = Settings.ACTION_SOUND_SETTINGS
    ),
    APP_SETTINGS(
        label = "Hey JB App Settings",
        action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
    ),
    NOTIFICATIONS(
        label = "Notification Settings",
        action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Settings.ACTION_APP_NOTIFICATION_SETTINGS
        } else {
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS
        }
    ),
    BATTERY(
        label = "Battery Settings",
        action = Settings.ACTION_BATTERY_SAVER_SETTINGS
    ),
    LOCATION(
        label = "Location Settings",
        action = Settings.ACTION_LOCATION_SOURCE_SETTINGS
    ),
    AIRPLANE_MODE(
        label = "Airplane / Network Settings",
        action = Settings.ACTION_AIRPLANE_MODE_SETTINGS,
        manualNote = "Android requires manual confirmation for Airplane mode."
    ),
    MOBILE_DATA(
        label = "Mobile Network Settings",
        action = Settings.ACTION_DATA_ROAMING_SETTINGS
    ),
    MAIN_SETTINGS(
        label = "Android Settings",
        action = Settings.ACTION_SETTINGS
    )
}

class DeviceSettingsHelper(private val context: Context) {

    fun openSetting(target: DeviceSettingTarget): Pair<Boolean, String> {
        val intent = when (target) {
            DeviceSettingTarget.APP_SETTINGS -> Intent(
                target.action,
                Uri.parse("package:${context.packageName}")
            )
            DeviceSettingTarget.NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
            } else {
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                )
            }
            else -> Intent(target.action)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        return runCatching {
            context.startActivity(intent)
            val note = target.manualNote?.let { " $it" }.orEmpty()
            true to "Opened ${target.label}.$note"
        }.getOrElse {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true to "${target.label} isn't directly available on this device; opened main Settings instead."
            }.getOrElse {
                false to "Unable to open ${target.label}."
            }
        }
    }
}
