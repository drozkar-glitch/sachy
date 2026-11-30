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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.random.Random

private val RoyalLightColorScheme = lightColorScheme(
    primary = Color(0xFFB45309),
    onPrimary = Color(0xFFFFFBEB),
    primaryContainer = Color(0xFFFEF3C7),
    onPrimaryContainer = Color(0xFF451A03),
    secondary = Color(0xFF78350F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFDE68A),
    onSecondaryContainer = Color(0xFF291504),
    background = Color(0xFFFAF4E8),
    onBackground = Color(0xFF1F160F),
    surface = Color(0xFFFFFCF6),
    onSurface = Color(0xFF1F160F),
    surfaceVariant = Color(0xFFEDE2CE),
    onSurfaceVariant = Color(0xFF574433),
    outlineVariant = Color(0xFFD4C1A3)
)

private val RoyalDarkColorScheme = darkColorScheme(
    primary = Color(0xFFF59E0B),
    onPrimary = Color(0xFF231200),
    primaryContainer = Color(0xFF452A08),
    onPrimaryContainer = Color(0xFFFDE68A),
    secondary = Color(0xFFD4AF37),
    onSecondary = Color(0xFF1C1404),
    secondaryContainer = Color(0xFF1E293B),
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

private sealed interface LeaderboardTabFilter {
    data object OverallElo : LeaderboardTabFilter
    data object OnlinePvp : LeaderboardTabFilter
    data class SpecificBot(val bot: BotDifficulty) : LeaderboardTabFilter
}

@Composable
fun App() {
    val kvStore = rememberKeyValueStore()
    val systemDark = isSystemInDarkTheme()

    var themeMode by remember {
        val raw = kvStore.getString("theme_mode_v1", AppThemeMode.SYSTEM.name)
        mutableStateOf(AppThemeMode.entries.firstOrNull { it.name == raw } ?: AppThemeMode.SYSTEM)
    }

    val effectiveDark = when (themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    MaterialTheme(colorScheme = if (effectiveDark) RoyalDarkColorScheme else RoyalLightColorScheme) {
        val bgBrush = if (effectiveDark) {
            Brush.verticalGradient(
                listOf(Color(0xFF0D1322), Color(0xFF070A11), Color(0xFF0B0F1A))
            )
        } else {
            Brush.verticalGradient(
                listOf(Color(0xFFFCF8F0), Color(0xFFF3E8D3), Color(0xFFF8F2E4))
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            ChessSalonScreen(
                kvStore = kvStore,
                isDarkTheme = effectiveDark,
                themeMode = themeMode,
                onThemeModeChange = { newMode ->
                    themeMode = newMode
                    kvStore.putString("theme_mode_v1", newMode.name)
                }
            )
        }
    }
}

@Composable
private fun ChessSalonScreen(
    kvStore: KeyValueStore,
    isDarkTheme: Boolean,
    themeMode: AppThemeMode,
    onThemeModeChange: (AppThemeMode) -> Unit
) {
    val credentialBridge = rememberCredentialBridge()
    val soundPlayer = rememberChessSoundPlayer()
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val engine = remember { HybridChessAutomaton() }
    val onlineSyncMutex = remember { Mutex() }

    var soundEnabled by remember { mutableStateOf(kvStore.getString("sound_on", "1") == "1") }
    var showEvalBar by remember { mutableStateOf(kvStore.getString("eval_bar", "1") == "1") }
    var boardPalette by remember {
        val raw = kvStore.getString("palette_v3", BoardPalette.AUTO_DEN_NOC.name)
        mutableStateOf(BoardPalette.entries.firstOrNull { it.name == raw } ?: BoardPalette.AUTO_DEN_NOC)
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

    var activeOnlineRoom by remember { mutableStateOf<OnlineRoomData?>(null) }
    var settledOnlineGameNumber by remember { mutableStateOf(0) }

    var selectedSquare by remember { mutableStateOf(-1) }
    var pendingPromotionMoves by remember { mutableStateOf<List<ChessMove>>(emptyList()) }
    var hintMove by remember { mutableStateOf<ChessMove?>(null) }
    var isBotThinking by remember { mutableStateOf(false) }
    var isHintCalculating by remember { mutableStateOf(false) }

    var showNewGameDialog by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var showOnlineAuthGateDialog by remember { mutableStateOf(false) }
    var showOnlineSalonDialog by remember { mutableStateOf(false) }
    var showLeaveOnlineConfirmDialog by remember { mutableStateOf(false) }
    var showResignConfirmDialog by remember { mutableStateOf(false) }
    var statusToast by remember { mutableStateOf<String?>(null) }

    fun playSfx(effect: ChessSoundEffect) {
        if (soundEnabled) {
            soundPlayer.play(effect)
        }
    }

    fun cleanSubtitleLabel(
        raw: String,
        forMode: PlayMode = playMode,
        forDiff: BotDifficulty = difficulty
    ): String {
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("Offline KMP", ignoreCase = true) ||
                trimmed.startsWith("Offline Engine", ignoreCase = true) ->
                if (forMode == PlayMode.VS_AUTOMAT) "${forDiff.titleCz} • ${forDiff.approxElo} ELO" else "Královská partie"
            trimmed.contains("Stockfish", ignoreCase = true) ||
                trimmed.contains("Cloud", ignoreCase = true) ->
                "Velmistr Cloud"
            trimmed.contains("Syzygy", ignoreCase = true) ||
                trimmed.contains("Tablebase", ignoreCase = true) ->
                "Tabulky koncovek"
            else -> trimmed
                .replace("Automat • ", "")
                .replace("Hybridní automat připraven", "Královská partie")
                .replace("Královský automat připraven", "Královská partie")
        }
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
        if (snapMode == PlayMode.ONLINE_TABLE) return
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
                if (snap.playMode != PlayMode.ONLINE_TABLE) {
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
                        evalWhiteCp = when {
                            snap.status == GameStatus.CHECKMATE_WHITE_WINS -> 999_999
                            snap.status == GameStatus.CHECKMATE_BLACK_WINS -> -999_999
                            snap.status.isFinished && snap.status.winner == null -> 0
                            else -> snap.evalWhiteCp
                        }
                        mateWhite = if (snap.status.isFinished) null else snap.mateWhite
                        openingName = snap.openingName
                        engineSourceLabel = cleanSubtitleLabel(
                            raw = snap.engineSourceLabel,
                            forMode = snap.playMode,
                            forDiff = snap.difficulty
                        )
                        eloSettledForGame = snap.eloSettledForGame
                    }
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
    val boardFlipped = when (playMode) {
        PlayMode.VS_AUTOMAT, PlayMode.ONLINE_TABLE -> (playerSide == PieceColor.BLACK) xor manualFlip
        PlayMode.TWO_PLAYERS -> manualFlip
    }

    val effectiveShowEvalBar = showEvalBar && (playMode != PlayMode.ONLINE_TABLE || status.isFinished)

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

    fun openOnlineFlow() {
        val prof = playerProfile
        if (prof == null) {
            showOnlineAuthGateDialog = true
        } else {
            val room = activeOnlineRoom
            if (playMode == PlayMode.ONLINE_TABLE && room != null) {
                if (room.stage == OnlineRoomData.STAGE_WAITING || status.isFinished) {
                    val myKey = ChessOnlineRepository.toFirebaseSafeKey(prof.nick)
                    scope.launch {
                        OnlineRoomManager.leaveOrCloseRoom(room, myKey)
                    }
                    activeOnlineRoom = null
                    playMode = PlayMode.VS_AUTOMAT
                    showOnlineSalonDialog = true
                } else {
                    showLeaveOnlineConfirmDialog = true
                }
            } else {
                showOnlineSalonDialog = true
            }
        }
    }

    fun enterOnlineRoom(room: OnlineRoomData, myColor: PieceColor) {
        val reconstructed = OnlineRoomManager.reconstructGameFromRoom(room)
        val latest = reconstructed.states.last()
        val rawEval = PeSTOEvaluation.evaluateForSideToMove(latest)
        val whiteEval = when {
            reconstructed.status == GameStatus.CHECKMATE_WHITE_WINS -> 999_999
            reconstructed.status == GameStatus.CHECKMATE_BLACK_WINS -> -999_999
            reconstructed.status.isFinished && reconstructed.status.winner == null -> 0
            else -> if (latest.sideToMove == PieceColor.WHITE) rawEval else -rawEval
        }

        activeOnlineRoom = room
        settledOnlineGameNumber = if (reconstructed.status.isFinished) room.gameNumber else 0
        initialFen = room.initialFen
        statesHistory = reconstructed.states
        moves = reconstructed.moves
        viewingPly = reconstructed.moves.size
        status = reconstructed.status
        playMode = PlayMode.ONLINE_TABLE
        playerSide = myColor
        manualFlip = false
        timePreset = room.timePreset
        whiteTimeMs = room.whiteTimeMs
        blackTimeMs = room.blackTimeMs
        evalWhiteCp = whiteEval
        mateWhite = null
        openingName = OpeningBook.detectOpeningName(latest)
        engineSourceLabel = if (room.stage == OnlineRoomData.STAGE_WAITING) {
            "Online stůl #${room.roomId} • Čekání na soupeře"
        } else {
            "Online stůl #${room.roomId}"
        }
        principalVariationCz = ""
        eloSettledForGame = false
        lastEloChangeBanner = null
        selectedSquare = -1
        pendingPromotionMoves = emptyList()
        hintMove = null
        showOnlineSalonDialog = false
    }

    fun startNewLocalGame(
        newMode: PlayMode = PlayMode.VS_AUTOMAT,
        chosenSide: PieceColor = playerSide,
        newDifficulty: BotDifficulty = difficulty,
        newTimePreset: TimeControlPreset = timePreset
    ) {
        val existingRoom = activeOnlineRoom
        val prof = playerProfile
        if (existingRoom != null && prof != null) {
            val myKey = ChessOnlineRepository.toFirebaseSafeKey(prof.nick)
            scope.launch {
                OnlineRoomManager.leaveOrCloseRoom(existingRoom, myKey)
            }
        }
        activeOnlineRoom = null
        settledOnlineGameNumber = 0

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
        val resolvedEval = when {
            nextStatus == GameStatus.CHECKMATE_WHITE_WINS -> 999_999
            nextStatus == GameStatus.CHECKMATE_BLACK_WINS -> -999_999
            nextStatus.isFinished && nextStatus.winner == null -> 0
            else -> evalAfterWhiteCp ?: run {
                val raw = PeSTOEvaluation.evaluateForSideToMove(stateAfter)
                if (stateAfter.sideToMove == PieceColor.WHITE) raw else -raw
            }
        }
        val resolvedMate = if (nextStatus.isFinished) null else mateAfterWhite

        statesHistory = updatedStates
        moves = updatedMoves
        viewingPly = updatedMoves.size
        status = nextStatus
        whiteTimeMs = nextWhiteMs
        blackTimeMs = nextBlackMs
        evalWhiteCp = resolvedEval
        mateWhite = resolvedMate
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

        val currentRoom = activeOnlineRoom
        if (playMode == PlayMode.ONLINE_TABLE && currentRoom != null) {
            val newMovesUci = updatedMoves.joinToString(" ") { it.uci }
            val newFen = ChessRules.toFen(stateAfter)
            val snapW = nextWhiteMs
            val snapB = nextBlackMs
            val myCol = playerSide
            val optimisticRoom = currentRoom.copy(
                movesUci = newMovesUci,
                currentFen = newFen,
                statusKey = nextStatus.name,
                stage = if (nextStatus.isFinished) OnlineRoomData.STAGE_FINISHED else OnlineRoomData.STAGE_PLAYING,
                whiteTimeMs = snapW,
                blackTimeMs = snapB,
                drawOfferBy = ""
            )
            activeOnlineRoom = optimisticRoom

            scope.launch {
                onlineSyncMutex.withLock {
                    val pushed = OnlineRoomManager.submitMove(
                        room = optimisticRoom,
                        myColor = myCol,
                        newMovesUci = newMovesUci,
                        newFen = newFen,
                        nextStatus = nextStatus,
                        nextWhiteTimeMs = snapW,
                        nextBlackTimeMs = snapB
                    )
                    if (pushed != null) {
                        activeOnlineRoom = pushed
                    }
                }
            }
        } else {
            persistCurrentSnapshot(
                snapStates = updatedStates,
                snapMoves = updatedMoves,
                snapStatus = nextStatus,
                snapWhiteMs = nextWhiteMs,
                snapBlackMs = nextBlackMs,
                snapEval = resolvedEval,
                snapMate = resolvedMate,
                snapOpening = detectedOpening,
                snapSource = engineSourceLabel
            )
        }
    }

    // Ziva synchronizace online stolu
    LaunchedEffect(playMode, activeOnlineRoom?.roomId) {
        val roomId = activeOnlineRoom?.roomId
        if (playMode != PlayMode.ONLINE_TABLE || roomId.isNullOrBlank()) return@LaunchedEffect

        var lastHeartbeatAt = 0L
        var lastObservedOppSeenValue = -1L
        var localTimeWhenOppSeenChanged = currentTimeMillis()

        while (playMode == PlayMode.ONLINE_TABLE && activeOnlineRoom?.roomId == roomId) {
            val now = currentTimeMillis()
            val localRoomSnap = activeOnlineRoom
            if (localRoomSnap != null && now - lastHeartbeatAt >= 4800L) {
                lastHeartbeatAt = now
                OnlineRoomManager.sendHeartbeat(
                    roomId = roomId,
                    myColor = playerSide,
                    isWaitingHost = localRoomSnap.stage == OnlineRoomData.STAGE_WAITING
                )
            }

            onlineSyncMutex.withLock {
                val curRoom = activeOnlineRoom
                if (curRoom != null && curRoom.roomId == roomId) {
                    val remote = OnlineRoomManager.fetchRoom(roomId)
                    if (remote == null) {
                        if (curRoom.stage == OnlineRoomData.STAGE_WAITING) {
                            activeOnlineRoom = null
                            playMode = PlayMode.VS_AUTOMAT
                            statusToast = "Online stůl byl uzavřen."
                        }
                    } else {
                        val prof = playerProfile
                        val myKey = prof?.let { ChessOnlineRepository.toFirebaseSafeKey(it.nick) } ?: ""

                        if (remote.gameNumber > curRoom.gameNumber) {
                            val newMyColor = remote.colorForPlayerKey(myKey) ?: playerSide.opposite
                            val rebuilt = OnlineRoomManager.reconstructGameFromRoom(remote)
                            activeOnlineRoom = remote
                            playerSide = newMyColor
                            manualFlip = false
                            statesHistory = rebuilt.states
                            moves = rebuilt.moves
                            viewingPly = rebuilt.moves.size
                            status = rebuilt.status
                            timePreset = remote.timePreset
                            whiteTimeMs = remote.whiteTimeMs
                            blackTimeMs = remote.blackTimeMs
                            evalWhiteCp = 15
                            mateWhite = null
                            openingName = null
                            engineSourceLabel = "Online stůl #${remote.roomId} • Odveta"
                            lastEloChangeBanner = null
                            selectedSquare = -1
                            pendingPromotionMoves = emptyList()
                            hintMove = null
                            lastObservedOppSeenValue = -1L
                            localTimeWhenOppSeenChanged = currentTimeMillis()
                            playSfx(ChessSoundEffect.CASTLE)
                            statusToast = "Odveta zahájena! Hraješ za: ${newMyColor.titleCz}"
                        } else {
                            if (curRoom.stage == OnlineRoomData.STAGE_WAITING && remote.stage == OnlineRoomData.STAGE_PLAYING) {
                                engineSourceLabel = "Online stůl #${remote.roomId}"
                                localTimeWhenOppSeenChanged = currentTimeMillis()
                                playSfx(ChessSoundEffect.CASTLE)
                                val oppNick = if (playerSide == PieceColor.WHITE) remote.blackNick else remote.whiteNick
                                statusToast = "Soupeř $oppNick přisedl ke stolu! Partie začíná."
                            }

                            val remotePlyCount = remote.movesUci.trim().split(' ').count { it.isNotBlank() }
                            if (remotePlyCount > moves.size) {
                                val rebuilt = OnlineRoomManager.reconstructGameFromRoom(remote)
                                val latest = rebuilt.states.last()
                                val rawEval = PeSTOEvaluation.evaluateForSideToMove(latest)
                                val whiteEval = when {
                                    rebuilt.status == GameStatus.CHECKMATE_WHITE_WINS -> 999_999
                                    rebuilt.status == GameStatus.CHECKMATE_BLACK_WINS -> -999_999
                                    rebuilt.status.isFinished && rebuilt.status.winner == null -> 0
                                    else -> if (latest.sideToMove == PieceColor.WHITE) rawEval else -rawEval
                                }
                                val lastRec = rebuilt.moves.lastOrNull()

                                statesHistory = rebuilt.states
                                moves = rebuilt.moves
                                viewingPly = rebuilt.moves.size
                                status = rebuilt.status
                                whiteTimeMs = remote.whiteTimeMs
                                blackTimeMs = remote.blackTimeMs
                                evalWhiteCp = whiteEval
                                mateWhite = null
                                openingName = OpeningBook.detectOpeningName(latest) ?: openingName
                                selectedSquare = -1
                                pendingPromotionMoves = emptyList()

                                when {
                                    rebuilt.status.isFinished -> playSfx(ChessSoundEffect.GAME_OVER)
                                    lastRec?.isCheck == true -> playSfx(ChessSoundEffect.CHECK)
                                    lastRec?.move?.isCastling == true -> playSfx(ChessSoundEffect.CASTLE)
                                    lastRec != null && (lastRec.capturedPiece != 0 || lastRec.move.isEnPassant) -> playSfx(ChessSoundEffect.CAPTURE)
                                    else -> playSfx(ChessSoundEffect.MOVE)
                                }
                            } else if (remote.resolvedStatus.isFinished && !status.isFinished) {
                                val endRemote = remote.resolvedStatus
                                status = endRemote
                                if (endRemote.winner == null) {
                                    evalWhiteCp = 0
                                    mateWhite = null
                                }
                                whiteTimeMs = remote.whiteTimeMs
                                blackTimeMs = remote.blackTimeMs
                                playSfx(ChessSoundEffect.GAME_OVER)
                            }

                            activeOnlineRoom = remote

                            if (remote.stage == OnlineRoomData.STAGE_PLAYING && !status.isFinished) {
                                val oppSeen = if (playerSide == PieceColor.WHITE) remote.blackSeenAt else remote.whiteSeenAt
                                if (oppSeen != lastObservedOppSeenValue) {
                                    lastObservedOppSeenValue = oppSeen
                                    localTimeWhenOppSeenChanged = currentTimeMillis()
                                } else if (currentTimeMillis() - localTimeWhenOppSeenChanged > 75_000L) {
                                    val abandonWin = if (playerSide == PieceColor.WHITE) {
                                        GameStatus.ABANDONED_WHITE_WINS
                                    } else {
                                        GameStatus.ABANDONED_BLACK_WINS
                                    }
                                    val closed = OnlineRoomManager.finishByStatus(
                                        room = remote,
                                        finalStatus = abandonWin,
                                        whiteMs = whiteTimeMs,
                                        blackMs = blackTimeMs
                                    )
                                    if (closed != null) {
                                        activeOnlineRoom = closed
                                        status = abandonWin
                                        playSfx(ChessSoundEffect.GAME_OVER)
                                    }
                                }
                            }

                            if (remote.stage == OnlineRoomData.STAGE_FINISHED &&
                                remote.rematchWhite &&
                                remote.rematchBlack &&
                                myKey.isNotBlank()
                            ) {
                                val restarted = OnlineRoomManager.tryStartRematchIfBothReady(
                                    room = remote,
                                    myKey = myKey,
                                    myLatestElo = prof?.elo ?: 1200
                                )
                                if (restarted != null && restarted.gameNumber > remote.gameNumber) {
                                    val newMyColor = restarted.colorForPlayerKey(myKey) ?: playerSide.opposite
                                    val rebuilt = OnlineRoomManager.reconstructGameFromRoom(restarted)
                                    activeOnlineRoom = restarted
                                    playerSide = newMyColor
                                    manualFlip = false
                                    statesHistory = rebuilt.states
                                    moves = rebuilt.moves
                                    viewingPly = 0
                                    status = GameStatus.ONGOING
                                    whiteTimeMs = restarted.whiteTimeMs
                                    blackTimeMs = restarted.blackTimeMs
                                    evalWhiteCp = 15
                                    mateWhite = null
                                    openingName = null
                                    engineSourceLabel = "Online stůl #${restarted.roomId} • Odveta"
                                    lastEloChangeBanner = null
                                    selectedSquare = -1
                                    playSfx(ChessSoundEffect.CASTLE)
                                    statusToast = "Odveta zahájena! Hraješ za: ${newMyColor.titleCz}"
                                }
                            }
                        }
                    }
                }
            }

            delay(1100L)
        }
    }

    // Sachove hodiny
    LaunchedEffect(status, timePreset, liveState.sideToMove, moves.size, playMode, activeOnlineRoom?.stage) {
        if (!timePreset.hasClock || status.isFinished || moves.isEmpty()) return@LaunchedEffect
        if (playMode == PlayMode.ONLINE_TABLE && activeOnlineRoom?.stage != OnlineRoomData.STAGE_PLAYING) return@LaunchedEffect

        var lastTick = currentTimeMillis()
        var opponentZeroSince = 0L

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
                    if (playMode == PlayMode.ONLINE_TABLE) {
                        val room = activeOnlineRoom
                        if (playerSide == PieceColor.WHITE && room != null) {
                            status = GameStatus.TIMEOUT_BLACK_WINS
                            playSfx(ChessSoundEffect.GAME_OVER)
                            OnlineRoomManager.finishByStatus(room, GameStatus.TIMEOUT_BLACK_WINS, 0L, blackTimeMs)
                            break
                        } else if (room != null) {
                            if (opponentZeroSince == 0L) opponentZeroSince = now
                            if (now - opponentZeroSince >= 2500L) {
                                val check = OnlineRoomManager.fetchRoom(room.roomId)
                                val remotePly = check?.movesUci?.trim()?.split(' ')?.count { it.isNotBlank() } ?: moves.size
                                if (remotePly <= moves.size) {
                                    status = GameStatus.TIMEOUT_BLACK_WINS
                                    playSfx(ChessSoundEffect.GAME_OVER)
                                    OnlineRoomManager.finishByStatus(room, GameStatus.TIMEOUT_BLACK_WINS, 0L, blackTimeMs)
                                }
                                break
                            }
                        }
                    } else {
                        status = GameStatus.TIMEOUT_BLACK_WINS
                        playSfx(ChessSoundEffect.GAME_OVER)
                        persistCurrentSnapshot(snapStatus = GameStatus.TIMEOUT_BLACK_WINS, snapWhiteMs = 0L)
                        break
                    }
                }
            } else {
                val next = (blackTimeMs - elapsed).coerceAtLeast(0L)
                blackTimeMs = next
                if (next <= 0L) {
                    if (playMode == PlayMode.ONLINE_TABLE) {
                        val room = activeOnlineRoom
                        if (playerSide == PieceColor.BLACK && room != null) {
                            status = GameStatus.TIMEOUT_WHITE_WINS
                            playSfx(ChessSoundEffect.GAME_OVER)
                            OnlineRoomManager.finishByStatus(room, GameStatus.TIMEOUT_WHITE_WINS, whiteTimeMs, 0L)
                            break
                        } else if (room != null) {
                            if (opponentZeroSince == 0L) opponentZeroSince = now
                            if (now - opponentZeroSince >= 2500L) {
                                val check = OnlineRoomManager.fetchRoom(room.roomId)
                                val remotePly = check?.movesUci?.trim()?.split(' ')?.count { it.isNotBlank() } ?: moves.size
                                if (remotePly <= moves.size) {
                                    status = GameStatus.TIMEOUT_WHITE_WINS
                                    playSfx(ChessSoundEffect.GAME_OVER)
                                    OnlineRoomManager.finishByStatus(room, GameStatus.TIMEOUT_WHITE_WINS, whiteTimeMs, 0L)
                                }
                                break
                            }
                        }
                    } else {
                        status = GameStatus.TIMEOUT_WHITE_WINS
                        playSfx(ChessSoundEffect.GAME_OVER)
                        persistCurrentSnapshot(snapStatus = GameStatus.TIMEOUT_WHITE_WINS, snapBlackMs = 0L)
                        break
                    }
                }
            }
        }
    }

    // Tah pocitacoveho bota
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

    // Zapis ELO proti botovi
    LaunchedEffect(status, eloSettledForGame, playMode) {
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

    // Zapis ELO z Online 1v1
    LaunchedEffect(status, playMode, activeOnlineRoom?.gameNumber) {
        val prof = playerProfile
        val room = activeOnlineRoom
        if (playMode == PlayMode.ONLINE_TABLE &&
            room != null &&
            status.isFinished &&
            moves.size >= 2 &&
            settledOnlineGameNumber != room.gameNumber &&
            prof != null
        ) {
            settledOnlineGameNumber = room.gameNumber
            val oppElo = if (playerSide == PieceColor.WHITE) room.blackElo else room.whiteElo
            val oppNick = if (playerSide == PieceColor.WHITE) room.blackNick else room.whiteNick
            val score = when (status.winner) {
                playerSide -> 1.0
                null -> 0.5
                else -> 0.0
            }
            val beforeElo = prof.elo
            val updatedProfile = ChessOnlineRepository.syncOnlinePvpResult(
                currentProfile = prof,
                rawSecret = savedSecret,
                opponentElo = oppElo.takeIf { it > 0 } ?: 1200,
                score = score
            )
            playerProfile = updatedProfile
            kvStore.putString("online_profile", storageJson.encodeToString(updatedProfile))
            val diff = updatedProfile.elo - beforeElo
            val sign = if (diff >= 0) "+" else ""
            lastEloChangeBanner = "Online ELO: ${updatedProfile.elo} ($sign$diff) • vs. $oppNick"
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
        when (playMode) {
            PlayMode.VS_AUTOMAT -> {
                if (currentState.sideToMove != playerSide) return
            }
            PlayMode.ONLINE_TABLE -> {
                val room = activeOnlineRoom ?: return
                if (room.stage != OnlineRoomData.STAGE_PLAYING) {
                    statusToast = "Počkej, než ke stolu přisedne soupeř."
                    return
                }
                if (currentState.sideToMove != playerSide) return
            }
            PlayMode.TWO_PLAYERS -> Unit
        }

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
        if (playMode == PlayMode.ONLINE_TABLE) return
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

    fun handleOfferOrAcceptDrawOnline() {
        val room = activeOnlineRoom ?: return
        if (playMode != PlayMode.ONLINE_TABLE || room.stage != OnlineRoomData.STAGE_PLAYING || status.isFinished) return

        val incomingOffer = room.drawOfferBy.isNotBlank() && room.drawOfferBy != playerSide.name
        scope.launch {
            if (incomingOffer) {
                val accepted = OnlineRoomManager.acceptDraw(room)
                if (accepted != null) {
                    activeOnlineRoom = accepted
                    status = GameStatus.DRAW_AGREED
                    evalWhiteCp = 0
                    mateWhite = null
                    playSfx(ChessSoundEffect.GAME_OVER)
                }
            } else if (room.drawOfferBy.isBlank()) {
                if (OnlineRoomManager.offerDraw(room.roomId, playerSide)) {
                    activeOnlineRoom = room.copy(drawOfferBy = playerSide.name)
                    statusToast = "Nabídka smíru odeslána soupeři"
                }
            }
        }
    }

    fun handleRequestOnlineRematch() {
        val room = activeOnlineRoom ?: return
        if (!status.isFinished) return
        scope.launch {
            val ok = OnlineRoomManager.requestRematch(room.roomId, playerSide)
            if (ok) {
                val updated = if (playerSide == PieceColor.WHITE) {
                    room.copy(rematchWhite = true)
                } else {
                    room.copy(rematchBlack = true)
                }
                activeOnlineRoom = updated
                statusToast = "Výzva k odvetě odeslána"
            }
        }
    }

    fun confirmAndResignGame() {
        if (status.isFinished) return
        val currentTurnSide = statesHistory.last().sideToMove
        val resignedWinner = when (playMode) {
            PlayMode.VS_AUTOMAT, PlayMode.ONLINE_TABLE -> playerSide.opposite
            PlayMode.TWO_PLAYERS -> currentTurnSide.opposite
        }
        val endSt = if (resignedWinner == PieceColor.WHITE) {
            GameStatus.RESIGNED_WHITE_WINS
        } else {
            GameStatus.RESIGNED_BLACK_WINS
        }
        status = endSt
        playSfx(ChessSoundEffect.GAME_OVER)

        val room = activeOnlineRoom
        if (playMode == PlayMode.ONLINE_TABLE && room != null) {
            val snapW = whiteTimeMs
            val snapB = blackTimeMs
            scope.launch {
                val closed = OnlineRoomManager.finishByStatus(room, endSt, snapW, snapB)
                if (closed != null) {
                    activeOnlineRoom = closed
                }
            }
        } else {
            persistCurrentSnapshot(snapStatus = endSt)
        }
    }

    val topSide = if (boardFlipped) PieceColor.WHITE else PieceColor.BLACK
    val bottomSide = topSide.opposite

    fun sideLabel(color: PieceColor): String {
        return when (playMode) {
            PlayMode.VS_AUTOMAT -> {
                if (color == playerSide) {
                    playerProfile?.let { "${it.nick} • ${it.elo} ELO" } ?: "Hráč (${color.titleCz})"
                } else {
                    "${difficulty.titleCz} • ${difficulty.approxElo} ELO"
                }
            }
            PlayMode.ONLINE_TABLE -> {
                val room = activeOnlineRoom
                if (room == null) {
                    "${color.titleCz} hráč"
                } else if (color == PieceColor.WHITE) {
                    if (room.whiteNick.isNotBlank()) "${room.whiteNick} • ${room.whiteElo} ELO" else "Čeká se na bílého…"
                } else {
                    if (room.blackNick.isNotBlank()) "${room.blackNick} • ${room.blackElo} ELO" else "Čeká se na černého…"
                }
            }
            PlayMode.TWO_PLAYERS -> "${color.titleCz} hráč"
        }
    }

    val currentRoom = activeOnlineRoom
    val isWaitingOnlineHost = playMode == PlayMode.ONLINE_TABLE &&
        currentRoom != null &&
        currentRoom.stage == OnlineRoomData.STAGE_WAITING

    val hasPendingDrawBanner = playMode == PlayMode.ONLINE_TABLE &&
        currentRoom != null &&
        currentRoom.stage == OnlineRoomData.STAGE_PLAYING &&
        !status.isFinished &&
        currentRoom.drawOfferBy.isNotBlank()

    val myRematchRequested = currentRoom?.let {
        if (playerSide == PieceColor.WHITE) it.rematchWhite else it.rematchBlack
    } ?: false

    val oppRematchRequested = currentRoom?.let {
        if (playerSide == PieceColor.WHITE) it.rematchBlack else it.rematchWhite
    } ?: false

    val headerSubtitleText = when {
        openingName != null -> if (playMode == PlayMode.ONLINE_TABLE && currentRoom != null) {
            "#${currentRoom.roomId} • $openingName"
        } else {
            openingName
        }
        playMode == PlayMode.ONLINE_TABLE && currentRoom != null -> "Stůl #${currentRoom.roomId}"
        status.isFinished -> "Konec (${status.pgnResult})"
        else -> "Tah ${(moves.size / 2) + 1} • ${displayedState.sideToMove.titleCz}"
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideLayout = maxWidth > 680.dp || maxWidth > maxHeight * 1.12f

        Column(modifier = Modifier.fillMaxSize()) {
            // Kralovska horni lista Šachy PM (kompaktni bez duplicitniho ELO)
            Surface(
                tonalElevation = 4.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .border(1.dp, MaterialTheme.colorScheme.primary, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                SinglePieceIcon(
                                    pieceType = PieceType.KING,
                                    pieceColor = PieceColor.WHITE,
                                    pieceStyle = PieceVisualStyle.ROYAL_3D,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(7.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Šachy PM",
                                    fontSize = 15.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    softWrap = false,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!headerSubtitleText.isNullOrBlank()) {
                                    Text(
                                        text = headerSubtitleText,
                                        fontSize = 10.5.sp,
                                        lineHeight = 12.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        softWrap = false,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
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
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                )
                            }

                            IconButton(
                                onClick = ::openOnlineFlow,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Public,
                                    contentDescription = "Online salon",
                                    tint = if (playMode == PlayMode.ONLINE_TABLE) {
                                        Color(0xFF10B981)
                                    } else {
                                        LocalContentColor.current
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            IconButton(
                                onClick = { showNewGameDialog = true },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = "Nastavení partie", modifier = Modifier.size(20.dp))
                            }

                            IconButton(
                                onClick = { showAccountDialog = true },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (playerProfile != null) Icons.Default.EmojiEvents else Icons.Default.Person,
                                    contentDescription = "Online ELO žebříček",
                                    tint = if (playerProfile != null) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    soundEnabled = !soundEnabled
                                    kvStore.putString("sound_on", if (soundEnabled) "1" else "0")
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (soundEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                                    contentDescription = "Zvuk",
                                    modifier = Modifier.size(20.dp)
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
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(9.dp)),
                    shape = RoundedCornerShape(9.dp)
                ) {
                    Text(
                        text = statusToast ?: "",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (isWideLayout) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1.16f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        val evalWidth = if (effectiveShowEvalBar) 30.dp else 0.dp
                        val availW = (maxWidth - evalWidth - 6.dp).coerceAtLeast(180.dp)
                        val boardSide = minOf(availW, maxHeight).coerceAtLeast(180.dp)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (effectiveShowEvalBar) {
                                EvaluationBar(
                                    evalWhiteCp = evalWhiteCp,
                                    mateWhite = mateWhite,
                                    flipped = boardFlipped,
                                    modifier = Modifier
                                        .width(24.dp)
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
                                hintMove = if (isViewingHistory || playMode == PlayMode.ONLINE_TABLE) null else hintMove,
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
                        if (isWaitingOnlineHost && currentRoom != null) {
                            OnlineWaitingBanner(
                                room = currentRoom,
                                myColor = playerSide,
                                onCopyCode = {
                                    clipboard.setText(AnnotatedString(currentRoom.roomId))
                                    statusToast = "Kód stolu ${currentRoom.roomId} zkopírován"
                                },
                                onCancelRoom = {
                                    startNewLocalGame(newMode = PlayMode.VS_AUTOMAT)
                                    statusToast = "Čekající online stůl byl zrušen"
                                }
                            )
                            Spacer(Modifier.height(4.dp))
                        }

                        if (hasPendingDrawBanner && currentRoom != null) {
                            OnlineDrawOfferBanner(
                                offeredByMe = currentRoom.drawOfferBy == playerSide.name,
                                onAcceptDraw = ::handleOfferOrAcceptDrawOnline,
                                onDeclineDraw = {
                                    scope.launch {
                                        OnlineRoomManager.declineDraw(currentRoom.roomId)
                                        activeOnlineRoom = currentRoom.copy(drawOfferBy = "")
                                    }
                                }
                            )
                            Spacer(Modifier.height(4.dp))
                        }

                        PlayerBannerCard(
                            title = sideLabel(topSide),
                            color = topSide,
                            pieceStyle = pieceStyle,
                            isTurn = !status.isFinished && displayedState.sideToMove == topSide && !isWaitingOnlineHost,
                            isThinking = isBotThinking && liveState.sideToMove == topSide,
                            hasClock = timePreset.hasClock,
                            clockMs = if (topSide == PieceColor.WHITE) whiteTimeMs else blackTimeMs,
                            capturedPieces = if (topSide == PieceColor.WHITE) materialSummary.capturedByWhite else materialSummary.capturedByBlack,
                            materialAdvantage = if (topSide == PieceColor.WHITE) materialSummary.whiteMaterialDiffPawns else -materialSummary.whiteMaterialDiffPawns
                        )

                        GameStatusAndMovesPanel(
                            status = status,
                            playMode = playMode,
                            moves = moves,
                            viewingPly = viewingPly,
                            principalVariationCz = principalVariationCz,
                            engineSourceLabel = engineSourceLabel,
                            lastEloBanner = lastEloChangeBanner,
                            myRematchRequested = myRematchRequested,
                            oppRematchRequested = oppRematchRequested,
                            onSelectPly = { viewingPly = it },
                            onNewGameClick = {
                                if (playMode == PlayMode.ONLINE_TABLE) {
                                    openOnlineFlow()
                                } else {
                                    showNewGameDialog = true
                                }
                            },
                            onRematchClick = ::handleRequestOnlineRematch,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                        )

                        PlayerBannerCard(
                            title = sideLabel(bottomSide),
                            color = bottomSide,
                            pieceStyle = pieceStyle,
                            isTurn = !status.isFinished && displayedState.sideToMove == bottomSide && !isWaitingOnlineHost,
                            isThinking = isBotThinking && liveState.sideToMove == bottomSide,
                            hasClock = timePreset.hasClock,
                            clockMs = if (bottomSide == PieceColor.WHITE) whiteTimeMs else blackTimeMs,
                            capturedPieces = if (bottomSide == PieceColor.WHITE) materialSummary.capturedByWhite else materialSummary.capturedByBlack,
                            materialAdvantage = if (bottomSide == PieceColor.WHITE) materialSummary.whiteMaterialDiffPawns else -materialSummary.whiteMaterialDiffPawns
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        RoyalActionToolbarRow(
                            isOnlineMode = playMode == PlayMode.ONLINE_TABLE,
                            canHint = playMode != PlayMode.ONLINE_TABLE && !status.isFinished && !isBotThinking && !isHintCalculating,
                            isHintLoading = isHintCalculating,
                            canOfferDraw = playMode == PlayMode.ONLINE_TABLE &&
                                currentRoom?.stage == OnlineRoomData.STAGE_PLAYING &&
                                !status.isFinished &&
                                moves.size >= 2 &&
                                currentRoom.drawOfferBy != playerSide.name,
                            incomingDrawOffer = currentRoom?.drawOfferBy?.let { it.isNotBlank() && it != playerSide.name } ?: false,
                            canResign = !status.isFinished && (
                                (playMode == PlayMode.ONLINE_TABLE && currentRoom?.stage == OnlineRoomData.STAGE_PLAYING) ||
                                    (playMode != PlayMode.ONLINE_TABLE && moves.isNotEmpty())
                                ),
                            onPrimaryLeft = {
                                if (playMode == PlayMode.ONLINE_TABLE) {
                                    openOnlineFlow()
                                } else {
                                    showNewGameDialog = true
                                }
                            },
                            onHintOrDraw = {
                                if (playMode == PlayMode.ONLINE_TABLE) {
                                    handleOfferOrAcceptDrawOnline()
                                } else {
                                    requestCoachHint()
                                }
                            },
                            onFlip = { manualFlip = !manualFlip },
                            onResign = { showResignConfirmDialog = true }
                        )
                    }
                }
            } else {
                // Rezim na vysku: 1:1 sachovnice na plnou sirku telefonu + vodorovny Eval Bar nad ni
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (isWaitingOnlineHost && currentRoom != null) {
                            OnlineWaitingBanner(
                                room = currentRoom,
                                myColor = playerSide,
                                onCopyCode = {
                                    clipboard.setText(AnnotatedString(currentRoom.roomId))
                                    statusToast = "Kód stolu ${currentRoom.roomId} zkopírován"
                                },
                                onCancelRoom = {
                                    startNewLocalGame(newMode = PlayMode.VS_AUTOMAT)
                                    statusToast = "Čekající online stůl byl zrušen"
                                }
                            )
                        }

                        if (hasPendingDrawBanner && currentRoom != null) {
                            OnlineDrawOfferBanner(
                                offeredByMe = currentRoom.drawOfferBy == playerSide.name,
                                onAcceptDraw = ::handleOfferOrAcceptDrawOnline,
                                onDeclineDraw = {
                                    scope.launch {
                                        OnlineRoomManager.declineDraw(currentRoom.roomId)
                                        activeOnlineRoom = currentRoom.copy(drawOfferBy = "")
                                    }
                                }
                            )
                        }

                        PlayerBannerCard(
                            title = sideLabel(topSide),
                            color = topSide,
                            pieceStyle = pieceStyle,
                            isTurn = !status.isFinished && displayedState.sideToMove == topSide && !isWaitingOnlineHost,
                            isThinking = isBotThinking && liveState.sideToMove == topSide,
                            hasClock = timePreset.hasClock,
                            clockMs = if (topSide == PieceColor.WHITE) whiteTimeMs else blackTimeMs,
                            capturedPieces = if (topSide == PieceColor.WHITE) materialSummary.capturedByWhite else materialSummary.capturedByBlack,
                            materialAdvantage = if (topSide == PieceColor.WHITE) materialSummary.whiteMaterialDiffPawns else -materialSummary.whiteMaterialDiffPawns
                        )
                    }

                    // Stredova oblast se striktnim ctvercem 1:1 roztazenym pres celou sirku displeje
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = 1.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val evalBarHeight = 18.dp
                        val evalBarSpacing = 3.dp
                        val extraEvalH = if (effectiveShowEvalBar) (evalBarHeight + evalBarSpacing) else 0.dp
                        val availH = (maxHeight - extraEvalH).coerceAtLeast(160.dp)
                        val boardSide = minOf(maxWidth, availH).coerceAtLeast(160.dp)

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            if (effectiveShowEvalBar) {
                                HorizontalEvaluationBar(
                                    evalWhiteCp = evalWhiteCp,
                                    mateWhite = mateWhite,
                                    flipped = boardFlipped,
                                    modifier = Modifier
                                        .width(boardSide)
                                        .height(evalBarHeight)
                                )
                                Spacer(modifier = Modifier.height(evalBarSpacing))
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
                                hintMove = if (isViewingHistory || playMode == PlayMode.ONLINE_TABLE) null else hintMove,
                                onSquareTap = ::handleBoardSquareTap,
                                modifier = Modifier.size(boardSide)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PlayerBannerCard(
                            title = sideLabel(bottomSide),
                            color = bottomSide,
                            pieceStyle = pieceStyle,
                            isTurn = !status.isFinished && displayedState.sideToMove == bottomSide && !isWaitingOnlineHost,
                            isThinking = isBotThinking && liveState.sideToMove == bottomSide,
                            hasClock = timePreset.hasClock,
                            clockMs = if (bottomSide == PieceColor.WHITE) whiteTimeMs else blackTimeMs,
                            capturedPieces = if (bottomSide == PieceColor.WHITE) materialSummary.capturedByWhite else materialSummary.capturedByBlack,
                            materialAdvantage = if (bottomSide == PieceColor.WHITE) materialSummary.whiteMaterialDiffPawns else -materialSummary.whiteMaterialDiffPawns
                        )

                        CompactMoveStripAndStatus(
                            status = status,
                            playMode = playMode,
                            moves = moves,
                            viewingPly = viewingPly,
                            principalVariationCz = principalVariationCz,
                            lastEloBanner = lastEloChangeBanner,
                            myRematchRequested = myRematchRequested,
                            oppRematchRequested = oppRematchRequested,
                            onSelectPly = { viewingPly = it },
                            onNewGameClick = {
                                if (playMode == PlayMode.ONLINE_TABLE) {
                                    openOnlineFlow()
                                } else {
                                    showNewGameDialog = true
                                }
                            },
                            onRematchClick = ::handleRequestOnlineRematch
                        )

                        RoyalActionToolbarRow(
                            isOnlineMode = playMode == PlayMode.ONLINE_TABLE,
                            canHint = playMode != PlayMode.ONLINE_TABLE && !status.isFinished && !isBotThinking && !isHintCalculating,
                            isHintLoading = isHintCalculating,
                            canOfferDraw = playMode == PlayMode.ONLINE_TABLE &&
                                currentRoom?.stage == OnlineRoomData.STAGE_PLAYING &&
                                !status.isFinished &&
                                moves.size >= 2 &&
                                currentRoom.drawOfferBy != playerSide.name,
                            incomingDrawOffer = currentRoom?.drawOfferBy?.let { it.isNotBlank() && it != playerSide.name } ?: false,
                            canResign = !status.isFinished && (
                                (playMode == PlayMode.ONLINE_TABLE && currentRoom?.stage == OnlineRoomData.STAGE_PLAYING) ||
                                    (playMode != PlayMode.ONLINE_TABLE && moves.isNotEmpty())
                                ),
                            onPrimaryLeft = {
                                if (playMode == PlayMode.ONLINE_TABLE) {
                                    openOnlineFlow()
                                } else {
                                    showNewGameDialog = true
                                }
                            },
                            onHintOrDraw = {
                                if (playMode == PlayMode.ONLINE_TABLE) {
                                    handleOfferOrAcceptDrawOnline()
                                } else {
                                    requestCoachHint()
                                }
                            },
                            onFlip = { manualFlip = !manualFlip },
                            onResign = { showResignConfirmDialog = true }
                        )
                    }
                }
            }

            Text(
                text = "© 2026 Created by Pavel Mareš",
                fontSize = 10.sp,
                lineHeight = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.70f),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 2.dp, top = 1.dp)
            )
        }
    }

    if (showLeaveOnlineConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveOnlineConfirmDialog = false },
            title = { Text("Opustit rozehraný online stůl?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Partie u online stolu právě probíhá. Pokud stůl opustíš, bude partie ukončena kontumační výhrou soupeře.",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveOnlineConfirmDialog = false
                        startNewLocalGame(newMode = PlayMode.VS_AUTOMAT)
                        statusToast = "Online stůl byl opuštěn"
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Opustit a vzdát")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveOnlineConfirmDialog = false }) {
                    Text("Zůstat u stolu")
                }
            }
        )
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
            initialMode = if (playMode == PlayMode.ONLINE_TABLE) PlayMode.VS_AUTOMAT else playMode,
            initialSide = playerSide,
            initialDifficulty = difficulty,
            initialTimePreset = timePreset,
            currentThemeMode = themeMode,
            currentPalette = boardPalette,
            currentPieceStyle = pieceStyle,
            showEvalBar = showEvalBar,
            isRegisteredPlayer = playerProfile != null,
            onThemeModeChange = onThemeModeChange,
            onPaletteChange = {
                boardPalette = it
                kvStore.putString("palette_v3", it.name)
            },
            onPieceStyleChange = {
                pieceStyle = it
                kvStore.putString("piece_style_v1", it.name)
            },
            onEvalBarToggle = {
                showEvalBar = it
                kvStore.putString("eval_bar", if (it) "1" else "0")
            },
            onStartLocalGame = { mode, sideChoice, diff, clockPreset ->
                showNewGameDialog = false
                startNewLocalGame(
                    newMode = mode,
                    chosenSide = sideChoice,
                    newDifficulty = diff,
                    newTimePreset = clockPreset
                )
            },
            onOpenOnlineSalon = {
                showNewGameDialog = false
                openOnlineFlow()
            },
            onDismiss = { showNewGameDialog = false }
        )
    }

    if (showOnlineAuthGateDialog) {
        OnlineRegistrationRequiredDialog(
            credentialBridge = credentialBridge,
            onAuthenticated = { prof, rawPin ->
                playerProfile = prof
                savedSecret = rawPin
                kvStore.putString("online_profile", storageJson.encodeToString(prof))
                kvStore.putString("online_secret", rawPin)
                showOnlineAuthGateDialog = false
                showOnlineSalonDialog = true
                statusToast = "Přihlášen účet ${prof.nick} (${prof.elo} ELO)"
            },
            onDismiss = { showOnlineAuthGateDialog = false }
        )
    }

    val loggedInForSalon = playerProfile
    if (showOnlineSalonDialog && loggedInForSalon != null) {
        OnlineSalonDialog(
            currentProfile = loggedInForSalon,
            defaultTimePreset = timePreset,
            onRoomEntered = { room, myColor ->
                enterOnlineRoom(room, myColor)
            },
            onDismiss = { showOnlineSalonDialog = false }
        )
    }

    if (showAccountDialog) {
        val isOnlineMatchOngoing = playMode == PlayMode.ONLINE_TABLE &&
            activeOnlineRoom?.stage == OnlineRoomData.STAGE_PLAYING &&
            !status.isFinished

        OnlineAccountAndLeaderboardDialog(
            currentProfile = playerProfile,
            credentialBridge = credentialBridge,
            canModifySession = !isOnlineMatchOngoing,
            onProfileAuthenticated = { prof, rawPin ->
                playerProfile = prof
                savedSecret = rawPin
                kvStore.putString("online_profile", storageJson.encodeToString(prof))
                kvStore.putString("online_secret", rawPin)
                statusToast = "Přihlášen účet ${prof.nick} (${prof.elo} ELO)"
            },
            onLogout = {
                val room = activeOnlineRoom
                val prof = playerProfile
                if (room != null && prof != null) {
                    val myKey = ChessOnlineRepository.toFirebaseSafeKey(prof.nick)
                    scope.launch { OnlineRoomManager.leaveOrCloseRoom(room, myKey) }
                    activeOnlineRoom = null
                    playMode = PlayMode.VS_AUTOMAT
                }
                playerProfile = null
                savedSecret = ""
                kvStore.remove("online_profile")
                kvStore.remove("online_secret")
                statusToast = "Účet byl odhlášen"
            },
            onDeleteAccount = {
                val prof = playerProfile ?: return@OnlineAccountAndLeaderboardDialog
                val room = activeOnlineRoom
                scope.launch {
                    if (room != null) {
                        val myKey = ChessOnlineRepository.toFirebaseSafeKey(prof.nick)
                        OnlineRoomManager.leaveOrCloseRoom(room, myKey)
                        activeOnlineRoom = null
                        playMode = PlayMode.VS_AUTOMAT
                    }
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
private fun RoyalChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    leadingIcon: ImageVector? = null,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        },
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = if (selected) 1.8.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
    currentThemeMode: AppThemeMode,
    currentPalette: BoardPalette,
    currentPieceStyle: PieceVisualStyle,
    showEvalBar: Boolean,
    isRegisteredPlayer: Boolean,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onPaletteChange: (BoardPalette) -> Unit,
    onPieceStyleChange: (PieceVisualStyle) -> Unit,
    onEvalBarToggle: (Boolean) -> Unit,
    onStartLocalGame: (PlayMode, PieceColor, BotDifficulty, TimeControlPreset) -> Unit,
    onOpenOnlineSalon: () -> Unit,
    onDismiss: () -> Unit
) {
    var mode by remember { mutableStateOf(initialMode) }
    var sideOption by remember { mutableStateOf(if (initialSide == PieceColor.WHITE) 0 else 1) }
    var diff by remember { mutableStateOf(initialDifficulty) }
    var clock by remember { mutableStateOf(initialTimePreset) }

    val fixedPalettes = remember {
        listOf(
            BoardPalette.KRALOVSKY_MAHAGON to "Mahagon",
            BoardPalette.CISARSKY_MRAMOR to "Císařský mramor",
            BoardPalette.SMARAGD to "Smaragd",
            BoardPalette.OBSIDIAN to "Noční obsidián"
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 480.dp)
                .fillMaxHeight(0.88f)
                .border(
                    width = 1.5.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color(0xFFFDE68A),
                            MaterialTheme.colorScheme.primary,
                            Color(0xFF92400E)
                        )
                    ),
                    shape = RoundedCornerShape(22.dp)
                )
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Šachy PM • Nová partie",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Zavřít")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Režim vzhledu (Den / Noc):",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RoyalChoicePill(
                            label = AppThemeMode.SYSTEM.labelCz,
                            selected = currentThemeMode == AppThemeMode.SYSTEM,
                            onClick = { onThemeModeChange(AppThemeMode.SYSTEM) },
                            leadingIcon = Icons.Default.BrightnessAuto,
                            modifier = Modifier.weight(1f)
                        )
                        RoyalChoicePill(
                            label = AppThemeMode.LIGHT.labelCz,
                            selected = currentThemeMode == AppThemeMode.LIGHT,
                            onClick = { onThemeModeChange(AppThemeMode.LIGHT) },
                            leadingIcon = Icons.Default.LightMode,
                            modifier = Modifier.weight(1f)
                        )
                        RoyalChoicePill(
                            label = AppThemeMode.DARK.labelCz,
                            selected = currentThemeMode == AppThemeMode.DARK,
                            onClick = { onThemeModeChange(AppThemeMode.DARK) },
                            leadingIcon = Icons.Default.DarkMode,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(
                        text = "Styl šachových figur:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (styleItem in PieceVisualStyle.entries) {
                            RoyalChoicePill(
                                label = styleItem.labelCz,
                                selected = currentPieceStyle == styleItem,
                                onClick = { onPieceStyleChange(styleItem) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(
                        text = "Provedení šachovnice:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        RoyalChoicePill(
                            label = BoardPalette.AUTO_DEN_NOC.labelCz,
                            selected = currentPalette == BoardPalette.AUTO_DEN_NOC,
                            onClick = { onPaletteChange(BoardPalette.AUTO_DEN_NOC) },
                            leadingIcon = Icons.Default.BrightnessAuto,
                            modifier = Modifier.fillMaxWidth()
                        )
                        for (rowPair in fixedPalettes.chunked(2)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                for ((pal, shortName) in rowPair) {
                                    RoyalChoicePill(
                                        label = shortName,
                                        selected = currentPalette == pal,
                                        onClick = { onPaletteChange(pal) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "Herní režim:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (pm in PlayMode.entries) {
                            RoyalChoicePill(
                                label = pm.labelCz,
                                selected = mode == pm,
                                onClick = { mode = pm },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (mode == PlayMode.ONLINE_TABLE) {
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
                                    text = "Živá hra u online stolu",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = if (isRegisteredPlayer) {
                                        "V Online salonu můžeš založit veřejný stůl, soukromý stůl s kódem nebo přisednout k čekajícímu soupeři."
                                    } else {
                                        "Online hra proti živým soupeřům je určena pro registrované hráče. V dalším kroku se přihlásíš nebo si vytvoříš účet."
                                    },
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    } else {
                        if (mode == PlayMode.VS_AUTOMAT) {
                            Text(
                                text = "Tvoje barva figur:",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RoyalChoicePill(
                                    label = "Bílý",
                                    selected = sideOption == 0,
                                    onClick = { sideOption = 0 },
                                    modifier = Modifier.weight(1f)
                                )
                                RoyalChoicePill(
                                    label = "Černý",
                                    selected = sideOption == 1,
                                    onClick = { sideOption = 1 },
                                    modifier = Modifier.weight(1f)
                                )
                                RoyalChoicePill(
                                    label = "Náhodně",
                                    selected = sideOption == 2,
                                    onClick = { sideOption = 2 },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Text(
                                text = "Úroveň soupeře:",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (botRow in BotDifficulty.entries.chunked(2)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        for (bd in botRow) {
                                            RoyalChoicePill(
                                                label = bd.titleCz,
                                                subtitle = "${bd.approxElo} ELO",
                                                selected = diff == bd,
                                                onClick = { diff = bd },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                            RoundedCornerShape(12.dp)
                                        )
                                ) {
                                    Text(
                                        text = "${diff.titleCz} (${diff.approxElo} ELO): ${diff.subtitleCz}",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Šachové hodiny:",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (clockRow in TimeControlPreset.entries.chunked(3)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    for (tc in clockRow) {
                                        RoyalChoicePill(
                                            label = tc.labelCz,
                                            selected = clock == tc,
                                            onClick = { clock = tc },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Lišta převahy (mimo online hru)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(checked = showEvalBar, onCheckedChange = onEvalBarToggle)
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(0.9f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Zavřít", fontWeight = FontWeight.SemiBold)
                    }

                    Button(
                        onClick = {
                            if (mode == PlayMode.ONLINE_TABLE) {
                                onOpenOnlineSalon()
                            } else {
                                val chosenColor = when (sideOption) {
                                    0 -> PieceColor.WHITE
                                    1 -> PieceColor.BLACK
                                    else -> if (Random.nextBoolean()) PieceColor.WHITE else PieceColor.BLACK
                                }
                                onStartLocalGame(mode, chosenColor, diff, clock)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.35f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = if (mode == PlayMode.ONLINE_TABLE) "Online salon" else "Zahájit partii",
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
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
        shape = RoundedCornerShape(12.dp),
        tonalElevation = if (isTurn) 4.dp else 1.dp,
        color = if (isTurn) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isTurn) 1.6.dp else 1.dp,
                brush = if (isTurn) activeBorderBrush else idleBorderBrush,
                shape = RoundedCornerShape(12.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    SinglePieceIcon(
                        pieceType = PieceType.KNIGHT,
                        pieceColor = color,
                        pieceStyle = pieceStyle,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(7.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = title,
                            fontSize = 13.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.Bold,
                            softWrap = false,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isThinking) {
                            Spacer(Modifier.width(5.dp))
                            CircularProgressIndicator(
                                strokeWidth = 1.8.dp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }

                    if (capturedPieces.isNotEmpty() || materialAdvantage > 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (capturedPieces.isNotEmpty()) {
                                val enemyColor = color.opposite
                                Row(
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .horizontalScroll(rememberScrollState()),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    for (cap in capturedPieces) {
                                        SinglePieceIcon(
                                            pieceType = cap,
                                            pieceColor = enemyColor,
                                            pieceStyle = pieceStyle,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                            if (materialAdvantage > 0) {
                                if (capturedPieces.isNotEmpty()) {
                                    Spacer(Modifier.width(4.dp))
                                }
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "+$materialAdvantage",
                                        fontSize = 9.5.sp,
                                        lineHeight = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        softWrap = false,
                                        maxLines = 1,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (hasClock) {
                Spacer(modifier = Modifier.width(6.dp))
                val lowTime = clockMs < 20_000L
                Surface(
                    shape = RoundedCornerShape(9.dp),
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
                        fontSize = 13.sp,
                        lineHeight = 15.sp,
                        softWrap = false,
                        maxLines = 1,
                        color = when {
                            lowTime && isTurn -> Color.White
                            isTurn -> MaterialTheme.colorScheme.onPrimary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactMoveStripAndStatus(
    status: GameStatus,
    playMode: PlayMode,
    moves: List<MoveRecord>,
    viewingPly: Int,
    principalVariationCz: String,
    lastEloBanner: String?,
    myRematchRequested: Boolean,
    oppRematchRequested: Boolean,
    onSelectPly: (Int) -> Unit,
    onNewGameClick: () -> Unit,
    onRematchClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (status.isFinished) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = status.titleCz,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.5.sp,
                            lineHeight = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = when {
                                playMode == PlayMode.ONLINE_TABLE && oppRematchRequested && !myRematchRequested ->
                                    "Soupeř tě vyzývá k odvetě!"
                                playMode == PlayMode.ONLINE_TABLE && myRematchRequested ->
                                    "Čekám na potvrzení odvety…"
                                else -> lastEloBanner ?: status.subtitleCz
                            },
                            fontSize = 10.5.sp,
                            lineHeight = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    Spacer(Modifier.width(6.dp))

                    if (playMode == PlayMode.ONLINE_TABLE) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Button(
                                onClick = onRematchClick,
                                enabled = !myRematchRequested,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 0.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text(
                                    text = if (oppRematchRequested) "Přijmout" else "Odveta",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    softWrap = false,
                                    maxLines = 1
                                )
                            }
                            OutlinedButton(
                                onClick = onNewGameClick,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 0.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text(
                                    text = "Salon",
                                    fontSize = 11.sp,
                                    softWrap = false,
                                    maxLines = 1
                                )
                            }
                        }
                    } else {
                        Button(
                            onClick = onNewGameClick,
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 11.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text(
                                text = "Nová partie",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                softWrap = false,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onSelectPly((viewingPly - 1).coerceAtLeast(0)) },
                    enabled = viewingPly > 0,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        Icons.Default.ChevronLeft,
                        contentDescription = "Náhled předchozího tahu",
                        modifier = Modifier.size(19.dp)
                    )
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
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (moves.isEmpty()) {
                        Text(
                            text = when {
                                playMode == PlayMode.ONLINE_TABLE -> "Živý online stůl • hraje se bez nápovědy"
                                principalVariationCz.isNotBlank() -> "Rádce: $principalVariationCz"
                                else -> "Dotkni se figury a zahaj královskou partii"
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            softWrap = false,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    } else {
                        for (idx in moves.indices) {
                            val ply = idx + 1
                            val prefix = if (idx % 2 == 0) "${(idx / 2) + 1}." else ""
                            val selected = viewingPly == ply
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                modifier = Modifier.clickable { onSelectPly(ply) }
                            ) {
                                Text(
                                    text = "$prefix${moves[idx].sanCz}",
                                    fontSize = 11.5.sp,
                                    softWrap = false,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = { onSelectPly((viewingPly + 1).coerceAtMost(moves.size)) },
                    enabled = viewingPly < moves.size,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = "Náhled dalšího tahu",
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun GameStatusAndMovesPanel(
    status: GameStatus,
    playMode: PlayMode,
    moves: List<MoveRecord>,
    viewingPly: Int,
    principalVariationCz: String,
    engineSourceLabel: String,
    lastEloBanner: String?,
    myRematchRequested: Boolean,
    oppRematchRequested: Boolean,
    onSelectPly: (Int) -> Unit,
    onNewGameClick: () -> Unit,
    onRematchClick: () -> Unit,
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
                        text = when {
                            playMode == PlayMode.ONLINE_TABLE && status.isFinished && oppRematchRequested && !myRematchRequested ->
                                "Soupeř tě vyzývá k odvetě!"
                            playMode == PlayMode.ONLINE_TABLE && status.isFinished && myRematchRequested ->
                                "Čekám na potvrzení odvety soupeřem…"
                            else -> lastEloBanner ?: (principalVariationCz.takeIf { it.isNotBlank() && playMode != PlayMode.ONLINE_TABLE }?.let { "Hlavní varianta: $it" } ?: engineSourceLabel)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (status.isFinished) {
                    if (playMode == PlayMode.ONLINE_TABLE) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = onRematchClick,
                                enabled = !myRematchRequested
                            ) {
                                Text(if (oppRematchRequested) "Přijmout" else "Odveta")
                            }
                            OutlinedButton(onClick = onNewGameClick) {
                                Text("Salon")
                            }
                        }
                    } else {
                        Button(onClick = onNewGameClick) {
                            Text("Nová partie")
                        }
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
    isOnlineMode: Boolean,
    canHint: Boolean,
    isHintLoading: Boolean,
    canOfferDraw: Boolean,
    incomingDrawOffer: Boolean,
    canResign: Boolean,
    onPrimaryLeft: () -> Unit,
    onHintOrDraw: () -> Unit,
    onFlip: () -> Unit,
    onResign: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilledTonalButton(
            onClick = onPrimaryLeft,
            shape = RoundedCornerShape(11.dp),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            modifier = Modifier
                .weight(1f)
                .height(40.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (isOnlineMode) Icons.Default.Public else Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (isOnlineMode) "Salon" else "Nová",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    softWrap = false,
                    maxLines = 1
                )
            }
        }

        Button(
            onClick = onHintOrDraw,
            enabled = if (isOnlineMode) canOfferDraw else canHint,
            shape = RoundedCornerShape(11.dp),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            modifier = Modifier
                .weight(1f)
                .height(40.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (!isOnlineMode && isHintLoading) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (isOnlineMode) Icons.Default.Handshake else Icons.Default.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = when {
                        isOnlineMode && incomingDrawOffer -> "Smír ✓"
                        isOnlineMode -> "Smír"
                        else -> "Rádce"
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    softWrap = false,
                    maxLines = 1
                )
            }
        }

        FilledTonalButton(
            onClick = onFlip,
            shape = RoundedCornerShape(11.dp),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            modifier = Modifier
                .weight(1f)
                .height(40.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.SwapVert, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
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
            shape = RoundedCornerShape(11.dp),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            modifier = Modifier
                .weight(1f)
                .height(40.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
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
private fun OnlineAccountAndLeaderboardDialog(
    currentProfile: OnlinePlayerProfile?,
    credentialBridge: CredentialBridge,
    canModifySession: Boolean,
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
    var activeFilter by remember { mutableStateOf<LeaderboardTabFilter>(LeaderboardTabFilter.OverallElo) }
    var expandedNick by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(currentProfile) {
        loadingBoard = true
        leaderboard = ChessOnlineRepository.fetchLeaderboard(limit = 50)
        loadingBoard = false
    }

    val botsHighToLow = remember {
        BotDifficulty.entries.sortedByDescending { it.approxElo }
    }

    val displayedEntries = remember(leaderboard, activeFilter) {
        when (val f = activeFilter) {
            LeaderboardTabFilter.OverallElo -> leaderboard
            LeaderboardTabFilter.OnlinePvp -> {
                leaderboard
                    .filter { it.onlineTotalGames > 0 }
                    .sortedWith(
                        compareByDescending<OnlinePlayerProfile> { it.onlineHalfPoints }
                            .thenByDescending { it.onlineWins }
                            .thenBy { it.onlineLosses }
                            .thenByDescending { it.elo }
                    )
            }
            is LeaderboardTabFilter.SpecificBot -> {
                val bot = f.bot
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
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Šachy PM • Žebříček & účet", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (currentProfile == null) {
                    Text(
                        text = "Přihlas se přezdívkou a PINem pro odemčení Online stolů a zápis ELO i výsledků do tabulky.",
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
                                text = "Boti: ${currentProfile.wins}V/${currentProfile.draws}R/${currentProfile.losses}P • Online 1v1: ${currentProfile.onlineWins}V/${currentProfile.onlineDraws}R/${currentProfile.onlineLosses}P",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f)
                            )
                        }
                    }

                    if (canModifySession) {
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
                    } else {
                        Text(
                            text = "Během rozehrané online partie nelze účet odhlásit ani smazat.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider()

                Text(
                    text = "Umístění hráčů (Online 1v1 & podle síly bota):",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RoyalChoicePill(
                        label = "Celkově (ELO)",
                        selected = activeFilter == LeaderboardTabFilter.OverallElo,
                        onClick = { activeFilter = LeaderboardTabFilter.OverallElo }
                    )
                    RoyalChoicePill(
                        label = "⚔️ Online 1v1",
                        selected = activeFilter == LeaderboardTabFilter.OnlinePvp,
                        onClick = { activeFilter = LeaderboardTabFilter.OnlinePvp }
                    )
                    for (bot in botsHighToLow) {
                        val filterObj = LeaderboardTabFilter.SpecificBot(bot)
                        RoyalChoicePill(
                            label = "${bot.titleCz} (${bot.approxElo})",
                            selected = activeFilter == filterObj,
                            onClick = { activeFilter = filterObj }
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
                        text = when (val f = activeFilter) {
                            LeaderboardTabFilter.OverallElo -> "Žebříček je zatím prázdný nebo jsi offline."
                            LeaderboardTabFilter.OnlinePvp -> "V režimu Online 1v1 zatím nebyla dokončena žádná bodovaná partie."
                            is LeaderboardTabFilter.SpecificBot -> "Proti úrovni ${f.bot.titleCz} (${f.bot.approxElo} ELO) zatím nikdo nedokončil bodovanou partii."
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "Klepnutím na hráče rozbalíš jeho kompletní výsledky z Online 1v1 i proti botům.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        displayedEntries.forEachIndexed { index, entry ->
                            val isMe = currentProfile?.nick?.equals(entry.nick, ignoreCase = true) == true
                            val isExpanded = expandedNick == entry.nick
                            val botStat = (activeFilter as? LeaderboardTabFilter.SpecificBot)?.let { entry.statForDifficulty(it.bot) }
                            val isOnlineTab = activeFilter == LeaderboardTabFilter.OnlinePvp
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
                                                text = when {
                                                    isOnlineTab -> "Online 1v1: ${entry.onlineWins}V / ${entry.onlineDraws}R / ${entry.onlineLosses}P"
                                                    botStat != null -> "Bilance s botem: ${botStat.wins}V / ${botStat.draws}R / ${botStat.losses}P"
                                                    else -> entry.bestBotAchievementLabelCz()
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
                                                text = when {
                                                    isOnlineTab -> entry.formattedOnlinePointsCz()
                                                    botStat != null -> botStat.formattedPointsCz()
                                                    else -> "${entry.elo} ELO"
                                                },
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = when {
                                                    isOnlineTab || botStat != null -> "${entry.elo} ELO"
                                                    else -> "${entry.wins + entry.onlineWins}V/${entry.draws + entry.onlineDraws}R/${entry.losses + entry.onlineLosses}P"
                                                },
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    if (isExpanded) {
                                        HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp))
                                        if (entry.onlineTotalGames > 0) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "⚔️ Online 1v1 (živí soupeři)",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "${entry.onlineWins}V / ${entry.onlineDraws}R / ${entry.onlineLosses}P • ${entry.formattedOnlinePointsCz()}",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }

                                        if (entry.botStats.isEmpty() && entry.onlineTotalGames == 0) {
                                            Text(
                                                text = "Zatím žádné zaznamenané bodované partie.",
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
