package com.onthecrow.wallper.core.designsystem.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * @param systemBarsDarkTheme the theme of the system bars; the outgoing one while a [ThemeRevealHost] still
 * covers part of the screen with it.
 */
@Composable
fun WallperTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = true,
    systemBarsDarkTheme: Boolean = darkTheme,
    content: @Composable () -> Unit
) {
    val colorScheme = colorScheme(darkTheme, dynamicColor)
    val barsColorScheme = if (systemBarsDarkTheme == darkTheme) colorScheme else colorScheme(systemBarsDarkTheme, dynamicColor)
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            with ((view.context as Activity).window) {
                statusBarColor = barsColorScheme.background.toArgb()
                navigationBarColor = barsColorScheme.background.toArgb()
                with (WindowCompat.getInsetsController(this, view)) {
                    isAppearanceLightStatusBars = !systemBarsDarkTheme
                    isAppearanceLightNavigationBars = !systemBarsDarkTheme
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}

@Composable
private fun colorScheme(darkTheme: Boolean, dynamicColor: Boolean): ColorScheme = when {
    dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }

    darkTheme -> DarkWallperColors
    else -> LightWallperColors
}