package com.probob.ctrlphone.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val ReplockDarkColorScheme = darkColorScheme(
    primary = ReplockColors.PrimaryAccent,
    onPrimary = ReplockColors.Background,
    secondary = ReplockColors.SecondaryAccent,
    onSecondary = ReplockColors.Background,
    tertiary = ReplockColors.SecondaryAccent,
    onTertiary = ReplockColors.Background,
    background = ReplockColors.Background,
    onBackground = ReplockColors.TextPrimary,
    surface = ReplockColors.CardBackground,
    onSurface = ReplockColors.TextPrimary,
    surfaceVariant = ReplockColors.CardElevated,
    onSurfaceVariant = ReplockColors.TextSecondary,
    outline = ReplockColors.Border,
    outlineVariant = ReplockColors.BorderSubtle,
    error = ReplockColors.Danger,
    onError = ReplockColors.TextPrimary
)

@Composable
fun CtrlPhoneTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = ReplockColors.Background.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = ReplockColors.Background.toArgb()
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = false
                controller.isAppearanceLightNavigationBars = false
            }
        }
    }

    MaterialTheme(
        colorScheme = ReplockDarkColorScheme,
        typography = ReplockTypography,
        content = content
    )
}
