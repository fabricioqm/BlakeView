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
 * "Violeta nocturno": indigo surfaces, a vivid violet for everything that is filled (buttons,
 * selected chips, switches), a lighter lilac for text and icons, and amber for folders. Shapes are
 * rounded rectangles, not capsules. Manrope typography (bundled in the APK). Dark is the default.
 *
 * Two accents on purpose: white is readable on the vivid violet (`primaryContainer`), but that
 * violet is too dark to be read as text on indigo, so text and icons use `primary`.
 */

private val Violet = Color(0xFF7634F5)
private val VioletDeep = Color(0xFF5B21D6)
private val Lilac = Color(0xFFA684FF)

/** Accent for badges drawn over photos: their backing is always dark, also in the light theme. */
val PhotoBadgeAccent = Lilac

private val NightColors = darkColorScheme(
    primary = Lilac,
    onPrimary = Color(0xFF1C0A4A),
    primaryContainer = Violet,
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFC4B5FD),
    onSecondary = Color(0xFF231A52),
    secondaryContainer = Color(0xFF2E2760),
    onSecondaryContainer = Color(0xFFE6E0FF),
    tertiary = Color(0xFFFCC064),
    onTertiary = Color(0xFF3A2600),
    tertiaryContainer = Color(0xFF4A3515),
    onTertiaryContainer = Color(0xFFFFE2B4),
    error = Color(0xFFFF8A95),
    onError = Color(0xFF4A0713),
    errorContainer = Color(0xFF5A1A2C),
    onErrorContainer = Color(0xFFFFDADF),
    background = Color(0xFF110F24),
    onBackground = Color(0xFFF4F2FF),
    surface = Color(0xFF110F24),
    onSurface = Color(0xFFF4F2FF),
    surfaceVariant = Color(0xFF2C274E),
    onSurfaceVariant = Color(0xFFA9A4C8),
    outline = Color(0xFF6F6996),
    outlineVariant = Color(0xFF322C57),
    inverseSurface = Color(0xFFEAE6FF),
    inverseOnSurface = Color(0xFF1B1733),
    inversePrimary = VioletDeep,
    surfaceTint = Lilac,
    surfaceContainerLowest = Color(0xFF0B0A1A),
    surfaceContainerLow = Color(0xFF17142F),
    surfaceContainer = Color(0xFF1B1733),
    surfaceContainerHigh = Color(0xFF221E3D),
    surfaceContainerHighest = Color(0xFF2C274E),
)

private val DayColors = lightColorScheme(
    primary = VioletDeep,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Violet,
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF5D5488),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE3DBFF),
    onSecondaryContainer = Color(0xFF1F1147),
    tertiary = Color(0xFF8A5300),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFE0B2),
    onTertiaryContainer = Color(0xFF2C1800),
    error = Color(0xFFB3202F),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFBDDE0),
    onErrorContainer = Color(0xFF420911),
    background = Color(0xFFF7F5FF),
    onBackground = Color(0xFF17132E),
    surface = Color(0xFFF7F5FF),
    onSurface = Color(0xFF17132E),
    surfaceVariant = Color(0xFFE4DFF5),
    onSurfaceVariant = Color(0xFF5A5478),
    outline = Color(0xFF8A84A8),
    outlineVariant = Color(0xFFD3CCEA),
    inverseSurface = Color(0xFF2C274E),
    inverseOnSurface = Color(0xFFF4F2FF),
    inversePrimary = Lilac,
    surfaceTint = VioletDeep,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1EDFD),
    surfaceContainer = Color(0xFFECE7FB),
    surfaceContainerHigh = Color(0xFFE6E0F8),
    surfaceContainerHighest = Color(0xFFDCD4F3),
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
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

/** Spacing and sizing shared by the custom components. */
object Dimens {
    val TileCorner = 10.dp
    val TileGap = 5.dp
    val ScreenPadding = 16.dp
    val DockHeight = 64.dp
    /** Space reserved at the bottom of scrolling content for the navigation bar. */
    val DockClearance = 96.dp
}

/**
 * App theme. [darkTheme] null follows the system. [dynamicColor] (off by default) replaces the
 * violet palette with the wallpaper colors on Android 12+. [pureBlack] makes dark backgrounds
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
        dark -> NightColors
        else -> DayColors
    }
    if (dark && pureBlack) {
        colors = colors.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0C0A1A),
            surfaceContainer = Color(0xFF14112A),
        )
    }
    MaterialTheme(
        colorScheme = colors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
