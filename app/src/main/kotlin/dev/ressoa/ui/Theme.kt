package dev.ressoa.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Colors = lightColorScheme(
    primary = Color(0xFF2F5D8A),
    onPrimary = Color.White,
    secondary = Color(0xFF4E7A9E),
    background = Color(0xFFF7F8FA),
    surface = Color.White,
    onSurface = Color(0xFF1B2430),
    error = Color(0xFF9C3B3B),
)

@Composable
fun RessoaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, content = content)
}
