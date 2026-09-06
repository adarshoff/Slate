package com.slate.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val Color_White = androidx.compose.ui.graphics.Color.White

private val DarkColors = darkColorScheme(
    primary = SigBlue,
    onPrimary = Color_White,
    primaryContainer = Navy2,
    onPrimaryContainer = Mist,
    secondary = SigGreen,
    onSecondary = Navy0,
    tertiary = SigAmber,
    onTertiary = Navy0,
    error = SigRed,
    background = Navy0,
    onBackground = Mist,
    surface = Navy1,
    onSurface = Mist,
    surfaceVariant = Navy2,
    onSurfaceVariant = MistDim,
    outline = Navy3,
    outlineVariant = Navy3,
)

private val LightColors = lightColorScheme(
    primary = SigBlue,
    onPrimary = Color_White,
    primaryContainer = Paper2,
    onPrimaryContainer = Ink,
    secondary = SigGreen,
    onSecondary = Color_White,
    tertiary = SigAmber,
    onTertiary = Ink,
    error = SigRed,
    background = Paper0,
    onBackground = Ink,
    surface = Paper1,
    onSurface = Ink,
    surfaceVariant = Paper2,
    onSurfaceVariant = InkDim,
    outline = PaperStroke,
    outlineVariant = PaperStroke,
)

@Composable
fun SlateTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colors.background.toArgb()
            window.navigationBarColor = colors.background.toArgb()
            val light = !darkTheme
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = light
                isAppearanceLightNavigationBars = light
            }
        }
    }
    MaterialTheme(
        colorScheme = colors,
        typography = SlateTypography,
        content = content,
    )
}
