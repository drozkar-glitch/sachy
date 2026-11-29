package cz.mares.sachy

import kotlin.math.abs

object ZobristHasher {
    private val pieceSquareKeys = Array(13) { LongArray(64) }
    private val sideBlackKey: Long
    private val castlingKeys = LongArray(16)
    private val epFileKeys = LongArray(9)

    init {
        var seed = -7046029254386353131L
        fun nextLong(): Long {
            seed += -7046029254386353131L
            var z = seed
            z = (z xor (z ushr 30)) * -4658895280553007687L
            z = (z xor (z ushr 27)) * -7723592293110705685L
            return z xor (z ushr 31)
        }

        for (p in 0..12) {
            for (sq in 0..63) {
                pieceSquareKeys[p][sq] = if (p == 6) 0L else nextLong()
            }
        }
        sideBlackKey = nextLong()
        for (c in 0..15) {
            castlingKeys[c] = nextLong()
        }
        for (f in 0..8) {
            epFileKeys[f] = if (f == 8) 0L else nextLong()
        }
    }

    fun compute(
        board: IntArray,
        sideToMove: PieceColor,
        castlingRights: Int,
        epSquare: Int
    ): Long {
        var h = 0L
        for (sq in 0..63) {
            val piece = board[sq]
            if (piece != 0) {
                h = h xor pieceSquareKeys[piece + 6][sq]
            }
        }
        if (sideToMove == PieceColor.BLACK) {
            h = h xor sideBlackKey
        }
        h = h xor castlingKeys[castlingRights and 15]
        val epIdx = if (epSquare in 0..63) ChessSquare.fileOf(epSquare) else 8
        h = h xor epFileKeys[epIdx]
        return h
    }
}

object ChessRules {
    private val knightOffsets = arrayOf(
        intArrayOf(-1, 2), intArrayOf(1, 2),
        intArrayOf(-2, 1), intArrayOf(2, 1),
        intArrayOf(-2, -1), intArrayOf(2, -1),
        intArrayOf(-1, -2), intArrayOf(1, -2)
    )

    private val kingOffsets = arrayOf(
        intArrayOf(-1, 1), intArrayOf(0, 1), intArrayOf(1, 1),
        intArrayOf(-1, 0), intArrayOf(1, 0),
        intArrayOf(-1, -1), intArrayOf(0, -1), intArrayOf(1, -1)
    )

    private val bishopDirs = arrayOf(
        intArrayOf(-1, 1), intArrayOf(1, 1),
        intArrayOf(-1, -1), intArrayOf(1, -1)
    )

    private val rookDirs = arrayOf(
        intArrayOf(0, 1), intArrayOf(0, -1),
        intArrayOf(-1, 0), intArrayOf(1, 0)
    )

    private val queenDirs = arrayOf(
        intArrayOf(-1, 1), intArrayOf(1, 1),
        intArrayOf(-1, -1), intArrayOf(1, -1),
        intArrayOf(0, 1), intArrayOf(0, -1),
        intArrayOf(-1, 0), intArrayOf(1, 0)
    )

    private val promoTypes = arrayOf(
        PieceType.QUEEN,
        PieceType.ROOK,
        PieceType.BISHOP,
        PieceType.KNIGHT
    )

    fun initialState(): ChessGameState {
        return parseFen(ChessGameState.INITIAL_FEN) ?: fallbackInitialState()
    }

    private fun fallbackInitialState(): ChessGameState {
        val b = IntArray(64)
        val backRank = intArrayOf(4, 2, 3, 5, 6, 3, 2, 4)
        for (f in 0..7) {
            b[f] = backRank[f]
            b[8 + f] = 1
            b[48 + f] = -1
            b[56 + f] = -backRank[f]
        }
        val hash = ZobristHasher.compute(b, PieceColor.WHITE, 15, -1)
        return ChessGameState(b, PieceColor.WHITE, 15, -1, 0, 1, hash)
    }

    fun parseFen(fen: String): ChessGameState? {
        val parts = fen.trim().split(Regex("\\s+"))
        if (parts.size < 2) return null

        val rows = parts[0].split('/')
        if (rows.size != 8) return null

        val board = IntArray(64)
        var whiteKings = 0
        var blackKings = 0

        for (fenRowIdx in 0..7) {
            val rank = 7 - fenRowIdx
            var file = 0
            for (ch in rows[fenRowIdx]) {
                if (ch in '1'..'8') {
                    file += (ch.code - '0'.code)
                } else {
                    if (file > 7) return null
                    val sign = if (ch.isUpperCase()) 1 else -1
                    val code = when (ch.lowercaseChar()) {
                        'p' -> 1
                        'n' -> 2
                        'b' -> 3
                        'r' -> 4
                        'q' -> 5
                        'k' -> 6
                        else -> return null
                    }
                    val signedPiece = sign * code
                    if (signedPiece == 6) whiteKings++
                    if (signedPiece == -6) blackKings++
                    board[ChessSquare.of(file, rank)] = signedPiece
                    file++
                }
            }
            if (file != 8) return null
        }

        if (whiteKings != 1 || blackKings != 1) return null

        val sideToMove = when (parts[1].lowercase()) {
            "w" -> PieceColor.WHITE
            "b" -> PieceColor.BLACK
            else -> return null
        }

        var castling = 0
        val castleStr = parts.getOrNull(2) ?: "-"
        if (castleStr != "-") {
            if ('K' in castleStr && board[4] == 6 && board[7] == 4) castling = castling or ChessGameState.CASTLE_WK
            if ('Q' in castleStr && board[4] == 6 && board[0] == 4) castling = castling or ChessGameState.CASTLE_WQ
            if ('k' in castleStr && board[60] == -6 && board[63] == -4) castling = castling or ChessGameState.CASTLE_BK
            if ('q' in castleStr && board[60] == -6 && board[56] == -4) castling = castling or ChessGameState.CASTLE_BQ
        }

        val epStr = parts.getOrNull(3) ?: "-"
        val epSq = if (epStr == "-") -1 else ChessSquare.fromAlgebraic(epStr)
        val halfMove = parts.getOrNull(4)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val fullMove = parts.getOrNull(5)?.toIntOrNull()?.coerceAtLeast(1) ?: 1

        if (isKingInCheck(board, sideToMove.opposite)) return null

        val hash = ZobristHasher.compute(board, sideToMove, castling, epSq)
        return ChessGameState(
            board = board,
            sideToMove = sideToMove,
            castlingRights = castling,
            epSquare = epSq,
            halfMoveClock = halfMove,
            fullMoveNumber = fullMove,
            zobristHash = hash
        )
    }

    fun toFen(state: ChessGameState): String {
        val sb = StringBuilder(80)
        for (rank in 7 downTo 0) {
            var emptyCount = 0
            for (file in 0..7) {
                val p = state.board[ChessSquare.of(file, rank)]
                if (p == 0) {
                    emptyCount++
                } else {
                    if (emptyCount > 0) {
                        sb.append(emptyCount)
                        emptyCount = 0
                    }
                    val ch = when (abs(p)) {
                        1 -> 'p'
                        2 -> 'n'
                        3 -> 'b'
                        4 -> 'r'
                        5 -> 'q'
                        6 -> 'k'
                        else -> '?'
                    }
                    sb.append(if (p > 0) ch.uppercaseChar() else ch)
                }
            }
            if (emptyCount > 0) sb.append(emptyCount)
            if (rank > 0) sb.append('/')
        }

        sb.append(if (state.sideToMove == PieceColor.WHITE) " w " else " b ")

        if (state.castlingRights == 0) {
            sb.append('-')
        } else {
            if ((state.castlingRights and ChessGameState.CASTLE_WK) != 0) sb.append('K')
            if ((state.castlingRights and ChessGameState.CASTLE_WQ) != 0) sb.append('Q')
            if ((state.castlingRights and ChessGameState.CASTLE_BK) != 0) sb.append('k')
            if ((state.castlingRights and ChessGameState.CASTLE_BQ) != 0) sb.append('q')
        }

        sb.append(' ')
        sb.append(if (state.epSquare in 0..63) ChessSquare.toAlgebraic(state.epSquare) else "-")
        sb.append(' ')
        sb.append(state.halfMoveClock)
        sb.append(' ')
        sb.append(state.fullMoveNumber)
        return sb.toString()
    }

    fun toBookFenKey(state: ChessGameState): String {
        val full = toFen(state)
        val parts = full.split(' ')
        return if (parts.size >= 4) "${parts[0]} ${parts[1]} ${parts[2]} ${parts[3]}" else full
    }

    fun findKingSquare(board: IntArray, color: PieceColor): Int {
        val target = 6 * color.sign
        for (sq in 0..63) {
            if (board[sq] == target) return sq
        }
        return -1
    }

    fun isSquareAttacked(board: IntArray, sq: Int, byColor: PieceColor): Boolean {
        val file = ChessSquare.fileOf(sq)
        val rank = ChessSquare.rankOf(sq)
        val sign = byColor.sign

        val pawnSourceRank = rank - sign
        if (pawnSourceRank in 0..7) {
            val attackerPawn = 1 * sign
            if (file > 0 && board[ChessSquare.of(file - 1, pawnSourceRank)] == attackerPawn) return true
            if (file < 7 && board[ChessSquare.of(file + 1, pawnSourceRank)] == attackerPawn) return true
        }

        val attackerKnight = 2 * sign
        for (off in knightOffsets) {
            val nf = file + off[0]
            val nr = rank + off[1]
            if (nf in 0..7 && nr in 0..7) {
                if (board[ChessSquare.of(nf, nr)] == attackerKnight) return true
            }
        }

        val attackerKing = 6 * sign
        for (off in kingOffsets) {
            val nf = file + off[0]
            val nr = rank + off[1]
            if (nf in 0..7 && nr in 0..7) {
                if (board[ChessSquare.of(nf, nr)] == attackerKing) return true
            }
        }

        val attackerBishop = 3 * sign
        val attackerQueen = 5 * sign
        for (dir in bishopDirs) {
            var nf = file + dir[0]
            var nr = rank + dir[1]
            while (nf in 0..7 && nr in 0..7) {
                val p = board[ChessSquare.of(nf, nr)]
                if (p != 0) {
                    if (p == attackerBishop || p == attackerQueen) return true
                    break
                }
                nf += dir[0]
                nr += dir[1]
            }
        }

        val attackerRook = 4 * sign
        for (dir in rookDirs) {
            var nf = file + dir[0]
            var nr = rank + dir[1]
            while (nf in 0..7 && nr in 0..7) {
                val p = board[ChessSquare.of(nf, nr)]
                if (p != 0) {
                    if (p == attackerRook || p == attackerQueen) return true
                    break
                }
                nf += dir[0]
                nr += dir[1]
            }
        }

        return false
    }

    fun isKingInCheck(board: IntArray, color: PieceColor): Boolean {
        val kingSq = findKingSquare(board, color)
        if (kingSq < 0) return false
        return isSquareAttacked(board, kingSq, color.opposite)
    }

    fun isInCheck(state: ChessGameState): Boolean {
        return isKingInCheck(state.board, state.sideToMove)
    }

    fun generateLegalMoves(state: ChessGameState, capturesOnly: Boolean = false): List<ChessMove> {
        val pseudo = ArrayList<ChessMove>(48)
        val board = state.board
        val us = state.sideToMove
        val sign = us.sign
        val enemy = us.opposite

        for (sq in 0..63) {
            val p = board[sq]
            if (p * sign <= 0) continue

            val file = ChessSquare.fileOf(sq)
            val rank = ChessSquare.rankOf(sq)

            when (abs(p)) {
                1 -> {
                    val nextRank = rank + sign
                    if (nextRank in 0..7) {
                        val isPromo = (us == PieceColor.WHITE && nextRank == 7) ||
                            (us == PieceColor.BLACK && nextRank == 0)

                        val oneAhead = ChessSquare.of(file, nextRank)
                        if (board[oneAhead] == 0) {
                            if (isPromo) {
                                if (capturesOnly) {
                                    pseudo.add(ChessMove(sq, oneAhead, promotion = PieceType.QUEEN))
                                } else {
                                    for (pr in promoTypes) {
                                        pseudo.add(ChessMove(sq, oneAhead, promotion = pr))
                                    }
                                }
                            } else if (!capturesOnly) {
                                pseudo.add(ChessMove(sq, oneAhead))
                                val startRank = if (us == PieceColor.WHITE) 1 else 6
                                if (rank == startRank) {
                                    val twoAhead = ChessSquare.of(file, rank + 2 * sign)
                                    if (board[twoAhead] == 0) {
                                        pseudo.add(ChessMove(sq, twoAhead))
                                    }
                                }
                            }
                        }

                        for (df in intArrayOf(-1, 1)) {
                            val nf = file + df
                            if (nf !in 0..7) continue
                            val targetSq = ChessSquare.of(nf, nextRank)
                            val targetPiece = board[targetSq]
                            if (targetPiece * sign < 0) {
                                if (isPromo) {
                                    if (capturesOnly) {
                                        pseudo.add(ChessMove(sq, targetSq, promotion = PieceType.QUEEN))
                                    } else {
                                        for (pr in promoTypes) {
                                            pseudo.add(ChessMove(sq, targetSq, promotion = pr))
                                        }
                                    }
                                } else {
                                    pseudo.add(ChessMove(sq, targetSq))
                                }
                            } else if (targetSq == state.epSquare) {
                                pseudo.add(ChessMove(sq, targetSq, isEnPassant = true))
                            }
                        }
                    }
                }

                2 -> {
                    for (off in knightOffsets) {
                        val nf = file + off[0]
                        val nr = rank + off[1]
                        if (nf !in 0..7 || nr !in 0..7) continue
                        val to = ChessSquare.of(nf, nr)
                        val tp = board[to]
                        if (capturesOnly) {
                            if (tp * sign < 0) pseudo.add(ChessMove(sq, to))
                        } else if (tp * sign <= 0) {
                            pseudo.add(ChessMove(sq, to))
                        }
                    }
                }

                3, 4, 5 -> {
                    val dirs = when (abs(p)) {
                        3 -> bishopDirs
                        4 -> rookDirs
                        else -> queenDirs
                    }
                    for (dir in dirs) {
                        var nf = file + dir[0]
                        var nr = rank + dir[1]
                        while (nf in 0..7 && nr in 0..7) {
                            val to = ChessSquare.of(nf, nr)
                            val tp = board[to]
                            if (tp == 0) {
                                if (!capturesOnly) pseudo.add(ChessMove(sq, to))
                            } else {
                                if (tp * sign < 0) pseudo.add(ChessMove(sq, to))
                                break
                            }
                            nf += dir[0]
                            nr += dir[1]
                        }
                    }
                }

                6 -> {
                    for (off in kingOffsets) {
                        val nf = file + off[0]
                        val nr = rank + off[1]
                        if (nf !in 0..7 || nr !in 0..7) continue
                        val to = ChessSquare.of(nf, nr)
                        val tp = board[to]
                        if (capturesOnly) {
                            if (tp * sign < 0) pseudo.add(ChessMove(sq, to))
                        } else if (tp * sign <= 0) {
                            pseudo.add(ChessMove(sq, to))
                        }
                    }

                    if (!capturesOnly) {
                        if (us == PieceColor.WHITE && sq == 4) {
                            if ((state.castlingRights and ChessGameState.CASTLE_WK) != 0 &&
                                board[7] == 4 && board[5] == 0 && board[6] == 0 &&
                                !isSquareAttacked(board, 4, enemy) &&
                                !isSquareAttacked(board, 5, enemy) &&
                                !isSquareAttacked(board, 6, enemy)
                            ) {
                                pseudo.add(ChessMove(4, 6, isCastling = true))
                            }
                            if ((state.castlingRights and ChessGameState.CASTLE_WQ) != 0 &&
                                board[0] == 4 && board[1] == 0 && board[2] == 0 && board[3] == 0 &&
                                !isSquareAttacked(board, 4, enemy) &&
                                !isSquareAttacked(board, 3, enemy) &&
                                !isSquareAttacked(board, 2, enemy)
                            ) {
                                pseudo.add(ChessMove(4, 2, isCastling = true))
                            }
                        } else if (us == PieceColor.BLACK && sq == 60) {
                            if ((state.castlingRights and ChessGameState.CASTLE_BK) != 0 &&
                                board[63] == -4 && board[61] == 0 && board[62] == 0 &&
                                !isSquareAttacked(board, 60, enemy) &&
                                !isSquareAttacked(board, 61, enemy) &&
                                !isSquareAttacked(board, 62, enemy)
                            ) {
                                pseudo.add(ChessMove(60, 62, isCastling = true))
                            }
                            if ((state.castlingRights and ChessGameState.CASTLE_BQ) != 0 &&
                                board[56] == -4 && board[57] == 0 && board[58] == 0 && board[59] == 0 &&
                                !isSquareAttacked(board, 60, enemy) &&
                                !isSquareAttacked(board, 59, enemy) &&
                                !isSquareAttacked(board, 58, enemy)
                            ) {
                                pseudo.add(ChessMove(60, 58, isCastling = true))
                            }
                        }
                    }
                }
            }
        }

        val legal = ArrayList<ChessMove>(pseudo.size)
        val scratch = board.copyOf()
        for (mv in pseudo) {
            state.board.copyInto(scratch)
            applyMoveOnArray(scratch, mv, us)
            if (!isKingInCheck(scratch, us)) {
                legal.add(mv)
            }
        }
        return legal
    }

    private fun applyMoveOnArray(board: IntArray, move: ChessMove, mover: PieceColor): Int {
        val movingPiece = board[move.from]
        var captured = board[move.to]
        board[move.from] = 0

        if (move.isEnPassant) {
            val capSq = ChessSquare.of(ChessSquare.fileOf(move.to), ChessSquare.rankOf(move.from))
            captured = board[capSq]
            board[capSq] = 0
        }

        if (move.isCastling) {
            when (move.to) {
                6 -> {
                    board[5] = board[7]
                    board[7] = 0
                }
                2 -> {
                    board[3] = board[0]
                    board[0] = 0
                }
                62 -> {
                    board[61] = board[63]
                    board[63] = 0
                }
                58 -> {
                    board[59] = board[56]
                    board[56] = 0
                }
            }
        }

        board[move.to] = if (move.promotion != null) {
            move.promotion.code * mover.sign
        } else {
            movingPiece
        }
        return captured
    }

    fun makeMove(state: ChessGameState, move: ChessMove): ChessGameState {
        val nextBoard = state.board.copyOf()
        val mover = state.sideToMove
        val movingPiece = nextBoard[move.from]
        val captured = applyMoveOnArray(nextBoard, move, mover)

        var nextCastling = state.castlingRights
        if (move.from == 4 || move.to == 4) nextCastling = nextCastling and (ChessGameState.CASTLE_WK or ChessGameState.CASTLE_WQ).inv()
        if (move.from == 60 || move.to == 60) nextCastling = nextCastling and (ChessGameState.CASTLE_BK or ChessGameState.CASTLE_BQ).inv()
        if (move.from == 7 || move.to == 7) nextCastling = nextCastling and ChessGameState.CASTLE_WK.inv()
        if (move.from == 0 || move.to == 0) nextCastling = nextCastling and ChessGameState.CASTLE_WQ.inv()
        if (move.from == 63 || move.to == 63) nextCastling = nextCastling and ChessGameState.CASTLE_BK.inv()
        if (move.from == 56 || move.to == 56) nextCastling = nextCastling and ChessGameState.CASTLE_BQ.inv()

        val nextEp = if (abs(movingPiece) == 1 && abs(ChessSquare.rankOf(move.to) - ChessSquare.rankOf(move.from)) == 2) {
            ChessSquare.of(ChessSquare.fileOf(move.from), (ChessSquare.rankOf(move.from) + ChessSquare.rankOf(move.to)) / 2)
        } else {
            -1
        }

        val nextHalfMove = if (abs(movingPiece) == 1 || captured != 0) 0 else state.halfMoveClock + 1
        val nextFullMove = if (mover == PieceColor.BLACK) state.fullMoveNumber + 1 else state.fullMoveNumber
        val nextSide = mover.opposite
        val nextHash = ZobristHasher.compute(nextBoard, nextSide, nextCastling, nextEp)

        return ChessGameState(
            board = nextBoard,
            sideToMove = nextSide,
            castlingRights = nextCastling,
            epSquare = nextEp,
            halfMoveClock = nextHalfMove,
            fullMoveNumber = nextFullMove,
            zobristHash = nextHash
        )
    }

    fun makeNullMove(state: ChessGameState): ChessGameState {
        val nextSide = state.sideToMove.opposite
        val nextHash = ZobristHasher.compute(state.board, nextSide, state.castlingRights, -1)
        return ChessGameState(
            board = state.board,
            sideToMove = nextSide,
            castlingRights = state.castlingRights,
            epSquare = -1,
            halfMoveClock = state.halfMoveClock + 1,
            fullMoveNumber = state.fullMoveNumber,
            zobristHash = nextHash
        )
    }

    fun parseUciMove(state: ChessGameState, uciRaw: String): ChessMove? {
        val clean = uciRaw.trim().lowercase()
        if (clean.length !in 4..5) return null
        val from = ChessSquare.fromAlgebraic(clean.substring(0, 2))
        val to = ChessSquare.fromAlgebraic(clean.substring(2, 4))
        if (from < 0 || to < 0) return null
        val promo = if (clean.length == 5) PieceType.fromPromoChar(clean[4]) else null

        val legalMoves = generateLegalMoves(state)
        return legalMoves.firstOrNull { mv ->
            mv.from == from && mv.to == to &&
                (mv.promotion == promo || (promo == null && mv.promotion == PieceType.QUEEN))
        }
    }

    fun recordMoveWithNotation(
        stateBefore: ChessGameState,
        move: ChessMove,
        legalMovesBefore: List<ChessMove> = generateLegalMoves(stateBefore),
        evalWhiteCp: Int? = null,
        engineSource: String? = null
    ): Pair<ChessGameState, MoveRecord> {
        val movingPieceCode = abs(stateBefore.board[move.from])
        val movingType = PieceType.fromAbsCode(movingPieceCode) ?: PieceType.PAWN
        val capturedPiece = if (move.isEnPassant) {
            val capSq = ChessSquare.of(ChessSquare.fileOf(move.to), ChessSquare.rankOf(move.from))
            stateBefore.board[capSq]
        } else {
            stateBefore.board[move.to]
        }

        val stateAfter = makeMove(stateBefore, move)
        val inCheckAfter = isInCheck(stateAfter)
        val repliesAfter = generateLegalMoves(stateAfter)
        val isMateAfter = inCheckAfter && repliesAfter.isEmpty()
        val suffix = when {
            isMateAfter -> "#"
            inCheckAfter -> "+"
            else -> ""
        }

        val (sanCz, sanPgn) = if (move.isCastling) {
            val castle = if (ChessSquare.fileOf(move.to) == 6) "O-O$suffix" else "O-O-O$suffix"
            castle to castle
        } else {
            val isCapture = capturedPiece != 0 || move.isEnPassant
            val destStr = ChessSquare.toAlgebraic(move.to)

            if (movingType == PieceType.PAWN) {
                val prefix = if (isCapture) "${('a'.code + ChessSquare.fileOf(move.from)).toChar()}x" else ""
                val promoCz = if (move.promotion != null) "=${move.promotion.czLetter}" else ""
                val promoPgn = if (move.promotion != null) "=${move.promotion.pgnLetter}" else ""
                "$prefix$destStr$promoCz$suffix" to "$prefix$destStr$promoPgn$suffix"
            } else {
                val ambiguous = legalMovesBefore.filter { other ->
                    other.from != move.from &&
                        other.to == move.to &&
                        abs(stateBefore.board[other.from]) == movingPieceCode
                }
                val disambig = if (ambiguous.isEmpty()) {
                    ""
                } else {
                    val sameFile = ambiguous.any { ChessSquare.fileOf(it.from) == ChessSquare.fileOf(move.from) }
                    val sameRank = ambiguous.any { ChessSquare.rankOf(it.from) == ChessSquare.rankOf(move.from) }
                    val fromAlg = ChessSquare.toAlgebraic(move.from)
                    when {
                        !sameFile -> "${fromAlg[0]}"
                        !sameRank -> "${fromAlg[1]}"
                        else -> fromAlg
                    }
                }
                val capStr = if (isCapture) "x" else ""
                "${movingType.czLetter}$disambig$capStr$destStr$suffix" to
                    "${movingType.pgnLetter}$disambig$capStr$destStr$suffix"
            }
        }

        val record = MoveRecord(
            move = move,
            sanCz = sanCz,
            sanPgn = sanPgn,
            uci = move.toUci(),
            fenAfter = toFen(stateAfter),
            zobristAfter = stateAfter.zobristHash,
            capturedPiece = capturedPiece,
            isCheck = inCheckAfter,
            isCheckmate = isMateAfter,
            evalWhiteCp = evalWhiteCp,
            engineSource = engineSource
        )
        return stateAfter to record
    }

    fun isInsufficientMaterial(board: IntArray): Boolean {
        var whiteBishops = 0
        var blackBishops = 0
        var whiteKnights = 0
        var blackKnights = 0
        var whiteBishopSquareColor = -1
        var blackBishopSquareColor = -1

        for (sq in 0..63) {
            val p = board[sq]
            if (p == 0 || abs(p) == 6) continue
            when (p) {
                1, -1, 4, -4, 5, -5 -> return false
                2 -> whiteKnights++
                -2 -> blackKnights++
                3 -> {
                    whiteBishops++
                    whiteBishopSquareColor = (ChessSquare.fileOf(sq) + ChessSquare.rankOf(sq)) and 1
                }
                -3 -> {
                    blackBishops++
                    blackBishopSquareColor = (ChessSquare.fileOf(sq) + ChessSquare.rankOf(sq)) and 1
                }
            }
        }

        val totalMinor = whiteBishops + blackBishops + whiteKnights + blackKnights
        if (totalMinor <= 1) return true
        if (totalMinor == 2 && whiteBishops == 1 && blackBishops == 1 && whiteBishopSquareColor == blackBishopSquareColor) {
            return true
        }
        return false
    }

    fun evaluateGameStatus(
        state: ChessGameState,
        positionHashesHistory: List<Long>,
        precomputedLegalMoves: List<ChessMove>? = null
    ): GameStatus {
        val legal = precomputedLegalMoves ?: generateLegalMoves(state)
        if (legal.isEmpty()) {
            return if (isInCheck(state)) {
                if (state.sideToMove == PieceColor.WHITE) {
                    GameStatus.CHECKMATE_BLACK_WINS
                } else {
                    GameStatus.CHECKMATE_WHITE_WINS
                }
            } else {
                GameStatus.STALEMATE
            }
        }

        if (state.halfMoveClock >= 100) {
            return GameStatus.DRAW_FIFTY_MOVES
        }

        var repetitions = 0
        for (h in positionHashesHistory) {
            if (h == state.zobristHash) repetitions++
        }
        if (repetitions >= 3) {
            return GameStatus.DRAW_THREEFOLD
        }

        if (isInsufficientMaterial(state.board)) {
            return GameStatus.DRAW_INSUFFICIENT_MATERIAL
        }

        return GameStatus.ONGOING
    }

    fun computeCapturedMaterial(state: ChessGameState): CapturedMaterialSummary {
        val initialCounts = intArrayOf(0, 8, 2, 2, 2, 1, 1)
        val whiteCurrent = IntArray(7)
        val blackCurrent = IntArray(7)
        var whitePoints = 0
        var blackPoints = 0

        val pawnWeights = intArrayOf(0, 1, 3, 3, 5, 9, 0)

        for (p in state.board) {
            if (p > 0) {
                whiteCurrent[p]++
                whitePoints += pawnWeights[p]
            } else if (p < 0) {
                val absP = -p
                blackCurrent[absP]++
                blackPoints += pawnWeights[absP]
            }
        }

        val capturedByWhite = ArrayList<PieceType>()
        val capturedByBlack = ArrayList<PieceType>()
        val displayOrder = intArrayOf(5, 4, 3, 2, 1)

        for (code in displayOrder) {
            val type = PieceType.fromAbsCode(code) ?: continue
            val missingBlack = (initialCounts[code] - blackCurrent[code]).coerceAtLeast(0)
            repeat(missingBlack) { capturedByWhite.add(type) }

            val missingWhite = (initialCounts[code] - whiteCurrent[code]).coerceAtLeast(0)
            repeat(missingWhite) { capturedByBlack.add(type) }
        }

        return CapturedMaterialSummary(
            capturedByWhite = capturedByWhite,
            capturedByBlack = capturedByBlack,
            whiteMaterialDiffPawns = whitePoints - blackPoints
        )
    }

    fun exportPgn(
        moves: List<MoveRecord>,
        whiteName: String,
        blackName: String,
        status: GameStatus,
        openingName: String?,
        initialFen: String = ChessGameState.INITIAL_FEN
    ): String {
        val sb = StringBuilder()
        sb.appendLine("[Event \"Šachový automat\"]")
        sb.appendLine("[Site \"cz.mares.sachy\"]")
        sb.appendLine("[White \"${whiteName.replace("\"", "'")}\"]")
        sb.appendLine("[Black \"${blackName.replace("\"", "'")}\"]")
        sb.appendLine("[Result \"${status.pgnResult}\"]")
        if (!openingName.isNullOrBlank()) {
            sb.appendLine("[Opening \"${openingName.replace("\"", "'")}\"]")
        }
        if (initialFen != ChessGameState.INITIAL_FEN) {
            sb.appendLine("[SetUp \"1\"]")
            sb.appendLine("[FEN \"$initialFen\"]")
        }
        sb.appendLine()

        for (i in moves.indices) {
            if (i % 2 == 0) {
                val moveNum = (i / 2) + 1
                sb.append("$moveNum. ")
            }
            sb.append(moves[i].sanPgn)
            sb.append(' ')
        }
        sb.append(status.pgnResult)
        return sb.toString().trim()
    }
}
