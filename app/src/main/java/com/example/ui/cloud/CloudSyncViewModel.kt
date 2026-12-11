package com.example.ui.cloud

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cloud.CloudMemory
import com.example.cloud.CloudReminder
import com.example.cloud.CloudUiState
import com.example.cloud.CloudUserProfile
import com.example.cloud.JarvisCloudRepository
import com.example.memory.MemoryFactEntity
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CloudSyncViewModel(
    private val repository: JarvisCloudRepository,
    private val currentUserId: String
) : ViewModel() {

    private companion object {
        const val TAG = "CloudSyncVM"
        const val STOP_TIMEOUT_MS = 5000L
    }

    val profileState: StateFlow<CloudUiState<CloudUserProfile?>> =
        repository.observeProfile(currentUserId)
            .map<CloudUserProfile?, CloudUiState<CloudUserProfile?>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing user profile", rootError)
                emit(CloudUiState.Error(rootError.message ?: "Failed to load cloud profile"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = CloudUiState.Loading
            )

    val memoriesState: StateFlow<CloudUiState<List<CloudMemory>>> =
        repository.observeMemories(currentUserId)
            .map<List<CloudMemory>, CloudUiState<List<CloudMemory>>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing cloud memories", rootError)
                emit(CloudUiState.Error(rootError.message ?: "Failed to sync cloud memories"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = CloudUiState.Loading
            )

    val remindersState: StateFlow<CloudUiState<List<CloudReminder>>> =
        repository.observeReminders(currentUserId)
            .map<List<CloudReminder>, CloudUiState<List<CloudReminder>>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing cloud reminders", rootError)
                emit(CloudUiState.Error(rootError.message ?: "Failed to sync cloud reminders"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = CloudUiState.Loading
            )

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun ensureProfileInitialized(
        displayName: String,
        wakePhrase: String,
        preferredModel: String
    ) {
        viewModelScope.launch {
            repository.ensureUserProfile(
                userId = currentUserId,
                displayName = displayName,
                preferredWakePhrase = wakePhrase,
                preferredModel = preferredModel
            ).onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Unable to sync cloud profile."
            }
        }
    }

    fun addCloudMemory(category: String, key: String, value: String) {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                repository.addCloudMemory(category, key, value)
                    .onSuccess { _statusBanner.value = "Saved \"$key\" to Cloud Firestore." }
                    .onFailure { _statusBanner.value = it.localizedMessage ?: "Cloud save failed." }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun deleteCloudMemory(memoryId: String) {
        viewModelScope.launch {
            repository.deleteCloudMemory(memoryId)
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to delete cloud memory." }
        }
    }

    fun syncLocalMemoriesToCloud(localFacts: List<MemoryFactEntity>) {
        if (localFacts.isEmpty()) {
            _statusBanner.value = "No local memories to sync yet."
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                repository.syncLocalFactsToCloud(localFacts)
                    .onSuccess { count ->
                        _statusBanner.value = "Synced $count memory item(s) to Cloud Firestore."
                    }
                    .onFailure { err ->
                        _statusBanner.value = err.localizedMessage ?: "Cloud memory sync failed."
                    }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun addCloudReminder(title: String, delayMinutes: Int, notes: String = "") {
        viewModelScope.launch {
            val triggerMs = System.currentTimeMillis() + delayMinutes.coerceAtLeast(1) * 60_000L
            repository.addCloudReminder(title, triggerMs, notes)
                .onSuccess { _statusBanner.value = "Reminder synced to Cloud Firestore." }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Cloud reminder save failed." }
        }
    }

    fun toggleCloudReminder(reminderId: String, completed: Boolean) {
        viewModelScope.launch {
            repository.toggleCloudReminder(reminderId, completed)
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to update cloud reminder." }
        }
    }

    fun deleteCloudReminder(reminderId: String) {
        viewModelScope.launch {
            repository.deleteCloudReminder(reminderId)
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to delete cloud reminder." }
        }
    }
}
