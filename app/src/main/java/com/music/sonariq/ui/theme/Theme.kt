package com.music.sonariq.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.core.view.WindowCompat
import com.music.sonariq.R

// Monochrome structure (beta18): the one theme is black and white.
// Legacy symbol names remain so the player and detail screens keep
// compiling; their values are neutral now.
val AccentRed = Color(0xFFFFFFFF)
val SonariqLime = Color(0xFFE5E5E5)
val SonariqGreen = Color(0xFFFFFFFF)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF1A1A1A),
    onPrimaryContainer = Color(0xFFF5F5F5),
    secondary = Color(0xFFE5E5E5),
    onSecondary = Color(0xFF000000),
    tertiary = Color(0xFFBFBFBF),
    onTertiary = Color(0xFF000000),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF5F5F5),
    surface = Color(0xFF0A0A0A),
    onSurface = Color(0xFFF5F5F5),
    surfaceVariant = Color(0xFF141414),
    surfaceContainer = Color(0xFF101010),
    surfaceContainerHigh = Color(0xFF1C1C1C),
    onSurfaceVariant = Color(0xFF9E9E9E),
    outline = Color(0xFF2A2A2A),
    outlineVariant = Color(0xFF161616),
    error = Color(0xFFF5F5F5),
    onError = Color(0xFF000000),
)

// One theme only in this structure: the light scheme carries the same
// monochrome values, so every path renders the black-and-white design.
private val LightColors = lightColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF1A1A1A),
    onPrimaryContainer = Color(0xFFF5F5F5),
    secondary = Color(0xFFE5E5E5),
    onSecondary = Color(0xFF000000),
    tertiary = Color(0xFFBFBFBF),
    onTertiary = Color(0xFF000000),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF5F5F5),
    surface = Color(0xFF0A0A0A),
    onSurface = Color(0xFFF5F5F5),
    surfaceVariant = Color(0xFF141414),
    surfaceContainer = Color(0xFF101010),
    surfaceContainerHigh = Color(0xFF1C1C1C),
    onSurfaceVariant = Color(0xFF9E9E9E),
    outline = Color(0xFF2A2A2A),
    outlineVariant = Color(0xFF161616),
    error = Color(0xFFF5F5F5),
    onError = Color(0xFF000000),
)

// Smooth, glass-like corners shared by every surface in the emerald system.
val SonariqShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.W400),
    Font(R.font.inter_medium, FontWeight.W500),
    Font(R.font.inter_semibold, FontWeight.W600),
    Font(R.font.inter_bold, FontWeight.W700),
)

/**
 * Headline face: the same clean sans as the body text, set bold with tight
 * tracking — one family across the whole hierarchy, the way modern streaming
 * apps set their page headings, section titles and track names. The symbol
 * name remains so screens that name the display family keep compiling; the
 * face behind it is Inter now, not the old serif.
 */
val SonariqDisplay = Inter

// Kept for source compatibility with screens that still name the old family.
val SpaceGrotesk = SonariqDisplay

private val SonariqTypography = Typography(
    // Living Sound scale: display sizes run large and tight — negative
    // tracking pulls the big titles together — while metadata drops to
    // controlled medium weights so a screen's hierarchy is carried by size
    // and spacing, not by boldness everywhere.
    displayLarge = TextStyle(fontFamily = SonariqDisplay, fontWeight = FontWeight.W700, fontSize = 44.sp, lineHeight = 46.sp, letterSpacing = (-1.2).sp),
    displayMedium = TextStyle(fontFamily = SonariqDisplay, fontWeight = FontWeight.W700, fontSize = 36.sp, lineHeight = 39.sp, letterSpacing = (-0.9).sp),
    displaySmall = TextStyle(fontFamily = SonariqDisplay, fontWeight = FontWeight.W700, fontSize = 29.sp, lineHeight = 33.sp, letterSpacing = (-0.6).sp),
    headlineLarge = TextStyle(fontFamily = SonariqDisplay, fontWeight = FontWeight.W700, fontSize = 32.sp, lineHeight = 35.sp, letterSpacing = (-0.7).sp),
    headlineMedium = TextStyle(fontFamily = SonariqDisplay, fontWeight = FontWeight.W700, fontSize = 26.sp, lineHeight = 30.sp, letterSpacing = (-0.45).sp),
    headlineSmall = TextStyle(fontFamily = SonariqDisplay, fontWeight = FontWeight.W700, fontSize = 21.sp, lineHeight = 25.sp, letterSpacing = (-0.25).sp),
    titleLarge = TextStyle(fontFamily = SonariqDisplay, fontWeight = FontWeight.W700, fontSize = 22.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.W600, fontSize = 15.sp, letterSpacing = (-0.1).sp),
    titleSmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.W600, fontSize = 13.sp),
    bodyLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.W400, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.W400, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.W400, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.W600, fontSize = 14.sp, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.W600, fontSize = 12.sp, letterSpacing = 0.1.sp),
    labelSmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.W600, fontSize = 11.sp, letterSpacing = 0.2.sp),
)

@Composable
fun SonariqTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accent: AccentColor = AccentColor.LIME,
    /**
     * A user-picked accent override for [accent]. When non-null it replaces
     * the preset's primary in both modes — normalised the same way, so a
     * near-black pick still reads as an accent. Null means [accent] as usual.
     * The dynamic artwork accent still wins over both; see [dynamicAccentArgb].
     */
    customAccentArgb: Int? = null,
    /**
     * Artwork-driven accent override for the dynamic theme. When non-null it
     * replaces [accent]'s primary in both modes — darkened for light mode so
     * white on-primary text keeps its contrast. Null means [accent] as usual.
     */
    dynamicAccentArgb: Int? = null,
    content: @Composable () -> Unit,
) {
    // Monochrome structure: the accent parameters stay for call-site
    // compatibility but no longer move the scheme — the primary is
    // white in both modes, and neither a picked accent nor the artwork
    // accent can tint the chrome.
    val scheme = if (darkTheme) DarkColors else LightColors
    MaterialTheme(colorScheme = scheme, typography = SonariqTypography, shapes = SonariqShapes, content = content)
}

/**
 * Keeps an extracted artwork color legible as the dark-mode primary: vivid
 * enough to read against near-black on-primary text, never so dark it sinks
 * into the midnight surfaces.
 */
private fun accentForDark(argb: Int): Int {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(argb, hsv)
    hsv[1] = hsv[1].coerceAtLeast(0.35f)
    hsv[2] = hsv[2].coerceIn(0.45f, 1f)
    return android.graphics.Color.HSVToColor(argb ushr 24, hsv)
}

/**
 * The light scheme's primary carries white on-primary text, so the artwork
 * color is darkened into the same readable band the fixed light accents live
 * in rather than being used raw.
 */
private fun accentForLight(argb: Int): Int {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(argb, hsv)
    hsv[1] = hsv[1].coerceAtLeast(0.5f)
    hsv[2] = (hsv[2] * 0.62f).coerceIn(0.3f, 0.75f)
    return android.graphics.Color.HSVToColor(argb ushr 24, hsv)
}

/**
 * Draws the status and navigation bar glyphs dark or light.
 *
 * `enableEdgeToEdge()` decides this from the *system* dark-mode setting, which
 * is the wrong input the moment the in-app theme disagrees with it: Light theme
 * on a phone in dark mode left white icons on a white bar, invisible. The bars
 * have to follow the content the app is actually painting. The player supplies
 * its own stable light-icon value and paints contrast behind it; every other
 * surface follows the theme. Hence a parameter rather than reading it here.
 */
@Composable
fun SystemBarIcons(dark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val window = findWindow(view) ?: return
    SideEffect {
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = dark
            isAppearanceLightNavigationBars = dark
        }
    }
}
