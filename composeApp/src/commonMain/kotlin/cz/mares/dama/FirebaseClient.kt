package cz.mares.dama

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

object FirebaseClient {

    private const val BASE_URL =
        "https://mares-games-default-rtdb.europe-west1.firebasedatabase.app/dama_pm"

    private const val PREF_SAVED_NICK = "saved_account_nick"
    private const val PREF_SAVED_HASH = "saved_account_hash"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun sanitizeKey(nick: String): String {
        return nick.trim()
            .lowercase()
            .replace(Regex("[^a-z0-9_\\-]"), "_")
            .take(28)
    }

    fun hashSecret(nick: String, secret: String): String {
        val input = "dama_pm_2026:${nick.trim().lowercase()}:${secret.trim()}"
        var h1 = -3750763034362895579L
        var h2 = 5381L
        for (ch in input) {
            val b = ch.code.toLong()
            h1 = (h1 xor b) * 1099511628211L
            h2 = ((h2 shl 5) + h2) xor b
        }
        return h1.toHex16() + h2.toHex16()
    }

    private fun Long.toHex16(): String {
        val hexChars = "0123456789abcdef"
        val out = CharArray(16)
        var v = this
        for (i in 15 downTo 0) {
            out[i] = hexChars[(v and 0xFL).toInt()]
            v = v ushr 4
        }
        return out.concatToString()
    }

    fun loadCachedCredentials(): Pair<String, String>? {
        val nick = PlatformBridge.loadString(PREF_SAVED_NICK)?.takeIf { it.isNotBlank() } ?: return null
        val hash = PlatformBridge.loadString(PREF_SAVED_HASH)?.takeIf { it.isNotBlank() } ?: return null
        return nick to hash
    }

    fun saveCachedCredentials(nick: String, passwordHash: String) {
        PlatformBridge.saveString(PREF_SAVED_NICK, nick)
        PlatformBridge.saveString(PREF_SAVED_HASH, passwordHash)
    }

    fun clearCachedCredentials() {
        PlatformBridge.removeKey(PREF_SAVED_NICK)
        PlatformBridge.removeKey(PREF_SAVED_HASH)
    }

    suspend fun restoreSession(): PlayerAccount? {
        val (nick, savedHash) = loadCachedCredentials() ?: return null
        val key = sanitizeKey(nick)
        if (key.isBlank()) return null
        val res = PlatformBridge.httpRequest("GET", "$BASE_URL/accounts/$key.json")
        if (!res.isSuccess || res.body == "null" || res.body.isBlank()) return null
        return try {
            val obj = json.parseToJsonElement(res.body).jsonObject
            val remoteHash = obj.str("passwordHash")
            if (remoteHash != savedHash) return null
            parseAccount(obj, nick, savedHash)
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun loginOrRegister(
        rawNick: String,
        rawSecret: String,
        isRegister: Boolean
    ): Result<PlayerAccount> {
        val cleanNick = rawNick.trim()
        if (cleanNick.length < 3) {
            return Result.failure(IllegalArgumentException("Přezdívka musí mít alespoň 3 znaky."))
        }
        if (rawSecret.trim().length < 4) {
            return Result.failure(IllegalArgumentException("Heslo nebo PIN musí mít alespoň 4 znaky."))
        }
        val key = sanitizeKey(cleanNick)
        if (key.length < 3) {
            return Result.failure(IllegalArgumentException("Přezdívka obsahuje nepovolené znaky."))
        }

        val pwdHash = hashSecret(cleanNick, rawSecret)
        val existingRes = PlatformBridge.httpRequest("GET", "$BASE_URL/accounts/$key.json")
        if (existingRes.errorMessage != null) {
            return Result.failure(IllegalStateException("Nelze se spojit se serverem."))
        }

        val exists = existingRes.body.isNotBlank() && existingRes.body != "null"
        if (isRegister) {
            if (exists) {
                return Result.failure(
                    IllegalStateException("Tato přezdívka je již obsazená. Zvol přihlášení nebo jiný nick.")
                )
            }
            val now = PlatformBridge.currentTimeMillis()
            val account = PlayerAccount(nick = cleanNick, passwordHash = pwdHash)
            val payload = buildAccountJson(account, now, confirmDelete = false)
            val putRes = PlatformBridge.httpRequest(
                method = "PUT",
                url = "$BASE_URL/accounts/$key.json",
                jsonBody = payload.toString()
            )
            if (!putRes.isSuccess) {
                return Result.failure(IllegalStateException("Registrace na serveru selhala (${putRes.statusCode})."))
            }
            syncLeaderboard(account, favoriteVariant = "CESKA")
            saveCachedCredentials(cleanNick, pwdHash)
            return Result.success(account)
        } else {
            if (!exists) {
                return Result.failure(IllegalStateException("Účet s touto přezdívkou neexistuje."))
            }
            val obj = try {
                json.parseToJsonElement(existingRes.body).jsonObject
            } catch (_: Throwable) {
                return Result.failure(IllegalStateException("Neplatná odpověď serveru."))
            }
            val remoteHash = obj.str("passwordHash")
            if (remoteHash != pwdHash) {
                return Result.failure(IllegalArgumentException("Nesprávné heslo nebo PIN."))
            }
            val realNick = obj.str("nick").ifBlank { cleanNick }
            val account = parseAccount(obj, realNick, pwdHash)
            saveCachedCredentials(realNick, pwdHash)
            return Result.success(account)
        }
    }

    suspend fun deleteAccount(account: PlayerAccount): Result<Unit> {
        val key = sanitizeKey(account.nick)
        if (key.isBlank()) return Result.failure(IllegalArgumentException("Neplatný účet."))

        val confirmBody = buildJsonObject {
            put("passwordHash", account.passwordHash)
            put("confirmDelete", true)
            put("updatedAt", PlatformBridge.currentTimeMillis())
        }
        PlatformBridge.httpRequest(
            method = "PATCH",
            url = "$BASE_URL/accounts/$key.json",
            jsonBody = confirmBody.toString()
        )

        val delAcc = PlatformBridge.httpRequest("DELETE", "$BASE_URL/accounts/$key.json")
        PlatformBridge.httpRequest("DELETE", "$BASE_URL/leaderboards/$key.json")

        val tables = fetchOpenTables()
        for (t in tables) {
            if (t.hostNick.equals(account.nick, ignoreCase = true) && t.status == "WAITING") {
                PlatformBridge.httpRequest("DELETE", "$BASE_URL/tables/${t.id}.json")
            }
        }

        clearCachedCredentials()
        return if (delAcc.isSuccess || delAcc.statusCode == 404) {
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("Smazání účtu na serveru se nezdařilo."))
        }
    }

    suspend fun recordBotGameResult(
        account: PlayerAccount,
        difficulty: BotDifficulty,
        variant: CheckersVariant,
        playerWon: Boolean
    ): PlayerAccount {
        val updated = account.copy(
            bot1Wins = account.bot1Wins + if (playerWon && difficulty == BotDifficulty.EASY) 1 else 0,
            bot2Wins = account.bot2Wins + if (playerWon && difficulty == BotDifficulty.MEDIUM) 1 else 0,
            bot3Wins = account.bot3Wins + if (playerWon && difficulty == BotDifficulty.HARD) 1 else 0,
            bot4Wins = account.bot4Wins + if (playerWon && difficulty == BotDifficulty.EXPERT) 1 else 0,
            totalBotGames = account.totalBotGames + 1
        )
        val key = sanitizeKey(updated.nick)
        val body = buildAccountJson(updated, PlatformBridge.currentTimeMillis(), confirmDelete = false)
        PlatformBridge.httpRequest("PATCH", "$BASE_URL/accounts/$key.json", body.toString())
        syncLeaderboard(updated, favoriteVariant = variant.id)
        return updated
    }

    suspend fun recordOnlinePvpResult(
        account: PlayerAccount,
        opponentElo: Int,
        scoreFactor: Double,
        variant: CheckersVariant
    ): PlayerAccount {
        val expected = 1.0 / (1.0 + 10.0.pow((opponentElo - account.elo) / 400.0))
        val delta = (28.0 * (scoreFactor - expected)).roundToInt()
        val newElo = max(800, account.elo + delta)
        val updated = account.copy(
            elo = newElo,
            onlineWins = account.onlineWins + if (scoreFactor > 0.8) 1 else 0,
            onlineLosses = account.onlineLosses + if (scoreFactor < 0.2) 1 else 0,
            onlineDraws = account.onlineDraws + if (scoreFactor in 0.4..0.6) 1 else 0
        )
        val key = sanitizeKey(updated.nick)
        val body = buildAccountJson(updated, PlatformBridge.currentTimeMillis(), confirmDelete = false)
        PlatformBridge.httpRequest("PATCH", "$BASE_URL/accounts/$key.json", body.toString())
        syncLeaderboard(updated, favoriteVariant = variant.id)
        return updated
    }

    private suspend fun syncLeaderboard(account: PlayerAccount, favoriteVariant: String) {
        val key = sanitizeKey(account.nick)
        val payload = buildJsonObject {
            put("nick", account.nick)
            put("elo", account.elo)
            put("onlineWins", account.onlineWins)
            put("onlineLosses", account.onlineLosses)
            put("onlineDraws", account.onlineDraws)
            put("bot1Wins", account.bot1Wins)
            put("bot2Wins", account.bot2Wins)
            put("bot3Wins", account.bot3Wins)
            put("bot4Wins", account.bot4Wins)
            put("totalBotGames", account.totalBotGames)
            put("favoriteVariant", favoriteVariant)
            put("updatedAt", PlatformBridge.currentTimeMillis())
        }
        PlatformBridge.httpRequest(
            method = "PUT",
            url = "$BASE_URL/leaderboards/$key.json",
            jsonBody = payload.toString()
        )
    }

    suspend fun fetchLeaderboard(): List<LeaderboardEntry> {
        val res = PlatformBridge.httpRequest("GET", "$BASE_URL/leaderboards.json")
        if (!res.isSuccess || res.body.isBlank() || res.body == "null") return emptyList()
        return try {
            val root = json.parseToJsonElement(res.body).jsonObject
            val list = ArrayList<LeaderboardEntry>(root.size)
            for ((_, elem) in root) {
                val obj = elem as? JsonObject ?: continue
                val nick = obj.str("nick")
                if (nick.isBlank()) continue
                list.add(
                    LeaderboardEntry(
                        nick = nick,
                        elo = obj.int("elo", 1200),
                        onlineWins = obj.int("onlineWins", 0),
                        onlineLosses = obj.int("onlineLosses", 0),
                        onlineDraws = obj.int("onlineDraws", 0),
                        bot1Wins = obj.int("bot1Wins", 0),
                        bot2Wins = obj.int("bot2Wins", 0),
                        bot3Wins = obj.int("bot3Wins", 0),
                        bot4Wins = obj.int("bot4Wins", 0),
                        totalBotGames = obj.int("totalBotGames", 0),
                        favoriteVariant = obj.str("favoriteVariant").ifBlank { "CESKA" }
                    )
                )
            }
            list.sortedByDescending { it.elo }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    suspend fun fetchOpenTables(): List<OnlineTableRoom> {
        val res = PlatformBridge.httpRequest("GET", "$BASE_URL/tables.json")
        if (!res.isSuccess || res.body.isBlank() || res.body == "null") return emptyList()
        val now = PlatformBridge.currentTimeMillis()
        val staleThresholdMs = 2L * 60L * 60L * 1000L
        return try {
            val root = json.parseToJsonElement(res.body).jsonObject
            val rooms = ArrayList<OnlineTableRoom>()
            for ((key, elem) in root) {
                val obj = elem as? JsonObject ?: continue
                val room = parseTableRoom(key, obj)
                if (now - room.updatedAt > staleThresholdMs && room.status != "PLAYING") {
                    continue
                }
                rooms.add(room)
            }
            rooms.sortedByDescending { it.updatedAt }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    suspend fun createTable(
        hostAccount: PlayerAccount,
        variant: CheckersVariant
    ): Result<OnlineTableRoom> {
        val now = PlatformBridge.currentTimeMillis()
        val tableId = "tbl_${now}_${sanitizeKey(hostAccount.nick)}"
        val initialState = CheckersEngine.createInitialState(variant)
        val boardCode = CheckersEngine.encodeState(initialState)
        val payload = buildJsonObject {
            put("id", tableId)
            put("variant", variant.id)
            put("hostNick", hostAccount.nick)
            put("guestNick", "")
            put("status", "WAITING")
            put("boardCode", boardCode)
            put("turn", "WHITE")
            put("lastFrom", -1)
            put("lastTo", -1)
            put("lastNotation", "")
            put("winner", "NONE")
            put("winReason", "")
            put("moveCount", 0)
            put("updatedAt", now)
        }
        val res = PlatformBridge.httpRequest(
            method = "PUT",
            url = "$BASE_URL/tables/$tableId.json",
            jsonBody = payload.toString()
        )
        return if (res.isSuccess) {
            Result.success(
                OnlineTableRoom(
                    id = tableId,
                    variant = variant,
                    hostNick = hostAccount.nick,
                    guestNick = "",
                    status = "WAITING",
                    boardCode = boardCode,
                    turn = PieceColor.WHITE,
                    lastFrom = -1,
                    lastTo = -1,
                    lastNotation = "",
                    winner = "NONE",
                    winReason = "",
                    moveCount = 0,
                    updatedAt = now
                )
            )
        } else {
            Result.failure(IllegalStateException("Nepodařilo se založit online stůl (${res.statusCode})."))
        }
    }

    suspend fun joinTable(
        tableId: String,
        guestAccount: PlayerAccount
    ): Result<OnlineTableRoom> {
        val current = fetchTable(tableId)
            ?: return Result.failure(IllegalStateException("Stůl již neexistuje."))
        if (current.status != "WAITING" &&
            !current.guestNick.equals(guestAccount.nick, ignoreCase = true) &&
            !current.hostNick.equals(guestAccount.nick, ignoreCase = true)
        ) {
            return Result.failure(IllegalStateException("U tohoto stolu již sedí jiný soupeř."))
        }
        if (current.hostNick.equals(guestAccount.nick, ignoreCase = true)) {
            return Result.success(current)
        }
        val now = PlatformBridge.currentTimeMillis()
        val patch = buildJsonObject {
            put("guestNick", guestAccount.nick)
            put("status", "PLAYING")
            put("updatedAt", now)
        }
        val res = PlatformBridge.httpRequest(
            method = "PATCH",
            url = "$BASE_URL/tables/$tableId.json",
            jsonBody = patch.toString()
        )
        return if (res.isSuccess) {
            Result.success(
                current.copy(
                    guestNick = guestAccount.nick,
                    status = "PLAYING",
                    updatedAt = now
                )
            )
        } else {
            Result.failure(IllegalStateException("Nepodařilo se přisednout ke stolu."))
        }
    }

    suspend fun fetchTable(tableId: String): OnlineTableRoom? {
        val res = PlatformBridge.httpRequest("GET", "$BASE_URL/tables/$tableId.json")
        if (!res.isSuccess || res.body.isBlank() || res.body == "null") return null
        return try {
            val obj = json.parseToJsonElement(res.body).jsonObject
            parseTableRoom(tableId, obj)
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun pushTableMove(
        tableId: String,
        nextState: GameBoardState
    ): Boolean {
        val size = nextState.boardSize
        val fromIdx = nextState.lastMoveFrom?.let { it.row * size + it.col } ?: -1
        val toIdx = nextState.lastMoveTo?.let { it.row * size + it.col } ?: -1
        val winnerStr = when (nextState.outcome) {
            GameOutcome.WHITE_WINS -> "WHITE"
            GameOutcome.BLACK_WINS -> "BLACK"
            GameOutcome.DRAW -> "DRAW"
            GameOutcome.ONGOING -> "NONE"
        }
        val statusStr = if (nextState.outcome == GameOutcome.ONGOING) "PLAYING" else "FINISHED"
        val now = PlatformBridge.currentTimeMillis()
        val patch = buildJsonObject {
            put("boardCode", CheckersEngine.encodeState(nextState))
            put("turn", if (nextState.turn == PieceColor.WHITE) "WHITE" else "BLACK")
            put("lastFrom", fromIdx)
            put("lastTo", toIdx)
            put("lastNotation", nextState.lastMoveNotation ?: "")
            put("winner", winnerStr)
            put("winReason", nextState.outcomeReason)
            put("moveCount", nextState.moveCount)
            put("status", statusStr)
            put("updatedAt", now)
        }
        val res = PlatformBridge.httpRequest(
            method = "PATCH",
            url = "$BASE_URL/tables/$tableId.json",
            jsonBody = patch.toString()
        )
        return res.isSuccess
    }

    suspend fun resignOrCloseTable(
        table: OnlineTableRoom,
        leavingNick: String
    ) {
        if (table.status == "WAITING" && table.hostNick.equals(leavingNick, ignoreCase = true)) {
            PlatformBridge.httpRequest("DELETE", "$BASE_URL/tables/${table.id}.json")
            return
        }
        if (table.status == "PLAYING") {
            val hostLeft = table.hostNick.equals(leavingNick, ignoreCase = true)
            val winner = if (hostLeft) "BLACK" else "WHITE"
            val patch = buildJsonObject {
                put("status", "FINISHED")
                put("winner", winner)
                put("winReason", "Hráč $leavingNick vzdal partii.")
                put("updatedAt", PlatformBridge.currentTimeMillis())
            }
            PlatformBridge.httpRequest(
                method = "PATCH",
                url = "$BASE_URL/tables/${table.id}.json",
                jsonBody = patch.toString()
            )
        }
    }

    private fun buildAccountJson(
        acc: PlayerAccount,
        now: Long,
        confirmDelete: Boolean
    ): JsonObject = buildJsonObject {
        put("nick", acc.nick)
        put("passwordHash", acc.passwordHash)
        put("elo", acc.elo)
        put("onlineWins", acc.onlineWins)
        put("onlineLosses", acc.onlineLosses)
        put("onlineDraws", acc.onlineDraws)
        put("bot1Wins", acc.bot1Wins)
        put("bot2Wins", acc.bot2Wins)
        put("bot3Wins", acc.bot3Wins)
        put("bot4Wins", acc.bot4Wins)
        put("totalBotGames", acc.totalBotGames)
        put("confirmDelete", confirmDelete)
        put("updatedAt", now)
    }

    private fun parseAccount(
        obj: JsonObject,
        fallbackNick: String,
        fallbackHash: String
    ): PlayerAccount = PlayerAccount(
        nick = obj.str("nick").ifBlank { fallbackNick },
        passwordHash = obj.str("passwordHash").ifBlank { fallbackHash },
        elo = obj.int("elo", 1200),
        onlineWins = obj.int("onlineWins", 0),
        onlineLosses = obj.int("onlineLosses", 0),
        onlineDraws = obj.int("onlineDraws", 0),
        bot1Wins = obj.int("bot1Wins", 0),
        bot2Wins = obj.int("bot2Wins", 0),
        bot3Wins = obj.int("bot3Wins", 0),
        bot4Wins = obj.int("bot4Wins", 0),
        totalBotGames = obj.int("totalBotGames", 0)
    )

    private fun parseTableRoom(idKey: String, obj: JsonObject): OnlineTableRoom {
        val variant = CheckersVariant.fromId(obj.str("variant"))
        return OnlineTableRoom(
            id = obj.str("id").ifBlank { idKey },
            variant = variant,
            hostNick = obj.str("hostNick"),
            guestNick = obj.str("guestNick"),
            status = obj.str("status").ifBlank { "WAITING" },
            boardCode = obj.str("boardCode"),
            turn = if (obj.str("turn") == "BLACK") PieceColor.BLACK else PieceColor.WHITE,
            lastFrom = obj.int("lastFrom", -1),
            lastTo = obj.int("lastTo", -1),
            lastNotation = obj.str("lastNotation"),
            winner = obj.str("winner").ifBlank { "NONE" },
            winReason = obj.str("winReason"),
            moveCount = obj.int("moveCount", 0),
            updatedAt = obj.long("updatedAt", 0L)
        )
    }

    private fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull ?: ""

    private fun JsonObject.int(key: String, default: Int): Int =
        (this[key] as? JsonPrimitive)?.intOrNull ?: default

    private fun JsonObject.long(key: String, default: Long): Long =
        (this[key] as? JsonPrimitive)?.longOrNull ?: default

    @Suppress("unused")
    private fun JsonObject.bool(key: String, default: Boolean): Boolean =
        (this[key] as? JsonPrimitive)?.booleanOrNull ?: default
}
