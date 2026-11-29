package cz.mares.sachy

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import kotlin.math.abs
import kotlin.math.roundToInt

object CloudChessApi {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val uciRegex = Regex("\\b([a-h][1-8][a-h][1-8][qrbn]?)\\b")

    suspend fun querySyzygyTablebase(state: ChessGameState): EngineDecision? {
        if (state.countTotalPieces() > 7) return null
        val fenEncoded = urlEncodeComponent(ChessRules.toFen(state))
        val resp = platformHttpRequest(
            url = "https://tablebase.lichess.ovh/standard?fen=$fenEncoded",
            method = "GET",
            timeoutMs = 2600
        )
        if (!resp.isSuccess || resp.body.isBlank()) return null

        return try {
            val root = json.parseToJsonElement(resp.body) as? JsonObject ?: return null
            val category = (root["category"] as? JsonPrimitive)?.contentOrNull ?: return null
            val movesArr = root["moves"] as? JsonArray ?: return null
            if (movesArr.isEmpty()) return null

            val bestObj = movesArr.first() as? JsonObject ?: return null
            val uci = (bestObj["uci"] as? JsonPrimitive)?.contentOrNull ?: return null
            val legalMove = ChessRules.parseUciMove(state, uci) ?: return null

            val dtm = (root["dtm"] as? JsonPrimitive)?.intOrNull
            val sign = state.sideToMove.sign
            val evalSide = when {
                category.contains("win") -> 8500
                category.contains("loss") -> -8500
                else -> 0
            }
            val mateWhite = if (dtm != null && dtm != 0) {
                val fullMoves = (abs(dtm) + 1) / 2
                val sideMating = if (dtm > 0) sign else -sign
                sideMating * fullMoves
            } else {
                null
            }

            val (_, rec) = ChessRules.recordMoveWithNotation(state, legalMove)
            EngineDecision(
                bestMove = legalMove,
                evalWhiteCp = evalSide * sign,
                mateInMovesWhite = mateWhite,
                depth = 99,
                nodes = 0L,
                sourceLabel = "Lichess Syzygy Tablebase (7 figur)",
                principalVariationCz = rec.sanCz
            )
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun queryChessApiCom(state: ChessGameState, depth: Int = 16): EngineDecision? {
        val fen = ChessRules.toFen(state)
        val payload = buildJsonObject {
            put("fen", fen)
            put("depth", depth.coerceIn(10, 18))
            put("maxThinkingTime", 85)
        }.toString()

        val resp = platformHttpRequest(
            url = "https://chess-api.com/v1",
            method = "POST",
            body = payload,
            timeoutMs = 3400
        )
        if (!resp.isSuccess || resp.body.isBlank()) return null

        return try {
            val obj = json.parseToJsonElement(resp.body) as? JsonObject ?: return null
            val uci = (obj["move"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["lan"] as? JsonPrimitive)?.contentOrNull
                ?: return null

            val legalMove = ChessRules.parseUciMove(state, uci) ?: return null

            val evalPawns = (obj["eval"] as? JsonPrimitive)?.doubleOrNull
            val centipawnsRaw = (obj["centipawns"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
            val mateWhite = (obj["mate"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
            val resolvedDepth = (obj["depth"] as? JsonPrimitive)?.intOrNull ?: depth

            val whiteCp = when {
                mateWhite != null && mateWhite != 0 -> {
                    val mSign = if (mateWhite > 0) 1 else -1
                    mSign * (OfflineChessEngine.MATE_SCORE - abs(mateWhite) * 2)
                }
                centipawnsRaw != null -> centipawnsRaw
                evalPawns != null -> (evalPawns * 100.0).roundToInt()
                else -> 0
            }

            val pvArr = obj["continuationArr"] as? JsonArray
            val pvCz = buildPvFromUciJsonArray(state, legalMove, pvArr)

            EngineDecision(
                bestMove = legalMove,
                evalWhiteCp = whiteCp,
                mateInMovesWhite = mateWhite?.takeIf { it != 0 },
                depth = resolvedDepth,
                nodes = 0L,
                sourceLabel = "Cloud Stockfish NNUE (chess-api.com)",
                openingName = OpeningBook.detectOpeningName(state),
                principalVariationCz = pvCz
            )
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun queryStockfishOnline(state: ChessGameState, depth: Int = 15): EngineDecision? {
        val fenEncoded = urlEncodeComponent(ChessRules.toFen(state))
        val resp = platformHttpRequest(
            url = "https://stockfish.online/api/s/v2.php?fen=$fenEncoded&depth=${depth.coerceIn(10, 15)}",
            method = "GET",
            timeoutMs = 3800
        )
        if (!resp.isSuccess || resp.body.isBlank()) return null

        return try {
            val obj = json.parseToJsonElement(resp.body) as? JsonObject ?: return null
            val ok = (obj["success"] as? JsonPrimitive)?.booleanOrNull ?: false
            if (!ok) return null

            val bestMoveField = (obj["bestmove"] as? JsonPrimitive)?.contentOrNull ?: return null
            val withoutPrefix = bestMoveField.removePrefix("bestmove").trim()
            val uci = uciRegex.find(withoutPrefix)?.groupValues?.getOrNull(1) ?: return null
            val legalMove = ChessRules.parseUciMove(state, uci) ?: return null

            val evalPawns = (obj["evaluation"] as? JsonPrimitive)?.doubleOrNull
            val mateWhite = (obj["mate"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()

            val whiteCp = when {
                mateWhite != null && mateWhite != 0 -> {
                    val mSign = if (mateWhite > 0) 1 else -1
                    mSign * (OfflineChessEngine.MATE_SCORE - abs(mateWhite) * 2)
                }
                evalPawns != null -> (evalPawns * 100.0).roundToInt()
                else -> 0
            }

            val continuationStr = (obj["continuation"] as? JsonPrimitive)?.contentOrNull
            val pvCz = buildPvFromContinuationString(state, legalMove, continuationStr)

            EngineDecision(
                bestMove = legalMove,
                evalWhiteCp = whiteCp,
                mateInMovesWhite = mateWhite?.takeIf { it != 0 },
                depth = depth,
                nodes = 0L,
                sourceLabel = "Cloud Stockfish (stockfish.online)",
                openingName = OpeningBook.detectOpeningName(state),
                principalVariationCz = pvCz
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun buildPvFromUciJsonArray(
        rootState: ChessGameState,
        firstMove: ChessMove,
        arr: JsonArray?
    ): String {
        val uciList = ArrayList<String>()
        uciList.add(firstMove.toUci())
        if (arr != null) {
            for (el in arr.take(5)) {
                val u = (el as? JsonPrimitive)?.contentOrNull ?: continue
                if (u != firstMove.toUci() || uciList.size > 1) {
                    uciList.add(u)
                }
            }
        }
        return convertUciSequenceToCz(rootState, uciList)
    }

    private fun buildPvFromContinuationString(
        rootState: ChessGameState,
        firstMove: ChessMove,
        continuation: String?
    ): String {
        val uciList = ArrayList<String>()
        uciList.add(firstMove.toUci())
        if (!continuation.isNullOrBlank()) {
            val tokens = continuation.trim().split(Regex("\\s+")).take(5)
            for (tok in tokens) {
                if (tok != firstMove.toUci() || uciList.size > 1) {
                    uciList.add(tok)
                }
            }
        }
        return convertUciSequenceToCz(rootState, uciList)
    }

    private fun convertUciSequenceToCz(rootState: ChessGameState, uciTokens: List<String>): String {
        val out = ArrayList<String>()
        var cursor = rootState
        for (uci in uciTokens.take(5)) {
            val mv = ChessRules.parseUciMove(cursor, uci) ?: break
            val (next, rec) = ChessRules.recordMoveWithNotation(cursor, mv)
            out.add(rec.sanCz)
            cursor = next
        }
        return out.joinToString(" ")
    }
}

class HybridChessAutomaton {
    private val offlineEngine = OfflineChessEngine()
    private val searchMutex = Mutex()

    suspend fun resetEngineCache() {
        searchMutex.withLock {
            offlineEngine.clearTranspositionTable()
        }
    }

    suspend fun chooseMove(
        state: ChessGameState,
        difficulty: BotDifficulty,
        positionHistory: List<Long>,
        preferCloudHint: Boolean = false
    ): EngineDecision = withContext(Dispatchers.Default) {
        searchMutex.withLock {
            if (difficulty.useOpeningBook && !preferCloudHint && state.fullMoveNumber <= 10) {
                val bookHit = OpeningBook.pickMove(state)
                if (bookHit != null) {
                    val (bookMove, openingTitle) = bookHit
                    val next = ChessRules.makeMove(state, bookMove)
                    val rawEval = -PeSTOEvaluation.evaluateForSideToMove(next)
                    val whiteEval = if (state.sideToMove == PieceColor.WHITE) rawEval else -rawEval
                    val (_, rec) = ChessRules.recordMoveWithNotation(state, bookMove)
                    return@withLock EngineDecision(
                        bestMove = bookMove,
                        evalWhiteCp = whiteEval,
                        depth = 0,
                        nodes = 0L,
                        sourceLabel = "Kniha zahájení ($openingTitle)",
                        openingName = openingTitle,
                        principalVariationCz = rec.sanCz
                    )
                }
            }

            if (difficulty.useCloudApis || preferCloudHint) {
                if (state.countTotalPieces() <= 7) {
                    val tbDecision = CloudChessApi.querySyzygyTablebase(state)
                    if (tbDecision != null) return@withLock tbDecision
                }

                val primaryCloud = CloudChessApi.queryChessApiCom(state, depth = 16)
                if (primaryCloud != null) return@withLock primaryCloud

                val backupCloud = CloudChessApi.queryStockfishOnline(state, depth = 15)
                if (backupCloud != null) return@withLock backupCloud
            }

            val effDepth = if (preferCloudHint) maxOf(difficulty.maxOfflineDepth, 7) else difficulty.maxOfflineDepth
            val effBudget = if (preferCloudHint) maxOf(difficulty.offlineTimeBudgetMs, 1500L) else difficulty.offlineTimeBudgetMs
            val effNoise = if (preferCloudHint) 0 else difficulty.evalNoiseCp

            offlineEngine.findBestMove(
                state = state,
                maxDepth = effDepth,
                timeBudgetMs = effBudget,
                positionHistory = positionHistory,
                evalNoiseCp = effNoise
            )
        }
    }
}
