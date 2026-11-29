package cz.mares.sachy

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

actual fun currentTimeMillis(): Long = System.currentTimeMillis()

actual suspend fun platformHttpRequest(
    url: String,
    method: String,
    body: String?,
    contentType: String,
    timeoutMs: Int
): PlatformHttpResponse = withContext(Dispatchers.IO) {
    var conn: HttpURLConnection? = null
    try {
        val parsedUrl = URL(url)
        conn = (parsedUrl.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            useCaches = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "SachovyAutomat/1.0 (cz.mares.sachy)")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "$contentType; charset=utf-8")
                val payload = body.encodeToByteArray()
                outputStream.use { os ->
                    os.write(payload)
                    os.flush()
                }
            }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = if (stream != null) {
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
        } else {
            ""
        }
        PlatformHttpResponse(statusCode = code, body = text, error = null)
    } catch (t: Throwable) {
        PlatformHttpResponse(statusCode = 0, body = "", error = t.message ?: "Chyba spojení")
    } finally {
        try {
            conn?.disconnect()
        } catch (_: Throwable) {
        }
    }
}

private class AndroidKeyValueStore(context: Context) : KeyValueStore {
    private val prefs = context.applicationContext.getSharedPreferences(
        "cz_mares_sachy_prefs",
        Context.MODE_PRIVATE
    )

    override fun getString(key: String, default: String): String {
        return prefs.getString(key, default) ?: default
    }

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }
}

@Composable
actual fun rememberKeyValueStore(): KeyValueStore {
    val context = LocalContext.current
    return remember(context) { AndroidKeyValueStore(context) }
}
