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

/**
 * Theme used by the terminal activity and every floating dialog it hosts.
 *
 * Always dark: the terminal is a dark surface and the settings/report/more dialogs are hosted in
 * the same Compose tree, so following the system light mode produced white sheets over a black
 * terminal.
 */
@Composable
fun TermuxTerminalTheme(content: @Composable () -> Unit) {
    val colors = darkColorScheme(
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
    MaterialTheme(colorScheme = colors, content = content)
}
