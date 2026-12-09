package com.rebufo.game.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.rebufo.engine.Teams

val RaceRed = Color(0xFFE53935)
val Asphalt = Color(0xFF101418)
val Panel = Color(0xFF1A2026)
val PanelHigh = Color(0xFF242C34)
val Ok = Color(0xFF66BB6A)
val Warn = Color(0xFFFFB300)
val Bad = Color(0xFFEF5350)
val PitBlue = Color(0xFF42A5F5)

fun teamColor(i: Int) = Color(Teams.ALL[i.coerceIn(0, Teams.ALL.lastIndex)].color)
fun teamAccent(i: Int) = Color(Teams.ALL[i.coerceIn(0, Teams.ALL.lastIndex)].accent)

@Composable
fun RebufoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = RaceRed,
            onPrimary = Color.White,
            secondary = Warn,
            background = Asphalt,
            surface = Panel,
            surfaceVariant = PanelHigh,
            onSurface = Color(0xFFECEFF1),
            onBackground = Color(0xFFECEFF1),
        ),
        content = content,
    )
}
