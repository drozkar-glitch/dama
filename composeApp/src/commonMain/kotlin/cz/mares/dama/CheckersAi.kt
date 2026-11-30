package cz.mares.dama

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

object CheckersAi {

    private const val INF = 1_000_000
    private const val WIN_SCORE = 500_000

    suspend fun chooseBestMove(
        state: GameBoardState,
        difficulty: BotDifficulty
    ): CheckersTurnMove? = withContext(Dispatchers.Default) {
        val legal = CheckersEngine.getLegalTurnMoves(state)
        if (legal.isEmpty()) return@withContext null
        if (legal.size == 1) return@withContext legal.first()

        val maxDepth = if (state.boardSize == 10) {
            difficulty.maxDepth10x10
        } else {
            difficulty.maxDepth8x8
        }
        val startMs = PlatformBridge.currentTimeMillis()
        val deadlineMs = startMs + difficulty.timeBudgetMs

        val orderedRoot = orderMoves(legal, state.boardSize, state.variant.invertedGoal)

        if (difficulty == BotDifficulty.EASY && Random.nextInt(100) < 28) {
            return@withContext orderedRoot.random()
        }

        var bestMove: CheckersTurnMove = orderedRoot.first()
        val searchCtx = SearchContext(deadlineMs = deadlineMs)

        for (depth in 1..maxDepth) {
            var currentBestMove = bestMove
            var currentBestVal = -INF
            var alpha = -INF
            val beta = INF
            var completedDepth = true

            val rootCandidates = listOf(bestMove) + orderedRoot.filter { it != bestMove }
            for (move in rootCandidates) {
                if (searchCtx.aborted) {
                    completedDepth = false
                    break
                }
                val nextCells = applyFast(state.cells, state.boardSize, move)
                val score = -negamax(
                    cells = nextCells,
                    variant = state.variant,
                    turn = state.turn.opposite,
                    depth = depth - 1,
                    alpha = -beta,
                    beta = -alpha,
                    ctx = searchCtx
                )
                if (searchCtx.aborted) {
                    completedDepth = false
                    break
                }
                val jitter = if (difficulty == BotDifficulty.EASY) Random.nextInt(-8, 9) else 0
                val totalScore = score + jitter
                if (totalScore > currentBestVal) {
                    currentBestVal = totalScore
                    currentBestMove = move
                }
                alpha = max(alpha, totalScore)
            }

            if (completedDepth) {
                bestMove = currentBestMove
                if (currentBestVal >= WIN_SCORE - 100) break
            } else {
                break
            }
        }

        bestMove
    }

    private class SearchContext(val deadlineMs: Long) {
        var nodes: Int = 0
        var aborted: Boolean = false

        fun tick(): Boolean {
            nodes++
            if ((nodes and 255) == 0) {
                if (PlatformBridge.currentTimeMillis() >= deadlineMs) {
                    aborted = true
                }
            }
            return aborted
        }
    }

    private fun negamax(
        cells: List<Piece?>,
        variant: CheckersVariant,
        turn: PieceColor,
        depth: Int,
        alpha: Int,
        beta: Int,
        ctx: SearchContext
    ): Int {
        if (ctx.tick()) return 0

        val ownPieces = cells.count { it?.color == turn }
        if (ownPieces == 0) {
            return if (variant.invertedGoal) (WIN_SCORE + depth) else (-WIN_SCORE - depth)
        }
        val oppPieces = cells.count { it?.color == turn.opposite }
        if (oppPieces == 0) {
            return if (variant.invertedGoal) (-WIN_SCORE - depth) else (WIN_SCORE + depth)
        }

        val legal = CheckersEngine.getLegalMovesRaw(cells, variant, turn)
        if (legal.isEmpty()) {
            return if (variant.invertedGoal) (WIN_SCORE + depth) else (-WIN_SCORE - depth)
        }

        if (depth <= 0) {
            return evaluatePosition(cells, variant, turn)
        }

        var a = alpha
        var best = -INF
        val ordered = orderMoves(legal, variant.boardSize, variant.invertedGoal)
        for (move in ordered) {
            val nextCells = applyFast(cells, variant.boardSize, move)
            val value = -negamax(
                cells = nextCells,
                variant = variant,
                turn = turn.opposite,
                depth = depth - 1,
                alpha = -beta,
                beta = -a,
                ctx = ctx
            )
            if (ctx.aborted) return 0
            if (value > best) best = value
            if (value > a) a = value
            if (a >= beta) break
        }
        return best
    }

    private fun applyFast(
        cells: List<Piece?>,
        boardSize: Int,
        move: CheckersTurnMove
    ): List<Piece?> {
        val next = cells.toMutableList()
        val origIdx = move.origin.row * boardSize + move.origin.col
        val piece = next[origIdx] ?: return next
        next[origIdx] = null
        for (cap in move.capturedPositions) {
            next[cap.row * boardSize + cap.col] = null
        }
        val destIdx = move.destination.row * boardSize + move.destination.col
        next[destIdx] = if (move.promotesToKing) piece.copy(isKing = true) else piece
        return next
    }

    private fun orderMoves(
        moves: List<CheckersTurnMove>,
        boardSize: Int,
        invertedGoal: Boolean
    ): List<CheckersTurnMove> {
        if (moves.size <= 1) return moves
        val centerMin = boardSize / 2 - 2
        val centerMax = boardSize / 2 + 1
        return moves.sortedByDescending { m ->
            var priority = m.capturedPositions.size * 100
            if (m.promotesToKing) {
                priority += if (invertedGoal) -60 else 80
            }
            if (m.destination.row in centerMin..centerMax && m.destination.col in centerMin..centerMax) {
                priority += 12
            }
            priority
        }
    }

    private fun evaluatePosition(
        cells: List<Piece?>,
        variant: CheckersVariant,
        perspective: PieceColor
    ): Int {
        val size = variant.boardSize
        val kingValue = if (variant.flyingKings) 285 else 175
        val manValue = 100
        val centerLow = size / 2 - 2
        val centerHigh = size / 2 + 1

        var score = 0
        for (r in 0 until size) {
            for (c in 0 until size) {
                val p = cells[r * size + c] ?: continue
                val sign = if (p.color == perspective) 1 else -1

                if (variant.invertedGoal) {
                    val giveawayPenalty = if (p.isKing) -255 else -115
                    val progress = if (p.color == PieceColor.WHITE) (size - 1 - r) else r
                    val sacrificeBonus = if (!p.isKing) progress * 5 else 0
                    val centerBonus = if (r in centerLow..centerHigh && c in centerLow..centerHigh) 8 else 0
                    score += sign * (giveawayPenalty + sacrificeBonus + centerBonus)
                } else {
                    val base = if (p.isKing) kingValue else manValue
                    val progress = if (p.color == PieceColor.WHITE) (size - 1 - r) else r
                    val advanceBonus = if (!p.isKing) progress * 4 else 0
                    val backRow = if (p.color == PieceColor.WHITE) size - 1 else 0
                    val backGuardBonus = if (!p.isKing && r == backRow) 9 else 0
                    val centerBonus = if (r in centerLow..centerHigh && c in centerLow..centerHigh) {
                        if (p.isKing) 12 else 6
                    } else {
                        0
                    }
                    val edgePenalty = if (c == 0 || c == size - 1) -3 else 0
                    score += sign * (base + advanceBonus + backGuardBonus + centerBonus + edgePenalty)
                }
            }
        }
        return score
    }
}
