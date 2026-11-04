package cz.mares.tetrisek.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.mares.tetrisek.engine.Difficulty
import cz.mares.tetrisek.engine.SHAPES
import cz.mares.tetrisek.engine.TetrisEngine
import cz.mares.tetrisek.engine.TetrominoType
import kotlinx.coroutines.delay

val colorCyan = Color(0xFF00FFFF)
val colorBlue = Color(0xFF0088FF)
val colorOrange = Color(0xFFFFA500)
val colorYellow = Color(0xFFFFFF00)
val colorGreen = Color(0xFF00FF00)
val colorPurple = Color(0xFFBB00FF)
val colorRed = Color(0xFFFF0033)

fun getColorForType(type: TetrominoType?): Color {
    return when (type) {
        TetrominoType.I -> colorCyan
        TetrominoType.J -> colorBlue
        TetrominoType.L -> colorOrange
        TetrominoType.O -> colorYellow
        TetrominoType.S -> colorGreen
        TetrominoType.T -> colorPurple
        TetrominoType.Z -> colorRed
        null -> Color.DarkGray
    }
}

@Composable
fun TetrisScreen(engine: TetrisEngine) {
    val gameState by engine.gameState.collectAsState()
    val isDarkTheme = isSystemInDarkTheme()
    val haptics = rememberHaptics()
    val scoreStorage = rememberScoreStorage()

    var showLeaderboard by remember { mutableStateOf(false) }
    var playerNick by remember { mutableStateOf(scoreStorage.getPlayerNick()) }

    var highScore by remember(gameState.difficulty) {
        mutableStateOf(scoreStorage.getHighScore(gameState.difficulty))
    }

    LaunchedEffect(gameState.score, gameState.difficulty) {
        val storedHigh = scoreStorage.getHighScore(gameState.difficulty)
        if (gameState.score > storedHigh) {
            scoreStorage.saveHighScore(gameState.difficulty, gameState.score)
            highScore = gameState.score
            val currentNick = scoreStorage.getPlayerNick()
            if (currentNick.length >= 2) {
                OnlineLeaderboard.submitScore(
                    storage = scoreStorage,
                    difficulty = gameState.difficulty,
                    rawNick = currentNick,
                    scoreToSubmit = gameState.score
                ) {}
            }
        } else {
            highScore = storedHigh
        }
    }

    var flashingRows by remember { mutableStateOf<List<Int>>(emptyList()) }

    val backgroundBrush = if (isDarkTheme) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF0A0A1A),
                Color(0xFF140024)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFFE8E8EE),
                Color(0xFFD0D0DC)
            )
        )
    }

    val textColor = if (isDarkTheme) Color.White else Color(0xFF1A1A24)
    val surfaceColor = if (isDarkTheme) Color(0xFF1A1A24).copy(alpha = 0.6f) else Color.White.copy(alpha = 0.8f)
    val borderColor = if (isDarkTheme) Color(0xFF4A527A) else Color.LightGray
    val gridBackgroundColor = if (isDarkTheme) Color(0xFF1E2238).copy(alpha = 0.85f) else Color(0xFF282C44).copy(alpha = 0.9f)
    val controlButtonColor = if (isDarkTheme) Color(0xFF2A2A35).copy(alpha = 0.8f) else Color(0xFFE0E0E0).copy(alpha = 0.9f)
    val overlayColor = if (isDarkTheme) Color(0xFF0A0A1A).copy(alpha = 0.88f) else Color.White.copy(alpha = 0.9f)

    LaunchedEffect(gameState.clearTrigger) {
        if (gameState.clearTrigger > 0 && gameState.clearedRows.isNotEmpty()) {
            haptics.heavy()
            flashingRows = gameState.clearedRows
            delay(150)
            flashingRows = emptyList()
        }
    }

    LaunchedEffect(gameState.isGameOver, gameState.level, gameState.isPaused, gameState.difficulty, showLeaderboard) {
        if (!gameState.isGameOver && !gameState.isPaused && !showLeaderboard) {
            while (true) {
                val speed = when (gameState.difficulty) {
                    Difficulty.EASY -> (1000 - (gameState.level - 1) * 35).coerceAtLeast(150).toLong()
                    Difficulty.MEDIUM -> (1000 - (gameState.level - 1) * 50).coerceAtLeast(100).toLong()
                    Difficulty.HARD -> (800 - (gameState.level - 1) * 55).coerceAtLeast(70).toLong()
                }
                delay(speed)
                engine.moveDown()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(brush = backgroundBrush)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        if (showLeaderboard) {
            NeonLeaderboardScreen(
                initialDifficulty = gameState.difficulty,
                storage = scoreStorage,
                currentNick = playerNick,
                onNickAndScoreUpdated = { diff, updatedNick, syncedScore ->
                    playerNick = updatedNick
                    if (diff == gameState.difficulty && syncedScore > highScore) {
                        highScore = syncedScore
                    }
                },
                onBack = {
                    haptics.light()
                    showLeaderboard = false
                }
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // HORNI PANEL
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ScoreBox("SKÓRE", gameState.score.toString(), textColor)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, colorCyan.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .background(surfaceColor)
                            .clickable {
                                haptics.light()
                                engine.pause()
                                showLeaderboard = true
                            }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        ScoreBox("REKORD 🏆", highScore.toString(), colorYellow)
                    }
                    ScoreBox("LEVEL", gameState.level.toString(), textColor)
                    ScoreBox("ŘADY", gameState.linesCleared.toString(), textColor)

                    IconButton(onClick = {
                        haptics.light()
                        engine.togglePause()
                    }) {
                        Text(
                            text = if (gameState.isPaused) "▶" else "⏸",
                            fontSize = 24.sp,
                            color = textColor
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // STREDNI CAST: Levy panel + Herni plocha
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Levy sloupec
                    Column(
                        modifier = Modifier.width(84.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PiecePreviewBox("NÁSLEDUJÍCÍ", gameState.nextPiece, textColor, surfaceColor, borderColor)
                        PiecePreviewBox("SCHRÁNKA", gameState.holdPiece, textColor, surfaceColor, borderColor)

                        OutlinedButton(
                            onClick = {
                                haptics.light()
                                engine.hold()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = textColor, containerColor = surfaceColor)
                        ) {
                            Text("Uložit", fontSize = 12.sp, maxLines = 1)
                        }

                        // Volba obtiznosti
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "OBTÍŽNOST",
                                color = textColor.copy(alpha = 0.7f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            OutlinedButton(
                                onClick = {
                                    haptics.light()
                                    engine.cycleDifficulty()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = textColor, containerColor = surfaceColor)
                            ) {
                                Text(gameState.difficulty.label, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }

                        // Volba startovniho levelu
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "START LVL",
                                color = textColor.copy(alpha = 0.7f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                                    .border(1.dp, borderColor.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                    .background(surfaceColor, RoundedCornerShape(8.dp)),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(26.dp)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp))
                                        .clickable {
                                            haptics.light()
                                            engine.changeStartLevel(-1)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("-", color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }

                                Text(
                                    text = gameState.startLevel.toString(),
                                    color = textColor,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                Box(
                                    modifier = Modifier
                                        .width(26.dp)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                                        .clickable {
                                            haptics.light()
                                            engine.changeStartLevel(1)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("+", color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Tlacitko pro otevreni online rekordu
                        OutlinedButton(
                            onClick = {
                                haptics.light()
                                engine.pause()
                                showLeaderboard = true
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = Color(0xFFFACC15),
                                containerColor = Color(0xFF1E293B).copy(alpha = 0.85f)
                            )
                        ) {
                            Text("REKORDY", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    // Hlavni herni plocha s glow efektem
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(0.5f)
                            .border(2.dp, borderColor.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
                            .background(gridBackgroundColor, RoundedCornerShape(8.dp))
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cellWidth = size.width / 10
                            val cellHeight = size.height / 20

                            for (y in 0 until 20) {
                                for (x in 0 until 10) {
                                    drawRect(
                                        color = Color.White.copy(alpha = 0.12f),
                                        topLeft = Offset(x * cellWidth, y * cellHeight),
                                        size = Size(cellWidth, cellHeight),
                                        style = Stroke(width = 1f)
                                    )
                                }
                            }

                            for (y in 0 until 20) {
                                for (x in 0 until 10) {
                                    val type = gameState.grid[y][x]
                                    if (type != null) {
                                        drawGlowingBlock(x, y, cellWidth, cellHeight, getColorForType(type))
                                    }
                                }
                            }

                            val ghost = engine.getGhostPiece()
                            if (ghost != null && !gameState.isPaused) {
                                val color = getColorForType(ghost.type).copy(alpha = 0.3f)
                                for (pos in ghost.getAbsolutePositions()) {
                                    if (pos.y >= 0) {
                                        drawGlowingBlock(pos.x, pos.y, cellWidth, cellHeight, color, isGhost = true)
                                    }
                                }
                            }

                            val current = gameState.currentPiece
                            if (current != null && !gameState.isPaused) {
                                val color = getColorForType(current.type)
                                for (pos in current.getAbsolutePositions()) {
                                    if (pos.y >= 0) {
                                        drawGlowingBlock(pos.x, pos.y, cellWidth, cellHeight, color)
                                    }
                                }
                            }

                            for (rowY in flashingRows) {
                                drawRoundRect(
                                    color = colorCyan.copy(alpha = 0.4f),
                                    topLeft = Offset(0f, rowY * cellHeight - 4f),
                                    size = Size(size.width, cellHeight + 8f),
                                    cornerRadius = CornerRadius(4f, 4f)
                                )
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.9f),
                                    topLeft = Offset(0f, rowY * cellHeight),
                                    size = Size(size.width, cellHeight),
                                    cornerRadius = CornerRadius(4f, 4f)
                                )
                            }
                        }

                        if (gameState.isPaused && !gameState.isGameOver) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(overlayColor)
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "PAUZA",
                                        color = textColor,
                                        fontSize = 28.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 4.sp
                                    )
                                    Button(
                                        onClick = {
                                            haptics.light()
                                            engine.resume()
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = colorCyan,
                                            contentColor = Color.Black
                                        )
                                    ) {
                                        Text("Pokračovat", fontWeight = FontWeight.Bold)
                                    }
                                    Button(
                                        onClick = {
                                            haptics.light()
                                            showLeaderboard = true
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFFFACC15),
                                            contentColor = Color.Black
                                        )
                                    ) {
                                        Text("Online rekordy", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        if (gameState.isGameOver) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(overlayColor)
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "KONEC HRY",
                                        color = colorRed,
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = "Skóre: ${gameState.score} b.",
                                        color = textColor,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Button(
                                        onClick = {
                                            haptics.heavy()
                                            engine.restart()
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = colorCyan,
                                            contentColor = Color.Black
                                        )
                                    ) {
                                        Text("Hrát znovu", fontWeight = FontWeight.Bold)
                                    }
                                    Button(
                                        onClick = {
                                            haptics.light()
                                            showLeaderboard = true
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFFFACC15),
                                            contentColor = Color.Black
                                        )
                                    ) {
                                        Text("Online rekordy", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // SPODNI PANEL: Ovladani + Copyright
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                haptics.light()
                                engine.moveLeft()
                            },
                            modifier = Modifier
                                .size(60.dp)
                                .background(controlButtonColor, CircleShape)
                        ) { Text("◄", fontSize = 26.sp, color = textColor) }

                        IconButton(
                            onClick = {
                                haptics.light()
                                engine.rotate()
                            },
                            modifier = Modifier
                                .size(60.dp)
                                .background(controlButtonColor, CircleShape)
                        ) { Text("↻", fontSize = 26.sp, color = textColor) }

                        IconButton(
                            onClick = {
                                haptics.heavy()
                                engine.hardDrop()
                            },
                            modifier = Modifier
                                .size(60.dp)
                                .background(controlButtonColor, CircleShape)
                        ) { Text("⏬", fontSize = 26.sp, color = textColor) }

                        IconButton(
                            onClick = {
                                haptics.light()
                                engine.moveRight()
                            },
                            modifier = Modifier
                                .size(60.dp)
                                .background(controlButtonColor, CircleShape)
                        ) { Text("►", fontSize = 26.sp, color = textColor) }
                    }

                    Text(
                        text = "© 2026 Created by Pavel Mareš",
                        color = textColor.copy(alpha = 0.55f),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun NeonLeaderboardScreen(
    initialDifficulty: Difficulty,
    storage: ScoreStorage,
    currentNick: String,
    onNickAndScoreUpdated: (Difficulty, String, Int) -> Unit,
    onBack: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(initialDifficulty) }
    var nickInput by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<LeaderboardEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isSubmitting by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }

    var personalScore by remember(selectedTab) {
        mutableIntStateOf(storage.getHighScore(selectedTab))
    }

    fun refreshLeaderboard(targetDiff: Difficulty = selectedTab) {
        isLoading = true
        OnlineLeaderboard.fetchTopScores(
            storage = storage,
            difficulty = targetDiff,
            limit = 50,
            includeZeroScores = false
        ) { fetched, err ->
            isLoading = false
            entries = fetched
            if (err != null && statusText == null) {
                statusText = err
                statusIsError = true
            }
        }
    }

    LaunchedEffect(selectedTab, currentNick) {
        val localBest = storage.getHighScore(selectedTab)
        personalScore = localBest
        if (currentNick.isNotBlank() && localBest > 0) {
            OnlineLeaderboard.submitScore(
                storage = storage,
                difficulty = selectedTab,
                rawNick = currentNick,
                scoreToSubmit = localBest
            ) { res ->
                if (res.status == SubmitResultStatus.SUCCESS && res.syncedScore > localBest) {
                    personalScore = res.syncedScore
                    onNickAndScoreUpdated(selectedTab, currentNick, res.syncedScore)
                }
                refreshLeaderboard(selectedTab)
            }
        } else {
            refreshLeaderboard(selectedTab)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Horni lista okna rekordu
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0F172A))
                .border(2.dp, colorCyan, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ONLINE REKORDY (TOP 50)",
                color = colorCyan,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 12.sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(colorCyan.copy(alpha = 0.2f))
                    .border(1.dp, colorCyan, RoundedCornerShape(6.dp))
                    .clickable {
                        statusText = null
                        refreshLeaderboard(selectedTab)
                    }
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "OBNOVIT",
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        // 2. Prepinac obtiznosti (LEHKA / STREDNI / TEZKA)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Difficulty.entries.forEach { diffItem ->
                val selected = diffItem == selectedTab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) colorPurple else Color(0xFF0F172A))
                        .border(
                            width = 2.dp,
                            color = if (selected) Color.White else Color(0xFF334155),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable {
                            if (selectedTab != diffItem) {
                                statusText = null
                                selectedTab = diffItem
                            }
                        }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = diffItem.label.uppercase(),
                        color = Color.White,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // 3. Jednorazove zadani nicku (po ulozeni se trvale zamkne a zmizi)
        if (currentNick.isBlank()) {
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
                        text = "ZVOL SI PŘEZDÍVKU",
                        color = Color(0xFF93C5FD),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        maxLines = 1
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF070A14))
                            .border(2.dp, Color(0xFFE2E8F0), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (nickInput.isEmpty()) {
                            Text(
                                text = "Zadej nick (2-14 znaků)...",
                                color = Color(0xFF64748B),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                        BasicTextField(
                            value = nickInput,
                            onValueChange = { next ->
                                if (next.length <= 14) {
                                    nickInput = next.replace("\n", "")
                                }
                            },
                            singleLine = true,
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

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSubmitting) Color(0xFF475569) else Color(0xFF22C55E))
                            .border(2.dp, Color.White, RoundedCornerShape(8.dp))
                            .clickable(enabled = !isSubmitting) {
                                isSubmitting = true
                                statusText = "Ověřuji přezdívku a ukládám..."
                                statusIsError = false
                                OnlineLeaderboard.submitScore(
                                    storage = storage,
                                    difficulty = selectedTab,
                                    rawNick = nickInput,
                                    scoreToSubmit = personalScore
                                ) { res ->
                                    isSubmitting = false
                                    if (res.status == SubmitResultStatus.SUCCESS) {
                                        val clean = OnlineLeaderboard.sanitizeNick(nickInput)
                                        statusText = null
                                        statusIsError = false
                                        personalScore = maxOf(personalScore, res.syncedScore)
                                        onNickAndScoreUpdated(selectedTab, clean, res.syncedScore)
                                        refreshLeaderboard(selectedTab)
                                    } else {
                                        statusText = res.message
                                        statusIsError = true
                                    }
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isSubmitting) "..." else "ULOŽIT",
                            color = Color(0xFF052E16),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                }

                if (statusText != null) {
                    Text(
                        text = statusText ?: "",
                        color = if (statusIsError) Color(0xFFF87171) else Color(0xFF4ADE80),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            }
        } else {
            // Uzamceny informacni prouzek po ulozeni nicku
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0F172A))
                    .border(1.dp, colorCyan, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "HRÁČ: $currentNick",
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
        }

        // 4. Posuvna tabulka TOP 50 rekordu
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0F172A))
                .border(2.dp, Color(0xFF334155), RoundedCornerShape(10.dp))
                .padding(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "#   HRÁČ (${selectedTab.label.uppercase()})",
                    color = Color(0xFF94A3B8),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )
                Text(
                    text = "BODY",
                    color = Color(0xFF94A3B8),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isLoading -> {
                        Text(
                            text = "Načítám online žebříček...",
                            color = colorCyan,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                    entries.isEmpty() -> {
                        Text(
                            text = if (currentNick.isBlank()) {
                                "V obtížnosti ${selectedTab.label} zatím nikdo není.\nZadej přezdívku nahoře a nahraj první rekord!"
                            } else {
                                "V obtížnosti ${selectedTab.label} zatím nejsou žádné nenulové rekordy."
                            },
                            color = Color(0xFF94A3B8),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            items(entries) { item ->
                                val rowBg = when {
                                    item.isCurrentPlayer -> Color(0xFF1E3A8A)
                                    item.rank == 1 -> Color(0xFF422006)
                                    item.rank == 2 -> Color(0xFF1E293B)
                                    item.rank == 3 -> Color(0xFF27171A)
                                    else -> Color(0xFF070A14)
                                }
                                val rowBorder = when {
                                    item.isCurrentPlayer -> colorCyan
                                    item.rank == 1 -> Color(0xFFFACC15)
                                    else -> Color(0xFF1E293B)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(rowBg)
                                        .border(1.dp, rowBorder, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    ) {
                                        Text(
                                            text = "${item.rank.toString().padStart(2, ' ')}.",
                                            color = if (item.rank <= 3) Color(0xFFFACC15) else Color(0xFF94A3B8),
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = item.nick,
                                            color = if (item.isCurrentPlayer) colorCyan else Color.White,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "${item.score.toString().padStart(7, '0')} B.",
                                        color = Color(0xFFFACC15),
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Spodni tlacitko Zpet do hry a copyright
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF3B82F6))
                .border(2.dp, Color.White, RoundedCornerShape(8.dp))
                .clickable { onBack() }
                .padding(vertical = 10.dp, horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "ZPĚT DO HRY",
                color = Color.White,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
        }

        Text(
            text = "© 2026 Created by Pavel Mareš",
            color = Color(0xFF94A3B8),
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
fun ScoreBox(label: String, value: String, textColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            color = textColor.copy(alpha = 0.7f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            maxLines = 1
        )
        Text(
            text = value,
            color = textColor,
            fontSize = 20.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1
        )
    }
}

@Composable
fun PiecePreviewBox(label: String, type: TetrominoType?, textColor: Color, surfaceColor: Color, borderColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            color = textColor.copy(alpha = 0.7f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .size(56.dp)
                .border(1.dp, borderColor.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                .background(surfaceColor, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (type != null) {
                Canvas(modifier = Modifier.size(38.dp)) {
                    val blocks = SHAPES[type]!!
                    val cellSize = size.width / 4f
                    val offsetX = size.width / 2f
                    val offsetY = size.height / 2f

                    for (pos in blocks) {
                        drawGlowingBlock(
                            x = pos.x,
                            y = pos.y,
                            width = cellSize,
                            height = cellSize,
                            color = getColorForType(type),
                            offsetX = offsetX + (if (type == TetrominoType.O || type == TetrominoType.I) -cellSize / 2 else 0f),
                            offsetY = offsetY + (if (type == TetrominoType.I) -cellSize / 2 else 0f)
                        )
                    }
                }
            }
        }
    }
}

fun DrawScope.drawGlowingBlock(
    x: Int, y: Int,
    width: Float, height: Float,
    color: Color,
    isGhost: Boolean = false,
    offsetX: Float = 0f,
    offsetY: Float = 0f
) {
    val posX = (x * width) + offsetX
    val posY = (y * height) + offsetY
    val padding = 1f

    if (isGhost) {
        drawRoundRect(
            color = color,
            topLeft = Offset(posX + padding, posY + padding),
            size = Size(width - (padding * 2), height - (padding * 2)),
            cornerRadius = CornerRadius(4f, 4f),
            style = Stroke(width = 2f)
        )
    } else {
        drawRoundRect(
            color = color.copy(alpha = 0.2f),
            topLeft = Offset(posX - 2f, posY - 2f),
            size = Size(width + 4f, height + 4f),
            cornerRadius = CornerRadius(6f, 6f)
        )
        drawRoundRect(
            color = color.copy(alpha = 0.6f),
            topLeft = Offset(posX + padding, posY + padding),
            size = Size(width - (padding * 2), height - (padding * 2)),
            cornerRadius = CornerRadius(4f, 4f)
        )
        val innerPadding = width * 0.2f
        drawRoundRect(
            color = color,
            topLeft = Offset(posX + innerPadding, posY + innerPadding),
            size = Size(width - (innerPadding * 2), height - (innerPadding * 2)),
            cornerRadius = CornerRadius(2f, 2f)
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.5f),
            topLeft = Offset(posX + padding + 1f, posY + padding + 1f),
            size = Size((width - (padding * 2)) / 3f, (height - (padding * 2)) / 3f),
            cornerRadius = CornerRadius(1f, 1f)
        )
    }
}
