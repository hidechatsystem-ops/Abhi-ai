package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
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

private const val TAG = "OwnerProfileRepository"
private const val COLLECTION_APP_CONFIG = "app_config"
private const val DOC_OWNER_PROFILE = "owner_profile"
private const val OWNER_PROFILE_PATH = "$COLLECTION_APP_CONFIG/$DOC_OWNER_PROFILE"

class OwnerProfileRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeOwnerProfile(): Flow<OwnerProfile> = flow {
        requireUserId()
        val docRef = db.collection(COLLECTION_APP_CONFIG).document(DOC_OWNER_PROFILE)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            OwnerProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: DEFAULT_VERIFIED_OWNER_PROFILE
                    } else {
                        DEFAULT_VERIFIED_OWNER_PROFILE
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, OWNER_PROFILE_PATH)
                    }
                    throw error
                }
        )
    }

    suspend fun seedDefaultIfOwner(): Result<Unit> {
        return try {
            val user = auth.currentUser
                ?: return Result.failure(IllegalStateException("Not signed in."))
            if (!isVerifiedOwnerUser(user)) {
                return Result.success(Unit)
            }
            val docRef = db.collection(COLLECTION_APP_CONFIG).document(DOC_OWNER_PROFILE)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val payload = createPayload(DEFAULT_VERIFIED_OWNER_PROFILE, user.uid)
                docRef.set(payload).await()
                Log.d(TAG, "Seeded verified owner profile in Firestore.")
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, OWNER_PROFILE_PATH)
            Result.failure(e)
        }
    }

    suspend fun updateOwnerProfile(updated: OwnerProfile): Result<Unit> {
        return try {
            val uid = requireUserId()
            val user = auth.currentUser
            if (!isVerifiedOwnerUser(user)) {
                return Result.failure(
                    SecurityException("Only the authenticated owner can modify the owner profile.")
                )
            }

            val sanitized = validateAndSanitize(updated)
            val docRef = db.collection(COLLECTION_APP_CONFIG).document(DOC_OWNER_PROFILE)
            val existing = docRef.get().await()

            if (!existing.exists()) {
                docRef.set(createPayload(sanitized, uid)).await()
            } else {
                docRef.update(
                    mapOf(
                        "ownerName" to sanitized.ownerName,
                        "appName" to sanitized.appName,
                        "ownerRole" to sanitized.ownerRole,
                        "creatorHandle" to sanitized.creatorHandle,
                        "country" to sanitized.country,
                        "state" to sanitized.state,
                        "projects" to sanitized.projects,
                        "interests" to sanitized.interests,
                        "updatedByUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, OWNER_PROFILE_PATH)
            Result.failure(e)
        }
    }

    private fun createPayload(profile: OwnerProfile, uid: String): Map<String, Any> = mapOf(
        "ownerName" to profile.ownerName,
        "appName" to profile.appName,
        "ownerRole" to profile.ownerRole,
        "creatorHandle" to profile.creatorHandle,
        "country" to profile.country,
        "state" to profile.state,
        "projects" to profile.projects,
        "interests" to profile.interests,
        "updatedByUid" to uid,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun validateAndSanitize(profile: OwnerProfile): OwnerProfile {
        val ownerName = profile.ownerName.trim()
        val appName = profile.appName.trim()
        val ownerRole = profile.ownerRole.trim()
        val creatorHandle = profile.creatorHandle.trim()
        val country = profile.country.trim()
        val state = profile.state.trim()
        val projects = profile.projects.map { it.trim() }.filter { it.isNotEmpty() }.take(20)
        val interests = profile.interests.map { it.trim() }.filter { it.isNotEmpty() }.take(20)

        require(ownerName.length in 2..80) { "Owner name must be 2 to 80 characters." }
        require(appName.length in 2..40) { "App name must be 2 to 40 characters." }
        require(ownerRole.length in 2..80) { "Owner role must be 2 to 80 characters." }
        require(creatorHandle.length in 2..60) { "Creator handle must be 2 to 60 characters." }
        require(country.length in 2..60) { "Country must be 2 to 60 characters." }
        require(state.length in 2..60) { "State must be 2 to 60 characters." }
        require(projects.isNotEmpty()) { "At least one project is required." }
        require(interests.isNotEmpty()) { "At least one interest is required." }
        require(projects.all { it.length <= 80 }) { "Each project name must be 80 characters or fewer." }
        require(interests.all { it.length <= 80 }) { "Each interest must be 80 characters or fewer." }

        return profile.copy(
            ownerName = ownerName,
            appName = appName,
            ownerRole = ownerRole,
            creatorHandle = creatorHandle,
            country = country,
            state = state,
            projects = projects,
            interests = interests
        )
    }
}
