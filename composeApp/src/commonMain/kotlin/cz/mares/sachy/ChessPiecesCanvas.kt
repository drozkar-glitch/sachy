package cz.mares.sachy

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private const val BOARD_FRAME_RATIO = 0.040f

data class RoyalBoardThemeColors(
    val frameOuter: Color,
    val frameInner: Color,
    val goldLight: Color,
    val goldMid: Color,
    val goldDeep: Color,
    val lightSquareTop: Color,
    val lightSquareBottom: Color,
    val darkSquareTop: Color,
    val darkSquareBottom: Color,
    val grainLight: Color,
    val grainDark: Color,
    val lastMoveGlow: Color,
    val lastMoveBorder: Color,
    val selectedGlow: Color,
    val coordGold: Color
)

fun resolveRoyalBoardColors(palette: BoardPalette, isDarkTheme: Boolean): RoyalBoardThemeColors {
    return when (palette) {
        BoardPalette.AUTO_DEN_NOC -> {
            if (isDarkTheme) {
                RoyalBoardThemeColors(
                    frameOuter = Color(0xFF0A0F1C),
                    frameInner = Color(0xFF182338),
                    goldLight = Color(0xFFFDE68A),
                    goldMid = Color(0xFFD97706),
                    goldDeep = Color(0xFF78350F),
                    lightSquareTop = Color(0xFFE2E8F0),
                    lightSquareBottom = Color(0xFFCBD5E1),
                    darkSquareTop = Color(0xFF334155),
                    darkSquareBottom = Color(0xFF1E293B),
                    grainLight = Color(0x16334155),
                    grainDark = Color(0x28090D16),
                    lastMoveGlow = Color(0x4DF59E0B),
                    lastMoveBorder = Color(0xCCFBBF24),
                    selectedGlow = Color(0x78F59E0B),
                    coordGold = Color(0xFFFDE68A)
                )
            } else {
                RoyalBoardThemeColors(
                    frameOuter = Color(0xFF4A2511),
                    frameInner = Color(0xFF6E3B1E),
                    goldLight = Color(0xFFFFF3C4),
                    goldMid = Color(0xFFD97706),
                    goldDeep = Color(0xFF78350F),
                    lightSquareTop = Color(0xFFFFFCF5),
                    lightSquareBottom = Color(0xFFF3E5C8),
                    darkSquareTop = Color(0xFFA4663A),
                    darkSquareBottom = Color(0xFF844D27),
                    grainLight = Color(0x1692400E),
                    grainDark = Color(0x223E1B08),
                    lastMoveGlow = Color(0x55F59E0B),
                    lastMoveBorder = Color(0xFFD97706),
                    selectedGlow = Color(0x75FBBF24),
                    coordGold = Color(0xFFFFFBEB)
                )
            }
        }
        BoardPalette.KRALOVSKY_MAHAGON -> RoyalBoardThemeColors(
            frameOuter = if (isDarkTheme) Color(0xFF2B1109) else Color(0xFF3D1A0E),
            frameInner = if (isDarkTheme) Color(0xFF4A1F12) else Color(0xFF5E2A18),
            goldLight = Color(0xFFFDE68A),
            goldMid = Color(0xFFD97706),
            goldDeep = Color(0xFF78350F),
            lightSquareTop = Color(0xFFF7E7CE),
            lightSquareBottom = Color(0xFFEAD0A8),
            darkSquareTop = Color(0xFF8B4726),
            darkSquareBottom = Color(0xFF6B3116),
            grainLight = Color(0x1892400E),
            grainDark = Color(0x26250B03),
            lastMoveGlow = Color(0x52FBBF24),
            lastMoveBorder = Color(0xCCF59E0B),
            selectedGlow = Color(0x80F59E0B),
            coordGold = Color(0xFFFDE68A)
        )
        BoardPalette.CISARSKY_MRAMOR -> RoyalBoardThemeColors(
            frameOuter = if (isDarkTheme) Color(0xFF14181F) else Color(0xFF27303F),
            frameInner = if (isDarkTheme) Color(0xFF262D38) else Color(0xFF3B475C),
            goldLight = Color(0xFFFEF3C7),
            goldMid = Color(0xFFD4AF37),
            goldDeep = Color(0xFF7C5E10),
            lightSquareTop = Color(0xFFF8FAFC),
            lightSquareBottom = Color(0xFFE2E8F0),
            darkSquareTop = Color(0xFF475569),
            darkSquareBottom = Color(0xFF2B3544),
            grainLight = Color(0x1864748B),
            grainDark = Color(0x280F172A),
            lastMoveGlow = Color(0x4DFBBF24),
            lastMoveBorder = Color(0xFFD4AF37),
            selectedGlow = Color(0x7538BDF8),
            coordGold = Color(0xFFFDE68A)
        )
        BoardPalette.SMARAGD -> RoyalBoardThemeColors(
            frameOuter = Color(0xFF071F17),
            frameInner = Color(0xFF10382B),
            goldLight = Color(0xFFFDE68A),
            goldMid = Color(0xFFD97706),
            goldDeep = Color(0xFF78350F),
            lightSquareTop = if (isDarkTheme) Color(0xFFE5EFE9) else Color(0xFFF3F7EC),
            lightSquareBottom = if (isDarkTheme) Color(0xFFCFDFD6) else Color(0xFFDDE8CF),
            darkSquareTop = Color(0xFF287354),
            darkSquareBottom = Color(0xFF19523A),
            grainLight = Color(0x1419523A),
            grainDark = Color(0x24052E16),
            lastMoveGlow = Color(0x52FACC15),
            lastMoveBorder = Color(0xCCF59E0B),
            selectedGlow = Color(0x7834D399),
            coordGold = Color(0xFFFDE68A)
        )
        BoardPalette.OBSIDIAN -> RoyalBoardThemeColors(
            frameOuter = Color(0xFF070B14),
            frameInner = Color(0xFF131C2E),
            goldLight = Color(0xFFFDE68A),
            goldMid = Color(0xFFC89B3C),
            goldDeep = Color(0xFF6B4E16),
            lightSquareTop = Color(0xFFD8E1EC),
            lightSquareBottom = Color(0xFFBCC9D8),
            darkSquareTop = Color(0xFF334155),
            darkSquareBottom = Color(0xFF1E293B),
            grainLight = Color(0x16334155),
            grainDark = Color(0x28090D16),
            lastMoveGlow = Color(0x4DF59E0B),
            lastMoveBorder = Color(0xCCFBBF24),
            selectedGlow = Color(0x7838BDF8),
            coordGold = Color(0xFFFDE68A)
        )
    }
}

@Composable
fun EvaluationBar(
    evalWhiteCp: Int,
    mateWhite: Int?,
    flipped: Boolean,
    modifier: Modifier = Modifier
) {
    val whiteFractionTarget = when {
        mateWhite != null && mateWhite > 0 -> 0.98f
        mateWhite != null && mateWhite < 0 -> 0.02f
        evalWhiteCp >= 890_000 -> 0.98f
        evalWhiteCp <= -890_000 -> 0.02f
        else -> {
            val clamped = evalWhiteCp.coerceIn(-1200, 1200) / 1200f
            (0.5f + 0.46f * clamped).coerceIn(0.04f, 0.96f)
        }
    }

    val animatedWhite by animateFloatAsState(
        targetValue = whiteFractionTarget,
        animationSpec = tween(durationMillis = 380)
    )

    val topIsBlack = !flipped
    val topFraction = if (topIsBlack) (1f - animatedWhite) else animatedWhite
    val fullLabel = formatEvalLabel(evalWhiteCp, mateWhite)
    val compactLabel = if (fullLabel.length > 4 && '.' in fullLabel) {
        fullLabel.substringBefore('.')
    } else {
        fullLabel
    }
    val whiteAdvantage = (mateWhite != null && mateWhite > 0) || (mateWhite == null && evalWhiteCp >= 0)

    Box(
        modifier = modifier
            .shadow(4.dp, RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
            .border(
                width = 1.2.dp,
                brush = Brush.verticalGradient(
                    listOf(Color(0xFFFDE68A), Color(0xFFB45309), Color(0xFFF59E0B))
                ),
                shape = RoundedCornerShape(10.dp)
            )
            .background(if (topIsBlack) Color(0xFFFBF6EC) else Color(0xFF172030))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(topFraction.coerceIn(0.02f, 0.98f))
                    .background(if (topIsBlack) Color(0xFF172030) else Color(0xFFFBF6EC))
            )
        }

        Text(
            text = compactLabel,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.ExtraBold,
            softWrap = false,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            color = if (whiteAdvantage) Color(0xFF1E140A) else Color(0xFFFDE68A),
            modifier = Modifier
                .align(
                    if ((whiteAdvantage && !flipped) || (!whiteAdvantage && flipped)) {
                        Alignment.BottomCenter
                    } else {
                        Alignment.TopCenter
                    }
                )
                .padding(vertical = 4.dp)
        )
    }
}

@Composable
fun HorizontalEvaluationBar(
    evalWhiteCp: Int,
    mateWhite: Int?,
    flipped: Boolean,
    modifier: Modifier = Modifier
) {
    val whiteFractionTarget = when {
        mateWhite != null && mateWhite > 0 -> 0.98f
        mateWhite != null && mateWhite < 0 -> 0.02f
        evalWhiteCp >= 890_000 -> 0.98f
        evalWhiteCp <= -890_000 -> 0.02f
        else -> {
            val clamped = evalWhiteCp.coerceIn(-1200, 1200) / 1200f
            (0.5f + 0.46f * clamped).coerceIn(0.04f, 0.96f)
        }
    }

    val animatedWhite by animateFloatAsState(
        targetValue = whiteFractionTarget,
        animationSpec = tween(durationMillis = 380)
    )

    val leftIsWhite = !flipped
    val leftFraction = if (leftIsWhite) animatedWhite else (1f - animatedWhite)
    val evalText = formatEvalLabel(evalWhiteCp, mateWhite)
    val whiteAdvantage = (mateWhite != null && mateWhite > 0) || (mateWhite == null && evalWhiteCp >= 0)
    val labelOnLeft = (whiteAdvantage && leftIsWhite) || (!whiteAdvantage && !leftIsWhite)

    Box(
        modifier = modifier
            .shadow(2.dp, RoundedCornerShape(8.dp))
            .clip(RoundedCornerShape(8.dp))
            .border(
                width = 1.dp,
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFFFDE68A), Color(0xFFB45309), Color(0xFFF59E0B))
                ),
                shape = RoundedCornerShape(8.dp)
            )
            .background(if (leftIsWhite) Color(0xFF172030) else Color(0xFFFBF6EC))
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(leftFraction.coerceIn(0.02f, 0.98f))
                    .background(if (leftIsWhite) Color(0xFFFBF6EC) else Color(0xFF172030))
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .width(1.5.dp)
                .fillMaxHeight()
                .background(Color(0x88D97706))
        )

        Text(
            text = evalText,
            fontSize = 10.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            softWrap = false,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            color = if (whiteAdvantage) Color(0xFF1E140A) else Color(0xFFFDE68A),
            modifier = Modifier
                .align(if (labelOnLeft) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = 7.dp)
        )
    }
}

@Composable
fun SinglePieceIcon(
    pieceType: PieceType,
    pieceColor: PieceColor,
    pieceStyle: PieceVisualStyle = PieceVisualStyle.ROYAL_3D,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val side = size.minDimension
        val signedPiece = pieceType.code * pieceColor.sign
        val left = (size.width - side) / 2f
        val top = (size.height - side) / 2f
        if (pieceStyle == PieceVisualStyle.ROYAL_3D) {
            drawRoyal3DPiece(
                piece = signedPiece,
                left = left,
                top = top,
                cellSize = side,
                drawBoardShadow = false
            )
        } else {
            drawClassic2DPiece(
                piece = signedPiece,
                left = left,
                top = top,
                cellSize = side
            )
        }
    }
}

@Composable
fun InteractiveChessBoard(
    state: ChessGameState,
    flipped: Boolean,
    palette: BoardPalette,
    pieceStyle: PieceVisualStyle,
    isDarkTheme: Boolean,
    selectedSquare: Int,
    legalTargetsForSelected: List<ChessMove>,
    lastMove: ChessMove?,
    hintMove: ChessMove?,
    onSquareTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = resolveRoyalBoardColors(palette, isDarkTheme)
    val textMeasurer = rememberTextMeasurer()
    val currentOnSquareTap by rememberUpdatedState(onSquareTap)
    val currentFlipped by rememberUpdatedState(flipped)

    val inCheckKingSq = if (ChessRules.isInCheck(state)) {
        ChessRules.findKingSquare(state.board, state.sideToMove)
    } else {
        -1
    }

    val boardCornerShape = RoundedCornerShape(12.dp)

    Box(
        modifier = modifier
            .shadow(if (isDarkTheme) 10.dp else 6.dp, boardCornerShape)
            .clip(boardCornerShape)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val total = minOf(size.width, size.height).toFloat()
                        if (total <= 0f) return@detectTapGestures
                        val frame = total * BOARD_FRAME_RATIO
                        val playArea = total - frame * 2f
                        if (playArea <= 0f) return@detectTapGestures
                        val relX = offset.x - frame
                        val relY = offset.y - frame
                        if (relX < 0f || relY < 0f || relX >= playArea || relY >= playArea) {
                            return@detectTapGestures
                        }
                        val cell = playArea / 8f
                        val col = (relX / cell).toInt().coerceIn(0, 7)
                        val row = (relY / cell).toInt().coerceIn(0, 7)
                        val isFlippedNow = currentFlipped
                        val file = if (isFlippedNow) 7 - col else col
                        val rank = if (isFlippedNow) row else 7 - row
                        currentOnSquareTap(ChessSquare.of(file, rank))
                    }
                }
        ) {
            val total = size.minDimension
            val frame = total * BOARD_FRAME_RATIO
            val playSize = total - frame * 2f
            val cell = playSize / 8f
            val legalMap = legalTargetsForSelected.associateBy { it.to }

            // 1. Subtilni kralovsky ram sachovnice (presny ctverec 1:1)
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(colors.frameInner, colors.frameOuter, colors.frameInner, colors.frameOuter),
                    start = Offset.Zero,
                    end = Offset(total, total)
                ),
                topLeft = Offset.Zero,
                size = Size(total, total)
            )

            // Vnejsi zlaty lem ramu presne licujici se zaoblenim 12.dp
            val outerGoldBrush = Brush.linearGradient(
                colors = listOf(colors.goldLight, colors.goldMid, colors.goldDeep, colors.goldLight),
                start = Offset.Zero,
                end = Offset(total, total)
            )
            val cornerPx = 12.dp.toPx()
            val outerStroke = (total * 0.0065f).coerceAtLeast(1.6f)
            drawRoundRect(
                brush = outerGoldBrush,
                topLeft = Offset(outerStroke / 2f, outerStroke / 2f),
                size = Size(total - outerStroke, total - outerStroke),
                cornerRadius = CornerRadius((cornerPx - outerStroke / 2f).coerceAtLeast(2f)),
                style = Stroke(width = outerStroke)
            )

            // Vnitrni zlata intarzie kolem hraci plochy 8x8
            val inlayPad = frame * 0.14f
            drawRect(
                brush = outerGoldBrush,
                topLeft = Offset(frame - inlayPad, frame - inlayPad),
                size = Size(playSize + inlayPad * 2f, playSize + inlayPad * 2f),
                style = Stroke(width = (total * 0.0045f).coerceAtLeast(1.2f))
            )

            // 4 zlate rohove medailonky na ramu
            val cornerCenters = arrayOf(
                Offset(frame * 0.5f, frame * 0.5f),
                Offset(total - frame * 0.5f, frame * 0.5f),
                Offset(frame * 0.5f, total - frame * 0.5f),
                Offset(total - frame * 0.5f, total - frame * 0.5f)
            )
            for (cc in cornerCenters) {
                drawCircle(color = colors.goldDeep, radius = frame * 0.15f, center = cc)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(colors.goldLight, colors.goldMid, colors.goldDeep),
                        center = Offset(cc.x - frame * 0.04f, cc.y - frame * 0.04f),
                        radius = (frame * 0.17f).coerceAtLeast(1f)
                    ),
                    radius = frame * 0.12f,
                    center = cc
                )
            }

            // Gravirovane zlate souradnice A-H a 1-8 primo v ramu
            val coordStyle = TextStyle(
                fontSize = (frame * 0.52f).toSp(),
                fontWeight = FontWeight.ExtraBold,
                color = colors.coordGold
            )
            for (idx in 0..7) {
                val file = if (flipped) 7 - idx else idx
                val rank = if (flipped) idx else 7 - idx
                val fileLabel = ('A'.code + file).toChar().toString()
                val rankLabel = ('1'.code + rank).toChar().toString()

                val fRes = textMeasurer.measure(fileLabel, style = coordStyle)
                val cx = frame + (idx + 0.5f) * cell
                drawText(
                    fRes,
                    topLeft = Offset(cx - fRes.size.width / 2f, (frame - inlayPad - fRes.size.height) / 2f)
                )
                drawText(
                    fRes,
                    topLeft = Offset(cx - fRes.size.width / 2f, total - frame + inlayPad + (frame - inlayPad - fRes.size.height) / 2f)
                )

                val rRes = textMeasurer.measure(rankLabel, style = coordStyle)
                val cy = frame + (idx + 0.5f) * cell
                drawText(
                    rRes,
                    topLeft = Offset((frame - inlayPad - rRes.size.width) / 2f, cy - rRes.size.height / 2f)
                )
                drawText(
                    rRes,
                    topLeft = Offset(total - frame + inlayPad + (frame - inlayPad - rRes.size.width) / 2f, cy - rRes.size.height / 2f)
                )
            }

            // 2. Samotna ctvercova policka 8x8 s uslechtilou kresbou dreva / mramoru
            for (row in 0..7) {
                for (col in 0..7) {
                    val file = if (flipped) 7 - col else col
                    val rank = if (flipped) row else 7 - row
                    val sq = ChessSquare.of(file, rank)
                    val isLight = ((file + rank) and 1) == 1
                    val left = frame + col * cell
                    val top = frame + row * cell

                    drawRect(
                        brush = Brush.linearGradient(
                            colors = if (isLight) {
                                listOf(colors.lightSquareTop, colors.lightSquareBottom)
                            } else {
                                listOf(colors.darkSquareTop, colors.darkSquareBottom)
                            },
                            start = Offset(left, top),
                            end = Offset(left + cell, top + cell)
                        ),
                        topLeft = Offset(left, top),
                        size = Size(cell, cell)
                    )

                    val grainColor = if (isLight) colors.grainLight else colors.grainDark
                    val seedShift = ((sq * 7 + 3) % 5) * 0.04f
                    drawLine(
                        color = grainColor,
                        start = Offset(left + cell * 0.08f, top + cell * (0.26f + seedShift)),
                        end = Offset(left + cell * 0.92f, top + cell * (0.20f + seedShift)),
                        strokeWidth = (cell * 0.025f).coerceAtLeast(0.8f),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = grainColor,
                        start = Offset(left + cell * 0.12f, top + cell * (0.68f - seedShift)),
                        end = Offset(left + cell * 0.88f, top + cell * (0.74f - seedShift)),
                        strokeWidth = (cell * 0.022f).coerceAtLeast(0.8f),
                        cap = StrokeCap.Round
                    )

                    if (lastMove != null && (sq == lastMove.from || sq == lastMove.to)) {
                        drawRect(
                            color = colors.lastMoveGlow,
                            topLeft = Offset(left, top),
                            size = Size(cell, cell)
                        )
                        drawRect(
                            color = colors.lastMoveBorder,
                            topLeft = Offset(left + cell * 0.03f, top + cell * 0.03f),
                            size = Size(cell * 0.94f, cell * 0.94f),
                            style = Stroke(width = (cell * 0.045f).coerceAtLeast(1.2f))
                        )
                    }

                    if (sq == selectedSquare) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xAAFDE68A), colors.selectedGlow, Color(0x33D97706)),
                                center = Offset(left + cell / 2f, top + cell / 2f),
                                radius = (cell * 0.72f).coerceAtLeast(1f)
                            ),
                            topLeft = Offset(left, top),
                            size = Size(cell, cell)
                        )
                        drawRect(
                            color = colors.goldLight,
                            topLeft = Offset(left + cell * 0.035f, top + cell * 0.035f),
                            size = Size(cell * 0.93f, cell * 0.93f),
                            style = Stroke(width = (cell * 0.055f).coerceAtLeast(1.5f))
                        )
                    }

                    if (sq == inCheckKingSq) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xEEEF4444), Color(0x88B91C1C), Color.Transparent),
                                center = Offset(left + cell / 2f, top + cell / 2f),
                                radius = (cell * 0.76f).coerceAtLeast(1f)
                            ),
                            topLeft = Offset(left, top),
                            size = Size(cell, cell)
                        )
                    }
                }
            }

            // Vnitrni stin zapustene desky pod ramem
            val shadowDepth = cell * 0.12f
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0x44000000), Color.Transparent),
                    startY = frame,
                    endY = frame + shadowDepth
                ),
                topLeft = Offset(frame, frame),
                size = Size(playSize, shadowDepth)
            )
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color(0x34000000), Color.Transparent),
                    startX = frame,
                    endX = frame + shadowDepth
                ),
                topLeft = Offset(frame, frame),
                size = Size(shadowDepth, playSize)
            )

            // 3. Vykresleni samotnych figur
            for (row in 0..7) {
                for (col in 0..7) {
                    val file = if (flipped) 7 - col else col
                    val rank = if (flipped) row else 7 - row
                    val sq = ChessSquare.of(file, rank)
                    val left = frame + col * cell
                    val top = frame + row * cell
                    val piece = state.board[sq]

                    if (piece != 0) {
                        if (pieceStyle == PieceVisualStyle.ROYAL_3D) {
                            drawRoyal3DPiece(
                                piece = piece,
                                left = left,
                                top = top,
                                cellSize = cell,
                                drawBoardShadow = true
                            )
                        } else {
                            drawClassic2DPiece(
                                piece = piece,
                                left = left,
                                top = top,
                                cellSize = cell
                            )
                        }
                    }

                    val legalMoveHere = legalMap[sq]
                    if (legalMoveHere != null) {
                        val isCapture = piece != 0 || legalMoveHere.isEnPassant
                        val center = Offset(left + cell / 2f, top + cell / 2f)
                        if (isCapture) {
                            drawCircle(
                                color = Color(0xAA000000),
                                radius = cell * 0.43f,
                                center = center,
                                style = Stroke(width = cell * 0.095f)
                            )
                            drawCircle(
                                brush = Brush.linearGradient(
                                    colors = listOf(Color(0xFFFDE68A), Color(0xFF10B981), Color(0xFFF59E0B)),
                                    start = Offset(left, top),
                                    end = Offset(left + cell, top + cell)
                                ),
                                radius = cell * 0.43f,
                                center = center,
                                style = Stroke(width = cell * 0.065f)
                            )
                        } else {
                            drawCircle(
                                color = Color(0x55000000),
                                radius = cell * 0.17f,
                                center = Offset(center.x + cell * 0.02f, center.y + cell * 0.03f)
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color(0xFFFEF08A), Color(0xFFD97706), Color(0xFF78350F)),
                                    center = Offset(center.x - cell * 0.04f, center.y - cell * 0.04f),
                                    radius = (cell * 0.19f).coerceAtLeast(1f)
                                ),
                                radius = cell * 0.155f,
                                center = center
                            )
                        }
                    }
                }
            }

            // 4. Kralovska sipka napovedy
            if (hintMove != null) {
                drawRoyalHintArrow(
                    move = hintMove,
                    flipped = flipped,
                    frameOffset = frame,
                    cellSize = cell
                )
            }
        }
    }
}

private fun DrawScope.drawRoyalHintArrow(
    move: ChessMove,
    flipped: Boolean,
    frameOffset: Float,
    cellSize: Float
) {
    fun centerOf(sq: Int): Offset {
        val f = ChessSquare.fileOf(sq)
        val r = ChessSquare.rankOf(sq)
        val col = if (flipped) 7 - f else f
        val row = if (flipped) r else 7 - r
        return Offset(
            frameOffset + (col + 0.5f) * cellSize,
            frameOffset + (row + 0.5f) * cellSize
        )
    }

    val start = centerOf(move.from)
    val end = centerOf(move.to)
    val angle = atan2(end.y - start.y, end.x - start.x)
    val headLen = cellSize * 0.38f
    val lineEnd = Offset(
        end.x - cos(angle) * (headLen * 0.55f),
        end.y - sin(angle) * (headLen * 0.55f)
    )

    val shadowShift = Offset(cellSize * 0.03f, cellSize * 0.04f)
    drawLine(
        color = Color(0x77000000),
        start = start + shadowShift,
        end = lineEnd + shadowShift,
        strokeWidth = cellSize * 0.15f,
        cap = StrokeCap.Round
    )

    val arrowBrush = Brush.linearGradient(
        colors = listOf(Color(0xFFFDE68A), Color(0xFFF59E0B), Color(0xFF10B981)),
        start = start,
        end = end
    )
    drawLine(
        brush = arrowBrush,
        start = start,
        end = lineEnd,
        strokeWidth = cellSize * 0.135f,
        cap = StrokeCap.Round
    )

    val wingAngle = (PI / 6.0).toFloat()
    val headPath = Path().apply {
        moveTo(end.x, end.y)
        lineTo(
            end.x - headLen * cos(angle - wingAngle),
            end.y - headLen * sin(angle - wingAngle)
        )
        lineTo(
            end.x - headLen * cos(angle + wingAngle),
            end.y - headLen * sin(angle + wingAngle)
        )
        close()
    }
    drawPath(path = headPath, color = Color(0xFF10B981))
    drawPath(
        path = headPath,
        color = Color(0xFFFDE68A),
        style = Stroke(width = (cellSize * 0.03f).coerceAtLeast(1f), join = StrokeJoin.Round)
    )
}

fun DrawScope.drawRoyal3DPiece(
    piece: Int,
    left: Float,
    top: Float,
    cellSize: Float,
    drawBoardShadow: Boolean = true
) {
    val isWhite = piece > 0
    val absCode = abs(piece)

    fun px(nx: Float): Float = left + nx * cellSize
    fun py(ny: Float): Float = top + ny * cellSize

    val cylinderBrush = if (isWhite) {
        Brush.linearGradient(
            colorStops = arrayOf(
                0.00f to Color(0xFFD6CFC2),
                0.24f to Color(0xFFFFFFFF),
                0.52f to Color(0xFFF7EFE1),
                0.80f to Color(0xFFC7B69C),
                1.00f to Color(0xFF917F65)
            ),
            start = Offset(px(0.18f), py(0.5f)),
            end = Offset(px(0.82f), py(0.5f))
        )
    } else {
        Brush.linearGradient(
            colorStops = arrayOf(
                0.00f to Color(0xFF3E4C5E),
                0.22f to Color(0xFF64748B),
                0.48f to Color(0xFF1E293B),
                0.78f to Color(0xFF090D16),
                1.00f to Color(0xFF273449)
            ),
            start = Offset(px(0.18f), py(0.5f)),
            end = Offset(px(0.82f), py(0.5f))
        )
    }

    val goldBrush = Brush.linearGradient(
        colorStops = arrayOf(
            0.00f to Color(0xFF92400E),
            0.30f to Color(0xFFFEF08A),
            0.62f to Color(0xFFF59E0B),
            1.00f to Color(0xFF78350F)
        ),
        start = Offset(px(0.20f), py(0.5f)),
        end = Offset(px(0.80f), py(0.5f))
    )

    val contourColor = if (isWhite) Color(0xFF2B2118) else Color(0xCC05080F)
    val rimLightColor = if (isWhite) Color(0xAAFFFFFF) else Color(0x66FDE68A)
    val strokeW = (cellSize * 0.034f).coerceAtLeast(1.1f)

    if (drawBoardShadow) {
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x66000000), Color(0x28000000), Color.Transparent),
                center = Offset(px(0.57f), py(0.86f)),
                radius = (cellSize * 0.40f).coerceAtLeast(1f)
            ),
            topLeft = Offset(px(0.19f), py(0.76f)),
            size = Size(cellSize * 0.74f, cellSize * 0.19f)
        )
    }

    fun drawPedestal3D(widthFactor: Float = 1.0f) {
        val halfW = 0.31f * widthFactor
        val waistHalfW = 0.22f * widthFactor

        drawOval(
            brush = goldBrush,
            topLeft = Offset(px(0.5f - halfW), py(0.79f)),
            size = Size(cellSize * halfW * 2f, cellSize * 0.125f)
        )
        drawOval(
            color = contourColor,
            topLeft = Offset(px(0.5f - halfW), py(0.79f)),
            size = Size(cellSize * halfW * 2f, cellSize * 0.125f),
            style = Stroke(width = strokeW * 0.85f)
        )

        val torus = Path().apply {
            moveTo(px(0.5f - halfW * 0.94f), py(0.83f))
            cubicTo(
                px(0.5f - halfW * 0.96f), py(0.75f),
                px(0.5f - waistHalfW), py(0.74f),
                px(0.5f - waistHalfW), py(0.70f)
            )
            lineTo(px(0.5f + waistHalfW), py(0.70f))
            cubicTo(
                px(0.5f + waistHalfW), py(0.74f),
                px(0.5f + halfW * 0.96f), py(0.75f),
                px(0.5f + halfW * 0.94f), py(0.83f)
            )
            cubicTo(
                px(0.5f + halfW * 0.55f), py(0.885f),
                px(0.5f - halfW * 0.55f), py(0.885f),
                px(0.5f - halfW * 0.94f), py(0.83f)
            )
            close()
        }
        drawPath(torus, brush = cylinderBrush)
        drawPath(torus, color = contourColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))

        drawOval(
            brush = goldBrush,
            topLeft = Offset(px(0.5f - waistHalfW * 1.05f), py(0.675f)),
            size = Size(cellSize * waistHalfW * 2.1f, cellSize * 0.062f)
        )
    }

    fun drawSphere3D(cxNorm: Float, cyNorm: Float, radiusNorm: Float, isGold: Boolean = false) {
        val r = (cellSize * radiusNorm).coerceAtLeast(1f)
        val center = Offset(px(cxNorm), py(cyNorm))
        val lightFocus = Offset(center.x - r * 0.32f, center.y - r * 0.34f)
        val sphereBrush = when {
            isGold -> Brush.radialGradient(
                colors = listOf(Color(0xFFFFFBEB), Color(0xFFFBBF24), Color(0xFFB45309), Color(0xFF78350F)),
                center = lightFocus,
                radius = (r * 1.45f).coerceAtLeast(1f)
            )
            isWhite -> Brush.radialGradient(
                colors = listOf(Color(0xFFFFFFFF), Color(0xFFF8F2E4), Color(0xFFCBBBA0), Color(0xFF8C7A60)),
                center = lightFocus,
                radius = (r * 1.45f).coerceAtLeast(1f)
            )
            else -> Brush.radialGradient(
                colors = listOf(Color(0xFF94A3B8), Color(0xFF334155), Color(0xFF0F172A), Color(0xFF05080F)),
                center = lightFocus,
                radius = (r * 1.45f).coerceAtLeast(1f)
            )
        }
        drawCircle(brush = sphereBrush, radius = r, center = center)
        drawCircle(color = contourColor, radius = r, center = center, style = Stroke(width = strokeW * 0.85f))
    }

    when (absCode) {
        1 -> {
            drawPedestal3D(widthFactor = 0.86f)
            val stem = Path().apply {
                moveTo(px(0.32f), py(0.70f))
                cubicTo(px(0.36f), py(0.58f), px(0.41f), py(0.50f), px(0.42f), py(0.42f))
                lineTo(px(0.58f), py(0.42f))
                cubicTo(px(0.59f), py(0.50f), px(0.64f), py(0.58f), px(0.68f), py(0.70f))
                cubicTo(px(0.58f), py(0.73f), px(0.42f), py(0.73f), px(0.32f), py(0.70f))
                close()
            }
            drawPath(stem, brush = cylinderBrush)
            drawPath(stem, color = contourColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))

            drawOval(
                brush = goldBrush,
                topLeft = Offset(px(0.38f), py(0.395f)),
                size = Size(cellSize * 0.24f, cellSize * 0.055f)
            )
            drawSphere3D(cxNorm = 0.50f, cyNorm = 0.295f, radiusNorm = 0.135f)
        }

        2 -> {
            drawPedestal3D(widthFactor = 0.96f)
            val mane = Path().apply {
                moveTo(px(0.52f), py(0.18f))
                cubicTo(px(0.68f), py(0.22f), px(0.76f), py(0.38f), px(0.73f), py(0.56f))
                cubicTo(px(0.71f), py(0.63f), px(0.68f), py(0.67f), px(0.66f), py(0.70f))
                lineTo(px(0.56f), py(0.70f))
                cubicTo(px(0.60f), py(0.56f), px(0.60f), py(0.36f), px(0.52f), py(0.18f))
                close()
            }
            drawPath(mane, brush = goldBrush)
            drawPath(mane, color = contourColor, style = Stroke(width = strokeW * 0.85f, join = StrokeJoin.Round))

            val horse = Path().apply {
                moveTo(px(0.30f), py(0.70f))
                cubicTo(px(0.30f), py(0.58f), px(0.36f), py(0.50f), px(0.44f), py(0.44f))
                cubicTo(px(0.37f), py(0.46f), px(0.28f), py(0.47f), px(0.23f), py(0.43f))
                cubicTo(px(0.19f), py(0.39f), px(0.20f), py(0.33f), px(0.26f), py(0.28f))
                cubicTo(px(0.32f), py(0.23f), px(0.38f), py(0.20f), px(0.42f), py(0.18f))
                lineTo(px(0.40f), py(0.11f))
                lineTo(px(0.49f), py(0.16f))
                cubicTo(px(0.58f), py(0.16f), px(0.66f), py(0.25f), px(0.67f), py(0.42f))
                cubicTo(px(0.68f), py(0.54f), px(0.65f), py(0.63f), px(0.67f), py(0.70f))
                cubicTo(px(0.56f), py(0.73f), px(0.41f), py(0.73f), px(0.30f), py(0.70f))
                close()
            }
            drawPath(horse, brush = cylinderBrush)
            drawPath(horse, color = contourColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))

            drawLine(
                color = rimLightColor,
                start = Offset(px(0.42f), py(0.22f)),
                end = Offset(px(0.27f), py(0.35f)),
                strokeWidth = strokeW * 1.15f,
                cap = StrokeCap.Round
            )
            drawCircle(color = Color(0xFF0F172A), radius = cellSize * 0.032f, center = Offset(px(0.39f), py(0.27f)))
            drawCircle(
                color = if (isWhite) Color(0xFFD97706) else Color(0xFF10B981),
                radius = cellSize * 0.018f,
                center = Offset(px(0.388f), py(0.268f))
            )
        }

        3 -> {
            drawPedestal3D(widthFactor = 0.94f)
            val torso = Path().apply {
                moveTo(px(0.32f), py(0.70f))
                cubicTo(px(0.36f), py(0.58f), px(0.40f), py(0.51f), px(0.41f), py(0.46f))
                lineTo(px(0.59f), py(0.46f))
                cubicTo(px(0.60f), py(0.51f), px(0.64f), py(0.58f), px(0.68f), py(0.70f))
                close()
            }
            drawPath(torso, brush = cylinderBrush)
            drawPath(torso, color = contourColor, style = Stroke(width = strokeW))

            drawOval(
                brush = goldBrush,
                topLeft = Offset(px(0.36f), py(0.435f)),
                size = Size(cellSize * 0.28f, cellSize * 0.055f)
            )

            val mitre = Path().apply {
                moveTo(px(0.39f), py(0.45f))
                cubicTo(px(0.31f), py(0.35f), px(0.36f), py(0.22f), px(0.50f), py(0.16f))
                cubicTo(px(0.64f), py(0.22f), px(0.69f), py(0.35f), px(0.61f), py(0.45f))
                cubicTo(px(0.54f), py(0.47f), px(0.46f), py(0.47f), px(0.39f), py(0.45f))
                close()
            }
            drawPath(mitre, brush = cylinderBrush)
            drawPath(mitre, color = contourColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))

            drawLine(
                brush = goldBrush,
                start = Offset(px(0.43f), py(0.36f)),
                end = Offset(px(0.57f), py(0.27f)),
                strokeWidth = strokeW * 1.45f,
                cap = StrokeCap.Round
            )
            drawSphere3D(cxNorm = 0.50f, cyNorm = 0.135f, radiusNorm = 0.048f, isGold = true)
        }

        4 -> {
            drawPedestal3D(widthFactor = 0.98f)
            val tower = Path().apply {
                moveTo(px(0.31f), py(0.70f))
                lineTo(px(0.35f), py(0.34f))
                lineTo(px(0.65f), py(0.34f))
                lineTo(px(0.69f), py(0.70f))
                cubicTo(px(0.58f), py(0.73f), px(0.42f), py(0.73f), px(0.31f), py(0.70f))
                close()
            }
            drawPath(tower, brush = cylinderBrush)
            drawPath(tower, color = contourColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))

            drawOval(
                brush = goldBrush,
                topLeft = Offset(px(0.31f), py(0.315f)),
                size = Size(cellSize * 0.38f, cellSize * 0.055f)
            )
            drawOval(
                color = Color(0xFF0F172A),
                topLeft = Offset(px(0.28f), py(0.16f)),
                size = Size(cellSize * 0.44f, cellSize * 0.085f)
            )

            val battlements = Path().apply {
                moveTo(px(0.27f), py(0.33f))
                lineTo(px(0.27f), py(0.18f))
                lineTo(px(0.37f), py(0.18f))
                lineTo(px(0.37f), py(0.24f))
                lineTo(px(0.44f), py(0.24f))
                lineTo(px(0.44f), py(0.17f))
                lineTo(px(0.56f), py(0.17f))
                lineTo(px(0.56f), py(0.24f))
                lineTo(px(0.63f), py(0.24f))
                lineTo(px(0.63f), py(0.18f))
                lineTo(px(0.73f), py(0.18f))
                lineTo(px(0.73f), py(0.33f))
                cubicTo(px(0.60f), py(0.36f), px(0.40f), py(0.36f), px(0.27f), py(0.33f))
                close()
            }
            drawPath(battlements, brush = cylinderBrush)
            drawPath(battlements, color = contourColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))
        }

        5 -> {
            drawPedestal3D(widthFactor = 1.02f)
            val gown = Path().apply {
                moveTo(px(0.30f), py(0.70f))
                cubicTo(px(0.35f), py(0.56f), px(0.39f), py(0.46f), px(0.37f), py(0.38f))
                lineTo(px(0.63f), py(0.38f))
                cubicTo(px(0.61f), py(0.46f), px(0.65f), py(0.56f), px(0.70f), py(0.70f))
                cubicTo(px(0.58f), py(0.73f), px(0.42f), py(0.73f), px(0.30f), py(0.70f))
                close()
            }
            drawPath(gown, brush = cylinderBrush)
            drawPath(gown, color = contourColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))

            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFDC2626), Color(0xFF7F1D1D)),
                    center = Offset(px(0.46f), py(0.27f)),
                    radius = (cellSize * 0.20f).coerceAtLeast(1f)
                ),
                topLeft = Offset(px(0.30f), py(0.22f)),
                size = Size(cellSize * 0.40f, cellSize * 0.16f)
            )

            val crown = Path().apply {
                moveTo(px(0.33f), py(0.39f))
                lineTo(px(0.20f), py(0.24f))
                lineTo(px(0.35f), py(0.32f))
                lineTo(px(0.36f), py(0.18f))
                lineTo(px(0.45f), py(0.30f))
                lineTo(px(0.50f), py(0.15f))
                lineTo(px(0.55f), py(0.30f))
                lineTo(px(0.64f), py(0.18f))
                lineTo(px(0.65f), py(0.32f))
                lineTo(px(0.80f), py(0.24f))
                lineTo(px(0.67f), py(0.39f))
                cubicTo(px(0.57f), py(0.42f), px(0.43f), py(0.42f), px(0.33f), py(0.39f))
                close()
            }
            drawPath(crown, brush = cylinderBrush)
            drawPath(crown, color = contourColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))

            drawOval(
                brush = goldBrush,
                topLeft = Offset(px(0.33f), py(0.365f)),
                size = Size(cellSize * 0.34f, cellSize * 0.055f)
            )

            val pearls = arrayOf(
                0.20f to 0.225f,
                0.36f to 0.165f,
                0.50f to 0.135f,
                0.64f to 0.165f,
                0.80f to 0.225f
            )
            for ((cx, cy) in pearls) {
                drawSphere3D(cxNorm = cx, cyNorm = cy, radiusNorm = 0.034f, isGold = true)
            }
        }

        6 -> {
            drawPedestal3D(widthFactor = 1.05f)
            val torso = Path().apply {
                moveTo(px(0.29f), py(0.70f))
                cubicTo(px(0.34f), py(0.57f), px(0.38f), py(0.48f), px(0.36f), py(0.41f))
                lineTo(px(0.64f), py(0.41f))
                cubicTo(px(0.62f), py(0.48f), px(0.66f), py(0.57f), px(0.71f), py(0.70f))
                cubicTo(px(0.59f), py(0.73f), px(0.41f), py(0.73f), px(0.29f), py(0.70f))
                close()
            }
            drawPath(torso, brush = cylinderBrush)
            drawPath(torso, color = contourColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))

            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFEF4444), Color(0xFF7F1D1D)),
                    center = Offset(px(0.46f), py(0.28f)),
                    radius = (cellSize * 0.22f).coerceAtLeast(1f)
                ),
                topLeft = Offset(px(0.27f), py(0.23f)),
                size = Size(cellSize * 0.46f, cellSize * 0.17f)
            )

            val imperialCrown = Path().apply {
                moveTo(px(0.34f), py(0.41f))
                cubicTo(px(0.17f), py(0.32f), px(0.24f), py(0.21f), px(0.41f), py(0.25f))
                cubicTo(px(0.45f), py(0.21f), px(0.55f), py(0.21f), px(0.59f), py(0.25f))
                cubicTo(px(0.76f), py(0.21f), px(0.83f), py(0.32f), px(0.66f), py(0.41f))
                cubicTo(px(0.56f), py(0.44f), px(0.44f), py(0.44f), px(0.34f), py(0.41f))
                close()
            }
            drawPath(imperialCrown, brush = cylinderBrush)
            drawPath(imperialCrown, color = contourColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))

            drawOval(
                brush = goldBrush,
                topLeft = Offset(px(0.33f), py(0.385f)),
                size = Size(cellSize * 0.34f, cellSize * 0.062f)
            )

            drawSphere3D(cxNorm = 0.50f, cyNorm = 0.22f, radiusNorm = 0.042f, isGold = true)

            val cross = Path().apply {
                moveTo(px(0.472f), py(0.20f))
                lineTo(px(0.472f), py(0.145f))
                lineTo(px(0.415f), py(0.145f))
                lineTo(px(0.415f), py(0.098f))
                lineTo(px(0.472f), py(0.098f))
                lineTo(px(0.472f), py(0.052f))
                lineTo(px(0.528f), py(0.052f))
                lineTo(px(0.528f), py(0.098f))
                lineTo(px(0.585f), py(0.098f))
                lineTo(px(0.585f), py(0.145f))
                lineTo(px(0.528f), py(0.145f))
                lineTo(px(0.528f), py(0.20f))
                close()
            }
            drawPath(cross, brush = goldBrush)
            drawPath(cross, color = contourColor, style = Stroke(width = strokeW * 0.85f, join = StrokeJoin.Round))
        }
    }
}

fun DrawScope.drawClassic2DPiece(piece: Int, left: Float, top: Float, cellSize: Float) {
    val isWhite = piece > 0
    val absCode = abs(piece)
    val fillBrush = if (isWhite) {
        Brush.linearGradient(
            colors = listOf(Color(0xFFFFFFFF), Color(0xFFF1F5F9), Color(0xFFCBD5E1)),
            start = Offset(left + cellSize * 0.2f, top + cellSize * 0.15f),
            end = Offset(left + cellSize * 0.85f, top + cellSize * 0.9f)
        )
    } else {
        Brush.linearGradient(
            colors = listOf(Color(0xFF334155), Color(0xFF1E293B), Color(0xFF090D16)),
            start = Offset(left + cellSize * 0.2f, top + cellSize * 0.15f),
            end = Offset(left + cellSize * 0.85f, top + cellSize * 0.9f)
        )
    }
    val outlineColor = if (isWhite) Color(0xFF0F172A) else Color(0xFFFDE68A)
    val innerAccent = if (isWhite) Color(0xFF334155) else Color(0xFF94A3B8)
    val strokeW = (cellSize * 0.042f).coerceAtLeast(1.3f)

    fun px(nx: Float): Float = left + nx * cellSize
    fun py(ny: Float): Float = top + ny * cellSize

    when (absCode) {
        1 -> {
            val body = Path().apply {
                moveTo(px(0.24f), py(0.85f))
                lineTo(px(0.76f), py(0.85f))
                cubicTo(px(0.74f), py(0.75f), px(0.65f), py(0.73f), px(0.62f), py(0.71f))
                cubicTo(px(0.58f), py(0.58f), px(0.57f), py(0.52f), px(0.58f), py(0.46f))
                lineTo(px(0.42f), py(0.46f))
                cubicTo(px(0.43f), py(0.52f), px(0.42f), py(0.58f), px(0.38f), py(0.71f))
                cubicTo(px(0.35f), py(0.73f), px(0.26f), py(0.75f), px(0.24f), py(0.85f))
                close()
            }
            drawPath(body, brush = fillBrush)
            drawPath(body, color = outlineColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))
            drawCircle(brush = fillBrush, radius = cellSize * 0.145f, center = Offset(px(0.5f), py(0.33f)))
            drawCircle(color = outlineColor, radius = cellSize * 0.145f, center = Offset(px(0.5f), py(0.33f)), style = Stroke(width = strokeW))
        }

        2 -> {
            val knight = Path().apply {
                moveTo(px(0.22f), py(0.86f))
                lineTo(px(0.78f), py(0.86f))
                lineTo(px(0.74f), py(0.75f))
                cubicTo(px(0.76f), py(0.55f), px(0.73f), py(0.40f), px(0.66f), py(0.30f))
                cubicTo(px(0.60f), py(0.22f), px(0.53f), py(0.21f), px(0.47f), py(0.22f))
                lineTo(px(0.40f), py(0.15f))
                lineTo(px(0.38f), py(0.26f))
                cubicTo(px(0.28f), py(0.32f), px(0.23f), py(0.40f), px(0.21f), py(0.46f))
                cubicTo(px(0.20f), py(0.52f), px(0.23f), py(0.54f), px(0.28f), py(0.53f))
                cubicTo(px(0.35f), py(0.52f), px(0.40f), py(0.49f), px(0.44f), py(0.46f))
                cubicTo(px(0.36f), py(0.57f), px(0.30f), py(0.66f), px(0.26f), py(0.75f))
                close()
            }
            drawPath(knight, brush = fillBrush)
            drawPath(knight, color = outlineColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))
            drawCircle(color = innerAccent, radius = cellSize * 0.032f, center = Offset(px(0.37f), py(0.35f)))
        }

        3 -> {
            val bishop = Path().apply {
                moveTo(px(0.22f), py(0.86f))
                lineTo(px(0.78f), py(0.86f))
                cubicTo(px(0.74f), py(0.77f), px(0.67f), py(0.74f), px(0.62f), py(0.72f))
                cubicTo(px(0.68f), py(0.54f), px(0.65f), py(0.42f), px(0.58f), py(0.32f))
                cubicTo(px(0.53f), py(0.24f), px(0.47f), py(0.24f), px(0.42f), py(0.32f))
                cubicTo(px(0.35f), py(0.42f), px(0.32f), py(0.54f), px(0.38f), py(0.72f))
                cubicTo(px(0.33f), py(0.74f), px(0.26f), py(0.77f), px(0.22f), py(0.86f))
                close()
            }
            drawPath(bishop, brush = fillBrush)
            drawPath(bishop, color = outlineColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))
            drawCircle(brush = fillBrush, radius = cellSize * 0.055f, center = Offset(px(0.5f), py(0.19f)))
            drawCircle(color = outlineColor, radius = cellSize * 0.055f, center = Offset(px(0.5f), py(0.19f)), style = Stroke(width = strokeW))
            drawLine(color = innerAccent, start = Offset(px(0.43f), py(0.48f)), end = Offset(px(0.57f), py(0.38f)), strokeWidth = strokeW, cap = StrokeCap.Round)
        }

        4 -> {
            val rook = Path().apply {
                moveTo(px(0.21f), py(0.86f))
                lineTo(px(0.79f), py(0.86f))
                lineTo(px(0.74f), py(0.74f))
                lineTo(px(0.66f), py(0.70f))
                lineTo(px(0.65f), py(0.38f))
                lineTo(px(0.73f), py(0.33f))
                lineTo(px(0.73f), py(0.20f))
                lineTo(px(0.62f), py(0.20f))
                lineTo(px(0.62f), py(0.27f))
                lineTo(px(0.55f), py(0.27f))
                lineTo(px(0.55f), py(0.20f))
                lineTo(px(0.45f), py(0.20f))
                lineTo(px(0.45f), py(0.27f))
                lineTo(px(0.38f), py(0.27f))
                lineTo(px(0.38f), py(0.20f))
                lineTo(px(0.27f), py(0.20f))
                lineTo(px(0.27f), py(0.33f))
                lineTo(px(0.35f), py(0.38f))
                lineTo(px(0.34f), py(0.70f))
                lineTo(px(0.26f), py(0.74f))
                close()
            }
            drawPath(rook, brush = fillBrush)
            drawPath(rook, color = outlineColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))
        }

        5 -> {
            val queen = Path().apply {
                moveTo(px(0.21f), py(0.86f))
                lineTo(px(0.79f), py(0.86f))
                lineTo(px(0.74f), py(0.72f))
                lineTo(px(0.83f), py(0.31f))
                lineTo(px(0.65f), py(0.50f))
                lineTo(px(0.61f), py(0.25f))
                lineTo(px(0.50f), py(0.46f))
                lineTo(px(0.39f), py(0.25f))
                lineTo(px(0.35f), py(0.50f))
                lineTo(px(0.17f), py(0.31f))
                lineTo(px(0.26f), py(0.72f))
                close()
            }
            drawPath(queen, brush = fillBrush)
            drawPath(queen, color = outlineColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))
            val tips = arrayOf(Offset(px(0.17f), py(0.28f)), Offset(px(0.39f), py(0.22f)), Offset(px(0.61f), py(0.22f)), Offset(px(0.83f), py(0.28f)))
            for (pt in tips) {
                drawCircle(brush = fillBrush, radius = cellSize * 0.042f, center = pt)
                drawCircle(color = outlineColor, radius = cellSize * 0.042f, center = pt, style = Stroke(width = strokeW * 0.85f))
            }
        }

        6 -> {
            drawLine(color = outlineColor, start = Offset(px(0.50f), py(0.11f)), end = Offset(px(0.50f), py(0.27f)), strokeWidth = strokeW * 1.35f, cap = StrokeCap.Round)
            drawLine(color = outlineColor, start = Offset(px(0.42f), py(0.17f)), end = Offset(px(0.58f), py(0.17f)), strokeWidth = strokeW * 1.35f, cap = StrokeCap.Round)
            val king = Path().apply {
                moveTo(px(0.21f), py(0.86f))
                lineTo(px(0.79f), py(0.86f))
                lineTo(px(0.74f), py(0.72f))
                cubicTo(px(0.84f), py(0.52f), px(0.80f), py(0.39f), px(0.71f), py(0.33f))
                cubicTo(px(0.62f), py(0.28f), px(0.55f), py(0.31f), px(0.50f), py(0.37f))
                cubicTo(px(0.45f), py(0.31f), px(0.38f), py(0.28f), px(0.29f), py(0.33f))
                cubicTo(px(0.20f), py(0.39f), px(0.16f), py(0.52f), px(0.26f), py(0.72f))
                close()
            }
            drawPath(king, brush = fillBrush)
            drawPath(king, color = outlineColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))
            drawRoundRect(color = innerAccent, topLeft = Offset(px(0.28f), py(0.74f)), size = Size(cellSize * 0.44f, cellSize * 0.05f), cornerRadius = CornerRadius(cellSize * 0.02f))
        }
    }
}
