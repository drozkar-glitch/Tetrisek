package cz.mares.tetrisek.ui

import androidx.compose.runtime.Composable
import cz.mares.tetrisek.engine.Difficulty

interface ScoreStorage {
    fun getHighScore(difficulty: Difficulty): Int
    fun saveHighScore(difficulty: Difficulty, score: Int)
    fun getPlayerNick(): String
    fun savePlayerNick(nick: String)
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
    INVALID_NICK,
    NETWORK_ERROR
}

data class SubmitScoreResult(
    val status: SubmitResultStatus,
    val message: String,
    val syncedScore: Int = 0
)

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

    private fun encodeUrlComponent(value: String): String {
        val bytes = value.encodeToByteArray()
        val hex = "0123456789ABCDEF"
        val sb = StringBuilder()
        for (b in bytes) {
            val c = b.toInt() and 0xFF
            val isUnreserved = (c in 'A'.code..'Z'.code) ||
                (c in 'a'.code..'z'.code) ||
                (c in '0'.code..'9'.code) ||
                c == '-'.code || c == '_'.code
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
        val deviceId = storage.getOrCreateDeviceId()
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
            val trimmed = getBody.trim()
            if (trimmed.isNotEmpty() && trimmed != "null") {
                val existingDevice = extractJsonStringField(trimmed, "deviceId")
                val existingScore = extractJsonIntField(trimmed, "score") ?: 0
                if (!existingDevice.isNullOrEmpty() && existingDevice != deviceId) {
                    onResult(
                        SubmitScoreResult(
                            status = SubmitResultStatus.NICK_TAKEN,
                            message = "Přezdívka \"$cleanNick\" už patří jinému hráči! Zvol jinou."
                        )
                    )
                    return@httpRequest
                }
                if (existingDevice == deviceId && safeScore <= existingScore) {
                    storage.savePlayerNick(cleanNick)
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

            val payload = "{\"score\":$safeScore,\"deviceId\":\"${escapeJsonString(deviceId)}\"}"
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
                                message = "Přezdívka \"$cleanNick\" je již obsazena jiným hráčem!"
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
