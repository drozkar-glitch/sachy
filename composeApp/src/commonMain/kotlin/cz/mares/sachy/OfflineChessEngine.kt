package cz.mares.sachy

import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

object PeSTOEvaluation {
    private val mgValue = intArrayOf(0, 82, 337, 365, 477, 1025, 0)
    private val egValue = intArrayOf(0, 94, 281, 297, 512, 936, 0)
    private val phaseInc = intArrayOf(0, 0, 1, 1, 2, 4, 0)

    private val mgPawn = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0,
        98, 134, 61, 95, 68, 126, 34, -11,
        -6, 7, 26, 31, 65, 56, 25, -20,
        -14, 13, 6, 21, 23, 12, 17, -23,
        -27, -2, -5, 12, 17, 6, 10, -25,
        -26, -4, -4, -10, 3, 3, 33, -12,
        -35, -1, -20, -23, -15, 24, 38, -22,
        0, 0, 0, 0, 0, 0, 0, 0
    )

    private val egPawn = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0,
        178, 173, 158, 134, 147, 132, 165, 187,
        94, 100, 85, 67, 56, 53, 82, 84,
        32, 24, 13, 5, -2, 4, 17, 17,
        13, 9, -3, -7, -7, -8, 3, -1,
        4, 7, -6, 1, 0, -5, -1, -8,
        13, 8, 8, 10, 13, 0, 2, -7,
        0, 0, 0, 0, 0, 0, 0, 0
    )

    private val mgKnight = intArrayOf(
        -167, -89, -34, -49, 61, -97, -15, -107,
        -73, -41, 72, 36, 23, 62, 7, -17,
        -47, 60, 37, 65, 84, 129, 73, 44,
        -9, 17, 19, 53, 37, 69, 18, 22,
        -13, 4, 16, 13, 28, 19, 21, -8,
        -23, -9, 12, 10, 19, 17, 25, -16,
        -29, -53, -12, -3, -1, 18, -14, -19,
        -105, -21, -58, -33, -17, -28, -19, -23
    )

    private val egKnight = intArrayOf(
        -58, -38, -13, -28, -31, -27, -63, -99,
        -25, -8, -25, -2, -9, -25, -24, -52,
        -24, -20, 10, 9, -1, -9, -19, -41,
        -17, 3, 22, 22, 22, 11, 8, -18,
        -18, -6, 16, 25, 16, 17, 4, -18,
        -23, -3, -1, 15, 10, -3, -20, -22,
        -42, -20, -10, -5, -2, -20, -23, -44,
        -29, -51, -23, -15, -22, -18, -50, -64
    )

    private val mgBishop = intArrayOf(
        -29, 4, -82, -37, -25, -42, 7, -8,
        -26, 16, -18, -13, 30, 59, 18, -47,
        -16, 37, 43, 40, 35, 50, 37, -2,
        -4, 5, 19, 50, 37, 37, 7, -2,
        -6, 13, 13, 26, 34, 12, 10, 4,
        0, 15, 15, 15, 14, 27, 18, 10,
        4, 15, 16, 0, 7, 21, 33, 1,
        -33, -3, -14, -21, -13, -12, -39, -21
    )

    private val egBishop = intArrayOf(
        -14, -21, -11, -8, -7, -9, -17, -24,
        -8, -4, 7, -12, -3, -13, -4, -14,
        2, -8, 0, -1, -2, 6, 0, 4,
        -3, 9, 12, 9, 14, 10, 3, 2,
        -6, 3, 13, 19, 7, 10, -3, -9,
        -12, -3, 8, 10, 13, 3, -7, -15,
        -14, -18, -7, -1, 4, -9, -15, -27,
        -23, -9, -23, -5, -9, -16, -5, -17
    )

    private val mgRook = intArrayOf(
        32, 42, 32, 51, 63, 9, 31, 43,
        27, 32, 58, 62, 80, 67, 26, 44,
        -5, 19, 26, 36, 17, 45, 61, 16,
        -24, -11, 7, 26, 24, 35, -8, -20,
        -36, -26, -12, -1, 9, -7, 6, -23,
        -45, -25, -16, -17, 3, 0, -5, -33,
        -44, -16, -20, -9, -1, 11, -6, -71,
        -19, -13, 1, 17, 16, 7, -37, -26
    )

    private val egRook = intArrayOf(
        13, 10, 18, 15, 12, 12, 8, 5,
        11, 13, 13, 11, -3, 3, 8, 3,
        7, 7, 7, 5, 4, -3, -5, -3,
        4, 3, 13, 1, 2, 1, -1, 2,
        3, 5, 8, 4, -5, -6, -8, -11,
        -4, 0, -5, -1, -7, -12, -8, -16,
        -6, -6, 0, 2, -9, -9, -11, -3,
        -9, 2, 3, -1, -5, -13, 4, -20
    )

    private val mgQueen = intArrayOf(
        -28, 0, 29, 12, 59, 44, 43, 45,
        -24, -39, -5, 1, -16, 57, 28, 54,
        -13, -17, 7, 8, 29, 56, 47, 57,
        -27, -27, -16, -16, -1, 17, -2, 1,
        -9, -26, -9, -10, -2, -4, 3, -3,
        -14, 2, -11, -2, -5, 2, 14, 5,
        -35, -8, 11, 2, 8, 15, -3, 1,
        -1, -18, -9, 10, -15, -25, -31, -50
    )

    private val egQueen = intArrayOf(
        -9, 22, 22, 27, 27, 19, 10, 20,
        -17, 20, 32, 41, 58, 25, 30, 0,
        -20, 6, 9, 49, 47, 35, 19, 9,
        3, 22, 24, 45, 57, 40, 57, 36,
        -18, 28, 19, 47, 31, 34, 39, 23,
        -16, -27, 15, 6, 9, 17, 10, 5,
        -22, -23, -30, -16, -16, -23, -36, -32,
        -33, -28, -22, -43, -5, -32, -20, -41
    )

    private val mgKing = intArrayOf(
        -65, 23, 16, -15, -56, -34, 2, 13,
        29, -1, -20, -7, -8, -4, -38, -29,
        -9, 24, 2, -16, -20, 6, 22, -22,
        -17, -20, -12, -27, -30, -25, -14, -36,
        -49, -1, -27, -39, -46, -44, -33, -51,
        -14, -14, -22, -46, -44, -30, -15, -27,
        1, 7, -8, -64, -43, -16, 9, 8,
        -15, 36, 12, -54, 8, -28, 24, 14
    )

    private val egKing = intArrayOf(
        -74, -35, -18, -18, -11, 15, 4, -17,
        -12, 17, 14, 17, 17, 38, 23, 11,
        10, 17, 23, 15, 20, 45, 44, 13,
        -8, 22, 24, 27, 26, 33, 26, 3,
        -18, -4, 21, 24, 27, 23, 9, -11,
        -19, -3, 11, 21, 23, 16, 7, -9,
        -27, -11, 4, 13, 14, 4, -5, -17,
        -53, -34, -21, -11, -28, -14, -24, -43
    )

    private val mgTables = arrayOf(IntArray(64), mgPawn, mgKnight, mgBishop, mgRook, mgQueen, mgKing)
    private val egTables = arrayOf(IntArray(64), egPawn, egKnight, egBishop, egRook, egQueen, egKing)
    private val passedPawnBonusEg = intArrayOf(0, 10, 18, 34, 58, 92, 140, 0)

    fun evaluateForSideToMove(state: ChessGameState): Int {
        val board = state.board
        var mgWhite = 0
        var egWhite = 0
        var mgBlack = 0
        var egBlack = 0
        var gamePhase = 0

        var whiteBishops = 0
        var blackBishops = 0
        val whitePawnFiles = IntArray(8)
        val blackPawnFiles = IntArray(8)
        var whiteKingSq = 4
        var blackKingSq = 60

        for (sq in 0..63) {
            val p = board[sq]
            if (p == 0) continue
            val absP = abs(p)
            gamePhase += phaseInc[absP]
            val f = ChessSquare.fileOf(sq)

            if (p > 0) {
                val tblIdx = sq xor 56
                mgWhite += mgValue[absP] + mgTables[absP][tblIdx]
                egWhite += egValue[absP] + egTables[absP][tblIdx]
                if (absP == 3) whiteBishops++
                if (absP == 1) whitePawnFiles[f]++
                if (absP == 6) whiteKingSq = sq
            } else {
                mgBlack += mgValue[absP] + mgTables[absP][sq]
                egBlack += egValue[absP] + egTables[absP][sq]
                if (absP == 3) blackBishops++
                if (absP == 1) blackPawnFiles[f]++
                if (absP == 6) blackKingSq = sq
            }
        }

        if (whiteBishops >= 2) {
            mgWhite += 32
            egWhite += 48
        }
        if (blackBishops >= 2) {
            mgBlack += 32
            egBlack += 48
        }

        for (sq in 0..63) {
            val p = board[sq]
            if (p == 0) continue
            val f = ChessSquare.fileOf(sq)
            val r = ChessSquare.rankOf(sq)

            when (p) {
                1 -> {
                    if (whitePawnFiles[f] > 1) {
                        mgWhite -= 10
                        egWhite -= 14
                    }
                    val hasNeighbor = (f > 0 && whitePawnFiles[f - 1] > 0) || (f < 7 && whitePawnFiles[f + 1] > 0)
                    if (!hasNeighbor) {
                        mgWhite -= 12
                        egWhite -= 15
                    }
                    if (isWhitePassedPawn(board, f, r)) {
                        mgWhite += passedPawnBonusEg[r] / 2
                        egWhite += passedPawnBonusEg[r]
                    }
                }
                -1 -> {
                    if (blackPawnFiles[f] > 1) {
                        mgBlack -= 10
                        egBlack -= 14
                    }
                    val hasNeighbor = (f > 0 && blackPawnFiles[f - 1] > 0) || (f < 7 && blackPawnFiles[f + 1] > 0)
                    if (!hasNeighbor) {
                        mgBlack -= 12
                        egBlack -= 15
                    }
                    if (isBlackPassedPawn(board, f, r)) {
                        val relRank = 7 - r
                        mgBlack += passedPawnBonusEg[relRank] / 2
                        egBlack += passedPawnBonusEg[relRank]
                    }
                }
                4 -> {
                    if (whitePawnFiles[f] == 0) {
                        mgWhite += if (blackPawnFiles[f] == 0) 22 else 12
                    }
                }
                -4 -> {
                    if (blackPawnFiles[f] == 0) {
                        mgBlack += if (whitePawnFiles[f] == 0) 22 else 12
                    }
                }
            }
        }

        val mgPhase = gamePhase.coerceAtMost(24)
        val egPhase = 24 - mgPhase
        val mgDiff = (mgWhite - mgBlack) + (if (state.sideToMove == PieceColor.WHITE) 12 else -12)
        var egDiff = egWhite - egBlack

        if (egPhase >= 16 && abs(egDiff) >= 300) {
            val losingSq = if (egDiff > 0) blackKingSq else whiteKingSq
            val winningSq = if (egDiff > 0) whiteKingSq else blackKingSq
            val lf = ChessSquare.fileOf(losingSq)
            val lr = ChessSquare.rankOf(losingSq)
            val centerDist = max(3 - lf, lf - 4) + max(3 - lr, lr - 4)
            val kingsManhattan = abs(lf - ChessSquare.fileOf(winningSq)) + abs(lr - ChessSquare.rankOf(winningSq))
            val mopUp = centerDist * 14 + (14 - kingsManhattan) * 6
            if (egDiff > 0) egDiff += mopUp else egDiff -= mopUp
        }

        val whitePerspective = (mgDiff * mgPhase + egDiff * egPhase) / 24
        return if (state.sideToMove == PieceColor.WHITE) whitePerspective else -whitePerspective
    }

    private fun isWhitePassedPawn(board: IntArray, file: Int, rank: Int): Boolean {
        val fMin = (file - 1).coerceAtLeast(0)
        val fMax = (file + 1).coerceAtMost(7)
        for (r in (rank + 1)..6) {
            for (f in fMin..fMax) {
                if (board[ChessSquare.of(f, r)] == -1) return false
            }
        }
        return true
    }

    private fun isBlackPassedPawn(board: IntArray, file: Int, rank: Int): Boolean {
        val fMin = (file - 1).coerceAtLeast(0)
        val fMax = (file + 1).coerceAtMost(7)
        for (r in 1 until rank) {
            for (f in fMin..fMax) {
                if (board[ChessSquare.of(f, r)] == 1) return false
            }
        }
        return true
    }
}

class OfflineChessEngine {
    companion object {
        const val INF = 1_000_000
        const val MATE_SCORE = 900_000
        const val MATE_THRESHOLD = 890_000
        private const val MAX_PLY = 64
        private const val TT_SIZE = 1 shl 16
        private const val TT_MASK = TT_SIZE - 1
        private const val FLAG_NONE: Byte = 0
        private const val FLAG_EXACT: Byte = 1
        private const val FLAG_LOWER: Byte = 2
        private const val FLAG_UPPER: Byte = 3
    }

    private val ttKeys = LongArray(TT_SIZE)
    private val ttBestMoves = IntArray(TT_SIZE)
    private val ttScores = IntArray(TT_SIZE)
    private val ttDepths = ByteArray(TT_SIZE)
    private val ttFlags = ByteArray(TT_SIZE)

    private val killer1 = IntArray(MAX_PLY)
    private val killer2 = IntArray(MAX_PLY)
    private val historyScores = Array(2) { IntArray(4096) }
    private val pathHashes = LongArray(512)
    private var baseHistoryCount = 0

    private var deadlineMs = 0L
    private var aborted = false
    private var nodesVisited = 0L

    fun clearTranspositionTable() {
        ttKeys.fill(0L)
        ttBestMoves.fill(0)
        ttScores.fill(0)
        ttDepths.fill(0)
        ttFlags.fill(FLAG_NONE)
        for (c in 0..1) {
            historyScores[c].fill(0)
        }
    }

    fun findBestMove(
        state: ChessGameState,
        maxDepth: Int,
        timeBudgetMs: Long,
        positionHistory: List<Long>,
        evalNoiseCp: Int = 0
    ): EngineDecision {
        val legalRootMoves = ChessRules.generateLegalMoves(state)
        if (legalRootMoves.isEmpty()) {
            return EngineDecision(
                bestMove = ChessMove(0, 0),
                evalWhiteCp = 0,
                sourceLabel = "Offline KMP Engine"
            )
        }
        if (legalRootMoves.size == 1 && maxDepth <= 4) {
            val onlyMove = legalRootMoves.first()
            val next = ChessRules.makeMove(state, onlyMove)
            val rawEval = -PeSTOEvaluation.evaluateForSideToMove(next)
            val whiteEval = if (state.sideToMove == PieceColor.WHITE) rawEval else -rawEval
            val (_, rec) = ChessRules.recordMoveWithNotation(state, onlyMove, legalRootMoves)
            return EngineDecision(
                bestMove = onlyMove,
                evalWhiteCp = whiteEval,
                depth = 1,
                nodes = 1L,
                sourceLabel = "Vynucený tah",
                principalVariationCz = rec.sanCz
            )
        }

        killer1.fill(0)
        killer2.fill(0)
        for (c in 0..1) {
            for (i in 0 until 4096) {
                historyScores[c][i] = historyScores[c][i] ushr 2
            }
        }

        val histSlice = if (positionHistory.size > 200) positionHistory.takeLast(200) else positionHistory
        baseHistoryCount = histSlice.size
        for (i in histSlice.indices) {
            pathHashes[i] = histSlice[i]
        }

        nodesVisited = 0L
        aborted = false
        deadlineMs = currentTimeMillis() + timeBudgetMs.coerceAtLeast(80L)

        var bestMove = legalRootMoves.first()
        var bestScoreSide = 0
        var completedDepth = 1
        val targetDepth = maxDepth.coerceIn(1, 20)

        for (depth in 1..targetDepth) {
            var alpha = -INF
            val beta = INF
            var iterBestMove = bestMove
            var iterBestScore = -INF

            val orderedRoot = orderMoves(state, legalRootMoves, 0, bestMove.encodeCompact())
            for (idx in orderedRoot.indices) {
                val mv = orderedRoot[idx]
                val nextState = ChessRules.makeMove(state, mv)
                pushHash(0, nextState.zobristHash)

                val score = if (idx == 0) {
                    -negamax(nextState, depth - 1, -beta, -alpha, 1, allowNull = true)
                } else {
                    var s = -negamax(nextState, depth - 1, -alpha - 1, -alpha, 1, allowNull = true)
                    if (s > alpha && s < beta && !aborted) {
                        s = -negamax(nextState, depth - 1, -beta, -alpha, 1, allowNull = true)
                    }
                    s
                }

                if (aborted && depth > 1) break

                val noisyScore = if (evalNoiseCp > 0 && abs(score) < MATE_THRESHOLD) {
                    score + Random.nextInt(-evalNoiseCp, evalNoiseCp + 1)
                } else {
                    score
                }

                if (noisyScore > iterBestScore) {
                    iterBestScore = noisyScore
                    iterBestMove = mv
                }
                if (noisyScore > alpha) {
                    alpha = noisyScore
                }
            }

            if (!aborted || depth == 1) {
                bestMove = iterBestMove
                bestScoreSide = iterBestScore
                completedDepth = depth
                storeTransposition(state.zobristHash, bestMove.encodeCompact(), bestScoreSide, depth, FLAG_EXACT, 0)
            }

            if (aborted || abs(bestScoreSide) >= MATE_THRESHOLD) break
            if (currentTimeMillis() >= deadlineMs) break
        }

        val whiteCp = if (state.sideToMove == PieceColor.WHITE) bestScoreSide else -bestScoreSide
        val mateWhite = if (abs(whiteCp) >= MATE_THRESHOLD) {
            val plies = (MATE_SCORE - abs(whiteCp)).coerceAtLeast(1)
            val fullMoves = (plies + 1) / 2
            if (whiteCp > 0) fullMoves else -fullMoves
        } else {
            null
        }

        val pvText = extractPrincipalVariationCz(state, bestMove, maxPlies = 5)
        return EngineDecision(
            bestMove = bestMove,
            evalWhiteCp = whiteCp,
            mateInMovesWhite = mateWhite,
            depth = completedDepth,
            nodes = nodesVisited,
            sourceLabel = "Offline KMP Engine (hl. $completedDepth)",
            openingName = OpeningBook.detectOpeningName(state),
            principalVariationCz = pvText
        )
    }

    private fun negamax(
        state: ChessGameState,
        depthRemaining: Int,
        alphaInit: Int,
        betaInit: Int,
        ply: Int,
        allowNull: Boolean
    ): Int {
        nodesVisited++
        if ((nodesVisited and 1023L) == 0L && currentTimeMillis() >= deadlineMs) {
            aborted = true
            return 0
        }

        if (ply > 0 && (state.halfMoveClock >= 100 || isRepetitionInSearch(state.zobristHash, ply, state.halfMoveClock))) {
            return 0
        }

        if (ply >= MAX_PLY - 1) {
            return PeSTOEvaluation.evaluateForSideToMove(state)
        }

        val inCheck = ChessRules.isInCheck(state)
        val effectiveDepth = if (inCheck) depthRemaining + 1 else depthRemaining

        if (effectiveDepth <= 0) {
            return quiescence(state, alphaInit, betaInit, ply, 0)
        }

        var alpha = alphaInit
        var beta = betaInit

        val ttIdx = ttIndex(state.zobristHash)
        var ttMoveEncoded = 0
        if (ttKeys[ttIdx] == state.zobristHash && ttFlags[ttIdx] != FLAG_NONE) {
            ttMoveEncoded = ttBestMoves[ttIdx]
            val storedDepth = ttDepths[ttIdx].toInt()
            if (storedDepth >= effectiveDepth && ply > 0) {
                val storedScore = scoreFromTt(ttScores[ttIdx], ply)
                when (ttFlags[ttIdx]) {
                    FLAG_EXACT -> return storedScore
                    FLAG_LOWER -> if (storedScore > alpha) alpha = storedScore
                    FLAG_UPPER -> if (storedScore < beta) beta = storedScore
                }
                if (alpha >= beta) return storedScore
            }
        }

        if (allowNull && !inCheck && effectiveDepth >= 3 && hasNonPawnMaterial(state.board, state.sideToMove)) {
            val nullState = ChessRules.makeNullMove(state)
            pushHash(ply, nullState.zobristHash)
            val nullScore = -negamax(nullState, effectiveDepth - 1 - 2, -beta, -beta + 1, ply + 1, allowNull = false)
            if (aborted) return 0
            if (nullScore >= beta && abs(nullScore) < MATE_THRESHOLD) {
                return beta
            }
        }

        val legalMoves = ChessRules.generateLegalMoves(state)
        if (legalMoves.isEmpty()) {
            return if (inCheck) -(MATE_SCORE - ply) else 0
        }

        val ordered = orderMoves(state, legalMoves, ply, ttMoveEncoded)
        var bestScore = -INF
        var bestMoveEncoded = ordered.first().encodeCompact()
        val origAlpha = alpha

        for (idx in ordered.indices) {
            val mv = ordered[idx]
            val isCapture = state.board[mv.to] != 0 || mv.isEnPassant
            val isQuiet = !isCapture && mv.promotion == null
            val nextState = ChessRules.makeMove(state, mv)
            pushHash(ply, nextState.zobristHash)

            var score: Int
            if (idx == 0) {
                score = -negamax(nextState, effectiveDepth - 1, -beta, -alpha, ply + 1, allowNull = true)
            } else {
                val reduce = if (effectiveDepth >= 3 && idx >= 4 && isQuiet && !inCheck && !ChessRules.isInCheck(nextState)) 1 else 0
                score = -negamax(nextState, effectiveDepth - 1 - reduce, -alpha - 1, -alpha, ply + 1, allowNull = true)
                if (reduce > 0 && score > alpha && !aborted) {
                    score = -negamax(nextState, effectiveDepth - 1, -alpha - 1, -alpha, ply + 1, allowNull = true)
                }
                if (score > alpha && score < beta && !aborted) {
                    score = -negamax(nextState, effectiveDepth - 1, -beta, -alpha, ply + 1, allowNull = true)
                }
            }

            if (aborted) return 0

            if (score > bestScore) {
                bestScore = score
                bestMoveEncoded = mv.encodeCompact()
            }
            if (score > alpha) {
                alpha = score
            }
            if (alpha >= beta) {
                if (isQuiet && ply < MAX_PLY) {
                    val enc = mv.encodeCompact()
                    if (killer1[ply] != enc) {
                        killer2[ply] = killer1[ply]
                        killer1[ply] = enc
                    }
                    val colorIdx = if (state.sideToMove == PieceColor.WHITE) 0 else 1
                    val hIdx = ((mv.from and 63) shl 6) or (mv.to and 63)
                    historyScores[colorIdx][hIdx] = (historyScores[colorIdx][hIdx] + effectiveDepth * effectiveDepth)
                        .coerceAtMost(60_000)
                }
                break
            }
        }

        val bound = when {
            bestScore <= origAlpha -> FLAG_UPPER
            bestScore >= beta -> FLAG_LOWER
            else -> FLAG_EXACT
        }
        storeTransposition(state.zobristHash, bestMoveEncoded, bestScore, effectiveDepth, bound, ply)
        return bestScore
    }

    private fun quiescence(
        state: ChessGameState,
        alphaInit: Int,
        beta: Int,
        ply: Int,
        qDepth: Int
    ): Int {
        nodesVisited++
        if ((nodesVisited and 1023L) == 0L && currentTimeMillis() >= deadlineMs) {
            aborted = true
            return 0
        }

        var alpha = alphaInit
        val inCheck = ChessRules.isInCheck(state)

        if (!inCheck) {
            val standPat = PeSTOEvaluation.evaluateForSideToMove(state)
            if (standPat >= beta) return beta
            if (standPat > alpha) alpha = standPat
            if (qDepth >= 8 || ply >= MAX_PLY - 1) return alpha
        }

        val moves = ChessRules.generateLegalMoves(state, capturesOnly = !inCheck)
        if (moves.isEmpty()) {
            return if (inCheck) -(MATE_SCORE - ply) else alpha
        }

        val ordered = orderMoves(state, moves, ply, 0)
        for (mv in ordered) {
            val next = ChessRules.makeMove(state, mv)
            val score = -quiescence(next, -beta, -alpha, ply + 1, qDepth + 1)
            if (aborted) return 0
            if (score >= beta) return beta
            if (score > alpha) alpha = score
        }
        return alpha
    }

    private fun orderMoves(
        state: ChessGameState,
        moves: List<ChessMove>,
        ply: Int,
        ttMoveEncoded: Int
    ): List<ChessMove> {
        if (moves.size <= 1) return moves
        val board = state.board
        val colorIdx = if (state.sideToMove == PieceColor.WHITE) 0 else 1
        val k1 = if (ply < MAX_PLY) killer1[ply] else 0
        val k2 = if (ply < MAX_PLY) killer2[ply] else 0

        val scored = ArrayList<Pair<Int, ChessMove>>(moves.size)
        for (mv in moves) {
            val enc = mv.encodeCompact()
            val score = when {
                enc == ttMoveEncoded -> 1_000_000
                board[mv.to] != 0 || mv.isEnPassant || mv.promotion != null -> {
                    val victim = if (mv.isEnPassant) 100 else (PieceType.fromAbsCode(abs(board[mv.to]))?.baseCentipawns ?: 0)
                    val attacker = PieceType.fromAbsCode(abs(board[mv.from]))?.baseCentipawns ?: 100
                    val promoVal = mv.promotion?.baseCentipawns ?: 0
                    200_000 + victim * 12 + promoVal * 10 - attacker
                }
                enc == k1 -> 120_000
                enc == k2 -> 110_000
                else -> {
                    val hIdx = ((mv.from and 63) shl 6) or (mv.to and 63)
                    historyScores[colorIdx][hIdx]
                }
            }
            scored.add(score to mv)
        }
        scored.sortByDescending { it.first }
        return scored.map { it.second }
    }

    private fun hasNonPawnMaterial(board: IntArray, side: PieceColor): Boolean {
        val sign = side.sign
        for (p in board) {
            if (p * sign > 0) {
                val a = abs(p)
                if (a in 2..5) return true
            }
        }
        return false
    }

    private fun pushHash(ply: Int, hash: Long) {
        val idx = baseHistoryCount + ply
        if (idx in pathHashes.indices) {
            pathHashes[idx] = hash
        }
    }

    private fun isRepetitionInSearch(hash: Long, ply: Int, halfMoveClock: Int): Boolean {
        val currentIdx = baseHistoryCount + ply - 1
        val minIdx = (currentIdx - halfMoveClock).coerceAtLeast(0)
        var i = currentIdx - 2
        while (i >= minIdx) {
            if (i in pathHashes.indices && pathHashes[i] == hash) return true
            i -= 2
        }
        return false
    }

    private fun ttIndex(hash: Long): Int = ((hash ushr 32).toInt() xor hash.toInt()) and TT_MASK

    private fun scoreToTt(score: Int, ply: Int): Int = when {
        score >= MATE_THRESHOLD -> score + ply
        score <= -MATE_THRESHOLD -> score - ply
        else -> score
    }

    private fun scoreFromTt(score: Int, ply: Int): Int = when {
        score >= MATE_THRESHOLD -> score - ply
        score <= -MATE_THRESHOLD -> score + ply
        else -> score
    }

    private fun storeTransposition(hash: Long, bestMoveEncoded: Int, score: Int, depth: Int, flag: Byte, ply: Int) {
        val idx = ttIndex(hash)
        ttKeys[idx] = hash
        ttBestMoves[idx] = bestMoveEncoded
        ttScores[idx] = scoreToTt(score, ply)
        ttDepths[idx] = depth.coerceIn(0, 63).toByte()
        ttFlags[idx] = flag
    }

    private fun extractPrincipalVariationCz(rootState: ChessGameState, firstMove: ChessMove, maxPlies: Int): String {
        val tokens = ArrayList<String>(maxPlies)
        var cursor = rootState
        var nextMove: ChessMove? = firstMove

        for (step in 0 until maxPlies) {
            val mv = nextMove ?: break
            val legal = ChessRules.generateLegalMoves(cursor)
            if (mv !in legal) break
            val (after, rec) = ChessRules.recordMoveWithNotation(cursor, mv, legal)
            tokens.add(rec.sanCz)
            cursor = after

            val idx = ttIndex(cursor.zobristHash)
            nextMove = if (ttKeys[idx] == cursor.zobristHash && ttBestMoves[idx] != 0) {
                ChessMove.decodeCompact(ttBestMoves[idx])
            } else {
                null
            }
        }
        return tokens.joinToString(" ")
    }
}
