package com.example.cloud

import android.content.Context
import com.example.R
import com.example.core.firebase.OperationType
import com.example.core.firebase.handleFirestoreError
import com.example.memory.MemoryFactEntity
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class JarvisCloudRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val idPattern = Regex("^[a-zA-Z0-9_\\-]{1,128}$")

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun requireValidDocId(docId: String) {
        require(idPattern.matches(docId)) { "Document ID must match ^[a-zA-Z0-9_-]{1,128}$" }
    }

    fun observeProfile(userId: String): Flow<CloudUserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch for profile stream." }
        requireValidDocId(userId)
        val docRef = db.collection("users").document(userId)
        val path = docRef.path
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(CloudUserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeMemories(userId: String): Flow<List<CloudMemory>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch for memories stream." }
        val colRef = db.collection("users").document(userId).collection("memories")
        val path = colRef.path
        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CloudMemory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeReminders(userId: String): Flow<List<CloudReminder>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch for reminders stream." }
        val colRef = db.collection("users").document(userId).collection("reminders")
        val path = colRef.path
        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CloudReminder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareBy<CloudReminder> { it.completed }.thenBy { it.triggerAtMs })
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(
        userId: String,
        displayName: String,
        preferredWakePhrase: String?,
        preferredModel: String?
    ): Result<Unit> {
        var docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch; refusing cross-user profile write." }
            requireValidDocId(uid)

            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val safeName = displayName.trim().ifBlank { "Jarvis Operator" }.take(80)
            val safeWake = preferredWakePhrase?.trim()?.takeIf { it.length >= 2 }?.take(60)
            val safeModel = preferredModel?.trim()?.takeIf { it.length >= 3 }?.take(80)

            val existingSnap = docRef.get().await()
            if (!existingSnap.exists()) {
                val profile = CloudUserProfile(
                    userId = uid,
                    displayName = safeName,
                    preferredWakePhrase = safeWake,
                    preferredModel = safeModel
                )
                docRef.set(profile.toCreateMap(uid)).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeWake != null) updates["preferredWakePhrase"] = safeWake
                if (safeModel != null) updates["preferredModel"] = safeModel
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addCloudMemory(
        category: String,
        key: String,
        value: String,
        docId: String? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/memories"
        return try {
            val uid = requireUserId()
            val cleanKey = key.trim()
            val cleanValue = value.trim()
            require(cleanKey.isNotEmpty() && cleanKey.length <= 80) { "Memory key must be 1-80 characters." }
            require(cleanValue.isNotEmpty() && cleanValue.length <= 500) { "Memory value must be 1-500 characters." }

            val colRef = db.collection("users").document(uid).collection("memories")
            val docRef = if (docId != null) {
                requireValidDocId(docId)
                colRef.document(docId)
            } else {
                colRef.document()
            }
            docPath = docRef.path

            val model = CloudMemory(
                userId = uid,
                category = CloudMemoryCategory.fromRaw(category).name,
                memoryKey = cleanKey,
                memoryValue = cleanValue
            )
            docRef.set(model.toCreateMap(uid)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCloudMemory(
        memoryId: String,
        category: String,
        key: String,
        value: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/memories/$memoryId"
        return try {
            val uid = requireUserId()
            requireValidDocId(memoryId)
            val cleanKey = key.trim()
            val cleanValue = value.trim()
            require(cleanKey.isNotEmpty() && cleanKey.length <= 80) { "Memory key must be 1-80 characters." }
            require(cleanValue.isNotEmpty() && cleanValue.length <= 500) { "Memory value must be 1-500 characters." }

            val docRef = db.collection("users").document(uid).collection("memories").document(memoryId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "category" to CloudMemoryCategory.fromRaw(category).name,
                    "memoryKey" to cleanKey,
                    "memoryValue" to cleanValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudMemory(memoryId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/memories/$memoryId"
        return try {
            val uid = requireUserId()
            requireValidDocId(memoryId)
            val docRef = db.collection("users").document(uid).collection("memories").document(memoryId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncLocalFactsToCloud(facts: List<MemoryFactEntity>): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/memories"
        return try {
            val uid = requireUserId()
            val colRef = db.collection("users").document(uid).collection("memories")
            var synced = 0
            for (fact in facts) {
                val safeKey = fact.key.trim().take(80)
                val safeVal = fact.value.trim().take(500)
                if (safeKey.isEmpty() || safeVal.isEmpty()) continue
                val docId = "local_${fact.id}"
                requireValidDocId(docId)
                val docRef = colRef.document(docId)
                docPath = docRef.path
                val safeCat = CloudMemoryCategory.fromRaw(fact.category).name
                val existingSnap = docRef.get().await()
                if (!existingSnap.exists()) {
                    val model = CloudMemory(
                        userId = uid,
                        category = safeCat,
                        memoryKey = safeKey,
                        memoryValue = safeVal
                    )
                    docRef.set(model.toCreateMap(uid)).await()
                } else {
                    docRef.update(
                        mapOf(
                            "category" to safeCat,
                            "memoryKey" to safeKey,
                            "memoryValue" to safeVal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                synced++
            }
            Result.success(synced)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addCloudReminder(
        title: String,
        triggerAtMs: Long,
        notes: String? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/reminders"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= 160) { "Reminder title must be 1-160 characters." }
            require(triggerAtMs >= 0L) { "Reminder trigger timestamp must be non-negative." }
            val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500)

            val docRef = db.collection("users").document(uid).collection("reminders").document()
            docPath = docRef.path
            val model = CloudReminder(
                userId = uid,
                title = cleanTitle,
                notes = cleanNotes,
                completed = false,
                triggerAtMs = triggerAtMs
            )
            docRef.set(model.toCreateMap(uid)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleCloudReminder(reminderId: String, completed: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/reminders/$reminderId"
        return try {
            val uid = requireUserId()
            requireValidDocId(reminderId)
            val docRef = db.collection("users").document(uid).collection("reminders").document(reminderId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudReminder(reminderId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/reminders/$reminderId"
        return try {
            val uid = requireUserId()
            requireValidDocId(reminderId)
            val docRef = db.collection("users").document(uid).collection("reminders").document(reminderId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
