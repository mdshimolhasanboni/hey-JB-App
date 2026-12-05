package com.heyjb.assistant.ui.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.NeonCyan
import com.heyjb.assistant.utils.PermissionUtils

@Composable
fun DevicePermissionsSection(
    onRuntimePermissionsUpdated: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var snapshot by remember { mutableStateOf(PermissionUtils.snapshot(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                snapshot = PermissionUtils.snapshot(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val runtimeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        snapshot = PermissionUtils.snapshot(context)
        onRuntimePermissionsUpdated()
    }

    val missingRuntime = PermissionUtils.missingRuntimePermissions(context)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, NeonCyan.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Device Control Status: ${snapshot.grantedCount} / ${snapshot.totalCount} Permissions Granted",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (snapshot.grantedCount == snapshot.totalCount) EmeraldActive else NeonCyan
                )
                Text(
                    text = "Grant all runtime permissions in one tap, then enable Accessibility, Device Admin, and System permissions below for full error-free voice control.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        runtimeLauncher.launch(
                            if (missingRuntime.isNotEmpty()) missingRuntime else PermissionUtils.allRuntimePermissions()
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("grant_all_runtime_permissions_button")
                ) {
                    Text(
                        if (missingRuntime.isEmpty()) "All Runtime Permissions Granted"
                        else "Grant All Runtime Permissions (${missingRuntime.size} needed)"
                    )
                }
            }
        }

        Text("Special System Control Permissions", style = MaterialTheme.typography.titleMedium)

        PermissionControlCard(
            icon = Icons.Default.AccessibilityNew,
            title = "Accessibility Service",
            description = "Required for Back, Home, Recents, Screenshot, Scrolling, Notifications, Quick Settings & Screen Lock.",
            granted = snapshot.isAccessibilityEnabled,
            actionLabel = if (snapshot.isAccessibilityEnabled) "Manage" else "Enable Accessibility",
            testTag = "perm_accessibility_btn",
            extraNote = if (!snapshot.isAccessibilityEnabled) {
                "If blocked on Android 13+, tap App Info -> 3-dots menu -> Allow restricted settings."
            } else null,
            secondaryButtonLabel = if (!snapshot.isAccessibilityEnabled) "Open App Info" else null,
            onSecondaryClick = {
                PermissionUtils.safeLaunchSettingsIntent(context, PermissionUtils.buildAppDetailsIntent(context))
            },
            onActionClick = {
                PermissionUtils.safeLaunchSettingsIntent(context, PermissionUtils.buildAccessibilitySettingsIntent())
            }
        )

        PermissionControlCard(
            icon = Icons.Default.AdminPanelSettings,
            title = "Device Administrator",
            description = "Enables instant Lock Screen command across all Android versions.",
            granted = snapshot.isDeviceAdminActive,
            actionLabel = if (snapshot.isDeviceAdminActive) "Active" else "Activate Device Admin",
            testTag = "perm_device_admin_btn",
            onActionClick = {
                PermissionUtils.safeLaunchSettingsIntent(
                    context,
                    PermissionUtils.buildDeviceAdminIntent(context)
                )
            }
        )

        PermissionControlCard(
            icon = Icons.Default.Layers,
            title = "Display Over Other Apps (Overlay)",
            description = "Allows showing the floating Hey JB orb indicator over any app.",
            granted = snapshot.hasOverlay,
            actionLabel = if (snapshot.hasOverlay) "Manage" else "Allow Overlay",
            testTag = "perm_overlay_btn",
            onActionClick = {
                PermissionUtils.safeLaunchSettingsIntent(context, PermissionUtils.buildOverlaySettingsIntent(context))
            }
        )

        PermissionControlCard(
            icon = Icons.Default.Brightness6,
            title = "Modify System Settings",
            description = "Allows voice control of screen brightness up, down, and auto-brightness.",
            granted = snapshot.hasWriteSettings,
            actionLabel = if (snapshot.hasWriteSettings) "Manage" else "Allow Modify Settings",
            testTag = "perm_write_settings_btn",
            onActionClick = {
                PermissionUtils.safeLaunchSettingsIntent(context, PermissionUtils.buildWriteSettingsIntent(context))
            }
        )

        PermissionControlCard(
            icon = Icons.Default.DoNotDisturbOn,
            title = "Do Not Disturb / Sound Access",
            description = "Allows voice commands to mute, silent, or unmute your phone ringer.",
            granted = snapshot.hasDndAccess,
            actionLabel = if (snapshot.hasDndAccess) "Manage" else "Allow DND Access",
            testTag = "perm_dnd_btn",
            onActionClick = {
                PermissionUtils.safeLaunchSettingsIntent(context, PermissionUtils.buildDndAccessIntent())
            }
        )

        PermissionControlCard(
            icon = Icons.Default.BatteryChargingFull,
            title = "Battery Optimization Exemption",
            description = "Prevents Android from pausing background wake-up standby.",
            granted = snapshot.isIgnoringBatteryOptimizations,
            actionLabel = if (snapshot.isIgnoringBatteryOptimizations) "Unrestricted" else "Allow Unrestricted",
            testTag = "perm_battery_btn",
            onActionClick = {
                PermissionUtils.safeLaunchSettingsIntent(
                    context,
                    PermissionUtils.buildBatteryOptimizationIntent(context),
                    fallback = PermissionUtils.buildBatteryOptimizationListIntent()
                )
            }
        )

        Text("Runtime Hardware & Communication Permissions", style = MaterialTheme.typography.titleMedium)

        PermissionControlCard(
            icon = Icons.Default.Mic,
            title = "Microphone (RECORD_AUDIO)",
            description = "Required for Wake-Up commands and voice control.",
            granted = snapshot.hasMicrophone,
            actionLabel = if (snapshot.hasMicrophone) "Granted" else "Grant",
            testTag = "perm_mic_btn",
            onActionClick = { runtimeLauncher.launch(PermissionUtils.allRuntimePermissions()) }
        )

        PermissionControlCard(
            icon = Icons.Default.Call,
            title = "Phone Call (CALL_PHONE)",
            description = "Required for direct voice phone calling.",
            granted = snapshot.hasCallPhone,
            actionLabel = if (snapshot.hasCallPhone) "Granted" else "Grant",
            testTag = "perm_call_btn",
            onActionClick = { runtimeLauncher.launch(PermissionUtils.allRuntimePermissions()) }
        )

        PermissionControlCard(
            icon = Icons.Default.Contacts,
            title = "Contacts (READ_CONTACTS)",
            description = "Required to call or message contacts by name.",
            granted = snapshot.hasContacts,
            actionLabel = if (snapshot.hasContacts) "Granted" else "Grant",
            testTag = "perm_contacts_btn",
            onActionClick = { runtimeLauncher.launch(PermissionUtils.allRuntimePermissions()) }
        )

        PermissionControlCard(
            icon = Icons.Default.CameraAlt,
            title = "Camera (CAMERA)",
            description = "Required for taking photos, video, and AI vision analysis.",
            granted = snapshot.hasCamera,
            actionLabel = if (snapshot.hasCamera) "Granted" else "Grant",
            testTag = "perm_camera_btn",
            onActionClick = { runtimeLauncher.launch(PermissionUtils.allRuntimePermissions()) }
        )

        PermissionControlCard(
            icon = Icons.Default.Notifications,
            title = "Notifications (POST_NOTIFICATIONS)",
            description = "Required for persistent foreground wake-service indicator.",
            granted = snapshot.hasNotifications,
            actionLabel = if (snapshot.hasNotifications) "Granted" else "Grant",
            testTag = "perm_notifications_btn",
            onActionClick = { runtimeLauncher.launch(PermissionUtils.allRuntimePermissions()) }
        )

        PermissionControlCard(
            icon = Icons.Default.Bluetooth,
            title = "Bluetooth Connect",
            description = "Allows Bluetooth headset and device awareness.",
            granted = snapshot.hasBluetoothConnect,
            actionLabel = if (snapshot.hasBluetoothConnect) "Granted" else "Grant",
            testTag = "perm_bluetooth_btn",
            onActionClick = { runtimeLauncher.launch(PermissionUtils.allRuntimePermissions()) }
        )
    }
}

@Composable
private fun PermissionControlCard(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    testTag: String,
    extraNote: String? = null,
    secondaryButtonLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
    onActionClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (granted) EmeraldActive.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline,
                RoundedCornerShape(16.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (granted) EmeraldActive else NeonCyan,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                    Text(
                        text = description,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (granted) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Granted",
                        tint = EmeraldActive,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (extraNote != null) {
                Text(
                    text = extraNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberWarn
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (granted) {
                    OutlinedButton(
                        onClick = onActionClick,
                        modifier = Modifier.testTag(testTag)
                    ) {
                        Text(actionLabel)
                    }
                } else {
                    Button(
                        onClick = onActionClick,
                        modifier = Modifier.testTag(testTag)
                    ) {
                        Text(actionLabel)
                    }
                }
                if (secondaryButtonLabel != null && onSecondaryClick != null) {
                    OutlinedButton(onClick = onSecondaryClick) {
                        Text(secondaryButtonLabel)
                    }
                }
            }
        }
    }
}
