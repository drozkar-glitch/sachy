package cz.mares.sachy

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CreatePasswordRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPasswordOption
import androidx.credentials.PasswordCredential

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private class AndroidCredentialBridge(
    private val activity: Activity?
) : CredentialBridge {
    override val isSupported: Boolean
        get() = activity != null

    override suspend fun saveCredentials(username: String, secret: String) {
        val act = activity ?: return
        if (username.isBlank() || secret.isBlank()) return
        try {
            val manager = CredentialManager.create(act)
            val request = CreatePasswordRequest(id = username.trim(), password = secret)
            manager.createCredential(act, request)
        } catch (_: Throwable) {
        }
    }

    override suspend fun loadCredentials(): Pair<String, String>? {
        val act = activity ?: return null
        return try {
            val manager = CredentialManager.create(act)
            val request = GetCredentialRequest(listOf(GetPasswordOption()))
            val response = manager.getCredential(act, request)
            val credential = response.credential
            if (credential is PasswordCredential) {
                credential.id to credential.password
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }
}

@Composable
actual fun rememberCredentialBridge(): CredentialBridge {
    val context = LocalContext.current
    val activity = context.findActivity()
    return remember(activity) { AndroidCredentialBridge(activity) }
}
