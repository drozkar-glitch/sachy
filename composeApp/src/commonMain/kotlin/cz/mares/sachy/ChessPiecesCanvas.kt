package cz.mares.sachy

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class BoardThemeColors(
    val lightSquare: Color,
    val darkSquare: Color,
    val lastMoveHighlight: Color,
    val selectedHighlight: Color,
    val coordOnLight: Color,
    val coordOnDark: Color,
    val borderColor: Color
)

fun resolveBoardColors(palette: BoardPalette, isDarkTheme: Boolean): BoardThemeColors {
    return when (palette) {
        BoardPalette.SMARAGD -> BoardThemeColors(
            lightSquare = if (isDarkTheme) Color(0xFFDCE6DF) else Color(0xFFEEEED2),
            darkSquare = if (isDarkTheme) Color(0xFF2E7D5B) else Color(0xFF4E8C62),
            lastMoveHighlight = Color(0x66FACC15),
            selectedHighlight = Color(0x8838BDF8),
            coordOnLight = Color(0xFF2B593F),
            coordOnDark = Color(0xFFEAF4EE),
            borderColor = if (isDarkTheme) Color(0xFF1E293B) else Color(0xFF334155)
        )
        BoardPalette.DREVO -> BoardThemeColors(
            lightSquare = Color(0xFFF0D9B5),
            darkSquare = Color(0xFFB58863),
            lastMoveHighlight = Color(0x66FDE047),
            selectedHighlight = Color(0x8010B981),
            coordOnLight = Color(0xFF8C5E3C),
            coordOnDark = Color(0xFFFDF3E7),
            borderColor = Color(0xFF5C3D28)
        )
        BoardPalette.BRIDLICE -> BoardThemeColors(
            lightSquare = Color(0xFFCBD5E1),
            darkSquare = Color(0xFF475569),
            lastMoveHighlight = Color(0x6638BDF8),
            selectedHighlight = Color(0x8010B981),
            coordOnLight = Color(0xFF334155),
            coordOnDark = Color(0xFFE2E8F0),
            borderColor = Color(0xFF0F172A)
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
    val labelText = formatEvalLabel(evalWhiteCp, mateWhite)
    val whiteAdvantage = (mateWhite != null && mateWhite > 0) || (mateWhite == null && evalWhiteCp >= 0)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            .background(if (topIsBlack) Color(0xFFF8FAFC) else Color(0xFF1E293B))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(topFraction.coerceIn(0.02f, 0.98f))
                    .background(if (topIsBlack) Color(0xFF1E293B) else Color(0xFFF8FAFC))
            )
        }

        Text(
            text = labelText,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            color = if (whiteAdvantage) Color(0xFF0F172A) else Color(0xFFF8FAFC),
            modifier = Modifier
                .align(
                    if ((whiteAdvantage && !flipped) || (!whiteAdvantage && flipped)) {
                        Alignment.BottomCenter
                    } else {
                        Alignment.TopCenter
                    }
                )
                .padding(vertical = 3.dp, horizontal = 1.dp)
        )
    }
}

@Composable
fun SinglePieceIcon(
    pieceType: PieceType,
    pieceColor: PieceColor,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val side = size.minDimension
        drawStauntonPiece(
            piece = pieceType.code * pieceColor.sign,
            left = (size.width - side) / 2f,
            top = (size.height - side) / 2f,
            cellSize = side
        )
    }
}

@Composable
fun InteractiveChessBoard(
    state: ChessGameState,
    flipped: Boolean,
    palette: BoardPalette,
    isDarkTheme: Boolean,
    selectedSquare: Int,
    legalTargetsForSelected: List<ChessMove>,
    lastMove: ChessMove?,
    hintMove: ChessMove?,
    onSquareTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = resolveBoardColors(palette, isDarkTheme)
    val textMeasurer = rememberTextMeasurer()
    val inCheckKingSq = if (ChessRules.isInCheck(state)) {
        ChessRules.findKingSquare(state.board, state.sideToMove)
    } else {
        -1
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .border(2.dp, colors.borderColor, RoundedCornerShape(14.dp))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(flipped) {
                    detectTapGestures { offset ->
                        val cellW = size.width / 8f
                        val cellH = size.height / 8f
                        if (cellW <= 0f || cellH <= 0f) return@detectTapGestures
                        val col = (offset.x / cellW).toInt().coerceIn(0, 7)
                        val row = (offset.y / cellH).toInt().coerceIn(0, 7)
                        val file = if (flipped) 7 - col else col
                        val rank = if (flipped) row else 7 - row
                        onSquareTap(ChessSquare.of(file, rank))
                    }
                }
        ) {
            val cell = size.minDimension / 8f
            val legalSet = legalTargetsForSelected.associateBy { it.to }

            for (row in 0..7) {
                for (col in 0..7) {
                    val file = if (flipped) 7 - col else col
                    val rank = if (flipped) row else 7 - row
                    val sq = ChessSquare.of(file, rank)
                    val isLight = ((file + rank) and 1) == 1
                    val left = col * cell
                    val top = row * cell

                    drawRect(
                        color = if (isLight) colors.lightSquare else colors.darkSquare,
                        topLeft = Offset(left, top),
                        size = Size(cell, cell)
                    )

                    if (lastMove != null && (sq == lastMove.from || sq == lastMove.to)) {
                        drawRect(
                            color = colors.lastMoveHighlight,
                            topLeft = Offset(left, top),
                            size = Size(cell, cell)
                        )
                    }

                    if (sq == selectedSquare) {
                        drawRect(
                            color = colors.selectedHighlight,
                            topLeft = Offset(left, top),
                            size = Size(cell, cell)
                        )
                    }

                    if (sq == inCheckKingSq) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xCCEF4444), Color(0x55DC2626), Color.Transparent),
                                center = Offset(left + cell / 2f, top + cell / 2f),
                                radius = cell * 0.72f
                            ),
                            topLeft = Offset(left, top),
                            size = Size(cell, cell)
                        )
                    }

                    // Popisky rad a sloupcu na okrajich
                    if (col == 0) {
                        val rankChar = ('1'.code + rank).toChar().toString()
                        val res = textMeasurer.measure(
                            text = rankChar,
                            style = TextStyle(
                                fontSize = (cell * 0.21f).toSp(),
                                fontWeight = FontWeight.Bold,
                                color = if (isLight) colors.coordOnLight else colors.coordOnDark
                            )
                        )
                        drawText(res, topLeft = Offset(left + cell * 0.06f, top + cell * 0.04f))
                    }
                    if (row == 7) {
                        val fileChar = ('a'.code + file).toChar().toString()
                        val res = textMeasurer.measure(
                            text = fileChar,
                            style = TextStyle(
                                fontSize = (cell * 0.21f).toSp(),
                                fontWeight = FontWeight.Bold,
                                color = if (isLight) colors.coordOnLight else colors.coordOnDark
                            )
                        )
                        drawText(
                            res,
                            topLeft = Offset(
                                left + cell - res.size.width - cell * 0.06f,
                                top + cell - res.size.height - cell * 0.03f
                            )
                        )
                    }

                    val piece = state.board[sq]
                    if (piece != 0) {
                        drawStauntonPiece(piece = piece, left = left, top = top, cellSize = cell)
                    }

                    val legalMoveHere = legalSet[sq]
                    if (legalMoveHere != null) {
                        val isCapture = piece != 0 || legalMoveHere.isEnPassant
                        val center = Offset(left + cell / 2f, top + cell / 2f)
                        if (isCapture) {
                            drawCircle(
                                color = Color(0xAA0F172A),
                                radius = cell * 0.42f,
                                center = center,
                                style = Stroke(width = cell * 0.085f)
                            )
                            drawCircle(
                                color = Color(0xCC10B981),
                                radius = cell * 0.42f,
                                center = center,
                                style = Stroke(width = cell * 0.055f)
                            )
                        } else {
                            drawCircle(
                                color = Color(0x880F172A),
                                radius = cell * 0.16f,
                                center = center
                            )
                        }
                    }
                }
            }

            // Sipka trenerske napovedy / Cloud analyzy
            if (hintMove != null) {
                drawMoveArrow(move = hintMove, flipped = flipped, cellSize = cell)
            }
        }
    }
}

private fun DrawScope.drawMoveArrow(move: ChessMove, flipped: Boolean, cellSize: Float) {
    fun centerOf(sq: Int): Offset {
        val f = ChessSquare.fileOf(sq)
        val r = ChessSquare.rankOf(sq)
        val col = if (flipped) 7 - f else f
        val row = if (flipped) r else 7 - r
        return Offset((col + 0.5f) * cellSize, (row + 0.5f) * cellSize)
    }

    val start = centerOf(move.from)
    val end = centerOf(move.to)
    val angle = atan2(end.y - start.y, end.x - start.x)
    val headLen = cellSize * 0.36f
    val lineEnd = Offset(
        end.x - cos(angle) * (headLen * 0.55f),
        end.y - sin(angle) * (headLen * 0.55f)
    )

    drawLine(
        color = Color(0xCC10B981),
        start = start,
        end = lineEnd,
        strokeWidth = cellSize * 0.14f,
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
    drawPath(path = headPath, color = Color(0xEE10B981))
}

fun DrawScope.drawStauntonPiece(piece: Int, left: Float, top: Float, cellSize: Float) {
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
    val outlineColor = if (isWhite) Color(0xFF0F172A) else Color(0xFFE2E8F0)
    val innerAccent = if (isWhite) Color(0xFF334155) else Color(0xFF94A3B8)
    val strokeW = (cellSize * 0.042f).coerceAtLeast(1.3f)

    fun px(nx: Float): Float = left + nx * cellSize
    fun py(ny: Float): Float = top + ny * cellSize

    // Jemny 3D stin pod figurou
    drawOval(
        color = Color(0x38000000),
        topLeft = Offset(px(0.18f), py(0.82f)),
        size = Size(cellSize * 0.64f, cellSize * 0.11f)
    )

    when (absCode) {
        1 -> {
            // Pesec
            val body = Path().apply {
                moveTo(px(0.24f), py(0.85f))
                lineTo(px(0.76f), py(0.85f))
                quadraticBezierTo(px(0.74f), py(0.75f), px(0.62f), py(0.71f))
                quadraticBezierTo(px(0.57f), py(0.56f), px(0.58f), py(0.46f))
                lineTo(px(0.42f), py(0.46f))
                quadraticBezierTo(px(0.43f), py(0.56f), px(0.38f), py(0.71f))
                quadraticBezierTo(px(0.26f), py(0.75f), px(0.24f), py(0.85f))
                close()
            }
            drawPath(body, brush = fillBrush)
            drawPath(body, color = outlineColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))
            drawCircle(brush = fillBrush, radius = cellSize * 0.145f, center = Offset(px(0.5f), py(0.33f)))
            drawCircle(
                color = outlineColor,
                radius = cellSize * 0.145f,
                center = Offset(px(0.5f), py(0.33f)),
                style = Stroke(width = strokeW)
            )
        }

        2 -> {
            // Jezdec
            val knight = Path().apply {
                moveTo(px(0.22f), py(0.86f))
                lineTo(px(0.78f), py(0.86f))
                lineTo(px(0.74f), py(0.75f))
                quadraticBezierTo(px(0.77f), py(0.50f), px(0.66f), py(0.30f))
                quadraticBezierTo(px(0.58f), py(0.20f), px(0.47f), py(0.22f))
                lineTo(px(0.40f), py(0.15f))
                lineTo(px(0.38f), py(0.26f))
                quadraticBezierTo(px(0.24f), py(0.35f), px(0.21f), py(0.46f))
                quadraticBezierTo(px(0.20f), py(0.53f), px(0.28f), py(0.53f))
                quadraticBezierTo(px(0.38f), py(0.52f), px(0.44f), py(0.46f))
                quadraticBezierTo(px(0.33f), py(0.60f), px(0.26f), py(0.75f))
                close()
            }
            drawPath(knight, brush = fillBrush)
            drawPath(knight, color = outlineColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))
            drawCircle(color = innerAccent, radius = cellSize * 0.032f, center = Offset(px(0.37f), py(0.35f)))
        }

        3 -> {
            // Strelec
            val bishop = Path().apply {
                moveTo(px(0.22f), py(0.86f))
                lineTo(px(0.78f), py(0.86f))
                quadraticBezierTo(px(0.72f), py(0.75f), px(0.62f), py(0.72f))
                quadraticBezierTo(px(0.69f), py(0.50f), px(0.58f), py(0.32f))
                quadraticBezierTo(px(0.50f), py(0.22f), px(0.42f), py(0.32f))
                quadraticBezierTo(px(0.31f), py(0.50f), px(0.38f), py(0.72f))
                quadraticBezierTo(px(0.28f), py(0.75f), px(0.22f), py(0.86f))
                close()
            }
            drawPath(bishop, brush = fillBrush)
            drawPath(bishop, color = outlineColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))
            drawCircle(brush = fillBrush, radius = cellSize * 0.055f, center = Offset(px(0.5f), py(0.19f)))
            drawCircle(
                color = outlineColor,
                radius = cellSize * 0.055f,
                center = Offset(px(0.5f), py(0.19f)),
                style = Stroke(width = strokeW)
            )
            drawLine(
                color = innerAccent,
                start = Offset(px(0.43f), py(0.48f)),
                end = Offset(px(0.57f), py(0.38f)),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }

        4 -> {
            // Vez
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
            // Dama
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

            val tips = arrayOf(
                Offset(px(0.17f), py(0.28f)),
                Offset(px(0.39f), py(0.22f)),
                Offset(px(0.61f), py(0.22f)),
                Offset(px(0.83f), py(0.28f))
            )
            for (pt in tips) {
                drawCircle(brush = fillBrush, radius = cellSize * 0.042f, center = pt)
                drawCircle(color = outlineColor, radius = cellSize * 0.042f, center = pt, style = Stroke(width = strokeW * 0.85f))
            }
        }

        6 -> {
            // Kral
            drawLine(
                color = outlineColor,
                start = Offset(px(0.50f), py(0.11f)),
                end = Offset(px(0.50f), py(0.27f)),
                strokeWidth = strokeW * 1.35f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = outlineColor,
                start = Offset(px(0.42f), py(0.17f)),
                end = Offset(px(0.58f), py(0.17f)),
                strokeWidth = strokeW * 1.35f,
                cap = StrokeCap.Round
            )

            val king = Path().apply {
                moveTo(px(0.21f), py(0.86f))
                lineTo(px(0.79f), py(0.86f))
                lineTo(px(0.74f), py(0.72f))
                quadraticBezierTo(px(0.86f), py(0.46f), px(0.71f), py(0.33f))
                quadraticBezierTo(px(0.59f), py(0.26f), px(0.50f), py(0.37f))
                quadraticBezierTo(px(0.41f), py(0.26f), px(0.29f), py(0.33f))
                quadraticBezierTo(px(0.14f), py(0.46f), px(0.26f), py(0.72f))
                close()
            }
            drawPath(king, brush = fillBrush)
            drawPath(king, color = outlineColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))
            drawRoundRect(
                color = innerAccent,
                topLeft = Offset(px(0.28f), py(0.74f)),
                size = Size(cellSize * 0.44f, cellSize * 0.05f),
                cornerRadius = CornerRadius(cellSize * 0.02f)
            )
        }
    }
}
