package com.sleepshift.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6C8CFF),
    secondary = Color(0xFF8F6CFF),
    background = Color(0xFF070B16),
    surface = Color(0xFF11182C),
    onBackground = Color(0xFFEEF2FF),
    onSurface = Color(0xFFEEF2FF)
)

@Composable
fun SleepShiftTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkColors, content = content)
}
