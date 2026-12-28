package com.yoink.downloader.designsystem

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

object YoinkColors {
    // Dark Charcoal + Electric Lime + Cool Grey
    val Charcoal = Color(0xFF0E0F12)
    val CharcoalSurface = Color(0xFF16181D)
    val CharcoalElevated = Color(0xFF1E2128)
    val CharcoalBorder = Color(0xFF2B2F39)

    val ElectricLime = Color(0xFFB8FF2C)
    val ElectricLimePressed = Color(0xFF9DE01A)
    val LimeInk = Color(0xFF0E1205)

    val CoolGrey = Color(0xFF8E939E)
    val LightInk = Color(0xFFF4F5F2)

    // Light Theme
    val OffWhite = Color(0xFFF6F7F4)
    val OffWhiteSurface = Color(0xFFFFFFFF)
    val OffWhiteElevated = Color(0xFFEDEFEA)
    val OffWhiteBorder = Color(0xFFDADDD5)
    val DarkInk = Color(0xFF111315)
    val DarkGrey = Color(0xFF5D626B)
    val LimeDarkAccent = Color(0xFF4F7A00)

    val Success = Color(0xFF39D98A)
    val Warning = Color(0xFFFFB020)
    val Danger = Color(0xFFFF5A5F)
}

private val YoinkDarkScheme = darkColorScheme(
    primary = YoinkColors.ElectricLime,
    onPrimary = YoinkColors.LimeInk,
    primaryContainer = Color(0xFF26330B),
    onPrimaryContainer = YoinkColors.ElectricLime,
    secondary = YoinkColors.CoolGrey,
    onSecondary = YoinkColors.Charcoal,
    secondaryContainer = YoinkColors.CharcoalElevated,
    onSecondaryContainer = YoinkColors.LightInk,
    background = YoinkColors.Charcoal,
    onBackground = YoinkColors.LightInk,
    surface = YoinkColors.CharcoalSurface,
    onSurface = YoinkColors.LightInk,
    surfaceVariant = YoinkColors.CharcoalElevated,
    onSurfaceVariant = YoinkColors.CoolGrey,
    outline = YoinkColors.CharcoalBorder,
    outlineVariant = Color(0xFF22262E),
    error = YoinkColors.Danger,
    onError = Color.White,
)

private val YoinkLightScheme = lightColorScheme(
    primary = YoinkColors.DarkInk,
    onPrimary = YoinkColors.ElectricLime,
    primaryContainer = Color(0xFFE4F7B8),
    onPrimaryContainer = YoinkColors.LimeInk,
    secondary = YoinkColors.LimeDarkAccent,
    onSecondary = Color.White,
    secondaryContainer = YoinkColors.OffWhiteElevated,
    onSecondaryContainer = YoinkColors.DarkInk,
    background = YoinkColors.OffWhite,
    onBackground = YoinkColors.DarkInk,
    surface = YoinkColors.OffWhiteSurface,
    onSurface = YoinkColors.DarkInk,
    surfaceVariant = YoinkColors.OffWhiteElevated,
    onSurfaceVariant = YoinkColors.DarkGrey,
    outline = YoinkColors.OffWhiteBorder,
    outlineVariant = Color(0xFFE6E8E2),
    error = Color(0xFFD63237),
    onError = Color.White,
)

private val YoinkTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.5).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.1).sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp,
    ),
)

enum class ThemeMode { SYSTEM, DARK, LIGHT }

@Composable
fun YoinkTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        darkTheme -> YoinkDarkScheme
        else -> YoinkLightScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = YoinkTypography,
        content = content,
    )
}
