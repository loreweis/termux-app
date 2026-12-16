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
            // Neutral palette: black terminal background with white/grey surfaces. The accents are
            // kept muted so they read as Material You tonal colours instead of the old teal.
            primary = Color(0xFFD0BCFF),
            onPrimary = Color.Black,
            secondary = Color(0xFFB8C4D9),
            onSecondary = Color.Black,
            // Used for the transient "key is pressed" tint, so it must be clearly different from
            // the grey onSurfaceVariant used by idle extra keys labels.
            tertiary = Color(0xFFEFB8C8),
            onTertiary = Color.Black,
            background = Color.Black,
            onBackground = Color.White,
            surface = Color(0xFF121212),
            onSurface = Color.White,
            surfaceVariant = Color(0xFF2A2A2E),
            onSurfaceVariant = Color(0xFFC8C5D0),
            surfaceContainerHigh = Color(0xFF2A2A2E)
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF4F378B),
            onPrimary = Color.White,
            secondary = Color(0xFF4A5B75),
            onSecondary = Color.White,
            tertiary = Color(0xFF8E4A5E),
            onTertiary = Color.White,
            background = Color.White,
            onBackground = Color.Black,
            surface = Color(0xFFFCF8FF),
            onSurface = Color.Black,
            surfaceVariant = Color(0xFFE6E1EC),
            onSurfaceVariant = Color(0xFF48454E),
            surfaceContainerHigh = Color(0xFFECE6F0)
        )
    }
    MaterialTheme(colorScheme = colors, content = content)
}
