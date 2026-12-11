package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.cloud.JarvisCloudRepository
import com.example.core.firebase.configureAppCheck
import com.example.ui.JarvisViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.attemptAutoSignIn
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.signOutFromJarvis
import com.example.ui.cloud.CloudSyncViewModel
import com.example.ui.navigation.JarvisRoute
import com.example.ui.screens.AboutJarvisScreen
import com.example.ui.screens.AiConfigurationScreen
import com.example.ui.screens.AlarmsAndRemindersScreen
import com.example.ui.screens.AppAutomationScreen
import com.example.ui.screens.ControlHubScreen
import com.example.ui.screens.ConversationHistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MemoryManagementScreen
import com.example.ui.screens.PermissionsAndAccessScreen
import com.example.ui.screens.PrivacyAndSecurityScreen
import com.example.ui.screens.TimerScreen
import com.example.ui.screens.VoiceAndWakeWordScreen
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.JarvisDeepNavy
import com.example.ui.theme.JarvisMutedText
import com.example.ui.theme.JarvisSurfaceElevated
import com.example.ui.theme.JarvisTheme
import com.example.ui.theme.JarvisVoidBlack
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            JarvisTheme {
                JarvisAppGate()
            }
        }
    }
}

@Composable
fun JarvisAppGate() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var isAutoChecking by remember { mutableStateOf(auth.currentUser == null) }

    LaunchedEffect(Unit) {
        if (auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { isAutoChecking = false },
                onUnauthenticated = { isAutoChecking = false },
                scope = scope
            )
        } else {
            isAutoChecking = false
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { isAutoChecking = false },
            isAutoChecking = isAutoChecking
        )
    } else {
        val uid = user.uid
        val displayName = user.displayName?.takeIf { it.isNotBlank() } ?: user.email ?: "Operator"
        val email = user.email
        key(uid) {
            val jarvisViewModel: JarvisViewModel = viewModel(key = uid)
            val cloudViewModel: CloudSyncViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        CloudSyncViewModel(JarvisCloudRepository(db), uid)
                    }
                }
            )
            JarvisAppRoot(
                currentUserId = uid,
                userDisplayName = displayName,
                userEmail = email,
                viewModel = jarvisViewModel,
                cloudViewModel = cloudViewModel,
                onSignOut = {
                    signOutFromJarvis(
                        credentialManager = credentialManager,
                        scope = scope
                    )
                }
            )
        }
    }
}

@Composable
fun JarvisAppRoot(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String?,
    viewModel: JarvisViewModel,
    cloudViewModel: CloudSyncViewModel,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination

    val activityState by viewModel.activityState.collectAsStateWithLifecycle()
    val wakeStatus by viewModel.wakeStatus.collectAsStateWithLifecycle()
    val waveformLevels by viewModel.waveformLevels.collectAsStateWithLifecycle()
    val partialSpeech by viewModel.partialSpeech.collectAsStateWithLifecycle()
    val activeStepLabel by viewModel.activeStepLabel.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val permissionSnapshot by viewModel.permissionSnapshot.collectAsStateWithLifecycle()
    val deviceContext by viewModel.deviceContext.collectAsStateWithLifecycle()
    val torchEnabled by viewModel.torchEnabled.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val pendingMemoryPrompt by viewModel.pendingMemoryPrompt.collectAsStateWithLifecycle()

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val memoryFacts by viewModel.memoryFacts.collectAsStateWithLifecycle()
    val actionLogs by viewModel.actionLogs.collectAsStateWithLifecycle()
    val frequentApps by viewModel.frequentApps.collectAsStateWithLifecycle()
    val alarms by viewModel.alarms.collectAsStateWithLifecycle()
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val timers by viewModel.timers.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val a11yConnected by viewModel.isAccessibilityConnected.collectAsStateWithLifecycle()
    val lastModelUsed by viewModel.lastModelUsed.collectAsStateWithLifecycle()

    val cloudMemoriesState by cloudViewModel.memoriesState.collectAsStateWithLifecycle()
    val cloudRemindersState by cloudViewModel.remindersState.collectAsStateWithLifecycle()
    val cloudStatusMessage by cloudViewModel.statusBanner.collectAsStateWithLifecycle()
    val isCloudSyncing by cloudViewModel.isSyncing.collectAsStateWithLifecycle()

    LaunchedEffect(currentUserId) {
        cloudViewModel.ensureProfileInitialized(
            displayName = userDisplayName,
            wakePhrase = settings.wakePhrase,
            preferredModel = settings.preferredModel
        )
    }

    fun navigateTop(route: JarvisRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val showBottomBar = currentDest?.let { dest ->
        dest.hasRoute<JarvisRoute.Home>() ||
            dest.hasRoute<JarvisRoute.AppAutomation>() ||
            dest.hasRoute<JarvisRoute.AlarmsAndReminders>() ||
            dest.hasRoute<JarvisRoute.Timer>() ||
            dest.hasRoute<JarvisRoute.ControlHub>()
    } ?: true

    Scaffold(
        containerColor = JarvisVoidBlack,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = JarvisDeepNavy) {
                    val items = listOf(
                        Triple("Core", Icons.Default.Home, JarvisRoute.Home),
                        Triple("Apps", Icons.Default.Apps, JarvisRoute.AppAutomation),
                        Triple("Alarms", Icons.Default.Alarm, JarvisRoute.AlarmsAndReminders),
                        Triple("Timers", Icons.Default.Timer, JarvisRoute.Timer),
                        Triple("Hub", Icons.Default.Tune, JarvisRoute.ControlHub)
                    )
                    items.forEach { (label, icon, route) ->
                        val selected = when (route) {
                            JarvisRoute.Home -> currentDest?.hasRoute<JarvisRoute.Home>() == true
                            JarvisRoute.AppAutomation -> currentDest?.hasRoute<JarvisRoute.AppAutomation>() == true
                            JarvisRoute.AlarmsAndReminders -> currentDest?.hasRoute<JarvisRoute.AlarmsAndReminders>() == true
                            JarvisRoute.Timer -> currentDest?.hasRoute<JarvisRoute.Timer>() == true
                            JarvisRoute.ControlHub -> currentDest?.hasRoute<JarvisRoute.ControlHub>() == true
                            else -> false
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateTop(route) },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = JarvisCyan,
                                selectedTextColor = JarvisCyan,
                                indicatorColor = JarvisSurfaceElevated,
                                unselectedIconColor = JarvisMutedText,
                                unselectedTextColor = JarvisMutedText
                            ),
                            modifier = Modifier.testTag("bottom_nav_${label.lowercase()}")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = JarvisRoute.Home
            ) {
                composable<JarvisRoute.Home> {
                    HomeScreen(
                        activityState = activityState,
                        wakeStatus = wakeStatus,
                        waveformLevels = waveformLevels,
                        partialSpeech = partialSpeech,
                        activeStepLabel = activeStepLabel,
                        conversations = conversations,
                        permissionSnapshot = permissionSnapshot,
                        deviceContext = deviceContext,
                        torchEnabled = torchEnabled,
                        errorBanner = errorBanner,
                        pendingConfirmation = pendingConfirmation,
                        pendingMemoryPrompt = pendingMemoryPrompt,
                        userDisplayName = userDisplayName,
                        onActivateMic = viewModel::startVoiceCommand,
                        onSubmitText = viewModel::submitCommand,
                        onEmergencyStop = viewModel::emergencyStop,
                        onDismissError = viewModel::dismissError,
                        onConfirmPending = viewModel::confirmPendingActions,
                        onDismissPending = viewModel::dismissPendingActions,
                        onApproveMemory = {
                            pendingMemoryPrompt?.let { (k, v) ->
                                cloudViewModel.addCloudMemory("context", k, v)
                            }
                            viewModel.approveMemorySuggestion()
                        },
                        onDismissMemory = viewModel::dismissMemorySuggestion,
                        onToggleTorch = viewModel::toggleTorchShortcut,
                        onOpenPermissions = { navController.navigate(JarvisRoute.Permissions) },
                        onOpenHistory = { navController.navigate(JarvisRoute.History) },
                        onOpenAlarms = { navigateTop(JarvisRoute.AlarmsAndReminders) },
                        onOpenTimers = { navigateTop(JarvisRoute.Timer) },
                        onOpenApps = { navigateTop(JarvisRoute.AppAutomation) },
                        onOpenControlCenter = { navigateTop(JarvisRoute.ControlHub) }
                    )
                }

                composable<JarvisRoute.ControlHub> {
                    ControlHubScreen(
                        userDisplayName = userDisplayName,
                        userEmail = userEmail,
                        onSignOut = onSignOut,
                        onNavigate = { route -> navController.navigate(route) },
                        onBack = { navigateTop(JarvisRoute.Home) }
                    )
                }

                composable<JarvisRoute.History> {
                    ConversationHistoryScreen(
                        messages = conversations,
                        onDeleteMessage = viewModel::deleteConversationMessage,
                        onClearAll = viewModel::clearConversationHistory,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<JarvisRoute.Permissions> {
                    PermissionsAndAccessScreen(
                        snapshot = permissionSnapshot,
                        permissionManager = viewModel.permissionManager,
                        onRefresh = viewModel::refreshSystemState,
                        onLaunchSettings = viewModel::launchSettingsIntent,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<JarvisRoute.AppAutomation> {
                    AppAutomationScreen(
                        installedApps = installedApps,
                        accessibilityConnected = a11yConnected,
                        onRefreshApps = viewModel::refreshSystemState,
                        onLaunchApp = viewModel::launchInstalledApp,
                        onOpenAppSettings = viewModel::openAppSettings,
                        onRunYouTubeSearch = viewModel::runYouTubeAutomation,
                        onOpenPermissions = { navController.navigate(JarvisRoute.Permissions) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<JarvisRoute.AlarmsAndReminders> {
                    AlarmsAndRemindersScreen(
                        alarms = alarms,
                        reminders = reminders,
                        cloudRemindersState = cloudRemindersState,
                        exactAlarmGranted = permissionSnapshot.exactAlarmGranted,
                        onCreateAlarm = viewModel::createAlarm,
                        onToggleAlarm = viewModel::toggleAlarm,
                        onDeleteAlarm = viewModel::deleteAlarm,
                        onCreateReminder = { title, delayMin, notes ->
                            viewModel.createReminder(title, delayMin, notes)
                            cloudViewModel.addCloudReminder(title, delayMin, notes)
                        },
                        onCompleteReminder = viewModel::completeReminder,
                        onDeleteReminder = viewModel::deleteReminder,
                        onToggleCloudReminder = cloudViewModel::toggleCloudReminder,
                        onDeleteCloudReminder = cloudViewModel::deleteCloudReminder,
                        onOpenPermissions = { navController.navigate(JarvisRoute.Permissions) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<JarvisRoute.Timer> {
                    TimerScreen(
                        timers = timers,
                        onStartTimer = viewModel::startTimer,
                        onToggleTimer = viewModel::toggleTimer,
                        onResetTimer = viewModel::resetTimer,
                        onCancelTimer = viewModel::cancelTimer,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<JarvisRoute.Memory> {
                    MemoryManagementScreen(
                        facts = memoryFacts,
                        frequentApps = frequentApps,
                        actionLogs = actionLogs,
                        cloudMemoriesState = cloudMemoriesState,
                        cloudStatusMessage = cloudStatusMessage,
                        isCloudSyncing = isCloudSyncing,
                        onAddFact = viewModel::addMemoryFact,
                        onDeleteFact = viewModel::deleteMemoryFact,
                        onClearMemories = viewModel::clearAllMemories,
                        onClearLogs = viewModel::clearActionLogs,
                        onSyncLocalToCloud = { cloudViewModel.syncLocalMemoriesToCloud(memoryFacts) },
                        onAddCloudMemory = cloudViewModel::addCloudMemory,
                        onDeleteCloudMemory = cloudViewModel::deleteCloudMemory,
                        onDismissCloudStatus = cloudViewModel::clearStatusBanner,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<JarvisRoute.AiConfig> {
                    AiConfigurationScreen(
                        settings = settings,
                        lastModelUsed = lastModelUsed,
                        onSelectModel = viewModel::setPreferredModel,
                        onToggleConcise = viewModel::setConciseResponses,
                        onToggleAutoVerify = viewModel::setAutoVerify,
                        onToggleOfflineFallback = viewModel::setOfflineFallback,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<JarvisRoute.VoiceSettings> {
                    VoiceAndWakeWordScreen(
                        settings = settings,
                        wakeStatus = wakeStatus,
                        micGranted = permissionSnapshot.microphoneGranted,
                        onToggleWakeWord = viewModel::setWakeWordEnabled,
                        onUpdateWakePhrase = viewModel::setWakePhrase,
                        onUpdateSensitivity = viewModel::setWakeSensitivity,
                        onToggleBootRecovery = viewModel::setBootRecoveryOptIn,
                        onToggleVoiceOutput = viewModel::setVoiceOutputEnabled,
                        onUpdateSpeechRate = viewModel::setSpeechRate,
                        onUpdateSpeechPitch = viewModel::setSpeechPitch,
                        onTestTts = viewModel::testVoiceOutput,
                        onTestWakeTrigger = viewModel::triggerTestWake,
                        onOpenPermissions = { navController.navigate(JarvisRoute.Permissions) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<JarvisRoute.PrivacySecurity> {
                    PrivacyAndSecurityScreen(
                        settings = settings,
                        wakeStatus = wakeStatus,
                        userDisplayName = userDisplayName,
                        userEmail = userEmail,
                        onSignOut = onSignOut,
                        onToggleConfirmation = viewModel::setRequireConfirmation,
                        onToggleRedaction = viewModel::setPrivacyRedaction,
                        onToggleSaveConversations = viewModel::setSaveConversations,
                        onEmergencyStop = viewModel::emergencyStop,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<JarvisRoute.About> {
                    AboutJarvisScreen(onBack = { navController.popBackStack() })
                }
            }
        }
    }
}
