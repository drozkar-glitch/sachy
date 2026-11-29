package cz.mares.sachy

import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.math.abs
import kotlin.random.Random

@Serializable
enum class HostColorChoice(val labelCz: String) {
    WHITE("Bílý"),
    BLACK("Černý"),
    RANDOM("Náhodně")
}

@Serializable
data class OnlineRoomData(
    val roomId: String = "",
    val tableName: String = "",
    val isPublic: Boolean = true,
    val hostKey: String = "",
    val hostNick: String = "",
    val stage: String = STAGE_WAITING,
    val gameNumber: Int = 1,
    val timePresetKey: String = TimeControlPreset.RAPID_10_0.name,
    val whiteKey: String = "",
    val whiteNick: String = "",
    val whiteElo: Int = 1200,
    val blackKey: String = "",
    val blackNick: String = "",
    val blackElo: Int = 1200,
    val initialFen: String = ChessGameState.INITIAL_FEN,
    val currentFen: String = ChessGameState.INITIAL_FEN,
    val movesUci: String = "",
    val statusKey: String = GameStatus.ONGOING.name,
    val whiteTimeMs: Long = 600_000L,
    val blackTimeMs: Long = 600_000L,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val whiteSeenAt: Long = 0L,
    val blackSeenAt: Long = 0L,
    val drawOfferBy: String = "",
    val rematchWhite: Boolean = false,
    val rematchBlack: Boolean = false
) {
    val timePreset: TimeControlPreset
        get() = TimeControlPreset.entries.firstOrNull { it.name == timePresetKey }
            ?: TimeControlPreset.RAPID_10_0

    val resolvedStatus: GameStatus
        get() = GameStatus.entries.firstOrNull { it.name == statusKey }
            ?: GameStatus.ONGOING

    fun colorForPlayerKey(playerKey: String): PieceColor? = when (playerKey) {
        whiteKey -> PieceColor.WHITE
        blackKey -> PieceColor.BLACK
        else -> null
    }

    fun hostWaitingElo(): Int {
        return if (whiteKey.isNotBlank()) whiteElo else blackElo
    }

    fun openSeatColor(): PieceColor? = when {
        whiteKey.isBlank() -> PieceColor.WHITE
        blackKey.isBlank() -> PieceColor.BLACK
        else -> null
    }

    companion object {
        const val STAGE_WAITING = "WAITING"
        const val STAGE_PLAYING = "PLAYING"
        const val STAGE_FINISHED = "FINISHED"
    }
}

data class ReconstructedRoomGame(
    val states: List<ChessGameState>,
    val moves: List<MoveRecord>,
    val status: GameStatus
)

sealed class RoomJoinResult {
    data class Success(val room: OnlineRoomData, val myColor: PieceColor) : RoomJoinResult()
    data class Error(val messageCz: String) : RoomJoinResult()
}

object OnlineRoomManager {
    private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    private val roomJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    }

    fun normalizeRoomCode(raw: String): String {
        val sb = StringBuilder(8)
        for (ch in raw.trim().uppercase()) {
            if ((ch in 'A'..'Z') || (ch in '0'..'9')) {
                sb.append(ch)
            }
        }
        return sb.toString().take(8)
    }

    private fun generateRoomCode(): String {
        val sb = StringBuilder(6)
        repeat(6) {
            sb.append(CODE_ALPHABET[Random.nextInt(CODE_ALPHABET.length)])
        }
        return sb.toString()
    }

    suspend fun fetchOpenPublicRooms(myProfile: OnlinePlayerProfile): List<OnlineRoomData> {
        if (myProfile.nick.isBlank()) return emptyList()
        val resp = platformHttpRequest(
            url = "${ChessOnlineRepository.ROOMS_BASE}.json",
            method = "GET",
            timeoutMs = 4500
        )
        if (!resp.isSuccess || resp.body.isBlank() || resp.body.trim() == "null") {
            return emptyList()
        }

        val now = currentTimeMillis()
        val myKey = ChessOnlineRepository.toFirebaseSafeKey(myProfile.nick)
        val openRooms = ArrayList<OnlineRoomData>()
        val expiredRoomIds = ArrayList<String>()

        try {
            val root = roomJson.parseToJsonElement(resp.body) as? JsonObject ?: return emptyList()
            for ((key, el) in root) {
                val obj = el as? JsonObject ?: continue
                val room = try {
                    roomJson.decodeFromJsonElement(OnlineRoomData.serializer(), obj)
                } catch (_: Throwable) {
                    continue
                }
                val id = room.roomId.ifBlank { key }
                val ageFromUpdate = abs(now - room.updatedAt)

                // Uklid opustenych starych mistnosti (starsich nez 4 hodiny)
                if (room.updatedAt > 0L && now - room.updatedAt > 4 * 3600 * 1000L) {
                    expiredRoomIds.add(id)
                    continue
                }

                // Zobrazime otevrene verejne stoly se zivym zakladatelem (heartbeat do 90 s)
                if (room.isPublic &&
                    room.stage == OnlineRoomData.STAGE_WAITING &&
                    room.openSeatColor() != null &&
                    room.hostKey != myKey &&
                    ageFromUpdate < 90_000L
                ) {
                    openRooms.add(room.copy(roomId = id))
                }
            }
        } catch (_: Throwable) {
            return emptyList()
        }

        for (oldId in expiredRoomIds.take(4)) {
            platformHttpRequest(
                url = "${ChessOnlineRepository.ROOMS_BASE}/$oldId.json",
                method = "DELETE",
                timeoutMs = 2000
            )
        }

        return openRooms.sortedByDescending { it.updatedAt }
    }

    suspend fun createRoom(
        hostProfile: OnlinePlayerProfile,
        timePreset: TimeControlPreset,
        colorChoice: HostColorChoice,
        isPublic: Boolean,
        customTableName: String = ""
    ): RoomJoinResult {
        val nick = hostProfile.nick.trim()
        if (nick.isBlank()) {
            return RoomJoinResult.Error("Pro založení online stolu musíš být přihlášený ke svému účtu.")
        }

        val myKey = ChessOnlineRepository.toFirebaseSafeKey(nick)
        var chosenCode = generateRoomCode()
        for (attempt in 0 until 4) {
            val check = fetchRoom(chosenCode)
            if (check == null) break
            chosenCode = generateRoomCode()
        }

        val hostColor = when (colorChoice) {
            HostColorChoice.WHITE -> PieceColor.WHITE
            HostColorChoice.BLACK -> PieceColor.BLACK
            HostColorChoice.RANDOM -> if (Random.nextBoolean()) PieceColor.WHITE else PieceColor.BLACK
        }

        val now = currentTimeMillis()
        val resolvedTitle = customTableName.trim().take(28).ifBlank { "Stůl hráče $nick" }

        val newRoom = OnlineRoomData(
            roomId = chosenCode,
            tableName = resolvedTitle,
            isPublic = isPublic,
            hostKey = myKey,
            hostNick = nick,
            stage = OnlineRoomData.STAGE_WAITING,
            gameNumber = 1,
            timePresetKey = timePreset.name,
            whiteKey = if (hostColor == PieceColor.WHITE) myKey else "",
            whiteNick = if (hostColor == PieceColor.WHITE) nick else "",
            whiteElo = if (hostColor == PieceColor.WHITE) hostProfile.elo else 0,
            blackKey = if (hostColor == PieceColor.BLACK) myKey else "",
            blackNick = if (hostColor == PieceColor.BLACK) nick else "",
            blackElo = if (hostColor == PieceColor.BLACK) hostProfile.elo else 0,
            initialFen = ChessGameState.INITIAL_FEN,
            currentFen = ChessGameState.INITIAL_FEN,
            movesUci = "",
            statusKey = GameStatus.ONGOING.name,
            whiteTimeMs = timePreset.initialMs,
            blackTimeMs = timePreset.initialMs,
            createdAt = now,
            updatedAt = now,
            whiteSeenAt = if (hostColor == PieceColor.WHITE) now else 0L,
            blackSeenAt = if (hostColor == PieceColor.BLACK) now else 0L
        )

        val payload = roomJson.encodeToString(newRoom)
        val putResp = platformHttpRequest(
            url = "${ChessOnlineRepository.ROOMS_BASE}/$chosenCode.json",
            method = "PUT",
            body = payload,
            timeoutMs = 4500
        )

        return if (putResp.isSuccess) {
            RoomJoinResult.Success(room = newRoom, myColor = hostColor)
        } else {
            RoomJoinResult.Error("Nepodařilo se založit online stůl (${putResp.statusCode}).")
        }
    }

    suspend fun joinRoomByCode(
        guestProfile: OnlinePlayerProfile,
        rawCode: String
    ): RoomJoinResult {
        val nick = guestProfile.nick.trim()
        if (nick.isBlank()) {
            return RoomJoinResult.Error("Pro vstup ke stolu musíš mít přihlášený účet.")
        }

        val code = normalizeRoomCode(rawCode)
        if (code.length < 4) {
            return RoomJoinResult.Error("Zadej platný kód stolu (alespoň 4 znaky).")
        }

        val room = fetchRoom(code)
            ?: return RoomJoinResult.Error("Stůl s kódem $code nebyl nalezen nebo už byl uzavřen.")

        val myKey = ChessOnlineRepository.toFirebaseSafeKey(nick)

        // Obnoveni spojeni do vlastni jiz rozehrane mistnosti
        val existingMyColor = room.colorForPlayerKey(myKey)
        if (existingMyColor != null) {
            if (room.stage == OnlineRoomData.STAGE_WAITING) {
                return RoomJoinResult.Success(room, existingMyColor)
            }
            if (room.stage == OnlineRoomData.STAGE_PLAYING) {
                return RoomJoinResult.Success(room, existingMyColor)
            }
        }

        if (room.stage != OnlineRoomData.STAGE_WAITING) {
            return RoomJoinResult.Error("U tohoto stolu už jsou oba hráči a partie probíhá.")
        }

        if (room.hostKey == myKey) {
            return RoomJoinResult.Error("Nemůžeš hrát u online stolu sám proti sobě pod stejným účtem.")
        }

        val openColor = room.openSeatColor()
            ?: return RoomJoinResult.Error("Tento stůl je už obsazený.")

        val now = currentTimeMillis()
        val updatedRoom = if (openColor == PieceColor.WHITE) {
            room.copy(
                roomId = code,
                stage = OnlineRoomData.STAGE_PLAYING,
                whiteKey = myKey,
                whiteNick = nick,
                whiteElo = guestProfile.elo,
                whiteSeenAt = now,
                updatedAt = now
            )
        } else {
            room.copy(
                roomId = code,
                stage = OnlineRoomData.STAGE_PLAYING,
                blackKey = myKey,
                blackNick = nick,
                blackElo = guestProfile.elo,
                blackSeenAt = now,
                updatedAt = now
            )
        }

        val putResp = platformHttpRequest(
            url = "${ChessOnlineRepository.ROOMS_BASE}/$code.json",
            method = "PUT",
            body = roomJson.encodeToString(updatedRoom),
            timeoutMs = 4500
        )
        if (!putResp.isSuccess) {
            return RoomJoinResult.Error("Nepodařilo se přisednout ke stolu (${putResp.statusCode}).")
        }

        // Kratke overeni proti soubeznemu prisednuti dvou hracu ve stejny okamzik
        delay(220L)
        val verified = fetchRoom(code) ?: return RoomJoinResult.Error("Stůl byl mezitím zrušen.")
        val verifiedColor = verified.colorForPlayerKey(myKey)
            ?: return RoomJoinResult.Error("Ke stolu právě přisedl jiný rychlejší hráč. Zkus další stůl.")

        return RoomJoinResult.Success(room = verified, myColor = verifiedColor)
    }

    suspend fun quickJoinOrCreate(
        profile: OnlinePlayerProfile,
        preferredTimePreset: TimeControlPreset
    ): RoomJoinResult {
        val openRooms = fetchOpenPublicRooms(profile)
        val exactMatch = openRooms.firstOrNull { it.timePresetKey == preferredTimePreset.name }
            ?: openRooms.firstOrNull()

        if (exactMatch != null) {
            val joinAttempt = joinRoomByCode(profile, exactMatch.roomId)
            if (joinAttempt is RoomJoinResult.Success) {
                return joinAttempt
            }
        }

        return createRoom(
            hostProfile = profile,
            timePreset = preferredTimePreset,
            colorChoice = HostColorChoice.RANDOM,
            isPublic = true
        )
    }

    suspend fun fetchRoom(roomId: String): OnlineRoomData? {
        val cleanId = normalizeRoomCode(roomId)
        if (cleanId.isBlank()) return null
        val resp = platformHttpRequest(
            url = "${ChessOnlineRepository.ROOMS_BASE}/$cleanId.json",
            method = "GET",
            timeoutMs = 3500
        )
        if (!resp.isSuccess || resp.body.isBlank() || resp.body.trim() == "null") {
            return null
        }
        return try {
            roomJson.decodeFromString<OnlineRoomData>(resp.body).copy(roomId = cleanId)
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun sendHeartbeat(roomId: String, myColor: PieceColor, isWaitingHost: Boolean) {
        val cleanId = normalizeRoomCode(roomId)
        if (cleanId.isBlank()) return
        val now = currentTimeMillis()
        val fieldName = if (myColor == PieceColor.WHITE) "whiteSeenAt" else "blackSeenAt"
        platformHttpRequest(
            url = "${ChessOnlineRepository.ROOMS_BASE}/$cleanId/$fieldName.json",
            method = "PUT",
            body = now.toString(),
            timeoutMs = 2500
        )
        if (isWaitingHost) {
            platformHttpRequest(
                url = "${ChessOnlineRepository.ROOMS_BASE}/$cleanId/updatedAt.json",
                method = "PUT",
                body = now.toString(),
                timeoutMs = 2500
            )
        }
    }

    suspend fun submitMove(
        room: OnlineRoomData,
        myColor: PieceColor,
        newMovesUci: String,
        newFen: String,
        nextStatus: GameStatus,
        nextWhiteTimeMs: Long,
        nextBlackTimeMs: Long
    ): OnlineRoomData? {
        val cleanId = normalizeRoomCode(room.roomId)
        if (cleanId.isBlank()) return null

        val latest = fetchRoom(cleanId) ?: room
        if (latest.stage == OnlineRoomData.STAGE_FINISHED || latest.resolvedStatus.isFinished) {
            return latest
        }

        val now = currentTimeMillis()
        val updated = latest.copy(
            roomId = cleanId,
            stage = if (nextStatus.isFinished) OnlineRoomData.STAGE_FINISHED else OnlineRoomData.STAGE_PLAYING,
            currentFen = newFen,
            movesUci = newMovesUci,
            statusKey = nextStatus.name,
            whiteTimeMs = nextWhiteTimeMs.coerceAtLeast(0L),
            blackTimeMs = nextBlackTimeMs.coerceAtLeast(0L),
            drawOfferBy = "",
            updatedAt = now,
            whiteSeenAt = if (myColor == PieceColor.WHITE) now else latest.whiteSeenAt,
            blackSeenAt = if (myColor == PieceColor.BLACK) now else latest.blackSeenAt
        )

        val resp = platformHttpRequest(
            url = "${ChessOnlineRepository.ROOMS_BASE}/$cleanId.json",
            method = "PUT",
            body = roomJson.encodeToString(updated),
            timeoutMs = 4000
        )
        return if (resp.isSuccess) updated else null
    }

    suspend fun offerDraw(roomId: String, myColor: PieceColor): Boolean {
        val cleanId = normalizeRoomCode(roomId)
        if (cleanId.isBlank()) return false
        val resp = platformHttpRequest(
            url = "${ChessOnlineRepository.ROOMS_BASE}/$cleanId/drawOfferBy.json",
            method = "PUT",
            body = "\"${myColor.name}\"",
            timeoutMs = 3000
        )
        return resp.isSuccess
    }

    suspend fun declineDraw(roomId: String): Boolean {
        val cleanId = normalizeRoomCode(roomId)
        if (cleanId.isBlank()) return false
        val resp = platformHttpRequest(
            url = "${ChessOnlineRepository.ROOMS_BASE}/$cleanId/drawOfferBy.json",
            method = "PUT",
            body = "\"\"",
            timeoutMs = 3000
        )
        return resp.isSuccess
    }

    suspend fun acceptDraw(room: OnlineRoomData): OnlineRoomData? {
        return finishByStatus(
            room = room,
            finalStatus = GameStatus.DRAW_AGREED,
            whiteMs = room.whiteTimeMs,
            blackMs = room.blackTimeMs
        )
    }

    suspend fun finishByStatus(
        room: OnlineRoomData,
        finalStatus: GameStatus,
        whiteMs: Long,
        blackMs: Long
    ): OnlineRoomData? {
        val cleanId = normalizeRoomCode(room.roomId)
        if (cleanId.isBlank()) return null

        val latest = fetchRoom(cleanId) ?: room
        if (latest.stage == OnlineRoomData.STAGE_FINISHED && latest.resolvedStatus.isFinished) {
            return latest
        }

        val now = currentTimeMillis()
        val updated = latest.copy(
            roomId = cleanId,
            stage = OnlineRoomData.STAGE_FINISHED,
            statusKey = finalStatus.name,
            whiteTimeMs = whiteMs.coerceAtLeast(0L),
            blackTimeMs = blackMs.coerceAtLeast(0L),
            drawOfferBy = "",
            rematchWhite = false,
            rematchBlack = false,
            updatedAt = now
        )

        val resp = platformHttpRequest(
            url = "${ChessOnlineRepository.ROOMS_BASE}/$cleanId.json",
            method = "PUT",
            body = roomJson.encodeToString(updated),
            timeoutMs = 4000
        )
        return if (resp.isSuccess) updated else null
    }

    suspend fun requestRematch(roomId: String, myColor: PieceColor): Boolean {
        val cleanId = normalizeRoomCode(roomId)
        if (cleanId.isBlank()) return false
        val fieldName = if (myColor == PieceColor.WHITE) "rematchWhite" else "rematchBlack"
        val resp = platformHttpRequest(
            url = "${ChessOnlineRepository.ROOMS_BASE}/$cleanId/$fieldName.json",
            method = "PUT",
            body = "true",
            timeoutMs = 3000
        )
        return resp.isSuccess
    }

    suspend fun tryStartRematchIfBothReady(
        room: OnlineRoomData,
        myKey: String,
        myLatestElo: Int
    ): OnlineRoomData? {
        val cleanId = normalizeRoomCode(room.roomId)
        if (cleanId.isBlank()) return null

        val latest = fetchRoom(cleanId) ?: return null
        if (latest.stage != OnlineRoomData.STAGE_FINISHED) return latest
        if (!latest.rematchWhite || !latest.rematchBlack) return null

        val preset = latest.timePreset
        val now = currentTimeMillis()

        // Prohozeni barev pro spravedlivou odvetu
        val nextWhiteKey = latest.blackKey
        val nextWhiteNick = latest.blackNick
        val nextWhiteElo = if (latest.blackKey == myKey) myLatestElo else latest.blackElo

        val nextBlackKey = latest.whiteKey
        val nextBlackNick = latest.whiteNick
        val nextBlackElo = if (latest.whiteKey == myKey) myLatestElo else latest.whiteElo

        val restarted = latest.copy(
            roomId = cleanId,
            stage = OnlineRoomData.STAGE_PLAYING,
            gameNumber = latest.gameNumber + 1,
            whiteKey = nextWhiteKey,
            whiteNick = nextWhiteNick,
            whiteElo = nextWhiteElo,
            blackKey = nextBlackKey,
            blackNick = nextBlackNick,
            blackElo = nextBlackElo,
            initialFen = ChessGameState.INITIAL_FEN,
            currentFen = ChessGameState.INITIAL_FEN,
            movesUci = "",
            statusKey = GameStatus.ONGOING.name,
            whiteTimeMs = preset.initialMs,
            blackTimeMs = preset.initialMs,
            drawOfferBy = "",
            rematchWhite = false,
            rematchBlack = false,
            updatedAt = now,
            whiteSeenAt = now,
            blackSeenAt = now
        )

        val resp = platformHttpRequest(
            url = "${ChessOnlineRepository.ROOMS_BASE}/$cleanId.json",
            method = "PUT",
            body = roomJson.encodeToString(restarted),
            timeoutMs = 4000
        )
        return if (resp.isSuccess) restarted else null
    }

    suspend fun leaveOrCloseRoom(room: OnlineRoomData, myKey: String) {
        val cleanId = normalizeRoomCode(room.roomId)
        if (cleanId.isBlank()) return

        val latest = fetchRoom(cleanId) ?: room
        when (latest.stage) {
            OnlineRoomData.STAGE_WAITING -> {
                platformHttpRequest(
                    url = "${ChessOnlineRepository.ROOMS_BASE}/$cleanId.json",
                    method = "DELETE",
                    timeoutMs = 3000
                )
            }
            OnlineRoomData.STAGE_PLAYING -> {
                if (!latest.resolvedStatus.isFinished) {
                    val myColor = latest.colorForPlayerKey(myKey)
                    if (myColor != null) {
                        val forfeitStatus = if (myColor == PieceColor.WHITE) {
                            GameStatus.ABANDONED_BLACK_WINS
                        } else {
                            GameStatus.ABANDONED_WHITE_WINS
                        }
                        finishByStatus(
                            room = latest,
                            finalStatus = forfeitStatus,
                            whiteMs = latest.whiteTimeMs,
                            blackMs = latest.blackTimeMs
                        )
                    }
                }
            }
            else -> {
                // Po skoncene partii smazeme prazdnou mistnost
                platformHttpRequest(
                    url = "${ChessOnlineRepository.ROOMS_BASE}/$cleanId.json",
                    method = "DELETE",
                    timeoutMs = 3000
                )
            }
        }
    }

    fun reconstructGameFromRoom(room: OnlineRoomData): ReconstructedRoomGame {
        val startState = ChessRules.parseFen(room.initialFen) ?: ChessRules.initialState()
        val states = ArrayList<ChessGameState>()
        val records = ArrayList<MoveRecord>()
        states.add(startState)

        var cursor = startState
        val tokens = room.movesUci.trim().split(' ').filter { it.isNotBlank() }
        for (uci in tokens) {
            val legalBefore = ChessRules.generateLegalMoves(cursor)
            val parsedMove = ChessRules.parseUciMove(cursor, uci) ?: break
            val (nextState, rec) = ChessRules.recordMoveWithNotation(
                stateBefore = cursor,
                move = parsedMove,
                legalMovesBefore = legalBefore,
                engineSource = "Online stůl #${room.roomId}"
            )
            states.add(nextState)
            records.add(rec)
            cursor = nextState
        }

        val boardStatus = ChessRules.evaluateGameStatus(cursor, states.map { it.zobristHash })
        val remoteStatus = room.resolvedStatus
        val effectiveStatus = if (remoteStatus.isFinished) remoteStatus else boardStatus

        return ReconstructedRoomGame(
            states = states,
            moves = records,
            status = effectiveStatus
        )
    }
}
