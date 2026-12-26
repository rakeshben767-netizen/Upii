package com.example.auth

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@SuppressLint("DiscouragedApi")
private fun resolveDefaultWebClientId(context: Context): String? {
    val resId = context.resources.getIdentifier(
        "default_web_client_id",
        "string",
        context.packageName,
    )
    if (resId == 0) return null
    return try {
        context.getString(resId).takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        null
    }
}

@Suppress("DEPRECATION")
fun getAppSha1Fingerprint(context: Context): String {
    return try {
        val pm = context.packageManager
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val pkg = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = pkg.signingInfo ?: return "Unavailable"
            if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
            else signingInfo.signingCertificateHistory
        } else {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
        }
        val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return "Unavailable"
        val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
        digest.joinToString(":") { "%02X".format(it) }
    } catch (e: Exception) {
        Log.w("Auth", "Could not read APK SHA-1: ${e.message}")
        "Unavailable"
    }
}

fun isFirebaseInitialized(context: Context): Boolean = try {
    val appCtx = context.applicationContext ?: context
    if (FirebaseApp.getApps(appCtx).isNotEmpty()) {
        true
    } else {
        val options = FirebaseOptions.fromResource(appCtx)
        if (options != null) {
            FirebaseApp.initializeApp(appCtx, options) != null
        } else {
            FirebaseApp.initializeApp(appCtx) != null
        }
    }
} catch (e: Exception) {
    Log.w("Auth", "Firebase is not initialized: ${e.message}")
    false
}

fun getFirebaseAuthOrNull(context: Context): FirebaseAuth? =
    if (isFirebaseInitialized(context)) {
        try {
            Firebase.auth
        } catch (e: Exception) {
            Log.w("Auth", "Unable to access FirebaseAuth: ${e.message}")
            null
        }
    } else {
        null
    }

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope,
) {
    val auth = getFirebaseAuthOrNull(context) ?: run {
        onUnauthenticated()
        return
    }
    if (auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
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
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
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
    onAuthCancelled: () -> Unit = {},
) {
    val auth = getFirebaseAuthOrNull(context) ?: run {
        onAuthError("Firebase is not configured in this APK build (missing google-services.json). Please use the AI Studio APK or build with google-services.json.")
        return
    }
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context")
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned")
            }
        } catch (e: GetCredentialCancellationException) {
            val msg = e.message.orEmpty()
            Log.w("Auth", "Google Sign-In cancellation/error: $msg", e)
            val isRealCancel = msg.isBlank() ||
                msg.contains("cancelled by the user", ignoreCase = true) ||
                msg.contains("canceled by the user", ignoreCase = true) ||
                msg.contains("user cancel", ignoreCase = true)
            val isConfigError = msg.contains("28444") ||
                msg.contains("16:") ||
                msg.contains("developer", ignoreCase = true) ||
                msg.contains("reauth", ignoreCase = true) ||
                msg.contains("not set up", ignoreCase = true) ||
                msg.contains("unregistered", ignoreCase = true) ||
                msg.contains("SHA", ignoreCase = true) ||
                msg.contains("mismatch", ignoreCase = true) ||
                msg.contains("not allowed", ignoreCase = true)
            if (isConfigError || !isRealCancel) {
                val sha1 = getAppSha1Fingerprint(context)
                onAuthError(
                    "Google Sign-In blocked (${msg.ifBlank { "SHA-1 / OAuth config mismatch" }}).\n" +
                        "Add this APK SHA-1 in Firebase Console:\n$sha1"
                )
            } else {
                onAuthCancelled()
            }
        } catch (e: NoCredentialException) {
            val sha1 = getAppSha1Fingerprint(context)
            Log.e("Auth", "No Google credential available: ${e.message}", e)
            onAuthError(
                "No matching Google credential (${e.message ?: "unknown"}).\n" +
                    "Verify Google Sign-In is enabled and add this SHA-1 in Firebase Console:\n$sha1"
            )
        } catch (e: GetCredentialException) {
            val sha1 = getAppSha1Fingerprint(context)
            Log.e("Auth", "GetCredentialException: ${e.type} - ${e.message}", e)
            onAuthError(
                "Google Sign-In error (${e.type}): ${e.message ?: "Check Firebase SHA-1 setup"}\n" +
                    "APK SHA-1: $sha1"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val sha1 = getAppSha1Fingerprint(context)
            Log.e("Auth", "Google Sign-In failed", e)
            val msg = e.localizedMessage ?: "Google Sign-In failed"
            onAuthError("$msg\nAPK SHA-1: $sha1")
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager?,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {},
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager?.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                try {
                    Firebase.auth.signOut()
                } catch (e: Exception) {
                    Log.w("Auth", "Skipping Firebase signOut: ${e.message}")
                }
                onSignOutComplete()
            }
        }
    }
}
