package com.example.application

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF3F7D4B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEBD3),
    onPrimaryContainer = Color(0xFF1F4A28),
    secondaryContainer = Color(0xFFDCEBD3),
    onSecondaryContainer = Color(0xFF1F4A28),
    background = Color(0xFFFAF6ED),
    onBackground = Color(0xFF1D241D),
    surface = Color(0xFFFAF6ED),
    onSurface = Color(0xFF1D241D),
    surfaceVariant = Color(0xFFF3EEDF),
    onSurfaceVariant = Color(0xFF6F7A6C),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6FB27C),
    onPrimary = Color(0xFF0F2514),
    primaryContainer = Color(0xFF2B3D2D),
    onPrimaryContainer = Color(0xFFCFE9D3),
    secondaryContainer = Color(0xFF2B3D2D),
    onSecondaryContainer = Color(0xFFCFE9D3),
    background = Color(0xFF131813),
    onBackground = Color(0xFFE8EFE5),
    surface = Color(0xFF131813),
    onSurface = Color(0xFFE8EFE5),
    surfaceVariant = Color(0xFF192019),
    onSurfaceVariant = Color(0xFF9AA796),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
