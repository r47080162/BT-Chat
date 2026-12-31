package com.btchat.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object BTColors {
    val DeepNavy = Color(0xFF070D19)
    val MidnightBlue = Color(0xFF0C172B)
    val GlassSurface = Color(0xFF14233C).copy(alpha = 0.78f)
    val GlassSurfaceStrong = Color(0xFF192C4A).copy(alpha = 0.90f)
    val GlassBorder = Color(0xFF4BA8FF).copy(alpha = 0.18f)

    val CyanAccent = Color(0xFF33E2D8)
    val SkyBlue = Color(0xFF38A5FF)
    val RoyalBlue = Color(0xFF2D6BFF)
    val ActivePillBlue = Color(0xFF1D4E89).copy(alpha = 0.72f)

    val OutgoingBubble = Color(0xFF1F4E8C)
    val IncomingBubble = Color(0xFF16253D)

    val TextPrimary = Color(0xFFF3F7FF)
    val TextSecondary = Color(0xFF9FB2CC)
    val TextMuted = Color(0xFF6B809E)

    val SuccessGreen = Color(0xFF2EE59D)
    val DangerRed = Color(0xFFFF5C6C)
    val WarningAmber = Color(0xFFFFC857)
}

private val DarkColors = darkColorScheme(
    primary = BTColors.SkyBlue,
    secondary = BTColors.CyanAccent,
    tertiary = BTColors.RoyalBlue,
    background = BTColors.DeepNavy,
    surface = BTColors.MidnightBlue,
    onPrimary = Color.White,
    onSecondary = BTColors.DeepNavy,
    onBackground = BTColors.TextPrimary,
    onSurface = BTColors.TextPrimary,
    error = BTColors.DangerRed
)

@Composable
fun BTChatTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        content = content
    )
}
