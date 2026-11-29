package cz.mares.sachy

import kotlin.random.Random

data class BookMoveCandidate(
    val uci: String,
    val openingName: String,
    val weight: Int
)

object OpeningBook {
    private data class OpeningLineDef(
        val nameCz: String,
        val weight: Int,
        val uciSequence: String
    )

    private val repertoire = listOf(
        OpeningLineDef("Italská hra (Giuoco Piano)", 10, "e2e4 e7e5 g1f3 b8c6 f1c4 f8c5 c2c3 g8f6 d2d3 d7d6 e1g1 e8g8"),
        OpeningLineDef("Italská hra (Hra dvou jezdců)", 9, "e2e4 e7e5 g1f3 b8c6 f1c4 g8f6 d2d3 f8e7 e1g1 e8g8 f1e1 d7d6"),
        OpeningLineDef("Španělská hra (Morphyho obrana)", 12, "e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5a4 g8f6 e1g1 f8e7 f1e1 b7b5 a4b3 d7d6 c2c3 e8g8"),
        OpeningLineDef("Španělská hra (Berlínská obrana)", 9, "e2e4 e7e5 g1f3 b8c6 f1b5 g8f6 e1g1 f6e4 d2d4 f8e7 d1e2 e4d6 b5c6 b7c6 d4e5 d6b7"),
        OpeningLineDef("Skotská hra", 8, "e2e4 e7e5 g1f3 b8c6 d2d4 e5d4 f3d4 g8f6 d4c6 b7c6 f1d3 d7d5 e4d5 c6d5"),
        OpeningLineDef("Ruská obrana (Petrov)", 7, "e2e4 e7e5 g1f3 g8f6 f3e5 d7d6 e5f3 f6e4 d2d4 d6d5 f1d3 f8d6 e1g1 e8g8"),
        OpeningLineDef("Královský gambit", 5, "e2e4 e7e5 f2f4 e5f4 g1f3 g7g5 f1c4 f8g7 d2d4 d7d6 e1g1 h7h6"),
        OpeningLineDef("Vídeňská hra", 6, "e2e4 e7e5 b1c3 g8f6 f1c4 f8c5 d2d3 d7d6 f2f4 b8c6 g1f3"),
        OpeningLineDef("Hra čtyř jezdců", 6, "e2e4 e7e5 g1f3 b8c6 b1c3 g8f6 f1b5 f8b4 e1g1 e8g8 d2d3 d7d6"),
        OpeningLineDef("Sicilská obrana (Najdorfova varianta)", 12, "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 a7a6 f1e3 e7e5 d4b3 f8e6"),
        OpeningLineDef("Sicilská obrana (Dračí varianta)", 9, "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 g7g6 f1e3 f8g7 f2f3 e8g8 d1d2 b8c6"),
        OpeningLineDef("Sicilská obrana (Klasická)", 9, "e2e4 c7c5 g1f3 e7e6 d2d4 c5d4 f3d4 b8c6 b1c3 d7d6 f1e2 g8f6 e1g1 f8e7"),
        OpeningLineDef("Sicilská obrana (Alapinova varianta)", 8, "e2e4 c7c5 c2c3 g8f6 e4e5 f6d5 d2d4 c5d4 g1f3 b8c6 f1c4 d5b6 c4b3"),
        OpeningLineDef("Francouzská obrana (Klasická)", 9, "e2e4 e7e6 d2d4 d7d5 b1c3 g8f6 c1g5 f8e7 e4e5 f6d7 g5e7 d8e7 f2f4"),
        OpeningLineDef("Francouzská obrana (Postupová)", 8, "e2e4 e7e6 d2d4 d7d5 e4e5 c7c5 c2c3 b8c6 g1f3 d8b6 f1e2 c5d4 c3d4"),
        OpeningLineDef("Obrana Caro-Kann (Klasická)", 10, "e2e4 c7c6 d2d4 d7d5 b1c3 d5e4 c3e4 c8f5 e4g3 f5g6 h2h4 h7h6 g1f3 b8d7"),
        OpeningLineDef("Obrana Caro-Kann (Postupová)", 8, "e2e4 c7c6 d2d4 d7d5 e4e5 c8f5 g1f3 e7e6 f1e2 c6c5 c1e3 d8b6"),
        OpeningLineDef("Skandinávská obrana", 7, "e2e4 d7d5 e4d5 d8d5 b1c3 d5a5 d2d4 g8f6 g1f3 c8f5 f1c4 e7e6"),
        OpeningLineDef("Pircova obrana", 6, "e2e4 d7d6 d2d4 g8f6 b1c3 g7g6 g1f3 f8g7 f1e2 e8g8 e1g1 c7c6"),
        OpeningLineDef("Aljechinova obrana", 5, "e2e4 g8f6 e4e5 f6d5 d2d4 d7d6 g1f3 c8g4 f1e2 e7e6 e1g1 f8e7"),
        OpeningLineDef("Dámský gambit (Odmítnutý)", 12, "d2d4 d7d5 c2c4 e7e6 b1c3 g8f6 c1g5 f8e7 e2e3 e8g8 g1f3 h7h6 g5h4 b7b6"),
        OpeningLineDef("Dámský gambit (Přijatý)", 8, "d2d4 d7d5 c2c4 d5c4 g1f3 g8f6 e2e3 e7e6 f1c4 c7c5 e1g1 a7a6"),
        OpeningLineDef("Slovanská obrana", 10, "d2d4 d7d5 c2c4 c7c6 g1f3 g8f6 b1c3 d5c4 a2a4 c8f5 e2e3 e7e6 f1c4 f8b4"),
        OpeningLineDef("Poloslovanská obrana", 8, "d2d4 d7d5 c2c4 c7c6 g1f3 g8f6 b1c3 e7e6 e2e3 b8d7 f1d3 d5c4 d3c4 b7b5"),
        OpeningLineDef("Londýnský systém", 10, "d2d4 d7d5 c1f4 g8f6 e2e3 c7c5 c2c3 b8c6 b1d2 e7e6 g1f3 f8d6 f4g3 e8g8"),
        OpeningLineDef("Královská indická obrana", 11, "d2d4 g8f6 c2c4 g7g6 b1c3 f8g7 e2e4 d7d6 g1f3 e8g8 f1e2 e7e5 e1g1 b8c6 d4d5 c6e7"),
        OpeningLineDef("Grünfeldova indická obrana", 8, "d2d4 g8f6 c2c4 g7g6 b1c3 d7d5 c4d5 f6d5 e2e4 d5c3 b2c3 f8g7 f1c4 c7c5 g1e2"),
        OpeningLineDef("Nimcovičova indická obrana", 10, "d2d4 g8f6 c2c4 e7e6 b1c3 f8b4 e2e3 e8g8 f1d3 d7d5 g1f3 c7c5 e1g1 b8c6"),
        OpeningLineDef("Dámská indická obrana", 8, "d2d4 g8f6 c2c4 e7e6 g1f3 b7b6 g2g3 c8b7 f1g2 f8e7 e1g1 e8g8 b1c3"),
        OpeningLineDef("Katalánské zahájení", 9, "d2d4 g8f6 c2c4 e7e6 g2g3 d7d5 f1g2 f8e7 g1f3 e8g8 e1g1 d5c4 d1c2 a7a6"),
        OpeningLineDef("Anglické zahájení (Symetrická)", 8, "c2c4 c7c5 b1c3 b8c6 g2g3 g7g6 f1g2 f8g7 g1f3 g8f6 e1g1 e8g8 d2d3 d7d6"),
        OpeningLineDef("Anglické zahájení (Obrácená sicilská)", 8, "c2c4 e7e5 b1c3 g8f6 g1f3 b8c6 g2g3 f8b4 f1g2 e8g8 e1g1 e5e4 f3g5 b4c3 b2c3 f8e8"),
        OpeningLineDef("Rétiho zahájení", 7, "g1f3 d7d5 c2c4 d5c4 e2e3 c7c5 f1c4 e7e6 e1g1 g8f6 d2d4 a7a6"),
        OpeningLineDef("Holandská obrana", 6, "d2d4 f7f5 g2g3 g8f6 f1g2 e7e6 g1f3 f8e7 e1g1 e8g8 c2c4 d7d6 b1c3")
    )

    private var initialized = false
    private val positionMoves = HashMap<String, MutableList<BookMoveCandidate>>()
    private val positionNames = HashMap<String, String>()

    private fun ensureLoaded() {
        if (initialized) return
        initialized = true

        val initial = ChessRules.initialState()
        for (line in repertoire) {
            var cursor = initial
            val tokens = line.uciSequence.split(' ').filter { it.isNotBlank() }
            for (ply in tokens.indices) {
                val uci = tokens[ply]
                val move = ChessRules.parseUciMove(cursor, uci) ?: break
                val keyBefore = ChessRules.toBookFenKey(cursor)
                val list = positionMoves.getOrPut(keyBefore) { ArrayList() }
                val existingIdx = list.indexOfFirst { it.uci == move.toUci() }
                if (existingIdx >= 0) {
                    val prev = list[existingIdx]
                    list[existingIdx] = prev.copy(weight = prev.weight + line.weight)
                } else {
                    list.add(BookMoveCandidate(move.toUci(), line.nameCz, line.weight))
                }
                cursor = ChessRules.makeMove(cursor, move)
                if (ply >= 1) {
                    val keyAfter = ChessRules.toBookFenKey(cursor)
                    positionNames[keyAfter] = line.nameCz
                }
            }
        }
    }

    fun detectOpeningName(state: ChessGameState): String? {
        ensureLoaded()
        return positionNames[ChessRules.toBookFenKey(state)]
    }

    fun pickMove(state: ChessGameState): Pair<ChessMove, String>? {
        ensureLoaded()
        val key = ChessRules.toBookFenKey(state)
        val candidates = positionMoves[key] ?: return null
        if (candidates.isEmpty()) return null

        val totalWeight = candidates.sumOf { it.weight }.coerceAtLeast(1)
        var roll = Random.nextInt(totalWeight)
        var chosen = candidates.first()
        for (cand in candidates) {
            roll -= cand.weight
            if (roll < 0) {
                chosen = cand
                break
            }
        }

        val move = ChessRules.parseUciMove(state, chosen.uci) ?: return null
        return move to chosen.openingName
    }
}
