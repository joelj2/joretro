package com.joretro.camera.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object RetroColors {
    val ChassisBlack = Color(0xFF0D0E11)
    val DeckSurface = Color(0xFF17191E)
    val DeckBorder = Color(0xFF2B2E36)
    val CreamText = Color(0xFFF2EDE2)
    val MutedText = Color(0xFF9BA0AB)
    val RecRed = Color(0xFFFF3B30)
    val AmberAccent = Color(0xFFFF9F0A)
    val GameBoyGreen = Color(0xFF8BAC0F)
}

private val JoRetroColorScheme = darkColorScheme(
    primary = RetroColors.AmberAccent,
    secondary = RetroColors.GameBoyGreen,
    error = RetroColors.RecRed,
    background = RetroColors.ChassisBlack,
    surface = RetroColors.DeckSurface,
    onPrimary = Color.Black,
    onBackground = RetroColors.CreamText,
    onSurface = RetroColors.CreamText
)

@Composable
fun JoRetroTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JoRetroColorScheme,
        content = content
    )
}
