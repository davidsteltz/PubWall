package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "Auth"
private val EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun isCurrentUserEmailPasswordAccount(): Boolean =
    Firebase.auth.currentUser?.providerData?.any {
        it.providerId == EmailAuthProvider.PROVIDER_ID
    } == true

fun isCurrentUserGoogleAccount(): Boolean =
    Firebase.auth.currentUser?.providerData?.any {
        it.providerId == GoogleAuthProvider.PROVIDER_ID
    } == true

fun formatFriendlyAndroidAuthError(error: Throwable): String {
    val code = (error as? FirebaseAuthException)?.errorCode?.uppercase().orEmpty()
    return when (code) {
        "ERROR_OPERATION_NOT_ALLOWED" ->
            "PubWall email accounts aren't enabled on this server yet. Please continue with Google for now."
        "ERROR_INVALID_CREDENTIAL", "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND" ->
            "Incorrect email or password. Double-check your details or reset your password."
        "ERROR_EMAIL_ALREADY_IN_USE" ->
            "An account already exists for that email. Try signing in instead, or continue with Google."
        "ERROR_WEAK_PASSWORD" ->
            "Please choose a password with at least 6 characters."
        "ERROR_INVALID_EMAIL" ->
            "Please enter a valid email address."
        "ERROR_TOO_MANY_REQUESTS" ->
            "Too many sign-in attempts. Please wait a minute and try again."
        "ERROR_NETWORK_REQUEST_FAILED" ->
            "Network error — check your connection and try again."
        "ERROR_REQUIRES_RECENT_LOGIN" ->
            "For your security, please re-confirm your sign-in before deleting your account."
        "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
            "An account with this email already exists using a different sign-in method."
        "ERROR_CREDENTIAL_ALREADY_IN_USE" ->
            "That sign-in method is already linked to a different PubWall account."
        "ERROR_PROVIDER_ALREADY_LINKED" ->
            "That sign-in method is already connected to your account."
        else -> error.localizedMessage ?: "Sign in failed. Please try again."
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val activity = context.findActivity() ?: run {
                onUnauthenticated()
                return@launch
            }
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val activity = context.findActivity()
                ?: throw IllegalStateException("Unable to locate host Activity for Google Sign-In")
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type received")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(AUTH_TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google Sign-In failed", e)
            onAuthError(formatFriendlyAndroidAuthError(e))
        }
    }
}

fun signInWithPubWallEmail(
    email: String,
    password: String,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope
) {
    val cleanEmail = email.trim()
    if (!EMAIL_REGEX.matches(cleanEmail)) {
        onAuthError("Please enter a valid email address.")
        return
    }
    if (password.isEmpty()) {
        onAuthError("Please enter your password.")
        return
    }
    scope.launch {
        try {
            val credential = EmailAuthProvider.getCredential(cleanEmail, password)
            Firebase.auth.signInWithCredential(credential).await()
            onAuthSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "PubWall email sign-in failed", e)
            onAuthError(formatFriendlyAndroidAuthError(e))
        }
    }
}

fun createPubWallAccount(
    email: String,
    password: String,
    artistName: String,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope
) {
    val cleanEmail = email.trim()
    if (!EMAIL_REGEX.matches(cleanEmail)) {
        onAuthError("Please enter a valid email address.")
        return
    }
    if (password.length < 6) {
        onAuthError("Please choose a password with at least 6 characters.")
        return
    }
    val cleanName = artistName.trim().replace(Regex("\\s+"), " ").take(40)
    scope.launch {
        try {
            val result = Firebase.auth.createUserWithEmailAndPassword(cleanEmail, password).await()
            val user = result.user
            if (user != null) {
                if (cleanName.isNotEmpty()) {
                    try {
                        val req = UserProfileChangeRequest.Builder()
                            .setDisplayName(cleanName)
                            .build()
                        user.updateProfile(req).await()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(AUTH_TAG, "Optional displayName update skipped: ${e.message}")
                    }
                }
                try {
                    user.sendEmailVerification().await()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(AUTH_TAG, "Optional verification email skipped: ${e.message}")
                }
            }
            onAuthSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "PubWall account creation failed", e)
            onAuthError(formatFriendlyAndroidAuthError(e))
        }
    }
}

fun sendPubWallPasswordReset(
    email: String,
    onSent: () -> Unit,
    onError: (String) -> Unit,
    scope: CoroutineScope
) {
    val cleanEmail = email.trim()
    if (!EMAIL_REGEX.matches(cleanEmail)) {
        onError("Please enter a valid email address.")
        return
    }
    scope.launch {
        try {
            Firebase.auth.sendPasswordResetEmail(cleanEmail).await()
            onSent()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Password reset failed", e)
            onError(formatFriendlyAndroidAuthError(e))
        }
    }
}

suspend fun resendCurrentUserEmailVerification(): Result<Unit> {
    val user = Firebase.auth.currentUser
        ?: return Result.failure(IllegalStateException("Sign in first to verify your email."))
    return try {
        user.sendEmailVerification().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(IllegalStateException(formatFriendlyAndroidAuthError(e), e))
    }
}

suspend fun linkGoogleToCurrentAccount(
    context: Context,
    credentialManager: CredentialManager
): Result<Unit> {
    val user = Firebase.auth.currentUser
        ?: return Result.failure(IllegalStateException("Sign in first to link Google."))
    val activity = context.findActivity()
        ?: return Result.failure(IllegalStateException("Unable to open Google sign-in right now."))
    return try {
        val clientId = context.getString(R.string.default_web_client_id)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()
        val cred = credentialManager.getCredential(activity, request).credential
        if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
            user.linkWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
            runCatching { user.reload().await() }
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("Unexpected Google credential response."))
        }
    } catch (_: GetCredentialCancellationException) {
        Result.failure(IllegalStateException(""))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Link Google account failed", e)
        Result.failure(IllegalStateException(formatFriendlyAndroidAuthError(e), e))
    }
}

suspend fun linkEmailPasswordToCurrentAccount(
    email: String,
    password: String
): Result<Unit> {
    val user = Firebase.auth.currentUser
        ?: return Result.failure(IllegalStateException("Sign in first to add a PubWall password."))
    val cleanEmail = email.trim().ifBlank { user.email.orEmpty().trim() }
    if (!EMAIL_REGEX.matches(cleanEmail)) {
        return Result.failure(IllegalStateException("Please enter a valid email address."))
    }
    if (password.length < 6) {
        return Result.failure(IllegalStateException("Please choose a password with at least 6 characters."))
    }
    return try {
        val cred = EmailAuthProvider.getCredential(cleanEmail, password)
        user.linkWithCredential(cred).await()
        runCatching { user.reload().await() }
        if (!user.isEmailVerified) {
            runCatching { user.sendEmailVerification().await() }
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Link email/password failed", e)
        Result.failure(IllegalStateException(formatFriendlyAndroidAuthError(e), e))
    }
}

suspend fun reauthenticateEmailPasswordUser(password: String): Result<Unit> {
    val user = Firebase.auth.currentUser
        ?: return Result.failure(IllegalStateException("No signed-in account found."))
    val email = user.email.orEmpty()
    if (email.isBlank() || password.isEmpty()) {
        return Result.failure(IllegalStateException("Please enter your password to confirm account deletion."))
    }
    return try {
        user.reauthenticate(EmailAuthProvider.getCredential(email, password)).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(IllegalStateException(formatFriendlyAndroidAuthError(e), e))
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

suspend fun deleteCurrentAuthAccount(
    context: Context,
    credentialManager: CredentialManager,
    reauthPassword: String = ""
): Result<Unit> {
    val user = Firebase.auth.currentUser
        ?: return Result.failure(IllegalStateException("No signed-in account found."))
    return try {
        user.delete().await()
        clearLocalCredentialsQuietly(credentialManager)
        Result.success(Unit)
    } catch (_: FirebaseAuthRecentLoginRequiredException) {
        try {
            if (isCurrentUserEmailPasswordAccount() && reauthPassword.isNotEmpty()) {
                val email = user.email.orEmpty()
                user.reauthenticate(EmailAuthProvider.getCredential(email, reauthPassword)).await()
                user.delete().await()
                clearLocalCredentialsQuietly(credentialManager)
                return Result.success(Unit)
            }
            if (isCurrentUserGoogleAccount()) {
                val clientId = context.getString(R.string.default_web_client_id)
                val activity = context.findActivity()
                    ?: return Result.failure(IllegalStateException("Unable to locate Activity for re-authentication."))
                val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(signInOption)
                    .build()
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    user.reauthenticate(GoogleAuthProvider.getCredential(token, null)).await()
                    user.delete().await()
                    clearLocalCredentialsQuietly(credentialManager)
                    Result.success(Unit)
                } else {
                    Result.failure(IllegalStateException("Unexpected credential type during re-authentication."))
                }
            } else {
                Result.failure(IllegalStateException("Please enter your password or sign in again to finish deleting your account."))
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(AUTH_TAG, "Re-authentication cancelled during account deletion: ${e.message}")
            Result.failure(IllegalStateException("Please confirm your Google account to finish deleting your account."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Account deletion after re-auth failed", e)
            Result.failure(IllegalStateException(formatFriendlyAndroidAuthError(e), e))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Account deletion failed", e)
        Result.failure(IllegalStateException(formatFriendlyAndroidAuthError(e), e))
    }
}

private suspend fun clearLocalCredentialsQuietly(credentialManager: CredentialManager) {
    withContext(NonCancellable) {
        try {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Failed to clear credential state after deletion: ${e.message}")
        }
        Firebase.auth.signOut()
    }
}
