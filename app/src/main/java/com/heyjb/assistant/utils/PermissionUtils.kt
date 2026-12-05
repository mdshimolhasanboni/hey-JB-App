package com.heyjb.assistant.utils

import android.Manifest
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.heyjb.assistant.control.HeyJbAccessibilityService
import com.heyjb.assistant.control.HeyJbDeviceAdminReceiver

data class PermissionSnapshot(
    val hasMicrophone: Boolean = false,
    val hasNotifications: Boolean = false,
    val hasOverlay: Boolean = false,
    val hasContacts: Boolean = false,
    val hasCamera: Boolean = false,
    val hasCallPhone: Boolean = false,
    val hasBluetoothConnect: Boolean = false,
    val hasWriteSettings: Boolean = false,
    val hasDndAccess: Boolean = false,
    val isIgnoringBatteryOptimizations: Boolean = false,
    val isAccessibilityEnabled: Boolean = false,
    val isDeviceAdminActive: Boolean = false
) {
    val grantedCount: Int
        get() = listOf(
            hasMicrophone,
            hasNotifications,
            hasOverlay,
            hasContacts,
            hasCamera,
            hasCallPhone,
            hasBluetoothConnect,
            hasWriteSettings,
            hasDndAccess,
            isIgnoringBatteryOptimizations,
            isAccessibilityEnabled,
            isDeviceAdminActive
        ).count { it }

    val totalCount: Int = 12
}

object PermissionUtils {

    fun hasMicrophone(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    fun hasNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun hasOverlay(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun hasContacts(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

    fun hasCamera(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

    fun hasCallPhone(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

    fun hasBluetoothConnect(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun hasWriteSettings(context: Context): Boolean = Settings.System.canWrite(context)

    fun hasDndAccess(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return nm.isNotificationPolicyAccessGranted
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun isAccessibilityEnabled(context: Context): Boolean =
        HeyJbAccessibilityService.isServiceEnabled(context)

    fun isDeviceAdminActive(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return dpm.isAdminActive(HeyJbDeviceAdminReceiver.componentName(context))
    }

    fun allRuntimePermissions(): Array<String> {
        val perms = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        return perms.toTypedArray()
    }

    fun missingRuntimePermissions(context: Context): Array<String> {
        return allRuntimePermissions().filter { perm ->
            ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
        }.toTypedArray()
    }

    fun snapshot(context: Context): PermissionSnapshot {
        return PermissionSnapshot(
            hasMicrophone = hasMicrophone(context),
            hasNotifications = hasNotifications(context),
            hasOverlay = hasOverlay(context),
            hasContacts = hasContacts(context),
            hasCamera = hasCamera(context),
            hasCallPhone = hasCallPhone(context),
            hasBluetoothConnect = hasBluetoothConnect(context),
            hasWriteSettings = hasWriteSettings(context),
            hasDndAccess = hasDndAccess(context),
            isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations(context),
            isAccessibilityEnabled = isAccessibilityEnabled(context),
            isDeviceAdminActive = isDeviceAdminActive(context)
        )
    }

    fun buildOverlaySettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun buildWriteSettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun buildDndAccessIntent(): Intent {
        return Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun buildAccessibilitySettingsIntent(): Intent {
        return Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun buildDeviceAdminIntent(context: Context): Intent {
        return Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, HeyJbDeviceAdminReceiver.componentName(context))
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Allows Hey JB to lock your screen immediately when you say a voice lock command."
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildAppDetailsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun buildBatteryOptimizationIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun buildBatteryOptimizationListIntent(): Intent {
        return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun safeLaunchSettingsIntent(context: Context, primary: Intent, fallback: Intent? = null): Boolean {
        return runCatching {
            context.startActivity(primary)
            true
        }.getOrElse {
            if (fallback != null) {
                runCatching {
                    context.startActivity(fallback)
                    true
                }.getOrDefault(false)
            } else {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    true
                }.getOrDefault(false)
            }
        }
    }
}
