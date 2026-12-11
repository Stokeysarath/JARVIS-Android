package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.context.DeviceContextSnapshot
import com.example.core.permissions.PermissionStatusSnapshot
import com.example.memory.ConversationMessageEntity
import com.example.ui.PendingConfirmation
import com.example.ui.components.AudioWaveform
import com.example.ui.components.ConversationCard
import com.example.ui.components.JarvisCoreOrb
import com.example.ui.components.StatusPill
import com.example.ui.theme.JarvisAmber
import com.example.ui.theme.JarvisBorderSubtle
import com.example.ui.theme.JarvisCobalt
import com.example.ui.theme.JarvisCrimson
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.JarvisEmerald
import com.example.ui.theme.JarvisIceText
import com.example.ui.theme.JarvisMutedText
import com.example.ui.theme.JarvisSurfaceCard
import com.example.ui.theme.JarvisSurfaceElevated
import com.example.voice.AssistantActivityState
import com.example.voice.WakeWordStatus

@Composable
fun HomeScreen(
    activityState: AssistantActivityState,
    wakeStatus: WakeWordStatus,
    waveformLevels: List<Float>,
    partialSpeech: String,
    activeStepLabel: String?,
    conversations: List<ConversationMessageEntity>,
    permissionSnapshot: PermissionStatusSnapshot,
    deviceContext: DeviceContextSnapshot,
    torchEnabled: Boolean,
    errorBanner: String?,
    pendingConfirmation: PendingConfirmation?,
    pendingMemoryPrompt: Pair<String, String>?,
    userDisplayName: String = "Operator",
    onActivateMic: () -> Unit,
    onSubmitText: (String) -> Unit,
    onEmergencyStop: () -> Unit,
    onDismissError: () -> Unit,
    onConfirmPending: () -> Unit,
    onDismissPending: () -> Unit,
    onApproveMemory: () -> Unit,
    onDismissMemory: () -> Unit,
    onToggleTorch: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenAlarms: () -> Unit,
    onOpenTimers: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenControlCenter: () -> Unit
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(conversations.size) {
        if (conversations.isNotEmpty()) {
            listState.animateScrollToItem(conversations.lastIndex)
        }
    }

    if (pendingConfirmation != null) {
        AlertDialog(
            onDismissRequest = onDismissPending,
            title = { Text("Confirm Sensitive Action") },
            text = {
                Text(
                    "Jarvis is ready to execute: ${
                        pendingConfirmation.sensitiveActions.joinToString {
                            it.intent.lowercase().replace('_', ' ')
                        }
                    }. Proceed?"
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmPending,
                    modifier = Modifier.testTag("confirm_sensitive_action_button")
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissPending) {
                    Text("Cancel")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Top HUD Status Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "J.A.R.V.I.S.",
                    style = MaterialTheme.typography.titleLarge,
                    color = JarvisCyan,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (deviceContext.isOnline) "ONLINE • GEMINI AI • $userDisplayName" else "OFFLINE • LOCAL MODE • $userDisplayName",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisMutedText
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onOpenHistory,
                    modifier = Modifier.size(48.dp).testTag("home_history_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = "Conversation history",
                        tint = JarvisIceText
                    )
                }
                IconButton(
                    onClick = onOpenControlCenter,
                    modifier = Modifier.size(48.dp).testTag("home_hub_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "All Jarvis modules and settings",
                        tint = JarvisCyan
                    )
                }
                FilledIconButton(
                    onClick = onEmergencyStop,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = JarvisCrimson.copy(alpha = 0.2f),
                        contentColor = JarvisCrimson
                    ),
                    modifier = Modifier.size(48.dp).testTag("home_emergency_stop")
                ) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = stringResource(R.string.jarvis_stop_cd)
                    )
                }
            }
        }

        // Telemetry status pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatusPill(
                label = when (wakeStatus) {
                    WakeWordStatus.LISTENING -> "HEY JARVIS: ON"
                    WakeWordStatus.PAUSED_FOR_COMMAND -> "WAKE: PAUSED"
                    WakeWordStatus.PERMISSION_REQUIRED -> "WAKE: MIC NEEDED"
                    else -> "WAKE: STANDBY"
                },
                accent = if (wakeStatus == WakeWordStatus.LISTENING) JarvisEmerald else JarvisMutedText,
                onClick = onOpenControlCenter
            )
            StatusPill(
                label = "CLOUD SYNC",
                accent = JarvisCyan,
                onClick = onOpenControlCenter
            )
            StatusPill(
                label = "ACCESS ${permissionSnapshot.grantedCount}/${permissionSnapshot.totalCount}",
                accent = if (permissionSnapshot.coreVoiceReady) JarvisCyan else JarvisAmber,
                onClick = onOpenPermissions
            )
            if (deviceContext.batteryPercent >= 0) {
                StatusPill(
                    label = "BAT ${deviceContext.batteryPercent}%",
                    accent = if (deviceContext.batteryPercent > 20) JarvisCobalt else JarvisCrimson
                )
            }
            StatusPill(
                label = if (permissionSnapshot.accessibilityEnabled) "A11Y ACTIVE" else "A11Y OFF",
                accent = if (permissionSnapshot.accessibilityEnabled) JarvisEmerald else JarvisAmber,
                onClick = onOpenPermissions
            )
        }

        // Error or notification banner
        AnimatedVisibility(visible = !errorBanner.isNullOrBlank()) {
            Surface(
                color = JarvisCrimson.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, JarvisCrimson.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = errorBanner.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = JarvisIceText,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismissError) {
                        Text("Dismiss", color = JarvisCyan)
                    }
                }
            }
        }

        // Optional memory approval card
        AnimatedVisibility(visible = pendingMemoryPrompt != null) {
            pendingMemoryPrompt?.let { (key, value) ->
                Surface(
                    color = JarvisSurfaceElevated,
                    border = BorderStroke(1.dp, JarvisCyan.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Remember this preference?", style = MaterialTheme.typography.labelMedium, color = JarvisCyan)
                            Text("$key: $value", style = MaterialTheme.typography.bodyMedium, color = JarvisIceText)
                        }
                        TextButton(onClick = onDismissMemory) { Text("No") }
                        Button(onClick = onApproveMemory) { Text("Save") }
                    }
                }
            }
        }

        // Core HUD Orb + Waveform
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 4.dp, start = 16.dp, end = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            JarvisCoreOrb(
                state = activityState,
                onActivateMic = onActivateMic
            )
            Spacer(modifier = Modifier.height(6.dp))
            AudioWaveform(
                levels = waveformLevels,
                state = activityState,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
            if (partialSpeech.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "\"$partialSpeech\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = JarvisEmerald
                )
            } else if (!activeStepLabel.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = activeStepLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = JarvisAmber
                )
            }
        }

        // Quick Action Shortcuts
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickShortcutChip(
                icon = Icons.Default.FlashlightOn,
                label = if (torchEnabled) "Torch On" else "Torch",
                onClick = onToggleTorch,
                tag = "shortcut_torch"
            )
            QuickShortcutChip(
                icon = Icons.Default.Alarm,
                label = "Alarms",
                onClick = onOpenAlarms,
                tag = "shortcut_alarms"
            )
            QuickShortcutChip(
                icon = Icons.Default.Timer,
                label = "Timers",
                onClick = onOpenTimers,
                tag = "shortcut_timers"
            )
            QuickShortcutChip(
                icon = Icons.Default.PlayArrow,
                label = "YouTube AI",
                onClick = { onSubmitText("Open YouTube and search for Android AI agent development") },
                tag = "shortcut_youtube"
            )
            QuickShortcutChip(
                icon = Icons.Default.Apps,
                label = "Apps",
                onClick = onOpenApps,
                tag = "shortcut_apps"
            )
            QuickShortcutChip(
                icon = Icons.Default.BatteryChargingFull,
                label = "Battery",
                onClick = { onSubmitText("Check my battery level and system status") },
                tag = "shortcut_battery"
            )
            QuickShortcutChip(
                icon = Icons.Default.Security,
                label = "Permissions",
                onClick = onOpenPermissions,
                tag = "shortcut_permissions"
            )
        }

        // Conversation Feed
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (conversations.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Ready for your command.",
                        style = MaterialTheme.typography.titleMedium,
                        color = JarvisIceText
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tap the core to speak or try a command below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = JarvisMutedText
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            onSubmitText("Set an alarm for 6 AM tomorrow, then open YouTube and search for Android AI agent development")
                        },
                        border = BorderStroke(1.dp, JarvisCyan.copy(alpha = 0.5f))
                    ) {
                        Text("Try: 6 AM Alarm + YouTube Search", color = JarvisCyan)
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(conversations.takeLast(30), key = { it.id }) { msg ->
                        ConversationCard(message = msg)
                    }
                }
            }
        }

        // Command Input Dock
        Surface(
            color = JarvisSurfaceCard,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, JarvisBorderSubtle),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledIconButton(
                    onClick = onActivateMic,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = JarvisCyan,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = CircleShape,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("home_mic_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = stringResource(R.string.jarvis_mic_cd)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Ask Jarvis to act or answer...", color = JarvisMutedText) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank()) {
                                onSubmitText(inputText)
                                inputText = ""
                            }
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = JarvisCyan,
                        unfocusedBorderColor = JarvisBorderSubtle,
                        focusedTextColor = JarvisIceText,
                        unfocusedTextColor = JarvisIceText
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_text_input")
                )
                Spacer(modifier = Modifier.width(8.dp))
                FilledIconButton(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            onSubmitText(inputText)
                            inputText = ""
                        }
                    },
                    enabled = inputText.isNotBlank(),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = JarvisCobalt,
                        contentColor = JarvisIceText
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("home_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send command"
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickShortcutChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tag: String
) {
    AssistChip(
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = JarvisCyan,
                modifier = Modifier.size(16.dp)
            )
        },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = JarvisSurfaceCard,
            labelColor = JarvisIceText
        ),
        border = BorderStroke(1.dp, JarvisBorderSubtle),
        modifier = Modifier.testTag(tag)
    )
}
