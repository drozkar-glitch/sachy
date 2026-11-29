@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package cz.mares.sachy

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.*
import kotlin.coroutines.resume

actual fun currentTimeMillis(): Long {
    return (NSDate().timeIntervalSince1970 * 1000.0).toLong()
}

actual suspend fun platformHttpRequest(
    url: String,
    method: String,
    body: String?,
    contentType: String,
    timeoutMs: Int
): PlatformHttpResponse = suspendCancellableCoroutine { continuation ->
    val nsUrl = NSURL.URLWithString(url)
    if (nsUrl == null) {
        if (continuation.isActive) {
            continuation.resume(PlatformHttpResponse(0, "", "Neplatná URL adresa"))
        }
        return@suspendCancellableCoroutine
    }

    val request = NSMutableURLRequest.requestWithURL(nsUrl).apply {
        HTTPMethod = method
        timeoutInterval = timeoutMs.toDouble() / 1000.0
        setValue("application/json", forHTTPHeaderField = "Accept")
        setValue("SachovyAutomat/1.0 (cz.mares.sachy)", forHTTPHeaderField = "User-Agent")
        if (body != null) {
            setValue("$contentType; charset=utf-8", forHTTPHeaderField = "Content-Type")
            val nsBody = NSString.create(string = body).dataUsingEncoding(NSUTF8StringEncoding)
            HTTPBody = nsBody
        }
    }

    val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, error ->
        if (!continuation.isActive) return@dataTaskWithRequest
        if (error != null) {
            continuation.resume(
                PlatformHttpResponse(
                    statusCode = 0,
                    body = "",
                    error = error.localizedDescription
                )
            )
            return@dataTaskWithRequest
        }
        val statusCode = (response as? NSHTTPURLResponse)?.statusCode?.toInt() ?: 0
        val decoded = if (data != null) {
            NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString() ?: ""
        } else {
            ""
        }
        continuation.resume(
            PlatformHttpResponse(
                statusCode = statusCode,
                body = decoded,
                error = null
            )
        )
    }

    continuation.invokeOnCancellation {
        task.cancel()
    }
    task.resume()
}

private class IosKeyValueStore : KeyValueStore {
    private val defaults = NSUserDefaults.standardUserDefaults

    override fun getString(key: String, default: String): String {
        return defaults.stringForKey("cz_mares_sachy_$key") ?: default
    }

    override fun putString(key: String, value: String) {
        defaults.setObject(value, forKey = "cz_mares_sachy_$key")
    }

    override fun remove(key: String) {
        defaults.removeObjectForKey("cz_mares_sachy_$key")
    }
}

@Composable
actual fun rememberKeyValueStore(): KeyValueStore {
    return remember { IosKeyValueStore() }
}
