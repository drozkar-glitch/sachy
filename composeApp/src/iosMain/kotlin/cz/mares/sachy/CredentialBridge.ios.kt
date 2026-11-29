package cz.mares.sachy

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

private object IosCredentialBridge : CredentialBridge {
    override val isSupported: Boolean = false

    override suspend fun saveCredentials(username: String, secret: String) {
        // Cisty no-op na iOS bez Associated Domains
    }

    override suspend fun loadCredentials(): Pair<String, String>? = null
}

@Composable
actual fun rememberCredentialBridge(): CredentialBridge {
    return remember { IosCredentialBridge }
}
