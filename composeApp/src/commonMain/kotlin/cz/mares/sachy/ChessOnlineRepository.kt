package cz.mares.sachy

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlin.math.pow
import kotlin.math.roundToInt

@Serializable
data class OnlinePlayerProfile(
    val nick: String,
    val elo: Int = 1200,
    val wins: Int = 0,
    val draws: Int = 0,
    val losses: Int = 0,
    val updatedAt: Long = 0L
) {
    val totalGames: Int
        get() = wins + draws + losses
}

sealed class AccountActionResult {
    data class Success(val profile: OnlinePlayerProfile, val messageCz: String) : AccountActionResult()
    data class Error(val messageCz: String) : AccountActionResult()
}

object ChessOnlineRepository {
    private const val FIREBASE_BASE = "https://mares-games-default-rtdb.europe-west1.firebasedatabase.app/sachy_automat"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun computeEloDelta(playerElo: Int, opponentElo: Int, score: Double): Int {
        val expected = 1.0 / (1.0 + 10.0.pow((opponentElo - playerElo).toDouble() / 400.0))
        val kFactor = if (playerElo < 2000) 28.0 else 18.0
        return (kFactor * (score - expected)).roundToInt()
    }

    suspend fun loginOrRegister(rawNick: String, rawSecret: String): AccountActionResult {
        val nick = rawNick.trim()
        val secret = rawSecret.trim()
        if (nick.length !in 3..20) {
            return AccountActionResult.Error("Přezdívka musí mít 3 až 20 znaků.")
        }
        if (secret.length < 4) {
            return AccountActionResult.Error("Heslo nebo PIN musí mít alespoň 4 znaky.")
        }

        val userKey = toFirebaseSafeKey(nick)
        val secretHash = sha256Hex("cz.mares.sachy:$userKey:$secret")
        val userUrl = "$FIREBASE_BASE/users/$userKey.json"

        val existingResp = platformHttpRequest(url = userUrl, method = "GET", timeoutMs = 4500)
        if (!existingResp.isSuccess) {
            return AccountActionResult.Error("Nepodařilo se spojit s online žebříčkem. Zkontroluj připojení.")
        }

        val bodyTrimmed = existingResp.body.trim()
        if (bodyTrimmed.isNotEmpty() && bodyTrimmed != "null") {
            val obj = try {
                json.parseToJsonElement(bodyTrimmed) as? JsonObject
            } catch (_: Throwable) {
                null
            }
            if (obj != null) {
                val storedHash = (obj["secretHash"] as? JsonPrimitive)?.content ?: ""
                if (storedHash.isNotEmpty() && storedHash != secretHash) {
                    return AccountActionResult.Error("Tato přezdívka už existuje a zadané heslo/PIN nesouhlasí.")
                }
                val profile = parseProfileFromJson(obj, fallbackNick = nick)
                return AccountActionResult.Success(profile, "Účet ${profile.nick} byl úspěšně přihlášen.")
            }
        }

        val now = currentTimeMillis()
        val newProfile = OnlinePlayerProfile(
            nick = nick,
            elo = 1200,
            wins = 0,
            draws = 0,
            losses = 0,
            updatedAt = now
        )
        val payload = buildUserPayload(newProfile, secretHash)
        val putResp = platformHttpRequest(url = userUrl, method = "PUT", body = payload, timeoutMs = 4500)
        return if (putResp.isSuccess) {
            AccountActionResult.Success(newProfile, "Nový účet $nick (1200 ELO) byl vytvořen.")
        } else {
            AccountActionResult.Error("Uložení nového účtu selhalo (${putResp.statusCode}).")
        }
    }

    suspend fun syncMatchResult(
        currentProfile: OnlinePlayerProfile,
        rawSecret: String,
        botElo: Int,
        score: Double
    ): OnlinePlayerProfile {
        val delta = computeEloDelta(currentProfile.elo, botElo, score)
        val updated = currentProfile.copy(
            elo = (currentProfile.elo + delta).coerceAtLeast(400),
            wins = currentProfile.wins + (if (score > 0.75) 1 else 0),
            draws = currentProfile.draws + (if (score in 0.25..0.75) 1 else 0),
            losses = currentProfile.losses + (if (score < 0.25) 1 else 0),
            updatedAt = currentTimeMillis()
        )

        if (rawSecret.isNotBlank()) {
            val userKey = toFirebaseSafeKey(updated.nick)
            val secretHash = sha256Hex("cz.mares.sachy:$userKey:${rawSecret.trim()}")
            val payload = buildUserPayload(updated, secretHash)
            platformHttpRequest(
                url = "$FIREBASE_BASE/users/$userKey.json",
                method = "PUT",
                body = payload,
                timeoutMs = 4500
            )
        }
        return updated
    }

    suspend fun deleteAccount(nick: String, rawSecret: String): Boolean {
        val cleanNick = nick.trim()
        if (cleanNick.isBlank()) return false
        val userKey = toFirebaseSafeKey(cleanNick)
        val userUrl = "$FIREBASE_BASE/users/$userKey.json"

        val getResp = platformHttpRequest(url = userUrl, method = "GET", timeoutMs = 4500)
        if (getResp.isSuccess && getResp.body.trim() != "null" && getResp.body.isNotBlank()) {
            val obj = try {
                json.parseToJsonElement(getResp.body) as? JsonObject
            } catch (_: Throwable) {
                null
            }
            val storedHash = (obj?.get("secretHash") as? JsonPrimitive)?.content ?: ""
            val providedHash = sha256Hex("cz.mares.sachy:$userKey:${rawSecret.trim()}")
            if (storedHash.isNotEmpty() && rawSecret.isNotBlank() && storedHash != providedHash) {
                return false
            }
        }

        val delResp = platformHttpRequest(url = userUrl, method = "DELETE", timeoutMs = 4500)
        return delResp.isSuccess
    }

    suspend fun fetchLeaderboard(limit: Int = 25): List<OnlinePlayerProfile> {
        val resp = platformHttpRequest(
            url = "$FIREBASE_BASE/users.json",
            method = "GET",
            timeoutMs = 4500
        )
        if (!resp.isSuccess || resp.body.isBlank() || resp.body.trim() == "null") {
            return emptyList()
        }

        return try {
            val root = json.parseToJsonElement(resp.body) as? JsonObject ?: return emptyList()
            val list = ArrayList<OnlinePlayerProfile>(root.size)
            for ((key, element) in root) {
                val obj = element as? JsonObject ?: continue
                list.add(parseProfileFromJson(obj, fallbackNick = key))
            }
            list.sortedWith(
                compareByDescending<OnlinePlayerProfile> { it.elo }
                    .thenByDescending { it.wins }
                    .thenBy { it.nick.lowercase() }
            ).take(limit)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun parseProfileFromJson(obj: JsonObject, fallbackNick: String): OnlinePlayerProfile {
        val nick = (obj["nick"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() } ?: fallbackNick
        val elo = (obj["elo"] as? JsonPrimitive)?.intOrNull ?: 1200
        val wins = (obj["wins"] as? JsonPrimitive)?.intOrNull ?: 0
        val draws = (obj["draws"] as? JsonPrimitive)?.intOrNull ?: 0
        val losses = (obj["losses"] as? JsonPrimitive)?.intOrNull ?: 0
        val updatedAt = (obj["updatedAt"] as? JsonPrimitive)?.longOrNull ?: 0L
        return OnlinePlayerProfile(
            nick = nick,
            elo = elo,
            wins = wins,
            draws = draws,
            losses = losses,
            updatedAt = updatedAt
        )
    }

    private fun buildUserPayload(profile: OnlinePlayerProfile, secretHash: String): String {
        return buildJsonObject {
            put("nick", profile.nick)
            put("elo", profile.elo)
            put("wins", profile.wins)
            put("draws", profile.draws)
            put("losses", profile.losses)
            put("updatedAt", profile.updatedAt)
            put("secretHash", secretHash)
        }.toString()
    }

    private fun toFirebaseSafeKey(nick: String): String {
        val lowered = nick.trim().lowercase()
        val sb = StringBuilder(lowered.length * 2)
        for (ch in lowered) {
            if ((ch in 'a'..'z') || (ch in '0'..'9') || ch == '_') {
                sb.append(ch)
            } else {
                sb.append('_')
                sb.append(ch.code.toString(16))
            }
        }
        return sb.toString().take(64).ifBlank { "hrac" }
    }

    private fun sha256Hex(input: String): String {
        val data = input.encodeToByteArray()
        val bitLen = data.size.toLong() * 8L
        val padLen = ((56 - (data.size + 1) % 64) + 64) % 64
        val padded = ByteArray(data.size + 1 + padLen + 8)
        data.copyInto(padded, 0)
        padded[data.size] = 0x80.toByte()
        for (i in 0..7) {
            padded[padded.size - 8 + i] = ((bitLen ushr ((7 - i) * 8)) and 0xFFL).toByte()
        }

        val k = intArrayOf(
            0x428a2f98, 0x71374491, -0x4a3f0431, -0x164a245b, 0x3956c25b, 0x59f111f1, -0x6dc07d5c, -0x54e3a12b,
            -0x27f85568, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, -0x7f214e02, -0x6423f959, -0x3e640e8c,
            -0x1b64963f, -0x1041b87a, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
            -0x67c1aeae, -0x57ce3993, -0x4ffcd838, -0x40a68039, -0x391ff40d, -0x2a586eb9, 0x06ca6351, 0x14292967,
            0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, -0x7e3d36d2, -0x6d8dd37b,
            -0x5d40175f, -0x57e599b5, -0x3db47490, -0x3893ae5d, -0x2e6d17e7, -0x2966f9dc, -0xbf1ca7b, 0x106aa070,
            0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
            0x748f82ee, 0x78a5636f, -0x7b3787ec, -0x7338fdf8, -0x6f410006, -0x5baf9315, -0x41065c09, -0x398e870e
        )

        var h0 = 0x6a09e667
        var h1 = -0x4498517b
        var h2 = 0x3c6ef372
        var h3 = -0x5ab00ac6
        var h4 = 0x510e527f
        var h5 = -0x64fa9774
        var h6 = 0x1f83d9ab
        var h7 = 0x5be0cd19

        val w = IntArray(64)
        var chunkOffset = 0
        while (chunkOffset < padded.size) {
            for (i in 0..15) {
                val j = chunkOffset + i * 4
                w[i] = ((padded[j].toInt() and 0xFF) shl 24) or
                    ((padded[j + 1].toInt() and 0xFF) shl 16) or
                    ((padded[j + 2].toInt() and 0xFF) shl 8) or
                    (padded[j + 3].toInt() and 0xFF)
            }
            for (i in 16..63) {
                val s0 = w[i - 15].rotateRight(7) xor w[i - 15].rotateRight(18) xor (w[i - 15] ushr 3)
                val s1 = w[i - 2].rotateRight(17) xor w[i - 2].rotateRight(19) xor (w[i - 2] ushr 10)
                w[i] = w[i - 16] + s0 + w[i - 7] + s1
            }

            var a = h0
            var b = h1
            var c = h2
            var d = h3
            var e = h4
            var f = h5
            var g = h6
            var h = h7

            for (i in 0..63) {
                val s1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
                val ch = (e and f) xor (e.inv() and g)
                val temp1 = h + s1 + ch + k[i] + w[i]
                val s0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
                val maj = (a and b) xor (a and c) xor (b and c)
                val temp2 = s0 + maj

                h = g
                g = f
                f = e
                e = d + temp1
                d = c
                c = b
                b = a
                a = temp1 + temp2
            }

            h0 += a
            h1 += b
            h2 += c
            h3 += d
            h4 += e
            h5 += f
            h6 += g
            h7 += h
            chunkOffset += 64
        }

        val words = intArrayOf(h0, h1, h2, h3, h4, h5, h6, h7)
        val hexChars = "0123456789abcdef"
        val sb = StringBuilder(64)
        for (word in words) {
            for (shift in 28 downTo 0 step 4) {
                sb.append(hexChars[(word ushr shift) and 0x0F])
            }
        }
        return sb.toString()
    }
}
