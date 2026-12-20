package com.example.data

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class UserWorkspaceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Google Sign-In required before accessing workspace data.")

    private fun userRoot(uid: String) = db.collection("users").document(uid)

    private fun <T> observeSubcollection(
        collectionName: String,
        clazz: Class<T>,
        orderByField: String = "updatedAt"
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/$collectionName"
        emitAll(
            userRoot(uid).collection(collectionName)
                .orderBy(orderByField, Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // --- AI Memories ---
    fun observeMemories(): Flow<List<MemoryItem>> =
        observeSubcollection("memories", MemoryItem::class.java)

    suspend fun addMemory(content: String, category: MemoryCategory): Result<Unit> {
        val cleanContent = content.trim().take(300)
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/memories"
        return try {
            val uid = requireUserId()
            require(cleanContent.length >= 2) { "Memory must be at least 2 characters." }
            val docRef = userRoot(uid).collection("memories").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "content" to cleanContent,
                    "category" to category.id,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(memoryId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/memories/$memoryId"
        return try {
            val uid = requireUserId()
            require(memoryId.isNotBlank())
            val docRef = userRoot(uid).collection("memories").document(memoryId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearAllMemories(memoryIds: List<String>): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/memories"
        return try {
            val uid = requireUserId()
            if (memoryIds.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            memoryIds.filter { it.isNotBlank() }.forEach { id ->
                batch.delete(userRoot(uid).collection("memories").document(id))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Personal Assistant (Tasks, Notes, Reminders) ---
    fun observeAssistantItems(): Flow<List<AssistantTaskItem>> =
        observeSubcollection("assistant_items", AssistantTaskItem::class.java)

    suspend fun addAssistantItem(
        kind: AssistantItemKind,
        title: String,
        details: String,
        dueLabel: String
    ): Result<Unit> {
        val cleanTitle = title.trim().take(140)
        val cleanDetails = details.trim().take(600)
        val cleanDue = dueLabel.trim().take(80)
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/assistant_items"
        return try {
            val uid = requireUserId()
            require(cleanTitle.isNotEmpty()) { "Title cannot be empty." }
            val docRef = userRoot(uid).collection("assistant_items").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "kind" to kind.id,
                    "title" to cleanTitle,
                    "details" to cleanDetails,
                    "dueLabel" to cleanDue,
                    "completed" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleAssistantItemCompleted(itemId: String, completed: Boolean): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/assistant_items/$itemId"
        return try {
            val uid = requireUserId()
            require(itemId.isNotBlank())
            val docRef = userRoot(uid).collection("assistant_items").document(itemId)
            path = docRef.path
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
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAssistantItem(itemId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/assistant_items/$itemId"
        return try {
            val uid = requireUserId()
            require(itemId.isNotBlank())
            val docRef = userRoot(uid).collection("assistant_items").document(itemId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Conversation History Threads ---
    fun observeConversations(): Flow<List<ConversationThread>> =
        observeSubcollection("conversations", ConversationThread::class.java)

    suspend fun saveOrUpdateConversation(
        existingThreadId: String?,
        title: String,
        pinned: Boolean,
        mode: AssistantMode,
        lastPreview: String,
        turns: List<SavedTurn>
    ): Result<String> {
        val cleanTitle = title.trim().ifBlank { "Conversation" }.take(100)
        val cleanPreview = lastPreview.trim().take(300)
        val boundedTurns = turns.takeLast(40).map { turn ->
            mapOf(
                "role" to turn.role.take(16),
                "text" to turn.text.take(4000),
                "lang" to turn.lang.take(16)
            )
        }
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/conversations"
        return try {
            val uid = requireUserId()
            val col = userRoot(uid).collection("conversations")
            if (existingThreadId.isNullOrBlank()) {
                val docRef = col.document()
                path = docRef.path
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to cleanTitle,
                        "pinned" to pinned,
                        "mode" to mode.id,
                        "lastPreview" to cleanPreview,
                        "messages" to boundedTurns,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(docRef.id)
            } else {
                val docRef = col.document(existingThreadId)
                path = docRef.path
                docRef.update(
                    mapOf(
                        "title" to cleanTitle,
                        "pinned" to pinned,
                        "mode" to mode.id,
                        "lastPreview" to cleanPreview,
                        "messages" to boundedTurns,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(existingThreadId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existingThreadId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE,
                path
            )
            Result.failure(e)
        }
    }

    suspend fun renameConversation(threadId: String, newTitle: String): Result<Unit> {
        val cleanTitle = newTitle.trim().take(100)
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/conversations/$threadId"
        return try {
            val uid = requireUserId()
            require(threadId.isNotBlank() && cleanTitle.isNotEmpty())
            val docRef = userRoot(uid).collection("conversations").document(threadId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "title" to cleanTitle,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setConversationPinned(threadId: String, pinned: Boolean): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/conversations/$threadId"
        return try {
            val uid = requireUserId()
            require(threadId.isNotBlank())
            val docRef = userRoot(uid).collection("conversations").document(threadId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "pinned" to pinned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(threadId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/conversations/$threadId"
        return try {
            val uid = requireUserId()
            require(threadId.isNotBlank())
            val docRef = userRoot(uid).collection("conversations").document(threadId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
