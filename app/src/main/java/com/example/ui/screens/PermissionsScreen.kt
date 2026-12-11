package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.core.permissions.PermissionManager
import com.example.core.permissions.PermissionStatusSnapshot
import com.example.ui.components.JarvisSubScreenTopBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.JarvisAmber
import com.example.ui.theme.JarvisBorderSubtle
import com.example.ui.theme.JarvisEmerald
import com.example.ui.theme.JarvisIceText
import com.example.ui.theme.JarvisMutedText
import com.example.ui.theme.JarvisSurfaceCard

private data class PermissionEntry(
    val id: String,
    val title: String,
    val granted: Boolean,
    val reason: String,
    val actionLabel: String,
    val onGrant: () -> Unit
)

@Composable
fun PermissionsAndAccessScreen(
    snapshot: PermissionStatusSnapshot,
    permissionManager: PermissionManager,
    onRefresh: () -> Unit,
    onLaunchSettings: (Intent) -> Unit,
    onBack: () -> Unit
) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onRefresh()
    }

    val runtimeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onRefresh()
    }

    val entries = listOf(
        PermissionEntry(
            id = "mic",
            title = "Microphone (RECORD_AUDIO)",
            granted = snapshot.microphoneGranted,
            reason = "Required for voice command speech recognition and user-enabled 'Hey Jarvis' wake-word listening.",
            actionLabel = "Grant Microphone",
            onGrant = { runtimeLauncher.launch(Manifest.permission.RECORD_AUDIO) }
        ),
        PermissionEntry(
            id = "notifications",
            title = "Notifications (POST_NOTIFICATIONS)",
            granted = snapshot.notificationsGranted,
            reason = "Required for persistent wake-word indicator, alarm alerts, timers, and scheduled reminders.",
            actionLabel = "Grant Notifications",
            onGrant = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    runtimeLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        ),
        PermissionEntry(
            id = "a11y",
            title = "Accessibility Service",
            granted = snapshot.accessibilityEnabled,
            reason = "User-authorized access for clicking buttons, entering YouTube searches, scrolling, and verifying screen state.",
            actionLabel = "Open Accessibility Settings",
            onGrant = { onLaunchSettings(permissionManager.accessibilitySettingsIntent()) }
        ),
        PermissionEntry(
            id = "write_settings",
            title = "Modify System Settings",
            granted = snapshot.writeSettingsGranted,
            reason = "Allows Jarvis to directly set screen brightness and auto-rotation without falling back to Display settings.",
            actionLabel = "Allow System Settings",
            onGrant = { onLaunchSettings(permissionManager.writeSettingsIntent()) }
        ),
        PermissionEntry(
            id = "exact_alarm",
            title = "Schedule Exact Alarms",
            granted = snapshot.exactAlarmGranted,
            reason = "Ensures alarms ring at the exact requested minute rather than being delayed by OS batching.",
            actionLabel = "Allow Exact Alarms",
            onGrant = { onLaunchSettings(permissionManager.exactAlarmSettingsIntent()) }
        ),
        PermissionEntry(
            id = "full_screen",
            title = "Full-Screen Alarm Intent",
            granted = snapshot.fullScreenIntentGranted,
            reason = "Displays the Snooze/Dismiss alarm screen immediately over the lock screen when an alarm triggers.",
            actionLabel = "Allow Full-Screen Alerts",
            onGrant = { onLaunchSettings(permissionManager.fullScreenIntentSettingsIntent()) }
        ),
        PermissionEntry(
            id = "bluetooth",
            title = "Bluetooth Connect",
            granted = snapshot.bluetoothGranted,
            reason = "Allows Jarvis to read Bluetooth adapter status accurately on Android 12+.",
            actionLabel = "Grant Bluetooth",
            onGrant = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runtimeLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                }
            }
        ),
        PermissionEntry(
            id = "camera",
            title = "Camera Hardware (Torch)",
            granted = snapshot.cameraGranted,
            reason = "Optional permission associated with camera flash inspection and torch operations.",
            actionLabel = "Grant Camera",
            onGrant = { runtimeLauncher.launch(Manifest.permission.CAMERA) }
        ),
        PermissionEntry(
            id = "dnd",
            title = "Do Not Disturb Policy Access",
            granted = snapshot.dndPolicyGranted,
            reason = "Allows Jarvis to switch ringer mode to Silent and adjust notification policies when requested.",
            actionLabel = "Open DND Access",
            onGrant = { onLaunchSettings(permissionManager.dndPolicySettingsIntent()) }
        ),
        PermissionEntry(
            id = "battery",
            title = "Battery Optimization Exemption",
            granted = snapshot.ignoringBatteryOptimizations,
            reason = "Helps prevent Android from suspending the foreground wake-word service or delayed background tasks.",
            actionLabel = "Battery Settings",
            onGrant = { onLaunchSettings(permissionManager.batteryOptimizationSettingsIntent()) }
        )
    )

    Column(modifier = Modifier.fillMaxSize()) {
        JarvisSubScreenTopBar(
            title = "Permissions & System Access",
            subtitle = "${snapshot.grantedCount} of ${snapshot.totalCount} capabilities active",
            onBack = onBack
        )

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(entries, key = { it.id }) { item ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = JarvisSurfaceCard),
                    border = BorderStroke(1.dp, JarvisBorderSubtle)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = JarvisIceText,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(
                                label = if (item.granted) "GRANTED" else "ACTION NEEDED",
                                accent = if (item.granted) JarvisEmerald else JarvisAmber
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = item.reason,
                            style = MaterialTheme.typography.bodyMedium,
                            color = JarvisMutedText
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        if (!item.granted) {
                            Button(
                                onClick = item.onGrant,
                                modifier = Modifier.testTag("grant_perm_${item.id}")
                            ) {
                                Text(item.actionLabel)
                            }
                        } else {
                            OutlinedButton(
                                onClick = item.onGrant,
                                modifier = Modifier.testTag("manage_perm_${item.id}")
                            ) {
                                Text("Review in Settings")
                            }
                        }
                    }
                }
            }
        }
    }
}
