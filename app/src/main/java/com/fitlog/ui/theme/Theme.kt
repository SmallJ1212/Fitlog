package com.fitlog.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Color

private val LightScheme = lightColorScheme(
    primary = Color(0xFF2E7D5B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB9F0D2),
    onPrimaryContainer = Color(0xFF002114),
    secondary = Color(0xFF4F6355),
    secondaryContainer = Color(0xFFD2E8D9),
    tertiary = Color(0xFF9A5B2E),
    tertiaryContainer = Color(0xFFFFDCC6),
    background = Color(0xFFF7FBF7),
    surface = Color(0xFFF7FBF7),
    surfaceVariant = Color(0xFFDCE5DD),
    error = Color(0xFFB3261E)
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF9CD5B4),
    onPrimary = Color(0xFF003825),
    primaryContainer = Color(0xFF175138),
    onPrimaryContainer = Color(0xFFB9F0D2),
    secondary = Color(0xFFB6CCBC),
    secondaryContainer = Color(0xFF37493D),
    tertiary = Color(0xFFFFB784),
    tertiaryContainer = Color(0xFF753A0F),
    background = Color(0xFF0F1512),
    surface = Color(0xFF0F1512),
    surfaceVariant = Color(0xFF3F4942),
    error = Color(0xFFF2B8B5)
)

@Composable
fun FitLogTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        content = content
    )
}
