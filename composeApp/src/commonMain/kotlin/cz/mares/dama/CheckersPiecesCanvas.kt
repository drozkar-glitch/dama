package cz.mares.dama

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun CheckersBoardView(
    boardSize: Int,
    cells: List<Piece?>,
    flipped: Boolean,
    selectedSquare: BoardPos?,
    mandatoryOrigins: Set<BoardPos>,
    greenTargetSquares: Set<BoardPos>,
    markedCapturedSquares: Set<BoardPos>,
    lastMoveFrom: BoardPos?,
    lastMoveTo: BoardPos?,
    onSquareTap: (BoardPos) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalDamaPalette.current
    val currentOnSquareTap by rememberUpdatedState(onSquareTap)

    Box(
        modifier = modifier
            .background(palette.boardBorder)
            .padding(top = 2.dp, bottom = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(boardSize, flipped) {
                    detectTapGestures { offset ->
                        if (size.width <= 0 || size.height <= 0) return@detectTapGestures
                        val cellW = size.width.toFloat() / boardSize.toFloat()
                        val cellH = size.height.toFloat() / boardSize.toFloat()
                        val vCol = (offset.x / cellW).toInt().coerceIn(0, boardSize - 1)
                        val vRow = (offset.y / cellH).toInt().coerceIn(0, boardSize - 1)
                        val row = if (flipped) (boardSize - 1 - vRow) else vRow
                        val col = if (flipped) (boardSize - 1 - vCol) else vCol
                        currentOnSquareTap(BoardPos(row, col))
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (size.width <= 1f || size.height <= 1f) return@Canvas
                val cellW = size.width / boardSize.toFloat()
                val cellH = size.height / boardSize.toFloat()

                for (vRow in 0 until boardSize) {
                    for (vCol in 0 until boardSize) {
                        val row = if (flipped) (boardSize - 1 - vRow) else vRow
                        val col = if (flipped) (boardSize - 1 - vCol) else vCol
                        val pos = BoardPos(row, col)
                        val isDark = CheckersEngine.isPlayableSquare(row, col)
                        val topLeft = Offset(vCol * cellW, vRow * cellH)
                        val sqSize = Size(cellW, cellH)

                        drawRect(
                            color = if (isDark) palette.darkSquare else palette.lightSquare,
                            topLeft = topLeft,
                            size = sqSize
                        )

                        if (pos == lastMoveFrom || pos == lastMoveTo) {
                            drawRect(
                                color = palette.lastMoveTint,
                                topLeft = topLeft,
                                size = sqSize
                            )
                        }

                        if (pos == selectedSquare) {
                            drawRect(
                                color = palette.selectedSquareTint,
                                topLeft = topLeft,
                                size = sqSize
                            )
                        }

                        val center = Offset(
                            x = vCol * cellW + cellW * 0.5f,
                            y = vRow * cellH + cellH * 0.5f
                        )
                        val minCell = minOf(cellW, cellH)

                        if (pos in mandatoryOrigins && pos != selectedSquare) {
                            drawCircle(
                                color = palette.mandatoryRing.copy(alpha = 0.9f),
                                radius = (minCell * 0.44f).coerceAtLeast(2f),
                                center = center,
                                style = Stroke(width = (minCell * 0.06f).coerceAtLeast(2f))
                            )
                        }

                        val piece = cells.getOrNull(row * boardSize + col)
                        if (piece != null) {
                            drawRoyal3DPiece(
                                center = center,
                                cellSize = minCell,
                                piece = piece,
                                isSelected = (pos == selectedSquare),
                                isMarkedCaptured = (pos in markedCapturedSquares)
                            )
                        }

                        if (pos in greenTargetSquares) {
                            val dotRadius = (minCell * 0.20f).coerceAtLeast(3f)
                            drawCircle(
                                color = Color.Black.copy(alpha = 0.28f),
                                radius = dotRadius * 1.18f,
                                center = Offset(center.x, center.y + minCell * 0.02f)
                            )
                            drawCircle(
                                color = palette.legalMoveDot,
                                radius = dotRadius,
                                center = center
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.85f),
                                radius = dotRadius,
                                center = center,
                                style = Stroke(width = (minCell * 0.035f).coerceAtLeast(1.5f))
                            )
                        }
                    }
                }
            }

            // Souradnice na okrajovych polich (a-h / a-j a 1-8 / 1-10)
            val coordFont = if (boardSize == 10) 8.sp else 9.sp
            Column(modifier = Modifier.fillMaxSize()) {
                for (vRow in 0 until boardSize) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        for (vCol in 0 until boardSize) {
                            val row = if (flipped) (boardSize - 1 - vRow) else vRow
                            val col = if (flipped) (boardSize - 1 - vCol) else vCol
                            val isDark = CheckersEngine.isPlayableSquare(row, col)
                            val labelColor = if (isDark) palette.coordOnDark else palette.coordOnLight
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            ) {
                                if (vCol == 0) {
                                    Text(
                                        text = "${boardSize - row}",
                                        fontSize = coordFont,
                                        lineHeight = coordFont,
                                        fontWeight = FontWeight.Bold,
                                        color = labelColor.copy(alpha = 0.86f),
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(start = 2.dp, top = 1.dp)
                                    )
                                }
                                if (vRow == boardSize - 1) {
                                    val fileChar = ('a'.code + col).toChar()
                                    Text(
                                        text = "$fileChar",
                                        fontSize = coordFont,
                                        lineHeight = coordFont,
                                        fontWeight = FontWeight.Bold,
                                        color = labelColor.copy(alpha = 0.86f),
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(end = 2.dp, bottom = 1.dp)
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

@Composable
fun MiniPieceBadge(
    color: PieceColor,
    isKing: Boolean = false,
    size: Dp = 26.dp
) {
    Canvas(modifier = Modifier.size(size)) {
        if (this.size.width <= 1f) return@Canvas
        drawRoyal3DPiece(
            center = Offset(this.size.width * 0.5f, this.size.height * 0.5f),
            cellSize = minOf(this.size.width, this.size.height) * 1.05f,
            piece = Piece(color = color, isKing = isKing),
            isSelected = false,
            isMarkedCaptured = false
        )
    }
}

private fun DrawScope.drawRoyal3DPiece(
    center: Offset,
    cellSize: Float,
    piece: Piece,
    isSelected: Boolean,
    isMarkedCaptured: Boolean
) {
    val alphaFactor = if (isMarkedCaptured) 0.42f else 1f
    val radius = (cellSize * if (isSelected) 0.41f else 0.385f).coerceAtLeast(3f)
    val liftY = if (isSelected) -cellSize * 0.03f else 0f

    // 1. Měkky vrzeny 3D stin pod kamenem
    drawOval(
        color = Color.Black.copy(alpha = 0.44f * alphaFactor),
        topLeft = Offset(center.x - radius * 1.02f, center.y - radius * 0.86f + cellSize * 0.08f),
        size = Size(radius * 2.04f, radius * 1.94f)
    )

    if (piece.isKing) {
        // Spodni valec zdvojene kralovske damy
        drawSingleStoneLayer(
            center = Offset(center.x, center.y + cellSize * 0.045f + liftY),
            radius = radius,
            color = piece.color,
            alphaFactor = alphaFactor,
            isGoldTrimmed = true
        )
        // Horni valec zdvojene kralovske damy
        val topCenter = Offset(center.x, center.y - cellSize * 0.04f + liftY)
        drawSingleStoneLayer(
            center = topCenter,
            radius = radius * 0.96f,
            color = piece.color,
            alphaFactor = alphaFactor,
            isGoldTrimmed = true
        )
        drawRoyalCrown(
            center = topCenter,
            radius = radius * 0.50f,
            alphaFactor = alphaFactor
        )
    } else {
        drawSingleStoneLayer(
            center = Offset(center.x, center.y + liftY),
            radius = radius,
            color = piece.color,
            alphaFactor = alphaFactor,
            isGoldTrimmed = false
        )
    }

    if (isMarkedCaptured) {
        val crossHalf = radius * 0.55f
        val strokeW = (cellSize * 0.07f).coerceAtLeast(2f)
        drawLine(
            color = Color(0xFFEF4444),
            start = Offset(center.x - crossHalf, center.y - crossHalf),
            end = Offset(center.x + crossHalf, center.y + crossHalf),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color(0xFFEF4444),
            start = Offset(center.x + crossHalf, center.y - crossHalf),
            end = Offset(center.x - crossHalf, center.y + crossHalf),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawSingleStoneLayer(
    center: Offset,
    radius: Float,
    color: PieceColor,
    alphaFactor: Float,
    isGoldTrimmed: Boolean
) {
    val safeRadius = radius.coerceAtLeast(2f)
    val rimDrop = safeRadius * 0.14f

    if (color == PieceColor.WHITE) {
        // Spodni 3D hrana slonovinoveho kamene
        drawCircle(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFD6B47C).copy(alpha = alphaFactor),
                    Color(0xFF8C662F).copy(alpha = alphaFactor)
                ),
                startY = center.y - safeRadius,
                endY = center.y + safeRadius + rimDrop
            ),
            radius = safeRadius,
            center = Offset(center.x, center.y + rimDrop)
        )
        // Horni soustruzena plocha se svetelnym odleskem
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFFFFF).copy(alpha = alphaFactor),
                    Color(0xFFF6E6C6).copy(alpha = alphaFactor),
                    Color(0xFFD1AE73).copy(alpha = alphaFactor)
                ),
                center = Offset(center.x - safeRadius * 0.28f, center.y - safeRadius * 0.28f),
                radius = (safeRadius * 1.35f).coerceAtLeast(2f)
            ),
            radius = safeRadius,
            center = center
        )
        // Vnitrni soustruzene okruzi
        val ringColor = if (isGoldTrimmed) {
            Color(0xFFB7791F).copy(alpha = 0.72f * alphaFactor)
        } else {
            Color(0xFF9C763E).copy(alpha = 0.52f * alphaFactor)
        }
        drawCircle(
            color = ringColor,
            radius = safeRadius * 0.72f,
            center = center,
            style = Stroke(width = (safeRadius * 0.08f).coerceAtLeast(1.2f))
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.65f * alphaFactor),
            radius = safeRadius * 0.92f,
            center = center,
            style = Stroke(width = (safeRadius * 0.045f).coerceAtLeast(1f))
        )
    } else {
        // Spodni 3D hrana kralovskeho onyxoveho kamene
        drawCircle(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF2B313B).copy(alpha = alphaFactor),
                    Color(0xFF090B0E).copy(alpha = alphaFactor)
                ),
                startY = center.y - safeRadius,
                endY = center.y + safeRadius + rimDrop
            ),
            radius = safeRadius,
            center = Offset(center.x, center.y + rimDrop)
        )
        // Horni lesteny onyx se zretelnym kontrastem na tmavem dreve
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF5D6675).copy(alpha = alphaFactor),
                    Color(0xFF262B33).copy(alpha = alphaFactor),
                    Color(0xFF101318).copy(alpha = alphaFactor)
                ),
                center = Offset(center.x - safeRadius * 0.28f, center.y - safeRadius * 0.28f),
                radius = (safeRadius * 1.35f).coerceAtLeast(2f)
            ),
            radius = safeRadius,
            center = center
        )
        val ringColor = if (isGoldTrimmed) {
            Color(0xFFEAB308).copy(alpha = 0.78f * alphaFactor)
        } else {
            Color(0xFFA0AEC0).copy(alpha = 0.50f * alphaFactor)
        }
        drawCircle(
            color = ringColor,
            radius = safeRadius * 0.72f,
            center = center,
            style = Stroke(width = (safeRadius * 0.08f).coerceAtLeast(1.2f))
        )
        drawCircle(
            color = Color(0xFFCBD5E1).copy(alpha = 0.42f * alphaFactor),
            radius = safeRadius * 0.93f,
            center = center,
            style = Stroke(width = (safeRadius * 0.05f).coerceAtLeast(1f))
        )
    }
}

private fun DrawScope.drawRoyalCrown(
    center: Offset,
    radius: Float,
    alphaFactor: Float
) {
    val w = radius * 1.25f
    val h = radius * 0.88f
    val left = center.x - w * 0.5f
    val right = center.x + w * 0.5f
    val bottom = center.y + h * 0.48f
    val topPeak = center.y - h * 0.52f
    val sidePeak = center.y - h * 0.34f
    val valleyY = center.y + h * 0.05f

    val crownPath = Path().apply {
        moveTo(left + w * 0.10f, bottom)
        lineTo(left, sidePeak)
        lineTo(left + w * 0.28f, valleyY)
        lineTo(center.x, topPeak)
        lineTo(right - w * 0.28f, valleyY)
        lineTo(right, sidePeak)
        lineTo(right - w * 0.10f, bottom)
        close()
    }

    drawPath(
        path = crownPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFFFFE57F).copy(alpha = alphaFactor),
                Color(0xFFF59E0B).copy(alpha = alphaFactor),
                Color(0xFFB45309).copy(alpha = alphaFactor)
            ),
            startY = topPeak,
            endY = bottom
        )
    )
    drawPath(
        path = crownPath,
        color = Color(0xFF78350F).copy(alpha = 0.85f * alphaFactor),
        style = Stroke(width = (radius * 0.11f).coerceAtLeast(1f))
    )

    val jewelR = (radius * 0.12f).coerceAtLeast(1.2f)
    drawCircle(
        color = Color(0xFFFFFBEB).copy(alpha = alphaFactor),
        radius = jewelR,
        center = Offset(center.x, topPeak)
    )
}
