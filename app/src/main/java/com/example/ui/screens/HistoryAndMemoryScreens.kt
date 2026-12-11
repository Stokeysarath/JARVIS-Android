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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.example.cloud.CloudMemory
import com.example.cloud.CloudUiState
import com.example.memory.ActionLogEntity
import com.example.memory.AppUsageEntity
import com.example.memory.ConversationMessageEntity
import com.example.memory.MemoryFactEntity
import com.example.ui.components.ConversationCard
import com.example.ui.components.JarvisSubScreenTopBar
import com.example.ui.theme.JarvisBorderSubtle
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
fun ConversationHistoryScreen(
    messages: List<ConversationMessageEntity>,
    onDeleteMessage: (Long) -> Unit,
    onClearAll: () -> Unit,
    onBack: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    val filtered = remember(messages, query) {
        if (query.isBlank()) messages.reversed()
        else messages.filter {
            it.content.contains(query, ignoreCase = true) ||
                it.actionSummary?.contains(query, ignoreCase = true) == true
        }.reversed()
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear Conversation History?") },
            text = { Text("All locally saved Jarvis conversation turns will be permanently deleted.") },
            confirmButton = {
                Button(onClick = {
                    onClearAll()
                    confirmClear = false
                }) { Text("Clear All") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        JarvisSubScreenTopBar(
            title = "Conversation History",
            subtitle = "${messages.size} stored message(s)",
            onBack = onBack
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search conversations...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("history_search_input")
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                onClick = { confirmClear = true },
                enabled = messages.isNotEmpty(),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("history_clear_all_button")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteSweep,
                    contentDescription = "Clear all conversation history",
                    tint = JarvisCrimson
                )
            }
        }

        if (filtered.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("No conversation records match your search.", color = JarvisMutedText)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { it.id }) { msg ->
                    Row(verticalAlignment = Alignment.Top) {
                        ConversationCard(message = msg, modifier = Modifier.weight(1f))
                        IconButton(
                            onClick = { onDeleteMessage(msg.id) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete message",
                                tint = JarvisMutedText
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MemoryManagementScreen(
    facts: List<MemoryFactEntity>,
    frequentApps: List<AppUsageEntity>,
    actionLogs: List<ActionLogEntity>,
    cloudMemoriesState: CloudUiState<List<CloudMemory>> = CloudUiState.Loading,
    cloudStatusMessage: String? = null,
    isCloudSyncing: Boolean = false,
    onAddFact: (String, String, String) -> Unit,
    onDeleteFact: (Long) -> Unit,
    onClearMemories: () -> Unit,
    onClearLogs: () -> Unit,
    onSyncLocalToCloud: () -> Unit = {},
    onAddCloudMemory: (String, String, String) -> Unit = { _, _, _ -> },
    onDeleteCloudMemory: (String) -> Unit = {},
    onDismissCloudStatus: () -> Unit = {},
    onBack: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var addToCloudMode by rememberSaveable { mutableStateOf(false) }
    var newKey by rememberSaveable { mutableStateOf("") }
    var newVal by rememberSaveable { mutableStateOf("") }
    var search by rememberSaveable { mutableStateOf("") }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(if (addToCloudMode) "Add Cloud Memory" else "Add Local Memory") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newKey,
                        onValueChange = { if (it.length <= 80) newKey = it },
                        label = { Text("Topic / Key (max 80 chars)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newVal,
                        onValueChange = { if (it.length <= 500) newVal = it },
                        label = { Text("Detail / Preference (max 500 chars)") }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newKey.isNotBlank() && newVal.isNotBlank()) {
                            if (addToCloudMode) {
                                onAddCloudMemory("preference", newKey, newVal)
                            } else {
                                onAddFact("preference", newKey, newVal)
                            }
                            newKey = ""
                            newVal = ""
                            showAddDialog = false
                        }
                    },
                    modifier = Modifier.testTag("memory_save_button")
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        JarvisSubScreenTopBar(
            title = "Memory Engine",
            subtitle = "Room local storage + Cloud Firestore sync",
            onBack = onBack
        )

        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Local (${facts.size})") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Cloud") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Apps") })
            Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("Logs") })
        }

        when (selectedTab) {
            0 -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Filter memories...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            addToCloudMode = false
                            showAddDialog = true
                        },
                        modifier = Modifier.testTag("memory_add_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add")
                    }
                }

                val filteredFacts = facts.filter {
                    search.isBlank() || it.key.contains(search, true) || it.value.contains(search, true)
                }

                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(filteredFacts, key = { it.id }) { fact ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = JarvisSurfaceCard),
                            border = BorderStroke(1.dp, JarvisBorderSubtle)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(fact.key, style = MaterialTheme.typography.titleMedium, color = JarvisCyan)
                                    Text(fact.value, style = MaterialTheme.typography.bodyMedium, color = JarvisIceText)
                                    Text(fact.category.uppercase(), style = MaterialTheme.typography.labelSmall, color = JarvisMutedText)
                                }
                                IconButton(
                                    onClick = { onDeleteFact(fact.id) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete memory", tint = JarvisCrimson)
                                }
                            }
                        }
                    }
                }

                if (facts.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onClearMemories,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .testTag("memory_clear_all_button")
                    ) {
                        Text("Clear All Saved Memories", color = JarvisCrimson)
                    }
                }
            }

            1 -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (!cloudStatusMessage.isNullOrBlank()) {
                        Surface(
                            color = JarvisCyan.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, JarvisCyan.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = cloudStatusMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = JarvisIceText,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onDismissCloudStatus) {
                                    Text("OK", color = JarvisCyan)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onSyncLocalToCloud,
                            enabled = !isCloudSyncing,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cloud_sync_local_button")
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isCloudSyncing) "Syncing..." else "Sync Local")
                        }
                        Button(
                            onClick = {
                                addToCloudMode = true
                                showAddDialog = true
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cloud_memory_add_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Cloud")
                        }
                    }

                    when (cloudMemoriesState) {
                        is CloudUiState.Loading -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(color = JarvisCyan)
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("Connecting to Cloud Firestore...", color = JarvisMutedText)
                            }
                        }

                        is CloudUiState.Error -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = cloudMemoriesState.message,
                                    color = JarvisCrimson,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }

                        is CloudUiState.Success -> {
                            val cloudMemories = cloudMemoriesState.data
                            if (cloudMemories.isEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        "No memories synced to Cloud Firestore yet. Tap Sync Local or Add Cloud.",
                                        color = JarvisMutedText
                                    )
                                }
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    items(cloudMemories, key = { it.id }) { mem ->
                                        Card(
                                            colors = CardDefaults.cardColors(containerColor = JarvisSurfaceCard),
                                            border = BorderStroke(1.dp, JarvisCyan.copy(alpha = 0.35f))
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(14.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(mem.memoryKey, style = MaterialTheme.typography.titleMedium, color = JarvisCyan)
                                                    Text(mem.memoryValue, style = MaterialTheme.typography.bodyMedium, color = JarvisIceText)
                                                    Text(
                                                        "CLOUD • ${mem.safeCategory.name.uppercase()}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = JarvisEmerald
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { onDeleteCloudMemory(mem.id) },
                                                    modifier = Modifier.size(48.dp)
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Delete cloud memory", tint = JarvisCrimson)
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

            2 -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (frequentApps.isEmpty()) {
                        item {
                            Text("Launch apps through Jarvis to build local frequency telemetry.", color = JarvisMutedText)
                        }
                    }
                    items(frequentApps, key = { it.packageName }) { usage ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = JarvisSurfaceCard),
                            border = BorderStroke(1.dp, JarvisBorderSubtle)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(usage.appLabel, style = MaterialTheme.typography.titleMedium, color = JarvisIceText)
                                    Text(usage.packageName, style = MaterialTheme.typography.labelSmall, color = JarvisMutedText)
                                }
                                Text("${usage.launchCount} launches", style = MaterialTheme.typography.labelMedium, color = JarvisCyan)
                            }
                        }
                    }
                }
            }

            else -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(actionLogs, key = { it.id }) { log ->
                            val timeStr = SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()).format(Date(log.timestampMs))
                            Card(
                                colors = CardDefaults.cardColors(containerColor = JarvisSurfaceCard),
                                border = BorderStroke(1.dp, JarvisBorderSubtle)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            if (log.succeeded) "SUCCEEDED" else "FAILED",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (log.succeeded) JarvisEmerald else JarvisCrimson
                                        )
                                        Text(timeStr, style = MaterialTheme.typography.labelSmall, color = JarvisMutedText)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(log.goal, style = MaterialTheme.typography.titleMedium, color = JarvisIceText)
                                    Text(log.stepsSummary, style = MaterialTheme.typography.labelSmall, color = JarvisCyan)
                                    Text(log.verificationNote, style = MaterialTheme.typography.bodyMedium, color = JarvisMutedText)
                                }
                            }
                        }
                    }
                    if (actionLogs.isNotEmpty()) {
                        OutlinedButton(
                            onClick = onClearLogs,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Text("Clear Execution Logs", color = JarvisCrimson)
                        }
                    }
                }
            }
        }
    }
}
