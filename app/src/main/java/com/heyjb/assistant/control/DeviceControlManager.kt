package com.heyjb.assistant.control

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import android.view.KeyEvent
import com.heyjb.assistant.utils.PermissionUtils

enum class SystemControlAction {
    GO_BACK,
    GO_HOME,
    OPEN_RECENTS,
    OPEN_NOTIFICATIONS,
    OPEN_QUICK_SETTINGS,
    TAKE_SCREENSHOT,
    SCROLL_DOWN,
    SCROLL_UP,
    LOCK_SCREEN,
    POWER_MENU,
    TORCH_ON,
    TORCH_OFF,
    VOLUME_UP,
    VOLUME_DOWN,
    MUTE_PHONE,
    UNMUTE_PHONE,
    MEDIA_PLAY_PAUSE,
    MEDIA_NEXT,
    MEDIA_PREVIOUS,
    BRIGHTNESS_UP,
    BRIGHTNESS_DOWN,
    BRIGHTNESS_AUTO
}

sealed class ControlOutcome {
    data class Executed(val message: String, val resumeListening: Boolean = true) : ControlOutcome()
    data class NeedsPermission(val message: String, val settingsIntent: Intent) : ControlOutcome()
    data class Failed(val message: String) : ControlOutcome()
}

class DeviceControlManager(private val context: Context) {

    fun executeSystemAction(action: SystemControlAction): ControlOutcome {
        return when (action) {
            SystemControlAction.GO_BACK -> performAccessibilityAction(
                label = "Went back",
                block = { it.goBack() }
            )
            SystemControlAction.GO_HOME -> performAccessibilityAction(
                label = "Returned to Home screen",
                block = { it.goHome() }
            )
            SystemControlAction.OPEN_RECENTS -> performAccessibilityAction(
                label = "Opened recent apps",
                block = { it.openRecents() }
            )
            SystemControlAction.OPEN_NOTIFICATIONS -> performAccessibilityAction(
                label = "Opened notifications panel",
                block = { it.openNotifications() }
            )
            SystemControlAction.OPEN_QUICK_SETTINGS -> performAccessibilityAction(
                label = "Opened quick settings panel",
                block = { it.openQuickSettings() }
            )
            SystemControlAction.TAKE_SCREENSHOT -> {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                    ControlOutcome.Failed("Voice screenshot requires Android 9 or higher.")
                } else {
                    performAccessibilityAction("Captured screenshot") { it.takeScreenshot() }
                }
            }
            SystemControlAction.SCROLL_DOWN -> performAccessibilityAction(
                label = "Scrolled down",
                block = { it.performScroll(down = true) }
            )
            SystemControlAction.SCROLL_UP -> performAccessibilityAction(
                label = "Scrolled up",
                block = { it.performScroll(down = false) }
            )
            SystemControlAction.POWER_MENU -> performAccessibilityAction(
                label = "Opened power menu",
                block = { it.openPowerDialog() }
            )
            SystemControlAction.LOCK_SCREEN -> lockDeviceScreen()
            SystemControlAction.TORCH_ON -> setFlashlight(true)
            SystemControlAction.TORCH_OFF -> setFlashlight(false)
            SystemControlAction.VOLUME_UP -> adjustVolume(AudioManager.ADJUST_RAISE, "Increased volume.")
            SystemControlAction.VOLUME_DOWN -> adjustVolume(AudioManager.ADJUST_LOWER, "Decreased volume.")
            SystemControlAction.MUTE_PHONE -> setRingerSilent(true)
            SystemControlAction.UNMUTE_PHONE -> setRingerSilent(false)
            SystemControlAction.MEDIA_PLAY_PAUSE -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "Toggled media playback.")
            SystemControlAction.MEDIA_NEXT -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT, "Skipped to next track.")
            SystemControlAction.MEDIA_PREVIOUS -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Returned to previous track.")
            SystemControlAction.BRIGHTNESS_UP -> adjustBrightness(delta = 48, auto = false)
            SystemControlAction.BRIGHTNESS_DOWN -> adjustBrightness(delta = -48, auto = false)
            SystemControlAction.BRIGHTNESS_AUTO -> adjustBrightness(delta = 0, auto = true)
        }
    }

    private fun performAccessibilityAction(
        label: String,
        block: (HeyJbAccessibilityService) -> Boolean
    ): ControlOutcome {
        val service = HeyJbAccessibilityService.getInstance()
            ?: return ControlOutcome.NeedsPermission(
                message = "Please enable Hey JB Accessibility permission to perform screen actions.",
                settingsIntent = PermissionUtils.buildAccessibilitySettingsIntent()
            )
        return if (runCatching { block(service) }.getOrDefault(false)) {
            ControlOutcome.Executed(label)
        } else {
            ControlOutcome.Failed("Could not complete action right now.")
        }
    }

    private fun lockDeviceScreen(): ControlOutcome {
        // Prefer Accessibility global lock on Android 9+ (works seamlessly with fingerprint unlock)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val acc = HeyJbAccessibilityService.getInstance()
            if (acc != null && acc.lockScreen()) {
                return ControlOutcome.Executed("Screen locked.", resumeListening = false)
            }
        }
        // Fallback to Device Admin lockNow()
        if (PermissionUtils.isDeviceAdminActive(context)) {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            return runCatching {
                dpm.lockNow()
                ControlOutcome.Executed("Screen locked.", resumeListening = false)
            }.getOrElse {
                ControlOutcome.Failed("Unable to lock screen: ${it.localizedMessage}")
            }
        }
        return ControlOutcome.NeedsPermission(
            message = "Please enable Device Admin or Accessibility permission to lock the screen by voice.",
            settingsIntent = PermissionUtils.buildDeviceAdminIntent(context)
        )
    }

    private fun setFlashlight(enable: Boolean): ControlOutcome {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        return runCatching {
            val rearWithFlash = cameraManager.cameraIdList.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            } ?: cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }

            if (rearWithFlash == null) {
                return ControlOutcome.Failed("No camera flashlight found on this device.")
            }
            cameraManager.setTorchMode(rearWithFlash, enable)
            ControlOutcome.Executed(if (enable) "Flashlight turned on." else "Flashlight turned off.")
        }.getOrElse { err ->
            ControlOutcome.Failed("Could not control flashlight: ${err.localizedMessage ?: "Camera busy"}")
        }
    }

    private fun adjustVolume(direction: Int, successMsg: String): ControlOutcome {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return runCatching {
            audio.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                direction,
                AudioManager.FLAG_SHOW_UI
            )
            ControlOutcome.Executed(successMsg)
        }.getOrElse {
            ControlOutcome.Failed("Unable to change volume: ${it.localizedMessage}")
        }
    }

    private fun setRingerSilent(silent: Boolean): ControlOutcome {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (!PermissionUtils.hasDndAccess(context)) {
            return ControlOutcome.NeedsPermission(
                message = "Please grant Do Not Disturb access so Hey JB can mute or unmute ringer mode.",
                settingsIntent = PermissionUtils.buildDndAccessIntent()
            )
        }
        return runCatching {
            audio.ringerMode = if (silent) AudioManager.RINGER_MODE_SILENT else AudioManager.RINGER_MODE_NORMAL
            ControlOutcome.Executed(if (silent) "Phone set to silent mode." else "Sound ringer restored.")
        }.getOrElse {
            ControlOutcome.Failed("Could not change ringer mode: ${it.localizedMessage}")
        }
    }

    private fun sendMediaKey(keyCode: Int, successMsg: String): ControlOutcome {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return runCatching {
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            ControlOutcome.Executed(successMsg)
        }.getOrElse {
            ControlOutcome.Failed("Could not control media playback.")
        }
    }

    private fun adjustBrightness(delta: Int, auto: Boolean): ControlOutcome {
        if (!PermissionUtils.hasWriteSettings(context)) {
            return ControlOutcome.NeedsPermission(
                message = "Please allow Modify System Settings permission to adjust screen brightness.",
                settingsIntent = PermissionUtils.buildWriteSettingsIntent(context)
            )
        }
        return runCatching {
            val cr = context.contentResolver
            if (auto) {
                Settings.System.putInt(
                    cr,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
                )
                ControlOutcome.Executed("Enabled adaptive auto-brightness.")
            } else {
                Settings.System.putInt(
                    cr,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                val current = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
                val next = (current + delta).coerceIn(15, 255)
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, next)
                val percent = (next * 100) / 255
                ControlOutcome.Executed("Brightness set to $percent%.")
            }
        }.getOrElse {
            ControlOutcome.Failed("Could not change brightness: ${it.localizedMessage}")
        }
    }

    fun placeDirectCall(phoneNumber: String, displayName: String? = null): ControlOutcome {
        val cleanNumber = phoneNumber.trim()
        if (cleanNumber.isBlank()) return ControlOutcome.Failed("No phone number provided.")

        val canDirectCall = PermissionUtils.hasCallPhone(context)
        val action = if (canDirectCall) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:${Uri.encode(cleanNumber)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            val label = displayName ?: cleanNumber
            if (canDirectCall) {
                ControlOutcome.Executed("Calling $label...", resumeListening = false)
            } else {
                ControlOutcome.Executed("Opened dialer for $label. Grant Phone permission for direct calling.", resumeListening = false)
            }
        }.getOrElse {
            ControlOutcome.Failed("Unable to start call: ${it.localizedMessage}")
        }
    }

    fun setAlarm(hour: Int, minute: Int, message: String): ControlOutcome {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            if (message.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, message)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            ControlOutcome.Executed("Setting alarm for %02d:%02d.".format(hour, minute), resumeListening = false)
        }.getOrElse {
            ControlOutcome.Failed("No clock app found to set alarm.")
        }
    }

    fun setTimer(seconds: Int, message: String): ControlOutcome {
        val safeSeconds = seconds.coerceAtLeast(1)
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, safeSeconds)
            if (message.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, message)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            ControlOutcome.Executed("Starting timer for $safeSeconds seconds.", resumeListening = false)
        }.getOrElse {
            ControlOutcome.Failed("No clock app found to start timer.")
        }
    }
}
