package com.yoink.downloader.designsystem

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.yoink.downloader.R

val YoinkBrandFont = FontFamily(
    Font(R.font.syne_bold, FontWeight.Bold),
    Font(R.font.syne_extrabold, FontWeight.ExtraBold),
)

val YoinkUiFont = FontFamily(
    Font(R.font.space_grotesk_regular, FontWeight.Normal),
    Font(R.font.space_grotesk_medium, FontWeight.Medium),
    Font(R.font.space_grotesk_semibold, FontWeight.SemiBold),
    Font(R.font.space_grotesk_bold, FontWeight.Bold),
)

object YoinkColors {
    // Apple Music x YouTube iOS dark-first OLED palette
    val BgDark = Color(0xFF08090B)
    val BgSecondary = Color(0xFF111318)
    val SurfaceElevated = Color(0xFF191C22)
    val SurfacePressed = Color(0xFF232730)
    val Hairline = Color(0xFF242833)
    val GlassBar = Color(0xE6111318)

    val AmoledBg = Color(0xFF000000)
    val AmoledSecondary = Color(0xFF090A0E)
    val AmoledSurface = Color(0xFF12141A)

    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFA1A5AE)
    val TextMuted = Color(0xFF6B707B)

    // Controlled premium accents
    val Lavender = Color(0xFFA78BFA)
    val LavenderSoft = Color(0xFF231E3A)
    val Rose = Color(0xFFFF375F)
    val RoseSoft = Color(0xFF331520)
    val Indigo = Color(0xFF818CF8)
    val IndigoSoft = Color(0xFF1D223B)
    val SkyBlue = Color(0xFF60A5FA)
    val SkyBlueSoft = Color(0xFF16253B)
    val Emerald = Color(0xFF34D399)
    val EmeraldSoft = Color(0xFF122B24)

    // Light palette
    val LightBg = Color(0xFFF5F6FA)
    val LightSurface = Color(0xFFFFFFFF)
    val LightElevated = Color(0xFFECEDF3)
    val LightHairline = Color(0xFFDDE0E8)
    val LightTextPrimary = Color(0xFF111217)
    val LightTextSecondary = Color(0xFF5D5F6B)
    val LightLavender = Color(0xFF6D52DC)
    val LightRose = Color(0xFFFA243C)
    val LightIndigo = Color(0xFF4F5FD5)
    val LightSkyBlue = Color(0xFF2563EB)
    val LightEmerald = Color(0xFF059669)

    val Success = Color(0xFF34D399)
    val Warning = Color(0xFFFBBF24)
    val Danger = Color(0xFFF87171)
}

enum class ThemeMode { DARK, AMOLED, LIGHT, SYSTEM }

enum class AccentPreset(val label: String, val darkColor: Color, val darkContainer: Color, val lightColor: Color) {
    LAVENDER("Lavender", YoinkColors.Lavender, YoinkColors.LavenderSoft, YoinkColors.LightLavender),
    ROSE("Rose", YoinkColors.Rose, YoinkColors.RoseSoft, YoinkColors.LightRose),
    INDIGO("Indigo", YoinkColors.Indigo, YoinkColors.IndigoSoft, YoinkColors.LightIndigo),
    BLUE("Blue", YoinkColors.SkyBlue, YoinkColors.SkyBlueSoft, YoinkColors.LightSkyBlue),
    EMERALD("Emerald", YoinkColors.Emerald, YoinkColors.EmeraldSoft, YoinkColors.LightEmerald),
}

private val YoinkTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = YoinkUiFont,
        fontWeight = FontWeight.Bold,
        fontSize = 31.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.9).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = YoinkUiFont,
        fontWeight = FontWeight.Bold,
        fontSize = 25.sp,
        lineHeight = 31.sp,
        letterSpacing = (-0.6).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = YoinkUiFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.35).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = YoinkUiFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.15).sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = YoinkUiFont,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = YoinkUiFont,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = YoinkUiFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.0.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = YoinkUiFont,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp,
    ),
)

@Composable
fun YoinkTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    accent: AccentPreset = AccentPreset.LAVENDER,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val isAmoled = themeMode == ThemeMode.AMOLED

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = accent.darkColor,
            onPrimary = Color(0xFF0B0B12),
            primaryContainer = accent.darkContainer,
            onPrimaryContainer = accent.darkColor,
            secondary = YoinkColors.TextSecondary,
            onSecondary = YoinkColors.BgDark,
            secondaryContainer = if (isAmoled) YoinkColors.AmoledSurface else YoinkColors.SurfaceElevated,
            onSecondaryContainer = YoinkColors.TextPrimary,
            background = if (isAmoled) YoinkColors.AmoledBg else YoinkColors.BgDark,
            onBackground = YoinkColors.TextPrimary,
            surface = if (isAmoled) YoinkColors.AmoledSecondary else YoinkColors.BgSecondary,
            onSurface = YoinkColors.TextPrimary,
            surfaceVariant = if (isAmoled) YoinkColors.AmoledSurface else YoinkColors.SurfaceElevated,
            onSurfaceVariant = YoinkColors.TextSecondary,
            outline = YoinkColors.Hairline,
            outlineVariant = Color(0xFF1A1C24),
            error = YoinkColors.Danger,
            onError = Color(0xFF1A0707),
        )
    } else {
        lightColorScheme(
            primary = accent.lightColor,
            onPrimary = Color.White,
            primaryContainer = accent.lightColor.copy(alpha = 0.13f),
            onPrimaryContainer = accent.lightColor,
            secondary = YoinkColors.LightTextSecondary,
            onSecondary = Color.White,
            secondaryContainer = YoinkColors.LightElevated,
            onSecondaryContainer = YoinkColors.LightTextPrimary,
            background = YoinkColors.LightBg,
            onBackground = YoinkColors.LightTextPrimary,
            surface = YoinkColors.LightSurface,
            onSurface = YoinkColors.LightTextPrimary,
            surfaceVariant = YoinkColors.LightElevated,
            onSurfaceVariant = YoinkColors.LightTextSecondary,
            outline = YoinkColors.LightHairline,
            outlineVariant = Color(0xFFE7E9F0),
            error = Color(0xFFDC2626),
            onError = Color.White,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !isDark
                isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = YoinkTypography,
        content = content,
    )
}
