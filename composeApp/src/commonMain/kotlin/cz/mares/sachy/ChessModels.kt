package cz.mares.sachy

import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
enum class PieceColor(val sign: Int, val titleCz: String) {
    WHITE(1, "Bílý"),
    BLACK(-1, "Černý");

    val opposite: PieceColor
        get() = if (this == WHITE) BLACK else WHITE
}

@Serializable
enum class PieceType(
    val code: Int,
    val czLetter: String,
    val pgnLetter: String,
    val uciPromo: Char,
    val baseCentipawns: Int,
    val nameCz: String
) {
    PAWN(1, "", "", 'p', 100, "Pěšec"),
    KNIGHT(2, "J", "N", 'n', 320, "Jezdec"),
    BISHOP(3, "S", "B", 'b', 330, "Střelec"),
    ROOK(4, "V", "R", 'r', 500, "Věž"),
    QUEEN(5, "D", "Q", 'q', 900, "Dáma"),
    KING(6, "K", "K", 'k', 20000, "Král");

    companion object {
        fun fromAbsCode(absCode: Int): PieceType? = when (absCode) {
            1 -> PAWN
            2 -> KNIGHT
            3 -> BISHOP
            4 -> ROOK
            5 -> QUEEN
            6 -> KING
            else -> null
        }

        fun fromPromoChar(ch: Char): PieceType? = when (ch.lowercaseChar()) {
            'q' -> QUEEN
            'r' -> ROOK
            'b' -> BISHOP
            'n' -> KNIGHT
            else -> null
        }
    }
}

object ChessSquare {
    fun of(file: Int, rank: Int): Int = (rank shl 3) or file
    fun fileOf(sq: Int): Int = sq and 7
    fun rankOf(sq: Int): Int = sq ushr 3

    fun toAlgebraic(sq: Int): String {
        if (sq !in 0..63) return "-"
        val f = ('a'.code + fileOf(sq)).toChar()
        val r = ('1'.code + rankOf(sq)).toChar()
        return "$f$r"
    }

    fun fromAlgebraic(str: String): Int {
        val clean = str.trim()
        if (clean.length != 2) return -1
        val f = clean[0].lowercaseChar().code - 'a'.code
        val r = clean[1].code - '1'.code
        if (f !in 0..7 || r !in 0..7) return -1
        return of(f, r)
    }
}

@Serializable
data class ChessMove(
    val from: Int,
    val to: Int,
    val promotion: PieceType? = null,
    val isCastling: Boolean = false,
    val isEnPassant: Boolean = false
) {
    fun toUci(): String {
        val base = ChessSquare.toAlgebraic(from) + ChessSquare.toAlgebraic(to)
        return if (promotion != null) "$base${promotion.uciPromo}" else base
    }

    fun encodeCompact(): Int {
        val promoIdx = promotion?.code ?: 0
        val flags = (if (isCastling) 1 else 0) or (if (isEnPassant) 2 else 0)
        return (from and 63) or ((to and 63) shl 6) or ((promoIdx and 7) shl 12) or (flags shl 15)
    }

    companion object {
        fun decodeCompact(encoded: Int): ChessMove {
            val from = encoded and 63
            val to = (encoded ushr 6) and 63
            val promoCode = (encoded ushr 12) and 7
            val flags = (encoded ushr 15) and 3
            return ChessMove(
                from = from,
                to = to,
                promotion = if (promoCode in 2..5) PieceType.fromAbsCode(promoCode) else null,
                isCastling = (flags and 1) != 0,
                isEnPassant = (flags and 2) != 0
            )
        }
    }
}

@Serializable
data class MoveRecord(
    val move: ChessMove,
    val sanCz: String,
    val sanPgn: String,
    val uci: String,
    val fenAfter: String,
    val zobristAfter: Long,
    val capturedPiece: Int = 0,
    val isCheck: Boolean = false,
    val isCheckmate: Boolean = false,
    val evalWhiteCp: Int? = null,
    val engineSource: String? = null
)

@Serializable
enum class GameStatus(
    val isFinished: Boolean,
    val titleCz: String,
    val subtitleCz: String,
    val winner: PieceColor?,
    val pgnResult: String
) {
    ONGOING(false, "Partie probíhá", "Hraje se podle pravidel FIDE", null, "*"),
    CHECKMATE_WHITE_WINS(true, "Šach mat! Bílý vítězí", "Černý král nemá únikové pole", PieceColor.WHITE, "1-0"),
    CHECKMATE_BLACK_WINS(true, "Šach mat! Černý vítězí", "Bílý král nemá únikové pole", PieceColor.BLACK, "0-1"),
    STALEMATE(true, "Remíza patem", "Hráč na tahu není v šachu a nemá žádný legální tah", null, "1/2-1/2"),
    DRAW_FIFTY_MOVES(true, "Remíza (50 tahů)", "50 tahů bez tahu pěšcem a bez braní", null, "1/2-1/2"),
    DRAW_THREEFOLD(true, "Remíza opakováním", "Třikrát nastala stejná pozice na šachovnici", null, "1/2-1/2"),
    DRAW_INSUFFICIENT_MATERIAL(true, "Remíza pro nedostatek materiálu", "Žádná strana nemůže dát technicky mat", null, "1/2-1/2"),
    TIMEOUT_WHITE_WINS(true, "Černý překročil čas", "Bílý vítězí na čas", PieceColor.WHITE, "1-0"),
    TIMEOUT_BLACK_WINS(true, "Bílý překročil čas", "Černý vítězí na čas", PieceColor.BLACK, "0-1"),
    RESIGNED_WHITE_WINS(true, "Černý vzdal partii", "Bílý vítězí vzdáním soupeře", PieceColor.WHITE, "1-0"),
    RESIGNED_BLACK_WINS(true, "Bílý vzdal partii", "Černý vítězí vzdáním soupeře", PieceColor.BLACK, "0-1"),
    DRAW_AGREED(true, "Smír dohodou", "Hráči se dohodli na remíze", null, "1/2-1/2"),
    ABANDONED_WHITE_WINS(true, "Černý opustil stůl", "Bílý vítězí kontumačně", PieceColor.WHITE, "1-0"),
    ABANDONED_BLACK_WINS(true, "Bílý opustil stůl", "Černý vítězí kontumačně", PieceColor.BLACK, "0-1")
}

@Serializable
enum class BotDifficulty(
    val titleCz: String,
    val subtitleCz: String,
    val approxElo: Int,
    val maxOfflineDepth: Int,
    val offlineTimeBudgetMs: Long,
    val evalNoiseCp: Int,
    val useOpeningBook: Boolean,
    val useCloudApis: Boolean
) {
    UCEN(
        titleCz = "Učeň",
        subtitleCz = "Klidné tempo pro seznámení s královskou hrou",
        approxElo = 800,
        maxOfflineDepth = 2,
        offlineTimeBudgetMs = 180L,
        evalNoiseCp = 135,
        useOpeningBook = false,
        useCloudApis = false
    ),
    REKREACNI(
        titleCz = "Dvořan",
        subtitleCz = "Hraje přirozeně, občas přehlédne taktiku",
        approxElo = 1200,
        maxOfflineDepth = 3,
        offlineTimeBudgetMs = 300L,
        evalNoiseCp = 65,
        useOpeningBook = true,
        useCloudApis = false
    ),
    KLUBOVY(
        titleCz = "Rytíř",
        subtitleCz = "Pevná zahájení a taktický postřeh",
        approxElo = 1600,
        maxOfflineDepth = 4,
        offlineTimeBudgetMs = 550L,
        evalNoiseCp = 22,
        useOpeningBook = true,
        useCloudApis = false
    ),
    KANDIDAT(
        titleCz = "Kandidát mistra",
        subtitleCz = "Hluboký propočet s PeSTO hodnocením",
        approxElo = 1900,
        maxOfflineDepth = 6,
        offlineTimeBudgetMs = 950L,
        evalNoiseCp = 0,
        useOpeningBook = true,
        useCloudApis = false
    ),
    MISTR_OFFLINE(
        titleCz = "Mistr",
        subtitleCz = "Plný výkon vestavěného enginu bez internetu",
        approxElo = 2150,
        maxOfflineDepth = 8,
        offlineTimeBudgetMs = 1750L,
        evalNoiseCp = 0,
        useOpeningBook = true,
        useCloudApis = false
    ),
    VELMISTR_CLOUD(
        titleCz = "Velmistr",
        subtitleCz = "Stockfish NNUE Cloud + 7figurové tabulky + offline záloha",
        approxElo = 3100,
        maxOfflineDepth = 8,
        offlineTimeBudgetMs = 1800L,
        evalNoiseCp = 0,
        useOpeningBook = true,
        useCloudApis = true
    )
}

@Serializable
enum class TimeControlPreset(
    val labelCz: String,
    val initialMs: Long,
    val incrementMs: Long
) {
    UNLIMITED("Bez hodin", 0L, 0L),
    BULLET_2_1("Bullet 2+1", 120_000L, 1_000L),
    BLITZ_3_2("Blitz 3+2", 180_000L, 2_000L),
    BLITZ_5_3("Blitz 5+3", 300_000L, 3_000L),
    RAPID_10_0("Rapid 10+0", 600_000L, 0L),
    RAPID_15_10("Rapid 15+10", 900_000L, 10_000L);

    val hasClock: Boolean
        get() = initialMs > 0L
}

@Serializable
enum class PlayMode(val labelCz: String) {
    VS_AUTOMAT("Proti botovi"),
    ONLINE_TABLE("Online stůl"),
    TWO_PLAYERS("2 hráči")
}

@Serializable
enum class AppThemeMode(val labelCz: String) {
    SYSTEM("Dle systému"),
    LIGHT("Denní"),
    DARK("Noční")
}

@Serializable
enum class BoardPalette(val labelCz: String) {
    AUTO_DEN_NOC("Automaticky podle Den / Noc"),
    KRALOVSKY_MAHAGON("Královský mahagon"),
    CISARSKY_MRAMOR("Císařský mramor"),
    SMARAGD("Turnajový smaragd"),
    OBSIDIAN("Noční obsidián")
}

@Serializable
enum class PieceVisualStyle(val labelCz: String, val shortBadge: String) {
    ROYAL_3D("3D Královské", "3D"),
    CLASSIC_2D("2D Turnajové", "2D")
}

@Serializable
data class SavedGameSnapshot(
    val initialFen: String = ChessGameState.INITIAL_FEN,
    val currentFen: String = ChessGameState.INITIAL_FEN,
    val moves: List<MoveRecord> = emptyList(),
    val status: GameStatus = GameStatus.ONGOING,
    val playMode: PlayMode = PlayMode.VS_AUTOMAT,
    val playerSide: PieceColor = PieceColor.WHITE,
    val difficulty: BotDifficulty = BotDifficulty.VELMISTR_CLOUD,
    val timePreset: TimeControlPreset = TimeControlPreset.RAPID_10_0,
    val whiteTimeMs: Long = 600_000L,
    val blackTimeMs: Long = 600_000L,
    val evalWhiteCp: Int = 15,
    val mateWhite: Int? = null,
    val openingName: String? = null,
    val engineSourceLabel: String = "Královská partie",
    val eloSettledForGame: Boolean = false
)

data class CapturedMaterialSummary(
    val capturedByWhite: List<PieceType>,
    val capturedByBlack: List<PieceType>,
    val whiteMaterialDiffPawns: Int
)

data class EngineDecision(
    val bestMove: ChessMove,
    val evalWhiteCp: Int,
    val mateInMovesWhite: Int? = null,
    val depth: Int = 0,
    val nodes: Long = 0L,
    val sourceLabel: String = "Královská partie",
    val openingName: String? = null,
    val principalVariationCz: String = ""
)

class ChessGameState(
    val board: IntArray,
    val sideToMove: PieceColor,
    val castlingRights: Int,
    val epSquare: Int,
    val halfMoveClock: Int,
    val fullMoveNumber: Int,
    val zobristHash: Long
) {
    fun copyState(): ChessGameState = ChessGameState(
        board = board.copyOf(),
        sideToMove = sideToMove,
        castlingRights = castlingRights,
        epSquare = epSquare,
        halfMoveClock = halfMoveClock,
        fullMoveNumber = fullMoveNumber,
        zobristHash = zobristHash
    )

    fun pieceAt(sq: Int): Int = if (sq in 0..63) board[sq] else 0

    fun countTotalPieces(): Int {
        var count = 0
        for (p in board) {
            if (p != 0) count++
        }
        return count
    }

    companion object {
        const val CASTLE_WK = 1
        const val CASTLE_WQ = 2
        const val CASTLE_BK = 4
        const val CASTLE_BQ = 8
        const val INITIAL_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
    }
}

fun formatEvalLabel(evalWhiteCp: Int, mateWhite: Int? = null): String {
    if (abs(evalWhiteCp) >= 950_000) {
        return "MAT"
    }
    if (mateWhite != null && mateWhite != 0) {
        val sign = if (mateWhite > 0) "+" else "-"
        return "${sign}M${abs(mateWhite)}"
    }
    if (abs(evalWhiteCp) >= 890_000) {
        val plies = (900_000 - abs(evalWhiteCp) + 1) / 2
        val sign = if (evalWhiteCp > 0) "+" else "-"
        return "${sign}M${plies.coerceAtLeast(1)}"
    }
    val sign = when {
        evalWhiteCp > 0 -> "+"
        evalWhiteCp < 0 -> "-"
        else -> ""
    }
    val absCp = abs(evalWhiteCp)
    val whole = absCp / 100
    val tenths = (absCp % 100) / 10
    return "$sign$whole.$tenths"
}

fun formatClockMillis(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    val totalSeconds = clamped / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val secStr = if (seconds < 10L) "0$seconds" else "$seconds"
    return if (clamped < 10_000L) {
        val tenths = (clamped % 1000L) / 100L
        "$minutes:$secStr.$tenths"
    } else {
        "$minutes:$secStr"
    }
}
