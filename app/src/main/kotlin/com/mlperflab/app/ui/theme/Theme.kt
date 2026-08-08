package com.mlperflab.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Primary,
    onPrimary = OnPrimary,
    secondary = Secondary,
    onSecondary = OnSecondary,
    background = Background,
    onBackground = Color(0xFFE0E0E0),
    surface = Surface,
    onSurface = Color(0xFFE0E0E0),
    surfaceVariant = SurfaceVariant,
    onSurfaceVariant = Color(0xFFBDBDBD),
    error = Error,
    onError = OnError,
)

private val LightColorScheme = lightColorScheme(
    primary = PrimaryVariant,
    onPrimary = OnPrimary,
    secondary = Secondary,
    onSecondary = OnSecondary,
    background = BackgroundLight,
    onBackground = Color(0xFF212121),
    surface = SurfaceLight,
    onSurface = Color(0xFF212121),
    surfaceVariant = Color(0xFFEEEEEE),
    onSurfaceVariant = Color(0xFF616161),
    error = Error,
    onError = OnError,
)

@Composable
fun MLPerfLabTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MLPerfTypography,
        content = content,
    )
}
