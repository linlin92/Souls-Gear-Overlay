package com.souls.gear.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.LocalTextStyle
import com.souls.gear.R

/** Roboto (Apache License 2.0), bundled in res/font - no downloadable fonts, fully offline. */
val AppFont = FontFamily(
    Font(R.font.roboto_regular, FontWeight.Normal),
    Font(R.font.roboto_medium, FontWeight.Medium),
    Font(R.font.roboto_medium, FontWeight.SemiBold),
    Font(R.font.roboto_bold, FontWeight.Bold),
)

private fun Typography.withFont(f: FontFamily) = copy(
    displayLarge = displayLarge.copy(fontFamily = f), displayMedium = displayMedium.copy(fontFamily = f),
    displaySmall = displaySmall.copy(fontFamily = f), headlineLarge = headlineLarge.copy(fontFamily = f),
    headlineMedium = headlineMedium.copy(fontFamily = f), headlineSmall = headlineSmall.copy(fontFamily = f),
    titleLarge = titleLarge.copy(fontFamily = f), titleMedium = titleMedium.copy(fontFamily = f),
    titleSmall = titleSmall.copy(fontFamily = f), bodyLarge = bodyLarge.copy(fontFamily = f),
    bodyMedium = bodyMedium.copy(fontFamily = f), bodySmall = bodySmall.copy(fontFamily = f),
    labelLarge = labelLarge.copy(fontFamily = f), labelMedium = labelMedium.copy(fontFamily = f),
    labelSmall = labelSmall.copy(fontFamily = f),
)

private val AppColors = darkColorScheme(
    background = Color(0xFF0E1117), onBackground = Color(0xFFF3F6FA),
    surface = Color(0xFF161B22), onSurface = Color(0xFFF3F6FA),
    surfaceVariant = Color(0xFF1F2633), onSurfaceVariant = Color(0xFFA8B3C4),
    outline = Color(0xFF384454), outlineVariant = Color(0xFF384454),
    primary = Color(0xFF2F81F7), onPrimary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF2F81F7), onSecondaryContainer = Color(0xFFFFFFFF),
    error = Color(0xFFF85149), onError = Color(0xFFFFFFFF),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = AppColors, typography = Typography().withFont(AppFont)) {
        content()
    }
}

/** For overlay windows: keeps their existing look, only swaps the font family. */
@Composable
fun AppFontScope(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.merge(TextStyle(fontFamily = AppFont))) {
        content()
    }
}
