package cz.mares.dama

enum class PieceColor {
    WHITE,
    BLACK;

    val opposite: PieceColor
        get() = if (this == WHITE) BLACK else WHITE

    val forwardDelta: Int
        get() = if (this == WHITE) -1 else 1

    fun promotionRow(boardSize: Int): Int =
        if (this == WHITE) 0 else boardSize - 1

    val labelCz: String
        get() = if (this == WHITE) "Bílý" else "Černý"
}

enum class CheckersVariant(
    val id: String,
    val shortTitle: String,
    val fullTitle: String,
    val badge: String,
    val boardSize: Int,
    val initialRows: Int,
    val manCapturesBackward: Boolean,
    val flyingKings: Boolean,
    val queenCapturePriority: Boolean,
    val majorityCapture: Boolean,
    val promoteMidJump: Boolean,
    val invertedGoal: Boolean,
    val rulesSummary: String
) {
    CESKA(
        id = "CESKA",
        shortTitle = "Česká",
        fullTitle = "Česká dáma (8×8)",
        badge = "🇨🇿 8×8",
        boardSize = 8,
        initialRows = 3,
        manCapturesBackward = false,
        flyingKings = true,
        queenCapturePriority = true,
        majorityCapture = false,
        promoteMidJump = false,
        invertedGoal = false,
        rulesSummary = "Deska 8×8 (12 kamenů). Pěšci chodí i skáčou jen vpřed. Dlouhá dáma chodí i skáče o libovolný počet polí. Při povinném skoku má dáma přednost před pěšcem. Proměna na poslední řadě ukončí tah."
    ),
    ZRAVA(
        id = "ZRAVA",
        shortTitle = "Žravá",
        fullTitle = "Žravá dáma (8×8)",
        badge = "🔄 8×8",
        boardSize = 8,
        initialRows = 3,
        manCapturesBackward = false,
        flyingKings = true,
        queenCapturePriority = true,
        majorityCapture = false,
        promoteMidJump = false,
        invertedGoal = true,
        rulesSummary = "Stejná pravidla pohybu, dlouhé dámy a přednosti dámy při skákání jako v České dámě, ale cíl je opačný: vyhrává hráč, který jako první přijde o všechny své kameny nebo je zablokován bez legálního tahu."
    ),
    AMERICKA(
        id = "AMERICKA",
        shortTitle = "Americká",
        fullTitle = "Americká dáma – Checkers (8×8)",
        badge = "🇺🇸 8×8",
        boardSize = 8,
        initialRows = 3,
        manCapturesBackward = false,
        flyingKings = false,
        queenCapturePriority = false,
        majorityCapture = false,
        promoteMidJump = false,
        invertedGoal = false,
        rulesSummary = "Deska 8×8 (12 kamenů). Pěšci chodí i skáčou jen vpřed. Povýšený král (King) je krátký – chodí i skáče pouze o 1 pole vpřed i vzad. Skákání je povinné s volným výběrem větve."
    ),
    POLSKA(
        id = "POLSKA",
        shortTitle = "Polská 10×10",
        fullTitle = "Polská mezinárodní dáma (10×10)",
        badge = "🌍 10×10",
        boardSize = 10,
        initialRows = 4,
        manCapturesBackward = true,
        flyingKings = true,
        queenCapturePriority = false,
        majorityCapture = true,
        promoteMidJump = false,
        invertedGoal = false,
        rulesSummary = "Velká deska 10×10 (20 kamenů). Pěšec chodí vpřed, ale skáče vpřed i vzad. Dlouhá dáma. Platí pravidlo většiny (povinnost zvolit větev s nejvyšším počtem přeskočených kamenů). Pěšec se promění v dámu jen tehdy, skončí-li na poslední řadě celý tah."
    ),
    RUSKA(
        id = "RUSKA",
        shortTitle = "Ruská",
        fullTitle = "Ruská dáma (8×8)",
        badge = "⚡ 8×8",
        boardSize = 8,
        initialRows = 3,
        manCapturesBackward = true,
        flyingKings = true,
        queenCapturePriority = false,
        majorityCapture = false,
        promoteMidJump = true,
        invertedGoal = false,
        rulesSummary = "Deska 8×8 (12 kamenů). Pěšec chodí vpřed, skáče vpřed i vzad, dlouhá dáma a volný výběr skákací větve. Unikátní pravidlo: pokud pěšec během skoku dopadne na poslední řadu, okamžitě se mění v dlouhou dámu a v témže tahu pokračuje ve skákání dál jako dáma."
    );

    companion object {
        fun fromId(id: String?): CheckersVariant =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: CESKA
    }
}

enum class BotDifficulty(
    val level: Int,
    val title: String,
    val subtitle: String,
    val eloLabel: String,
    val maxDepth8x8: Int,
    val maxDepth10x10: Int,
    val timeBudgetMs: Long
) {
    EASY(
        level = 1,
        title = "Začátečník",
        subtitle = "Klidná rekreační hra",
        eloLabel = "ELO ~900",
        maxDepth8x8 = 2,
        maxDepth10x10 = 2,
        timeBudgetMs = 140L
    ),
    MEDIUM(
        level = 2,
        title = "Pokročilý",
        subtitle = "Taktické kombinace",
        eloLabel = "ELO ~1250",
        maxDepth8x8 = 4,
        maxDepth10x10 = 3,
        timeBudgetMs = 280L
    ),
    HARD(
        level = 3,
        title = "Mistr",
        subtitle = "Silný klubový soupeř",
        eloLabel = "ELO ~1600",
        maxDepth8x8 = 6,
        maxDepth10x10 = 5,
        timeBudgetMs = 550L
    ),
    EXPERT(
        level = 4,
        title = "Velmistr",
        subtitle = "Turnajový propočet",
        eloLabel = "ELO ~1950",
        maxDepth8x8 = 8,
        maxDepth10x10 = 6,
        timeBudgetMs = 920L
    );

    companion object {
        fun fromLevel(level: Int): BotDifficulty =
            entries.firstOrNull { it.level == level } ?: MEDIUM
    }
}

enum class LocalPlayMode(val title: String) {
    VS_BOT("Proti AI"),
    TWO_PLAYERS("2 hráči u stolu")
}

enum class GameOutcome {
    ONGOING,
    WHITE_WINS,
    BLACK_WINS,
    DRAW
}

data class Piece(
    val color: PieceColor,
    val isKing: Boolean = false
)

data class BoardPos(
    val row: Int,
    val col: Int
) {
    fun isInside(boardSize: Int): Boolean =
        row in 0 until boardSize && col in 0 until boardSize

    fun toNotation(boardSize: Int): String {
        val file = ('a'.code + col).toChar()
        val rank = boardSize - row
        return "$file$rank"
    }
}

data class CheckersTurnMove(
    val origin: BoardPos,
    val waypoints: List<BoardPos>,
    val capturedPositions: List<BoardPos>,
    val promotesToKing: Boolean
) {
    val destination: BoardPos
        get() = waypoints.last()

    val isCapture: Boolean
        get() = capturedPositions.isNotEmpty()

    fun toNotation(boardSize: Int): String {
        return if (isCapture) {
            waypoints.joinToString("×") { it.toNotation(boardSize) }
        } else {
            "${origin.toNotation(boardSize)}-${destination.toNotation(boardSize)}"
        }
    }
}

data class JumpChainPreview(
    val previewCells: List<Piece?>,
    val currentPiecePos: BoardPos,
    val markedCaptured: Set<BoardPos>,
    val nextTargets: Set<BoardPos>
)

data class GameBoardState(
    val variant: CheckersVariant,
    val cells: List<Piece?>,
    val turn: PieceColor = PieceColor.WHITE,
    val quietKingMoves: Int = 0,
    val moveCount: Int = 0,
    val lastMoveFrom: BoardPos? = null,
    val lastMoveTo: BoardPos? = null,
    val lastMoveNotation: String? = null,
    val outcome: GameOutcome = GameOutcome.ONGOING,
    val outcomeReason: String = ""
) {
    val boardSize: Int
        get() = variant.boardSize

    fun indexOf(pos: BoardPos): Int = pos.row * boardSize + pos.col

    fun pieceAt(pos: BoardPos): Piece? =
        if (pos.isInside(boardSize)) cells[indexOf(pos)] else null

    fun pieceAt(row: Int, col: Int): Piece? =
        if (row in 0 until boardSize && col in 0 until boardSize) {
            cells[row * boardSize + col]
        } else {
            null
        }

    fun countPieces(color: PieceColor): Int =
        cells.count { it?.color == color }

    fun countKings(color: PieceColor): Int =
        cells.count { it?.color == color && it.isKing }
}

data class PlayerAccount(
    val nick: String,
    val passwordHash: String,
    val elo: Int = 1200,
    val onlineWins: Int = 0,
    val onlineLosses: Int = 0,
    val onlineDraws: Int = 0,
    val bot1Wins: Int = 0,
    val bot2Wins: Int = 0,
    val bot3Wins: Int = 0,
    val bot4Wins: Int = 0,
    val totalBotGames: Int = 0
)

data class LeaderboardEntry(
    val nick: String,
    val elo: Int,
    val onlineWins: Int,
    val onlineLosses: Int,
    val onlineDraws: Int,
    val bot1Wins: Int,
    val bot2Wins: Int,
    val bot3Wins: Int,
    val bot4Wins: Int,
    val totalBotGames: Int,
    val favoriteVariant: String = "CESKA"
) {
    fun winsForBot(difficulty: BotDifficulty): Int = when (difficulty) {
        BotDifficulty.EASY -> bot1Wins
        BotDifficulty.MEDIUM -> bot2Wins
        BotDifficulty.HARD -> bot3Wins
        BotDifficulty.EXPERT -> bot4Wins
    }
}

data class OnlineTableRoom(
    val id: String,
    val variant: CheckersVariant,
    val hostNick: String,
    val guestNick: String,
    val status: String,
    val boardCode: String,
    val turn: PieceColor,
    val lastFrom: Int,
    val lastTo: Int,
    val lastNotation: String,
    val winner: String,
    val winReason: String,
    val moveCount: Int,
    val updatedAt: Long
)
