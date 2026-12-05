package cz.mares.tetrisek.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import cz.mares.tetrisek.engine.Difficulty
import java.net.HttpURLConnection
import java.net.URL
import kotlin.random.Random

@Composable
actual fun rememberScoreStorage(): ScoreStorage {
    val context = LocalContext.current
    return remember(context) {
        val prefs = context.getSharedPreferences("tetrisek_scores", Context.MODE_PRIVATE)
        val mainHandler = Handler(Looper.getMainLooper())
        object : ScoreStorage {
            override fun getHighScore(difficulty: Difficulty): Int {
                return prefs.getInt("high_score_${difficulty.name}", 0)
            }

            override fun saveHighScore(difficulty: Difficulty, score: Int) {
                prefs.edit().putInt("high_score_${difficulty.name}", score).apply()
            }

            override fun getPlayerNick(): String {
                return prefs.getString("player_nick", "")?.trim() ?: ""
            }

            override fun savePlayerNick(nick: String) {
                prefs.edit().putString("player_nick", nick.trim()).apply()
            }

            override fun getPlayerPinHash(): String {
                return prefs.getString("player_pin_hash", "")?.trim() ?: ""
            }

            override fun savePlayerPinHash(pinHash: String) {
                prefs.edit().putString("player_pin_hash", pinHash.trim()).apply()
            }

            override fun clearAccountSession() {
                val editor = prefs.edit()
                    .putString("player_nick", "")
                    .putString("player_pin_hash", "")
                Difficulty.entries.forEach { diff ->
                    editor.putInt("high_score_${diff.name}", 0)
                }
                editor.apply()
            }

            override fun getOrCreateDeviceId(): String {
                val existing = prefs.getString("device_id", null)
                if (!existing.isNullOrBlank() && existing.length >= 12) {
                    return existing
                }
                val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
                val sb = StringBuilder("dev_")
                repeat(20) {
                    sb.append(chars[Random.nextInt(chars.length)])
                }
                val created = sb.toString()
                prefs.edit().putString("device_id", created).apply()
                return created
            }

            override fun httpRequest(
                url: String,
                method: String,
                jsonBody: String?,
                onResult: (statusCode: Int, responseBody: String?) -> Unit
            ) {
                Thread {
                    var conn: HttpURLConnection? = null
                    try {
                        conn = (URL(url).openConnection() as HttpURLConnection).apply {
                            requestMethod = method
                            connectTimeout = 8000
                            readTimeout = 8000
                            setRequestProperty("Accept", "application/json")
                            if (jsonBody != null) {
                                doOutput = true
                                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                                outputStream.use { os ->
                                    os.write(jsonBody.toByteArray(Charsets.UTF_8))
                                }
                            }
                        }
                        val code = conn.responseCode
                        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                        val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                        mainHandler.post { onResult(code, body) }
                    } catch (_: Throwable) {
                        mainHandler.post { onResult(-1, null) }
                    } finally {
                        conn?.disconnect()
                    }
                }.start()
            }
        }
    }
}
