package cz.mares.dama

import kotlin.math.abs
import kotlin.math.max

object CheckersEngine {

    private val ALL_DIAGONALS = arrayOf(
        intArrayOf(-1, -1),
        intArrayOf(-1, 1),
        intArrayOf(1, -1),
        intArrayOf(1, 1)
    )

    fun isPlayableSquare(row: Int, col: Int): Boolean = (row + col) % 2 == 1

    fun createInitialState(variant: CheckersVariant): GameBoardState {
        val size = variant.boardSize
        val cells = MutableList<Piece?>(size * size) { null }
        for (r in 0 until size) {
            for (c in 0 until size) {
                if (isPlayableSquare(r, c)) {
                    when {
                        r < variant.initialRows -> {
                            cells[r * size + c] = Piece(PieceColor.BLACK, isKing = false)
                        }
                        r >= size - variant.initialRows -> {
                            cells[r * size + c] = Piece(PieceColor.WHITE, isKing = false)
                        }
                    }
                }
            }
        }
        return GameBoardState(
            variant = variant,
            cells = cells,
            turn = PieceColor.WHITE
        )
    }

    fun encodeState(state: GameBoardState): String {
        val size = state.boardSize
        val sb = StringBuilder(size * (size + 1) + 16)
        for (r in 0 until size) {
            if (r > 0) sb.append('/')
            for (c in 0 until size) {
                val p = state.cells[r * size + c]
                val ch = when {
                    p == null -> '.'
                    p.color == PieceColor.WHITE && p.isKing -> 'W'
                    p.color == PieceColor.WHITE -> 'w'
                    p.color == PieceColor.BLACK && p.isKing -> 'B'
                    else -> 'b'
                }
                sb.append(ch)
            }
        }
        sb.append('|')
        sb.append(if (state.turn == PieceColor.WHITE) 'W' else 'B')
        sb.append('|')
        sb.append(state.quietKingMoves)
        sb.append('|')
        sb.append(state.moveCount)
        return sb.toString()
    }

    fun decodeState(
        variant: CheckersVariant,
        code: String,
        lastFromIdx: Int = -1,
        lastToIdx: Int = -1,
        lastNotation: String? = null,
        winnerFlag: String = "NONE",
        winReason: String = ""
    ): GameBoardState {
        val size = variant.boardSize
        if (code.isBlank()) return createInitialState(variant)
        return try {
            val parts = code.split('|')
            val rows = parts[0].split('/')
            if (rows.size != size) return createInitialState(variant)
            val cells = MutableList<Piece?>(size * size) { null }
            for (r in 0 until size) {
                val rowStr = rows[r]
                for (c in 0 until minOf(size, rowStr.length)) {
                    cells[r * size + c] = when (rowStr[c]) {
                        'w' -> Piece(PieceColor.WHITE, isKing = false)
                        'W' -> Piece(PieceColor.WHITE, isKing = true)
                        'b' -> Piece(PieceColor.BLACK, isKing = false)
                        'B' -> Piece(PieceColor.BLACK, isKing = true)
                        else -> null
                    }
                }
            }
            val turn = if (parts.getOrNull(1) == "B") PieceColor.BLACK else PieceColor.WHITE
            val quiet = parts.getOrNull(2)?.toIntOrNull() ?: 0
            val moves = parts.getOrNull(3)?.toIntOrNull() ?: 0
            val fromPos = if (lastFromIdx in 0 until size * size) {
                BoardPos(lastFromIdx / size, lastFromIdx % size)
            } else null
            val toPos = if (lastToIdx in 0 until size * size) {
                BoardPos(lastToIdx / size, lastToIdx % size)
            } else null
            val outcome = when (winnerFlag) {
                "WHITE" -> GameOutcome.WHITE_WINS
                "BLACK" -> GameOutcome.BLACK_WINS
                "DRAW" -> GameOutcome.DRAW
                else -> GameOutcome.ONGOING
            }
            GameBoardState(
                variant = variant,
                cells = cells,
                turn = turn,
                quietKingMoves = quiet,
                moveCount = moves,
                lastMoveFrom = fromPos,
                lastMoveTo = toPos,
                lastMoveNotation = lastNotation?.takeIf { it.isNotBlank() },
                outcome = outcome,
                outcomeReason = winReason
            )
        } catch (_: Throwable) {
            createInitialState(variant)
        }
    }

    fun getLegalTurnMoves(state: GameBoardState): List<CheckersTurnMove> {
        if (state.outcome != GameOutcome.ONGOING) return emptyList()
        return getLegalMovesRaw(state.cells, state.variant, state.turn)
    }

    fun getLegalMovesRaw(
        cells: List<Piece?>,
        variant: CheckersVariant,
        turn: PieceColor
    ): List<CheckersTurnMove> {
        val size = variant.boardSize
        val kingCaptures = ArrayList<CheckersTurnMove>()
        val manCaptures = ArrayList<CheckersTurnMove>()

        for (r in 0 until size) {
            for (c in 0 until size) {
                val p = cells[r * size + c] ?: continue
                if (p.color != turn) continue
                val pos = BoardPos(r, c)
                val jumps = searchJumps(
                    cells = cells,
                    boardSize = size,
                    variant = variant,
                    pieceColor = turn,
                    startedAsKing = p.isKing,
                    currentlyKing = p.isKing,
                    promotedSoFar = false,
                    originPos = pos,
                    currPos = pos,
                    waypointsSoFar = listOf(pos),
                    capturedSoFar = emptyList()
                )
                if (jumps.isNotEmpty()) {
                    if (p.isKing) {
                        kingCaptures.addAll(jumps)
                    } else {
                        manCaptures.addAll(jumps)
                    }
                }
            }
        }

        val candidateCaptures: List<CheckersTurnMove> = if (variant.queenCapturePriority) {
            if (kingCaptures.isNotEmpty()) kingCaptures else manCaptures
        } else {
            kingCaptures + manCaptures
        }

        if (candidateCaptures.isNotEmpty()) {
            return if (variant.majorityCapture) {
                var maxCap = 0
                for (m in candidateCaptures) {
                    if (m.capturedPositions.size > maxCap) {
                        maxCap = m.capturedPositions.size
                    }
                }
                candidateCaptures.filter { it.capturedPositions.size == maxCap }
            } else {
                candidateCaptures
            }
        }

        val quietMoves = ArrayList<CheckersTurnMove>()
        val promoRow = turn.promotionRow(size)
        for (r in 0 until size) {
            for (c in 0 until size) {
                val p = cells[r * size + c] ?: continue
                if (p.color != turn) continue
                val origin = BoardPos(r, c)
                if (!p.isKing) {
                    val nr = r + turn.forwardDelta
                    if (nr in 0 until size) {
                        for (dc in intArrayOf(-1, 1)) {
                            val nc = c + dc
                            if (nc in 0 until size && cells[nr * size + nc] == null) {
                                val dest = BoardPos(nr, nc)
                                quietMoves.add(
                                    CheckersTurnMove(
                                        origin = origin,
                                        waypoints = listOf(origin, dest),
                                        capturedPositions = emptyList(),
                                        promotesToKing = (nr == promoRow)
                                    )
                                )
                            }
                        }
                    }
                } else if (!variant.flyingKings) {
                    for (dir in ALL_DIAGONALS) {
                        val nr = r + dir[0]
                        val nc = c + dir[1]
                        if (nr in 0 until size && nc in 0 until size && cells[nr * size + nc] == null) {
                            val dest = BoardPos(nr, nc)
                            quietMoves.add(
                                CheckersTurnMove(
                                    origin = origin,
                                    waypoints = listOf(origin, dest),
                                    capturedPositions = emptyList(),
                                    promotesToKing = false
                                )
                            )
                        }
                    }
                } else {
                    for (dir in ALL_DIAGONALS) {
                        var step = 1
                        while (true) {
                            val nr = r + step * dir[0]
                            val nc = c + step * dir[1]
                            if (nr !in 0 until size || nc !in 0 until size) break
                            if (cells[nr * size + nc] != null) break
                            val dest = BoardPos(nr, nc)
                            quietMoves.add(
                                CheckersTurnMove(
                                    origin = origin,
                                    waypoints = listOf(origin, dest),
                                    capturedPositions = emptyList(),
                                    promotesToKing = false
                                )
                            )
                            step++
                        }
                    }
                }
            }
        }
        return quietMoves
    }

    private fun cellDuringJump(
        cells: List<Piece?>,
        boardSize: Int,
        pos: BoardPos,
        originPos: BoardPos
    ): Piece? {
        if (pos == originPos) return null
        return cells[pos.row * boardSize + pos.col]
    }

    private fun searchJumps(
        cells: List<Piece?>,
        boardSize: Int,
        variant: CheckersVariant,
        pieceColor: PieceColor,
        startedAsKing: Boolean,
        currentlyKing: Boolean,
        promotedSoFar: Boolean,
        originPos: BoardPos,
        currPos: BoardPos,
        waypointsSoFar: List<BoardPos>,
        capturedSoFar: List<BoardPos>
    ): List<CheckersTurnMove> {
        val promoRow = pieceColor.promotionRow(boardSize)

        if (!currentlyKing) {
            val branches = ArrayList<CheckersTurnMove>()
            val dirs = if (variant.manCapturesBackward) {
                ALL_DIAGONALS
            } else {
                arrayOf(
                    intArrayOf(pieceColor.forwardDelta, -1),
                    intArrayOf(pieceColor.forwardDelta, 1)
                )
            }
            for (dir in dirs) {
                val mr = currPos.row + dir[0]
                val mc = currPos.col + dir[1]
                val lr = currPos.row + 2 * dir[0]
                val lc = currPos.col + 2 * dir[1]
                if (lr !in 0 until boardSize || lc !in 0 until boardSize) continue
                val midPos = BoardPos(mr, mc)
                val landPos = BoardPos(lr, lc)
                val midPiece = cellDuringJump(cells, boardSize, midPos, originPos) ?: continue
                if (midPiece.color == pieceColor || midPos in capturedSoFar) continue
                if (cellDuringJump(cells, boardSize, landPos, originPos) != null) continue

                val hitsMidJumpPromo = variant.promoteMidJump && (landPos.row == promoRow)
                val nextIsKing = hitsMidJumpPromo
                val nextPromoted = promotedSoFar || hitsMidJumpPromo

                val sub = searchJumps(
                    cells = cells,
                    boardSize = boardSize,
                    variant = variant,
                    pieceColor = pieceColor,
                    startedAsKing = startedAsKing,
                    currentlyKing = nextIsKing,
                    promotedSoFar = nextPromoted,
                    originPos = originPos,
                    currPos = landPos,
                    waypointsSoFar = waypointsSoFar + landPos,
                    capturedSoFar = capturedSoFar + midPos
                )
                branches.addAll(sub)
            }
            if (branches.isNotEmpty()) return branches
            return if (capturedSoFar.isNotEmpty()) {
                listOf(
                    CheckersTurnMove(
                        origin = originPos,
                        waypoints = waypointsSoFar,
                        capturedPositions = capturedSoFar,
                        promotesToKing = !startedAsKing && (promotedSoFar || currPos.row == promoRow)
                    )
                )
            } else {
                emptyList()
            }
        }

        if (!variant.flyingKings) {
            val branches = ArrayList<CheckersTurnMove>()
            for (dir in ALL_DIAGONALS) {
                val mr = currPos.row + dir[0]
                val mc = currPos.col + dir[1]
                val lr = currPos.row + 2 * dir[0]
                val lc = currPos.col + 2 * dir[1]
                if (lr !in 0 until boardSize || lc !in 0 until boardSize) continue
                val midPos = BoardPos(mr, mc)
                val landPos = BoardPos(lr, lc)
                val midPiece = cellDuringJump(cells, boardSize, midPos, originPos) ?: continue
                if (midPiece.color == pieceColor || midPos in capturedSoFar) continue
                if (cellDuringJump(cells, boardSize, landPos, originPos) != null) continue

                val sub = searchJumps(
                    cells = cells,
                    boardSize = boardSize,
                    variant = variant,
                    pieceColor = pieceColor,
                    startedAsKing = startedAsKing,
                    currentlyKing = true,
                    promotedSoFar = promotedSoFar,
                    originPos = originPos,
                    currPos = landPos,
                    waypointsSoFar = waypointsSoFar + landPos,
                    capturedSoFar = capturedSoFar + midPos
                )
                branches.addAll(sub)
            }
            if (branches.isNotEmpty()) return branches
            return if (capturedSoFar.isNotEmpty()) {
                listOf(
                    CheckersTurnMove(
                        origin = originPos,
                        waypoints = waypointsSoFar,
                        capturedPositions = capturedSoFar,
                        promotesToKing = !startedAsKing && promotedSoFar
                    )
                )
            } else {
                emptyList()
            }
        }

        val flyingBranches = ArrayList<CheckersTurnMove>()
        for (dir in ALL_DIAGONALS) {
            var step = 1
            while (true) {
                val er = currPos.row + step * dir[0]
                val ec = currPos.col + step * dir[1]
                if (er !in 0 until boardSize || ec !in 0 until boardSize) break
                val enemyPos = BoardPos(er, ec)
                val occ = cellDuringJump(cells, boardSize, enemyPos, originPos)
                if (occ == null) {
                    step++
                    continue
                }
                if (occ.color != pieceColor && enemyPos !in capturedSoFar) {
                    val landings = ArrayList<BoardPos>()
                    var landStep = step + 1
                    while (true) {
                        val lr = currPos.row + landStep * dir[0]
                        val lc = currPos.col + landStep * dir[1]
                        if (lr !in 0 until boardSize || lc !in 0 until boardSize) break
                        val lp = BoardPos(lr, lc)
                        if (cellDuringJump(cells, boardSize, lp, originPos) != null) break
                        landings.add(lp)
                        landStep++
                    }
                    if (landings.isNotEmpty()) {
                        val allForEnemy = ArrayList<CheckersTurnMove>()
                        for (lp in landings) {
                            val sub = searchJumps(
                                cells = cells,
                                boardSize = boardSize,
                                variant = variant,
                                pieceColor = pieceColor,
                                startedAsKing = startedAsKing,
                                currentlyKing = true,
                                promotedSoFar = promotedSoFar,
                                originPos = originPos,
                                currPos = lp,
                                waypointsSoFar = waypointsSoFar + lp,
                                capturedSoFar = capturedSoFar + enemyPos
                            )
                            allForEnemy.addAll(sub)
                        }
                        val minContinuingCount = capturedSoFar.size + 2
                        val continuing = allForEnemy.filter {
                            it.capturedPositions.size >= minContinuingCount
                        }
                        if (continuing.isNotEmpty()) {
                            flyingBranches.addAll(continuing)
                        } else {
                            flyingBranches.addAll(allForEnemy)
                        }
                    }
                }
                break
            }
        }

        if (flyingBranches.isNotEmpty()) return flyingBranches
        return if (capturedSoFar.isNotEmpty()) {
            listOf(
                CheckersTurnMove(
                    origin = originPos,
                    waypoints = waypointsSoFar,
                    capturedPositions = capturedSoFar,
                    promotesToKing = !startedAsKing && promotedSoFar
                )
            )
        } else {
            emptyList()
        }
    }

    fun applyTurnMove(state: GameBoardState, move: CheckersTurnMove): GameBoardState {
        val size = state.boardSize
        val nextCells = state.cells.toMutableList()
        val movingPiece = nextCells[state.indexOf(move.origin)] ?: return state
        nextCells[state.indexOf(move.origin)] = null
        for (cap in move.capturedPositions) {
            nextCells[state.indexOf(cap)] = null
        }
        val finalPiece = if (move.promotesToKing) {
            movingPiece.copy(isKing = true)
        } else {
            movingPiece
        }
        nextCells[state.indexOf(move.destination)] = finalPiece

        val nextTurn = state.turn.opposite
        val nextQuiet = if (move.isCapture || !movingPiece.isKing) 0 else state.quietKingMoves + 1
        val notation = move.toNotation(size)

        val nextTurnPieces = nextCells.count { it?.color == nextTurn }
        if (nextTurnPieces == 0) {
            val winner = if (state.variant.invertedGoal) nextTurn else state.turn
            val outcome = if (winner == PieceColor.WHITE) GameOutcome.WHITE_WINS else GameOutcome.BLACK_WINS
            val reason = if (state.variant.invertedGoal) {
                "${nextTurn.labelCz} odevzdal všechny kameny a vyhrává Žravou dámu!"
            } else {
                "${state.turn.labelCz} sebral všechny soupeřovy kameny."
            }
            return GameBoardState(
                variant = state.variant,
                cells = nextCells,
                turn = nextTurn,
                quietKingMoves = nextQuiet,
                moveCount = state.moveCount + 1,
                lastMoveFrom = move.origin,
                lastMoveTo = move.destination,
                lastMoveNotation = notation,
                outcome = outcome,
                outcomeReason = reason
            )
        }

        val nextMoves = getLegalMovesRaw(nextCells, state.variant, nextTurn)
        if (nextMoves.isEmpty()) {
            val winner = if (state.variant.invertedGoal) nextTurn else state.turn
            val outcome = if (winner == PieceColor.WHITE) GameOutcome.WHITE_WINS else GameOutcome.BLACK_WINS
            val reason = if (state.variant.invertedGoal) {
                "${nextTurn.labelCz} je zablokován bez tahu a vyhrává Žravou dámu!"
            } else {
                "${nextTurn.labelCz} nemá žádný legální tah (zablokováno)."
            }
            return GameBoardState(
                variant = state.variant,
                cells = nextCells,
                turn = nextTurn,
                quietKingMoves = nextQuiet,
                moveCount = state.moveCount + 1,
                lastMoveFrom = move.origin,
                lastMoveTo = move.destination,
                lastMoveNotation = notation,
                outcome = outcome,
                outcomeReason = reason
            )
        }

        if (nextQuiet >= 50) {
            return GameBoardState(
                variant = state.variant,
                cells = nextCells,
                turn = nextTurn,
                quietKingMoves = nextQuiet,
                moveCount = state.moveCount + 1,
                lastMoveFrom = move.origin,
                lastMoveTo = move.destination,
                lastMoveNotation = notation,
                outcome = GameOutcome.DRAW,
                outcomeReason = "Remíza – 25 tahů dámami bez braní a pohybu pěšce."
            )
        }

        return GameBoardState(
            variant = state.variant,
            cells = nextCells,
            turn = nextTurn,
            quietKingMoves = nextQuiet,
            moveCount = state.moveCount + 1,
            lastMoveFrom = move.origin,
            lastMoveTo = move.destination,
            lastMoveNotation = notation,
            outcome = GameOutcome.ONGOING,
            outcomeReason = ""
        )
    }

    fun buildJumpChainPreview(
        state: GameBoardState,
        prefixWaypoints: List<BoardPos>,
        legalMoves: List<CheckersTurnMove>
    ): JumpChainPreview? {
        if (prefixWaypoints.size < 2) return null
        val matching = legalMoves.filter { move ->
            move.waypoints.size >= prefixWaypoints.size &&
                move.waypoints.subList(0, prefixWaypoints.size) == prefixWaypoints
        }
        if (matching.isEmpty()) return null

        val size = state.boardSize
        val origin = prefixWaypoints.first()
        val currentHead = prefixWaypoints.last()
        val origPiece = state.pieceAt(origin) ?: return null
        val promoRow = origPiece.color.promotionRow(size)

        val touchedPromo = state.variant.promoteMidJump &&
            prefixWaypoints.drop(1).any { it.row == promoRow }

        val previewCells = state.cells.toMutableList()
        previewCells[state.indexOf(origin)] = null
        previewCells[state.indexOf(currentHead)] = if (touchedPromo) {
            origPiece.copy(isKing = true)
        } else {
            origPiece
        }

        val jumpedSet = LinkedHashSet<BoardPos>()
        for (i in 0 until prefixWaypoints.size - 1) {
            val a = prefixWaypoints[i]
            val b = prefixWaypoints[i + 1]
            val steps = max(abs(b.row - a.row), abs(b.col - a.col))
            val dr = (b.row - a.row) / steps
            val dc = (b.col - a.col) / steps
            for (s in 1 until steps) {
                val p = BoardPos(a.row + s * dr, a.col + s * dc)
                val occ = state.pieceAt(p)
                if (occ != null && occ.color != origPiece.color) {
                    jumpedSet.add(p)
                }
            }
        }

        val nextTargets = matching
            .mapNotNull { it.waypoints.getOrNull(prefixWaypoints.size) }
            .toSet()

        return JumpChainPreview(
            previewCells = previewCells,
            currentPiecePos = currentHead,
            markedCaptured = jumpedSet,
            nextTargets = nextTargets
        )
    }
}
