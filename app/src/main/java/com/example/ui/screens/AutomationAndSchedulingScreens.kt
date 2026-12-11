package com.example.ui.screens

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.automation.InstalledAppInfo
import com.example.cloud.CloudReminder
import com.example.cloud.CloudUiState
import com.example.memory.AlarmEntity
import com.example.memory.ReminderEntity
import com.example.scheduling.AlarmEngine
import com.example.scheduling.JarvisTimerItem
import com.example.scheduling.TimerEngine
import com.example.ui.components.JarvisSubScreenTopBar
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AppAutomationScreen(
    installedApps: List<InstalledAppInfo>,
    accessibilityConnected: Boolean,
    onRefreshApps: () -> Unit,
    onLaunchApp: (InstalledAppInfo) -> Unit,
    onOpenAppSettings: (InstalledAppInfo) -> Unit,
    onRunYouTubeSearch: (String) -> Unit,
    onOpenPermissions: () -> Unit,
    onBack: () -> Unit
) {
    var search by rememberSaveable { mutableStateOf("") }
    var ytQuery by rememberSaveable { mutableStateOf("Python programming tutorials") }

    val filtered = remember(installedApps, search) {
        if (search.isBlank()) installedApps
        else installedApps.filter {
            it.label.contains(search, ignoreCase = true) ||
                it.packageName.contains(search, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        JarvisSubScreenTopBar(
            title = "App Automation",
            subtitle = "${installedApps.size} launchable apps discovered",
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
                    border = BorderStroke(1.dp, if (accessibilityConnected) JarvisEmerald.copy(0.4f) else JarvisAmber.copy(0.5f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("UI Automation Service", style = MaterialTheme.typography.titleMedium, color = JarvisIceText)
                            StatusPill(
                                label = if (accessibilityConnected) "ACTIVE" else "DISABLED",
                                accent = if (accessibilityConnected) JarvisEmerald else JarvisAmber
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (accessibilityConnected) {
                                "Accessibility service is active. Jarvis can tap buttons, type queries, scroll, and verify YouTube search results."
                            } else {
                                "Enable Jarvis UI Automation in Accessibility Settings to unlock in-app tapping, typing, and result verification."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = JarvisMutedText
                        )
                        if (!accessibilityConnected) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(onClick = onOpenPermissions) {
                                Text("Configure Accessibility")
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
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("YouTube Search Automation", style = MaterialTheme.typography.titleMedium, color = JarvisCyan)
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = ytQuery,
                            onValueChange = { ytQuery = it },
                            label = { Text("Search query") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("youtube_query_input")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { onRunYouTubeSearch(ytQuery) },
                            enabled = ytQuery.isNotBlank(),
                            modifier = Modifier.fillMaxWidth().testTag("youtube_run_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Launch & Search YouTube")
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Search installed apps...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("app_search_input")
                    )
                    IconButton(onClick = onRefreshApps, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh installed apps", tint = JarvisCyan)
                    }
                }
            }

            items(filtered, key = { it.packageName }) { app ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = JarvisSurfaceCard),
                    border = BorderStroke(1.dp, JarvisBorderSubtle)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.label, style = MaterialTheme.typography.titleMedium, color = JarvisIceText)
                            Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = JarvisMutedText)
                        }
                        IconButton(onClick = { onOpenAppSettings(app) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Settings, contentDescription = "App settings for ${app.label}", tint = JarvisMutedText)
                        }
                        IconButton(onClick = { onLaunchApp(app) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open ${app.label}", tint = JarvisCyan)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AlarmsAndRemindersScreen(
    alarms: List<AlarmEntity>,
    reminders: List<ReminderEntity>,
    cloudRemindersState: CloudUiState<List<CloudReminder>> = CloudUiState.Loading,
    exactAlarmGranted: Boolean,
    onCreateAlarm: (Int, Int, String, Int) -> Unit,
    onToggleAlarm: (Long, Boolean) -> Unit,
    onDeleteAlarm: (Long) -> Unit,
    onCreateReminder: (String, Int, String) -> Unit,
    onCompleteReminder: (Long) -> Unit,
    onDeleteReminder: (Long) -> Unit,
    onToggleCloudReminder: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteCloudReminder: (String) -> Unit = {},
    onOpenPermissions: () -> Unit,
    onBack: () -> Unit
) {
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var showAlarmDialog by rememberSaveable { mutableStateOf(false) }
    var showReminderDialog by rememberSaveable { mutableStateOf(false) }

    var hourText by rememberSaveable { mutableStateOf("6") }
    var minText by rememberSaveable { mutableStateOf("00") }
    var isPm by rememberSaveable { mutableStateOf(false) }
    var alarmLabel by rememberSaveable { mutableStateOf("Morning Briefing") }
    var selectedDaysMask by rememberSaveable { mutableIntStateOf(0) }

    var reminderTitle by rememberSaveable { mutableStateOf("") }
    var reminderDelayMin by rememberSaveable { mutableStateOf("30") }

    if (showAlarmDialog) {
        val dayLabels = listOf("M", "T", "W", "T", "F", "S", "S")
        AlertDialog(
            onDismissRequest = { showAlarmDialog = false },
            title = { Text("Schedule Alarm") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = hourText,
                            onValueChange = { if (it.length <= 2) hourText = it.filter(Char::isDigit) },
                            label = { Text("Hour (1-12)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = minText,
                            onValueChange = { if (it.length <= 2) minText = it.filter(Char::isDigit) },
                            label = { Text("Min (00-59)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !isPm, onClick = { isPm = false }, label = { Text("AM") })
                        FilterChip(selected = isPm, onClick = { isPm = true }, label = { Text("PM") })
                    }
                    OutlinedTextField(
                        value = alarmLabel,
                        onValueChange = { alarmLabel = it },
                        label = { Text("Label") },
                        singleLine = true
                    )
                    Text("Repeat weekdays (optional)", style = MaterialTheme.typography.labelSmall, color = JarvisMutedText)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        dayLabels.forEachIndexed { idx, d ->
                            val bit = 1 shl idx
                            FilterChip(
                                selected = (selectedDaysMask and bit) != 0,
                                onClick = { selectedDaysMask = selectedDaysMask xor bit },
                                label = { Text(d) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val h12 = (hourText.toIntOrNull() ?: 6).coerceIn(1, 12)
                        val m = (minText.toIntOrNull() ?: 0).coerceIn(0, 59)
                        val h24 = when {
                            !isPm && h12 == 12 -> 0
                            isPm && h12 != 12 -> h12 + 12
                            else -> h12
                        }
                        onCreateAlarm(h24, m, alarmLabel, selectedDaysMask)
                        showAlarmDialog = false
                    },
                    modifier = Modifier.testTag("save_alarm_button")
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAlarmDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showReminderDialog) {
        AlertDialog(
            onDismissRequest = { showReminderDialog = false },
            title = { Text("New Reminder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = reminderTitle,
                        onValueChange = { reminderTitle = it },
                        label = { Text("Remind me to...") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = reminderDelayMin,
                        onValueChange = { reminderDelayMin = it.filter(Char::isDigit) },
                        label = { Text("In how many minutes") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (reminderTitle.isNotBlank()) {
                            onCreateReminder(reminderTitle, reminderDelayMin.toIntOrNull() ?: 15, "")
                            reminderTitle = ""
                            showReminderDialog = false
                        }
                    },
                    modifier = Modifier.testTag("save_reminder_button")
                ) { Text("Schedule") }
            },
            dismissButton = {
                TextButton(onClick = { showReminderDialog = false }) { Text("Cancel") }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        JarvisSubScreenTopBar(
            title = "Alarms & Reminders",
            subtitle = if (exactAlarmGranted) "Exact Alarm scheduling ready" else "Exact Alarm permission needed",
            onBack = onBack
        )

        if (!exactAlarmGranted) {
            Card(
                colors = CardDefaults.cardColors(containerColor = JarvisAmber.copy(alpha = 0.14f)),
                border = BorderStroke(1.dp, JarvisAmber.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Grant Exact Alarm permission for minute-accurate alarms.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = JarvisIceText,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onOpenPermissions) { Text("Grant") }
                }
            }
        }

        TabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Alarms (${alarms.size})") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Reminders (${reminders.size})") })
        }

        if (tabIndex == 0) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = { showAlarmDialog = true },
                    modifier = Modifier.testTag("add_alarm_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("New Alarm")
                }
            }
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (alarms.isEmpty()) {
                    item {
                        Text("No alarms scheduled. Ask Jarvis \"Wake me up at 6 AM tomorrow\" or tap New Alarm.", color = JarvisMutedText)
                    }
                }
                items(alarms, key = { it.id }) { alarm ->
                    val nextStr = SimpleDateFormat("EEE, MMM d h:mm a", Locale.getDefault()).format(Date(alarm.triggerAtMillis))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = JarvisSurfaceCard),
                        border = BorderStroke(1.dp, JarvisBorderSubtle)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = AlarmEngine.formatTime(alarm.hour, alarm.minute),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = if (alarm.enabled) JarvisCyan else JarvisMutedText,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(alarm.label, style = MaterialTheme.typography.bodyLarge, color = JarvisIceText)
                                Text(
                                    if (alarm.enabled) "Next: $nextStr" else "Disabled",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = JarvisMutedText
                                )
                            }
                            Switch(
                                checked = alarm.enabled,
                                onCheckedChange = { onToggleAlarm(alarm.id, it) }
                            )
                            IconButton(onClick = { onDeleteAlarm(alarm.id) }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete alarm", tint = JarvisCrimson)
                            }
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = { showReminderDialog = true },
                    modifier = Modifier.testTag("add_reminder_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("New Reminder")
                }
            }
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (reminders.isEmpty()) {
                    item {
                        Text("No reminders yet. Say \"Remind me to study at 8 tonight\" or tap New Reminder.", color = JarvisMutedText)
                    }
                }
                items(reminders, key = { it.id }) { rem ->
                    val dueStr = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(rem.triggerAtMillis))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = JarvisSurfaceCard),
                        border = BorderStroke(1.dp, JarvisBorderSubtle)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rem.title, style = MaterialTheme.typography.titleMedium, color = JarvisIceText)
                                Text(
                                    if (rem.completed) "Completed" else "Due: $dueStr",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (rem.completed) JarvisEmerald else JarvisCyan
                                )
                            }
                            if (!rem.completed) {
                                IconButton(onClick = { onCompleteReminder(rem.id) }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Default.Check, contentDescription = "Complete reminder", tint = JarvisEmerald)
                                }
                            }
                            IconButton(onClick = { onDeleteReminder(rem.id) }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete reminder", tint = JarvisCrimson)
                            }
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "CLOUD SYNCED REMINDERS",
                        style = MaterialTheme.typography.labelMedium,
                        color = JarvisCyan
                    )
                }

                when (cloudRemindersState) {
                    is CloudUiState.Loading -> {
                        item {
                            Text("Syncing cloud reminders...", color = JarvisMutedText)
                        }
                    }
                    is CloudUiState.Error -> {
                        item {
                            Text(cloudRemindersState.message, color = JarvisCrimson)
                        }
                    }
                    is CloudUiState.Success -> {
                        val cloudRems = cloudRemindersState.data
                        if (cloudRems.isEmpty()) {
                            item {
                                Text("No cloud-synced reminders yet. New reminders sync automatically.", color = JarvisMutedText)
                            }
                        } else {
                            items(cloudRems, key = { "cloud_${it.id}" }) { rem ->
                                val dueStr = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(rem.triggerAtMs))
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = JarvisSurfaceCard),
                                    border = BorderStroke(1.dp, JarvisCyan.copy(alpha = 0.35f))
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(rem.title, style = MaterialTheme.typography.titleMedium, color = JarvisIceText)
                                            Text(
                                                if (rem.completed) "CLOUD • Completed" else "CLOUD • Due: $dueStr",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (rem.completed) JarvisEmerald else JarvisCyan
                                            )
                                        }
                                        IconButton(
                                            onClick = { onToggleCloudReminder(rem.id, !rem.completed) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = if (rem.completed) "Mark incomplete" else "Complete cloud reminder",
                                                tint = if (rem.completed) JarvisEmerald else JarvisMutedText
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteCloudReminder(rem.id) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete cloud reminder", tint = JarvisCrimson)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TimerScreen(
    timers: List<JarvisTimerItem>,
    onStartTimer: (Int, String) -> Unit,
    onToggleTimer: (String) -> Unit,
    onResetTimer: (String) -> Unit,
    onCancelTimer: (String) -> Unit,
    onBack: () -> Unit
) {
    var minutesInput by rememberSaveable { mutableStateOf("15") }
    var labelInput by rememberSaveable { mutableStateOf("Focus Sprint") }

    Column(modifier = Modifier.fillMaxSize()) {
        JarvisSubScreenTopBar(
            title = "Timer Engine",
            subtitle = "${timers.count { it.isRunning }} running",
            onBack = onBack
        )

        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1 to "1m", 5 to "5m", 10 to "10m", 15 to "15m").forEach { (mins, text) ->
                    OutlinedButton(
                        onClick = { onStartTimer(mins * 60, "$text Timer") },
                        modifier = Modifier.weight(1f).testTag("preset_timer_$mins")
                    ) { Text(text) }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = minutesInput,
                    onValueChange = { minutesInput = it.filter(Char::isDigit) },
                    label = { Text("Minutes") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.width(100.dp)
                )
                OutlinedTextField(
                    value = labelInput,
                    onValueChange = { labelInput = it },
                    label = { Text("Label") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val mins = (minutesInput.toIntOrNull() ?: 5).coerceAtLeast(1)
                        onStartTimer(mins * 60, labelInput.ifBlank { "$mins min timer" })
                    },
                    modifier = Modifier.height(52.dp).testTag("start_custom_timer_button")
                ) {
                    Text("Start")
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (timers.isEmpty()) {
                item {
                    Text("No active timers. Tap a preset or ask Jarvis \"Set a timer for 15 minutes\".", color = JarvisMutedText)
                }
            }
            items(timers, key = { it.id }) { timer ->
                val progress = if (timer.totalSeconds > 0) {
                    timer.remainingSeconds.toFloat() / timer.totalSeconds.toFloat()
                } else 0f

                Card(
                    colors = CardDefaults.cardColors(containerColor = JarvisSurfaceCard),
                    border = BorderStroke(1.dp, if (timer.isCompleted) JarvisEmerald else JarvisBorderSubtle),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(timer.label, style = MaterialTheme.typography.titleMedium, color = JarvisIceText)
                                Text(
                                    TimerEngine.formatSeconds(timer.remainingSeconds),
                                    style = MaterialTheme.typography.displayMedium,
                                    color = if (timer.isCompleted) JarvisEmerald else JarvisCyan
                                )
                            }
                            Row {
                                if (!timer.isCompleted) {
                                    IconButton(onClick = { onToggleTimer(timer.id) }, modifier = Modifier.size(48.dp)) {
                                        Icon(
                                            imageVector = if (timer.isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = if (timer.isRunning) "Pause timer" else "Resume timer",
                                            tint = JarvisCyan
                                        )
                                    }
                                }
                                IconButton(onClick = { onResetTimer(timer.id) }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Reset timer", tint = JarvisCobalt)
                                }
                                IconButton(onClick = { onCancelTimer(timer.id) }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "Cancel timer", tint = JarvisCrimson)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { progress },
                            color = if (timer.isCompleted) JarvisEmerald else JarvisCyan,
                            trackColor = JarvisBorderSubtle,
                            modifier = Modifier.fillMaxWidth().height(6.dp)
                        )
                    }
                }
            }
        }
    }
}
