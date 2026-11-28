package com.imageconverter.app.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Light = lightColorScheme(
    primary = Color(0xFF4A55D6), onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E0FF), onPrimaryContainer = Color(0xFF000A6B),
    secondary = Color(0xFF5B5D72), secondaryContainer = Color(0xFFE0E0F9), onSecondaryContainer = Color(0xFF181A2C),
    tertiary = Color(0xFF00796B), tertiaryContainer = Color(0xFFA7F3E6), onTertiaryContainer = Color(0xFF00201C),
    background = Color(0xFFFBF8FF), surface = Color(0xFFFBF8FF),
    surfaceVariant = Color(0xFFE3E1EC), onSurfaceVariant = Color(0xFF46464F),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFBEC2FF), onPrimary = Color(0xFF14209F),
    primaryContainer = Color(0xFF3038BC), onPrimaryContainer = Color(0xFFE0E0FF),
    secondary = Color(0xFFC4C4DD), secondaryContainer = Color(0xFF444559), onSecondaryContainer = Color(0xFFE0E0F9),
    tertiary = Color(0xFF8BD6CA), tertiaryContainer = Color(0xFF005047), onTertiaryContainer = Color(0xFFA7F3E6),
    background = Color(0xFF121318), surface = Color(0xFF121318),
    surfaceVariant = Color(0xFF46464F), onSurfaceVariant = Color(0xFFC7C5D0),
)

@Composable
fun AppTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
