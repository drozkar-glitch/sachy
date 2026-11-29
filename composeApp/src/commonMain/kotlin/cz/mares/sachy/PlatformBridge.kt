package cz.mares.sachy

import androidx.compose.runtime.Composable

data class PlatformHttpResponse(
    val statusCode: Int,
    val body: String,
    val error: String? = null
) {
    val isSuccess: Boolean
        get() = statusCode in 200..299 && error == null
}

interface KeyValueStore {
    fun getString(key: String, default: String = ""): String
    fun putString(key: String, value: String)
    fun remove(key: String)
}

expect fun currentTimeMillis(): Long

expect suspend fun platformHttpRequest(
    url: String,
    method: String = "GET",
    body: String? = null,
    contentType: String = "application/json",
    timeoutMs: Int = 4000
): PlatformHttpResponse

@Composable
expect fun rememberKeyValueStore(): KeyValueStore

fun urlEncodeComponent(value: String): String {
    val bytes = value.encodeToByteArray()
    val sb = StringBuilder(bytes.size * 2)
    val hex = "0123456789ABCDEF"
    for (b in bytes) {
        val code = b.toInt() and 0xFF
        val isUnreserved = (code in 0x30..0x39) ||
            (code in 0x41..0x5A) ||
            (code in 0x61..0x7A) ||
            code == 0x2D || code == 0x5F || code == 0x2E || code == 0x7E
        if (isUnreserved) {
            sb.append(code.toChar())
        } else {
            sb.append('%')
            sb.append(hex[(code ushr 4) and 0x0F])
            sb.append(hex[code and 0x0F])
        }
    }
    return sb.toString()
}
