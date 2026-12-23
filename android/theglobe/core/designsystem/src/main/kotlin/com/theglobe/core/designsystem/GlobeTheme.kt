package com.theglobe.core.designsystem

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.theglobe.core.model.ServiceType
import com.theglobe.core.model.ThemeMode

object GlobeColors {
    val GoldPrimary = Color(0xFFE8B959)
    val GoldOnPrimary = Color(0xFF1A1100)
    val GoldContainer = Color(0xFF332506)
    val GoldOnContainer = Color(0xFFFFE4A8)

    val CyanSecondary = Color(0xFF38BDF8)
    val EmeraldTertiary = Color(0xFF34D399)
    val VioletDiscover = Color(0xFFA78BFA)

    val Success = Color(0xFF34D399)
    val Warning = Color(0xFFFBBF24)
    val Error = Color(0xFFF87171)
    val Info = Color(0xFF60A5FA)

    fun accentFor(type: ServiceType): Color = Color(type.accentHex)
}

private val DarkGlobeColorScheme: ColorScheme = darkColorScheme(
    primary = GlobeColors.GoldPrimary,
    onPrimary = GlobeColors.GoldOnPrimary,
    primaryContainer = GlobeColors.GoldContainer,
    onPrimaryContainer = GlobeColors.GoldOnContainer,
    secondary = GlobeColors.CyanSecondary,
    onSecondary = Color(0xFF002433),
    secondaryContainer = Color(0xFF07344A),
    onSecondaryContainer = Color(0xFFC9EEFF),
    tertiary = GlobeColors.EmeraldTertiary,
    onTertiary = Color(0xFF002112),
    background = Color(0xFF0B0E15),
    onBackground = Color(0xFFF3F4F6),
    surface = Color(0xFF0B0E15),
    onSurface = Color(0xFFF3F4F6),
    surfaceVariant = Color(0xFF151B28),
    onSurfaceVariant = Color(0xFF98A2B3),
    surfaceContainerLowest = Color(0xFF080A10),
    surfaceContainerLow = Color(0xFF121622),
    surfaceContainer = Color(0xFF181E2D),
    surfaceContainerHigh = Color(0xFF20283B),
    surfaceContainerHighest = Color(0xFF29334B),
    outline = Color(0xFF343E52),
    outlineVariant = Color(0xFF222A3C),
    error = GlobeColors.Error,
    onError = Color(0xFF3B0707),
    errorContainer = Color(0xFF450A0A),
    onErrorContainer = Color(0xFFFECACA),
)

private val LightGlobeColorScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF915F00),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFE3AA),
    onPrimaryContainer = Color(0xFF2E1B00),
    secondary = Color(0xFF0369A1),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD0EEFF),
    onSecondaryContainer = Color(0xFF001E2E),
    tertiary = Color(0xFF0F766E),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF7F5F0),
    onBackground = Color(0xFF111827),
    surface = Color(0xFFF7F5F0),
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFE7E3DA),
    onSurfaceVariant = Color(0xFF525866),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF0EDE6),
    surfaceContainerHigh = Color(0xFFE8E4DB),
    surfaceContainerHighest = Color(0xFFDFDAD0),
    outline = Color(0xFFC9C4B8),
    outlineVariant = Color(0xFFE5E1D8),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
)

val GlobeTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 32.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.8).sp,
    ),
    headlineLarge = TextStyle(
        fontSize = 28.sp,
        lineHeight = 33.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp,
    ),
    headlineMedium = TextStyle(
        fontSize = 22.sp,
        lineHeight = 27.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.15).sp,
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleSmall = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
        fontFeatureSettings = "tnum",
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal,
        fontFeatureSettings = "tnum",
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
        fontFeatureSettings = "tnum",
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    ),
    labelMedium = TextStyle(
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.3.sp,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontSize = 10.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.6.sp,
        fontFeatureSettings = "tnum",
    ),
)

val GlobeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun GlobeTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDark -> DarkGlobeColorScheme
        else -> LightGlobeColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = GlobeTypography,
        shapes = GlobeShapes,
    ) {
        androidx.compose.material3.Surface(
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            content = content,
        )
    }
}
