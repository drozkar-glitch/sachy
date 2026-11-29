package cz.mares.sachy

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.random.Random

private val RoyalLightColorScheme = lightColorScheme(
    primary = Color(0xFF92400E),
    onPrimary = Color(0xFFFFFBEB),
    primaryContainer = Color(0xFFFEF3C7),
    onPrimaryContainer = Color(0xFF451A03),
    secondary = Color(0xFF57412D),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF3E8D6),
    onSecondaryContainer = Color(0xFF291B0E),
    background = Color(0xFFF7F1E5),
    onBackground = Color(0xFF1F160F),
    surface = Color(0xFFFFFBF4),
    onSurface = Color(0xFF1F160F),
    surfaceVariant = Color(0xFFEDE2CE),
    onSurfaceVariant = Color(0xFF574433),
    outlineVariant = Color(0xFFD6C4A8)
)

private val RoyalDarkColorScheme = darkColorScheme(
    primary = Color(0xFFF59E0B),
    onPrimary = Color(0xFF231200),
    primaryContainer = Color(0xFF3D2607),
    onPrimaryContainer = Color(0xFFFDE68A),
    secondary = Color(0xFFD4AF37),
    onSecondary = Color(0xFF1C1404),
    secondaryContainer = Color(0xFF1A2234),
    onSecondaryContainer = Color(0xFFF8FAFC),
    background = Color(0xFF080B12),
    onBackground = Color(0xFFF8F4EC),
    surface = Color(0xFF111726),
    onSurface = Color(0xFFF8F4EC),
    surfaceVariant = Color(0xFF1B2438),
    onSurfaceVariant = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFF334155)
)

private val storageJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

@Composable
fun App() {
    val isDark = isSystemInDarkTheme()
    MaterialTheme(colorScheme = if (isDark) RoyalDarkColorScheme else RoyalLightColorScheme) {
        val bgBrush = if (isDark) {
            Brush.verticalGradient(
                listOf(Color(0xFF0D1322), Color(0xFF070A11), Color(0xFF0B0F1A))
            )
        } else {
            Brush.verticalGradient(
                listOf(Color(0xFFFAF5EA), Color(0xFFF2E8D5), Color(0xFFF7F1E5))
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            ChessSalonScreen(isDarkTheme = isDark)
        }
    }
}

@Composable
private fun ChessSalonScreen(isDarkTheme: Boolean) {
    val kvStore = rememberKeyValueStore()
    val credentialBridge = rememberCredentialBridge()
    val soundPlayer = rememberChessSoundPlayer()
    val scope = rememberCoroutineScope()
    val engine = remember { HybridChessAutomaton() }

    var soundEnabled by remember { mutableStateOf(kvStore.getString("sound_on", "1") == "1") }
    var showEvalBar by remember { mutableStateOf(kvStore.getString("eval_bar", "1") == "1") }
    var boardPalette by remember {
        val raw = kvStore.getString("palette_v2", BoardPalette.KRALOVSKY_MAHAGON.name)
        mutableStateOf(BoardPalette.entries.firstOrNull { it.name == raw } ?: BoardPalette.KRALOVSKY_MAHAGON)
    }
    var pieceStyle by remember {
        val raw = kvStore.getString("piece_style_v1", PieceVisualStyle.ROYAL_3D.name)
        mutableStateOf(PieceVisualStyle.entries.firstOrNull { it.name == raw } ?: PieceVisualStyle.ROYAL_3D)
    }

    var playerProfile by remember {
        val raw = kvStore.getString("online_profile", "")
        val parsed = if (raw.isNotBlank()) {
            try {
                storageJson.decodeFromString<OnlinePlayerProfile>(raw)
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
        mutableStateOf(parsed)
    }
    var savedSecret by remember { mutableStateOf(kvStore.getString("online_secret", "")) }

    var initialFen by remember { mutableStateOf(ChessGameState.INITIAL_FEN) }
    var statesHistory by remember { mutableStateOf(listOf(ChessRules.initialState())) }
    var moves by remember { mutableStateOf<List<MoveRecord>>(emptyList()) }
    var viewingPly by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf(GameStatus.ONGOING) }
    var playMode by remember { mutableStateOf(PlayMode.VS_AUTOMAT) }
    var playerSide by remember { mutableStateOf(PieceColor.WHITE) }
    var manualFlip by remember { mutableStateOf(false) }
    var difficulty by remember { mutableStateOf(BotDifficulty.VELMISTR_CLOUD) }
    var timePreset by remember { mutableStateOf(TimeControlPreset.RAPID_10_0) }
    var whiteTimeMs by remember { mutableStateOf(600_000L) }
    var blackTimeMs by remember { mutableStateOf(600_000L) }
    var evalWhiteCp by remember { mutableStateOf(15) }
    var mateWhite by remember { mutableStateOf<Int?>(null) }
    var openingName by remember { mutableStateOf<String?>(null) }
    var engineSourceLabel by remember { mutableStateOf("Královská partie") }
    var principalVariationCz by remember { mutableStateOf("") }
    var eloSettledForGame by remember { mutableStateOf(false) }
    var lastEloChangeBanner by remember { mutableStateOf<String?>(null) }

    var selectedSquare by remember { mutableStateOf(-1) }
    var pendingPromotionMoves by remember { mutableStateOf<List<ChessMove>>(emptyList()) }
    var hintMove by remember { mutableStateOf<ChessMove?>(null) }
    var isBotThinking by remember { mutableStateOf(false) }
    var isHintCalculating by remember { mutableStateOf(false) }

    var showNewGameDialog by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var showResignConfirmDialog by remember { mutableStateOf(false) }
    var statusToast by remember { mutableStateOf<String?>(null) }

    fun playSfx(effect: ChessSoundEffect) {
        if (soundEnabled) {
            soundPlayer.play(effect)
        }
    }

    fun cleanSubtitleLabel(raw: String): String {
        return raw
            .replace("Automat • ", "")
            .replace("Hybridní automat připraven", "Královská partie")
            .replace("Královský automat připraven", "Královská partie")
    }

    fun persistCurrentSnapshot(
        snapInitialFen: String = initialFen,
        snapStates: List<ChessGameState> = statesHistory,
        snapMoves: List<MoveRecord> = moves,
        snapStatus: GameStatus = status,
        snapMode: PlayMode = playMode,
        snapSide: PieceColor = playerSide,
        snapDiff: BotDifficulty = difficulty,
        snapTime: TimeControlPreset = timePreset,
        snapWhiteMs: Long = whiteTimeMs,
        snapBlackMs: Long = blackTimeMs,
        snapEval: Int = evalWhiteCp,
        snapMate: Int? = mateWhite,
        snapOpening: String? = openingName,
        snapSource: String = engineSourceLabel,
        snapSettled: Boolean = eloSettledForGame
    ) {
        try {
            val latestState = snapStates.lastOrNull() ?: ChessRules.initialState()
            val snap = SavedGameSnapshot(
                initialFen = snapInitialFen,
                currentFen = ChessRules.toFen(latestState),
                moves = snapMoves,
                status = snapStatus,
                playMode = snapMode,
                playerSide = snapSide,
                difficulty = snapDiff,
                timePreset = snapTime,
                whiteTimeMs = snapWhiteMs,
                blackTimeMs = snapBlackMs,
                evalWhiteCp = snapEval,
                mateWhite = snapMate,
                openingName = snapOpening,
                engineSourceLabel = snapSource,
                eloSettledForGame = snapSettled
            )
            kvStore.putString("saved_game_v1", storageJson.encodeToString(snap))
        } catch (_: Throwable) {
        }
    }

    LaunchedEffect(Unit) {
        val raw = kvStore.getString("saved_game_v1", "")
        if (raw.isNotBlank()) {
            try {
                val snap = storageJson.decodeFromString<SavedGameSnapshot>(raw)
                val base = ChessRules.parseFen(snap.initialFen) ?: ChessRules.initialState()
                val rebuilt = ArrayList<ChessGameState>(snap.moves.size + 1)
                rebuilt.add(base)
                var cursor = base
                var valid = true
                for (rec in snap.moves) {
                    val legal = ChessRules.generateLegalMoves(cursor)
                    if (rec.move !in legal) {
                        valid = false
                        break
                    }
                    cursor = ChessRules.makeMove(cursor, rec.move)
                    rebuilt.add(cursor)
                }
                if (valid) {
                    initialFen = snap.initialFen
                    statesHistory = rebuilt
                    moves = snap.moves
                    viewingPly = snap.moves.size
                    status = snap.status
                    playMode = snap.playMode
                    playerSide = snap.playerSide
                    difficulty = snap.difficulty
                    timePreset = snap.timePreset
                    whiteTimeMs = snap.whiteTimeMs
                    blackTimeMs = snap.blackTimeMs
                    evalWhiteCp = snap.evalWhiteCp
                    mateWhite = snap.mateWhite
                    openingName = snap.openingName
                    engineSourceLabel = cleanSubtitleLabel(snap.engineSourceLabel)
                    eloSettledForGame = snap.eloSettledForGame
                }
            } catch (_: Throwable) {
            }
        }
    }

    LaunchedEffect(statusToast) {
        if (statusToast != null) {
            delay(2800L)
            statusToast = null
        }
    }

    val liveState = statesHistory.last()
    val displayedState = statesHistory[viewingPly.coerceIn(0, statesHistory.lastIndex)]
    val isViewingHistory = viewingPly < moves.size
    val boardFlipped = if (playMode == PlayMode.VS_AUTOMAT) {
        (playerSide == PieceColor.BLACK) xor manualFlip
    } else {
        manualFlip
    }

    val legalMovesLive = remember(liveState, moves.size, status) {
        if (status.isFinished) emptyList() else ChessRules.generateLegalMoves(liveState)
    }

    val legalTargetsForSelected = remember(selectedSquare, legalMovesLive, isViewingHistory) {
        if (selectedSquare < 0 || isViewingHistory) {
            emptyList()
        } else {
            legalMovesLive.filter { it.from == selectedSquare }
        }
    }

    val displayedLastMove = remember(moves, viewingPly) {
        if (viewingPly > 0 && viewingPly <= moves.size) moves[viewingPly - 1].move else null
    }

    val materialSummary = remember(displayedState) {
        ChessRules.computeCapturedMaterial(displayedState)
    }

    fun applyCommittedMove(
        move: ChessMove,
        evalAfterWhiteCp: Int? = null,
        mateAfterWhite: Int? = null,
        sourceInfo: String? = null,
        pvInfo: String = ""
    ) {
        val stateBefore = statesHistory.last()
        val mover = stateBefore.sideToMove
        val (stateAfter, record) = ChessRules.recordMoveWithNotation(
            stateBefore = stateBefore,
            move = move,
            legalMovesBefore = ChessRules.generateLegalMoves(stateBefore),
            evalWhiteCp = evalAfterWhiteCp,
            engineSource = sourceInfo
        )

        val updatedStates = statesHistory + stateAfter
        val updatedMoves = moves + record
        val hashes = updatedStates.map { it.zobristHash }
        val nextStatus = ChessRules.evaluateGameStatus(stateAfter, hashes)

        var nextWhiteMs = whiteTimeMs
        var nextBlackMs = blackTimeMs
        if (timePreset.hasClock && updatedMoves.size >= 2 && !nextStatus.isFinished) {
            if (mover == PieceColor.WHITE) {
                nextWhiteMs += timePreset.incrementMs
            } else {
                nextBlackMs += timePreset.incrementMs
            }
        }

        val detectedOpening = OpeningBook.detectOpeningName(stateAfter) ?: openingName
        val resolvedEval = evalAfterWhiteCp ?: run {
            val raw = PeSTOEvaluation.evaluateForSideToMove(stateAfter)
            if (stateAfter.sideToMove == PieceColor.WHITE) raw else -raw
        }

        statesHistory = updatedStates
        moves = updatedMoves
        viewingPly = updatedMoves.size
        status = nextStatus
        whiteTimeMs = nextWhiteMs
        blackTimeMs = nextBlackMs
        evalWhiteCp = resolvedEval
        mateWhite = mateAfterWhite
        openingName = detectedOpening
        if (sourceInfo != null) {
            engineSourceLabel = cleanSubtitleLabel(sourceInfo)
        }
        principalVariationCz = pvInfo
        selectedSquare = -1
        pendingPromotionMoves = emptyList()
        hintMove = null

        when {
            nextStatus.isFinished -> playSfx(ChessSoundEffect.GAME_OVER)
            record.isCheck -> playSfx(ChessSoundEffect.CHECK)
            move.isCastling -> playSfx(ChessSoundEffect.CASTLE)
            record.capturedPiece != 0 || move.isEnPassant -> playSfx(ChessSoundEffect.CAPTURE)
            else -> playSfx(ChessSoundEffect.MOVE)
        }

        persistCurrentSnapshot(
            snapStates = updatedStates,
            snapMoves = updatedMoves,
            snapStatus = nextStatus,
            snapWhiteMs = nextWhiteMs,
            snapBlackMs = nextBlackMs,
            snapEval = resolvedEval,
            snapMate = mateAfterWhite,
            snapOpening = detectedOpening,
            snapSource = engineSourceLabel
        )
    }

    fun startNewGame(
        newMode: PlayMode = playMode,
        chosenSide: PieceColor = playerSide,
        newDifficulty: BotDifficulty = difficulty,
        newTimePreset: TimeControlPreset = timePreset
    ) {
        val parsed = ChessRules.initialState()
        val resolvedFen = ChessGameState.INITIAL_FEN

        initialFen = resolvedFen
        statesHistory = listOf(parsed)
        moves = emptyList()
        viewingPly = 0
        status = GameStatus.ONGOING
        playMode = newMode
        playerSide = chosenSide
        manualFlip = false
        difficulty = newDifficulty
        timePreset = newTimePreset
        whiteTimeMs = newTimePreset.initialMs
        blackTimeMs = newTimePreset.initialMs
        evalWhiteCp = 15
        mateWhite = null
        openingName = null
        engineSourceLabel = if (newMode == PlayMode.VS_AUTOMAT) {
            "${newDifficulty.titleCz} • ${newDifficulty.approxElo} ELO"
        } else {
            "2 hráči u stolu"
        }
        principalVariationCz = ""
        eloSettledForGame = false
        lastEloChangeBanner = null
        selectedSquare = -1
        pendingPromotionMoves = emptyList()
        hintMove = null

        scope.launch {
            engine.resetEngineCache()
        }

        persistCurrentSnapshot(
            snapInitialFen = resolvedFen,
            snapStates = listOf(parsed),
            snapMoves = emptyList(),
            snapStatus = GameStatus.ONGOING,
            snapMode = newMode,
            snapSide = chosenSide,
            snapDiff = newDifficulty,
            snapTime = newTimePreset,
            snapWhiteMs = newTimePreset.initialMs,
            snapBlackMs = newTimePreset.initialMs,
            snapEval = 15,
            snapMate = null,
            snapOpening = null,
            snapSource = engineSourceLabel,
            snapSettled = false
        )
    }

    // Sachove hodiny
    LaunchedEffect(status, timePreset, liveState.sideToMove, moves.size) {
        if (!timePreset.hasClock || status.isFinished || moves.isEmpty()) return@LaunchedEffect
        var lastTick = currentTimeMillis()
        while (!status.isFinished) {
            delay(100L)
            val now = currentTimeMillis()
            val elapsed = (now - lastTick).coerceAtLeast(0L)
            lastTick = now
            val activeSide = statesHistory.last().sideToMove
            if (activeSide == PieceColor.WHITE) {
                val next = (whiteTimeMs - elapsed).coerceAtLeast(0L)
                whiteTimeMs = next
                if (next <= 0L) {
                    status = GameStatus.TIMEOUT_BLACK_WINS
                    playSfx(ChessSoundEffect.GAME_OVER)
                    persistCurrentSnapshot(snapStatus = GameStatus.TIMEOUT_BLACK_WINS, snapWhiteMs = 0L)
                    break
                }
            } else {
                val next = (blackTimeMs - elapsed).coerceAtLeast(0L)
                blackTimeMs = next
                if (next <= 0L) {
                    status = GameStatus.TIMEOUT_WHITE_WINS
                    playSfx(ChessSoundEffect.GAME_OVER)
                    persistCurrentSnapshot(snapStatus = GameStatus.TIMEOUT_WHITE_WINS, snapBlackMs = 0L)
                    break
                }
            }
        }
    }

    // Tah soupere (AI)
    val isAiTurn = !status.isFinished &&
        playMode == PlayMode.VS_AUTOMAT &&
        liveState.sideToMove != playerSide &&
        !isViewingHistory

    LaunchedEffect(isAiTurn, liveState.zobristHash, moves.size, playMode, playerSide, difficulty) {
        if (!isAiTurn) {
            isBotThinking = false
            return@LaunchedEffect
        }
        isBotThinking = true
        try {
            val startedAt = currentTimeMillis()
            val snapshotState = statesHistory.last().copyState()
            val hashes = statesHistory.map { it.zobristHash }
            val decision = engine.chooseMove(
                state = snapshotState,
                difficulty = difficulty,
                positionHistory = hashes,
                preferCloudHint = false
            )
            val elapsed = currentTimeMillis() - startedAt
            if (elapsed < 240L) {
                delay(240L - elapsed)
            }

            val latestState = statesHistory.last()
            val currentLegal = ChessRules.generateLegalMoves(latestState)
            if (!status.isFinished &&
                playMode == PlayMode.VS_AUTOMAT &&
                latestState.sideToMove != playerSide &&
                decision.bestMove in currentLegal
            ) {
                applyCommittedMove(
                    move = decision.bestMove,
                    evalAfterWhiteCp = decision.evalWhiteCp,
                    mateAfterWhite = decision.mateInMovesWhite,
                    sourceInfo = decision.sourceLabel,
                    pvInfo = decision.principalVariationCz
                )
            }
        } finally {
            isBotThinking = false
        }
    }

    // Zapis ELO a vysledku proti konkretnimu botovi po skonceni partie
    LaunchedEffect(status, eloSettledForGame) {
        val prof = playerProfile
        if (status.isFinished &&
            !eloSettledForGame &&
            playMode == PlayMode.VS_AUTOMAT &&
            moves.size >= 4 &&
            prof != null
        ) {
            eloSettledForGame = true
            val score = when (status.winner) {
                playerSide -> 1.0
                null -> 0.5
                else -> 0.0
            }
            val beforeElo = prof.elo
            val updatedProfile = ChessOnlineRepository.syncMatchResult(
                currentProfile = prof,
                rawSecret = savedSecret,
                difficulty = difficulty,
                score = score
            )
            playerProfile = updatedProfile
            kvStore.putString("online_profile", storageJson.encodeToString(updatedProfile))
            val diff = updatedProfile.elo - beforeElo
            val sign = if (diff >= 0) "+" else ""
            lastEloChangeBanner = "Online ELO: ${updatedProfile.elo} ($sign$diff) • vs. ${difficulty.titleCz} (${difficulty.approxElo})"
            persistCurrentSnapshot(snapSettled = true)
        }
    }

    fun handleBoardSquareTap(sq: Int) {
        if (status.isFinished || isBotThinking) return
        val currentMovesCount = moves.size
        if (viewingPly < currentMovesCount) {
            viewingPly = currentMovesCount
            return
        }

        val currentState = statesHistory.last()
        if (playMode == PlayMode.VS_AUTOMAT && currentState.sideToMove != playerSide) return

        val currentLegalMoves = ChessRules.generateLegalMoves(currentState)
        val tappedPiece = currentState.board[sq]
        val isOwnPiece = tappedPiece * currentState.sideToMove.sign > 0

        if (selectedSquare >= 0) {
            val matchingMoves = currentLegalMoves.filter { it.from == selectedSquare && it.to == sq }
            if (matchingMoves.isNotEmpty()) {
                if (matchingMoves.size > 1 && matchingMoves.any { it.promotion != null }) {
                    pendingPromotionMoves = matchingMoves
                } else {
                    applyCommittedMove(matchingMoves.first())
                }
                return
            }
        }

        if (isOwnPiece) {
            selectedSquare = if (selectedSquare == sq) -1 else sq
        } else {
            selectedSquare = -1
        }
    }

    fun requestCoachHint() {
        if (status.isFinished || isBotThinking || isHintCalculating) return
        if (viewingPly < moves.size) {
            viewingPly = moves.size
        }
        isHintCalculating = true
        val targetState = statesHistory.last().copyState()
        val hashes = statesHistory.map { it.zobristHash }
        scope.launch {
            try {
                val decision = engine.chooseMove(
                    state = targetState,
                    difficulty = difficulty,
                    positionHistory = hashes,
                    preferCloudHint = true
                )
                hintMove = decision.bestMove
                evalWhiteCp = decision.evalWhiteCp
                mateWhite = decision.mateInMovesWhite
                engineSourceLabel = cleanSubtitleLabel(decision.sourceLabel)
                principalVariationCz = decision.principalVariationCz
                selectedSquare = decision.bestMove.from
                statusToast = "Královský rádce: ${decision.principalVariationCz.substringBefore(' ').ifBlank { decision.bestMove.toUci() }}"
            } finally {
                isHintCalculating = false
            }
        }
    }

    fun confirmAndResignGame() {
        if (status.isFinished || moves.isEmpty()) return
        val currentTurnSide = statesHistory.last().sideToMove
        val resignedWinner = if (playMode == PlayMode.VS_AUTOMAT) {
            playerSide.opposite
        } else {
            currentTurnSide.opposite
        }
        val endSt = if (resignedWinner == PieceColor.WHITE) {
            GameStatus.RESIGNED_WHITE_WINS
        } else {
            GameStatus.RESIGNED_BLACK_WINS
        }
        status = endSt
        playSfx(ChessSoundEffect.GAME_OVER)
        persistCurrentSnapshot(snapStatus = endSt)
    }

    val topSide = if (boardFlipped) PieceColor.WHITE else PieceColor.BLACK
    val bottomSide = topSide.opposite

    fun sideLabel(color: PieceColor): String {
        return if (playMode == PlayMode.VS_AUTOMAT) {
            if (color == playerSide) {
                playerProfile?.let { "${it.nick} • ${it.elo} ELO" } ?: "Hráč (${color.titleCz})"
            } else {
                "${difficulty.titleCz} • ${difficulty.approxElo} ELO"
            }
        } else {
            "${color.titleCz} hráč"
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideLayout = maxWidth > 680.dp || maxWidth > maxHeight * 1.12f

        Column(modifier = Modifier.fillMaxSize()) {
            // Kralovska horni lista Šachy PM
            Surface(
                tonalElevation = 4.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .border(1.dp, MaterialTheme.colorScheme.primary, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                SinglePieceIcon(
                                    pieceType = PieceType.KING,
                                    pieceColor = PieceColor.WHITE,
                                    pieceStyle = PieceVisualStyle.ROYAL_3D,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Šachy PM",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    softWrap = false,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = openingName ?: engineSourceLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    softWrap = false,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                                    .clickable {
                                        val nextStyle = if (pieceStyle == PieceVisualStyle.ROYAL_3D) {
                                            PieceVisualStyle.CLASSIC_2D
                                        } else {
                                            PieceVisualStyle.ROYAL_3D
                                        }
                                        pieceStyle = nextStyle
                                        kvStore.putString("piece_style_v1", nextStyle.name)
                                        statusToast = "Styl figur: ${nextStyle.labelCz}"
                                    }
                            ) {
                                Text(
                                    text = pieceStyle.shortBadge,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.sp,
                                    softWrap = false,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }

                            IconButton(
                                onClick = { showNewGameDialog = true },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = "Nastavení partie", modifier = Modifier.size(22.dp))
                            }
                            IconButton(
                                onClick = { showAccountDialog = true },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = if (playerProfile != null) Icons.Default.EmojiEvents else Icons.Default.Person,
                                    contentDescription = "Online ELO žebříček",
                                    tint = if (playerProfile != null) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    soundEnabled = !soundEnabled
                                    kvStore.putString("sound_on", if (soundEnabled) "1" else "0")
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = if (soundEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                                    contentDescription = "Zvuk",
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.5.dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.Transparent,
                                        Color(0xFFF59E0B),
                                        Color(0xFFFDE68A),
                                        Color(0xFFF59E0B),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                }
            }

            if (statusToast != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = statusToast ?: "",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            if (isWideLayout) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1.14f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        val evalWidth = if (showEvalBar) 32.dp else 0.dp
                        val availW = (maxWidth - evalWidth - 8.dp).coerceAtLeast(180.dp)
                        val boardSide = minOf(availW, maxHeight).coerceAtLeast(180.dp)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (showEvalBar) {
                                EvaluationBar(
                                    evalWhiteCp = evalWhiteCp,
                                    mateWhite = mateWhite,
                                    flipped = boardFlipped,
                                    modifier = Modifier
                                        .width(28.dp)
                                        .height(boardSide)
                                )
                            }
                            InteractiveChessBoard(
                                state = displayedState,
                                flipped = boardFlipped,
                                palette = boardPalette,
                                pieceStyle = pieceStyle,
                                isDarkTheme = isDarkTheme,
                                selectedSquare = selectedSquare,
                                legalTargetsForSelected = legalTargetsForSelected,
                                lastMove = displayedLastMove,
                                hintMove = if (isViewingHistory) null else hintMove,
                                onSquareTap = ::handleBoardSquareTap,
                                modifier = Modifier.size(boardSide)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(0.95f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        PlayerBannerCard(
                            title = sideLabel(topSide),
                            color = topSide,
                            pieceStyle = pieceStyle,
                            isTurn = !status.isFinished && displayedState.sideToMove == topSide,
                            isThinking = isBotThinking && liveState.sideToMove == topSide,
                            hasClock = timePreset.hasClock,
                            clockMs = if (topSide == PieceColor.WHITE) whiteTimeMs else blackTimeMs,
                            capturedPieces = if (topSide == PieceColor.WHITE) materialSummary.capturedByWhite else materialSummary.capturedByBlack,
                            materialAdvantage = if (topSide == PieceColor.WHITE) materialSummary.whiteMaterialDiffPawns else -materialSummary.whiteMaterialDiffPawns
                        )

                        GameStatusAndMovesPanel(
                            status = status,
                            moves = moves,
                            viewingPly = viewingPly,
                            principalVariationCz = principalVariationCz,
                            engineSourceLabel = engineSourceLabel,
                            lastEloBanner = lastEloChangeBanner,
                            onSelectPly = { viewingPly = it },
                            onNewGameClick = { showNewGameDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                        )

                        PlayerBannerCard(
                            title = sideLabel(bottomSide),
                            color = bottomSide,
                            pieceStyle = pieceStyle,
                            isTurn = !status.isFinished && displayedState.sideToMove == bottomSide,
                            isThinking = isBotThinking && liveState.sideToMove == bottomSide,
                            hasClock = timePreset.hasClock,
                            clockMs = if (bottomSide == PieceColor.WHITE) whiteTimeMs else blackTimeMs,
                            capturedPieces = if (bottomSide == PieceColor.WHITE) materialSummary.capturedByWhite else materialSummary.capturedByBlack,
                            materialAdvantage = if (bottomSide == PieceColor.WHITE) materialSummary.whiteMaterialDiffPawns else -materialSummary.whiteMaterialDiffPawns
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        RoyalActionToolbarRow(
                            canHint = !status.isFinished && !isBotThinking && !isHintCalculating,
                            isHintLoading = isHintCalculating,
                            canResign = !status.isFinished && moves.isNotEmpty(),
                            onNewGame = { showNewGameDialog = true },
                            onHint = ::requestCoachHint,
                            onFlip = { manualFlip = !manualFlip },
                            onResign = { showResignConfirmDialog = true }
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    PlayerBannerCard(
                        title = sideLabel(topSide),
                        color = topSide,
                        pieceStyle = pieceStyle,
                        isTurn = !status.isFinished && displayedState.sideToMove == topSide,
                        isThinking = isBotThinking && liveState.sideToMove == topSide,
                        hasClock = timePreset.hasClock,
                        clockMs = if (topSide == PieceColor.WHITE) whiteTimeMs else blackTimeMs,
                        capturedPieces = if (topSide == PieceColor.WHITE) materialSummary.capturedByWhite else materialSummary.capturedByBlack,
                        materialAdvantage = if (topSide == PieceColor.WHITE) materialSummary.whiteMaterialDiffPawns else -materialSummary.whiteMaterialDiffPawns
                    )

                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val evalW = if (showEvalBar) 30.dp else 0.dp
                        val maxBoardW = (maxWidth - evalW - 6.dp).coerceAtLeast(160.dp)
                        val boardSide = minOf(maxBoardW, maxHeight).coerceAtLeast(160.dp)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (showEvalBar) {
                                EvaluationBar(
                                    evalWhiteCp = evalWhiteCp,
                                    mateWhite = mateWhite,
                                    flipped = boardFlipped,
                                    modifier = Modifier
                                        .width(26.dp)
                                        .height(boardSide)
                                )
                            }
                            InteractiveChessBoard(
                                state = displayedState,
                                flipped = boardFlipped,
                                palette = boardPalette,
                                pieceStyle = pieceStyle,
                                isDarkTheme = isDarkTheme,
                                selectedSquare = selectedSquare,
                                legalTargetsForSelected = legalTargetsForSelected,
                                lastMove = displayedLastMove,
                                hintMove = if (isViewingHistory) null else hintMove,
                                onSquareTap = ::handleBoardSquareTap,
                                modifier = Modifier.size(boardSide)
                            )
                        }
                    }

                    PlayerBannerCard(
                        title = sideLabel(bottomSide),
                        color = bottomSide,
                        pieceStyle = pieceStyle,
                        isTurn = !status.isFinished && displayedState.sideToMove == bottomSide,
                        isThinking = isBotThinking && liveState.sideToMove == bottomSide,
                        hasClock = timePreset.hasClock,
                        clockMs = if (bottomSide == PieceColor.WHITE) whiteTimeMs else blackTimeMs,
                        capturedPieces = if (bottomSide == PieceColor.WHITE) materialSummary.capturedByWhite else materialSummary.capturedByBlack,
                        materialAdvantage = if (bottomSide == PieceColor.WHITE) materialSummary.whiteMaterialDiffPawns else -materialSummary.whiteMaterialDiffPawns
                    )

                    CompactMoveStripAndStatus(
                        status = status,
                        moves = moves,
                        viewingPly = viewingPly,
                        principalVariationCz = principalVariationCz,
                        lastEloBanner = lastEloChangeBanner,
                        onSelectPly = { viewingPly = it },
                        onNewGameClick = { showNewGameDialog = true }
                    )

                    RoyalActionToolbarRow(
                        canHint = !status.isFinished && !isBotThinking && !isHintCalculating,
                        isHintLoading = isHintCalculating,
                        canResign = !status.isFinished && moves.isNotEmpty(),
                        onNewGame = { showNewGameDialog = true },
                        onHint = ::requestCoachHint,
                        onFlip = { manualFlip = !manualFlip },
                        onResign = { showResignConfirmDialog = true }
                    )
                }
            }

            Text(
                text = "© 2026 Created by Pavel Mareš",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 4.dp, top = 2.dp)
            )
        }
    }

    if (showResignConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showResignConfirmDialog = false },
            title = { Text("Vzdát rozehranou partii?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "V královském šachu se tahy nevracejí. Opravdu chceš tuto partii vzdát a připsat výhru soupeři?",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResignConfirmDialog = false
                        confirmAndResignGame()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Vzdát partii")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResignConfirmDialog = false }) {
                    Text("Hrát dál")
                }
            }
        )
    }

    if (pendingPromotionMoves.isNotEmpty()) {
        val promoColor = statesHistory.last().sideToMove
        AlertDialog(
            onDismissRequest = { pendingPromotionMoves = emptyList() },
            title = { Text("Zvol figuru pro proměnu pěšce", fontWeight = FontWeight.Bold) },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    val orderedPromos = listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT)
                    for (pType in orderedPromos) {
                        val candidate = pendingPromotionMoves.firstOrNull { it.promotion == pType }
                        if (candidate != null) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                tonalElevation = 4.dp,
                                modifier = Modifier
                                    .size(66.dp)
                                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                                    .clickable { applyCommittedMove(candidate) }
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    SinglePieceIcon(
                                        pieceType = pType,
                                        pieceColor = promoColor,
                                        pieceStyle = pieceStyle,
                                        modifier = Modifier.size(42.dp)
                                    )
                                    Text(pType.nameCz, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingPromotionMoves = emptyList() }) {
                    Text("Zrušit")
                }
            }
        )
    }

    if (showNewGameDialog) {
        NewGameSettingsDialog(
            initialMode = playMode,
            initialSide = playerSide,
            initialDifficulty = difficulty,
            initialTimePreset = timePreset,
            currentPalette = boardPalette,
            currentPieceStyle = pieceStyle,
            showEvalBar = showEvalBar,
            onPaletteChange = {
                boardPalette = it
                kvStore.putString("palette_v2", it.name)
            },
            onPieceStyleChange = {
                pieceStyle = it
                kvStore.putString("piece_style_v1", it.name)
            },
            onEvalBarToggle = {
                showEvalBar = it
                kvStore.putString("eval_bar", if (it) "1" else "0")
            },
            onStartGame = { mode, sideChoice, diff, clockPreset ->
                showNewGameDialog = false
                startNewGame(
                    newMode = mode,
                    chosenSide = sideChoice,
                    newDifficulty = diff,
                    newTimePreset = clockPreset
                )
            },
            onDismiss = { showNewGameDialog = false }
        )
    }

    if (showAccountDialog) {
        OnlineAccountAndLeaderboardDialog(
            currentProfile = playerProfile,
            credentialBridge = credentialBridge,
            onProfileAuthenticated = { prof, rawPin ->
                playerProfile = prof
                savedSecret = rawPin
                kvStore.putString("online_profile", storageJson.encodeToString(prof))
                kvStore.putString("online_secret", rawPin)
                statusToast = "Přihlášen účet ${prof.nick} (${prof.elo} ELO)"
            },
            onLogout = {
                playerProfile = null
                savedSecret = ""
                kvStore.remove("online_profile")
                kvStore.remove("online_secret")
                statusToast = "Účet byl odhlášen"
            },
            onDeleteAccount = {
                val prof = playerProfile ?: return@OnlineAccountAndLeaderboardDialog
                scope.launch {
                    val deleted = ChessOnlineRepository.deleteAccount(prof.nick, savedSecret)
                    playerProfile = null
                    savedSecret = ""
                    kvStore.remove("online_profile")
                    kvStore.remove("online_secret")
                    statusToast = if (deleted) {
                        "Účet ${prof.nick} a jeho online záznamy byly smazány."
                    } else {
                        "Lokální účet byl odstraněn."
                    }
                }
            },
            onDismiss = { showAccountDialog = false }
        )
    }
}

@Composable
private fun PlayerBannerCard(
    title: String,
    color: PieceColor,
    pieceStyle: PieceVisualStyle,
    isTurn: Boolean,
    isThinking: Boolean,
    hasClock: Boolean,
    clockMs: Long,
    capturedPieces: List<PieceType>,
    materialAdvantage: Int
) {
    val activeBorderBrush = Brush.horizontalGradient(
        listOf(Color(0xFFFDE68A), Color(0xFFF59E0B), Color(0xFFD97706), Color(0xFFFDE68A))
    )
    val idleBorderBrush = Brush.horizontalGradient(
        listOf(MaterialTheme.colorScheme.outlineVariant, MaterialTheme.colorScheme.outlineVariant)
    )

    Surface(
        shape = RoundedCornerShape(15.dp),
        tonalElevation = if (isTurn) 5.dp else 1.dp,
        color = if (isTurn) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isTurn) 1.8.dp else 1.dp,
                brush = if (isTurn) activeBorderBrush else idleBorderBrush,
                shape = RoundedCornerShape(15.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    SinglePieceIcon(
                        pieceType = PieceType.KNIGHT,
                        pieceColor = color,
                        pieceStyle = pieceStyle,
                        modifier = Modifier.size(25.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            softWrap = false,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isThinking) {
                            Spacer(Modifier.width(6.dp))
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        val enemyColor = color.opposite
                        for (cap in capturedPieces.take(12)) {
                            SinglePieceIcon(
                                pieceType = cap,
                                pieceColor = enemyColor,
                                pieceStyle = pieceStyle,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        if (materialAdvantage > 0) {
                            Spacer(Modifier.width(5.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "+$materialAdvantage",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (hasClock) {
                Spacer(modifier = Modifier.width(6.dp))
                val lowTime = clockMs < 20_000L
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = when {
                        lowTime && isTurn -> Color(0xFFDC2626)
                        isTurn -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Text(
                        text = formatClockMillis(clockMs),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        softWrap = false,
                        maxLines = 1,
                        color = when {
                            lowTime && isTurn -> Color.White
                            isTurn -> MaterialTheme.colorScheme.onPrimary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactMoveStripAndStatus(
    status: GameStatus,
    moves: List<MoveRecord>,
    viewingPly: Int,
    principalVariationCz: String,
    lastEloBanner: String?,
    onSelectPly: (Int) -> Unit,
    onNewGameClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (status.isFinished) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = status.titleCz,
                            fontWeight = FontWeight.ExtraBold,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = lastEloBanner ?: status.subtitleCz,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Button(onClick = onNewGameClick) {
                        Text("Nová partie")
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onSelectPly((viewingPly - 1).coerceAtLeast(0)) },
                    enabled = viewingPly > 0,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Náhled předchozího tahu")
                }

                val scrollState = rememberScrollState()
                LaunchedEffect(moves.size) {
                    scrollState.animateScrollTo(scrollState.maxValue)
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(scrollState),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (moves.isEmpty()) {
                        Text(
                            text = if (principalVariationCz.isNotBlank()) "Rádce: $principalVariationCz" else "Dotkni se figury a zahaj královskou partii",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            softWrap = false,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                    } else {
                        for (idx in moves.indices) {
                            val ply = idx + 1
                            val prefix = if (idx % 2 == 0) "${(idx / 2) + 1}." else ""
                            val selected = viewingPly == ply
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                modifier = Modifier.clickable { onSelectPly(ply) }
                            ) {
                                Text(
                                    text = "$prefix${moves[idx].sanCz}",
                                    fontSize = 12.sp,
                                    softWrap = false,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = { onSelectPly((viewingPly + 1).coerceAtMost(moves.size)) },
                    enabled = viewingPly < moves.size,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Náhled dalšího tahu")
                }
            }
        }
    }
}

@Composable
private fun GameStatusAndMovesPanel(
    status: GameStatus,
    moves: List<MoveRecord>,
    viewingPly: Int,
    principalVariationCz: String,
    engineSourceLabel: String,
    lastEloBanner: String?,
    onSelectPly: (Int) -> Unit,
    onNewGameClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = status.titleCz,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = lastEloBanner ?: (principalVariationCz.takeIf { it.isNotBlank() }?.let { "Hlavní varianta: $it" } ?: engineSourceLabel),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (status.isFinished) {
                    Button(onClick = onNewGameClick) {
                        Text("Nová partie")
                    }
                }
            }

            HorizontalDivider()

            val fullRows = moves.chunked(2)
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                itemsIndexed(fullRows) { rowIdx, pair ->
                    val whitePly = rowIdx * 2 + 1
                    val blackPly = rowIdx * 2 + 2
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${rowIdx + 1}.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(32.dp)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (viewingPly == whitePly) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectPly(whitePly) }
                        ) {
                            Text(
                                text = pair[0].sanCz,
                                fontSize = 13.sp,
                                fontWeight = if (viewingPly == whitePly) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (pair.size > 1) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (viewingPly == blackPly) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onSelectPly(blackPly) }
                            ) {
                                Text(
                                    text = pair[1].sanCz,
                                    fontSize = 13.sp,
                                    fontWeight = if (viewingPly == blackPly) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(onClick = { onSelectPly(0) }, enabled = viewingPly > 0) {
                    Icon(Icons.Default.FirstPage, contentDescription = "Zápis od začátku")
                }
                IconButton(onClick = { onSelectPly((viewingPly - 1).coerceAtLeast(0)) }, enabled = viewingPly > 0) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Předchozí zápis")
                }
                IconButton(onClick = { onSelectPly((viewingPly + 1).coerceAtMost(moves.size)) }, enabled = viewingPly < moves.size) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Další zápis")
                }
                IconButton(onClick = { onSelectPly(moves.size) }, enabled = viewingPly < moves.size) {
                    Icon(Icons.Default.LastPage, contentDescription = "Živá pozice")
                }
            }
        }
    }
}

@Composable
private fun RoyalActionToolbarRow(
    canHint: Boolean,
    isHintLoading: Boolean,
    canResign: Boolean,
    onNewGame: () -> Unit,
    onHint: () -> Unit,
    onFlip: () -> Unit,
    onResign: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilledTonalButton(
            onClick = onNewGame,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 52.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Nová",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    softWrap = false,
                    maxLines = 1
                )
            }
        }

        Button(
            onClick = onHint,
            enabled = canHint,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 52.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (isHintLoading) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Rádce",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    softWrap = false,
                    maxLines = 1
                )
            }
        }

        FilledTonalButton(
            onClick = onFlip,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 52.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.SwapVert, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Otočit",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    softWrap = false,
                    maxLines = 1
                )
            }
        }

        OutlinedButton(
            onClick = onResign,
            enabled = canResign,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 52.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Vzdát",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    softWrap = false,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun NewGameSettingsDialog(
    initialMode: PlayMode,
    initialSide: PieceColor,
    initialDifficulty: BotDifficulty,
    initialTimePreset: TimeControlPreset,
    currentPalette: BoardPalette,
    currentPieceStyle: PieceVisualStyle,
    showEvalBar: Boolean,
    onPaletteChange: (BoardPalette) -> Unit,
    onPieceStyleChange: (PieceVisualStyle) -> Unit,
    onEvalBarToggle: (Boolean) -> Unit,
    onStartGame: (PlayMode, PieceColor, BotDifficulty, TimeControlPreset) -> Unit,
    onDismiss: () -> Unit
) {
    var mode by remember { mutableStateOf(initialMode) }
    var sideOption by remember { mutableStateOf(if (initialSide == PieceColor.WHITE) 0 else 1) }
    var diff by remember { mutableStateOf(initialDifficulty) }
    var clock by remember { mutableStateOf(initialTimePreset) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Šachy PM • Nová partie", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Styl šachových figur:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (styleItem in PieceVisualStyle.entries) {
                        FilterChip(
                            selected = currentPieceStyle == styleItem,
                            onClick = { onPieceStyleChange(styleItem) },
                            label = { Text(styleItem.labelCz) }
                        )
                    }
                }

                Text("Provedení šachovnice:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (pal in BoardPalette.entries) {
                        FilterChip(
                            selected = currentPalette == pal,
                            onClick = { onPaletteChange(pal) },
                            label = { Text(pal.labelCz) }
                        )
                    }
                }

                HorizontalDivider()

                Text("Herní režim:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (pm in PlayMode.entries) {
                        FilterChip(
                            selected = mode == pm,
                            onClick = { mode = pm },
                            label = { Text(pm.labelCz) }
                        )
                    }
                }

                if (mode == PlayMode.VS_AUTOMAT) {
                    Text("Tvoje barva figur:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = sideOption == 0, onClick = { sideOption = 0 }, label = { Text("Bílý") })
                        FilterChip(selected = sideOption == 1, onClick = { sideOption = 1 }, label = { Text("Černý") })
                        FilterChip(selected = sideOption == 2, onClick = { sideOption = 2 }, label = { Text("Náhodně") })
                    }

                    Text("Úroveň soupeře:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (bd in BotDifficulty.entries) {
                            val active = diff == bd
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        width = if (active) 1.5.dp else 0.dp,
                                        color = if (active) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { diff = bd }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = bd.titleCz,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = bd.subtitleCz,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "${bd.approxElo} ELO",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                Text("Šachové hodiny:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (tc in TimeControlPreset.entries) {
                        FilterChip(
                            selected = clock == tc,
                            onClick = { clock = tc },
                            label = { Text(tc.labelCz) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Zobrazovat sloupec převahy (Eval Bar)", fontSize = 13.sp)
                    Switch(checked = showEvalBar, onCheckedChange = onEvalBarToggle)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chosenColor = when (sideOption) {
                        0 -> PieceColor.WHITE
                        1 -> PieceColor.BLACK
                        else -> if (Random.nextBoolean()) PieceColor.WHITE else PieceColor.BLACK
                    }
                    onStartGame(mode, chosenColor, diff, clock)
                }
            ) {
                Text("Zahájit partii")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Zavřít")
            }
        }
    )
}

@Composable
private fun OnlineAccountAndLeaderboardDialog(
    currentProfile: OnlinePlayerProfile?,
    credentialBridge: CredentialBridge,
    onProfileAuthenticated: (OnlinePlayerProfile, String) -> Unit,
    onLogout: () -> Unit,
    onDeleteAccount: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var nickInput by remember { mutableStateOf("") }
    var secretInput by remember { mutableStateOf("") }
    var authError by remember { mutableStateOf<String?>(null) }
    var isWorking by remember { mutableStateOf(false) }
    var confirmDeleteStep by remember { mutableStateOf(false) }
    var leaderboard by remember { mutableStateOf<List<OnlinePlayerProfile>>(emptyList()) }
    var loadingBoard by remember { mutableStateOf(true) }
    var selectedBotFilter by remember { mutableStateOf<BotDifficulty?>(null) }
    var expandedNick by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(currentProfile) {
        loadingBoard = true
        leaderboard = ChessOnlineRepository.fetchLeaderboard(limit = 50)
        loadingBoard = false
    }

    val botsHighToLow = remember {
        BotDifficulty.entries.sortedByDescending { it.approxElo }
    }

    val displayedEntries = remember(leaderboard, selectedBotFilter) {
        val bot = selectedBotFilter
        if (bot == null) {
            leaderboard
        } else {
            leaderboard
                .filter { (it.statForDifficulty(bot)?.totalGames ?: 0) > 0 }
                .sortedWith(
                    compareByDescending<OnlinePlayerProfile> { it.statForDifficulty(bot)?.halfPoints ?: 0 }
                        .thenByDescending { it.statForDifficulty(bot)?.wins ?: 0 }
                        .thenBy { it.statForDifficulty(bot)?.losses ?: 0 }
                        .thenByDescending { it.elo }
                )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Šachy PM • Žebříček & umístění", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (currentProfile == null) {
                    Text(
                        text = "Přihlas se přezdívkou a PINem pro ukládání ELO i výsledků proti jednotlivým úrovním soupeřů.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (credentialBridge.isSupported) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val saved = credentialBridge.loadCredentials()
                                    if (saved != null) {
                                        nickInput = saved.first
                                        secretInput = saved.second
                                        authError = null
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("🔑 Vyplnit uložený účet")
                        }
                    }

                    OutlinedTextField(
                        value = nickInput,
                        onValueChange = {
                            nickInput = it
                            authError = null
                        },
                        label = { Text("Přezdívka (3 až 20 znaků)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = secretInput,
                        onValueChange = {
                            secretInput = it
                            authError = null
                        },
                        label = { Text("Heslo nebo PIN (min. 4 znaky)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (authError != null) {
                        Text(authError ?: "", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }

                    Button(
                        onClick = {
                            if (isWorking) return@Button
                            isWorking = true
                            authError = null
                            scope.launch {
                                when (val res = ChessOnlineRepository.loginOrRegister(nickInput, secretInput)) {
                                    is AccountActionResult.Success -> {
                                        if (credentialBridge.isSupported) {
                                            credentialBridge.saveCredentials(res.profile.nick, secretInput.trim())
                                        }
                                        onProfileAuthenticated(res.profile, secretInput.trim())
                                        leaderboard = ChessOnlineRepository.fetchLeaderboard(limit = 50)
                                    }
                                    is AccountActionResult.Error -> {
                                        authError = res.messageCz
                                    }
                                }
                                isWorking = false
                            }
                        },
                        enabled = !isWorking,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isWorking) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Přihlásit / Registrovat účet")
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${currentProfile.nick} • ${currentProfile.elo} ELO",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = currentProfile.bestBotAchievementLabelCz(),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Celkem: ${currentProfile.wins}V • ${currentProfile.draws}R • ${currentProfile.losses}P",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                confirmDeleteStep = false
                                onLogout()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Odhlásit")
                        }

                        if (!confirmDeleteStep) {
                            OutlinedButton(
                                onClick = { confirmDeleteStep = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Smazat účet")
                            }
                        } else {
                            Button(
                                onClick = {
                                    confirmDeleteStep = false
                                    onDeleteAccount()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Potvrdit smazání")
                            }
                        }
                    }
                }

                HorizontalDivider()

                Text(
                    text = "Umístění hráčů podle síly bota:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedBotFilter == null,
                        onClick = { selectedBotFilter = null },
                        label = { Text("Celkově (ELO)", fontSize = 11.sp) }
                    )
                    for (bot in botsHighToLow) {
                        FilterChip(
                            selected = selectedBotFilter == bot,
                            onClick = { selectedBotFilter = bot },
                            label = { Text("${bot.titleCz} (${bot.approxElo})", fontSize = 11.sp) }
                        )
                    }
                }

                if (loadingBoard) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                } else if (displayedEntries.isEmpty()) {
                    Text(
                        text = if (selectedBotFilter == null) {
                            "Žebříček je zatím prázdný nebo jsi offline."
                        } else {
                            "Proti úrovni ${selectedBotFilter?.titleCz} (${selectedBotFilter?.approxElo} ELO) zatím nikdo nedokončil bodovanou partii."
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "Klepnutím na hráče rozbalíš jeho bilanci proti všem úrovním botů.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        displayedEntries.forEachIndexed { index, entry ->
                            val isMe = currentProfile?.nick?.equals(entry.nick, ignoreCase = true) == true
                            val isExpanded = expandedNick == entry.nick
                            val activeBot = selectedBotFilter
                            val botStat = activeBot?.let { entry.statForDifficulty(it) }
                            val medalPrefix = when (index) {
                                0 -> "🥇 1."
                                1 -> "🥈 2."
                                2 -> "🥉 3."
                                else -> "${index + 1}."
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isMe) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        width = if (isMe) 1.2.dp else 0.dp,
                                        color = if (isMe) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        expandedNick = if (isExpanded) null else entry.nick
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "$medalPrefix ${entry.nick}",
                                                fontWeight = if (isMe) FontWeight.ExtraBold else FontWeight.Bold,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (botStat != null) {
                                                    "Bilance s botem: ${botStat.wins}V / ${botStat.draws}R / ${botStat.losses}P"
                                                } else {
                                                    entry.bestBotAchievementLabelCz()
                                                },
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Spacer(Modifier.width(8.dp))

                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = if (botStat != null) {
                                                    botStat.formattedPointsCz()
                                                } else {
                                                    "${entry.elo} ELO"
                                                },
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = if (botStat != null) {
                                                    "${entry.elo} ELO"
                                                } else {
                                                    "${entry.wins}V/${entry.draws}R/${entry.losses}P"
                                                },
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    if (isExpanded) {
                                        HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp))
                                        if (entry.botStats.isEmpty()) {
                                            Text(
                                                text = "Zatím žádné zaznamenané partie proti botům.",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        } else {
                                            for (st in entry.botStats) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "• ${st.botTitleCz()} (${st.botElo} ELO)",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = "${st.wins}V / ${st.draws}R / ${st.losses}P • ${st.formattedPointsCz()}",
                                                        fontSize = 11.sp,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Zavřít")
            }
        }
    )
}
