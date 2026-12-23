package com.antiscroller.kitty.auth

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.util.Patterns
import com.antiscroller.kitty.data.ScrollDataManager
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import androidx.core.content.ContextCompat
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CredentialManagerCallback
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import java.util.Date

/**
 * Handles Sign Up / Sign In via Google (Credential Manager) or Email & Password using Firebase Auth.
 * Preserves existing anonymous Guardian UIDs by linking when possible.
 */
object GoogleAuthManager {

    /** Firebase refuses to delete an account whose last sign-in is older than this. */
    private const val RECENT_SIGN_IN_SECONDS = 5 * 60

    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()

    fun currentSignedInUser(): FirebaseUser? {
        val user = auth.currentUser ?: return null
        if (user.isAnonymous) return null
        return user
    }

    fun isSignedIn(): Boolean = currentSignedInUser() != null

    fun currentGoogleUser(): FirebaseUser? = currentSignedInUser()

    fun isSignedInWithGoogle(): Boolean = isSignedIn()

    fun isGoogleProvider(user: FirebaseUser): Boolean =
        user.providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID }

    fun signInWithGoogle(
        activity: Activity,
        onResult: (success: Boolean, message: String) -> Unit
    ) {
        val webClientId = resolveWebClientId(activity)
        if (webClientId.isNullOrBlank()) {
            onResult(false, "Google Sign-In is not configured in google-services.json.")
            return
        }

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(webClientId)
            .setAutoSelectEnabled(false)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        requestGoogleCredential(activity, request) { result, error ->
            if (result != null) {
                handleGoogleCredentialResult(result, onResult)
            } else if (error is NoCredentialException) {
                // Fall back to explicit Sign-in with Google button flow when One Tap has no eligible credential.
                val fallbackOption = GetSignInWithGoogleOption.Builder(webClientId).build()
                val fallbackRequest = GetCredentialRequest.Builder()
                    .addCredentialOption(fallbackOption)
                    .build()
                requestGoogleCredential(activity, fallbackRequest) { fbResult, fbError ->
                    if (fbResult != null) {
                        handleGoogleCredentialResult(fbResult, onResult)
                    } else {
                        onResult(false, friendlyCredentialError(fbError))
                    }
                }
            } else {
                onResult(false, friendlyCredentialError(error))
            }
        }
    }

    private fun requestGoogleCredential(
        activity: Activity,
        request: GetCredentialRequest,
        onDone: (GetCredentialResponse?, GetCredentialException?) -> Unit
    ) {
        val credentialManager = CredentialManager.create(activity)
        val executor = ContextCompat.getMainExecutor(activity)
        credentialManager.getCredentialAsync(
            activity,
            request,
            null,
            executor,
            object : CredentialManagerCallback<GetCredentialResponse, GetCredentialException> {
                override fun onResult(result: GetCredentialResponse) = onDone(result, null)
                override fun onError(e: GetCredentialException) = onDone(null, e)
            }
        )
    }

    private fun handleGoogleCredentialResult(
        result: GetCredentialResponse,
        onResult: (success: Boolean, message: String) -> Unit
    ) {
        val data: Bundle = result.credential.data
        val googleCred = try {
            GoogleIdTokenCredential.createFrom(data)
        } catch (e: GoogleIdTokenParsingException) {
            onResult(false, "Could not parse Google credential.")
            return
        }
        val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
        authenticateWithFirebase(firebaseCred, onResult)
    }

    private fun friendlyCredentialError(e: GetCredentialException?): String = when (e) {
        is GetCredentialCancellationException -> "Sign-in cancelled"
        is NoCredentialException -> "No Google account available on this device"
        else -> e?.localizedMessage ?: "Google sign-in failed"
    }

    fun signInWithEmail(
        email: String,
        password: String,
        onResult: (success: Boolean, message: String) -> Unit
    ) {
        val trimmed = email.trim()
        if (!Patterns.EMAIL_ADDRESS.matcher(trimmed).matches()) {
            onResult(false, "Enter a valid email address.")
            return
        }
        if (password.length < 6) {
            onResult(false, "Password must be at least 6 characters.")
            return
        }
        auth.signInWithEmailAndPassword(trimmed, password)
            .addOnSuccessListener {
                onResult(true, "Signed in")
            }
            .addOnFailureListener { e ->
                onResult(false, friendlyEmailError(e))
            }
    }

    fun registerWithEmail(
        email: String,
        password: String,
        onResult: (success: Boolean, message: String) -> Unit
    ) {
        val trimmed = email.trim()
        if (!Patterns.EMAIL_ADDRESS.matcher(trimmed).matches()) {
            onResult(false, "Enter a valid email address.")
            return
        }
        if (password.length < 6) {
            onResult(false, "Password must be at least 6 characters.")
            return
        }
        val existing = auth.currentUser
        if (existing != null && existing.isAnonymous) {
            // Link anonymous user so existing Guardian links keep the same UID.
            val cred = EmailAuthProvider.getCredential(trimmed, password)
            existing.linkWithCredential(cred)
                .addOnSuccessListener {
                    onResult(true, "Account created")
                }
                .addOnFailureListener { e ->
                    onResult(false, friendlyEmailError(e))
                }
        } else {
            auth.createUserWithEmailAndPassword(trimmed, password)
                .addOnSuccessListener {
                    onResult(true, "Account created")
                }
                .addOnFailureListener { e ->
                    onResult(false, friendlyEmailError(e))
                }
        }
    }

    fun sendPasswordReset(
        email: String,
        onResult: (success: Boolean, message: String) -> Unit
    ) {
        val trimmed = email.trim()
        if (!Patterns.EMAIL_ADDRESS.matcher(trimmed).matches()) {
            onResult(false, "Enter your email address first.")
            return
        }
        auth.sendPasswordResetEmail(trimmed)
            .addOnSuccessListener {
                onResult(true, "Password reset email sent to $trimmed")
            }
            .addOnFailureListener { e ->
                onResult(false, friendlyEmailError(e))
            }
    }

    fun updateDisplayName(
        name: String,
        onResult: (success: Boolean, message: String) -> Unit
    ) {
        val user = currentSignedInUser()
        if (user == null) {
            onResult(false, "Not signed in")
            return
        }
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            onResult(false, "Enter a name first.")
            return
        }
        val req = UserProfileChangeRequest.Builder()
            .setDisplayName(trimmed)
            .build()
        user.updateProfile(req)
            .addOnSuccessListener {
                onResult(true, "Name updated")
            }
            .addOnFailureListener { e ->
                onResult(false, e.localizedMessage ?: "Could not update name.")
            }
    }

    fun signOut(activity: Activity, onDone: () -> Unit) {
        ScrollDataManager.getInstance(activity).clearAccountEntitlements()
        auth.signOut()
        val credentialManager = CredentialManager.create(activity)
        val executor = ContextCompat.getMainExecutor(activity)
        credentialManager.clearCredentialStateAsync(
            ClearCredentialStateRequest(),
            null,
            executor,
            object : CredentialManagerCallback<Void?, ClearCredentialException> {
                // The library ignores the executor here and calls back on a binder thread (seen on device).
                override fun onResult(result: Void?) = activity.runOnUiThread(onDone)
                override fun onError(e: ClearCredentialException) = activity.runOnUiThread(onDone)
            }
        )
    }

    fun deleteAccount(
        activity: Activity,
        onResult: (success: Boolean, message: String) -> Unit
    ) {
        val user = currentSignedInUser()
        if (user == null) {
            onResult(false, "Not signed in")
            return
        }
        val signInAgain = "For security, sign out and sign in again, then tap Delete account."
        fun fail(e: Exception) = onResult(
            false,
            if (e is FirebaseAuthRecentLoginRequiredException) signInAgain
            else e.localizedMessage ?: "Could not delete account."
        )

        val db = FirebaseFirestore.getInstance()
        val record = db.collection("deletedAccounts").document(user.uid)
        // The data must go first, while the user can still authenticate. A forced token refresh
        // stops us here when offline or when Firebase would refuse the deletion as too old a sign-in.
        user.getIdToken(true).addOnFailureListener(::fail).addOnSuccessListener { token ->
            if (System.currentTimeMillis() / 1000 - token.authTimestamp > RECENT_SIGN_IN_SECONDS) {
                onResult(false, signInAgain)
                return@addOnSuccessListener
            }
            db.batch()
                .delete(db.collection("users").document(user.uid))
                .set(
                    record,
                    mapOf(
                        "createdAt" to Timestamp(Date(user.metadata?.creationTimestamp ?: 0L)),
                        "deletedAt" to FieldValue.serverTimestamp()
                    )
                )
                .commit()
                .addOnFailureListener(::fail)
                .addOnSuccessListener {
                    user.delete()
                        .addOnSuccessListener {
                            signOut(activity) { onResult(true, "Account deleted") }
                        }
                        .addOnFailureListener { e ->
                            // The account still exists: put its data back.
                            syncEntitlementsToAccount(activity)
                            record.delete()
                            fail(e)
                        }
                }
        }
    }

    private fun friendlyEmailError(e: Exception): String = when (e) {
        is FirebaseAuthUserCollisionException -> "An account with this email already exists. Try signing in."
        is FirebaseAuthWeakPasswordException -> "Password must be at least 6 characters."
        is FirebaseAuthInvalidUserException -> "No account found with this email."
        is FirebaseAuthInvalidCredentialsException -> "Invalid email or password."
        else -> e.localizedMessage ?: "Authentication failed."
    }

    private fun authenticateWithFirebase(
        credential: AuthCredential,
        onResult: (success: Boolean, message: String) -> Unit
    ) {
        val existing = auth.currentUser
        if (existing != null && existing.isAnonymous) {
            // Link anonymous user to Google so existing Guardian links keep the same UID.
            existing.linkWithCredential(credential)
                .addOnSuccessListener {
                    onResult(true, "Signed in with Google")
                }
                .addOnFailureListener { e ->
                    if (e is FirebaseAuthUserCollisionException) {
                        signInWithCredential(credential, onResult)
                    } else {
                        onResult(false, e.localizedMessage ?: "Could not link Google account.")
                    }
                }
        } else {
            signInWithCredential(credential, onResult)
        }
    }

    /**
     * Loads premium entitlements stored on the signed-in Firebase user's document (`users/{uid}`).
     * If this device already has local Play Billing / promo entitlements not yet on the account,
     * pushes the union back to Firestore so switching devices or sign-in methods preserves premium.
     */
    fun loadEntitlementsFromAccount(context: Context, onSynced: (() -> Unit)? = null) {
        val user = currentSignedInUser() ?: run {
            onSynced?.invoke()
            return
        }
        val appContext = context.applicationContext
        val dm = ScrollDataManager.getInstance(appContext)
        FirebaseFirestore.getInstance()
            .collection("users")
            .document(user.uid)
            .get()
            .addOnSuccessListener { snap ->
                val remoteCosmetic = snap.getBoolean("isCosmeticPackUnlocked") == true
                val remoteParental = snap.getBoolean("isParentalSubscribed") == true
                val remoteUnlimited = snap.getBoolean("isParentalUnlimited") == true
                dm.setAccountEntitlements(remoteCosmetic, remoteParental, remoteUnlimited)

                val localCosmetic = dm.isCosmeticPackUnlocked
                val localParental = dm.hasPaidParentalSubscription
                val localUnlimited = dm.hasPaidParentalUnlimited
                if (!snap.exists() ||
                    (localCosmetic && !remoteCosmetic) ||
                    (localParental && !remoteParental) ||
                    (localUnlimited && !remoteUnlimited)
                ) {
                    syncEntitlementsToAccount(appContext)
                }
                onSynced?.invoke()
            }
            .addOnFailureListener {
                onSynced?.invoke()
            }
    }

    /** Persists the current premium entitlements onto the signed-in user's Firestore document. */
    fun syncEntitlementsToAccount(context: Context) {
        val user = currentSignedInUser() ?: return
        val dm = ScrollDataManager.getInstance(context.applicationContext)
        val data = hashMapOf<String, Any>(
            "isCosmeticPackUnlocked" to dm.isCosmeticPackUnlocked,
            "isParentalSubscribed" to dm.hasPaidParentalSubscription,
            "isParentalUnlimited" to dm.hasPaidParentalUnlimited,
            "authProvider" to if (isGoogleProvider(user)) "google" else "email",
            "updatedAt" to FieldValue.serverTimestamp()
        )
        user.email?.takeIf { it.isNotBlank() }?.let { data["email"] = it }
        FirebaseFirestore.getInstance()
            .collection("users")
            .document(user.uid)
            .set(data, SetOptions.merge())
    }

    private fun signInWithCredential(
        credential: AuthCredential,
        onResult: (success: Boolean, message: String) -> Unit
    ) {
        auth.signInWithCredential(credential)
            .addOnSuccessListener {
                onResult(true, "Signed in with Google")
            }
            .addOnFailureListener { e ->
                onResult(false, e.localizedMessage ?: "Firebase sign-in failed.")
            }
    }

    private fun resolveWebClientId(activity: Activity): String? {
        val resId = activity.resources.getIdentifier(
            "default_web_client_id",
            "string",
            activity.packageName
        )
        if (resId == 0) return null
        return activity.getString(resId).takeIf { it.isNotBlank() }
    }
}
