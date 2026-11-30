package com.example.notifications

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface GoogleSignInOutcome {
    data class Success(val user: FirebaseUser) : GoogleSignInOutcome
    data object Cancelled : GoogleSignInOutcome
    data class Error(val message: String) : GoogleSignInOutcome
}

sealed interface SessionRefreshOutcome {
    data object NoSession : SessionRefreshOutcome
    data class Active(val user: FirebaseUser) : SessionRefreshOutcome
    data object Expired : SessionRefreshOutcome
}

class OwnerAuthManager(private val appContext: Context) {

    private fun firebaseAuthOrNull(): FirebaseAuth? = runCatching { Firebase.auth }.getOrNull()

    fun currentUserOrNull(): FirebaseUser? = firebaseAuthOrNull()?.currentUser

    fun observeAuthUser(): Flow<FirebaseUser?> = callbackFlow {
        val auth = firebaseAuthOrNull()
        if (auth == null) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        trySend(auth.currentUser)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun signInInteractive(activityContext: Context): GoogleSignInOutcome {
        val auth = firebaseAuthOrNull()
            ?: return GoogleSignInOutcome.Error("Firebase Authentication is not initialized.")
        val webClientId = runCatching {
            activityContext.getString(R.string.default_web_client_id)
        }.getOrNull().orEmpty()
        if (webClientId.isBlank()) {
            return GoogleSignInOutcome.Error("Google Sign-In configuration is missing.")
        }

        return try {
            val credentialManager = CredentialManager.create(activityContext)
            // Minimal basic profile identity request via official Credential Manager
            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInWithGoogleOption)
                .build()

            val result = credentialManager.getCredential(activityContext, request)
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCredential = GoogleAuthProvider.getCredential(
                    googleIdTokenCredential.idToken,
                    null
                )
                val authResult = auth.signInWithCredential(firebaseCredential).await()
                val signedInUser = authResult.user
                    ?: return GoogleSignInOutcome.Error("Sign-in succeeded without a user session.")
                GoogleSignInOutcome.Success(signedInUser)
            } else {
                GoogleSignInOutcome.Error("Unsupported credential type returned by Google Sign-In.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In cancelled by user", e)
            GoogleSignInOutcome.Cancelled
        } catch (_: NoCredentialException) {
            GoogleSignInOutcome.Error("No Google account found on this device.")
        } catch (e: Exception) {
            Log.w("Auth", "Google Sign-In failed: ${e.message}")
            GoogleSignInOutcome.Error(e.localizedMessage ?: "Google Sign-In failed.")
        }
    }

    /**
     * Switches to another Google account by clearing Credential Manager cache, launching the
     * interactive Google account chooser, and signing into the newly selected Google identity.
     */
    suspend fun switchAccountInteractive(activityContext: Context): GoogleSignInOutcome {
        withContext(NonCancellable) {
            runCatching {
                CredentialManager.create(appContext)
                    .clearCredentialState(ClearCredentialStateRequest())
            }
        }
        return signInInteractive(activityContext)
    }

    suspend fun attemptSilentSignIn(activityContext: Context): GoogleSignInOutcome {
        val auth = firebaseAuthOrNull() ?: return GoogleSignInOutcome.Cancelled
        val existingUser = auth.currentUser
        if (existingUser != null) {
            return GoogleSignInOutcome.Success(existingUser)
        }
        val webClientId = runCatching {
            activityContext.getString(R.string.default_web_client_id)
        }.getOrNull().orEmpty()
        if (webClientId.isBlank()) return GoogleSignInOutcome.Cancelled

        return try {
            val credentialManager = CredentialManager.create(activityContext)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setServerClientId(webClientId)
                .setFilterByAuthorizedAccounts(true)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = credentialManager.getCredential(activityContext, request)
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCredential = GoogleAuthProvider.getCredential(
                    googleIdTokenCredential.idToken,
                    null
                )
                val authResult = auth.signInWithCredential(firebaseCredential).await()
                val user = authResult.user
                if (user != null) GoogleSignInOutcome.Success(user) else GoogleSignInOutcome.Cancelled
            } else {
                GoogleSignInOutcome.Cancelled
            }
        } catch (_: Exception) {
            GoogleSignInOutcome.Cancelled
        }
    }

    /**
     * Reloads the Firebase user profile (refreshing updated Google profile photo URLs and names)
     * and detects expired or revoked authentication sessions.
     */
    suspend fun refreshCurrentUserSession(): SessionRefreshOutcome {
        val user = currentUserOrNull() ?: return SessionRefreshOutcome.NoSession
        return try {
            user.reload().await()
            user.getIdToken(false).await()
            val refreshed = currentUserOrNull()
            if (refreshed != null) {
                SessionRefreshOutcome.Active(refreshed)
            } else {
                SessionRefreshOutcome.Expired
            }
        } catch (_: FirebaseAuthInvalidUserException) {
            signOut()
            SessionRefreshOutcome.Expired
        } catch (e: Exception) {
            val msg = e.message.orEmpty().lowercase()
            if (msg.contains("token") && (msg.contains("expired") || msg.contains("revoked"))) {
                signOut()
                SessionRefreshOutcome.Expired
            } else {
                // Offline or transient network error — keep existing cached session intact
                SessionRefreshOutcome.Active(user)
            }
        }
    }

    suspend fun deleteCurrentFirebaseUser(): Result<Unit> {
        val user = currentUserOrNull()
            ?: return Result.failure(IllegalStateException("No signed-in Google account."))
        return try {
            user.delete().await()
            signOut()
            Result.success(Unit)
        } catch (_: FirebaseAuthRecentLoginRequiredException) {
            Result.failure(
                IllegalStateException("For security, please sign out and sign in again with Google before deleting your account.")
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signOut() {
        withContext(NonCancellable) {
            runCatching { firebaseAuthOrNull()?.signOut() }
            runCatching {
                val credentialManager = CredentialManager.create(appContext)
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            }
        }
    }

    companion object {
        fun isVerifiedOwnerEmail(email: String?, emailVerified: Boolean): Boolean {
            return emailVerified &&
                !email.isNullOrBlank() &&
                email.trim().equals(NotificationConstants.OWNER_EMAIL, ignoreCase = true)
        }
    }
}
