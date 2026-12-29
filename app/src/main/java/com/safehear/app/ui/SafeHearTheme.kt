package com.safehear.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF0B1020)
val SurfaceCard = Color(0xFF141B30)
val SurfaceElevated = Color(0xFF1C2541)
val AccentTeal = Color(0xFF00D4AA)
val AccentBlue = Color(0xFF38BDF8)
val WarnAmber = Color(0xFFFFB020)
val DangerCoral = Color(0xFFFF4D6D)
val TextPrimary = Color(0xFFF8FAFC)
val TextMuted = Color(0xFF94A3B8)

private val SafeHearDarkScheme = darkColorScheme(
    primary = AccentTeal,
    secondary = AccentBlue,
    background = BgDark,
    surface = SurfaceCard,
    surfaceVariant = SurfaceElevated,
    onPrimary = Color(0xFF04131A),
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    error = DangerCoral
)

@Composable
fun SafeHearTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SafeHearDarkScheme,
        content = content
    )
}
