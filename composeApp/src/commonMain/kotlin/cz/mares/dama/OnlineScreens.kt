package cz.mares.dama

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class OnlineSubTab(val label: String) {
    TABLES("🌐 Online stoly (1v1)"),
    LEADERBOARD("🏆 Žebříčky")
}

private enum class RankingFilter(val label: String, val botDifficulty: BotDifficulty?) {
    ELO("Celkové ELO", null),
    BOT1("Bot: Začátečník", BotDifficulty.EASY),
    BOT2("Bot: Pokročilý", BotDifficulty.MEDIUM),
    BOT3("Bot: Mistr", BotDifficulty.HARD),
    BOT4("Bot: Velmistr", BotDifficulty.EXPERT)
}

@Composable
fun OnlineHubScreen(
    account: PlayerAccount?,
    defaultVariant: CheckersVariant,
    onRequireAuth: () -> Unit,
    onLogout: () -> Unit,
    onAccountDeleted: () -> Unit,
    onAccountUpdated: (PlayerAccount) -> Unit
) {
    val scope = rememberCoroutineScope()
    var subTab by remember { mutableStateOf(OnlineSubTab.TABLES) }
    var tableVariantFilter by remember { mutableStateOf<CheckersVariant?>(null) }
    var newRoomVariant by remember { mutableStateOf(defaultVariant) }
    var tables by remember { mutableStateOf<List<OnlineTableRoom>>(emptyList()) }
    var leaderboard by remember { mutableStateOf<List<LeaderboardEntry>>(emptyList()) }
    var rankingFilter by remember { mutableStateOf(RankingFilter.ELO) }
    var loading by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var activeRoom by remember { mutableStateOf<OnlineTableRoom?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    suspend fun refreshData() {
        loading = true
        tables = FirebaseClient.fetchOpenTables()
        leaderboard = FirebaseClient.fetchLeaderboard()
        loading = false
    }

    LaunchedEffect(subTab, activeRoom) {
        if (activeRoom == null) {
            refreshData()
            while (activeRoom == null && subTab == OnlineSubTab.TABLES) {
                delay(5000L)
                tables = FirebaseClient.fetchOpenTables()
            }
        }
    }

    val currentRoom = activeRoom
    if (currentRoom != null && account != null) {
        ActiveOnlineTableGame(
            initialRoom = currentRoom,
            account = account,
            onAccountUpdated = onAccountUpdated,
            onExitRoom = {
                activeRoom = null
                scope.launch { refreshData() }
            }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Karta uctu hrace
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (account == null) {
                    Text(
                        text = "Účet hráče pro online stoly",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Žebříčky jsou veřejné, ale pro hru člověk proti člověku u online stolu a zápis vlastních výsledků je nutná registrace nebo přihlášení.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onRequireAuth,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Přihlásit se / Registrovat účet")
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "👑 ${account.nick}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "ELO ${account.elo} • Online: ${account.onlineWins}V / ${account.onlineLosses}P / ${account.onlineDraws}R",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val botTotalWins =
                                account.bot1Wins + account.bot2Wins + account.bot3Wins + account.bot4Wins
                            Text(
                                text = "Výhry nad AI: $botTotalWins (${account.bot1Wins}/${account.bot2Wins}/${account.bot3Wins}/${account.bot4Wins})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onLogout,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Odhlásit")
                        }
                        OutlinedButton(
                            onClick = { showDeleteConfirm = true },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Smazat účet")
                        }
                    }
                }
            }
        }

        // Prepinac Online stoly vs Zebricky
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OnlineSubTab.entries.forEach { tab ->
                val selected = (subTab == tab)
                if (selected) {
                    Button(
                        onClick = { subTab = tab },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    OutlinedButton(
                        onClick = { subTab = tab },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        statusMessage?.let { msg ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        if (subTab == OnlineSubTab.TABLES) {
            // Zalozeni noveho online stolu s volbou varianty
            Card(
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Založit nový stůl (člověk vs. člověk)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        items(CheckersVariant.entries) { v ->
                            FilterChip(
                                selected = (newRoomVariant == v),
                                onClick = { newRoomVariant = v },
                                label = { Text("${v.badge} ${v.shortTitle}") }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (account == null) {
                                    onRequireAuth()
                                } else {
                                    scope.launch {
                                        loading = true
                                        statusMessage = null
                                        val res = FirebaseClient.createTable(account, newRoomVariant)
                                        loading = false
                                        res.onSuccess { created ->
                                            activeRoom = created
                                        }.onFailure { err ->
                                            statusMessage = err.message ?: "Chyba založení stolu."
                                        }
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("➕ Založit stůl (${newRoomVariant.shortTitle})")
                        }
                        OutlinedButton(
                            onClick = { scope.launch { refreshData() } },
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("🔄")
                        }
                    }
                }
            }

            // Filtr zobrazenych stolu
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    FilterChip(
                        selected = (tableVariantFilter == null),
                        onClick = { tableVariantFilter = null },
                        label = { Text("Všechny varianty") }
                    )
                }
                items(CheckersVariant.entries) { v ->
                    FilterChip(
                        selected = (tableVariantFilter == v),
                        onClick = { tableVariantFilter = v },
                        label = { Text(v.shortTitle) }
                    )
                }
            }

            val visibleTables = tables.filter {
                (tableVariantFilter == null || it.variant == tableVariantFilter) &&
                    it.status != "FINISHED"
            }

            if (loading && visibleTables.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            } else if (visibleTables.isEmpty()) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Momentálně tu nečeká žádný otevřený stůl. Založ první stůl nahoře a pozvi soupeře!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                visibleTables.forEach { room ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${room.variant.badge} ${room.variant.fullTitle}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                val guestInfo = if (room.guestNick.isBlank()) {
                                    "čeká na soupeře..."
                                } else {
                                    "vs. ${room.guestNick} (${room.moveCount} tahů)"
                                }
                                Text(
                                    text = "⚪ ${room.hostNick} • $guestInfo",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            val isParticipant = account != null && (
                                room.hostNick.equals(account.nick, ignoreCase = true) ||
                                    room.guestNick.equals(account.nick, ignoreCase = true)
                                )
                            val canJoin = room.status == "WAITING" || isParticipant
                            if (canJoin) {
                                Button(
                                    onClick = {
                                        if (account == null) {
                                            onRequireAuth()
                                        } else {
                                            scope.launch {
                                                val res = FirebaseClient.joinTable(room.id, account)
                                                res.onSuccess { joined ->
                                                    activeRoom = joined
                                                }.onFailure { err ->
                                                    statusMessage = err.message
                                                }
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(if (isParticipant) "Do hry" else "Přisednout")
                                }
                            } else {
                                Text(
                                    text = "Hraje se",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Zebricky dle sily bota i online ELO
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(RankingFilter.entries) { rf ->
                    FilterChip(
                        selected = (rankingFilter == rf),
                        onClick = { rankingFilter = rf },
                        label = { Text(rf.label) }
                    )
                }
            }

            val sortedEntries = remember(leaderboard, rankingFilter) {
                val botDiff = rankingFilter.botDifficulty
                if (botDiff == null) {
                    leaderboard.sortedByDescending { it.elo }
                } else {
                    leaderboard.sortedWith(
                        compareByDescending<LeaderboardEntry> { it.winsForBot(botDiff) }
                            .thenByDescending { it.elo }
                    )
                }
            }

            if (loading && sortedEntries.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            } else if (sortedEntries.isEmpty()) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Žebříček je zatím prázdný. Přihlas se a odehraj první partii!",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                sortedEntries.take(50).forEachIndexed { idx, item ->
                    val medal = when (idx) {
                        0 -> "🥇"
                        1 -> "🥈"
                        2 -> "🥉"
                        else -> "#${idx + 1}"
                    }
                    val favVar = CheckersVariant.fromId(item.favoriteVariant)
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = medal,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    modifier = Modifier.width(36.dp)
                                )
                                Column {
                                    Text(
                                        text = item.nick,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    Text(
                                        text = "${favVar.badge} ${favVar.shortTitle} • Online ${item.onlineWins}V/${item.onlineLosses}P",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            val botDiff = rankingFilter.botDifficulty
                            Text(
                                text = if (botDiff == null) {
                                    "ELO ${item.elo}"
                                } else {
                                    "${item.winsForBot(botDiff)} výher"
                                },
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "© 2026 Created by Pavel Mareš",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }

    if (showDeleteConfirm && account != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Smazat účet hráče?") },
            text = {
                Text(
                    "Opravdu chceš trvale smazat účet „${account.nick}“ včetně všech výsledků v žebříčku Dáma PM? Tuto akci nelze vrátit."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val acc = account
                        showDeleteConfirm = false
                        scope.launch {
                            FirebaseClient.deleteAccount(acc)
                            onAccountDeleted()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Trvale smazat")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Zrušit")
                }
            }
        )
    }
}

@Composable
private fun ActiveOnlineTableGame(
    initialRoom: OnlineTableRoom,
    account: PlayerAccount,
    onAccountUpdated: (PlayerAccount) -> Unit,
    onExitRoom: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var room by remember(initialRoom.id) { mutableStateOf(initialRoom) }
    var selectedWaypoints by remember(initialRoom.id) { mutableStateOf<List<BoardPos>>(emptyList()) }
    var recordedOutcome by remember(initialRoom.id) { mutableStateOf(false) }
    var submittingMove by remember { mutableStateOf(false) }

    val isHost = room.hostNick.equals(account.nick, ignoreCase = true)
    val myColor = if (isHost) PieceColor.WHITE else PieceColor.BLACK

    val boardState = remember(
        room.boardCode,
        room.lastFrom,
        room.lastTo,
        room.lastNotation,
        room.winner,
        room.winReason
    ) {
        CheckersEngine.decodeState(
            variant = room.variant,
            code = room.boardCode,
            lastFromIdx = room.lastFrom,
            lastToIdx = room.lastTo,
            lastNotation = room.lastNotation,
            winnerFlag = room.winner,
            winReason = room.winReason
        )
    }

    LaunchedEffect(room.id) {
        while (true) {
            delay(2200L)
            val fresh = FirebaseClient.fetchTable(room.id)
            if (fresh == null) {
                onExitRoom()
                break
            }
            room = fresh
        }
    }

    LaunchedEffect(room.status, room.winner) {
        if (room.status == "FINISHED" && room.winner != "NONE" && !recordedOutcome) {
            recordedOutcome = true
            val scoreFactor = when {
                room.winner == "DRAW" -> 0.5
                (room.winner == "WHITE" && myColor == PieceColor.WHITE) ||
                    (room.winner == "BLACK" && myColor == PieceColor.BLACK) -> 1.0
                else -> 0.0
            }
            val updated = FirebaseClient.recordOnlinePvpResult(
                account = account,
                opponentElo = 1200,
                scoreFactor = scoreFactor,
                variant = room.variant
            )
            onAccountUpdated(updated)
        }
    }

    val canAct = room.status == "PLAYING" &&
        boardState.outcome == GameOutcome.ONGOING &&
        boardState.turn == myColor &&
        !submittingMove

    val legalMoves = remember(boardState, canAct) {
        if (canAct) CheckersEngine.getLegalTurnMoves(boardState) else emptyList()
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
                legalMoves.filter { it.origin == orig }.mapNotNull { it.waypoints.getOrNull(1) }.toSet()
            }
            else -> emptySet()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "${room.variant.badge} ${room.variant.fullTitle}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                val oppName = if (isHost) {
                    room.guestNick.ifBlank { "Čekání na soupeře..." }
                } else {
                    room.hostNick
                }
                Text(
                    text = "Soupeř: $oppName • Hraješ za: ${myColor.labelCz}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                val stateLabel = when {
                    room.status == "WAITING" -> "⏳ Čeká se, až přisedne soupeř..."
                    boardState.outcome != GameOutcome.ONGOING -> "🏁 ${boardState.outcomeReason}"
                    boardState.turn == myColor -> "🟢 Jsi na tahu!"
                    else -> "⌛ Tah soupeře..."
                }
                Text(
                    text = stateLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Sachovnice na plnou sirku displeje s presne ctvercovou vyskou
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
                flipped = (myColor == PieceColor.BLACK),
                selectedSquare = activeSelectedSquare,
                mandatoryOrigins = mandatoryOrigins,
                greenTargetSquares = greenTargets,
                markedCapturedSquares = chainPreview?.markedCaptured ?: emptySet(),
                lastMoveFrom = boardState.lastMoveFrom,
                lastMoveTo = boardState.lastMoveTo,
                onSquareTap = { tapped ->
                    if (!canAct) return@CheckersBoardView
                    val result = resolveBoardTapSelection(
                        tapped = tapped,
                        currentWaypoints = selectedWaypoints,
                        legalMoves = legalMoves
                    )
                    selectedWaypoints = result.updatedWaypoints
                    val chosenMove = result.completedMove
                    if (chosenMove != null) {
                        PlatformBridge.performHaptic()
                        val nextState = CheckersEngine.applyTurnMove(boardState, chosenMove)
                        submittingMove = true
                        scope.launch {
                            FirebaseClient.pushTableMove(room.id, nextState)
                            val updatedRoom = FirebaseClient.fetchTable(room.id)
                            if (updatedRoom != null) room = updatedRoom
                            submittingMove = false
                        }
                    } else if (result.updatedWaypoints.isNotEmpty()) {
                        PlatformBridge.performHaptic()
                    }
                },
                modifier = boardModifier
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        FirebaseClient.resignOrCloseTable(room, account.nick)
                        onExitRoom()
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    when (room.status) {
                        "WAITING" -> "Zrušit stůl"
                        "PLAYING" -> "Vzdát a odejít"
                        else -> "Zpět ke stolům"
                    }
                )
            }
        }
    }
}

data class TapSelectionOutcome(
    val updatedWaypoints: List<BoardPos>,
    val completedMove: CheckersTurnMove? = null
)

fun resolveBoardTapSelection(
    tapped: BoardPos,
    currentWaypoints: List<BoardPos>,
    legalMoves: List<CheckersTurnMove>
): TapSelectionOutcome {
    if (legalMoves.isEmpty()) return TapSelectionOutcome(emptyList(), null)

    if (currentWaypoints.size >= 2) {
        val candidatePrefix = currentWaypoints + tapped
        val stepMatches = legalMoves.filter {
            it.waypoints.size >= candidatePrefix.size &&
                it.waypoints.subList(0, candidatePrefix.size) == candidatePrefix
        }
        if (stepMatches.size == 1) {
            return TapSelectionOutcome(emptyList(), stepMatches.first())
        }
        if (stepMatches.size > 1) {
            return TapSelectionOutcome(candidatePrefix, null)
        }
        val finalMatches = legalMoves.filter {
            it.waypoints.size >= currentWaypoints.size &&
                it.waypoints.subList(0, currentWaypoints.size) == currentWaypoints &&
                it.destination == tapped
        }
        if (finalMatches.size == 1) {
            return TapSelectionOutcome(emptyList(), finalMatches.first())
        }
        if (legalMoves.any { it.origin == tapped }) {
            return TapSelectionOutcome(listOf(tapped), null)
        }
        return TapSelectionOutcome(emptyList(), null)
    }

    if (currentWaypoints.size == 1) {
        val origin = currentWaypoints.first()
        if (tapped == origin) {
            return TapSelectionOutcome(emptyList(), null)
        }
        val step1Matches = legalMoves.filter {
            it.origin == origin && it.waypoints.getOrNull(1) == tapped
        }
        if (step1Matches.size == 1) {
            return TapSelectionOutcome(emptyList(), step1Matches.first())
        }
        if (step1Matches.size > 1) {
            return TapSelectionOutcome(listOf(origin, tapped), null)
        }
        val directFinal = legalMoves.filter {
            it.origin == origin && it.destination == tapped
        }
        if (directFinal.size == 1) {
            return TapSelectionOutcome(emptyList(), directFinal.first())
        }
        if (legalMoves.any { it.origin == tapped }) {
            return TapSelectionOutcome(listOf(tapped), null)
        }
        return TapSelectionOutcome(emptyList(), null)
    }

    return if (legalMoves.any { it.origin == tapped }) {
        TapSelectionOutcome(listOf(tapped), null)
    } else {
        TapSelectionOutcome(emptyList(), null)
    }
}

@Composable
fun AccountAuthDialog(
    credentialBridge: CredentialBridge,
    onDismiss: () -> Unit,
    onAuthenticated: (PlayerAccount) -> Unit
) {
    val scope = rememberCoroutineScope()
    var isRegister by remember { mutableStateOf(false) }
    var nick by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var showSecret by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Text(
                text = if (isRegister) "Nová registrace hráče" else "Přihlášení hráče",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = !isRegister,
                        onClick = {
                            isRegister = false
                            errorText = null
                        },
                        label = { Text("Přihlášení") }
                    )
                    FilterChip(
                        selected = isRegister,
                        onClick = {
                            isRegister = true
                            errorText = null
                        },
                        label = { Text("Registrace") }
                    )
                }

                // Tlacitko Spravce hesel vyhradne na Androidu (credentialBridge.isSupported == true)
                if (credentialBridge.isSupported) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val loaded = credentialBridge.loadCredentials()
                                if (loaded != null) {
                                    nick = loaded.first
                                    secret = loaded.second
                                    errorText = null
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("🔑 Vyplnit uložený účet")
                    }
                }

                OutlinedTextField(
                    value = nick,
                    onValueChange = {
                        nick = it
                        errorText = null
                    },
                    label = { Text("Přezdívka (nick)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = secret,
                    onValueChange = {
                        secret = it
                        errorText = null
                    },
                    label = { Text("Heslo nebo PIN (min. 4 znaky)") },
                    singleLine = true,
                    visualTransformation = if (showSecret) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        TextButton(onClick = { showSecret = !showSecret }) {
                            Text(if (showSecret) "Skrýt" else "Zobrazit")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                errorText?.let { err ->
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy,
                onClick = {
                    scope.launch {
                        busy = true
                        errorText = null
                        val res = FirebaseClient.loginOrRegister(
                            rawNick = nick,
                            rawSecret = secret,
                            isRegister = isRegister
                        )
                        busy = false
                        res.onSuccess { acc ->
                            if (credentialBridge.isSupported) {
                                credentialBridge.saveCredentials(acc.nick, secret.trim())
                            }
                            onAuthenticated(acc)
                        }.onFailure { err ->
                            errorText = err.message ?: "Chyba ověření."
                        }
                    }
                }
            ) {
                Text(if (isRegister) "Vytvořit účet" else "Přihlásit")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !busy,
                onClick = onDismiss
            ) {
                Text("Zavřít")
            }
        }
    )
}
