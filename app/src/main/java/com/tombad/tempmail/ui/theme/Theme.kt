package com.tombad.tempmail.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Background = Color(0xFF0C1220)
val Surface = Color(0xFF151D2E)
val SurfaceElevated = Color(0xFF1B2536)
val AccentTeal = Color(0xFF2DD4BF)
val DangerRed = Color(0xFFFF5A5A)
val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFF9AA7B8)
val TextMuted = Color(0xFF6B7A8D)

private val TempMailColors =
    darkColorScheme(
        background = Background,
        surface = Surface,
        primary = AccentTeal,
        onBackground = TextPrimary,
        onSurface = TextPrimary,
        error = DangerRed,
    )

@Composable
fun TempMailTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TempMailColors,
        content = content,
    )
}
