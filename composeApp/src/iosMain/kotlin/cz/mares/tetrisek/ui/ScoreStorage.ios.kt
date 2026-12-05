package cz.mares.tetrisek.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import cz.mares.tetrisek.engine.Difficulty
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSUserDefaults
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.random.Random

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun ByteArray.toNSData(): NSData = this.usePinned { pinned ->
    NSData.create(bytes = pinned.addressOf(0), length = this.size.toULong())
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
@Composable
actual fun rememberScoreStorage(): ScoreStorage {
    return remember {
        val defaults = NSUserDefaults.standardUserDefaults
        object : ScoreStorage {
            override fun getHighScore(difficulty: Difficulty): Int {
                return defaults.integerForKey("high_score_${difficulty.name}").toInt()
            }

            override fun saveHighScore(difficulty: Difficulty, score: Int) {
                defaults.setInteger(score.toLong(), forKey = "high_score_${difficulty.name}")
            }

            override fun getPlayerNick(): String {
                return defaults.stringForKey("tetrisek_player_nick")?.trim() ?: ""
            }

            override fun savePlayerNick(nick: String) {
                defaults.setObject(nick.trim(), forKey = "tetrisek_player_nick")
            }

            override fun getPlayerPinHash(): String {
                return defaults.stringForKey("tetrisek_player_pin_hash")?.trim() ?: ""
            }

            override fun savePlayerPinHash(pinHash: String) {
                defaults.setObject(pinHash.trim(), forKey = "tetrisek_player_pin_hash")
            }

            override fun clearAccountSession() {
                defaults.setObject("", forKey = "tetrisek_player_nick")
                defaults.setObject("", forKey = "tetrisek_player_pin_hash")
                Difficulty.entries.forEach { diff ->
                    defaults.setInteger(0L, forKey = "high_score_${diff.name}")
                }
            }

            override fun getOrCreateDeviceId(): String {
                val existing = defaults.stringForKey("tetrisek_device_id")
                if (!existing.isNullOrBlank() && existing.length >= 12) {
                    return existing
                }
                val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
                val sb = StringBuilder("dev_")
                repeat(20) {
                    sb.append(chars[Random.nextInt(chars.length)])
                }
                val created = sb.toString()
                defaults.setObject(created, forKey = "tetrisek_device_id")
                return created
            }

            override fun httpRequest(
                url: String,
                method: String,
                jsonBody: String?,
                onResult: (statusCode: Int, responseBody: String?) -> Unit
            ) {
                try {
                    val nsUrl = NSURL.URLWithString(url)
                    if (nsUrl == null) {
                        dispatch_async(dispatch_get_main_queue()) {
                            onResult(-1, null)
                        }
                        return
                    }
                    val request = NSMutableURLRequest.requestWithURL(nsUrl)
                    request.setHTTPMethod(method)
                    request.setValue("application/json", forHTTPHeaderField = "Accept")
                    if (jsonBody != null) {
                        request.setValue("application/json; charset=utf-8", forHTTPHeaderField = "Content-Type")
                        request.setHTTPBody(jsonBody.encodeToByteArray().toNSData())
                    }
                    val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, error ->
                        val httpResp = response as? NSHTTPURLResponse
                        val statusCode = if (error != null) -1 else (httpResp?.statusCode?.toInt() ?: 200)
                        val bodyStr = if (data != null) {
                            val len = data.length.toInt()
                            val ptr = data.bytes
                            if (len > 0 && ptr != null) ptr.readBytes(len).decodeToString() else ""
                        } else {
                            null
                        }
                        dispatch_async(dispatch_get_main_queue()) {
                            onResult(statusCode, bodyStr)
                        }
                    }
                    task.resume()
                } catch (_: Throwable) {
                    dispatch_async(dispatch_get_main_queue()) {
                        onResult(-1, null)
                    }
                }
            }
        }
    }
}
