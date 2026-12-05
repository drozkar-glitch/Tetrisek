package cz.mares.tetrisek.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun NeonAccountSection(
    storage: ScoreStorage,
    currentNick: String,
    personalScore: Int,
    onAuthenticated: (canonicalNick: String, syncedScores: SyncedScores) -> Unit,
    onSessionCleared: () -> Unit,
    onStatusMessage: (message: String?, isError: Boolean) -> Unit
) {
    val credentialBridge = rememberCredentialBridge()
    val scope = rememberCoroutineScope()

    var nickInput by remember(currentNick) { mutableStateOf(currentNick) }
    var pinInput by remember { mutableStateOf("") }
    var showPinDigits by remember { mutableStateOf(false) }
    var isWorking by remember { mutableStateOf(false) }
    var hasPinConfigured by remember(currentNick) {
        mutableStateOf(storage.getPlayerPinHash().isNotBlank())
    }
    var showPinSetupForExisting by remember { mutableStateOf(false) }
    var confirmDeleteVisible by remember { mutableStateOf(false) }

    fun performLoginOrRegister(targetNick: String, targetPin: String) {
        val cleanDigits = OnlineLeaderboard.filterPinDigits(targetPin)
        isWorking = true
        onStatusMessage("Ověřuji účet a synchronizuji rekordy...", false)
        OnlineLeaderboard.loginOrRegister(
            storage = storage,
            rawNick = targetNick,
            rawPin = cleanDigits
        ) { res ->
            isWorking = false
            if (res.status == AccountAuthStatus.SUCCESS) {
                hasPinConfigured = true
                showPinSetupForExisting = false
                confirmDeleteVisible = false
                pinInput = ""
                onStatusMessage(res.message, false)
                onAuthenticated(res.canonicalNick, res.syncedScores)
                if (credentialBridge.isSupported) {
                    scope.launch {
                        credentialBridge.saveCredentials(res.canonicalNick, cleanDigits)
                    }
                }
            } else {
                onStatusMessage(res.message, true)
            }
        }
    }

    if (currentNick.isBlank() || showPinSetupForExisting) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0F172A))
                .border(2.dp, Color(0xFF3B82F6), RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (showPinSetupForExisting) {
                        "NASTAV PIN PRO ÚČET: $currentNick"
                    } else {
                        "ÚČET HRÁČE (NICK + ČÍSELNÝ PIN)"
                    },
                    color = Color(0xFF93C5FD),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 6.dp)
                )
                Text(
                    text = "OSOBNÍ: $personalScore B.",
                    color = Color(0xFFFACC15),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Text(
                text = "Se stejným nickem a PINem (4-8 číslic) se přihlásíš na libovolném telefonu či tabletu.",
                color = Color(0xFF94A3B8),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                lineHeight = 13.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Pole pro Nick
                Box(
                    modifier = Modifier
                        .weight(1.15f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF070A14))
                        .border(
                            width = 1.5.dp,
                            color = if (showPinSetupForExisting) Color(0xFF475569) else Color(0xFFE2E8F0),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 9.dp, vertical = 9.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (nickInput.isEmpty()) {
                        Text(
                            text = "Nick (2-14)...",
                            color = Color(0xFF64748B),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                    BasicTextField(
                        value = nickInput,
                        onValueChange = { next ->
                            if (!showPinSetupForExisting && next.length <= 14) {
                                nickInput = next.replace("\n", "")
                            }
                        },
                        readOnly = showPinSetupForExisting,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Next
                        ),
                        textStyle = TextStyle(
                            color = Color.White,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp
                        ),
                        cursorBrush = SolidColor(colorCyan),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Pole pro číselný PIN
                Row(
                    modifier = Modifier
                        .weight(0.95f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF070A14))
                        .border(1.5.dp, colorCyan, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (pinInput.isEmpty()) {
                            Text(
                                text = "PIN (4-8)",
                                color = Color(0xFF64748B),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                        BasicTextField(
                            value = pinInput,
                            onValueChange = { next ->
                                pinInput = OnlineLeaderboard.filterPinDigits(next)
                            },
                            singleLine = true,
                            visualTransformation = if (showPinDigits) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.NumberPassword,
                                imeAction = ImeAction.Done
                            ),
                            textStyle = TextStyle(
                                color = Color(0xFFFACC15),
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp
                            ),
                            cursorBrush = SolidColor(colorCyan),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Text(
                        text = if (showPinDigits) "SKRÝT" else "ZOBR.",
                        color = colorCyan,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .clickable { showPinDigits = !showPinDigits }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (credentialBridge.isSupported && !showPinSetupForExisting) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1E293B))
                            .border(1.5.dp, colorCyan, RoundedCornerShape(8.dp))
                            .clickable(enabled = !isWorking) {
                                scope.launch {
                                    val saved = credentialBridge.loadCredentials()
                                    if (saved != null) {
                                        val loadedNick = OnlineLeaderboard.sanitizeNick(saved.first)
                                        val loadedPin = OnlineLeaderboard.filterPinDigits(saved.second)
                                        nickInput = loadedNick
                                        pinInput = loadedPin
                                        if (loadedNick.length >= 2 && loadedPin.length in 4..8) {
                                            performLoginOrRegister(loadedNick, loadedPin)
                                        }
                                    } else {
                                        onStatusMessage("Ve správci hesel nebyl vybrán žádný uložený účet.", false)
                                    }
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "🔑 VYPLNIT ULOŽENÝ ÚČET",
                            color = colorCyan,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (showPinSetupForExisting) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF334155))
                            .border(1.5.dp, Color(0xFF94A3B8), RoundedCornerShape(8.dp))
                            .clickable(enabled = !isWorking) {
                                showPinSetupForExisting = false
                                pinInput = ""
                                onStatusMessage(null, false)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "ZRUŠIT",
                            color = Color.White,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isWorking) Color(0xFF475569) else Color(0xFF22C55E))
                        .border(2.dp, Color.White, RoundedCornerShape(8.dp))
                        .clickable(enabled = !isWorking) {
                            val targetNick = if (showPinSetupForExisting) currentNick else nickInput
                            performLoginOrRegister(targetNick, pinInput)
                        }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when {
                            isWorking -> "OVĚŘUJI..."
                            showPinSetupForExisting -> "ULOŽIT PIN"
                            else -> "PŘIHLÁSIT / REGISTROVAT"
                        },
                        color = Color(0xFF052E16),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF0F172A))
                .border(1.5.dp, colorCyan, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (hasPinConfigured) "HRÁČ: $currentNick 🔐" else "HRÁČ: $currentNick",
                    color = colorCyan,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 6.dp)
                )
                Text(
                    text = "OSOBNÍ: ${personalScore.toString().padStart(7, '0')} B.",
                    color = Color(0xFFFACC15),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            if (confirmDeleteVisible) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF450A0A))
                        .border(1.dp, Color(0xFFF87171), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Trvale smazat účet a rekordy?",
                        color = Color(0xFFFECACA),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFFDC2626))
                                .clickable(enabled = !isWorking) {
                                    isWorking = true
                                    onStatusMessage("Mažu účet ze serveru...", false)
                                    OnlineLeaderboard.deleteOnlineAccount(storage) { _, msg ->
                                        isWorking = false
                                        confirmDeleteVisible = false
                                        hasPinConfigured = false
                                        nickInput = ""
                                        pinInput = ""
                                        onStatusMessage(msg, false)
                                        onSessionCleared()
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "ANO, SMAZAT",
                                color = Color.White,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 10.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF334155))
                                .clickable(enabled = !isWorking) {
                                    confirmDeleteVisible = false
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "ZRUŠIT",
                                color = Color.White,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!hasPinConfigured) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF1E3A8A))
                                .border(1.dp, colorCyan, RoundedCornerShape(6.dp))
                                .clickable(enabled = !isWorking) {
                                    nickInput = currentNick
                                    pinInput = ""
                                    showPinSetupForExisting = true
                                    onStatusMessage(null, false)
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "🔐 NASTAVIT PIN",
                                color = Color.White,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF1E293B))
                            .border(1.dp, Color(0xFF64748B), RoundedCornerShape(6.dp))
                            .clickable(enabled = !isWorking) {
                                storage.clearAccountSession()
                                hasPinConfigured = false
                                nickInput = ""
                                pinInput = ""
                                onStatusMessage("Účet byl na tomto zařízení odhlášen.", false)
                                onSessionCleared()
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "ZMĚNIT ÚČET / ODHLÁSIT",
                            color = Color(0xFFE2E8F0),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF450A0A))
                            .border(1.dp, Color(0xFFEF4444), RoundedCornerShape(6.dp))
                            .clickable(enabled = !isWorking) {
                                confirmDeleteVisible = true
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "SMAZAT",
                            color = Color(0xFFFCA5A5),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
