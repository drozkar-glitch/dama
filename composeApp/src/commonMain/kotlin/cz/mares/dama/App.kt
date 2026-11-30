package cz.mares.dama

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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

        var showRulesDialog by remember { mutableStateOf(false) }
        var showMatchSetupDialog by remember { mutableStateOf(false) }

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

        LaunchedEffect(Unit) {
            val restored = FirebaseClient.restoreSession()
            if (restored != null) {
                currentAccount = restored
            }
        }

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
                // Horni kompaktni lista bez orezavani textu
                TopHeaderBar(
                    selectedVariant = selectedVariant,
                    mainSection = mainSection,
                    isLoggedIn = (currentAccount != null),
                    onSelectSection = { mainSection = it },
                    onOpenRules = { showRulesDialog = true }
                )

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
                        // Prehledny 5-sloupcovy prepinac vsech 5 variant damy
                        VariantSegmentedBar(
                            selectedVariant = selectedVariant,
                            onSelectVariant = { variant ->
                                if (selectedVariant != variant) {
                                    startFreshGame(variant = variant)
                                }
                            },
                            modifier = Modifier.padding(horizontal = 10.dp)
                        )

                        val topSideColor = if (boardFlipped) PieceColor.WHITE else PieceColor.BLACK
                        val bottomSideColor = topSideColor.opposite

                        // Horni hrac + tlacitko pro zmenu rezimu / sily AI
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
                            isThinking = botThinking && boardState.turn == topSideColor,
                            actionChipLabel = "⚙️ Změnit",
                            onActionChipClick = { showMatchSetupDialog = true }
                        )

                        // Sachovnice roztazena na plnou sirku displeje s presne ctvercovou vyskou
                        BoxWithConstraints(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            val useCompactLandscape = maxWidth > 540.dp && maxWidth > maxHeight * 0.85f
                            val boardModifier = if (useCompactLandscape) {
                                Modifier
                                    .width((maxHeight - 150.dp).coerceAtLeast(260.dp))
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

                        // Spodni hrac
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
                                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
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
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Button(
                                        onClick = { startFreshGame() },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Odveta", fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1)
                                    }
                                }
                            }
                        }

                        // Spodni ovladaci lista 4 akcnich tlacitek bez lamani slov
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                                shape = RoundedCornerShape(13.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("↩️ Zpět", fontSize = 13.sp, softWrap = false, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { manualFlip = !manualFlip },
                                shape = RoundedCornerShape(13.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("🔄 Otočit", fontSize = 13.sp, softWrap = false, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { showMatchSetupDialog = true },
                                shape = RoundedCornerShape(13.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("⚙️ Soupeř", fontSize = 13.sp, softWrap = false, maxLines = 1)
                            }
                            Button(
                                onClick = { startFreshGame() },
                                shape = RoundedCornerShape(13.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = "🆕 Nová",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    softWrap = false,
                                    maxLines = 1
                                )
                            }
                        }

                        Text(
                            text = "© 2026 Created by Pavel Mareš",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(top = 2.dp, bottom = 6.dp)
                        )
                    }
                }
            }
        }

        if (showMatchSetupDialog) {
            MatchSetupDialog(
                currentMode = localPlayMode,
                currentDifficulty = botDifficulty,
                currentHumanColor = humanColor,
                onDismiss = { showMatchSetupDialog = false },
                onApply = { newMode, newDiff, newColor ->
                    val needsRestart = (newMode != localPlayMode) ||
                        (newMode == LocalPlayMode.VS_BOT && newColor != humanColor)
                    botDifficulty = newDiff
                    if (needsRestart) {
                        startFreshGame(mode = newMode, playerSide = newColor)
                    } else {
                        localPlayMode = newMode
                    }
                    showMatchSetupDialog = false
                }
            )
        }

        if (showRulesDialog) {
            RulesOverviewDialog(
                initialVariant = selectedVariant,
                onDismiss = { showRulesDialog = false }
            )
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

@Composable
private fun TopHeaderBar(
    selectedVariant: CheckersVariant,
    mainSection: MainSection,
    isLoggedIn: Boolean,
    onSelectSection: (MainSection) -> Unit,
    onOpenRules: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            MiniPieceBadge(color = PieceColor.WHITE, isKing = true, size = 30.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Dáma PM",
                    fontSize = 17.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${selectedVariant.tabTitle} dáma • ${selectedVariant.boardLabel}",
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Segmentovy prepinac Hra | Online
            Surface(
                shape = RoundedCornerShape(13.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val gameActive = (mainSection == MainSection.LOCAL_GAME)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (gameActive) MaterialTheme.colorScheme.primary else Color.Transparent,
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectSection(MainSection.LOCAL_GAME) }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Text(
                                text = "Hra",
                                fontSize = 13.sp,
                                fontWeight = if (gameActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (gameActive) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                softWrap = false,
                                maxLines = 1
                            )
                        }
                    }

                    val onlineActive = (mainSection == MainSection.ONLINE_HUB)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (onlineActive) MaterialTheme.colorScheme.primary else Color.Transparent,
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectSection(MainSection.ONLINE_HUB) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            if (isLoggedIn) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (onlineActive) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.tertiary
                                            }
                                        )
                                )
                            }
                            Text(
                                text = "Online",
                                fontSize = 13.sp,
                                fontWeight = if (onlineActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (onlineActive) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                softWrap = false,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Ciste tlacitko Pravidla hry
            Surface(
                shape = RoundedCornerShape(13.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .clickable { onOpenRules() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "📖",
                        fontSize = 17.sp
                    )
                }
            }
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
    extraRightText: String? = null,
    actionChipLabel: String? = null,
    onActionChipClick: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isTurn) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (isTurn) 1.5.dp else 1.dp,
            color = if (isTurn) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                MiniPieceBadge(color = color, isKing = kingsCount > 0, size = 25.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        lineHeight = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$piecesCount kamenů • $kingsCount dam",
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isThinking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = "Přemýšlí...",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        softWrap = false,
                        maxLines = 1
                    )
                } else if (extraRightText != null) {
                    Text(
                        text = extraRightText,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        softWrap = false,
                        maxLines = 1
                    )
                } else if (isTurn) {
                    Text(
                        text = "Na tahu",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        softWrap = false,
                        maxLines = 1
                    )
                }

                if (actionChipLabel != null && onActionChipClick != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onActionChipClick() }
                    ) {
                        Text(
                            text = actionChipLabel,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            softWrap = false,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchSetupDialog(
    currentMode: LocalPlayMode,
    currentDifficulty: BotDifficulty,
    currentHumanColor: PieceColor,
    onDismiss: () -> Unit,
    onApply: (LocalPlayMode, BotDifficulty, PieceColor) -> Unit
) {
    var mode by remember { mutableStateOf(currentMode) }
    var difficulty by remember { mutableStateOf(currentDifficulty) }
    var side by remember { mutableStateOf(currentHumanColor) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Nastavení soupeře a hry",
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Režim hry",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        LocalPlayMode.VS_BOT to "🤖 Proti AI",
                        LocalPlayMode.TWO_PLAYERS to "👥 2 hráči"
                    ).forEach { (itemMode, label) ->
                        val selected = (mode == itemMode)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { mode = itemMode }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    softWrap = false,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                if (mode == LocalPlayMode.VS_BOT) {
                    Text(
                        text = "Síla umělé inteligence",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )

                    val botRows = BotDifficulty.entries.chunked(2)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        botRows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { diff ->
                                    val selected = (difficulty == diff)
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        },
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                            }
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { difficulty = diff }
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = diff.title,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                softWrap = false,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = diff.eloLabel,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                softWrap = false,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = "Tvoje barva kamenů",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PieceColor.entries.forEach { colorOption ->
                            val selected = (side == colorOption)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { side = colorOption }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                ) {
                                    MiniPieceBadge(color = colorOption, isKing = false, size = 20.dp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = colorOption.labelCz,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        softWrap = false,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onApply(mode, difficulty, side) }) {
                Text("Potvrdit", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Zrušit")
            }
        }
    )
}

@Composable
private fun RulesOverviewDialog(
    initialVariant: CheckersVariant,
    onDismiss: () -> Unit
) {
    var inspected by remember { mutableStateOf(initialVariant) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "📖 Pravidla her",
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                VariantSegmentedBar(
                    selectedVariant = inspected,
                    onSelectVariant = { inspected = it }
                )
                Text(
                    text = "${inspected.flagIcon} ${inspected.fullTitle}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = inspected.rulesSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                Text(
                    text = "Tip: Kameny s povinným skokem jsou na šachovnici zvýrazněny zlatým kroužkem a cílová pole zelenými body.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Rozumím")
            }
        }
    )
}
