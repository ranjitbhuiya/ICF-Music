package com.example.profile

import android.content.Context
import android.net.Uri
import com.example.R
import com.example.notifications.OperationType
import com.example.notifications.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.storage.storage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.tasks.await
import java.io.File

class CloudUserProfileRepository(private val context: Context) {

    private fun firestoreOrNull(): FirebaseFirestore? = runCatching {
        val dbId = context.getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(dbId)
    }.getOrNull()

    fun observeUserProfile(uid: String): Flow<CloudUserProfile?> = callbackFlow<CloudUserProfile?> {
        val db = firestoreOrNull()
        if (db == null || uid.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }

        val path = "users/$uid"
        val registration = db.collection("users")
            .document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(handleFirestoreError(error, OperationType.GET, path))
                    return@addSnapshotListener
                }
                val profile = snapshot?.takeIf { it.exists() }?.toObject(
                    CloudUserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                trySend(profile)
            }

        awaitClose { registration.remove() }
    }.catch { error ->
        val cause = error.cause
        if (cause is FirebaseFirestoreException) {
            handleFirestoreError(cause, OperationType.GET, "users/$uid")
        }
        emit(null)
    }

    /**
     * Synchronizes the authenticated Google user's identity and latest profile picture into /users/{uid}
     * without overwriting user-customized username, DOB, city, or another user's profile.
     * Server-enforced role is strictly NORMAL_USER unless backend owner verification passes.
     */
    suspend fun syncGoogleUserProfile(
        user: FirebaseUser,
        isVerifiedOwner: Boolean
    ): Result<CloudUserProfile> {
        val db = firestoreOrNull()
            ?: return Result.failure(IllegalStateException("Cloud database unavailable"))
        val uid = user.uid
        if (uid.isBlank()) {
            return Result.failure(IllegalArgumentException("Authenticated UID is required"))
        }

        val email = user.email?.trim().orEmpty()
        if (email.length < 3) {
            return Result.failure(IllegalArgumentException("Google account email is unavailable"))
        }

        val googleProviderUid = user.providerData
            .firstOrNull { it.providerId == GoogleAuthProvider.PROVIDER_ID }
            ?.uid
            ?.takeIf { it.isNotBlank() }
            ?: uid

        val googlePhotoUrl = ProfileValidators.sanitizeOptionalHttpsUrl(
            user.photoUrl?.toString()
        )
        val googleDisplayName = user.displayName?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.take(ProfileValidators.MAX_FULL_NAME_LENGTH)
            ?: email.substringBefore('@').take(ProfileValidators.MAX_FULL_NAME_LENGTH).ifBlank { "ICF Listener" }

        val assignedRole = if (isVerifiedOwner) AccountRole.OWNER.wireValue else AccountRole.NORMAL_USER.wireValue
        val docRef = db.collection("users").document(uid)
        val path = "users/$uid"

        return try {
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val existing = existingSnap.toObject(
                    CloudUserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                val effectiveFullName = existing?.fullName?.takeIf { it.isNotBlank() } ?: googleDisplayName
                val updates = mapOf<String, Any>(
                    "fullName" to effectiveFullName,
                    "email" to email.take(200),
                    "googleAccountId" to googleProviderUid.take(160),
                    "photoUrl" to googlePhotoUrl,
                    "role" to assignedRole,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
                val merged = (existing ?: CloudUserProfile(uid = uid)).copy(
                    id = uid,
                    uid = uid,
                    fullName = effectiveFullName,
                    email = email,
                    googleAccountId = googleProviderUid,
                    photoUrl = googlePhotoUrl,
                    role = assignedRole
                )
                Result.success(merged)
            } else {
                val createPayload = mapOf<String, Any>(
                    "uid" to uid,
                    "fullName" to googleDisplayName,
                    "username" to "",
                    "email" to email.take(200),
                    "googleAccountId" to googleProviderUid.take(160),
                    "photoUrl" to googlePhotoUrl,
                    "customPhotoUrl" to "",
                    "city" to "",
                    "dobEpochMs" to 0L,
                    "accountType" to "GOOGLE",
                    "role" to assignedRole,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
                Result.success(
                    CloudUserProfile(
                        id = uid,
                        uid = uid,
                        fullName = googleDisplayName,
                        email = email,
                        googleAccountId = googleProviderUid,
                        photoUrl = googlePhotoUrl,
                        accountType = "GOOGLE",
                        role = assignedRole
                    )
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(handleFirestoreError(e, OperationType.WRITE, path))
        }
    }

    suspend fun updateCloudUserProfile(
        uid: String,
        fullName: String,
        username: String,
        dobEpochMs: Long,
        city: String,
        customPhotoUrl: String? = null
    ): Result<Unit> {
        val db = firestoreOrNull()
            ?: return Result.failure(IllegalStateException("Cloud database unavailable"))
        if (uid.isBlank()) {
            return Result.failure(IllegalArgumentException("Sign in required"))
        }

        val cleanedName = fullName.trim()
        val normalizedUsername = ProfileValidators.normalizeUsername(username)
        val cleanedCity = city.trim()

        if (!ProfileValidators.isValidFullName(cleanedName)) {
            return Result.failure(IllegalArgumentException("Full name must be 1–80 characters."))
        }
        when (ProfileValidators.validateOptionalGoogleUsername(normalizedUsername)) {
            UsernameValidationResult.TooShortOrLong ->
                return Result.failure(IllegalArgumentException("Username must be 3–24 characters."))
            UsernameValidationResult.InvalidCharacters ->
                return Result.failure(
                    IllegalArgumentException("Username can only contain letters, numbers, dots, and underscores.")
                )
            else -> Unit
        }
        if (!ProfileValidators.isValidCity(cleanedCity)) {
            return Result.failure(IllegalArgumentException("City name is too long."))
        }
        if (!ProfileValidators.isValidDobEpochMs(dobEpochMs)) {
            return Result.failure(IllegalArgumentException("Invalid date of birth."))
        }

        val path = "users/$uid"
        return try {
            val updates = mutableMapOf<String, Any>(
                "fullName" to cleanedName,
                "username" to normalizedUsername,
                "city" to cleanedCity,
                "dobEpochMs" to dobEpochMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (customPhotoUrl != null) {
                updates["customPhotoUrl"] = ProfileValidators.sanitizeOptionalHttpsUrl(customPhotoUrl)
            }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(handleFirestoreError(e, OperationType.UPDATE, path))
        }
    }

    suspend fun updateCloudCustomPhotoUrl(uid: String, customPhotoUrl: String): Result<Unit> {
        val db = firestoreOrNull()
            ?: return Result.failure(IllegalStateException("Cloud database unavailable"))
        if (uid.isBlank()) return Result.failure(IllegalArgumentException("Sign in required"))
        val path = "users/$uid"
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "customPhotoUrl" to ProfileValidators.sanitizeOptionalHttpsUrl(customPhotoUrl),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(handleFirestoreError(e, OperationType.UPDATE, path))
        }
    }

    suspend fun uploadCustomAvatar(uid: String, localImageFile: File): Result<String> {
        if (uid.isBlank() || !localImageFile.exists()) {
            return Result.failure(IllegalArgumentException("Invalid user or avatar file"))
        }
        return try {
            val ref = Firebase.storage.reference
                .child("user_avatars")
                .child(uid)
                .child("avatar_${System.currentTimeMillis()}.jpg")
            ref.putFile(Uri.fromFile(localImageFile)).await()
            val url = ref.downloadUrl.await().toString()
            Result.success(ProfileValidators.sanitizeOptionalHttpsUrl(url))
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(e)
        }
    }

    suspend fun deleteCloudAccountData(uid: String): Result<Unit> {
        val db = firestoreOrNull()
            ?: return Result.failure(IllegalStateException("Cloud database unavailable"))
        if (uid.isBlank()) return Result.failure(IllegalArgumentException("Sign in required"))
        val userRef = db.collection("users").document(uid)
        return try {
            // Clean up FCM token docs under users/{uid}/fcmTokens
            val tokens = runCatching { userRef.collection("fcmTokens").get().await() }.getOrNull()
            if (tokens != null && !tokens.isEmpty) {
                val batch = db.batch()
                tokens.documents.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            userRef.delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(handleFirestoreError(e, OperationType.DELETE, "users/$uid"))
        }
    }
}
