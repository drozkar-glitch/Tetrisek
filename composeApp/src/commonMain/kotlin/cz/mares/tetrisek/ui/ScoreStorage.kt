package cz.mares.tetrisek.ui

import androidx.compose.runtime.Composable
import cz.mares.tetrisek.engine.Difficulty
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sqrt

interface ScoreStorage {
    fun getHighScore(difficulty: Difficulty): Int
    fun saveHighScore(difficulty: Difficulty, score: Int)
    fun getPlayerNick(): String
    fun savePlayerNick(nick: String)
    fun getPlayerPinHash(): String
    fun savePlayerPinHash(pinHash: String)
    fun clearAccountSession()
    fun getOrCreateDeviceId(): String
    fun httpRequest(
        url: String,
        method: String,
        jsonBody: String?,
        onResult: (statusCode: Int, responseBody: String?) -> Unit
    )
}

@Composable
expect fun rememberScoreStorage(): ScoreStorage

data class LeaderboardEntry(
    val rank: Int,
    val nick: String,
    val score: Int,
    val isCurrentPlayer: Boolean
)

enum class SubmitResultStatus {
    SUCCESS,
    NICK_TAKEN,
    WRONG_PIN,
    INVALID_NICK,
    NETWORK_ERROR
}

data class SubmitScoreResult(
    val status: SubmitResultStatus,
    val message: String,
    val syncedScore: Int = 0
)

enum class AccountAuthStatus {
    SUCCESS,
    WRONG_PIN,
    NICK_TAKEN,
    INVALID_INPUT,
    NETWORK_ERROR
}

data class SyncedScores(
    val easy: Int = 0,
    val medium: Int = 0,
    val hard: Int = 0
) {
    fun forDifficulty(difficulty: Difficulty): Int {
        return when (difficulty) {
            Difficulty.EASY -> easy
            Difficulty.MEDIUM -> medium
            Difficulty.HARD -> hard
        }
    }
}

data class AccountAuthResult(
    val status: AccountAuthStatus,
    val message: String,
    val canonicalNick: String = "",
    val syncedScores: SyncedScores = SyncedScores()
)

private object PinDigest {
    private val initialState: IntArray
    private val roundConstants: IntArray

    init {
        val primes = IntArray(64)
        var found = 0
        var num = 2
        while (found < 64) {
            var prime = true
            var div = 2
            while (div * div <= num) {
                if (num % div == 0) {
                    prime = false
                    break
                }
                div++
            }
            if (prime) {
                primes[found++] = num
            }
            num++
        }

        initialState = IntArray(8) { idx ->
            val root = sqrt(primes[idx].toDouble())
            val frac = root - floor(root)
            (frac * 4294967296.0).toLong().toInt()
        }

        roundConstants = IntArray(64) { idx ->
            val p = primes[idx].toDouble()
            var cbrt = exp(ln(p) / 3.0)
            cbrt = (2.0 * cbrt + p / (cbrt * cbrt)) / 3.0
            cbrt = (2.0 * cbrt + p / (cbrt * cbrt)) / 3.0
            val frac = cbrt - floor(cbrt)
            (frac * 4294967296.0).toLong().toInt()
        }
    }

    fun sha256Hex(input: String): String {
        val raw = input.encodeToByteArray()
        val bitLen = raw.size.toLong() * 8L
        val padZeroes = (55 - (raw.size % 64) + 64) % 64
        val totalSize = raw.size + 1 + padZeroes + 8
        val padded = ByteArray(totalSize)
        raw.copyInto(padded, 0)
        padded[raw.size] = 0x80.toByte()
        for (b in 0 until 8) {
            padded[totalSize - 8 + b] = ((bitLen ushr ((7 - b) * 8)) and 0xFFL).toByte()
        }

        val state = initialState.copyOf()
        val schedule = IntArray(64)

        var offset = 0
        while (offset < totalSize) {
            for (i in 0 until 16) {
                val base = offset + i * 4
                schedule[i] = ((padded[base].toInt() and 0xFF) shl 24) or
                    ((padded[base + 1].toInt() and 0xFF) shl 16) or
                    ((padded[base + 2].toInt() and 0xFF) shl 8) or
                    (padded[base + 3].toInt() and 0xFF)
            }
            for (i in 16 until 64) {
                val w15 = schedule[i - 15]
                val w2 = schedule[i - 2]
                val s0 = w15.rotateRight(7) xor w15.rotateRight(18) xor (w15 ushr 3)
                val s1 = w2.rotateRight(17) xor w2.rotateRight(19) xor (w2 ushr 10)
                schedule[i] = schedule[i - 16] + s0 + schedule[i - 7] + s1
            }

            var a = state[0]
            var b = state[1]
            var c = state[2]
            var d = state[3]
            var e = state[4]
            var f = state[5]
            var g = state[6]
            var h = state[7]

            for (i in 0 until 64) {
                val sum1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
                val ch = (e and f) xor (e.inv() and g)
                val temp1 = h + sum1 + ch + roundConstants[i] + schedule[i]
                val sum0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
                val maj = (a and b) xor (a and c) xor (b and c)
                val temp2 = sum0 + maj

                h = g
                g = f
                f = e
                e = d + temp1
                d = c
                c = b
                b = a
                a = temp1 + temp2
            }

            state[0] += a
            state[1] += b
            state[2] += c
            state[3] += d
            state[4] += e
            state[5] += f
            state[6] += g
            state[7] += h

            offset += 64
        }

        val hexDigits = "0123456789abcdef"
        val out = StringBuilder(64)
        for (word in state) {
            for (shift in 28 downTo 0 step 4) {
                out.append(hexDigits[(word ushr shift) and 0xF])
            }
        }
        return out.toString()
    }
}

object OnlineLeaderboard {
    private const val DB_BASE_URL = "https://mares-games-default-rtdb.europe-west1.firebasedatabase.app"

    private fun categoryNode(difficulty: Difficulty): String {
        return "tetrisek_${difficulty.name.lowercase()}"
    }

    fun sanitizeNick(raw: String): String {
        val sb = StringBuilder()
        for (ch in raw.trim()) {
            if (ch.isLetterOrDigit() || ch == '_' || ch == '-' || ch == ' ') {
                sb.append(ch)
            }
            if (sb.length >= 14) break
        }
        return sb.toString().trim()
    }

    fun filterPinDigits(raw: String): String {
        val sb = StringBuilder()
        for (ch in raw) {
            if (ch in '0'..'9') {
                sb.append(ch)
                if (sb.length >= 8) break
            }
        }
        return sb.toString()
    }

    fun computePinHash(nick: String, pin: String): String {
        val normalizedNick = sanitizeNick(nick).lowercase()
        val normalizedPin = pin.trim()
        return PinDigest.sha256Hex("tetrisek_pin_v1:$normalizedNick:$normalizedPin")
    }

    private fun accountKeyForNick(cleanNick: String): String {
        return encodeUrlComponent(cleanNick.lowercase())
    }

    private fun encodeUrlComponent(value: String): String {
        val bytes = value.encodeToByteArray()
        val hex = "0123456789ABCDEF"
        val sb = StringBuilder()
        for (b in bytes) {
            val c = b.toInt() and 0xFF
            val isUnreserved = (c in 'A'.code..'Z'.code) ||
                (c in 'a'.code..'z'.code) ||
                (c in '0'.code..'9'.code) ||
                c == '-'.code || c == '_' .code
            if (isUnreserved) {
                sb.append(c.toChar())
            } else {
                sb.append('%')
                sb.append(hex[(c shr 4) and 0x0F])
                sb.append(hex[c and 0x0F])
            }
        }
        return sb.toString()
    }

    private fun escapeJsonString(value: String): String {
        return value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
    }

    private data class RemoteScoreRecord(
        val exists: Boolean,
        val score: Int,
        val deviceId: String?,
        val pinHash: String?
    )

    private fun fetchAllPlayerDifficultyRecords(
        storage: ScoreStorage,
        cleanNick: String,
        onComplete: (networkOk: Boolean, records: Array<RemoteScoreRecord>) -> Unit
    ) {
        val encodedNick = encodeUrlComponent(cleanNick)
        val diffs = Difficulty.entries
        val results = Array(diffs.size) { RemoteScoreRecord(false, 0, null, null) }
        var remaining = diffs.size
        var anyNetworkFailure = false

        diffs.forEachIndexed { index, diff ->
            val url = "$DB_BASE_URL/high_scores/${categoryNode(diff)}/$encodedNick.json"
            storage.httpRequest(url = url, method = "GET", jsonBody = null) { status, body ->
                if (status !in 200..299 || body == null) {
                    anyNetworkFailure = true
                } else {
                    val trimmed = body.trim()
                    if (trimmed.isNotEmpty() && trimmed != "null") {
                        val sc = extractJsonIntField(trimmed, "score") ?: 0
                        val dev = extractJsonStringField(trimmed, "deviceId")
                        val pHash = extractJsonStringField(trimmed, "pinHash")
                            ?: extractJsonStringField(trimmed, "passwordHash")
                        results[index] = RemoteScoreRecord(
                            exists = true,
                            score = sc,
                            deviceId = dev,
                            pinHash = pHash?.takeIf { it.isNotBlank() }
                        )
                    }
                }
                remaining--
                if (remaining == 0) {
                    onComplete(!anyNetworkFailure, results)
                }
            }
        }
    }

    fun loginOrRegister(
        storage: ScoreStorage,
        rawNick: String,
        rawPin: String,
        onResult: (AccountAuthResult) -> Unit
    ) {
        val cleanNick = sanitizeNick(rawNick)
        if (cleanNick.length < 2) {
            onResult(
                AccountAuthResult(
                    status = AccountAuthStatus.INVALID_INPUT,
                    message = "Zadej přezdívku (2 až 14 znaků)."
                )
            )
            return
        }
        val cleanPin = rawPin.trim()
        if (cleanPin.length !in 4..8 || !cleanPin.all { it in '0'..'9' }) {
            onResult(
                AccountAuthResult(
                    status = AccountAuthStatus.INVALID_INPUT,
                    message = "Zadej číselný PIN o délce 4 až 8 číslic."
                )
            )
            return
        }

        val pinHash = computePinHash(cleanNick, cleanPin)
        val localDeviceId = storage.getOrCreateDeviceId()
        val accKey = accountKeyForNick(cleanNick)
        val accUrl = "$DB_BASE_URL/tetrisek_pm/accounts/$accKey.json"

        storage.httpRequest(url = accUrl, method = "GET", jsonBody = null) { accStatus, accBody ->
            if (accStatus == -1) {
                onResult(
                    AccountAuthResult(
                        status = AccountAuthStatus.NETWORK_ERROR,
                        message = "Nelze se spojit se serverem. Zkontroluj připojení k internetu."
                    )
                )
                return@httpRequest
            }

            val accTrimmed = accBody?.trim().orEmpty()
            val accExists = accStatus in 200..299 && accTrimmed.isNotEmpty() && accTrimmed != "null"

            if (accExists) {
                val storedHash = (extractJsonStringField(accTrimmed, "pinHash")
                    ?: extractJsonStringField(accTrimmed, "passwordHash"))?.trim().orEmpty()
                val storedNick = extractJsonStringField(accTrimmed, "nick")
                    ?.let { sanitizeNick(it) }
                    ?.takeIf { it.length >= 2 }
                    ?: cleanNick
                val storedDevice = extractJsonStringField(accTrimmed, "deviceId")

                if (storedHash.isNotEmpty() && storedHash != pinHash) {
                    onResult(
                        AccountAuthResult(
                            status = AccountAuthStatus.WRONG_PIN,
                            message = "Nesprávný PIN nebo přezdívka \"$storedNick\" patří jinému hráči."
                        )
                    )
                    return@httpRequest
                }

                if (storedHash.isEmpty() && !storedDevice.isNullOrEmpty() && storedDevice != localDeviceId) {
                    onResult(
                        AccountAuthResult(
                            status = AccountAuthStatus.NICK_TAKEN,
                            message = "Přezdívka \"$storedNick\" už patří jinému hráči."
                        )
                    )
                    return@httpRequest
                }

                finalizeAccountAndSyncScores(
                    storage = storage,
                    canonicalNick = storedNick,
                    pinHash = pinHash,
                    writeAccountNode = storedHash.isEmpty(),
                    onResult = onResult
                )
                return@httpRequest
            }

            fetchAllPlayerDifficultyRecords(storage, cleanNick) { networkOk, records ->
                if (!networkOk) {
                    onResult(
                        AccountAuthResult(
                            status = AccountAuthStatus.NETWORK_ERROR,
                            message = "Chyba při ověřování účtu na serveru."
                        )
                    )
                    return@fetchAllPlayerDifficultyRecords
                }

                val existingRecords = records.filter { it.exists }
                if (existingRecords.isNotEmpty()) {
                    val existingHash = existingRecords.firstNotNullOfOrNull { it.pinHash }
                    if (existingHash != null) {
                        if (existingHash != pinHash) {
                            onResult(
                                AccountAuthResult(
                                    status = AccountAuthStatus.WRONG_PIN,
                                    message = "Nesprávný PIN pro přezdívku \"$cleanNick\"."
                                )
                            )
                            return@fetchAllPlayerDifficultyRecords
                        }
                    } else {
                        val foreignDevice = existingRecords.any { rec ->
                            !rec.deviceId.isNullOrBlank() && rec.deviceId != localDeviceId
                        }
                        if (foreignDevice) {
                            onResult(
                                AccountAuthResult(
                                    status = AccountAuthStatus.NICK_TAKEN,
                                    message = "Přezdívka \"$cleanNick\" už patří jinému hráči. Zvol si jinou."
                                )
                            )
                            return@fetchAllPlayerDifficultyRecords
                        }
                    }
                }

                finalizeAccountAndSyncScores(
                    storage = storage,
                    canonicalNick = cleanNick,
                    pinHash = pinHash,
                    writeAccountNode = true,
                    prefetchedRecords = records,
                    onResult = onResult
                )
            }
        }
    }

    private fun finalizeAccountAndSyncScores(
        storage: ScoreStorage,
        canonicalNick: String,
        pinHash: String,
        writeAccountNode: Boolean,
        prefetchedRecords: Array<RemoteScoreRecord>? = null,
        onResult: (AccountAuthResult) -> Unit
    ) {
        val localDeviceId = storage.getOrCreateDeviceId()
        val accKey = accountKeyForNick(canonicalNick)
        val accUrl = "$DB_BASE_URL/tetrisek_pm/accounts/$accKey.json"

        fun proceedWithRecords(records: Array<RemoteScoreRecord>) {
            val previousNick = storage.getPlayerNick()
            val isSameLocalUser = previousNick.isBlank() || previousNick.equals(canonicalNick, ignoreCase = true)

            val diffs = Difficulty.entries
            val merged = IntArray(diffs.size)
            val encodedNick = encodeUrlComponent(canonicalNick)
            var pendingWrites = 0
            var completed = false

            fun finishSync() {
                if (completed) return
                completed = true
                storage.savePlayerNick(canonicalNick)
                storage.savePlayerPinHash(pinHash)
                diffs.forEachIndexed { idx, d ->
                    storage.saveHighScore(d, merged[idx])
                }
                val synced = SyncedScores(
                    easy = merged[0],
                    medium = merged[1],
                    hard = merged[2]
                )
                onResult(
                    AccountAuthResult(
                        status = AccountAuthStatus.SUCCESS,
                        message = "Účet \"$canonicalNick\" je aktivní a synchronizovaný.",
                        canonicalNick = canonicalNick,
                        syncedScores = synced
                    )
                )
            }

            diffs.forEachIndexed { idx, diff ->
                val remote = records[idx]
                val localVal = if (isSameLocalUser) storage.getHighScore(diff) else 0
                val bestVal = maxOf(remote.score, localVal)
                merged[idx] = bestVal

                val shouldWriteScoreNode = (!remote.exists && (bestVal > 0 || diff == Difficulty.MEDIUM)) ||
                    (remote.exists && (bestVal > remote.score || remote.pinHash.isNullOrBlank()))

                if (shouldWriteScoreNode) {
                    pendingWrites++
                    val effectiveDevice = remote.deviceId?.takeIf { it.isNotBlank() } ?: localDeviceId
                    val recUrl = "$DB_BASE_URL/high_scores/${categoryNode(diff)}/$encodedNick.json"
                    val payload = "{\"score\":$bestVal," +
                        "\"deviceId\":\"${escapeJsonString(effectiveDevice)}\"," +
                        "\"pinHash\":\"$pinHash\"," +
                        "\"passwordHash\":\"$pinHash\"}"
                    storage.httpRequest(url = recUrl, method = "PUT", jsonBody = payload) { _, _ ->
                        pendingWrites--
                        if (pendingWrites == 0) {
                            finishSync()
                        }
                    }
                }
            }

            if (pendingWrites == 0) {
                finishSync()
            }
        }

        val runSync = {
            if (prefetchedRecords != null) {
                proceedWithRecords(prefetchedRecords)
            } else {
                fetchAllPlayerDifficultyRecords(storage, canonicalNick) { networkOk, recs ->
                    if (!networkOk) {
                        onResult(
                            AccountAuthResult(
                                status = AccountAuthStatus.NETWORK_ERROR,
                                message = "Nepodařilo se načíst rekordy ze serveru."
                            )
                        )
                    } else {
                        proceedWithRecords(recs)
                    }
                }
            }
        }

        if (writeAccountNode) {
            val accPayload = "{\"nick\":\"${escapeJsonString(canonicalNick)}\"," +
                "\"pinHash\":\"$pinHash\"," +
                "\"passwordHash\":\"$pinHash\"," +
                "\"deviceId\":\"${escapeJsonString(localDeviceId)}\"}"
            storage.httpRequest(url = accUrl, method = "PUT", jsonBody = accPayload) { _, _ ->
                runSync()
            }
        } else {
            runSync()
        }
    }

    fun deleteOnlineAccount(
        storage: ScoreStorage,
        onResult: (success: Boolean, message: String) -> Unit
    ) {
        val nick = storage.getPlayerNick()
        val pinHash = storage.getPlayerPinHash()
        val localDeviceId = storage.getOrCreateDeviceId()

        if (nick.isBlank()) {
            storage.clearAccountSession()
            onResult(true, "Účet byl odhlášen.")
            return
        }

        val accKey = accountKeyForNick(nick)
        val accUrl = "$DB_BASE_URL/tetrisek_pm/accounts/$accKey.json"
        val encodedNick = encodeUrlComponent(nick)
        val diffs = Difficulty.entries
        var remaining = 1 + diffs.size

        fun stepDone() {
            remaining--
            if (remaining == 0) {
                storage.clearAccountSession()
                onResult(true, "Účet \"$nick\" byl smazán.")
            }
        }

        val accPrepare = "{\"nick\":\"${escapeJsonString(nick)}\"," +
            "\"pinHash\":\"$pinHash\"," +
            "\"passwordHash\":\"$pinHash\"," +
            "\"deviceId\":\"${escapeJsonString(localDeviceId)}\"," +
            "\"confirmDelete\":true}"
        storage.httpRequest(url = accUrl, method = "PUT", jsonBody = accPrepare) { _, _ ->
            storage.httpRequest(url = accUrl, method = "DELETE", jsonBody = null) { _, _ ->
                stepDone()
            }
        }

        diffs.forEach { diff ->
            val recUrl = "$DB_BASE_URL/high_scores/${categoryNode(diff)}/$encodedNick.json"
            storage.httpRequest(url = recUrl, method = "GET", jsonBody = null) { st, body ->
                val trimmed = body?.trim().orEmpty()
                if (st in 200..299 && trimmed.isNotEmpty() && trimmed != "null") {
                    val sc = (extractJsonIntField(trimmed, "score") ?: 0) + 1
                    val dev = extractJsonStringField(trimmed, "deviceId") ?: localDeviceId
                    val markPayload = "{\"score\":$sc," +
                        "\"deviceId\":\"${escapeJsonString(dev)}\"," +
                        "\"pinHash\":\"$pinHash\"," +
                        "\"passwordHash\":\"$pinHash\"," +
                        "\"confirmDelete\":true}"
                    storage.httpRequest(url = recUrl, method = "PUT", jsonBody = markPayload) { _, _ ->
                        storage.httpRequest(url = recUrl, method = "DELETE", jsonBody = null) { _, _ ->
                            stepDone()
                        }
                    }
                } else {
                    stepDone()
                }
            }
        }
    }

    fun fetchTopScores(
        storage: ScoreStorage,
        difficulty: Difficulty,
        limit: Int = 50,
        includeZeroScores: Boolean = false,
        onResult: (entries: List<LeaderboardEntry>, errorMessage: String?) -> Unit
    ) {
        val currentNick = storage.getPlayerNick()
        val node = categoryNode(difficulty)
        val url = "$DB_BASE_URL/high_scores/$node.json"
        storage.httpRequest(url = url, method = "GET", jsonBody = null) { status, body ->
            if (status !in 200..299 || body == null) {
                onResult(emptyList(), "Nelze načíst tabulku (zkontroluj připojení).")
                return@httpRequest
            }
            val trimmed = body.trim()
            if (trimmed.isEmpty() || trimmed == "null" || trimmed == "{}") {
                onResult(emptyList(), null)
                return@httpRequest
            }
            val parsed = parseLeaderboardMap(trimmed, currentNick)
                .filter { includeZeroScores || it.score > 0 }
                .sortedByDescending { it.score }
                .take(limit)
                .mapIndexed { idx, item -> item.copy(rank = idx + 1) }
            onResult(parsed, null)
        }
    }

    fun submitScore(
        storage: ScoreStorage,
        difficulty: Difficulty,
        rawNick: String,
        scoreToSubmit: Int,
        onResult: (SubmitScoreResult) -> Unit
    ) {
        val cleanNick = sanitizeNick(rawNick)
        if (cleanNick.length < 2) {
            onResult(
                SubmitScoreResult(
                    status = SubmitResultStatus.INVALID_NICK,
                    message = "Zadej přezdívku (alespoň 2 znaky)."
                )
            )
            return
        }
        val localDeviceId = storage.getOrCreateDeviceId()
        val pinHash = storage.getPlayerPinHash()
        val encodedNick = encodeUrlComponent(cleanNick)
        val node = categoryNode(difficulty)
        val recordUrl = "$DB_BASE_URL/high_scores/$node/$encodedNick.json"
        val safeScore = scoreToSubmit.coerceAtLeast(0)

        storage.httpRequest(url = recordUrl, method = "GET", jsonBody = null) { getStatus, getBody ->
            if (getStatus !in 200..299 || getBody == null) {
                onResult(
                    SubmitScoreResult(
                        status = SubmitResultStatus.NETWORK_ERROR,
                        message = "Chyba připojení k serveru rekordů."
                    )
                )
                return@httpRequest
            }
            var effectiveDeviceId = localDeviceId
            val trimmed = getBody.trim()
            if (trimmed.isNotEmpty() && trimmed != "null") {
                val existingDevice = extractJsonStringField(trimmed, "deviceId")
                val existingPinHash = (extractJsonStringField(trimmed, "pinHash")
                    ?: extractJsonStringField(trimmed, "passwordHash"))?.trim().orEmpty()
                val existingScore = extractJsonIntField(trimmed, "score") ?: 0

                if (existingPinHash.isNotEmpty()) {
                    if (pinHash.isEmpty() || existingPinHash != pinHash) {
                        onResult(
                            SubmitScoreResult(
                                status = SubmitResultStatus.WRONG_PIN,
                                message = "Pro přezdívku \"$cleanNick\" je potřeba platný PIN."
                            )
                        )
                        return@httpRequest
                    }
                    if (!existingDevice.isNullOrBlank()) {
                        effectiveDeviceId = existingDevice
                    }
                } else if (!existingDevice.isNullOrEmpty() && existingDevice != localDeviceId) {
                    if (pinHash.isEmpty()) {
                        onResult(
                            SubmitScoreResult(
                                status = SubmitResultStatus.NICK_TAKEN,
                                message = "Přezdívka \"$cleanNick\" už patří jinému hráči!"
                            )
                        )
                        return@httpRequest
                    }
                    effectiveDeviceId = existingDevice
                }

                if (safeScore <= existingScore) {
                    if (existingScore > storage.getHighScore(difficulty)) {
                        storage.saveHighScore(difficulty, existingScore)
                    }
                    onResult(
                        SubmitScoreResult(
                            status = SubmitResultStatus.SUCCESS,
                            message = "Přezdívka \"$cleanNick\" je aktivní (rekord: $existingScore b.).",
                            syncedScore = existingScore
                        )
                    )
                    return@httpRequest
                }
            }

            val payload = if (pinHash.isNotEmpty()) {
                "{\"score\":$safeScore," +
                    "\"deviceId\":\"${escapeJsonString(effectiveDeviceId)}\"," +
                    "\"pinHash\":\"$pinHash\"," +
                    "\"passwordHash\":\"$pinHash\"}"
            } else {
                "{\"score\":$safeScore,\"deviceId\":\"${escapeJsonString(effectiveDeviceId)}\"}"
            }

            storage.httpRequest(url = recordUrl, method = "PUT", jsonBody = payload) { putStatus, _ ->
                when {
                    putStatus in 200..299 -> {
                        storage.savePlayerNick(cleanNick)
                        if (safeScore > storage.getHighScore(difficulty)) {
                            storage.saveHighScore(difficulty, safeScore)
                        }
                        onResult(
                            SubmitScoreResult(
                                status = SubmitResultStatus.SUCCESS,
                                message = "Rekord $safeScore b. uložen pod přezdívkou \"$cleanNick\"!",
                                syncedScore = safeScore
                            )
                        )
                    }
                    putStatus == 401 || putStatus == 403 -> {
                        onResult(
                            SubmitScoreResult(
                                status = SubmitResultStatus.NICK_TAKEN,
                                message = "Zápis zamítnut – ověř přihlášení PINem."
                            )
                        )
                    }
                    else -> {
                        onResult(
                            SubmitScoreResult(
                                status = SubmitResultStatus.NETWORK_ERROR,
                                message = "Nepodařilo se uložit rekord (kód $putStatus)."
                            )
                        )
                    }
                }
            }
        }
    }

    private fun parseLeaderboardMap(json: String, currentNick: String): List<LeaderboardEntry> {
        val result = mutableListOf<LeaderboardEntry>()
        val content = json.trim().removePrefix("{").removeSuffix("}")
        var i = 0
        val n = content.length
        while (i < n) {
            val keyStart = content.indexOf('"', i)
            if (keyStart < 0) break
            val keyEnd = findClosingQuote(content, keyStart + 1)
            if (keyEnd < 0) break
            val nick = content.substring(keyStart + 1, keyEnd)
            val objStart = content.indexOf('{', keyEnd)
            if (objStart < 0) break
            val objEnd = findClosingBrace(content, objStart)
            if (objEnd < 0) break
            val objStr = content.substring(objStart, objEnd + 1)
            val score = extractJsonIntField(objStr, "score")
            if (score != null) {
                result.add(
                    LeaderboardEntry(
                        rank = 0,
                        nick = nick,
                        score = score,
                        isCurrentPlayer = currentNick.isNotEmpty() && nick.equals(currentNick, ignoreCase = true)
                    )
                )
            }
            i = objEnd + 1
        }
        return result
    }

    private fun findClosingQuote(s: String, startIndex: Int): Int {
        var idx = startIndex
        while (idx < s.length) {
            val ch = s[idx]
            if (ch == '"' && s[idx - 1] != '\\') {
                return idx
            }
            idx++
        }
        return -1
    }

    private fun findClosingBrace(s: String, openBraceIndex: Int): Int {
        var depth = 0
        var inString = false
        for (idx in openBraceIndex until s.length) {
            val ch = s[idx]
            if (ch == '"' && (idx == 0 || s[idx - 1] != '\\')) {
                inString = !inString
            } else if (!inString) {
                if (ch == '{') depth++
                else if (ch == '}') {
                    depth--
                    if (depth == 0) return idx
                }
            }
        }
        return -1
    }

    private fun extractJsonStringField(jsonObj: String, field: String): String? {
        val token = "\"$field\""
        val pos = jsonObj.indexOf(token)
        if (pos < 0) return null
        val colon = jsonObj.indexOf(':', pos + token.length)
        if (colon < 0) return null
        val firstQuote = jsonObj.indexOf('"', colon + 1)
        if (firstQuote < 0) return null
        val secondQuote = findClosingQuote(jsonObj, firstQuote + 1)
        if (secondQuote < 0) return null
        return jsonObj.substring(firstQuote + 1, secondQuote)
    }

    private fun extractJsonIntField(jsonObj: String, field: String): Int? {
        val token = "\"$field\""
        val pos = jsonObj.indexOf(token)
        if (pos < 0) return null
        val colon = jsonObj.indexOf(':', pos + token.length)
        if (colon < 0) return null
        var idx = colon + 1
        while (idx < jsonObj.length && (jsonObj[idx].isWhitespace() || jsonObj[idx] == '"')) {
            idx++
        }
        val sb = StringBuilder()
        if (idx < jsonObj.length && jsonObj[idx] == '-') {
            sb.append('-')
            idx++
        }
        while (idx < jsonObj.length && jsonObj[idx].isDigit()) {
            sb.append(jsonObj[idx])
            idx++
        }
        return sb.toString().toIntOrNull()
    }
}
