package com.termux.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Theme used by settings/help/file receiver screens. */
@Composable
fun TermuxTheme(content: @Composable () -> Unit) {
    val darkTheme = isSystemInDarkTheme()
    val colors = if (darkTheme) {
        darkColorScheme(
            primary = Color(0xFFEF5350),
            onPrimary = Color.Black,
            secondary = Color(0xFFB0BEC5),
            onSecondary = Color.Black
        )
    } else {
        lightColorScheme(
            primary = Color(0xFFEF5350),
            onPrimary = Color.White,
            secondary = Color(0xFF37474F),
            onSecondary = Color.White
        )
    }
    MaterialTheme(colorScheme = colors, content = content)
}

/** Theme used by the terminal activity: original Termux black/white drawer look. */
@Composable
fun TermuxTerminalTheme(content: @Composable () -> Unit) {
    val darkTheme = isSystemInDarkTheme()
    val colors = if (darkTheme) {
        darkColorScheme(
            primary = Color.White,
            onPrimary = Color.Black,
            secondary = Color(0xFF80DEEA),
            onSecondary = Color.Black,
            background = Color.Black,
            onBackground = Color.White,
            surface = Color.Black,
            onSurface = Color.White,
            surfaceVariant = Color(0xFF222222),
            onSurfaceVariant = Color.White
        )
    } else {
        lightColorScheme(
            primary = Color.Black,
            onPrimary = Color.White,
            secondary = Color(0xFF006064),
            onSecondary = Color.White,
            background = Color.White,
            onBackground = Color.Black,
            surface = Color.White,
            onSurface = Color.Black,
            surfaceVariant = Color(0xFFEEEEEE),
            onSurfaceVariant = Color.Black
        )
    }
    MaterialTheme(colorScheme = colors, content = content)
}
