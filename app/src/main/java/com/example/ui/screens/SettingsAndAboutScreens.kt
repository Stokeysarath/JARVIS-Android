package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.settings.JarvisSettings
import com.example.ui.components.JarvisSubScreenTopBar
import com.example.ui.components.StatusPill
import com.example.ui.navigation.JarvisRoute
import com.example.ui.theme.JarvisAmber
import com.example.ui.theme.JarvisBorderSubtle
import com.example.ui.theme.JarvisCrimson
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.JarvisEmerald
import com.example.ui.theme.JarvisIceText
import com.example.ui.theme.JarvisMutedText
import com.example.ui.theme.JarvisSurfaceCard
import com.example.voice.WakeWordStatus

@Composable
fun ControlHubScreen(
    userDisplayName: String = "Operator",
    userEmail: String? = null,
    onSignOut: () -> Unit = {},
    onNavigate: (JarvisRoute) -> Unit,
    onBack: () -> Unit
) {
    val modules = listOf(
        Triple("Conversation History", "Search and manage stored transcripts", JarvisRoute.History) to Icons.Default.History,
        Triple("Permissions & Access", "Grant microphone, accessibility, alarms, and settings", JarvisRoute.Permissions) to Icons.Default.Security,
        Triple("App Automation", "Discover apps and automate YouTube searches", JarvisRoute.AppAutomation) to Icons.Default.Apps,
        Triple("Alarms & Reminders", "Schedule exact alarms, WorkManager & Cloud reminders", JarvisRoute.AlarmsAndReminders) to Icons.Default.Alarm,
        Triple("Timers", "Multi-timer countdown workbench", JarvisRoute.Timer) to Icons.Default.Timer,
        Triple("Memory Engine", "Local Room facts, Cloud Firestore sync, and logs", JarvisRoute.Memory) to Icons.Default.Memory,
        Triple("AI Configuration", "Gemini model selection, verification, and offline mode", JarvisRoute.AiConfig) to Icons.Default.Psychology,
        Triple("Voice & Wake-Word", "Hey Jarvis foreground listener, sensitivity, and TTS", JarvisRoute.VoiceSettings) to Icons.Default.Mic,
        Triple("Privacy & Security", "Account, confirmation gates, redaction, and emergency stop", JarvisRoute.PrivacySecurity) to Icons.Default.Shield,
        Triple("About Jarvis", "Architecture, implementation status, and device notes", JarvisRoute.About) to Icons.Default.Info
    )

    Column(modifier = Modifier.fillMaxSize()) {
        JarvisSubScreenTopBar(
            title = "Jarvis Control Hub",
            subtitle = "All system engines & cloud account",
            onBack = onBack
        )

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = JarvisSurfaceCard),
                    border = BorderStroke(1.dp, JarvisCyan.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.AccountCircle, contentDescription = null, tint = JarvisCyan, modifier = Modifier.size(36.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(userDisplayName, style = MaterialTheme.typography.titleMedium, color = JarvisIceText)
                            Text(
                                userEmail ?: "Signed in with Google",
                                style = MaterialTheme.typography.bodyMedium,
                                color = JarvisMutedText
                            )
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("hub_sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sign Out")
                        }
                    }
                }
            }

            items(modules) { (meta, icon) ->
                val (title, desc, route) = meta
                Card(
                    colors = CardDefaults.cardColors(containerColor = JarvisSurfaceCard),
                    border = BorderStroke(1.dp, JarvisBorderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(route) }
                        .testTag("hub_item_${title.lowercase().replace(' ', '_')}")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(icon, contentDescription = null, tint = JarvisCyan, modifier = Modifier.size(26.dp))
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.titleMedium, color = JarvisIceText)
                            Text(desc, style = MaterialTheme.typography.bodyMedium, color = JarvisMutedText)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = JarvisMutedText)
                    }
                }
            }
        }
    }
}

@Composable
fun AiConfigurationScreen(
    settings: JarvisSettings,
    lastModelUsed: String,
    onSelectModel: (String) -> Unit,
    onToggleConcise: (Boolean) -> Unit,
    onToggleAutoVerify: (Boolean) -> Unit,
    onToggleOfflineFallback: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val models = listOf(
        Triple("gemini-4-hydrogen", "Gemini 4 Hydrogen (Default)", "Balanced speed and multi-step action reasoning with LOW thinking + automatic Lite failover."),
        Triple("gemini-3.8-flash", "Gemini 3.8 Flash", "General-purpose Flash model with LOW thinking and automatic failover."),
        Triple("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite", "Ultra-low latency model for rapid command parsing.")
    )

    Column(modifier = Modifier.fillMaxSize()) {
        JarvisSubScreenTopBar(
            title = "AI Configuration",
            subtitle = "Firebase AI Logic • Last model: $lastModelUsed",
            onBack = onBack
        )

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Text("Reasoning Model", style = MaterialTheme.typography.titleMedium, color = JarvisCyan)
            }
            items(models) { (id, label, desc) ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = JarvisSurfaceCard),
                    border = BorderStroke(1.dp, if (settings.preferredModel == id) JarvisCyan else JarvisBorderSubtle),
                    modifier = Modifier.fillMaxWidth().clickable { onSelectModel(id) }
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = settings.preferredModel == id, onClick = { onSelectModel(id) })
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(label, style = MaterialTheme.typography.titleMedium, color = JarvisIceText)
                            Text(desc, style = MaterialTheme.typography.bodyMedium, color = JarvisMutedText)
                        }
                    }
                }
            }

            item {
                SettingToggleCard(
                    title = "Concise Spoken Responses",
                    description = "Keep Jarvis spoken replies brief (1-2 sentences) while retaining detailed step logs on screen.",
                    checked = settings.conciseResponses,
                    onCheckedChange = onToggleConcise
                )
            }
            item {
                SettingToggleCard(
                    title = "Post-Action Verification",
                    description = "Inspect Android state after opening apps, setting alarms, or adjusting brightness/volume.",
                    checked = settings.autoVerifyActions,
                    onCheckedChange = onToggleAutoVerify
                )
            }
            item {
                SettingToggleCard(
                    title = "Offline Local Command Fallback",
                    description = "Handle local app launches, torch, battery, timers, and volume even without internet.",
                    checked = settings.offlineFallbackEnabled,
                    onCheckedChange = onToggleOfflineFallback
                )
            }
        }
    }
}

@Composable
fun VoiceAndWakeWordScreen(
    settings: JarvisSettings,
    wakeStatus: WakeWordStatus,
    micGranted: Boolean,
    onToggleWakeWord: (Boolean) -> Unit,
    onUpdateWakePhrase: (String) -> Unit,
    onUpdateSensitivity: (Float) -> Unit,
    onToggleBootRecovery: (Boolean) -> Unit,
    onToggleVoiceOutput: (Boolean) -> Unit,
    onUpdateSpeechRate: (Float) -> Unit,
    onUpdateSpeechPitch: (Float) -> Unit,
    onTestTts: () -> Unit,
    onTestWakeTrigger: () -> Unit,
    onOpenPermissions: () -> Unit,
    onBack: () -> Unit
) {
    var phraseDraft by rememberSaveable(settings.wakePhrase) { mutableStateOf(settings.wakePhrase) }

    Column(modifier = Modifier.fillMaxSize()) {
        JarvisSubScreenTopBar(
            title = "Voice & Wake-Word",
            subtitle = "Offline acoustic trigger + Android Speech & TTS",
            onBack = onBack
        )

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = JarvisSurfaceCard),
                    border = BorderStroke(1.dp, if (wakeStatus == WakeWordStatus.LISTENING) JarvisEmerald else JarvisBorderSubtle)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Foreground Wake-Word Service", style = MaterialTheme.typography.titleMedium, color = JarvisIceText)
                                Text("Continuously displays a persistent notification while listening locally.", style = MaterialTheme.typography.bodyMedium, color = JarvisMutedText)
                            }
                            Switch(
                                checked = settings.wakeWordEnabled,
                                onCheckedChange = onToggleWakeWord,
                                modifier = Modifier.testTag("wake_word_switch")
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        StatusPill(
                            label = "Status: ${wakeStatus.name}",
                            accent = if (wakeStatus == WakeWordStatus.LISTENING) JarvisEmerald else JarvisAmber
                        )
                        if (!micGranted) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(onClick = onOpenPermissions) {
                                Text("Grant Microphone Permission")
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = JarvisSurfaceCard),
                    border = BorderStroke(1.dp, JarvisBorderSubtle)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Wake Phrase & Sensitivity", style = MaterialTheme.typography.titleMedium, color = JarvisCyan)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = phraseDraft,
                                onValueChange = { phraseDraft = it },
                                label = { Text("Wake Phrase") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(onClick = { onUpdateWakePhrase(phraseDraft) }) { Text("Save") }
                        }
                        Text("Detection Sensitivity: ${(settings.wakeWordSensitivity * 100).toInt()}%", color = JarvisIceText)
                        Slider(
                            value = settings.wakeWordSensitivity,
                            onValueChange = onUpdateSensitivity,
                            valueRange = 0.2f..0.95f
                        )
                        OutlinedButton(onClick = onTestWakeTrigger, modifier = Modifier.fillMaxWidth()) {
                            Text("Simulate Wake-Word Trigger")
                        }
                    }
                }
            }

            item {
                SettingToggleCard(
                    title = "Opt-In Boot Recovery",
                    description = "Attempt to resume the wake-word foreground service after device reboot (requires Wake-Word enabled and mic permission).",
                    checked = settings.bootRecoveryOptIn,
                    onCheckedChange = onToggleBootRecovery
                )
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = JarvisSurfaceCard),
                    border = BorderStroke(1.dp, JarvisBorderSubtle)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Spoken Voice Output (TTS)", style = MaterialTheme.typography.titleMedium, color = JarvisIceText)
                            Switch(checked = settings.voiceOutputEnabled, onCheckedChange = onToggleVoiceOutput)
                        }
                        Text("Speech Rate: ${String.format("%.2fx", settings.speechRate)}", color = JarvisMutedText)
                        Slider(value = settings.speechRate, onValueChange = onUpdateSpeechRate, valueRange = 0.6f..1.6f)
                        Text("Voice Pitch: ${String.format("%.2fx", settings.speechPitch)}", color = JarvisMutedText)
                        Slider(value = settings.speechPitch, onValueChange = onUpdateSpeechPitch, valueRange = 0.7f..1.4f)
                        Button(onClick = onTestTts, modifier = Modifier.fillMaxWidth().testTag("test_tts_button")) {
                            Text("Test Jarvis Voice")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PrivacyAndSecurityScreen(
    settings: JarvisSettings,
    wakeStatus: WakeWordStatus,
    userDisplayName: String = "Operator",
    userEmail: String? = null,
    onSignOut: () -> Unit = {},
    onToggleConfirmation: (Boolean) -> Unit,
    onToggleRedaction: (Boolean) -> Unit,
    onToggleSaveConversations: (Boolean) -> Unit,
    onEmergencyStop: () -> Unit,
    onBack: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        JarvisSubScreenTopBar(
            title = "Privacy & Security",
            subtitle = "Explicit consent & zero hidden recording",
            onBack = onBack
        )

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = JarvisSurfaceCard),
                    border = BorderStroke(1.dp, JarvisCyan.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Google Cloud Session", style = MaterialTheme.typography.titleMedium, color = JarvisCyan)
                            Text(userDisplayName, style = MaterialTheme.typography.bodyLarge, color = JarvisIceText)
                            Text(userEmail ?: "Authenticated account", style = MaterialTheme.typography.bodyMedium, color = JarvisMutedText)
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("privacy_sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sign Out")
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = JarvisSurfaceCard),
                    border = BorderStroke(1.dp, JarvisCrimson.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Microphone Service Indicator", style = MaterialTheme.typography.titleMedium, color = JarvisIceText)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (wakeStatus == WakeWordStatus.LISTENING) {
                                "Foreground microphone service is ACTIVE with a visible notification. Audio frames are processed strictly in RAM and never saved to disk."
                            } else {
                                "Background microphone listening is OFF. Audio is only captured when you explicitly tap the mic button."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = JarvisMutedText
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = onEmergencyStop,
                            colors = ButtonDefaults.buttonColors(containerColor = JarvisCrimson, contentColor = JarvisIceText),
                            modifier = Modifier.fillMaxWidth().testTag("privacy_emergency_stop")
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Emergency Stop All Listening & Tasks")
                        }
                    }
                }
            }

            item {
                SettingToggleCard(
                    title = "Require Confirmation for Sensitive Actions",
                    description = "Prompt before cancelling alarms, clearing memory, or executing destructive operations.",
                    checked = settings.requireConfirmationForSensitive,
                    onCheckedChange = onToggleConfirmation
                )
            }

            item {
                SettingToggleCard(
                    title = "Sensitive Token Redaction",
                    description = "Automatically redact potential passwords, API keys, or PINs before persisting logs or memory.",
                    checked = settings.privacyRedactionEnabled,
                    onCheckedChange = onToggleRedaction
                )
            }

            item {
                SettingToggleCard(
                    title = "Save Conversation History Locally",
                    description = "Store conversation turns in the local Room database for follow-up context.",
                    checked = settings.saveConversationsToMemory,
                    onCheckedChange = onToggleSaveConversations
                )
            }
        }
    }
}

@Composable
fun AboutJarvisScreen(onBack: () -> Unit) {
    val sections = listOf(
        "Implemented Core Modules" to
            "• JarvisAIEngine: Firebase AI Logic (gemini-4-hydrogen + gemini-3.5-flash-lite failover) with strict JSON Action Registry.\n" +
            "• JarvisVoiceEngine: Offline AudioRecord acoustic wake-word detector, SpeechRecognizer, and TextToSpeech.\n" +
            "• AppDiscoveryEngine & JarvisAccessibilityService: Dynamic PackageManager discovery and YouTube search UI automation.\n" +
            "• SystemControlEngine: Real Volume, Brightness, Torch, Ringer, Battery, and official Settings fallbacks.\n" +
            "• AlarmEngine, TimerEngine & ReminderEngine: AlarmManager exact alarms, snooze/dismiss receiver, boot restore, WorkManager reminders.\n" +
            "• JarvisMemoryEngine: Local Room persistence with redaction and DataStore settings.",
        "Features Requiring User Authorization" to
            "• Microphone (voice & wake-word) and Notifications (alerts & FGS indicator).\n" +
            "• Accessibility Service (clicking UI buttons, YouTube automation, reading screen).\n" +
            "• Modify System Settings (direct brightness/auto-rotation changes).\n" +
            "• Exact Alarms & Full-Screen Intents (minute-accurate lock-screen alarms).\n" +
            "• Android OS-restricted toggles (Wi-Fi, Bluetooth, Airplane Mode, Hotspot) open official Android settings panels.",
        "Physical Device Testing Notes" to
            "• Wake-word detection accuracy depends on physical microphone hardware and should be calibrated on a real device.\n" +
            "• YouTube UI automation depends on the installed YouTube app's accessibility node hierarchy.\n" +
            "• Background boot recovery is subject to OEM battery optimization policies."
    )

    Column(modifier = Modifier.fillMaxSize()) {
        JarvisSubScreenTopBar(
            title = "About J.A.R.V.I.S.",
            subtitle = "Just A Rather Very Intelligent System • Native Android",
            onBack = onBack
        )

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(sections) { (title, body) ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = JarvisSurfaceCard),
                    border = BorderStroke(1.dp, JarvisBorderSubtle)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(title, style = MaterialTheme.typography.titleMedium, color = JarvisCyan)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(body, style = MaterialTheme.typography.bodyMedium, color = JarvisIceText)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingToggleCard(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = JarvisSurfaceCard),
        border = BorderStroke(1.dp, JarvisBorderSubtle)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = JarvisIceText)
                Spacer(modifier = Modifier.height(4.dp))
                Text(description, style = MaterialTheme.typography.bodyMedium, color = JarvisMutedText)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
