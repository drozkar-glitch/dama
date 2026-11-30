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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val CheckersVariant.flagIcon: String
    get() = when (this) {
        CheckersVariant.CESKA -> "🇨🇿"
        CheckersVariant.ZRAVA -> "🔄"
        CheckersVariant.AMERICKA -> "🇺🇸"
        CheckersVariant.POLSKA -> "🌍"
        CheckersVariant.RUSKA -> "⚡"
    }

val CheckersVariant.tabTitle: String
    get() = when (this) {
        CheckersVariant.CESKA -> "Česká"
        CheckersVariant.ZRAVA -> "Žravá"
        CheckersVariant.AMERICKA -> "Americká"
        CheckersVariant.POLSKA -> "Polská"
        CheckersVariant.RUSKA -> "Ruská"
    }

val CheckersVariant.boardLabel: String
    get() = if (boardSize == 10) "10×10" else "8×8"

@Composable
fun VariantSegmentedBar(
    selectedVariant: CheckersVariant,
    onSelectVariant: (CheckersVariant) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CheckersVariant.entries.forEach { variant ->
                val isSelected = (variant == selectedVariant)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.Transparent
                    },
                    shadowElevation = if (isSelected) 2.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectVariant(variant) }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = variant.flagIcon,
                            fontSize = 13.sp,
                            lineHeight = 14.sp
                        )
                        Text(
                            text = variant.tabTitle,
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

private enum class OnlineSubTab(val label: String) {
    TABLES("🌐 Online stoly"),
    LEADERBOARD("🏆 Žebříčky")
}

private enum class RankingFilter(val label: String, val botDifficulty: BotDifficulty?) {
    ELO("Celkové ELO", null),
    BOT1("Začátečník", BotDifficulty.EASY),
    BOT2("Pokročilý", BotDifficulty.MEDIUM),
    BOT3("Mistr", BotDifficulty.HARD),
    BOT4("Velmistr", BotDifficulty.EXPERT)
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
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Karta uctu hrace
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (account == null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MiniPieceBadge(color = PieceColor.WHITE, isKing = true, size = 32.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Hráčský účet Dáma PM",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Žebříčky jsou volně přístupné. Pro online stoly 1v1 a ukládání výher se přihlas.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Button(
                        onClick = onRequireAuth,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "Přihlásit se / Registrovat účet",
                            fontWeight = FontWeight.Bold,
                            softWrap = false,
                            maxLines = 1
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            MiniPieceBadge(color = PieceColor.WHITE, isKing = true, size = 34.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = account.nick,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val botTotalWins =
                                    account.bot1Wins + account.bot2Wins + account.bot3Wins + account.bot4Wins
                                Text(
                                    text = "Online ${account.onlineWins}V/${account.onlineLosses}P/${account.onlineDraws}R • AI výhry: $botTotalWins",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "ELO ${account.elo}",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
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
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Odhlásit", softWrap = false, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { showDeleteConfirm = true },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Smazat účet", softWrap = false, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Segmentovy prepinac Online stoly vs Zebricky
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OnlineSubTab.entries.forEach { tab ->
                    val selected = (subTab == tab)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { subTab = tab }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Text(
                                text = tab.label,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                        }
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
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Založit nový stůl (člověk proti člověku)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    VariantSegmentedBar(
                        selectedVariant = newRoomVariant,
                        onSelectVariant = { newRoomVariant = it }
                    )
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
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = "➕ Založit stůl • ${newRoomVariant.tabTitle}",
                                fontWeight = FontWeight.Bold,
                                softWrap = false,
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = { scope.launch { refreshData() } },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("🔄 Obnovit", softWrap = false, maxLines = 1)
                        }
                    }
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                item {
                    FilterChip(
                        selected = (tableVariantFilter == null),
                        onClick = { tableVariantFilter = null },
                        label = { Text("Všechny hry") }
                    )
                }
                items(CheckersVariant.entries) { v ->
                    FilterChip(
                        selected = (tableVariantFilter == v),
                        onClick = { tableVariantFilter = v },
                        label = { Text("${v.flagIcon} ${v.tabTitle}") }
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
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Momentálně tu nečeká žádný otevřený stůl. Založ stůl nahoře a pozvi soupeře!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                visibleTables.forEach { room ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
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
                                    text = "${room.variant.flagIcon} ${room.variant.fullTitle}",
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
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(
                                        text = if (isParticipant) "Do hry" else "Přisednout",
                                        softWrap = false,
                                        maxLines = 1
                                    )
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
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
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
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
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
                                        text = "${favVar.flagIcon} ${favVar.tabTitle} • Online ${item.onlineWins}V/${item.onlineLosses}P",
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
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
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
    val oppColor = myColor.opposite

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

    val oppName = if (isHost) {
        room.guestNick.ifBlank { "Čeká se na soupeře..." }
    } else {
        room.hostNick
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = if (boardState.turn == oppColor && room.status == "PLAYING") 1.5.dp else 1.dp,
                color = if (boardState.turn == oppColor && room.status == "PLAYING") {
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
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    MiniPieceBadge(color = oppColor, isKing = boardState.countKings(oppColor) > 0, size = 26.dp)
                    Column {
                        Text(
                            text = oppName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${boardState.countPieces(oppColor)} kamenů • ${boardState.countKings(oppColor)} dam",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = "${room.variant.flagIcon} ${room.variant.tabTitle}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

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

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = if (boardState.turn == myColor && room.status == "PLAYING") 1.5.dp else 1.dp,
                color = if (boardState.turn == myColor && room.status == "PLAYING") {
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
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    MiniPieceBadge(color = myColor, isKing = boardState.countKings(myColor) > 0, size = 26.dp)
                    Column {
                        Text(
                            text = "${account.nick} (${myColor.labelCz})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${boardState.countPieces(myColor)} kamenů • ${boardState.countKings(myColor)} dam",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                val stateLabel = when {
                    room.status == "WAITING" -> "⏳ Čekání"
                    boardState.outcome != GameOutcome.ONGOING -> "🏁 Konec"
                    mandatoryOrigins.isNotEmpty() -> "⚡ Povinný skok"
                    boardState.turn == myColor -> "🟢 Jsi na tahu"
                    else -> "⌛ Tah soupeře"
                }
                Text(
                    text = stateLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (boardState.outcome != GameOutcome.ONGOING) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
            ) {
                Text(
                    text = "🏁 ${boardState.outcomeReason}",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        OutlinedButton(
            onClick = {
                scope.launch {
                    FirebaseClient.resignOrCloseTable(room, account.nick)
                    onExitRoom()
                }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .heightIn(min = 48.dp)
        ) {
            Text(
                text = when (room.status) {
                    "WAITING" -> "Zrušit stůl a odejít"
                    "PLAYING" -> "Vzdát partii a odejít"
                    else -> "Zpět do online haly"
                },
                fontWeight = FontWeight.SemiBold,
                softWrap = false,
                maxLines = 1
            )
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
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(false to "Přihlášení", true to "Registrace").forEach { (regMode, label) ->
                            val selected = (isRegister == regMode)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        isRegister = regMode
                                        errorText = null
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) {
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
                }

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
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text("🔑 Vyplnit uložený účet", softWrap = false, maxLines = 1)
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
