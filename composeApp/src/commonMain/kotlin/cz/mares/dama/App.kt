package cz.mares.dama

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private enum class MainSection {
    LOCAL_GAME,
    ONLINE_HUB
}

@Composable
fun App() {
    DamaTheme {
        val credentialBridge = rememberCredentialBridge()

        var mainSection by remember { mutableStateOf(MainSection.LOCAL_GAME) }
        var selectedVariant by remember { mutableStateOf(CheckersVariant.CESKA) }
        var localPlayMode by remember { mutableStateOf(LocalPlayMode.VS_BOT) }
        var botDifficulty by remember { mutableStateOf(BotDifficulty.MEDIUM) }
        var humanColor by remember { mutableStateOf(PieceColor.WHITE) }
        var manualFlip by remember { mutableStateOf(false) }
        var showRulesCard by remember { mutableStateOf(false) }

        var boardState by remember {
            mutableStateOf(CheckersEngine.createInitialState(CheckersVariant.CESKA))
        }
        var undoStack by remember { mutableStateOf<List<GameBoardState>>(emptyList()) }
        var selectedWaypoints by remember { mutableStateOf<List<BoardPos>>(emptyList()) }
        var botThinking by remember { mutableStateOf(false) }
        var botResultRecordedForGame by remember { mutableStateOf(false) }

        var currentAccount by remember { mutableStateOf<PlayerAccount?>(null) }
        var showAuthDialog by remember { mutableStateOf(false) }

        fun startFreshGame(
            variant: CheckersVariant = selectedVariant,
            mode: LocalPlayMode = localPlayMode,
            playerSide: PieceColor = humanColor
        ) {
            selectedVariant = variant
            localPlayMode = mode
            humanColor = playerSide
            boardState = CheckersEngine.createInitialState(variant)
            undoStack = emptyList()
            selectedWaypoints = emptyList()
            botThinking = false
            botResultRecordedForGame = false
        }

        // Obnova prihlaseneho uctu z lokalni mezipameti po startu
        LaunchedEffect(Unit) {
            val restored = FirebaseClient.restoreSession()
            if (restored != null) {
                currentAccount = restored
            }
        }

        // Tah AI bota na pozadi
        val isBotsTurn = mainSection == MainSection.LOCAL_GAME &&
            localPlayMode == LocalPlayMode.VS_BOT &&
            boardState.outcome == GameOutcome.ONGOING &&
            boardState.turn != humanColor

        LaunchedEffect(boardState, localPlayMode, humanColor, botDifficulty, mainSection) {
            if (isBotsTurn) {
                botThinking = true
                delay(240L)
                val snapshot = boardState
                val aiMove = CheckersAi.chooseBestMove(snapshot, botDifficulty)
                if (aiMove != null && boardState === snapshot) {
                    boardState = CheckersEngine.applyTurnMove(snapshot, aiMove)
                    PlatformBridge.performHaptic()
                }
                botThinking = false
            } else {
                botThinking = false
            }
        }

        // Automaticky zapis vysledku proti AI botovi pro prihlaseneho hrace
        LaunchedEffect(boardState.outcome) {
            val acc = currentAccount
            if (acc != null &&
                localPlayMode == LocalPlayMode.VS_BOT &&
                boardState.outcome != GameOutcome.ONGOING &&
                !botResultRecordedForGame
            ) {
                botResultRecordedForGame = true
                val playerWon =
                    (boardState.outcome == GameOutcome.WHITE_WINS && humanColor == PieceColor.WHITE) ||
                        (boardState.outcome == GameOutcome.BLACK_WINS && humanColor == PieceColor.BLACK)
                val updated = FirebaseClient.recordBotGameResult(
                    account = acc,
                    difficulty = botDifficulty,
                    variant = selectedVariant,
                    playerWon = playerWon
                )
                currentAccount = updated
            }
        }

        val boardFlipped = if (localPlayMode == LocalPlayMode.VS_BOT) {
            (humanColor == PieceColor.BLACK) xor manualFlip
        } else {
            manualFlip
        }

        val canHumanAct = boardState.outcome == GameOutcome.ONGOING &&
            !botThinking &&
            (localPlayMode == LocalPlayMode.TWO_PLAYERS || boardState.turn == humanColor)

        val legalMoves = remember(boardState, canHumanAct) {
            if (canHumanAct) CheckersEngine.getLegalTurnMoves(boardState) else emptyList()
        }

        val chainPreview = remember(boardState, selectedWaypoints, legalMoves) {
            CheckersEngine.buildJumpChainPreview(boardState, selectedWaypoints, legalMoves)
        }

        val displayedCells = chainPreview?.previewCells ?: boardState.cells
        val activeSelectedSquare = chainPreview?.currentPiecePos ?: selectedWaypoints.firstOrNull()
        val mandatoryOrigins = remember(legalMoves) {
            if (legalMoves.any { it.isCapture }) legalMoves.map { it.origin }.toSet() else emptySet()
        }
        val greenTargets = remember(selectedWaypoints, legalMoves, chainPreview) {
            when {
                chainPreview != null -> chainPreview.nextTargets
                selectedWaypoints.size == 1 -> {
                    val orig = selectedWaypoints.first()
                    legalMoves.filter { it.origin == orig }
                        .mapNotNull { it.waypoints.getOrNull(1) }
                        .toSet()
                }
                else -> emptySet()
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                // Horni lista aplikace
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MiniPieceBadge(color = PieceColor.WHITE, isKing = true, size = 30.dp)
                        Column {
                            Text(
                                text = "Dáma PM",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = selectedVariant.fullTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = (mainSection == MainSection.LOCAL_GAME),
                            onClick = { mainSection = MainSection.LOCAL_GAME },
                            label = { Text("Hra") }
                        )
                        FilterChip(
                            selected = (mainSection == MainSection.ONLINE_HUB),
                            onClick = { mainSection = MainSection.ONLINE_HUB },
                            label = {
                                Text(
                                    if (currentAccount != null) {
                                        "🌐 ${currentAccount?.nick}"
                                    } else {
                                        "🌐 Online"
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }

                if (mainSection == MainSection.ONLINE_HUB) {
                    OnlineHubScreen(
                        account = currentAccount,
                        defaultVariant = selectedVariant,
                        onRequireAuth = { showAuthDialog = true },
                        onLogout = {
                            FirebaseClient.clearCachedCredentials()
                            currentAccount = null
                        },
                        onAccountDeleted = {
                            currentAccount = null
                        },
                        onAccountUpdated = { updated ->
                            currentAccount = updated
                        }
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // 5 prepinacu her (Ceska, Zrava, Americka, Polska 10x10, Ruska)
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(CheckersVariant.entries) { variant ->
                                FilterChip(
                                    selected = (selectedVariant == variant),
                                    onClick = {
                                        if (selectedVariant != variant) {
                                            startFreshGame(variant = variant)
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = "${variant.badge} ${variant.shortTitle}",
                                            fontWeight = if (selectedVariant == variant) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.Normal
                                            }
                                        )
                                    }
                                )
                            }
                        }

                        // Nastaveni rezimu (Proti AI / 2 hraci, sila bota a pravidla)
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        LocalPlayMode.entries.forEach { mode ->
                                            FilterChip(
                                                selected = (localPlayMode == mode),
                                                onClick = {
                                                    if (localPlayMode != mode) {
                                                        startFreshGame(mode = mode)
                                                    }
                                                },
                                                label = { Text(mode.title) }
                                            )
                                        }
                                    }
                                    TextButton(onClick = { showRulesCard = !showRulesCard }) {
                                        Text(if (showRulesCard) "Skrýt pravidla" else "📖 Pravidla")
                                    }
                                }

                                if (localPlayMode == LocalPlayMode.VS_BOT) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        items(BotDifficulty.entries) { diff ->
                                            FilterChip(
                                                selected = (botDifficulty == diff),
                                                onClick = { botDifficulty = diff },
                                                label = { Text(diff.title) }
                                            )
                                        }
                                        item {
                                            FilterChip(
                                                selected = (humanColor == PieceColor.BLACK),
                                                onClick = {
                                                    val nextSide = humanColor.opposite
                                                    startFreshGame(playerSide = nextSide)
                                                },
                                                label = {
                                                    Text("Barva: ${humanColor.labelCz}")
                                                }
                                            )
                                        }
                                    }
                                }

                                if (showRulesCard) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = selectedVariant.rulesSummary,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Horni hrac (souper / horni strana desky)
                        val topSideColor = if (boardFlipped) PieceColor.WHITE else PieceColor.BLACK
                        val bottomSideColor = topSideColor.opposite

                        PlayerStatusStrip(
                            color = topSideColor,
                            name = labelForSide(
                                color = topSideColor,
                                mode = localPlayMode,
                                humanColor = humanColor,
                                botDifficulty = botDifficulty,
                                account = currentAccount
                            ),
                            piecesCount = boardState.countPieces(topSideColor),
                            kingsCount = boardState.countKings(topSideColor),
                            isTurn = boardState.outcome == GameOutcome.ONGOING && boardState.turn == topSideColor,
                            isThinking = botThinking && boardState.turn == topSideColor
                        )

                        // Sachovnice roztazena na plnou sirku obrazovky s presne ctvercovou vyskou
                        BoxWithConstraints(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            val useCompactLandscape = maxWidth > 540.dp && maxWidth > maxHeight * 0.85f
                            val boardModifier = if (useCompactLandscape) {
                                Modifier
                                    .width((maxHeight - 140.dp).coerceAtLeast(280.dp))
                                    .aspectRatio(1f)
                            } else {
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                            }

                            CheckersBoardView(
                                boardSize = boardState.boardSize,
                                cells = displayedCells,
                                flipped = boardFlipped,
                                selectedSquare = activeSelectedSquare,
                                mandatoryOrigins = mandatoryOrigins,
                                greenTargetSquares = greenTargets,
                                markedCapturedSquares = chainPreview?.markedCaptured ?: emptySet(),
                                lastMoveFrom = boardState.lastMoveFrom,
                                lastMoveTo = boardState.lastMoveTo,
                                onSquareTap = { tappedPos ->
                                    if (!canHumanAct) return@CheckersBoardView
                                    val result = resolveBoardTapSelection(
                                        tapped = tappedPos,
                                        currentWaypoints = selectedWaypoints,
                                        legalMoves = legalMoves
                                    )
                                    selectedWaypoints = result.updatedWaypoints
                                    val chosenMove = result.completedMove
                                    if (chosenMove != null) {
                                        PlatformBridge.performHaptic()
                                        undoStack = (undoStack + boardState).takeLast(40)
                                        boardState = CheckersEngine.applyTurnMove(boardState, chosenMove)
                                    } else if (result.updatedWaypoints.isNotEmpty()) {
                                        PlatformBridge.performHaptic()
                                    }
                                },
                                modifier = boardModifier
                            )
                        }

                        // Spodni hrac (hrac u spodni hrany desky)
                        PlayerStatusStrip(
                            color = bottomSideColor,
                            name = labelForSide(
                                color = bottomSideColor,
                                mode = localPlayMode,
                                humanColor = humanColor,
                                botDifficulty = botDifficulty,
                                account = currentAccount
                            ),
                            piecesCount = boardState.countPieces(bottomSideColor),
                            kingsCount = boardState.countKings(bottomSideColor),
                            isTurn = boardState.outcome == GameOutcome.ONGOING && boardState.turn == bottomSideColor,
                            isThinking = botThinking && boardState.turn == bottomSideColor,
                            extraRightText = when {
                                mandatoryOrigins.isNotEmpty() -> "⚡ Povinný skok"
                                boardState.lastMoveNotation != null -> "Tah: ${boardState.lastMoveNotation}"
                                else -> null
                            }
                        )

                        // Banner konce hry
                        if (boardState.outcome != GameOutcome.ONGOING) {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val titleText = when (boardState.outcome) {
                                        GameOutcome.WHITE_WINS -> "🏆 Vítězí Bílý!"
                                        GameOutcome.BLACK_WINS -> "🏆 Vítězí Černý!"
                                        GameOutcome.DRAW -> "🤝 Remíza!"
                                        GameOutcome.ONGOING -> ""
                                    }
                                    Text(
                                        text = titleText,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = boardState.outcomeReason,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Button(
                                        onClick = { startFreshGame() },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Hrát znovu")
                                    }
                                }
                            }
                        }

                        // Ovladaci tlacitka partie
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                enabled = undoStack.isNotEmpty() && !botThinking,
                                onClick = {
                                    selectedWaypoints = emptyList()
                                    if (undoStack.isNotEmpty()) {
                                        boardState = undoStack.last()
                                        undoStack = undoStack.dropLast(1)
                                        botResultRecordedForGame = false
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("↩️ Zpět")
                            }
                            OutlinedButton(
                                onClick = { manualFlip = !manualFlip },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("🔄 Otočit")
                            }
                            Button(
                                onClick = { startFreshGame() },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("🆕 Nová")
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "© 2026 Created by Pavel Mareš",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(bottom = 8.dp)
                        )
                    }
                }
            }
        }

        if (showAuthDialog) {
            AccountAuthDialog(
                credentialBridge = credentialBridge,
                onDismiss = { showAuthDialog = false },
                onAuthenticated = { acc ->
                    currentAccount = acc
                    showAuthDialog = false
                }
            )
        }
    }
}

private fun labelForSide(
    color: PieceColor,
    mode: LocalPlayMode,
    humanColor: PieceColor,
    botDifficulty: BotDifficulty,
    account: PlayerAccount?
): String {
    return if (mode == LocalPlayMode.TWO_PLAYERS) {
        "${color.labelCz} hráč"
    } else if (color == humanColor) {
        account?.nick ?: "Ty (${color.labelCz})"
    } else {
        "AI ${botDifficulty.title} (${botDifficulty.eloLabel})"
    }
}

@Composable
private fun PlayerStatusStrip(
    color: PieceColor,
    name: String,
    piecesCount: Int,
    kingsCount: Int,
    isTurn: Boolean,
    isThinking: Boolean,
    extraRightText: String? = null
) {
    val containerColor = if (isTurn) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                MiniPieceBadge(color = color, isKing = kingsCount > 0, size = 24.dp)
                Column {
                    Text(
                        text = name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$piecesCount kamenů • $kingsCount dam",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isThinking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = "Přemýšlí...",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                } else if (extraRightText != null) {
                    Text(
                        text = extraRightText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else if (isTurn) {
                    Text(
                        text = "Na tahu",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
