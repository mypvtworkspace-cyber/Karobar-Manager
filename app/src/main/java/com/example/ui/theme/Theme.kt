package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val KarobarLightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = OnEmeraldContainer,
    secondary = EmeraldSecondary,
    onSecondary = Color.White,
    secondaryContainer = EmeraldSecondaryContainer,
    onSecondaryContainer = OnEmeraldSecondaryContainer,
    tertiary = GoldAccent,
    onTertiary = Color.White,
    tertiaryContainer = GoldContainer,
    onTertiaryContainer = OnGoldContainer,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceContainer,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurfaceLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceHigh,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = ErrorCrimson,
    onError = Color.White,
    errorContainer = ErrorContainer,
    onErrorContainer = ErrorCrimson
)

private val KarobarDarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = GoldAccentLight,
    onTertiary = Color(0xFF3A2800),
    tertiaryContainer = Color(0xFF4D3800),
    onTertiaryContainer = GoldContainer,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceContainer,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurfaceLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceHigh,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = ErrorCrimsonDark,
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = ErrorContainer
)

val KarobarShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Immutable
data class KarobarExtendedColors(
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val gold: Color,
    val isDark: Boolean
)

val LocalKarobarColors = staticCompositionLocalOf {
    KarobarExtendedColors(
        success = SuccessGreen,
        successContainer = SuccessContainer,
        warning = WarningAmber,
        warningContainer = WarningContainer,
        info = InfoBlue,
        infoContainer = InfoContainer,
        gold = GoldAccent,
        isDark = false
    )
}

enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Composable
fun KarobarManagerTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    languageCode: String = "en",
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colorScheme = if (darkTheme) KarobarDarkColorScheme else KarobarLightColorScheme
    val extendedColors = if (darkTheme) {
        KarobarExtendedColors(
            success = SuccessGreenDark,
            successContainer = Color(0xFF0A3B2B),
            warning = WarningAmberDark,
            warningContainer = Color(0xFF4D2700),
            info = InfoBlueDark,
            infoContainer = Color(0xFF0C354D),
            gold = GoldAccentLight,
            isDark = true
        )
    } else {
        KarobarExtendedColors(
            success = SuccessGreen,
            successContainer = SuccessContainer,
            warning = WarningAmber,
            warningContainer = WarningContainer,
            info = InfoBlue,
            infoContainer = InfoContainer,
            gold = GoldAccent,
            isDark = false
        )
    }
    val layoutDirection = if (languageCode == "ur") LayoutDirection.Rtl else LayoutDirection.Ltr
    val strings = if (languageCode == "ur") UrduStrings else EnglishStrings

    CompositionLocalProvider(
        LocalKarobarColors provides extendedColors,
        LocalLayoutDirection provides layoutDirection,
        LocalKarobarStrings provides strings
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = KarobarTypography,
            shapes = KarobarShapes,
            content = content
        )
    }
}
