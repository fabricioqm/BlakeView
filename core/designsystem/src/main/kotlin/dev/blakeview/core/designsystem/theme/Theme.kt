package dev.blakeview.core.designsystem.theme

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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.blakeview.core.designsystem.R

/*
 * "Cuarto oscuro" (darkroom): graphite surfaces with a warm amber accent, warm off-white text,
 * Manrope typography (bundled in the APK) and generous rounding. Dark is the default.
 */

private val Amber = Color(0xFFF2A93B)
private val AmberDeep = Color(0xFF9A5B00)

private val DarkroomColors = darkColorScheme(
    primary = Amber,
    onPrimary = Color(0xFF2B1700),
    primaryContainer = Color(0xFF3D2A10),
    onPrimaryContainer = Color(0xFFFFD9A6),
    secondary = Color(0xFFD2C2A8),
    onSecondary = Color(0xFF2E2416),
    secondaryContainer = Color(0xFF2C2924),
    onSecondaryContainer = Color(0xFFEDE1CF),
    tertiary = Color(0xFF86BFB2),
    onTertiary = Color(0xFF0B2E28),
    tertiaryContainer = Color(0xFF1D3A35),
    onTertiaryContainer = Color(0xFFB9EDE0),
    error = Color(0xFFFF8E80),
    onError = Color(0xFF4A0A04),
    errorContainer = Color(0xFF4A1A15),
    onErrorContainer = Color(0xFFFFDAD4),
    background = Color(0xFF0F1012),
    onBackground = Color(0xFFEDE8E0),
    surface = Color(0xFF0F1012),
    onSurface = Color(0xFFEDE8E0),
    surfaceVariant = Color(0xFF2A2B30),
    onSurfaceVariant = Color(0xFFA7A29A),
    outline = Color(0xFF55565C),
    outlineVariant = Color(0xFF2E2F35),
    inverseSurface = Color(0xFFEDE8E0),
    inverseOnSurface = Color(0xFF1A1B1F),
    inversePrimary = AmberDeep,
    surfaceTint = Amber,
    surfaceContainerLowest = Color(0xFF0B0C0E),
    surfaceContainerLow = Color(0xFF151619),
    surfaceContainer = Color(0xFF1A1B1F),
    surfaceContainerHigh = Color(0xFF212227),
    surfaceContainerHighest = Color(0xFF2A2B31),
)

private val PaperColors = lightColorScheme(
    primary = AmberDeep,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDDB0),
    onPrimaryContainer = Color(0xFF2E1800),
    secondary = Color(0xFF6B5A43),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEDE3D3),
    onSecondaryContainer = Color(0xFF241A0C),
    tertiary = Color(0xFF2F6B60),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCDEBE3),
    onTertiaryContainer = Color(0xFF00201B),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDA),
    onErrorContainer = Color(0xFF410E0B),
    background = Color(0xFFF6F3EE),
    onBackground = Color(0xFF1D1B18),
    surface = Color(0xFFF6F3EE),
    onSurface = Color(0xFF1D1B18),
    surfaceVariant = Color(0xFFE6E0D6),
    onSurfaceVariant = Color(0xFF5E5850),
    outline = Color(0xFF8C857B),
    outlineVariant = Color(0xFFD6CFC4),
    inverseSurface = Color(0xFF2B2926),
    inverseOnSurface = Color(0xFFF4EFE7),
    inversePrimary = Amber,
    surfaceTint = AmberDeep,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1EDE6),
    surfaceContainer = Color(0xFFEBE6DE),
    surfaceContainerHigh = Color(0xFFE5DFD5),
    surfaceContainerHighest = Color(0xFFDED7CC),
)

private fun manrope(weight: FontWeight) = Font(
    R.font.manrope,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

/** Manrope variable font, bundled in the APK (no downloadable fonts, no network). */
val Manrope = FontFamily(
    manrope(FontWeight.Normal),
    manrope(FontWeight.Medium),
    manrope(FontWeight.SemiBold),
    manrope(FontWeight.Bold),
    manrope(FontWeight.ExtraBold),
)

private val AppTypography = Typography().run {
    fun TextStyle.m(weight: FontWeight, spacing: Float? = null) =
        copy(fontFamily = Manrope, fontWeight = weight, letterSpacing = spacing?.em ?: letterSpacing)
    copy(
        displayLarge = displayLarge.m(FontWeight.ExtraBold, -0.03f),
        displayMedium = displayMedium.m(FontWeight.ExtraBold, -0.03f),
        displaySmall = displaySmall.m(FontWeight.ExtraBold, -0.02f),
        headlineLarge = headlineLarge.m(FontWeight.ExtraBold, -0.02f),
        headlineMedium = headlineMedium.m(FontWeight.ExtraBold, -0.02f),
        headlineSmall = headlineSmall.m(FontWeight.Bold, -0.01f),
        titleLarge = titleLarge.m(FontWeight.Bold, -0.01f).copy(fontSize = 22.sp),
        titleMedium = titleMedium.m(FontWeight.Bold),
        titleSmall = titleSmall.m(FontWeight.Bold),
        bodyLarge = bodyLarge.m(FontWeight.Normal),
        bodyMedium = bodyMedium.m(FontWeight.Normal),
        bodySmall = bodySmall.m(FontWeight.Medium),
        labelLarge = labelLarge.m(FontWeight.Bold),
        labelMedium = labelMedium.m(FontWeight.SemiBold),
        labelSmall = labelSmall.m(FontWeight.SemiBold, 0.04f),
    )
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Spacing and sizing shared by the custom components. */
object Dimens {
    val TileCorner = 7.dp
    val TileGap = 3.dp
    val ScreenPadding = 16.dp
    val DockHeight = 64.dp
    /** Space reserved at the bottom of scrolling content for the floating dock. */
    val DockClearance = 96.dp
}

/**
 * App theme. [darkTheme] null follows the system. [dynamicColor] (off by default) replaces the
 * darkroom palette with the wallpaper colors on Android 12+. [pureBlack] makes dark backgrounds
 * fully black (OLED).
 */
@Composable
fun BlakeViewTheme(
    darkTheme: Boolean? = null,
    dynamicColor: Boolean = false,
    pureBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = darkTheme ?: isSystemInDarkTheme()
    val context = LocalContext.current
    var colors: ColorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkroomColors
        else -> PaperColors
    }
    if (dark && pureBlack) {
        colors = colors.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0B0B0C),
            surfaceContainer = Color(0xFF121214),
        )
    }
    MaterialTheme(
        colorScheme = colors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
